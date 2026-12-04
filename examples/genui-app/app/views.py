# Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
"""The mock backend's computed tables ("views") and its Data Protocol host.

A board never receives rows from the agent: its <rachana-view> reads each table from this host (Data Protocol, /rdp/data). A view is a
table whose rows are COMPUTED here for the filter the page sends: the Sutra's ``where`` on a data entry (read from the dropdowns and
clicks, the Sutra's controls) arrives as a filter tree; the view applies it to the fact rows and aggregates (diversified VaR, P&L, exposure,
shares) before answering. The browser draws what it is given; it computes no figure. Live tables (key, SSE) tick in the background."""
from __future__ import annotations

import math
import random
import threading
from dataclasses import dataclass, field
from datetime import date, timedelta
from typing import Any, Callable, Optional

from drishti_rachana.server import DataHost, _eval, _refs
from drishti_rachana.protocol import ProtocolError

from . import mockdata as md

RHO = 0.35        # diversification between books in the mock aggregation


def agg_var(vals: list[float]) -> float:
    s, q = sum(vals), sum(v * v for v in vals)
    return math.sqrt((1 - RHO) * q + RHO * s * s)


def status_of(util: float) -> str:
    return "Breach" if util >= 1 else "Warning" if util >= 0.85 else "OK"


def find_lit(node: Any, col: str) -> Any:
    """The literal a filter tree compares ``col`` with (==), or None."""
    if isinstance(node, dict):
        if node.get("op") == "==":
            a = node.get("args", [])
            if len(a) == 2 and a[0].get("col") == col and "lit" in a[1]:
                return a[1]["lit"]
        for n in node.get("args", []):
            r = find_lit(n, col)
            if r is not None:
                return r
    return None


def prune(node: Any, allowed: set) -> dict:
    """The filter without the conditions on columns this view has no dimension for."""
    if not isinstance(node, dict):
        return {"lit": True}
    if node.get("op") == "&&":
        return {"op": "&&", "args": [prune(n, allowed) for n in node.get("args", [])]}
    try:
        refs = set(_refs(node))
    except ProtocolError:
        raise
    return node if refs <= allowed else {"lit": True}


class Ctx:
    def __init__(self, flt: Optional[dict]):
        self.flt = flt

    def ok(self, row: dict) -> bool:
        """The dimension filter over a row, its date taken as the selected one (the date dropdown picks a day, not a row's day)."""
        if self.flt is None:
            return True
        return bool(_eval(self.flt, {**row, "date": self.date}))

    @property
    def date(self) -> str:
        d = find_lit(self.flt, "date") if self.flt else None
        return d if d in md.dates() else md.dates()[-1]

    @property
    def prev(self) -> str:
        ds = md.dates()
        return ds[max(0, ds.index(self.date) - 1)]

    def facts(self, on: Optional[str] = None) -> list[dict]:
        d = on or self.date
        return [r for r in md.var_facts() if r["date"] == d and self.ok(r)]

    def history(self) -> list[dict]:
        """Every date up to the selected one, same dimension filter."""
        sel = self.date
        return [r for r in md.var_facts() if r["date"] <= sel and self.ok(r)]

    def positions(self) -> list[dict]:
        return [r for r in md.positions() if self.ok(r)]

    def cpties(self) -> list[dict]:
        return [r for r in md.counterparties() if self.ok(r)]


@dataclass
class View:
    name: str
    title: str
    columns: list[tuple[str, str]]
    dims: set
    fn: Callable[[Ctx], list[dict]]
    doc: str = ""

    def all_columns(self) -> list[tuple[str, str]]:
        """The view's columns plus its filter dimensions: the page applies a data entry's ``where`` to the rows it gets back too, so a row
        carries the dimension values the answer was computed for (the selected one, or empty)."""
        have = {n for n, _ in self.columns}
        return self.columns + [(d, "date" if d == "date" else "string") for d in sorted(self.dims - have)]

    def schema(self) -> dict:
        return {"title": self.title, "columns": [{"name": n, "type": t} for n, t in self.all_columns()],
                "can": ["page", "sort", "filter", "offset", "count"]}


VIEWS: dict[str, View] = {}
FACT_DIMS = {"date", "entity", "region", "desk", "book", "asset_class"}
POS_DIMS = {"entity", "desk", "book", "asset_class", "counterparty", "product", "currency", "trader"}
CP_DIMS = {"counterparty", "rating", "rating_group", "country", "region", "sector"}


def view(name: str, title: str, columns: list[tuple[str, str]], dims: set, doc: str = ""):
    def deco(fn):
        VIEWS[name] = View(name, title, columns, dims, fn, doc)
        return fn
    return deco


def _group(rows: list[dict], key: str) -> dict[str, list[dict]]:
    out: dict[str, list[dict]] = {}
    for r in rows:
        out.setdefault(r[key], []).append(r)
    return out


S, N, I, D = "string", "number", "integer", "date"


@view("firm_kpi", "Headline risk figures", [("date", D), ("var99", N), ("es975", N), ("var_prev", N), ("var_change", N), ("var_limit", N),
      ("util", N), ("util_pct", N), ("status", S), ("pnl_day", N), ("pnl_mtd", N), ("pnl_ytd", N), ("positions", I)], FACT_DIMS,
      "One row: VaR 99% 1d (diversified over the selected books), ES 97.5%, the change on the previous day, the limit and P&L.")
def firm_kpi(c: Ctx) -> list[dict]:
    cur, prev = c.facts(), c.facts(c.prev)
    v = agg_var([r["var99"] for r in cur]) if cur else 0
    vp = agg_var([r["var99"] for r in prev]) if prev else 0
    lim = agg_var([r["limit"] for r in cur]) if cur else 0
    d = c.date
    hist = [r for r in md.var_facts() if c.ok(r)]
    mtd = sum(r["pnl"] for r in hist if r["date"][:7] == d[:7] and r["date"] <= d)
    ytd = sum(r["pnl"] for r in hist if r["date"][:4] == d[:4] and r["date"] <= d)
    return [{"date": d, "var99": round(v), "es975": round(sum(r["es975"] for r in cur) * v / max(1, sum(r["var99"] for r in cur))),
             "var_prev": round(vp), "var_change": round(v - vp), "var_limit": round(lim), "util": round(v / lim, 4) if lim else 0, "util_pct": round(v / lim * 100, 1) if lim else 0,
             "status": status_of(v / lim) if lim else "OK", "pnl_day": sum(r["pnl"] for r in cur), "pnl_mtd": mtd, "pnl_ytd": ytd,
             "positions": len([p for p in md.positions() if c.ok(p)])}]


@view("var_by_desk", "VaR and ES by desk", [("desk", S), ("asset_class", S), ("var99", N), ("es975", N), ("limit", N), ("util", N),
      ("status", S), ("pnl", N), ("var_prev", N), ("var_change", N), ("share", N)], FACT_DIMS)
def var_by_desk(c: Ctx) -> list[dict]:
    cur, prev = _group(c.facts(), "desk"), _group(c.facts(c.prev), "desk")
    rows = []
    for desk, rs in cur.items():
        v = agg_var([r["var99"] for r in rs])
        vp = agg_var([r["var99"] for r in prev.get(desk, [])]) if prev.get(desk) else v
        lim = agg_var([r["limit"] for r in rs])
        rows.append({"desk": desk, "asset_class": rs[0]["asset_class"], "var99": round(v), "es975": round(v * 1.26), "limit": round(lim),
                     "util": round(v / lim, 4), "status": status_of(v / lim), "pnl": sum(r["pnl"] for r in rs), "var_prev": round(vp),
                     "var_change": round(v - vp)})
    tot = sum(r["var99"] for r in rows) or 1
    for r in rows:
        r["share"] = round(r["var99"] / tot, 4)
    return sorted(rows, key=lambda r: -r["var99"])


@view("var_by_book", "VaR by book", [("desk", S), ("book", S), ("var99", N), ("limit", N), ("util", N), ("status", S), ("pnl", N)], FACT_DIMS)
def var_by_book(c: Ctx) -> list[dict]:
    rows = []
    for (desk, book), rs in sorted({(r["desk"], r["book"]): None for r in c.facts()}.items()):
        rr = [r for r in c.facts() if r["book"] == book]
        v, lim = agg_var([r["var99"] for r in rr]), agg_var([r["limit"] for r in rr])
        rows.append({"desk": desk, "book": book, "var99": round(v), "limit": round(lim), "util": round(v / lim, 4),
                     "status": status_of(v / lim), "pnl": sum(r["pnl"] for r in rr)})
    return sorted(rows, key=lambda r: -r["var99"])


@view("var_trend", "VaR history", [("date", D), ("var99", N), ("es975", N), ("limit", N), ("pnl", N)], FACT_DIMS)
def var_trend(c: Ctx) -> list[dict]:
    by = _group(c.history(), "date")
    out = []
    for d in sorted(by):
        rs = by[d]
        v = agg_var([r["var99"] for r in rs])
        out.append({"date": d, "var99": round(v), "es975": round(v * 1.26), "limit": round(agg_var([r["limit"] for r in rs])),
                    "pnl": sum(r["pnl"] for r in rs)})
    return out[-250:]


@view("limit_use", "Limit utilisation", [("name", S), ("desk", S), ("book", S), ("limit", N), ("used", N), ("util", N), ("status", S),
      ("owner", S)], FACT_DIMS)
def limit_use(c: Ctx) -> list[dict]:
    owners = {d: md.TRADERS[i % len(md.TRADERS)] + " (head of desk)" for i, d in enumerate(md.DESKS)}
    rows = []
    for r in var_by_book(c):
        rows.append({"name": f"{r['desk']} / {r['book']}", "desk": r["desk"], "book": r["book"], "limit": r["limit"], "used": r["var99"],
                     "util": r["util"], "status": r["status"], "owner": owners[r["desk"]]})
    return sorted(rows, key=lambda r: -r["util"])


@view("pnl_by_desk", "P&L by desk", [("desk", S), ("pnl", N), ("pnl_mtd", N)], FACT_DIMS)
def pnl_by_desk(c: Ctx) -> list[dict]:
    d = c.date
    hist = [r for r in md.var_facts() if r["date"] <= d and c.ok(r)]
    out = []
    for desk, rs in _group([r for r in hist if r["date"] == d], "desk").items():
        out.append({"desk": desk, "pnl": sum(r["pnl"] for r in rs),
                    "pnl_mtd": sum(r["pnl"] for r in hist if r["desk"] == desk and r["date"][:7] == d[:7])})
    return sorted(out, key=lambda r: r["pnl"])


POS_COLS = [("trade_id", S), ("entity", S), ("desk", S), ("book", S), ("asset_class", S), ("product", S), ("counterparty", S),
            ("currency", S), ("notional", N), ("mtm", N), ("pnl_day", N), ("sensitivity", N), ("component_var", N), ("standalone_var", N),
            ("trader", S), ("trade_date", D), ("maturity", D), ("new", "boolean")]


@view("positions", "Trades and positions", POS_COLS, POS_DIMS)
def positions(c: Ctx) -> list[dict]:
    return c.positions()


@view("top_movers", "Top P&L movers", POS_COLS, POS_DIMS)
def top_movers(c: Ctx) -> list[dict]:
    return sorted(c.positions(), key=lambda r: -abs(r["pnl_day"]))[:12]


@view("var_contributors", "What makes up VaR", [("name", S), ("component", N), ("standalone", N), ("incremental", N), ("desk", S),
      ("book", S), ("share", N)], POS_DIMS)
def var_contributors(c: Ctx) -> list[dict]:
    rs = sorted(c.positions(), key=lambda r: -r["component_var"])[:15]
    tot = sum(r["component_var"] for r in c.positions()) or 1
    return [{"name": f"{r['trade_id']} {r['product']}", "component": r["component_var"], "standalone": r["standalone_var"],
             "incremental": round(r["component_var"] * 0.93), "desk": r["desk"], "book": r["book"], "share": round(r["component_var"] / tot, 4)}
            for r in rs]


@view("var_bridge", "VaR change, yesterday to today", [("effect", S), ("amount", N), ("total", "boolean")], FACT_DIMS)
def var_bridge(c: Ctx) -> list[dict]:
    k = firm_kpi(c)[0]
    prev, cur = k["var_prev"], k["var99"]
    delta = cur - prev
    new_trades = sum(p["component_var"] for p in c.positions() if p["new"]) * 0.55
    if delta > 0:
        nt = min(delta * 0.62, new_trades) if new_trades else delta * 0.1
    else:
        nt = delta * 0.15
    vol = (delta - nt) * 0.6
    other = delta - nt - vol
    return [{"effect": "VaR previous day", "amount": prev, "total": True}, {"effect": "New trades", "amount": round(nt), "total": False},
            {"effect": "Market moves and volatility", "amount": round(vol), "total": False},
            {"effect": "Position changes and other", "amount": round(other), "total": False},
            {"effect": "VaR today", "amount": cur, "total": True}]


@view("scenario_pnl", "Scenario P&L", [("date", D), ("pnl", N), ("scenario", I)], FACT_DIMS)
def scenario_pnl(c: Ctx) -> list[dict]:
    """The 500-day scenario P&L vector of the selection: historical simulation over the book P&L history, scaled to today's VaR."""
    rng = random.Random(md.hash_text(str(sorted(set(r["desk"] for r in c.facts())))))
    v = firm_kpi(c)[0]["var99"]
    days = md.dates()[-250:]
    out = []
    for i, d in enumerate(days * 2):
        z = rng.gauss(0, 1) * (1.2 if rng.random() < 0.08 else 1)
        out.append({"date": d, "pnl": round(z * v / 2.33), "scenario": i})
    return out[:500]


@view("risk_factor_sens", "Risk-factor sensitivities", [("factor", S), ("bucket", S), ("value", N)], FACT_DIMS)
def risk_factor_sens(c: Ctx) -> list[dict]:
    rng = random.Random(md.hash_text("sens" + "".join(sorted(set(r["desk"] for r in c.facts())))))
    v = firm_kpi(c)[0]["var99"]
    out = []
    for f in ["USD curve", "EUR curve", "GBP curve", "JPY curve", "EURUSD", "GBPUSD", "Swaption vol", "IG spread"]:
        for b in ["3M", "1Y", "2Y", "5Y", "10Y", "30Y"]:
            out.append({"factor": f, "bucket": b, "value": round(rng.gauss(0, 1) * v * 0.012 * (1.8 if "curve" in f and b in ("5Y", "10Y") else 1))})
    return out


@view("trade_events", "Trades booked and changes", [("date", D), ("label", S), ("detail", S), ("status", S)], FACT_DIMS)
def trade_events(c: Ctx) -> list[dict]:
    ev = []
    for p in sorted(c.positions(), key=lambda r: (-int(r["new"]), -r["component_var"]))[:7]:
        ev.append({"date": p["trade_date"] if not p["new"] else c.prev, "label": f"{p['trade_id']} {p['product']} booked in {p['book']}",
                   "detail": f"{p['currency']} notional {p['notional']:,.0f}, VaR contribution {p['component_var']:,.0f}, trader {p['trader']}",
                   "status": "new" if p["new"] else "ok"})
    ev.append({"date": c.prev, "label": "Volatility regime update", "detail": "Swaption and rates vols repriced up, historical window rolled", "status": "warn"})
    ev.append({"date": c.date, "label": "Limit review requested", "detail": "Desk head asked to confirm the exposure to market risk", "status": "warn"})
    return sorted(ev, key=lambda e: e["date"])


@view("var_explain", "Explanation", [("headline", S), ("text", S)], FACT_DIMS)
def var_explain(c: Ctx) -> list[dict]:
    k = firm_kpi(c)[0]
    br = var_bridge(c)
    top = sorted(c.positions(), key=lambda r: -r["component_var"])[:3]
    desks = sorted({r["desk"] for r in c.facts()})
    chg = k["var_change"]
    up = "rose" if chg >= 0 else "fell"
    txt = (f"## Why VaR {up}\n\n"
           f"The 99% 1-day VaR of **{', '.join(desks) or 'the selection'}** {up} by **{abs(chg):,.0f}** ({abs(chg) / max(1, k['var_prev']) * 100:.1f}%) "
           f"to **{k['var99']:,.0f}** on {k['date']}, against a limit of {k['var_limit']:,.0f} ({k['util'] * 100:.0f}% used).\n\n"
           f"- **New trades** explain {br[1]['amount']:,.0f}: positions booked since the previous close.\n"
           f"- **Market moves and volatility** explain {br[2]['amount']:,.0f}.\n"
           f"- Position changes and other effects explain {br[3]['amount']:,.0f}.\n\n"
           f"The largest contributors are " + "; ".join(f"{p['trade_id']} ({p['product']}, {p['component_var']:,.0f})" for p in top) + ".\n\n"
           "> Figures are mock data computed by the backend for this demonstration; nothing here is a real position.")
    return [{"headline": f"VaR {up} {abs(chg):,.0f}", "text": txt}]


@view("desk_cards", "Desk summary", [("desk", S), ("var99", N), ("limit", N), ("util", N), ("status", S), ("pnl", N), ("change", N),
      ("commentary", S), ("alert_is", S), ("headroom", N)], FACT_DIMS)
def desk_cards(c: Ctx) -> list[dict]:
    out = []
    for r in var_by_desk(c):
        head = r["limit"] - r["var99"]
        word = {"Breach": "is over its limit", "Warning": "is close to its limit", "OK": "is within its limit"}[r["status"]]
        mv = "up" if r["var_change"] >= 0 else "down"
        out.append({"desk": r["desk"], "var99": r["var99"], "limit": r["limit"], "util": r["util"], "status": r["status"], "pnl": r["pnl"],
                    "change": r["var_change"], "headroom": head,
                    "alert_is": {"Breach": "error", "Warning": "unavailable", "OK": "info"}[r["status"]],
                    "commentary": (f"**{r['desk']}** {word}: VaR {r['var99']:,.0f} is {r['util'] * 100:.0f}% of {r['limit']:,.0f}, "
                                   f"{mv} {abs(r['var_change']):,.0f} on the day. P&L today {r['pnl']:,.0f}.")})
    return out


@view("limit_tree", "Limits: firm, desk, book", [("id", S), ("parent", S), ("name", S), ("level", S), ("var99", N), ("limit", N), ("util", N),
      ("status", S), ("owner", S), ("since", D)], FACT_DIMS)
def limit_tree(c: Ctx) -> list[dict]:
    desks, books = var_by_desk(c), var_by_book(c)
    k = firm_kpi(c)[0]
    out = [{"id": "firm", "parent": None, "name": "Firm", "level": "Firm", "var99": k["var99"], "limit": k["var_limit"], "util": k["util"],
            "status": k["status"], "owner": "Chief Risk Officer", "since": c.date}]
    for d in desks:
        out.append({"id": d["desk"], "parent": "firm", "name": d["desk"], "level": "Desk", "var99": d["var99"], "limit": d["limit"],
                    "util": d["util"], "status": d["status"], "owner": "Head of " + d["desk"], "since": c.date})
    for b in books:
        out.append({"id": f"{b['desk']}/{b['book']}", "parent": b["desk"], "name": b["book"], "level": "Book", "var99": b["var99"],
                    "limit": b["limit"], "util": b["util"], "status": b["status"], "owner": md.TRADERS[len(b["book"]) % 8],
                    "since": c.date})
    return out


@view("breaches", "Limit breaches and warnings", [("name", S), ("level", S), ("var99", N), ("limit", N), ("util", N), ("status", S), ("owner", S),
      ("since", D), ("excess", N)], FACT_DIMS)
def breaches(c: Ctx) -> list[dict]:
    return [{**{k: r[k] for k in ("name", "level", "var99", "limit", "util", "status", "owner", "since")}, "excess": max(0, r["var99"] - r["limit"])}
            for r in limit_tree(c) if r["status"] != "OK" and r["level"] != "Firm"]


@view("breach_note", "Limit status in words", [("status", S), ("heading", S), ("text", S), ("breaches", I), ("warnings", I)], FACT_DIMS)
def breach_note(c: Ctx) -> list[dict]:
    rs = [r for r in limit_tree(c) if r["level"] != "Firm" and r["status"] != "OK"]
    br = [r for r in rs if r["status"] == "Breach"]
    wa = [r for r in rs if r["status"] == "Warning"]
    if br:
        worst = max(br, key=lambda r: r["util"])
        text = (f"**{worst['name']}** ({worst['level'].lower()}) is over its limit at {worst['util'] * 100:.0f}% of {worst['limit']:,.0f}: "
                f"owner {worst['owner']}. {len(wa)} more limits are in the warning band.")
        st = "Breach"
    elif wa:
        text, st = f"No limit is breached. {len(wa)} limits are in the warning band (85% or more used).", "Warning"
    else:
        text, st = "Every limit is inside its warning band.", "OK"
    return [{"status": st, "heading": {"Breach": "Limit breach", "Warning": "Limits close to breach", "OK": "Limits are healthy"}[st],
             "text": text, "breaches": len(br), "warnings": len(wa)}]


# ---- credit and counterparty views -------------------------------------------------------------------------------
@view("cpty_kpi", "Counterparty exposure headline", [("exposure", N), ("pfe", N), ("collateral", N), ("net_exposure", N), ("counterparties", I),
      ("top5_share", N), ("limit_util", N)], CP_DIMS)
def cpty_kpi(c: Ctx) -> list[dict]:
    rs = c.cpties()
    tot = sum(r["exposure"] for r in rs) or 1
    top5 = sum(sorted((r["exposure"] for r in rs), reverse=True)[:5])
    return [{"exposure": sum(r["exposure"] for r in rs), "pfe": sum(r["pfe"] for r in rs), "collateral": sum(r["collateral"] for r in rs),
             "net_exposure": sum(r["net_exposure"] for r in rs), "counterparties": len(rs), "top5_share": round(top5 / tot, 4),
             "limit_util": round(sum(r["pfe"] for r in rs) / max(1, sum(r["limit"] for r in rs)), 4)}]


def _cp_group(c: Ctx, key: str, order: Optional[list] = None) -> list[dict]:
    out = []
    for k, rs in _group(c.cpties(), key).items():
        out.append({"label": k, "exposure": sum(r["exposure"] for r in rs), "pfe": sum(r["pfe"] for r in rs), "count": len(rs)})
    if order:
        return sorted(out, key=lambda r: order.index(r["label"]) if r["label"] in order else 99)
    return sorted(out, key=lambda r: -r["exposure"])


CPG = [("label", S), ("exposure", N), ("pfe", N), ("count", I)]


@view("cpty_by_rating", "Exposure by rating", CPG, CP_DIMS)
def cpty_by_rating(c: Ctx) -> list[dict]:
    return _cp_group(c, "rating_group", ["AAA", "AA", "A", "BBB", "BB", "B"])


@view("cpty_by_country", "Exposure by country", CPG, CP_DIMS)
def cpty_by_country(c: Ctx) -> list[dict]:
    return _cp_group(c, "country")


@view("cpty_by_sector", "Exposure by sector", CPG, CP_DIMS)
def cpty_by_sector(c: Ctx) -> list[dict]:
    return _cp_group(c, "sector")


@view("cpty_by_region", "Exposure by region", CPG, CP_DIMS)
def cpty_by_region(c: Ctx) -> list[dict]:
    return _cp_group(c, "region")


@view("cpty_heat", "Exposure by rating and sector", [("rating_group", S), ("sector", S), ("exposure", N)], CP_DIMS)
def cpty_heat(c: Ctx) -> list[dict]:
    out: dict = {}
    for r in c.cpties():
        k = (r["rating_group"], r["sector"])
        out[k] = out.get(k, 0) + r["exposure"]
    return [{"rating_group": a, "sector": b, "exposure": v} for (a, b), v in sorted(out.items())]


@view("cpty_top", "Counterparties", [("counterparty", S), ("rating", S), ("country", S), ("sector", S), ("exposure", N), ("pfe", N),
      ("collateral", N), ("net_exposure", N), ("limit", N), ("util", N), ("status", S), ("trades", I)], CP_DIMS)
def cpty_top(c: Ctx) -> list[dict]:
    out = []
    for r in sorted(c.cpties(), key=lambda r: -r["exposure"]):
        u = r["pfe"] / r["limit"]
        out.append({**{k: r[k] for k in ("counterparty", "rating", "country", "sector", "exposure", "pfe", "collateral", "net_exposure", "limit", "trades")},
                    "util": round(u, 4), "status": status_of(u)})
    return out


def _cp_name(c: Ctx) -> str:
    n = find_lit(c.flt, "counterparty") if c.flt else None
    return n if any(x["counterparty"] == n for x in md.counterparties()) else "ACME Bank"


@view("cpty_card", "Counterparty card", [("name", S), ("counterparty", S), ("rating", S), ("country", S), ("sector", S), ("exposure", N), ("pfe", N),
      ("collateral", N), ("net_exposure", N), ("limit", N), ("util", N), ("status", S), ("netting_sets", I), ("trades", I), ("outlook", S)], CP_DIMS)
def cpty_card(c: Ctx) -> list[dict]:
    n = _cp_name(c)
    r = next(x for x in md.counterparties() if x["counterparty"] == n)
    u = r["pfe"] / r["limit"]
    return [{**{k: r[k] for k in ("counterparty", "rating", "country", "sector", "exposure", "pfe", "collateral", "net_exposure", "limit",
                                   "netting_sets", "trades")}, "name": r["counterparty"], "util": round(u, 4), "status": status_of(u), "outlook": "Stable"}]


@view("pfe_profile", "Potential future exposure", [("date", D), ("expected", N), ("potential", N), ("limit", N)], CP_DIMS)
def pfe_profile(c: Ctx) -> list[dict]:
    n = _cp_name(c)
    lim = next(x["limit"] for x in md.counterparties() if x["counterparty"] == n)
    return [{**p, "limit": lim} for p in md.pfe_profile(n)]


@view("collateral_ledger", "Collateral", [("asset", S), ("direction", S), ("nominal", N), ("currency", S), ("haircut", N), ("value", N)], CP_DIMS)
def collateral_ledger(c: Ctx) -> list[dict]:
    n = _cp_name(c)
    cp = next(x for x in md.counterparties() if x["counterparty"] == n)
    rng = random.Random(md.hash_text(n))
    out = []
    parts = [("US Treasury 2Y", "Received", "USD", 0.02), ("Bund 10Y", "Received", "EUR", 0.04), ("Cash", "Received", "USD", 0.0),
             ("Gilt 5Y", "Posted", "GBP", 0.03)]
    for a, d, ccy, h in parts:
        nom = cp["collateral"] * rng.uniform(0.15, 0.45) * (0.5 if d == "Posted" else 1)
        out.append({"asset": a, "direction": d, "nominal": round(nom, -3), "currency": ccy, "haircut": h, "value": round(nom * (1 - h), -3)})
    return out


@view("rating_history", "Rating history", [("date", D), ("label", S), ("detail", S), ("status", S)], CP_DIMS)
def rating_history(c: Ctx) -> list[dict]:
    n = _cp_name(c)
    cp = next(x for x in md.counterparties() if x["counterparty"] == n)
    i = md.RATING_ORDER.index(cp["rating"])
    prev = md.RATING_ORDER[min(len(md.RATING_ORDER) - 1, i + 1)]
    nxt = md.RATING_ORDER[min(len(md.RATING_ORDER) - 1, i + 2)]
    d = md.as_of()
    return [{"date": (d - timedelta(days=900)).isoformat(), "label": f"Rated {nxt}", "detail": "Initial internal rating at onboarding", "status": "ok"},
            {"date": (d - timedelta(days=520)).isoformat(), "label": f"Upgraded to {prev}", "detail": "Improved capital ratios", "status": "ok"},
            {"date": (d - timedelta(days=210)).isoformat(), "label": f"Upgraded to {cp['rating']}", "detail": "Outlook stable", "status": "ok"},
            {"date": (d - timedelta(days=34)).isoformat(), "label": "Placed on watch for review", "detail": "Sector review: result expected next quarter", "status": "warn"}]


@view("cpty_news", "News", [("date", D), ("headline", S), ("source", S), ("link", S)], CP_DIMS)
def cpty_news(c: Ctx) -> list[dict]:
    n = _cp_name(c)
    d = md.as_of()
    return [{"date": (d - timedelta(days=1)).isoformat(), "headline": f"{n} reports quarterly results ahead of expectations", "source": "Mock Wire", "link": ""},
            {"date": (d - timedelta(days=6)).isoformat(), "headline": f"{n} announces new funding programme", "source": "Mock Wire", "link": ""},
            {"date": (d - timedelta(days=15)).isoformat(), "headline": f"Regulator comments on sector capital rules affecting {n}", "source": "Mock Daily", "link": ""}]


@view("cpty_limits", "Counterparty limits", [("name", S), ("limit", N), ("used", N), ("owner", S)], CP_DIMS)
def cpty_limits(c: Ctx) -> list[dict]:
    cp = cpty_card(c)[0]
    return [{"name": "Potential future exposure", "limit": cp["limit"], "used": cp["pfe"], "owner": "Credit Risk"},
            {"name": "Current exposure", "limit": round(cp["limit"] * 0.6), "used": cp["exposure"], "owner": "Credit Risk"},
            {"name": "Settlement (daily)", "limit": round(cp["limit"] * 0.12), "used": round(cp["limit"] * 0.05), "owner": "Operations"},
            {"name": "Tenor above 5Y", "limit": round(cp["limit"] * 0.3), "used": round(cp["limit"] * 0.21), "owner": "Credit Risk"}]


# ---- backtesting and stress --------------------------------------------------------------------------------------
@view("backtest", "Backtest: P&L against VaR", [("date", D), ("pnl", N), ("var", N)], FACT_DIMS)
def backtest(c: Ctx) -> list[dict]:
    return [{"date": r["date"], "pnl": r["pnl"], "var": r["var99"]} for r in var_trend(c)[-250:]]


@view("stress_results", "Stress scenarios", [("scenario", S), ("pnl", N), ("description", S)], FACT_DIMS)
def stress_results(c: Ctx) -> list[dict]:
    v = firm_kpi(c)[0]["var99"]
    sc = [("Rates +200bp parallel", -3.1, "All curves up 200bp"), ("Equity -25%", -2.4, "Global equity crash, vol doubles"),
          ("Credit spreads +150bp", -2.0, "IG and HY widen"), ("USD +15% against G10", -1.2, "Broad dollar rally"),
          ("2008 replay", -4.6, "Historical replay of the autumn of 2008"), ("Risk-on rally", 1.1, "Equities up, spreads tighter")]
    return [{"scenario": n, "pnl": round(v * m), "description": d} for n, m, d in sc]


# ---- live ----------------------------------------------------------------------------------------------------------
LIVE_COLUMNS = [("desk", S), ("asset_class", S), ("pnl", N), ("var_used", N), ("limit", N), ("util", N), ("status", S), ("updated", S)]
CURVE_COLUMNS = [("t", S), ("minute", I), ("pnl", N), ("var_used", N)]
FIRM_COLUMNS = [("id", S), ("pnl", N), ("var_used", N), ("limit", N), ("util", N), ("util_pct", N), ("status", S), ("breaches", I), ("warnings", I),
                ("desks", I), ("updated", S)]


class Live:
    """Intraday desk monitor: P&L and VaR use move every second or so; the status chip follows utilisation."""

    def __init__(self) -> None:
        self.rng = random.Random(md.CONFIG["seed"] + 9)
        self.lock = threading.Lock()
        latest = {r["desk"]: r for r in VIEWS["var_by_desk"].fn(Ctx(None))}
        self.rows = {}
        for desk, (ac, _, _) in md.DESKS.items():
            r = latest[desk]
            self.rows[desk] = {"desk": desk, "asset_class": ac, "pnl": round(r["pnl"] * 0.4), "var_used": r["var99"], "limit": r["limit"],
                               "util": 0.0, "status": "OK", "updated": "09:00:00"}
            self._status(self.rows[desk])
        self.minute = 0
        self.curve: list[dict] = []
        self.clock = 9 * 3600
        for _ in range(30):
            self.advance()

    @staticmethod
    def _status(r: dict) -> None:
        r["util"] = round(r["var_used"] / r["limit"], 4)
        r["status"] = status_of(r["util"])

    def stamp(self) -> str:
        return f"{self.clock // 3600:02d}:{self.clock % 3600 // 60:02d}:{self.clock % 60:02d}"

    def firm(self) -> dict:
        rs = list(self.rows.values())
        v, lim = agg_var([r["var_used"] for r in rs]), agg_var([r["limit"] for r in rs])
        return {"id": "firm", "pnl": sum(r["pnl"] for r in rs), "var_used": round(v), "limit": round(lim), "util": round(v / lim, 4),
                "util_pct": round(v / lim * 100, 1), "status": status_of(v / lim), "breaches": sum(1 for r in rs if r["status"] == "Breach"),
                "warnings": sum(1 for r in rs if r["status"] == "Warning"), "desks": len(rs), "updated": self.stamp()}

    def advance(self) -> list[dict]:
        with self.lock:
            self.clock += 60
            changed = []
            for r in self.rows.values():
                r["pnl"] = round(r["pnl"] + self.rng.gauss(0, r["limit"] * 0.012))
                r["var_used"] = max(round(r["limit"] * 0.4), round(r["var_used"] * (1 + self.rng.gauss(0.002, 0.018))))
                r["updated"] = self.stamp()
                self._status(r)
                changed.append(dict(r))
            self.minute += 1
            row = {"t": self.stamp()[:5], "minute": self.minute, "pnl": sum(r["pnl"] for r in self.rows.values()),
                   "var_used": round(agg_var([r["var_used"] for r in self.rows.values()]))}
            self.curve.append(row)
            return changed + [dict(row)]


LIVE = Live()


class BankHost(DataHost):
    """The Data Protocol host: views are computed per filter; live tables are keyed and patched."""

    def __init__(self) -> None:
        super().__init__("")
        self._lock = threading.Lock()
        for v in VIEWS.values():
            t = self.add_table(v.name, [], None, v.title, v.schema())
            t.view = v      # type: ignore[attr-defined]
        self.add_table("intraday_desks", lambda: [dict(r) for r in LIVE.rows.values()], ["desk"], "Intraday desk monitor",
                       {"columns": [{"name": n, "type": t} for n, t in LIVE_COLUMNS], "key": ["desk"],
                        "can": ["page", "sort", "filter", "offset", "count", "changes", "replay", "changes.filter"]})
        self.add_table("intraday_firm", lambda: [LIVE.firm()], ["id"], "Intraday firm figures",
                       {"columns": [{"name": n, "type": t} for n, t in FIRM_COLUMNS], "key": ["id"],
                        "can": ["page", "sort", "filter", "offset", "count", "changes", "replay"]})
        self.add_table("intraday_curve", lambda: [dict(r) for r in LIVE.curve], ["t"], "Intraday P&L curve",
                       {"columns": [{"name": n, "type": t} for n, t in CURVE_COLUMNS], "key": ["t"],
                        "can": ["page", "sort", "filter", "offset", "count", "changes", "replay"]})

    def tick(self) -> None:
        out = LIVE.advance()
        desks = [r for r in out if "desk" in r]
        self.publish("intraday_desks", {"update": desks})
        self.publish("intraday_firm", {"update": [LIVE.firm()]})
        self.publish("intraday_curve", {"add": [r for r in out if "minute" in r]})

    def _page(self, t, q: dict) -> dict:      # noqa: ANN001
        v = getattr(t, "view", None)
        if v is None:
            return super()._page(t, q)
        flt = prune(q["filter"], v.dims) if q.get("filter") else None
        rows = v.fn(Ctx(flt))
        extra = [d for d, _ in v.all_columns() if d not in {n for n, _ in v.columns}]
        picked = {d: find_lit(flt, d) for d in extra} if flt else {d: None for d in extra}
        rows = [{**{d: picked.get(d) for d in extra}, **r} for r in rows]
        q = {k: x for k, x in q.items() if k != "filter"}
        with self._lock:                               # the table's rows are this request's rows
            t.source = lambda rows=rows: rows
            return super()._page(t, q)
