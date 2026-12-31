# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The console-screen tasks (``eval/console_screens/tasks.jsonl``): five hand-coded console screens as an offline evaluation corpus. The loader and the checks
that need no compiler and no browser, the preflight and the report's numbers. No screen is replaced by anything generated here."""
from __future__ import annotations

import json
from pathlib import Path

from .adaptors import ADAPTORS

TASKS = Path(__file__).resolve().parent / "tasks.jsonl"
KEYS = {"id", "kind", "screen", "question", "level", "tables", "actions", "ids", "features", "scenario", "weight", "expected_by_reading", "gaps"}
WEIGHT = ("template", "script", "handler")


def load_tasks(path: Path = TASKS) -> list[dict]:
    return [json.loads(x) for x in path.read_text(encoding="utf-8").splitlines() if x.strip()]


def validate(task: dict) -> list[str]:
    tid = task.get("id", "?")
    bad = [f"{tid}: {k}: unknown key" for k in sorted(set(task) - KEYS)] + [f"{tid}: {k}: missing" for k in sorted(KEYS - set(task))]
    if bad:
        return bad
    if task["kind"] != "console" or task["screen"] not in ADAPTORS:
        return [f"{tid}: kind or screen"]
    adaptor = ADAPTORS[task["screen"]]
    if adaptor.app_page not in task["ids"]["pages"]:
        bad.append(f"{tid}: ids: the adaptor's page {adaptor.app_page} is not asked for")
    named = {x for group in task["ids"].values() for x in group}
    used = list(adaptor.selectors.values()) + [t for _, t in adaptor.patterns]
    for selector in used:
        for attr in ("[data-panel='", "[data-overlay='", "[data-ctl='"):
            for part in selector.split(attr)[1:]:
                if part.split("'")[0] not in named:
                    bad.append(f"{tid}: ids: the adaptor relies on {part.split(chr(39))[0]}, which the task does not ask for")
    listed = {f"{f}::{t}" for f, names in adaptor.tests.items() for t in names}
    bad += [f"{tid}: features: {t} is not a test of the adaptor" for f in task["features"] for t in f["tests"] if t not in listed]
    for t in task["tables"]:
        if set(t) != {"name", "key", "columns"} or t["key"] not in [c["name"] for c in t["columns"]]:
            bad.append(f"{tid}: tables: {t['name']}: names and types only; the key is a column")
    for a in task["actions"]:
        if a["mode"] not in ("write", "compute", "upload", "job") or not isinstance(a["published"], bool):
            bad.append(f"{tid}: actions: {a.get('name')}: mode or published")
    if sorted(task["weight"]) != sorted(WEIGHT) or not task["features"] or not task["scenario"]:
        bad.append(f"{tid}: weight, features or scenario")
    return sorted(set(bad))


def validate_set(tasks: list[dict]) -> list[str]:
    out = [m for t in tasks for m in validate(t)]
    if sorted(t["screen"] for t in tasks) != sorted(ADAPTORS):
        out.append("one task per adaptor")
    return out


def preflight(task: dict, offered: set[str]) -> list[str]:
    """The task's tables the test stack does not offer. Any one makes the screen "not runnable", which is not a score of 0."""
    return sorted(t["name"] for t in task["tables"] if t["name"] not in offered)


def score(task: dict, offered: set[str], run: dict | None = None) -> dict:
    """A screen's numbers. ``run``: ``checked``, ``layout``, ``accessibility``, ``phone`` (booleans), ``hand_edits`` (number) and ``tests``
    (``file::function`` -> passed; one that is absent did not pass). A feature with no test is not measured, never passed."""
    adaptor = ADAPTORS[task["screen"]]
    row = {"screen": task["screen"], "expected_by_reading": task["expected_by_reading"], "ids_given_in_task": True}
    missing = preflight(task, offered)
    if missing or run is None:
        return {**row, "runnable": not missing, "not_offered": missing, "measured": False}
    listed = [f"{f}::{t}" for f, names in adaptor.tests.items() for t in names if t not in adaptor.outside_tests]
    passed = {t for t in listed if run["tests"].get(t) is True}
    features = task["features"]
    counts = (bool(listed) and len(passed) == len(listed) and run["hand_edits"] == 0
              and all(run[k] is True for k in ("checked", "layout", "accessibility", "phone")))
    return {**row, "runnable": True, "measured": True, "counts": counts, "tests_passed": len(passed), "tests_listed": len(listed),
            "tests_outside": sorted(adaptor.outside_tests),
            "features_passing": sum(1 for f in features if f["tests"] and set(f["tests"]) <= passed), "features_asked": len(features),
            "features_not_measured": [f["text"] for f in features if not f["tests"]]}
