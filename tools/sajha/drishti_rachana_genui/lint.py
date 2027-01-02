# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Advice about a generated Sutra that compiles but reads badly: warnings only, never a reason to refuse.

    RGK-136  a donut of more than 12 slices (use hbar)          RGK-137  a line whose x values are not in order
    RGK-138  a metric with no fmt                               RGK-139  a table of more than 20 columns

RGK-136 and RGK-137 need rows, so they speak only where the Sutra writes them (``data: {name: {rows: [...]}}``); RGK-139 also reads the
columns of an offered table that a ``table`` panel without ``columns:`` shows whole."""
from __future__ import annotations

from typing import Any, Iterator, Optional

MAX_SLICES = 12
MAX_COLUMNS = 20


def _panels(panels: Any, path: str) -> Iterator[tuple[dict, str]]:
    for i, p in enumerate(panels if isinstance(panels, list) else []):
        if isinstance(p, dict):
            here = f"{path}/{i}"
            yield p, here
            for key in ("panels", "children"):
                yield from _panels(p.get(key), f"{here}/{key}")


def _name(expr: Any) -> Optional[str]:
    """The data entry a panel reads whole (``$.name``); None for any other expression."""
    return expr[2:] if isinstance(expr, str) and expr.startswith("$.") and expr[2:].isidentifier() else None


def lint(doc: Any, offered: Optional[dict] = None) -> list[dict]:
    """``[{code, message, path}]`` for the panels of a Sutra document; ``offered`` is the kit's table name to columns."""
    if not isinstance(doc, dict):
        return []
    data = doc.get("data") if isinstance(doc.get("data"), dict) else {}
    out: list[dict] = []

    def add(code: str, message: str, path: str) -> None:
        out.append({"code": code, "message": message, "path": path})

    def rows(name: Optional[str]) -> list:
        entry = data.get(name) if name else None
        found = entry.get("rows") if isinstance(entry, dict) else None
        return found if isinstance(found, list) and all(isinstance(r, dict) for r in found) else []

    def columns_of(name: Optional[str]) -> list:
        entry = data.get(name) if name else None
        table = str(entry.get("table")) if isinstance(entry, dict) and "table" in entry else name
        return ((offered or {}).get(table) or {}).get("columns") or []

    for p, here in _panels(doc.get("panels"), "/panels"):
        kind = p.get("kind")
        name = _name(p.get("rows"))
        if (kind == "hbar" and p.get("shape") == "donut") or (kind == "chart" and p.get("type") in ("pie", "donut")):
            n = len(rows(name))
            if n > MAX_SLICES:
                add("RGK-136", f"a donut of {n} slices cannot be read; more than {MAX_SLICES}: use hbar, or group the small ones", here)
        elif kind == "line":
            x = p.get("x") or "tenor"
            values = [r.get(x) for r in rows(name)]
            same = len(values) > 1 and (all(isinstance(v, str) for v in values)
                                        or all(isinstance(v, (int, float)) and not isinstance(v, bool) for v in values))
            if same and values != sorted(values):
                add("RGK-137", f"the line's x ({x}) is not in order, so it doubles back: write rows: sort(${'.'}{name}, @.{x})", here)
        elif kind == "metric" and "fmt" not in p:
            add("RGK-138", "a metric with no fmt shows the number as it comes: give it one (amount0, pct2, compact, ...)", here)
        elif kind in ("table", "grid"):
            cols = p.get("columns")
            n = len(cols) if isinstance(cols, list) else (len(columns_of(name)) if cols is None else 0)
            if n > MAX_COLUMNS:
                add("RGK-139", f"a table of {n} columns is hard to read; name at most {MAX_COLUMNS} in columns:", here)
    return out
