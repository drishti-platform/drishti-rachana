# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""A fake Drishti server for the GenUI endpoint set: answers the recorded shapes of drishti_shapes.json over HTTP (stdlib only), checks
the Bearer token, keeps boards in memory and records every request. The Drishti backend's contract tests run against it; the GD lanes
reuse the JSON file as the shapes their controllers must serve."""
from __future__ import annotations

import copy
import hashlib
import json
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

SHAPES = json.loads((Path(__file__).with_name("drishti_shapes.json")).read_text(encoding="utf-8"))
P = "/api/v1/genui"
R = "/rdp/v1"                      # Drishti's Data Protocol base, as the fake serves it (the link map of PROTOCOL 4.1 lives at R + "/links")
LIMITED_TOKEN = "limited-token"    # a reader who may open trades only: every other kind is absent from its map
LINK_KINDS = {"trade": {"address": "{base}/v/trade/{id}", "title": "Trade"},
              "counterparty": {"address": "{base}/v/counterparty/{id}", "title": "Counterparty"},
              "desk": {"address": "{base}/v/desk/{id}", "title": "Desk"}}
RDP_LIMIT_USE = {"name": "limit_use", "key": ["LIMIT_NAME"], "can": ["page"], "columns": [
    {"name": "LIMIT_NAME", "type": "string", "ref": {"kind": "desk"}}, {"name": "USED_USD", "type": "number"},
    {"name": "TRADE_ID", "type": "string", "ref": {"kind": "trade"}}]}


def link_map(base, token):
    """The link map of a reader (PROTOCOL 4.1): kinds this reader may open only; version = hash of the content (also the ETag)."""
    raw = {"base": base, "signIn": {"how": "page"},
           "kinds": {k: v for k, v in LINK_KINDS.items() if token != LIMITED_TOKEN or k == "trade"}}
    version = hashlib.sha256(json.dumps(raw, sort_keys=True, separators=(",", ":")).encode()).hexdigest()[:16]
    return {"links": 1, "version": version, **raw}


class FakeDrishti:
    def __init__(self):
        self.requests: list[dict] = []
        self.boards: dict[str, dict] = {}
        self.query = ""                     # the query string of the request being routed
        self.token = ""                     # the token of the request being routed (the GenUI tables are per reader too)
        self.redirect_to = ""               # answer every request with a 302 to this URL
        self.link_pattern = ""              # set: every kind of the link map opens at this address template (a host that moved its pages)
        self.plain_errors = False           # answer refusals as {"error": "<text>"}, as a sign-in filter or a proxy does
        fake = self

        class H(BaseHTTPRequestHandler):
            def log_message(self, *a):  # quiet
                pass

            def _send(self, code, body, headers=None):
                data = b"" if code == 304 else json.dumps(body).encode()
                self.send_response(code)
                self.send_header("Content-Type", "application/json")
                for k, v in (headers or {}).items():
                    self.send_header(k, v)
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
                if self.headers.get("Authorization") not in ("Bearer " + SHAPES["token"], "Bearer " + LIMITED_TOKEN):
                    return self._send(401, {"error": "Unauthorized"} if fake.plain_errors else SHAPES["errors"]["unauthorised"])
                if path.startswith(R):
                    return self._send(*fake.rdp(method, path[len(R):] or "/", self.headers))
                fake.token = (self.headers.get("Authorization") or "")[len("Bearer "):]
                fake.query = self.path.partition("?")[2]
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

    def rdp(self, method, rel, headers):
        """Drishti's Data Protocol surface as far as the link map needs it: the base document, one table's schema (with column `ref`) and
        GET {R}/links with ETag and If-None-Match (304); `map_version` set by a test moves the map (every kind's address changes)."""
        base = "http://" + headers.get("Host", "")
        token = (headers.get("Authorization") or "")[len("Bearer "):]
        if method != "GET":
            return 405, {"error": {"code": "rdp.query.unsupported", "message": "read only"}}, {}
        if rel == "/":
            return 200, {"protocol": "rdp", "v": 1, "tables": R + "/tables", "changes": R + "/changes", "links": R + "/links"}, {}
        if rel == "/tables/limit_use":
            doc = copy.deepcopy(RDP_LIMIT_USE)
            if token == LIMITED_TOKEN:
                doc["columns"][0].pop("ref")           # the schema agrees with the map: no ref for a kind this reader may not open
            return 200, doc, {}
        if rel == "/links":
            doc = link_map(base, token)
            if self.link_pattern:
                for k in doc["kinds"]:
                    doc["kinds"][k]["address"] = self.link_pattern.replace("{kind}", k)
                doc["version"] = hashlib.sha256(json.dumps(doc["kinds"], sort_keys=True).encode()).hexdigest()[:16]
            tag = '"' + doc["version"] + '"'
            out = {"ETag": tag, "Cache-Control": "private, max-age=300"}
            if headers.get("If-None-Match") == tag:
                return 304, None, out
            return 200, doc, out
        return 404, {"error": {"code": "rdp.table.unknown", "message": "no such resource"}}, {}

    def for_reader(self, doc):
        """The tables of this reader: a `ref` of a kind this reader may not open is left off (the schema agrees with the link map)."""
        doc = copy.deepcopy(doc)
        if self.token == LIMITED_TOKEN:
            for t in doc["tables"]:
                for c in t["columns"]:
                    if c.get("ref", {}).get("kind") != "trade":
                        c.pop("ref", None)
        return doc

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
            return 200, self.for_reader({"tables": s["tables"]["tables"], "more": False})
        if method == "GET" and path.startswith(P + "/tables/"):
            name = path.rsplit("/", 1)[1]
            hit = self.for_reader({"tables": [t for t in s["tables"]["tables"] if t["name"] == name]})["tables"]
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
