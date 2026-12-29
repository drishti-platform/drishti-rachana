# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The screen operation `view` takes an application event and the flows' drafts (level 1.10, SPEC 2.18.4 and 2.18.5): a bind that hears an
event evaluates the page's on: list with it (a `when` may read the event and the page's data alike), and only that bind; a flow panel binds on
the step the host gives. Runs the built tools bundle under Node (as the Node conformance runner does); skipped without node or a
built bundle (python3 tools/js/build_js.py)."""
import json
import shutil
import subprocess
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[2]
BUNDLE = ROOT / "js" / "packages" / "rachana" / "dist" / "rachana.tools.js"
FORMATS = [ROOT / "spec" / "1" / "formats.yaml", ROOT / "tools" / "conformance" / "profile" / "drishti-formats.yaml"]
pytestmark = pytest.mark.skipif(shutil.which("node") is None or not BUNDLE.is_file(), reason="node or the bundle is missing (tools/js/build_js.py)")

# one Node process: init the bundle, run each [op, request] in order on the same screens, print the answers as one JSON list
DRIVER = """
import { readFileSync } from "node:fs";
import { pathToFileURL } from "node:url";
const [bundle, formats, steps] = JSON.parse(readFileSync(0, "utf8"));
const rachana = await import(pathToFileURL(bundle).href);
rachana.init("core,drishti", JSON.stringify(formats.map((f) => readFileSync(f, "utf8"))));
process.stdout.write(JSON.stringify(steps.map(([op, req]) => JSON.parse(rachana.screen(op, JSON.stringify(req))))));
"""


def run(steps):
    out = subprocess.run(["node", "--input-type=module", "-e", DRIVER], input=json.dumps([str(BUNDLE), [str(f) for f in FORMATS], steps]),
                         capture_output=True, text=True, timeout=120, check=True)
    answers = json.loads(out.stdout)
    for a in answers:
        assert "error" not in a, a
    return answers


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


def opening(sutra):
    return ["open", {"sutra": sutra, "since": "1.10", "profile": "core", "files": {"desk.app.yaml": APP}, "given": {"today": "2026-01-15"}}]


def test_a_bind_hears_the_event_it_is_given_and_only_that_bind():
    refresh = [{"do": "refresh", "scope": "data", "names": ["breaches"]}]
    _, heard, draft, plain = run([opening(LIST),
                                  ["view", {"id": 1, "event": {"name": "breach-changed", "payload": {"id": "B1", "status": "submitted"}}}],
                                  ["view", {"id": 1, "event": {"name": "breach-changed", "payload": {"id": "B1", "status": "draft"}}}],
                                  ["view", {"id": 1}]])
    assert heard["viewModel"]["on"]["breach-changed"] == refresh       # the when read the event and the page's rows
    assert draft["viewModel"]["on"]["breach-changed"] == []
    assert plain["viewModel"]["on"]["breach-changed"] == refresh       # the next bind hears no event


def test_a_flow_binds_on_the_step_the_host_gives():
    _, first, moved, kept, cleared = run([opening(ACT), ["view", {"id": 1}],
                                          ["view", {"id": 1, "flows": {"two": {"step": "b", "values": {"x": "7"}}}}],
                                          ["view", {"id": 1}], ["view", {"id": 1, "flows": None}]])
    flow = [a["viewModel"]["panels"][0]["data"] for a in (first, moved, kept, cleared)]
    assert [f["step"] for f in flow] == ["a", "b", "b", "a"]
    assert flow[1]["values"]["x"] == "7" and flow[2]["values"]["x"] == "7"
