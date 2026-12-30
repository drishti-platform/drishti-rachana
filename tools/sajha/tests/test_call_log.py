# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The Kit's tool-call log (drishti_rachana_genui/calls.py): off as shipped; when on, one line per call with names, times, codes and sizes
only. A canary value placed in the arguments, the rows a data tool returns and the brief never reaches the log, whatever the outcome
(success, refusal, error, timeout)."""
import json

import pytest

import risk_data
from drishti_rachana_genui import calls, rows
from drishti_rachana_genui.base import KitTool
from drishti_rachana_genui.settings import Settings

CANARY = "CANARY-7f3a91c2-do-not-log"
LIMITS = {"limit_use": risk_data.SCHEMAS["limit_use"]}
SUTRA = f"""rachana: 1.9
sutra: limits-board
version: 1
doc:
  summary: Limit use across the firm, breaches first. {CANARY}
  description: The limits of the day with what is used, the headroom and the share used.
libraries: [finance@1]
title: {{ id: "'Limits'" }}
data:
  limit_use: {{ table: limit_use }}
panels:
  - use: finance/limit-table@1
    with: {{ rows: {{ from: $.limit_use, columns: {{ name: LIMIT_NAME, limit: LIMIT_USD, used: USED_USD }} }} }}
"""


def _lines(folder):
    out = []
    for f in sorted(folder.glob("*")):
        out += [json.loads(l) for l in f.read_text(encoding="utf-8").splitlines() if l.strip()]
    return out


def _text(folder):
    return "".join(f.read_text(encoding="utf-8") for f in sorted(folder.glob("*")))


class _Probe(KitTool):
    """A stand-in tool (describe_data's definition) whose run is chosen by the test: success with canary rows, a refusal, an error, a
    timeout, each carrying the canary in every place a value could travel."""
    TOOL = "describe_data"

    def __init__(self, behaviour):
        super().__init__({})
        self.behaviour = behaviour

    def run(self, arguments):
        return self.behaviour(arguments)


def _rows(arguments):
    return {"rows": [{"NAME": CANARY, "VALUE": 1}] * 3, "brief": arguments.get("brief"), "ok": True}


def _refuse(arguments):
    return {"code": "RGK-215", "message": f"refused: {CANARY}", "fix": {"hint": CANARY}}


def _refuse_odd_code(arguments):
    return {"code": CANARY, "message": CANARY}


def _error_answer(arguments):
    return {"published": False, "error": {"code": CANARY, "message": CANARY, "table": CANARY}}


def _raise(arguments):
    raise ValueError(f"bad value {CANARY}")


def _timeout(arguments):
    raise TimeoutError(f"no answer for {CANARY}")


def _timeout_wrapped(arguments):
    import urllib.error
    raise urllib.error.URLError(TimeoutError(CANARY))


ARGS = {"query": CANARY, "brief": f"build me a board of {CANARY}", "tables": {"t": {"rows": [{"X": CANARY}]}}, "token": CANARY}


def test_off_as_shipped_writes_nothing(tmp_path, kit):
    assert Settings.load({}).call_log_folder == ""
    assert kit.call_log_folder == "" and calls.folder() is None
    _Probe(_rows).execute(dict(ARGS))
    with pytest.raises(ValueError):
        _Probe(_raise).execute(dict(ARGS))
    assert not any(p.name.startswith("rachana-genui-calls") for p in tmp_path.rglob("*"))


def test_the_folder_is_a_setting_from_the_environment(tmp_path):
    s = Settings.load({"RACHANA_GENUI_CALL_LOG_FOLDER": str(tmp_path / "calls")})
    assert s.call_log_folder == str(tmp_path / "calls")


@pytest.mark.parametrize("behaviour, expected", [
    (_rows, "ok"), (_refuse, "RGK-215"), (_refuse_odd_code, "refused"), (_error_answer, "refused"),
])
def test_answers_log_codes_and_sizes_never_values(tmp_path, kit, behaviour, expected):
    kit.call_log_folder = str(tmp_path / "calls")
    out = _Probe(behaviour).execute(dict(ARGS))
    assert out == behaviour(dict(ARGS))                       # the answer passes through unchanged
    (line,) = _lines(tmp_path / "calls")
    assert set(line) == set(calls.FIELDS)
    assert line["tool"] == "describe_data" and line["outcome"] == expected
    assert line["bytes_in"] > 0 and line["bytes_out"] > 0 and line["ms"] >= 0 and len(line["request"]) == 32
    assert CANARY not in _text(tmp_path / "calls")


@pytest.mark.parametrize("behaviour, exc, expected", [
    (_raise, ValueError, "error"), (_timeout, TimeoutError, "timeout"), (_timeout_wrapped, Exception, "timeout"),
])
def test_failures_log_the_kind_never_the_message(tmp_path, kit, behaviour, exc, expected):
    kit.call_log_folder = str(tmp_path / "calls")
    with pytest.raises(exc):
        _Probe(behaviour).execute(dict(ARGS))
    (line,) = _lines(tmp_path / "calls")
    assert line["outcome"] == expected and line["bytes_out"] == 0
    assert CANARY not in _text(tmp_path / "calls")


def test_real_tools_with_canary_arguments_and_rows(tmp_path, kit, tools):
    kit.call_log_folder = str(tmp_path / "calls")
    rows.register_tool("canary_data", lambda a: {"rows": [{"LIMIT_NAME": CANARY, "LIMIT_USD": 10, "USED_USD": 4}] * 4})
    kit.data_tools = ["risk_data", "canary_data"]
    try:
        tools["search_fragments"].execute({"query": f"limits {CANARY}"})
        bad = tools["check_sutra"].execute({"sutra": SUTRA.replace("used: USED_USD", f"used: {CANARY}"), "tables": LIMITS})
        assert not bad.get("ok", True) or bad.get("problems")
        token = tools["check_sutra"].execute({"sutra": SUTRA, "tables": LIMITS})["check_token"]
        src = {"limit_use": {"tool": "canary_data", "arguments": {"view": CANARY}, "path": "rows"}}
        assert tools["publish_ui"].execute({"sutra": SUTRA, "check_token": "x", "tables": src})["error"]["code"] == "RGK-170"
        out = tools["publish_ui"].execute({"sutra": SUTRA, "check_token": token, "tables": src, "title": CANARY})
        assert out["published"]
    finally:
        rows.unregister_tool("canary_data")
    got = _lines(tmp_path / "calls")
    assert [l["tool"] for l in got] == ["search_fragments", "check_sutra", "check_sutra", "publish_ui", "publish_ui"]
    assert [l["outcome"] for l in got][-2:] == ["RGK-170", "ok"]
    assert CANARY not in _text(tmp_path / "calls")
    assert len({l["request"] for l in got}) == len(got)


def test_a_log_that_cannot_be_written_never_fails_the_call(tmp_path, kit):
    blocker = tmp_path / "file"
    blocker.write_text("x", encoding="utf-8")
    kit.call_log_folder = str(blocker / "calls")              # a folder under a file: cannot be made
    assert _Probe(_rows).execute(dict(ARGS))["ok"] is True
