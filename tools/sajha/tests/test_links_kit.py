# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Entity links in the GenUI kit (design genui-entity-links, lane L-kit): describe_data states each column's `ref` from the data host's
own table registry; describe_links returns the host's link map (one document, from one backend function, for both backends); the
board server serves the same map at /links; check_sutra refuses a link, kind or address the model wrote (RGK-135). No address is
written in the kit: the fake Drishti's map and a moved pattern flow through unchanged."""
import json
import sys
import urllib.error
import urllib.request

import jsonschema
import pytest

from conftest import KIT, ROOT
sys.path.insert(0, str(KIT / "tests" / "fixtures"))
import fake_drishti  # noqa: E402
import risk_data  # noqa: E402
from drishti_rachana_genui import checker, links  # noqa: E402
from drishti_rachana_genui.backends import standalone  # noqa: E402
from drishti_rachana_genui.base import definition  # noqa: E402

TOKEN = fake_drishti.SHAPES["token"]
LINKS_SCHEMA = json.loads((ROOT / "spec" / "1" / "data-protocol" / "links.json").read_text(encoding="utf-8"))


@pytest.fixture
def fake():
    f = fake_drishti.FakeDrishti().start()
    yield f
    f.stop()


def drishti(kit, fake, monkeypatch, token=TOKEN):
    kit.backend, kit.drishti_url = "drishti", fake.url
    monkeypatch.setenv("RACHANA_GENUI_DRISHTI_TOKEN", token)


def valid_links(doc):
    jsonschema.validate(doc, LINKS_SCHEMA)
    jsonschema.validate(doc, definition("describe_links")["outputSchema"])


def cols(tool_answer):
    return {c["name"]: c for c in tool_answer["tables"][0]["columns"]}


# --- describe_data 0.2.0: the column ref, from the host's registry
def test_describe_data_states_the_ref_of_a_column_and_nothing_else_changes(kit, tools):
    kit.backend = "standalone"
    plain = [{"name": "TRADE_ID", "type": "text"}, {"name": "CPTY_NAME", "type": "text"}, {"name": "NOTIONAL", "type": "number"}]
    standalone.register_table("trades", plain, "One row per trade.",
                              ref={"TRADE_ID": {"kind": "trade"}, "CPTY_NAME": {"kind": "counterparty", "id": "TRADE_ID"}})
    standalone.register_table("plain", plain)
    try:
        d = tools["describe_data"].execute({"table": "trades"})
        jsonschema.validate(d, definition("describe_data")["outputSchema"])
        c = cols(d)
        assert c["TRADE_ID"]["ref"] == {"kind": "trade"} and c["CPTY_NAME"]["ref"] == {"kind": "counterparty", "id": "TRADE_ID"}
        assert "ref" not in c["NOTIONAL"]
        assert all("ref" not in x for x in cols(tools["describe_data"].execute({"table": "plain"})).values())    # additive: old shape unchanged
        assert definition("describe_data")["version"] == "0.3.0"
    finally:
        standalone.unregister_table("trades")
        standalone.unregister_table("plain")


def test_a_bad_ref_is_refused_where_the_table_is_registered():
    c = [{"name": "A", "type": "text"}]
    for bad in ({"kind": ""}, {"kind": "a b"}, {"id": "A"}, "trade", {"kind": "trade", "id": "NOPE"}):
        with pytest.raises(ValueError):
            standalone.register_table("t", c, ref={"A": bad})
    with pytest.raises(ValueError):
        standalone.register_table("t", c, ref={"MISSING": {"kind": "trade"}})
    standalone._TABLES.pop("t", None)


def test_describe_data_over_drishti_carries_ref_per_reader(kit, tools, fake, monkeypatch):
    drishti(kit, fake, monkeypatch)
    assert cols(tools["describe_data"].execute({"table": "limit_use"}))["LIMIT_NAME"]["ref"] == {"kind": "desk"}
    drishti(kit, fake, monkeypatch, fake_drishti.LIMITED_TOKEN)             # this reader may open trades only: no ref for a desk
    d = tools["describe_data"].execute({"table": "limit_use"})
    jsonschema.validate(d, definition("describe_data")["outputSchema"])
    assert "ref" not in cols(d)["LIMIT_NAME"]


# --- describe_links: the same document as GET /links
def test_describe_links_is_the_link_map_of_the_data_host_over_drishti(kit, tools, fake, monkeypatch):
    drishti(kit, fake, monkeypatch)
    doc = tools["describe_links"].execute({})
    valid_links(doc)
    assert set(doc["kinds"]) == {"trade", "counterparty", "desk"} and doc["base"].startswith("http://127.0.0.1")
    over_http = json.loads(urllib.request.urlopen(urllib.request.Request(
        fake.url + "/rdp/v1/links", headers={"Authorization": "Bearer " + TOKEN})).read())
    assert doc == over_http                                                 # exactly the document of GET {base}/links
    assert fake.requests[-1]["path"] == "/rdp/v1/links" and fake.requests[-1]["auth"] == "Bearer " + TOKEN


def test_describe_links_per_reader_limited_token_sees_trades_only(kit, tools, fake, monkeypatch):
    drishti(kit, fake, monkeypatch, fake_drishti.LIMITED_TOKEN)
    doc = tools["describe_links"].execute({})
    valid_links(doc)
    assert set(doc["kinds"]) == {"trade"}                                   # absent, not forbidden


def test_describe_links_follows_a_moved_page_with_no_code_change(kit, tools, fake, monkeypatch):
    drishti(kit, fake, monkeypatch)
    before = tools["describe_links"].execute({})
    fake.link_pattern = "{base}/moved/{kind}/{id}"
    after = tools["describe_links"].execute({})
    assert after["version"] != before["version"]
    assert {v["address"] for v in after["kinds"].values()} == {"{base}/moved/" + k + "/{id}" for k in after["kinds"]}


def test_describe_links_over_drishti_errors_are_answers(kit, tools, fake, monkeypatch):
    kit.backend, kit.drishti_url = "drishti", fake.url
    monkeypatch.delenv("RACHANA_GENUI_DRISHTI_TOKEN", raising=False)
    assert tools["describe_links"].execute({})["error"]["code"] == "RGK-180"
    drishti(kit, fake, monkeypatch, "wrong")
    assert tools["describe_links"].execute({})["error"]["code"] == "DRS-401"
    drishti(kit, fake, monkeypatch)
    kit.drishti_protocol = "/rdp/../x"
    assert tools["describe_links"].execute({})["error"]["code"] == "RGK-182"


def test_standalone_describe_links_and_the_board_route_serve_one_document(kit, tools):
    kit.backend = "standalone"
    standalone.register_table("limit_use", risk_data.SCHEMAS["limit_use"]["columns"], ref={"LIMIT_NAME": {"kind": "desk"}})
    links.register_link("desk", "{base}/e/{kind}/{id}", "Desk")
    try:
        out = tools["publish_ui"].execute({"sutra": checked_sutra(tools), "check_token": checked_token(tools),
                                           "tables": {"limit_use": {"rows": [{"LIMIT_NAME": "Rates", "LIMIT_USD": 1, "USED_USD": 1}]}}})
        assert out["published"], out
        doc = tools["describe_links"].execute({})
        valid_links(doc)
        assert doc["kinds"] == {"desk": {"address": "{base}/e/{kind}/{id}", "title": "Desk"}}
        assert doc["base"] == kit.public_url.rstrip("/")
        base = out["url"].rsplit("/b/", 1)[0]
        for path in ("/links", "/b/" + out["board"] + "/links"):
            with urllib.request.urlopen(base + path) as r:
                assert json.loads(r.read()) == doc and r.headers["ETag"] == '"%s"' % doc["version"]
                assert r.headers["Cache-Control"] == "private, max-age=300"
        req = urllib.request.Request(base + "/links", headers={"If-None-Match": '"%s"' % doc["version"]})
        with pytest.raises(urllib.error.HTTPError) as e:
            urllib.request.urlopen(req)
        assert e.value.code == 304
        links.register_link("trade", "{base}/e/{kind}/{id}")                # a new kind: a new version, picked up with no restart
        assert tools["describe_links"].execute({})["version"] != doc["version"]
    finally:
        standalone.unregister_table("limit_use")


def test_register_link_takes_only_the_three_template_names():
    links.register_link("x", "{base}/{kind}/{id}")
    for bad in ("https://other/{id}", "{base}/{id}/{other}", "/v/{id}"):
        with pytest.raises(ValueError):
            links.register_link("y", bad)
    assert set(links.document("http://h:1/")["kinds"]) == {"x"} and links.document("http://h:1/")["base"] == "http://h:1"
    assert links.document("http://h")["version"] == links.document("http://h")["version"] != links.document("http://i")["version"]


def test_describe_links_has_no_inputs_and_is_in_the_plugin():
    plugin = json.loads((KIT / "plugin.json").read_text())
    assert "describe_links" in plugin["tools"] and plugin["version"] == "0.5.0"
    schema = definition("describe_links")["inputSchema"]
    jsonschema.validate({}, schema)
    with pytest.raises(jsonschema.ValidationError):
        jsonschema.validate({"kind": "trade"}, schema)                      # the model passes no kind


# --- check_sutra RGK-135: a model never writes a link, a kind or an address
def sutra(panel_with):
    return ("rachana: 1.9\nsutra: links\nversion: 1\nlibraries: [core@1]\ntitle: { id: \"'L'\" }\ndata:\n  t: { table: t }\npanels:\n"
            f"  - {{ use: core/data-table@1, with: {panel_with} }}\n")


T = {"t": {"columns": [{"name": "TRADE_ID", "type": "text"}, {"name": "LABEL", "type": "text"}]}}


def codes(text):
    return [p["code"] for p in checker.check(text, T, count=False)["problems"] if p["code"] == "RGK-135"]


@pytest.mark.parametrize("with_", [
    "{ rows: \"$.t\", columns: [{ label: Id, bind: \"link(@.TRADE_ID, 'trade')\" }] }",           # a literal kind
    "{ rows: \"$.t\", columns: [{ label: Id, bind: \"link(@.TRADE_ID)\" }] }",                    # a hand link, kind guessed by the host
    "{ rows: \"$.t\", columns: [{ label: Id, bind: \"@.TRADE_ID\", link: { kind: trade, id: \"@.TRADE_ID\" } }] }",
    "{ rows: \"$.t\", columns: [{ label: Id, bind: \"@.TRADE_ID\" }], row-link: { kind: trade, id: \"@.TRADE_ID\" } }",
    "{ rows: \"$.t\", columns: [{ label: Id, bind: \"'https://drishti.example/v/trade/' + @.TRADE_ID\" }] }",
    "{ rows: \"$.t\", columns: [{ label: Id, bind: \"@.TRADE_ID\", href: \"/v/trade/1\" }] }",
    "{ rows: \"$.t\", columns: [{ label: Id, bind: \"@.TRADE_ID\", href: \"@.URL\" }] }",
])
def test_a_hand_written_link_kind_or_address_is_refused(with_):
    assert codes(sutra(with_)) and "RGK-135" in codes(sutra(with_))


@pytest.mark.parametrize("with_", [
    "{ rows: \"$.t\", columns: [{ label: Id, bind: \"@.TRADE_ID\" }] }",                          # a ref column links by itself
    "{ rows: \"$.t\", columns: [{ label: Id, bind: \"@.TRADE_ID\", link: true }] }",
    "{ rows: \"$.t\", columns: [{ label: Id, bind: \"@.TRADE_ID\", href: \"https://example.org/policy\" }] }",   # a literal external link
    "{ title: \"'See https://example.org/help for the policy'\", rows: \"$.t\", columns: [{ label: Id, bind: \"@.LABEL\" }] }",
])
def test_legitimate_text_and_external_links_are_left_alone(with_):
    assert codes(sutra(with_)) == []


def test_a_page_control_with_only_kind_id_and_label_is_not_a_link():
    text = sutra("{ rows: \"$.t\", columns: [{ label: Id, bind: \"@.LABEL\" }] }").replace(
        "data:\n", "controls:\n  - { id: q, kind: search, label: Search }\ndata:\n")
    assert codes(text) == []
    assert codes(text.replace("controls:\n  - { id: q, kind: search, label: Search }", "filters: [ { kind: trade, id: \"@.TRADE_ID\" } ]"))


def test_the_rule_is_documented_with_its_code():
    for doc in ("docs/TOOLS.md", "docs/GENUI_GUIDE.md"):
        assert "RGK-135" in (KIT / doc).read_text(encoding="utf-8")
    assert "describe_links" in (KIT / "docs" / "TOOLS.md").read_text(encoding="utf-8")


def checked_sutra(tools):
    return ("rachana: 1.9\nsutra: limits-board\nversion: 1\nlibraries: [finance@1]\ntitle: { id: \"'Limits'\" }\ndata:\n"
            "  limit_use: { table: limit_use }\npanels:\n  - use: finance/limit-table@1\n    with: { rows: { from: $.limit_use, "
            "columns: { name: LIMIT_NAME, limit: LIMIT_USD, used: USED_USD } } }\n")


def checked_token(tools):
    return tools["check_sutra"].execute({"sutra": checked_sutra(tools), "tables": {"limit_use": risk_data.SCHEMAS["limit_use"]}})["check_token"]


def test_the_drishti_backend_asks_the_server_for_certain_fixes():
    from drishti_rachana_genui.backends.drishti import DrishtiBackend
    sent = []
    b = DrishtiBackend.__new__(DrishtiBackend)
    b._call = lambda *a: (sent.append(a), (200, {"ok": True, "check_token": "t"}))[1]
    b.check({"sutra": "x"})
    assert sent[0][2] == {"sutra": "x", "fix": True}
