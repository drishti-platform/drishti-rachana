# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Whose rights (docs/KALPANA_FIRST_HOUR.md): two callers see different rows; an unseen row is answered as a missing one (PROTOCOL 9.1);
a service-account table without a row rule does not load (K3); masks per reader; a forwarded header goes only to the declared origin."""
import json

import pytest

from drishti_rachana import sources
from drishti_rachana.sources import contract
from test_sources_support import (ANA, BEN, RestFake, declaration, host_of, loopback_only, make_ledger, query,  # noqa: F401
                                  rest_declaration)


@pytest.fixture
def h(tmp_path):
    host, _ = host_of(declaration(make_ledger(tmp_path / "ledger.db")))
    return host


def test_two_callers_see_different_rows(h):
    _, a = query(h, "positions", {"columns": ["ID", "DESK"]}, ANA)
    _, b = query(h, "positions", {"columns": ["ID", "DESK"]}, BEN)
    assert [r[1] for r in a["values"]] == ["RATES", "RATES"] and a["total"] == 2
    assert sorted({r[1] for r in b["values"]}) == ["CREDIT", "FX"] and b["total"] == 3


def test_an_unseen_row_is_a_missing_row(h):
    def ask(key):
        return query(h, "positions", {"filter": {"op": "==", "args": [{"col": "ID"}, {"lit": key}]}}, ANA)
    unseen, missing = ask(3), ask(999)                  # 3 is an FX row: outside ana's desks
    for d in (unseen, missing):
        d[1]["version"] = None
    assert unseen == missing and unseen[1]["total"] == 0
    g1 = query(h, "positions", {"group": {"by": ["DESK"], "values": [{"name": "s", "agg": "sum", "col": "NOTIONAL"}], "totals": True}}, ANA)[1]
    assert g1["values"] == [["RATES", "120.15"]] and g1["totals"] == {"s": "120.15"}


def test_no_caller_is_401_and_a_missing_claim_matches_nothing(h):
    r = h.handle("GET", "/tables/positions/rows")
    assert r.status == 401 and json.loads(r.body)["error"]["code"] == "rdp.auth.required"
    st, doc = query(h, "positions", {}, {"id": "carl"})            # signed in, no desks claim
    assert st == 200 and doc["total"] == 0


def test_masks_follow_the_reader(h):
    _, a = query(h, "positions", {"columns": ["ID", "CLIENT"]}, ANA)
    _, b = query(h, "positions", {"columns": ["ID", "CLIENT"]}, BEN)
    assert all(r[1] == {"$masked": True, "reason": "pii"} for r in a["values"])
    assert any(isinstance(r[1], str) for r in b["values"])
    sa = json.loads(h.handle("GET", "/tables/positions", caller=ANA).body)
    sb = json.loads(h.handle("GET", "/tables/positions", caller=BEN).body)
    assert next(c for c in sa["columns"] if c["name"] == "CLIENT").get("masked") is True
    assert "masked" not in next(c for c in sb["columns"] if c["name"] == "CLIENT")
    for q in ({"filter": {"op": "is-null", "args": [{"col": "CLIENT"}]}}, {"sort": [{"col": "CLIENT"}]},
              {"group": {"by": ["CLIENT"], "values": [{"name": "n", "agg": "count"}]}}):
        st, doc = query(h, "positions", q, ANA)
        assert st == 403 and doc["error"]["code"] == "rdp.forbidden"
    base = json.loads(h.handle("GET", "/", caller=ANA).body)
    assert base["maskReasons"] == {"pii": "client names: the client-data team only"}


def test_a_service_table_without_a_rule_does_not_load(tmp_path):
    db = make_ledger(tmp_path / "ledger.db")
    found = sources.load(declaration(db, **{"row-rule": None}))
    assert "positions" in found.off and "row-rule" in found.off["positions"]
    assert not found.readers
    found = sources.load(declaration(db, **{"row-rule": None, "everyone": True}))
    assert "positions" in found.readers
    _, doc = query(*[host_of(declaration(db, **{"row-rule": None, "everyone": True}))[0]], "positions", {}, {"id": "z"})
    assert doc["total"] == 5


def test_k3_is_one_switch(tmp_path, monkeypatch):
    db = make_ledger(tmp_path / "ledger.db")
    monkeypatch.setattr(contract, "SERVICE_TABLE_NEEDS_RULE", False)
    assert "positions" in sources.load(declaration(db, **{"row-rule": None})).readers


def test_caller_mode_sql_binds_the_caller_in_the_session_statement(tmp_path):
    db = make_ledger(tmp_path / "ledger.db")
    doc = declaration(db, **{"row-rule": None})
    doc["sources"]["ledger"]["auth"] = {"mode": "caller"}
    doc["sources"]["ledger"]["session-user-sql"] = "SELECT {caller}"
    h, found = host_of(doc)
    assert not found.off
    st, body = query(h, "positions", {}, {"id": "ana'; DROP TABLE POS; --"})
    assert st == 200 and body["total"] == 5
    doc["sources"]["ledger"]["session-user-sql"] = "SELECT 1"
    with pytest.raises(contract.DeclarationError):
        sources.load(doc)


def test_a_forwarded_header_goes_only_to_the_declared_origin():
    fake = RestFake()
    try:
        h, found = host_of(rest_declaration(fake.base))
        caller = {"id": "ana", "headers": {"Authorization": "Bearer person-token", "Cookie": "session=secret", "X-Other": "no"}}
        st, doc = query(h, "quotes", {"sort": [{"col": "SYMBOL"}]}, caller)
        assert st == 200 and doc["total"] == 2
        sent = fake.seen[-1]["headers"]
        assert sent.get("Authorization") == "Bearer person-token"
        assert "Cookie" not in sent and "X-Other" not in sent
        h2, _ = host_of(rest_declaration(fake.base, path="/away"))
        n = len(fake.seen)
        st, doc = query(h2, "quotes", {}, caller)
        assert st == 503 and "outside its origin" in doc["error"]["message"]
        assert len(fake.seen) == n + 1                  # the other origin was never asked
    finally:
        fake.close()


def test_rest_caller_mode_without_a_caller_is_401_and_the_service_401_is_401():
    fake = RestFake()
    try:
        h, _ = host_of(rest_declaration(fake.base))
        assert h.handle("GET", "/tables/quotes/rows").status == 401
        h2, _ = host_of(rest_declaration(fake.base, path="/401"))
        st, doc = query(h2, "quotes", {}, {"id": "ana", "headers": {"Authorization": "Bearer t"}})
        assert st == 401 and doc["error"]["code"] == "rdp.auth.required"
    finally:
        fake.close()


def test_rest_row_rule_and_masks_apply_before_rows_leave():
    fake = RestFake()
    try:
        doc = rest_declaration(fake.base, mode="service", **{"row-rule": {"op": "in", "args": [{"col": "SYMBOL"}, {"caller": "symbols"}]}})
        h, found = host_of(doc)
        assert not found.off
        st, page = query(h, "quotes", {}, {"id": "ana", "symbols": ["GBPUSD"]})
        assert st == 200 and page["total"] == 1 and page["values"][0][0] == "GBPUSD"
        assert page["values"][0][2] == {"$masked": True, "reason": "pii"}
    finally:
        fake.close()
