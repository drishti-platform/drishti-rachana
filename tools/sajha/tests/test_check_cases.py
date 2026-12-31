# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The source checks of check_sutra over the shared case file tests/fixtures/check_cases.json (Drishti's GenUiCheck reads the same file):
columns and tables are resolved inside a from-expression (sort, filter), and a $.name no data: entry declares is refused."""
import json

import pytest

from conftest import KIT, ROOT
from drishti_rachana_genui import card, checker

CASES = json.loads((KIT / "tests" / "fixtures" / "check_cases.json").read_text())["cases"]


@pytest.mark.parametrize("case", CASES, ids=[c["id"] for c in CASES])
def test_the_source_checks(case):
    r = checker.check(case["sutra"], case["tables"], count=False)
    got = sorted((p["code"], p["path"]) for p in r["problems"] if p.get("severity", "error") == "error" and (p["code"].startswith("RGK-11") or p["code"] == "RGK-135"))
    assert got == sorted((e["code"], e["path"]) for e in case["expect"]), case["description"]
    assert r["ok"] == (not case["expect"])


def _written_level(fid):
    """The level a fragment's own file declares (`rachana:`), so the test follows the libraries when they move up."""
    lib, rest = fid.split("/", 1)
    name, major = rest.split("@")
    text = (ROOT / "libraries" / lib / "fragments" / f"{name}.v{major}.fragment.yaml").read_text()
    return next(ln.split(":", 1)[1].strip() for ln in text.splitlines() if ln.startswith("rachana:"))


def test_the_catalogue_shows_the_level_of_a_fragment(tools):
    top = tools["search_fragments"].execute({"query": "problem list incidents severity", "limit": 3})["results"]
    assert top and all(x["level"] == _written_level(x["id"]) for x in top)
    for fid in ("ops/problem-list@1", "core/ranked-bars@1"):
        assert tools["get_fragment"].execute({"id": fid})["level"] == _written_level(fid)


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


# ---- levels 1.11 and 1.12: the generated-path refusals of the elements and code layers (spec/1/LEVEL-1.11.md 2.19.10, LEVEL-1.12.md 2.20.9) ----
import re
from pathlib import Path

REPO = Path(KIT).resolve().parents[1]
LAYERS = json.loads((REPO / "spec" / "1" / "genui" / "generated-layers-cases.json").read_text())
LAYER_CODES = {"RGK-134", "RGK-210", "RGK-211", "RGK-212", "RGK-213", "RGK-214"}
FIXTURES = REPO / "conformance" / "fixtures" / "elements"


def _manifest(name):
    return json.loads((FIXTURES / name / "drishti_kinds.json").read_text())


def _ladder():
    """The ladder rows and the no-Core-equal list of LEVEL-1.11 2.19.10, read from the text (one home for the table)."""
    text = (REPO / "spec" / "1" / "LEVEL-1.11.md").read_text()
    section = text[text.index("#### 2.19.10"):text.index("#### 2.19.11")]
    rows = re.findall(r"^\| `(el\.[a-z0-9-]+)` \|", section, re.M)
    plain = section[section.index("**No Core equal.**"):]
    plain = plain[:plain.index("\n\n")]
    return rows, re.findall(r"`(el\.[a-z0-9-]+)`", plain)


def _waiting():
    """The ladder rows marked "Offered from Elements 5.3" while the fixture manifest is older: their kinds are not offered yet."""
    text = (REPO / "spec" / "1" / "LEVEL-1.11.md").read_text()
    section = text[text.index("#### 2.19.10"):text.index("#### 2.19.11")]
    later = set(re.findall(r"^\| `(el\.[a-z0-9-]+)` \|.*Offered from Elements 5\.3 \|$", section, re.M))
    version = tuple(int(x) for x in _manifest("kinds-format-1")["elementsVersion"].split(".")[:2])
    return later if version < (5, 3) else set()


@pytest.mark.parametrize("case", LAYERS["cases"], ids=[c["id"] for c in LAYERS["cases"]])
def test_a_layer_case_stands(case):
    """Each case names known kinds of its fixture and expects only the layer codes; the answers are verified once the checker has them."""
    assert {e["code"] for e in case["expect"]} <= LAYER_CODES, case["id"]
    ctx = case["context"]
    if "elements" in ctx:
        kinds = {m["kind"] for m in _manifest(ctx["elements"])["kinds"]}
        for k in re.findall(r"kind: (el\.[a-z0-9-]+)", case["sutra"]):
            assert k in kinds, f"{case['id']}: {k} is not a kind of {ctx['elements']}"
        assert set(ctx.get("offered", [])) <= kinds


def test_every_offered_kind_is_on_the_ladder_or_has_no_core_equal():
    rows, plain = _ladder()
    offered = {m["kind"] for m in _manifest("kinds-format-1")["kinds"] if m["genui"] == "offered"}
    assert not set(rows) & set(plain), "a kind both on the ladder and without a Core equal"
    missing = offered - set(rows) - set(plain)
    assert not missing, f"offered kinds in neither list of LEVEL-1.11 2.19.10: {sorted(missing)}"
    assert not (set(rows) | set(plain)) - offered - _waiting(), "the ladder names a kind the manifest does not offer"


def test_every_ladder_row_has_a_refusal_case():
    rows, _ = _ladder()
    refused = set()
    for c in LAYERS["cases"]:
        if any(e["code"] == "RGK-210" for e in c["expect"]):
            refused |= set(re.findall(r"kind: (el\.[a-z0-9-]+)", c["sutra"]))
    waiting = _waiting()
    assert set(rows) - waiting <= refused, f"ladder rows without an RGK-210 case: {sorted(set(rows) - waiting - refused)}"


def _el(kind, props, data=None):
    """card.generated_check of one element panel of ``kind``, offered by a manifest of Elements 5.3 (the four kinds it offers)."""
    p = {"id": "e", "kind": kind, "props": props}
    if data:
        p["data"] = data
    ctx = {"layers": ["sutra", "elements"], "offered": [kind], "manifest": {kind: {"kind": kind, "genui": "offered"}}}
    return [(x["code"], x["path"]) for x in card.generated_check({"panels": [p]}, ctx)]


@pytest.mark.parametrize("kind,props,data,core", [
    ("el.tree", {"title": "Books", "mode": "grid"}, {"data": "$.books"}, True),
    ("el.tree", {"title": "Books", "mode": "sunburst"}, {"data": "$.books"}, False),
    ("el.tree", {"title": "Books", "editable": True}, {"data": "$.books"}, False),
    ("el.tabs", {"tabs": [{"id": "a", "label": "A"}, {"id": "b", "label": "B"}], "label": "Views"}, None, True),
    ("el.tabs", {"tabs": [{"id": "a", "label": "A"}], "orientation": "vertical"}, None, False),
    ("el.split", {"panes": [{"id": "l"}, {"id": "r"}], "direction": "horizontal"}, None, True),
    ("el.split", {"panes": [{"id": "t"}, {"id": "b"}], "direction": "vertical"}, None, False),
    ("el.split", {"panes": [{"id": "a"}, {"id": "b"}, {"id": "c"}]}, None, False),
    ("el.accordion", {"sections": [{"id": "a", "title": "A"}], "collapsible": True}, None, True),
    ("el.accordion", {"sections": [{"id": "a", "title": "A"}], "single": True}, None, False),
])
def test_elements_5_3_ladder_rows(kind, props, data, core):
    """LEVEL-1.11 2.19.10, the rows offered from Elements 5.3: refused (RGK-210) when Core's tree, tabs, layout.split or layout.sections
    covers everything written; anything beyond climbs."""
    assert _el(kind, props, data) == ([("RGK-210", "/panels/0/kind")] if core else [])


def _closed(schema):
    return isinstance(schema, dict) and schema.get("type") == "object" and schema.get("additionalProperties") is False


def _detail_stands(detail, defs):
    """The event detail forms of LEVEL-1.11 2.19.1: a closed object, null, a $ref to a closed object, anyOf of one closed object and null."""
    if _closed(detail) or detail == {"type": "null"}:
        return True
    if set(detail) == {"$ref"}:
        return _closed(defs.get(detail["$ref"].rsplit("/", 1)[-1]))
    alts = detail.get("anyOf")
    if isinstance(alts, list) and len(alts) == 2 and {"type": "null"} in alts:
        other = alts[0] if alts[1] == {"type": "null"} else alts[1]
        return _closed(other) or (set(other) == {"$ref"} and _closed(defs.get(other["$ref"].rsplit("/", 1)[-1])))
    return False


def _left_out_for_details(name):
    """The kinds a profile built from fixture `name` leaves out for their details (a kind with use or slots is kept: it answers RCH-2161)."""
    manifest, out = _manifest(name), []
    for m in manifest["kinds"]:
        if m.get("use") or m.get("slots") or m.get("stability") != "stable":
            continue
        defs = json.loads((FIXTURES / name / m["schema"].split("#")[0]).read_text()).get("$defs", {})
        if not all(_detail_stands(e["detail"], defs) for e in m["eventDetail"].values()):
            out.append((m["kind"], m["genui"]))
    return out


def test_no_offered_kind_is_left_out_for_its_details():
    """An offered kind left out for its details is a defect of the Elements release (LEVEL-1.11 2.19.1). The fixture is the release
    candidate (elementsVersion 5.0.0) until it is copied again at the release tag; from then on it leaves out no kind at all."""
    left = _left_out_for_details("kinds-format-1")
    assert not [k for k, g in left if g == "offered"], left
    if _manifest("kinds-format-1")["elementsVersion"] != "5.0.0":
        assert not left, f"the fixture copied at the release tag leaves out kinds for their details: {left}"
    assert [k for k, _ in _left_out_for_details("synthetic-format-1")] == ["el.test-open"]
