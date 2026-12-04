# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The source checks of check_sutra over the shared case file tests/fixtures/check_cases.json (Drishti's GenUiCheck reads the same file):
columns and tables are resolved inside a from-expression (sort, filter), and a $.name no data: entry declares is refused."""
import json

import pytest

from conftest import KIT
from rachana_genui import checker

CASES = json.loads((KIT / "tests" / "fixtures" / "check_cases.json").read_text())["cases"]


@pytest.mark.parametrize("case", CASES, ids=[c["id"] for c in CASES])
def test_the_source_checks(case):
    r = checker.check(case["sutra"], case["tables"], count=False)
    got = sorted((p["code"], p["path"]) for p in r["problems"] if p.get("severity", "error") == "error" and p["code"].startswith("RGK-11"))
    assert got == sorted((e["code"], e["path"]) for e in case["expect"]), case["description"]
    assert r["ok"] == (not case["expect"])


def test_the_catalogue_shows_the_level_of_a_fragment(tools):
    top = tools["search_fragments"].execute({"query": "problem list incidents severity", "limit": 3})["results"]
    assert all(x["level"] == "1.3" for x in top)
    assert tools["get_fragment"].execute({"id": "ops/problem-list@1"})["level"] == "1.3"
    assert tools["get_fragment"].execute({"id": "core/ranked-bars@1"})["level"] == "1.3"


PROSE = """rachana: 1.3
sutra: prose
version: 1
libraries: [core@1]
title: { id: "'Prose'" }
data:
  sales: { table: sales }
panels:
  - { use: core/data-table@1, with: { title: "'Compare to $.budget and $.sales.X'", rows: "$.sales", columns: [{ label: A, bind: "@.REGION" }] } }
"""
SALES = {"sales": {"columns": [{"name": "REGION", "type": "text"}]}}


def _codes(sutra):
    return sorted(p["code"] for p in checker.check(sutra, SALES, count=False)["problems"] if p["code"].startswith("RGK-11"))


def test_a_reference_inside_quoted_prose_names_no_data_entry():
    assert _codes(PROSE) == []
    assert _codes(PROSE.replace("rows: \"$.sales\"", "rows: \"$.nope\"")) == ["RGK-113"]        # a real reference is still refused
    assert checker.unquoted("a '$.x' b \"$.y\" $.z") == "a '' b '' $.z"
