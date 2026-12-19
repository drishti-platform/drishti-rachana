# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The direct profile (Sutra S3 a, e): one schema-held answer per attempt through an injected opener (no socket), the answer schema made by
the bundle (byte-equal to the Java golden), the compiler's problems sent back, the floor after three refusals, the timing of a run, and
the deterministic settings in the score line."""
import json
import sys
import time
from pathlib import Path

import pytest
import yaml

EVAL = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(EVAL))
import rachana_eval as ev  # noqa: E402
from providers import direct  # noqa: E402
from providers import openai_compat as oc  # noqa: E402

pytestmark = pytest.mark.skipif(not ev.BUNDLE.is_file(), reason="the tools bundle is missing (python3 tools/js/build_js.py)")
ROOT = EVAL.parent
TASK_ID = "fx-ai-answer-card"
BAD = {"reasoning": "a card", "panels": [{"use": "ai/answer-card@1", "with": {"record": "{answer: $.nope.TEXT}"}}]}


class Answer:
    def __init__(self, data):
        self.data = data

    def __enter__(self):
        return self

    def __exit__(self, *a):
        return False

    def read(self):
        return self.data


def stub(replies):
    """A fake opener answering the given texts in turn (the last one repeats); records each request body and its headers."""
    seen = {"bodies": [], "headers": []}

    def opener(req, timeout=None):
        time.sleep(0.01)                                                    # a timed answer (the run's speed is measured)
        seen["bodies"].append(json.loads(req.data))
        seen["headers"].append(dict(req.header_items()))
        text = replies[min(len(seen["bodies"]) - 1, len(replies) - 1)]
        return Answer(json.dumps({"choices": [{"message": {"content": text}}], "usage": {"prompt_tokens": 900, "completion_tokens": 60}}).encode())

    seen["opener"] = opener
    return seen


def good_answer() -> str:
    task = next(t for t in ev.load_tasks() if t["id"] == TASK_ID)
    return json.dumps({"reasoning": "the reply as a card", "panels": yaml.safe_load(task["accepted"][0])})


def run(tmp_path, replies, *more):
    s = stub(replies)
    rep, rec, sc = tmp_path / "rep.json", tmp_path / "rec.jsonl", tmp_path / "scores.jsonl"
    args = ["run", "--model", "direct", "--base-url", "http://stub.invalid/v1", "--provider-model", "m", "--seed", "7", "--tasks", TASK_ID,
            "--record", str(rec), "--json", str(rep), "--scores", str(sc), *more]
    assert ev.main(args, opener=s["opener"]) == 0
    return s, json.loads(rep.read_text(encoding="utf-8")), json.loads(rec.read_text(encoding="utf-8").splitlines()[0]), json.loads(sc.read_text(encoding="utf-8"))


@pytest.fixture(autouse=True)
def clean_env(monkeypatch):
    import os
    for k in list(os.environ):
        if k.startswith("DRISHTI_EVAL_"):
            monkeypatch.delenv(k)


def test_the_bundle_answer_schema_is_byte_equal_to_the_java_golden():
    e = ev.NodeEngine()
    try:
        offer = json.loads((ROOT / "conformance" / "answer-schema.offer.json").read_text(encoding="utf-8"))
        got = e.answer_schema(offer)
    finally:
        e.close()
    assert got["text"] == (ROOT / "conformance" / "answer-schema.golden.json").read_text(encoding="utf-8").strip()
    assert got["schema"]["required"] == ["reasoning", "panels"]


def test_a_refused_answer_goes_back_with_the_problems_and_the_corrected_one_is_accepted(tmp_path):
    s, rep, rec, _ = run(tmp_path, [json.dumps(BAD), good_answer()])
    assert rec["outcome"] == "board" and rec["pass"] and len(rec["attempts"]) == 2 and not rec["attempts"][0]["ok"]
    first, second = s["bodies"]
    assert first["seed"] == 7 and first["temperature"] == 0.0
    schema = first["response_format"]["json_schema"]["schema"]
    items = schema["properties"]["panels"]["items"]
    uses = [c["properties"]["use"]["enum"][0] for c in items.get("anyOf", [items])]
    assert "ai/answer-card@1" in uses and len(uses) <= oc.DEFAULTS["fragments"]
    assert "Authorization" not in s["headers"][0]                         # a local server with no key: none is sent
    refusal = second["messages"][-1]["content"]
    assert refusal.startswith("The compiler refused the answer:") and rec["attempts"][0]["codes"][0] in refusal
    assert second["messages"][-2] == {"role": "assistant", "content": json.dumps(BAD)}
    assert any(m["role"] == "assistant" and '"panels"' in m["content"] for m in first["messages"][1:-1])   # k-shot examples from the matched fragments


def test_three_refusals_end_in_the_floor(tmp_path):
    s, rep, rec, _ = run(tmp_path, ["not json"])
    assert rec["outcome"] == "fallback" and len(rec["attempts"]) == ev.MAX_ATTEMPTS and len(s["bodies"]) == ev.MAX_ATTEMPTS


def test_a_run_reports_its_speed_and_records_its_deterministic_settings(tmp_path):
    card = tmp_path / "card.md"
    card.write_text("A test card.\n", encoding="utf-8")
    s, rep, rec, line = run(tmp_path, [good_answer()], "--card", str(card), "--shots", "1")
    assert s["bodies"][0]["messages"][0]["content"].startswith("A test card.")
    assert sum(1 for m in s["bodies"][0]["messages"] if m["role"] == "assistant") <= 1
    t = rep["timing"]
    assert t["tasks_timed"] == 1 and t["seconds_p50"] == t["seconds_p95"] == rec["t"]["seconds"] and t["tokens_out_per_second"] > 0
    m = line["model"]
    assert (m["name"], m["provider_model"], m["seed"], m["shots"]) == ("direct", "m", 7, 1) and m["card"] == rep["direct"]["card"]


def test_the_extra_setting_adds_server_switches_but_never_overrides_a_set_field(tmp_path):
    s, *_ = run(tmp_path, [good_answer()], "--extra", json.dumps({"think": False, "seed": 99}))
    assert s["bodies"][0]["think"] is False and s["bodies"][0]["seed"] == 7


def test_an_unconfigured_direct_run_is_off_and_sends_nothing(capsys):
    assert ev.main(["run", "--model", "direct", "--tasks", TASK_ID]) == 0
    assert "off: not configured" in capsys.readouterr().out


def test_a_named_key_variable_must_be_set(capsys):
    assert ev.main(["run", "--model", "direct", "--base-url", "http://stub.invalid/v1", "--provider-model", "m", "--key-env", "NO_SUCH_EVAL_KEY"]) == 0
    assert "the key variable" in capsys.readouterr().out


def test_an_answer_is_read_by_the_java_reader_through_the_bundle():
    e = ev.NodeEngine()
    try:
        view = e.answer_read('{"reasoning": "", "panels": [{"use": "core/x@1", "with": {"a": 1}}]}')
        declined = e.answer_read('{"reasoning": "DECLINED: no such table.", "panels": [{"use": "core/data-table@1", "with": {}}]}')
        ask = e.answer_read('{"reasoning": "ASK: A or B?", "panels": []}')
        bad = [e.answer_read(t) for t in ('{"panels": []}', "[1]", "no")]
    finally:
        e.close()
    assert view["ending"] == "" and direct.panels_text(view["panels"]) == "- use: core/x@1\n  with:\n    a: 1\n"
    assert (declined["ending"], declined["words"], declined["panels"]) == ("declined", "no such table.", [])
    assert (ask["ending"], ask["words"]) == ("ask", "A or B?")
    assert all("error" in b for b in bad)


def _ending_task(outcome: str) -> str:
    return next(t["id"] for t in ev.load_tasks() if ev.expected_ending(t) == outcome)


@pytest.mark.parametrize("outcome,opening", [("declined", "DECLINED: I can't show that from the data available to you: no such column."),
                                             ("question", "ASK: Do you mean the first table or the second?")])
def test_a_decline_or_a_question_in_the_reasoning_is_the_tasks_ending_and_its_floor_panel_is_not_checked(tmp_path, outcome, opening):
    task = _ending_task(outcome)
    s = stub([json.dumps({"reasoning": opening, "panels": [{"use": "core/data-table@1", "with": {"rows": "$.x"}}]})])
    rep, rec, sc = tmp_path / "rep.json", tmp_path / "rec.jsonl", tmp_path / "scores.jsonl"
    assert ev.main(["run", "--model", "direct", "--base-url", "http://stub.invalid/v1", "--provider-model", "m", "--tasks", task,
                    "--record", str(rec), "--json", str(rep), "--scores", str(sc)], opener=s["opener"]) == 0
    r = json.loads(rec.read_text(encoding="utf-8").splitlines()[0])
    assert r["outcome"] == outcome and r["attempts"] == [] and r["sutra"] is None and len(s["bodies"]) == 1
    assert r["ending_words"] == opening.split(":", 1)[1].strip()


def test_the_menu_lists_a_table_parameters_own_column_names():
    menu = direct.menu([{"id": "core/area-stack@1", "doc": {"summary": "Stacked areas"},
                         "params": {"rows": {"type": "table", "required": True, "doc": "One row per x",
                                             "columns": {"x": {"doc": "The position along the bottom"}, "y": {"optional": True, "doc": "Hm"}}}}}])
    assert "rows (table, required): One row per x" in menu
    assert "column x: The position along the bottom" in menu and "column y (optional): Hm" in menu
