# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The task format of the Sutra test set (AI_GENUI 6.2): JSONL tasks, JSON and JSONL fixtures, the loader and the validator.

One task per line of ``eval/tasks/*.jsonl``. Fixture ids: ``<name>`` is ``eval/fixtures/<name>.json``; ``ex:<lib>/<stem>#<table>`` and
``hand:<name>`` are lines (whose ``id`` is the whole fixture id) of ``eval/fixtures/examples.jsonl`` and ``eval/fixtures/hand.jsonl``. Only ``offer_of`` reaches a
model; ``shapes_of`` is what the kit's ``check_sutra`` is given."""
from __future__ import annotations

import hashlib
import json
import re
from pathlib import Path
from typing import Iterable, Optional

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
FIXTURES = HERE / "fixtures"
TASKS = HERE / "tasks"
DEFAULT_LEVEL = "1.8"                                                       # the one constant: the level of the libraries and of every task
KINDS = ("seed", "fragment", "hard", "ending")
ENDINGS = ("declined", "question")
MAX_ATTEMPTS = 3
ID_RE = re.compile(r"[a-z][a-z0-9-]{1,63}")
NAME_RE = re.compile(r"[A-Za-z_][A-Za-z0-9_]*")
KEYS = {"id", "kind", "category", "domain", "question", "level", "tables", "accepted", "expect", "mock", "retrieval", "heldout", "source"}
HARD_CATEGORIES = ("two-tables", "sort-filter", "confusable", "awkward")
ENDING_CATEGORIES = ("q-col", "q-table", "d-missing", "d-nonadditive", "d-notview", "d-masked")
_CACHE: dict = {}


def known_levels(root: Path = ROOT) -> set[str]:
    """The levels the specification defines: ``spec/1/LEVEL-<x.y>.md``."""
    return {m.group(1) for f in (root / "spec" / "1").glob("LEVEL-*.md") if (m := re.fullmatch(r"LEVEL-([0-9.]+)\.md", f.name))}


# ---- fixtures ----------------------------------------------------------------------------------------------------------------------
def _jsonl_fixtures(name: str) -> dict:
    key = ("jsonl", name)
    if key not in _CACHE:
        f = FIXTURES / name
        _CACHE[key] = {} if not f.is_file() else {d["id"]: d for d in (json.loads(x) for x in f.read_text(encoding="utf-8").splitlines() if x.strip())}
    return _CACHE[key]


def load_fixture(fid: str) -> dict:
    """``{"columns": [...], "rows": [...]}`` for a fixture id (see the module doc)."""
    if fid.startswith(("ex:", "hand:")):
        d = _jsonl_fixtures("examples.jsonl" if fid.startswith("ex:") else "hand.jsonl").get(fid)
        if d is None:
            raise KeyError(f"unknown fixture {fid}")
        return d
    key = ("json", fid)
    if key not in _CACHE:
        f = FIXTURES / f"{fid}.json"
        if not f.is_file():
            raise KeyError(f"unknown fixture {fid}")
        _CACHE[key] = json.loads(f.read_text(encoding="utf-8"))
    return _CACHE[key]


def use_fixtures(filename: str, lines: dict) -> None:
    """Serves the lines (id -> fixture) of ``examples.jsonl`` or ``hand.jsonl`` from memory (a generator checks its tasks before it writes the file)."""
    _CACHE[("jsonl", filename)] = lines


def clear_cache() -> None:
    _CACHE.clear()


# ---- tasks -------------------------------------------------------------------------------------------------------------------------
def load_tasks(folder: Path = TASKS, only: Optional[Iterable[str]] = None) -> list[dict]:
    tasks: list[dict] = []
    for f in sorted(folder.glob("*.jsonl")):
        for n, line in enumerate(f.read_text(encoding="utf-8").splitlines(), 1):
            if line.strip():
                t = json.loads(line)
                t["file"] = f.name
                tasks.append(t)
    ids = [t["id"] for t in tasks]
    dup = sorted({i for i in ids if ids.count(i) > 1})
    if dup:
        raise ValueError(f"duplicate task ids: {dup}")
    if only:
        want = set(only)
        tasks = [t for t in tasks if t["id"] in want]
    return tasks


def table_names(task: dict) -> list[tuple[str, bool]]:
    """(name, as_record) per table of a task."""
    return [(t["name"], bool(t.get("record"))) for t in task.get("tables", [])]


def answerable(task: dict) -> bool:
    """An ending task is one whose expectation is ``{"outcome": "declined"|"question"}``; every other task is answerable."""
    return not any(a.get("outcome") in ENDINGS for a in task.get("expect", []))


def expected_ending(task: dict) -> Optional[str]:
    for a in task.get("expect", []):
        if a.get("outcome") in ENDINGS:
            return a["outcome"]
    return None


def shapes_of(task: dict) -> dict:
    """What the kit's check_sutra is given: {name: {"columns": [{"name","type"}]}} (no marks, no docs)."""
    return {t["name"]: {"columns": [{"name": c["name"], "type": c["type"]} for c in load_fixture(t["fixture"])["columns"]]} for t in task.get("tables", [])}


def offer_of(task: dict) -> dict:
    """What a model is offered: {name: {"record": bool, "columns": [{"name","type","doc"?,"additive"?,"masked"?}]}}."""
    out = {}
    for t in task.get("tables", []):
        marks = t.get("marks") or {}
        cols = []
        for c in load_fixture(t["fixture"])["columns"]:
            col = {"name": c["name"], "type": c["type"]}
            if c.get("doc"):
                col["doc"] = c["doc"]
            col.update(marks.get(c["name"], {}))
            cols.append(col)
        out[t["name"]] = {"record": bool(t.get("record")), "columns": cols}
    return out


def task_hash(task: dict) -> str:
    keep = {k: task.get(k) for k in ("id", "question", "level", "tables", "expect", "accepted")}
    keep["fixtures"] = [load_fixture(t["fixture"]) for t in task.get("tables", [])]
    return hashlib.sha256(json.dumps(keep, sort_keys=True, default=str).encode()).hexdigest()[:16]


def validate(task: dict, levels: Optional[set] = None) -> list[str]:
    """The refusals for one task line: each names the id and the key. Empty means well formed."""
    tid = task.get("id", "?")
    bad: list[str] = []

    def no(key: str, why: str) -> None:
        bad.append(f"{tid}: {key}: {why}")

    for k in sorted(set(task) - KEYS - {"file"}):
        no(k, "unknown key")
    for k in sorted(KEYS - {"retrieval", "heldout", "source"} - set(task)):
        no(k, "missing")
    if bad:
        return bad
    if not isinstance(tid, str) or not ID_RE.fullmatch(tid):
        no("id", "must match [a-z][a-z0-9-]{1,63}")
    kind = task["kind"]
    if kind not in KINDS:
        no("kind", f"must be one of {KINDS}")
    cat = task["category"]
    if (kind == "hard" and cat not in HARD_CATEGORIES) or (kind == "ending" and cat not in ENDING_CATEGORIES):
        no("category", f"'{cat}' is not a {kind} category")
    if not isinstance(task["domain"], str) or (kind != "seed" and task["domain"] != "general"):
        no("domain", "seed: the old domain; every other kind: general")
    q = task["question"]
    if not isinstance(q, str) or not 8 <= len(q) <= 400 or (kind != "seed" and len(q) > 200):
        no("question", "8 to 400 characters (new kinds: at most 200)")
    if task["level"] not in (levels if levels is not None else known_levels()):
        no("level", f"'{task['level']}' is not a level of spec/1")
    if "heldout" in task and not isinstance(task["heldout"], bool):
        no("heldout", "must be a boolean")
    tables = task["tables"]
    if not isinstance(tables, list) or not tables:
        no("tables", "at least one table")
        tables = []
    for t in tables:
        if not isinstance(t, dict) or not NAME_RE.fullmatch(str(t.get("name", ""))) or "fixture" not in t:
            no("tables", f"bad entry {t}")
            continue
        for k in sorted(set(t) - {"name", "fixture", "record", "marks"}):
            no("tables", f"{t['name']}: unknown key {k}")
        try:
            cols = {c["name"] for c in load_fixture(t["fixture"])["columns"]}
        except KeyError:
            no("tables", f"{t['name']}: unknown fixture {t['fixture']}")
            continue
        for c, m in (t.get("marks") or {}).items():
            if c not in cols:
                no("tables", f"{t['name']}: marks column {c} is not in the fixture")
            if m not in ({"additive": False}, {"masked": True}):
                no("tables", f"{t['name']}: marks of {c} must be {{additive: false}} or {{masked: true}}")
    if not isinstance(task["accepted"], list) or not all(isinstance(a, str) for a in task["accepted"]):
        no("accepted", "a list of panels texts")
        return bad
    if not isinstance(task["expect"], list) or not task["expect"]:
        no("expect", "a non-empty list")
        return bad
    m = task["mock"]
    if not isinstance(m, dict):
        no("mock", "a dict")
        return bad
    if answerable(task):
        att = m.get("attempts")
        if not att or not isinstance(att, list) or len(att) > MAX_ATTEMPTS:
            no("mock", f"an answerable task needs mock.attempts (1 to {MAX_ATTEMPTS})")
        elif not task["accepted"]:
            no("accepted", "an answerable task needs at least one accepted answer")
        elif att[-1] not in task["accepted"]:
            no("mock", "the last mock draft is not in accepted")
    else:
        if m.get("ending") != expected_ending(task):
            no("mock", f"mock.ending must equal the expected outcome {expected_ending(task)}")
        if task["accepted"]:
            no("accepted", "an ending task has no accepted answer")
        if not isinstance(m.get("words"), str) or not m["words"]:
            no("mock", "mock.words missing")
    has = bool(task.get("source"))
    if kind == "fragment" and not has:
        no("source", "a fragment task has a source")
    if kind in ("seed", "ending") and has:
        no("source", f"a {kind} task has no source")
    if kind == "hard" and has and task["category"] != "confusable":
        no("source", "only a confusable hard task has a source")
    return bad


def validate_set(tasks: list[dict]) -> list[str]:
    levels = known_levels()
    out = [m for t in tasks for m in validate(t, levels)]
    ids = [t.get("id") for t in tasks]
    out += [f"{i}: duplicate id" for i in sorted({i for i in ids if ids.count(i) > 1})]
    return out
