# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Rows never, limits, optional externals and the REST fake (docs/KALPANA_FIRST_HOUR.md)."""
import json
import logging
import sqlite3

import pytest

from drishti_rachana import sources
from drishti_rachana.sources import limits as L
from test_sources_support import (ANA, CANARY, RestFake, declaration, host_of, loopback_only, make_ledger, query,  # noqa: F401
                                  rest_declaration)


# -- rows never: no cell value in what the model is told, the audit, an error or the log ------------------------------------------
def _canary_ledger(path):
    rows = [(i, "RATES" if i % 2 else "FX", f"{CANARY}-instr-{i}", f"{CANARY}-client-{i}", f"{i}.25") for i in range(1, 30)]
    return make_ledger(path, rows)


def test_rows_never_leave_through_describe_audit_errors_or_log(tmp_path, caplog):
    caplog.set_level(logging.DEBUG)
    lines = []
    doc = declaration(_canary_ledger(tmp_path / "c.db"), distinct=True)
    h, found = host_of(doc, audit=lines.append)
    said = json.dumps(found.describe())
    assert CANARY not in said and "values" not in said and "sample" not in said
    everyone = {"id": "x", "desks": ["RATES", "FX"]}
    queries = [{}, {"filter": {"op": "==", "args": [{"col": "INSTRUMENT"}, {"lit": f"{CANARY}-instr-3"}]}},
               {"filter": {"op": "contains", "args": [{"col": "CLIENT"}, {"lit": CANARY}]}},
               {"filter": {"op": "+", "args": [{"col": "INSTRUMENT"}, {"lit": CANARY}]}},
               {"filter": {"op": "==", "args": [{"col": CANARY}, {"lit": 1}]}},
               {"cursor": f"{CANARY}:1"}, {"group": {"by": ["INSTRUMENT"], "values": [{"name": "n", "agg": "median", "col": "NOTIONAL"}]}},
               {"distinct": {"col": "INSTRUMENT", "search": CANARY}}]
    errors = []
    for q in queries:
        for who in (everyone, ANA, None):
            r = h.handle("POST", "/tables/positions/query", body=json.dumps(q).encode(), caller=who)
            if r.status != 200:
                errors.append(json.loads(r.body)["error"]["message"])
    assert errors
    for m in errors:
        assert "-instr-" not in m and "-client-" not in m, m
    audit = json.dumps(lines)
    assert lines and CANARY not in audit
    assert all(set(l) >= {"caller", "source", "table", "columns", "filter", "rows", "ms", "auth", "account", "result"} for l in lines)
    assert "-instr-" not in caplog.text and "-client-" not in caplog.text
    sch = h.handle("GET", "/tables/positions", caller=everyone).body.decode()
    assert CANARY not in sch and '"rows"' not in sch


def test_rest_errors_never_quote_the_answer():
    fake = RestFake()
    try:
        for path in ("/500", "/bad"):
            h, _ = host_of(rest_declaration(fake.base, path=path))
            st, doc = query(h, "quotes", {}, {"id": "a", "headers": {"Authorization": "Bearer t"}})
            assert st == 503 and CANARY not in json.dumps(doc), doc
    finally:
        fake.close()


# -- limits -------------------------------------------------------------------------------------------------------------------------
def test_a_slow_sql_read_is_rdp_limit_time(tmp_path):
    db = make_ledger(tmp_path / "ledger.db")
    slow = ("WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 100000000) "
            "SELECT ID, DESK, INSTRUMENT, CLIENT, NOTIONAL FROM POS WHERE (SELECT COUNT(*) FROM n) > 0")
    h, found = host_of(declaration(db, table=None, select=slow, limits={"queryMs": 300}))
    assert not found.off, found.off
    st, doc = query(h, "positions", {}, ANA)
    assert st == 504 and doc["error"]["code"] == "rdp.limit.time" and doc["error"].get("retry") is True
    st, doc = query(h, "positions", {}, ANA)            # the pool recovers: the interrupted connection was not kept
    assert st == 504


def test_a_slow_rest_answer_is_rdp_limit_time():
    fake = RestFake(delay=1.5)
    try:
        h, _ = host_of(rest_declaration(fake.base, path="/slow", limits={"queryMs": 400}))
        st, doc = query(h, "quotes", {}, {"id": "a", "headers": {"Authorization": "Bearer t"}})
        assert st == 504 and doc["error"]["code"] == "rdp.limit.time"
    finally:
        fake.close()


def test_an_oversized_rest_answer_is_refused_never_cut():
    fake = RestFake(big=120)
    try:
        h, _ = host_of(rest_declaration(fake.base, path="/big", limits={"rows": 100}))
        st, doc = query(h, "quotes", {"group": {"by": [], "values": [{"name": "n", "agg": "count"}]}}, {"id": "a", "headers": {"Authorization": "x"}})
        assert st == 413 and doc["error"]["code"] == "rdp.limit.rows"
        h, _ = host_of(rest_declaration(fake.base, path="/big", limits={"bytes": 2000}))
        st, doc = query(h, "quotes", {}, {"id": "a", "headers": {"Authorization": "x"}})
        assert st == 413 and doc["error"]["code"] == "rdp.limit.rows"
        h, _ = host_of(rest_declaration(fake.base, path="/big", limits={"rows": 200}))
        st, doc = query(h, "quotes", {"limit": 5}, {"id": "a", "headers": {"Authorization": "x"}})
        assert st == 200 and doc["total"] == 120 and len(doc["values"]) == 5
    finally:
        fake.close()


def test_rate_is_rdp_limit_rate_with_retry_after(tmp_path):
    h, found = host_of(declaration(make_ledger(tmp_path / "ledger.db")))
    t = [0.0]
    found.rate = L.Rate(3, clock=lambda: t[0])
    codes = [query(h, "positions", {"limit": 1}, ANA) for _ in range(4)]
    assert [c[0] for c in codes] == [200, 200, 200, 429]
    err = codes[-1][1]["error"]
    assert err["code"] == "rdp.limit.rate" and err["retryAfterMs"] > 0
    assert query(h, "positions", {"limit": 1}, {"id": "ben", "desks": ["FX"]})[0] == 200     # per caller
    t[0] += 1.0
    assert query(h, "positions", {"limit": 1}, ANA)[0] == 200


def test_page_rows_lowers_a_bigger_limit_and_groups_are_capped(tmp_path):
    db = make_ledger(tmp_path / "ledger.db")
    h, _ = host_of(declaration(db, **{"row-rule": None, "everyone": True, "limits": {"pageRows": 2, "groups": 2}}))
    st, doc = query(h, "positions", {"limit": 100}, ANA)
    assert st == 200 and len(doc["values"]) == 2 and doc["total"] == 5 and doc["next"]
    st, doc2 = query(h, "positions", {"limit": 100, "cursor": doc["next"]}, ANA)
    assert [r[0] for r in doc2["values"]] == [3, 4]
    st, doc = query(h, "positions", {"group": {"by": ["DESK"], "values": [{"name": "n", "agg": "count"}]}}, ANA)
    assert st == 413 and doc["error"]["code"] == "rdp.limit.rows"
    sch = json.loads(h.handle("GET", "/tables/positions", caller=ANA).body)
    assert sch["limits"]["pageRows"] == 2 and sch["limits"]["groups"] == 2
    assert L.TableLimits.of({"pageRows": 99999}, {}).pageRows == L.PAGE_ROWS_CEILING


# -- optional externals ----------------------------------------------------------------------------------------------------------
def test_a_missing_driver_leaves_the_host_up_with_words(tmp_path, caplog):
    caplog.set_level(logging.INFO)
    doc = declaration(make_ledger(tmp_path / "ledger.db"))
    doc["sources"]["ledger"]["driver"] = "kd1_no_such_driver"
    h, found = host_of(doc)
    assert "driver not installed" in found.off["positions"]
    assert h.handle("GET", "/tables/positions").status == 404
    assert h.handle("GET", "/").status == 200
    assert not [r for r in caplog.records if r.levelno >= logging.WARNING]


def test_an_unreachable_service_leaves_the_host_up(caplog):
    caplog.set_level(logging.INFO)
    fake = RestFake()
    base = fake.base
    fake.close()                                        # nothing listens there now
    h, found = host_of(rest_declaration(base))
    assert "quotes" in found.readers
    st, doc = query(h, "quotes", {}, {"id": "a", "headers": {"Authorization": "x"}})
    assert st == 503 and doc["error"]["code"] == "rdp.unavailable" and doc["error"]["retry"] is True
    assert not [r for r in caplog.records if r.levelno >= logging.WARNING]


def test_a_missing_database_file_or_env_variable_turns_the_table_off(tmp_path):
    doc = declaration(tmp_path / "nothing.db")
    found = sources.load(doc)
    assert "positions" in found.off
    doc = declaration(make_ledger(tmp_path / "ledger.db"))
    doc["sources"]["ledger"]["password-env"] = "KD1_NOT_SET"
    found = sources.load(doc, env={})
    assert "KD1_NOT_SET" in found.off["positions"]


def test_a_declared_column_the_database_lacks_turns_the_table_off(tmp_path):
    doc = declaration(make_ledger(tmp_path / "ledger.db"))
    doc["tables"]["positions"]["columns"].append({"name": "MISSING_COL", "type": "string"})
    found = sources.load(doc)
    assert "MISSING_COL" in found.off["positions"]


def test_secrets_are_names_of_environment_variables_only(tmp_path):
    doc = declaration(make_ledger(tmp_path / "ledger.db"))
    doc["sources"]["ledger"]["password"] = "hunter2"
    with pytest.raises(sources.DeclarationError):
        sources.load(doc)


# -- the REST fake: paging, params, GET only ----------------------------------------------------------------------------------------
def test_rest_paging_params_and_get_only():
    rows = [{"SYMBOL": f"S{i:02d}", "BID": f"{i}.5", "OWNER": "x"} for i in range(7)]
    fake = RestFake(rows=rows, page=3)
    try:
        h, _ = host_of(rest_declaration(fake.base))
        who = {"id": "a", "headers": {"Authorization": "x"}}
        st, doc = query(h, "quotes", {"sort": [{"col": "BID", "dir": "desc"}], "limit": 2}, who)
        assert st == 200 and doc["total"] == 7 and [r[0] for r in doc["values"]] == ["S06", "S05"]
        assert [s["query"].get("from") for s in fake.seen[-3:]] == [None, "3", "6"]
        st, doc = query(h, "quotes", {"filter": {"op": "&&", "args": [{"op": "==", "args": [{"col": "SYMBOL"}, {"lit": "S03"}]},
                                                                       {"op": ">", "args": [{"col": "BID"}, {"lit": "1", "type": "decimal"}]}]}}, who)
        assert st == 200 and doc["total"] == 1 and fake.seen[-1]["query"] == {"symbol": "S03"}
        assert {s["method"] for s in fake.seen} == {"GET"}
        st, doc = query(h, "quotes", {"group": {"by": [], "values": [{"name": "s", "agg": "sum", "col": "BID"}]}}, who)
        assert st == 200 and doc["values"] == [["24.5"]]
    finally:
        fake.close()


def test_sqlite_decimal_digits_are_kept(tmp_path):
    db = make_ledger(tmp_path / "ledger.db", text_decimal=False)          # NUMERIC affinity: 100.10 is held as the real 100.1
    h, _ = host_of(declaration(db, **{"row-rule": None, "everyone": True}))
    st, doc = query(h, "positions", {"columns": ["ID", "NOTIONAL"], "sort": [{"col": "ID"}]}, ANA)
    assert [r[1] for r in doc["values"]] == ["100.10", "20.05", "3.30", None, "7.00"]
    st, doc = query(h, "positions", {"group": {"by": ["DESK"], "values": [{"name": "s", "agg": "sum", "col": "NOTIONAL"},
                                                                           {"name": "lo", "agg": "min", "col": "NOTIONAL"}]},
                                     "sort": [{"col": "DESK"}]}, ANA)
    assert doc["values"] == [["CREDIT", "0", None], ["FX", "10.30", "3.30"], ["RATES", "120.15", "20.05"]]
    con = sqlite3.connect(db)
    con.close()
