# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The committed JavaScript bundles (python/src/drishti_rachana/bundle) are what every host runs (GenUI sample, the console, Rupaka). A bundle built
before the language level was raised reads an older newest level than the language table says, and every Sutra written at the new level is
refused (RCH-2009). This guard needs only Node (no mini-racer), so it runs everywhere: for BOTH bundles the newest level they read and their
default equal `language` of spec/1/rachana.lang.json (the bundle's levels() is Core's Grammar.LEVELS), and SHA256SUMS names the committed bytes.
When it fails: python3 tools/js/build_js.py, then commit the bundles."""
import hashlib
import json
import re
import shutil
import subprocess
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[2]
BUNDLE = ROOT / "python/src/drishti_rachana/bundle"
LANGUAGE = str(json.loads((ROOT / "spec/1/rachana.lang.json").read_text(encoding="utf-8"))["language"])
NAMES = ("rachana.runtime.js", "rachana.tools.js")
#: the one header line, as tools/js/build_js.py (the writer of the bundles) defines it
HEADER = re.search(r'^HEADER = "(.*)\\n"$', (ROOT / "tools/js/build_js.py").read_text(encoding="utf-8"), re.M).group(1) + "\n"


def levels(name: str) -> dict:
    js = "import(process.argv[1]).then((m) => { m.init('core', '[]'); process.stdout.write(m.levels()); });"
    out = subprocess.run(["node", "-e", js, (BUNDLE / name).resolve().as_uri()], check=True, capture_output=True, text=True, timeout=120).stdout
    return json.loads(out)


def test_node_is_available():
    assert shutil.which("node"), "Node is needed by the bundle guards (it is a build prerequisite of the bundles)"


@pytest.mark.parametrize("name", NAMES)
def test_the_committed_bundle_reads_the_language_table_level(name):
    got = levels(name)
    assert got["default"] == LANGUAGE and got["levels"][-1] == LANGUAGE, \
        f"{name} reads up to {got['levels'][-1]} (default {got['default']}) but spec/1/rachana.lang.json says {LANGUAGE}: the bundle is stale (python3 tools/js/build_js.py)"


def test_the_two_bundles_read_the_same_levels():
    assert levels(NAMES[0]) == levels(NAMES[1])


def test_sha256sums_names_the_committed_bytes():
    sums = dict(reversed(line.split()) for line in (BUNDLE / "SHA256SUMS").read_text(encoding="utf-8").splitlines() if line.strip())
    for name in NAMES:
        assert sums.get(name) == hashlib.sha256((BUNDLE / name).read_bytes()).hexdigest(), f"{name} does not match SHA256SUMS"


@pytest.mark.parametrize("name", NAMES)
def test_the_bundle_starts_with_the_licence_header(name):
    """Every writer of the bundles (tools/js/build_js.py, the lanes of tools/gate/verify_lanes.py) keeps the header line: a build must not rewrite
    a committed bundle without it."""
    assert (BUNDLE / name).read_bytes().startswith(HEADER.encode("utf-8")), f"{name} does not start with the licence header line of tools/js/build_js.py"
