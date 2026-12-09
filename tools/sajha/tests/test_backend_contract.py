# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""One case file, both backends: the five tools answer the same shapes whether the kit runs `standalone` (its own libraries, checker and
board server) or `drishti` (HTTP to a Drishti server, with the user's token). Drishti is a fake HTTP server (fixtures/fake_drishti.py)
answering the recorded shapes (fixtures/drishti_shapes.json). Then the cases only the Drishti backend has: the token, names only, D6."""
import json
import sys

import jsonschema
import pytest

from conftest import KIT
sys.path.insert(0, str(KIT / "tests" / "fixtures"))
import fake_drishti  # noqa: E402
import risk_data  # noqa: E402
from drishti_rachana_genui import backends, links  # noqa: E402
from drishti_rachana_genui.backends import standalone  # noqa: E402
from drishti_rachana_genui.base import definition  # noqa: E402
from test_tools import SUTRA, LIMITS  # noqa: E402

TOKEN = fake_drishti.SHAPES["token"]
TOOLS5 = ("search_fragments", "get_fragment", "describe_data", "describe_links", "check_sutra", "publish_ui")


@pytest.fixture
def fake():
    f = fake_drishti.FakeDrishti().start()
    yield f
    f.stop()


@pytest.fixture(params=["standalone", "drishti"])
def case(request, kit, tools, fake, monkeypatch):
    """(backend name, tools, the `tables` argument publish_ui takes on that backend)"""
    kit.backend = request.param
    kit.drishti_url = fake.url
    monkeypatch.setenv("RACHANA_GENUI_DRISHTI_TOKEN", TOKEN)
    standalone.register_table("limit_use", risk_data.SCHEMAS["limit_use"]["columns"], "One row per limit.",
                              ref={"LIMIT_NAME": {"kind": "desk"}})
    links.register_link("desk", "{base}/e/{kind}/{id}", "Desk")
    yield request.param, tools, (
        {"limit_use": {"tool": "risk_data", "arguments": {"view": "limit_use"}, "path": "rows"}} if request.param == "standalone" else None)
    standalone.unregister_table("limit_use")


def valid(tool, answer):
    jsonschema.validate(answer, definition(tool)["outputSchema"])


def test_the_tool_set_is_the_six(tools):
    assert set(tools) == set(TOOLS5)


def test_search_by_words_and_shape(case):
    _, tools, _ = case
    a = tools["search_fragments"].execute({"query": "limits", "tables": LIMITS})
    valid("search_fragments", a)
    r = next(r for r in a["results"] if r["id"] == "finance/limit-table@1")      # standalone ranks others (core/use-bar-table) ahead on "limits"
    assert a["count"] >= 1
    assert r["use"]["with"]["rows"]["from"] == "$.limit_use" and r["fit"]["coverage"] == 1.0


def test_get_fragment_found_and_unknown(case):
    _, tools, _ = case
    g = tools["get_fragment"].execute({"id": "finance/limit-table@1"})
    assert g["found"] and g["id"] == "finance/limit-table@1" and g["source"] and g["libraries_line"] == "finance@1"
    n = tools["get_fragment"].execute({"id": "finance/no-such-thing"})
    assert n["found"] is False and n["id"] == "finance/no-such-thing" and isinstance(n["nearest"], list)
    valid("get_fragment", g)


def test_describe_data_is_names_types_and_a_synthetic_row_never_data(case):
    _, tools, _ = case
    d = tools["describe_data"].execute({"query": "limit"})
    valid("describe_data", d)
    t = next(t for t in d["tables"] if t["name"] == "limit_use")
    cols = {c["name"]: c["type"] for c in t["columns"]}
    assert cols["LIMIT_NAME"] == "text" and cols["USED_USD"] == "number" and t["source"] == {"table": "limit_use"}
    masked = {c["name"] for c in t["columns"] if c.get("masked")}
    assert not masked & set(t.get("sample-row", {}))               # a masked column has no sample value
    one = tools["describe_data"].execute({"table": "limit_use"})["tables"]
    assert [x["name"] for x in one] == ["limit_use"]
    assert tools["describe_data"].execute({"table": "nope"})["tables"] == []


def test_check_finds_the_wrong_column_then_passes(case):
    _, tools, _ = case
    bad = tools["check_sutra"].execute({"sutra": SUTRA.replace("used: USED_USD", "used: USED"), "tables": LIMITS})
    valid("check_sutra", bad)
    assert not bad["ok"] and "check_token" not in bad
    p = next(p for p in bad["problems"] if p["code"] == "RGK-112")
    assert p["path"] == "/panels/0/with/rows/columns/used" and "USED_USD" in p["expected"]
    good = tools["check_sutra"].execute({"sutra": SUTRA, "tables": LIMITS})
    valid("check_sutra", good)
    assert good["ok"] and good["check_token"] and good["sutra_hash"] and good["plan"]["fragments"] == ["finance/limit-table@1"]


def test_publish_then_publish_again_to_the_same_board(case):
    _, tools, src = case
    token = tools["check_sutra"].execute({"sutra": SUTRA, "tables": LIMITS})["check_token"]
    args = {"sutra": SUTRA, "check_token": token, "title": "Limits", "note": "limits today"}
    if src:
        args["tables"] = src
    out = tools["publish_ui"].execute(args)
    valid("publish_ui", out)
    assert out["published"] and out["board"] and out["version"] == 1 and out["url"].startswith("http")
    again = tools["publish_ui"].execute({**args, "board": out["board"]})
    assert again["published"] and again["board"] == out["board"] and again["version"] == 2


def test_publish_of_a_sutra_that_fails_says_so_with_a_code(case):
    name, tools, src = case
    bad = SUTRA.replace("used: USED_USD", "used: USED")
    args = {"sutra": bad, "check_token": "not-a-token"}
    if src:
        args["tables"] = src
    out = tools["publish_ui"].execute(args)
    valid("publish_ui", out)
    assert out["published"] is False and out["error"]["code"].startswith("RGK-")


# --- only the Drishti backend ------------------------------------------------------------------------------------------------------

@pytest.fixture
def dr(kit, tools, fake, monkeypatch):
    kit.backend, kit.drishti_url = "drishti", fake.url
    monkeypatch.setenv("RACHANA_GENUI_DRISHTI_TOKEN", TOKEN)
    return tools, fake


def test_every_call_carries_the_users_token_and_goes_to_the_endpoint_set(dr):
    tools, fake = dr
    tools["search_fragments"].execute({"query": "limits", "tables": LIMITS})
    tools["get_fragment"].execute({"id": "finance/limit-table@1"})
    tools["describe_data"].execute({"query": "limit"})
    tools["check_sutra"].execute({"sutra": SUTRA})
    seen = [(r["method"], r["path"].split("?")[0]) for r in fake.requests]
    assert seen == [("POST", "/api/v1/genui/fragments/search"), ("GET", "/api/v1/genui/fragments/finance/limit-table"),
                    ("GET", "/api/v1/genui/tables"), ("POST", "/api/v1/genui/check")]
    assert {r["auth"] for r in fake.requests} == {"Bearer " + TOKEN}
    assert fake.requests[0]["body"]["tables"] == LIMITS and "query" in fake.requests[0]["body"]


def test_no_token_no_call(kit, tools, fake, monkeypatch):
    kit.backend, kit.drishti_url = "drishti", fake.url
    monkeypatch.delenv("RACHANA_GENUI_DRISHTI_TOKEN", raising=False)
    r = tools["describe_data"].execute({})
    assert r["tables"] == [] and r["error"]["code"] == "RGK-180" and not fake.requests


def test_a_wrong_token_is_reported_not_raised(dr, monkeypatch):
    tools, fake = dr
    monkeypatch.setenv("RACHANA_GENUI_DRISHTI_TOKEN", "wrong")
    r = tools["describe_data"].execute({})
    assert r["tables"] == [] and r["error"]["code"] == "DRS-401"
    p = tools["publish_ui"].execute({"sutra": SUTRA, "check_token": "x"})
    assert p["published"] is False and p["error"]["code"] == "DRS-401"


def test_a_string_error_body_is_a_problem_not_an_exception(dr, monkeypatch):
    tools, fake = dr
    fake.plain_errors = True
    monkeypatch.setenv("RACHANA_GENUI_DRISHTI_TOKEN", "expired")
    c = tools["check_sutra"].execute({"sutra": SUTRA})
    assert c["ok"] is False and c["problems"][0]["code"] == "DRS-401" and c["problems"][0]["message"] == "Unauthorized"
    assert tools["describe_data"].execute({})["error"]["code"] == "DRS-401"
    assert tools["search_fragments"].execute({"query": "x"})["error"]["code"] == "DRS-401"
    assert tools["publish_ui"].execute({"sutra": SUTRA, "check_token": "x"})["error"]["code"] == "DRS-401"


def test_an_unreachable_server_is_an_error_answer(kit, tools, monkeypatch):
    kit.backend, kit.drishti_url = "drishti", "http://127.0.0.1:9"
    monkeypatch.setenv("RACHANA_GENUI_DRISHTI_TOKEN", TOKEN)
    assert tools["describe_data"].execute({})["error"]["code"] == "RGK-181"
    assert tools["publish_ui"].execute({"sutra": SUTRA, "check_token": "x"})["error"]["code"] == "RGK-181"


def test_d6_model_written_rows_are_refused_and_never_sent(dr):
    tools, fake = dr
    rows = {"limit_use": {"rows": [{"LIMIT_NAME": "x", "LIMIT_USD": 1, "USED_USD": 1}]}}
    out = tools["publish_ui"].execute({"sutra": SUTRA, "check_token": "x", "tables": rows})
    assert out["published"] is False and out["error"]["code"] == "RGK-173" and "Drishti" in out["error"]["message"]
    other = tools["publish_ui"].execute({"sutra": SUTRA, "check_token": "x", "tables": {"limit_use": {"tool": "risk_data"}}})
    assert other["error"]["code"] == "RGK-174"
    assert not fake.requests


def test_drishti_trusts_no_check_token_the_server_checks_again(dr):
    tools, fake = dr
    out = tools["publish_ui"].execute({"sutra": SUTRA.replace("used: USED_USD", "used: USED"), "check_token": "anything"})
    assert out["published"] is False and out["error"]["code"] == "RGK-171"
    assert [r["method"] for r in fake.requests] == ["POST"]


def test_publish_to_an_unknown_board_is_an_error_answer(dr):
    tools, _ = dr
    out = tools["publish_ui"].execute({"sutra": SUTRA, "check_token": "x", "board": "nope-board"})
    assert out["published"] is False and out["error"]["code"] == "DRS-404"


BAD = ["..", "../..", "../../tables", "a/b", "a%2Fb", "%2e%2e", "http://evil.example/x", "//evil.example", "x?y=1", "x#f", "a b", "", "x" * 200]


@pytest.mark.parametrize("bad", BAD)
def test_model_chosen_names_never_reach_the_path_describe(dr, bad):
    tools, fake = dr
    r = tools["describe_data"].execute({"table": bad})
    if bad:
        assert r["tables"] == [] and r["error"]["code"] == "RGK-182"
        assert not fake.requests
    else:
        assert [q["path"] for q in fake.requests] == ["/api/v1/genui/tables"]


@pytest.mark.parametrize("bad", [b for b in BAD if b and b != "a/b"] + ["finance/..", "../limit-table", "finance/limit-table/x", "finance/limit%2Ftable", "Finance/x"])
def test_model_chosen_names_never_reach_the_path_get(dr, bad):
    tools, fake = dr
    r = tools["get_fragment"].execute({"id": bad})
    assert r["found"] is False and r["error"]["code"] == "RGK-182" and not fake.requests


@pytest.mark.parametrize("bad", [b for b in BAD if b] + ["short", "b/../x12345678"])
def test_model_chosen_names_never_reach_the_path_publish(dr, bad):
    tools, fake = dr
    r = tools["publish_ui"].execute({"sutra": SUTRA, "check_token": "x", "board": bad})
    assert r["published"] is False and r["error"]["code"] == "RGK-182" and not fake.requests


def test_good_names_are_sent_as_one_encoded_segment(dr):
    tools, fake = dr
    tools["describe_data"].execute({"table": "limit_use"})
    tools["get_fragment"].execute({"id": "finance/limit-table@1"})
    assert [q["path"] for q in fake.requests] == ["/api/v1/genui/tables/limit_use", "/api/v1/genui/fragments/finance/limit-table"]


def test_plain_http_to_a_remote_host_is_refused_and_redirects_are_not_followed(kit, tools, fake, monkeypatch):
    kit.backend, kit.drishti_url = "drishti", "http://drishti.example.com"
    monkeypatch.setenv("RACHANA_GENUI_DRISHTI_TOKEN", TOKEN)
    assert tools["describe_data"].execute({})["error"]["code"] == "RGK-183"
    kit.drishti_url = fake.url
    fake.redirect_to = "http://evil.example/steal"
    r = tools["describe_data"].execute({})
    assert r["error"]["code"].startswith("DRS-30") and [q["path"] for q in fake.requests] == ["/api/v1/genui/tables"]


@pytest.mark.parametrize("url,ok", [("https://d.example", True), ("http://127.0.0.1:8080", True), ("http://localhost", True), ("http://[::1]:9", True),
                                    ("http://d.example", False), ("http://127.0.0.1.evil.example", False), ("ftp://127.0.0.1", False),
                                    ("file:///etc/passwd", False), ("//d.example", False), ("", False)])
def test_the_token_goes_over_https_or_loopback_only(url, ok):
    from drishti_rachana_genui.backends import drishti
    assert drishti._safe_url(url) is ok


def test_the_opener_follows_no_redirect():
    from drishti_rachana_genui.backends import drishti
    assert any(isinstance(h, drishti._NoRedirect) for h in drishti._OPENER.handlers)
    assert drishti._NoRedirect().redirect_request(None, None, 302, "Found", {}, "http://evil.example/") is None


def test_a_name_search_that_fails_is_still_a_not_found_with_the_error(dr, monkeypatch):
    tools, fake = dr
    monkeypatch.setenv("RACHANA_GENUI_DRISHTI_TOKEN", "expired")
    fake.plain_errors = True
    r = tools["get_fragment"].execute({"id": "limit-table"})                # a bare name: the search answers 401
    assert r["found"] is False and r["id"] == "limit-table" and r["nearest"] == [] and r["error"]["code"] == "DRS-401"


def test_the_settings_name_the_backend_and_the_server():
    from drishti_rachana_genui.settings import Settings
    s = Settings.load({"RACHANA_GENUI_BACKEND": "drishti", "RACHANA_GENUI_DRISHTI_URL": "https://d.example/"})
    assert (s.backend, s.drishti_url) == ("drishti", "https://d.example/")
    assert Settings.load({}).backend == "standalone"
    with pytest.raises(ValueError):
        backends.use_named("elsewhere")
    assert not hasattr(s, "drishti_token")                          # no secret in the settings


def test_the_standalone_row_cap_is_unchanged(kit, tools):
    kit.backend = "standalone"
    assert backends.current().name == "standalone" and json.dumps(kit.max_inline_rows)


# --- the link map of Drishti's Data Protocol base (PROTOCOL 4.1): the shape the fake serves is the shape Rachana's schema holds, per reader
def _get(fake, path, token=None, **headers):
    import urllib.error
    import urllib.request
    req = urllib.request.Request(fake.url + path, headers={"Authorization": "Bearer " + (token or TOKEN), **headers})
    try:
        with urllib.request.urlopen(req) as r:
            return r.status, dict(r.headers), r.read()
    except urllib.error.HTTPError as e:
        return e.code, dict(e.headers), e.read()


def test_the_fake_publishes_a_link_map_that_matches_the_protocol_schema_per_reader(fake):
    spec = KIT.parents[1] / "spec" / "1" / "data-protocol"
    links = json.loads((spec / "links.json").read_text(encoding="utf-8"))
    schema = json.loads((spec / "schema.json").read_text(encoding="utf-8"))
    st, h, body = _get(fake, "/rdp/v1/")
    assert st == 200 and json.loads(body)["links"] == "/rdp/v1/links"
    st, h, body = _get(fake, "/rdp/v1/links")
    doc = json.loads(body)
    jsonschema.validate(doc, links)
    assert set(doc["kinds"]) == {"trade", "counterparty", "desk"} and h["ETag"] == '"%s"' % doc["version"]
    assert h["Cache-Control"] == "private, max-age=300"
    assert _get(fake, "/rdp/v1/links", **{"If-None-Match": h["ETag"]})[0] == 304
    st, _, body = _get(fake, "/rdp/v1/links", token=fake_drishti.LIMITED_TOKEN)
    assert set(json.loads(body)["kinds"]) == {"trade"}
    full = json.loads(_get(fake, "/rdp/v1/tables/limit_use")[2])
    limited = json.loads(_get(fake, "/rdp/v1/tables/limit_use", token=fake_drishti.LIMITED_TOKEN)[2])
    jsonschema.validate(full, schema)
    jsonschema.validate(limited, schema)
    assert full["columns"][0]["ref"] == {"kind": "desk"} and "ref" not in limited["columns"][0]
    fake.link_pattern = "{base}/moved/{kind}/{id}"
    assert _get(fake, "/rdp/v1/links", **{"If-None-Match": h["ETag"]})[0] == 200          # the host moved its pages: a new version, no code change
