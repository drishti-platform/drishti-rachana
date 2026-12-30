# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Injection (docs/KALPANA_FIRST_HOUR.md): hostile values, column names and filter trees. Values reach the driver only as bound parameters
(a recording driver asserts it); identifiers come only from the declaration; a tree the source cannot answer is refused, never guessed."""
import json
import sqlite3

import pytest

from test_sources_support import declaration, host_of, loopback_only, make_ledger, query, recording_driver  # noqa: F401

EVERY = {"id": "x", "desks": ["RATES", "FX", "CREDIT"]}
HOSTILE = ["'; DROP TABLE POS; --", "\" OR 1=1 --", "%", "_", "!", "\\", "a'b", "UST 10Y' OR '1'='1", "\u0000", "\u202eRTL", "x" * 5000,
           "1; SELECT 1", "*/ OR 1=1 /*", "$1", ":p1", "?", "%s", "%(p1)s"]


@pytest.fixture
def h(tmp_path):
    host, _ = host_of(declaration(make_ledger(tmp_path / "ledger.db")))
    yield host


@pytest.mark.parametrize("value", HOSTILE)
def test_hostile_values_are_only_values(h, value, tmp_path):
    for op in ("==", "!=", "contains", "starts_with", "ends_with", "<"):
        st, doc = query(h, "positions", {"filter": {"op": op, "args": [{"col": "INSTRUMENT"}, {"lit": value}]}}, EVERY)
        if "\x00" in value and op in ("contains", "starts_with", "ends_with"):
            assert st == 422 and doc["error"]["code"] == "rdp.query.unsupported"       # refused, never answered wrong
            continue
        assert st == 200, doc
        expected = {"==": 0, "!=": 5, "contains": 0, "starts_with": 0, "ends_with": 0}.get(op)
        if expected is not None:
            assert doc["total"] == expected, (op, value)
    st, doc = query(h, "positions", {"filter": {"op": "in", "args": [{"col": "DESK"}, {"list": [{"lit": value}, {"lit": "FX"}]}]}}, EVERY)
    assert st == 200 and doc["total"] == 2
    st, doc = query(h, "positions", {"group": {"by": ["DESK"], "values": [{"name": "n", "agg": "count"}]}}, EVERY)
    assert st == 200 and doc["total"] == 3            # the table is whole


def test_like_wildcards_are_literal(h):
    st, doc = query(h, "positions", {"filter": {"op": "contains", "args": [{"col": "INSTRUMENT"}, {"lit": "%"}]}}, EVERY)
    assert doc["total"] == 0
    st, doc = query(h, "positions", {"filter": {"op": "contains", "args": [{"col": "INSTRUMENT"}, {"lit": "ust 1"}]}}, EVERY)
    assert doc["total"] == 1                        # contains ignores case, as the in-memory host


@pytest.mark.parametrize("name", ["DESK\" OR 1=1 --", "POS.DESK", "desk", "*", "1", "CLIENT;", "", "ID) UNION SELECT 1 --"])
def test_hostile_column_names_do_not_exist(h, name):
    for q in ({"columns": [name]}, {"filter": {"op": "==", "args": [{"col": name}, {"lit": 1}]}}, {"sort": [{"col": name}]},
              {"group": {"by": [name], "values": [{"name": "n", "agg": "count"}]}}):
        st, doc = query(h, "positions", q, EVERY)
        assert st in (422, 403), (q, doc)
        assert doc["error"]["code"] in ("rdp.column.unknown", "rdp.query.unsupported", "rdp.query.invalid"), doc


@pytest.mark.parametrize("tree,code", [
    ({"op": "drop", "args": [{"col": "DESK"}]}, "rdp.query.invalid"),
    ({"op": "+", "args": [{"col": "ID"}, {"lit": 1}]}, "rdp.query.invalid"),
    ({"op": "==", "args": [{"col": "DESK"}, {"col": "INSTRUMENT", "raw": "1=1"}]}, None),
    ({"op": "in", "args": [{"col": "DESK"}, {"list": [{"lit": i} for i in range(10001)]}]}, "rdp.query.invalid"),
    ({"op": "contains", "args": [{"col": "ID"}, {"lit": "1"}]}, "rdp.query.unsupported"),
    ({"op": "==", "args": [{"col": "DESK.x"}, {"lit": "1"}]}, "rdp.query.unsupported"),
    ({"sql": "1=1"}, None),
])
def test_hostile_filter_trees_are_refused_or_answered_exactly(h, tree, code):
    deep = tree
    st, doc = query(h, "positions", {"filter": deep}, EVERY)
    if code is None:
        assert st in (200, 422), doc
        if st == 200:
            assert doc["total"] in (0, 5)
    else:
        assert doc["error"]["code"] == code, doc


def test_a_deep_tree_is_refused(h):
    tree = {"op": "==", "args": [{"col": "DESK"}, {"lit": "FX"}]}
    for _ in range(40):
        tree = {"op": "!", "args": [tree]}
    st, doc = query(h, "positions", {"filter": tree}, EVERY)
    assert st == 422 and doc["error"]["code"] == "rdp.query.invalid"


def test_only_bound_parameters_reach_the_driver(tmp_path):
    db = make_ledger(tmp_path / "ledger.db", text_decimal=False)
    name, calls = recording_driver()
    doc = declaration(db)
    doc["sources"]["ledger"] = {"kind": "sql", "driver": name, "preset": "postgres", "read-only-sql": "", "database": str(db),
                                "auth": {"mode": "service", "account": "app_reader"}}
    h, found = host_of(doc)
    assert not found.off, found.off
    values = ["'; DROP TABLE POS; --", "Harbor Mutual", "UST 10Y", "zz-unique-literal"]
    calls.clear()
    for v in values:
        for op in ("==", "!=", "contains", "starts_with", "<"):
            st, body = query(h, "positions", {"filter": {"op": op, "args": [{"col": "INSTRUMENT"}, {"lit": v}]},
                                              "sort": [{"col": "NOTIONAL", "dir": "desc"}], "limit": 3, "offset": 1}, EVERY)
            assert st == 200, body
    st, body = query(h, "positions", {"filter": {"op": "in", "args": [{"col": "DESK"}, {"list": [{"lit": "zz-in-1"}, {"lit": "zz-in-2"}]}]},
                                      "group": {"by": ["DESK"], "values": [{"name": "s", "agg": "sum", "col": "NOTIONAL"}], "totals": True}}, EVERY)
    assert st == 200, body
    assert calls
    every_param = [p for _, ps in calls for p in ps]
    for sql, _ in calls:
        for v in values + ["zz-in-1", "zz-in-2", "RATES", "FX", "CREDIT", "Harbor"]:
            assert v not in sql, (v, sql)
        assert "DROP" not in sql.upper().replace("DROP TABLE", "DROP") or "DROP" not in sql
    for v in values:
        assert any(v in str(p) for p in every_param), v
    assert all(p in every_param for p in ("RATES", "FX", "CREDIT"))          # the row rule's claims are parameters too
    con = sqlite3.connect(db)
    assert con.execute("SELECT COUNT(*) FROM POS").fetchone()[0] == 5
    con.close()


def test_a_masked_column_is_never_read_for_a_reader_who_may_not_see_it(tmp_path):
    db = make_ledger(tmp_path / "ledger.db", text_decimal=False)
    name, calls = recording_driver("kd1_recording_driver_mask")
    doc = declaration(db)
    doc["sources"]["ledger"] = {"kind": "sql", "driver": name, "preset": "postgres", "read-only-sql": "", "database": str(db),
                                "auth": {"mode": "service", "account": "app_reader"}}
    h, _ = host_of(doc)
    calls.clear()
    st, body = query(h, "positions", {}, {"id": "ana", "desks": ["RATES"]})
    assert st == 200 and body["values"][0][3] == {"$masked": True, "reason": "pii"}
    assert all('"CLIENT"' not in sql for sql, _ in calls), calls
    assert all("SELECT *" not in sql for sql, _ in calls)
    json.dumps(body)
