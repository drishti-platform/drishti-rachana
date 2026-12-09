# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""<rachana-view worker> in real browsers (R4): the reference server serves the repository and a live table on one origin; the same page
(test/view_worker.html) is loaded three ways: on the main thread, with the `worker` attribute (a module Worker binds the Sutra), and with the
`worker` attribute in a browser whose Worker is removed (it must fall back to the main thread). The ViewModels of the three are the same, the
painted view shows the total, and a patch published to the table reaches the worker view through the change stream. A request for the worker's
script and nothing outside the page's own origin is made.

Usage: PYTHON=... python js/packages/rachana/runners/worker_browser.py [--browsers chromium,firefox,webkit]
Needs: cd java && ./mvnw clean package -DskipTests; the bundle (python3 tools/js/build_js.py or the reactor); Playwright and its browsers."""
import json
import os
import pathlib
import subprocess
import sys
import urllib.request

from playwright.sync_api import sync_playwright

ROOT = pathlib.Path(__file__).resolve().parents[4]
TABLE = {"schema": {"name": "sales", "key": ["region", "desk"], "columns": [{"name": "region", "type": "string"}, {"name": "desk", "type": "string"},
         {"name": "revenue", "type": "decimal"}], "can": ["page", "filter", "changes", "replay"]},
         "rows": [{"region": "North", "desk": "A", "revenue": "100"}, {"region": "South", "desk": "B", "revenue": "50"}]}


def post(base, path, body):
    rq = urllib.request.Request(base + path, data=json.dumps(body).encode(), headers={"Content-Type": "application/json"}, method="POST")
    urllib.request.urlopen(rq, timeout=10).read()


def load(browser, url, no_worker=False):
    page = browser.new_page()
    errors, requests = [], []
    page.on("pageerror", lambda e: errors.append(str(e)))
    page.on("request", lambda r: requests.append(r.url))
    if no_worker:
        page.add_init_script("delete window.Worker")
    page.goto(url)
    page.wait_for_function("window.__events.some(e => e.name === 'ready' || e.name === 'error')", timeout=30000)
    return page, errors, requests


def ready(page):
    return next((e for e in page.evaluate("window.__events") if e["name"] == "ready"), None)


def main(argv):
    browsers = argv[argv.index("--browsers") + 1].split(",") if "--browsers" in argv else ["chromium"]
    target = ROOT / "java" / "rachana-data" / "target"
    jar = next(j for j in target.glob("rachana-data-*.jar") if not j.name.endswith(("-sources.jar", "-tests.jar")))
    mp = os.pathsep.join([str(jar), (target / "runtime-classpath.txt").read_text().strip()])
    server = subprocess.Popen(["java", "--add-opens=java.base/java.nio=org.apache.arrow.memory.core", "-p", mp, "-m", "com.ash.drishtiplatform.rachana.data/com.ash.drishtiplatform.rachana.data.ReferenceServer", "--port", "0",
                               "--static", str(ROOT)], stdout=subprocess.PIPE, text=True)
    base = server.stdout.readline().split("listening on", 1)[1].strip()
    origin = base[: base.index("/rdp/v1")]
    url = origin + "/js/packages/rachana/test/view_worker.html"
    bad = 0
    try:
        with sync_playwright() as p:
            for name in browsers:
                post(base, "/_test/fixture", TABLE)
                browser = getattr(p, name).launch()
                try:
                    main_page, e1, _ = load(browser, url)
                    work, e2, rq2 = load(browser, url + "?worker")
                    back, e3, rq3 = load(browser, url + "?worker", no_worker=True)
                    a, b, c = ready(main_page), ready(work), ready(back)
                    assert a and b and c, f"ready missing: main {a is not None}, worker {b is not None}, fallback {c is not None}; events {work.evaluate('window.__events')}"
                    assert a["detail"]["worker"] is False and b["detail"]["worker"] is True and c["detail"]["worker"] is False, (a["detail"]["worker"], b["detail"]["worker"], c["detail"]["worker"])
                    assert a["detail"]["vm"] == b["detail"]["vm"] == c["detail"]["vm"], "the ViewModels differ between the paths"
                    assert any(u.endswith("/src/view_worker.js") for u in rq2), "the worker's script was not requested"
                    assert not any(u.endswith("/src/view_worker.js") for u in rq3), "the fallback page started a worker"
                    assert all(u.startswith(origin) or u.startswith(("data:", "blob:")) for u in rq2), [u for u in rq2 if not u.startswith(origin)]
                    work.get_by_text("150", exact=True).first.wait_for(timeout=10000)
                    post(base, "/_test/patch", {"table": "sales", "update": [{"region": "North", "desk": "A", "revenue": "120"}]})
                    work.get_by_text("170", exact=True).first.wait_for(timeout=10000)      # the worker's change stream reached the painted view
                    assert work.evaluate("typeof window.__registerKind") == "function"
                    errs = [e for pg in (main_page, work, back) for e in pg.evaluate("window.__events") if e["name"] == "error"] + e1 + e2 + e3
                    print(f"{name} {browser.version}: main, worker and no-Worker fallback give one ViewModel; the worker view painted and followed the live table 150 -> 170{'; errors ' + str(errs) if errs else ''}")
                    bad += 1 if errs else 0
                except Exception as e:  # noqa: BLE001 - one browser's failure is reported, the others still run
                    print(f"{name}: FAILED: {e}", file=sys.stderr)
                    bad += 1
                browser.close()
    finally:
        server.kill()
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
