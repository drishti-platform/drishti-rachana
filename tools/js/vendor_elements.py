#!/usr/bin/env python3
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see LICENSE.
"""Vendors a Drishti Elements release into ``js/vendor/drishti-elements/<version>/`` and moves every pin of it, in one step.

    python3 tools/js/vendor_elements.py --elements PATH_TO_ELEMENTS_CHECKOUT --version 5.1.0 [--pack BUILT_PACK] [--dist BUILT_TREE] [--dry]

The pack is the one Rachana has always vendored (one script, one style sheet, the lazy parts under ``elements/``, ``fixtures/fire_cases.json``):
``python3 tools/elements/cli.py pack --with-uses --libs <LIBS> --data --label <version>``, run in the Elements checkout (a clean checkout of the commit to ship;
no tag is needed before the release cut) unless ``--pack`` names a folder that command already wrote. Elements' ``LICENSE`` and ``THIRD-PARTY-NOTICES.txt`` (the
third-party libraries inside the bundles) and the page-side modules a page loads by path (``elements/drishti-sandbox/src``, whose ``drishti_nodes.js`` is the
painter's node builder) are copied beside the pack from the release tree (``cli.py dist``; ``--dist`` names it, else it is
built). Then the folder of the earlier version is removed, the pins below move to the new version, and the row of ``js/vendor/README.md`` is
rewritten with the commit, the command and the pack's SHA-384. Nothing is fetched from a network; only this repository is written.

Pins moved: every path ``drishti-elements/<old>``, ``drishti.elements.version`` (java/pom.xml), ``rachana.elements.pack``
(java/rachana-server/pom.xml), ``ELEMENTS_VERSION`` (Python assets, the command line's site), ``--label <old>`` and the test that checks the
pack's folder. The CHANGELOG entry is written by hand (what changed for a reader).
"""
from __future__ import annotations

import argparse
import hashlib
import re
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
VENDOR = ROOT / "js" / "vendor" / "drishti-elements"
README = ROOT / "js" / "vendor" / "README.md"
NOTICES = ("LICENSE", "THIRD-PARTY-NOTICES.txt")
# the page-side modules a page may load by path beside the pack (the painter's node builder, drishti_nodes.js), copied from the release tree
MODULES = ("elements/drishti-sandbox/src",)

# The libraries Rachana reads (the painter, its inputs, charts, tables, the grid, graph, tree, data, Studio's designer shell, the lazy views parts)
LIBS = ("kernel,values,visual,keys,resize,app,views-spec,views-core,views-kinds,events-core,events-link,inputs-core,inputs-dates,inputs-code,"
        "inputs-forms,inputs-filters,inputs-runs,chart-core,chart-kinds,chart-panels,chart-vega,maps,chart-maps,tables,grid-model,grid-window,grid-view,"
        "grid-live,graph-core,graph-table,tree-core,tree-grid,tree-spans,tree-decomposition,data-core,data-rdp,designer,views-makers,views-board,"
        "views-dense,views-drag,views-overlays,views-pages,views-shell,views-tabletools,views-threads,icons,chart-report,inputs-approval,tree-sequence,"
        "events-inspector,events-mock,sandbox")


def git(repo: Path, *args: str) -> str:
    return subprocess.run(["git", "-C", str(repo), *args], capture_output=True, text=True, check=True).stdout.strip()


def pin_rules(old: str, new: str) -> list[tuple[str, str]]:
    o = re.escape(old)
    return [(rf"drishti-elements/{o}(?=[/\"`)\s:]|$)", f"drishti-elements/{new}"),
            (rf"<drishti\.elements\.version>{o}<", f"<drishti.elements.version>{new}<"),
            (rf"<rachana\.elements\.pack>{o}<", f"<rachana.elements.pack>{new}<"),
            (rf'ELEMENTS_VERSION = "{o}"', f'ELEMENTS_VERSION = "{new}"'),
            (rf"endsWith\('/{o}/", f"endsWith('/{new}/"),
            (rf"vendored Elements {o}\b", f"vendored Elements {new}")]


def move_pins(old: str, new: str, dry: bool) -> list[str]:
    changed = []
    rules = pin_rules(old, new)
    for rel in git(ROOT, "ls-files").splitlines():
        if rel.startswith("js/vendor/drishti-elements/") or rel in ("CHANGELOG.md", "js/vendor/README.md"):
            continue
        p = ROOT / rel
        try:
            text = p.read_text(encoding="utf-8")
        except (UnicodeDecodeError, IsADirectoryError, FileNotFoundError):
            continue
        out = text
        for pat, rep in rules:
            out = re.sub(pat, rep, out)
        if out != text:
            changed.append(rel)
            if not dry:
                p.write_text(out, encoding="utf-8")
    return changed


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    ap.add_argument("--elements", type=Path, required=True, help="a checkout of drishti-elements at the release")
    ap.add_argument("--version", required=True, help="the Elements version (the folder name and the pack's label)")
    ap.add_argument("--pack", type=Path, help="a folder `cli.py pack ... --label <version>` already wrote")
    ap.add_argument("--dist", type=Path, help="the release tree `cli.py dist` already wrote (drishti-elements-<version>/)")
    ap.add_argument("--dry", action="store_true", help="say what would change; write nothing")
    a = ap.parse_args(argv)
    olds = sorted(p.name for p in VENDOR.iterdir() if p.is_dir())
    if len(olds) != 1:
        print(f"exactly one vendored Elements folder is expected, found {olds}", file=sys.stderr)
        return 1
    old, new = olds[0], a.version
    cli = a.elements / "tools" / "elements" / "cli.py"
    scratch = ROOT / "target" / "vendor-elements"
    pack = a.pack or scratch / "pack"
    tree = a.dist or scratch / "dist" / f"drishti-elements-{new}"
    command = f"python3 tools/elements/cli.py pack --with-uses --libs {LIBS} --data --label {new}"
    if not a.pack and not a.dry:
        subprocess.run([sys.executable, str(cli), "pack", "--with-uses", "--libs", LIBS, "--data", "--label", new, "--out", str(pack)], cwd=a.elements, check=True)
    if not a.dist and not a.dry:
        subprocess.run([sys.executable, str(cli), "dist", "--out", str(tree.parent)], cwd=a.elements, check=True)
    commit = git(a.elements, "rev-parse", "--short=8", "HEAD")
    print(f"Elements {old} -> {new} (commit {commit})")
    if a.dry:
        print("pins:", ", ".join(move_pins(old, new, True)))
        return 0
    for f in NOTICES:
        if not (tree / f).is_file():
            print(f"the release tree {tree} has no {f}", file=sys.stderr)
            return 1
    for d in MODULES:
        if not (tree / d).is_dir():
            print(f"the release tree {tree} has no {d}", file=sys.stderr)
            return 1
    shutil.rmtree(VENDOR / old)
    shutil.copytree(pack, VENDOR / new)
    for f in NOTICES:
        shutil.copy2(tree / f, VENDOR / new / f)
    for d in MODULES:
        shutil.copytree(tree / d, VENDOR / new / d, dirs_exist_ok=True)
    sha = hashlib.sha384((VENDOR / new / "drishti-elements.js").read_bytes()).hexdigest()
    print("pins:", ", ".join(move_pins(old, new, False)))
    text = README.read_text(encoding="utf-8")
    row = re.search(r"^\| `drishti-elements/[^`]+/` \|.*$", text, re.M).group(0)
    cells = row.split(" | ")
    what = re.sub(r"Drishti Elements \d+\.\d+\.\d+(?:-[0-9A-Za-z.]+)? \([^)]*\)", f"Drishti Elements {new} (the pack of commit `{commit}`; a release candidate until the release cut, which checks its digest against the tagged build)", cells[1], count=1)
    if "THIRD-PARTY-NOTICES.txt" not in what:
        what += "; Elements' `LICENSE` and `THIRD-PARTY-NOTICES.txt` (the third-party libraries inside the bundles) beside the pack"
    new_row = f"| `drishti-elements/{new}/` | {what} | `{command}` on the drishti-elements commit `{commit}`; `drishti-elements.js` sha384 `{sha}`; the two notice files copied from the release tree (`cli.py dist`) |"
    README.write_text(text.replace(row, new_row), encoding="utf-8")
    return 0


if __name__ == "__main__":
    sys.exit(main())
