# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Language level 1.7 (SPEC 2.15: linked brushing `interact`, the page clock `as-of`; ViewModel contract 1.7) through the V8 path: the Python engine
gives the JVM's answers, because it runs the same bundle. Skipped without mini-racer or a built bundle (python3 tools/js/build_js.py)."""
import pytest

pytest.importorskip("py_mini_racer")
from drishti_rachana.engine import BUNDLE_DIR, Rachana  # noqa: E402

pytestmark = pytest.mark.skipif(not (BUNDLE_DIR / "rachana.tools.js").is_file(), reason="bundle not built (tools/js/build_js.py)")

HEAD = "rachana: 1.7\nsutra: desk-board\nversion: 1\ndata:\n  trades: { rows: [ { id: T-1, desk: Rates, qty: 5 } ], as-of: follow }\n"
GRID = '  - { id: trades, kind: grid, rows: $.trades, columns: [ { label: Trade, bind: "@.id" } ]'


@pytest.fixture(scope="module")
def rachana():
    return Rachana()


def test_1_7_is_a_level_of_the_runtime(rachana):
    lv = rachana.levels()
    assert "1.7" in lv["levels"]
    newest = max(lv["levels"], key=lambda v: tuple(int(x) for x in v.split(".")))
    assert lv["default"] == newest                       # the default is the newest level the runtime knows, whichever that is


def test_the_page_word_a_mapping_and_the_clock_reach_the_view(rachana):
    vm = rachana.view(HEAD + "interact: filter\npanels:\n" + GRID + " }\n  - { id: muted, kind: grid, rows: $.trades, interact: none }\n")["viewModel"]
    by_id = {p["id"]: p for p in vm["panels"]}
    assert by_id["trades"]["interact"] == {"as": "filter"} and by_id["trades"]["asOf"] == "follow"
    assert by_id["muted"]["interact"] == {"as": "none"}
    assert by_id["trades"]["entry"] == "trades"
    assert vm["contract"] == "1.7"


def test_a_sutra_without_the_keys_is_the_view_of_1_6(rachana):
    plain = "sutra: desk-board\nversion: 1\ndata:\n  trades: { rows: [ { id: T-1 } ] }\npanels:\n" + GRID + " }\n"
    assert rachana.view("rachana: 1.7\n" + plain) == rachana.view("rachana: 1.6\n" + plain)


def test_the_keys_below_1_7_are_refused(rachana):
    out = rachana.check(HEAD.replace("rachana: 1.7", "rachana: 1.6") + "panels:\n" + GRID + ", interact: none }\n")
    assert [p["code"] for p in out["problems"]] == ["RCH-2008", "RCH-2008"]


def test_a_mapping_needs_a_page_that_links_and_none_writes_nothing(rachana):
    out = rachana.check(HEAD + "panels:\n" + GRID + ", interact: { brush: pick } }\n")
    assert out["ok"] is False and out["problems"][0]["code"] == "RCH-2012" and "write interact: filter" in out["problems"][0]["message"]
    vm = rachana.view(HEAD + "panels:\n" + GRID + ", interact: none }\n")["viewModel"]
    assert "interact" not in vm["panels"][0]
