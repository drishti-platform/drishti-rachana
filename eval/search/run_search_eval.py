#!/usr/bin/env python3
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Fragment retrieval evaluation, one runner for every library. Each line of eval/search/<name>.jsonl is
{question, libraries, expected, [first], [top], [known], [none-of], [tables]}:

  expected   a fragment id or a list of ids; any of them in the first `top` results (default 3) passes. `first: true` means rank 1.
             "" or [] means the question must return nothing from the `none-of` libraries (default: the library named by the file).
  libraries  the libraries enabled for the question (default: all libraries).
  known      true marks a documented gap: reported, not failing.

The question goes through the GenUI kit's search_fragments tool of tools/sajha.

    python3 eval/search/run_search_eval.py [--all-libs] [--top N] [--verbose] [FILE.jsonl ...]

--all-libs enables every library for every line (the combined run). Prints per-library top-3 and first-place rates and the
cross-domain confusions (an expected fragment missed while a fragment of another library ranks first). Exit status 1 on any miss."""
import argparse
import collections
import importlib.util
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
KIT = ROOT / "tools" / "sajha"
for p in (KIT, KIT / "example", ROOT / "python" / "src"):
    sys.path.insert(0, str(p))
from drishti_rachana_genui.settings import Settings, use  # noqa: E402


def load_tool():
    spec = importlib.util.spec_from_file_location("search_fragments", KIT / "tools" / "search_fragments.py")
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod.SearchFragmentsTool({})


def all_libraries():
    return sorted(p.name for p in (ROOT / "libraries").iterdir() if (p / f"{p.name}.rachana-lib.yaml").exists())


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("files", nargs="*")
    ap.add_argument("--all-libs", action="store_true")
    ap.add_argument("--top", type=int, default=3)
    ap.add_argument("--verbose", action="store_true")
    a = ap.parse_args(argv)
    files = [Path(f) for f in a.files] or sorted(Path(__file__).parent.glob("*.jsonl"))
    tool = load_tool()
    libs_all = all_libraries()
    stats = collections.defaultdict(lambda: [0, 0, 0, 0])  # total, top-N, first, known
    confusions, misses, bad = [], [], 0
    for f in files:
        for line in f.read_text().splitlines():
            if not line.strip() or line.startswith("#"):
                continue
            q = json.loads(line)
            s = Settings.load({})
            s.libraries = [str(ROOT / "libraries")]
            s.allowed_libraries = libs_all if a.all_libs else (q.get("libraries") or libs_all)
            s.require_engine = False
            use(s)
            res = tool.execute({"query": q["question"], "tables": q.get("tables", []), "limit": 10}).get("results", [])
            ids = [r["id"].split("@")[0] for r in res]
            exp = q.get("expected") or []
            exp = [exp] if isinstance(exp, str) and exp else ([] if isinstance(exp, str) else exp)
            top = 1 if q.get("first") else q.get("top", a.top)
            st = stats[f.stem]
            st[0] += 1
            if exp:
                rank = next((i + 1 for i, x in enumerate(ids) if x in exp), 0)
                ok = 0 < rank <= top
                st[1] += 1 if 0 < rank <= 3 else 0
                st[2] += 1 if rank == 1 else 0
                if not ok and ids and ids[0].split("/")[0] != exp[0].split("/")[0]:
                    confusions.append((f.stem, q["question"], exp[0], ids[0]))
            else:
                rank = 0
                none_of = q.get("none-of") or [f.stem]
                ok = not [i for i in ids[:top] if i.split("/")[0] in none_of]
                st[1] += 1 if ok else 0
                st[2] += 1 if ok else 0
            if not ok and q.get("known"):
                st[3] += 1
                print(f"KNOWN {f.stem}: rank {rank or '-'} {exp} <- {q['question'][:80]}   got {ids[:4]}")
                continue
            if not ok:
                bad += 1
                print(f"FAIL {f.stem}: rank {rank or '-'} (need <= {top}) {exp} <- {q['question'][:80]}   got {ids[:4]}")
            elif a.verbose:
                print(f"ok   {f.stem}: rank {rank or '-'} {exp} <- {q['question'][:80]}")
    print(f"\n{'library file':<24}{'cases':>6}{'top-3':>8}{'first':>8}{'known':>7}")
    tot = [0, 0, 0, 0]
    for k, v in sorted(stats.items()):
        print(f"{k:<24}{v[0]:>6}{v[1] / v[0]:>8.0%}{v[2] / v[0]:>8.0%}{v[3]:>7}")
        tot = [x + y for x, y in zip(tot, v)]
    print(f"{'all':<24}{tot[0]:>6}{tot[1] / max(tot[0], 1):>8.0%}{tot[2] / max(tot[0], 1):>8.0%}{tot[3]:>7}")
    for c in confusions:
        print(f"CONFUSION {c[0]}: {c[1][:70]!r} expected {c[2]}, first was {c[3]}")
    print(f"{tot[0] - bad - tot[3]} of {tot[0]} pass ({bad} fail, {tot[3]} known)")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
