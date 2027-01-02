# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""A SQL source of the Kit (docs/KALPANA_FIRST_HOUR.md): any database with a DB-API 2.0 driver (PEP 249), read only.

* Nobody sends SQL. The protocol's query tree (PROTOCOL 6, 7) becomes ONE parametrised ``SELECT`` here: every value is a bound parameter,
  every identifier comes from the declaration and is quoted. An author-written ``select:`` is wrapped as a sub-query, never edited.
* Read only in layers: a read-only connection where the driver can say so (SQLite ``mode=ro``, a preset's ``read-only-sql``), every read
  in a transaction that is rolled back, no commit anywhere in this code, and the host answers every write ``rdp.write.unsupported``.
* Pushed down: filter, sort, columns, paging, ``group`` with the plain aggregates, ``distinct`` when declared. Anything else is
  ``rdp.query.unsupported``, never fetched whole and computed aside.
* The driver is the bank's own (its vendor's official module from its own index), imported lazily by the name in ``driver:``; a
  missing driver turns the source off with words and the host still starts. SQLite (the standard library) serves the guide and tests."""
from __future__ import annotations

import datetime
import importlib
import json
import logging
import os
import threading
import zlib
from dataclasses import dataclass
from decimal import Decimal, InvalidOperation
from pathlib import Path
from typing import Any, Optional
from urllib.parse import quote as urlquote

from ..protocol import ProtocolError
from ..server import _EXACT, _NUMERIC, _QUERY_FIELDS, _X2, _aggregate, _number, _plain, _refs
from .. import graph_query
from . import limits as L
from .contract import Column, Declaration, Source, Table, check_ident

log = logging.getLogger("drishti_rachana.sources.sql")

TRUE, FALSE = "1=1", "1=0"

# Per-database presets: identifier quote, paging form, the statement that makes each read (or the session) read only, the right-hand
# substring (ends_with) and the keyword of the connect time-out. A source may override read-only-sql; a database not listed uses
# `generic` (OFFSET ... FETCH, read only by grants).
PRESETS: dict[str, dict] = {
    "sqlite":    {"quote": '"', "paging": "limit", "read_only_sql": "", "substr": "substr", "right": "substr({x}, -{n})",
                  "connect_timeout": None, "text": "CAST({x} AS TEXT)"},
    "postgres":  {"quote": '"', "paging": "limit", "read_only_sql": "SET TRANSACTION READ ONLY",
                  "substr": "SUBSTR", "right": "RIGHT({x}, {n})", "connect_timeout": ("connect_timeout", 1), "text": "CAST({x} AS TEXT)"},
    "oracle":    {"quote": '"', "paging": "fetch", "read_only_sql": "SET TRANSACTION READ ONLY", "substr": "SUBSTR",
                  "right": "SUBSTR({x}, -{n})", "connect_timeout": ("tcp_connect_timeout", 1), "text": "TO_CHAR({x})"},
    "sqlserver": {"quote": '"', "paging": "fetch", "read_only_sql": "", "substr": "SUBSTRING", "right": "RIGHT({x}, {n})",
                  "connect_timeout": ("timeout", 1), "text": "CAST({x} AS NVARCHAR(4000))"},
    "mysql":     {"quote": "`", "paging": "limit", "read_only_sql": "SET SESSION TRANSACTION READ ONLY", "substr": "SUBSTR",
                  "right": "RIGHT({x}, {n})", "connect_timeout": ("connect_timeout", 1), "text": "CAST({x} AS CHAR)"},
    "generic":   {"quote": '"', "paging": "fetch", "read_only_sql": "", "substr": "SUBSTR", "right": None, "connect_timeout": None,
                  "text": "CAST({x} AS VARCHAR(4000))"},
}
DRIVER_PRESET = {"sqlite3": "sqlite", "psycopg": "postgres", "psycopg2": "postgres", "pg8000": "postgres", "oracledb": "oracle",
                 "cx_Oracle": "oracle", "pyodbc": "sqlserver", "pymssql": "sqlserver", "pymysql": "mysql", "mysql.connector": "mysql",
                 "MySQLdb": "mysql", "mariadb": "mysql"}


def _unsupported(table: str, op: str, why: str) -> ProtocolError:
    return ProtocolError("rdp.query.unsupported", f"{table}: {why}", table=table, operation=op)


def _invalid(table: str, why: str) -> ProtocolError:
    return ProtocolError("rdp.query.invalid", why, table=table)


# -- the dialect: how a statement is written for one driver ---------------------------------------------------------------
@dataclass
class Dialect:
    """How one database spells placeholders, quoting, paging and text functions."""
    preset: str
    paramstyle: str
    quote_char: str
    paging: str
    substr: str
    right_form: Optional[str]
    sqlite: bool
    text_form: str = "CAST({x} AS VARCHAR(4000))"

    @staticmethod
    def of(module: Any, preset: str) -> "Dialect":
        """The dialect of a DB-API module by preset name."""
        p = PRESETS[preset]
        return Dialect(preset, getattr(module, "paramstyle", "qmark"), p["quote"], p["paging"], p["substr"], p["right"], preset == "sqlite", p["text"])

    def ident(self, name: str) -> str:
        """A name quoted for the database; checked first, so it cannot carry SQL."""
        q = self.quote_char
        return ".".join(q + part.replace(q, q + q) + q for part in check_ident(name, "name"))

    def like_literal(self, s: str) -> str:
        """``s`` as literal text inside a LIKE pattern written with ESCAPE '!': ``!``, ``%`` and ``_`` escaped everywhere; on SQL
        Server also ``[`` (there ``[...]`` is a set of characters). Only there: Oracle refuses an escape before any other character."""
        s = s.replace("!", "!!").replace("%", "!%").replace("_", "!_")
        return s.replace("[", "![") if self.preset == "sqlserver" else s

    def numeric(self, x: str, ctype: str) -> str:
        """A column in a numeric comparison or order: SQLite may hold a decimal as text, so it is compared as a number."""
        return f"CAST({x} AS REAL)" if self.sqlite and ctype == "decimal" else x

    def right(self, x: str, n: int, table: str) -> str:
        """SQL for the last n characters of x; refused when the database has no preset."""
        if not self.right_form:
            raise _unsupported(table, "ends_with", "ends_with is not offered for this database (no preset)")
        return self.right_form.format(x=x, n=int(n))

    def text(self, sql: str) -> str:
        """Statement text as the driver reads it: with the format paramstyles a literal % is written %%."""
        return sql.replace("%", "%%") if self.paramstyle in ("format", "pyformat") else sql


class Statement:
    """One statement being written: its text pieces and its bound parameters, in the driver's paramstyle."""

    def __init__(self, d: Dialect) -> None:
        self.d, self.params = d, []

    def bind(self, value: Any) -> str:
        """Adds a parameter and returns its placeholder; values never enter the SQL text."""
        self.params.append(value)
        n, style = len(self.params), self.d.paramstyle
        return {"qmark": "?", "numeric": f":{n}", "named": f":p{n}", "format": "%s", "pyformat": f"%(p{n})s"}.get(style, "?")

    def args(self) -> Any:
        """The parameters in the shape the driver takes."""
        if self.d.paramstyle in ("named", "pyformat"):
            return {f"p{i}": v for i, v in enumerate(self.params, 1)}
        return tuple(self.params)


# -- values in and out ----------------------------------------------------------------------------------------------------------
def to_param(v: Any, ctype: str, ltype: Optional[str], d: Dialect, table: str) -> tuple[bool, Any]:
    """A literal as a parameter for a column of ``ctype``: (True, value), or (False, None) when no value of that column can equal it
    (a text that is not a number against a number column: the comparison is answered as the in-memory host answers it)."""
    if v is None:
        return False, None
    if ctype in _NUMERIC:
        if isinstance(v, bool):
            return False, None
        try:
            n = Decimal(str(v))
        except (InvalidOperation, ValueError):
            return False, None
        if not n.is_finite():
            return False, None
        if ctype == "integer" and n == n.to_integral_value():
            return True, int(n)
        if ctype == "number" or d.sqlite:
            return True, float(n)
        return True, n
    if ctype == "boolean":
        if not isinstance(v, bool):
            raise _unsupported(table, "filter", "a boolean column is compared with true or false only")
        return True, v
    if not isinstance(v, str):
        raise _unsupported(table, "filter", f"a {ctype} column is compared with text here, not a number")
    if ctype == "timestamp" and ltype == "date":
        raise _unsupported(table, "filter", "a date literal against a timestamp column is not offered by this source")
    if d.sqlite or ctype in ("string", "time"):
        return True, v
    try:
        if ctype == "date":
            return True, datetime.date.fromisoformat(v)
        if ctype == "timestamp":
            return True, datetime.datetime.fromisoformat(v.replace("Z", "+00:00"))
    except ValueError:
        return False, None
    return True, v


def out_value(v: Any, c: Column) -> Any:
    """A cell as the protocol sends it (PROTOCOL 3.1)."""
    if v is None:
        return None
    t = c.type
    if t == "decimal":
        if isinstance(v, float) and (v != v or v in (float("inf"), float("-inf"))):
            return None
        try:
            n = Decimal(repr(v)) if isinstance(v, float) else Decimal(str(v))
        except (InvalidOperation, ValueError):
            return str(v)
        if not isinstance(v, (str, Decimal)) and c.extra.get("scale") is not None:
            n = n.quantize(Decimal(1).scaleb(-int(c.extra["scale"])))     # a number the driver gave (SQLite's affinity): the declared digits
        return _plain(n)
    if t == "integer":
        if isinstance(v, bool):
            return int(v)
        n = int(v) if not isinstance(v, str) else int(Decimal(v))
        return n if -(2 ** 53) <= n <= 2 ** 53 else str(n)
    if t == "number":
        f = float(v)
        return None if f != f or f in (float("inf"), float("-inf")) else f
    if t == "boolean":
        return bool(v) if not isinstance(v, str) else v.strip().lower() in ("1", "true", "t", "y", "yes")
    if t == "date":
        if isinstance(v, datetime.datetime):
            return v.date().isoformat()
        return v.isoformat() if isinstance(v, datetime.date) else str(v)
    if t == "timestamp":
        if isinstance(v, datetime.datetime):
            if v.tzinfo is None:
                v = v.replace(tzinfo=datetime.timezone.utc)          # a naive database time is read as UTC (documented)
            return v.astimezone(datetime.timezone.utc).isoformat(timespec="milliseconds").replace("+00:00", "Z")
        return str(v)
    if t == "time":
        return v.isoformat() if isinstance(v, datetime.time) else str(v)
    if isinstance(v, (bytes, bytearray, memoryview)):
        return bytes(v).decode("utf-8", "replace")
    return v if isinstance(v, str) else str(v)


# -- the filter tree as SQL (PROTOCOL 7) ------------------------------------------------------------------------------------------
class FilterSql:
    """Writes a condition of the filter language as SQL with bound parameters, with the in-memory host's answers: an ordering
    comparison against empty is false, ``==`` with an empty side is true only when both are and ``!=`` is its negation (SPEC 4.6),
    ``contains`` ignores case."""

    def __init__(self, st: Statement, types: dict[str, str], table: str) -> None:
        self.st, self.types, self.table, self.d = st, types, table, st.d

    def _value(self, n: dict) -> tuple[str, str]:
        """A value node that reads the row: (sql, type)."""
        if not isinstance(n, dict):
            raise _invalid(self.table, "a filter node is an object")
        if "col" in n:
            name = str(n["col"])
            if "." in name:
                raise _unsupported(self.table, "filter", "a dotted path is not offered by a SQL source")
            if name not in self.types:
                raise ProtocolError("rdp.column.unknown", f"{self.table} has no column '{name}'", table=self.table, column=name,
                                    expected=list(self.types))
            return self.d.ident(name), self.types[name]
        if n.get("op") in ("lower", "upper") and len(n.get("args", [])) == 1:
            x, t = self._value(n["args"][0])
            if t != "string":
                raise _unsupported(self.table, n["op"], f"{n['op']} of a {t} column")
            return f"{n['op'].upper()}({x})", "string"
        raise _unsupported(self.table, str(n.get("op", "filter")), f"the operation '{n.get('op')}' is not offered over a column here")

    @staticmethod
    def _reads_row(n: Any) -> bool:
        return isinstance(n, dict) and ("col" in n or any(FilterSql._reads_row(a) for a in n.get("args", []) + n.get("list", [])))

    def cond(self, n: Any, depth: int = 0) -> str:
        """The SQL of a filter node; raises ProtocolError for an invalid or too deep filter."""
        if depth > L.FILTER_DEPTH:
            raise _invalid(self.table, f"the filter is deeper than {L.FILTER_DEPTH}")
        if not isinstance(n, dict):
            raise _invalid(self.table, "a filter node is an object")
        if not self._reads_row(n):                                  # a constant: answered here, as the in-memory host would
            from ..server import _eval
            return TRUE if _eval(n, {}, self.types) else FALSE
        op, args = n.get("op"), n.get("args", [])
        if "col" in n:
            x, t = self._value(n)
            if t != "boolean":
                raise _unsupported(self.table, "filter", f"a {t} column is not a condition by itself")
            return f"({x} = {self.st.bind(True)})"
        if op in ("&&", "||"):
            return "(" + (" AND " if op == "&&" else " OR ").join(self.cond(a, depth + 1) for a in args) + ")"
        if op == "!":
            return f"(CASE WHEN {self.cond(args[0], depth + 1)} THEN 0 ELSE 1 END = 1)"
        if op == "is-null":
            return f"({self._value(args[0])[0]} IS NULL)"
        if op in ("==", "!=", "<", "<=", ">", ">="):
            return self._compare(op, args[0], args[1])
        if op in ("in", "not-in"):
            return self._in(op, args[0], args[1])
        if op in ("contains", "starts_with", "ends_with"):
            return self._text(op, args[0], args[1])
        raise _unsupported(self.table, str(op), f"the operation '{op}' is not offered by a SQL source")

    def _compare(self, op: str, a: dict, b: dict) -> str:
        flip = {"<": ">", "<=": ">=", ">": "<", ">=": "<=", "==": "==", "!=": "!="}
        if not self._reads_row(a):
            a, b, op = b, a, flip[op]
        x, t = self._value(a)
        sql_op = {"==": "=", "!=": "<>"}.get(op, op)
        if self._reads_row(b):
            y, u = self._value(b)
            if (t in _NUMERIC) != (u in _NUMERIC) or (t not in _NUMERIC and t != u):
                raise _unsupported(self.table, "filter", f"comparing a {t} with a {u} column")
            x2, y2 = (self.d.numeric(x, t), self.d.numeric(y, u)) if t in _NUMERIC else (x, y)
            if op == "==":
                return f"(({x} IS NULL AND {y} IS NULL) OR {x2} = {y2})"
            if op == "!=":
                return f"(({x} IS NULL AND {y} IS NOT NULL) OR ({x} IS NOT NULL AND {y} IS NULL) OR {x2} <> {y2})"
            return f"({x2} {sql_op} {y2})"
        if "lit" not in b:
            raise _unsupported(self.table, "filter", "only a column, a literal, lower or upper may be compared here")
        if b["lit"] is None:                                        # empty == empty; an ordering against empty is false
            return {"==": f"({x} IS NULL)", "!=": f"({x} IS NOT NULL)"}.get(op, FALSE)
        ok, p = to_param(b["lit"], t, b.get("type"), self.d, self.table)
        if not ok:
            return TRUE if op == "!=" else FALSE
        x2 = self.d.numeric(x, t) if t in _NUMERIC else x
        if op == "!=":
            return f"({x} IS NULL OR {x2} <> {self.st.bind(p)})"
        return f"({x2} {sql_op} {self.st.bind(p)})"

    def _in(self, op: str, a: dict, b: dict) -> str:
        x, t = self._value(a)
        items = b.get("list") if isinstance(b, dict) else None
        if items is None and isinstance(b, dict) and "lit" in b:
            items = [{"lit": v} for v in (b["lit"] if isinstance(b["lit"], list) else [b["lit"]])]
        if items is None or not all(isinstance(i, dict) and "lit" in i for i in items):
            raise _unsupported(self.table, op, f"{op} takes a list of literals here")
        if len(items) > L.IN_LIST:
            raise _invalid(self.table, f"an in list of more than {L.IN_LIST} values")
        has_null = any(i["lit"] is None for i in items)
        params = []
        for i in items:
            if i["lit"] is None:
                continue
            ok, p = to_param(i["lit"], t, i.get("type"), self.d, self.table)
            if ok:
                params.append(p)
        x2 = self.d.numeric(x, t) if t in _NUMERIC else x
        inside = f"{x2} IN ({', '.join(self.st.bind(p) for p in params)})" if params else FALSE
        if op == "in":
            return f"({inside} OR {x} IS NULL)" if has_null else f"({inside})"
        if has_null:
            return f"({x} IS NOT NULL AND NOT ({inside}))"
        return f"({x} IS NULL OR NOT ({inside}))"

    def _text(self, op: str, a: dict, b: dict) -> str:
        x, t = self._value(a)
        if t == "string" and isinstance(b, dict) and "lit" in b and b["lit"] is None:
            return FALSE                                             # an empty side never matches
        if t != "string" or not isinstance(b, dict) or not isinstance(b.get("lit"), str):
            raise _unsupported(self.table, op, f"{op} of a text column with a text literal only")
        s = b["lit"]
        if "\x00" in s:
            raise _unsupported(self.table, op, f"{op} of a text holding a NUL character")
        if op == "contains":
            pattern = "%" + self.d.like_literal(s.lower()) + "%"
            return f"(LOWER({x}) LIKE {self.st.bind(pattern)} ESCAPE '!')"
        if not s:
            return f"({x} IS NOT NULL)"                              # every text starts and ends with '', an empty cell with nothing
        if op == "starts_with":
            return f"({self.d.substr}({x}, 1, {len(s)}) = {self.st.bind(s)})"
        return f"({self.d.right(x, len(s), self.table)} = {self.st.bind(s)})"


# -- SQLite helpers: exact decimal aggregates (a decimal may be held as text) ------------------------------------------------
class _ExactAgg:
    agg, ctype = "sum", "decimal"

    def __init__(self) -> None:
        self.vals: list = []

    def step(self, v: Any, scale: int) -> None:
        """``scale``: the column's declared scale (-1: none). SQLite's NUMERIC affinity may hold the text 1.10 as the real 1.1: put back the
        declared digits so the sum has them (PROTOCOL 3.1)."""
        if v is None:
            return
        if isinstance(v, (int, float)) and not isinstance(v, bool):
            n = Decimal(repr(v))
            v = str(n.quantize(Decimal(1).scaleb(-scale))) if scale >= 0 and n.is_finite() else str(n)
        self.vals.append(v)

    def finalize(self) -> Any:
        if not self.vals and self.agg != "sum":
            return None
        return _aggregate([{"v": v} for v in self.vals], {"agg": self.agg, "col": "v"}, self.ctype)


def _sqlite_functions(conn: Any) -> None:
    for name, agg, ctype in (("rdp_dsum", "sum", "decimal"), ("rdp_dmin", "min", "decimal"), ("rdp_dmax", "max", "decimal"),
                             ("rdp_nsum", "sum", "number")):
        conn.create_aggregate(name, 2, type(name, (_ExactAgg,), {"agg": agg, "ctype": ctype}))


def _stopper(conn: Any, fired: threading.Event):
    """What a read's timer calls: the driver's interrupt or cancel where it has one, else the connection is closed."""
    def stop() -> None:
        fired.set()
        for name in ("interrupt", "cancel", "close"):
            fn = getattr(conn, name, None)
            if callable(fn):
                try:
                    fn()
                    return
                except Exception:  # noqa: BLE001
                    continue
    return stop


# -- the source: driver, connections, read-only session ------------------------------------------------------------------------
class SqlSource:
    """One ``kind: sql`` source: its driver module, dialect and at most ``connections`` open connections."""

    def __init__(self, src: Source, env: Optional[dict] = None, folder: Optional[Path] = None) -> None:
        self.src, self.spec, self.env = src, src.spec, os.environ if env is None else env
        self.folder = folder                 # a relative database path is read from the declaration file's folder
        self.off: Optional[str] = None
        self.module: Any = None
        self.dialect: Optional[Dialect] = None
        lim = self.spec.get("limits") or {}
        self.connect_ms = int(lim.get("connectMs", L.CONNECT_MS))
        self.size = int(lim.get("connections", L.CONNECTIONS))
        self._idle: list = []
        self._sem = threading.BoundedSemaphore(max(1, self.size))
        self._lock = threading.Lock()
        driver = str(self.spec["driver"])
        preset = str(self.spec.get("preset") or DRIVER_PRESET.get(driver, "generic"))
        if preset not in PRESETS:
            self.off = f"preset '{preset}' is not known (one of {', '.join(PRESETS)})"
            return
        try:
            self.module = importlib.import_module(driver)
        except ImportError:
            self.off = f"driver not installed: the module '{driver}' cannot be imported (install your database vendor's official driver)"
            return
        self.dialect = Dialect.of(self.module, preset)
        if self.dialect.paramstyle not in ("qmark", "numeric", "named", "format", "pyformat"):
            self.off = f"driver '{driver}' has paramstyle '{self.dialect.paramstyle}', which is not DB-API 2.0"
        if self.spec.get("password-env") and self.spec["password-env"] not in self.env:
            self.off = f"the environment variable {self.spec['password-env']} (password-env) is not set"
        if self.dialect.sqlite and not self.spec.get("database"):
            self.off = "a sqlite3 source names its database file (database:)"
        if (self.spec.get("connect") or {}).get("autocommit") and self.read_only_sql.upper().startswith("SET TRANSACTION"):
            self.off = "connect.autocommit cannot be used: the read-only statement holds for a transaction only"

    @property
    def read_only_sql(self) -> str:
        """The statement that makes a session read-only, from the declaration or the preset."""
        return str(self.spec.get("read-only-sql") if "read-only-sql" in self.spec else PRESETS[self.dialect.preset]["read_only_sql"])

    def read_only_state(self) -> str:
        """How writes are prevented, in words for "data check"."""
        if self.dialect is None:
            return "unknown (source off)"
        if self.dialect.sqlite or self.read_only_sql:
            return "enforced by the session"
        return "by grants only (cannot be verified)"

    def _connect(self) -> Any:
        if self.dialect.sqlite:
            path = Path(str(self.spec["database"])).expanduser()
            if not path.is_absolute() and self.folder is not None:
                path = self.folder / path
            if not path.is_file():
                raise FileNotFoundError(f"no database file {path.name}")
            conn = self.module.connect(f"file:{urlquote(str(path))}?mode=ro", uri=True, timeout=self.connect_ms / 1000,
                                       check_same_thread=False, isolation_level="DEFERRED")
            conn.execute("PRAGMA query_only = ON")
            _sqlite_functions(conn)
            return conn
        kw = dict(self.spec.get("connect") or {})
        if self.spec.get("database") and "database" not in kw:
            kw["database"] = self.spec["database"]
        if self.spec.get("password-env"):
            kw["password"] = self.env[self.spec["password-env"]]
        ct = PRESETS[self.dialect.preset]["connect_timeout"]
        if ct and ct[0] not in kw:
            kw[ct[0]] = max(1, int(round(self.connect_ms / 1000)))
        return self.module.connect(**kw)

    def acquire(self, ms: int) -> Any:
        """Takes a pooled connection, waiting at most ms; raises ProtocolError when none frees."""
        if not self._sem.acquire(timeout=ms / 1000):
            raise ProtocolError("rdp.limit.time", f"all {self.size} connections of source {self.src.name} are busy", retry=True)
        try:
            with self._lock:
                conn = self._idle.pop() if self._idle else None
            return conn if conn is not None else self._connect()
        except BaseException:
            self._sem.release()
            raise

    def release(self, conn: Any, keep: bool) -> None:
        """Rolls the connection back and returns it to the pool, or closes it."""
        try:
            if keep:
                try:
                    conn.rollback()                      # every read is rolled back: nothing a read did can stay
                except Exception:  # noqa: BLE001
                    keep = False
            if keep:
                with self._lock:
                    if len(self._idle) < self.size:
                        self._idle.append(conn)
                        return
            try:
                conn.close()
            except Exception:  # noqa: BLE001
                pass
        finally:
            self._sem.release()

    def close(self) -> None:
        """Closes the idle connections."""
        with self._lock:
            idle, self._idle = self._idle, []
        for c in idle:
            try:
                c.close()
            except Exception:  # noqa: BLE001
                pass

    def run(self, statements: list[tuple[str, Any]], ms: int, table: str, caller_id: str = "") -> list[list]:
        """Runs the statements of ONE read on one connection (the session statements first) and returns each one's rows; the
        transaction is rolled back. Over ``ms`` the read is interrupted (the driver's interrupt or cancel, else the connection is
        closed): ``rdp.limit.time``."""
        conn = self.acquire(ms)
        fired = threading.Event()
        timer = threading.Timer(ms / 1000, _stopper(conn, fired))
        timer.daemon = True
        ok = False
        try:
            if hasattr(conn, "call_timeout"):
                try:
                    conn.call_timeout = int(ms)                  # the driver's own time-out where it has one
                except Exception:  # noqa: BLE001
                    pass
            timer.start()
            cur = conn.cursor()
            pre: list[tuple[str, Any]] = []
            if self.read_only_sql:
                pre.append((self.read_only_sql, ()))
            if self.src.auth_mode == "caller":
                st = Statement(self.dialect)
                pre.append((self.dialect.text(str(self.spec["session-user-sql"])).replace("{caller}", st.bind(caller_id)), st.args()))
            for sql, args in pre:
                cur.execute(sql, args)
            out = []
            for sql, args in statements:
                cur.execute(sql, args)
                out.append(cur.fetchall())
            try:
                cur.close()
            except Exception:  # noqa: BLE001
                pass
            ok = True
            return out
        except ProtocolError:
            raise
        except Exception as e:  # noqa: BLE001 - a driver's error: words without its message (it could quote a value)
            if fired.is_set():
                raise L.too_slow(table, ms) from None
            log.info("source %s: the database refused a read of %s (%s)", self.src.name, table, type(e).__name__)
            raise ProtocolError("rdp.unavailable", f"{table}: the database refused the read ({type(e).__name__})", table=table,
                                retry=True) from None
        finally:
            timer.cancel()
            self.release(conn, ok and not fired.is_set())

    def describe(self, base_sql: str, ms: int = L.QUERY_MS) -> list[tuple]:
        """The driver's description of ``SELECT * FROM <base> WHERE 1=0``: zero rows read."""
        conn = self.acquire(ms)
        ok = False
        timer = threading.Timer(ms / 1000, _stopper(conn, threading.Event()))
        timer.daemon = True
        timer.start()
        try:
            cur = conn.cursor()
            if self.read_only_sql:
                cur.execute(self.read_only_sql, ())
            cur.execute(f"SELECT * FROM {base_sql} q WHERE 1=0", () if self.dialect.paramstyle not in ("named", "pyformat") else {})
            desc = list(cur.description or [])
            cur.fetchall()
            ok = True
            return desc
        finally:
            timer.cancel()
            self.release(conn, ok)


# -- one table over a SQL source -----------------------------------------------------------------------------------------------
class SqlTable:
    """The reader of one declared table: ``schema(caller)`` and ``read(query, caller)`` (a page, every operation pushed down)."""

    kind = "sql"

    def __init__(self, decl: Declaration, t: Table, source: SqlSource, lim: L.TableLimits) -> None:
        self.decl, self.t, self.source, self.lim = decl, t, source, lim
        self.off: Optional[str] = source.off

    @property
    def base_sql(self) -> str:
        """The FROM clause: the quoted table, or the declared select as a subquery."""
        d = self.source.dialect
        return d.ident(self.t.table) if self.t.table else f"({d.text(self.t.select)})"

    def can(self) -> list[str]:
        """The operations this table offers."""
        return ["page", "sort", "filter", "offset", "count", "group"] + (["distinct"] if self.t.distinct else [])

    def check_shape(self) -> Optional[str]:
        """Compares the declaration with the live shape (zero rows read); the reason in words when they differ."""
        try:
            desc = self.source.describe(self.base_sql, self.lim.queryMs)
        except ProtocolError as e:
            return e.message
        except Exception as e:  # noqa: BLE001
            return f"the database does not answer for this table ({type(e).__name__})"
        have = [str(c[0]) for c in desc]
        missing = [c.name for c in self.t.columns if c.name not in have]
        if missing:
            return f"declared column(s) {', '.join(missing)} not in the database's answer (it has {', '.join(have[:20])})"
        return None

    def read(self, q: dict, caller: Any, masked: dict[str, str], flt: Optional[dict], caller_id: str) -> dict:
        """One page of a query as SQL: rights as predicates, masked columns never selected."""
        t, d = self.t, self.source.dialect
        types = {c.name: c.type for c in t.columns}
        known = [c.name for c in t.columns]
        st = Statement(d)
        where = FilterSql(st, types, t.name).cond(flt) if flt else TRUE
        base = self.base_sql
        if q.get("distinct"):
            return self._distinct(q, st, where, base, caller_id)
        if q.get("group"):
            return self._group(q, st, where, base, masked, caller_id)
        cols = list(q.get("columns") or known)
        visible = [c for c in cols if c not in masked]
        order = []
        for s in q.get("sort") or []:
            c = s["col"]
            x = d.ident(c)
            first = s.get("nulls") == "first"
            order.append(f"CASE WHEN {x} IS NULL THEN 1 ELSE 0 END {'DESC' if first else 'ASC'}")
            order.append(f"{d.numeric(x, types[c]) if types[c] in _NUMERIC else x} {'DESC' if s.get('dir') == 'desc' else 'ASC'}")
        tie = [k for k in (t.key or [c for c in known if c not in masked]) if k not in [s["col"] for s in q.get("sort") or []]]
        for k in tie:
            x = d.ident(k)
            order.append(f"CASE WHEN {x} IS NULL THEN 1 ELSE 0 END ASC")
            order.append(f"{d.numeric(x, types[k]) if types[k] in _NUMERIC else x} ASC")
        sig = json.dumps([q.get("filter"), q.get("sort"), q.get("columns"), q.get("asOf")], sort_keys=True)
        try:
            start = int(q.get("offset") or 0)
        except (TypeError, ValueError):
            raise _invalid(t.name, "offset is a number") from None
        if q.get("cursor"):
            tag, _, off = str(q["cursor"]).partition(":")
            if tag != str(zlib.crc32(sig.encode())) or not off.isdigit():
                raise ProtocolError("rdp.cursor.invalid", "the cursor is not from this query", table=t.name)
            start = int(off)
        if start < 0:
            raise _invalid(t.name, "offset is 0 or more")
        try:
            limit = min(int(q.get("limit") or self.lim.pageRows), self.lim.pageRows)
        except (TypeError, ValueError):
            raise _invalid(t.name, "limit is a number") from None
        if limit < 0:
            raise _invalid(t.name, "limit is 0 or more")
        select = ", ".join(d.ident(c) for c in visible) or "1"
        page_st = Statement(d)
        page_st.params = list(st.params)
        sql = f"SELECT {select} FROM {base} q WHERE {where} ORDER BY {', '.join(order) or '1'}"
        if d.paging == "limit":
            sql += f" LIMIT {page_st.bind(limit)} OFFSET {page_st.bind(start)}"
        else:
            sql += f" OFFSET {page_st.bind(start)} ROWS FETCH NEXT {page_st.bind(limit)} ROWS ONLY"
        count_sql = f"SELECT COUNT(*) FROM {base} q WHERE {where}"
        rows, counted = self.source.run([(sql, page_st.args()), (count_sql, st.args())], self.lim.queryMs, t.name, caller_id)
        total = int(counted[0][0])
        by_name = {c.name: c for c in t.columns}
        values = []
        for r in rows:
            got = dict(zip(visible, r))
            values.append([{"$masked": True, "reason": masked[c]} if c in masked else out_value(got[c], by_name[c]) for c in cols])
        out: dict = {"table": t.name}
        if q.get("shape") == "objects":
            out["rows"] = [dict(zip(cols, v)) for v in values]
        else:
            out.update(columns=cols, values=values)
        out["total"] = total
        if start + limit < total:
            out["next"] = f"{zlib.crc32(sig.encode())}:{start + limit}"
        return out

    def _agg_sql(self, v: dict, types: dict) -> list[str]:
        """The select item(s) of one aggregate: an exact average is a sum and a count, divided here."""
        d, agg, col = self.source.dialect, v["agg"], v.get("col")
        if agg == "count":
            return [f"COUNT({d.ident(col)})" if col else "COUNT(*)"]
        if not col:
            raise _invalid(self.t.name, f"{agg} needs col")
        x, ct = d.ident(col), types[col]
        if agg == "distinct":
            return [f"COUNT(DISTINCT {x})"]
        if agg in ("median", "percentile"):
            raise _unsupported(self.t.name, "group", f"{agg} is not offered by a SQL source")
        if agg not in ("sum", "min", "max", "avg"):
            raise _invalid(self.t.name, f"{agg} is not an aggregate")
        if agg in ("sum", "avg") and ct not in _NUMERIC:
            raise _invalid(self.t.name, f"{agg} needs a numeric column")
        scale = int(self.t.column(col).extra.get("scale", -1)) if ct == "decimal" else -1
        s = f"SUM({x})"
        if d.sqlite and ct == "decimal":
            s = f"rdp_dsum({x}, {scale})"
        elif d.sqlite and ct == "number":
            s = f"rdp_nsum({x}, -1)"
        if agg == "sum":
            return [s]
        if agg == "avg":
            return [s, f"COUNT({x})"]
        if d.sqlite and ct == "decimal":
            return [f"rdp_d{agg}({x}, {scale})"]
        return [f"{agg.upper()}({d.numeric(x, ct)})" if ct in _NUMERIC and not d.sqlite else f"{agg.upper()}({x})"]

    def _agg_value(self, v: dict, cells: list, types: dict) -> Any:
        agg, col = v["agg"], v.get("col")
        if agg in ("count", "distinct"):
            return int(cells[0] or 0)
        ct = types[col]
        c = self.t.column(col)
        if agg == "avg":
            total, n = cells
            if not n:
                return None
            mean = _X2.divide(_EXACT.create_decimal(str(total)), Decimal(int(n)))
            return _plain(_X2.normalize(mean)) if ct == "decimal" else float(mean)
        x = cells[0]
        if agg == "sum":
            if x is None:
                return "0" if ct == "decimal" else 0
            if ct == "decimal":
                return _plain(Decimal(str(x)))
            return int(x) if ct == "integer" else float(Decimal(str(x)))
        return out_value(x, c)

    def _group(self, q: dict, st: Statement, where: str, base: str, masked: dict, caller_id: str) -> dict:
        t, d = self.t, self.source.dialect
        g = q["group"]
        types = {c.name: c.type for c in t.columns}
        by, values = list(g.get("by", [])), list(g.get("values", []))
        names = by + [v["name"] for v in values]
        items, widths = [], []
        for v in values:
            parts = self._agg_sql(v, types)
            widths.append(len(parts))
            items += parts
        for s in q.get("sort") or []:
            if s["col"] not in names:
                raise ProtocolError("rdp.column.unknown", f"{s['col']} is not in the grouped result", table=t.name, column=s["col"],
                                    expected=names)
        if not by:
            items.append("COUNT(*)")                    # no group of an empty set: a row only when some row matched
        alias = [f"g{i}" for i in range(len(by) + len(items))]
        sel = ", ".join(f"{e} AS {a}" for e, a in zip([d.ident(b) for b in by] + items, alias))
        grouped = f"SELECT {sel} FROM {base} q WHERE {where}" + (f" GROUP BY {', '.join(d.ident(b) for b in by)}" if by else "")
        order = []
        for i, b in enumerate(by):
            order.append(f"CASE WHEN {alias[i]} IS NULL THEN 1 ELSE 0 END ASC")
            order.append(f"{d.numeric(alias[i], types[b]) if types[b] in _NUMERIC else alias[i]} ASC")
        gst = Statement(d)
        gst.params = list(st.params)
        cap = self.lim.groups
        sql = f"SELECT * FROM ({grouped}) g ORDER BY {', '.join(order) or '1'}"
        sql += f" LIMIT {gst.bind(cap + 1)}" if d.paging == "limit" else f" OFFSET 0 ROWS FETCH NEXT {gst.bind(cap + 1)} ROWS ONLY"
        stmts = [(sql, gst.args())]
        if g.get("totals"):
            stmts.append((f"SELECT {', '.join(items[:sum(widths)]) or 'COUNT(*)'} FROM {base} q WHERE {where}", st.args()))
        got = self.source.run(stmts, self.lim.queryMs, t.name, caller_id)
        if len(got[0]) > cap:
            raise L.too_big(t.name, f"more than {cap} groups")
        found = got[0] if by else [r for r in got[0] if int(r[-1] or 0) > 0]

        def row_values(r: tuple, offset: int) -> list:
            out, k = [], offset
            for v, w in zip(values, widths):
                out.append(self._agg_value(v, list(r[k:k + w]), types))
                k += w
            return out
        rows = [[out_value(r[i], t.column(b)) for i, b in enumerate(by)] + row_values(r, len(by)) for r in found]
        for s in reversed(q.get("sort") or []):          # the grouped answer is whole (never paged): ordered as the in-memory host orders it
            i = names.index(s["col"])
            rows.sort(key=lambda r, i=i: (r[i] is None, _number(r[i]) if isinstance(_number(r[i]), Decimal) else str(r[i])),
                      reverse=s.get("dir") == "desc")
        out: dict = {"table": t.name, "columns": names, "values": rows, "total": len(rows)}
        if g.get("totals"):
            out["totals"] = dict(zip([v["name"] for v in values], row_values(got[1][0], 0)))
        return out

    def _distinct(self, q: dict, st: Statement, where: str, base: str, caller_id: str) -> dict:
        t, d = self.t, self.source.dialect
        spec = q["distinct"]
        col = spec["col"]
        c = t.column(col)
        x = col_sql = d.ident(col)
        limit = int(spec.get("limit") or 100)
        if spec.get("search") is not None:
            if c.type != "string":
                x = d.text_form.format(x=x)            # the value's text form, as the in-memory host searches it
            pattern = "%" + d.like_literal(spec["search"].lower()) + "%"
            where = f"{where} AND LOWER({x}) LIKE {st.bind(pattern)} ESCAPE '!'"
        sel = f"{col_sql} AS v" + (", COUNT(*) AS n" if spec.get("counts") else "")
        dst = Statement(d)
        dst.params = list(st.params)
        sql = (f"SELECT * FROM (SELECT {sel} FROM {base} q WHERE {where} GROUP BY {col_sql}) g "
               f"ORDER BY CASE WHEN v IS NULL THEN 1 ELSE 0 END ASC, {d.numeric('v', c.type) if c.type in _NUMERIC else 'v'} ASC")
        sql += f" LIMIT {dst.bind(limit + 1)}" if d.paging == "limit" else f" OFFSET 0 ROWS FETCH NEXT {dst.bind(limit + 1)} ROWS ONLY"
        rows = self.source.run([(sql, dst.args())], self.lim.queryMs, t.name, caller_id)[0]
        out: dict = {"table": t.name, "columns": [col] + (["count"] if spec.get("counts") else []),
                     "values": [[out_value(r[0], c)] + ([int(r[1])] if spec.get("counts") else []) for r in rows[:limit]]}
        if len(rows) > limit:
            out["more"] = True
        return out


# -- the query document, checked as the in-memory host checks it (PROTOCOL 6) ---------------------------------------------------
def check_query(q: Any, sch: dict, name: str, page_rows: int) -> None:
    """Refuses what this table cannot answer, before any read, in the order and with the codes of the in-memory host."""
    if not isinstance(q, dict):
        raise _invalid(name, "the query is a JSON object")
    cols = {c["name"]: c for c in sch["columns"]}
    can = set(sch.get("can", []))

    def column(c: str) -> dict:
        if c not in cols:
            raise ProtocolError("rdp.column.unknown", f"{name} has no column '{c}'", table=name, column=c, expected=list(cols))
        return cols[c]

    def need(op: str) -> None:
        if op not in can:
            raise ProtocolError("rdp.query.unsupported", f"{name} does not declare '{op}'", table=name, operation=op)

    for k in q:
        if k not in _QUERY_FIELDS:
            raise _invalid(name, f"unknown field '{k}' in the query document")
    if q.get("asOf") is not None:
        need("asof" if isinstance(q["asOf"], str) else "snapshot")
    if q.get("frame") is not None:
        need("frame")
    for c in q.get("columns") or []:
        column(c)
    graph_query.validate(q, sch, name, page_rows, column)
    if q.get("filter"):
        for c in _refs(q["filter"]):
            if column(c).get("masked"):
                raise ProtocolError("rdp.forbidden", f"{c} is masked and cannot be filtered", table=name, column=c)
        need("filter")
    if q.get("sort"):
        need("sort")
    if q.get("offset"):
        need("offset")
    g = q.get("group")
    if g:
        need("group")
        for c in g.get("by", []) + [v["col"] for v in g.get("values", []) if v.get("col")]:
            if column(c).get("masked"):
                raise ProtocolError("rdp.forbidden", f"{c} is masked and cannot be grouped", table=name, column=c)
    elif not q.get("distinct"):
        for s in q.get("sort") or []:
            if column(s["col"]).get("masked"):
                raise ProtocolError("rdp.forbidden", f"{s['col']} is masked and cannot be sorted", table=name, column=s["col"])


# -- the draft of a declaration from the catalogue (data introspect) --------------------------------------------------------------
_SQLITE_AFFINITY = (("INT", "integer"), ("BOOL", "boolean"), ("DEC", "decimal"), ("NUMERIC", "decimal"), ("REAL", "number"),
                    ("FLOA", "number"), ("DOUB", "number"), ("TIMESTAMP", "timestamp"), ("DATETIME", "timestamp"), ("DATE", "date"),
                    ("TIME", "time"))


def _type_of(desc: tuple, module: Any, declared: str = "") -> dict:
    if declared:
        up = declared.upper()
        for word, t in _SQLITE_AFFINITY:
            if word in up:
                out: dict = {"type": t}
                if t == "decimal" and "," in up:
                    try:
                        out["scale"] = int(up.split(",")[1].strip(" )"))
                    except ValueError:
                        pass
                return out
        return {"type": "string"}
    code = desc[1] if len(desc) > 1 else None
    scale = desc[5] if len(desc) > 5 else None

    def is_(kind: str) -> bool:
        obj = getattr(module, kind, None)
        try:
            return obj is not None and code == obj
        except Exception:  # noqa: BLE001
            return False
    if code in (int,):
        return {"type": "integer"}
    if code in (float,):
        return {"type": "number"}
    if code in (Decimal,) or is_("NUMBER"):
        if scale and int(scale) > 0:
            return {"type": "decimal", "scale": int(scale)}
        return {"type": "integer"} if scale == 0 else {"type": "decimal"}
    if code in (datetime.datetime,) or is_("DATETIME"):
        return {"type": "timestamp"}
    if code in (datetime.date,):
        return {"type": "date"}
    if code in (bool,):
        return {"type": "boolean"}
    return {"type": "string"}


def introspect(source: SqlSource, tables: list[str]) -> list[dict]:
    """``[{table, columns: [{name, type, scale?}]}]`` from the driver's description of each table (zero rows read). With no table
    named, a SQLite source lists its catalogue's tables and views."""
    if source.off:
        raise ValueError(source.off)
    d = source.dialect
    if not tables:
        if not d.sqlite:
            raise ValueError("name the tables (--table): only a SQLite catalogue is listed without names")
        got = source.run([("SELECT name FROM sqlite_master WHERE type IN ('table', 'view') AND name NOT LIKE 'sqlite!_%' ESCAPE '!' "
                           "ORDER BY name", ())], L.QUERY_MS, "catalogue")[0]
        tables = [r[0] for r in got]
    out = []
    for name in tables:
        desc = source.describe(d.ident(name))
        declared = {}
        if d.sqlite:
            info = source.run([(f"SELECT name, type FROM pragma_table_info({Statement(d).bind(name)})", (name,))], L.QUERY_MS, name)[0]
            declared = {r[0]: str(r[1] or "") for r in info}
        out.append({"table": name, "columns": [{"name": str(c[0]), **_type_of(c, source.module, declared.get(str(c[0]), ""))}
                                               for c in desc]})
    return out
