# Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
"""compiler.server: v8 (mini-racer; skipped when missing), browser (the page compiles and posts back) and auto, and the run-time switch."""
import pytest

from conftest import needs_node, needs_v8

from app import compiler, mcp, planner

GOOD = ("rachana: 1.3\nsutra: tiny-one\nversion: 1\ndoc: {summary: one number for the test, description: A one number test screen., category: x}\n"
        "libraries: [core@1]\ndata:\n  k: {table: firm_kpi, as: record}\npanels:\n  - use: core/key-figure@1\n    with: {value: $.k.var99, label: VaR}\n")
BAD = GOOD.replace("$.k.var99", "$.k.var99 +")
SHAPE = {"firm_kpi": {"columns": [{"name": "var99", "type": "number"}]}}


def check(sutra):
    return mcp.call_tool("check_sutra", {"sutra": sutra, "tables": SHAPE})


def test_mode_names_and_bad_mode(client):
    assert client.get("/api/compiler").json()["modes"] == ["v8", "browser", "auto"]
    r = client.post("/api/compiler", json={"server": "gpu"})
    assert r.status_code == 400 and "v8, browser, auto" in r.json()["error"]


def test_v8_without_mini_racer_starts_and_falls_back(client, capsys):
    if compiler.v8_available():
        pytest.skip("mini-racer is installed: this test is for its absence")
    s = client.post("/api/compiler", json={"server": "v8"}).json()
    assert s["requested"] == "v8" and s["effective"] == "browser" and "pip install mini-racer" in s["note"]
    assert compiler.MISSING_NOTE in capsys.readouterr().out
    assert client.post("/api/compiler", json={"server": "auto"}).json()["effective"] == "browser"


def test_browser_mode_without_a_page_runs_the_rules_only(client):
    client.post("/api/compiler", json={"server": "browser"})
    res = check(GOOD)
    assert res["engine"] == "unavailable" and any(p["code"] == "RGK-150" for p in res["problems"])
    assert res["ok"]                       # the safety rules pass; the full compile check waits for a page


@needs_node
def test_browser_mode_a_page_compiles_and_the_verdict_is_in_the_flow(client, fake_page):
    client.post("/api/compiler", json={"server": "browser"})
    res = check(GOOD)
    assert res["engine"] == "browser" and res["ok"] and res["check_token"] and "check" in fake_page.seen
    bad = check(BAD)
    assert not bad["ok"] and any(p["code"].startswith("RCH") for p in bad["problems"])      # the compiler's verdict, not the kit's rules
    out = planner.answer("x", "t-browser", "firm-var-today")
    assert out["ok"]
    assert any(s["kind"] == "compile" and s["where"] == "browser" for s in out["trace"])
    assert [s for s in out["trace"] if s.get("tool") == "check_sutra"][-1]["response"]["engine"] == "browser"


def test_compile_result_endpoint_ignores_unknown_ids(client):
    assert client.post("/api/compiler/result", json={"id": "nope", "result": {}}).json() == {"accepted": False}


@needs_v8
def test_v8_mode_compiles_on_the_server(client):
    s = client.post("/api/compiler", json={"server": "v8"}).json()
    assert s["effective"] == "v8"
    assert check(GOOD)["engine"] == "v8" and check(GOOD)["ok"]
    assert not check(BAD)["ok"]
    assert client.post("/api/compiler", json={"server": "auto"}).json()["effective"] == "v8"
    client.post("/api/compiler", json={"server": "browser"})
