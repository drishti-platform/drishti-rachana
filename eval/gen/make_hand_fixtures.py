#!/usr/bin/env python3
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The 15 hand tables of the Sutra test set (AI_GENUI 6.2): the tables of eval/fixtures/*.json with gaps, extra columns, descriptions, two
measures of one name, or a second copy, written to eval/fixtures/hand.jsonl. Seeded: the same bytes every time.

    python3 eval/gen/make_hand_fixtures.py --write
    python3 eval/gen/make_hand_fixtures.py --check"""
from __future__ import annotations

import argparse
import json
import math
import random
import sys
from pathlib import Path

EVAL = Path(__file__).resolve().parent.parent
SEED = 20261217
TARGET = EVAL / "fixtures" / "hand.jsonl"
CYCLE = {"BOOK": ["Rates-1", "Credit-IG", "FX-G10"], "DESK": ["Rates", "Credit", "FX"], "TRADER": ["T. Ames", "R. Bell", "K. Cho"]}


def src(name: str) -> dict:
    return json.loads((EVAL / "fixtures" / f"{name}.json").read_text(encoding="utf-8"))


def table(columns: list, rows: list) -> dict:
    return {"columns": columns, "rows": rows}


def gaps(name: str, col: str, at: list) -> dict:
    d = src(name)
    return table(d["columns"], [dict(r, **{col: None}) if i in at else dict(r) for i, r in enumerate(d["rows"])])


def build() -> dict:
    rng = random.Random(SEED)                                                  # one generator; draws in table order, row order, column order
    out: dict = {}
    out["limit_use_gaps"] = gaps("limit_use", "USED_USD", [1, 4])
    out["pnl_by_book_gaps"] = gaps("pnl_by_book", "PNL_USD", [2, 5])
    out["exposure_gaps"] = gaps("exposure_by_cpty", "EXPOSURE_USD", [3, 7])
    out["retail_sales_gaps"] = gaps("retail_sales", "REVENUE", [0, 6])
    p = src("positions")
    extra = [("DELTA", -5e5, 5e5), ("GAMMA", -2e4, 2e4), ("VEGA", -3e4, 3e4), ("THETA", -5e3, 0), ("RHO", -1e4, 1e4), ("DV01", -2e4, 2e4), ("CS01", -1e4, 1e4)]
    rows = []
    for i, r in enumerate(p["rows"]):
        n = dict(r)
        for c, lo, hi in extra:
            n[c] = float(round(rng.uniform(lo, hi), 0))
        n["NOTIONAL"], n["CCY"] = r["QUANTITY"] * r["PRICE"], "USD"
        for c, vals in CYCLE.items():
            n[c] = vals[i % 3]
        rows.append(n)
    num = lambda *names: [{"name": c, "type": "number"} for c in names]                                # noqa: E731
    txt = lambda *names: [{"name": c, "type": "text"} for c in names]                                  # noqa: E731
    out["wide_positions"] = table(p["columns"] + num(*[e[0] for e in extra], "NOTIONAL") + txt("CCY", "BOOK", "DESK", "TRADER"), rows)
    f = src("fleet_stats")
    docs = {"METRIC_1": "kilometres driven this month", "METRIC_2": "litres of fuel used this month"}
    out["fleet_described"] = table([dict(c, doc=docs[c["name"]]) if c["name"] in docs else c for c in f["columns"]], f["rows"])
    m = src("monthly_revenue")
    out["revenue_months_text"] = table([{"name": "MONTH", "type": "text"}] + m["columns"][1:], [dict(r, MONTH=r["MONTH"][:7]) for r in reversed(m["rows"])])
    b = src("pnl_by_book")
    out["pnl_two"] = table(txt("BOOK") + num("PNL_CLEAN_USD", "PNL_DIRTY_USD"),
                           [{"BOOK": r["BOOK"], "PNL_CLEAN_USD": r["PNL_USD"], "PNL_DIRTY_USD": float(round(r["PNL_USD"] + rng.uniform(-2e4, 2e4), -2))} for r in b["rows"]])
    v = src("var_by_desk")
    out["var_two"] = table(txt("DESK") + num("VAR_99_1D", "VAR_99_10D"),
                           [{"DESK": r["DESK"], "VAR_99_1D": r["VAR_99"], "VAR_99_10D": float(round(r["VAR_99"] * math.sqrt(10), -3))} for r in v["rows"]])
    e = src("exposure_by_cpty")
    out["exposure_two"] = table(txt("COUNTERPARTY") + num("EXPOSURE_GROSS_USD", "EXPOSURE_NET_USD"),
                                [{"COUNTERPARTY": r["COUNTERPARTY"], "EXPOSURE_GROSS_USD": r["EXPOSURE_USD"],
                                  "EXPOSURE_NET_USD": float(round(r["EXPOSURE_USD"] * rng.uniform(0.4, 0.8), -4))} for r in e["rows"]])
    s = src("retail_sales")
    totals: dict = {}
    for r in s["rows"]:
        totals[r["REGION"]] = totals.get(r["REGION"], 0) + r["REVENUE"]
    out["revenue_two"] = table(txt("REGION") + num("REVENUE_USD", "REVENUE_EUR"),
                               [{"REGION": k, "REVENUE_USD": t, "REVENUE_EUR": float(round(t * 0.92, 0))} for k, t in totals.items()])
    out["pnl_by_book_close"] = src("pnl_by_book")
    out["var_by_desk_official"] = src("var_by_desk")
    li = src("limit_use")
    out["limit_use_intraday"] = table(li["columns"], [dict(r, USED_USD=float(round(r["USED_USD"] * 1.03, -3))) for r in li["rows"]])
    out["exposure_by_cpty_eod"] = src("exposure_by_cpty")
    return out


def text() -> str:
    return "".join(json.dumps({"id": f"hand:{k}", "columns": v["columns"], "rows": v["rows"]}, ensure_ascii=False, sort_keys=True) + "\n" for k, v in build().items())


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    g = ap.add_mutually_exclusive_group(required=True)
    g.add_argument("--write", action="store_true")
    g.add_argument("--check", action="store_true")
    a = ap.parse_args(argv)
    want = text()
    if a.write:
        TARGET.write_text(want, encoding="utf-8")
        return 0
    ok = TARGET.is_file() and TARGET.read_text(encoding="utf-8") == want
    print("ok" if ok else "eval/fixtures/hand.jsonl differs: run make_hand_fixtures.py --write")
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
