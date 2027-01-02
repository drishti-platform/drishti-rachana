# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""SAJHA streaming tools as live tables for a board (docs/DESIGN.md, live tables 10; needs SAJHA 8.22.0 or later with streams on).

* :func:`describe_feeds` lists the allowed streaming tools as live tables for ``describe_data``: name, key, columns from the stream's event
  schema, ``live: true``. Shapes only, never an event or a row. The model chooses by the shape.
* :func:`snapshot` reads one stream's state view once, as the caller, and closes it: the rows of a ``{stream, arguments}`` table source at
  publish time. A board served by the kit's own server shows them as of that moment and does not follow the feed (the kit holds no
  credential that outlives the publisher's rights); a host application (the GenUI sample, Drishti, a Flask app) that publishes the same
  table follows it live through ``drishti_rachana.live.mcp_stream`` with its own credential.
* :func:`order` puts feeds in the order a composer picks a source: a SAJHA streaming tool, then a Data Protocol live table, then a snapshot.

Calls go through ``rows.call_tool``: inside SAJHA an inner call as the caller (its rights, policy and audit apply); outside, a function
registered with ``rows.register_tool`` (tests use a stub)."""
from __future__ import annotations

import time
from typing import Any, Iterable

from . import audit, rows
from .settings import settings

#: sources in the order an agent should prefer them (owner decision 2026-12-05). The same order as drishti_rachana.live.SOURCE_ORDER and the
#: shared vector ``source-order``.
SOURCE_ORDER = ("sajha-stream", "live-table", "snapshot")
READ_NOTE = ("A live feed through SAJHA: it changes while the reader watches, at most about once a second (not tick-grade). Use it as a live data "
             "entry {{table: {name}, live: true, key: [{key}]}}; publish it with the source {{stream: \"{name}\"{args}}}. On a board of the kit's "
             "own server the page shows the rows as of publish and says so; a host application follows the feed live. You never see or send rows.")
_TYPES = {"string": "text", "number": "number", "integer": "number", "boolean": "boolean", "date": "date", "datetime": "datetime"}


def source_kind(table: dict) -> str:
    """A table's source kind, as declared or implied by its feed."""
    return table.get("source-kind") or ("sajha-stream" if table.get("feed") == "sajha-stream" else "live-table" if table.get("live") else "snapshot")


def order(tables: Iterable[dict]) -> list[dict]:
    """The tables in source order (stable inside one kind): stream feeds, then live tables, then snapshots."""
    rank = {k: i for i, k in enumerate(SOURCE_ORDER)}
    return sorted(tables, key=lambda t: rank.get(source_kind(t), len(rank)))


def _key_columns(key_field: Any) -> list[str]:
    f = str(key_field or "")
    if f.startswith("$."):
        f = f[2:]
    return [f] if f and "." not in f and "[" not in f else []


def _columns(schema: Any) -> list[dict]:
    if isinstance(schema, dict) and isinstance(schema.get("properties"), dict):
        schema = {k: (v.get("type") if isinstance(v, dict) else v) for k, v in schema["properties"].items()}
    cols = []
    for name, t in (schema or {}).items() if isinstance(schema, dict) else []:
        base = str(t[0] if isinstance(t, list) and t else t).split("|")[0].strip()
        cols.append({"name": str(name), "type": _TYPES.get(base, "text")})
    return cols


def feed_shape(d: dict) -> dict:
    """What a host needs of a ``sajha_stream_describe`` answer to make a live table of the stream: ``{key, columns, key_arguments}`` (the key
    columns from ``key_field``, the columns from ``event_schema``, the arguments that name the topic)."""
    return {"key": _key_columns(d.get("key_field")), "columns": _columns(d.get("event_schema")), "key_arguments": [str(k) for k in d.get("key_arguments") or []]}


def describe_feeds(query: str = "", table: str = "") -> list[dict]:
    """The allowed streaming tools as live-table descriptions (``rows.call_tool('sajha_stream_describe')`` for each). A tool that cannot be
    described (streams off, the tool unknown or not readable by this caller) is left out: absent, not forbidden."""
    out = []
    words = query.lower().split()
    for tool in settings().stream_tools:
        if table and table != tool:
            continue
        try:
            d = rows.call_tool("sajha_stream_describe", {"tool": tool})
        except Exception as e:  # noqa: BLE001 - a feed that cannot be described is simply not offered
            audit.event("stream-describe", tool=tool, offered=False, reason=str(e)[:120])
            continue
        if not isinstance(d, dict) or d.get("available") is False or "state" not in (d.get("modes") or ["state"]):
            audit.event("stream-describe", tool=tool, offered=False, reason="not available or no state view")
            continue
        shape = feed_shape(d)
        key, cols, keyargs = shape["key"], shape["columns"], shape["key_arguments"]
        args = ", arguments: {" + ", ".join(f"{k}: ..." for k in keyargs) + "}" if keyargs else ""
        rec = {"name": tool, "title": str(d.get("description") or tool).split("\n")[0][:120], "feed": "sajha-stream", "source-kind": "sajha-stream",
               "in-words": READ_NOTE.format(name=tool, key=", ".join(key), args=args), "live": True, "key": key, "columns": cols,
               "source": {"stream": tool, **({"arguments": {k: "<value>" for k in keyargs}} if keyargs else {})}}
        if keyargs:
            rec["key-arguments"] = keyargs
        text = " ".join([tool, rec["title"], rec["in-words"]] + [c["name"] for c in cols]).lower()
        if words and not all(w in text for w in words):
            continue
        out.append(rec)
    return out


def _error(code: str, message: str, table: str) -> "rows.SourceError":
    return rows.SourceError(code, message, table)


def snapshot(name: str, tool: str, arguments: dict) -> dict:
    """Open the stream's state view once as the caller, take its rows, close it. Returns ``{rows, as_of}``. A feed with more keys than one
    answer holds is refused with words (never a part shown as the whole)."""
    try:
        res = rows.call_tool(tool, {**arguments, "mode": "state"})
    except Exception as e:  # noqa: BLE001
        raise _error("RGK-193", f"table '{name}': the stream '{tool}' could not be read: {str(e)[:160]}", name) from None
    if not isinstance(res, dict) or res.get("error"):
        raise _error("RGK-193", f"table '{name}': the stream '{tool}' could not be read: {str((res or {}).get('error'))[:160]}", name)
    items = res.get("rows") or []
    total = res.get("total_keys")
    try:
        if res.get("stream_id"):
            rows.call_tool("sajha_stream_close", {"stream_id": res["stream_id"]})
    except Exception:  # noqa: BLE001, S110 - SAJHA's idle expiry is the safety net
        pass
    if res.get("stop_reason") in ("max_rows", "max_bytes") or (isinstance(total, int) and total > len(items)):
        raise _error("RGK-192", f"table '{name}': the feed has {total if isinstance(total, int) else 'more'} keys; {len(items)} can be read. "
                     "Narrow it with the stream's arguments or ask the administrator to raise streams.limits.max_state_rows", name)
    out = [dict(i.get("data") or {}) for i in items]
    if len(out) > settings().max_rows:
        raise _error("RGK-164", f"table '{name}': {len(out)} rows; at most {settings().max_rows} on a board", name)
    return {"rows": out, "as_of": time.strftime("%H:%M:%S", time.localtime())}
