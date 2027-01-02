# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""A SAJHA streaming tool as a live table (docs/DESIGN.md, "Live tables from MCP streams"; the mapping is normative for every adapter).

SAJHA's streaming tools are not push: a tool call opens a subscription and returns a signed cursor and a first bounded result; the shared
tool ``sajha_stream_read`` returns the next bounded result; ``sajha_stream_close`` ends it. This module is the host-side follower: one
``McpStream`` per live table holds ONE upstream subscription (shared by every reader of the table), reads it, and turns it into what a
host's live table takes: a snapshot (the stream's state view) and keyed changes (its events). Nothing in a Sutra names a stream; the host
declares the table and the Sutra says ``table: <name>, live: true``.

    client = from_rpc(mcp_client.rpc)                 # anything with call_tool(name, arguments) -> dict works
    feeds = FeedSet(client, enabled=True, allowed_tools=["fx_quotes_stream"])
    feeds.bind(host, "fx_quotes", tool="fx_quotes_stream", arguments={"book": "G10"}, key=["symbol"],
               columns=[("symbol", "string"), ("last", "number")])        # host: a DataHost

or, in a Flask or FastAPI application, ``@rachana.live("fx_quotes")`` over ``feeds.declare(...).changes``.

The browser never talks to SAJHA; the cursor never leaves this process; rows are never shown to a model. A feed that is off, unknown or
unreachable never fails a start: the table exists, empty or with its last rows, and ``feed()`` says why (state ``off`` / ``waiting`` / ``stale``).
"""
from __future__ import annotations

import json
import threading
import time
from typing import Any, Callable, Iterator, Optional, Sequence

#: The order in which a composer picks a source for a live panel (owner decision 2026-12-05): a SAJHA streaming tool that answers the need,
#: else a Data Protocol live table (for example Drishti's), else the snapshot (no live). All three sit behind ONE live contract.
SOURCE_ORDER = ("sajha-stream", "live-table", "snapshot")

READ_TOOL, CLOSE_TOOL = "sajha_stream_read", "sajha_stream_close"
_OFF_WORDS = ("unknown tool", "no such tool", "tool not found", "not allowed", "streams are off", "streams.enabled", "disabled", "not configured",
              "not enabled", "no tool")
_GONE_WORDS = ("expired", "unknown stream", "unknown subscription", "no such stream", "no such subscription", "invalid cursor", "cursor")


class ToolError(Exception):
    """A tool call that came back as an error result."""


class FeedError(Exception):
    """A feed that cannot be shown as it is. ``code``: ``too-big`` (the state view does not fit a snapshot), ``off`` (not configured or not
    allowed), ``cap`` (more feeds than the host allows), ``waiting`` (cannot be reached now)."""

    def __init__(self, code: str, message: str):
        super().__init__(message)
        self.code = code


def rank_sources(candidates: Sequence[dict]) -> list[dict]:
    """The candidates (each a dict with ``source`` in :data:`SOURCE_ORDER`) in the order a composer should try them; stable inside one source."""
    rank = {s: i for i, s in enumerate(SOURCE_ORDER)}
    return sorted(candidates, key=lambda c: rank.get(c.get("source"), len(rank)))


def structured(result: Any) -> dict:
    """An MCP ``tools/call`` result (``{"result": {...}}``, the inner result, or a plain dict) as the tool's own object. An error result raises
    :class:`ToolError` with its text."""
    r = result.get("result", result) if isinstance(result, dict) and "isError" not in result else result
    if isinstance(result, dict) and "error" in result and "result" not in result:
        raise ToolError(str((result["error"] or {}).get("message") or result["error"]))
    if not isinstance(r, dict):
        return {"value": r}
    text = "".join(c.get("text", "") for c in r.get("content") or [] if isinstance(c, dict) and c.get("type") == "text")
    if r.get("isError"):
        raise ToolError(text or "tool error")
    out = r.get("structuredContent")
    if out is None and "content" in r:
        try:
            out = json.loads(text)
        except ValueError:
            raise ToolError("the tool did not answer JSON") from None
    if out is None:
        out = r
    return out if isinstance(out, dict) else {"value": out}


class _RpcClient:
    def __init__(self, rpc: Callable[[dict], Optional[dict]]):
        self.rpc, self._n = rpc, 0

    def call_tool(self, name: str, arguments: dict) -> dict:
        self._n += 1
        res = self.rpc({"jsonrpc": "2.0", "id": f"s{self._n}", "method": "tools/call", "params": {"name": name, "arguments": arguments}})
        if res is None:
            raise ToolError("no answer")
        return structured(res)


def from_rpc(rpc: Callable[[dict], Optional[dict]]) -> _RpcClient:
    """A client over a JSON-RPC function (the sample's ``mcpclient.Client.rpc``): ``call_tool(name, arguments)`` gives the tool's object."""
    return _RpcClient(rpc)


class Waiters:
    """The number of long-polling reads a host holds at once (SAJHA holds a worker thread per waiting read): over ``max_waiting`` a read is a
    timed one."""

    def __init__(self, max_waiting: int = 4):
        self.max, self.n, self._lock = max(0, int(max_waiting)), 0, threading.Lock()

    def acquire(self) -> bool:
        """Takes a waiting slot; False when all are taken."""
        with self._lock:
            if self.n >= self.max:
                return False
            self.n += 1
            return True

    def release(self) -> None:
        """Gives a waiting slot back."""
        with self._lock:
            self.n = max(0, self.n - 1)


def _path(data: Any, path: str) -> Any:
    for k in [k for k in (path or "").split(".") if k and k != "$"]:
        if not isinstance(data, dict):
            return None
        data = data.get(k)
    return data


def _scalar(v: Any) -> Any:
    return json.dumps(v, sort_keys=True, separators=(",", ":")) if isinstance(v, (dict, list)) else v


class McpStream:
    """One live table over one streaming tool. ``snapshot()`` opens (state view); ``read_once()`` / ``patches()`` / ``changes()`` follow it.

    ``key``: the table's key columns (empty: an appending table, snapshot = the last ``tail`` events). ``columns``: the event schema's names
    (a field an event lacks is sent empty); absent, the columns of each event. ``key_field``: the stream's key path (``$.symbol``) when the
    key column's value is not a field of the same name."""

    def __init__(self, client: Any, tool: str, arguments: Optional[dict] = None, *, key: Sequence[str] = (), key_field: str = "",
                 columns: Optional[Sequence[str]] = None, tail: int = 200, wait_ms: int = 15000, poll: float = 1.0, poll_floor: float = 0.25,
                 backoff_max: float = 5.0, backoff_after: float = 30.0, stale_after: float = 30.0, off_retry: float = 30.0,
                 linger: float = 30.0, waiters: Optional[Waiters] = None, clock: Callable[[], float] = time.monotonic,
                 sleep: Callable[[float], None] = time.sleep) -> None:
        self.client, self.tool, self.arguments = client, tool, dict(arguments or {})
        self.key, self.key_field = list(key), key_field
        self.columns = [str(c) for c in columns] if columns else None
        self.tail, self.wait_ms = int(tail), min(int(wait_ms), 20000)
        self.poll, self.poll_floor, self.backoff_max, self.backoff_after = max(poll, poll_floor), poll_floor, backoff_max, backoff_after
        self.stale_after, self.off_retry, self.linger = stale_after, off_retry, linger
        self.waiters = waiters or Waiters()
        self.clock, self.sleep = clock, sleep
        self.epoch = 0                       # +1 each time the feed was read again from its state view (a gap, an expiry)
        self._rows: dict[str, dict] = {}
        self._stream_id: str = ""
        self._cursor: str = ""
        self._last_seq = 0
        self._timed = False
        self._asked_to_wait = False          # the last read asked the server to hold the answer (wait_ms): a long poll
        self._quiet_since: Optional[float] = None
        self._state, self._since, self._reason = "waiting", self.clock(), "not opened yet"
        self._last_ok: Optional[float] = None
        self._failures = 0
        self._lock = threading.RLock()
        self._stop = threading.Event()
        self._refs, self._timer = 0, None
        self._opened_once = False

    # ---- status -------------------------------------------------------------------------------------------------------------------
    def feed(self) -> dict:
        """``{state: live | waiting | stale | off, since, reason?}``: what a panel that reads this table shows."""
        with self._lock:
            state, since, reason = self._state, self._since, self._reason
            if state == "live" and self._last_ok is not None and self.clock() - self._last_ok > self.stale_after:
                state, reason = "stale", f"no message for {int(self.clock() - self._last_ok)} s"
            return {"state": state, "since": since, **({"reason": reason} if reason else {})}

    def _set(self, state: str, reason: str = "") -> None:
        if state != self._state or reason != self._reason:
            self._state, self._reason, self._since = state, reason, self.clock()

    # ---- rows ---------------------------------------------------------------------------------------------------------------------
    def _row(self, data: Any) -> dict:
        data = data if isinstance(data, dict) else {"value": data}
        row = {c: _scalar(data.get(c)) for c in self.columns} if self.columns else {k: _scalar(v) for k, v in data.items()}
        if self.key_field and len(self.key) == 1 and row.get(self.key[0]) is None:
            row[self.key[0]] = _path(data, self.key_field)
        return row

    def _kt(self, row: dict) -> str:
        return json.dumps([str(row.get(k)) for k in self.key])

    def _kv(self, row: dict) -> Any:
        return row.get(self.key[0]) if len(self.key) == 1 else tuple(row.get(k) for k in self.key)

    def rows(self) -> list[dict]:
        """A copy of the rows held now."""
        with self._lock:
            return [dict(r) for r in self._rows.values()]

    # ---- calls --------------------------------------------------------------------------------------------------------------------
    def _call(self, name: str, args: dict) -> dict:
        try:
            return self.client.call_tool(name, args)
        except FeedError:
            raise
        except Exception as e:  # noqa: BLE001 - any client failure is a feed state, never a crash
            msg = str(e)
            low = msg.lower()
            if any(w in low for w in _GONE_WORDS) and name == READ_TOOL:
                raise FeedError("gone", msg) from None
            if any(w in low for w in _OFF_WORDS):
                raise FeedError("off", "not configured: " + msg[:120]) from None
            raise FeedError("waiting", msg[:160] or e.__class__.__name__) from None

    def _check_whole(self, res: dict, rows: list) -> None:
        total = res.get("total_keys")
        if res.get("stop_reason") in ("max_rows", "max_bytes") or (isinstance(total, int) and total > len(rows)):
            n = total if isinstance(total, int) else "more"
            raise FeedError("too-big", f"the feed has {n} keys; {len(rows)} can be read. Narrow it or raise streams.limits.max_state_rows")

    def _open(self) -> list[dict]:
        """Open the subscription: the state view (keyed) or the last ``tail`` events (appending). Returns the rows."""
        if self.key:
            res = self._call(self.tool, {**self.arguments, "mode": "state"})
            items = res.get("rows") or []
            self._check_whole(res, items)
            rows = [self._row(i.get("data")) for i in items]
            seqs = [i.get("seq") or 0 for i in items]
        else:
            res = self._call(self.tool, {**self.arguments, "mode": "events", "start": {"last": self.tail}})
            items = res.get("events") or []
            rows = [self._row(i.get("data")) for i in items]
            seqs = [i.get("seq") or 0 for i in items]
        sid, cur = res.get("stream_id"), res.get("cursor")
        if not sid or not cur:
            raise FeedError("waiting", "the tool did not open a stream (no stream_id or cursor)")
        self._stream_id, self._cursor = str(sid), str(cur)
        self._last_seq = max(seqs, default=0)
        return rows

    def _install(self, rows: list[dict]) -> None:
        self._rows = {(self._kt(r) if self.key else str(i)): r for i, r in enumerate(rows)}

    def snapshot(self) -> list[dict]:
        """The table's first rows (a host's snapshot source): opens the stream when it is not open. ``too-big`` raises with words; an off or
        unreachable feed answers the rows it holds (none at first) and says why in ``feed()``."""
        with self._lock:
            if self._stream_id:
                return self.rows()
            try:
                self._install(self._open())
                self._opened_once = True
                self._ok()
            except FeedError as e:
                if e.code == "too-big":
                    self._set("waiting", str(e))
                    raise
                self._failed(e)
            return self.rows()

    def _ok(self) -> None:
        self._failures, self._last_ok = 0, self.clock()
        self._set("live")

    def _failed(self, e: FeedError) -> None:
        self._failures += 1
        if e.code == "off":
            self._set("off", str(e))
        else:
            self._set("waiting", str(e))
        if e.code == "gone":
            self._stream_id = ""

    # ---- reading ------------------------------------------------------------------------------------------------------------------
    def _diff(self, new_rows: list[dict]) -> Optional[dict]:
        new = {self._kt(r): r for r in new_rows}
        upd = [r for k, r in new.items() if self._rows.get(k) != r]
        gone = [json.loads(k) for k in self._rows if k not in new]
        self._rows = new
        patch: dict = {}
        if upd:
            patch["update"] = upd
        if gone:
            patch["remove"] = gone
        return patch or None

    def _resync(self) -> Optional[dict]:
        """Read the state view again (a gap or an expired cursor): a new epoch and the difference as one patch."""
        self.epoch += 1
        if self._stream_id:
            try:
                res = self._call(READ_TOOL, {"stream_id": self._stream_id, "cursor": self._cursor, "mode": "state"})
                items = res.get("rows") or []
                self._check_whole(res, items)
                self._cursor = str(res.get("cursor") or self._cursor)
                rows = [self._row(i.get("data")) for i in items]
                self._last_seq = max([i.get("seq") or 0 for i in items], default=0)
                return self._diff(rows)
            except FeedError as e:
                if e.code != "gone":
                    raise
        rows = self._open()
        return self._diff(rows)

    def _interval(self) -> float:
        base = self.poll
        if self._failures:
            return min(self.backoff_max, base * (2 ** min(self._failures, 5)))
        if self._quiet_since is not None and self.clock() - self._quiet_since >= self.backoff_after:
            return max(base, self.backoff_max)
        return base

    def read_once(self) -> Optional[dict]:
        """One read of the feed. Returns the change as a Data Protocol patch (``update`` / ``remove`` / ``add``), or None. A failure is a
        feed state (``feed()``), not an exception, except a snapshot too big to show (``FeedError('too-big')``)."""
        with self._lock:
            if self._stop.is_set():
                return None
            try:
                if not self._stream_id:
                    rows = self._open()
                    self._ok()
                    if not self._opened_once:
                        self._opened_once = True
                        self._install(rows)
                        return None
                    self.epoch += 1
                    return self._diff(rows)
                return self._read_events()
            except FeedError as e:
                if e.code == "too-big":
                    self._set("waiting", str(e))
                    raise
                self._failed(e)
                return None

    def _read_events(self) -> Optional[dict]:
        args: dict = {"stream_id": self._stream_id, "cursor": self._cursor, "mode": "events"}
        held = False
        if not self._timed:
            held = self.waiters.acquire()
            if held:
                args["wait_ms"] = self.wait_ms
        self._asked_to_wait = held
        try:
            res = self._call(READ_TOOL, args)
        finally:
            if held:
                self.waiters.release()
        if res.get("cursor"):
            self._cursor = str(res["cursor"])
        if res.get("retry_after_ms"):
            self._timed = True
        elif held:
            self._timed = False
        src = res.get("source") or {}
        if src.get("ok") is False or res.get("stop_reason") == "source_error":
            self._set("waiting", "the source is not reachable: " + str(src.get("error") or "source error")[:120])
            self._last_ok = self.clock()
            return None
        self._ok()
        if res.get("gap"):
            return self._resync()                      # the events of this answer are older than the state we read; they are dropped
        events = res.get("events") or []
        if not events:
            if self._quiet_since is None:
                self._quiet_since = self.clock()
            return None
        self._quiet_since = None
        return self._apply(events)

    def _apply(self, events: list[dict]) -> Optional[dict]:
        if not self.key:
            rows = []
            for ev in sorted(events, key=lambda e: e.get("seq") or 0):
                if (ev.get("seq") or 0) > self._last_seq:
                    self._last_seq = ev.get("seq") or self._last_seq
                    rows.append(self._row(ev.get("data")))
            return {"add": rows} if rows else None
        upd: dict[str, dict] = {}
        gone: dict[str, list] = {}
        for ev in sorted(events, key=lambda e: e.get("seq") or 0):
            seq = ev.get("seq") or 0
            if seq <= self._last_seq:
                continue                                # at-least-once: a second copy of an event is dropped
            self._last_seq = seq
            data = ev.get("data")
            row = self._row(data)
            kt = self._kt(row)
            if ev.get("tombstone") or (isinstance(data, dict) and data.get("tombstone") is True):
                upd.pop(kt, None)
                gone[kt] = json.loads(kt)
                self._rows.pop(kt, None)
            else:
                gone.pop(kt, None)
                upd[kt] = row
                self._rows[kt] = row
        patch: dict = {}
        if upd:
            patch["update"] = list(upd.values())
        if gone:
            patch["remove"] = list(gone.values())
        return patch or None

    def patches(self, max_reads: Optional[int] = None) -> Iterator[dict]:
        """Follow the feed: one patch per read that changed something, until :meth:`stop` (or ``max_reads`` reads)."""
        self.snapshot()
        n = 0
        while not self._stop.is_set() and (max_reads is None or n < max_reads):
            n += 1
            began = self.clock()
            self._asked_to_wait = False
            patch = self.read_once()
            if patch:
                yield patch
            if self._stop.is_set():
                break
            if self._state == "off":
                self.sleep(self.off_retry)
            elif self._state == "waiting" or self._timed or self._failures:
                self.sleep(self._interval())
            elif not self._asked_to_wait or (not patch and self.clock() - began < self.poll_floor):
                # no long poll was asked (wait_ms 0, or no waiter free), or a long poll answered at once with nothing (a server that ignores wait_ms):
                # a read is never repeated without a pause, so a quiet feed is never a busy loop
                self.sleep(self._interval())

    def changes(self, max_reads: Optional[int] = None) -> Iterator[tuple]:
        """The ``(key, row)`` pairs ``@rachana.live`` and ``DataHost.set_live`` take (``row`` None removes)."""
        for patch in self.patches(max_reads):
            for row in patch.get("update", []) + patch.get("add", []):
                yield self._kv(row), row
            for k in patch.get("remove", []):
                yield (k[0] if len(k) == 1 else tuple(k)), None

    # ---- life ---------------------------------------------------------------------------------------------------------------------
    def stop(self) -> None:
        """End the follow and close the upstream subscription (never raises)."""
        self._stop.set()
        with self._lock:
            sid, self._stream_id = self._stream_id, ""
        if sid:
            try:
                self.client.call_tool(CLOSE_TOOL, {"stream_id": sid})
            except Exception:  # noqa: BLE001, S110 - sajha's idle expiry is the safety net
                pass

    def acquire(self) -> None:
        """A reader arrived (the host calls this per subscriber): cancels a pending close."""
        with self._lock:
            self._refs += 1
            if self._timer is not None:
                self._timer.cancel()
                self._timer = None
            self._stop.clear()

    def release(self) -> None:
        """A reader left: with none left for ``linger`` seconds the upstream subscription is closed."""
        with self._lock:
            self._refs = max(0, self._refs - 1)
            if self._refs == 0 and self.linger >= 0:
                self._timer = threading.Timer(self.linger, self.stop)
                self._timer.daemon = True
                self._timer.start()


class FeedSet:
    """The stream tables of one host: the switches, the allow-list and the cap. ``enabled`` is False by default (off by default everywhere);
    a tool is followed only when it is in ``allowed_tools``; at most ``max_feeds`` upstream subscriptions (SAJHA allows 20 per identity)."""

    def __init__(self, client: Any, *, enabled: bool = False, allowed_tools: Sequence[str] = (), max_feeds: int = 16, max_waiting: int = 4,
                 poll: float = 1.0, linger: float = 30.0, **defaults: Any) -> None:
        self.client, self.enabled = client, bool(enabled)
        self.allowed, self.max_feeds = [str(t) for t in allowed_tools], int(max_feeds)
        self.waiters = Waiters(max_waiting)
        self.defaults = {"poll": poll, "linger": linger, **defaults}
        self.streams: dict[str, McpStream] = {}
        self._off: dict[str, str] = {}

    def declare(self, table: str, tool: str, arguments: Optional[dict] = None, **options: Any) -> McpStream:
        """Starts following a stream tool's feed as a table; raises FeedError when streams are off or the tool is not allowed."""
        if not self.enabled:
            raise FeedError("off", f"table '{table}': off: streams are not enabled on this host")
        if tool not in self.allowed:
            raise FeedError("off", f"table '{table}': off: tool '{tool}' is not on the host's stream allow-list")
        if table not in self.streams and len(self.streams) >= self.max_feeds:
            raise FeedError("cap", f"table '{table}': the host follows at most {self.max_feeds} feeds")
        s = McpStream(self.client, tool, arguments, waiters=self.waiters, **{**self.defaults, **options})
        self.streams[table] = s
        return s

    def feed(self, table: str) -> dict:
        """The state of a table's feed, with the reason when it is off."""
        s = self.streams.get(table)
        return s.feed() if s else {"state": "off", "reason": self._off.get(table, "off: not configured")}

    def bind(self, host: Any, table: str, *, tool: str, arguments: Optional[dict] = None, key: Sequence[str] = (),
             columns: Sequence[tuple[str, str]] = (), title: str = "", **options: Any) -> Optional[McpStream]:
        """Register ``table`` on a ``DataHost``: snapshot = the stream's state view, changes = its events. A feed that is off still registers the
        table (empty), so a Sutra that names it renders; ``feed(table)`` says why. Returns the stream, or None when it is off."""
        schema = {"columns": [{"name": n, "type": t} for n, t in columns], "key": list(key),
                  "can": ["page", "sort", "filter", "offset", "count", "changes"]}
        try:
            s = self.declare(table, tool, arguments, key=key, columns=[n for n, _ in columns], **options)
        except FeedError as e:
            host.add_table(table, [], list(key) or None, title or table, schema)
            self.streams.pop(table, None)
            self._off[table] = str(e)
            return None
        host.add_table(table, s.snapshot, list(key) or None, title or table, schema)
        host.set_live(table, s.changes)
        return s

    def stop(self) -> None:
        """Stops every stream."""
        for s in self.streams.values():
            s.stop()
