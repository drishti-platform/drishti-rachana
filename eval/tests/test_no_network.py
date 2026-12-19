# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""No network in the evaluation: the sockets are refused during the tests, and the files an eval run executes hold no address and no model name."""
import ast
import re
import socket
from pathlib import Path

import pytest

EVAL = Path(__file__).resolve().parents[1]


def test_a_socket_is_refused():
    with pytest.raises(RuntimeError, match="no network in tests"):
        socket.create_connection(("127.0.0.1", 9))
    with pytest.raises(RuntimeError, match="no network in tests"):
        socket.socket().connect(("127.0.0.1", 9))



# The files an eval run executes: the guard scans exactly these. A module the runner imports from eval/ must be listed here.
RUN_FILES = ["rachana_eval.py", "scores.py", "taskset.py", "providers/openai_compat.py", "providers/direct.py"]
RUN_GLOBS = ["gen/*.py"]
BAD = re.compile(r"https?://|localhost|127\.0\.0\.1|qwen|llama|mistral|gemma|phi-|gpt-|claude|ollama", re.I)


def run_files():
    return [EVAL / f for f in RUN_FILES] + [p for g in RUN_GLOBS for p in sorted(EVAL.glob(g))]


def test_the_files_an_eval_run_executes_hold_no_address_and_no_model_name():
    found = [f"{f.name}:{n}: {line.strip()[:80]}" for f in run_files() for n, line in enumerate(f.read_text(encoding="utf-8").splitlines(), 1) if BAD.search(line)]
    assert found == []


def test_every_eval_module_the_runner_imports_is_in_the_list():
    tree = ast.parse((EVAL / "rachana_eval.py").read_text(encoding="utf-8"))
    mods = {n.module if isinstance(n, ast.ImportFrom) else a.name for n in ast.walk(tree) if isinstance(n, (ast.Import, ast.ImportFrom))
            for a in (n.names if isinstance(n, ast.Import) else [None]) if (n.module if isinstance(n, ast.ImportFrom) else a.name)}
    local = {m.split(".")[0] for m in mods if (EVAL / f"{m.split('.')[0]}.py").is_file()}
    assert local and {f"{m}.py" for m in local} <= {p.name for p in run_files()}, local
