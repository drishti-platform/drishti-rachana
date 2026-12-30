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
from test_sources_support import (ANA, RestFake, declaration, host_of, loopback_only, make_ledger, query, recording_driver,  # noqa: F401
                                  rest_declaration)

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


@pytest.mark.parametrize("flt", [op(n, col("INSTRUMENT"), {"lit": v}) for n in ("starts_with", "ends_with", "contains")
                                 for v in ("", "N", "None", "e", None)] + [op("!", op("starts_with", col("INSTRUMENT"), {"lit": ""}))],
                         ids=json.dumps)
def test_an_empty_cell_is_never_matched_in_memory_or_in_sql(tmp_path, flt):
    doc = declaration(make_ledger(tmp_path / "l.db", rows=ROWS))
    h, _ = host_of(doc)
    st, body = query(h, "positions", {"filter": flt}, EVERY)
    assert st == 200, body
    want = [r[0] for r in ROWS if _eval(flt, dict(zip(NAMES, r)), {})]
    assert [v[0] for v in body["values"]] == want
    if flt["op"] != "!":
        assert not {4, 5} & set(want)                            # rows 4 and 5 hold no instrument


@pytest.mark.parametrize("name", ["starts_with", "ends_with"])
def test_a_rest_row_rule_never_matches_an_empty_cell(name):
    fake = RestFake(rows=[{"SYMBOL": "None", "BID": "1", "OWNER": "x"}, {"SYMBOL": None, "BID": "2", "OWNER": "x"}])
    try:
        rule = op(name, col("SYMBOL"), {"lit": "None"})
        h, _ = host_of(rest_declaration(fake.base, mode="service", **{"row-rule": rule}))
        st, body = query(h, "quotes", {}, ANA)
        assert st == 200 and len(body["values"]) == 1, body
    finally:
        fake.close()


def test_the_byte_limit_holds_across_pages():
    fake = RestFake(page=1)
    try:
        doc = rest_declaration(fake.base, mode="service", everyone=True, limits={"bytes": 100})
        h, _ = host_of(doc)
        st, body = query(h, "quotes", {}, ANA)
        assert body["error"]["code"] == "rdp.limit.rows", body
    finally:
        fake.close()


@pytest.mark.parametrize("where,key,value", [
    ("headers", "Authorization", "Bearer abc123"), ("headers", "Cookie", "sid=abc123"), (None, "proxy", "http://u:abc123@proxy:8080"),
    (None, "proxy", "u:abc123@proxy:8080"), (None, "base-url", "https://u:abc123@host/api"),
])
def test_a_secret_in_a_rest_source_is_refused_without_repeating_it(where, key, value):
    doc = rest_declaration("http://127.0.0.1:9/api", mode="service", everyone=True)
    src = doc["sources"]["pricing"]
    src.update({where: {key: value}} if where else {key: value})
    with pytest.raises(DeclarationError) as e:
        sources.load(doc)
    assert "abc123" not in str(e.value)


@pytest.mark.parametrize("dsn", ["host=db user=u password=abc123", "postgresql://u:abc123@db/x", "scott/abc123@db:1521/svc",
                                 "Driver=x;Server=db;PWD=abc123"])
def test_a_password_in_a_connect_string_is_refused(tmp_path, dsn):
    doc = declaration(make_ledger(tmp_path / "l.db"))
    doc["sources"]["ledger"]["connect"] = {"dsn": dsn}
    with pytest.raises(DeclarationError) as e:
        sources.load(doc)
    assert "abc123" not in str(e.value)
