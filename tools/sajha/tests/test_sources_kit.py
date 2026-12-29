# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The Kit's loader of reference data sources (drishti_rachana_genui.sources, setting data_sources): describe_data answers the tables of
kalpana-data.yaml from the file (names and shapes, never rows), every read is one audit line without a value, and backend drishti
refuses a sources file at start."""
import json
import socket
import sqlite3

import pytest

from drishti_rachana.server import DataHost
from drishti_rachana_genui import audit, rows, sources
from drishti_rachana_genui.backends import standalone
from drishti_rachana_genui.settings import Settings

CANARY = "CANARY-kit-51c2"


@pytest.fixture(autouse=True)
def loopback_only(monkeypatch):
    real = socket.socket.connect

    def connect(self, address):
        host = address[0] if isinstance(address, tuple) else address
        if isinstance(host, str) and host not in ("127.0.0.1", "::1", "localhost"):
            raise AssertionError(f"a test tried to reach {host}")
        return real(self, address)
    monkeypatch.setattr(socket.socket, "connect", connect)


@pytest.fixture
def data_file(tmp_path, kit):
    db = tmp_path / "ledger.db"
    con = sqlite3.connect(db)
    con.execute("CREATE TABLE POS (ID INTEGER PRIMARY KEY, DESK TEXT, CLIENT TEXT, NOTIONAL TEXT)")
    con.executemany("INSERT INTO POS VALUES (?, ?, ?, ?)", [(1, "RATES", CANARY, "10.50"), (2, "FX", CANARY, "2.25")])
    con.commit()
    con.close()
    f = tmp_path / "kalpana-data.yaml"
    f.write_text(f"""
masks: {{ pii: client names are for the client-data team }}
sources:
  ledger: {{ kind: sql, driver: sqlite3, database: {db.name}, auth: {{ mode: service, account: app_reader }} }}
tables:
  positions:
    source: ledger
    table: POS
    key: [ID]
    title: Positions
    in_words: One row per open position.
    row-rule: {{ op: in, args: [ {{ col: DESK }}, {{ caller: desks }} ] }}
    columns:
      - {{ name: ID, type: integer }}
      - {{ name: DESK, type: string }}
      - {{ name: CLIENT, type: string, mask: pii }}
      - {{ name: NOTIONAL, type: decimal, scale: 2, unit: USD }}
  broken:
    source: ledger
    table: POS
    everyone: true
    columns: [ {{ name: NOT_THERE, type: string }} ]
""", encoding="utf-8")
    yield f
    sources.reset()


def test_describe_data_answers_from_the_file_without_rows(data_file, kit, tools):
    kit.data_sources = str(data_file)
    out = tools["describe_data"].execute({"query": "positions"})
    t = next(x for x in out["tables"] if x["name"] == "positions")
    assert t["title"] == "Positions" and t["in-words"] == "One row per open position."
    assert [c["name"] for c in t["columns"]] == ["ID", "DESK", "CLIENT", "NOTIONAL"]
    assert next(c for c in t["columns"] if c["name"] == "CLIENT")["masked"] is True
    assert next(c for c in t["columns"] if c["name"] == "NOTIONAL")["unit"] == "USD"
    assert t["key"] == ["ID"] and "write" not in t["can"] and t["limits"]["pageRows"] == 1000
    assert t["source"]["table"] == "positions" and t["source"]["protocol"].endswith("/data")
    assert CANARY not in json.dumps(out) and "sample-row" not in t
    assert "broken" not in [x["name"] for x in tools["describe_data"].execute({})["tables"]]
    assert "NOT_THERE" in sources.status()["off"]["broken"]


def test_the_source_is_one_publish_ui_accepts(data_file, kit):
    found = sources.install(path=str(data_file))
    entry = standalone._TABLES["positions"]
    got = rows.resolve("positions", entry["source"])          # the origin is on the allow-list now
    assert got["table"] == "positions" and "rows" not in got
    assert "positions" in found.readers


def test_every_read_is_one_audit_line_without_a_value(data_file, kit):
    events = []
    audit.add_hook(events.append)
    try:
        host = DataHost("/data")
        sources.install(host, "http://127.0.0.1:9/data", str(data_file))
        r = host.handle("POST", "/tables/positions/query", body=json.dumps({"filter": {"op": "==", "args": [{"col": "DESK"}, {"lit": "RATES"}]}}).encode(),
                        caller={"id": "ana", "desks": ["RATES", "FX"], "unmask": ["pii"]})
        assert r.status == 200 and json.loads(r.body)["total"] == 1 and CANARY in r.body.decode()      # the reader may see it ...
    finally:
        audit.remove_hook(events.append)
    reads = [e for e in events if e["event"] == "rachana.genui.read"]
    assert len(reads) == 1
    e = reads[0]
    assert e["caller"] == "ana" and e["table"] == "positions" and e["source"] == "ledger" and e["rows"] == 1 and e["result"] == "ok"
    assert e["filter"] == {"op": "==", "args": [{"col": "DESK"}, "?"]} and e["account"] == "app_reader"
    text = json.dumps(events) + open(kit.audit_file, encoding="utf-8").read()
    assert CANARY not in text and "RATES" not in text                       # ... the log never holds it, nor the filter's literal


def test_backend_drishti_refuses_a_sources_file_by_name():
    with pytest.raises(ValueError, match="data_sources"):
        Settings.load({"RACHANA_GENUI_BACKEND": "drishti", "RACHANA_GENUI_DATA_SOURCES": "kalpana-data.yaml"})
    assert Settings.load({"RACHANA_GENUI_DATA_SOURCES": "kalpana-data.yaml"}).data_sources == "kalpana-data.yaml"


def test_no_file_no_change(kit, tools):
    assert sources.ensure() is None
    tools["describe_data"].execute({})
    assert sources.status() == {"on": [], "off": {}}
