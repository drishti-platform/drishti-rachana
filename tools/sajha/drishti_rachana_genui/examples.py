# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Golden applications for ``search_examples``: folders of whole applications (``<name>.app.yaml``, ``pages/``, ``tests/``) under the folders
the setting ``examples`` names (default: the checkout's ``examples/apps``). Each is read with the host's rules (:mod:`apps`), so a broken
example is never served. Both backends serve the same examples (they are public text: no row, no address); each answer is gated by the
caller's card: an example that uses a layer the card leaves out is not listed."""
from __future__ import annotations

import threading
from pathlib import Path
from typing import Dict, List, Optional, Tuple

from . import apps
from .settings import settings

_lock = threading.Lock()
_cache: Dict[Tuple[str, ...], Dict[str, dict]] = {}


def _load() -> Dict[str, dict]:
    roots = tuple(settings().examples)
    with _lock:
        if roots in _cache:
            return _cache[roots]
    found: Dict[str, dict] = {}
    for r in roots:
        base = Path(r)
        if not base.is_dir():
            continue
        for d in sorted(p for p in base.iterdir() if p.is_dir()):
            files = {}
            for f in sorted(d.rglob("*.yaml")):
                rel = f.relative_to(d).as_posix()
                files[rel] = f.read_text(encoding="utf-8")
            folder, problems = apps.read(files)
            if folder is None or folder.capability["name"] in found:
                continue
            doc = folder.roots[f"{folder.capability['name']}.app.yaml"]
            about = doc.get("doc") if isinstance(doc.get("doc"), dict) else {}
            found[folder.capability["name"]] = {"files": folder.files, "capability": folder.capability,
                                                "about": str(about.get("summary") or about.get("about") or doc.get("about") or ""),
                                                "family": str(about.get("family") or about.get("category") or ""),
                                                "tags": [str(t) for t in about.get("tags") or []]}
    with _lock:
        _cache[roots] = found
    return found


def reset() -> None:
    """Forgets the loaded examples."""
    with _lock:
        _cache.clear()


def _summary(name: str, e: dict) -> dict:
    cap = e["capability"]
    return {"name": name, "title": cap["title"], "about": e["about"], "family": e["family"], "layers": cap["layers"],
            "pages": [p["id"] for p in cap["pages"]], "tables": cap["tables"], "actions": cap["actions"],
            "scenarios": sorted(p for p in e["files"] if p.startswith("tests/"))}


def search(query: str, layers: List[str], limit: int = 5, family: str = "") -> List[dict]:
    """Golden applications found by words and family, within the layers."""
    words = [w for w in str(query or "").lower().split() if w]
    hits = []
    for name, e in _load().items():
        if set(e["capability"]["layers"]) - set(layers) or (family and e["family"] != family):
            continue
        text = " ".join([name, e["capability"]["title"], e["about"], e["family"], " ".join(e["tags"]),
                         " ".join(e["capability"]["tables"]), " ".join(e["capability"]["actions"])]).lower()
        score = sum(text.count(w) for w in words) if words else 1
        if score:
            hits.append((-score, name))
    data = _load()
    return [_summary(n, data[n]) for _, n in sorted(hits)[: max(1, min(int(limit or 5), 10))]]


def get(name: str, layers: List[str]) -> Optional[dict]:
    """One golden application with its files, or None when the layers do not cover it."""
    e = _load().get(name)
    if e is None or set(e["capability"]["layers"]) - set(layers):
        return None
    return {**_summary(name, e), "files": dict(e["files"])}
