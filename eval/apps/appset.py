# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The application tasks (``eval/apps/tasks/*.jsonl``): the loader and the checks that need no compiler.

The line follows the task format of ``eval/taskset.py`` (id, kind, category, domain, level, question, tables, expect, heldout, source) with what an
application adds: ``layer``, ``actions`` (the contracts offered), ``features``, ``scenario``, ``refusals`` and ``expected`` (the folder of the expected
documents). A table gives its columns and never rows. ``validate`` holds each task and its expected documents to the rules of a generated
application; it does not compile them (no runtime reads level 1.10 yet)."""
from __future__ import annotations

import json
import re
from pathlib import Path

import yaml

APPS = Path(__file__).resolve().parent
TASKS = APPS / "tasks"
FAMILIES = ("form-workflow", "master-detail", "editable-grid", "wizard", "what-if", "navigation")
PER_FAMILY, HELDOUT_PER_FAMILY = 10, 2
KEYS = {"id", "kind", "category", "domain", "level", "question", "layer", "tables", "actions", "features", "expect", "scenario", "refusals",
        "expected", "heldout", "source"}


QUIET = {"set", "toggle", "clear", "notify", "tone", "to", "refresh", "open", "close"}      # what a list not started by a gesture may hold
RESERVED_FIELDS = {"args", "state", "app", "ctl", "flow", "input"}


class _Loader(yaml.SafeLoader):
    """``on`` is a key in Rachana, not YAML 1.1's boolean."""


_Loader.yaml_implicit_resolvers = {k: [(t, r) for t, r in v if t != "tag:yaml.org,2002:bool"] for k, v in yaml.SafeLoader.yaml_implicit_resolvers.items()}
_Loader.add_implicit_resolver("tag:yaml.org,2002:bool", re.compile(r"^(?:true|false)$"), list("tf"))


def read_document(path: Path) -> dict:
    return yaml.load(path.read_text(encoding="utf-8"), Loader=_Loader)


def load_tasks(folder: Path = TASKS) -> list[dict]:
    return [json.loads(x) for f in sorted(folder.glob("*.jsonl")) for x in f.read_text(encoding="utf-8").splitlines() if x.strip()]


def _walk(node):
    """Every mapping of a document."""
    if isinstance(node, dict):
        yield node
        for v in node.values():
            yield from _walk(v)
    elif isinstance(node, list):
        for v in node:
            yield from _walk(v)


def check_documents(task: dict, root: Path = APPS) -> list[str]:
    bad: list[str] = []
    folder = root / task["expected"]
    apps = sorted(folder.glob("*.app.yaml"))
    if len(apps) != 1:
        return [f"{task['id']}: expected: one <name>.app.yaml"]
    app = read_document(apps[0])
    name = app["app"]
    offered = {t["name"]: {c["name"] for c in t["columns"]} for t in task["tables"]}
    contracts = {a["name"]: a for a in task["actions"]}
    named = set(app.get("actions", []))
    pages = app["pages"]

    def no(where: str, why: str) -> None:
        bad.append(f"{task['id']}: {where}: {why}")

    if named - set(contracts):
        no(apps[0].name, f"actions not offered: {sorted(named - set(contracts))}")
    if len(pages) > 12:
        no(apps[0].name, "more than 12 pages")
    for d in app.get("state", {}).values():
        if d.get("remember") == "user":
            no(apps[0].name, "remember: user before approval")
    for event in app.get("events", {}):
        if event == "enter" or not re.fullmatch(r"[a-z][a-z0-9-]{0,31}", event):
            no(apps[0].name, f"event name: {event}")
    for pid, entry in pages.items():
        path = folder / "pages" / f"{pid}.sutra.yaml"
        if not path.is_file():
            no(pid, "page file missing")
            continue
        raw = path.read_text(encoding="utf-8")
        doc = read_document(path)
        if f"\nrachana: {task['level']}\n" not in raw or doc.get("app") != name or entry["sutra"] != f"{doc['sutra']}@{doc['version']}":
            no(pid, "level, app: or the page reference does not match")
        if "://" in raw.split("\n", 3)[3]:
            no(pid, "an address written by hand")
        for d in doc.get("data", {}).values():
            if "rows" in d or "record" in d or "url" in d:
                no(pid, "rows or an address written into data")
            if "table" in d and d["table"] not in offered:
                no(pid, f"table not offered: {d['table']}")
            if "what-if" in d and (d["what-if"] not in named or contracts.get(d["what-if"], {}).get("mode") != "compute"):
                no(pid, f"what-if is not a compute contract of the application: {d['what-if']}")
        for effects in doc.get("on", {}).values():
            if any(set(e) - {"when"} - QUIET for e in effects):
                no(pid, "a page's on: runs only set, toggle, clear, notify, refresh, open and close")
        panels = [p for p in _walk(doc) if "kind" in p and "id" in p and p["kind"] not in ("dialog", "segmented", "dropdown")]
        if len(panels) > 60 or len(doc.get("overlays", {})) > 4:
            no(pid, "too many panels or overlays")
        for m in _walk(doc):
            for key in ("go", "page"):
                if key in m and isinstance(m[key], str) and m[key] not in pages:
                    no(pid, f"{key} to a page the application does not have: {m[key]}")
            used = [m.get("host"), *(m[k].get("action") for k in ("flow", "form") if isinstance(m.get(k), dict))]
            for a in used:
                if isinstance(a, str) and (a not in named or contracts.get(a, {}).get("mode") != "write"):
                    no(pid, f"not a write contract of the application: {a}")
            if "host" in m and m["host"] in contracts:
                given, declared = set(m.get("with", {})), contracts[m["host"]]["input"]
                if given - set(declared) or {n for n, d in declared.items() if d.get("required")} - given:
                    no(pid, f"inputs of {m['host']} do not fit its contract")
            form = m.get("flow") if isinstance(m.get("flow"), dict) else m.get("form") if isinstance(m.get("form"), dict) else {}
            steps = {x["id"] for x in form.get("steps", [])}
            for f in form.get("fields", []):
                if f["id"] in RESERVED_FIELDS:
                    no(pid, f"a field id a rule would read as the screen: {f['id']}")
                if steps and f.get("step") not in steps:
                    no(pid, f"field {f['id']} names no step")
            if isinstance(m.get("flow"), dict) and any("fields" in x for x in form.get("steps", [])):
                no(pid, "a flow's fields are flat, each naming its step")
            if "confirm" in m:
                no(pid, "a generated screen writes no confirmation words")
            if m.get("optimistic"):
                no(pid, "optimistic: true")
            if "fire" in m and m["fire"] in ("enter",):
                no(pid, "an event named enter")
            if "fire" in m and m["fire"] not in app.get("events", {}):
                no(pid, f"event not declared: {m['fire']}")
    return bad


def validate(task: dict, root: Path = APPS) -> list[str]:
    tid = task.get("id", "?")
    bad = [f"{tid}: {k}: unknown key" for k in sorted(set(task) - KEYS)] + [f"{tid}: {k}: missing" for k in sorted(KEYS - set(task))]
    if bad:
        return bad
    if not re.fullmatch(r"[a-z][a-z0-9-]{1,63}", tid):
        bad.append(f"{tid}: id: must match [a-z][a-z0-9-]{{1,63}}")
    if task["kind"] != "app" or task["category"] not in FAMILIES or task["layer"] != "L1":
        bad.append(f"{tid}: kind, category or layer")
    if not 8 <= len(task["question"]) <= 400:
        bad.append(f"{tid}: question: 8 to 400 characters")
    for t in task["tables"]:
        if set(t) - {"name", "key", "columns", "marks"} or t["key"] not in [c["name"] for c in t["columns"]]:
            bad.append(f"{tid}: tables: {t['name']}: names, types and marks only; the key is a column")
    if not task["features"] or not task["expect"] or not task["scenario"] or not task["refusals"]:
        bad.append(f"{tid}: features, expect, scenario and refusals are not empty")
    for r in task["refusals"]:
        if r.get("expect") != "declined" or not r.get("words", "").startswith("DECLINED: ") or not r.get("ask") or not r.get("rule"):
            bad.append(f"{tid}: refusals: ask, expect declined, rule and words")
    return bad + check_documents(task, root)


def validate_set(tasks: list[dict], root: Path = APPS) -> list[str]:
    out = [m for t in tasks for m in validate(t, root)]
    ids = [t["id"] for t in tasks]
    out += [f"{i}: duplicate id" for i in sorted({i for i in ids if ids.count(i) > 1})]
    questions = [t["question"] for t in tasks]
    out += [f"duplicate question: {q}" for q in sorted({q for q in questions if questions.count(q) > 1})]
    for f in FAMILIES:
        mine = [t for t in tasks if t["category"] == f]
        if len(mine) != PER_FAMILY or sum(t["heldout"] for t in mine) != HELDOUT_PER_FAMILY:
            out.append(f"{f}: {PER_FAMILY} tasks, {HELDOUT_PER_FAMILY} of them held out")
    return out
