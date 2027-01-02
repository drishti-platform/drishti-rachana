#!/usr/bin/env python3
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The fragment tasks of the Sutra test set (AI_GENUI 6.2): one candidate per library example, kept or dropped, drawn to exactly 240, less the examples whose gold is a page state.

    python3 eval/gen/make_fragment_tasks.py --write [--eval-dir DIR]   # compiles and builds the views (needs Node); writes the files below
    python3 eval/gen/make_fragment_tasks.py --check                    # pure Python, no Node: re-derives everything but ``expect`` and the keep decisions
    python3 eval/gen/make_fragment_tasks.py --emit-briefs DIR          # one <lib>.jsonl per library: the inputs of the question writer
    python3 eval/gen/make_fragment_tasks.py --lint-questions           # the rules a question must meet

Inputs: ``libraries/*/examples/*.sutra.yaml`` and the fragment files; ``eval/gen/fragment_questions.jsonl`` (the questions, one line per task);
the current ``fragments.jsonl`` (only to keep ``heldout`` flags). Outputs: ``eval/fixtures/examples.jsonl`` (a table per line, for every kept
candidate), ``eval/gen/fragment_drops.jsonl`` (a line per dropped candidate), ``eval/tasks/fragments.jsonl`` (the tasks, written once the
questions are complete: until the questions file exists only the first two are written and checked)."""
from __future__ import annotations

import argparse
import datetime
import json
import random
import re
import sys
from pathlib import Path
from typing import Any, Optional

import yaml

HERE = Path(__file__).resolve().parent
EVAL = HERE.parent
ROOT = EVAL.parent
sys.path.insert(0, str(EVAL))

import scores  # noqa: E402
import taskset  # noqa: E402

SEED_FRAGMENTS = 20261214
TOTAL = 240
RESERVED = ["liquidity/liquidity-gap-ladder", "treasury/repricing-gap-ladder", "regulatory/capital-requirement-waterfall",
            "regulatory/rwa-movement-waterfall", "regulatory/limit-breach-list", "liquidity/liquidity-ratio-tiles", "regulatory/capital-ratio-tiles",
            "finance/var-histogram", "finance/exposure-profile", "finance/cashflow-ladder", "finance/backtest-traffic-light", "finance/var-path"]
#: fragments written after the test set was drawn: their examples are not candidates, so the 239 tasks, the held-out draw and the
#: recorded run stay as they are until the set is drawn again as a whole (which needs a question per new task and a new recording)
AFTER_THE_DRAW = ("ops/sla-figure", "ops/throughput-chart", "ops/log-tail", "ops/capacity-bars", "ops/lineage-graph", "ops/checklist",
                  "ai/explanation-tree", "ai/feedback-bar", "ai/generated-frame")
PAGE_STATE = "page-state-example"
PURE_REASONS = ("no-data", "lake-table", "nested-value")
PLACEHOLDER = "Show the view this example makes of its data."
FORBIDDEN = ("fragment", "panel", "sutra", "widget")
#: the parameters that only dress an answer: their literals are neither asserted as text nor required in the question (one constant)
PRESENTATION = re.compile(r"title|fmt|bins|unit|label|.+-fmt|.+-label")
NUMBER_WORDS = {w: i for i, w in enumerate("zero one two three four five six seven eight nine ten eleven twelve".split())}
MONTHS = {m: i for i, m in enumerate("january february march april may june july august september october november december".split(), 1)}
ISO_DATE = re.compile(r"\d{4}-\d{2}-\d{2}")
ISO_DATETIME = re.compile(r"\d{4}-\d{2}-\d{2}T")


def dump(obj: Any) -> str:
    return json.dumps(obj, ensure_ascii=False, sort_keys=True, default=str) + "\n"


def read_lines(path: Path) -> list:
    return [json.loads(x) for x in path.read_text(encoding="utf-8").splitlines() if x.strip()] if path.is_file() else []


# ---- candidates (pure Python) ----------------------------------------------------------------------------------------------------
def column_type(values: list) -> str:
    v = [x for x in values if x is not None]
    if not v:
        return "text"
    if all(isinstance(x, bool) for x in v):
        return "boolean"
    if all(isinstance(x, (int, float)) and not isinstance(x, bool) for x in v):
        return "number"
    if all(isinstance(x, datetime.date) and not isinstance(x, datetime.datetime) or (isinstance(x, str) and ISO_DATE.fullmatch(x)) for x in v):
        return "date"
    if all(isinstance(x, str) and ISO_DATETIME.match(x) for x in v):
        return "datetime"
    return "text"


def plain(v: Any) -> Any:
    return v.isoformat() if isinstance(v, datetime.date) else v


def table_of(entry: dict) -> tuple[list, bool]:
    rows = entry["rows"] if "rows" in entry else [entry["record"]]
    return [{k: plain(v) for k, v in r.items()} for r in rows], "rows" not in entry


def candidates(root: Path = ROOT, reserved: bool = False) -> list[dict]:
    """One candidate per example. The reserved -full examples (the hard confusable tasks' gold) are left out unless ``reserved`` (then flagged)."""
    out = []
    for f in sorted((root / "libraries").glob("*/examples/*.sutra.yaml")):
        lib, stem = f.parts[-3], f.name[: -len(".sutra.yaml")]
        full = stem.endswith("-full")
        if f"{lib}/{stem[:-5] if full else stem}" in AFTER_THE_DRAW:
            continue
        held = full and f"{lib}/{stem[:-5]}" in RESERVED
        if held and not reserved:
            continue
        doc = yaml.safe_load(f.read_text(encoding="utf-8")) or {}
        uses = [p for p in doc.get("panels", []) if isinstance(p, dict) and p.get("use")]
        c = {"id": f"fx-{lib}-{stem}", "lib": lib, "stem": stem, "full": full, "example": f"libraries/{lib}/examples/{f.name}",
             "fragment": str(uses[0]["use"]) if uses else "", "tables": {}, "pure_drop": None, "reserved": held,
             "sibling": stem[:-5] if full else f"{stem}-full", "page_state": any(str(p["use"]).startswith("core/page-state") for p in uses),
             "gold": "".join("- " + json.dumps({"use": p["use"], "with": p.get("with") or {}}, ensure_ascii=False, default=plain) + "\n" for p in uses)}
        data = doc.get("data") or {}
        if not data:
            c["pure_drop"] = "no-data"
        elif any("table" in e for e in data.values() if isinstance(e, dict)):
            c["pure_drop"] = "lake-table"
        else:
            for name, e in data.items():
                rows, rec = table_of(e)
                if any(isinstance(v, (dict, list)) for r in rows for v in r.values()):
                    c["pure_drop"] = "nested-value"
                cols = list(dict.fromkeys(k for r in rows for k in r))
                c["tables"][name] = {"record": rec, "rows": rows, "columns": [{"name": k, "type": column_type([r.get(k) for r in rows])} for k in cols]}
        if not uses and not c["pure_drop"]:
            c["pure_drop"] = "no-data"
        out.append(c)
    return out


def fixture_lines(c: dict) -> list[dict]:
    return [{"id": f"ex:{c['lib']}/{c['stem']}#{n}", "columns": t["columns"], "rows": t["rows"]} for n, t in c["tables"].items()]


def fixtures_text(cands: list[dict]) -> str:
    """The lines of examples.jsonl: a table per line for every candidate that is neither dropped nor, beyond the keep rule, in the drop list."""
    return "".join(dump(f) for c in sorted(cands, key=lambda c: c["id"]) for f in fixture_lines(c))


def allocate(n: int, pools: dict) -> dict:
    """Largest remainder of ``n`` over the pools; a quota above its pool is capped and the excess re-allocated among the pools with room."""
    quota = {k: 0 for k in pools}
    while n - sum(quota.values()) > 0:
        need, room = n - sum(quota.values()), {k: pools[k] - quota[k] for k in sorted(pools) if pools[k] > quota[k]}
        if not room:
            raise SystemExit(f"stop rule 2: {n} extras asked, the pools hold {sum(pools.values())}")
        tot = sum(room.values())
        base = {k: min(need * v // tot, v) for k, v in room.items()}                      # integer arithmetic: no float ties
        left = need - sum(base.values())
        for k in sorted(room, key=lambda k: (-(need * room[k] % tot), k)):
            if left > 0 and base[k] < room[k]:
                base[k] += 1
                left -= 1
        for k, v in base.items():
            quota[k] += v
    return quota


def select(kept: list[dict]) -> list[dict]:
    """Every kept plain candidate, then the extras from the kept -full pool to exactly TOTAL."""
    plain_ = [c for c in kept if not c["full"]]
    fulls = [c for c in kept if c["full"]]
    n = TOTAL - len(plain_)
    pools = {lib: sorted(c["id"] for c in fulls if c["lib"] == lib) for lib in sorted({c["lib"] for c in fulls})}
    if n > sum(len(v) for v in pools.values()):
        raise SystemExit(f"stop rule 2: {n} extras asked, the kept -full pool holds {sum(len(v) for v in pools.values())}")
    quota = allocate(n, {k: len(v) for k, v in pools.items()}) if n > 0 else {}
    rng = random.Random(SEED_FRAGMENTS)
    chosen = {i for lib in sorted(quota) for i in rng.sample(pools[lib], quota[lib])}
    picked = sorted(plain_ + [c for c in fulls if c["id"] in chosen], key=lambda c: c["id"])
    return [c for c in picked if not c["page_state"]]                                  # after the seeded draw: no other id moves


def make_task(c: dict, question: str, expect: list, accepted: list, heldout: bool = False) -> dict:
    tabs = [dict({"name": n, "fixture": f"ex:{c['lib']}/{c['stem']}#{n}"}, **({"record": True} if t["record"] else {})) for n, t in c["tables"].items()]
    return {"id": c["id"], "kind": "fragment", "category": c["lib"], "domain": "general", "question": question, "level": taskset.DEFAULT_LEVEL,
            "tables": tabs, "accepted": accepted, "expect": expect, "mock": {"attempts": [accepted[0]]}, "retrieval": [], "heldout": heldout,
            "source": {"fragment": c["fragment"], "example": c["example"]}}


# ---- the compiler side (--write only; needs Node) --------------------------------------------------------------------------------
def required_reads(gold_sutra: str, find: Any = None) -> list[str]:
    """The table.COLUMN pairs the gold reads, minus the columns it maps only for an optional column of the fragment's table parameter."""
    doc = yaml.safe_load(gold_sutra) or {}
    if find is not None:
        for p in doc.get("panels") or []:
            e = find(str(p["use"])) if isinstance(p, dict) and p.get("use") else None
            for k, v in ((p.get("with") or {}) if e else {}).items():
                spec = ((getattr(e, "params", None) or {}).get(k) or {}).get("columns") or {}
                if isinstance(v, dict) and isinstance(v.get("columns"), dict):
                    v["columns"] = {c: x for c, x in v["columns"].items() if not (spec.get(c) or {}).get("optional")}
        gold_sutra = yaml.safe_dump(doc, allow_unicode=True, sort_keys=False)
    return sorted(scores.reads_of(gold_sutra))


def strip_presentation(gold_text: str) -> str:
    """The gold with the PRESENTATION parameters of every use removed (the same text format as the gold)."""
    uses = yaml.safe_load(gold_text) or []
    return "".join("- " + json.dumps({"use": u["use"], "with": {k: v for k, v in (u.get("with") or {}).items() if not PRESENTATION.fullmatch(k)}},
                                      ensure_ascii=False, default=plain) + "\n" for u in uses)


def without_param(gold_text: str, name: str) -> str:
    """The gold with the parameter ``name`` removed from every use."""
    uses = yaml.safe_load(gold_text) or []
    return "".join("- " + json.dumps({"use": u["use"], "with": {k: v for k, v in (u.get("with") or {}).items() if k != name}},
                                      ensure_ascii=False, default=plain) + "\n" for u in uses)


def derive_assertions(gold_sutra: str, vm: dict, gold_text: str, find: Any = None, nodata: bool = True) -> list:
    out, text_done = [], False
    for p in vm.get("panels", []):
        sig = scores.panel_sigs(p)
        if sig is None:
            if nodata:
                out.append({"panel": {"kind": p.get("kind")}})                                   # a panel that bears no data is still asserted
            continue
        its = scores.items_of(p)
        a: dict = {"panel": {"kind": p.get("kind")}}
        if its:
            a["rows"] = len(its)
            if ("sort(" in gold_text or "take(" in gold_text) and len(its) >= 2 and len({scores.label_of(i) for i in its}) >= 2:
                a["first"] = scores.label_of(its[0])
        elif not text_done:
            first = next((s for s in scores.strings(p.get("data") or {}) if re.search(r"[A-Za-z0-9]", s)), None)
            if first:
                out.append({"text": [scores.plain(first)]})
                text_done = True
        out.append(a)
    reads = required_reads(gold_sutra, find)[:4]
    if reads:
        out.append({"reads": reads})
    return out


def build(h: Any, ev: Any, c: dict, sibling: Optional[dict]) -> dict:
    """Compiles and views the gold of one candidate: {reason} when it must be dropped, else {expect, alt}."""
    task = make_task(c, PLACEHOLDER, [], [c["gold"]])
    rows = {n: t["rows"] for n, t in c["tables"].items()}

    def compile_view(gold: str):
        s = ev.compose(task, gold)
        r = h.tools["check_sutra"].execute({"sutra": s, "tables": taskset.shapes_of(task)})
        errs = sorted({p["code"] for p in r["problems"] if p.get("severity", "error") == "error"})
        if not r["ok"]:
            return s, None, "does-not-compile: " + " ".join(errs)
        vm = h.engine.view(s, h.files_for(s), rows).get("viewModel")
        return s, vm, None if vm else "no-view"

    s, vm, why = compile_view(c["gold"])
    if why:
        return {"reason": why}
    if any(p.get("empty") for p in vm.get("panels", [])):
        return {"reason": "empty-panel"}
    if not derive_assertions(s, vm, c["gold"], h.cat.find, nodata=False):                          # the keep rule is unchanged: the pool the draw is made from stays
        return {"reason": "no-assertion"}
    expect = derive_assertions(s, vm, c["gold"], h.cat.find)
    if any("text" in a for a in expect):                                                         # a text only the presentation makes is no assertion
        s0, vm0, why0 = compile_view(strip_presentation(c["gold"]))
        keep = [a for a in expect if "text" not in a or (not why0 and all(r["ok"] for r in ev.check_assertions([a], vm0, s0, "board")))]
        expect = keep
    if not expect:
        return {"reason": "no-assertion"}
    alt = None
    if sibling is not None and sibling["gold"] != c["gold"]:
        s2, vm2, why2 = compile_view(sibling["gold"])
        if not why2 and all(a["ok"] for a in ev.check_assertions(expect, vm2, s2, "board")):
            alt = sibling["gold"]
    needs = []
    for name in sorted({n for n, _ in literals(c["gold"])}):                                    # a literal is needed when the gold fails without it
        s3, vm3, why3 = compile_view(without_param(c["gold"], name))
        if why3 or not all(a["ok"] for a in ev.check_assertions(expect, vm3, s3, "board")):
            needs.append(name)
    return {"expect": expect, "alt": alt, "needs": needs}


def write(eval_dir: Path) -> int:
    import rachana_eval as ev
    held = [c for c in candidates(reserved=True) if c["reserved"] and not c["pure_drop"]]        # fixtures for the hard confusable tasks, never tasks of this file
    cands = candidates()
    by_id = {c["id"]: c for c in cands}
    taskset.use_fixtures("examples.jsonl", {f["id"]: f for c in cands + held if not c["pure_drop"] for f in fixture_lines(c)})
    h = ev.Harness()
    try:
        built = {}
        for c in cands:
            if not c["pure_drop"]:
                sib = by_id.get(f"fx-{c['lib']}-{c['sibling']}")
                built[c["id"]] = build(h, ev, c, sib)
        needs = {}
        for c in held:
            b = build(h, ev, c, None)
            if "reason" in b:
                print(f"stop rule 6: the reserved example {c['example']} does not build", file=sys.stderr)
                return 1
            needs[c["example"]] = b["needs"]
    finally:
        h.engine.close()
    drops = [{"example": c["example"], "reason": c["pure_drop"] or built[c["id"]].get("reason")} for c in cands if c["pure_drop"] or "reason" in built[c["id"]]]
    kept = [c for c in cands if not c["pure_drop"] and "reason" not in built[c["id"]]]
    drops += [{"example": c["example"], "reason": PAGE_STATE} for c in kept if c["page_state"]]     # listed, but still in the pool the draw is made from
    (eval_dir / "gen").mkdir(exist_ok=True)
    needs.update({c["example"]: built[c["id"]]["needs"] for c in kept})
    (eval_dir / "gen" / "fragment_needs.jsonl").write_text(
        "".join(dump({"example": e, "needs": n}) for e, n in sorted(needs.items()) if n), encoding="utf-8")
    (eval_dir / "gen" / "fragment_drops.jsonl").write_text("".join(dump(d) for d in sorted(drops, key=lambda d: d["example"])), encoding="utf-8")
    (eval_dir / "fixtures" / "examples.jsonl").write_text(fixtures_text(kept + held), encoding="utf-8")
    chosen = select(kept)
    print(f"{len(cands)} candidates: {len(kept)} kept, {len(drops)} dropped; {len(chosen)} selected "
          f"({sum(1 for c in chosen if not c['full'])} plain, {sum(1 for c in chosen if c['full'])} full)")
    questions = {q["id"]: q["question"] for q in read_lines(eval_dir / "gen" / "fragment_questions.jsonl")}
    target = eval_dir / "tasks" / "fragments.jsonl"
    if not (eval_dir / "gen" / "fragment_questions.jsonl").is_file():
        print("no questions file yet: the tasks are written when eval/gen/fragment_questions.jsonl is complete")
        return 0
    missing = [c["id"] for c in chosen if c["id"] not in questions]
    if missing:
        print(f"stop: the questions file lacks {len(missing)} ids, first {missing[:3]}", file=sys.stderr)
        return 1
    flags = {t["id"]: t.get("heldout", False) for t in read_lines(target)}
    tasks = [make_task(c, questions[c["id"]], built[c["id"]]["expect"], [c["gold"]] + ([built[c["id"]]["alt"]] if built[c["id"]]["alt"] else []),
                       flags.get(c["id"], False)) for c in chosen]
    bad = taskset.validate_set(tasks)
    target.write_text("".join(dump(t) for t in tasks), encoding="utf-8")
    if bad:
        print("\n".join(bad[:10]), file=sys.stderr)
        return 1
    return 0


# ---- --check (pure Python) ------------------------------------------------------------------------------------------------------
def kept_candidates(eval_dir: Path) -> tuple[list, list]:
    cands = candidates()
    dropped = {d["example"]: d["reason"] for d in read_lines(eval_dir / "gen" / "fragment_drops.jsonl") if d["reason"] != PAGE_STATE}
    return cands, [c for c in cands if not c["pure_drop"] and c["example"] not in dropped]


def check(eval_dir: Path) -> list[str]:
    bad: list[str] = []
    cands, kept = kept_candidates(eval_dir)
    drops_path = eval_dir / "gen" / "fragment_drops.jsonl"
    if not drops_path.is_file():
        return ["fragment_drops.jsonl is missing: run make_fragment_tasks.py --write"]
    drops = read_lines(drops_path)
    known = {c["example"]: c for c in cands}
    for d in drops:
        c = known.get(d["example"])
        if c is None:
            bad.append(f"drops: {d['example']} is not a candidate any more")
        elif c["pure_drop"] and d["reason"] != c["pure_drop"]:
            bad.append(f"drops: {d['example']} is {c['pure_drop']}, listed as {d['reason']}")
    listed = {d["example"] for d in drops}
    bad += [f"drops: {c['example']} is {c['pure_drop']} and is not listed" for c in cands if c["pure_drop"] and c["example"] not in listed]
    want = fixtures_text(kept + [c for c in candidates(reserved=True) if c["reserved"] and not c["pure_drop"]])
    got = (eval_dir / "fixtures" / "examples.jsonl")
    if not got.is_file() or got.read_text(encoding="utf-8") != want:
        bad.append("fixtures/examples.jsonl differs from the library examples: run make_fragment_tasks.py --write")
    qpath, tpath = eval_dir / "gen" / "fragment_questions.jsonl", eval_dir / "tasks" / "fragments.jsonl"
    if not qpath.is_file():
        if tpath.is_file():
            bad.append("tasks/fragments.jsonl exists but fragment_questions.jsonl does not")
        return bad
    chosen = select(kept)
    questions = {q["id"]: q["question"] for q in read_lines(qpath)}
    tasks = {t["id"]: t for t in read_lines(tpath)}
    if set(tasks) != {c["id"] for c in chosen}:
        bad.append(f"tasks/fragments.jsonl holds {len(tasks)} tasks; the selection is {len(chosen)} (ids differ: run --write)")
        return bad
    for c in chosen:
        t = tasks[c["id"]]
        exp = make_task(c, questions.get(c["id"], ""), t["expect"], [c["gold"]] + t["accepted"][1:], t.get("heldout", False))
        if exp != {k: v for k, v in t.items() if k != "file"} or t["accepted"][:1] != [c["gold"]]:
            bad.append(f"{c['id']}: differs from its library example: run make_fragment_tasks.py --write")
    return bad


# ---- briefs and the question rules ------------------------------------------------------------------------------------------------
def fragment_doc(c: dict) -> dict:
    name, major = re.match(r"[^/]+/([a-z0-9-]+)@(\d+)", c["fragment"]).groups()
    f = ROOT / "libraries" / c["lib"] / "fragments" / f"{name}.v{major}.fragment.yaml"
    return (yaml.safe_load(f.read_text(encoding="utf-8")) or {}).get("doc", {}) if f.is_file() else {}


def doc_text(d: dict) -> list[str]:
    return [str(d.get(k, "")) for k in ("summary", "description")] + [str(x) for k in ("use-when", "avoid-when") for x in (d.get(k) or [])]


def words(s: str) -> list[str]:
    return re.sub(r"[^a-z0-9 ]", " ", s.lower()).split()


def windows(ws: list, n: int) -> set:
    return {tuple(ws[i:i + n]) for i in range(len(ws) - n + 1)}


def lint_question(q: str, c: dict, others: set) -> list[str]:
    bad = []
    if not 8 <= len(q) <= 200:
        bad.append("length must be 8 to 200 characters")
    cols = {x["name"] for t in c["tables"].values() for x in t["columns"]}
    bad += [f"names the column {w}" for w in sorted(set(re.findall(r"[A-Z][A-Z0-9_]{2,}", q)) & cols)]
    name = c["fragment"].split("/")[1].split("@")[0]
    low = q.lower()
    for term in {name, c["lib"], *FORBIDDEN}:
        if re.search(r"(?<![a-z0-9-])" + re.escape(term) + r"(?![a-z0-9-])", low):
            bad.append(f"contains '{term}'")
    mine = windows(words(q), 4)
    if any(mine & windows(words(t), 4) for t in doc_text(fragment_doc(c))):
        bad.append("shares four words in a row with the fragment's documentation")
    if q in others:
        bad.append("equals another task's question")
    return bad


def literals(gold: str) -> list[tuple[str, Any]]:
    """The (parameter, value) of every number or date literal a gold gives to a parameter outside PRESENTATION: a number, an ISO date (bare or
    quoted as an expression), or a list of them. The members of a list of records (a form's field definitions, their bounds) are not literals."""
    out: list = []

    def scan(name: str, v: Any, top: bool) -> None:
        if isinstance(v, bool):
            return
        if isinstance(v, (int, float)):
            out.append((name, v))
        elif isinstance(v, str) and ISO_DATE.fullmatch(v.strip("'")):
            out.append((name, v.strip("'")))
        elif isinstance(v, list) and top:
            for x in v:
                scan(name, x, False)

    for u in yaml.safe_load(gold) or []:
        for k, v in ((u.get("with") if isinstance(u, dict) else None) or {}).items():
            if not PRESENTATION.fullmatch(k):
                scan(k, v, True)
    return out


def stated(q: str) -> tuple[set, set]:
    """The numbers and the ISO dates a question states: digits, the words one to twelve, 'N million/bn/k', 'N percent', written dates."""
    nums: set = set()
    low = q.lower()
    for w, n in NUMBER_WORDS.items():
        if re.search(rf"\b{w}\b", low):
            nums.add(float(n))
    for m in re.finditer(r"(\d[\d,]*(?:\.\d+)?)\s*(million|billion|bn|mn|thousand|[kmb]\b)?\s*(%|percent)?", low):
        v = float(m.group(1).replace(",", ""))
        mult = {"million": 1e6, "mn": 1e6, "m": 1e6, "billion": 1e9, "bn": 1e9, "b": 1e9, "thousand": 1e3, "k": 1e3}.get(m.group(2) or "", 1.0)
        nums.add(v * mult)
        if m.group(3):
            nums.add(v / 100)
    dates = set(ISO_DATE.findall(q))
    for m in re.finditer(r"(\d{1,2})(?:st|nd|rd|th)?\s+(" + "|".join(MONTHS) + r")[a-z]*,?\s+(\d{4})", low):
        dates.add(f"{m.group(3)}-{MONTHS[m.group(2)]:02d}-{int(m.group(1)):02d}")
    for m in re.finditer(r"(" + "|".join(MONTHS) + r")[a-z]*\s+(\d{1,2})(?:st|nd|rd|th)?,?\s+(\d{4})", low):
        dates.add(f"{m.group(3)}-{MONTHS[m.group(1)]:02d}-{int(m.group(2)):02d}")
    return nums, dates


def needs_of(eval_dir: Path) -> dict:
    """example path -> the parameters whose literal the gold cannot do without (written by --write from the strip test of every literal)."""
    return {n["example"]: set(n["needs"]) for n in read_lines(eval_dir / "gen" / "fragment_needs.jsonl")}


def lint_literals(q: str, gold: str, needed: set) -> list[str]:
    """Every number or date the gold gives to a parameter it cannot do without must be in the question: else the model has to invent it
    and invention is rewarded. A literal is needed when the gold, with that parameter removed, no longer compiles or no longer meets its assertions."""
    nums, dates = stated(q)
    bad = []
    for name, v in literals(gold):
        if name not in needed:
            continue
        if isinstance(v, str):
            ok = v in dates
        else:
            ok = any(abs(v - n) <= 1e-9 * max(1.0, abs(v)) for n in nums)
        if not ok:
            bad.append(f"does not state {v} (the value of {name})")
    return bad


def lint(eval_dir: Path) -> list[str]:
    qpath = eval_dir / "gen" / "fragment_questions.jsonl"
    if not qpath.is_file():
        return ["fragment_questions.jsonl is missing"]
    _, kept = kept_candidates(eval_dir)
    chosen = {c["id"]: c for c in select(kept)}
    qs = read_lines(qpath)
    needs = needs_of(eval_dir)
    ids = [q["id"] for q in qs]
    bad = [f"{i}: not a task id" for i in sorted(set(ids) - set(chosen))] + [f"{i}: no question" for i in sorted(set(chosen) - set(ids))]
    bad += [f"{i}: two questions" for i in sorted({i for i in ids if ids.count(i) > 1})]
    for q in qs:
        if q["id"] in chosen:
            others = {x["question"] for x in qs if x["id"] != q["id"]}
            bad += [f"{q['id']}: {m}" for m in lint_question(q["question"], chosen[q["id"]], others) + lint_literals(q["question"], chosen[q["id"]]["gold"], needs.get(chosen[q["id"]]["example"], set()))]
    for t in read_lines(eval_dir / "tasks" / "hard.jsonl"):                                       # the confusable hard tasks carry a fragment's gold too
        if t.get("category") == "confusable":
            bad += [f"{t['id']}: {m}" for m in lint_literals(t["question"], t["accepted"][0], needs.get((t.get("source") or {}).get("example"), set()))]
    return bad


def emit_briefs(eval_dir: Path, out: Path) -> int:
    import rachana_eval as ev
    cands = candidates()
    by_id = {c["id"]: c for c in cands}
    taskset.use_fixtures("examples.jsonl", {f["id"]: f for c in cands if not c["pure_drop"] for f in fixture_lines(c)})
    h = ev.Harness()
    try:
        kept = [c for c in cands if not c["pure_drop"] and "reason" not in build(h, ev, c, by_id.get(f"fx-{c['lib']}-{c['sibling']}"))]
    finally:
        h.engine.close()
    out.mkdir(parents=True, exist_ok=True)
    for lib in sorted({c["lib"] for c in kept}):
        lines = []
        for c in (x for x in select(kept) if x["lib"] == lib):
            d, first = fragment_doc(c), next(iter(c["tables"].values()))
            lines.append({"id": c["id"], "fragment_summary": d.get("summary", ""), "use_when": d.get("use-when", []), "columns": first["columns"],
                          "sample_rows": first["rows"][:3], "gold": c["gold"]})
        (out / f"{lib}.jsonl").write_text("".join(dump(x) for x in lines), encoding="utf-8")
    return 0


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    g = ap.add_mutually_exclusive_group(required=True)
    g.add_argument("--write", action="store_true")
    g.add_argument("--check", action="store_true")
    g.add_argument("--emit-briefs", metavar="DIR")
    g.add_argument("--lint-questions", action="store_true")
    ap.add_argument("--eval-dir", default=str(EVAL), help="the eval folder to read and write (default: this repository's)")
    a = ap.parse_args(argv)
    ed = Path(a.eval_dir)
    if a.write:
        return write(ed)
    if a.emit_briefs:
        return emit_briefs(ed, Path(a.emit_briefs))
    bad = check(ed) if a.check else lint(ed)
    print("\n".join(bad) if bad else "ok")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
