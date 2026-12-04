# Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
"""The mock MCP server: JSON-RPC 2.0 (``initialize``, ``ping``, ``tools/list``, ``tools/call``) at POST /mcp, in this process.

It serves the five tools of the Rachana GenUI kit with the kit's own contracts (the vendored schemas/*.json are the definitions;
catalogue, checker and board store are the vendored kit code). What is mocked is the DATA behind them: describe_data answers the
mock bank's tables (views.py); publish_ui is given table sources of the form {protocol, table}, which this app's Data Protocol host
(/rdp/data) answers, so rows never pass through the agent. A real MCP client (or a real model) can call the same endpoint.
"""
from __future__ import annotations

import json
import sys
import time
from typing import Any, Optional

from .config import CONFIG, ROOT, VENDOR

for p in (VENDOR / "rachana" / "kit", VENDOR / "rachana" / "python"):
    if str(p) not in sys.path:
        sys.path.insert(0, str(p))

from rachana_genui import boards, checker, rows as kit_rows  # noqa: E402
from rachana_genui.backends import standalone  # noqa: E402
from rachana_genui.base import definition  # noqa: E402
from rachana_genui.settings import Settings, use as use_settings  # noqa: E402

from . import views  # noqa: E402
from . import compiler  # noqa: E402

TOOLS = ("search_fragments", "get_fragment", "describe_data", "check_sutra", "publish_ui")
PROTOCOL_VERSION = "2025-06-18"
DATA_BASE = "/rdp/data"
ENGINE = False
_ready = False


def public_url() -> str:
    return f"http://{CONFIG['host']}:{CONFIG['port']}"


def setup(port: Optional[int] = None) -> None:
    """Configure the kit for this application (once): libraries, allowed data origin, the board server replaced by this app's routes."""
    global _ready, ENGINE
    if _ready:
        return
    if port:
        CONFIG["port"] = port
    s = Settings.load({})
    s.libraries = [str(VENDOR / "rachana" / "libraries")]
    s.allowed_libraries = ["core", "finance", "ops"]
    s.data_origins = [public_url()]
    s.host, s.port, s.public_url = CONFIG["host"], int(CONFIG["port"]), public_url()
    s.max_attempts = 6
    compiler.configure(CONFIG["compiler"]["server"])
    checker.engine = compiler.current_engine          # the kit's one engine slot, answered by the setting (v8, or the page)
    s.require_engine = False
    ENGINE = compiler.effective() == "v8"
    use_settings(s)
    boards.ensure_server = lambda loader: public_url()           # boards are served by this FastAPI app, not the kit's stdlib server
    standalone.boards = boards
    register_tables()
    _ready = True


def register_tables() -> None:
    """describe_data's contracts: every view with its columns, types, what the dimension columns accept, and a synthetic sample row."""
    domains = {"entity": [e for e, _ in views.md.ENTITIES], "region": ["EMEA", "AMER", "APAC"], "desk": list(views.md.DESKS),
               "asset_class": views.md.ASSET_CLASSES, "book": [b for _, (_, bs, _) in views.md.DESKS.items() for b in bs],
               "date": views.md.dates()[-5:][::-1], "rating_group": ["AAA", "AA", "A", "BBB", "BB", "B"],
               "sector": sorted({c[4] for c in views.md.COUNTERPARTIES}), "country": sorted({c[2] for c in views.md.COUNTERPARTIES}),
               "counterparty": [c[0] for c in views.md.COUNTERPARTIES]}
    unit = {"var99": "USD", "es975": "USD", "pnl": "USD", "exposure": "USD", "pfe": "USD", "limit": "USD", "used": "USD", "util": "ratio",
            "notional": "USD", "mtm": "USD"}
    for v in views.VIEWS.values():
        cols = []
        for n, t in v.columns:
            c: dict[str, Any] = {"name": n, "type": "text" if t == "string" else "date" if t == "date" else "boolean" if t == "boolean" else "number"}
            if n in unit:
                c["unit"] = unit[n]
            if n in v.dims and n in domains:
                c["in-words"] = "filter by this column; values: " + " | ".join(domains[n])
            cols.append(c)
        sample = (v.fn(views.Ctx(None)) or [{}])[0]
        standalone.register_table(v.name, cols, v.doc or v.title, v.title, {"protocol": public_url() + DATA_BASE, "table": v.name})
        standalone._TABLES[v.name]["sample-row"] = {k: x for k, x in sample.items() if not isinstance(x, str) or len(x) < 60}
        standalone._TABLES[v.name]["dated"] = "date" in v.dims
        standalone._TABLES[v.name]["grain"] = "computed for the filter the page sends"
    for name, title, cols in (("intraday_desks", "Intraday desk monitor: P&L, VaR use and status, live", views.LIVE_COLUMNS),
                              ("intraday_firm", "Intraday firm P&L, VaR use and status, live", views.FIRM_COLUMNS),
                              ("intraday_curve", "Intraday firm P&L curve, one point a minute, live", views.CURVE_COLUMNS)):
        standalone.register_table(name, [{"name": n, "type": "text" if t == "string" else "number"} for n, t in cols], title, title,
                                  {"protocol": public_url() + DATA_BASE, "table": name})
        standalone._TABLES[name]["live"] = True


def domain_of(table: str, column: str) -> list[str]:
    """What a dimension column accepts, as describe_data states it (the agent reads it from the column's words)."""
    t = standalone._TABLES.get(table, {})
    for c in t.get("columns", []):
        if c["name"] == column and "values: " in c.get("in-words", ""):
            return c["in-words"].split("values: ", 1)[1].split(" | ")
    return []


# ---- the tools --------------------------------------------------------------------------------------------------
def _backend() -> standalone.StandaloneBackend:
    return standalone.StandaloneBackend()


def call_tool(name: str, args: dict) -> dict:
    b = _backend()
    if name == "search_fragments":
        return b.search(args)
    if name == "get_fragment":
        return b.get(args)
    if name == "describe_data":
        return b.describe(args)
    if name == "check_sutra":
        out = b.check(args)
        if out.get("engine") == "v8":
            out["engine"] = compiler.label()
        return out
    if name == "publish_ui":
        return b.publish(args)
    raise KeyError(name)


def tool_list() -> list[dict]:
    out = []
    for n in TOOLS:
        d = definition(n)
        out.append({"name": d["name"], "description": d["description"], "inputSchema": d["inputSchema"],
                    **({"outputSchema": d["outputSchema"]} if "outputSchema" in d else {}),
                    **({"annotations": d["annotations"]} if "annotations" in d else {})})
    return out


def _err(id_: Any, code: int, message: str) -> dict:
    return {"jsonrpc": "2.0", "id": id_, "error": {"code": code, "message": message}}


def handle_rpc(msg: Any) -> Optional[dict]:
    """One JSON-RPC 2.0 request; None for a notification (no id)."""
    if not isinstance(msg, dict) or msg.get("jsonrpc") != "2.0" or not isinstance(msg.get("method"), str):
        return _err(msg.get("id") if isinstance(msg, dict) else None, -32600, "Invalid Request")
    id_, method, params = msg.get("id"), msg["method"], msg.get("params") or {}
    notification = "id" not in msg
    if method == "initialize":
        res = {"protocolVersion": PROTOCOL_VERSION, "capabilities": {"tools": {"listChanged": False}},
               "serverInfo": {"name": "genui-sample-mcp", "version": "1.0.0", "title": CONFIG["product"] + " (mock MCP)"},
               "instructions": "Five tools: describe_data, search_fragments, get_fragment, check_sutra, publish_ui. All data is synthetic."}
    elif method == "ping":
        res = {}
    elif method == "tools/list":
        res = {"tools": tool_list()}
    elif method == "tools/call":
        name, args = params.get("name"), params.get("arguments") or {}
        if name not in TOOLS:
            return _err(id_, -32602, f"Unknown tool: {name}")
        if not isinstance(args, dict):
            return _err(id_, -32602, "arguments must be an object")
        try:
            import jsonschema
            jsonschema.validate(args, definition(name)["inputSchema"])
        except Exception as e:  # noqa: BLE001 - a bad argument is a tool error the model can read
            m = getattr(e, "message", str(e))
            return {"jsonrpc": "2.0", "id": id_, "result": {"isError": True, "content": [{"type": "text", "text": f"invalid arguments: {m}"}]}}
        t0 = time.perf_counter()
        try:
            out = call_tool(name, args)
            is_err = False
        except Exception as e:  # noqa: BLE001
            out, is_err = {"error": {"code": "RGK-500", "message": str(e)}}, True
        res = {"content": [{"type": "text", "text": json.dumps(out)}], "structuredContent": out, "isError": is_err,
               "_meta": {"ms": round((time.perf_counter() - t0) * 1000, 1)}}
    elif notification or method.startswith("notifications/"):
        return None
    else:
        return _err(id_, -32601, f"Method not found: {method}")
    return None if notification else {"jsonrpc": "2.0", "id": id_, "result": res}
