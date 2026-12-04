# Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
"""The mock bank's data: synthetic, deterministic by seed, never real. Fact rows at the finest grain (date x entity x desk x book for
VaR and P&L; trade for positions; counterparty for credit). Every figure the screens show is computed from these in views.py, on the
server; the browser only displays. Fictional bank, fictional counterparties."""
from __future__ import annotations

import math
import random
from datetime import date, timedelta
from functools import lru_cache

from .config import CONFIG

ENTITIES = [("NB Europe PLC", "EMEA"), ("NB Americas LLC", "AMER"), ("NB Asia Pte", "APAC")]
REGION_OF = {e: r for e, r in ENTITIES}
# desk -> (asset class, books, base 99% 1-day VaR of a book in USD, trader pool)
DESKS = {
    "Rates": ("Rates", ["GOVT-BONDS", "SWAPS-G10", "EXOTICS"], 4.2e6),
    "FX": ("FX", ["SPOT-G10", "FWD-EM", "OPTIONS-FX"], 2.6e6),
    "Credit": ("Credit", ["IG-CASH", "HY-CASH", "CDS-INDEX"], 3.1e6),
    "Equities": ("Equity", ["CASH-EQ", "DERIV-EQ", "CONVERTS"], 2.2e6),
    "Commodities": ("Commodity", ["POWER-GAS", "METALS"], 1.5e6),
    "Treasury": ("Funding", ["ALM-BANKING", "FUNDING"], 1.8e6),
}
ASSET_CLASSES = sorted({a for a, _, _ in DESKS.values()})
TRADERS = ["A. Rao", "B. Lindqvist", "C. Moreau", "D. Okafor", "E. Tanaka", "F. Alvarez", "G. Novak", "H. Brandt"]
PRODUCTS = {"Rates": ["Gilt", "Bund", "Treasury", "IRS", "Swaption", "Cap/Floor"], "FX": ["Spot", "Forward", "NDF", "FX Option"],
            "Credit": ["IG Bond", "HY Bond", "CDS", "CDX Index"], "Equities": ["Cash Equity", "Equity Option", "Convertible", "Total Return Swap"],
            "Commodities": ["Power Fwd", "Gas Swap", "Gold Fwd", "Copper Opt"], "Treasury": ["Repo", "Term Funding", "ALM Bond"]}
CCYS = ["USD", "EUR", "GBP", "JPY", "CHF", "CAD", "AUD", "SGD"]

# (name, rating, country, region, sector, base exposure USD m)
COUNTERPARTIES = [
    ("ACME Bank", "A-", "United States", "AMER", "Banks", 410), ("Rhine Landesbank", "A", "Germany", "EMEA", "Banks", 360),
    ("Albion Trust", "AA-", "United Kingdom", "EMEA", "Banks", 330), ("Tokai Securities", "A+", "Japan", "APAC", "Brokers", 300),
    ("Maple Pension Fund", "AAA", "Canada", "AMER", "Pension Funds", 280), ("Lombard Re", "AA", "Switzerland", "EMEA", "Insurance", 255),
    ("Sunda Energy", "BBB", "Singapore", "APAC", "Energy", 240), ("Meridian Clearing", "AA-", "United States", "AMER", "CCPs", 235),
    ("Cobalt Industries", "BBB-", "Germany", "EMEA", "Industrials", 205), ("Pacifica Insurance", "A", "Australia", "APAC", "Insurance", 190),
    ("Nordhavn Bank", "A+", "Denmark", "EMEA", "Banks", 180), ("Harbor Capital", "BBB+", "United States", "AMER", "Hedge Funds", 170),
    ("Orion Power", "BB+", "United Kingdom", "EMEA", "Energy", 150), ("Kestrel Asset Mgmt", "A-", "United Kingdom", "EMEA", "Asset Managers", 145),
    ("Lotus Holdings", "BBB", "Hong Kong", "APAC", "Corporates", 140), ("Iberia Utilities", "BBB+", "Spain", "EMEA", "Utilities", 130),
    ("Great Lakes Mutual", "A+", "United States", "AMER", "Insurance", 125), ("Vega Shipping", "BB", "Greece", "EMEA", "Industrials", 110),
    ("Andes Mining", "BB-", "Chile", "AMER", "Mining", 95), ("Kiwi Dairy Co-op", "A-", "New Zealand", "APAC", "Corporates", 80),
    ("Sakura Leasing", "A", "Japan", "APAC", "Leasing", 75), ("Fjord Shipping", "BBB-", "Norway", "EMEA", "Industrials", 70),
    ("Prairie Grain", "BBB", "Canada", "AMER", "Corporates", 62), ("Atlas Retail", "B+", "United Kingdom", "EMEA", "Retail", 48),
]
RATING_ORDER = ["AAA", "AA+", "AA", "AA-", "A+", "A", "A-", "BBB+", "BBB", "BBB-", "BB+", "BB", "BB-", "B+", "B"]
RATING_GROUP = lambda r: r.rstrip("+-")  # noqa: E731 - AA, A, BBB ...


def business_days(end: date, n: int) -> list[date]:
    out, d = [], end
    while len(out) < n:
        if d.weekday() < 5:
            out.append(d)
        d -= timedelta(days=1)
    return out[::-1]


def as_of() -> date:
    return date.fromisoformat(CONFIG["as_of"])


def combos() -> list[tuple[str, str, str, str]]:
    """(entity, desk, book, asset_class): each book is held by one or two legal entities."""
    out, i = [], 0
    for desk, (ac, books, _) in DESKS.items():
        for book in books:
            for k in ([i % 3, (i + 1) % 3] if i % 2 == 0 else [i % 3]):
                out.append((ENTITIES[k][0], desk, book, ac))
            i += 1
    return out


@lru_cache(maxsize=1)
def dates() -> list[str]:
    return [d.isoformat() for d in business_days(as_of(), 260)]


@lru_cache(maxsize=1)
def var_facts() -> list[dict]:
    """date x entity x desk x book: VaR 99% 1d, ES 97.5%, P&L, limit. A market-wide factor moves every desk; on the latest day the
    Rates desk's VaR jumps (a large new trade in EXOTICS and higher vol) and it loses money."""
    rng = random.Random(CONFIG["seed"])
    ds = dates()
    mkt = []
    x = 0.0
    for _ in ds:
        x = 0.93 * x + rng.gauss(0, 0.07)
        mkt.append(x)
    rows = []
    for ci, (ent, desk, book, ac) in enumerate(combos()):
        base = DESKS[desk][2] * (0.55 + 0.35 * ((ci * 7) % 5) / 4)
        limit = round(base * 1.55, -3)
        phase = rng.random() * 6
        own = 0.0
        for di, d in enumerate(ds):
            own = 0.9 * own + rng.gauss(0, 0.05)
            v = base * (1 + 0.16 * math.sin(di / 41 + phase) + mkt[di] + own)
            if desk == "Rates" and di == len(ds) - 1:
                v *= 1.42 if book == "EXOTICS" else 1.12
            elif desk == "Rates" and di == len(ds) - 2:
                v *= 0.97
            v = max(v, base * 0.4)
            sigma = v / 2.33
            pnl = rng.gauss(0.03 * sigma, sigma * 0.9)
            if desk == "Rates" and di == len(ds) - 1:
                pnl = -sigma * (2.1 if book == "EXOTICS" else 1.1)
            rows.append({"date": d, "entity": ent, "region": REGION_OF[ent], "desk": desk, "book": book, "asset_class": ac,
                         "var99": round(v), "es975": round(v * (1.22 + 0.04 * rng.random())), "pnl": round(pnl), "limit": limit})
    return rows


@lru_cache(maxsize=1)
def positions() -> list[dict]:
    """Trades of the latest date. component_var of the trades of one (entity, book) sums to that book's VaR on the latest date."""
    rng = random.Random(CONFIG["seed"] + 1)
    latest = dates()[-1]
    prev = dates()[-2]
    book_var = {(r["entity"], r["book"]): r["var99"] for r in var_facts() if r["date"] == latest}
    rows = []
    n = 0
    for ent, desk, book, ac in combos():
        for _ in range(rng.randint(10, 17)):
            n += 1
            prod = rng.choice(PRODUCTS[desk])
            notional = round(rng.lognormvariate(16.2, 0.9), -3)
            cp = rng.choice(COUNTERPARTIES)[0]
            rows.append({"trade_id": f"T{1000000 + n * 37}", "entity": ent, "desk": desk, "book": book, "asset_class": ac, "product": prod,
                         "counterparty": cp, "currency": rng.choice(CCYS), "notional": notional,
                         "mtm": round(notional * rng.gauss(0.004, 0.02)), "pnl_day": round(notional * rng.gauss(0, 0.0016)),
                         "sensitivity": round(notional * rng.uniform(0.00004, 0.0009)), "trader": rng.choice(TRADERS),
                         "trade_date": (as_of() - timedelta(days=rng.randint(1, 900))).isoformat(),
                         "maturity": (as_of() + timedelta(days=rng.randint(30, 3650))).isoformat(), "_w": rng.random() ** 2 + 0.05})
    big = [r for r in rows if r["desk"] == "Rates" and r["book"] == "EXOTICS"][:2]
    for r in big:                                    # the trades behind the jump: booked in the last two days, large
        r["trade_date"] = prev
        r["notional"] = round(r["notional"] * 6, -3)
        r["product"] = "Swaption"
        r["_w"] = 9.0
        r["new"] = True
    tot: dict = {}
    for r in rows:
        tot[(r["entity"], r["book"])] = tot.get((r["entity"], r["book"]), 0) + r["_w"]
    for r in rows:
        bv = book_var.get((r["entity"], r["book"]), 0)
        r["component_var"] = round(bv * r["_w"] / tot[(r["entity"], r["book"])])
        r["standalone_var"] = round(r["component_var"] * (1.4 + 0.5 * rng.random()))
        r.setdefault("new", False)
        r.pop("_w")
    return rows


@lru_cache(maxsize=1)
def counterparties() -> list[dict]:
    rng = random.Random(CONFIG["seed"] + 2)
    out = []
    for name, rating, country, region, sector, base in COUNTERPARTIES:
        exp = base * 1e6 * rng.uniform(0.85, 1.15)
        pfe = exp * rng.uniform(1.6, 2.6)
        coll = exp * rng.uniform(0.2, 0.7)
        limit = pfe * rng.uniform(1.1, 1.7)
        out.append({"counterparty": name, "rating": rating, "rating_group": RATING_GROUP(rating), "country": country, "region": region,
                    "sector": sector, "exposure": round(exp, -3), "pfe": round(pfe, -3), "collateral": round(coll, -3),
                    "net_exposure": round(exp - coll, -3), "limit": round(limit, -3), "netting_sets": rng.randint(1, 6),
                    "trades": rng.randint(12, 260)})
    return out


def pfe_profile(name: str) -> list[dict]:
    """Expected and potential future exposure of one counterparty by month for five years (a hump, then run-off)."""
    cp = next((c for c in counterparties() if c["counterparty"] == name), counterparties()[0])
    rng = random.Random(hash_text(name))
    out = []
    for m in range(0, 61, 3):
        shape = math.sin(math.pi * min(m, 60) / 66) ** 0.8 + 0.08
        ee = cp["exposure"] * (0.55 + 0.7 * shape) * rng.uniform(0.96, 1.04)
        out.append({"date": (as_of() + timedelta(days=30 * m)).isoformat(), "expected": round(ee, -3), "potential": round(ee * 1.9, -3)})
    return out


def hash_text(s: str) -> int:
    h = 0
    for ch in s:
        h = (h * 131 + ord(ch)) % 1000003
    return h + CONFIG["seed"]
