# Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
"""The examples: each is a recipe the mock agent follows to turn a question into a Sutra. A recipe says what it needs (a fragment per need,
found by search_fragments over the tables' shapes) and how the parts are assembled; the agent runs the tool calls (so every one is in the
trace), assembles the Sutra and checks it. The ladder runs from one number to a full page; levels 1 to 6 are written at Rachana 1.3 and use
the libraries' fragments; levels 7 to 10 are written at 1.4 (tabs, drill, bulk and row actions, group with each, prose, alerts)."""
from __future__ import annotations

from dataclasses import dataclass, field
from typing import Any, Callable, Optional

from . import mockdata as md
from .sutra import ALL, Draft

DATES = md.dates()
LATEST = DATES[-1]
DESK_NAMES = list(md.DESKS)
ENTITY_NAMES = [e for e, _ in md.ENTITIES]
BOOK_NAMES = [b for _, (_, bs, _) in md.DESKS.items() for b in bs]
RATINGS = ["AAA", "AA", "A", "BBB", "BB", "B"]
SECTORS = sorted({c[4] for c in md.COUNTERPARTIES})
COUNTRIES = sorted({c[2] for c in md.COUNTERPARTIES})
REGIONS = ["EMEA", "AMER", "APAC"]
CPTY_NAMES = [c[0] for c in md.COUNTERPARTIES]


@dataclass
class Params:
    entity: Optional[str] = None
    desk: Optional[str] = None
    book: Optional[str] = None
    asset_class: Optional[str] = None
    date: Optional[str] = None
    counterparty: Optional[str] = None
    rating: Optional[str] = None
    sector: Optional[str] = None
    country: Optional[str] = None
    region: Optional[str] = None
    status: Optional[str] = None
    top: Optional[int] = None

    def given(self) -> dict:
        return {k: v for k, v in self.__dict__.items() if v is not None}

    def label(self) -> str:
        bits = [self.desk and f"{self.desk} desk", self.entity, self.book, self.asset_class, self.date and f"on {self.date}",
                self.counterparty, self.rating and f"rated {self.rating}", self.sector, self.country, self.region]
        return ", ".join(str(b) for b in bits if b)


# ---- helpers every recipe uses -------------------------------------------------------------------------------------
def var_controls(d: Draft, p: Params, which: tuple = ("entity", "desk", "book", "asset_class", "date")) -> None:
    spec = {"entity": ("Legal entity", ENTITY_NAMES, "entity"), "desk": ("Desk", DESK_NAMES, "desk"), "book": ("Book", BOOK_NAMES, "book"),
            "asset_class": ("Asset class", md.ASSET_CLASSES, "asset_class")}
    for cid in which:
        if cid == "date":
            d.control("date", "Business date", DATES[-5:][::-1], p.date or LATEST, "date", with_all=False)
        else:
            label, opts, col = spec[cid]
            d.control(cid, label, opts, getattr(p, cid) or ALL, col)


def fixed(p: Params, *cols: str) -> dict:
    """Dimensions the question named, for a screen that has no dropdown for them: a literal condition on the data entry."""
    return {c: getattr(p, c) for c in cols if getattr(p, c)}


def kpi_where(d: Draft, p: Params, skip: tuple = (), cols: tuple = ("entity", "desk", "book", "asset_class")) -> Optional[str]:
    return d.where(skip=skip, fixed=None if d.controls else fixed(p, *cols))


def scope_text(p: Params) -> str:
    s = p.label()
    return f" ({s})" if s else ""


def cap(d: Draft, spans: dict) -> None:
    for panel in d.panels:
        pid = panel.get("id") or (panel.get("with") or {}).get("id")
        if pid in spans:
            (panel["with"] if "use" in panel else panel)["span"] = spans[pid]


# ---- 1. one number -----------------------------------------------------------------------------------------------------
def r_one_kpi(b) -> Draft:
    p = b.p
    d = Draft("firm-var-today", "Firm VaR today", "The firm's 99% one-day value at risk today, with its change on the day.",
              "One headline number from the market-risk system: VaR at 99% over one day, diversified across desks, "
              "against the previous business day.", libraries=("core",))
    d.entry("kpi", "firm_kpi", kpi_where(d, p), record=True)
    use = b.frag("one headline number with its change", "core/key-figure@1", "firm_kpi", entry="kpi")
    b.get("core/key-figure@1")
    d.use(use, value="$.kpi.var99", delta="$.kpi.var_change", fmt="amount0", **{"delta-fmt": "signed0"},
          label=f"VaR 99%, 1 day{scope_text(p) or ', firm'}", caption=f"Diversified across books, close of {p.date or LATEST}; the change is on the previous day")
    return d


# ---- 2. a table ----------------------------------------------------------------------------------------------------------
def r_trades(b) -> Draft:
    p = b.p
    d = Draft("trades-and-positions", "Trades and positions", "Trades of the day with search and sort over every column.",
              "A searchable, sortable table of the trades behind the risk figures: product, counterparty, notional, market value, "
              "day P&L and each trade's contribution to VaR.", libraries=("core",))
    d.entry("trades", "positions", d.where(fixed=fixed(p, "entity", "desk", "book", "asset_class")))
    use = b.frag("table of trades with search and sort", "core/data-table@1", "positions", entry="trades")
    cols = [{"label": "Trade", "bind": "@.trade_id"}, {"label": "Desk", "bind": "@.desk"}, {"label": "Book", "bind": "@.book"},
            {"label": "Product", "bind": "@.product"}, {"label": "Counterparty", "bind": "@.counterparty"}, {"label": "Ccy", "bind": "@.currency"},
            {"label": "Notional", "bind": "@.notional", "fmt": "amount0"}, {"label": "Market value", "bind": "@.mtm", "fmt": "amount0"},
            {"label": "P&L day", "bind": "@.pnl_day", "fmt": "signed0", "tone": "sign"},
            {"label": "VaR contribution", "bind": "@.component_var", "fmt": "amount0"}, {"label": "Trader", "bind": "@.trader"}]
    d.use(use, rows="$.trades", columns=cols, title=f"Trades{scope_text(p)}", search=True, limit=400)
    return d


# ---- 3. a chart --------------------------------------------------------------------------------------------------------------
def r_history(b) -> Draft:
    p = b.p
    d = Draft("var-history", "VaR history", "VaR 99% one-day over the last 250 business days.",
              "One chart: the diversified 99% one-day VaR for each of the last 250 business days.", libraries=("core",))
    d.entry("trend", "var_trend", d.where(fixed=fixed(p, "entity", "desk", "book", "asset_class")))
    use = b.frag("line of a measure over time", "core/series-line@1", "var_trend", entry="trend")
    d.use(use, rows={"from": "$.trend", "columns": {"x": "date", "y": "var99"}}, title=f"VaR 99% 1d, last 250 days{scope_text(p)}", unit="USD")
    return d


# ---- 4. KPIs, a chart and a table --------------------------------------------------------------------------------------------
def r_desk_pnl(b) -> Draft:
    p = b.p
    d = Draft("desk-pnl-today", "Desk P&L today", "Today's P&L by desk: the headline figures, the desks ranked and the biggest movers.",
              "Day, month and year to date P&L for the selection, the P&L of each desk as ranked bars and the trades that moved most today.",
              libraries=("core", "finance"))
    w = d.where(fixed=fixed(p, "entity", "desk", "book", "asset_class"))
    d.entry("kpi", "firm_kpi", w, record=True)
    d.entry("pnl", "pnl_by_desk", w)
    d.entry("movers", "top_movers", w)
    bars = b.frag("P&L by desk as bars", "finance/pnl-attribution-bars@1", "pnl_by_desk", entry="pnl")
    tbl = b.frag("table of trades with search and sort", "core/data-table@1", "top_movers", entry="movers")
    b.say("finance/pnl-tiles draws the three figures but stacks them full width; I write three metric panels to keep them in one row.")
    for pid, label, col in (("m-day", "P&L today", "pnl_day"), ("m-mtd", "P&L month to date", "pnl_mtd"), ("m-ytd", "P&L year to date", "pnl_ytd")):
        d.panel(id=pid, kind="metric", label=label, value=f"$.kpi.{col}", fmt="signed0", tone="sign", unit="USD", span=4)
    d.use(bars, rows={"from": "$.pnl", "columns": {"label": "desk", "pnl": "pnl"}}, title="P&L by desk today", span=5)
    cols = [{"label": "Trade", "bind": "@.trade_id", }, {"label": "Desk", "bind": "@.desk"}, {"label": "Product", "bind": "@.product"},
            {"label": "Counterparty", "bind": "@.counterparty"}, {"label": "P&L day", "bind": "@.pnl_day", "fmt": "signed0", "tone": "sign"}]
    d.use(tbl, rows="$.movers", columns=cols, title="Top movers", search=True, limit=12, span=7)
    return d


# ---- 5. dashboard with drop-down filters -------------------------------------------------------------------------------------
def r_var_dashboard(b) -> Draft:
    p = b.p
    d = Draft("var-dashboard", "VaR dashboard", "VaR and ES by desk, the VaR trend and limit use, filtered by entity, desk, book, asset class and date.",
              "A market-risk dashboard. The dropdowns are Sutra controls: each change is sent to the backend as a filter and every panel is "
              "answered again; the page computes no figure.", libraries=("core", "finance"))
    var_controls(d, p)
    w = d.where()
    d.entry("kpi", "firm_kpi", w, record=True)
    d.entry("desks", "var_by_desk", w)
    d.entry("trend", "var_trend", d.where(skip=("date",)))
    d.entry("limits", "limit_use", w)
    ubt = b.frag("rows with a measure against its limit and the share used", "core/use-bar-table@1", "var_by_desk", entry="desks")
    lim = b.frag("many limits utilisation breaches first", "finance/limit-table@1", "limit_use", entry="limits")
    b.frag("value at risk and expected shortfall tiles", "finance/var-tiles@1", "firm_kpi", entry="kpi")
    b.say("finance/var-tiles stacks its tiles full width; I write the same figures as metric panels so they sit in one row.")
    d.panel(id="m-var", kind="metric", label="VaR 99% 1d", value="$.kpi.var99", fmt="compact", delta="$.kpi.var_change", deltaFmt="signed0", span=3)
    d.panel(id="m-es", kind="metric", label="ES 97.5% 1d", value="$.kpi.es975", fmt="compact", span=3)
    d.panel(id="m-pnl", kind="metric", label="P&L today", value="$.kpi.pnl_day", fmt="signed0", tone="sign", span=3)
    d.panel(id="m-util", kind="gauge", label="Limit used", value="$.kpi.util_pct", max=100, span=3)
    d.panel(id="trend-chart", kind="chart", type="line", title="VaR, ES and limit over time", rows="$.trend", x="date",
            y=["var99", "es975", "limit"], span=7)
    d.use(ubt, rows={"from": "$.desks", "columns": {"name": "desk", "value": "var99", "limit": "limit", "change": "var_change"}},
          title="VaR against limit by desk", **{"name-label": "Desk", "warn-at": 0.85}, span=5)
    d.panel(id="es-chart", kind="chart", type="bar", title="VaR and ES by desk", rows="$.desks", x="desk", y=["var99", "es975"], span=6)
    d.use(lim, rows={"from": "$.limits", "columns": {"name": "name", "limit": "limit", "used": "used", "owner": "owner"}},
          title="Limit utilisation by book", **{"warn-at": 0.85}, span=6)
    return d


# ---- 6. cross-filtering ------------------------------------------------------------------------------------------------------------
def r_exposure(b) -> Draft:
    p = b.p
    d = Draft("exposure-explorer", "Counterparty exposure explorer", "Exposure by rating, sector, country and region; a click on a bar filters the rest.",
              "Cross-filtering dashboard over counterparty credit exposure. A click on a bar sets the matching dropdown; every other panel "
              "is answered again for the selection. A panel never filters itself.", libraries=("core",))
    d.control("rating", "Rating", RATINGS, p.rating or ALL, "rating_group")
    d.control("sector", "Sector", SECTORS, p.sector or ALL, "sector")
    d.control("country", "Country", COUNTRIES, p.country or ALL, "country")
    d.control("region", "Region", REGIONS, p.region or ALL, "region")
    d.entry("kpi", "cpty_kpi", d.where(), record=True)
    d.entry("byrating", "cpty_by_rating", d.where(skip=("rating",)))
    d.entry("bysector", "cpty_by_sector", d.where(skip=("sector",)))
    d.entry("bycountry", "cpty_by_country", d.where(skip=("country",)))
    d.entry("byregion", "cpty_by_region", d.where(skip=("region",)))
    d.entry("heat", "cpty_heat", d.where())
    d.entry("top", "cpty_top", d.where())
    b.frag("ranked bars of a measure by group", "core/ranked-bars@1", "cpty_by_rating", entry="byrating")
    b.say("core/ranked-bars would draw these bars, but a click on a bar must set a dropdown, which needs the hbar panel's on: bar-click; I write hbar panels.")
    for pid, label, val, fmt, span in (("m-exp", "Current exposure", "exposure", "compact", 3), ("m-pfe", "Potential future exposure", "pfe", "compact", 3),
                                       ("m-coll", "Collateral held", "collateral", "compact", 3), ("m-top5", "Top 5 share", "top5_share", "pct0", 3)):
        d.panel(id=pid, kind="metric", label=label, value=f"$.kpi.{val}", fmt=fmt, span=span)
    d.panel(id="by-rating", kind="hbar", title="Exposure by rating (click to filter)", rows="$.byrating", label="label", value="exposure", fmt="compact",
            span=4, on={"bar-click": [{"set": "rating", "field": "label"}]})
    d.panel(id="by-sector", kind="hbar", title="Exposure by sector (click to filter)", rows="take($.bysector, 8)", label="label", value="exposure",
            fmt="compact", span=4, on={"bar-click": [{"set": "sector", "field": "label"}]})
    d.panel(id="by-country", kind="hbar", title="Exposure by country (click to filter)", rows="take($.bycountry, 8)", label="label", value="exposure",
            fmt="compact", span=4, on={"bar-click": [{"set": "country", "field": "label"}]})
    d.panel(id="by-region", kind="hbar", title="Exposure by region (click to filter)", rows="$.byregion", label="label", value="exposure",
            fmt="compact", span=4, on={"bar-click": [{"set": "region", "field": "label"}]})
    d.panel(id="heat-chart", kind="chart", type="heatmap", title="Exposure: rating by sector", rows="$.heat", x="sector", by="rating_group",
            y="exposure", span=8)
    cols = [{"label": "Counterparty", "bind": "@.counterparty"}, {"label": "Rating", "bind": "@.rating"}, {"label": "Country", "bind": "@.country"},
            {"label": "Sector", "bind": "@.sector"}, {"label": "Exposure", "bind": "@.exposure", "fmt": "amount0"},
            {"label": "PFE", "bind": "@.pfe", "fmt": "amount0"}, {"label": "Limit used", "bind": "@.util", "fmt": "pct0"},
            {"label": "Status", "bind": "@.status", "tone": "status"}]
    d.panel(id="cpty-table", kind="table", title="Counterparties", rows="$.top", columns=cols, search=True, limit=30, span=12)
    return d


# ---- 7. tabs, drill, bulk and row actions (1.4) -------------------------------------------------------------------------------------
def r_breaches(b) -> Draft:
    p = b.p
    d = Draft("limit-breaches", "Limit breaches", "Limit breaches and warnings: a tab per desk, a drill from firm to desk to book and actions on the limits.",
              "Where the firm is against its VaR limits: a note on the worst limit, one tab per desk, the hierarchy to drill, and a table of "
              "limits over their warning level with actions to acknowledge or raise them to the risk manager.", level="1.4", libraries=())
    var_controls(d, p, ("entity", "date"))
    w = d.where()
    d.entry("note", "breach_note", w, record=True)
    d.entry("desks", "var_by_desk", w)
    d.entry("tree", "limit_tree", w, key=["id"])
    d.entry("brk", "breaches", w, key=["name"])
    b.frag("limit breaches hierarchy firm desk book", "finance/risk-hierarchy-tree@1", "limit_tree", entry="tree")
    d.panel(id="note-tone-breach", kind="alert", is_="error", when="$.note.status == 'Breach'", heading="${$.note.heading}", text="${$.note.text}", icon="shield")
    d.panel(id="note-tone-warn", kind="alert", is_="unavailable", when="$.note.status == 'Warning'", heading="${$.note.heading}", text="${$.note.text}", icon="bell")
    d.panel(id="note-tone-ok", kind="alert", is_="info", when="$.note.status == 'OK'", heading="${$.note.heading}", text="${$.note.text}", icon="check")
    d.panel(id="desk-tabs", kind="tabs", title="Desks", each="$.desks", tabTitle="@.desk", layout="tabs", span=12,
            panels=[{"id": "tab-kv", "kind": "kv", "title": "${@.desk}", "columns": [
                {"label": "VaR 99% 1d", "bind": "@.var99", "fmt": "amount0"}, {"label": "Limit", "bind": "@.limit", "fmt": "amount0"},
                {"label": "Limit used", "bind": "@.util", "fmt": "pct0"}, {"label": "Status", "bind": "@.status", "tone": "status"},
                {"label": "Change on the day", "bind": "@.var_change", "fmt": "signed0", "tone": "sign"}, {"label": "P&L today", "bind": "@.pnl", "fmt": "signed0", "tone": "sign"}]}])
    d.panel(id="limit-drill", kind="tree", title="Drill: firm, desk, book", rows="$.tree", node="id", parent="parent", label="name", mode="grid", open=1, span=12)
    cols = [{"label": "Limit", "bind": "@.name", "sub": "${@.level} · owner ${@.owner}"}, {"label": "VaR", "bind": "@.var99", "fmt": "amount0"},
            {"label": "Limit", "bind": "@.limit", "fmt": "amount0"}, {"label": "Used", "bind": "@.util", "fmt": "pct0"},
            {"label": "Over by", "bind": "@.excess", "fmt": "amount0"}, {"label": "Status", "bind": "@.status", "tone": "status"}]
    d.panel(id="breach-table", kind="table", title="Limits over their warning level", rows="$.brk", columns=cols, select="multi", span=12,
            actions=[{"id": "ack-selected", "label": "Acknowledge selected", "bulk": True, "do": [{"host": "limits.acknowledge"}]},
                     {"id": "raise-selected", "label": "Raise to risk manager", "bulk": True, "confirm": True, "do": [{"host": "limits.raise"}]}],
            **{"row-actions": [{"id": "ack", "label": "Acknowledge", "icon": "check", "do": [{"host": "limits.acknowledge", "with": {"name": "@.name"}}]},
                               {"id": "raise", "label": "Raise to risk manager", "icon": "send", "tone": "bad", "when": "@.status == 'Breach'",
                                "confirm": "Raise ${@.name} to the risk manager?", "do": [{"host": "limits.raise", "with": {"name": "@.name"}}]}]})
    return d


# ---- 8. a card per desk (group each) + prose + alerts (1.4) ------------------------------------------------------------------------
def r_desk_cards(b) -> Draft:
    p = b.p
    d = Draft("desk-cards", "Desk cards", "One card per desk with VaR, limit use, a status alert and a short commentary.",
              "A card for every desk, repeated from the desk summary: three figures, an alert that matches the desk's status and a commentary "
              "the backend wrote from the figures.", level="1.4")
    var_controls(d, p, ("entity", "date"))
    w = d.where()
    d.entry("cards", "desk_cards", w)
    d.entry("kpi", "firm_kpi", w, record=True)
    b.frag("one card per desk with figures", "core/tile-grid@1", "desk_cards", entry="cards")
    d.panel(id="intro", kind="prose", span=12,
            text="## How to read the cards\n\nEach card is one desk. **VaR** is the 99% one-day value at risk; **limit used** is VaR over the desk's "
                 "limit. A desk is in the *warning* band from 85% and *breached* from 100%.")
    d.panel(id="firm-alert-w", kind="alert", is_="unavailable", when="$.kpi.status == 'Warning'", heading="Firm VaR close to its limit",
            text="The firm is at ${$.kpi.util_pct}% of its VaR limit.", span=12)
    d.panel(id="firm-alert-b", kind="alert", is_="error", when="$.kpi.status == 'Breach'", heading="Firm VaR over its limit",
            text="The firm is at ${$.kpi.util_pct}% of its VaR limit.", span=12)
    d.panel(id="desks", kind="group", each="$.cards", groupTitle="${@.desk}", layout="grid", span=12, panels=[
        {"id": "c-var", "kind": "metric", "span": 4, "label": "VaR 99% 1d", "value": "@.var99", "fmt": "compact", "delta": "@.change", "deltaFmt": "signed0"},
        {"id": "c-util", "kind": "metric", "span": 4, "label": "Limit used", "value": "@.util", "fmt": "pct0"},
        {"id": "c-pnl", "kind": "metric", "span": 4, "label": "P&L today", "value": "@.pnl", "fmt": "signed0", "tone": "sign"},
        {"id": "c-br", "kind": "alert", "is_": "error", "when": "@.status == 'Breach'", "heading": "Over limit", "text": "Headroom ${@.headroom}", "span": 12},
        {"id": "c-wa", "kind": "alert", "is_": "unavailable", "when": "@.status == 'Warning'", "heading": "Close to limit", "text": "Headroom ${@.headroom}", "span": 12},
        {"id": "c-ok", "kind": "alert", "is_": "info", "when": "@.status == 'OK'", "heading": "Within limit", "text": "Headroom ${@.headroom}", "span": 12},
        {"id": "c-say", "kind": "prose", "text": "${@.commentary}", "span": 12}])
    return d


# ---- 9. live ---------------------------------------------------------------------------------------------------------------------------------
def r_live(b) -> Draft:
    p = b.p
    d = Draft("intraday-monitor", "Intraday P&L and limit monitor", "Intraday P&L and VaR use by desk, live, with status chips and filters.",
              "A live board: the backend ticks every desk's P&L and limit use and streams the changes; the board repaints as they arrive.")
    d.control("status", "Status", ["Breach", "Warning", "OK"], p.status or ALL, "status")
    d.control("asset_class", "Asset class", md.ASSET_CLASSES, p.asset_class or ALL, "asset_class")
    d.entry("firm", "intraday_firm", record=True, key=["id"], live=True)
    d.entry("desks", "intraday_desks", d.where(), key=["desk"], live=True)
    d.entry("curve", "intraday_curve", key=["t"], live=True)
    b.frag("live blotter of desks with status", "finance/live-blotter@1", "intraday_desks", entry="desks")
    d.panel(id="m-pnl", kind="metric", label="Firm P&L", value="$.firm.pnl", fmt="signed0", tone="sign", span=3)
    d.panel(id="m-var", kind="metric", label="VaR in use", value="$.firm.var_used", fmt="compact", span=3)
    d.panel(id="m-util", kind="gauge", label="Firm limit used", value="$.firm.util_pct", max=100, span=3)
    d.panel(id="m-state", kind="kv", title="Limit status", span=3, columns=[
        {"label": "Firm", "bind": "$.firm.status", "tone": "status"}, {"label": "Desks in breach", "bind": "$.firm.breaches"},
        {"label": "Desks in warning", "bind": "$.firm.warnings"}, {"label": "Updated", "bind": "$.firm.updated"}])
    d.panel(id="curve-chart", kind="chart", type="line", title="Firm P&L, minute by minute", rows="$.curve", x="t", y=["pnl"], span=7)
    cols = [{"label": "Desk", "bind": "@.desk"}, {"label": "Asset class", "bind": "@.asset_class"}, {"label": "P&L", "bind": "@.pnl", "fmt": "signed0", "tone": "sign"},
            {"label": "VaR in use", "bind": "@.var_used", "fmt": "amount0"}, {"label": "Limit", "bind": "@.limit", "fmt": "amount0"},
            {"label": "Used", "bind": "@.util", "fmt": "pct0"}, {"label": "Status", "bind": "@.status", "tone": "status"}, {"label": "Updated", "bind": "@.updated"}]
    d.panel(id="desk-monitor", kind="table", title="Desks, live", rows="$.desks", columns=cols, span=5)
    return d


# ---- 10. a full page: why did the VaR jump? (1.4) ----------------------------------------------------------------------------------------------------------------
def r_explain(b) -> Draft:
    p = b.p
    d = Draft("var-explain", "Why did VaR move?", "Why desk VaR moved: the bridge, the contributors, the scenario P&L, the risk factors and the trades.",
              "A full explain page for a desk's VaR change: headline figures, a written explanation from the backend, the bridge from the previous "
              "VaR, the biggest contributors, the scenario P&L distribution, the sensitivities and the trades booked.", level="1.4")
    d.control("desk", "Desk", DESK_NAMES, p.desk or "Rates", "desk", with_all=False)
    d.control("entity", "Legal entity", ENTITY_NAMES, p.entity or ALL, "entity")
    d.control("date", "Business date", DATES[-5:][::-1], p.date or LATEST, "date", with_all=False)
    w = d.where()
    d.entry("kpi", "firm_kpi", w, record=True)
    d.entry("expl", "var_explain", w, record=True)
    d.entry("bridge", "var_bridge", w)
    d.entry("contrib", "var_contributors", d.where(skip=("date",)))
    d.entry("scen", "scenario_pnl", w)
    d.entry("sens", "risk_factor_sens", w)
    d.entry("events", "trade_events", d.where(skip=("date",)))
    d.entry("trend", "var_trend", d.where(skip=("date",)))
    b.frag("what makes up a VaR each position with its component", "finance/var-contributors@1", "var_contributors", entry="contrib")
    b.frag("P&L explained from opening value through each effect", "finance/pnl-waterfall@1", "var_bridge", entry="bridge")
    d.panel(id="m-var", kind="metric", label="VaR 99% 1d", value="$.kpi.var99", fmt="compact", delta="$.kpi.var_change", deltaFmt="signed0", span=3)
    d.panel(id="m-es", kind="metric", label="ES 97.5%", value="$.kpi.es975", fmt="compact", span=3)
    d.panel(id="m-pnl", kind="metric", label="P&L today", value="$.kpi.pnl_day", fmt="signed0", tone="sign", span=3)
    d.panel(id="m-util", kind="gauge", label="Limit used", value="$.kpi.util_pct", max=100, span=3)
    d.panel(id="alert-up", kind="alert", is_="unavailable", when="$.kpi.var_change > 0", heading="${$.expl.headline}",
            text="VaR is ${$.kpi.util_pct}% of its limit; the explanation below was written from the figures.", span=12, icon="alert-triangle")
    d.panel(id="why", kind="prose", text="${$.expl.text}", toc=False, span=7)
    d.panel(id="trend-chart", kind="chart", type="line", title="VaR over time", rows="$.trend", x="date", y=["var99", "limit"], span=5)
    d.panel(id="bridge-chart", kind="waterfall", title="From the previous VaR to today", rows="$.bridge", label="effect", value="amount",
            total="total", fmt="compact", span=6)
    d.panel(id="contrib-bars", kind="hbar", title="Biggest contributors to VaR", rows="$.contrib", label="name", value="component", fmt="compact", span=6)
    d.panel(id="scen-hist", kind="histogram", title="Scenario P&L (500 scenarios)", rows="$.scen", value="pnl", bins=24, fmt="compact", span=6)
    d.panel(id="sens-heat", kind="chart", type="heatmap", title="Risk-factor sensitivities", rows="$.sens", x="bucket", by="factor", y="value", span=6)
    d.panel(id="trade-line", kind="timeline", title="Trades booked and events", rows="$.events", date="date", label="label", detail="detail", status="status", span=6)
    cols = [{"label": "Position", "bind": "@.name"}, {"label": "Desk", "bind": "@.desk"}, {"label": "Book", "bind": "@.book"},
            {"label": "VaR component", "bind": "@.component", "fmt": "amount0"}, {"label": "Stand-alone", "bind": "@.standalone", "fmt": "amount0"},
            {"label": "Share", "bind": "@.share", "fmt": "pct0"}]
    d.panel(id="contrib-table", kind="table", title="Contributors", rows="$.contrib", columns=cols, search=True, span=6)
    return d


# ---- 11. counterparty 360 -------------------------------------------------------------------------------------------------------------------------------------
def r_cpty360(b) -> Draft:
    p = b.p
    name = p.counterparty or "ACME Bank"
    d = Draft("counterparty-360", f"Counterparty 360", "A counterparty at a glance: exposure, PFE profile, collateral, limits, ratings and news.",
              "One counterparty seen whole: the card, the potential future exposure profile against its limit, the collateral held and posted, "
              "its limits, the rating history and the latest news.", libraries=("core", "finance"))
    d.control("counterparty", "Counterparty", CPTY_NAMES, name, "counterparty", with_all=False)
    w = d.where()
    d.entry("card", "cpty_card", w, record=True)
    d.entry("pfe", "pfe_profile", w)
    d.entry("coll", "collateral_ledger", w)
    d.entry("lim", "cpty_limits", w)
    d.entry("ratings", "rating_history", w)
    d.entry("news", "cpty_news", w)
    card = b.frag("counterparty at a glance name rating exposure limit", "finance/counterparty-card@1", "cpty_card", entry="card")
    prof = b.frag("expected and potential future exposure through time against a limit", "finance/exposure-profile@1", "pfe_profile", entry="pfe")
    coll = b.frag("collateral held and posted", "finance/collateral-ledger@1", "collateral_ledger", entry="coll")
    lim = b.frag("many limits utilisation breaches first", "finance/limit-table@1", "cpty_limits", entry="lim")
    tl = b.frag("dated events with a label a detail and a status", "core/event-timeline@1", "rating_history", entry="ratings")
    nw = b.frag("dated headlines with a source", "core/headline-list@1", "cpty_news", entry="news")
    d.use(card, counterparty="$.card")
    for pid, label, val, fmt, tone in (("m-exp", "Current exposure", "exposure", "compact", None), ("m-pfe", "Peak PFE", "pfe", "compact", None),
                                       ("m-net", "Net of collateral", "net_exposure", "compact", None), ("m-used", "PFE limit used", "util", "pct0", None)):
        d.panel(id=pid, kind="metric", label=label, value=f"$.card.{val}", fmt=fmt, span=3)
    d.use(prof, rows={"from": "$.pfe", "columns": {"date": "date", "expected": "expected", "potential": "potential"}}, limit="$.card.limit",
          title="Potential future exposure", span=7)
    d.use(lim, rows={"from": "$.lim", "columns": {"name": "name", "limit": "limit", "used": "used", "owner": "owner"}}, title="Limits", span=5)
    d.use(coll, rows={"from": "$.coll", "columns": {k: k for k in ("asset", "direction", "nominal", "currency", "haircut", "value")}}, title="Collateral", span=7)
    d.use(tl, rows={"from": "$.ratings", "columns": {k: k for k in ("date", "label", "detail", "status")}}, title="Rating history", span=5)
    d.use(nw, rows={"from": "$.news", "columns": {k: k for k in ("date", "headline", "source", "link")}}, title="News", span=12)
    return d


# ---- 12. backtesting and stress -----------------------------------------------------------------------------------------------------------------------------------
def r_backtest(b) -> Draft:
    p = b.p
    d = Draft("backtest-and-stress", "Backtesting and stress", "Backtesting of VaR against daily P&L with its traffic-light zone, and the stress scenarios.",
              "How well the VaR model holds: daily P&L against VaR with exceptions marked, the regulatory zone, and the stress scenario results.",
              libraries=("finance",))
    var_controls(d, p, ("entity", "desk"))
    w = d.where()
    d.entry("bt", "backtest", d.where(skip=("date",)))
    d.entry("stress", "stress_results", w)
    chart = b.frag("daily P&L against VaR with exceptions marked", "finance/backtest-chart@1", "backtest", entry="bt")
    light = b.frag("backtest traffic light exceptions zone", "finance/backtest-traffic-light@1", "backtest", entry="bt")
    st = b.frag("stress scenarios with their P&L worst first", "finance/stress-table@1", "stress_results", entry="stress")
    d.use(light, rows={"from": "$.bt", "columns": {"date": "date", "pnl": "pnl", "var": "var"}}, window=250, title="Backtest zone", span=4)
    d.use(chart, rows={"from": "$.bt", "columns": {"date": "date", "pnl": "pnl", "var": "var"}}, title="Daily P&L against VaR", span=8)
    d.use(st, rows={"from": "$.stress", "columns": {"scenario": "scenario", "pnl": "pnl", "description": "description"}}, title="Stress scenarios", span=12)
    return d


@dataclass
class Example:
    id: str
    level: int
    title: str
    question: str
    shows: str
    patterns: list[str]
    build: Callable[[Any], Draft]
    tables: list[str]
    bonus: bool = False
    refine: list[str] = field(default_factory=list)


EXAMPLES: list[Example] = [
    Example("firm-var-today", 1, "One number", "What's the firm's 1-day 99% VaR today?", "One KPI with its change on the day.",
            [r"!\bvar\b.*\btoday\b", r"\bfirm\b.*\bvar\b", r"\bwhat.s\b.*\bvar\b", r"\bvar today\b"], r_one_kpi, ["firm_kpi"],
            refine=["Now only the Rates desk", "Only EMEA"]),
    Example("trades-and-positions", 2, "A table", "Show me the trades and positions with search and sort", "A searchable, sortable table of trades.",
            [r"!\btrades?\b", r"\bpositions?\b", r"\bblotter\b"], r_trades, ["positions"], refine=["Now only the Credit desk"]),
    Example("var-history", 3, "A chart", "Show VaR history for the last 250 days", "One line chart over a year of business days.",
            [r"\bvar\b.*\b(history|trend|over time)\b", r"\b250\b", r"\bhistory\b"], r_history, ["var_trend"], refine=["Now only FX"]),
    Example("desk-pnl-today", 4, "KPIs, chart and table", "How did each desk do today? P&L and top movers", "P&L tiles, a bar per desk and a movers table on one screen.",
            [r"!\bp&l\b", r"\bpnl\b", r"\bmovers?\b", r"\bhow did\b.*\bdesk"], r_desk_pnl, ["firm_kpi", "pnl_by_desk", "top_movers"], refine=["Now only EMEA"]),
    Example("var-dashboard", 5, "Dashboard with drop-down filters", "Give me a VaR dashboard I can filter by entity, desk, book, asset class and date",
            "Five dropdown filters re-answer every chart and table on the server.", [r"!\bdashboard\b", r"\bfilter", r"\bvar and es\b", r"\blimit utili[sz]ation\b", r"\bvar by desk\b"],
            r_var_dashboard, ["firm_kpi", "var_by_desk", "var_trend", "limit_use"], refine=["Now only EMEA", "Only the Rates desk", "Show 2026-12-02"]),
    Example("exposure-explorer", 6, "Cross-filtering", "Explore counterparty exposure by rating, sector and country",
            "Click a bar to filter the other charts, a heat map and the table.", [r"\bexposure\b", r"\bcounterpart", r"\bconcentration\b", r"\bcredit\b"],
            r_exposure, ["cpty_kpi", "cpty_by_rating", "cpty_by_sector", "cpty_by_country", "cpty_by_region", "cpty_heat", "cpty_top"],
            refine=["Now only banks", "Only AMER"]),
    Example("limit-breaches", 7, "Tabs, drill and actions", "Which limits are breached? Let me drill down and act on them",
            "A tab per desk, a firm-desk-book drill, and acknowledge or raise actions.", [r"!\bbreach", r"\blimits?\b", r"\backnowledge\b", r"\bdrill\b"],
            r_breaches, ["breach_note", "var_by_desk", "limit_tree", "breaches"], refine=["Now only EMEA"]),
    Example("desk-cards", 8, "A card per desk", "Give me a card per desk with a status and a commentary", "One group per desk with alerts and written commentary.",
            [r"!\bcards?\b", r"\bper desk\b", r"\bcommentary\b", r"\bstatus\b.*\bdesk"], r_desk_cards, ["desk_cards", "firm_kpi"], refine=["Now only APAC"]),
    Example("intraday-monitor", 9, "Live monitor", "Monitor intraday P&L and limits live", "Streaming desk monitor with status chips and filters.",
            [r"!\bintraday\b", r"\blive\b", r"\bmonitor", r"\breal.?time\b"], r_live, ["intraday_firm", "intraday_desks", "intraday_curve"],
            refine=["Only breaches", "Only FX"]),
    Example("var-explain", 10, "A full explain page", "Why did the Rates desk VaR jump yesterday?", "Bridge, contributors, scenarios, risk factors, trades and a written explanation.",
            [r"!\bwhy\b", r"!\bjump", r"\bexplain", r"\bdrop\b", r"\bwhat drove\b", r"\bchanged?\b"], r_explain,
            ["firm_kpi", "var_explain", "var_bridge", "var_contributors", "scenario_pnl", "risk_factor_sens", "trade_events", "var_trend"],
            refine=["Now the Credit desk", "Only EMEA"]),
    Example("counterparty-360", 10, "Counterparty 360", "Counterparty 360 for ACME Bank", "Card, PFE profile, collateral, limits, ratings and news.",
            [r"!\b360\b", r"\bcounterparty\b.*\b(card|view|profile)", r"\bacme\b", r"\bpfe\b"], r_cpty360,
            ["cpty_card", "pfe_profile", "collateral_ledger", "cpty_limits", "rating_history", "cpty_news"], bonus=True, refine=["Counterparty 360 for Rhine Landesbank"]),
    Example("backtest-and-stress", 7, "Backtesting and stress", "How is the VaR model performing? Show backtesting and stress", "Exceptions, the traffic-light zone and stress results.",
            [r"!\bbacktest", r"\bstress\b", r"\bexceptions?\b", r"\btraffic\b"], r_backtest, ["backtest", "stress_results"], bonus=True, refine=["Now only Rates"]),
]
BY_ID = {e.id: e for e in EXAMPLES}
