# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The main proof of the Kit's SQL source (docs/KALPANA_FIRST_HOUR.md): the PROTOCOL 15 `protocol` cases run against a host whose tables
are SQLite tables read through drishti_rachana.sources, and give the same answers as the in-memory host (test_protocol_cases.py).

Each case's fixture becomes a SQLite file and a declaration (service account, everyone: true, the fixture's `can`); every request then
goes through the SQL compiler. A case whose fixture the SQL source cannot hold (list or object columns, live parts, history) is listed
in NOT_SQL with the reason and is not counted as a SQL pass."""
import json
import sqlite3
import sys
import threading
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[2]
pytest.importorskip("yaml")
sys.path.insert(0, str(ROOT / "tools" / "conformance"))
import protocol_check as pc  # noqa: E402
from rachana_conformance import load_files, merged  # noqa: E402
from drishti_rachana import sources  # noqa: E402
from drishti_rachana.server import DataHost  # noqa: E402
from drishti_rachana.testhost import TestHost  # noqa: E402

SQL_TYPES = {"integer": "INTEGER", "number": "REAL", "decimal": "TEXT", "boolean": "INTEGER", "string": "TEXT", "date": "TEXT",
             "timestamp": "TEXT", "time": "TEXT"}
NEEDS_MEMORY = ("asof", "snapshot", "sample", "around", "frame", "arrow", "arrow.lz4")
LIVE_CAN = ("changes", "replay", "changes.filter")       # declared by many fixtures; a case that never reads the change stream runs on SQL


def _uses_live(case) -> bool:
    for s in case.get("steps") or []:
        r = s.get("request") or {}
        if str(r.get("path", "")).startswith(("/changes", "/_test/patch", "/_test/bridge")):
            return True
    return False


class _FixtureReader(sources.Reader):
    """The fixture's `can` (a case may test what a table does NOT declare) on top of the source's own."""

    can_of_fixture: list = []

    def schema(self, caller=None):
        d = super().schema(caller)
        d["can"] = [c for c in d["can"] if c in self.can_of_fixture] + [c for c in self.can_of_fixture if c in LIVE_CAN]
        d["limits"] = {**d["limits"], "pageRows": self.impl.lim.pageRows}
        return d


class SqliteFixtureHost(DataHost):
    """A DataHost whose fixture tables are SQLite tables behind the SQL source (the fallback to rows in memory is recorded)."""

    def __init__(self, base, folder: Path):
        super().__init__(base)
        self.folder, self.n, self.on_sql, self.last, self.live = folder, 0, set(), None, False

    def sql_reason(self, rows, schema) -> str:
        cols = schema.get("columns") or []
        if not cols:
            return "no declared columns"
        for c in cols:
            if c.get("type") not in SQL_TYPES:
                return f"a {c.get('type')} column"
        bad = [k for k in schema.get("can", []) if k in NEEDS_MEMORY or (self.live and k in LIVE_CAN)]
        if bad:
            return f"declares {bad[0]}"
        if schema.get("append") or schema.get("graph"):
            return "append or graph table"
        names = {c["name"] for c in cols}
        whole = {c["name"] for c in cols if c.get("masked")}
        if any(isinstance(v, dict) and v.get("$masked") and k not in whole for r in rows for k, v in r.items()):
            return "a masked cell in a column not masked whole"
        for r in rows:
            if set(r) - names or any(isinstance(v, list) or (isinstance(v, dict) and not v.get("$masked")) for v in r.values()):
                return "rows with values the schema does not declare"
        return ""

    def add_table(self, name, source, key=None, title=None, schema=None, epoch=None, notices=None):
        schema = schema or {}
        why = self.sql_reason(source, schema) if isinstance(source, list) else "not a fixture"
        self.last = (name, why)
        if why:
            return super().add_table(name, source, key, title, schema, epoch, notices)
        self.n += 1
        db = self.folder / f"f{self.n}.db"
        cols = schema["columns"]
        con = sqlite3.connect(db)
        con.execute(f'CREATE TABLE "t{self.n}" (' + ", ".join(f'"{c["name"]}" {SQL_TYPES[c["type"]]}' for c in cols) + ")")
        for r in source:
            vals = []
            for c in cols:
                v = r.get(c["name"])
                if isinstance(v, dict) and v.get("$masked"):
                    v = None                                   # a masked column holds nothing the reader is sent
                vals.append(str(v) if c["type"] == "decimal" and v is not None else v)
            con.execute(f'INSERT INTO "t{self.n}" VALUES ({", ".join("?" for _ in cols)})', vals)
        con.commit()
        con.close()
        decl = {"sources": {"s": {"kind": "sql", "driver": "sqlite3", "database": str(db), "auth": {"mode": "service", "account": "t"}}},
                "tables": {name: {"source": "s", "table": f"t{self.n}", "everyone": True, "distinct": "distinct" in schema.get("can", []),
                                  "key": list(key or []), "title": title or "", "limits": {"pageRows": 10000},
                                  "columns": [{k: v for k, v in c.items() if k in ("name", "type", "label", "unit", "scale", "fmt", "grain",
                                                                                    "nullable", "hint", "ref")}
                                              | ({"mask": c.get("maskReason") or "masked"} if c.get("masked") else {}) for c in cols]}}}
        found = sources.load(decl)
        assert not found.off, found.off
        reader = found.readers[name]
        fixed = _FixtureReader(found, reader.impl)
        fixed.can_of_fixture = list(schema.get("can") or [])
        t = super().add_table(name, fixed, list(key or []) or None, title, None, epoch, notices)
        self.on_sql.add(name)
        return t


def _cases():
    out = []
    pending = pc.pending_for("python")
    for _p, suite, doc in load_files(ROOT / "conformance" / "1"):
        for c in doc["cases"]:
            c = merged(doc, c)
            if c["kind"] != "protocol" or pc.is_live(c) or pc.pending_needs(c, pending):
                continue
            out.append(pytest.param(c, id=f"{suite}#{c['id']}"))
    return out


@pytest.fixture(scope="module")
def sql_host(tmp_path_factory):
    h = TestHost(0)
    h.host = SqliteFixtureHost(h.base, tmp_path_factory.mktemp("sqlfix"))
    h._reset_bridge()
    threading.Thread(target=h.serve_forever, daemon=True).start()
    yield h
    h.close()


def classify(case) -> str:
    """Where a case's fixture runs: "sql", or the reason a SQL table cannot hold it (decided from the fixture alone, before the run)."""
    fx = case.get("fixture") or {}
    probe = SqliteFixtureHost("", Path("."))
    probe.live = _uses_live(case)
    return probe.sql_reason(list(fx.get("rows") or []), fx.get("schema") or {}) or "sql"


@pytest.mark.parametrize("case", _cases())
def test_sql_source_answers_as_the_memory_host(sql_host, case):
    sql_host.host.live = _uses_live(case)
    sql_host.host.last = None
    status, why, _actual = pc.run_case(pc.Host(sql_host.url), case)
    assert status == "pass", "; ".join(why)
    if classify(case) == "sql" and (case.get("fixture") or {}).get("schema"):
        assert sql_host.host.last and sql_host.host.last[1] == "", f"ran in memory: {sql_host.host.last}"


NOT_SQL = ("a list column", "a object column", "declares arrow", "declares asof", "declares snapshot", "declares frame", "declares sample",
           "declares around", "declares changes", "declares replay", "declares changes.filter", "a masked cell in a column not masked whole",
           "rows with values the schema does not declare", "no declared columns")


def test_every_case_a_sql_table_can_hold_runs_on_sql():
    """The proof is only as wide as the cases that really go through SQL: every case does, unless its fixture needs what a SQL source
    does not offer (a list column, history, a graph sample, steps, Arrow, the change stream, per-cell masks), and those are under half."""
    where = {c.values[0]["id"]: classify(c.values[0]) for c in _cases()}
    on_sql = [k for k, v in where.items() if v == "sql"]
    other = {k: v for k, v in where.items() if v != "sql"}
    print(json.dumps({"on_sql": len(on_sql), "cases": len(where), "in_memory": other}, indent=1))
    assert all(v in NOT_SQL for v in other.values()), {k: v for k, v in other.items() if v not in NOT_SQL}
    assert len(on_sql) * 2 >= len(where), f"only {len(on_sql)} of {len(where)} cases run on SQL"
