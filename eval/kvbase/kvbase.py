# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The KV-BASE tasks (``eval/kvbase/tasks.jsonl``): five hand-coded console screens as an offline evaluation corpus. The loader and the checks
that need no compiler and no browser. No screen is replaced by anything generated here."""
from __future__ import annotations

import json
from pathlib import Path

from .adaptors import ADAPTORS

TASKS = Path(__file__).resolve().parent / "tasks.jsonl"
KEYS = {"id", "kind", "screen", "question", "level", "tables", "actions", "ids", "features", "scenario", "weight", "today_percent", "gaps"}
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
        for attr in ("[data-panel='", "[data-overlay='"):
            for part in selector.split(attr)[1:]:
                if part.split("'")[0] not in named:
                    bad.append(f"{tid}: ids: the adaptor relies on {part.split(chr(39))[0]}, which the task does not ask for")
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
