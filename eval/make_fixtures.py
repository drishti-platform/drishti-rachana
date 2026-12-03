#!/usr/bin/env python3
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Writes eval/fixtures/*.json: the synthetic tables the evaluation tasks read. Seeded, so the files are reproducible: run it and the
git diff is empty. No real client, market or personal data: names are invented, figures are random in plausible ranges.

    python3 eval/make_fixtures.py          # rewrites the fixtures
    python3 eval/make_fixtures.py --check  # exit 1 when a committed fixture differs from what the seed gives
"""
import json
import random
import sys
from datetime import date, timedelta
from pathlib import Path

OUT = Path(__file__).resolve().parent / "fixtures"
T, N, D = "text", "number", "date"
DESKS = ["Rates", "Credit", "FX", "Equities", "Commodities", "Muni"]
SECT = ["Banks", "Insurers", "Energy", "Funds", "Sovereigns"]


def days(n, start=date(2026, 10, 1)):
    d, out = start, []
    while len(out) < n:
        if d.weekday() < 5:
            out.append(d.isoformat())
        d += timedelta(days=1)
    return out


def months(n, start=date(2025, 1, 1)):
    return [date(start.year + (start.month - 1 + i) // 12, (start.month - 1 + i) % 12 + 1, 1).isoformat() for i in range(n)]


def build() -> dict:
    r = random.Random(20261203)
    f: dict[str, tuple[list, list]] = {}

    def table(name, cols, rows):
        f[name] = ([{"name": c, "type": t} for c, t in cols], rows)

    v = {d: round(r.uniform(1.2e6, 4.4e6), -3) for d in DESKS}
    p = {d: round(x * r.uniform(0.85, 1.15), -3) for d, x in v.items()}
    table("var_by_desk", [("DESK", T), ("VAR_99", N), ("VAR_99_PREV", N), ("VAR_CHANGE", N)],
          [{"DESK": d, "VAR_99": v[d], "VAR_99_PREV": p[d], "VAR_CHANGE": v[d] - p[d]} for d in DESKS])
    table("firm_risk", [("AS_OF", D), ("VAR_99", N), ("VAR_99_PREV", N), ("ES_975", N), ("VAR_LIMIT", N)],
          [{"AS_OF": "2026-11-20", "VAR_99": 8377000.0, "VAR_99_PREV": 8641000.0, "ES_975": 10639000.0, "VAR_LIMIT": 12000000.0}])
    limits = [("VaR firm", 12e6, 8.4e6, "Market Risk"), ("VaR Rates", 4.5e6, 3.3e6, "Rates"), ("VaR Credit", 3.5e6, 3.4e6, "Credit"),
              ("DV01 firm", 900e3, 610e3, "Market Risk"), ("Vega FX", 600e3, 640e3, "FX"), ("Stress loss", 25e6, 14e6, "Market Risk"),
              ("Single name", 80e6, 52e6, "Credit"), ("Country Italy", 120e6, 118e6, "Sovereigns")]
    table("limit_use", [("LIMIT_NAME", T), ("LIMIT_USD", N), ("USED_USD", N), ("OWNER", T)],
          [{"LIMIT_NAME": a, "LIMIT_USD": b, "USED_USD": c, "OWNER": d} for a, b, c, d in limits])
    cps = ["Alpha Bank", "Beta Capital", "Gamma Insurance", "Delta Energy", "Epsilon Fund", "Zeta Re", "Eta Sovereign", "Theta Bank", "Iota Oil", "Kappa Pension"]
    table("exposure_by_cpty", [("COUNTERPARTY", T), ("SECTOR", T), ("EXPOSURE_USD", N), ("PNL_USD", N)],
          [{"COUNTERPARTY": c, "SECTOR": SECT[i % 5], "EXPOSURE_USD": round(r.uniform(5e6, 60e6), -4), "PNL_USD": round(r.uniform(-4e5, 4e5), -2)}
           for i, c in enumerate(cps)])
    ds = days(30)
    table("pnl_daily", [("BIZ_DATE", D), ("PNL_USD", N)], [{"BIZ_DATE": d, "PNL_USD": round(r.gauss(20000, 150000), -2)} for d in ds])
    table("pnl_by_book", [("BOOK", T), ("PNL_USD", N)],
          [{"BOOK": b, "PNL_USD": round(r.uniform(-3e5, 5e5), -2)} for b in ["Rates-1", "Rates-2", "Credit-IG", "Credit-HY", "FX-G10", "FX-EM", "EQ-Cash", "EQ-Deriv"]])
    ds = days(60)
    bt = []
    for i, d in enumerate(ds):
        var = round(r.uniform(2.0e6, 2.4e6), -3)
        bt.append({"BIZ_DATE": d, "PNL": round(-var * 1.2 if i in (14, 41) else r.gauss(0, 7e5), -3), "VAR_99": var})
    table("backtest", [("BIZ_DATE", D), ("PNL", N), ("VAR_99", N)], bt)
    kinds = ["Coupon", "Principal", "Fee", "Margin", "Coupon", "Coupon"]
    table("cashflows", [("PAY_DATE", D), ("FLOW_TYPE", T), ("AMOUNT", N), ("CCY", T)],
          [{"PAY_DATE": (date(2026, 12, 1) + timedelta(days=9 * i)).isoformat(), "FLOW_TYPE": kinds[i % 6],
            "AMOUNT": round(r.uniform(-8e5, 1.2e6), -2), "CCY": "USD" if i % 3 else "EUR"} for i in range(12)])
    st = ["Issued", "Agreed", "Disputed", "Settled"]
    table("margin_calls", [("CALL_DATE", D), ("DIRECTION", T), ("AMOUNT", N), ("CCY", T), ("STATUS", T)],
          [{"CALL_DATE": days(8, date(2026, 11, 2))[i], "DIRECTION": "Receive" if i % 2 else "Pay", "AMOUNT": round(r.uniform(1e5, 3e6), -3),
            "CCY": "USD", "STATUS": st[i % 4]} for i in range(8)])
    fac = ["USD", "EUR", "GBP", "JPY", "Gold"]
    cor = [{"FACTOR_A": a, "FACTOR_B": b, "CORR": 1.0 if a == b else round(0.2 + 0.1 * ((fac.index(a) + fac.index(b)) % 6), 2)} for a in fac for b in fac]
    table("correlations", [("FACTOR_A", T), ("FACTOR_B", T), ("CORR", N)], cor)
    tenors = ["1Y", "2Y", "5Y", "10Y", "30Y"]
    table("dv01_grid", [("CURRENCY", T), ("TENOR", T), ("DV01", N)],
          [{"CURRENCY": c, "TENOR": t, "DV01": round(r.uniform(-4e4, 9e4), -2)} for c in ["USD", "EUR", "GBP"] for t in tenors])
    table("stress_results", [("SCENARIO", T), ("PNL_USD", N), ("DESCRIPTION", T)],
          [{"SCENARIO": s, "PNL_USD": p_, "DESCRIPTION": d_} for s, p_, d_ in [
              ("Rates +100bp", -4.2e6, "Parallel shift up"), ("Rates -100bp", 3.1e6, "Parallel shift down"), ("Credit +50%", -6.8e6, "Spreads widen"),
              ("Equity -20%", -9.9e6, "Broad sell-off"), ("USD +10%", 1.4e6, "Dollar rally"), ("Oil -30%", -2.2e6, "Energy slump")]])
    scen = ["Rates +100bp", "Credit +50%", "Equity -20%", "USD +10%"]
    table("scenario_by_book", [("SCENARIO", T), ("BOOK", T), ("PNL_USD", N)],
          [{"SCENARIO": s, "BOOK": b, "PNL_USD": round(r.uniform(-4e6, 2e6), -3)} for s in scen for b in ["Rates", "Credit", "FX"]])
    tn = [("1M", .083), ("3M", .25), ("6M", .5), ("1Y", 1), ("2Y", 2), ("5Y", 5), ("10Y", 10), ("30Y", 30)]
    table("yield_curve", [("TENOR", T), ("YEARS", N), ("ZERO", N)],
          [{"TENOR": t, "YEARS": y, "ZERO": round(0.035 + 0.004 * (y ** 0.4) + r.uniform(-.0005, .0005), 5)} for t, y in tn])
    table("positions", [("INSTRUMENT", T), ("QUANTITY", N), ("PRICE", N), ("MKT_VALUE", N), ("PNL", N)],
          [{"INSTRUMENT": i, "QUANTITY": q, "PRICE": pr, "MKT_VALUE": round(q * pr, 2), "PNL": round(r.uniform(-9e4, 1.4e5), -2)}
           for i, q, pr in [("UST 10Y", 1000, 98.4), ("Bund 5Y", 800, 101.2), ("ACME Corp 5Y", 500, 95.1), ("Globex 7Y", 400, 99.7),
                            ("EURUSD fwd", 10000, 1.08), ("Gold fut", 120, 2310.5), ("SPX fut", 60, 5120.0), ("Brent fut", 300, 82.2)]])
    prods = ["IRS", "CDS", "FX Forward", "Swaption", "Bond", "Repo"]
    table("trades", [("TRADE_ID", T), ("PRODUCT", T), ("COUNTERPARTY", T), ("BOOK", T), ("NOTIONAL", N), ("CCY", T), ("MATURITY", D), ("STATUS", T)],
          [{"TRADE_ID": f"T-{100200 + i}", "PRODUCT": prods[i % 6], "COUNTERPARTY": cps[i % 10], "BOOK": f"Book-{i % 4 + 1}",
            "NOTIONAL": round(r.uniform(1e6, 5e7), -5), "CCY": "USD", "MATURITY": (date(2027, 1, 15) + timedelta(days=45 * i)).isoformat(),
            "STATUS": ["Live", "Live", "Pending", "Matured"][i % 4]} for i in range(12)])
    table("collateral", [("ASSET", T), ("DIRECTION", T), ("NOMINAL", N), ("CCY", T), ("HAIRCUT", N), ("VALUE", N)],
          [{"ASSET": a, "DIRECTION": d, "NOMINAL": n, "CCY": c, "HAIRCUT": h, "VALUE": round(n * (1 - h), 0)}
           for a, d, n, c, h in [("Cash USD", "Held", 5e6, "USD", 0.0), ("UST 5Y", "Held", 8e6, "USD", 0.02), ("Bund 10Y", "Posted", 6e6, "EUR", 0.03),
                                 ("Cash EUR", "Posted", 2e6, "EUR", 0.0), ("Corp IG", "Held", 3e6, "USD", 0.08), ("Equity basket", "Posted", 4e6, "USD", 0.15)]])
    ms = months(12)
    table("exposure_profile", [("EXPO_DATE", D), ("EE", N), ("PFE", N)],
          [{"EXPO_DATE": m, "EE": round(4e6 * (1 - abs(i - 5) / 8), -3), "PFE": round(9e6 * (1 - abs(i - 5) / 8), -3)} for i, m in enumerate(ms)])
    table("var_contrib", [("POSITION", T), ("COMPONENT_VAR", N), ("STANDALONE_VAR", N)],
          [{"POSITION": n, "COMPONENT_VAR": c, "STANDALONE_VAR": round(c * r.uniform(1.1, 1.8), -3)} for n, c in
           [("UST 10Y", 2.1e6), ("Bund 5Y", 1.4e6), ("ACME Corp 5Y", 1.9e6), ("Globex 7Y", 0.7e6), ("Gold fut", 0.5e6), ("SPX fut", 1.2e6)]])
    table("var_scenarios", [("SCENARIO_PNL", N)], [{"SCENARIO_PNL": round(r.gauss(0, 1.1e6), -2)} for _ in range(250)])
    ms2 = months(24)
    nav, bench = 100.0, 100.0
    rows = []
    for m in ms2:
        nav *= 1 + r.gauss(0.006, 0.02)
        bench *= 1 + r.gauss(0.005, 0.018)
        rows.append({"MONTH_END": m, "NAV": round(nav, 2), "BENCHMARK": round(bench, 2)})
    table("nav_vs_bench", [("MONTH_END", D), ("NAV", N), ("BENCHMARK", N)], rows)
    table("asset_alloc", [("ASSET_CLASS", T), ("MARKET_VALUE", N)],
          [{"ASSET_CLASS": a, "MARKET_VALUE": round(r.uniform(5e6, 40e6), -4)} for a in ["Equities", "Government bonds", "Corporate bonds", "Cash", "Real estate", "Commodities"]])
    items = ["Revenue", "Cost of sales", "Operating expenses", "Net income"]
    table("income_statement", [("LINE_ITEM", T), ("FISCAL_YEAR", T), ("AMOUNT", N)],
          [{"LINE_ITEM": it, "FISCAL_YEAR": str(y), "AMOUNT": round({"Revenue": 900, "Cost of sales": -520, "Operating expenses": -210, "Net income": 120}[it] * (1 + .06 * (y - 2023)) * 1e5, -3)}
           for it in items for y in (2023, 2024, 2025, 2026)])
    table("order_fills", [("FILL_TIME", T), ("FILL_QTY", N), ("FILL_PX", N), ("VENUE", T)],
          [{"FILL_TIME": f"09:{30 + 4 * i}:00", "FILL_QTY": q, "FILL_PX": px, "VENUE": vn} for i, (q, px, vn) in
           enumerate([(2000, 100.1, "XNYS"), (1500, 100.2, "XNAS"), (3000, 100.15, "XNYS"), (500, 100.3, "ARCX"), (1200, 100.25, "XNAS")])])
    table("xva_by_cpty", [("COUNTERPARTY", T), ("CVA", N), ("DVA", N), ("FVA", N)],
          [{"COUNTERPARTY": c, "CVA": round(r.uniform(-9e5, -1e5), -3), "DVA": round(r.uniform(5e4, 3e5), -3), "FVA": round(r.uniform(-2e5, 5e4), -3)} for c in cps[:6]])
    table("var_hierarchy", [("NODE_ID", T), ("PARENT_ID", T), ("NODE_NAME", T), ("VAR_99", N), ("VAR_LIMIT", N)],
          [{"NODE_ID": "FIRM", "PARENT_ID": None, "NODE_NAME": "Firm", "VAR_99": 8.4e6, "VAR_LIMIT": 12e6},
           {"NODE_ID": "RATES", "PARENT_ID": "FIRM", "NODE_NAME": "Rates division", "VAR_99": 4.1e6, "VAR_LIMIT": 6e6},
           {"NODE_ID": "FXC", "PARENT_ID": "FIRM", "NODE_NAME": "FX and commodities", "VAR_99": 3.0e6, "VAR_LIMIT": 5e6},
           {"NODE_ID": "UST", "PARENT_ID": "RATES", "NODE_NAME": "Treasuries desk", "VAR_99": 2.2e6, "VAR_LIMIT": 3e6},
           {"NODE_ID": "SWP", "PARENT_ID": "RATES", "NODE_NAME": "Swaps desk", "VAR_99": 2.4e6, "VAR_LIMIT": 3e6},
           {"NODE_ID": "FXD", "PARENT_ID": "FXC", "NODE_NAME": "FX desk", "VAR_99": 1.8e6, "VAR_LIMIT": 2.5e6}])
    px = 100.0
    rows = []
    for d in days(40):
        px *= 1 + r.gauss(0, 0.012)
        rows.append({"TRADE_DATE": d, "CLOSE": round(px, 2)})
    table("price_daily", [("TRADE_DATE", D), ("CLOSE", N)], rows)
    rows = []
    for d in days(20):
        o = px * (1 + r.gauss(0, 0.004))
        c = o * (1 + r.gauss(0, 0.01))
        rows.append({"TRADE_DATE": d, "OPEN": round(o, 2), "HIGH": round(max(o, c) * 1.004, 2), "LOW": round(min(o, c) * .996, 2), "CLOSE": round(c, 2),
                     "VOLUME": int(r.uniform(1e6, 5e6))})
        px = c
    table("ohlc", [("TRADE_DATE", D), ("OPEN", N), ("HIGH", N), ("LOW", N), ("CLOSE", N), ("VOLUME", N)], rows)
    table("greeks_by_bucket", [("TENOR_BUCKET", T), ("DELTA", N), ("GAMMA", N), ("VEGA", N)],
          [{"TENOR_BUCKET": t, "DELTA": round(r.uniform(-5e4, 9e4), -2), "GAMMA": round(r.uniform(-900, 2e3), -1), "VEGA": round(r.uniform(-2e4, 4e4), -2)} for t in tenors])

    # ---- other domains -------------------------------------------------------------------------------------------------------
    regs = ["North", "South", "East", "West"]
    table("retail_sales", [("REGION", T), ("PRODUCT", T), ("REVENUE", N), ("UNITS", N)],
          [{"REGION": g, "PRODUCT": pr, "REVENUE": round(r.uniform(2e4, 9e4), -2), "UNITS": int(r.uniform(200, 1500))} for g in regs for pr in ["Widgets", "Gadgets", "Gizmos"]])
    table("monthly_revenue", [("MONTH", D), ("REVENUE", N)], [{"MONTH": m, "REVENUE": round(1.0e6 * (1 + .03 * i) * r.uniform(.9, 1.1), -3)} for i, m in enumerate(months(12))])
    inc = [("critical", "Payments API errors above 5%", "payments", 3), ("high", "Slow checkout in EU", "web", 7), ("medium", "Report export timing out", "reports", 12),
           ("low", "Typo on the help page", "web", 1), ("high", "Queue backlog growing", "orders", 4)]
    table("incidents", [("SEVERITY", T), ("SUMMARY", T), ("SERVICE", T), ("OCCURRENCES", N)],
          [{"SEVERITY": a, "SUMMARY": b, "SERVICE": c, "OCCURRENCES": d} for a, b, c, d in inc])
    table("service_health", [("SERVICE", T), ("STATE", T), ("NOTE", T)],
          [{"SERVICE": s, "STATE": st_, "NOTE": nt} for s, st_, nt in [("payments", "degraded", "Retries rising"), ("web", "ok", ""), ("orders", "ok", ""),
                                                                         ("reports", "down", "Disk full"), ("search", "ok", ""), ("auth", "ok", "")]])
    table("job_runs", [("JOB_NAME", T), ("RUN_ID", T), ("RUN_STATE", T), ("STARTED_AT", T), ("DURATION_S", N)],
          [{"JOB_NAME": j, "RUN_ID": f"r{100 + i}", "RUN_STATE": s_, "STARTED_AT": f"2026-11-20 0{i}:15:00", "DURATION_S": round(r.uniform(20, 900))} for i, (j, s_) in
           enumerate([("nightly-load", "ok"), ("rebuild-index", "ok"), ("export-reports", "failed"), ("purge-temp", "ok"), ("sync-ledger", "running"), ("backup", "ok")])])
    table("project_tasks", [("TASK_ID", T), ("TASK_NAME", T), ("START_DATE", D), ("END_DATE", D), ("DEPENDS_ON", T), ("STATUS", T)],
          [{"TASK_ID": a, "TASK_NAME": b, "START_DATE": c, "END_DATE": d, "DEPENDS_ON": e, "STATUS": s_} for a, b, c, d, e, s_ in [
              ("t1", "Requirements", "2026-12-01", "2026-12-10", None, "done"), ("t2", "Design", "2026-12-11", "2026-12-24", "t1", "done"),
              ("t3", "Build", "2026-12-28", "2027-02-05", "t2", "active"), ("t4", "Test", "2027-02-08", "2027-02-26", "t3", "planned"),
              ("t5", "Release", "2027-03-01", "2027-03-05", "t4", "planned")]])
    table("sprint_cards", [("CARD_ID", T), ("STAGE", T), ("TITLE", T), ("OWNER", T), ("POINTS", N)],
          [{"CARD_ID": f"C-{i + 1}", "STAGE": s_, "TITLE": t_, "OWNER": o, "POINTS": p_} for i, (s_, t_, o, p_) in enumerate([
              ("to do", "Add export", "Mira", 3), ("to do", "Fix login redirect", "Jon", 2), ("doing", "Rate limiter", "Asha", 5), ("doing", "Search facets", "Li", 8),
              ("review", "Audit log page", "Mira", 3), ("review", "Dark theme", "Jon", 2), ("done", "Onboarding tour", "Asha", 5), ("done", "CSV import", "Li", 3)])])
    table("headcount", [("DEPARTMENT", T), ("HEADCOUNT", N)],
          [{"DEPARTMENT": a, "HEADCOUNT": b} for a, b in [("Engineering", 118), ("Sales", 64), ("Support", 41), ("Finance", 22), ("People", 12), ("Legal", 6)]])
    table("org_chart", [("EMP_ID", T), ("MANAGER_ID", T), ("EMP_NAME", T)],
          [{"EMP_ID": a, "MANAGER_ID": b, "EMP_NAME": c} for a, b, c in [("e1", None, "Rhea Kapoor"), ("e2", "e1", "Tom Hale"), ("e3", "e1", "Ines Duarte"), ("e4", "e2", "Wen Zhao"),
                                                                       ("e5", "e2", "Omar Haddad"), ("e6", "e3", "Sofia Rossi")]])
    table("agency_budget", [("AGENCY", T), ("BUDGET_USD", N), ("SPENT_USD", N)],
          [{"AGENCY": a, "BUDGET_USD": b, "SPENT_USD": s_} for a, b, s_ in [("Transport", 420e6, 390e6), ("Health", 800e6, 612e6), ("Education", 650e6, 640e6),
                                                                            ("Parks", 90e6, 41e6), ("Public safety", 510e6, 498e6)]])
    genes = ["BRCA1", "TP53", "EGFR", "MYC"]
    table("gene_expression", [("SAMPLE", T), ("GENE", T), ("EXPRESSION", N)],
          [{"SAMPLE": s_, "GENE": g, "EXPRESSION": round(r.uniform(1, 90), 1)} for s_ in ["S-01", "S-02", "S-03", "S-04", "S-05"] for g in genes])
    table("sample_qc", [("SAMPLE_ID", T), ("READ_DEPTH", N), ("QUALITY_SCORE", N)],
          [{"SAMPLE_ID": f"S-{i + 1:02d}", "READ_DEPTH": int(r.uniform(15, 60)), "QUALITY_SCORE": round(r.uniform(24, 39), 1)} for i in range(12)])
    table("energy_use", [("HOUR_OF_DAY", N), ("KWH", N)], [{"HOUR_OF_DAY": h, "KWH": round(40 + 25 * (1 if 7 <= h <= 21 else 0.2) * r.uniform(.8, 1.2), 1)} for h in range(24)])
    table("wait_times", [("HOSPITAL", T), ("WAIT_MINUTES", N)],
          [{"HOSPITAL": a, "WAIT_MINUTES": b} for a, b in [("St Anne", 48), ("Riverside", 95), ("Central", 132), ("Lakeview", 61), ("Northgate", 77)]])
    table("news_headlines", [("PUBLISHED", D), ("TITLE", T), ("PUBLISHER", T), ("URL", T)],
          [{"PUBLISHED": d, "TITLE": t_, "PUBLISHER": pb, "URL": f"https://news.example/{i}"} for i, (d, t_, pb) in enumerate([
              ("2026-11-20", "Central bank holds rates steady", "Example Wire"), ("2026-11-19", "Port strike enters third day", "Example Times"),
              ("2026-11-19", "Chip maker lifts guidance", "Example Wire"), ("2026-11-18", "Heatwave strains power grid", "Example Post")])])
    table("calendar_events", [("EVENT_DATE", D), ("EVENT_TIME", T), ("EVENT_NAME", T), ("EVENT_KIND", T)],
          [{"EVENT_DATE": d, "EVENT_TIME": t_, "EVENT_NAME": n, "EVENT_KIND": k} for d, t_, n, k in [
              ("2026-12-04", "09:00", "Risk committee", "meeting"), ("2026-12-07", "14:30", "Curve rebuild freeze", "deadline"), ("2026-12-10", "10:00", "Board pack due", "deadline")]])
    table("audit_log", [("CHANGED_AT", T), ("USER_NAME", T), ("ACTION", T), ("FIELD_NAME", T), ("OLD_VALUE", T), ("NEW_VALUE", T)],
          [{"CHANGED_AT": a, "USER_NAME": b, "ACTION": c, "FIELD_NAME": d, "OLD_VALUE": e, "NEW_VALUE": g} for a, b, c, d, e, g in [
              ("2026-11-20 09:12", "mira", "edit", "limit", "4,500,000", "5,000,000"), ("2026-11-20 10:40", "jon", "edit", "owner", "Rates", "Credit"),
              ("2026-11-20 11:05", "asha", "approve", "", "", "")]])
    table("eval_scores", [("METRIC", T), ("SCORE", N), ("TARGET", N)],
          [{"METRIC": a, "SCORE": b, "TARGET": c} for a, b, c in [("Grounded answers", .91, .9), ("Refusals", .62, .8), ("Latency under 3s", .88, .85)]])
    table("fleet_stats", [("VEHICLE", T), ("METRIC_1", N), ("METRIC_2", N)],
          [{"VEHICLE": f"Van-{i + 1}", "METRIC_1": int(r.uniform(900, 4000)), "METRIC_2": round(r.uniform(6, 14), 1)} for i in range(6)])
    table("misc_numbers", [("CODE", T), ("TOTAL", N), ("NUMBER", N), ("FLAG", T)],
          [{"CODE": f"K{i}", "TOTAL": round(r.uniform(10, 500)), "NUMBER": round(r.uniform(1, 9)), "FLAG": "x" if i % 2 else ""} for i in range(8)])
    table("policy_approved", [("CLAUSE_ID", T), ("TEXT", T)],
          [{"CLAUSE_ID": f"C-{i}", "TEXT": t} for i, t in enumerate(["Limits are reviewed yearly.", "Breaches are reported the same day.", "Exceptions need two approvers.", "Records are kept for five years."], 1)])
    table("policy_draft", [("CLAUSE_ID", T), ("TEXT", T)],
          [{"CLAUSE_ID": f"C-{i}", "TEXT": t} for i, t in enumerate(["Limits are reviewed twice a year.", "Breaches are reported the same day.", "Exceptions need two approvers.", "Records are kept for seven years."], 1)] +
          [{"CLAUSE_ID": "C-5", "TEXT": "Overrides are logged."}])
    table("model_reply", [("ANSWER", T), ("CONFIDENCE", N), ("BASIS", T)],
          [{"ANSWER": "Two limits were raised last week.", "CONFIDENCE": 0.82, "BASIS": "3 documents"}])
    table("answer_sources", [("ID", T), ("TITLE", T), ("ORIGIN", T), ("PASSAGE", T)],
          [{"ID": f"D-{i}", "TITLE": t, "ORIGIN": o, "PASSAGE": p} for i, (t, o, p) in enumerate([
              ("Limit change memo", "Risk committee", "The VaR limit moved to 12M."), ("Desk mandate", "Policy library", "Rates may run a 4.5M VaR."),
              ("Approval log", "Workflow", "Both changes were approved on 2026-11-20.")], 1)])
    table("pnl_explain", [("EFFECT", T), ("AMOUNT", N)],
          [{"EFFECT": a, "AMOUNT": b} for a, b in [("Opening value", 1000000.0), ("Rates", 120000.0), ("Spreads", -45000.0), ("FX", 30000.0), ("Carry", 15000.0), ("Unexplained", -5000.0)]])
    return {k: {"columns": c, "rows": rr} for k, (c, rr) in f.items()}


def main() -> int:
    fixtures = build()
    OUT.mkdir(exist_ok=True)
    stale = []
    for name, body in fixtures.items():
        text = json.dumps(body, indent=1, ensure_ascii=False) + "\n"
        path = OUT / f"{name}.json"
        if "--check" in sys.argv:
            if not path.is_file() or path.read_text(encoding="utf-8") != text:
                stale.append(name)
        else:
            path.write_text(text, encoding="utf-8")
    if "--check" in sys.argv:
        extra = sorted(p.stem for p in OUT.glob("*.json") if p.stem not in fixtures)
        if stale or extra:
            print(f"stale: {stale}, not generated: {extra}", file=sys.stderr)
            return 1
        print(f"{len(fixtures)} fixtures are current")
    else:
        print(f"wrote {len(fixtures)} fixtures into {OUT}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
