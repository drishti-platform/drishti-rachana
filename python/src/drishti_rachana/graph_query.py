# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The query fields ``sample``, ``around`` and ``distinct`` (PROTOCOL 6.5, 6.6): their checks and their answers over the reader's rows
after ``filter``. The counterpart of ``GraphQuery`` of java/rachana-data."""
from __future__ import annotations

from decimal import Decimal, InvalidOperation
from typing import Any, Callable, Optional

from .protocol import ProtocolError

_NUMERIC = ("integer", "decimal", "number")
_DISTINCT_WITH = ("filter", "asOf", "params", "distinct")


def _invalid(message: str) -> ProtocolError:
    return ProtocolError("rdp.query.invalid", message)


def _whole(v: Any, lo: int, hi: int, what: str) -> None:
    if v is None:
        return
    if isinstance(v, bool) or not isinstance(v, (int, float)) or v != int(v) or not lo <= int(v) <= hi:
        raise _invalid(f"{what} is a whole number from {lo} to {hi}")


def _object(v: Any, fields: tuple, what: str) -> dict:
    if not isinstance(v, dict):
        raise _invalid(f"{what} is an object")
    for k in v:
        if k not in fields:
            raise _invalid(f"unknown field '{k}' in {what}")
    return v


def ends(sch: dict, name: str) -> tuple:
    """The source and target column names of a table's graph; refused when the table has no such columns."""
    g = sch.get("graph") or {}
    src, dst = g.get("source", "source"), g.get("target", "target")
    names = {c["name"] for c in sch["columns"]}
    if src not in names or dst not in names:
        raise ProtocolError("rdp.query.unsupported", f"{name} has no edge columns '{src}' and '{dst}'", table=name, operation="around")
    return src, dst


def validate(q: dict, sch: dict, name: str, page_rows: int, column: Callable[[str], dict]) -> None:
    """Checks a graph query against what the table can do; raises ProtocolError when it is not offered."""
    can = set(sch.get("can", []))

    def need(op: str) -> None:
        if op not in can:
            raise ProtocolError("rdp.query.unsupported", f"{name} does not declare '{op}'", table=name, operation=op)

    if q.get("distinct") is not None:
        d = _object(q["distinct"], ("col", "limit", "search", "counts"), "distinct")
        if not isinstance(d.get("col"), str):
            raise _invalid("distinct is { col, limit?, search?, counts? }")
        _whole(d.get("limit"), 1, 1000, "distinct.limit")
        if d.get("search") is not None and not isinstance(d["search"], str):
            raise _invalid("distinct.search is text")
        if d.get("counts") is not None and not isinstance(d["counts"], bool):
            raise _invalid("distinct.counts is true or false")
        for k, v in q.items():
            if k not in _DISTINCT_WITH and v is not None:
                raise _invalid(f"with distinct only filter, asOf and params are allowed, not '{k}'")
        need("distinct")
        if column(d["col"]).get("masked"):
            raise ProtocolError("rdp.forbidden", f"{d['col']} is masked and cannot be listed", table=name, column=d["col"])
        return
    if q.get("sample") is not None:
        s = _object(q["sample"], ("top", "by", "keep"), "sample")
        if not isinstance(s.get("by"), str) or s.get("top") is None:
            raise _invalid("sample is { top, by, keep? }")
        _whole(s["top"], 1, page_rows, "sample.top")
        for k in ("cursor", "offset", "group", "sort", "limit"):
            if q.get(k) is not None:
                raise _invalid(f"'{k}' cannot be used with sample")
        need("sample")
        c = column(s["by"])
        if c.get("masked"):
            raise ProtocolError("rdp.forbidden", f"{s['by']} is masked and cannot be sampled by", table=name, column=s["by"])
        if c.get("type") not in _NUMERIC:
            raise _invalid(f"sample.by names a number column, not '{s['by']}'")
    if q.get("around") is not None:
        a = _object(q["around"], ("node", "hops", "dir"), "around")
        if isinstance(a.get("node"), bool) or not isinstance(a.get("node"), (str, int, float)):
            raise _invalid("around is { node, hops?, dir? }")
        _whole(a.get("hops"), 1, 3, "around.hops")
        if a.get("dir") is not None and a["dir"] not in ("both", "out", "in"):
            raise _invalid("around.dir is both, out or in")
        need("around")
        ends(sch, name)


def _text(v: Any) -> str:
    if v is None:
        return ""
    if isinstance(v, float) and v == int(v):
        return str(int(v))
    return v if isinstance(v, str) else str(v)


def _num(v: Any) -> Optional[Decimal]:
    if v is None or isinstance(v, bool) or (isinstance(v, dict) and v.get("$masked")):
        return None
    try:
        return Decimal(str(v))
    except InvalidOperation:
        return None


def _sort_key(v: Any, ctype: str) -> Any:
    if ctype in _NUMERIC:
        n = _num(v)
        return (0, n) if n is not None else (1, str(v))
    return (0, v) if isinstance(v, (int, float)) and not isinstance(v, bool) else (1, str(v))


def distinct(rows: list, d: dict, ctype: str) -> tuple:
    """(values, more) of ``distinct``: ascending, null last, optional counts."""
    col = d["col"]
    limit = int(d.get("limit") or 100)
    search = d["search"].lower() if isinstance(d.get("search"), str) else None
    seen: dict = {}
    for r in rows:
        v = r.get(col)
        none = v is None or (isinstance(v, dict) and v.get("$masked"))
        if search is not None and (none or search not in _text(v).lower()):
            continue
        k = "\u0000null" if none else repr((type(v).__name__ if isinstance(v, bool) else "", v))
        if k in seen:
            seen[k][1] += 1
        else:
            seen[k] = [None if none else v, 1]
    items = list(seen.values())
    full = [i for i in items if i[0] is not None]
    empty = [i for i in items if i[0] is None]
    try:
        full.sort(key=lambda i: _sort_key(i[0], ctype))
    except TypeError:
        full.sort(key=lambda i: str(i[0]))
    items = full + empty
    more = len(items) > limit
    values = [[i[0], i[1]] if d.get("counts") else [i[0]] for i in items[:limit]]
    return values, more


def around(rows: list, a: dict, src: str, dst: str) -> list:
    """The edges within the asked number of hops of a node."""
    node = _text(a["node"])
    hops = int(a.get("hops") or 1)
    way = a.get("dir") or "both"
    reached, frontier, taken = {node}, {node}, []
    seen = set()
    for _ in range(hops):
        if not frontier:
            break
        nxt = set()
        for i, r in enumerate(rows):
            f, t = _text(r.get(src)), _text(r.get(dst))
            out = way != "in" and f in frontier
            inn = way != "out" and t in frontier
            if out or inn:
                if i not in seen:
                    seen.add(i)
                    taken.append(i)
                if out and t not in reached:
                    reached.add(t)
                    nxt.add(t)
                if inn and f not in reached:
                    reached.add(f)
                    nxt.add(f)
        frontier = nxt
    return [rows[i] for i in sorted(taken)]


def sample(rows: list, s: dict, key: list, page_rows: int, keep: Optional[Callable[[dict], bool]], by_type: str) -> list:
    """Every kept edge, then the heaviest of the rest by ``by`` descending, ties in key order; at most ``page_rows``."""
    by = s["by"]

    def order(rs: list) -> list:
        rs = sorted(rs, key=lambda r: tuple(_sort_key(r.get(k), "string") for k in key))      # ties: the key, ascending
        full = [r for r in rs if _num(r.get(by)) is not None]
        empty = [r for r in rs if _num(r.get(by)) is None]
        full.sort(key=lambda r: _num(r.get(by)), reverse=True)                                 # stable: ties keep key order
        return full + empty

    kept = [r for r in rows if keep is not None and keep(r)]
    rest = [r for r in rows if not (keep is not None and keep(r))]
    out = order(kept)[:page_rows]
    return out + order(rest)[:max(0, min(int(s["top"]), page_rows - len(out)))]
