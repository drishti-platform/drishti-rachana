# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The advice lint of a generated Sutra (drishti_rachana_genui.lint): each rule warns on what it names and stays quiet otherwise."""
from drishti_rachana_genui.lint import lint


def doc(*panels, **data):
    return {"data": data, "panels": list(panels)}


def codes(d, offered=None):
    return [x["code"] for x in lint(d, offered)]


def test_a_donut_of_too_many_slices():
    rows = [{"label": str(i), "value": i} for i in range(13)]
    donut = {"id": "d", "kind": "hbar", "shape": "donut", "rows": "$.t"}
    assert codes(doc(donut, t={"rows": rows})) == ["RGK-136"]
    assert codes(doc(donut, t={"rows": rows[:12]})) == []
    assert codes(doc(donut, t={"table": "t"})) == []                                  # no rows written: nothing to say


def test_a_line_whose_x_is_not_in_order():
    line = {"id": "l", "kind": "line", "rows": "$.t", "x": "day", "y": "v"}
    assert codes(doc(line, t={"rows": [{"day": "2026-01-02"}, {"day": "2026-01-01"}]})) == ["RGK-137"]
    assert codes(doc(line, t={"rows": [{"day": "2026-01-01"}, {"day": "2026-01-02"}]})) == []


def test_a_metric_with_no_fmt():
    assert codes(doc({"id": "m", "kind": "metric", "value": 1})) == ["RGK-138"]
    assert codes(doc({"id": "m", "kind": "metric", "value": 1, "fmt": "amount0"})) == []


def test_a_table_of_too_many_columns():
    many = [{"label": str(i), "bind": "@.a"} for i in range(21)]
    assert codes(doc({"id": "t", "kind": "table", "rows": "$.t", "columns": many})) == ["RGK-139"]
    offered = {"trades": {"columns": [{"name": str(i)} for i in range(25)]}}
    assert codes(doc({"id": "t", "kind": "table", "rows": "$.t"}, t={"table": "trades"}), offered) == ["RGK-139"]


def test_panels_inside_groups_are_read_too():
    assert codes(doc({"id": "g", "kind": "group", "panels": [{"id": "m", "kind": "metric", "value": 1}]})) == ["RGK-138"]


def test_a_certain_fix_of_the_compiler_is_answered_as_edits(monkeypatch):
    from drishti_rachana_genui import checker
    edit = {"range": {"start": {"line": 1, "column": 1, "offset": 0}, "end": {"line": 1, "column": 2, "offset": 1}}, "text": "x"}

    class Engine:
        def check(self, text, file, files, fix):
            assert fix
            return {"ok": False, "problems": [{"code": "RCH-2021", "severity": "error", "message": "unknown panel kind 'tabel'",
                                               "range": {"start": {"line": 3, "column": 5}}, "path": "/panels/0/kind", "fix": [edit]}]}

        def doc_lint(self, *a, **k):
            return []

    monkeypatch.setattr(checker, "engine", lambda: Engine())
    out = checker.check("sutra: a\nversion: 1\npanels: []\n", count=False)
    assert [p["fix"] for p in out["problems"] if p["code"] == "RCH-2021"] == [{"edits": [edit]}]
