# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Read only (docs/KALPANA_FIRST_HOUR.md): every write verb is 405, the source's own connection refuses a write, an author's select that
is not one plain SELECT is refused at load, `can` never holds write and the code has no commit."""
import json
import re
import sqlite3
from pathlib import Path

import pytest

from drishti_rachana import sources
from drishti_rachana.sources.contract import DeclarationError
from test_sources_support import ANA, declaration, host_of, loopback_only, make_ledger  # noqa: F401

SRC = Path(__file__).resolve().parents[1] / "src" / "drishti_rachana" / "sources"


@pytest.fixture
def ledger(tmp_path):
    return make_ledger(tmp_path / "ledger.db")


def test_every_write_verb_is_405(ledger):
    h, _ = host_of(declaration(ledger))
    for method, path in (("POST", "/tables/positions/write"), ("PUT", "/tables/positions/rows"), ("PATCH", "/tables/positions/rows"),
                         ("DELETE", "/tables/positions/rows"), ("PUT", "/tables/positions"), ("DELETE", "/tables/positions")):
        r = h.handle(method, path, body=b'{"id": "c1", "op": "remove", "key": [1]}', caller=ANA)
        assert r.status == 405, (method, path)
        assert json.loads(r.body)["error"]["code"] == "rdp.write.unsupported"
    con = sqlite3.connect(ledger)
    assert con.execute("SELECT COUNT(*) FROM POS").fetchone()[0] == 5
    con.close()


def test_can_never_holds_write(ledger):
    h, _ = host_of(declaration(ledger, distinct=True))
    sch = json.loads(h.handle("GET", "/tables/positions", caller=ANA).body)
    assert "write" not in sch["can"] and "changes" not in sch["can"]
    listed = json.loads(h.handle("GET", "/tables", caller=ANA).body)["tables"]
    assert all("write" not in t["can"] for t in listed)


def test_the_sources_own_connection_refuses_a_write(ledger):
    found = sources.load(declaration(ledger))
    eng = found.engines["ledger"]
    conn = eng.acquire(1000)
    try:
        with pytest.raises(sqlite3.OperationalError):
            conn.execute("INSERT INTO POS VALUES (9, 'X', 'Y', 'Z', '1')")
        with pytest.raises(sqlite3.OperationalError):
            conn.execute("DROP TABLE POS")
    finally:
        eng.release(conn, False)
    assert eng.read_only_state() == "enforced by the session"


@pytest.mark.parametrize("select", [
    "SELECT * FROM POS; DROP TABLE POS",
    "SELECT * FROM POS;",
    "DELETE FROM POS",
    "UPDATE POS SET DESK = 'X'",
    "INSERT INTO POS VALUES (9, 'a', 'b', 'c', '1')",
    "DROP TABLE POS",
    "CREATE TABLE X (A INT)",
    "SELECT * FROM POS -- a comment",
    "SELECT * /* x */ FROM POS",
    "WITH x AS (DELETE FROM POS RETURNING *) SELECT * FROM x",
    "PRAGMA writable_schema = 1",
    "ATTACH DATABASE 'x.db' AS x",
    "",
])
def test_a_select_that_is_not_one_plain_select_is_refused_at_load(ledger, select):
    with pytest.raises(DeclarationError):
        sources.load(declaration(ledger, table=None, select=select))


def test_a_plain_select_is_wrapped_and_read(ledger):
    h, _ = host_of(declaration(ledger, table=None, select="SELECT ID, DESK, INSTRUMENT, CLIENT, NOTIONAL FROM POS WHERE ID < 5"))
    r = h.handle("GET", "/tables/positions/rows", caller={"id": "x", "desks": ["RATES", "FX", "CREDIT"]})
    assert json.loads(r.body)["total"] == 4


def test_no_commit_and_no_method_setting_in_the_code():
    text = "\n".join(p.read_text(encoding="utf-8") for p in SRC.glob("*.py"))
    assert not re.search(r"\.commit\(", text)
    assert 'method="GET"' in (SRC / "rest.py").read_text(encoding="utf-8")
    assert not re.search(r"method=(?!\"GET\")", (SRC / "rest.py").read_text(encoding="utf-8"))
