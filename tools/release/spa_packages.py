#!/usr/bin/env python3
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see LICENSE.
"""The two files a JavaScript application takes Rachana from (docs/RACHANA_IN_SPA.md); nothing goes to a registry.

    python3 tools/release/spa_packages.py <version> [<folder>]        # default folder: dist/

  drishti-rachana-<version>.tgz          what `npm install ./<file>` takes: package.json, src/, dist/ (the compiler bundles)
  drishti-rachana-<version>-browser.zip  one folder to serve as it is: the bundles, src/, Drishti Elements and Apache Arrow (vendored)
The bundles are the committed ones of the Python package, which tools/js/build_js.py writes; release.py calls this after building them.
"""
import io
import json
import sys
import tarfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
PACKAGE = ROOT / "js" / "packages" / "rachana"
BUNDLES = ROOT / "python" / "src" / "drishti_rachana" / "bundle"
NAMES = ("rachana.runtime.js", "rachana.tools.js")
VENDORED = ("drishti-elements", "apache-arrow")


def _tree(folder: Path, at: str) -> dict[str, bytes]:
    return {f"{at}/{f.relative_to(folder).as_posix()}": f.read_bytes() for f in sorted(folder.rglob("*")) if f.is_file()}


def build(version: str, out: Path) -> list[Path]:
    """Writes both files into out and returns their paths."""
    out.mkdir(parents=True, exist_ok=True)
    source = _tree(PACKAGE / "src", "src")
    licence = {"LICENSE": (ROOT / "LICENSE").read_bytes()}
    bundles = {name: (BUNDLES / name).read_bytes() for name in NAMES}

    manifest = json.loads((PACKAGE / "package.json").read_text(encoding="utf-8"))
    manifest.update(version=version, license="SEE LICENSE IN LICENSE")
    npm = {"package.json": (json.dumps(manifest, indent=2) + "\n").encode(), "README.md": (PACKAGE / "README.md").read_bytes(),
           **licence, **source, **{f"dist/{name}": data for name, data in bundles.items()}}
    tgz = out / f"drishti-rachana-{version}.tgz"
    with tarfile.open(tgz, "w:gz") as tar:
        for name, data in npm.items():
            info = tarfile.TarInfo(f"package/{name}")            # the folder npm expects inside a package file
            info.size, info.mode = len(data), 0o644
            tar.addfile(info, io.BytesIO(data))

    browser = {**licence, **source, **bundles}
    for library in VENDORED:
        browser.update(_tree(ROOT / "js" / "vendor" / library, f"vendor/{library}"))
    archive = out / f"drishti-rachana-{version}-browser.zip"
    with zipfile.ZipFile(archive, "w", zipfile.ZIP_DEFLATED) as z:
        for name, data in browser.items():
            z.writestr(f"drishti-rachana-{version}-browser/{name}", data)
    return [tgz, archive]


def main(argv: list[str]) -> None:
    if len(argv) not in (2, 3):
        sys.exit(__doc__)
    for path in build(argv[1], Path(argv[2]) if len(argv) == 3 else ROOT / "dist"):
        print(path)


if __name__ == "__main__":
    main(sys.argv)
