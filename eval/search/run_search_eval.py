#!/usr/bin/env python3
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Fragment retrieval evaluation: each line of eval/search/<library>.jsonl is {question, libraries, expected, [top]}.
The question goes to the GenUI kit's search (the catalogue of tools/sajha) over the named libraries; the expected fragment must be
in the first `top` results (default 3; `first: true` means rank 1). A line with expected "" must return nothing from the libraries
listed in `none-of`.

    python3 eval/search/run_search_eval.py [FILE.jsonl ...]       exit status 0 when every line passes
"""
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
for p in (ROOT / "tools" / "sajha", ROOT / "python" / "src"):
    sys.path.insert(0, str(p))
from rachana_genui import catalogue  # noqa: E402


def load():
    return catalogue.load([str(ROOT / "libraries")])


def main(argv):
    files = [Path(a) for a in argv] or sorted(Path(__file__).parent.glob("*.jsonl"))
    cat = load()
    bad = total = 0
    for f in files:
        for line in f.read_text().splitlines():
            if not line.strip():
                continue
            q = json.loads(line)
            total += 1
            res = cat.search(q["question"], limit=10, allowed=q.get("libraries") or None)
            ids = [r["id"].split("@")[0] for r in res]
            exp = q.get("expected", "")
            if exp:
                top = 1 if q.get("first") else q.get("top", 3)
                rank = ids.index(exp) + 1 if exp in ids else 0
                ok = 0 < rank <= top
                print(f"{'ok  ' if ok else 'FAIL'} {f.stem}: rank {rank or '-'} (need <= {top}) {exp} <- {q['question']}"
                      + ("" if ok else f"   got {ids[:4]}"))
            else:
                mine = [i for i in ids if i.split("/")[0] in q.get("none-of", [])]
                ok = not mine
                print(f"{'ok  ' if ok else 'FAIL'} {f.stem}: nothing expected from {q.get('none-of')} <- {q['question']}"
                      + ("" if ok else f"   got {mine}"))
            bad += 0 if ok else 1
    print(f"{total - bad} of {total} pass")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
