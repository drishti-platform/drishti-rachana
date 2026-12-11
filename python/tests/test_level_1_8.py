# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Language level 1.8 (SPEC 2.15: linked brushing `interact`, the page clock `as-of`; ViewModel contract 1.7) through the V8 path: the Python engine
gives the JVM's answers, because it runs the same bundle. Skipped without mini-racer or a built bundle (python3 tools/js/build_js.py)."""
import pytest

pytest.importorskip("py_mini_racer")
from drishti_rachana.engine import BUNDLE_DIR, Rachana  # noqa: E402

pytestmark = pytest.mark.skipif(not (BUNDLE_DIR / "rachana.tools.js").is_file(), reason="bundle not built (tools/js/build_js.py)")

HEAD = "rachana: 1.8\nsutra: desk-board\nversion: 1\ndata:\n  trades: { rows: [ { id: T-1, desk: Rates, qty: 5 } ], as-of: follow }\n"
GRID = '  - { id: trades, kind: grid, rows: $.trades, columns: [ { label: Trade, bind: "@.id" } ]'


@pytest.fixture(scope="module")
def rachana():
    return Rachana()


def test_1_8_is_the_newest_level(rachana):
    assert rachana.levels()["default"] == "1.8"
    assert "1.8" in rachana.levels()["levels"]


def test_the_page_word_a_mapping_and_the_clock_reach_the_view(rachana):
    vm = rachana.view(HEAD + "interact: filter\npanels:\n" + GRID + " }\n  - { id: muted, kind: grid, rows: $.trades, interact: none }\n")["viewModel"]
    by_id = {p["id"]: p for p in vm["panels"]}
    assert by_id["trades"]["interact"] == {"as": "filter"} and by_id["trades"]["asOf"] == "follow"
    assert by_id["muted"]["interact"] == {"as": "none"}
    assert vm["contract"] == "1.7"


def test_a_sutra_without_the_keys_is_the_view_of_1_6(rachana):
    plain = "sutra: desk-board\nversion: 1\ndata:\n  trades: { rows: [ { id: T-1 } ] }\npanels:\n" + GRID + " }\n"
    assert rachana.view("rachana: 1.8\n" + plain) == rachana.view("rachana: 1.6\n" + plain)


def test_the_keys_below_1_8_are_refused(rachana):
    out = rachana.check(HEAD.replace("rachana: 1.8", "rachana: 1.6") + "panels:\n" + GRID + ", interact: none }\n")
    assert [p["code"] for p in out["problems"]] == ["RCH-2008", "RCH-2008"]
