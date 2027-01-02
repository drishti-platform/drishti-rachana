# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Action contracts of the standalone backend: what an application may ask its host to do (level 1.10, 2.18.6). The host registers each
contract (:func:`register_action`) with its words, its mode (``write``: a change a person confirms; ``compute``: a what-if computation)
and its input's shape, and optionally a check that runs the host's own rules on a call. ``describe_actions`` answers names, words and
shapes, never a value; a driven or tested application calls :func:`dry_run`, which runs the checks only and never the write
(the host's write path is the host's own, outside the kit, and a person confirms it)."""
from __future__ import annotations

import re
import threading
from typing import Any, Callable, Dict, List, Optional

_lock = threading.Lock()
_actions: Dict[str, Dict[str, Any]] = {}
NAME = re.compile(r"^[a-z][a-z0-9._-]{0,63}$")
TYPES = {"text", "number", "integer", "decimal", "date", "datetime", "boolean", "list"}


def register_action(name: str, words: str, mode: str, inputs: Dict[str, Dict[str, Any]], *, title: str = "",
                    check: Optional[Callable[[Dict[str, Any]], List[str]]] = None, requires: str = "") -> None:
    """``inputs``: field -> {type, required?, enum?, doc?}. ``check(values) -> [reasons]``: the host's own rules (empty: they pass)."""
    if not NAME.match(name):
        raise ValueError(f"action name {name!r}: [a-z][a-z0-9._-]")
    if mode not in ("write", "compute"):
        raise ValueError("mode is write or compute")
    for f, d in inputs.items():
        if str(d.get("type", "text")) not in TYPES:
            raise ValueError(f"input {f}: type is one of {', '.join(sorted(TYPES))}")
    with _lock:
        _actions[name] = {"name": name, "title": title or name, "words": words, "mode": mode,
                          "input": {f: {k: v for k, v in (("type", d.get("type")), ("required", d.get("required")),
                                                          ("enum", d.get("enum", d.get("values"))), ("doc", d.get("doc"))) if v is not None}
                                    for f, d in inputs.items()},
                          "requires": requires, "check": check}


def unregister_action(name: str) -> None:
    """Removes a registered action contract."""
    with _lock:
        _actions.pop(name, None)


def clear() -> None:
    """Removes every registered action contract."""
    with _lock:
        _actions.clear()


def describe(permissions: List[str], name: str = "") -> List[Dict[str, Any]]:
    """The contracts offered to a caller holding ``permissions`` (one, when ``name`` is given): names, words and shapes."""
    with _lock:
        items = list(_actions.values())
    out = []
    for a in sorted(items, key=lambda x: x["name"]):
        if (name and a["name"] != name) or (a["requires"] and a["requires"] not in permissions):
            continue
        out.append({k: a[k] for k in ("name", "title", "words", "mode", "input")})
    return out


def dry_run(name: str, values: Any, permissions: List[str]) -> Dict[str, Any]:
    """The checks of one call, never the write: ``{action, dryRun: true, outcome: sent|refused, problems}`` (``sent``: it would be sent)."""
    with _lock:
        a = _actions.get(name)
    if a is None or (a["requires"] and a["requires"] not in permissions):
        return {"action": name, "dryRun": True, "outcome": "refused",
                "problems": [{"code": "RGK-203", "message": f"the action {name} is not offered to you here"}]}
    vals = values if isinstance(values, dict) else {}
    problems = []
    for f, d in a["input"].items():
        if d.get("required") and vals.get(f) in (None, ""):
            problems.append({"code": "RGK-204", "message": f"{name}: the input {f} is required", "field": f})
        elif f in vals and d.get("enum") and vals[f] not in d["enum"]:
            problems.append({"code": "RGK-204", "message": f"{name}: the input {f} is one of the contract's values", "field": f})
        elif f in vals and vals[f] is not None and not _typed(d.get("type", "text"), vals[f]):
            problems.append({"code": "RGK-204", "message": f"{name}: the input {f} is a {d.get('type', 'text')}", "field": f})
    problems += [{"code": "RGK-204", "message": f"{name}: {f} is not an input of the contract", "field": f} for f in vals if f not in a["input"]]
    if not problems and a["check"] is not None:
        try:
            problems += [{"code": "RGK-204", "message": f"{name}: {r}"} for r in a["check"](dict(vals)) or []]
        except Exception as e:  # noqa: BLE001 - the host's rule failing is a refusal, never a crash of the tool
            problems.append({"code": "RGK-204", "message": f"{name}: the host's check failed ({type(e).__name__})"})
    return {"action": name, "mode": a["mode"], "dryRun": True, "outcome": "refused" if problems else "sent", "problems": problems}


def _typed(t: str, v: Any) -> bool:
    if t in ("number", "decimal"):
        return isinstance(v, (int, float)) and not isinstance(v, bool)
    if t == "integer":
        return isinstance(v, int) and not isinstance(v, bool)
    if t == "boolean":
        return isinstance(v, bool)
    if t == "list":
        return isinstance(v, list)
    return isinstance(v, str)
