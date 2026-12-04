# Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
"""The data endpoints: the Data Protocol host (/rdp/data) answers every table, computed for the filter the page sends."""
import time


def eq(col, val):
    return {"op": "==", "args": [{"col": col}, {"lit": val}]}


def query(client, table, flt=None, **kw):
    r = client.post(f"/rdp/data/tables/{table}/query", json={**({"filter": flt} if flt else {}), **kw})
    assert r.status_code == 200, r.text
    d = r.json()
    return [dict(zip(d["columns"], v)) for v in d["values"]]


def test_tables_are_listed_and_have_schemas(client):
    tables = {t["name"] for t in client.get("/rdp/data/tables").json()["tables"]}
    assert {"firm_kpi", "var_by_desk", "var_trend", "cpty_by_rating", "intraday_desks", "positions"} <= tables
    sch = client.get("/rdp/data/tables/var_by_desk").json()
    assert {c["name"] for c in sch["columns"]} >= {"desk", "var99", "entity", "date"}


def test_unknown_table_is_a_protocol_error(client):
    r = client.get("/rdp/data/tables/nothing")
    assert r.status_code == 404 and r.json()["error"]["code"] == "rdp.table.unknown"


def test_a_filter_is_answered_by_computing_not_by_hiding_rows(client):
    allv = query(client, "firm_kpi")[0]
    rates = query(client, "firm_kpi", eq("desk", "Rates"))[0]
    emea = query(client, "firm_kpi", eq("entity", "NB Europe PLC"))[0]
    assert rates["var99"] < allv["var99"] and emea["var99"] < allv["var99"]
    desks = {r["desk"] for r in query(client, "var_by_desk")}
    assert desks == {"Rates", "FX", "Credit", "Equities", "Commodities", "Treasury"}
    assert [r["desk"] for r in query(client, "var_by_desk", eq("desk", "FX"))] == ["FX"]
    # VaR is diversified, not summed: the firm figure is below the sum of the desks
    assert allv["var99"] < sum(r["var99"] for r in query(client, "var_by_desk"))


def test_date_filter_and_history(client):
    assert query(client, "firm_kpi", eq("date", "2026-12-02"))[0]["date"] == "2026-12-02"
    assert len(query(client, "var_trend")) == 250


def test_rows_carry_the_dimensions_they_were_computed_for(client):
    row = query(client, "firm_kpi", eq("desk", "Rates"))[0]
    assert row["desk"] == "Rates"


def test_cross_filter_views_exclude_nothing_by_themselves(client):
    ratings = {r["label"] for r in query(client, "cpty_by_rating")}
    assert {"A", "BBB"} <= ratings
    banks = query(client, "cpty_by_rating", eq("sector", "Banks"))
    assert 0 < sum(r["exposure"] for r in banks) < sum(r["exposure"] for r in query(client, "cpty_by_rating"))
    assert [r["counterparty"] for r in query(client, "cpty_card", eq("counterparty", "Rhine Landesbank"))] == ["Rhine Landesbank"]


def test_data_is_deterministic(client):
    assert query(client, "var_by_desk") == query(client, "var_by_desk")


def test_live_tables_tick(client, served):
    before = query(client, "intraday_curve")[-1]["minute"]
    time.sleep(5)
    after = query(client, "intraday_curve")[-1]["minute"]
    assert after > before
    firm = query(client, "intraday_firm")[0]
    assert firm["status"] in ("OK", "Warning", "Breach") and firm["desks"] == 6


def test_health_and_config(client):
    assert client.get("/healthz").json()["ok"]
    c = client.get("/api/config").json()
    assert c["product"] and c["compiler"]["effective"] in ("v8", "browser")
    assert len(client.get("/api/examples").json()["examples"]) >= 10


def test_host_actions_are_recorded(client):
    r = client.post("/api/actions/limits.acknowledge", json={"effect": {"name": "EXOTICS"}}).json()
    assert r["ok"]
    assert any(a["action"] == "limits.acknowledge" for a in client.get("/api/actions").json()["actions"])
