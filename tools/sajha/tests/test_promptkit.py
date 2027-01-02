# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The prompt kit: current with the language, within its token budgets, every snippet a conformance case, every example inside the GenUI
kit's rules with no warning, and served as resources and a prompt."""
import json
import re
import subprocess
import sys

import yaml

from conftest import ROOT
from drishti_rachana_genui import checker, promptkit

KIT = ROOT / "spec" / "1" / "ai"
sys.path.insert(0, str(ROOT / "tools" / "docs"))
import prompt_kit  # noqa: E402


def test_the_kit_is_current():
    done = subprocess.run([sys.executable, str(ROOT / "tools" / "docs" / "prompt_kit.py"), "--check"], capture_output=True, text=True)
    assert done.returncode == 0, done.stderr


def tokens(path):
    return len(path.read_text(encoding="utf-8")) / 4                 # the usual estimate for English and code


def test_the_cards_keep_their_budgets():
    limits = {"grammar-card.md": 1500, "functions.md": 2500, "system.md": 400, "fix-guide.md": 800}
    assert all(tokens(KIT / n) <= m for n, m in limits.items()), {n: tokens(KIT / n) for n in limits}
    assert max(tokens(p) for p in (KIT / "kinds").glob("*.md")) <= 300


def test_every_snippet_is_a_conformance_case():
    cases = yaml.safe_load(prompt_kit.SUITE.read_text(encoding="utf-8"))["cases"]
    sutras = [c["sutra"] for c in cases]
    for card in (KIT / "kinds").glob("*.md"):
        for block in re.findall(r"```yaml\n(.*?)```", card.read_text(encoding="utf-8"), re.S):
            assert any(block.replace("- ", "  - ", 1) in s for s in sutras), f"{card.name}: a snippet no case compiles"
    for example in (KIT / "examples").glob("*.sutra.yaml"):
        body = example.read_text(encoding="utf-8").split("\n", 1)[1]
        assert any(body.replace("\nversion: 1\n", "\nversion: 1\nmatch: { kind: case }\n", 1) == s for s in sutras), example.name


def test_every_example_passes_the_kits_rules_on_its_tables(kit):
    for ex in yaml.safe_load((ROOT / "tools" / "docs" / "prompt_kit" / "examples.yaml").read_text(encoding="utf-8")):
        tables = {t: {"columns": [{"name": c, "type": k} for c, k in cols.items()]} for t, cols in ex["tables"].items()}
        found = checker.check(ex["sutra"], tables, count=False)["problems"]
        assert [p for p in found if p["code"] not in ("RGK-150", "RCH-2093")] == [], f"{ex['intent']}/{ex['name']}: {found}"


def test_resources_and_the_prompt(kit):
    listed = {r["uri"] for r in promptkit.resources()}
    assert "rachana://spec/1/grammar-card" in listed and "rachana://spec/1/kinds/table" in listed
    for uri in listed:
        assert promptkit.read(uri)["text"]
    assert "ranking" in "".join(listed) and "intent: ranking" in promptkit.read("rachana://spec/1/examples/ranking")["text"]
    json.loads(promptkit.read("rachana://spec/1/schema")["text"])
    assert promptkit.read("rachana://spec/1/kinds/../../../LICENSE") is None
    text = promptkit.prompt("revenue by region")["messages"][0]["content"]["text"]
    assert text.rstrip().endswith("revenue by region") and "{ id:" in text
