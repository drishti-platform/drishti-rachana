# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The task format (eval/taskset.py): the converted seed tasks, each refusal with its words, fixtures, the offer and the hash."""
import copy
import json
import sys
from pathlib import Path

import pytest

EVAL = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(EVAL))
import taskset as ts  # noqa: E402

TASKS = {t["id"]: t for t in ts.load_tasks()}
LEVELS = ts.known_levels()
GOOD = TASKS["var-by-desk-ranked"]
ENDING = TASKS["decline-email"]


def test_the_seed_tasks_validate_and_carry_the_level_of_the_libraries():
    assert len(TASKS) >= 64 and ts.validate_set(list(TASKS.values())) == []
    assert {t["level"] for t in TASKS.values() if t["kind"] == "seed"} == {"1.8"}


def test_the_worked_examples_validate():
    fragment = dict(GOOD, id="fx-core-ranked-bars", kind="fragment", category="core", domain="general", question="Which region brought in the most revenue?",
                    source={"fragment": "core/ranked-bars@1", "example": "libraries/core/examples/ranked-bars.sutra.yaml"})
    ending = dict(ENDING, id="en-q-col-01", kind="ending", category="q-col", domain="general", question="Show me P&L by book.",
                  expect=[{"outcome": "question"}], mock={"ending": "question", "words": "ASK: Which P&L do you mean?"})
    hard = dict(GOOD, id="hd-sf-02", kind="hard", category="sort-filter", domain="general")
    for t in (GOOD, ENDING, fragment, ending, hard):
        assert ts.validate(t, LEVELS) == [], t["id"]


def refused(**change):
    base = copy.deepcopy(GOOD)
    for k, v in change.items():
        if v is KeyError:
            base.pop(k, None)
        else:
            base[k] = v
    return ts.validate(base, LEVELS)


@pytest.mark.parametrize("change,words", [
    ({"surprise": 1}, "unknown key"),
    ({"id": "Bad_Id"}, "id: must match"),
    ({"level": "1.3"}, "is not a level"),
    ({"question": "x" * 401}, "question"),
    ({"kind": "fragment", "domain": "general", "source": None}, "source"),
    ({"accepted": ["- { use: core/note@1 }\n"]}, "last mock draft"),
    ({"tables": [{"name": "t", "fixture": "no_such_fixture"}]}, "unknown fixture"),
    ({"tables": [{"name": "var_by_desk", "fixture": "var_by_desk", "marks": {"NOPE": {"masked": True}}}]}, "marks column NOPE"),
    ({"heldout": "yes"}, "heldout: must be a boolean"),
    ({"expect": KeyError}, "expect: missing"),
])
def test_each_refusal_names_the_id_and_the_key(change, words):
    out = refused(**change)
    assert out and all(m.split(":")[0] in ("var-by-desk-ranked", "Bad_Id") for m in out) and any(words in m for m in out), out


def test_an_ending_with_an_accepted_answer_is_refused():
    t = dict(copy.deepcopy(ENDING), accepted=["x"])
    assert any("no accepted answer" in m for m in ts.validate(t, LEVELS))
    t = dict(copy.deepcopy(ENDING), mock={"ending": "question", "words": "ASK: x"})
    assert any("mock.ending" in m for m in ts.validate(t, LEVELS))


def test_offer_carries_marks_and_docs_and_shapes_do_not(tmp_path):
    t = copy.deepcopy(GOOD)
    t["tables"] = [{"name": "limits", "fixture": "limit_use", "marks": {"OWNER": {"masked": True}}}]
    cols = {c["name"]: c for c in ts.offer_of(t)["limits"]["columns"]}
    assert cols["OWNER"]["masked"] is True and ts.offer_of(t)["limits"]["record"] is False
    assert all(set(c) == {"name", "type"} for c in ts.shapes_of(t)["limits"]["columns"])


def test_task_hash_changes_when_a_fixture_row_changes(monkeypatch):
    before = ts.task_hash(GOOD)
    fx = ts.load_fixture("var_by_desk")
    monkeypatch.setitem(fx["rows"][0], next(iter(fx["rows"][0])), "changed-by-test")
    assert ts.task_hash(GOOD) != before


def test_jsonl_fixtures_resolve_by_id(tmp_path, monkeypatch):
    f = tmp_path / "hand.jsonl"
    f.write_text(json.dumps({"id": "hand:demo", "columns": [{"name": "A", "type": "text"}], "rows": [["x"]]}) + "\n", encoding="utf-8")
    monkeypatch.setattr(ts, "FIXTURES", tmp_path)
    ts.clear_cache()
    try:
        assert ts.load_fixture("hand:demo")["rows"] == [["x"]]
        with pytest.raises(KeyError):
            ts.load_fixture("hand:other")
    finally:
        ts.clear_cache()
