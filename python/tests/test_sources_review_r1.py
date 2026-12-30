# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Kit data sources: the REST byte limit counts the bytes the service sent; caller mode never reads without the person's own header
(no fall-back to a service token); an empty claim matches nothing; a malformed filter still gets its audit line; ``[`` is literal in a
SQL Server LIKE pattern."""
import json
import types

import pytest

from drishti_rachana.sources import rights
from drishti_rachana.sources.sql import Dialect
from test_sources_support import ANA, RestFake, declaration, host_of, loopback_only, make_ledger, query, rest_declaration  # noqa: F401

EVERY = {"id": "root", "desks": ["RATES", "FX", "CREDIT"]}


def test_the_byte_limit_counts_the_bytes_the_service_sent():
    # the fake writes JSON with \u escapes: each "é" is 6 bytes on the wire and 2 when written again compactly
    rows = [{"SYMBOL": f"S{i}", "BID": "1", "OWNER": "é" * 100} for i in range(2)]
    one_page = len(json.dumps({"data": {"items": rows[:1]}, "next": "/api/items?from=1"}).encode())
    fake = RestFake(rows=rows, page=1)
    try:
        doc = rest_declaration(fake.base, mode="service", everyone=True, limits={"bytes": one_page + one_page // 2})
        h, _ = host_of(doc)
        st, body = query(h, "quotes", {}, ANA)
        assert body.get("error", {}).get("code") == "rdp.limit.rows", body      # two pages sent more than the limit
        doc = rest_declaration(fake.base, mode="service", everyone=True, limits={"bytes": 3 * one_page})
        h, _ = host_of(doc)
        st, body = query(h, "quotes", {}, ANA)
        assert st == 200 and body["total"] == 2, body
    finally:
        fake.close()


def test_caller_mode_without_the_header_is_refused_never_read_with_the_service_token():
    fake = RestFake()
    try:
        doc = rest_declaration(fake.base)
        doc["sources"]["pricing"]["token-env"] = "R1_SERVICE_TOKEN"
        h, _ = host_of(doc, env={"R1_SERVICE_TOKEN": "service-secret"})
        for caller in ({"id": "ana"}, {"id": "ana", "headers": {}}, {"id": "ana", "headers": {"Authorization": ""}},
                       {"id": "ana", "headers": {"Cookie": "x"}}):
            st, body = query(h, "quotes", {}, caller)
            assert st == 401 and body["error"]["code"] == "rdp.auth.required", body
        assert fake.seen == []                                     # nothing was sent with the service token
        st, body = query(h, "quotes", {}, {"id": "ana", "headers": {"authorization": "Bearer person-token"}})
        assert st == 200 and fake.seen[-1]["headers"]["Authorization"] == "Bearer person-token"
    finally:
        fake.close()


def test_caller_mode_never_sends_the_service_token_beside_the_persons_header():
    """R2: caller mode with token-env set and forward naming another header: only the person's header travels."""
    fake = RestFake()
    try:
        doc = rest_declaration(fake.base)
        doc["sources"]["pricing"]["auth"]["forward"] = ["X-Person-Token"]
        doc["sources"]["pricing"]["token-env"] = "R2_SERVICE_TOKEN"
        h, _ = host_of(doc, env={"R2_SERVICE_TOKEN": "service-secret"})
        st, body = query(h, "quotes", {}, {"id": "ana", "headers": {"X-Person-Token": "person"}})
        assert st == 200, body
        sent = {k.lower(): v for k, v in fake.seen[-1]["headers"].items()}
        assert "authorization" not in sent and "service-secret" not in json.dumps(fake.seen)
        assert sent["x-person-token"] == "person"
    finally:
        fake.close()


@pytest.mark.parametrize("value", ["", "   ", [""], ["", " "], []])
@pytest.mark.parametrize("name", ["starts_with", "contains", "ends_with", "=="])
def test_an_empty_claim_matches_nothing(tmp_path, name, value):
    rule = {"op": name, "args": [{"col": "DESK"}, {"caller": "prefix"}]}
    h, _ = host_of(declaration(make_ledger(tmp_path / "l.db"), **{"row-rule": rule}))
    st, body = query(h, "positions", {}, {"id": "eve", "prefix": value})
    assert st == 200 and body["total"] == 0, body
    assert rights.bind_rule(rule, {"id": "eve", "prefix": value}) == {"lit": False}
    st, body = query(h, "positions", {}, {"id": "eve", "prefix": "RATES" if name != "contains" else "ATE"})
    assert st == 200 and body["total"] == 2


def test_an_empty_claim_matches_nothing_on_rest():
    fake = RestFake()
    try:
        rule = {"op": "starts_with", "args": [{"col": "SYMBOL"}, {"caller": "prefix"}]}
        h, _ = host_of(rest_declaration(fake.base, mode="service", **{"row-rule": rule}))
        st, body = query(h, "quotes", {}, {"id": "eve", "prefix": ""})
        assert st == 200 and body["total"] == 0, body
    finally:
        fake.close()


def _deep(n):
    node = {"col": "DESK"}
    for _ in range(n):
        node = {"op": "!", "args": [node]}
    return node


DEEP = 200                                                         # deep enough to pass the shape's depth cap, still JSON-encodable


@pytest.mark.parametrize("q", [
    {"filter": {"op": "&&", "args": 5}}, {"filter": {"op": "&&", "args": {"a": 1}}}, {"filter": {"op": "&&", "args": [7, "x", None]}},
    {"filter": {"col": {"x": 1}}}, {"filter": "DESK"}, {"filter": _deep(DEEP)}, {"columns": [{"x": 1}, ["y"], "ID"]},
], ids=lambda q: json.dumps(q)[:40].replace(" ", ""))
def test_a_malformed_filter_still_gets_its_audit_line(tmp_path, q):
    lines = []
    h, _ = host_of(declaration(make_ledger(tmp_path / "l.db")), audit=lines.append)
    st, body = query(h, "positions", q, ANA)
    assert st >= 400, body
    assert len(lines) == 1 and lines[0]["caller"] == "ana" and lines[0]["result"] == body["error"]["code"]
    json.dumps(lines[0])                                           # the line is plain JSON


def test_rule_shape_never_names_a_literal_or_an_undeclared_column():
    known = frozenset({"DESK"})
    shape = rights.rule_shape({"op": "&&", "args": [{"op": "==", "args": [{"col": "DESK"}, {"lit": "secret"}]},
                                                     {"col": "OTHER"}, {"col": ["DESK"]}, 3]}, known)
    assert "secret" not in json.dumps(shape) and "OTHER" not in json.dumps(shape)
    assert "?deep" in json.dumps(rights.rule_shape(_deep(DEEP), known)) and rights.rule_shape(None, known) is None


def _dialect(preset):
    return Dialect.of(types.SimpleNamespace(paramstyle="qmark"), preset)


def test_a_bracket_is_literal_in_a_sql_server_like_pattern():
    assert _dialect("sqlserver").like_literal("[a]b_c%d!") == "![a]b!_c!%d!!"
    for preset in ("sqlite", "postgres", "oracle", "mysql", "generic"):              # Oracle refuses an escape before '['
        assert _dialect(preset).like_literal("[a]b_c%d!") == "[a]b!_c!%d!!"
