# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The application tasks (eval/apps): sixty well-formed tasks, expected documents that keep the rules of a generated application, and generated
files that match their source."""
import copy
import sys
from pathlib import Path

APPS = Path(__file__).resolve().parents[1] / "apps"
sys.path.insert(0, str(APPS))
sys.path.insert(0, str(APPS / "gen"))
import appset  # noqa: E402
import make_app_tasks  # noqa: E402

TASKS = appset.load_tasks()


def test_sixty_tasks_in_six_families_validate():
    assert len(TASKS) == 60 and appset.validate_set(TASKS) == []


def test_the_files_on_disk_are_what_the_generator_writes():
    assert make_app_tasks.main(["--check"]) == 0


def test_a_task_that_offers_less_than_its_documents_use_is_refused():
    task = copy.deepcopy(TASKS[[t["category"] for t in TASKS].index("form-workflow")])
    task["actions"], task["tables"] = [], []
    out = appset.validate(task)
    assert any("actions not offered" in m for m in out) and any("table not offered" in m for m in out), out
