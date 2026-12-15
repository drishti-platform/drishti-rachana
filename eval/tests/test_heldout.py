# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The held-out tasks: the frozen selection, its quotas, its manifest and the leak guard."""
import json
import random
import shutil
import subprocess
import sys
from pathlib import Path

import pytest

EVAL = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(EVAL / "gen"))
sys.path.insert(0, str(EVAL))
import heldout_guard as hg  # noqa: E402
import select_heldout as sh  # noqa: E402

ROOT = EVAL.parent


def test_the_selection_checks_and_has_the_quotas():
    assert sh.check(EVAL) == []
    sets = sh.load(EVAL)
    flagged = [t for k in sh.KINDS for t in sets[k] if t["heldout"]]
    assert len(flagged) == 99 and not any(t["heldout"] for t in sets["seed"])
    q = sh.quotas(sets)
    assert sum(sum(v.values()) for v in q.values()) == 99 and set(q) == set(sh.KINDS)
    assert subprocess.run([sys.executable, str(EVAL / "gen" / "select_heldout.py"), "--check"], capture_output=True).returncode == 0


def test_the_selection_never_runs_twice_and_the_manifest_never_reselects(tmp_path):
    copy = tmp_path / "eval"
    shutil.copytree(EVAL, copy, ignore=shutil.ignore_patterns("__pycache__", "node_modules", "tests"))
    assert sh.write(copy) == 2                                                       # flagged already: refused
    flags = {k: [t["heldout"] for t in sh.load(copy)[k]] for k in sh.KINDS}
    path = copy / "tasks" / "hard.jsonl"
    rows = [json.loads(x) for x in path.read_text(encoding="utf-8").splitlines()]
    target = next(t for t in rows if t["heldout"])
    target["question"] = "A changed question for the manifest to carry."
    path.write_text("".join(json.dumps(t, ensure_ascii=False, sort_keys=True) + "\n" for t in rows), encoding="utf-8")
    (copy / "heldout" / "tasks.jsonl").unlink()
    assert subprocess.run([sys.executable, str(EVAL / "gen" / "select_heldout.py"), "--manifest", "--eval-dir", str(copy)], capture_output=True).returncode == 0
    assert {k: [t["heldout"] for t in sh.load(copy)[k]] for k in sh.KINDS} == flags             # no flag moved
    lines = [json.loads(x) for x in (copy / "heldout" / "tasks.jsonl").read_text(encoding="utf-8").splitlines()]
    assert len(lines) == 99 and next(x for x in lines if x["id"] == target["id"])["question"] == target["question"]
    assert sh.check(copy) == []


def test_a_fresh_selection_meets_the_quotas(tmp_path):
    copy = tmp_path / "eval"
    shutil.copytree(EVAL, copy, ignore=shutil.ignore_patterns("__pycache__", "node_modules", "tests"))
    sets = sh.load(copy)
    for k in sh.KINDS:
        for t in sets[k]:
            t["heldout"] = False
    sh.write_tasks(copy, sets)
    (copy / "heldout" / "tasks.jsonl").unlink()
    assert sh.write(copy) == 0 and sh.check(copy) == []


def test_the_manifest_equals_the_flags():
    sets = sh.load(EVAL)
    assert (EVAL / "heldout" / "tasks.jsonl").read_text(encoding="utf-8") == sh.manifest(sets)
    first = json.loads((EVAL / "heldout" / "tasks.jsonl").read_text(encoding="utf-8").splitlines()[0])
    assert set(first) == {"id", "kind", "category", "question", "source", "accepted_sha"}


@pytest.fixture()
def repo(tmp_path):
    """A tiny repository root: the real tasks, an empty surface to plant leaks into."""
    (tmp_path / "eval").mkdir()
    shutil.copytree(EVAL / "tasks", tmp_path / "eval" / "tasks")
    (tmp_path / "docs").mkdir()
    return tmp_path


def held(root):
    return [t for f in ("fragments.jsonl", "hard.jsonl", "endings.jsonl") for t in map(json.loads, (root / "eval" / "tasks" / f).read_text(encoding="utf-8").splitlines())
            if t["heldout"]]


def open_task(root):
    return next(t for f in ("fragments.jsonl", "hard.jsonl") for t in map(json.loads, (root / "eval" / "tasks" / f).read_text(encoding="utf-8").splitlines()) if not t["heldout"])


def test_the_guard_finds_each_kind_of_leak(repo):
    t = next(x for x in held(repo) if x["kind"] == "fragment")
    assert hg.scan(repo, []) == []
    (repo / "eval" / "cards").mkdir()
    (repo / "eval" / "kshot").mkdir()
    (repo / "docs" / "a.md").write_text("Try: " + t["question"] + "\n", encoding="utf-8")
    assert any("question of held-out" in f for f in hg.scan(repo, []))
    (repo / "docs" / "a.md").write_text(" ".join(t["question"].split()[:8]) + " and more words\n", encoding="utf-8")
    assert any("eight words" in f for f in hg.scan(repo, [])) or len(t["question"].split()) < 8
    (repo / "docs" / "a.md").write_text(f"see {t['id']} here\n", encoding="utf-8")
    assert any("holds the id" in f for f in hg.scan(repo, []))
    (repo / "docs" / "a.md").unlink()
    (repo / "eval" / "cards" / "c.md").write_text(t["accepted"][0], encoding="utf-8")
    assert any("accepted answer" in f for f in hg.scan(repo, []))
    (repo / "eval" / "cards" / "c.md").unlink()
    (repo / "eval" / "kshot" / "x.jsonl").write_text(json.dumps({"fragment": "f", "source": t["source"]["example"], "panels": "p"}) + "\n", encoding="utf-8")
    assert any("k-shot built from" in f for f in hg.scan(repo, []))
    sibling = t["source"]["example"].replace("-full.sutra", ".sutra") if t["source"]["example"].endswith("-full.sutra.yaml") else t["source"]["example"].replace(".sutra.yaml", "-full.sutra.yaml")
    (repo / "eval" / "kshot" / "x.jsonl").write_text(json.dumps({"source": sibling, "panels": "p"}) + "\n", encoding="utf-8")
    assert any("fragment of held-out" in f for f in hg.scan(repo, []))                      # the sibling example of a held-out fragment
    (repo / "eval" / "kshot" / "x.jsonl").write_text(json.dumps({"fragment": t["source"]["fragment"], "source": "elsewhere", "panels": "p"}) + "\n", encoding="utf-8")
    assert any("fragment of held-out" in f for f in hg.scan(repo, []))


def test_the_guard_ignores_open_tasks_and_reads_also_folders(repo, tmp_path):
    o = open_task(repo)
    (repo / "docs" / "a.md").write_text(o["question"] + " " + o["id"] + "\n", encoding="utf-8")
    assert hg.scan(repo, []) == []
    t = held(repo)[0]
    extra = tmp_path / "elsewhere"
    extra.mkdir()
    (extra / "p.md").write_text(t["question"], encoding="utf-8")
    assert any("elsewhere" in f or "p.md" in f for f in hg.scan(repo, [str(extra)]))


def test_the_guard_passes_on_the_repository():
    assert hg.scan(ROOT, []) == []
    assert subprocess.run([sys.executable, str(EVAL / "gen" / "heldout_guard.py")], capture_output=True, cwd=ROOT).returncode == 0
