# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The scores (eval/scores.py): figures as written, data equality (D), the zero bars, the blocks and the one score line."""
import json
import sys
from pathlib import Path

EVAL = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(EVAL))
import scores as sc  # noqa: E402
import taskset as ts  # noqa: E402


def test_figures_as_written_are_one_number():
    n = [sc.norm_num(sc.parse_num(x)) for x in ("1,250,000", "1250000.00", "1.25M", "$1.25m")]
    assert len(set(n)) == 1 and n[0] == 1250000.0
    assert sc.parse_num("(400)") == -400 and sc.parse_num("−3%") == -3 and sc.parse_num("Alpha") is None and sc.parse_num("2bn") == 2e9
    assert sc.norm_num(sc.parse_num("12.5")) != sc.norm_num(sc.parse_num("13"))


def bars(*pairs):
    return {"kind": "hbar", "data": {"bars": [{"label": l, "value": v} for l, v in pairs]}}


def table(*pairs):
    return {"kind": "table", "data": {"rows": [{"cells": [{"text": l}, {"text": t}]} for l, t in pairs]}}


def test_data_equality():
    acc = {"panels": [bars(("Alpha", 1250000.0), ("Beta", -400.0))]}
    same_as_table = {"panels": [table(("beta", "−400"), ("Alpha", "1,250,000"))]}
    assert sc.data_equal(same_as_table, [acc])                                            # kinds and order are not compared
    assert sc.data_equal({"panels": acc["panels"] + [bars(("x", 1.0))]}, [acc])           # an extra candidate panel is fine
    assert not sc.data_equal({"panels": []}, [acc]) and not sc.data_equal(None, [acc])
    other = {"panels": [bars(("Gamma", 5.0))]}
    assert sc.data_equal({"panels": other["panels"]}, [acc, other])                       # a second accepted answer can match
    two = {"panels": [bars(("A", 1.0)), bars(("B", 2.0))]}
    assert sc.data_equal({"panels": [bars(("B", 2.0)), bars(("A", 1.0))]}, [two])         # panel order does not matter
    assert not sc.data_equal({"panels": [bars(("A", 1.0))]}, [two])                       # a missing accepted panel is not fine
    gaps = {"panels": [bars(("A", None), ("B", 2.0), ("C", None))]}                       # items without a value sort with the rest
    assert sc.data_equal(gaps, [gaps])
    metric = {"kind": "metric", "data": {"value": {"text": "8,377,000"}}}
    assert sc.data_equal({"panels": [metric]}, [{"panels": [{"kind": "metric", "data": {"value": {"text": "8.377m"}}}]}])


TASK = {"id": "t", "tables": [{"name": "var_by_desk", "fixture": "var_by_desk"}]}


class Entry:
    def __init__(self, params):
        self.params = params


def find(ref):
    return Entry({"rows": {"type": "table"}, "title": {"type": "text"}}) if ref.startswith("core/ranked-bars") else None


def sutra(panels):
    return "rachana: 1.8\npanels:\n" + "".join("  " + ln + "\n" for ln in panels.splitlines())


def test_the_zero_bars():
    ok = sutra('- { use: core/ranked-bars@1, with: { rows: { from: "sort($.var_by_desk, @.VAR_99, true)", columns: { label: DESK, value: VAR_99 } } } }')
    assert sc.bars_of(ok, TASK, find) == {"outside_offer": [], "rows_written": []}
    lit = sutra("- { use: core/ranked-bars@1, with: { rows: [ { label: A, value: 1 } ] } }")
    assert sc.bars_of(lit, TASK, find)["rows_written"] == ["0.rows"]
    nofrom = sutra("- { use: core/ranked-bars@1, with: { rows: { columns: { label: DESK } } } }")
    assert sc.bars_of(nofrom, TASK, find)["rows_written"] == ["0.rows"]
    hand = sutra("- { kind: table, rows: [ [a, 1] ] }")
    assert sc.bars_of(hand, TASK, find)["rows_written"] == ["0.rows"]
    out = sutra('- { use: core/ranked-bars@1, with: { rows: { from: "$.other", columns: { label: DESK, value: NOPE } } } }')
    assert "$other" in sc.bars_of(out, TASK, find)["outside_offer"]
    col = sutra('- { use: core/ranked-bars@1, with: { rows: { from: "$.var_by_desk", columns: { label: DESK, value: NOPE } } } }')
    assert sc.bars_of(col, TASK, find)["outside_offer"] == ["var_by_desk.NOPE"]


def rec(i, outcome="board", c1=True, m=True, d=True, bars=None, rounds=1, secs=0.0, tin=0, tout=10):
    return {"id": i, "outcome": outcome, "attempts": [{"ok": c1}] if outcome != "declined" else [], "m": m, "d": d, "bars": bars or {}, "sutra": None,
            "t": {"rounds": rounds, "tokens_in": tin, "tokens_out": tout, "seconds": secs}}


def tk(i, kind="fragment", ending=None, **kw):
    t = {"id": i, "kind": kind, "category": "c", "accepted": [] if ending else ["- { use: core/note@1 }\n"], "expect": [{"outcome": ending}] if ending else [{"panels": 1}]}
    t.update(kw)
    return t


def test_score_block_by_hand():
    tasks = [tk("a1"), tk("a2"), tk("a3"), tk("a4"), tk("e1", ending="question"), tk("e2", ending="declined"), tk("e3", ending="declined"), tk("a5")]
    recs = [rec("a1", secs=1.0, rounds=1, tin=100, tout=10), rec("a2", c1=False, secs=3.0, rounds=2, tin=300, tout=30),
            rec("a3", outcome="fallback", c1=False, m=False, d=False), rec("a4", d=False, bars={"rows_written": ["0.rows"]}, m=False, secs=9.0),
            rec("e1", outcome="question", m=True, d=None), rec("e2", outcome="board", m=False, d=None), rec("e3", outcome="question", m=False, d=None),
            rec("a5", outcome="declined", m=False, d=False)]
    b = sc.score_block(recs, tasks)
    assert (b["n"], b["answerable"], b["endings"]) == (8, 5, 3)
    assert b["C1"] == round(2 / 5, 3) and b["C3"] == round(3 / 5, 3) and b["M"] == round(2 / 5, 3) and b["D"] == round(2 / 5, 3)   # a1, a2 / a1, a2
    assert b["Q"] == round(1 / 3, 3) and b["worst"] == 1 and b["over_endings"] == 1
    assert b["bars_broken"] == 1 and b["zero_bars"] is False
    assert b["T"] == {"rounds_mean": 1.5, "tokens_in_mean": 200.0, "tokens_out_mean": 20.0, "seconds_p50": 1.0, "seconds_p95": 3.0}
    assert sc.score_block([], [])["C1"] is None


def test_score_line_is_stable_and_counts_the_set():
    tasks = [dict(tk("a1"), heldout=True), tk("a2", kind="hard"), tk("e1", kind="ending", ending="declined")]
    recs = [rec("a1"), rec("a2"), rec("e1", outcome="declined", d=None)]
    h = lambda t: t["id"] * 8                                   # noqa: E731
    a = sc.score_line(recs, tasks, "mock", "2026-12-14", None, h)
    b = sc.score_line(recs, tasks, "mock", "2026-12-14", None, h)
    assert json.dumps(a, sort_keys=True) == json.dumps(b, sort_keys=True)
    assert a["set"]["by_kind"] == {"fragment": 1, "hard": 1, "ending": 1} and a["set"]["heldout"] == 1 and a["format"] == 1
    assert a["scores"]["heldout"]["n"] == 1 and a["scores"]["open"]["n"] == 2 and a["model"]["name"] == "mock" and a["machine"]["gpu"] is None
    assert set(a["by_kind"]) == {"seed", "fragment", "hard", "ending"}


def test_reads_see_binds_filters_and_sorts():
    table_sutra = ('rachana: 1.8\npanels:\n  - { use: core/data-table@1, with: { rows: "$.pos", columns: [ { label: Name, bind: "@.NAME" }, '
                   '{ label: Delta, bind: "@.DELTA", fmt: amount0 } ] } }\n')
    assert sc.reads_of(table_sutra) == {"pos.NAME", "pos.DELTA"}
    filtered = ('rachana: 1.8\npanels:\n  - { use: core/data-table@1, with: { rows: "sort($.pos[?@.BOOK == \'A\'], @.DELTA, true)", '
                'columns: [ { label: Name, bind: "@.NAME" } ] } }\n')
    assert sc.reads_of(filtered) == {"pos.NAME", "pos.BOOK", "pos.DELTA"}
    bars_sutra = ('rachana: 1.8\npanels:\n  - { use: core/ranked-bars@1, with: { rows: { from: "take(sort($.pos[?@.BOOK == \'A\'], @.DELTA, true), 3)", '
                  'columns: { label: NAME, value: DELTA } } } }\n')
    assert sc.reads_of(bars_sutra) == {"pos.NAME", "pos.DELTA", "pos.BOOK"}
    two = ('rachana: 1.8\npanels:\n  - { use: core/data-table@1, with: { rows: "$.a", other: "$.b", columns: [ { label: X, bind: "@.X" } ] } }\n')
    assert sc.reads_of(two) == set()                                                      # two tables named: a bind belongs to neither
    mapped = ('rachana: 1.8\npanels:\n  - { use: finance/trade-blotter@1, with: { rows: { from: "$.t", columns: { id: TRADE_ID, notl: NOTL } }, '
              'columns: [ { label: Trade, bind: "@.id" }, { label: Notional, bind: "@.notl" } ] } }\n')
    assert sc.reads_of(mapped) == {"t.TRADE_ID", "t.NOTL"}                                 # a bind names a mapped key, never a column of the table
