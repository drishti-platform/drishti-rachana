# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The Kit's tool-call log: one JSON line per tool call, off as shipped (setting ``call_log_folder``, empty by default).

A line holds the tool's name, when the call started (UTC), how long it took, its outcome code, the byte counts of the arguments and of
the answer, and a request id. Nothing else: never an argument value, a row, a file body, a prompt, a brief or a token. The outcome is a
code of a fixed shape (``ok``, ``not-ok``, ``error``, ``timeout`` or a kit/compiler code such as ``RGK-170``); a code read from an
answer that does not have that shape is written as ``refused``, so a value can never reach the log through it. An exception is written
as ``error`` or ``timeout`` with no message (a message may quote a value).

The file is ``rachana-genui-calls-<YYYY-MM-DD>.jsonl`` (UTC day) in the configured folder; the Kit makes no other path. Writing the log
never fails a tool call.
"""
from __future__ import annotations

import json
import logging
import re
import threading
import time
import uuid
from pathlib import Path
from typing import Any, Dict, Optional

from .settings import settings

log = logging.getLogger("drishti_rachana_genui.calls")
_lock = threading.Lock()

CODE = re.compile(r"^[A-Z]{2,5}-[0-9]{1,5}$")
TOOL = re.compile(r"^[a-z][a-z0-9_]{0,63}$")
TRACE = re.compile(r"^[0-9a-f]{32}$")
FIELDS = ("at", "tool", "ms", "outcome", "bytes_in", "bytes_out", "request")


def _size(v: Any) -> int:
    try:
        return len(json.dumps(v, default=str, ensure_ascii=False).encode("utf-8"))
    except Exception:  # noqa: BLE001 - a size never fails a call
        return -1


def _request_id() -> str:
    """SAJHA's trace id of the current request when the Kit runs inside SAJHA (32 hex), else a new id for this call."""
    try:
        from sajha.observability.tracing import current_trace_id   # read-only use
        t = str(current_trace_id() or "")
        if TRACE.match(t):
            return t
    except Exception:  # noqa: BLE001 - outside SAJHA
        pass
    return uuid.uuid4().hex


def _code(v: Any) -> str:
    return v if isinstance(v, str) and CODE.match(v) else "refused"


def outcome(answer: Any) -> str:
    """The outcome code of an answer: the code of an error answer (``{code, message, fix}`` or ``{error: {code}}``), ``not-ok`` for an
    answer that says ``ok: false`` without one, else ``ok``."""
    if not isinstance(answer, dict):
        return "ok"
    if "code" in answer and "message" in answer:
        return _code(answer["code"])
    err = answer.get("error")
    if isinstance(err, dict) and "code" in err:
        return _code(err["code"])
    if err not in (None, "", {}):
        return "refused"
    if answer.get("ok") is False:
        return "not-ok"
    return "ok"


def failure(exc: BaseException) -> str:
    """``timeout`` for a timeout (also one wrapped by urllib), else ``error``; never the exception's message."""
    if isinstance(exc, TimeoutError) or isinstance(getattr(exc, "reason", None), TimeoutError):
        return "timeout"
    return "error"


def line(tool: str, started: float, ms: int, result: str, bytes_in: int, bytes_out: int, request: str) -> Dict[str, Any]:
    """One call-log entry: names, times and sizes, never argument values."""
    return {"at": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime(started)), "tool": tool if TOOL.match(tool or "") else "unnamed",
            "ms": int(ms), "outcome": result, "bytes_in": int(bytes_in), "bytes_out": int(bytes_out), "request": request}


def folder() -> Optional[Path]:
    """The call-log folder, or None when the log is off."""
    f = (settings().call_log_folder or "").strip()
    return Path(f) if f else None


def write(entry: Dict[str, Any]) -> None:
    """Appends an entry to the call log, when it is on."""
    where = folder()
    if where is None:
        return
    try:
        entry = {k: entry[k] for k in FIELDS}
        name = f"rachana-genui-calls-{entry['at'][:10]}.jsonl"
        with _lock:
            where.mkdir(parents=True, exist_ok=True)
            with open(where / name, "a", encoding="utf-8") as f:
                f.write(json.dumps(entry, sort_keys=True) + "\n")
    except Exception:  # noqa: BLE001 - the log never breaks a tool call
        log.warning("the tool-call log could not be written")


def logged(tool: str, arguments: Dict[str, Any], run) -> Any:
    """Run ``run(arguments)`` and write its line when the log is on. The answer, or the exception, passes through unchanged."""
    if folder() is None:
        return run(arguments)
    started = time.time()
    t0 = time.monotonic()
    request = _request_id()
    bytes_in = _size(arguments)
    try:
        answer = run(arguments)
    except BaseException as e:
        write(line(tool, started, (time.monotonic() - t0) * 1000, failure(e), bytes_in, 0, request))
        raise
    write(line(tool, started, (time.monotonic() - t0) * 1000, outcome(answer), bytes_in, _size(answer), request))
    return answer
