# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The build loop's kit half (put_brief, plan_app, get_work_order, score_run) on the standalone backend: the brief checked and
stored, a person's approval before a plan (no tool approves), the plan checked and frozen whole or not at all, needs-mockup, the work order
as names and words, the rounds and budgets, the score row with unmeasured columns empty, the reference: refusal, the call log, and
no row in any brief, plan, work order or answer. Names are invented."""
import copy
import json
import sys
from pathlib import Path

import jsonschema
import pytest
import yaml

from conftest import KIT, load_tool
sys.path.insert(0, str(KIT / "tests" / "fixtures"))
import app_fixture  # noqa: E402
import risk_data  # noqa: E402
from drishti_rachana_genui import actions, build  # noqa: E402
from drishti_rachana_genui.backends import standalone  # noqa: E402
from drishti_rachana_genui.base import definition  # noqa: E402

NAMES = ("put_brief", "plan_app", "get_work_order", "score_run")
FOLDER = "limit-requests"
CANARY = "CANARY-5b1e77d0-not-for-logs"

BRIEF = {
    "brief": 3, "app": FOLDER, "purpose": "Desk heads ask for a temporary limit and follow its approval.",
    "readers": [{"role": "desk-head", "does": "asks for limits and follows requests"}, {"role": "limits.approve", "does": "decides requests"}],
    "pages": [{"id": "list", "title": "Limits", "archetype": "list-detail", "intents": ["table", "filter-owner"]},
              {"id": "request", "title": "Request", "args": [{"name": "id", "type": "text"}], "intents": ["form", "submit"]},
              {"id": "approvals", "title": "Approvals", "archetype": "approval-queue", "intents": ["queue"]}],
    "data": [{"use": "limit_use", "for": "the list and the queue"}],
    "actions": ["limits.request-temp"],
    "states": [{"id": "owner", "type": "text", "for": "the owner filter"}],
    "events": [{"name": "limit-changed", "fields": {"id": "text"}}],
    "acceptance": [{"id": "A1", "text": "A desk head sees every limit with what is used."},
                   {"id": "A2", "text": "A request asks for an amount and a reason and is sent as a dry run."},
                   {"id": "A3", "text": "Only a reader with limits.approve opens the approvals."}],
    "reference": None, "findings": [],
}


def plan_for(digest):
    return {"app-plan": 1, "brief": digest, "contracts": {"reads": ["limit_use"], "actions": ["limits.request-temp"]},
            "app": f"{FOLDER}.app.yaml",
            "pages": {"list": {"archetype": "list-detail@1", "layer": "core", "reads": ["limit_use"], "state": {"reads": ["owner"], "writes": ["owner"]},
                               "hears": ["limit-changed"], "goes": ["request"], "covers": ["A1"], "writer": "page"},
                      "request": {"archetype": "wizard@1", "layer": "core", "actions": ["limits.request-temp"], "args": ["id"],
                                  "fires": ["limit-changed"], "goes": ["list"], "covers": ["A2"], "writer": "page"},
                      "approvals": {"archetype": "approval-queue@1", "layer": "core", "reads": ["limit_use"], "covers": ["A3"], "writer": "page"}}}


@pytest.fixture
def t(kit):
    standalone.register_table("limit_use", risk_data.SCHEMAS["limit_use"]["columns"], "One row per limit.")
    actions.register_action(app_fixture.ACTION["name"], app_fixture.ACTION["words"], "write", app_fixture.ACTION["input"],
                            title=app_fixture.ACTION["title"])
    build.STORE.clear()
    out = {}
    for n in NAMES + ("propose_app",):
        mod = load_tool(n)
        out[n] = next(v for v in vars(mod).values() if isinstance(v, type) and getattr(v, "TOOL", "") == n)({})
    yield out
    build.STORE.clear()
    standalone.unregister_table("limit_use")
    actions.clear()


def valid(name, answer):
    jsonschema.validate(answer, definition(name)["outputSchema"])
    assert not _held(answer), f"{name} answered a row: {_held(answer)}"
    return answer


def _held(node, path=""):
    """Any key that holds rows or a record (the no-rows guard over an answer)."""
    if isinstance(node, dict):
        for k, v in node.items():
            if k in ("rows", "record", "records", "sample-row") and isinstance(v, (list, dict)):
                return f"{path}/{k}"
            got = _held(v, f"{path}/{k}")
            if got:
                return got
    elif isinstance(node, list):
        for i, v in enumerate(node):
            got = _held(v, f"{path}/{i}")
            if got:
                return got
    return ""


def approved(t):
    d = valid("put_brief", t["put_brief"].execute({"folder": FOLDER, "brief": BRIEF}))["digest"]
    build.STORE.approve_brief("local", FOLDER, d, "local")          # the host's screen, where a person reads it
    return d


def frozen(t):
    d = approved(t)
    out = valid("plan_app", t["plan_app"].execute({"folder": FOLDER, "plan": plan_for(d), "app": app_fixture.APP}))
    assert out["frozen"], out["problems"]
    return out


def codes(answer):
    return {p["code"] for p in answer.get("problems") or []} | ({answer["error"]["code"]} if answer.get("error") else set())


# ---- definitions -----------------------------------------------------------------------------------------------------------

def test_the_four_tools_are_defined_listed_and_their_examples_validate():
    plugin = json.loads((KIT / "plugin.json").read_text(encoding="utf-8"))
    for n in NAMES:
        d = definition(n)
        assert d["name"] == n and d["inputSchema"]["additionalProperties"] is False and n in plugin["tools"]
        jsonschema.Draft202012Validator.check_schema(d["inputSchema"])
        jsonschema.Draft202012Validator.check_schema(d["outputSchema"])
        for ex in d["inputSchema"]["examples"]:
            jsonschema.validate(ex, d["inputSchema"])
        module, _, cls = d["implementation"].partition(".")
        assert getattr(load_tool(module), cls).TOOL == n
    for f in (build.BRIEF_SCHEMA, build.PLAN_SCHEMA):
        jsonschema.Draft202012Validator.check_schema(json.loads(f.read_text(encoding="utf-8")))
    jsonschema.validate(BRIEF, json.loads(build.BRIEF_SCHEMA.read_text(encoding="utf-8")))
    jsonschema.validate(plan_for("sha256:" + "0" * 64), json.loads(build.PLAN_SCHEMA.read_text(encoding="utf-8")))


def test_no_tool_and_no_schema_approves_a_brief():
    """A shippable brief needs a person: approve_brief is the host's (build.py), never called from a tool or a backend method."""
    for f in list((KIT / "tools").glob("*.py")) + list((KIT / "drishti_rachana_genui" / "backends").glob("*.py")):
        assert "approve_brief(" not in f.read_text(encoding="utf-8"), f.name
    for n in NAMES:
        assert "approve" not in json.dumps(definition(n)["inputSchema"]["properties"])
    brief = json.loads(build.BRIEF_SCHEMA.read_text(encoding="utf-8"))
    assert not {"approved", "approved_by", "state", "shippable"} & set(brief["properties"]) and brief["additionalProperties"] is False


# ---- put_brief -------------------------------------------------------------------------------------------------------------

def test_put_brief_stores_a_brief_that_waits_for_a_person(t):
    out = valid("put_brief", t["put_brief"].execute({"folder": FOLDER, "brief": BRIEF}))
    assert out["stored"] and out["digest"].startswith("sha256:") and out["changed"] and not out["approved"] and not out["shippable"]
    assert out["pages"] == 3 and out["acceptance"] == 3 and not out["reference"]
    assert out["next"][0]["by"] == "person" and out["next"][0]["tool"] == ""
    again = t["put_brief"].execute({"folder": FOLDER, "brief": yaml.safe_dump(BRIEF)})          # YAML text: the same brief
    assert again["digest"] == out["digest"] and not again["changed"]


def test_put_brief_refuses_what_does_not_stand(t):
    def put(change):
        b = copy.deepcopy(BRIEF)
        change(b)
        return valid("put_brief", t["put_brief"].execute({"folder": FOLDER, "brief": b}))
    assert "RGK-260" in codes(put(lambda b: b.update(colour="blue")))
    assert "RGK-260" in codes(put(lambda b: b.update(app="other-app")))
    assert "RGK-260" in codes(put(lambda b: b["acceptance"].append({"id": "A1", "text": "twice"})))
    assert "RGK-261" in codes(put(lambda b: b.update(pages=[{"id": f"p{i}", "title": "P", "intents": ["x"]} for i in range(41)])))
    assert "RGK-261" in codes(put(lambda b: b["pages"][0].update(intents=[f"i{i}" for i in range(61)])))
    assert "RGK-261" in codes(put(lambda b: b["acceptance"][0].update(text="x" * 301)))
    rows = put(lambda b: b["pages"][0].update(rows=[{"LIMIT_NAME": CANARY}]))
    assert "RGK-110" in codes(rows) and not rows["stored"] and CANARY not in json.dumps(rows)
    assert "RGK-203" in codes(put(lambda b: b["actions"].append("limits.delete-all")))
    assert "RGK-111" in codes(put(lambda b: b["data"].append({"use": "salaries", "for": "nothing"})))
    assert build.STORE.get("local", FOLDER) is None


def test_put_brief_is_refused_with_ai_off(t, kit):
    kit.ai = False
    out = valid("put_brief", t["put_brief"].execute({"folder": FOLDER, "brief": BRIEF}))
    assert not out["stored"] and out["error"]["code"] == "RGK-215"


def test_a_changed_brief_voids_its_approval_and_its_plan(t):
    first = frozen(t)
    b = copy.deepcopy(BRIEF)
    b["purpose"] = "Desk heads ask for temporary limits."
    out = valid("put_brief", t["put_brief"].execute({"folder": FOLDER, "brief": b}))
    assert out["changed"] and not out["approved"] and out["voids"]["plan"] == first["digest"]
    assert "RGK-263" in codes(t["plan_app"].execute({"folder": FOLDER, "plan": plan_for(out["digest"]), "app": app_fixture.APP}))


def test_approval_is_a_persons_for_the_exact_brief():
    build.STORE.clear()
    b, _, _ = build.STORE.put_brief("ana", FOLDER, copy.deepcopy(BRIEF))
    with pytest.raises(ValueError, match="RGK-265"):
        build.STORE.approve_brief("ana", FOLDER, "sha256:" + "1" * 64, "ana")
    with pytest.raises(ValueError, match="RGK-263"):
        build.STORE.approve_brief("ana", FOLDER, b.brief_digest, "ben")
    assert not build.STORE.approve_brief("ana", FOLDER, b.brief_digest, "ana").reference
    assert build.STORE.get("ana", FOLDER).shippable and build.STORE.get("ben", FOLDER) is None
    build.STORE.clear()


# ---- plan_app --------------------------------------------------------------------------------------------------------------

def test_plan_app_needs_the_approved_brief_then_freezes_with_a_skeleton(t):
    d = valid("put_brief", t["put_brief"].execute({"folder": FOLDER, "brief": BRIEF}))["digest"]
    out = valid("plan_app", t["plan_app"].execute({"folder": FOLDER, "plan": plan_for(d), "app": app_fixture.APP}))
    assert not out["frozen"] and out["error"]["code"] == "RGK-263"
    build.STORE.approve_brief("local", FOLDER, d, "local")
    out = valid("plan_app", t["plan_app"].execute({"folder": FOLDER, "plan": yaml.safe_dump(plan_for(d)), "app": app_fixture.APP}))
    assert out["frozen"] and out["status"] == "frozen" and out["digest"].startswith("sha256:") and out["pages"] == ["approvals", "list", "request"]
    assert out["skeleton_proven"] is out["skeleton"]["compiled"]
    if not out["skeleton_proven"]:
        assert out["skeleton_note"] and "compile the skeleton" in out["next"][0]["words"]
    sk = out["skeleton"]
    assert sk["ok"] and sk["pages"] == 3
    assert sk["compiled"] or sk["compiled_note"]                     # never implied: without the engine the note says so
    assert [s["tool"] for s in out["next"] if s["tool"]] == ["get_work_order", "check_sutra"]
    again = valid("plan_app", t["plan_app"].execute({"folder": FOLDER, "plan": plan_for(d), "app": app_fixture.APP}))
    assert again["frozen"] and again["voids"]["plan"] == out["digest"]


def test_plan_app_refuses_a_plan_that_does_not_stand_and_freezes_nothing(t, monkeypatch):
    monkeypatch.setitem(build.BUDGETS, "plan_rounds", 50)             # many wrong plans in one test
    d = approved(t)

    def plan(change, app=app_fixture.APP):
        p = plan_for(d)
        change(p)
        return valid("plan_app", t["plan_app"].execute({"folder": FOLDER, "plan": p, "app": app}))
    assert "RGK-265" in codes(plan(lambda p: p.update(brief="sha256:" + "2" * 64)))
    assert "RGK-267" in codes(plan(lambda p: p["pages"]["list"].update(archetype="dashboard-of-dreams@1")))
    assert "RGK-269" in codes(plan(lambda p: p["pages"]["approvals"].update(covers=[])))
    assert "RGK-264" in codes(plan(lambda p: p["pages"]["list"].update(goes=["nowhere"])))
    assert "RGK-264" in codes(plan(lambda p: p["pages"]["list"].update(reads=["limit_use", "other"])))
    assert "RGK-264" in codes(plan(lambda p: p["pages"]["request"].update(args=[])))
    assert "RGK-264" in codes(plan(lambda p: p["pages"].pop("approvals")))
    assert "RGK-271" in codes(plan(lambda p: p["pages"]["list"].update(layer="code", why="a drawing no element offers")))
    assert "RGK-271" in codes(plan(lambda p: p["pages"]["list"].update(layer="code")))
    assert "RGK-111" in codes(plan(lambda p: p["contracts"].update(reads=["limit_use", "salaries"])))
    assert "RGK-264" in codes(plan(lambda p: None, app=app_fixture.APP.replace("actions: [limits.request-temp]", "actions: []")))
    assert "RGK-274" in codes(plan(lambda p: None, app=app_fixture.APP.replace("rachana: 1.10", "rachana: 1.9")))
    rows = plan(lambda p: p["pages"]["list"].update(record={"LIMIT_NAME": CANARY}))
    assert "RGK-110" in codes(rows) and CANARY not in json.dumps(rows)
    assert build.STORE.get("local", FOLDER).plan is None                # nothing was frozen in part
    assert build.STORE.get("local", FOLDER).refusals >= 3             # containment refusals are counted for the score


def test_three_plans_with_problems_end_the_planning(t):
    d = approved(t)
    bad = plan_for(d)
    bad["pages"]["approvals"]["covers"] = []
    for _ in range(3):
        assert t["plan_app"].execute({"folder": FOLDER, "plan": bad, "app": app_fixture.APP})["status"] == "problems"
    out = valid("plan_app", t["plan_app"].execute({"folder": FOLDER, "plan": plan_for(d), "app": app_fixture.APP}))
    assert out["status"] == "incomplete" and out["error"]["code"] == "RGK-272" and out["next"][0]["by"] == "person"


def test_plan_app_answers_needs_mockup_when_no_archetype_fits(t):
    d = approved(t)
    p = plan_for(d)
    p["pages"]["approvals"].update(archetype=None, mockup="a queue with a side-by-side change picture: no archetype shows two versions")
    out = valid("plan_app", t["plan_app"].execute({"folder": FOLDER, "plan": p, "app": app_fixture.APP}))
    assert not out["frozen"] and out["status"] == "needs-mockup" and out["error"]["code"] == "RGK-268"
    assert out["needs_mockup"] == [{"page": "approvals", "reason": p["pages"]["approvals"]["mockup"], "code": "RGK-268"}]
    assert out["next"][0]["by"] == "person" and "wizard@1" in out["archetypes"]


# ---- get_work_order --------------------------------------------------------------------------------------------------------

def test_work_order_is_the_plans_slice_for_one_page(t):
    assert valid("get_work_order", t["get_work_order"].execute({"folder": FOLDER, "page": "list"}))["error"]["code"] == "RGK-266"
    approved(t)
    assert valid("get_work_order", t["get_work_order"].execute({"folder": FOLDER, "page": "list"}))["error"]["code"] == "RGK-273"
    out = frozen(t)
    o = valid("get_work_order", t["get_work_order"].execute({"folder": FOLDER, "page": "request"}))
    assert o["plan"] == out["digest"] and o["file"] == "pages/limit-requests-request.sutra.yaml" and o["sutra"] == "limit-requests-request@1"
    assert o["role"] == "page" and o["round"] == 1 and o["layer"] == "core" and o["archetype"]["name"] == "wizard@1"
    assert [a["name"] for a in o["actions"]] == ["limits.request-temp"] and o["reads"] == []
    assert o["args"] == [{"name": "id", "type": "text"}] and [a["id"] for a in o["acceptance"]] == ["A2"]
    assert o["fires"] == [{"name": "limit-changed", "fields": {"id": "text"}}] and o["goes"] == ["list"]
    assert list(o["app_file"]) == [f"{FOLDER}.app.yaml"] and o["language"]["layers"] == ["sutra"]
    lst = valid("get_work_order", t["get_work_order"].execute({"folder": FOLDER, "page": "list"}))
    cols = lst["reads"][0]["columns"]
    assert lst["reads"][0]["table"] == "limit_use" and {"name", "type"} <= set(cols[0]) and set(cols[0]) <= {"name", "type", "words", "label", "mask", "masked", "ref"}
    assert lst["state"] == {"reads": [{"id": "owner", "type": "text"}], "writes": [{"id": "owner", "type": "text"}]}
    out = valid("get_work_order", t["get_work_order"].execute({"folder": FOLDER, "page": "settings"}))
    assert out["error"]["code"] == "RGK-270"


def test_work_order_language_says_the_applications_level(t):
    d = approved(t)
    app = app_fixture.APP.replace("rachana: 1.10", "rachana: 1.12")
    assert valid("plan_app", t["plan_app"].execute({"folder": FOLDER, "plan": plan_for(d), "app": app}))["frozen"]
    lang = valid("get_work_order", t["get_work_order"].execute({"folder": FOLDER, "page": "list"}))["language"]
    assert lang["level"] == "1.12" and "rachana: 1.12" in str(lang["profiles"])


def test_rounds_follow_d3_6_and_a_failed_page_makes_the_run_incomplete(t):
    frozen(t)
    wo = t["get_work_order"].execute
    assert wo({"folder": FOLDER, "page": "list", "role": "repair"})["error"]["code"] == "RGK-272"      # a repair follows a page round
    assert [wo({"folder": FOLDER, "page": "list"})["round"] for _ in range(6)] == [1, 2, 3, 4, 5, 6]
    assert wo({"folder": FOLDER, "page": "list"})["error"]["code"] == "RGK-272"
    assert wo({"folder": FOLDER, "page": "list", "role": "escalate"})["error"]["code"] == "RGK-272"    # escalation follows repair
    assert [wo({"folder": FOLDER, "page": "list", "role": "repair"})["round"] for _ in range(3)] == [1, 2, 3]
    e = valid("get_work_order", wo({"folder": FOLDER, "page": "list", "role": "escalate"}))
    assert e["role"] == "planner" and e["budget"]["escalations"] == 0
    f = valid("get_work_order", wo({"folder": FOLDER, "page": "list", "role": "escalate"}))
    assert f["error"]["code"] == "RGK-272" and f["incomplete"] and f["failed"] == ["list"]
    assert wo({"folder": FOLDER, "page": "list"})["error"]["code"] == "RGK-272"
    wo({"folder": FOLDER, "page": "request"})
    s = valid("score_run", t["score_run"].execute({"folder": FOLDER, "run": "r1"}))
    row = s["row"]
    assert row["run"] == "r1" and row["task"] == FOLDER and row["pages"] == 3 and row["layer"] == "core"
    assert row["rounds_max"] == 6 and row["rounds_median"] == 3.5 and row["repaired_pages"] == 1 and row["escalations"] == 1
    assert row["failed_pages"] == "" and "failed_pages" in s["not_measured"] and s["out_of_rounds"] == ["list"]
    assert s["complete"] is False and not s["corpus"]
    assert all(row[c] == "" for c in s["not_measured"]) and "tokens" in s["not_measured"] and "counts" in s["not_measured"]
    assert s["tsv"].count("\t") == len(build.COLUMNS) - 1 and s["header"].split("\t") == list(build.COLUMNS)


def test_the_call_budget_ends_a_run(t, monkeypatch):
    frozen(t)
    monkeypatch.setitem(build.BUDGETS, "calls", 3)                      # the plan_app call counted 1
    wo = t["get_work_order"].execute
    assert wo({"folder": FOLDER, "page": "list"})["round"] == 1 and wo({"folder": FOLDER, "page": "request"})["round"] == 1
    assert wo({"folder": FOLDER, "page": "approvals"})["error"]["code"] == "RGK-272"


# ---- reference: briefs -----------------------------------------------------------------------------------------------------

def test_a_reference_brief_plans_without_approval_and_is_never_proposed(t):
    b = copy.deepcopy(BRIEF)
    b["reference"] = {"screen": "admin/limits.html", "tests": ["test_limits_page.py::test_list"]}
    out = valid("put_brief", t["put_brief"].execute({"folder": FOLDER, "brief": b}))
    assert out["stored"] and out["reference"] and not out["shippable"] and out["next"][0]["tool"] == "plan_app"
    with pytest.raises(ValueError, match="RGK-262"):
        build.STORE.approve_brief("local", FOLDER, out["digest"], "local")
    assert t["plan_app"].execute({"folder": FOLDER, "plan": plan_for(out["digest"]), "app": app_fixture.APP})["frozen"]
    p = valid("propose_app", t["propose_app"].execute({"files": dict(app_fixture.FILES)}))
    assert not p["stored"] and p["error"]["code"] == "RGK-262"
    s = t["score_run"].execute({"folder": FOLDER})
    assert s["corpus"] and s["complete"] == "not-judged" and s["run"].startswith(f"{FOLDER}-")      # no page written: never complete
    b["reference"] = None                                               # a person's decision clears it: the folder is a shippable one again
    t["put_brief"].execute({"folder": FOLDER, "brief": b})
    assert not build.STORE.is_reference("local", FOLDER)


# ---- backends, the call log ------------------------------------------------------------------------------------------------

def test_the_drishti_backend_says_it_keeps_no_build_folders_yet(t, kit):
    kit.backend = "drishti"
    for n, args in (("put_brief", {"folder": FOLDER, "brief": BRIEF}), ("score_run", {"folder": FOLDER})):
        out = valid(n, t[n].execute(args))
        assert out["error"]["code"] == "RGK-275"


def test_the_call_log_holds_no_brief_text(t, kit, tmp_path):
    kit.call_log_folder = str(tmp_path / "calls")
    b = copy.deepcopy(BRIEF)
    b["purpose"] = f"Desk heads ask for limits {CANARY}"
    d = t["put_brief"].execute({"folder": FOLDER, "brief": b})["digest"]
    build.STORE.approve_brief("local", FOLDER, d, "local")
    t["plan_app"].execute({"folder": FOLDER, "plan": plan_for(d), "app": app_fixture.APP})
    t["get_work_order"].execute({"folder": FOLDER, "page": "nowhere"})
    text = "".join(f.read_text(encoding="utf-8") for f in sorted(Path(kit.call_log_folder).glob("*")))
    lines = [json.loads(x) for x in text.splitlines()]
    assert [x["tool"] for x in lines] == ["put_brief", "plan_app", "get_work_order"]
    assert [x["outcome"] for x in lines] == ["ok", "ok", "RGK-270"]
    assert CANARY not in text and "Desk heads" not in text and FOLDER not in text


def test_a_reference_brief_is_one_persons_and_never_blocks_another(t, monkeypatch):
    from drishti_rachana_genui import audit
    b = copy.deepcopy(BRIEF)
    b["reference"] = {"screen": "admin/limits.html"}
    monkeypatch.setattr(audit, "caller", lambda: "ana")
    t["put_brief"].execute({"folder": FOLDER, "brief": b})
    assert t["propose_app"].execute({"files": dict(app_fixture.FILES)})["error"]["code"] == "RGK-262"
    monkeypatch.setattr(audit, "caller", lambda: "ben")
    p = t["propose_app"].execute({"files": dict(app_fixture.FILES)})
    assert p["stored"] and "error" not in p and "evaluation" not in json.dumps(p)
    assert build.STORE.is_reference("ana", FOLDER) and not build.STORE.is_reference("ben", FOLDER)


def test_a_changed_brief_keeps_the_spent_calls(t, monkeypatch):
    frozen(t)
    t["get_work_order"].execute({"folder": FOLDER, "page": "list"})
    spent = build.STORE.get("local", FOLDER).calls
    b = copy.deepcopy(BRIEF)
    b["purpose"] = "Another purpose."
    t["put_brief"].execute({"folder": FOLDER, "brief": b})
    assert build.STORE.get("local", FOLDER).calls == spent == 2


def test_approvals_and_refusals_are_audited(t):
    seen = []
    from drishti_rachana_genui import audit
    audit.add_hook(seen.append)
    try:
        d = t["put_brief"].execute({"folder": FOLDER, "brief": BRIEF})["digest"]
        with pytest.raises(ValueError):
            build.STORE.approve_brief("local", FOLDER, d, "someone-else")
        build.STORE.approve_brief("local", FOLDER, d, "local")
    finally:
        audit.remove_hook(seen.append)
    ev = [(e["ok"], e.get("code")) for e in seen if e["event"] == "rachana.genui.approve-brief"]
    assert ev == [(False, "RGK-263"), (True, None)]


def test_the_stub_title_is_the_page_id_never_brief_text():
    b = copy.deepcopy(BRIEF)
    b["pages"][0]["title"] = "Limits' + app.state.owner + '"
    files = build.skeleton(plan_for("sha256:" + "0" * 64), b, app_fixture.APP)
    page = files["pages/limit-requests-list.sutra.yaml"]
    assert "title: {id: \"'list'\"}" in page and "app.state" not in page
