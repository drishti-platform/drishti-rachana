# Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
"""The mock MCP server's JSON-RPC 2.0 contract at POST /mcp, and the five tools' contracts (the kit's own)."""
import json

TOOLS = {"search_fragments", "get_fragment", "describe_data", "check_sutra", "publish_ui"}


def rpc(client, method, params=None, id_=1):
    body = {"jsonrpc": "2.0", "method": method, **({"id": id_} if id_ is not None else {}), **({"params": params} if params is not None else {})}
    return client.post("/mcp", json=body)


def call(client, name, args):
    r = rpc(client, "tools/call", {"name": name, "arguments": args}).json()
    return r["result"]


def test_initialize_and_ping(client):
    r = rpc(client, "initialize", {"protocolVersion": "2025-06-18", "capabilities": {}, "clientInfo": {"name": "t", "version": "1"}}).json()
    assert r["jsonrpc"] == "2.0" and r["id"] == 1 and "tools" in r["result"]["capabilities"] and r["result"]["serverInfo"]["name"]
    assert rpc(client, "ping").json()["result"] == {}


def test_tools_list_has_the_five_tools_with_schemas(client):
    tools = rpc(client, "tools/list").json()["result"]["tools"]
    assert {t["name"] for t in tools} == TOOLS
    for t in tools:
        assert t["description"] and t["inputSchema"]["type"] == "object"


def test_describe_data_names_columns_never_rows(client):
    res = call(client, "describe_data", {"query": "var desk"})
    assert not res["isError"]
    tables = res["structuredContent"]["tables"]
    assert any(t["name"] == "var_by_desk" for t in tables)
    t = next(t for t in tables if t["name"] == "var_by_desk")
    assert {c["name"] for c in t["columns"]} >= {"desk", "var99", "limit"} and t["source"]["table"] == "var_by_desk"
    assert json.loads(res["content"][0]["text"]) == res["structuredContent"]
    desk = next(c for c in t["columns"] if c["name"] == "desk")
    assert "values: " in desk["in-words"]


def test_search_and_get_fragment(client):
    shape = {"var_by_desk": {"columns": [{"name": "desk", "type": "text"}, {"name": "var99", "type": "number"}, {"name": "limit", "type": "number"}]}}
    res = call(client, "search_fragments", {"query": "limit utilisation", "tables": shape, "limit": 3})["structuredContent"]
    assert res["count"] >= 1 and res["results"][0]["use"]["use"].count("/") == 1
    frag = call(client, "get_fragment", {"id": "core/key-figure@1", "include_source": False})["structuredContent"]
    assert frag["found"] and "value" in frag["params"]
    assert call(client, "get_fragment", {"id": "core/nope"})["structuredContent"]["found"] is False


def test_check_sutra_reports_problems_with_expected_names(client):
    bad = ("rachana: 1.3\nsutra: bad-one\nversion: 1\ndoc: {summary: a b c d, description: x, category: x}\nlibraries: [core@1]\n"
           "data:\n  t: {table: var_by_desk}\npanels:\n  - use: core/ranked-bars@1\n    with: {rows: {from: $.t, columns: {label: desk, value: var_99}}}\n")
    shape = {"var_by_desk": {"columns": [{"name": "desk", "type": "text"}, {"name": "var99", "type": "number"}]}}
    res = call(client, "check_sutra", {"sutra": bad, "tables": shape})["structuredContent"]
    assert not res["ok"] and any(p["code"] == "RGK-112" and "var99" in p["expected"] for p in res["problems"]) and "check_token" not in res


def test_publish_needs_a_passing_check(client):
    res = call(client, "publish_ui", {"sutra": "rachana: 1.3\nsutra: x-y\n", "check_token": "nope", "tables": {}})["structuredContent"]
    assert res["published"] is False and res["error"]["code"] == "RGK-170"


def test_errors_follow_json_rpc(client):
    assert rpc(client, "nope/nothing").json()["error"]["code"] == -32601
    assert rpc(client, "tools/call", {"name": "delete_everything", "arguments": {}}).json()["error"]["code"] == -32602
    bad = call(client, "describe_data", {"limit": 999})
    assert bad["isError"] and "invalid arguments" in bad["content"][0]["text"]
    assert client.post("/mcp", content=b"{not json", headers={"content-type": "application/json"}).json()["error"]["code"] == -32700
    assert client.post("/mcp", json={"id": 1}).json()["error"]["code"] == -32600


def test_notifications_and_batches(client):
    assert rpc(client, "notifications/initialized", id_=None).status_code == 202
    r = client.post("/mcp", json=[{"jsonrpc": "2.0", "id": 1, "method": "ping"}, {"jsonrpc": "2.0", "id": 2, "method": "tools/list"}]).json()
    assert [x["id"] for x in r] == [1, 2]
