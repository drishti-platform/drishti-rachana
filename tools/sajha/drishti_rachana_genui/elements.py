# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The Elements kinds the elements layer offers (standalone backend): read from the kind manifests the setting ``elements`` names
(``drishti_kinds.json`` of Drishti Elements, format 1, as the conformance fixture ``conformance/fixtures/elements/kinds-format-1``).

``search_elements`` and ``get_element`` answer **offered** kinds only (``genui: offered``, and in ``elements_offered`` when that setting
lists kinds): props with their option class and type, events with their typed detail, binds, data places, the alt text, when to use and the
option schema of the kind. A kind marked ``not-offered`` is never listed; its ``use`` (the Core construct to write) is the words of the
``RGK-211`` refusal. Text only: a manifest holds no row."""
from __future__ import annotations

import json
import threading
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

from .settings import settings

_lock = threading.Lock()
_cache: Dict[Tuple[str, ...], Tuple[Dict[str, dict], Dict[str, Path]]] = {}
_facts: Dict[str, dict] = {}


def _load() -> Tuple[Dict[str, dict], Dict[str, Path]]:
    paths = tuple(settings().elements)
    with _lock:
        if paths in _cache:
            return _cache[paths]
    kinds: Dict[str, dict] = {}
    where: Dict[str, Path] = {}
    for p in paths:
        f = Path(p)
        if f.is_dir():
            f = f / "drishti_kinds.json"
        doc = json.loads(f.read_text(encoding="utf-8"))
        for k in doc.get("kinds") or []:
            if isinstance(k, dict) and isinstance(k.get("kind"), str) and k["kind"].startswith("el."):
                kinds.setdefault(k["kind"], k)
                where.setdefault(k["kind"], f.parent)
    with _lock:
        _cache[paths] = (kinds, where)
    return kinds, where


def reset() -> None:
    """Forgets the loaded manifest and code facts."""
    with _lock:
        _cache.clear()
        _facts.clear()


def manifest() -> Dict[str, dict]:
    """Every Elements kind of the manifest."""
    return dict(_load()[0])


def offered() -> List[str]:
    """The kinds a Sutra may use here, by the manifest and the deployment's allow-list."""
    kinds, _ = _load()
    allow = set(settings().elements_offered)
    return sorted(k for k, e in kinds.items() if e.get("genui") == "offered" and (not allow or k in allow))


def remember_code_facts(bundle: str, report: dict) -> None:
    """check_code's verdict on the ladder of a passing bundle, by its name: the report's ``ladder`` (RGK-212's words, or null when the bundle
    interacts), decided once by the compiler's ``CodeDeclarations.ladder`` (no copy of the rule here). A report without ``ladder`` (a bundle
    older than that) is kept as undecided: the kit then refuses nothing on RGK-212."""
    with _lock:
        _facts[bundle] = {"ladder": report.get("ladder")} if "ladder" in report else {}


def code_facts() -> Dict[str, dict]:
    """The facts of the code bundles checked so far, by hash."""
    with _lock:
        return dict(_facts)


def summary(e: dict) -> dict:
    """A kind as a search result: names and words, no schema."""
    opts = e.get("options") or {}
    return {"kind": e["kind"], "label": e.get("label", ""), "library": e.get("library", ""), "doc": e.get("doc", ""),
            "props": sorted(n for n, o in opts.items() if (o or {}).get("class") in ("value", "expression", "data")),
            "events": list(e.get("events") or []), "bind": sorted(e.get("bind") or {}), "data": list(e.get("data") or [])}


def detail(e: dict, where: Optional[Path]) -> dict:
    """A kind in full: typed props (class, type, required, doc), events with their detail, binds, data places, alt, the option schema."""
    opts = e.get("options") or {}
    props = {n: {k: o[k] for k in ("class", "type", "required", "doc", "enum") if k in o} for n, o in opts.items()
             if (o or {}).get("class") in ("value", "expression", "data")}
    out = {"found": True, "kind": e["kind"], "label": e.get("label", ""), "library": e.get("library", ""), "tag": e.get("tag", ""),
           "stability": e.get("stability", ""), "doc": e.get("doc", ""), "props": props,
           "code_only": sorted(n for n, o in opts.items() if (o or {}).get("class") == "code-only"),
           "events": list(e.get("events") or []), "event_detail": e.get("eventDetail") or {}, "bind": e.get("bind") or {},
           "data": list(e.get("data") or []), "alt": e.get("alt", ""),
           "when": {"use": "when no Core kind says it (the ladder refuses an element Core covers, RGK-210)",
                    "avoid": "for what a Core kind covers; never to write rows (data comes from data: entries)"}}
    schema = _schema(e, where)
    if schema is not None:
        out["schema"] = schema
    return out


def _schema(e: dict, where: Optional[Path]) -> Optional[dict]:
    ref = str(e.get("schema") or "")
    if "#" not in ref or where is None:
        return None
    file, _, pointer = ref.partition("#")
    candidates = [where / file, where / Path(file).parent / "options.schema.json"]
    for f in candidates:
        try:
            node: Any = json.loads(f.resolve().read_text(encoding="utf-8"))
        except (OSError, ValueError):
            continue
        if not f.resolve().is_relative_to(where.resolve()):
            return None
        for part in [x for x in pointer.split("/") if x]:
            if not isinstance(node, dict) or part.replace("~1", "/").replace("~0", "~") not in node:
                node = None
                break
            node = node[part.replace("~1", "/").replace("~0", "~")]
        if isinstance(node, dict):
            return node
    return None


def search(query: str = "", limit: int = 10, library: str = "") -> List[dict]:
    """Offered kinds found by words and library."""
    kinds, _ = _load()
    words = [w for w in str(query or "").lower().split() if w]
    hits = []
    for k in offered():
        e = kinds[k]
        if library and e.get("library") != library:
            continue
        text = " ".join([k, e.get("label", ""), e.get("doc", ""), e.get("library", ""), " ".join(e.get("options") or {}),
                         " ".join(e.get("events") or [])]).lower()
        score = sum(text.count(w) for w in words) if words else 1
        if score:
            hits.append((-score, k))
    return [summary(kinds[k]) for _, k in sorted(hits)[: max(1, min(int(limit or 10), 25))]]


def get(kind: str) -> dict:
    """One offered kind in full, or a not-found answer."""
    kinds, where = _load()
    e = kinds.get(kind)
    if e is None or kind not in offered():
        near = [k for k in offered() if kind and (kind.split(".")[-1][:3] in k)][:5]
        out = {"found": False, "kind": kind, "nearest": near}
        if e is not None and e.get("use"):
            out["use"] = e["use"]
        return out
    return detail(e, where.get(kind))
