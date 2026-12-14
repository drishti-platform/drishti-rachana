# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The hand fixtures, the hard tasks and the endings of the Sutra test set: counts per category, the recipes, the questions' independence."""
import glob
import json
import re
import subprocess
import sys
from collections import Counter
from pathlib import Path

EVAL = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(EVAL))
sys.path.insert(0, str(EVAL / "gen"))
import make_fragment_tasks as mf  # noqa: E402
import taskset as ts  # noqa: E402

TASKS = {t["id"]: t for t in ts.load_tasks()}
HARD = {i: t for i, t in TASKS.items() if t["kind"] == "hard"}
ENDING = {i: t for i, t in TASKS.items() if t["kind"] == "ending"}
HAND = ["limit_use_gaps", "pnl_by_book_gaps", "exposure_gaps", "retail_sales_gaps", "wide_positions", "fleet_described", "revenue_months_text", "pnl_two", "var_two",
        "exposure_two", "revenue_two", "pnl_by_book_close", "var_by_desk_official", "limit_use_intraday", "exposure_by_cpty_eod"]
# Recipes that cannot be built as written (their reasons are in the lane report): the seeds' own assertions or panel ids clash, or a null value drops a bar.
NOT_BUILT = {"hd-two-05", "hd-two-07", "hd-awk-02"}
PAIRS = {"hd-two-01": ("var-by-desk-ranked", "firm-var-tiles"), "hd-two-02": ("limit-use-table", "var-by-desk-ranked"),
         "hd-two-03": ("exposure-concentration", "xva-by-counterparty"), "hd-two-04": ("pnl-history", "pnl-by-book"),
         "hd-two-05": ("backtest-verdict", "firm-var-tiles"), "hd-two-06": ("trade-list", "exposure-concentration"),
         "hd-two-07": ("next-cashflows", "open-margin-calls"), "hd-two-08": ("positions-with-share", "var-contributors"),
         "hd-two-09": ("fund-vs-benchmark", "asset-mix"), "hd-two-10": ("sales-table-with-totals", "revenue-trend"),
         "hd-two-11": ("scheduled-jobs", "service-health"), "hd-two-12": ("headcount-split", "budget-spent"),
         "hd-two-13": ("sample-quality", "gene-expression-grid"), "hd-two-14": ("stress-worst-first", "scenario-by-book")}


def test_hand_fixtures_are_current_and_complete():
    out = subprocess.run([sys.executable, str(EVAL / "gen" / "make_hand_fixtures.py"), "--check"], capture_output=True, text=True)
    assert out.returncode == 0, out.stdout
    ids = [json.loads(x)["id"] for x in (EVAL / "fixtures" / "hand.jsonl").read_text(encoding="utf-8").splitlines()]
    assert ids == [f"hand:{n}" for n in HAND]
    assert all(t["fixture"] in ts._jsonl_fixtures("hand.jsonl") or not t["fixture"].startswith("hand:") for t in ENDING.values() for t in t["tables"])


def test_hard_tasks_per_category_and_ids():
    want = {"two-tables": {f"hd-two-{i:02d}" for i in range(1, 15)}, "sort-filter": {f"hd-sf-{i:02d}" for i in range(1, 15)},
            "confusable": {f"hd-conf-{i:02d}" for i in range(1, 15)}, "awkward": {f"hd-awk-{i:02d}" for i in range(1, 15)}}
    got = {c: {i for i, t in HARD.items() if t["category"] == c} for c in want}
    assert {c: want[c] - got[c] for c in want} == {c: (want[c] & NOT_BUILT) for c in want}
    assert {c: got[c] - want[c] for c in want} == {c: set() for c in want}


def test_two_table_tasks_are_the_two_seeds_concatenated():
    for i, (a, b) in PAIRS.items():
        if i in HARD:
            assert HARD[i]["accepted"] == [TASKS[a]["accepted"][0] + TASKS[b]["accepted"][0]] and {"panels": {"min": 2}} in HARD[i]["expect"], i


def test_sort_filter_golds_follow_the_template():
    pat = re.compile(r'- \{ use: core/ranked-bars@1, with: \{ rows: \{ from: "take\(sort\(\$\.\w+(\[\?@\.\w+ (==|<) [^\]]+\])?, @\.\w+, (true|false)\), 3\)", '
                     r'columns: \{ label: \w+, value: \w+ \} \}, title: [\w ]+, fmt: amount0 \} \}\n')
    for i, t in HARD.items():
        if t["category"] == "sort-filter":
            assert pat.fullmatch(t["accepted"][0]), i
            assert (len(t["mock"]["attempts"]) == 2) == (i <= "hd-sf-04"), i
    assert "_X" in HARD["hd-sf-01"]["mock"]["attempts"][0] and HARD["hd-sf-01"]["mock"]["attempts"][1] == HARD["hd-sf-01"]["accepted"][0]


def test_confusable_tasks_carry_their_fragment_and_no_fragment_task_uses_a_reserved_example():
    reserved = {f"libraries/{r.split('/')[0]}/examples/{r.split('/')[1]}-full.sutra.yaml" for r in mf.RESERVED}
    assert not any((t.get("source") or {}).get("example") in reserved for t in TASKS.values() if t["kind"] == "fragment")
    for t in HARD.values():
        if t["category"] == "confusable":
            assert t["source"]["fragment"] in t["accepted"][0].replace('"use": "', "use: ").replace('"', "") or t["source"]["fragment"].split("@")[0] in t["accepted"][0], t["id"]
    for r in mf.RESERVED:
        i = {"liquidity/liquidity-gap-ladder": "01", "treasury/repricing-gap-ladder": "02", "regulatory/capital-requirement-waterfall": "03",
             "regulatory/rwa-movement-waterfall": "04", "regulatory/limit-breach-list": "05", "liquidity/liquidity-ratio-tiles": "06", "regulatory/capital-ratio-tiles": "07",
             "finance/var-histogram": "08", "finance/exposure-profile": "09", "finance/cashflow-ladder": "10", "finance/backtest-traffic-light": "13", "finance/var-path": "14"}[r]
        assert HARD[f"hd-conf-{i}"]["source"]["fragment"].startswith(r + "@")


def test_endings_per_category_marks_and_words():
    assert Counter(t["category"] for t in ENDING.values()) == {"q-col": 8, "q-table": 8, "d-missing": 8, "d-nonadditive": 6, "d-notview": 6, "d-masked": 4}
    marks = {t["category"]: [(x["name"], x["marks"]) for x in t["tables"] if x.get("marks")] for t in ENDING.values()}
    assert marks["d-nonadditive"] and marks["d-masked"] and not marks["q-col"]
    for t in ENDING.values():
        want = "ASK:" if t["category"].startswith("q-") else "DECLINED:"
        assert t["mock"]["words"].startswith(want) and t["accepted"] == [] and t["expect"] == [{"outcome": t["mock"]["ending"]}], t["id"]
        assert t["mock"]["ending"] == ("question" if want == "ASK:" else "declined")
        if t["category"] == "d-nonadditive":
            assert any(m == {"additive": False} for x in t["tables"] for m in (x.get("marks") or {}).values()), t["id"]
        if t["category"] == "d-masked":
            assert any(m == {"masked": True} for x in t["tables"] for m in (x.get("marks") or {}).values()), t["id"]
        if t["category"] == "q-table":
            assert len(t["tables"]) == 2


def words(s):
    return re.sub(r"[^a-z0-9 ]", " ", s.lower()).split()


def windows(ws, n=6):
    return {tuple(ws[i:i + n]) for i in range(len(ws) - n + 1)}


def test_no_six_words_of_a_hard_or_ending_question_appear_elsewhere():
    others = {i: windows(words(t["question"])) for i, t in TASKS.items()}
    external = []
    for f in glob.glob(str(EVAL / "search" / "*.jsonl")):
        external += [windows(words(json.loads(x)["question"])) for x in open(f, encoding="utf-8") if x.strip()]
    for f in glob.glob(str(EVAL / "passage" / "*.json")):
        external.append(windows(words(open(f, encoding="utf-8").read())))
    for i, t in {**HARD, **ENDING}.items():
        mine = others[i]
        cols = {c["name"] for x in t["tables"] for c in ts.load_fixture(x["fixture"])["columns"]}
        assert len(t["question"]) <= 200 and not (set(re.findall(r"[A-Z][A-Z0-9_]{2,}", t["question"])) & cols), i
        assert not any(mine & o for j, o in others.items() if j != i), i
        assert not any(mine & o for o in external), i
