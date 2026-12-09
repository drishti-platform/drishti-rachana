# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Light tests of the GenUI kit, on its own (no SAJHA, no JVM, no V8 bundle needed):  python -m pytest -q tools/sajha/tests"""
import importlib.util
import sys
from pathlib import Path

import pytest

KIT = Path(__file__).resolve().parents[1]
ROOT = KIT.parents[1]
for p in (KIT, KIT / "example", ROOT / "python" / "src"):
    if str(p) not in sys.path:
        sys.path.insert(0, str(p))

from drishti_rachana_genui import boards, checker, links, rows  # noqa: E402
from drishti_rachana_genui.settings import Settings, use  # noqa: E402


@pytest.fixture(autouse=True)
def kit(tmp_path):
    s = Settings.load({})
    # the cases of the kit were written for the general libraries; the domain libraries have their own evaluation (eval/search)
    s.libraries = [str(ROOT / "libraries" / n) for n in ("core", "finance", "ops", "ai")]
    s.host, s.port, s.public_url = "127.0.0.1", 0, ""
    s.require_engine = False
    s.data_tools = ["risk_data"]
    s.audit_file = str(tmp_path / "audit.jsonl")
    use(s)
    checker.reset_attempts()
    kept_engine = checker._engine
    import risk_data
    rows.register_tool("risk_data", risk_data.tool)
    links.clear()
    yield s
    links.clear()
    rows.unregister_tool("risk_data")
    boards.stop_server()
    boards.STORE.streams.clear()
    boards.STORE.boards.clear()
    checker._engine = kept_engine


def load_tool(name):
    spec = importlib.util.spec_from_file_location(name, KIT / "tools" / f"{name}.py")
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


@pytest.fixture
def tools():
    out = {}
    for n in ("search_fragments", "get_fragment", "describe_data", "describe_links", "check_sutra", "publish_ui"):
        mod = load_tool(n)
        cls = next(v for v in vars(mod).values() if isinstance(v, type) and getattr(v, "TOOL", "") == n)
        out[n] = cls({})
    return out


@pytest.fixture
def fake_engine():
    """The V8 engine replaced by a test double that speaks the stream calls (tests/fake_stream_engine.py)."""
    from fake_stream_engine import FakeEngine
    checker._engine = FakeEngine()
    return checker._engine


@pytest.fixture
def stream_tools():
    """begin_ui, add_panel and end_ui (framed streaming), loaded as SAJHA's plugin loader loads a tool."""
    out = {}
    for n in ("begin_ui", "add_panel", "end_ui"):
        mod = load_tool(n)
        cls = next(v for v in vars(mod).values() if isinstance(v, type) and getattr(v, "TOOL", "") == n)
        out[n] = cls({})
    return out
