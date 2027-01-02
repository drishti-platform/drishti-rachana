# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The steps of docs/RACHANA_IN_SPA.md on the files tools/release/spa_packages.py builds: their names, and the guide's own page, script and policy."""
import functools
import http.server
import json
import re
import shutil
import subprocess
import sys
import tarfile
import threading
import zipfile
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools" / "release"))
import spa_packages  # noqa: E402
from drishti_rachana.server import DataHost  # noqa: E402

GUIDE = (ROOT / "docs" / "RACHANA_IN_SPA.md").read_text(encoding="utf-8")
PAGE = re.search(r"```html\n(.*?)```", GUIDE, re.S).group(1)
SCRIPT = re.search(r"```js\n(.*?)```", GUIDE, re.S).group(1)
POLICY = " ".join(re.search(r"Serve the page with `(default-src[^`]*)`", GUIDE).group(1).split())
ROWS = [{"region": "North", "revenue": 120}, {"region": "South", "revenue": 80}]


@pytest.fixture(scope="module")
def built(tmp_path_factory):
    return spa_packages.build("0.0.0", tmp_path_factory.mktemp("spa"))


@pytest.fixture(scope="module")
def public(built, tmp_path_factory):
    """The guide's public/ folder: the zip's one folder moved to public/rachana, the page and the script as written."""
    unpacked, site = tmp_path_factory.mktemp("unzip"), tmp_path_factory.mktemp("site")
    with zipfile.ZipFile(built[1]) as z:
        z.extractall(unpacked)
    (top,) = unpacked.iterdir()
    assert top.name == "drishti-rachana-0.0.0-browser"
    shutil.move(top, site / "rachana")
    (site / "index.html").write_text(PAGE, encoding="utf-8")
    (site / "app.js").write_text(SCRIPT, encoding="utf-8")
    return site


def test_the_names_the_guide_gives_are_the_files_built_for_any_version(tmp_path):
    version = "2027.1.0"
    built = spa_packages.build(version, tmp_path)
    named = {n.replace("<version>", version) for n in re.findall(r"`(drishti-rachana-<version>[^`/]*\.(?:tgz|zip))`", GUIDE)}
    assert named == {f.name for f in built}
    (folder,) = re.findall(r"`(drishti-rachana-<version>-browser)/`", GUIDE)
    with zipfile.ZipFile(built[1]) as z:
        assert {n.split("/")[0] for n in z.namelist()} == {folder.replace("<version>", version)}
    with tarfile.open(built[0]) as tar:
        assert json.load(tar.extractfile("package/package.json"))["version"] == version


def test_every_file_the_page_names_is_in_the_zip(public):
    named = re.findall(r'(?:src|href|runtime)="(/[^"]+)"', PAGE)
    assert len(named) >= 5
    assert [n for n in named if not (public / n.lstrip("/")).is_file()] == []
    assert (public / "rachana" / "rachana.tools.js").is_file() and list((public / "rachana/vendor/apache-arrow").rglob("*.js"))


@pytest.mark.skipif(not shutil.which("npm"), reason="npm is not installed")
def test_the_package_installs_and_compiles_a_sutra(built, tmp_path):
    subprocess.run(["npm", "install", "--offline", "--no-audit", "--no-fund", str(built[0])], cwd=tmp_path, check=True, capture_output=True)
    home = tmp_path / "node_modules" / "drishti-rachana"
    assert (home / "src" / "rachana_view.js").is_file() and (home / "dist" / "rachana.tools.js").is_file()
    sutra = re.search(r"view\.sutra = `\n(.*?)`;", SCRIPT, re.S).group(1)
    (tmp_path / "use.mjs").write_text("""
import { loadRuntime, Screen } from 'drishti-rachana';
const rt = await loadRuntime(new URL('./node_modules/drishti-rachana/dist/rachana.runtime.js', import.meta.url).href);
new Screen(rt, { sutra: %r });
console.log('compiled');
""" % sutra, encoding="utf-8")
    done = subprocess.run(["node", "use.mjs"], cwd=tmp_path, capture_output=True, text=True, timeout=120)
    assert done.stdout.strip() == "compiled", done.stderr


def test_the_guide_page_paints_under_its_own_policy(public):
    playwright = pytest.importorskip("playwright.sync_api")
    data = DataHost("/api/rdp")
    data.add_table("sales", ROWS, ["region"])

    class Site(http.server.SimpleHTTPRequestHandler):
        def log_message(self, *a):
            pass

        def end_headers(self):
            self.send_header("Content-Security-Policy", POLICY)
            super().end_headers()

        def _data(self):
            path, _, query = self.path.partition("?")
            body = self.rfile.read(int(self.headers.get("Content-Length") or 0))
            answer = data.handle(self.command, path.removeprefix("/api/rdp") or "/", dict(q.split("=", 1) for q in query.split("&") if "=" in q),
                                 body, self.headers.get("Accept") or "application/json")
            self.send_response(answer.status)
            self.send_header("Content-Type", answer.content_type)
            self.send_header("Content-Length", str(len(answer.body)))
            self.end_headers()
            self.wfile.write(answer.body)

        def do_GET(self):
            self._data() if self.path.startswith("/api/rdp") else super().do_GET()

        def do_POST(self):
            self._data()

    server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), functools.partial(Site, directory=str(public)))
    threading.Thread(target=server.serve_forever, daemon=True).start()
    try:
        with playwright.sync_playwright() as p:
            browser = p.chromium.launch()
            page = browser.new_page()
            errors = []
            page.on("pageerror", lambda e: errors.append(str(e)))
            page.on("console", lambda m: errors.append(m.text) if m.type == "error" and "favicon" not in m.location.get("url", "") else None)
            page.goto(f"http://127.0.0.1:{server.server_address[1]}/index.html")
            page.locator("rachana-view").get_by_text("200", exact=True).first.wait_for(timeout=30000)      # the sum of the rows
            assert errors == []
            browser.close()
    finally:
        server.shutdown()
        server.server_close()
