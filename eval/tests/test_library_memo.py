# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The compiler keeps the libraries it built: a check or view over library files already sent answers what a fresh engine answers, a changed
library file is refused after the good one was kept, and a check of the same libraries is quick. Needs Node and the tools bundle."""
import json
import shutil
import statistics
import sys
import time
from pathlib import Path

import pytest

EVAL = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(EVAL))
import rachana_eval as ev  # noqa: E402

HAVE_ENGINE = shutil.which("node") is not None and ev.BUNDLE.is_file()
needs_engine = pytest.mark.skipif(not HAVE_ENGINE, reason="node or the tools bundle is missing (python3 tools/js/build_js.py)")
TASKS = {t["id"]: t for t in ev.load_tasks()}
IDS = ["budget-spent", "asset-mix", "open-incidents", "model-scorecard", "mixed-domain-board", "morning-risk-board", "pnl-by-book", "firm-var-tiles"]


def _norm(answer: dict) -> str:
    return json.dumps({k: v for k, v in answer.items() if k != "id"}, sort_keys=True, ensure_ascii=False)


def _inputs(h, task_id):
    task = TASKS[task_id]
    sutra = ev.compose(task, task["accepted"][0])
    return sutra, h.files_for(sutra), ev.Harness.fixture_rows(task)


@needs_engine
def test_a_memo_hit_answers_what_a_fresh_engine_answers():
    h = ev.Harness()
    shared = ev.NodeEngine()
    try:
        inputs = {i: _inputs(h, i) for i in IDS}
        assert len({tuple(sorted({p.split("/")[1] for p in f})) for _, f, _ in inputs.values()}) >= 4
        rounds = [{}, {}]
        for rnd in rounds:
            for i, (sutra, files, rows) in inputs.items():
                rnd[i] = (_norm(shared.check(sutra, files=files)), _norm(shared.view(sutra, files, rows)))
        for i, (sutra, files, rows) in inputs.items():
            fresh = ev.NodeEngine()
            try:
                got = (_norm(fresh.check(sutra, files=files)), _norm(fresh.view(sutra, files, rows)))
            finally:
                fresh.close()
            assert got == rounds[0][i] == rounds[1][i], i
    finally:
        shared.close()
        h.engine.close()


@needs_engine
def test_a_changed_library_file_is_refused_after_the_good_one_was_kept():
    h = ev.Harness()
    eng = ev.NodeEngine()
    try:
        sutra, files, _ = _inputs(h, "budget-spent")
        good = _norm(eng.check(sutra, files=files))
        assert eng.check(sutra, files=files)["ok"] is True
        bad_files = dict(files)
        first = sorted(p for p in bad_files if p.startswith("rachana_libs/core/fragments/"))[0]
        bad_files[first] += "\n# changed\n"
        bad = eng.check(sutra, files=bad_files)
        assert bad["ok"] is False and "RCH-2113" in {p["code"] for p in bad["problems"]}
        assert _norm(eng.check(sutra, files=files)) == good
    finally:
        eng.close()
        h.engine.close()


@needs_engine
def test_checks_of_the_same_libraries_are_quick():
    h = ev.Harness()
    eng = ev.NodeEngine()
    try:
        sutra, files, _ = _inputs(h, "budget-spent")
        for _ in range(2):
            eng.check(sutra, files=files)
        times = []
        for _ in range(7):
            t0 = time.perf_counter()
            eng.check(sutra, files=files)
            times.append(time.perf_counter() - t0)
        assert statistics.median(times) < 0.300, [round(t, 3) for t in times]
    finally:
        eng.close()
        h.engine.close()
