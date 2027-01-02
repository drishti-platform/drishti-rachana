# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The generated references cannot drift (thorough-docs gate): the key reference and the fragment reference and GenUI catalogue are
current with the grammar and the libraries, and every fragment carries the facts an agent needs."""
import json
import subprocess
import sys
from pathlib import Path

import pytest

pytest.importorskip("yaml")
ROOT = Path(__file__).resolve().parents[2]


@pytest.mark.parametrize("tool", ["rachana_keys.py", "fragment_catalogue.py", "problem_codes.py", "kit_reference.py"])
def test_generated_docs_are_current(tool):
    r = subprocess.run([sys.executable, str(ROOT / "tools" / "docs" / tool)], capture_output=True, text=True)
    assert r.returncode == 0, r.stderr


def test_every_key_has_words():
    keys = json.loads((ROOT / "docs" / "rachana-keys.json").read_text(encoding="utf-8"))["sections"]
    assert [f"{s}.{k['key']}" for s, v in keys.items() for k in v["keys"] if not k["use"]] == []


def test_catalogue_is_complete():
    cat = json.loads((ROOT / "docs" / "fragment-catalogue.json").read_text(encoding="utf-8"))
    files = list(ROOT.glob("libraries/*/fragments/*.fragment.yaml"))
    assert len(cat["fragments"]) == len(files) > 0
    for f in cat["fragments"]:
        assert f["summary"] and f["params"] is not None and f["sutra_example"], f["id"]
    assert cat["kinds"] and cat["sections"] and cat["constraints"]
    for lib in cat["libraries"]:
        assert (ROOT / "docs" / "fragments" / f"{lib}.md").is_file()
