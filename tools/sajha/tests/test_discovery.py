# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Discovery at level 1.4 (SPEC 2.11.18 item 7): the doc keys questions, combines-with, status, replaced-by and kind; a library's
vocabulary.yaml; the ranker's threshold; recipes; the gates LG10 and LG11 over the shipped libraries and over synthetic ones."""
from conftest import ROOT

from drishti_rachana_genui import catalogue, gates


def frag(name, summary, keywords, questions=(), extra="", slots=""):
    qs = "".join(f"    - {q}\n" for q in questions)
    return (f"rachana: 1.4\nfragment: {name}\nversion: 1\ndoc:\n  summary: {summary}\n  keywords: [{', '.join(keywords)}]\n"
            + (f"  questions:\n{qs}" if questions else "") + extra
            + "params:\n  rows: { type: table, required: true, doc: Rows, columns: { v: { type: number, doc: V } } }\n" + slots
            + "panels:\n  - { id: t, kind: table, rows: arg.rows, columns: [ { label: V, bind: \"@.v\" } ] }\n")


GENOMICS = {"name": "genomics", "files": {
    "fragments/coverage-track.v1.fragment.yaml": frag("coverage-track", "Read depth along a gene region.", ["coverage", "depth", "reads"],
                                                     ["What is the read coverage across this gene?", "Where does read depth drop?"]),
    "fragments/old-track.v1.fragment.yaml": frag("old-track", "An older coverage track kept for saved boards.", ["coverage"],
                                                extra="  status: deprecated\n  replaced-by: genomics/coverage-track\n"),
    "fragments/variant-page.v1.fragment.yaml": frag(
        "variant-page", "A variant review page with a summary and a coverage track.", ["variant", "review"],
        ["Build a variant review page for this sample."], extra="  kind: recipe\n",
        slots="slots:\n  track: { accepts: panels, max: 2, doc: { summary: The coverage, see-also: [genomics/coverage-track] } }\n"),
    "vocabulary.yaml": "terms:\n  coverage: { synonyms: [depth-of-coverage], abbreviations: [cov] }\n  gene: { synonyms: [locus] }\n"
                       "  read: { synonyms: [] }\n  variant: { abbreviations: [snv] }\n"}}
FINANCE = {"name": "fin", "files": {
    "fragments/limit-list.v1.fragment.yaml": frag("limit-list", "Every limit with its coverage of the exposure.", ["limit", "coverage"],
                                                 ["Show all limits with their headroom."],
                                                 extra="  combines-with:\n    - { fragment: fin/limit-dial, how: one dial for the picked limit }\n"),
    "vocabulary.yaml": "terms:\n  limit: { synonyms: [ceiling] }\n"}}


def cat():
    return catalogue.Catalogue([GENOMICS, FINANCE])


def ids(results):
    return [r["id"] for r in results]


def test_a_question_finds_its_fragment_first():
    assert ids(cat().search("what is the read coverage across this gene"))[0] == "genomics/coverage-track@1"


def test_an_off_domain_question_sharing_a_word_returns_nothing_of_the_other_library():
    assert "fin/limit-list@1" not in ids(cat().search("what is the read coverage across this gene"))


def test_a_synonym_reads_as_its_term():
    assert ids(cat().search("cov along the locus"))[:1] == ["genomics/coverage-track@1"]


def test_deprecated_and_draft_are_not_offered():
    assert "genomics/old-track@1" not in ids(cat().search("coverage track"))


def test_a_recipe_comes_first_for_a_page_and_names_its_slots():
    r = cat().search("variant review page")[0]
    assert r["id"] == "genomics/variant-page@1" and r["kind"] == "recipe"
    assert r["slots"] == {"track": {"doc": "The coverage", "suggest": ["genomics/coverage-track"]}}
    assert ids(cat().search("coverage", kind="recipe")) in ([], ["genomics/variant-page@1"])


def test_combines_with_is_returned():
    r = cat().search("limits headroom")[0]
    assert r["combines-with"] == [{"fragment": "fin/limit-dial", "how": "one dial for the picked limit"}]


def test_lg10_and_lg11_pass_on_synthetic_and_fail_on_a_question_that_finds_another():
    c = cat()
    assert gates.lg10(c, "genomics") == [] and gates.lg11(c, "genomics") == []
    bad = {"name": "x", "files": {
        "fragments/aa.v1.fragment.yaml": frag("aa", "Alpha figures shown here.", ["alpha"], ["Show beta values for the desk."]),
        **{f"fragments/beta-desk-{k}.v1.fragment.yaml": frag(f"beta-desk-{k}", "Beta values for the desk.", ["beta", "desk", "values"],
                                                             ["Show beta values for the desk."]) for k in ("bars", "chart", "values")}}}
    c = catalogue.Catalogue([bad])
    assert [f.split(":")[0] for f in gates.lg10(c, "x")] == ["LG10 x/aa@1"]
    assert any(f.startswith("LG11 x/beta-desk-bars@1 and x/beta-desk-chart@1") for f in gates.lg11(c, "x"))


def test_the_shipped_libraries_pass_lg10_and_lg11():
    assert gates.run([str(ROOT / "libraries")]) == []
