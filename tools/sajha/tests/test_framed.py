# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""begin_ui, add_panel and end_ui (framed streaming): problems go to the agent, ops go to the board's readers and to hosts' sinks, one stream
per board and caller, the limits, the quiet time, and the end that settles a normal board. The engine is a test double of the bundle's stream
calls (tests/fake_stream_engine.py); test_stream_real.py runs the same flow on the real bundle when it is built."""
import json
import queue
import time

import pytest

from rachana_genui import audit, boards, framed

HEAD = {"rachana": "1.2", "sutra": "limits-board", "version": 1,
        "doc": {"summary": "Limit use across the firm, breaches first.", "description": "The limits of the day with what is used."},
        "libraries": ["finance@1"], "title": {"id": "'Limits'"}, "data": {"limit_use": {"table": "limit_use"}}}
PANEL = {"id": "limits", "use": "finance/limit-table@1",
         "with": {"rows": {"from": "$.limit_use", "columns": {"name": "LIMIT_NAME", "limit": "LIMIT_USD", "used": "USED_USD"}}}}
SRC = {"limit_use": {"tool": "risk_data", "arguments": {"view": "limit_use"}, "path": "rows"}}


def begin(stream_tools, **extra):
    return stream_tools["begin_ui"].execute({"head": HEAD, "tables": SRC, "plan": [{"id": "limits", "title": "Limits"}], **extra})


def test_a_stream_draws_the_head_then_each_panel_and_ends_as_a_board(stream_tools, fake_engine):
    sink = []
    framed.add_sink(lambda b, ops, step: sink.append((b, [o["op"] for o in ops])))
    try:
        b = begin(stream_tools)
        assert b["streaming"] and b["accepted"] and b["state"] == "open" and b["problems"] == [] and b["url"].endswith("/b/" + b["board"])
        p = stream_tools["add_panel"].execute({"board": b["board"], "panel": PANEL})
        assert p["accepted"] and p["streaming"]
        e = stream_tools["end_ui"].execute({"board": b["board"]})
    finally:
        framed._sinks.clear()
    assert e["accepted"] and e["state"] == "done" and e["matched"] is True and e["published"] and e["version"] == 2
    assert [o for _, ops in sink for o in ops] == ["paint", "skeleton", "panel-add", "done"] and {x for x, _ in sink} == {b["board"]}
    board = boards.STORE.get(b["board"])
    assert not board.streaming and board.sutra == e["assembled"] and len(board.tables["limit_use"]["rows"]) == 8
    assert e["fragments"] and "streamed panel by panel" in e["summary"]


def test_readers_get_the_ops_over_the_boards_events_and_a_late_reader_is_caught_up(stream_tools, fake_engine):
    b = begin(stream_tools)
    live = queue.Queue()
    boards.STORE.get(b["board"]).subscribers.append(live)
    stream_tools["add_panel"].execute({"board": b["board"], "panel": PANEL})
    msg = live.get_nowait()
    assert msg["type"] == "stream" and [o["op"] for o in msg["ops"]] == ["panel-add"]
    assert msg["ops"][0]["datasets"]["limit_use"]["values"]                 # the panel's rows travel with it (Elements 3.7.0 S1)
    late = boards.STORE.get(b["board"]).message()
    assert late["type"] == "stream" and late["catch-up"] and [o["op"] for o in late["ops"]] == ["paint", "skeleton", "panel-add"]
    stream_tools["end_ui"].execute({"board": b["board"]})
    assert boards.STORE.get(b["board"]).message()["type"] == "board"


def test_a_refused_panel_answers_its_problems_changes_nothing_and_can_be_mended(stream_tools, fake_engine):
    b = begin(stream_tools)
    bad = stream_tools["add_panel"].execute({"board": b["board"], "panel": {**PANEL, "bad": True}})
    assert not bad["accepted"] and bad["streaming"] and bad["problems"][0]["place"] == "limits" and bad["problems"][0]["code"].startswith("RCH-")
    assert [o["op"] for o in boards.STORE.get(b["board"]).ops] == ["paint", "skeleton"]
    assert stream_tools["add_panel"].execute({"board": b["board"], "panel": PANEL})["accepted"]
    again = stream_tools["add_panel"].execute({"board": b["board"], "panel": PANEL})
    assert again["accepted"] and boards.STORE.get(b["board"]).ops[-1]["op"] == "panel-replace"


def test_a_head_refused_ends_the_stream_and_says_so(stream_tools, fake_engine):
    b = stream_tools["begin_ui"].execute({"head": {**HEAD, "bad": True}, "tables": SRC})
    assert not b["accepted"] and b["state"] == "failed" and not b["streaming"] and b["problems"][0]["code"] == "RCH-5040"
    out = stream_tools["add_panel"].execute({"board": b["board"], "panel": PANEL})
    assert not out["accepted"] and out["problems"][0]["code"] == "RGK-195"
    assert not boards.STORE.get(b["board"]).streaming


def test_a_stream_belongs_to_its_caller_and_one_is_open_at_a_time(stream_tools, fake_engine, monkeypatch):
    b = begin(stream_tools)
    assert begin(stream_tools, board=b["board"])["error"]["code"] == "RGK-196"
    monkeypatch.setattr(audit, "caller", lambda: "someone-else")
    assert stream_tools["add_panel"].execute({"board": b["board"], "panel": PANEL})["problems"][0]["code"] == "RGK-195"
    assert stream_tools["end_ui"].execute({"board": b["board"]})["problems"][0]["code"] == "RGK-195"
    assert "error" in begin(stream_tools, board=b["board"]) and begin(stream_tools, board=b["board"])["error"]["code"] == "RGK-195"
    monkeypatch.undo()
    assert stream_tools["end_ui"].execute({"board": b["board"]})["state"] == "done"


def test_two_streams_do_not_share_anything(stream_tools, fake_engine):
    a, b = begin(stream_tools), begin(stream_tools)
    assert a["board"] != b["board"]
    stream_tools["add_panel"].execute({"board": a["board"], "panel": PANEL})
    assert [o["op"] for o in boards.STORE.get(b["board"]).ops] == ["paint", "skeleton"]
    assert len(boards.STORE.streams.open) == 2


def test_the_settings_are_the_limits_of_the_assembler(kit):
    kit.max_panels, kit.max_attempts, kit.stream_quiet_seconds = 7, 2, 9
    lim = framed._limits()
    assert lim["maxPanels"] == 7 and lim["attempts"] == 2 and lim["quietMs"] == 9000 and lim["headChars"] == 32768 and lim["panelChars"] == 16384
    kit.max_panels = 500
    assert framed._limits()["maxPanels"] == 200                           # never past the painter's


def test_a_quiet_agent_ends_the_stream_by_the_timer(stream_tools, fake_engine, kit):
    kit.stream_quiet_seconds = 1
    b = begin(stream_tools)
    fake_engine.streams[1]["last"] -= 5000                                # the clock of the double is the call's own `at`: age the stream
    st = boards.STORE.streams.open[b["board"]]
    st.assembler._clock = lambda: time.time() * 1000 + 5000
    boards.STORE.streams.reap()
    assert st.state == "failed" and [o["op"] for o in boards.STORE.get(b["board"]).ops][-2:] == ["error", "done"]
    assert not boards.STORE.get(b["board"]).streaming


def test_without_the_streaming_bundle_the_tool_says_what_to_do(stream_tools):
    from rachana_genui import checker

    class Old:                                                             # a bundle built before framed streaming
        def stream(self, op, request):
            raise RuntimeError("rachana.stream is not a function")

        def check(self, *a, **k):
            return {"problems": []}
    checker._engine = Old()
    out = begin(stream_tools)
    assert out["streaming"] is False and out["error"]["code"] == "RGK-197" and "publish_ui" in out["error"]["message"]


def test_a_table_source_that_is_refused_is_said(stream_tools, fake_engine):
    out = stream_tools["begin_ui"].execute({"head": HEAD, "tables": {"limit_use": {"tool": "other_tool"}}})
    assert out["error"]["code"] == "RGK-162"


def test_the_assembled_sutra_must_pass_the_kits_rules(stream_tools, fake_engine):
    b = stream_tools["begin_ui"].execute({"head": HEAD, "tables": SRC})
    stream_tools["add_panel"].execute({"board": b["board"], "panel": {**PANEL, "with": {"rows": {"from": "$.limit_use", "columns": {"name": "NOPE"}}}}})
    e = stream_tools["end_ui"].execute({"board": b["board"]})
    assert e["published"] is False and e["error"]["code"] == "RGK-198" and any(p["code"] == "RGK-112" for p in e["problems"])


def test_the_audit_names_the_steps_never_the_rows(stream_tools, fake_engine, kit):
    b = begin(stream_tools)
    stream_tools["add_panel"].execute({"board": b["board"], "panel": PANEL})
    stream_tools["end_ui"].execute({"board": b["board"]})
    events = [json.loads(l) for l in open(kit.audit_file)]
    kinds = [e["event"] for e in events if e["event"].startswith("rachana.genui.stream")]
    assert kinds == ["rachana.genui.stream-begin", "rachana.genui.stream-panel", "rachana.genui.stream-end"]
    assert "A-" not in json.dumps(events)                                  # no row value is in the audit


def test_a_host_can_say_the_rows_of_a_table_its_page_reads_itself(stream_tools, fake_engine, kit):
    base = "http://127.0.0.1:1/rdp/data"
    kit.data_origins = ["http://127.0.0.1:1"]
    framed.set_row_source(lambda name, src: [{"LIMIT_NAME": "x", "LIMIT_USD": 1, "USED_USD": 2}] if src.get("protocol") == base else None)
    try:
        b = stream_tools["begin_ui"].execute({"head": HEAD, "tables": {"limit_use": {"protocol": base}}})
        out = stream_tools["add_panel"].execute({"board": b["board"], "panel": PANEL})
    finally:
        framed.set_row_source(None)
    assert out["accepted"]
    assert boards.STORE.get(b["board"]).ops[-1]["datasets"]["limit_use"]["values"] == [["x", 1, 2]]      # the panel travels with its rows
    assert boards.STORE.get(b["board"]).tables["limit_use"]["protocol"] == base                           # the board still reads it itself
