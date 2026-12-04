# Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
"""Shared fixtures: the application served on a free port for the whole session, a stand-in for the browser's compile, and Node when there is one."""
import os
import shutil
import socket
import sys
import threading
import time
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[1]
sys.path[:0] = [str(ROOT), str(Path(__file__).resolve().parent)]


def _free_port() -> int:
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        return s.getsockname()[1]


PORT = _free_port()
os.environ["GENUI_APP_PORT"] = str(PORT)
os.environ.setdefault("GENUI_APP_COMPILER_SERVER", "browser")      # the default interpreter has no mini-racer; v8 tests skip themselves

HAVE_NODE = shutil.which("node") is not None
needs_node = pytest.mark.skipif(not HAVE_NODE, reason="Node.js is not installed: it stands in for the browser's compile in these tests")


def _mini_racer() -> bool:
    try:
        import py_mini_racer  # noqa: F401
        return True
    except ImportError:
        return False


needs_v8 = pytest.mark.skipif(not _mini_racer(), reason="mini-racer is not installed (pip install mini-racer): the v8 compiler mode cannot run")


@pytest.fixture(scope="session")
def served():
    import uvicorn
    from app.main import app
    server = uvicorn.Server(uvicorn.Config(app, host="127.0.0.1", port=PORT, log_level="warning"))
    t = threading.Thread(target=server.run, daemon=True)
    t.start()
    for _ in range(100):
        try:
            socket.create_connection(("127.0.0.1", PORT), timeout=0.2).close()
            break
        except OSError:
            time.sleep(0.1)
    yield f"http://127.0.0.1:{PORT}"
    server.should_exit = True
    t.join(timeout=5)


@pytest.fixture(scope="session")
def client(served):
    import httpx
    with httpx.Client(base_url=served, timeout=30) as c:
        yield c


@pytest.fixture(scope="session")
def node_engine():
    if not HAVE_NODE:
        pytest.skip("Node.js is not installed")
    from node_engine import NodeEngine
    e = NodeEngine()
    yield e
    e.close()


class FakePage:
    """The browser's part of compiler.server = browser, in a thread: subscribes as a page would, compiles each request on the same
    bundle through Node and posts the verdict back (what static/compile-agent.js does in a real page)."""

    def __init__(self, engine):
        from app import compiler, mcp  # noqa: F401
        from rachana_genui import catalogue
        from rachana_genui.settings import settings
        self.compiler, self.engine, self.stop = compiler, engine, False
        self.catalogue = lambda: catalogue.load(settings().libraries)
        self.q = compiler.BROKER.subscribe()
        self.seen: list = []
        self.t = threading.Thread(target=self.run, daemon=True)
        self.t.start()

    def run(self):
        import queue
        while not self.stop:
            try:
                m = self.q.get(timeout=0.2)
            except queue.Empty:
                continue
            req = dict(m["request"])
            if m["fn"] == "check":
                res = self.engine.check(req["sutra"], req.get("file", "x.sutra.yaml"), req.get("since"), self.catalogue().library_files(m["libraries"]) if m["libraries"] else None)
            else:
                res = {"problems": self.engine.doc_lint(req["text"], req.get("file", "x"), req.get("kind"), req.get("severity"))}
            self.seen.append(m["fn"])
            self.compiler.BROKER.post(m["id"], res)

    def close(self):
        self.stop = True
        self.compiler.BROKER.unsubscribe(self.q)


@pytest.fixture()
def fake_page(node_engine):
    p = FakePage(node_engine)
    yield p
    p.close()
