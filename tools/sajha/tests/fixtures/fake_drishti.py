# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""A fake Drishti server for the GenUI endpoint set: answers the recorded shapes of drishti_shapes.json over HTTP (stdlib only), checks
the Bearer token, keeps boards in memory and records every request. The Drishti backend's contract tests run against it; the GD lanes
reuse the JSON file as the shapes their controllers must serve."""
from __future__ import annotations

import copy
import json
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

SHAPES = json.loads((Path(__file__).with_name("drishti_shapes.json")).read_text(encoding="utf-8"))
P = "/api/v1/genui"


class FakeDrishti:
    def __init__(self):
        self.requests: list[dict] = []
        self.boards: dict[str, dict] = {}
        self.redirect_to = ""               # answer every request with a 302 to this URL
        self.plain_errors = False           # answer refusals as {"error": "<text>"}, as a sign-in filter or a proxy does
        fake = self

        class H(BaseHTTPRequestHandler):
            def log_message(self, *a):  # quiet
                pass

            def _send(self, code, body):
                data = json.dumps(body).encode()
                self.send_response(code)
                self.send_header("Content-Type", "application/json")
                self.send_header("Content-Length", str(len(data)))
                self.end_headers()
                self.wfile.write(data)

            def _go(self, method):
                n = int(self.headers.get("Content-Length") or 0)
                body = json.loads(self.rfile.read(n)) if n else None
                path = self.path.split("?")[0]
                fake.requests.append({"method": method, "path": self.path, "auth": self.headers.get("Authorization", ""), "body": body})
                if fake.redirect_to:
                    self.send_response(302)
                    self.send_header("Location", fake.redirect_to)
                    self.send_header("Content-Length", "0")
                    return self.end_headers()
                if self.headers.get("Authorization") != "Bearer " + SHAPES["token"]:
                    return self._send(401, {"error": "Unauthorized"} if fake.plain_errors else SHAPES["errors"]["unauthorised"])
                code, out = fake.route(method, path, body)
                self._send(code, out)

            do_GET = lambda self: self._go("GET")        # noqa: E731
            do_POST = lambda self: self._go("POST")      # noqa: E731
            do_PUT = lambda self: self._go("PUT")        # noqa: E731
            do_DELETE = lambda self: self._go("DELETE")  # noqa: E731

        self.server = ThreadingHTTPServer(("127.0.0.1", 0), H)
        self.url = f"http://127.0.0.1:{self.server.server_address[1]}"
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)

    def start(self):
        self.thread.start()
        return self

    def stop(self):
        self.server.shutdown()
        self.server.server_close()

    # --- the recorded behaviour
    def route(self, method, path, body):
        s = SHAPES
        if method == "POST" and path == P + "/fragments/search":
            return 200, s["search"]
        if method == "GET" and path.startswith(P + "/fragments/"):
            lib_name = path[len(P + "/fragments/"):].split("/")
            if lib_name == ["finance", "limit-table"]:
                return 200, s["fragment"]
            return 404, {"error": {"code": "DRS-404", "message": "fragment not found"}}
        if method == "GET" and path == P + "/tables":
            return 200, s["tables"]
        if method == "GET" and path.startswith(P + "/tables/"):
            name = path.rsplit("/", 1)[1]
            hit = [t for t in s["tables"]["tables"] if t["name"] == name]
            return (200, {"tables": hit, "more": False}) if hit else (404, {"error": {"code": "DRS-404", "message": "table not found"}})
        if method == "POST" and path == P + "/check":
            return 200, copy.deepcopy(s["check_ok"] if "USED_USD" in (body or {}).get("sutra", "") else s["check_bad"])
        if method in ("POST", "PUT") and path.startswith(P + "/boards"):
            if "USED_USD" not in (body or {}).get("sutra", ""):
                return 422, s["errors"]["unchecked"]       # re-checked on the server every time
            if method == "POST":
                bid, version = "board%03d" % (len(self.boards) + 1), 1
            else:
                bid = path.rsplit("/", 1)[1]
                if bid not in self.boards:
                    return 404, s["errors"]["unknown_board"]
                version = self.boards[bid]["version"] + 1
            self.boards[bid] = {"version": version, "sutra": body["sutra"]}
            return 200, {**s["board"], "board": bid, "version": version, "url": f"https://drishti.example/genui/boards/{bid}"}
        return 404, {"error": {"code": "DRS-404", "message": "no such route"}}
