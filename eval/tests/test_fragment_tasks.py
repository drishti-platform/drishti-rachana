# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The fragment-task generator (eval/gen/make_fragment_tasks.py): the check, one write into a temp copy against the committed bytes, the type
inference, the keep rule, the selection, the question rules. Needs Node and the tools bundle for the write (python3 tools/js/build_js.py)."""
import datetime
import json
import shutil
import subprocess
import sys
from collections import Counter
from pathlib import Path

import pytest

EVAL = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(EVAL))
sys.path.insert(0, str(EVAL / "gen"))
import make_fragment_tasks as mf  # noqa: E402
import rachana_eval as ev  # noqa: E402
import taskset as ts  # noqa: E402

HAVE_ENGINE = shutil.which("node") is not None and ev.BUNDLE.is_file()
needs_engine = pytest.mark.skipif(not HAVE_ENGINE, reason="node or the tools bundle is missing (python3 tools/js/build_js.py)")
SCRIPT = EVAL / "gen" / "make_fragment_tasks.py"


def lines(p):
    return [json.loads(x) for x in p.read_text(encoding="utf-8").splitlines() if x.strip()] if p.is_file() else []


def test_check_passes_on_the_committed_files():
    out = subprocess.run([sys.executable, str(SCRIPT), "--check"], capture_output=True, text=True)
    assert out.returncode == 0, out.stdout + out.stderr


@pytest.fixture(scope="module")
def written(tmp_path_factory):
    """ONE write into a temp copy of eval/ (a synthetic questions file stands in when the real one is not committed yet)."""
    root = tmp_path_factory.mktemp("w") / "eval"
    shutil.copytree(EVAL, root, ignore=shutil.ignore_patterns("__pycache__", "node_modules", "tests"))
    synthetic = not (root / "gen" / "fragment_questions.jsonl").is_file()
    if synthetic:
        _, kept = mf.kept_candidates(EVAL)
        (root / "gen" / "fragment_questions.jsonl").write_text(
            "".join(mf.dump({"id": c["id"], "question": f"Test question number {n} about the demo data."}) for n, c in enumerate(mf.select(kept))), encoding="utf-8")
    assert mf.write(root) == 0
    ts.clear_cache()
    return root, synthetic


@needs_engine
def test_one_write_gives_the_committed_bytes(written):
    root, synthetic = written
    for rel in ("fixtures/examples.jsonl", "gen/fragment_drops.jsonl") + (() if synthetic else ("tasks/fragments.jsonl",)):
        assert (root / rel).read_bytes() == (EVAL / rel).read_bytes(), rel
    assert mf.check(root) == []


@needs_engine
def test_240_tasks_from_their_library_examples_with_the_quota_algorithm(written):
    root, _ = written
    tasks = lines(root / "tasks" / "fragments.jsonl")
    assert len(tasks) == 240 and ts.validate_set(tasks) == [] and Counter(t["kind"] for t in tasks) == {"fragment": 240}
    reserved = {f"libraries/{r.split('/')[0]}/examples/{r.split('/')[1]}-full.sutra.yaml" for r in mf.RESERVED}
    root_repo = EVAL.parent
    for t in tasks:
        src = t["source"]
        assert (root_repo / src["example"]).is_file() and src["example"] not in reserved
        assert f'"use": "{src["fragment"]}"' in t["accepted"][0] and t["mock"]["attempts"] == [t["accepted"][0]]
        assert t["level"] == "1.8" and t["domain"] == "general" and t["category"] == src["example"].split("/")[1]
    _, kept = mf.kept_candidates(root)
    plain = [c for c in kept if not c["full"]]
    pools = Counter(c["lib"] for c in kept if c["full"])
    quota = mf.allocate(240 - len(plain), dict(pools))
    got = Counter(t["source"]["example"].split("/")[1] for t in tasks if t["id"].endswith("-full"))
    assert {k: v for k, v in got.items()} == {k: v for k, v in quota.items() if v}
    assert sum(1 for t in tasks if not t["id"].endswith("-full")) == len(plain)
    assert all(len(t["expect"]) >= 1 and t["expect"][-1] != {} for t in tasks)


def test_type_inference():
    ct = mf.column_type
    assert ct([True, False, None]) == "boolean" and ct([1, 2.5, None]) == "number" and ct([1, True]) == "text"
    assert ct(["2026-01-02", "2026-02-03"]) == "date" and ct([datetime.date(2026, 1, 2)]) == "date"
    assert ct(["2026-01-02T10:00:00Z", "2026-01-02T11:00:00Z"]) == "datetime" and ct([None, None]) == "text" and ct(["a", 1]) == "text"
    assert ct(["2026-01-02", "x"]) == "text"


def test_the_keep_rule_names_its_reasons():
    pure = {c["example"]: c["pure_drop"] for c in mf.candidates() if c["pure_drop"]}
    assert set(pure.values()) == {"no-data", "lake-table", "nested-value"}
    assert pure["libraries/core/examples/article.sutra.yaml"] == "no-data"
    listed = {d["example"]: d["reason"] for d in lines(EVAL / "gen" / "fragment_drops.jsonl")}
    assert all(listed[e] == r for e, r in pure.items())
    assert {r.split(":")[0] for r in listed.values()} <= {"no-data", "lake-table", "nested-value", "does-not-compile", "no-view", "empty-panel", "no-assertion"}
    assert not any("-full.sutra.yaml" in c["example"] and c["example"].rsplit("/", 1)[1][:-17] in {r.split("/")[1] for r in mf.RESERVED} for c in mf.candidates())


def test_allocation_caps_and_reallocates():
    assert mf.allocate(10, {"a": 50, "b": 50}) == {"a": 5, "b": 5}
    assert mf.allocate(7, {"a": 1, "b": 10, "c": 10}) == {"a": 1, "b": 3, "c": 3}      # a is capped at its pool; the excess goes to b and c (tie: name ascending)
    assert mf.allocate(0, {"a": 3}) == {"a": 0}
    with pytest.raises(SystemExit):
        mf.allocate(5, {"a": 2, "b": 2})


def cand(**kw):
    c = {"fragment": "core/ranked-bars@1", "lib": "core", "tables": {"sales": {"columns": [{"name": "REGION", "type": "text"}, {"name": "REVENUE", "type": "number"}]}}}
    c.update(kw)
    return c


@pytest.mark.parametrize("question,words", [
    ("Sales?", "length"), ("x" * 201, "length"),
    ("Which REGION did best this quarter overall?", "names the column REGION"),
    ("Show me the ranked-bars of revenue by region", "ranked-bars"),
    ("What does the core view say about the regions?", "'core'"),
    ("Please build a widget for the regions and revenue", "widget"),
    ("Is there a panel that ranks our regions by revenue?", "panel"),
    ("The same words again for another task", "equals another"),
])
def test_each_question_rule_refuses_its_own_sample(question, words):
    bad = mf.lint_question(question, cand(), {"The same words again for another task"})
    assert any(words in b for b in bad), bad


def test_a_good_question_and_a_documentation_overlap(monkeypatch):
    assert mf.lint_question("Which region brought in the most revenue?", cand(), set()) == []
    monkeypatch.setattr(mf, "fragment_doc", lambda c: {"summary": "Ranked horizontal bars of one measure by category", "use-when": []})
    bad = mf.lint_question("Show ranked horizontal bars of one measure today", cand(), set())
    assert any("four words" in b for b in bad)


def test_every_overlay_id_is_a_task_and_every_task_has_one(tmp_path):
    root = tmp_path / "eval"
    (root / "gen").mkdir(parents=True)
    shutil.copy(EVAL / "gen" / "fragment_drops.jsonl", root / "gen")
    _, kept = mf.kept_candidates(EVAL)
    ids = [c["id"] for c in mf.select(kept)]
    (root / "gen" / "fragment_questions.jsonl").write_text(mf.dump({"id": "fx-nothing", "question": "Another unrelated question here."}), encoding="utf-8")
    bad = mf.lint(root)
    assert "fx-nothing: not a task id" in bad and f"{ids[0]}: no question" in bad
