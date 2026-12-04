# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The link map of the Data Protocol host (PROTOCOL 4.1): the document, its hash as ETag, 304, a map per reader, a column `ref`."""
import json
from pathlib import Path

import pytest

from drishti_rachana.protocol import Column
from drishti_rachana.server import DataHost

jsonschema = pytest.importorskip("jsonschema")
SPEC = Path(__file__).resolve().parents[2] / "spec" / "1" / "data-protocol"
LINKS = json.loads((SPEC / "links.json").read_text(encoding="utf-8"))
SCHEMA = json.loads((SPEC / "schema.json").read_text(encoding="utf-8"))


def host(kinds=None):
    h = DataHost("/rdp/v1")
    h.add_table("trades", [{"TRADE_ID": "T1", "CPTY": "C1", "CPTY_NAME": "Acme"}], key=["TRADE_ID"], schema={
        "name": "trades", "key": ["TRADE_ID"], "can": ["page"],
        "columns": [{"name": "TRADE_ID", "type": "string", "ref": {"kind": "trade"}},
                    {"name": "CPTY_NAME", "type": "string", "ref": {"kind": "counterparty", "id": "CPTY"}},
                    {"name": "CPTY", "type": "string"}]})
    all_kinds = kinds or {"trade": {"address": "{base}/v/trade/{id}", "title": "Trade"}, "counterparty": {"address": "{base}/v/counterparty/{id}"}}
    h.set_links(lambda caller: {"base": "https://drishti.example", "signIn": {"how": "page"},
                                "kinds": {k: v for k, v in all_kinds.items() if caller != "limited" or k == "trade"}})
    return h


def test_the_base_document_names_the_map_and_the_map_matches_its_schema():
    h = host()
    assert json.loads(h.handle("GET", "/").body)["links"] == "/rdp/v1/links"
    r = h.handle("GET", "/links")
    doc = json.loads(r.body)
    jsonschema.validate(doc, LINKS)
    assert r.status == 200 and doc["links"] == 1 and set(doc["kinds"]) == {"trade", "counterparty"}
    assert r.headers["ETag"] == '"%s"' % doc["version"] and r.headers["Cache-Control"] == "private, max-age=300"


def test_if_none_match_answers_304_and_a_changed_map_has_a_new_version():
    h = host()
    r = h.handle("GET", "/links")
    again = h.handle("GET", "/links", headers={"If-None-Match": r.headers["ETag"]})
    assert again.status == 304 and again.body == b"" and again.headers["ETag"] == r.headers["ETag"]
    assert h.handle("GET", "/links", headers={"if-none-match": '"other", ' + r.headers["ETag"]}).status == 304
    assert h.handle("GET", "/links", headers={"If-None-Match": '"stale"'}).status == 200
    h2 = host({"trade": {"address": "{base}/trades/{id}"}})
    assert json.loads(h2.handle("GET", "/links").body)["version"] != json.loads(r.body)["version"]
    assert h2.handle("GET", "/links", headers={"If-None-Match": r.headers["ETag"]}).status == 200


def test_the_map_is_per_reader_a_kind_the_reader_may_not_open_is_absent():
    h = host()
    full = json.loads(h.handle("GET", "/links").body)
    limited = json.loads(h.handle("GET", "/links", caller="limited").body)
    assert set(limited["kinds"]) == {"trade"} and limited["version"] != full["version"]


def test_a_host_without_a_map_answers_404_and_names_none():
    h = DataHost("/rdp/v1")
    assert h.handle("GET", "/links").status == 404
    assert "links" not in json.loads(h.handle("GET", "/").body)


def test_a_column_ref_is_served_verbatim_and_matches_the_schema():
    h = host()
    s = json.loads(h.handle("GET", "/tables/trades").body)
    jsonschema.validate(s, SCHEMA)
    assert s["columns"][1]["ref"] == {"kind": "counterparty", "id": "CPTY"}
    assert Column.from_json(s["columns"][0]).to_json()["ref"] == {"kind": "trade"}
