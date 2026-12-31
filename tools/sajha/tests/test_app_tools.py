# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The application tools on both backends (standalone, and drishti against the fake server of fixtures/fake_drishti_apps.py): each tool's
answer fits its output schema, the two backends answer alike, the card gates the layers, AI off refuses what makes something new, drive and
test take a scenario with dry-run writes, and no answer holds a row (the synthetic rows stay in the kit)."""
import json
import shutil
import sys

import jsonschema
import pytest

from conftest import KIT, ROOT, load_tool
sys.path.insert(0, str(KIT / "tests" / "fixtures"))
import app_fixture  # noqa: E402
import fake_drishti_apps  # noqa: E402
import risk_data  # noqa: E402
from drishti_rachana_genui import actions, appstore, card, drive, elements, examples  # noqa: E402
from drishti_rachana_genui.backends import standalone  # noqa: E402
from drishti_rachana_genui.base import definition  # noqa: E402

NAMES = ("get_language", "search_elements", "get_element", "describe_actions", "describe_app", "search_examples", "check_sutra", "check_code",
         "preview_app", "inspect_app", "diff_app", "propose_app", "drive_app", "test_app", "request_promotion")
KINDS = ROOT / "conformance" / "fixtures" / "elements" / "kinds-format-1"
TOKEN = fake_drishti_apps.DRIVE_TOKEN


@pytest.fixture
def tools():
    out = {}
    for n in NAMES + ("begin_ui", "add_panel", "end_ui"):
        mod = load_tool(n)
        cls = next(v for v in vars(mod).values() if isinstance(v, type) and getattr(v, "TOOL", "") == n)
        out[n] = cls({})
    return out


@pytest.fixture
def fake():
    f = fake_drishti_apps.FakeDrishtiApps().start()
    yield f
    f.stop()


@pytest.fixture(params=["standalone", "drishti"])
def case(request, kit, tools, fake, monkeypatch, tmp_path):
    kit.backend = request.param
    kit.drishti_url = fake.url
    kit.elements = [str(KINDS)]
    ex = tmp_path / "examples" / "limit-requests"
    for path, text in app_fixture.FILES.items():
        (ex / path).parent.mkdir(parents=True, exist_ok=True)
        (ex / path).write_text(text, encoding="utf-8")
    kit.examples = [str(tmp_path / "examples")]
    elements.reset()
    examples.reset()
    monkeypatch.setenv("RACHANA_GENUI_DRISHTI_TOKEN", TOKEN)
    standalone.register_table("limit_use", risk_data.SCHEMAS["limit_use"]["columns"], "One row per limit.")
    actions.register_action(app_fixture.ACTION["name"], app_fixture.ACTION["words"], "write", app_fixture.ACTION["input"],
                            title=app_fixture.ACTION["title"])
    card.set_permissions_provider(None)
    yield request.param, tools, fake
    standalone.unregister_table("limit_use")
    actions.clear()
    appstore.STORE.clear()
    elements.reset()
    examples.reset()


def valid(tool, answer):
    jsonschema.validate(answer, definition(tool)["outputSchema"])
    return answer


def rowless(answer, rows):
    """No synthetic value in the answer (a text cell, a figure): the rows stay in the kit."""
    text = json.dumps(answer)
    for r in rows:
        for v in r.values():
            if isinstance(v, str) and len(v) > 4:
                assert v not in text, v


def layers(case_, kit, on):
    backend, _, fake = case_
    kit.layers = list(on)
    fake.layers = list(on)


# ---- schemas and the tool set --------------------------------------------------------------------------------------------

def test_every_new_tool_has_a_schema_with_an_example_that_validates():
    for n in NAMES:
        d = definition(n)
        assert d["name"] == n and d["inputSchema"]["additionalProperties"] is False
        for ex in d["inputSchema"].get("examples") or []:
            jsonschema.validate(ex, d["inputSchema"])
    plugin = json.loads((KIT / "plugin.json").read_text(encoding="utf-8"))
    assert set(NAMES) <= set(plugin["tools"])


# ---- discover ------------------------------------------------------------------------------------------------------------

def test_language_card_lists_only_the_layers_on(case, kit):
    _, tools, _ = case
    c = valid("get_language", tools["get_language"].execute({}))
    assert c["layers"] == ["sutra"] and "elements" not in c["levels"] and c["ai"] == "on"
    assert "RGK-212" not in c["codes"] and c["limits"]["pages"] == 12
    layers(case, kit, ["sutra", "elements"])
    c = valid("get_language", tools["get_language"].execute({}))
    assert c["layers"] == ["sutra", "elements"] and c["levels"]["elements"] == "1.11"
    offered = sorted(k["kind"] for k in json.loads((KINDS / "drishti_kinds.json").read_text(encoding="utf-8"))["kinds"] if k.get("genui") == "offered")
    assert next(p for p in c["profiles"] if p["layer"] == "elements")["kinds"] == offered


def test_code_layer_needs_setting_sandbox_and_permission_on_standalone(kit, tools):
    kit.layers = ["sutra", "code"]
    assert "code" not in card.usable_layers()                         # no sandbox
    kit.sandbox_origin = "https://sandbox.example"
    assert "code" not in card.usable_layers()                         # no genui:code
    kit.permissions = ["genui:code"]
    assert card.usable_layers() == ["sutra", "code"]
    c = tools["get_language"].execute({})
    assert "code" in c["layers"] and "RGK-212" in c["codes"]


def test_search_and_get_element_gated_by_the_card(case, kit):
    _, tools, _ = case
    off = tools["search_elements"].execute({"query": "graph"})
    assert off["results"] == [] and off["error"]["code"] == "RGK-214"
    layers(case, kit, ["sutra", "elements"])
    hits = valid("search_elements", tools["search_elements"].execute({"query": "graph"}))
    assert hits["results"][0]["kind"] == "el.graph"
    g = valid("get_element", tools["get_element"].execute({"kind": "el.graph"}))
    assert g["found"] and g["kind"] == "el.graph" and "props" in g
    assert tools["get_element"].execute({"kind": "el.nothing"})["found"] is False


def test_describe_actions_same_shape_both_backends(case):
    _, tools, _ = case
    a = valid("describe_actions", tools["describe_actions"].execute({}))
    one = a["actions"][0]
    assert one["name"] == "limits.request-temp" and one["mode"] == "write"
    assert {f["id"]: f["required"] for f in one["input"]} == {"limit": True, "amount": True, "reason": True}
    assert tools["describe_actions"].execute({"name": "nope.nothing"})["error"]["code"] == "RGK-203"


def test_search_examples_gated_by_layers(case, kit):
    _, tools, _ = case
    r = valid("search_examples", tools["search_examples"].execute({"query": "temporary limit"}))
    assert r["results"][0]["name"] == "limit-requests" and r["results"][0]["layers"] == ["sutra"]
    full = tools["search_examples"].execute({"name": "limit-requests"})
    assert "limit-requests.app.yaml" in full["results"][0]["files"]


# ---- check, preview, inspect, propose, diff ------------------------------------------------------------------------------

def _compiled_as_said(case, r):
    """compiled is true only where a compiler ran: the engine here (standalone with drishti-rachana[v8]); otherwise false with the note."""
    from drishti_rachana_genui import checker
    if case[0] == "standalone" and checker.engine() is not None:
        assert r["compiled"] is True and "compiled_note" not in r
    else:
        assert r["compiled"] is False and r["compiled_note"]


def test_check_sutra_with_files_checks_the_application(case):
    _, tools, _ = case
    r = valid("check_sutra", tools["check_sutra"].execute({"files": app_fixture.FILES}))
    assert r["ok"] is True and len(r["version"]) == 64 and r["capability"]["tables"] == ["limit_use"]
    _compiled_as_said(case, r)                                              # no compiler here: said, never implied
    bad = dict(app_fixture.FILES)
    bad["pages/limit-requests-list.sutra.yaml"] = bad["pages/limit-requests-list.sutra.yaml"].replace("{table: limit_use, key: LIMIT_NAME}",
                                                                                                    "{rows: [{LIMIT_NAME: x}]}")
    r = tools["check_sutra"].execute({"files": bad})
    assert r["ok"] is False and "RGK-110" in {p["code"] for p in r["problems"]}


def test_the_same_folder_gets_the_same_version_on_both_backends(kit, tools, fake, monkeypatch):
    out = {}
    for b in ("standalone", "drishti"):
        kit.backend, kit.drishti_url = b, fake.url
        monkeypatch.setenv("RACHANA_GENUI_DRISHTI_TOKEN", TOKEN)
        standalone.register_table("limit_use", risk_data.SCHEMAS["limit_use"]["columns"])
        actions.register_action(app_fixture.ACTION["name"], app_fixture.ACTION["words"], "write", app_fixture.ACTION["input"])
        out[b] = tools["check_sutra"].execute({"files": app_fixture.FILES})["capability"]
    actions.clear()
    standalone.unregister_table("limit_use")
    assert out["standalone"] == out["drishti"]


def test_a_layer_off_is_refused_in_the_check(case, kit):
    _, tools, _ = case
    r = tools["check_sutra"].execute({"files": app_fixture.with_element_page()})
    assert r["ok"] is False and "RGK-214" in {p["code"] for p in r["problems"]}


def test_preview_smoke_and_ai_off(case, kit):
    backend, tools, fake = case
    p = valid("preview_app", tools["preview_app"].execute({"files": app_fixture.FILES}))
    assert p["previewed"] and p["banner"] == "Generated; not reviewed" and p["smoke"]["painted"] == "not-run"
    assert [x["page"] for x in p["smoke"]["pages"]] == ["list", "request", "approvals"]
    kit.ai, fake.ai = False, "off"
    off = tools["preview_app"].execute({"files": app_fixture.FILES})
    assert off["previewed"] is False and off["error"]["code"] == "RGK-215"
    assert tools["propose_app"].execute({"files": app_fixture.FILES})["error"]["code"] == "RGK-215"
    assert tools["get_language"].execute({})["ai"] == "off"


def test_propose_stores_a_draft_and_never_proposes(case):
    _, tools, _ = case
    r = valid("propose_app", tools["propose_app"].execute({"files": app_fixture.FILES, "note": "first"}))
    assert r["stored"] and r["proposed"] is False and r["state"] == "draft" and "person" in r["next"]
    _compiled_as_said(case, r)                                              # the check that ran is said with the draft
    assert r["tests"]["count"] == 1 and r["diff"]["widens"] is True
    i = valid("inspect_app", tools["inspect_app"].execute({"app": "limit-requests", "version": r["version"]}))
    assert [p["id"] for p in i["pages"]] == ["list", "request", "approvals"]
    assert i["state"]["owner"]["type"] == "text" and i["navigation"][0]["pages"] == ["list", "approvals"]
    d = valid("diff_app", tools["diff_app"].execute({"app": "limit-requests", "to": r["version"]}))
    assert d["capability"]["actions"]["added"] == ["limits.request-temp"]


@pytest.mark.parametrize("mode", ["x1", "none", "older"])
def test_the_drishti_backend_says_compiled_only_when_the_server_compiled(kit, tools, fake, monkeypatch, mode):
    """A server with the application compiler (X1) answers compiled: true and check_sutra and propose_app say so; a server without it,
    or an older one that does not say, gives compiled: false with a note (never implied)."""
    kit.backend, kit.drishti_url = "drishti", fake.url
    monkeypatch.setenv("RACHANA_GENUI_DRISHTI_TOKEN", TOKEN)
    fake.compiler = mode
    try:
        r = valid("check_sutra", tools["check_sutra"].execute({"files": app_fixture.FILES}))
        p = valid("propose_app", tools["propose_app"].execute({"files": app_fixture.FILES}))
        for answer in (r, p):
            assert answer["compiled"] is (mode == "x1")
            assert ("compiled_note" in answer) is (mode != "x1")
        if mode == "older":
            assert "does not say" in r["compiled_note"]
    finally:
        fake.compiler = "none"
        appstore.STORE.clear()


def test_after_an_approval_a_draft_names_it_as_base(case):
    backend, tools, fake = case
    first = tools["propose_app"].execute({"files": app_fixture.FILES})
    if backend == "drishti":
        fake.approve("limit-requests", first["version"])
    else:
        appstore.STORE.propose("local", "limit-requests", first["version"])          # the host's own screens, as two people
        appstore.STORE.approve("reviewer", "limit-requests", first["version"], [appstore.APPROVER])
    changed = dict(app_fixture.FILES)
    changed["limit-requests.app.yaml"] = changed["limit-requests.app.yaml"].replace("title: Limit requests", "title: Temporary limits")
    stale = tools["propose_app"].execute({"files": changed})
    assert stale["stored"] is False and stale["error"]["code"] in ("RGK-217", "DRS-409")
    ok = tools["propose_app"].execute({"files": changed, "base": first["version"]})
    assert ok["stored"] and ok["base"] == first["version"]


# ---- drive, test, promote ------------------------------------------------------------------------------------------------

def stored(tools):
    return tools["propose_app"].execute({"files": app_fixture.FILES})["version"]


def test_test_app_runs_the_scenario_with_dry_run_writes_and_no_rows(case):
    _, tools, _ = case
    v = stored(tools)
    t = valid("test_app", tools["test_app"].execute({"app": "limit-requests", "version": v}))
    assert t["ok"], json.dumps(t["scenarios"], indent=1)
    assert t["count"] == 1 and t["assertions"]["failed"] == 0 and t["assertions"]["passed"] >= 10
    assert t["data"]["limit_use"]["synthetic"] is True and t["data"]["limit_use"]["rows"] == 5
    rowless(t, drive.synthetic_rows(risk_data.SCHEMAS["limit_use"]["columns"], 5))


def test_drive_app_judges_and_reports_failures(case):
    _, tools, _ = case
    v = stored(tools)
    d = valid("drive_app", tools["drive_app"].execute({"app": "limit-requests", "version": v, "steps": [
        {"open": "list"}, {"follow": {"panel": "items", "row": 1}, "expect": {"page": "list"}},
        {"submit": {"panel": "ask", "values": {"amount": 10, "reason": "r"}}, "expect": {"outcome": "sent", "dryRun": True}},
        {"expect": {"cell": "pending", "file": "carries the scenario mark"}}]}))
    assert d["dry_run"] is True and d["failed"] == 2 and d["not_judged"] == 1 and d["ok"] is False
    assert d["steps"][1]["assertions"][0]["result"] == "fail" and d["state"]["writes"] == 1
    bad = tools["drive_app"].execute({"app": "limit-requests", "version": v, "steps": [{"click": {"panel": "items"}}]})
    assert bad["error"]["code"] == "RGK-219"


def test_drive_needs_genui_drive(case, kit, monkeypatch):
    backend, tools, fake = case
    v = stored(tools)
    if backend == "drishti":
        monkeypatch.setenv("RACHANA_GENUI_DRISHTI_TOKEN", fake_drishti_apps.fake_drishti.LIMITED_TOKEN)
    else:
        kit.permissions = []
    r = tools["test_app"].execute({"app": "limit-requests", "version": v})
    assert r["error"]["code"] in ("RGK-216", "RGK-217")


def test_request_promotion(case):
    backend, tools, fake = case
    v = stored(tools)
    r = valid("request_promotion", tools["request_promotion"].execute({"app": "limit-requests", "version": v, "module": "banking"}))
    if backend == "standalone":
        assert r["requested"] is False and r["error"]["code"] == "RGK-218"
        return
    assert r["requested"] is False                                          # a draft is not promoted
    fake.approve("limit-requests", v)
    ok = tools["request_promotion"].execute({"app": "limit-requests", "version": v, "module": "banking"})
    assert ok["requested"] and ok["state"] == "requested" and "decides nothing" in ok["next"]


def test_check_code_gated_by_the_code_layer(case, kit):
    _, tools, _ = case
    r = valid("check_code", tools["check_code"].execute({"script": "0;", "declaration": {}}))
    assert r["ok"] is False and r["error"]["code"] == "RGK-214"


# ---- streaming on the Drishti backend (a fake model drives the three tools) ----------------------------------------------

class FakeModel:
    """A scripted model: a head, its panels (one refused once, then mended), the end."""

    def frames(self):
        yield "begin_ui", {"head": {"rachana": "1.5", "sutra": "limits-board", "version": 1, "title": {"id": "'Limits'"}}}
        yield "add_panel", {"panel": {"id": "a", "kind": "metric", "bad": True}}
        yield "add_panel", {"panel": {"id": "a", "kind": "metric"}}
        yield "add_panel", {"panel": {"id": "b", "kind": "table"}}
        yield "end_ui", {}


def test_streaming_on_the_drishti_backend_with_a_fake_model(kit, tools, fake, monkeypatch):
    kit.backend, kit.drishti_url = "drishti", fake.url
    monkeypatch.setenv("RACHANA_GENUI_DRISHTI_TOKEN", TOKEN)
    board, answers = None, []
    for tool, args in FakeModel().frames():
        if board:
            args = {**args, "board": board}
        out = tools[tool].execute(args)
        answers.append(out)
        board = board or out.get("board")
    assert answers[0]["streaming"] and answers[1]["accepted"] is False and answers[1]["problems"][0]["code"] == "RCH-5045"
    assert answers[2]["accepted"] and answers[-1]["published"] and answers[-1]["state"] == "done"
    assert "a value the agent never sees" not in json.dumps(answers)           # the ops (with rows) go to the board's readers only
    assert [r["path"] for r in fake.requests if "/streams" in r["path"]] == [
        "/api/v1/genui/streams", f"/api/v1/genui/streams/{board}/panels", f"/api/v1/genui/streams/{board}/panels",
        f"/api/v1/genui/streams/{board}/panels", f"/api/v1/genui/streams/{board}/end"]
    after = tools["add_panel"].execute({"board": board, "panel": {"id": "c", "kind": "metric"}})
    assert after["problems"][0]["code"] == "RGK-195"


def test_streaming_refused_when_ai_is_off_or_the_server_does_not_stream(kit, tools, fake, monkeypatch):
    kit.backend, kit.drishti_url = "drishti", fake.url
    monkeypatch.setenv("RACHANA_GENUI_DRISHTI_TOKEN", TOKEN)
    fake.has_streams = False
    assert tools["begin_ui"].execute({"head": {"sutra": "x"}})["error"]["code"] == "RGK-194"
    fake.ai = "off"
    assert tools["begin_ui"].execute({"head": {"sutra": "x"}})["error"]["code"] == "RGK-215"


# ---- the generated path of levels 1.11 and 1.12 ---------------------------------------------------------------------------

def test_generated_layers_cases():
    """spec/1/genui/generated-layers-cases.json (shared with a Drishti server's rules): RGK-210..214 and RGK-134, as card.generated_check decides them."""
    from drishti_rachana_genui import apps, checker
    doc = json.loads((ROOT / "spec" / "1" / "genui" / "generated-layers-cases.json").read_text(encoding="utf-8"))
    manifest = {k["kind"]: k for k in json.loads((KINDS / "drishti_kinds.json").read_text(encoding="utf-8"))["kinds"]}
    for c in doc["cases"]:
        ctx = {"layers": c["context"].get("layers"), "offered": c["context"].get("offered") or [], "manifest": manifest,
               "permissions": c["context"].get("permissions") or [], "check_code": c["context"].get("checkCode") or {},
               "core": checker.CORE_KINDS}
        got = sorted((p["code"], p["path"]) for p in card.generated_check(apps.load_yaml(c["sutra"]), ctx))
        want = sorted((e["code"], e["path"]) for e in c["expect"])
        assert got == want, c["id"]


def test_copy_of_examples_never_serves_a_broken_folder(kit, tmp_path):
    root = tmp_path / "ex"
    shutil.copytree(KINDS, root / "not-an-app")
    kit.examples = [str(root)]
    examples.reset()
    assert examples.search("", ["sutra", "elements", "code"]) == []


# ---- the generated path of level 1.13 -------------------------------------------------------------------------------------------

def test_generated_apps_1_13_cases():
    """spec/1/genui/generated-apps-1-13-cases.json: RGK-250..254 as apps113.generated_app_check decides them (the language codes the
    file also carries are the compiler's)."""
    from drishti_rachana_genui import apps, apps113
    doc = json.loads((ROOT / "spec" / "1" / "genui" / "generated-apps-1-13-cases.json").read_text(encoding="utf-8"))
    for c in doc["cases"]:
        ctx = c["context"]
        contracts = {k["name"]: k for k in (apps.load_yaml(ctx["actions"]) or {}).get("contracts", [])}
        got = sorted((p["code"], p["path"], p.get("file")) for p in apps113.generated_app_check(
            apps.load_yaml(c["sutra"]), apps.load_yaml(ctx["app"]), contracts, (ctx.get("site") or {}).get("bulkMaxRecords"), ctx.get("authorApps")))
        want = sorted((e["code"], e["path"], e.get("file")) for e in c["expect"] if e["code"].startswith("RGK-"))
        assert got == want, c["id"]
