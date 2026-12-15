# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""drishti_rachana.live.mcp_stream: the shared vectors (spec/1/vectors/mcp-streams: recorded SAJHA transcripts and the patches they must give),
then the fake SAJHA: dedupe, timed reads, the cap, the switches, a DataHost end to end. No network."""
import json
from pathlib import Path

import pytest

from drishti_rachana.live import FeedError, FeedSet, McpStream, Waiters, from_rpc, rank_sources
from drishti_rachana.live.fake_stream import FakeSajhaStreams, ScriptedClient
from drishti_rachana.server import DataHost

VECTORS = sorted((Path(__file__).resolve().parents[2] / "spec" / "1" / "vectors" / "mcp-streams").glob("*.json"))
CLOCK = [0.0]


def make(client, cfg):
    kw = {k: v for k, v in cfg.items() if k not in ("tool", "arguments")}
    return McpStream(client, cfg["tool"], cfg.get("arguments"), clock=lambda: CLOCK[0], sleep=lambda s: None, **kw)


@pytest.mark.parametrize("path", [p for p in VECTORS if p.stem != "source-order"], ids=lambda p: p.stem)
def test_vector(path):
    v = json.loads(path.read_text(encoding="utf-8"))
    client = ScriptedClient(v["script"])
    s = make(client, v["config"])
    for step in v["steps"]:
        exp = step["expect"]
        if step["do"] == "snapshot":
            if "error" in exp:
                with pytest.raises(FeedError) as e:
                    s.snapshot()
                assert e.value.code == exp["error"]["code"] and exp["error"]["contains"] in str(e.value)
                continue
            assert s.snapshot() == exp["rows"]
        else:
            assert s.read_once() == exp["patch"]
        if "feed" in exp:
            assert s.feed()["state"] == exp["feed"]
        if "reason_contains" in exp:
            assert exp["reason_contains"] in s.feed()["reason"]
        if "epoch" in exp:
            assert s.epoch == exp["epoch"]
        if step["do"] == "read" and "rows" in exp:
            assert s.rows() == exp["rows"]
    assert client.i == len(v["script"]), "every scripted call was made"


def test_source_order_vector():
    v = json.loads((VECTORS[0].parent / "source-order.json").read_text(encoding="utf-8"))["ranking"]
    assert [c["id"] for c in rank_sources(v["candidates"])] == v["expect"]


def fake():
    f = FakeSajhaStreams()
    f.feed("fx", "$.symbol")
    for i, s in enumerate(["EURUSD", "GBPUSD", "USDJPY"]):
        f.publish("fx", {"symbol": s, "last": 1.0 + i})
    return f


def test_fake_end_to_end_and_close():
    f = fake()
    s = make(f, {"tool": "fx", "key": ["symbol"], "columns": ["symbol", "last"]})
    assert {r["symbol"] for r in s.snapshot()} == {"EURUSD", "GBPUSD", "USDJPY"}
    f.publish("fx", {"symbol": "EURUSD", "last": 9.0})
    f.publish("fx", {"symbol": "GBPUSD"}, tombstone=True)
    assert s.read_once() == {"update": [{"symbol": "EURUSD", "last": 9.0}], "remove": [["GBPUSD"]]}
    assert s.read_once() is None
    s.stop()
    assert f.calls[-1][0] == "sajha_stream_close" and not f.subs
    assert s.read_once() is None                         # stopped: no more calls
    assert f.calls[-1][0] == "sajha_stream_close"


def test_fake_gap_then_expiry_resync():
    f = fake()
    s = make(f, {"tool": "fx", "key": ["symbol"], "columns": ["symbol", "last"]})
    s.snapshot()
    for i in range(5):
        f.publish("fx", {"symbol": "EURUSD", "last": 10.0 + i})
    f.trim("fx", 1)
    p = s.read_once()
    assert s.epoch == 1 and p == {"update": [{"symbol": "EURUSD", "last": 14.0}]}
    f.expire_all()
    f.publish("fx", {"symbol": "NEW", "last": 1})
    assert s.read_once() is None and s.feed()["state"] == "waiting"
    assert s.read_once() == {"update": [{"symbol": "NEW", "last": 1}]} and s.epoch == 2


def test_snapshot_cap_fails_with_words():
    f = FakeSajhaStreams(max_state_rows=2)
    f.feed("fx", "$.symbol")
    for i in range(5):
        f.publish("fx", {"symbol": f"S{i}"})
    with pytest.raises(FeedError) as e:
        make(f, {"tool": "fx", "key": ["symbol"]}).snapshot()
    assert e.value.code == "too-big" and "5 keys; 2 can be read" in str(e.value)


def test_long_poll_then_timed_when_busy_or_over_cap():
    f = fake()
    s = make(f, {"tool": "fx", "key": ["symbol"]})
    s.snapshot()
    s.read_once()
    assert f.calls[-1][1]["wait_ms"] == 15000
    f.busy = True
    s.read_once()                                        # retry_after_ms: timed reads from now on
    s.read_once()
    assert "wait_ms" not in f.calls[-1][1]
    f.busy = False
    w = Waiters(1)
    assert w.acquire()
    s2 = McpStream(f, "fx", key=["symbol"], waiters=w, clock=lambda: 0.0, sleep=lambda x: None)
    s2.snapshot()
    s2.read_once()
    assert "wait_ms" not in f.calls[-1][1]               # over max-waiting: a timed read


def test_patches_sleeps_with_backoff_and_changes_pairs():
    f = fake()
    slept = []
    s = McpStream(f, "fx", key=["symbol"], columns=["symbol", "last"], wait_ms=0, clock=lambda: CLOCK[0], sleep=slept.append, backoff_after=30)
    f.busy = True
    CLOCK[0] = 0.0
    s.snapshot()
    f.publish("fx", {"symbol": "X", "last": 1})
    out = list(s.changes(max_reads=3))
    assert ("X", {"symbol": "X", "last": 1}) in out
    assert slept and slept[0] == 1.0
    CLOCK[0] = 100.0
    list(s.patches(max_reads=2))
    assert slept[-1] == 5.0                              # quiet for a long time: back off to 5 s


def test_unkeyed_changes_remove_pairs():
    f = fake()
    s = make(f, {"tool": "fx", "key": ["symbol"], "columns": ["symbol", "last"]})
    s.snapshot()
    f.publish("fx", {"symbol": "EURUSD"}, tombstone=True)
    assert list(s.changes(max_reads=1)) == [("EURUSD", None)]


def test_feedset_switches_cap_and_host():
    f = fake()
    off = FeedSet(f)
    h = DataHost()
    assert off.bind(h, "fx", tool="fx", key=["symbol"], columns=[("symbol", "string"), ("last", "number")]) is None
    assert off.feed("fx")["state"] == "off" and "not enabled" in off.feed("fx")["reason"]
    assert h.tables["fx"].snapshot() == []                # the table exists, empty
    feeds = FeedSet(f, enabled=True, allowed_tools=["fx"], max_feeds=1)
    s = feeds.bind(h, "fx2", tool="fx", key=["symbol"], columns=[("symbol", "string"), ("last", "number")])
    assert s is not None and len(h.tables["fx2"].snapshot()) == 3
    with pytest.raises(FeedError) as e:
        feeds.declare("another", "fx", key=["symbol"])
    assert e.value.code == "cap"
    with pytest.raises(FeedError) as e:
        FeedSet(f, enabled=True, allowed_tools=["other"]).declare("t", "fx")
    assert e.value.code == "off"
    f.publish("fx", {"symbol": "EURUSD", "last": 7.0})
    key, row = next(s.changes(max_reads=1))
    assert key == "EURUSD" and row["last"] == 7.0


def test_from_rpc_wraps_json_rpc():
    seen = []

    def rpc(req):
        seen.append(req)
        return {"jsonrpc": "2.0", "id": req["id"], "result": {"structuredContent": {"ok": 1}}}
    assert from_rpc(rpc).call_tool("t", {"a": 1}) == {"ok": 1}
    assert seen[0]["params"] == {"name": "t", "arguments": {"a": 1}}
    err = from_rpc(lambda r: {"jsonrpc": "2.0", "id": r["id"], "result": {"isError": True, "content": [{"type": "text", "text": "boom"}]}})
    with pytest.raises(Exception, match="boom"):
        err.call_tool("t", {})


def test_patches_never_repeats_a_quiet_read_without_a_pause():
    """No waiter free (a timed read) and a server that answers a long poll at once with nothing: each read of a quiet feed is followed by a sleep."""
    f = fake()
    slept = []
    w = Waiters(1)
    assert w.acquire()                                   # the only waiter is taken: this stream's reads are not held
    s = McpStream(f, "fx", key=["symbol"], waiters=w, clock=lambda: 0.0, sleep=slept.append)
    s.snapshot()
    list(s.patches(max_reads=4))
    assert "wait_ms" not in f.calls[-1][1]
    assert len(slept) >= 3 and all(x > 0 for x in slept)
    slept2 = []
    s2 = McpStream(f, "fx", key=["symbol"], clock=lambda: 0.0, sleep=slept2.append)   # a long poll that the (fake) server answers at once
    s2.snapshot()
    list(s2.patches(max_reads=4))
    assert f.calls[-1][1]["wait_ms"] == 15000
    assert len(slept2) >= 3 and all(x > 0 for x in slept2)
