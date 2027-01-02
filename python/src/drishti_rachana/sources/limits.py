# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The limits of the Kit's data sources (docs/KALPANA_FIRST_HOUR.md, "Limits"): every one a setting, reported in the schema's ``limits``.
A limit hit is refused, never cut (a truncated sum is a wrong number): ``rdp.limit.rows``, ``rdp.limit.time``, ``rdp.limit.rate``."""
from __future__ import annotations

import threading
import time
from dataclasses import dataclass
from typing import Any

from ..protocol import ProtocolError

#: K4 (owner decision): a REST answer over the row or byte cap is refused (``rdp.limit.rows``), never cut. One switch.
REFUSE_OVER_CAP = True

PAGE_ROWS = 1000            # rows per page; a higher `limit` is lowered (PROTOCOL 6.2)
PAGE_ROWS_CEILING = 10000   # the most a table may set pageRows to
QUERY_MS = 5000
CONNECT_MS = 3000
CONNECTIONS = 4             # per source
REST_ROWS = 50000
REST_BYTES = 32 * 1024 * 1024
GROUPS = 10000
RATE_PER_SECOND = 10        # requests a second per caller
FILTER_DEPTH = 32           # PROTOCOL 13
IN_LIST = 10000             # PROTOCOL 13


@dataclass
class TableLimits:
    """A table's limits: page size, time, groups and rows."""
    pageRows: int = PAGE_ROWS
    queryMs: int = QUERY_MS
    groups: int = GROUPS
    restRows: int = REST_ROWS
    restBytes: int = REST_BYTES

    @staticmethod
    def of(table: dict, source: dict) -> "TableLimits":
        """A table's limits from its ``limits:`` and its source's ``limits:`` (the table wins); pageRows never above the ceiling."""
        merged = {**(source or {}), **(table or {})}
        out = TableLimits()
        for k in ("pageRows", "queryMs", "groups", "restRows", "restBytes"):
            if k in merged:
                v = int(merged[k])
                if v <= 0:
                    raise ValueError(f"limits.{k} is a positive number")
                setattr(out, k, v)
        if "rows" in merged:
            out.restRows = int(merged["rows"])
        if "bytes" in merged:
            out.restBytes = int(merged["bytes"])
        out.pageRows = min(out.pageRows, PAGE_ROWS_CEILING)
        return out

    def report(self, kind: str) -> dict:
        """The limits as the schema reports them, by the kind of source."""
        d: dict[str, Any] = {"pageRows": self.pageRows, "queryMs": self.queryMs, "filterDepth": FILTER_DEPTH, "inList": IN_LIST}
        if kind == "sql":
            d["groups"] = self.groups
        else:
            d["wholeTableRows"], d["wholeTableBytes"] = self.restRows, self.restBytes
        return d


class Rate:
    """At most ``per_second`` reads a second per caller (a token bucket each); over it ``rdp.limit.rate`` with ``retryAfterMs``."""

    def __init__(self, per_second: float = RATE_PER_SECOND, clock=time.monotonic) -> None:
        self.per_second, self.clock = float(per_second), clock
        self.buckets: dict[str, tuple[float, float]] = {}
        self.lock = threading.Lock()

    def take(self, who: str) -> None:
        """Counts one request of a caller; raises ProtocolError past the per-second rate."""
        if self.per_second <= 0:
            return
        now = self.clock()
        with self.lock:
            tokens, at = self.buckets.get(who, (self.per_second, now))
            tokens = min(self.per_second, tokens + (now - at) * self.per_second)
            if tokens < 1:
                self.buckets[who] = (tokens, now)
                wait = int((1 - tokens) / self.per_second * 1000) + 1
                raise ProtocolError("rdp.limit.rate", f"more than {self.per_second:g} reads a second; try again shortly", retry=True,
                                    retry_after_ms=wait)
            self.buckets[who] = (tokens - 1, now)
            if len(self.buckets) > 10000:                  # forget idle callers
                for k in [k for k, (_, t) in self.buckets.items() if now - t > 60][:5000]:
                    self.buckets.pop(k, None)


def too_slow(table: str, ms: int) -> ProtocolError:
    """The refusal of a source that did not answer in time."""
    return ProtocolError("rdp.limit.time", f"{table}: the source did not answer within {ms} ms", table=table, retry=True)


def too_big(table: str, what: str) -> ProtocolError:
    """The refusal of an answer over a size limit: it is never cut short silently."""
    return ProtocolError("rdp.limit.rows", f"{table}: {what}; narrow the request (a filter on a declared parameter) - an answer is "
                         "never cut", table=table)
