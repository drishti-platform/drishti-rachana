#!/usr/bin/env python3
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The held-out tasks of the Sutra test set (AI_GENUI 6.2): 99 of the new fragment, hard and ending tasks, chosen once and frozen.

    python3 eval/gen/select_heldout.py --write      # once: sets ``heldout: true`` on 99 tasks and writes eval/heldout/tasks.jsonl
    python3 eval/gen/select_heldout.py --manifest   # rewrites eval/heldout/tasks.jsonl from the flags as they are (no new selection)
    python3 eval/gen/select_heldout.py --check      # the counts, the strata, the seed tasks never flagged, the manifest

Chosen as 100; the task whose gold is a page state then left the set (the quality read of 2026-12-14), so 99 are held out and the quotas
below are those of 99 over the current sizes. The seed tasks are never held out. Kind quotas are the largest remainder of 99 over the three kinds; strata (the task ``category``) inside a kind
the same way; one seeded generator draws them in the order fragment, hard, ending and strata by name. ``--write`` refuses to run when any task is
already flagged: the selection is frozen (a later task is open by default) and never repeated."""
from __future__ import annotations

import argparse
import hashlib
import json
import random
import sys
from pathlib import Path

EVAL = Path(__file__).resolve().parent.parent
SEED_HELDOUT = 20261215
TOTAL = 99
KINDS = ("fragment", "hard", "ending")
FILES = {"fragment": "fragments.jsonl", "hard": "hard.jsonl", "ending": "endings.jsonl", "seed": "seed.jsonl"}


def lines(path: Path) -> list:
    return [json.loads(x) for x in path.read_text(encoding="utf-8").splitlines() if x.strip()]


def load(eval_dir: Path) -> dict:
    return {k: lines(eval_dir / "tasks" / f) for k, f in FILES.items() if (eval_dir / "tasks" / f).is_file()}


def largest_remainder(total: int, sizes: dict) -> dict:
    """Integer arithmetic; ties by name ascending."""
    whole = sum(sizes.values())
    quota = {k: total * v // whole for k, v in sizes.items()}
    for k in sorted(sizes, key=lambda k: (-(total * sizes[k] % whole), k)):
        if sum(quota.values()) < total:
            quota[k] += 1
    return quota


def quotas(sets: dict) -> dict:
    """{kind: {stratum: n}} from the current set (every non-seed task, flagged or not)."""
    kinds = largest_remainder(TOTAL, {k: len(sets[k]) for k in KINDS})
    out = {}
    for k in KINDS:
        strata = {}
        for t in sets[k]:
            strata[t["category"]] = strata.get(t["category"], 0) + 1
        out[k] = largest_remainder(kinds[k], strata)
    return out


def manifest(sets: dict) -> str:
    rows = [t for k in KINDS for t in sets[k] if t.get("heldout")]
    return "".join(json.dumps({"id": t["id"], "kind": t["kind"], "category": t["category"], "question": t["question"],
                               "source": (t.get("source") or {}).get("example"),
                               "accepted_sha": [hashlib.sha256(a.encode()).hexdigest()[:16] for a in t["accepted"]]},
                              ensure_ascii=False, sort_keys=True) + "\n" for t in sorted(rows, key=lambda t: t["id"]))


def write_tasks(eval_dir: Path, sets: dict) -> None:
    for k in KINDS:
        (eval_dir / "tasks" / FILES[k]).write_text("".join(json.dumps(t, ensure_ascii=False, sort_keys=True) + "\n" for t in sets[k]), encoding="utf-8")


def write_manifest(eval_dir: Path) -> int:
    """The manifest from the flags as they are: the questions of held-out tasks change, the selection never does."""
    sets = load(eval_dir)
    held = sum(1 for k in KINDS for t in sets[k] if t.get("heldout"))
    if not held:
        print("stop: no task is flagged; there is nothing to write a manifest of", file=sys.stderr)
        return 2
    (eval_dir / "heldout").mkdir(exist_ok=True)
    (eval_dir / "heldout" / "tasks.jsonl").write_text(manifest(sets), encoding="utf-8")
    print(f"{held} held out, manifest written")
    return 0


def write(eval_dir: Path) -> int:
    sets = load(eval_dir)
    if any(t.get("heldout") for k in sets for t in sets[k]):
        print("stop: tasks are already flagged; the held-out selection is frozen and is never run twice", file=sys.stderr)
        return 2
    q = quotas(sets)
    rng = random.Random(SEED_HELDOUT)
    chosen = set()
    for k in KINDS:
        for stratum in sorted(q[k]):
            ids = sorted(t["id"] for t in sets[k] if t["category"] == stratum)
            chosen |= set(rng.sample(ids, q[k][stratum]))
    for k in KINDS:
        for t in sets[k]:
            t["heldout"] = t["id"] in chosen
    write_tasks(eval_dir, sets)
    (eval_dir / "heldout").mkdir(exist_ok=True)
    (eval_dir / "heldout" / "tasks.jsonl").write_text(manifest(sets), encoding="utf-8")
    print(f"{len(chosen)} held out: " + ", ".join(f"{k} {sum(q[k].values())}" for k in KINDS))
    return 0


def check(eval_dir: Path) -> list[str]:
    sets = load(eval_dir)
    bad = []
    flagged = [t for k in KINDS for t in sets[k] if t.get("heldout")]
    if len(flagged) != TOTAL:
        bad.append(f"{len(flagged)} tasks are held out, not {TOTAL}")
    bad += [f"{t['id']}: a seed task is held out" for t in sets.get("seed", []) if t.get("heldout")]
    q = quotas(sets)
    for k in KINDS:
        for stratum, n in sorted(q[k].items()):
            got = sum(1 for t in sets[k] if t["category"] == stratum and t.get("heldout"))
            if got != n:
                bad.append(f"{k}/{stratum}: {got} held out, the quota is {n}")
    m = eval_dir / "heldout" / "tasks.jsonl"
    if not m.is_file() or m.read_text(encoding="utf-8") != manifest(sets):
        bad.append("heldout/tasks.jsonl differs from the flags")
    return bad


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    g = ap.add_mutually_exclusive_group(required=True)
    g.add_argument("--write", action="store_true")
    g.add_argument("--manifest", action="store_true")
    g.add_argument("--check", action="store_true")
    ap.add_argument("--eval-dir", default=str(EVAL))
    a = ap.parse_args(argv)
    if a.write:
        return write(Path(a.eval_dir))
    if a.manifest:
        return write_manifest(Path(a.eval_dir))
    bad = check(Path(a.eval_dir))
    print("\n".join(bad) if bad else "ok")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
