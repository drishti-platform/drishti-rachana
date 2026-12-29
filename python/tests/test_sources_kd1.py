# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Kit data sources: ``==``/``!=`` against empty agree (SPEC 4.6) in the in-memory host and in SQL, the Postgres read-only statement,
the reserved ``headers`` claim and a read log that is never silent."""
import json
import logging
import sys

import pytest

from drishti_rachana import sources
from drishti_rachana.server import _eval
from drishti_rachana.sources.contract import DeclarationError
from test_sources_support import ANA, declaration, host_of, loopback_only, make_ledger, query, recording_driver  # noqa: F401

EVERY = {"id": "root", "desks": ["RATES", "FX", "CREDIT"]}
ROWS = [(1, "RATES", "A", "A", "1.00"), (2, "RATES", "B", "C", "2.00"), (3, "FX", "D", None, None), (4, "FX", None, None, "4.00"),
        (5, "CREDIT", None, "E", "5.00")]
NAMES = ("ID", "DESK", "INSTRUMENT", "CLIENT", "NOTIONAL")
NULL = {"lit": None}


def col(n):
    return {"col": n}


def op(name, *args):
    return {"op": name, "args": list(args)}


FILTERS = [
    op("==", col("INSTRUMENT"), NULL), op("!=", col("INSTRUMENT"), NULL), op("==", NULL, col("NOTIONAL")),
    op("!=", col("NOTIONAL"), NULL), op("==", col("INSTRUMENT"), col("CLIENT")), op("!=", col("INSTRUMENT"), col("CLIENT")),
    op("!", op("==", col("INSTRUMENT"), col("CLIENT"))), op("!", op("!=", col("INSTRUMENT"), col("CLIENT"))),
    op("==", col("INSTRUMENT"), {"lit": "A"}), op("!=", col("INSTRUMENT"), {"lit": "A"}), op("==", NULL, NULL), op("!=", NULL, NULL),
    op("<", col("NOTIONAL"), NULL),
]


@pytest.mark.parametrize("flt", FILTERS, ids=json.dumps)
def test_equality_with_empty_is_the_same_in_memory_and_in_sql(tmp_path, flt):
    doc = declaration(make_ledger(tmp_path / "l.db", rows=ROWS))
    for c in doc["tables"]["positions"]["columns"]:
        c.pop("mask", None)
    h, _ = host_of(doc)
    st, body = query(h, "positions", {"filter": flt}, EVERY)
    assert st == 200, body
    types = {"NOTIONAL": "decimal", "ID": "integer"}
    want = [r[0] for r in ROWS if _eval(flt, dict(zip(NAMES, r)), types)]
    assert [v[0] for v in body["values"]] == want


def test_empty_equals_empty_and_only_empty():
    assert _eval(op("==", NULL, NULL), {}) is True
    assert _eval(op("!=", NULL, NULL), {}) is False
    assert _eval(op("==", NULL, {"lit": "X"}), {}) is False
    assert _eval(op("!=", NULL, {"lit": "X"}), {}) is True


def test_postgres_starts_each_read_with_a_read_only_transaction(tmp_path):
    db = make_ledger(tmp_path / "l.db", text_decimal=False)
    name, calls = recording_driver("kd1_recording_driver_pg")
    module = sys.modules[name]
    real = module.connect

    def connect(database="", **kw):
        conn = real(database)
        cursor = conn.cursor

        def patched():
            cur = cursor()
            run = cur.execute

            def execute(sql, params=()):
                if sql.startswith("SET "):                      # SQLite has no SET: recorded, not run
                    calls.append((sql, tuple(params)))
                    return cur
                return run(sql, params)
            cur.execute = execute
            return cur
        conn.cursor = patched
        return conn
    module.connect = connect
    doc = declaration(db)
    doc["sources"]["ledger"] = {"kind": "sql", "driver": name, "preset": "postgres", "database": str(db),
                                "auth": {"mode": "service", "account": "app_reader"}}
    h, found = host_of(doc)
    assert not found.off, found.off
    assert calls[0][0] == "SET TRANSACTION READ ONLY"           # the shape check at load
    for _ in range(2):                                           # again on the reused connection
        calls.clear()
        assert query(h, "positions", {}, ANA)[0] == 200
        assert calls[0][0] == "SET TRANSACTION READ ONLY"
        assert not any("SESSION" in sql for sql, _ in calls)
    doc["sources"]["ledger"]["connect"] = {"autocommit": True}
    assert "autocommit" in sources.load(doc).off["positions"]


@pytest.mark.parametrize("name", ["headers", "Headers"])
def test_headers_is_not_a_claim_a_row_rule_may_read(tmp_path, name):
    db = make_ledger(tmp_path / "l.db")
    rule = {"op": "in", "args": [{"col": "DESK"}, {"caller": name}]}
    with pytest.raises(DeclarationError, match="reserved"):
        sources.load(declaration(db, **{"row-rule": rule}))
    doc = declaration(db)
    doc["unmask-claim"] = name
    with pytest.raises(DeclarationError, match="reserved"):
        sources.load(doc)


def test_a_read_is_logged_when_no_audit_is_given_or_it_fails(tmp_path, caplog):
    db = make_ledger(tmp_path / "l.db")

    def broken(line):
        raise RuntimeError("disk full")
    for audit in (None, broken):
        h, _ = host_of(declaration(db), audit=audit)
        caplog.clear()
        with caplog.at_level(logging.INFO, logger="drishti_rachana.sources"):
            assert query(h, "positions", {"filter": op("==", col("INSTRUMENT"), {"lit": "UST 10Y"})}, ANA)[0] == 200
        lines = [r.getMessage() for r in caplog.records if '"kind": "read"' in r.getMessage()]
        assert len(lines) == 1 and '"caller": "ana"' in lines[0] and "UST 10Y" not in lines[0]
