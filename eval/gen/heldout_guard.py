#!/usr/bin/env python3
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The leak guard of the held-out tasks (AI_GENUI 6.2): no prompt surface may hold a held-out question, id or answer.

    python3 eval/gen/heldout_guard.py [--also PATH ...] [--root DIR]    # exit 1, one line per finding

Scanned: eval/cards, eval/kshot, eval/finetune, tools/sajha (not its tests), the fragment doc files and vocabularies of the libraries, docs/**/*.md,
and every ``--also`` file or folder. Never scanned: eval/tasks, eval/heldout, eval/replays, eval/gen, eval/fixtures, eval/scores.
A finding per held-out task whose id (as a whole word), normalised question or any eight-word window of it is in a scanned text; under eval/cards,
eval/kshot and eval/finetune also an accepted answer of 40 characters or more; and any eval/kshot/*.jsonl line whose ``source`` is a held-out task's example or whose example or ``fragment`` is that of a held-out task's fragment
(the sibling example of the same fragment teaches the same answer)."""
from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
TEXT = {".md", ".py", ".java", ".js", ".json", ".jsonl", ".yaml", ".yml", ".txt"}
ANSWER_HOMES = ("eval/cards", "eval/kshot", "eval/finetune")


def norm(s: str) -> str:
    return " ".join(re.sub(r"[^a-z0-9]+", " ", s.lower()).split())


def example_fragment(example) -> str:
    """libraries/<lib>/examples/<name>[-full].sutra.yaml -> <lib>/<name>: the fragment an example shows; '' when the path is not an example."""
    m = re.fullmatch(r"libraries/([^/]+)/examples/(.+?)(-full)?\.sutra\.yaml", str(example or ""))
    return f"{m.group(1)}/{m.group(2)}" if m else ""


def targets(root: Path, also: list) -> list[Path]:
    out = []
    for pat in ("eval/cards/**/*", "eval/kshot/**/*", "eval/finetune/**/*", "tools/sajha/**/*", "libraries/*/fragments/*.yaml", "libraries/*/vocabulary*",
                "docs/**/*.md"):
        out += [p for p in root.glob(pat) if p.is_file()]
    for a in also:
        p = Path(a)
        out += [x for x in ([p] if p.is_file() else sorted(p.rglob("*"))) if x.is_file()]
    seen, res = set(), []
    for p in out:
        rel = p.relative_to(root).as_posix() if root in p.resolve().parents or root == p.resolve().parent else p.as_posix()
        if p.suffix in TEXT and "/tests/" not in rel and not rel.startswith("tools/sajha/tests") and p.resolve() not in seen:
            seen.add(p.resolve())
            res.append(p)
    return res


def scan(root: Path, also: list) -> list[str]:
    held = []
    for f in ("fragments.jsonl", "hard.jsonl", "endings.jsonl"):
        p = root / "eval" / "tasks" / f
        held += [t for t in map(json.loads, p.read_text(encoding="utf-8").splitlines() if p.is_file() else []) if t.get("heldout")]
    sources = {(t.get("source") or {}).get("example"): t["id"] for t in held if (t.get("source") or {}).get("example")}
    fragments = {(t.get("source") or {}).get("fragment", "").split("@")[0]: t["id"] for t in held if (t.get("source") or {}).get("fragment")}
    prepared = []
    for t in held:
        ws = norm(t["question"]).split()
        prepared.append((t, norm(t["question"]), {" ".join(ws[i:i + 8]) for i in range(len(ws) - 7)},
                         [re.sub(r"\s+", " ", a).strip() for a in t["accepted"] if len(re.sub(r"\s+", " ", a).strip()) >= 40]))
    out = []
    for p in targets(root, also):
        try:
            raw = p.read_text(encoding="utf-8")
        except (UnicodeDecodeError, OSError):
            continue
        n = " " + norm(raw) + " "
        rel = p.resolve().relative_to(root).as_posix() if root in p.resolve().parents else p.as_posix()
        homes = rel.startswith(ANSWER_HOMES)
        collapsed = re.sub(r"\s+", " ", raw)
        for t, q, wins, answers in prepared:
            if re.search(r"(?<![\w-])" + re.escape(t["id"]) + r"(?![\w-])", raw):
                out.append(f"{rel}: holds the id of held-out task {t['id']}")
            if f" {q} " in n:
                out.append(f"{rel}: holds the question of held-out task {t['id']}")
            elif any(f" {w} " in n for w in wins):
                out.append(f"{rel}: holds eight words of the question of held-out task {t['id']}")
            if homes and any(a in collapsed for a in answers):
                out.append(f"{rel}: holds an accepted answer of held-out task {t['id']}")
        if rel.startswith("eval/kshot/") and p.suffix == ".jsonl":
            for line in raw.splitlines():
                try:
                    shot = json.loads(line)
                    s, frag = shot.get("source"), str(shot.get("fragment") or "").split("@")[0]
                except (ValueError, AttributeError):
                    continue
                if s in sources:
                    out.append(f"{rel}: k-shot built from the example of held-out task {sources[s]}")
                elif frag in fragments or example_fragment(s) in fragments:
                    out.append(f"{rel}: k-shot built from the fragment of held-out task {fragments.get(frag) or fragments[example_fragment(s)]}")
    return sorted(set(out))


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("--also", action="append", default=[], help="another file or folder to scan")
    ap.add_argument("--root", default=str(ROOT))
    a = ap.parse_args(argv)
    found = scan(Path(a.root).resolve(), a.also)
    print("\n".join(found) if found else "ok")
    return 1 if found else 0


if __name__ == "__main__":
    sys.exit(main())
