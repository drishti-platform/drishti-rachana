# Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
"""Every example: the agent answers its question with a Sutra that passes check_sutra, compiles on the vendored Rachana bundle and publishes."""
import pytest

from conftest import needs_node

from app import mcp, planner
from app.recipes import EXAMPLES


def libs_of(sutra: str) -> dict:
    import yaml
    from rachana_genui import catalogue
    from rachana_genui.settings import settings
    names = [str(x).split("@")[0] for x in (yaml.safe_load(sutra).get("libraries") or [])]
    return catalogue.load(settings().libraries).library_files(names)


def test_ten_or_more_examples_in_a_ladder():
    assert len(EXAMPLES) >= 10
    levels = sorted({e.level for e in EXAMPLES})
    assert levels == list(range(1, 11))
    assert len(planner.ladder()) == len(EXAMPLES)


@pytest.mark.parametrize("ex", EXAMPLES, ids=[e.id for e in EXAMPLES])
def test_question_matches_its_example(ex):
    ranked = planner.score(ex.question)
    assert ranked[0][1].id == ex.id and ranked[0][0] >= 2


@needs_node
@pytest.mark.parametrize("ex", EXAMPLES, ids=[e.id for e in EXAMPLES])
def test_example_checks_compiles_and_publishes(ex, served, node_engine):
    mcp.setup()
    out = planner.answer(ex.question, "t-" + ex.id)
    assert out["ok"], out.get("error")
    assert out["example"] == ex.id
    tools = [s["tool"] for s in out["trace"] if s["kind"] == "tool"]
    assert tools[0] == "describe_data" and "search_fragments" in tools and tools[-2:] == ["check_sutra", "publish_ui"]
    last_check = [s for s in out["trace"] if s.get("tool") == "check_sutra"][-1]["response"]
    assert last_check["ok"] and last_check.get("check_token")
    comp = node_engine.check(out["sutra"], "board.sutra.yaml", None, libs_of(out["sutra"]))
    assert comp["ok"], comp["problems"][:3]
    assert out["board"]["url"].startswith("/b/")


def test_levels_use_rachana_14_features_at_the_top(served):
    mcp.setup()
    text = planner.answer("x", "t-l8", "desk-cards")["sutra"]
    assert text.startswith("rachana: 1.4") and "kind: group" in text and "each:" in text and "kind: prose" in text and "kind: alert" in text
    text = planner.answer("x", "t-l7", "limit-breaches")["sutra"]
    assert "row-actions" in text and "sub:" in text and "kind: tabs" in text


def test_first_draft_slip_is_repaired_in_the_trace(served):
    mcp.setup()
    out = planner.answer("x", "t-slip", "var-dashboard")
    checks = [s["response"] for s in out["trace"] if s.get("tool") == "check_sutra"]
    assert len(checks) >= 2 and not checks[0]["ok"] and checks[-1]["ok"]
    assert any(p["code"] == "RGK-112" for p in checks[0]["problems"])


def test_refinement_repaints_the_same_board_in_place(served):
    mcp.setup()
    first = planner.answer("Give me a VaR dashboard I can filter", "t-refine")
    second = planner.answer("now only EMEA", "t-refine")
    assert second["ok"] and second["example"] == first["example"] == "var-dashboard"
    assert second["board"]["id"] == first["board"]["id"] and second["board"]["version"] == first["board"]["version"] + 1
    assert second["board"]["refined"] and second["params"]["entity"] == "NB Europe PLC"
    assert "default: NB Europe PLC" in second["sutra"]
    third = planner.answer("only the Rates desk", "t-refine")
    assert third["params"]["desk"] == "Rates" and third["params"]["entity"] == "NB Europe PLC"
    reset = planner.answer("reset all filters", "t-refine")
    assert reset["params"] == {}


def test_unmatched_question_gets_a_help_screen(served):
    mcp.setup()
    out = planner.answer("what is the weather like", "t-help")
    assert out["ok"] and out["example"] is None and out["title"] == "What I can answer"
    assert out["tables"] == ["examples"]
