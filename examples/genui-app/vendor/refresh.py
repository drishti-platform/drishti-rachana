#!/usr/bin/env python3
# Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
"""Re-vendor the application's libraries from sibling checkouts, mechanically (the one script of this folder that reaches outside it,
and only through the paths you give it):

    python vendor/refresh.py --rachana PATH_TO_RACHANA_CHECKOUT --elements PATH_TO_ELEMENTS_CHECKOUT [--elements-dist DIST_FOLDER]

  --rachana         a checkout of the Rachana repository: its JavaScript bundles, runtime sources, Python package, GenUI kit, libraries
                    (core, finance, ops) and the language tables are copied under vendor/rachana/
  --elements        a checkout of the Drishti Elements repository: its release tree (tools/elements/cli.py dist) and the one-file pack
                    (cli.py pack --libs all --maps --data) are built into a scratch folder and copied, whole, under
                    vendor/drishti-elements/<version>/ (the older version folder is removed)
  --elements-dist   use a release tree already built by `cli.py dist` (and its sibling pack folder, if any) instead of building one

It records what it copied (repository, branch, commit, date) in vendor/VERSIONS.json; update vendor/VENDOR.md's table from it. Nothing is
installed and nothing is fetched from a network: both inputs are folders you already have."""
from __future__ import annotations

import argparse
import json
import shutil
import subprocess
import sys
import tempfile
import time
from pathlib import Path

HERE = Path(__file__).resolve().parent
LIBRARIES = ("core", "finance", "ops")


def git(repo: Path, *args: str) -> str:
    try:
        return subprocess.run(["git", "-C", str(repo), *args], capture_output=True, text=True, check=True).stdout.strip()
    except (OSError, subprocess.CalledProcessError):
        return ""


def replace(src: Path, dst: Path, ignore=None) -> None:
    if dst.exists():
        shutil.rmtree(dst) if dst.is_dir() else dst.unlink()
    dst.parent.mkdir(parents=True, exist_ok=True)
    shutil.copytree(src, dst, ignore=ignore) if src.is_dir() else shutil.copy2(src, dst)


def clean(_dir, names):
    return [n for n in names if n in ("__pycache__", ".pytest_cache") or n.endswith(".pyc")]


def vendor_rachana(r: Path) -> dict:
    out = HERE / "rachana"
    need = [r / "js/packages/rachana/src", r / "python/src/drishti_rachana/bundle/rachana.runtime.js", r / "python/src/drishti_rachana/bundle/rachana.tools.js",
            r / "python/src/drishti_rachana/bundle/SHA256SUMS", r / "tools/sajha/rachana_genui", r / "tools/sajha/schemas", r / "libraries", r / "LICENSE"]
    missing = [str(p) for p in need if not p.exists()]
    if missing:
        sys.exit("not a Rachana checkout, missing: " + ", ".join(missing))
    replace(r / "js/packages/rachana/src", out / "js/src")
    (out / "js/bundle").mkdir(parents=True, exist_ok=True)
    for f in ("rachana.runtime.js", "rachana.tools.js", "SHA256SUMS"):
        shutil.copy2(r / "python/src/drishti_rachana/bundle" / f, out / "js/bundle" / f)
    replace(r / "python/src/drishti_rachana", out / "python/drishti_rachana", ignore=lambda d, n: clean(d, n) + (["bundle"] if Path(d).name == "drishti_rachana" else []))
    replace(r / "tools/sajha/rachana_genui", out / "kit/rachana_genui", ignore=clean)
    replace(r / "tools/sajha/schemas", out / "kit/schemas")
    for lib in LIBRARIES:
        replace(r / "libraries" / lib, out / "libraries" / lib)
    (out / "spec").mkdir(exist_ok=True)
    for f in ("rachana.lang.json", "sutra.schema.json"):
        shutil.copy2(r / "spec/1" / f, out / "spec" / f)
    shutil.copy2(r / "LICENSE", out / "LICENSE")
    return {"repository": "drishti-rachana", "path_given": r.name, "branch": git(r, "rev-parse", "--abbrev-ref", "HEAD"), "commit": git(r, "rev-parse", "HEAD"),
            "python_package_version": next((ln.split('"')[1] for ln in (r / "python/pyproject.toml").read_text().splitlines() if ln.startswith("version")), "")}


def vendor_elements(e: Path | None, dist: Path | None) -> dict:
    scratch = Path(tempfile.mkdtemp(prefix="genui-elements-"))
    try:
        if dist is None:
            cli = e / "tools/elements/cli.py"
            if not cli.is_file():
                sys.exit(f"not an Elements checkout: {cli} is missing")
            subprocess.run([sys.executable, str(cli), "dist", "--out", str(scratch / "dist")], check=True)
            dist = scratch / "dist"
            version = next(d for d in dist.iterdir() if d.is_dir()).name.replace("drishti-elements-", "")
            subprocess.run([sys.executable, str(cli), "pack", "--libs", "all", "--maps", "--data", "--label", version, "--out", str(scratch / "pack")], check=True)
            pack = scratch / "pack"
        else:
            pack = dist.parent / "pack"
        tree = next(d for d in dist.iterdir() if d.is_dir() and d.name.startswith("drishti-elements-"))
        version = tree.name.replace("drishti-elements-", "")
        target = HERE / "drishti-elements"
        if target.exists():
            shutil.rmtree(target)
        shutil.copytree(tree, target / version)
        for f in ("drishti-elements.js", "drishti-elements.css", "drishti-elements-pack.json"):    # the one-file pack the page loads, beside the whole tree
            if (pack / f).is_file():
                shutil.copy2(pack / f, target / version / f)
        return {"repository": "drishti-elements", "version": version, "branch": git(e, "rev-parse", "--abbrev-ref", "HEAD") if e else "",
                "commit": git(e, "rev-parse", "HEAD") if e else ""}
    finally:
        shutil.rmtree(scratch, ignore_errors=True)


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--rachana", type=Path)
    ap.add_argument("--elements", type=Path)
    ap.add_argument("--elements-dist", type=Path)
    a = ap.parse_args()
    if not (a.rachana or a.elements or a.elements_dist):
        ap.error("give --rachana and/or --elements")
    record = {"date": time.strftime("%Y-%m-%d")}
    if a.rachana:
        record["rachana"] = vendor_rachana(a.rachana.resolve())
    if a.elements or a.elements_dist:
        record["elements"] = vendor_elements(a.elements.resolve() if a.elements else None, a.elements_dist.resolve() if a.elements_dist else None)
    path = HERE / "VERSIONS.json"
    old = json.loads(path.read_text()) if path.is_file() else {}
    path.write_text(json.dumps({**old, **record}, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(record, indent=2))
    print("done: run the tests (pytest), then update vendor/VENDOR.md from VERSIONS.json")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
