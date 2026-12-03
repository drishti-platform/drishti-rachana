# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The ranking cases shared by the two rankers (tests/fixtures/ranking_cases.json; Drishti's GenUiCatalogue reads a copy): query + tables ->
the first result's id, its fit coverage and its ready use. A null expectation is not asserted."""
import json

import pytest

from conftest import KIT

CASES = json.loads((KIT / "tests" / "fixtures" / "ranking_cases.json").read_text())["cases"]


@pytest.mark.parametrize("case", CASES, ids=[c["name"] for c in CASES])
def test_the_ranking_case(tools, case):
    r = tools["search_fragments"].execute({"query": case["query"], "tables": case["tables"]})["results"][0]
    if case.get("first"):
        assert r["id"] == case["first"]
    if case.get("coverage") is not None:
        assert r["fit"]["coverage"] == case["coverage"]
    if case.get("use"):
        assert r["use"] == case["use"]
    if case.get("useWith"):
        assert r["use"]["with"] == case["useWith"]
    if case.get("useRowsColumns"):
        assert r["use"]["with"]["rows"]["columns"] == case["useRowsColumns"]
