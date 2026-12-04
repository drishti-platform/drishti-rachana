# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Retrieval evaluation of the genomics library: each line of eval/search/genomics.jsonl is
{"question", "libraries": [...], "expected": ["genomics/variant-table", ...]} (or "expected": [] for a question that must return nothing from
genomics; "known": true marks a documented gap, reported but not failing). The question is run through the kit's search_fragments with only the listed libraries enabled; the expected id must be in the first
three results (first N with --top). Usage:  python eval/search/genomics_eval.py [--top 3] [--verbose]   Exit status 1 when a case misses."""
import argparse
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
KIT = ROOT / "tools" / "sajha"
for p in (KIT, KIT / "example", ROOT / "python" / "src"):
    sys.path.insert(0, str(p))

from rachana_genui import catalogue as cat_mod  # noqa: E402
from rachana_genui.settings import Settings, use  # noqa: E402
import importlib.util  # noqa: E402


def load_tool():
    spec = importlib.util.spec_from_file_location("search_fragments", KIT / "tools" / "search_fragments.py")
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod.SearchFragmentsTool({})


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--top", type=int, default=3)
    ap.add_argument("--verbose", action="store_true")
    ap.add_argument("--file", default=str(ROOT / "eval" / "search" / "genomics.jsonl"))
    a = ap.parse_args()
    cases = [json.loads(l) for l in Path(a.file).read_text().splitlines() if l.strip() and not l.startswith("#")]
    tool = load_tool()
    miss = 0
    known = 0
    for c in cases:
        s = Settings.load({})
        s.libraries = [str(ROOT / "libraries")]
        s.allowed_libraries = c.get("libraries") or ["core", "genomics"]
        s.require_engine = False
        use(s)
        res = tool.execute({"query": c["question"], "tables": c.get("tables", []), "limit": 10}).get("results", [])
        ids = [r["id"].split("@")[0] for r in res]
        exp = c.get("expected", [])
        if exp:
            rank = next((i + 1 for i, x in enumerate(ids) if x in exp), None)
            ok = rank is not None and rank <= a.top
        else:
            rank = None
            ok = not any(x.startswith("genomics/") for x in ids[:a.top])
        if not ok and c.get("known"):
            print(f"KNOWN rank={rank} {c['question'][:70]!r} expected={exp} got={ids[:4]}")
            known += 1
            continue
        miss += 0 if ok else 1
        print(("ok   " if ok else "MISS ") + f"rank={rank} {c['question'][:70]!r} expected={exp} got={ids[:4]}" if (a.verbose or not ok) else "", end="" if not (a.verbose or not ok) else "\n")
    print(f"{len(cases) - miss - known}/{len(cases)} found in the first {a.top}; {known} known gaps (marked known in the file: core mapping or cross-domain words)")
    return 1 if miss else 0


if __name__ == "__main__":
    sys.exit(main())
