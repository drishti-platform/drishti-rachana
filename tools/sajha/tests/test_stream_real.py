# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""begin_ui, add_panel and end_ui on the REAL bundle (Core's StreamAssembler on V8). Skipped until the bundle is built with framed streaming
(python3 tools/js/build_js.py) and mini-racer is installed; the double in fake_stream_engine.py is only for the kit's own logic."""
import pytest

pytest.importorskip("py_mini_racer")
from drishti_rachana_genui import boards, checker  # noqa: E402
from test_framed import HEAD as FAKE_HEAD, PANEL as FAKE_PANEL, SRC  # noqa: E402

# a fragment panel is named by `as:` (the real compiler: RCH-5045 otherwise; the double of the kit's own tests reads `id`)
HEAD = {**FAKE_HEAD, "rachana": "1.3"}          # finance/limit-table@1 is written for 1.3: a Sutra uses fragments of its own level (RCH-2008)
PANEL = {"as": FAKE_PANEL["id"], **{k: v for k, v in FAKE_PANEL.items() if k != "id"}}


def _streams():
    eng = checker.engine()
    if eng is None:
        return False
    try:
        eng.stream("close", {"id": -1})
        return True
    except Exception:  # noqa: BLE001
        return False


pytestmark = pytest.mark.skipif(not _streams(), reason="the bundle has no framed streaming (tools/js/build_js.py)")


def test_the_whole_stream_on_the_real_compiler(stream_tools):
    b = stream_tools["begin_ui"].execute({"head": HEAD, "tables": SRC, "plan": [{"id": "limits", "title": "Limits"}]})
    assert b["accepted"] and b["problems"] == []
    assert stream_tools["add_panel"].execute({"board": b["board"], "panel": PANEL})["accepted"]
    e = stream_tools["end_ui"].execute({"board": b["board"]})
    assert e["state"] == "done" and e["matched"] is True and e["published"]
    assert [o["op"] for o in boards.STORE.get(b["board"]).message().get("ops", [])] == []        # settled: a board now, not a stream


def test_a_finished_stream_is_freed_in_the_bundle(stream_tools):
    from drishti_rachana.stream import open_streams
    eng = checker.engine()
    before = open_streams(eng)
    b = stream_tools["begin_ui"].execute({"head": HEAD, "tables": SRC})
    assert open_streams(eng) == before + 1
    stream_tools["add_panel"].execute({"board": b["board"], "panel": PANEL})
    stream_tools["end_ui"].execute({"board": b["board"]})
    assert open_streams(eng) == before                                     # the assembler and the rows it held are gone


def test_a_hand_written_link_is_refused_before_the_bundle_draws_it(stream_tools):
    b = stream_tools["begin_ui"].execute({"head": HEAD, "tables": SRC, "plan": [{"id": "limits"}]})
    out = stream_tools["add_panel"].execute({"board": b["board"], "panel": {"id": "who", "kind": "kv", "columns": [
        {"label": "Trade", "bind": "$.limit_use", "link": {"kind": "trade", "id": "T-1"}}]}})
    assert not out["accepted"] and "RGK-135" in {p["code"] for p in out["problems"]} and out["problems"][0]["place"] == "who"
    assert [o["op"] for o in boards.STORE.get(b["board"]).ops] == ["paint", "skeleton"]


def test_the_panel_limit_never_passes_rachanas_whatever_the_setting(stream_tools, kit):
    kit.max_panels = 500
    b = stream_tools["begin_ui"].execute({"head": HEAD, "tables": SRC, "plan": [{"id": f"p{i}"} for i in range(61)]})
    assert b["accepted"] is False and b["state"] == "failed" and "RCH-5042" in {p["code"] for p in b["problems"]}
