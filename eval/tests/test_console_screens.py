# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Console screens: the task file parses and holds to its own rules, and the adaptors translate or say they cannot."""
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from console_screens.adaptors import ADAPTORS, Gap, Outside, Unmapped  # noqa: E402
from console_screens.screens import load_tasks, preflight, score, validate_set  # noqa: E402


def test_the_five_tasks_are_sound():
    tasks = load_tasks()
    assert len(tasks) == 5
    assert validate_set(tasks) == []


def test_an_adaptor_translates_says_gap_or_says_unmapped():
    users = ADAPTORS["admin-users"]
    assert users.translate("[data-dialog]") == "[data-overlay='user-form']"
    assert "tbody tr:has-text('ada') [data-action='edit']" in users.translate("tr[data-user='ada'] [data-edit]")
    with pytest.raises(Gap):
        users.translate("?q= in the address")
    with pytest.raises(Outside):
        users.translate("/admin/audit")
    with pytest.raises(Unmapped):
        users.translate("[data-nothing]")


def test_patterns_expand():
    assert ADAPTORS["approvals"].translate("[data-ap-act=reject]") == "[data-action='reject']"
    assert ADAPTORS["admin-cluster"].translate("#netTabFiles") == "[role=tab]:has-text('Files')"


def test_preflight_and_the_three_numbers():
    task = next(t for t in load_tasks() if t["screen"] == "approvals")
    offered = {t["name"] for t in task["tables"]}
    assert preflight(task, set()) == sorted(offered)
    assert score(task, set())["runnable"] is False
    every = {f"{f}::{t}": True for f, names in ADAPTORS["approvals"].tests.items() for t in names}
    row = score(task, offered, {"checked": True, "layout": True, "accessibility": True, "phone": True, "hand_edits": 0, "tests": every})
    assert row["counts"] is True and row["tests_passed"] == row["tests_listed"] == 4
    assert (row["features_passing"], row["features_asked"], len(row["features_not_measured"])) == (5, 6, 1)
