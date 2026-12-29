# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Shared pieces of the Kit data-source tests (test_sources_*.py): a SQLite ledger, a declaration, a REST fake on loopback, a
recording DB-API driver and the guard that refuses any connection that is not loopback. No external service is ever used."""
import json
import socket
import sqlite3
import sys
import threading
import time
import types
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlsplit

import pytest

from drishti_rachana import sources
from drishti_rachana.server import DataHost

CANARY = "CANARY-7f3a9c"

ROWS = [
    (1, "RATES", "UST 10Y", "Harbor Mutual", "100.10"),
    (2, "RATES", "UST 2Y", "Pine Street", "20.05"),
    (3, "FX", "EURUSD", "Elm Capital", "3.30"),
    (4, "CREDIT", "ACME CDS", None, None),
    (5, "FX", "GBPUSD", "Cedar Trading", "7.00"),
]
COLUMNS = [{"name": "ID", "type": "integer"}, {"name": "DESK", "type": "string"}, {"name": "INSTRUMENT", "type": "string"},
           {"name": "CLIENT", "type": "string", "mask": "pii"}, {"name": "NOTIONAL", "type": "decimal", "scale": 2}]
ANA = {"id": "ana", "desks": ["RATES"]}
BEN = {"id": "ben", "desks": ["FX", "CREDIT"], "unmask": ["pii"]}


def refuse_non_loopback(monkeypatch):
    """Any connection to an address that is not loopback fails the test at once."""
    real = socket.socket.connect

    def connect(self, address):
        host = address[0] if isinstance(address, tuple) else address
        if isinstance(host, str) and host not in ("127.0.0.1", "::1", "localhost"):
            raise AssertionError(f"a test tried to reach {host}: only loopback is allowed")
        return real(self, address)
    monkeypatch.setattr(socket.socket, "connect", connect)


@pytest.fixture(autouse=True)
def loopback_only(monkeypatch):
    refuse_non_loopback(monkeypatch)


def make_ledger(path, rows=ROWS, text_decimal=True):
    con = sqlite3.connect(path)
    con.execute(f"CREATE TABLE POS (ID INTEGER PRIMARY KEY, DESK TEXT, INSTRUMENT TEXT, CLIENT TEXT, NOTIONAL {'TEXT' if text_decimal else 'DECIMAL(18,2)'})")
    con.executemany("INSERT INTO POS VALUES (?, ?, ?, ?, ?)", rows)
    con.commit()
    con.close()
    return path


def declaration(db, **table):
    t = {"source": "ledger", "table": "POS", "key": ["ID"], "title": "Positions", "in_words": "One row per position.",
         "row-rule": {"op": "in", "args": [{"col": "DESK"}, {"caller": "desks"}]}, "columns": [dict(c) for c in COLUMNS]}
    t.update(table)
    t = {k: v for k, v in t.items() if v is not None}
    return {"masks": {"pii": "client names: the client-data team only"},
            "sources": {"ledger": {"kind": "sql", "driver": "sqlite3", "database": str(db), "auth": {"mode": "service", "account": "app_reader"}}},
            "tables": {"positions": t}}


def host_of(doc, audit=None, env=None):
    from drishti_rachana.sources.limits import Rate
    found = sources.load(doc, audit=audit, env=env)
    found.rate = Rate(0)                     # off: these tests read fast on purpose (test_sources_limits checks the rate)
    h = DataHost("/d")
    found.install(h)
    return h, found


def query(h, table, q, caller):
    r = h.handle("POST", f"/tables/{table}/query", body=json.dumps(q).encode(), caller=caller)
    return r.status, json.loads(r.body)


# -- a REST fake: http.server in a thread on loopback, port 0 ----------------------------------------------------------------------
class RestFake:
    """Paths: /items (rows under data.items, ?symbol= filters, pages of `page` rows with next), /slow, /big, /bad, /401, /500,
    /away (a next link to another origin). Records every request's method, path, query and headers."""

    def __init__(self, rows=None, page=0, delay=0.0, big=0):
        self.rows = rows if rows is not None else [{"SYMBOL": "EURUSD", "BID": "1.0412", "OWNER": CANARY},
                                                   {"SYMBOL": "GBPUSD", "BID": "1.2533", "OWNER": "x"}]
        self.page, self.delay, self.big = page, delay, big
        self.seen: list = []
        outer = self

        class H(BaseHTTPRequestHandler):
            def log_message(self, *a):
                pass

            def _send(self, status, body, ctype="application/json"):
                self.send_response(status)
                self.send_header("Content-Type", ctype)
                self.send_header("Content-Length", str(len(body)))
                self.end_headers()
                self.wfile.write(body)

            def _any(self):
                u = urlsplit(self.path)
                q = {k: v[0] for k, v in parse_qs(u.query).items()}
                outer.seen.append({"method": self.command, "path": u.path, "query": q, "headers": dict(self.headers)})
                if self.command != "GET":
                    return self._send(405, b"{}")
                if u.path == "/api/401":
                    return self._send(401, b'{"error": "who"}')
                if u.path == "/api/500":
                    return self._send(500, b'{"error": "' + CANARY.encode() + b'"}')
                if u.path == "/api/bad":
                    return self._send(200, b"<html>" + CANARY.encode())
                if u.path == "/api/slow":
                    time.sleep(outer.delay)
                if u.path == "/api/big":
                    rows = [{"SYMBOL": f"S{i}", "BID": "1", "OWNER": "x"} for i in range(outer.big)]
                    return self._send(200, json.dumps({"data": {"items": rows}}).encode())
                if u.path == "/api/away":
                    return self._send(200, json.dumps({"data": {"items": outer.rows}, "next": "http://127.0.0.2:9/api/items"}).encode())
                rows = [r for r in outer.rows if not q.get("symbol") or r["SYMBOL"] == q["symbol"]]
                start = int(q.get("from", 0))
                doc: dict = {"data": {"items": rows}}
                if outer.page:
                    doc["data"]["items"] = rows[start:start + outer.page]
                    if start + outer.page < len(rows):
                        doc["next"] = f"/api/items?from={start + outer.page}"
                return self._send(200, json.dumps(doc).encode())

            do_GET = do_POST = do_PUT = do_DELETE = _any

        self.httpd = ThreadingHTTPServer(("127.0.0.1", 0), H)
        self.httpd.daemon_threads = True
        threading.Thread(target=self.httpd.serve_forever, daemon=True).start()

    @property
    def base(self):
        return f"http://127.0.0.1:{self.httpd.server_address[1]}/api"

    def close(self):
        self.httpd.shutdown()
        self.httpd.server_close()


def rest_declaration(base, path="/items", mode="caller", **table):
    t = {"source": "pricing", "get": path, "rows-at": "data.items", "next-at": "next", "params": {"SYMBOL": "symbol"}, "key": ["SYMBOL"],
         "title": "Quotes", "columns": [{"name": "SYMBOL", "type": "string"}, {"name": "BID", "type": "decimal"},
                                        {"name": "OWNER", "type": "string", "mask": "pii"}]}
    t.update(table)
    t = {k: v for k, v in t.items() if v is not None}
    src = {"kind": "rest", "base-url": base, "timeout-ms": 2000}
    src["auth"] = {"mode": "caller", "forward": ["Authorization"]} if mode == "caller" else {"mode": "service", "account": "svc"}
    return {"sources": {"pricing": src}, "tables": {"quotes": t}}


# -- a recording DB-API driver: sqlite3 underneath, every (statement, parameters) recorded -----------------------------------------
def recording_driver(name="kd1_recording_driver"):
    calls: list = []
    mod = types.ModuleType(name)
    mod.paramstyle = "qmark"
    mod.apilevel = "2.0"
    mod.Error = sqlite3.Error

    class Cursor:
        def __init__(self, cur):
            self.cur = cur

        def execute(self, sql, params=()):
            calls.append((sql, tuple(params)))
            self.cur.execute(sql, params)
            return self

        @property
        def description(self):
            return self.cur.description

        def fetchall(self):
            return self.cur.fetchall()

        def close(self):
            self.cur.close()

    class Conn:
        def __init__(self, con):
            self.con = con

        def cursor(self):
            return Cursor(self.con.cursor())

        def rollback(self):
            self.con.rollback()

        def close(self):
            self.con.close()

        def interrupt(self):
            self.con.interrupt()

    def connect(database="", **kw):
        return Conn(sqlite3.connect(database, check_same_thread=False))
    mod.connect = connect
    sys.modules[name] = mod
    return name, calls
