# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""describe_table and update_dashboard: a table's columns and (for a published board) its profile without any value; a board changed under
its own link, by a new Sutra or by editing operations, checked like any publish, never for another user and never half-applied."""
import jsonschema
import pytest

from conftest import load_tool
from drishti_rachana_genui import audit, boards, checker
from drishti_rachana_genui.backends import standalone
from drishti_rachana_genui.base import definition
from test_tools import SUTRA


@pytest.fixture
def more(kit, tools):
    import risk_data
    standalone.register_table("limit_use", risk_data.SCHEMAS["limit_use"]["columns"], "One row per limit.")
    for n in ("describe_table", "update_dashboard"):
        mod = load_tool(n)
        tools[n] = next(v for v in vars(mod).values() if isinstance(v, type) and getattr(v, "TOOL", "") == n)({})
    yield tools
    standalone.unregister_table("limit_use")


def call(tools, name, args):
    tools[name].validate_arguments(args)
    out = tools[name].execute(args)
    jsonschema.validate(out, definition(name)["outputSchema"])
    return out


def publish(tools):
    token = call(tools, "check_sutra", {"sutra": SUTRA})["check_token"]
    return call(tools, "publish_ui", {"sutra": SUTRA, "check_token": token,
                                      "tables": {"limit_use": {"tool": "risk_data", "arguments": {"view": "limit_use"}, "path": "rows"}}})


def test_describe_a_table_before_and_after_a_board(more):
    a = call(more, "describe_table", {"table": "limit_use"})
    assert a["found"] and "LIMIT_NAME" in [c["name"] for c in a["columns"]] and "rows" not in a
    board = publish(more)["board"]
    b = call(more, "describe_table", {"table": "limit_use", "board": board})
    col = next(c for c in b["columns"] if c["name"] == "LIMIT_NAME")
    assert b["rows"] > 0 and col["distinct"] > 1 and col["empty"] == 0
    assert all(not set(c) - {"name", "type", "ref", "distinct", "empty"} for c in b["columns"]), "a profile carries counts, never values"


def test_describe_an_unknown_table_names_the_known_ones(more):
    a = call(more, "describe_table", {"table": "nope"})
    assert a["found"] is False and "limit_use" in a["tables"]


def test_update_with_a_new_sutra_keeps_the_link_and_the_rows(more, monkeypatch):
    first = publish(more)
    b = boards.STORE.get(first["board"])
    rows_before = b.tables["limit_use"]["rows"]
    new = SUTRA.replace("'Limits'", "'Limits today'")
    u = call(more, "update_dashboard", {"board": first["board"], "sutra": new})
    assert u["updated"] and u["url"] == first["url"] and u["version"] == first["version"] + 1
    assert b.sutra == new and b.tables["limit_use"]["rows"] is rows_before


def test_a_sutra_that_fails_the_check_changes_nothing(more):
    first = publish(more)
    u = call(more, "update_dashboard", {"board": first["board"], "sutra": SUTRA.replace("$.limit_use", "$.other")})
    assert u["updated"] is False and u["error"]["code"] == "RGK-171" and u["problems"]
    b = boards.STORE.get(first["board"])
    assert b.sutra == SUTRA and b.version == first["version"]


class Edits:
    """The compiler's edit as a double: a set-title operation rewrites the title line; anything else is refused."""
    def edit(self, sutra, op):
        if op.get("op") == "set-title":
            return {"text": sutra.replace("'Limits'", f"'{op['title']}'")}
        return {"problems": [{"code": "RCH-5001", "severity": "error", "message": "no such operation"}]}

    def check(self, *a, **k):
        return {"problems": []}

    def doc_lint(self, *a, **k):
        return []


def test_operations_are_applied_in_order_or_not_at_all(more, monkeypatch):
    first = publish(more)
    monkeypatch.setattr(checker, "engine", lambda: Edits())
    bad = call(more, "update_dashboard", {"board": first["board"], "operations": [{"op": "set-title", "title": "A"}, {"op": "zap"}]})
    assert bad["updated"] is False and bad["error"]["code"] == "RGK-176" and "operation 2" in bad["error"]["message"]
    assert boards.STORE.get(first["board"]).version == first["version"]
    good = call(more, "update_dashboard", {"board": first["board"], "operations": [{"op": "set-title", "title": "Today"}]})
    assert good["updated"] and "'Today'" in good["sutra"] and boards.STORE.get(first["board"]).sutra == good["sutra"]


def test_one_change_and_only_the_owners(more, monkeypatch):
    first = publish(more)
    assert call(more, "update_dashboard", {"board": first["board"]})["error"]["code"] == "RGK-175"
    both = {"board": first["board"], "sutra": SUTRA, "operations": [{"op": "set-title", "title": "A"}]}
    assert call(more, "update_dashboard", both)["error"]["code"] == "RGK-175"
    monkeypatch.setattr(audit, "caller", lambda: "someone-else")
    assert call(more, "update_dashboard", {"board": first["board"], "sutra": SUTRA})["error"]["code"] == "RGK-172"
    assert call(more, "describe_table", {"table": "limit_use", "board": first["board"]})["error"]["code"] == "RGK-172"
    assert call(more, "update_dashboard", {"board": "AAAAAAAAAAAAAAAA", "sutra": SUTRA})["error"]["code"] == "RGK-172"


def test_an_unknown_board_and_anothers_are_refused_in_the_same_words(more, monkeypatch):
    first = publish(more)
    monkeypatch.setattr(audit, "caller", lambda: "someone-else")
    unknown = "AAAAAAAAAAAAAAAA"
    token = checker.token_for(SUTRA)
    for name, args in (("update_dashboard", {"sutra": SUTRA}), ("describe_table", {"table": "limit_use"}),
                       ("publish_ui", {"sutra": SUTRA, "check_token": token})):
        said = {b: call(more, name, {**args, "board": b})["error"] for b in (first["board"], unknown)}
        theirs, nobodys = said[first["board"]], said[unknown]
        assert theirs["code"] == nobodys["code"] == "RGK-172", name
        assert theirs["message"].replace(first["board"], unknown) == nobodys["message"], name
