# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""A stand-in for SAJHA's streaming tools, in process, for tests and offline demos: the same results a SAJHA 8.22 tool gives (``stream_id``,
signed-looking ``cursor``, ``rows`` / ``events`` / ``gap`` / ``stop_reason`` / ``retry_after_ms`` / ``source``), over an in-memory event log
per tool. ``call_tool(name, arguments)`` is the whole client surface. No network, no real service.

``ScriptedClient`` replays a recorded transcript (the shared vectors in spec/1/vectors/mcp-streams/): each call must be the next scripted one."""
from __future__ import annotations

import json
import threading
import time
from typing import Any, Callable, Optional

from .mcp_stream import ToolError


class FakeSajhaStreams:
    """A test double of SAJHA's stream tools, in memory."""
    def __init__(self, *, max_state_rows: int = 200, max_events: int = 200, retention: int = 1000, wait_cap: float = 0.0,
                 tick: Optional[Callable[[], None]] = None) -> None:
        self.max_state_rows, self.max_events, self.retention = max_state_rows, max_events, retention
        self.wait_cap = wait_cap                 # seconds a read with wait_ms may hold (0: a read answers at once, as tests want)
        self.tick = tick                         # called before every call and while a read waits: a demo feed produces its events here
        self.feeds: dict[str, dict] = {}
        self.subs: dict[str, dict] = {}
        self.calls: list[tuple[str, dict]] = []
        self.lock = threading.RLock()
        self._n = 0
        self.fail: Optional[str] = None          # every call raises ToolError(this)
        self.source_error: Optional[str] = None  # reads answer source ok:false
        self.busy = False                        # reads answer retry_after_ms

    def feed(self, tool: str, key_field: str = "$.id") -> None:
        """Declares a feed that the given tool name reads."""
        self.feeds[tool] = {"key_field": key_field, "log": [], "state": {}, "first": 1, "last": 0}

    def publish(self, tool: str, data: dict, tombstone: bool = False) -> int:
        """Appends an event to a feed and returns its sequence number; a tombstone removes the key."""
        with self.lock:
            f = self.feeds[tool]
            f["last"] += 1
            seq = f["last"]
            ev = {"seq": seq, "time": float(seq), "id": f"e{seq}", "data": dict(data, **({"tombstone": True} if tombstone else {}))}
            f["log"].append(ev)
            del f["log"][:-self.retention]
            f["first"] = f["log"][0]["seq"]
            key = _at(data, f["key_field"])
            if tombstone:
                f["state"].pop(str(key), None)
            else:
                f["state"][str(key)] = {"key": key, "seq": seq, "time": float(seq), "data": dict(data)}
            return seq

    def trim(self, tool: str, keep: int) -> None:
        """Retention drops all but the newest ``keep`` events (a slow reader then gets a gap)."""
        with self.lock:
            f = self.feeds[tool]
            del f["log"][:-keep]
            f["first"] = f["log"][0]["seq"] if f["log"] else f["last"] + 1

    def reset_log(self, tool: str) -> None:
        """The log restarts from nothing (a restart that lost the store)."""
        with self.lock:
            f = self.feeds[tool]
            f.update(log=[], first=1, last=0)

    def expire_all(self) -> None:
        """Drops every subscription, as a server restart would."""
        with self.lock:
            self.subs.clear()

    # ---- the client surface --------------------------------------------------------------------------------------------------------
    def call_tool(self, name: str, arguments: dict) -> dict:
        """Answers a stream tool call as SAJHA would, waiting up to wait_ms when asked."""
        if self.tick:
            self.tick()
        if name == "sajha_stream_read" and self.wait_cap > 0 and arguments.get("wait_ms") and (arguments.get("mode") or "events") == "events":
            deadline = time.monotonic() + min(int(arguments["wait_ms"]) / 1000.0, self.wait_cap)
            while time.monotonic() < deadline and not self._news(arguments.get("stream_id")):
                time.sleep(0.02)
                if self.tick:
                    self.tick()
        with self.lock:
            self.calls.append((name, dict(arguments)))
            if self.fail:
                raise ToolError(self.fail)
            if name == "sajha_stream_read":
                return self._read(arguments)
            if name == "sajha_stream_close":
                return {"closed": self.subs.pop(arguments.get("stream_id"), None) is not None}
            if name not in self.feeds:
                raise ToolError(f"unknown tool: {name}")
            return self._open(name, arguments)

    def _news(self, sid: Any) -> bool:
        with self.lock:
            sub = self.subs.get(sid)
            return sub is None or self.feeds[sub["tool"]]["last"] > sub["after"]

    def _cursor(self, sid: str, seq: int) -> str:
        return f"cur.{sid}.{seq}"

    def _open(self, tool: str, a: dict) -> dict:
        self._n += 1
        sid = f"s{self._n}"
        f = self.feeds[tool]
        mode = a.get("mode") or "state"
        sub = {"tool": tool, "after": f["last"]}
        start = a.get("start")
        if isinstance(start, dict) and "last" in start:
            sub["after"] = max(f["first"] - 1, f["last"] - int(start["last"]))
        self.subs[sid] = sub
        out = {"stream_id": sid, "topic": tool, "mode": mode, "expires_at": 0, "read_with": "sajha_stream_read", "close_with": "sajha_stream_close"}
        if mode == "state":
            out.update(self._state(f))
            sub["after"] = f["last"]
        else:
            evs = [e for e in f["log"] if e["seq"] > sub["after"]][: self.max_events]
            out.update({"events": evs, "stop_reason": "caught_up"})
            sub["after"] = evs[-1]["seq"] if evs else sub["after"]
        out["cursor"] = self._cursor(sid, sub["after"])
        out["as_of"] = 0.0
        return out

    def _state(self, f: dict) -> dict:
        rows = sorted(f["state"].values(), key=lambda r: -r["seq"])
        shown = rows[: self.max_state_rows]
        out = {"rows": [json.loads(json.dumps(r)) for r in shown], "total_keys": len(rows), "stop_reason": "max_rows" if len(rows) > len(shown) else "caught_up"}
        return out

    def _read(self, a: dict) -> dict:
        sid = a.get("stream_id")
        sub = self.subs.get(sid)
        if sub is None:
            raise ToolError("unknown stream: the subscription expired")
        f = self.feeds[sub["tool"]]
        mode = a.get("mode") or "events"
        out: dict[str, Any] = {"mode": mode}
        after = sub["after"]
        gap = None
        if f["last"] < after:
            gap, after = {"from": None, "to": None, "reason": "log_reset"}, 0
        if f["log"] and after < f["first"] - 1:
            gap, after = {"from": after + 1, "to": f["first"] - 1, "reason": "retention"}, f["first"] - 1
        if gap:
            out["gap"] = gap
        if mode == "state":
            out.update(self._state(f))
            after = f["last"]
        else:
            evs = [e for e in f["log"] if e["seq"] > after][: self.max_events]
            out["events"] = evs
            out["stop_reason"] = "caught_up" if evs else ("gap" if gap else "wait_elapsed")
            if evs:
                after = evs[-1]["seq"]
            if self.busy and not evs:
                out["retry_after_ms"] = 1000
        sub["after"] = after
        out["cursor"] = self._cursor(sid, after)
        out["lag"] = max(0, f["last"] - after)
        if self.source_error:
            out["source"] = {"ok": False, "error": self.source_error}
            if not out.get("events") and mode == "events":
                out["stop_reason"] = "source_error"
        return out


def _at(data: Any, path: str) -> Any:
    for k in [k for k in (path or "").split(".") if k and k != "$"]:
        data = data.get(k) if isinstance(data, dict) else None
    return data


class ScriptedClient:
    """Replays ``script``: a list of ``{"tool", "result"}`` or ``{"tool", "error"}``; a call out of order raises AssertionError."""

    def __init__(self, script: list[dict]) -> None:
        self.script, self.i, self.calls = list(script), 0, []

    def call_tool(self, name: str, arguments: dict) -> dict:
        """Returns the next scripted answer; fails on a call that was not scripted."""
        self.calls.append((name, dict(arguments)))
        if self.i >= len(self.script):
            raise AssertionError(f"unscripted call {name}")
        step = self.script[self.i]
        self.i += 1
        if step["tool"] != name:
            raise AssertionError(f"call {self.i}: expected {step['tool']}, got {name}")
        if "error" in step:
            raise ToolError(step["error"])
        return json.loads(json.dumps(step["result"]))
