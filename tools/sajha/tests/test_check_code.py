# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""check_code through both backends: one implementation (the compiler's, on V8), the same answer on each; the curve panel passes and an
undeclared read is refused. Skipped where the engine or a bundle with checkCode is not installed (the bundle is rebuilt by tools/js)."""
import json
from pathlib import Path

import pytest

from drishti_rachana_genui import checker
from drishti_rachana_genui.backends.drishti import DrishtiBackend
from drishti_rachana_genui.backends.standalone import StandaloneBackend

RES = Path(__file__).resolve().parents[3] / "java" / "rachana-core" / "src" / "test" / "resources" / "code"
DECLARATION = {
    "id": "curve-editor", "kind": "code", "bundle": "sha256:" + "0" * 64, "why": "drag points on a curve; no element offers it",
    "alt": "Curve editor (stopped): the curve is shown as a table below", "reads": {"curve": "curve", "limits": "limits"},
    "state": {"in": ["asof"], "out": ["picked"]}, "emits": {"point-moved": {"tenor": "text", "value": "number"}},
    "actions": ["curve.propose"], "on": {"point-moved": [{"set": {"state": "picked", "to": "event.tenor"}}]},
}


def _engine_or_skip():
    eng = checker.engine()
    if eng is None:
        pytest.skip("the engine (drishti-rachana[v8]) is not installed")
    try:
        eng.check_code("0;", DECLARATION)
    except Exception as e:  # noqa: BLE001 - a bundle built before check_code
        pytest.skip(f"the installed bundle has no checkCode: {e}")


def test_both_backends_answer_with_the_one_implementation():
    _engine_or_skip()
    script = (RES / "curve-worker.js").read_text(encoding="utf-8")
    one = StandaloneBackend().check_code({"script": script, "declaration": DECLARATION})
    two = DrishtiBackend().check_code({"script": script, "declaration": DECLARATION})
    assert one == two
    assert one["ok"] is True and one["problems"] == []
    assert one["hash"].startswith("sha256:") and len(one["hash"]) == 71
    assert one["facts"]["interactive"] is True and one["declaration"].startswith("sha256:")


def test_an_undeclared_read_is_refused_with_its_place():
    _engine_or_skip()
    out = checker.check_code('(function () { drishti.read("positions"); })();', DECLARATION)
    assert out["ok"] is False
    assert [(p["code"], p["line"], p["column"]) for p in out["problems"]] == [("RCH-2193", 1, 29)]
    json.dumps(out)
