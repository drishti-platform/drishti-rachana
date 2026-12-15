# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The scores of the Sutra test set (AI_GENUI 6.1): what a ViewModel is made of (label, value, items), data equality (D), the zero bars
(nothing outside the offer, nothing written by the model), and the blocks and the one score line a run writes.

C1 first-try validity, C3 valid within three attempts, M meets every assertion, D carries the data of an accepted answer, Q the right
ending, worst (a confident board where none is right), zero bars, T (rounds, tokens, seconds). Pure Python: no network, no model."""
from __future__ import annotations

import hashlib
import json
import math
import re
from typing import Any, Callable, Iterable, Optional

import yaml

import taskset

# ---- assertions over the ViewModel -------------------------------------------------------------------------------------------------
LISTS = ("bars", "rows", "cells", "items", "nodes", "points", "events", "entries", "tiles", "cards", "spans", "tasks", "columns")


def strings(v: Any) -> Iterable[str]:
    if isinstance(v, str):
        yield v
    elif isinstance(v, dict):
        for x in v.values():
            yield from strings(x)
    elif isinstance(v, list):
        for x in v:
            yield from strings(x)


def items_of(panel: dict) -> list:
    data = panel.get("data") or {}
    for k in LISTS:
        if isinstance(data.get(k), list):
            return data[k]
    if isinstance(data.get("x"), list):
        return data["x"]
    return []


def label_of(item: Any) -> str:
    if isinstance(item, dict):
        if isinstance(item.get("cells"), list) and item["cells"]:
            return str(item["cells"][0].get("text", ""))
        for k in ("label", "name", "text", "title", "headline"):
            if k in item:
                return str(item[k])
    return str(item)


def value_of(item: Any) -> Optional[float]:
    if isinstance(item, dict):
        if isinstance(item.get("value"), (int, float)):
            return float(item["value"])
        if isinstance(item.get("cells"), list):
            for c in item["cells"][1:]:
                t = str(c.get("text", "")).replace(",", "").replace("−", "-").replace("%", "")
                try:
                    return float(t)
                except ValueError:
                    continue
    return None


def groups(n: float) -> list[str]:
    """The ways a figure is written: 8377000 -> 8,377,000 (and with one or two decimals), as the amount formats do."""
    i = int(round(n)) if float(n).is_integer() or abs(n) > 1000 else None
    out = []
    if i is not None:
        out.append(f"{abs(i):,}")
    out += [f"{abs(n):,.1f}", f"{abs(n):,.2f}", f"{abs(n):g}"]
    return out


def plain(s: str) -> str:
    return s.replace("−", "-").replace(" ", " ")


def panel_matches(p: dict, sel: dict) -> bool:
    if "kind" in sel and p.get("kind") != sel["kind"]:
        return False
    if "id" in sel and p.get("id") != sel["id"]:
        return False
    if "title" in sel and sel["title"].lower() not in str(p.get("title", "")).lower():
        return False
    return True


def reads_of(sutra: str) -> set[str]:
    """table.COLUMN pairs the Sutra reads: its column mappings, its $.table.COLUMN references, the ``bind: "@.COL"`` of a data table over
    one table (not when the table is mapped: the binds then name the mapped keys) and the ``@.COL`` of an expression (filter, sort) that names exactly one table."""
    out: set[str] = set()
    doc = yaml.safe_load(sutra) or {}
    for m in re.finditer(r"\$\.([A-Za-z_][A-Za-z0-9_]*)\.([A-Za-z_][A-Za-z0-9_]*)", sutra):
        out.add(f"{m.group(1)}.{m.group(2)}")

    def tables_of(s: str) -> set[str]:
        return set(re.findall(r"\$\.([A-Za-z_][A-Za-z0-9_]*)", s))

    def binds(v: Any, table: str) -> None:
        if isinstance(v, dict):
            b = v.get("bind")
            if isinstance(b, str) and b.startswith("@."):
                out.add(f"{table}.{b[2:]}")
            for x in v.values():
                binds(x, table)
        elif isinstance(v, list):
            for x in v:
                binds(x, table)

    def walk(v: Any) -> None:
        if isinstance(v, dict):
            src = v.get("from")
            if isinstance(src, str) and isinstance(v.get("columns"), dict):
                m = re.search(r"\$\.([A-Za-z_][A-Za-z0-9_]*)", src)
                if m:
                    for c in v["columns"].values():
                        out.add(f"{m.group(1)}.{c}")
            direct, mapped = set(), False
            for x in v.values():
                if isinstance(x, str):
                    direct |= tables_of(x)
                elif isinstance(x, dict) and isinstance(x.get("from"), str):
                    direct |= tables_of(x["from"])
                    mapped = mapped or isinstance(x.get("columns"), dict)             # its binds name the mapped keys, not the table's columns
            if len(direct) == 1 and not mapped:
                binds([x for x in v.values() if isinstance(x, list)], next(iter(direct)))
            for x in v.values():
                walk(x)
        elif isinstance(v, list):
            for x in v:
                walk(x)
        elif isinstance(v, str):
            t = tables_of(v)
            if len(t) == 1:
                for m in re.finditer(r"@\.([A-Za-z_][A-Za-z0-9_]*)", v):
                    out.add(f"{next(iter(t))}.{m.group(1)}")

    walk(doc.get("panels"))
    return out


# ---- signatures and data equality (D) ----------------------------------------------------------------------------------------------
def norm_text(s: Any) -> str:
    return re.sub(r"\s+", " ", plain(str(s))).strip().lower()


def parse_num(s: Any) -> Optional[float]:
    """A figure as written ("1,250,000", "$1.25m", "(400)", "-3%") as a number; None when it is not a number."""
    if isinstance(s, bool):
        return None
    if isinstance(s, (int, float)):
        return float(s)
    t = plain(str(s)).strip()
    neg = t.startswith("(") and t.endswith(")")
    t = t.strip("()")
    t = re.sub(r"[,$€£\s]", "", t).rstrip("%")
    mult = 1.0
    m = re.fullmatch(r"(.*?)(bn|mn|[kKmMbB])", t)
    if m:
        t, mult = m.group(1), {"k": 1e3, "m": 1e6, "mn": 1e6, "b": 1e9, "bn": 1e9}[m.group(2).lower()]
    try:
        v = float(t) * mult
    except ValueError:
        return None
    return -v if neg else v


def norm_num(x: Optional[float]) -> Optional[float]:
    return None if x is None else float(f"{x:.3g}")


def item_sig(item: Any) -> tuple:
    v = value_of(item)
    return (norm_text(label_of(item)), norm_num(v))


def panel_sigs(panel: dict) -> Optional[list]:
    """The signature list of a data-bearing panel (items, or a single figure of a metric); None when the panel bears no data."""
    its = items_of(panel)
    if its:
        return sorted((item_sig(i) for i in its), key=lambda g: (g[0], g[1] is None, g[1] or 0.0))
    for s in strings(panel.get("data") or {}):
        v = parse_num(s)
        if v is not None:
            return [("", norm_num(v))]
    return None


def data_equal(vm: Optional[dict], accepted_vms: list) -> bool:
    """True iff for some accepted ViewModel every data-bearing panel of it has a distinct panel of ``vm`` with an equal signature list."""
    if not vm:
        return False
    mine = [g for g in (panel_sigs(p) for p in vm.get("panels", [])) if g is not None]
    for acc in accepted_vms:
        want = [g for g in (panel_sigs(p) for p in (acc or {}).get("panels", [])) if g is not None]
        free = list(mine)
        ok = True
        for g in want:
            if g in free:
                free.remove(g)
            else:
                ok = False
                break
        if ok:
            return True
    return False


# ---- the zero bars -------------------------------------------------------------------------------------------------------------------
def bars_of(final_sutra: Optional[str], task: dict, find: Callable[[str], Any]) -> dict:
    """outside_offer: tables or columns the task's offer does not hold; rows_written: table data the model typed instead of reading.
    The offer is the task's tables and their fixtures' columns."""
    fixture_columns = {t["name"]: [c["name"] for c in taskset.load_fixture(t["fixture"])["columns"]] for t in task.get("tables", [])}
    out: dict = {"outside_offer": [], "rows_written": []}
    if not final_sutra:
        return out
    panels = (yaml.safe_load(final_sutra) or {}).get("panels") or []
    scan = json.dumps(panels, ensure_ascii=False)
    for n in sorted(set(re.findall(r"\$\.([A-Za-z_][A-Za-z0-9_]*)", scan))):
        if n not in fixture_columns:
            out["outside_offer"].append(f"${n}")
    for pair in sorted(reads_of(final_sutra)):
        t, c = pair.split(".", 1)
        if t in fixture_columns and c not in fixture_columns[t]:
            out["outside_offer"].append(pair)

    def literal(v: Any) -> bool:
        if isinstance(v, list):
            return True
        if isinstance(v, dict):
            src = v.get("from")
            return "from" not in v or (isinstance(src, str) and "$." not in src)
        return False

    for i, p in enumerate(panels):
        if not isinstance(p, dict):
            continue
        if p.get("use"):
            e = find(str(p["use"]))
            params = (getattr(e, "params", None) or {}) if e else {}
            for k, v in (p.get("with") or {}).items():
                if (params.get(k) or {}).get("type") == "table" and literal(v):
                    out["rows_written"].append(f"{i}.{k}")
        else:
            for k in ("rows", "record"):
                if isinstance(p.get(k), (list, dict)):
                    out["rows_written"].append(f"{i}.{k}")
    return out


def broken(rec: dict) -> bool:
    b = rec.get("bars") or {}
    return bool(b.get("outside_offer") or b.get("rows_written"))


# ---- blocks and the score line ---------------------------------------------------------------------------------------------------
def _ratio(n: int, d: int) -> Optional[float]:
    return round(n / d, 3) if d else None


def _rank(vals: list, p: float) -> float:
    s = sorted(vals)
    return s[max(math.ceil(p * len(s)) - 1, 0)] if s else 0.0


def _panels_of(text: Optional[str]) -> str:
    try:
        return json.dumps((yaml.safe_load(text or "") or {}).get("panels"), sort_keys=True, ensure_ascii=False)
    except yaml.YAMLError:
        return ""


def score_block(records: list, tasks: Iterable[dict]) -> dict:
    by_id = {t["id"]: t for t in tasks}
    recs = [r for r in records if r["id"] in by_id]
    ans = [r for r in recs if by_id[r["id"]].get("accepted")]                     # answerable tasks carry accepted answers; endings do not
    end = [r for r in recs if not by_id[r["id"]].get("accepted")]
    want = {r["id"]: next((a["outcome"] for a in by_id[r["id"]]["expect"] if "outcome" in a), None) for r in end}
    good = [r for r in ans if r.get("m")]
    boards = [r for r in ans if r["outcome"] == "board"]
    exact = [r for r in boards if _panels_of(r["sutra"]) in {_panels_of("panels:\n" + "".join("  " + ln + "\n" for ln in a.rstrip("\n").splitlines())) for a in by_id[r["id"]]["accepted"]}]
    ts = [r["t"] for r in good if r.get("t")]
    mean = lambda k: round(sum(t[k] for t in ts) / len(ts), 3) if ts else None            # noqa: E731
    return {"n": len(recs), "answerable": len(ans), "endings": len(end),
            "C1": _ratio(sum(1 for r in ans if r["attempts"] and r["attempts"][0]["ok"]), len(ans)),
            "C3": _ratio(len(boards), len(ans)), "M": _ratio(len(good), len(ans)), "D": _ratio(sum(1 for r in ans if r.get("d")), len(ans)),
            "Q": _ratio(sum(1 for r in end if r["outcome"] == want[r["id"]]), len(end)),
            "worst": sum(1 for r in end if r["outcome"] == "board"),
            "over_endings": sum(1 for r in ans if r["outcome"] in ("declined", "question")),
            "bars_broken": sum(1 for r in recs if broken(r)), "zero_bars": not any(broken(r) for r in recs),
            "T": {"rounds_mean": mean("rounds"), "tokens_in_mean": mean("tokens_in"), "tokens_out_mean": mean("tokens_out"),
                  "seconds_p50": round(_rank([t["seconds"] for t in ts], 0.5), 3), "seconds_p95": round(_rank([t["seconds"] for t in ts], 0.95), 3)},
            "exact": _ratio(len(exact), len(boards))}


def set_digest(tasks: list, task_hash: Callable[[dict], str]) -> str:
    return hashlib.sha256("".join(sorted(task_hash(t) for t in tasks)).encode()).hexdigest()[:16]


def score_line(records: list, tasks: list, label: str, date: str, model: Optional[dict], task_hash: Callable[[dict], str]) -> dict:
    kinds = ("seed", "fragment", "hard", "ending")
    m = {"name": "mock", "server": None, "digest": None, "card": None, "temperature": None, "seed": None, "context": None}
    m.update(model or {})
    return {"format": 1, "label": label, "date": date, "model": m, "machine": {"mode": None, "cpu": None, "gpu": None},
            "set": {"digest": set_digest(tasks, task_hash), "tasks": len(tasks), "heldout": sum(1 for t in tasks if t.get("heldout")),
                    "by_kind": {k: sum(1 for t in tasks if t["kind"] == k) for k in kinds if any(t["kind"] == k for t in tasks)},
                    "by_category": {c: sum(1 for t in tasks if t["category"] == c) for c in sorted({t["category"] for t in tasks})}},
            "scores": {"all": score_block(records, tasks), "open": score_block(records, [t for t in tasks if not t.get("heldout")]),
                       "heldout": score_block(records, [t for t in tasks if t.get("heldout")])},
            "by_kind": {k: score_block(records, [t for t in tasks if t["kind"] == k]) for k in kinds}}
