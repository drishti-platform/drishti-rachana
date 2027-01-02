#!/usr/bin/env python3
# Copyright (c) 2026 Ashutosh Sinha. Proprietary: see LICENSE.
"""Written by the release that creates a level (CG1, CG4): conformance/1/FROZEN.sha384 (a hash per case file; `--released <tag>` sets
the state, otherwise pre-release); on a released file `--append <tag>` adds a line `<sha>  <path>  <tag>` at the end for each case
file not listed yet (no existing line is rewritten, moved or removed; it refuses when a listed file changed or is missing); with --contract <minor>, spec/1/released/viewmodel-<minor>.schema.json from the current schema; with
--api <minor>, java/api-surface-<minor>.txt from java/api-surface.txt (CG5's released baseline, gate 2 F11: ApiSurfaceTest checks it on
every run and never writes it).
The release tool runs it; there is no other writer, and a released line is never rewritten."""
import argparse, hashlib, re, shutil, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]

ap = argparse.ArgumentParser(description=__doc__)
ap.add_argument("--released", metavar="TAG", help="state the files as released at this tag (default: pre-release)")
ap.add_argument("--append", metavar="TAG", help="on a released file, add the case files not listed yet, as added by this release (v1.N.P)")
ap.add_argument("--contract", metavar="MINOR", help="copy the current ViewModel schema to spec/1/released/ as this minor")
ap.add_argument("--api", metavar="MINOR", help="copy java/api-surface.txt to java/api-surface-<MINOR>.txt, the released API baseline")
a = ap.parse_args()
cases = ROOT / "conformance" / "1"
target = cases / "FROZEN.sha384"
old = target.read_text(encoding="utf-8").splitlines() if target.exists() else []
released = any(l.startswith("# state: released") for l in old)


def sha(p):
    return hashlib.sha384(p.read_bytes()).hexdigest()


def case_files():
    for p in sorted(cases.rglob("*.yaml")):
        rel = p.relative_to(cases).as_posix()
        if not rel.startswith("schema/"):
            yield p, rel


def append(tag):
    """Adds the unlisted case files of levels up to the tag's at the end of a released file."""
    m = re.fullmatch(r"v1\.(\d+)\.\d+", tag)
    if not m:
        sys.exit(f"--append {tag}: a release tag is v1.N.P")
    if a.released or not released:
        sys.exit("--append adds to a released FROZEN.sha384 (write it first with --released <tag>)")
    listed = {l.split()[1]: l.split()[0] for l in old if l and not l.startswith("#")}
    changed = [rel for rel, h in listed.items() if not (cases / rel).is_file() or sha(cases / rel) != h]
    if changed:
        sys.exit(f"a listed case changed or is missing (a case is added, never edited): {', '.join(changed)}")
    new = [f"{sha(p)}  {rel}  {tag}\n" for p, rel in case_files()
           if rel not in listed and all(int(n) <= int(m.group(1)) for n in re.findall(r"\bsince: *[\"']?1\.(\d+)", p.read_text(encoding="utf-8")))]
    text = target.read_bytes()
    with target.open("ab") as f:
        f.write((b"" if text.endswith(b"\n") else b"\n") + "".join(new).encode())
    print(f"appended {len(new)} files to {target}")


if a.append:
    append(a.append)
else:
    if released:
        sys.exit("FROZEN.sha384 is released: its lines are written once; --append <tag> adds new case files (SUTRA_EXPANSION 6.5)")
    lines = [f"# state: {'released ' + a.released if a.released else 'pre-release'}",
             "# sha384 of every case file below conformance/1/ (tools/regime/freeze.py); a case is added, never edited (CG1)"]
    lines += [f"{sha(p)}  {rel}" for p, rel in case_files()]
    target.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"wrote {target} ({len(lines) - 2} files)")
if a.contract:
    d = ROOT / "spec" / "1" / "released"
    d.mkdir(exist_ok=True)
    t = d / f"viewmodel-{a.contract}.schema.json"
    if t.exists():
        sys.exit(f"{t.name} exists: a released contract is never rewritten")
    shutil.copy(ROOT / "spec/1/viewmodel.schema.json", t)
    print(f"wrote {t}")
if a.api:
    t = ROOT / "java" / f"api-surface-{a.api}.txt"
    if t.exists():
        sys.exit(f"{t.name} exists: a released API baseline is never rewritten")
    shutil.copy(ROOT / "java" / "api-surface.txt", t)
    print(f"wrote {t}")
