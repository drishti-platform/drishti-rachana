# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Corrections of the application tools, one test or more per finding: the compiler's page names on V8 (3.1), versions
never overwritten across callers (3.2), the second draft rebased, not stuck (3.3), limits and missing pages (3.4), any malformed YAML one
refusal (3.5), the server's base and visibility rules and the page rules on application pages (3.6), honest answers (3.7), path segments,
the per-person cap and a bounded diff (3.8)."""
import sys
import time

import pytest

from conftest import KIT
sys.path.insert(0, str(KIT / "tests" / "fixtures"))
import app_fixture  # noqa: E402
import node_engine  # noqa: E402
from drishti_rachana_genui import apps, appstore, checker, drive, tooling  # noqa: E402
from test_app_tools import case, fake, tools, valid  # noqa: E402,F401 - the shared fixtures

NAME = "limit-requests"


@pytest.fixture(autouse=True)
def host(request):
    """The standalone host of the fixture: its table and its action contract (the case fixture registers its own)."""
    if "case" in request.fixturenames:
        yield
        return
    from drishti_rachana_genui import actions
    from drishti_rachana_genui.backends import standalone
    import risk_data
    standalone.register_table("limit_use", risk_data.SCHEMAS["limit_use"]["columns"], "One row per limit.")
    actions.register_action(app_fixture.ACTION["name"], app_fixture.ACTION["words"], "write", app_fixture.ACTION["input"])
    yield
    standalone.unregister_table("limit_use")
    actions.clear()
    appstore.STORE.clear()


def changed(title: str) -> dict:
    f = dict(app_fixture.FILES)
    f[f"{NAME}.app.yaml"] = f[f"{NAME}.app.yaml"].replace("title: Limit requests", f"title: {title}")
    return f


def checked(files: dict) -> dict:
    c = appstore.check(files)
    assert c["ok"], c["problems"]
    return c


# ---- 3.1 the compiler's page names --------------------------------------------------------------------------------------------

class NamingEngine:
    """The compiler's naming rule only: a page is <name>.v<N>.sutra.yaml (else RCH-2141); one problem on a named page, to see the way back."""

    def __init__(self, fail_on: str = ""):
        self.fail_on, self.seen = fail_on, None

    def levels(self):
        return {"default": "1.10", "levels": ["1.9", "1.10"]}

    def _call(self, fn, req):
        self.seen = req
        bad = [p for p in req["files"] if not p.endswith(".v1.sutra.yaml")]
        probs = [{"code": "RCH-2141", "severity": "error", "file": req["file"], "message": f"no page {p}"} for p in bad]
        if self.fail_on:
            probs.append({"code": "RCH-2180", "severity": "error", "file": self.fail_on, "message": "a page problem", "path": "/panels/0"})
        return {"problems": probs}


def test_3_1_pages_go_to_the_compiler_under_its_names_and_problems_come_back(monkeypatch):
    eng = NamingEngine(fail_on="limit-requests-list.v1.sutra.yaml")
    monkeypatch.setattr(checker, "engine", lambda: eng)
    r = appstore.check(app_fixture.FILES)
    assert sorted(eng.seen["files"]) == ["limit-requests-approvals.v1.sutra.yaml", "limit-requests-list.v1.sutra.yaml",
                                         "limit-requests-request.v1.sutra.yaml"]
    assert r["compiled"] is True and [(p["code"], p["file"]) for p in r["problems"]] == [("RCH-2180", "pages/limit-requests-list.sutra.yaml")]


def test_3_1_version_two_of_a_page_is_named_v2():
    f = dict(app_fixture.FILES)
    f["pages/limit-requests-list.sutra.yaml"] = f["pages/limit-requests-list.sutra.yaml"].replace("version: 1", "version: 2")
    pages, back = appstore.compiler_names(f)
    assert "limit-requests-list.v2.sutra.yaml" in pages and back["limit-requests-list.v2.sutra.yaml"] == "pages/limit-requests-list.sutra.yaml"


@pytest.mark.skipif(not node_engine.available(), reason="needs Node and the built tools bundle")
def test_3_1_a_valid_application_compiles_on_v8(monkeypatch):
    """The real compiler (the tools bundle on V8, through Node): the fixture compiles clean; before the fix it was RCH-2141 three times."""
    eng = node_engine.NodeEngine()
    monkeypatch.setattr(checker, "engine", lambda: eng)
    r = appstore.check(app_fixture.FILES)
    assert r["compiled"] is True and r["ok"] is True, r["problems"]


def test_3_7_an_engine_failure_is_a_problem_never_ok(monkeypatch):
    class Broken(NamingEngine):
        def _call(self, fn, req):
            raise RuntimeError("isolate out of memory")

    monkeypatch.setattr(checker, "engine", lambda: Broken())
    r = appstore.check(app_fixture.FILES)
    assert r["ok"] is False and r["compiled"] is False and r["problems"][0]["code"] == "RCH-2001"

    class Old(NamingEngine):                                       # a bundle without the application levels: host checks only, said
        def levels(self):
            return {"default": "1.9", "levels": ["1.8", "1.9"]}

    monkeypatch.setattr(checker, "engine", lambda: Old())
    r = appstore.check(app_fixture.FILES)
    assert r["ok"] is True and r["compiled"] is False and r["compiled_note"]


# ---- 3.2 / 3.3 the store -------------------------------------------------------------------------------------------------------

def test_3_2_another_callers_preview_never_replaces_an_approved_version(kit):
    s = appstore.AppStore()
    c = checked(app_fixture.FILES)
    a = s.put("alice", c, app_fixture.FILES, appstore.DRAFT, None, perms=[])
    s.propose("alice", NAME, a["version"])
    s.approve("rachel", NAME, a["version"], [appstore.APPROVER])
    p = s.put("bob", c, app_fixture.FILES, appstore.EPHEMERAL, None, perms=[])        # bob may open it (no requires): sees the approved one
    assert p["state"] == appstore.APPROVED and p["author"] == "alice"
    again = s.put("alice", c, app_fixture.FILES, appstore.DRAFT, a["version"], perms=[])  # a re-send never turns approved into draft
    assert again["state"] == appstore.APPROVED and s.approved(NAME)["version"] == a["version"]
    answer = tooling.proposal(again, None, None, c)
    assert answer["stored"] is False and answer["exists"] is True and "nothing was stored" in answer["exists_note"]


def test_3_2_drafts_are_kept_per_author(kit):
    s = appstore.AppStore()
    c = checked(app_fixture.FILES)
    a = s.put("alice", c, app_fixture.FILES, appstore.DRAFT, None, "alice's", perms=[])
    b = s.put("bob", c, app_fixture.FILES, appstore.EPHEMERAL, None, perms=[])
    assert a is not b and a["author"] == "alice" and a["state"] == appstore.DRAFT and b["author"] == "bob"
    assert s.get("alice", NAME, a["version"], [])["note"] == "alice's"
    assert s.put("alice", c, app_fixture.FILES, appstore.EPHEMERAL, None, perms=[])["state"] == appstore.DRAFT   # no downgrade
    s.propose("alice", NAME, a["version"])
    with pytest.raises(ValueError, match="RGK-217"):                 # bob's preview cannot become a second proposal of the same content
        b2 = s.put("bob", c, app_fixture.FILES, appstore.DRAFT, None, perms=[])
        s.propose("bob", NAME, b2["version"])


def test_3_3_a_second_draft_made_before_an_approval_is_rebased_not_stuck(kit):
    s = appstore.AppStore()
    ca, fb = checked(app_fixture.FILES), changed("Second draft")
    cb = checked(fb)
    a = s.put("alice", ca, app_fixture.FILES, appstore.DRAFT, None, perms=[])
    b = s.put("alice", cb, fb, appstore.DRAFT, None, perms=[])
    s.propose("alice", NAME, a["version"])
    s.approve("rachel", NAME, a["version"], [appstore.APPROVER])
    with pytest.raises(ValueError, match="stale"):
        s.propose("alice", NAME, b["version"])
    rebased = s.put("alice", cb, fb, appstore.DRAFT, a["version"], perms=[])
    assert rebased["base"] == a["version"]
    assert s.propose("alice", NAME, b["version"])["state"] == appstore.PROPOSED


def test_3_3_the_second_draft_on_both_backends(case):
    backend, t, fake = case
    first = t["propose_app"].execute({"files": app_fixture.FILES})
    second = t["propose_app"].execute({"files": changed("Second draft")})
    assert second["stored"] and second["base"] is None
    if backend == "drishti":
        fake.approve(NAME, first["version"])
    else:
        appstore.STORE.propose("local", NAME, first["version"])
        appstore.STORE.approve("rachel", NAME, first["version"], [appstore.APPROVER])
    again = valid("propose_app", t["propose_app"].execute({"files": changed("Second draft"), "base": first["version"]}))
    assert again["stored"] and again["version"] == second["version"] and again["base"] == first["version"]


# ---- 3.6 the server's rules ----------------------------------------------------------------------------------------------------

def test_3_6_base_rule_as_the_server(kit):
    s = appstore.AppStore()
    c = checked(app_fixture.FILES)
    with pytest.raises(ValueError, match="RGK-217"):                 # a name never stored takes no base
        s.put("alice", c, app_fixture.FILES, appstore.DRAFT, "0" * 64, perms=[])
    a = s.put("alice", c, app_fixture.FILES, appstore.DRAFT, None, perms=[])
    cb = checked(changed("B"))
    with pytest.raises(ValueError, match="RGK-217"):                 # bob cannot name alice's draft as his base
        s.put("bob", cb, changed("B"), appstore.DRAFT, a["version"], perms=[])
    s.propose("alice", NAME, a["version"])
    s.approve("rachel", NAME, a["version"], [appstore.APPROVER])
    with pytest.raises(ValueError, match="approved version"):
        s.put("bob", cb, changed("B"), appstore.DRAFT, None, perms=[])
    assert s.put("bob", cb, changed("B"), appstore.DRAFT, a["version"], perms=[])["base"] == a["version"]


def test_3_6_visibility_as_the_server(kit):
    s = appstore.AppStore()
    f = dict(app_fixture.FILES)
    f[f"{NAME}.app.yaml"] = f[f"{NAME}.app.yaml"].replace("actions: [limits.request-temp]", "actions: [limits.request-temp]\nrequires: [limits.read]")
    c = checked(f)
    a = s.put("alice", c, f, appstore.DRAFT, None, perms=[])
    assert s.get("bob", NAME, a["version"], [appstore.APPROVER]) is None            # a draft: its author only
    s.propose("alice", NAME, a["version"])
    assert s.get("bob", NAME, a["version"], []) is None                             # proposed: not for everyone
    assert s.get("rachel", NAME, a["version"], [appstore.APPROVER]) is not None
    s.approve("rachel", NAME, a["version"], [appstore.APPROVER])
    assert s.get("bob", NAME, a["version"], []) is None                             # approved: needs what it requires
    assert s.get("bob", NAME, a["version"], ["limits.read"]) is not None
    assert s.approved(NAME, "bob", []) is None and NAME not in s.list("bob", [])
    with pytest.raises(ValueError, match="may not approve"):
        s.approve("bob", NAME, a["version"], [])


def test_3_6_markup_host_kinds_and_hand_written_links_on_application_pages(kit):
    f = dict(app_fixture.FILES)
    page = "pages/limit-requests-approvals.sutra.yaml"
    f[page] = f[page].replace("  title: Waiting", "  title: <script>x</script>\n  link: {kind: trade, id: '@.LIMIT_NAME'}") \
                     .replace("kind: table", "kind: bi.report")
    r = appstore.check(f)
    codes = {(p["code"], p["file"]) for p in r["problems"]}
    assert {("RGK-130", page), ("RGK-134", page), ("RGK-135", page)} <= codes
    assert appstore.check(app_fixture.FILES)["ok"]                    # link: {page, args} is an application's route: allowed


def test_3_6_the_driven_reader_holds_only_what_the_server_says(kit, tools, fake, monkeypatch):
    from drishti_rachana_genui.backends.drishti import DrishtiBackend
    kit.backend, kit.drishti_url = "drishti", fake.url
    monkeypatch.setenv("RACHANA_GENUI_DRISHTI_TOKEN", fake_token())
    folder, _ = apps.read(app_fixture.FILES)
    d = DrishtiBackend()
    assert d._held(folder) == []                                      # a server that does not say: none assumed
    fake.permissions = ["limits.approve"]
    assert d._held(folder) == ["limits.approve"]


def fake_token():
    import fake_drishti_apps
    return fake_drishti_apps.DRIVE_TOKEN


# ---- 3.4 limits and unreadable versions ----------------------------------------------------------------------------------------

def test_3_4_raised_limits_on_the_server_are_used_by_the_kit(kit, tools, fake, monkeypatch):
    kit.backend, kit.drishti_url = "drishti", fake.url
    monkeypatch.setenv("RACHANA_GENUI_DRISHTI_TOKEN", fake_token())
    fake.limits = {"pages": 20, "panels_per_page": 60}
    f = dict(app_fixture.FILES)
    extra = "".join(f"  p{i}: {{sutra: limit-requests-p{i}@1, title: P{i}}}\n" for i in range(12))
    f[f"{NAME}.app.yaml"] = f[f"{NAME}.app.yaml"].replace("nav:\n", extra + "nav:\n")
    for i in range(12):
        f[f"pages/limit-requests-p{i}.sutra.yaml"] = f"rachana: 1.10\nsutra: limit-requests-p{i}\nversion: 1\napp: {NAME}\npanels:\n- {{id: m, kind: markdown, text: hi}}\n"
    p = tools["preview_app"].execute({"files": f})
    assert p["previewed"] is True and len(p["smoke"]["pages"]) == 15, p
    i = tools["inspect_app"].execute({"files": f})
    assert i["ok"] is True


def test_3_4_a_kept_version_that_no_longer_reads_is_said_not_a_crash(case, kit):
    backend, t, fake = case
    v = t["propose_app"].execute({"files": app_fixture.FILES})["version"]
    if backend == "drishti":
        fake.versions[v]["files"].pop("pages/limit-requests-approvals.sutra.yaml")
    else:
        kit.max_app_pages = 2
    r = t["inspect_app"].execute({"app": NAME, "version": v})
    assert r["ok"] is False and r["problems"]


# ---- 3.5 malformed YAML ----------------------------------------------------------------------------------------------------------

@pytest.mark.parametrize("text", ["a: 1\nb: [1, 2\n", "? [a, b]\n: 1\n", "a: " + "[" * 60 + "]" * 60 + "\n",
                                  "a: " + "9" * 5000 + "\n", "a: &x 1\nb: *x\n"])
def test_3_5_any_malformed_file_is_rch_2001(text):
    f = dict(app_fixture.FILES)
    f["pages/limit-requests-approvals.sutra.yaml"] = text
    folder, problems = apps.read(f)
    assert folder is None and [p["code"] for p in problems] == ["RCH-2001"]
    assert apps.read_scenario("s", text)["ok"] is False


def test_3_5_an_unquoted_date_stays_text():
    assert apps.load_yaml("on: 2026-12-29\n") == {"on": "2026-12-29"}


def test_3_5_a_scenario_with_an_unquoted_date_runs_on_both_backends(case):
    backend, t, fake = case
    f = dict(app_fixture.FILES)
    f["tests/request.scenario.yaml"] = app_fixture.SCENARIO.replace("reason: Quarter end", "reason: 2026-12-31")
    v = t["propose_app"].execute({"files": f})["version"]
    r = t["test_app"].execute({"app": NAME, "version": v})
    assert r["count"] == 1 and "error" not in r


# ---- 3.7 honest answers ----------------------------------------------------------------------------------------------------------

def test_3_7_options_from_the_server_are_the_allowed_values():
    a = tooling.action_shape({"id": "x", "input": [{"id": "kind", "type": "text", "options": [{"value": "A", "label": "a"}, "B"]}]})
    assert a["input"][0]["values"] == ["A", "B"]


def test_3_7_an_unreadable_expression_is_not_sent_and_not_judged(kit):
    folder, _ = apps.read(app_fixture.FILES)
    sent = []
    s = drive.Session(folder, {}, lambda a, v: sent.append(v) or {"outcome": "refused"}, [])
    notes = []
    s.write("limits.request-temp", {"limit": drive.Unread("lookup(@.X)"), "amount": 1}, notes)
    assert sent == [] and "not judged" in notes[0]
    assert s.judge({"outcome": "refused"})[0]["result"] == "not-judged"
    assert s.value("12") == 12 and isinstance(s.value("upper(@.X)"), drive.Unread)


def test_3_7_a_scenario_with_nothing_judged_is_not_a_pass(kit):
    f = dict(app_fixture.FILES)
    f["tests/request.scenario.yaml"] = "scenario: nothing\nsteps:\n- open: list\n- expect: {file: carries the scenario mark}\n"
    folder, _ = apps.read(f)
    r = tooling.run_scenarios(folder, {}, lambda a, v: {"outcome": "sent"}, [])
    assert r[0]["ok"] is False and r[0]["judged"] is False and r[0]["note"], r


def test_3_7_an_action_is_found_among_the_page_tools(kit):
    folder, _ = apps.read(app_fixture.FILES)
    s = drive.Session(folder, {}, lambda a, v: {"outcome": "sent"}, [])
    s.page = next(iter(s.pages))
    s.root()["page"] = {"tools": [{"id": "new", "label": "New account", "do": [{"open": "new"}]}]}
    assert s.step({"action": "New account"})["ok"] and s.overlay == "new"


def test_3_7_dry_run_is_not_judged_when_nothing_was_sent(kit):
    f = dict(app_fixture.FILES)
    f["tests/request.scenario.yaml"] = "scenario: unread\nsteps:\n- open: list\n- expect: {dryRun: true}\n"
    folder, _ = apps.read(f)
    s = drive.Session(folder, {}, lambda a, v: {"outcome": "sent"}, [])
    s.write("limits.request-temp", {"limit": drive.Unread("lookup(@.X)")}, [])
    assert s.judge({"dryRun": True})[0]["result"] == "not-judged"
    r = drive.run(s, [{"expect": {"dryRun": True}}])
    assert r["passed"] == 0 and r["not_judged"] == 1


def test_3_7_the_empty_list_is_a_literal(kit):
    folder, _ = apps.read(app_fixture.FILES)
    s = drive.Session(folder, {}, lambda a, v: {"outcome": "sent"}, [])
    assert s.value("[]") == [] and isinstance(s.value("union(@.a, [])"), drive.Unread)


def test_3_7_an_effects_when_is_read_or_not_judged(kit):
    folder, _ = apps.read(app_fixture.FILES)
    sent = []
    s = drive.Session(folder, {}, lambda a, v: sent.append(a) or {"outcome": "sent"}, [])
    s.event = {"what": "b", "limit": "L1"}
    s.effects([{"host": "x.a", "with": {"limit": "event.limit"}, "when": "event.what == 'a'"},
               {"host": "x.b", "with": {"limit": "event.limit"}, "when": "event.what == 'b'"},
               {"host": "x.c", "with": {"limit": "event.limit"}, "when": "event.what != 'b'"}], [])
    assert sent == ["x.b"] and s.outcome == "sent"
    s.row = {"ID": None}
    s.effects([{"open": "about", "when": "@.ID != null"}], [])
    assert s.overlay is None
    notes = []
    s.effects([{"host": "x.d", "with": {"limit": "event.limit"}, "when": "contains(event.what, 'b')"}], notes)
    assert sent == ["x.b"] and "not judged" in notes[0]
    assert s.judge({"outcome": "sent"})[0]["result"] == "not-judged"


def test_3_7_a_click_on_rows_of_an_expression_is_not_judged(kit):
    folder, _ = apps.read(app_fixture.FILES)
    s = drive.Session(folder, {}, lambda a, v: {"outcome": "sent"}, [])
    s.page = next(iter(s.pages))
    panel = next(iter(s.panels().values()))
    panel["rows"], panel["on"] = "map($.items, lambda r: r)", {"row-click": [{"open": "about"}]}
    r = drive.run(s, [{"click": {"panel": panel["id"], "row": 1}}, {"expect": {"overlay": "about"}}])
    assert r["failed"] == 0 and r["passed"] == 0 and r["not_judged"] == 1 and "not judged" in r["steps"][0]["notes"][0]
    panel["rows"] = "$.items"
    r = drive.run(s, [{"click": {"panel": panel["id"], "row": 1}}])
    assert r["failed"] == 1, r                         # rows the runner reads, and none: a click on row 1 fails as before


# ---- 3.8 segments, cap, diff ---------------------------------------------------------------------------------------------------

def test_3_8_names_with_dots_never_reach_a_path(kit, tools, fake, monkeypatch):
    kit.backend, kit.drishti_url = "drishti", fake.url
    monkeypatch.setenv("RACHANA_GENUI_DRISHTI_TOKEN", fake_token())
    before = len(fake.calls) if hasattr(fake, "calls") else None
    assert tools["describe_actions"].execute({"name": ".."})["error"]["code"] == "RGK-182"
    assert tools["get_element"].execute({"kind": "el..."})["found"] is False
    assert tools["add_panel"].execute({"board": "..", "panel": {}})["accepted"] is False
    if before is not None:
        assert len(fake.calls) == before


def test_3_8_the_cap_is_per_person_and_previews_make_room(kit):
    kit.max_apps = 2
    s = appstore.AppStore()
    cs = [(checked(changed(f"T{i}")), changed(f"T{i}")) for i in range(4)]
    s.put("alice", cs[0][0], cs[0][1], appstore.EPHEMERAL, None, perms=[])
    s.put("alice", cs[1][0], cs[1][1], appstore.DRAFT, None, perms=[])
    s.put("alice", cs[2][0], cs[2][1], appstore.DRAFT, None, perms=[])     # the oldest preview makes room
    with pytest.raises(ValueError, match="RGK-202"):
        s.put("alice", cs[3][0], cs[3][1], appstore.DRAFT, None, perms=[])
    assert s.put("bob", cs[3][0], cs[3][1], appstore.DRAFT, None, perms=[])["author"] == "bob"   # one person's cap is not another's
    assert s.delete("alice", NAME, cs[1][0]["version"]) is True
    assert s.put("alice", cs[3][0], cs[3][1], appstore.DRAFT, None, perms=[])["author"] == "alice"


def test_3_8_the_line_diff_is_bounded_and_keeps_head_and_tail():
    a = "\n".join(f"a{i}" for i in range(3000))
    b = "\n".join(f"b{i}" for i in range(3000))
    t = time.time()
    rows = apps.line_diff("head\n" + a + "\ntail", "head\n" + b + "\ntail")["rows"]
    assert time.time() - t < 2
    assert rows[0] == {"op": "same", "text": "head", "left": 1, "right": 1} and rows[-1]["op"] == "same" and rows[-1]["right"] == 3002
    assert sum(r["op"] == "removed" for r in rows) == 3000 and sum(r["op"] == "added" for r in rows) == 3000
    small = apps.line_diff("x\ny\nz", "x\nY\nz")["rows"]
    assert [r["op"] for r in small] == ["same", "removed", "added", "same"]


# ---- further corrections -------------------------------------------------------------------------------------------------------------------

def test_r2_a_state_set_from_an_unreadable_expression_is_unknown_never_true(kit):
    folder, _ = apps.read(app_fixture.FILES)
    s = drive.Session(folder, {}, lambda a, v: {"outcome": "sent"}, [])
    notes = []
    s.effects([{"set": {"state": "app.state.owner", "to": "lookup(@.X)"}}], notes)
    assert s.state.get("owner") is False and "not judged" in notes[0]
    assert s.judge({"state": "app.state.owner set"})[0]["result"] == "not-judged"
    assert s.summary()["state"]["owner"] == "unknown" and isinstance(s.value("app.state.owner"), drive.Unread)
    s.effects([{"clear": "app.state.owner"}], notes)
    assert s.judge({"state": "app.state.owner empty"})[0]["result"] == "pass"


def test_r2_rgk_212_is_check_codes_ladder(kit):
    from drishti_rachana_genui import card, elements
    page = {"panels": [{"id": "c", "kind": "code", "bundle": "sha256:" + "a" * 64, "reads": {"rows": "lim"}}]}
    ctx = {"layers": ["sutra", "code"], "permissions": ["genui:code"], "check_code": {}}
    elements.remember_code_facts("sha256:" + "a" * 64, {"ok": True, "ladder": "the code panel draws without interaction: write a table"})
    ctx["check_code"] = elements.code_facts()
    assert [(p["code"], p["message"]) for p in card.generated_check(page, ctx)] == [("RGK-212", "the code panel draws without interaction: write a table")]
    elements.remember_code_facts("sha256:" + "a" * 64, {"ok": True, "ladder": None})
    ctx["check_code"] = elements.code_facts()
    assert card.generated_check(page, ctx) == []
    elements.remember_code_facts("sha256:" + "a" * 64, {"ok": True, "facts": {}})          # an older report: undecided, nothing refused
    ctx["check_code"] = elements.code_facts()
    assert card.generated_check(page, ctx) == []


def test_r2_the_fake_server_shows_proposals_to_approvers_only(case):
    backend, t, fake = case
    if backend != "drishti":
        return
    v = t["propose_app"].execute({"files": app_fixture.FILES})["version"]
    fake.versions[v]["state"] = "proposed"
    fake.versions[v]["author"] = "carol"
    assert fake.sees(fake.versions[v]) is False
    fake.approvers = {fake.who()}
    assert fake.sees(fake.versions[v]) is True
