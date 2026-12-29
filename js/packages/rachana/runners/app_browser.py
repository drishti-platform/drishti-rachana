# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Application pages in a real browser (level 1.10 painter): every ViewModel runners/app_views.mjs wrote is painted by the application
painter over Drishti Elements' <elements-view> (test/app/paint.html), at 1200 and 390 pixels wide. A view fails on any console error or
page error, a panel of no size, or a panel wider than the page. Validation warnings of the vendored panel painter are counted and listed.
Pages are served by Playwright's request routing from an invented origin (no port is opened).

Usage: node js/packages/rachana/runners/app_views.mjs <views.json>; python js/packages/rachana/runners/app_browser.py <views.json> [--browsers chromium]"""
import json
import mimetypes
import pathlib
import sys

from playwright.sync_api import sync_playwright

ROOT = pathlib.Path(__file__).resolve().parents[4]
ORIGIN = "https://rachana.test"


def main(argv):
    browsers = argv[argv.index("--browsers") + 1].split(",") if "--browsers" in argv else ["chromium"]
    views = pathlib.Path(argv[0]).read_bytes()
    bad = 0
    with sync_playwright() as p:
        for name in browsers:
            browser = getattr(p, name).launch()
            page = browser.new_page(viewport={"width": 1280, "height": 900})
            errors = []
            page.on("pageerror", lambda e: errors.append(str(e)))

            def route(r):
                path = r.request.url[len(ORIGIN):].split("?")[0]
                if path == "/views.json":
                    return r.fulfill(status=200, body=views, headers={"Content-Type": "application/json"})
                f = (ROOT / path.lstrip("/")).resolve()
                if ROOT not in f.parents or not f.is_file():
                    return r.fulfill(status=404, body=b"")
                kind = mimetypes.guess_type(f.name)[0] or ("text/javascript" if f.suffix in (".js", ".mjs") else "text/plain")
                r.fulfill(status=200, body=f.read_bytes(), headers={"Content-Type": kind})

            page.route(ORIGIN + "/**", route)
            page.goto(ORIGIN + "/js/packages/rachana/test/app/paint.html?views=/views.json")
            page.wait_for_function("() => window.__result", timeout=900_000)
            res = page.evaluate("() => window.__result")
            failed = [r for r in res if r["errors"] or r["empty"] or r["wide"]]
            warned = [r for r in res if r["warnings"]]
            print(json.dumps({"browser": name, "version": browser.version, "painted": len(res), "failed": len(failed), "warned": len(warned),
                              "flows": sum(r["flows"] for r in res), "pageErrors": errors[:5]}))
            for r in failed[:30]:
                print("FAILED", r["width"], r["from"], r["errors"][:2], "empty", r["empty"][:3], "wide", r["wide"][:3])
            for r in warned[:10]:
                print("WARN", r["width"], r["from"], r["warnings"][:1])
            bad += 1 if failed or errors else 0
            browser.close()
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
