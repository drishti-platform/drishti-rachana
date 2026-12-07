# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Framed streaming (spec/1/STREAMING.md) through the V8 path: Python runs Core's StreamAssembler from the bundle, so its answers are the JVM's.
Skipped without mini-racer or a built bundle (python3 tools/js/build_js.py)."""
import pytest

pytest.importorskip("py_mini_racer")
from drishti_rachana.engine import BUNDLE_DIR, Rachana  # noqa: E402
from drishti_rachana.stream import StreamAssembler, StreamError, same_view  # noqa: E402

pytestmark = pytest.mark.skipif(not (BUNDLE_DIR / "rachana.tools.js").is_file(), reason="bundle not built (tools/js/build_js.py)")

HEAD = {"rachana": "1.5", "sutra": "orders-screen", "version": 1, "data": {"orders": {"rows": [{"id": "A-1", "qty": 5}, {"id": "A-2", "qty": 7}]}}}
ORDERS = {"id": "orders", "kind": "grid", "rows": "$.orders", "row-model": "client", "columns": [{"label": "Order", "bind": "@.id"}]}
TOTAL = {"id": "total", "kind": "metric", "title": "Orders", "value": "count($.orders)"}


class Clock:
    now = 0

    def __call__(self):
        return self.now


@pytest.fixture(scope="module")
def engine():
    return Rachana()


def names(step):
    return [o["op"] for o in step["ops"]]


def test_tool_calls_draw_the_plan_and_the_end_equals_the_whole(engine):
    clock = Clock()
    s = StreamAssembler(engine, clock=clock)
    b = s.begin(HEAD, plan=[{"id": "orders", "title": "Orders", "kind": "grid"}, {"id": "total", "kind": "metric"}])
    assert names(b) == ["paint", "skeleton"]
    clock.now = 100
    p = s.panel(ORDERS)
    assert names(p) == ["panel-add"] and "orders" in p["ops"][0]["datasets"]
    assert p["ops"][0]["panel"]["data"]["rowModel"] == "client"
    clock.now = 200
    s.panel(TOTAL)
    clock.now = 300
    e = s.end()
    assert names(e) == ["done"] and e["matched"] is True
    v = s.view()
    assert same_view(v["streamed"], v["viewModel"]) and v["state"] == "done"
    s.close()


def test_documents_give_the_same_ops_as_tool_calls(engine):
    tools = StreamAssembler(engine, clock=Clock())
    ops = tools.begin(HEAD)["ops"] + tools.panel(ORDERS)["ops"] + tools.panel(TOTAL)["ops"] + tools.end()["ops"]
    docs = StreamAssembler(engine, clock=Clock())
    text = ('rachana: "1.5"\nsutra: orders-screen\nversion: 1\ndata:\n  orders: { rows: [ { id: A-1, qty: 5 }, { id: A-2, qty: 7 } ] }\n---\n'
            'id: orders\nkind: grid\nrows: $.orders\nrow-model: client\ncolumns: [ { label: Order, bind: "@.id" } ]\n---\n'
            'id: total\nkind: metric\ntitle: Orders\nvalue: "count($.orders)"\n')
    assert docs.feed(text)["ops"] + docs.finish()["ops"] == ops


def test_a_refused_panel_is_mended_by_sending_it_again(engine):
    s = StreamAssembler(engine, clock=Clock())
    s.begin(HEAD)
    bad = s.panel({"id": "orders", "kind": "gridd", "rows": "$.orders"})
    assert bad["accepted"] is False and bad["problems"][0]["code"] == "RCH-2021" and bad["problems"][0]["place"] == "orders"
    assert s.panel(ORDERS)["accepted"] is True
    assert s.end()["matched"] is True


def test_quiet_for_too_long_ends_the_stream(engine):
    clock = Clock()
    s = StreamAssembler(engine, clock=clock)
    s.begin(HEAD, plan=[{"id": "orders"}])
    clock.now = 29000
    assert s.tick()["accepted"] is True
    clock.now = 31000
    t = s.tick()
    assert names(t) == ["error", "done"] and t["problems"][0]["code"] == "RCH-5043" and t["state"] == "failed"


def test_a_stream_that_is_not_open_is_an_error(engine):
    s = StreamAssembler(engine, clock=Clock())
    s.close()
    with pytest.raises(StreamError):
        s.panel(ORDERS)


def test_a_hosts_rules_refuse_a_panel_and_the_end_and_a_closed_stream_is_freed(engine):
    from drishti_rachana.stream import open_streams
    before = open_streams(engine)
    s = StreamAssembler(engine, clock=Clock())
    assert open_streams(engine) == before + 1
    s.begin(HEAD)
    rule = [{"code": "RGK-135", "severity": "error", "message": "a hand-written link"}]
    p = s.panel(TOTAL, host=rule)
    assert p["accepted"] is False and p["ops"] == [] and p["problems"][0]["code"] == "RGK-135" and p["problems"][0]["place"] == "total"
    assert s.panel(TOTAL)["accepted"] is True
    e = s.end(host=[{"code": "RGK-110", "severity": "error", "message": "an address"}])
    assert e["accepted"] is False and e["state"] == "failed" and names(e) == ["error", "done"]
    assert [x["code"] for x in e["problems"]] == ["RCH-5046", "RGK-110"]
    s.close()
    assert open_streams(engine) == before
