#!/usr/bin/env python3
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see LICENSE.
"""The "schema never drifts" guard: every Sutra of the conformance cases and of the examples that the compiler accepts must validate
against the published spec/1/sutra.schema.json.

A schema generated from the grammar can still miss a construct (1.0.1: top-level state, data, libraries, let and functions, a panel's
on and actions were absent). The compiler is the truth, so a Sutra that compiles and does not validate is a schema bug.

Checked: the `sutra` of each conformance case that is not expected to fail (expect.ok is not false, and no problem is expected), and
every examples/**/*.sutra.yaml and libraries/**/examples/*.sutra.yaml. The Drishti profile's top-level keys (match, domain) are
dropped first, and a Sutra that uses a profile construct (its panel kinds, source forms, form.save) is left out: the published schema is
Core's. LENIENT names the few places where the compiler ignores a value.

    python3 tools/conformance/schema_cases.py          exit 1 on the first drift, naming each file and case
The other direction (1.0.1 patch gate): a schema must not become looser than the compiler. MUST_REFUSE names the conformance cases the
compiler refuses for the type or shape of a value; each must FAIL validation. Of all refused cases (the Drishti profile's left out),
most are semantic (an unknown field, a bad reference: no schema can see them) and validate by design; their number may not grow past
REFUSED_BUT_VALID_MAX, so any loosening is seen. LENIENT may not grow past LENIENT_MAX.

Also: the examples of the Data Protocol's and the ViewModel contract's JSON Schemas (schema_examples.yaml): each valid instance must
validate and each invalid one must not.

Needs PyYAML and jsonschema (requirements.txt)."""
import json
import sys
from pathlib import Path

import jsonschema
import jsonschema.exceptions
import yaml

sys.path.insert(0, str(Path(__file__).resolve().parent))
from rachana_conformance import CoreLoader  # noqa: E402  (YAML 1.2 core: `on` is text, not true)

ROOT = Path(__file__).resolve().parents[2]
PROFILE_KEYS = {"match", "domain"}                     # Drishti profile: a Sutra's top-level keys
PROFILE_KINDS = {"links", "provenance"}                # Drishti profile: its panel kinds
USE_KEYS = {"use", "with", "as", "slots", "on", "source", "when", "requires", "waits", "refresh", "section", "collapsible", "order", "phone",
            "emits", "children", "span", "height", "area", "form"}   # what a use carries itself; any other key is a profile key passed through (profile-keys: pass)
PROFILE_SOURCE = {"kind", "id", "search", "pack", "params", "as-of", "model"}   # Drishti profile: the entity form of a panel's source

# Refused by the compiler (RCH-2029, a value of the wrong type or range) and so also by the schema: "<file>#<case id>".
MUST_REFUSE = (
    "conformance/1/problem/strict-sutra.yaml#table-rows-5",
    "conformance/1/problem/strict-sutra.yaml#table-limit-many",
    "conformance/1/problem/strict-sutra.yaml#table-limit-negative",
)
REFUSED_BUT_VALID_MAX = 309   # compiler-refused cases that validate (semantic problems); 196 = 194 + two semantic refusals the schema cannot see (nine states with url: true; requires: inside a tab) of 2.8; 217 = 196 + the twenty-one semantic refusals of level 1.4 part A (problem/level-1-4: argument bounds and names, group depth and keys, prose and image addresses, row-actions on a grid, sub on a kv column, plural arity; levels-1-4: a column sub below 1.4); 231 = 217 + the fourteen semantic refusals of level 1.4 part B (problem/level-1-4-b: open or close naming no overlay, an overlay opening itself, an overlay panel id of the screen, a tool setting a control, a duplicate notice id, the password and hidden field rules, accept on a text field, a host kind's options, keys, triggers and place, a screen-only key in a fragment or block); 233 = 231 + two of 2.11.17 (an actions parameter that is not a list of actions; the type actions in a fragment of 1.3); 235 = 233 + two of 2.11.18 (a panel id two fragments bring; @.variant-id over a hyphenated column); otherwise only shrinks: lower it when it does; 238 = 235 + three of 2.11.8 and 2.11.19 (a route link on a kv column; a link argument that does not compile; string and join as reserved names below 1.4); 241 = 238 + three of 2.11.21 (an initial or a label that reads a control; a password with an initial; an initial in a table form); 243 = 241 + two of 2.11.22 (a submit in a Sutra with no controls; a landmark label or a caption that does not compile as a template); 244 = 243 + one of 2.13.1 (a live mapping on an entry with no key); 250 = 244 + six of 2.13.3 (row-model on a tree, a table with children, a live panel, a table, a grid over a server-held entry; below level 1.5); 256 = 250 + six of 2.15 (interact and as-of below level 1.7: three; a by naming a field the panel's rows lack; interact inside a tab; an as-of date that is not a day); 259 = 256 + three of 2.15 (GL1: a panel mapping on a page that links nothing: two; an interact.to naming no panel); 266 = 259 + seven of 2.15.8 (the chart types and keys of 1.7 below 1.7: two; a combo without secondary; secondary on another type; a box or a funnel or a calendar with the wrong count of figures; a key the type does not take); 272 = 266 + six of 2.15.9 (goodWhen with deltaTone, or without a delta; totalFrom without a total column, or on a tree; bar, heat or icon on a column of another kind or of a tree; a histogram of bins with one of from, to, count missing, or with value or bins); 279 = 272 + seven of 2.15.8a (last on line or area, over rows that are no live entry, on a date-less x, with a default that is none of the choices or an unknown key; a live or grid pivot with filters and mode, a field the rows lack, too many levels or values); 283 = 279 + four of 2.15.10 (the matrix words: agg none with a figure that is no aggregate call, agg none without totalsFrom, totalsFrom without agg none, the words below level 1.7); 297 = 283 +6 keys17b cases the schema cannot express (a cell icon or templated tone and subtotalsAt with rowSubtotals false without agg none or subtotals, tree toneBy outside sunburst and icicle, the valueIcon and toneBy words below 1.7: each is a dependency between keys or a level), +8 keys17d grid-layout level and dependency cases (one of them was counted as refused-by-schema only while the schema lacked pivot.columnTotals); 299 = 297 +2 keys17c cases (smooth outside line, area and combo; labels below 1.7: a key against the chart type, a level); 309 = 299 +10 of 2.16.2 to 2.16.4 (level 1.8: a map drill on a region map, outliers or count on another chart type or below 1.8, bucket below 1.8 or without last or wider than the narrowest window: each a level or a dependency between keys); all verified semantic; the type and range refusals (bar yes, middle, an unknown figure key) fail validation
LENIENT_MAX = 3               # only shrinks

# Where the compiler is more lenient than the grammar it documents (a value it ignores or does not check): not schema gaps.
# This list only shrinks; each entry is "<file>#<case id>" with the reason.
LENIENT = {
    "conformance/1/problem/coverage-valid.yaml#column-link-and-tone": "a column's link: an object is read as not-true",
    "conformance/1/problem/coverage-valid.yaml#table-more-total-labels-highlight-link": "a column's total: 'sum' is read as not-true",
    "conformance/1/sutra/binder/live.yaml#a-live-blotter": "fmt: number is not a format name; a live panel's column does not check it",
}


# 1.1.0 gate: a Sutra's doc is the loose form (nothing required, other keys allowed, no length limit), as in 1.0.1. The compiler accepts
# each of these (thinness is the RCH-2093 lint, never a refusal), so each must validate.
BASE = "rachana: 1.2\nsutra: doc-case\nversion: 1\n"
DOC_CASES = {
    "doc-without-summary": BASE + "doc:\n  description: Shows the sales.\npanels: []\n",
    "doc-with-an-authors-key": BASE + "doc:\n  summary: Sales.\n  purpose: x\npanels: []\n",
    "doc-summary-over-120": BASE + "doc:\n  summary: " + "long " * 40 + "\npanels: []\n",
}


def uses_profile(node):
    """True when the Sutra holds a construct of the Drishti profile (the published schema is Core's)."""
    if isinstance(node, dict):
        if isinstance(node.get("kind"), str) and (node.get("kind") in PROFILE_KINDS or "." in node.get("kind")) and "id" in node:   # a host kind (SPEC 2.11.14) is a module's
            return True
        if isinstance(node.get("source"), dict) and PROFILE_SOURCE & set(node["source"]):
            return True
        if isinstance(node.get("form"), dict) and "save" in node["form"]:
            return True
        if "use" in node and set(node) - USE_KEYS:                # a use that passes a host profile's panel key through
            return True
        return any(uses_profile(v) for v in node.values())
    if isinstance(node, list):
        return any(uses_profile(v) for v in node)
    return False


def load(text):
    return yaml.load(text, Loader=CoreLoader)


def expected_to_fail(case):
    e = case.get("expect")
    return isinstance(e, dict) and (e.get("ok") is False or bool(e.get("problems")))


def refused(validator):
    """Yield (name, validates) for every conformance case the compiler refuses (the Drishti profile's left out)."""
    for f in sorted((ROOT / "conformance" / "1").rglob("*.yaml")):
        try:
            d = load(f.read_text(encoding="utf-8"))
        except yaml.YAMLError:
            continue
        for c in (d.get("cases") or []) if isinstance(d, dict) else []:
            if not (isinstance(c.get("sutra"), str) and expected_to_fail(c)) or names_analytic(d, c):
                continue
            try:
                doc = load(c["sutra"])
            except yaml.YAMLError:
                continue
            if not isinstance(doc, dict):
                continue
            for k in PROFILE_KEYS:
                doc.pop(k, None)
            if uses_profile(doc):
                continue
            yield f"{f.relative_to(ROOT)}#{c['id']}", not any(True for _ in validator.iter_errors(doc))


def names_analytic(doc, case):
    """A case of the analytic profile (language 1.6: top-level model, tests, pages...): the published schema checked here is Core's; analytic.schema.json is the profile's."""
    p = case.get("profile", doc.get("profile"))
    return "analytic" in (p if isinstance(p, list) else [p])


def sutras():
    for f in sorted((ROOT / "conformance" / "1").rglob("*.yaml")):
        try:
            d = load(f.read_text(encoding="utf-8"))
        except yaml.YAMLError:
            continue
        for c in (d.get("cases") or []) if isinstance(d, dict) else []:
            if isinstance(c.get("sutra"), str) and not expected_to_fail(c) and not names_analytic(d, c):
                yield f"{f.relative_to(ROOT)}#{c['id']}", c["sutra"]
    for pattern in ("examples/**/*.sutra.yaml", "libraries/**/*.sutra.yaml"):
        for f in sorted(ROOT.glob(pattern)):
            yield str(f.relative_to(ROOT)), f.read_text(encoding="utf-8")


def schema_examples() -> int:
    """schema_examples.yaml against the published schemas of spec/1 (cross-file $refs resolved by their $id): the number of misfits."""
    from referencing import Registry, Resource
    spec = ROOT / "spec" / "1"
    docs = [json.loads(f.read_text(encoding="utf-8")) for f in [spec / "viewmodel.schema.json", *sorted((spec / "data-protocol").glob("*.json"))]]
    registry = Registry().with_resources((d["$id"], Resource.from_contents(d)) for d in docs)
    base = "https://ajsinha.github.io/drishti-rachana/spec/1/"
    bad = n = 0
    for ex in yaml.safe_load((Path(__file__).resolve().parent / "schema_examples.yaml").read_text(encoding="utf-8"))["examples"]:
        file, _, frag = ex["schema"].partition("#")
        v = jsonschema.Draft202012Validator({"$ref": base + file + ("#" + frag if frag else "")}, registry=registry)
        for want, items in ((True, ex.get("valid", [])), (False, ex.get("invalid", []))):
            for i, inst in enumerate(items):
                n += 1
                if v.is_valid(inst) != want:
                    bad += 1
                    print(f"schema example '{ex['name']}' {'valid' if want else 'invalid'}[{i}]: "
                          + (jsonschema.exceptions.best_match(v.iter_errors(inst)).message[:200] if want else "validates, and must not"))
    print(f"{n} schema examples checked against spec/1, {bad} misfit")
    return bad


def main() -> int:
    schema = json.loads((ROOT / "spec" / "1" / "sutra.schema.json").read_text(encoding="utf-8"))
    v = jsonschema.Draft202012Validator(schema)
    n = bad = 0
    for name, text in sutras():
        try:
            doc = load(text)
        except yaml.YAMLError:
            continue
        if not isinstance(doc, dict):
            continue
        if name in LENIENT:
            continue
        for k in PROFILE_KEYS:
            doc.pop(k, None)
        if uses_profile(doc):
            continue
        n += 1
        errs = sorted(v.iter_errors(doc), key=lambda e: list(map(str, e.absolute_path)))
        if errs:
            bad += 1
            e = jsonschema.exceptions.best_match(errs)
            print(f"{name}: /{'/'.join(map(str, e.absolute_path))}: {e.message[:200]}")
    for name, text in DOC_CASES.items():
        n += 1
        errs = list(v.iter_errors(load(text)))
        if errs:
            bad += 1
            print(f"{name}: compiles, so must validate: {errs[0].message[:200]}")
    print(f"{n} Sutras checked against spec/1/sutra.schema.json, {bad} do not validate")
    valid = {name for name, ok in refused(v) if ok}
    names = {name for name, _ in refused(v)}
    for name in MUST_REFUSE:
        if name not in names:
            bad += 1
            print(f"MUST_REFUSE names no refused case: {name}")
        elif name in valid:
            bad += 1
            print(f"{name}: the compiler refuses it and the schema accepts it (the schema became looser than the compiler)")
    if len(valid) > REFUSED_BUT_VALID_MAX:
        bad += 1
        print(f"{len(valid)} refused cases validate, more than the {REFUSED_BUT_VALID_MAX} committed: the schema got looser")
    if len(LENIENT) > LENIENT_MAX:
        bad += 1
        print(f"LENIENT has {len(LENIENT)} entries, more than {LENIENT_MAX}: the list only shrinks")
    print(f"{len(names)} refused cases: {len(names) - len(valid)} fail validation, {len(valid)} validate (semantic; at most {REFUSED_BUT_VALID_MAX})")
    bad += schema_examples()
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
