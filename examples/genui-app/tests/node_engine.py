# Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
"""TEST AID: the vendored Rachana tools bundle (JavaScript) in a Node process, with the two methods the kit's checker asks of an engine
(``check``, ``doc_lint``). The tests use it to stand in for the browser in compiler mode ``browser`` and to compile every example
without mini-racer. The application itself never uses Node."""
from __future__ import annotations

import json
import shutil
import subprocess
import threading
from pathlib import Path
from typing import Any, Optional

from app.config import VENDOR

BUNDLE = VENDOR / "rachana" / "js" / "bundle" / "rachana.tools.js"
HOST = Path(__file__).with_name("node_host.mjs")
LEVEL = "1.4"


class NodeEngine:
    def __init__(self) -> None:
        node = shutil.which("node")
        if not node:
            raise RuntimeError("node is not installed")
        self._lock = threading.Lock()
        self._p = subprocess.Popen([node, str(HOST), str(BUNDLE)], stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True, bufsize=1)

    def _call(self, fn: str, request: dict) -> Any:
        with self._lock:
            assert self._p.stdin and self._p.stdout
            self._p.stdin.write(json.dumps({"fn": fn, "request": request}) + "\n")
            self._p.stdin.flush()
            out = json.loads(self._p.stdout.readline())
        if isinstance(out, dict) and "error" in out and "ok" not in out and "problems" not in out:
            raise RuntimeError(out["error"])
        return out

    def check(self, sutra: str, file: str = "board.sutra.yaml", level: Optional[str] = None, files: Optional[dict] = None) -> dict:
        req: dict = {"sutra": sutra, "file": file, "since": level or LEVEL}
        if files:
            req["files"] = files
        return self._call("check", req)

    def doc_lint(self, text: str, file: str = "sutra.yaml", kind: Optional[str] = None, severity: Optional[str] = None) -> list:
        req: dict = {"text": text, "file": file}
        if kind:
            req["kind"] = kind
        if severity:
            req["severity"] = severity
        return self._call("docLint", req).get("problems", [])

    def close(self) -> None:
        try:
            self._p.stdin.close()  # type: ignore[union-attr]
            self._p.wait(timeout=5)
        except Exception:  # noqa: BLE001
            self._p.kill()
