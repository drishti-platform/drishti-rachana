#!/usr/bin/env python3
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""A stand-in pricing service for the first-hour guide (docs/KALPANA_FIRST_HOUR.md): JSON over GET on loopback, synthetic quotes. It
answers only a request that carries a person's credentials (the guide's demo sign-in, forwarded by the Kit), as a real internal service
would answer only its users. Standard library only; not a real service.

    python pricing_service.py --port 19611        # prints: pricing service listening on http://127.0.0.1:19611/api

GET /api/quotes[?symbol=EURUSD] -> {"data": {"items": [{SYMBOL, BID, ASK, AS_OF}, ...]}}; 401 without credentials.
"""
from __future__ import annotations

import argparse
import base64
import json
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlsplit

QUOTES = [
    {"SYMBOL": "EURUSD", "BID": "1.0412", "ASK": "1.0414", "AS_OF": "2026-12-28T21:00:00.000Z"},
    {"SYMBOL": "GBPUSD", "BID": "1.2533", "ASK": "1.2536", "AS_OF": "2026-12-28T21:00:00.000Z"},
    {"SYMBOL": "USDJPY", "BID": "157.21", "ASK": "157.24", "AS_OF": "2026-12-28T21:00:00.000Z"},
    {"SYMBOL": "UST 10Y", "BID": "98.4375", "ASK": "98.4531", "AS_OF": "2026-12-28T21:00:00.000Z"},
    {"SYMBOL": "UST 2Y", "BID": "99.8125", "ASK": "99.8203", "AS_OF": "2026-12-28T21:00:00.000Z"},
]
USERS = {"ana": "ana-demo", "ben": "ben-demo"}        # the guide's demo people (the same as serve.py): never real credentials


def signed_in(header: str) -> str:
    if not header.startswith("Basic "):
        return ""
    try:
        user, _, pw = base64.b64decode(header[6:]).decode().partition(":")
    except ValueError:
        return ""
    return user if USERS.get(user) == pw else ""


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *a):  # noqa: D401 - quiet
        pass

    def _send(self, status: int, doc: dict) -> None:
        body = json.dumps(doc).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self) -> None:  # noqa: N802
        u = urlsplit(self.path)
        if u.path != "/api/quotes":
            return self._send(404, {"error": "no such resource"})
        if not signed_in(self.headers.get("Authorization", "")):
            return self._send(401, {"error": "sign in"})
        symbol = parse_qs(u.query).get("symbol", [""])[0]
        items = [q for q in QUOTES if not symbol or q["SYMBOL"] == symbol]
        self._send(200, {"data": {"items": items}})


def serve(port: int) -> ThreadingHTTPServer:
    httpd = ThreadingHTTPServer(("127.0.0.1", port), Handler)
    httpd.daemon_threads = True
    return httpd


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--port", type=int, default=19611)
    a = ap.parse_args()
    httpd = serve(a.port)
    print(f"pricing service listening on http://127.0.0.1:{httpd.server_address[1]}/api", flush=True)
    try:
        httpd.serve_forever()
    except KeyboardInterrupt:
        pass
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
