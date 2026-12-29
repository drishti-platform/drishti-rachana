# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The screen operation `view` takes an application event and the flows' drafts (level 1.10, SPEC 2.18.4 and 2.18.5): a bind that hears an
event evaluates the page's on: list with it (a `when` may read the event and the page's data alike), and only that bind; a flow panel binds on
the step the host gives. Runs the bundle on V8; skipped without mini-racer or a built bundle."""
import json

import pytest

pytest.importorskip("py_mini_racer")
from drishti_rachana.engine import BUNDLE_DIR, Rachana  # noqa: E402

pytestmark = pytest.mark.skipif(not (BUNDLE_DIR / "rachana.tools.js").is_file(), reason="bundle not built (tools/js/build_js.py)")

APP = """rachana: 1.10
app: desk
pages:
  list: { sutra: desk-list@1 }
  act:  { sutra: desk-act@1 }
events:
  breach-changed: { id: text, status: text }
"""

LIST = """rachana: 1.10
sutra: desk-list
version: 1
app: desk
title: { id: "'desk-list'" }
data:
  breaches: { rows: [ { id: B1, desk: FX, status: open } ] }
on:
  breach-changed: [ { refresh: { data: [ breaches ] }, when: "event.status != 'draft' && count($.breaches) > 0" } ]
panels:
  - { id: list, kind: table, rows: "$.breaches", columns: [ { label: Breach, bind: "@.id" } ] }
"""

ACT = """rachana: 1.10
sutra: desk-act
version: 1
app: desk
title: { id: "'desk-act'" }
panels:
  - id: two
    kind: flow
    flow:
      steps:
        - { id: a, label: A }
        - { id: b, label: B }
      fields:
        - { id: x, label: X, step: a }
        - { id: y, label: Y, step: b }
"""


@pytest.fixture(scope="module")
def rachana():
    return Rachana()


def screen(r, op, req):
    out = json.loads(r._ctx.call("rachana.screen", op, json.dumps(req), timeout_sec=60))
    assert "error" not in out, out
    return out


def opened(r, sutra):
    return screen(r, "open", {"sutra": sutra, "since": r.levels()["default"], "profile": "core", "files": {"desk.app.yaml": APP},
                              "given": {"today": "2026-01-15"}})["id"]


def test_a_bind_hears_the_event_it_is_given_and_only_that_bind(rachana):
    sid = opened(rachana, LIST)
    heard = screen(rachana, "view", {"id": sid, "event": {"name": "breach-changed", "payload": {"id": "B1", "status": "submitted"}}})
    assert heard["viewModel"]["on"]["breach-changed"] == [{"do": "refresh", "scope": "data", "names": ["breaches"]}]
    draft = screen(rachana, "view", {"id": sid, "event": {"name": "breach-changed", "payload": {"id": "B1", "status": "draft"}}})
    assert draft["viewModel"]["on"]["breach-changed"] == []
    plain = screen(rachana, "view", {"id": sid})                 # the next bind hears nothing: its list was evaluated over an empty event
    assert plain["viewModel"]["on"]["breach-changed"] == [{"do": "refresh", "scope": "data", "names": ["breaches"]}]
    screen(rachana, "close", {"id": sid})


def test_a_flow_binds_on_the_step_the_host_gives(rachana):
    sid = opened(rachana, ACT)
    first = screen(rachana, "view", {"id": sid})["viewModel"]["panels"][0]["data"]
    moved = screen(rachana, "view", {"id": sid, "flows": {"two": {"step": "b", "values": {"x": "7"}}}})["viewModel"]["panels"][0]["data"]
    assert first["step"] == "a" and moved["step"] == "b" and moved["values"]["x"] == "7"
    cleared = screen(rachana, "view", {"id": sid, "flows": None})["viewModel"]["panels"][0]["data"]
    assert cleared["step"] == "a"
    screen(rachana, "close", {"id": sid})
