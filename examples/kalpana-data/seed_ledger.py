#!/usr/bin/env python3
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The first-hour guide's own database (docs/KALPANA_FIRST_HOUR.md): a small SQLite ledger of open positions, synthetic and fictional
(desks, clients and figures are made up). Standard library only.

    python seed_ledger.py                  # writes ledger.db beside this file (replaces it)
    python seed_ledger.py --out /path/ledger.db
"""
from __future__ import annotations

import argparse
import sqlite3
from pathlib import Path

POSITIONS = [
    # POSITION_ID, DESK, BOOK, INSTRUMENT, CLIENT_NAME, NOTIONAL, CURRENCY, AS_OF
    (1001, "RATES", "RATES-NY-1", "UST 10Y", "Harbor Mutual", "25000000.00", "USD", "2026-12-28"),
    (1002, "RATES", "RATES-NY-1", "UST 2Y", "Pine Street Pension", "40000000.00", "USD", "2026-12-28"),
    (1003, "RATES", "RATES-LDN-2", "Gilt 2034", "Elm Capital", "12500000.00", "GBP", "2026-12-28"),
    (1004, "FX", "FX-SPOT-1", "EURUSD", "Harbor Mutual", "8000000.00", "EUR", "2026-12-28"),
    (1005, "FX", "FX-FWD-1", "USDJPY 3M", "Cedar Trading", "15000000.00", "USD", "2026-12-28"),
    (1006, "FX", "FX-SPOT-1", "GBPUSD", "Elm Capital", "6000000.00", "GBP", "2026-12-28"),
    (1007, "CREDIT", "CRD-IG-1", "ACME 5Y CDS", "Pine Street Pension", "10000000.00", "USD", "2026-12-28"),
    (1008, "CREDIT", "CRD-HY-1", "ZETA 2031", "Cedar Trading", "4500000.50", "USD", "2026-12-28"),
    (1009, "CREDIT", "CRD-IG-1", "BOLT 3Y CDS", "Harbor Mutual", "7250000.25", "USD", "2026-12-28"),
    (1010, "RATES", "RATES-NY-1", "SOFR 5Y swap", "Cedar Trading", "50000000.00", "USD", "2026-12-28"),
]


def seed(out: Path) -> Path:
    if out.exists():
        out.unlink()
    con = sqlite3.connect(out)
    con.execute("CREATE TABLE POSITIONS (POSITION_ID INTEGER PRIMARY KEY, DESK TEXT NOT NULL, BOOK TEXT NOT NULL, INSTRUMENT TEXT NOT NULL, "
                "CLIENT_NAME TEXT, NOTIONAL DECIMAL(18,2), CURRENCY TEXT, AS_OF DATE)")
    con.executemany("INSERT INTO POSITIONS VALUES (?, ?, ?, ?, ?, ?, ?, ?)", POSITIONS)
    con.execute("CREATE VIEW DESK_TOTALS AS SELECT DESK, COUNT(*) AS POSITIONS, SUM(NOTIONAL) AS NOTIONAL FROM POSITIONS GROUP BY DESK")
    con.commit()
    con.close()
    return out


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--out", default=str(Path(__file__).resolve().parent / "ledger.db"))
    a = ap.parse_args()
    out = seed(Path(a.out))
    print(f"wrote {out.name}: {len(POSITIONS)} positions on 3 desks")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
