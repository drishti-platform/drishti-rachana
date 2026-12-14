# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The evaluation runner's own cases: the set is well formed, the assertions mean what they say, the harness runs a task end to end (a
repair, the floor, a decline), a recorded run replays offline and notices a change, and the committed recording replays clean.
Needs Node and the tools bundle (python3 tools/js/build_js.py) for the cases that compile; those are skipped, with the reason, without."""
import json
import re
from collections import Counter
import shutil
import subprocess
import sys
from pathlib import Path

import pytest

EVAL = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(EVAL))
import rachana_eval as ev  # noqa: E402
import taskset as ts  # noqa: E402

HAVE_ENGINE = shutil.which("node") is not None and ev.BUNDLE.is_file()
needs_engine = pytest.mark.skipif(not HAVE_ENGINE, reason="node or the tools bundle is missing (python3 tools/js/build_js.py)")
TASKS = ev.load_tasks()
RECORDING = EVAL / "replays" / "mock.jsonl"


@pytest.fixture(scope="module")
def harness():
    h = ev.Harness()
    yield h
    h.engine.close()


# ---- the set ------------------------------------------------------------------------------------------------------------------------
def test_the_set_is_well_formed():
    kinds = Counter(t["kind"] for t in TASKS)
    assert dict(kinds) == {"seed": 64, "fragment": 240, "hard": 53, "ending": 40}              # hard: 53 of the 56 recipes build (test_hand_tasks.NOT_BUILT)
    assert ts.validate_set(TASKS) == []
    assert len({t["id"] for t in TASKS}) == len(TASKS)
    assert len({t["category"] for t in TASKS if t["kind"] == "seed"}) >= 12                      # market risk, credit, sales, operations, health, news, ...
    assert sum(1 for t in TASKS if len((t["mock"]).get("attempts", [])) > 1) >= 12               # the repair loop is exercised
    assert sum(1 for t in TASKS if not ts.answerable(t)) >= 45                                   # the endings
    assert {t["level"] for t in TASKS} <= ts.known_levels()


def test_fixtures_are_current_and_synthetic():
    out = subprocess.run([sys.executable, str(EVAL / "make_fixtures.py"), "--check"], capture_output=True, text=True)
    assert out.returncode == 0, out.stderr


# ---- the assertions -----------------------------------------------------------------------------------------------------------------
VM = {"panels": [
    {"id": "bars", "kind": "hbar", "title": "VaR by desk", "data": {"bars": [{"label": "FX", "value": 5.0, "text": "5"}, {"label": "Rates", "value": 3.0, "text": "3"}]}},
    {"id": "t", "kind": "table", "title": "Limits", "data": {"rows": [{"cells": [{"text": "Alpha"}, {"text": "1,250,000"}]}, {"cells": [{"text": "Beta"}, {"text": "−400"}]}]}},
    {"id": "m", "kind": "metric", "data": {"value": {"text": "8,377,000"}}}]}


def run(expect, vm=VM, sutra="", outcome="board"):
    return [a["ok"] for a in ev.check_assertions(expect, vm, sutra, outcome)]


def test_panel_assertions():
    assert run([{"panel": {"kind": "hbar"}, "rows": 2, "first": "fx", "last": "Rates", "sorted": "desc"}]) == [True]
    assert run([{"panel": {"kind": "hbar"}, "rows": 3}]) == [False]
    assert run([{"panel": {"kind": "hbar"}, "sorted": "asc"}]) == [False]
    assert run([{"panel": {"kind": "table", "title": "limit"}, "has": ["Alpha", "Beta"]}, {"panel": {"kind": "table"}, "has": "Gamma"}]) == [True, False]
    assert run([{"panel": {"kind": "metric"}, "count": 1}, {"panel": {"kind": "metric"}, "count": 2}, {"panel": {"kind": "map"}}]) == [True, False, False]
    assert run([{"no_panel": {"kind": "map"}}, {"no_panel": {"kind": "table"}}]) == [True, False]


def test_table_rows_are_ordered_by_their_first_number():
    vm = {"panels": [{"kind": "table", "data": {"rows": [{"cells": [{"text": "A"}, {"text": "1,250,000"}]}, {"cells": [{"text": "B"}, {"text": "−400"}]}]}}]}
    assert run([{"panel": {"kind": "table"}, "sorted": "desc"}], vm) == [True]


def test_text_figure_panels_reads_and_outcome_assertions():
    assert run([{"text": ["alpha", "Rates"]}, {"text": "Gamma"}]) == [True, False]
    assert run([{"figure": 8377000}, {"figure": [1250000, 8377000]}, {"figure": 99}]) == [True, True, False]
    assert run([{"panels": 3}, {"panels": {"min": 2, "max": 4}}, {"panels": {"min": 4}}]) == [True, True, False]
    sutra = 'panels:\n  - use: a/b@1\n    with: { rows: { from: "sort($.t, @.X, true)", columns: { label: NAME } }, v: "$.firm.VAR" }\n'
    assert run([{"reads": ["t.NAME", "firm.VAR"]}, {"reads": ["t.OTHER"]}], VM, sutra) == [True, False]
    assert run([{"outcome": "declined"}], None, "", "declined") == [True]
    assert run([{"outcome": "board"}], None, "", "declined") == [False]
    assert run([{"panel": {"kind": "table"}}], None, None, "fallback") == [False]      # no view, no pass
    assert run([{"mystery": 1}]) == [False]                                           # an unknown assertion fails loudly


# ---- compose and the mock -----------------------------------------------------------------------------------------------------------
def test_compose_takes_the_task_s_level_the_libraries_and_quotes_the_title():
    t = {"id": "demo-task", "question": "Show what's \"best\" by desk, biggest first.", "domain": "x", "level": "1.7",
         "tables": [{"name": "firm", "fixture": "firm_risk", "record": True}, {"name": "rows", "fixture": "var_by_desk"}]}
    text = ev.compose(t, "# rachana: 1.7\n- { use: ops/problem-list@1, with: {} }\n- { use: core/note@1, with: {} }\n")
    import yaml
    doc = yaml.safe_load(text)
    assert doc["rachana"] == 1.7 and doc["libraries"] == ["core@1", "ops@1"] and doc["sutra"] == "demo-task"
    assert doc["data"] == {"firm": {"table": "firm", "as": "record"}, "rows": {"table": "rows"}}
    assert "\"" not in doc["title"]["id"] and "'" not in doc["title"]["id"][1:-1] and len(doc["panels"]) == 2
    del t["level"]
    assert yaml.safe_load(ev.compose(t, "- { use: core/note@1, with: {} }\n"))["rachana"] == 1.8       # the one default
    assert ev.DEFAULT_LEVEL == "1.8" and ev.DEFAULT_LEVEL in ts.known_levels()


def test_the_mock_plays_the_task_s_drafts_or_ends():
    m = ev.MockModel()
    got = list(m.attempts({"mock": {"attempts": ["abcd", "b"]}}, {}, {}))
    assert got == [ev.Draft("abcd", 0, 1, 0.0), ev.Draft("b", 0, 1, 0.0)]
    assert list(m.attempts({"mock": {"ending": "declined", "words": "no"}}, {}, {})) == [ev.Ending("declined", "no")]


def test_a_str_and_none_from_an_old_adapter_still_work():
    assert ev._norm("x") == ev.Draft("x") and ev._norm(None) == ev.Ending("declined")


# ---- the harness, end to end --------------------------------------------------------------------------------------------------------
@needs_engine
def test_a_task_runs_end_to_end_and_a_repair_is_recorded(harness):
    clean = harness.run_task(ev.load_tasks(only=["pnl-by-book"])[0], ev.MockModel())
    assert clean["outcome"] == "board" and len(clean["attempts"]) == 1 and clean["pass"] and clean["panels"] == ["hbar"]
    fixed = harness.run_task(ev.load_tasks(only=["firm-var-tiles"])[0], ev.MockModel())
    assert [a["ok"] for a in fixed["attempts"]] == [False, True] and fixed["attempts"][0]["codes"] == ["RGK-112"] and fixed["pass"]
    assert fixed["retrieval"] and fixed["retrieval"][0]["want"] == ["finance/var-tiles"]
    declined = harness.run_task(ev.load_tasks(only=["decline-email"])[0], ev.MockModel())
    assert declined["outcome"] == "declined" and declined["attempts"] == [] and declined["pass"]


@needs_engine
def test_three_invalid_drafts_end_at_the_floor_and_the_task_does_not_pass(harness):
    bad = "- { use: core/ranked-bars@1, with: { rows: { from: \"$.wait_times\", columns: { label: NOPE, value: ALSO_NOPE } } } }\n"
    task = {"id": "floor-case", "question": "Show waits.", "domain": "x", "level": "1.8", "tables": [{"name": "wait_times", "fixture": "wait_times"}],
            "mock": {"attempts": [bad, bad, bad]}, "accepted": [bad], "expect": [{"panel": {"kind": "hbar"}}]}
    r = harness.run_task(task, ev.MockModel())
    assert r["outcome"] == "fallback" and len(r["attempts"]) == 3 and r["floor_ok"] and r["panels"] == ["table"] and not r["pass"]
    assert r["attempts"][0]["codes"] == ["RGK-112"]


@needs_engine
def test_a_wrong_column_inside_a_sort_source_is_caught_and_repaired(harness):
    r = harness.run_task(ev.load_tasks(only=["var-by-desk-ranked"])[0], ev.MockModel())
    assert [a["ok"] for a in r["attempts"]] == [False, True] and r["attempts"][0]["codes"] == ["RGK-112"] and r["pass"]


@needs_engine
def test_a_draft_reading_an_undeclared_table_is_refused_not_passed_as_an_empty_board(harness):
    r = harness.run_task(ev.load_tasks(only=["latest-news"])[0], ev.MockModel())
    assert r["attempts"][0]["codes"] == ["RGK-113"] and r["attempts"][1]["ok"] and r["pass"]


# ---- record and replay --------------------------------------------------------------------------------------------------------------
@needs_engine
def test_a_recorded_run_replays_offline_and_notices_a_change(harness, tmp_path):
    ids = ["pnl-by-book", "decline-email", "firm-var-tiles"]
    tasks = ev.load_tasks(only=ids)
    results = [harness.run_task(t, ev.MockModel()) for t in tasks]
    path = tmp_path / "rec.jsonl"
    path.write_text("".join(json.dumps(r, sort_keys=True) + "\n" for r in results), encoding="utf-8")
    again, notes = ev.replay(harness, path, tasks)
    assert [r["pass"] for r in again] == [r["pass"] for r in results] and notes == []
    changed = [dict(t, expect=t["expect"] + [{"text": "never there"}]) if t["id"] == "pnl-by-book" else t for t in tasks]
    _, notes = ev.replay(harness, path, changed)
    assert [n.split(":")[0] for n in notes] == ["pnl-by-book", "pnl-by-book"] and "stale" in notes[0] and "replayed pass=False" in notes[1]
    _, notes = ev.replay(harness, path, tasks + ev.load_tasks(only=["limit-use-table"]))
    assert notes == ["limit-use-table: not in the recording"]


@needs_engine
def test_the_committed_recording_replays_the_whole_set_clean(harness):
    assert RECORDING.is_file(), "record it: python3 eval/rachana_eval.py run --record eval/replays/mock.jsonl"
    results, notes = ev.replay(harness, RECORDING, TASKS)
    assert notes == [] and len(results) == len(TASKS)
    rep = ev.report(results, "replay")
    assert rep["tasks"] == len(TASKS) and rep["passed"] == len(TASKS), rep["failures"]


# ---- the report ---------------------------------------------------------------------------------------------------------------------
def test_the_report_counts_what_it_says():
    def r(id, outcome, attempts, ok, retrieval=()):
        return {"id": id, "outcome": outcome, "pass": ok, "attempts": [{"ok": a, "codes": [] if a else ["RGK-112"], "problems": ["p"]} for a in attempts],
                "assertions": [{"ok": ok, "detail": "d"}], "retrieval": list(retrieval)}
    rows = [r("a", "board", [True], True, [{"hit": True}]), r("b", "board", [False, True], True, [{"hit": False, "query": "q", "want": [], "top3": []}]),
            r("c", "fallback", [False, False, False], False), r("d", "declined", [], True)]
    rep = ev.report(rows, "t")
    assert (rep["tasks"], rep["passed"], rep["fallbacks"], rep["declined"]) == (4, 3, 1, 1)
    assert rep["first_try_validity"] == round(1 / 3, 3) and rep["validity_within_3"] == round(2 / 3, 3) and rep["retrieval_at_3"] == 0.5
    assert rep["problem_codes"] == {"RGK-112": 4} and [f["id"] for f in rep["failures"]] == ["c"]
    assert "3/4 tasks pass (75.0%)" in ev.render(rep)


def test_the_heldout_set_is_well_formed_and_reports_on_its_own(harness):
    import yaml
    qs = yaml.safe_load((EVAL / "heldout" / "retrieval.yaml").read_text(encoding="utf-8"))["questions"]
    assert len(qs) >= 20 and len({q["id"] for q in qs}) == len(qs)
    known = {i.split("@")[0] for i in harness.cat.entries}
    assert all(set(q["want"]) <= known for q in qs), "a want names no fragment"
    tuning = " ".join(t["question"] for t in TASKS)
    assert not any(q["ask"] in tuning for q in qs), "a held-out question is also a tuning task"
    rep = ev.heldout(harness)
    assert rep["questions"] == len(qs) and 0 <= rep["retrieval_at_3"] <= 1
    assert "held-out retrieval@3" in ev.render_heldout(rep)


def test_the_rotated_heldout_questions_keep_hitting(harness):
    import yaml
    qs = yaml.safe_load((EVAL / "heldout" / "tuned.yaml").read_text(encoding="utf-8"))["questions"]
    held = {q["id"] for q in yaml.safe_load((EVAL / "heldout" / "retrieval.yaml").read_text(encoding="utf-8"))["questions"]}
    for q in qs:
        ids = [r["id"].split("@")[0] for r in harness.tools["search_fragments"].execute({"query": q["ask"], "limit": 3})["results"]]
        assert any(w in ids for w in q["want"]), (q["id"], ids)
        assert not q["ask"] in held


# ---- levels, endings, the model's view of its problems, compare, stability -----------------------------------------------------------
class Probe(ev.Model):
    name = "probe"

    def __init__(self, drafts):
        self.drafts, self.got, self.checked = drafts, [], 0

    def attempts(self, task, offer, tools):
        for d in self.drafts:
            self.got.append((yield d))


@needs_engine
def test_a_draft_at_another_level_is_refused(harness):
    t = ev.load_tasks(only=["pnl-by-book"])[0]
    good = t["accepted"][0]
    probe = Probe(["# rachana: 1.7\n" + good, good])
    r = harness.run_task(t, probe)
    assert r["attempts"][0]["codes"] == ["EVAL-LEVEL"] and r["attempts"][0]["sutra"] is None and r["attempts"][1]["ok"] and r["pass"]
    assert probe.got[0] and probe.got[0][0].startswith("EVAL-LEVEL")


@needs_engine
def test_the_model_receives_the_problems(harness):
    t = ev.load_tasks(only=["var-by-desk-ranked"])[0]
    probe = Probe(t["mock"]["attempts"])
    r = harness.run_task(t, probe)
    assert probe.got[0] and probe.got[0][0].startswith("RGK-112") and r["pass"]


@needs_engine
def test_the_mock_can_end_with_a_question(harness):
    t = {"id": "q-case", "kind": "ending", "category": "q-col", "domain": "general", "question": "Show me P&L by book.", "level": "1.8",
         "tables": [{"name": "pnl_by_book", "fixture": "pnl_by_book"}], "accepted": [], "expect": [{"outcome": "question"}],
         "mock": {"ending": "question", "words": "ASK: Which P&L do you mean?"}, "retrieval": [], "heldout": False, "source": None}
    r = harness.run_task(t, ev.MockModel())
    assert r["outcome"] == "question" and r["ending_words"].startswith("ASK:") and r["pass"] and r["d"] is None
    wrong = dict(t, expect=[{"outcome": "declined"}], mock={"ending": "declined", "words": "no"})
    assert harness.run_task(dict(wrong, mock={"ending": "question", "words": "ASK: x"}), ev.MockModel())["pass"] is False


def test_compare_lists_outcome_changes(tmp_path):
    def rec(i, outcome, ok):
        return json.dumps({"id": i, "outcome": outcome, "pass": ok}) + "\n"
    a, b = tmp_path / "a.jsonl", tmp_path / "b.jsonl"
    a.write_text(rec("x", "board", True) + rec("y", "board", True), encoding="utf-8")
    b.write_text(rec("x", "board", True) + rec("y", "fallback", False), encoding="utf-8")
    assert ev.compare(a, a) == [] and [d.split(":")[0] for d in ev.compare(a, b)] == ["y"]
    assert ev.main(["compare", str(a), str(b)]) == 1 and ev.main(["compare", str(a), str(a)]) == 0


@needs_engine
def test_mock_run_is_byte_stable(tmp_path):
    ids = ",".join(["pnl-by-book", "firm-var-tiles", "decline-email", "var-by-desk-ranked"])
    outs = []
    for n in (1, 2):
        rec, sc = tmp_path / f"r{n}.jsonl", tmp_path / f"s{n}.jsonl"
        assert ev.main(["run", "--tasks", ids, "--record", str(rec), "--scores", str(sc), "--date", "2026-12-14"]) == 0
        outs.append((rec.read_bytes(), sc.read_bytes()))
    assert outs[0] == outs[1]
    line = json.loads(outs[0][1])
    assert line["set"]["tasks"] == 4 and line["label"] == "mock" and line["scores"]["all"]["zero_bars"] is True
