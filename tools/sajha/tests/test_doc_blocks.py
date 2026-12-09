# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The guard: every fragment of the shipped libraries has a see-also naming fragments that exist and a doc that validates against the doc
schema, and the kit asks the bundle for the doc block lint (RCH-2093, the compiler's DocBlockLint, there is no copy of it here). The
lint's own cases and the shipped libraries' lint run on the bundle in Node: js/packages/rachana/test/doc_lint.test.mjs; the cases here
that need V8 in Python are skipped where mini-racer is not installed."""
import glob
import json

import jsonschema
import yaml

from conftest import KIT, ROOT
import pytest

from drishti_rachana_genui import catalogue, checker

FRAGMENTS = sorted(glob.glob(str(ROOT / "libraries" / "*" / "fragments" / "*.fragment.yaml")))


def test_see_also_names_fragments_that_exist_and_docs_fit_the_schema():
    names = {f"{f.split('/')[-3]}/{f.split('/')[-1].split('.v')[0]}" for f in FRAGMENTS}
    defs = json.loads((KIT / "schemas" / "doc.schema.json").read_text())["$defs"]
    v = jsonschema.Draft202012Validator({"$defs": defs, "$ref": "#/$defs/fragment"})
    for f in FRAGMENTS:
        d = yaml.safe_load(open(f, encoding="utf-8").read().replace("%{", "_{"))
        assert [s for s in d["doc"]["see-also"] if s.split("@")[0] not in names] == [], f
        assert [e.message for e in v.iter_errors(d)] == [], f


THIN = """rachana: 1.2
fragment: thin-one
version: 1
doc:
  summary: Bars.
  description: Bars.
  use-when: [bars]
  see-also: [Not A Name]
  surprise: 1
params:
  rows: { type: table, required: true, doc: The rows, columns: { label: { type: text, doc: L }, value: { type: number, doc: V } } }
panels: []
"""


class FakeEngine:
    """Stands in for the V8 engine: the kit's wiring of the bundle's doc lint, without V8."""
    calls: list = []

    def doc_lint(self, text, file, kind, severity):
        self.calls.append((file, kind, severity))
        return [{"code": "RCH-2093", "severity": severity, "message": "x", "path": "/doc/summary",
                 "range": {"start": {"line": 5, "column": 3}}}]


def test_the_kit_asks_the_engine_and_has_no_lint_of_its_own(monkeypatch):
    fake = FakeEngine()
    monkeypatch.setattr(checker, "engine", lambda: fake)
    got = checker.doc_lint(THIN, "thin.yaml", "fragment")
    assert got[0]["file"] == "thin.yaml" and got[0]["path"] == "/doc/summary" and fake.calls == [("thin.yaml", "fragment", "warning")]
    cat = catalogue.Catalogue([{"name": "t", "files": {"fragments/thin-one.v1.fragment.yaml": THIN}}])
    assert [p["path"] for p in cat.problems] == ["/doc/summary"] and cat.problems[0]["file"] == "t/fragments/thin-one.v1.fragment.yaml"
    assert not hasattr(checker, "doclint") and not (KIT / "drishti_rachana_genui" / "doclint.py").exists()


def test_without_the_engine_no_doc_problems_are_invented(monkeypatch):
    monkeypatch.setattr(checker, "engine", lambda: None)
    assert checker.doc_lint(THIN, "thin.yaml", "fragment") == []


def test_the_bundle_reports_a_thin_doc_at_its_place_and_the_shipped_libraries_are_clean():
    pytest.importorskip("py_mini_racer")
    eng = checker.engine()
    if eng is None:
        pytest.skip("the V8 bundle is not built here")
    got = eng.doc_lint(THIN, "thin.yaml", None, "warning")
    assert {"/doc/summary", "/doc/description", "/doc/category", "/doc/use-when/0", "/doc/see-also/0", "/doc/surprise"} <= {p["path"] for p in got}
    assert len(FRAGMENTS) >= 90
    assert [p for f in FRAGMENTS for p in eng.doc_lint(open(f, encoding="utf-8").read(), f, "fragment", "error")] == []


AGG_CALL = __import__("re").compile(r"\b(?:sum|avg|average|count|min|max|group)\s*\(")


def _combines(node, path=""):
    """What a fragment's text says it combines: a call of an aggregate function in any string, or a key `agg` / `totals` set to a value."""
    if isinstance(node, dict):
        for k, v in node.items():
            if k in ("agg", "totals") and v not in (None, False, "", [], {}):
                yield f"{path}/{k}"
            yield from _combines(v, f"{path}/{k}")
    elif isinstance(node, list):
        for i, v in enumerate(node):
            yield from _combines(v, f"{path}/{i}")
    elif isinstance(node, str) and AGG_CALL.search(node):
        yield path


def test_a_fragment_that_combines_figures_declares_doc_aggregates():
    """Drishti refuses a non-additive sum by this mark (a VaR added up): a fragment that sums without it would let one through (R-L1)."""
    bad = []
    for f in FRAGMENTS:
        d = yaml.safe_load(open(f, encoding="utf-8").read().replace("%{", "_{"))
        body = {k: v for k, v in d.items() if k != "doc"}
        body["_doc_example_free"] = None
        where = list(_combines(body))
        if where and not (d.get("doc") or {}).get("aggregates"):
            bad.append((f.split("libraries/")[-1], where[:3]))
    assert bad == []


def test_the_aggregates_guard_sees_a_sum_and_a_totals_key():
    assert list(_combines({"panels": [{"x": "sum(@.A)"}]})) and list(_combines({"with": {"totals": True}}))
    assert not list(_combines({"summary": "the sum of it", "agg": None}))
