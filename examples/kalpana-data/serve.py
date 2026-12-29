#!/usr/bin/env python3
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The first-hour guide's host (docs/KALPANA_FIRST_HOUR.md): the tables of kalpana-data.yaml served through the Data Protocol, with a demo
sign-in of two people so the row rule and the masks can be seen. Standard library only (a real Kit host is your Flask or FastAPI app:
the same three lines - load, install, set_caller - go there).

    python serve.py --port 19610                   # prints: kalpana data host on http://127.0.0.1:19610/rdp/data
    open http://127.0.0.1:19610/rdp/data/tables    # the browser asks you to sign in: ana / ana-demo or ben / ben-demo
    python serve.py --tail 3                       # the last three lines of the read log

The demo people (never real credentials): ana reads the RATES desk; ben reads FX and CREDIT and may see client names (unmask: pii).
Every read is one line of kalpana-audit.jsonl beside this file: who, which table, the filter's shape, rows, time; never a value.
"""
from __future__ import annotations

import argparse
import base64
import json
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qsl, urlsplit

HERE = Path(__file__).resolve().parent
if (HERE.parents[1] / "python" / "src").is_dir():
    sys.path.insert(0, str(HERE.parents[1] / "python" / "src"))      # a checkout or the unzipped repository

from drishti_rachana import sources  # noqa: E402
from drishti_rachana.server import DataHost  # noqa: E402

BASE = "/rdp/data"
PEOPLE = {  # user: (password, claims) - the demo sign-in; a real host takes the claims from its own sign-in
    "ana": ("ana-demo", {"desks": ["RATES"]}),
    "ben": ("ben-demo", {"desks": ["FX", "CREDIT"], "unmask": ["pii"]}),
}


def caller_of(headers: dict) -> dict | None:
    """The demo sign-in: HTTP Basic against PEOPLE. The caller carries its claims and its own request headers (a REST source in caller
    mode forwards only the headers it names, only to its own origin)."""
    h = {k.lower(): v for k, v in headers.items()}
    auth = h.get("authorization", "")
    if not auth.startswith("Basic "):
        return None
    try:
        user, _, pw = base64.b64decode(auth[6:]).decode().partition(":")
    except ValueError:
        return None
    if user not in PEOPLE or PEOPLE[user][0] != pw:
        return None
    return {"id": user, **PEOPLE[user][1], "headers": {"Authorization": auth}}


def make(file: Path, audit_file: Path) -> tuple[DataHost, "sources.Sources"]:
    def audit(line: dict) -> None:
        with open(audit_file, "a", encoding="utf-8") as f:
            f.write(json.dumps(line, sort_keys=True) + "\n")
    host = DataHost(BASE)
    found = sources.load(file, audit=audit)
    found.install(host)
    host.set_caller(caller_of)
    return host, found


def server(host: DataHost, port: int) -> ThreadingHTTPServer:
    class Handler(BaseHTTPRequestHandler):
        def log_message(self, *a):  # noqa: D401 - the audit file records the reads
            pass

        def _serve(self) -> None:
            u = urlsplit(self.path)
            n = int(self.headers.get("Content-Length") or 0)
            body = self.rfile.read(n) if n else b""
            if not u.path.startswith(BASE):
                r_status, r_body, r_type = 404, b'{"error": "not found"}', "application/json"
            elif caller_of(dict(self.headers)) is None:
                self.send_response(401)
                self.send_header("WWW-Authenticate", 'Basic realm="kalpana demo"')
                self.send_header("Content-Length", "0")
                self.end_headers()
                return
            else:
                r = host.handle(self.command, u.path[len(BASE):] or "/", dict(parse_qsl(u.query)), body,
                                self.headers.get("Accept") or "application/json", headers=dict(self.headers))
                r_status, r_body, r_type = r.status, r.body, r.content_type
            self.send_response(r_status)
            self.send_header("Content-Type", r_type)
            self.send_header("Cache-Control", "no-store")
            self.send_header("Content-Length", str(len(r_body)))
            self.end_headers()
            self.wfile.write(r_body)

        do_GET = do_POST = do_PUT = do_PATCH = do_DELETE = _serve

    httpd = ThreadingHTTPServer(("127.0.0.1", port), Handler)
    httpd.daemon_threads = True
    return httpd


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--port", type=int, default=19610)
    ap.add_argument("--sources", default=str(HERE / "kalpana-data.yaml"))
    ap.add_argument("--audit", default=str(HERE / "kalpana-audit.jsonl"))
    ap.add_argument("--tail", type=int, default=0, help="print the last N lines of the audit file and stop (no server)")
    a = ap.parse_args()
    if a.tail:
        lines = Path(a.audit).read_text(encoding="utf-8").splitlines() if Path(a.audit).is_file() else []
        for line in lines[-a.tail:]:
            print(line)
        return 0
    host, found = make(Path(a.sources), Path(a.audit))
    for name, why in found.off.items():
        print(f"table {name} is off: {why}", flush=True)
    httpd = server(host, a.port)
    print(f"kalpana data host on http://127.0.0.1:{httpd.server_address[1]}{BASE} ({len(found.readers)} tables)", flush=True)
    try:
        httpd.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        found.close()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
