# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""SAJHA streaming tools in the kit (K1, K2), against a stub of SAJHA's stream tools (no SAJHA, no network): describe_data lists allowed feeds as
live tables, first in source order and with shapes only; publish_ui takes {stream, arguments}, reads the state view once as the caller, refuses
what is off, too big or over the cap, and the board says "as of ..., not following"; progress goes to the sink and never carries a row."""
import json
import re

import pytest

import risk_data
from conftest import KIT
from drishti_rachana_genui import base, boards, rows, streams
from drishti_rachana_genui.settings import settings
from test_tools import LIMITS, SUTRA

ROWS = risk_data.tool({"view": "limit_use"})["rows"]


class FakeSajha:
    def __init__(self, total=None):
        self.calls, self.total, self.off = [], total, False

    def describe(self, a):
        if self.off or a["tool"] != "limits_stream":
            raise RuntimeError("unknown tool: " + a["tool"])
        return {"tool": "limits_stream", "description": "Limit use as it changes.", "key_field": "$.LIMIT_NAME", "key_arguments": [],
                "modes": ["state", "digest", "events"], "event_schema": {"LIMIT_NAME": "string", "LIMIT_USD": "number", "USED_USD": "number", "OWNER": "string|null"}}

    def stream(self, a):
        self.calls.append(a)
        total = self.total or len(ROWS)
        return {"stream_id": "s1", "cursor": "c1", "mode": "state", "rows": [{"key": r["LIMIT_NAME"], "seq": i, "data": r} for i, r in enumerate(ROWS)],
                "total_keys": total, "stop_reason": "max_rows" if total > len(ROWS) else "caught_up"}

    def close(self, a):
        self.calls.append(("close", a))
        return {"closed": True}


@pytest.fixture
def sajha(kit):
    f = FakeSajha()
    kit.stream_tools = ["limits_stream"]
    rows.register_tool("sajha_stream_describe", f.describe)
    rows.register_tool("limits_stream", f.stream)
    rows.register_tool("sajha_stream_close", f.close)
    yield f
    for n in ("sajha_stream_describe", "limits_stream", "sajha_stream_close"):
        rows.unregister_tool(n)


def test_describe_lists_the_feed_first_as_a_live_table_with_shape_only(tools, sajha):
    from drishti_rachana_genui.backends import standalone
    standalone.register_table("limit_use", risk_data.SCHEMAS["limit_use"]["columns"], "Limits", "Limits", {"table": "limit_use"})
    standalone.register_table("ticks", [{"name": "x", "type": "number"}], "ticking", "ticks")
    standalone._TABLES["ticks"]["live"] = True
    try:
        out = tools["describe_data"].execute({})["tables"]
        kinds = [t["source-kind"] for t in out]
        assert kinds == sorted(kinds, key=["sajha-stream", "live-table", "snapshot"].index) and kinds[0] == "sajha-stream"
        feed = out[0]
        assert feed["name"] == "limits_stream" and feed["live"] and feed["key"] == ["LIMIT_NAME"] and feed["feed"] == "sajha-stream"
        assert [c["name"] for c in feed["columns"]] == ["LIMIT_NAME", "LIMIT_USD", "USED_USD", "OWNER"]
        assert {c["name"]: c["type"] for c in feed["columns"]}["LIMIT_USD"] == "number" and feed["source"] == {"stream": "limits_stream"}
        assert "live: true" in feed["in-words"] and "not tick-grade" in feed["in-words"]
        assert sajha.calls == [], "describing never opens or reads a stream"
        assert "events" not in json.dumps(out) and "seq" not in json.dumps(out)
        from test_backend_contract import valid
        valid("describe_data", {"tables": out})
    finally:
        standalone.unregister_table("limit_use")
        standalone.unregister_table("ticks")


def test_feeds_are_off_by_default_and_absent_when_unavailable(tools, sajha, kit):
    kit.stream_tools = []
    assert not any(t.get("feed") for t in tools["describe_data"].execute({})["tables"])
    kit.stream_tools = ["limits_stream", "not_there"]
    sajha.off = True
    assert streams.describe_feeds() == []               # streams off or unknown tool: absent, not an error


def test_source_order_matches_the_shared_vector():
    from pathlib import Path
    v = json.loads((KIT.parents[1] / "spec" / "1" / "vectors" / "mcp-streams" / "source-order.json").read_text())["ranking"]
    cands = [{"id": c["id"], "source-kind": c["source"]} for c in v["candidates"]]
    assert [c["id"] for c in streams.order(cands)] == v["expect"]
    assert streams.SOURCE_ORDER == ("sajha-stream", "live-table", "snapshot")


def test_publish_takes_a_stream_reads_it_once_and_says_not_following(tools, sajha, kit):
    token = tools["check_sutra"].execute({"sutra": SUTRA, "tables": LIMITS})["check_token"]
    out = tools["publish_ui"].execute({"sutra": SUTRA, "check_token": token, "tables": {"limit_use": {"stream": "limits_stream"}}, "title": "Limits"})
    assert out["published"], out
    assert out["tables"]["limit_use"]["rows"] == len(ROWS) and out["tables"]["limit_use"]["stream"]["following"] is False
    assert sajha.calls[0]["mode"] == "state" and sajha.calls[1][0] == "close"
    b = boards.STORE.get(out["board"])
    assert b.tables["limit_use"]["source"]["stream"] == "limits_stream"             # the binding stays in the record for a host
    msg = b.message()
    assert re.match(r"as of \d\d:\d\d:\d\d, not following", msg["feeds"]["limit_use"]["note"])
    assert "limits_stream" not in json.dumps(msg) and "cursor" not in json.dumps(msg)   # nothing of the binding reaches the page
    events = [json.loads(l) for l in open(kit.audit_file)]
    assert "rows" not in json.dumps(events[-1]["tables"]["limit_use"]["source"].get("arguments", {}))
    assert 'feeds' in (KIT / "spa" / "app.js").read_text()


def test_publish_refusals_off_cap_and_too_big(tools, sajha, kit):
    token = tools["check_sutra"].execute({"sutra": SUTRA, "tables": LIMITS})["check_token"]
    pub = tools["publish_ui"]

    def go(src):
        return pub.execute({"sutra": SUTRA, "check_token": token, "tables": {"limit_use": src}})
    assert go({"stream": "other_stream"})["error"]["code"] == "RGK-190"
    sajha.total = 1240
    err = go({"stream": "limits_stream"})["error"]
    assert err["code"] == "RGK-192" and "the feed has 1240 keys; 8 can be read" in err["message"] and err["table"] == "limit_use"
    sajha.total = None
    kit.max_stream_tables = 0
    assert go({"stream": "limits_stream"})["error"]["code"] == "RGK-191"
    kit.max_stream_tables = 4
    assert go({"stream": "limits_stream", "rows": []})["error"]["code"] == "RGK-110"
    rows.unregister_tool("limits_stream")
    assert go({"stream": "limits_stream"})["error"]["code"] == "RGK-193"


def test_progress_reports_steps_without_values(tools, sajha):
    seen = []
    base.set_progress_sink(lambda p, t, m: seen.append((p, t, m)))
    try:
        r = tools["check_sutra"].execute({"sutra": SUTRA, "tables": LIMITS})
        assert [p for p, _, _ in seen][:4] == [0, 1, 2, 3] and all(t == 3 for _, t, _ in seen)
        seen.clear()
        tools["publish_ui"].execute({"sutra": SUTRA, "check_token": r["check_token"], "tables": {"limit_use": {"stream": "limits_stream"}}})
        assert seen[0] == (1, 1, "table limit_use fetched: 8 rows")        # then the check of the Sutra against the fetched tables
        assert not any(isinstance(m, str) and re.search(r"\d{4,}", m) for _, _, m in seen)
    finally:
        base.set_progress_sink(None)


def test_progress_is_a_noop_without_a_sink(tools):
    assert base.report_progress(1, 2, "x") is None
