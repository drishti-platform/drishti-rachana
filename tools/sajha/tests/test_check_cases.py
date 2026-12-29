# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The source checks of check_sutra over the shared case file tests/fixtures/check_cases.json (Drishti's GenUiCheck reads the same file):
columns and tables are resolved inside a from-expression (sort, filter), and a $.name no data: entry declares is refused."""
import json

import pytest

from conftest import KIT
from drishti_rachana_genui import checker

CASES = json.loads((KIT / "tests" / "fixtures" / "check_cases.json").read_text())["cases"]


@pytest.mark.parametrize("case", CASES, ids=[c["id"] for c in CASES])
def test_the_source_checks(case):
    r = checker.check(case["sutra"], case["tables"], count=False)
    got = sorted((p["code"], p["path"]) for p in r["problems"] if p.get("severity", "error") == "error" and (p["code"].startswith("RGK-11") or p["code"] == "RGK-135"))
    assert got == sorted((e["code"], e["path"]) for e in case["expect"]), case["description"]
    assert r["ok"] == (not case["expect"])


def _written_level(library: str, name: str) -> str:
    """The level a library fragment declares in its own file (the catalogue must show exactly that, whatever level the libraries are at)."""
    src = KIT.parents[1] / "libraries" / library / "fragments" / f"{name}.v1.fragment.yaml"
    if not src.exists():
        pytest.skip("libraries not present")
    return next(line.split(":", 1)[1].strip() for line in src.read_text(encoding="utf-8").splitlines() if line.startswith("rachana:"))


def test_the_catalogue_shows_the_level_of_a_fragment(tools):
    top = tools["search_fragments"].execute({"query": "problem list incidents severity", "limit": 3})["results"]
    assert top and all(x["level"] == _written_level(*x["id"].split("@")[0].split("/")) for x in top)
    assert tools["get_fragment"].execute({"id": "ops/problem-list@1"})["level"] == _written_level("ops", "problem-list")
    assert tools["get_fragment"].execute({"id": "core/ranked-bars@1"})["level"] == _written_level("core", "ranked-bars")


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


# ---- RGK-131..134: what a generated Sutra may not write (SPEC 2.12) ----
BASE = """rachana: %s
sutra: gen
version: 1
libraries: [core@1]
%s
panels:
%s
"""
OK_PANELS = """  - { id: t, kind: table, title: T, rows: [{a: 1}], columns: [{label: A, bind: "@.a"}] }
  - { id: g, kind: group, panels: [ { id: m, kind: prose, text: hi } ] }"""


def _got(extra="", panels=OK_PANELS, level="1.4"):
    r = checker.check(BASE % (level, extra, panels), None, count=False)
    return sorted((p["code"], p["path"]) for p in r["problems"] if p["code"].startswith("RGK-13") and p["code"] != "RGK-130")


def test_a_clean_generated_sutra_gets_none():
    assert _got() == []


def test_rgk131_page_block():
    assert _got("page: { title: x }") == [("RGK-131", "/page")]


def test_rgk132_chrome_reports_both():
    assert _got("page: { chrome: bare }") == [("RGK-131", "/page"), ("RGK-132", "/page/chrome")]


def test_rgk133_overlays_and_effects():
    panels = """  - { id: t, kind: table, title: T, rows: [{a: 1}], columns: [{label: A, bind: "@.a"}],
      on: { row-click: [ { set: { state: p, to: "@.a" } }, { open: about } ] },
      actions: [ { label: Go, do: [ { close: true } ] } ],
      row-actions: [ { label: R, do: [ { open: x } ] } ] }"""
    got = _got("overlays: [ { id: about, kind: dialog, panels: [] } ]\npage: { tools: [ { id: n, label: N, do: [ { open: x } ] } ] }",
               panels)
    assert ("RGK-133", "/overlays") in got
    assert ("RGK-133", "/panels/0/on/row-click/1") in got
    assert ("RGK-133", "/panels/0/actions/0/do/0") in got
    assert ("RGK-133", "/panels/0/row-actions/0/do/0") in got
    assert ("RGK-133", "/page/tools/0/do/0") in got


def test_rgk134_host_kinds_nested_and_at_1_3():
    panels = """  - { id: a, kind: bi.report, title: R }
  - { id: b, kind: links }
  - { id: g, kind: group, panels: [ { id: p, kind: provenance } ] }
  - { id: s, kind: tabs, each: "[1]", panels: [ { id: c, kind: bi.chart } ] }"""
    assert _got(panels=panels, level="1.3") == [("RGK-134", "/panels/0/kind"), ("RGK-134", "/panels/1/kind"),
                                                ("RGK-134", "/panels/2/panels/0/kind"), ("RGK-134", "/panels/3/panels/0/kind")]


def test_core_kinds_match_the_spec():
    spec = ROOT_SPEC = KIT.parents[1] / "spec" / "1" / "rachana.lang.json"
    if not spec.exists():
        pytest.skip("spec not present")
    kinds = {k["name"] for k in json.loads(spec.read_text())["panelKinds"] if k["profile"] == "core"}
    assert kinds == set(checker.CORE_KINDS)
