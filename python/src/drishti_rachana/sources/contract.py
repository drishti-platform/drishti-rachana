# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The declaration file of the Kit's data sources, ``kalpana-data.yaml`` (docs/KALPANA_FIRST_HOUR.md): what it may say, read and checked
once at start. It holds names and shapes only, never rows, and never a secret (only the NAMES of environment variables).

    sources:
      ledger:  { kind: sql,  driver: sqlite3, database: /srv/app/ledger.db, auth: { mode: service, account: app_reader } }
      pricing: { kind: rest, base-url: https://pricing.example.com/api, timeout-ms: 1500, auth: { mode: caller, forward: [Authorization] } }
    tables:
      positions:
        source: ledger
        table: POSITIONS            # or select: "SELECT ... FROM ..."
        key: [POSITION_ID]
        row-rule: { op: in, args: [ { col: DESK }, { caller: desks } ] }     # or  everyone: true
        columns: [ { name: DESK, type: string }, { name: CLIENT_NAME, type: string, mask: pii } ]

A problem in the file as a whole (bad YAML, an unknown key, a secret written as a value) stops the start with words; a problem of one
table (its source off, its shape not matching the database) turns only that table off, with the reason in words."""
from __future__ import annotations

import json
import re
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any, Optional, Union

from ..protocol import COLUMN_TYPES

#: K3 (owner decision): a table read with a service account must carry a row rule or the explicit ``everyone: true``; without
#: either it does not load (fail closed). One switch, so a different answer is a one-line change.
SERVICE_TABLE_NEEDS_RULE = True

NAME = re.compile(r"^[A-Za-z0-9_][A-Za-z0-9_.-]{0,127}$")          # a table name of the protocol (PROTOCOL 2)
IDENT = re.compile(r"^[A-Za-z_][A-Za-z0-9_$#]{0,127}$")             # a database identifier (column, table, schema)
ENV = re.compile(r"^[A-Za-z_][A-Za-z0-9_]{0,127}$")
REASON = re.compile(r"^[A-Za-z0-9_-]{1,64}$")
HEADER = re.compile(r"^[A-Za-z0-9-]{1,64}$")
SECRET_WORDS = ("password", "passwd", "secret", "token", "apikey", "api-key", "api_key", "credential")

SOURCE_KEYS = {
    "sql": {"kind", "driver", "database", "connect", "password-env", "preset", "read-only-sql", "session-user-sql", "auth", "limits", "title"},
    "rest": {"kind", "base-url", "timeout-ms", "tls", "proxy", "headers", "token-env", "auth", "cache-seconds", "limits", "title"},
}
TABLE_KEYS = {"source", "table", "select", "get", "rows-at", "next-at", "params", "key", "title", "in_words", "in-words", "row-rule",
              "everyone", "columns", "limits", "distinct"}
COLUMN_KEYS = {"name", "type", "label", "unit", "scale", "fmt", "grain", "nullable", "hint", "mask", "ref"}


class DeclarationError(ValueError):
    """The file cannot be used at all (the host does not start with it)."""


@dataclass
class Column:
    """A declared column; extra holds what the schema shows beside name and type."""
    name: str
    type: str
    mask: Optional[str] = None          # the reason word when the column is masked (PROTOCOL 3.2, 11)
    extra: dict = field(default_factory=dict)     # label, unit, scale, fmt, grain, nullable, hint, ref: passed to the schema as written

    def schema(self) -> dict:
        """The column as the protocol schema shows it."""
        return {"name": self.name, "type": self.type, **self.extra}


@dataclass
class Source:
    """A declared data source: an SQL database or a REST service."""
    name: str
    kind: str                          # sql | rest
    spec: dict
    auth_mode: str = "service"         # service | caller
    account: str = ""                  # the service account's name, for the audit line (never a secret)


@dataclass
class Table:
    """A declared table of a source, with its columns, key and rules."""
    name: str
    source: str
    columns: list[Column]
    key: list[str] = field(default_factory=list)
    title: str = ""
    in_words: str = ""
    table: str = ""                    # sql: the table (schema.table)
    select: str = ""                   # sql: an author-written SELECT, wrapped as a sub-query, never edited
    get: str = ""                      # rest: the path under base-url
    rows_at: str = ""                  # rest: where the rows are in the answer (dotted)
    next_at: str = ""                  # rest: where the next page's address is in the answer (dotted), same origin only
    params: dict = field(default_factory=dict)     # rest: {COLUMN: query parameter}: an equality on the column becomes the parameter
    row_rule: Optional[dict] = None
    everyone: bool = False
    limits: dict = field(default_factory=dict)
    distinct: bool = False

    def column(self, name: str) -> Optional[Column]:
        """The declared column of this name, or None."""
        return next((c for c in self.columns if c.name == name), None)


@dataclass
class Declaration:
    """Everything a declaration file declares: sources, tables and the words of each masking reason."""
    sources: dict[str, Source]
    tables: dict[str, Table]
    masks: dict[str, str]              # reason word -> words for people (the base document's maskReasons)
    unmask_claim: str = "unmask"       # the caller claim listing the reasons this caller may see through
    path: str = ""


SECRET_KEYS = ("authorization", "proxy-authorization", "cookie", "set-cookie", "pwd")     # whole names (a table may be "authorizations")
ADDRESS_KEYS = ("proxy", "base-url", "dsn", "database", "conninfo", "connection_string", "url")
DSN_PASSWORD = re.compile(r"(?i)\b(password|pwd)\s*=|^[^/@\s:]+/[^@\s]+@")               # key=value forms, and user/password@host


def _holds_password(key: str, value: str) -> bool:
    """Whether an address or connect string carries its credentials."""
    authority = value.split("://", 1)[-1].split("/", 1)[0] if "://" in value or key == "proxy" else ""
    if "@" in authority:
        return key in ("proxy", "base-url") or ":" in authority.rsplit("@", 1)[0]
    if key == "proxy" and "://" not in value and "@" in value:
        return True
    return key not in ("proxy", "base-url") and bool(DSN_PASSWORD.search(value))


def _secretless(where: str, d: dict) -> None:
    """No secret value in the file: a key that names a secret is refused unless it names an environment variable (``-env``), and so is
    an address or connect string that carries credentials. The message never repeats the value."""
    for k, v in d.items():
        low = str(k).lower()
        if low in ADDRESS_KEYS and isinstance(v, str) and _holds_password(low, v):
            raise DeclarationError(f"{where}: '{k}' carries a password or user information; give the password by password-env "
                                   "(a REST service: token-env)")
        if (low in SECRET_KEYS and not isinstance(v, dict)) or any(w in low for w in SECRET_WORDS) and not low.endswith("-env"):
            raise DeclarationError(f"{where}: '{k}' looks like a secret; write the NAME of an environment variable instead ({k}-env)")
        if isinstance(v, dict):
            _secretless(f"{where}.{k}", v)


def _keys(where: str, d: Any, allowed: set) -> dict:
    if not isinstance(d, dict):
        raise DeclarationError(f"{where}: a mapping is expected")
    unknown = sorted(set(d) - allowed)
    if unknown:
        raise DeclarationError(f"{where}: unknown setting {', '.join(unknown)} (known: {', '.join(sorted(allowed))})")
    return d


def check_select(text: str) -> str:
    """An author-written ``select:``: one statement that begins with SELECT or WITH and holds no ``;`` (comments refused too, so the
    one statement cannot hide another)."""
    t = str(text).strip()
    if not t:
        raise ValueError("select is empty")
    if ";" in t:
        raise ValueError("select holds ';': one statement only")
    if "--" in t or "/*" in t:
        raise ValueError("select holds a comment: write it without")
    first = t.split(None, 1)[0].upper()
    if first not in ("SELECT", "WITH"):
        raise ValueError(f"select begins with {first}: only SELECT or WITH")
    for word in ("INSERT", "UPDATE", "DELETE", "MERGE", "DROP", "ALTER", "CREATE", "TRUNCATE", "GRANT", "REVOKE", "EXEC", "EXECUTE", "CALL",
                 "INTO", "ATTACH", "PRAGMA", "COPY", "LOCK"):
        if re.search(rf"\b{word}\b", t, re.IGNORECASE):
            raise ValueError(f"select holds {word}: read only")
    return t


def check_ident(text: str, what: str) -> list[str]:
    """The parts of a plain (optionally schema-qualified) name; raises ValueError for anything that could carry SQL."""
    parts = str(text).split(".")
    if not 1 <= len(parts) <= 3 or not all(IDENT.match(p) for p in parts):
        raise ValueError(f"{what} '{text}' is not a plain name (letters, digits, _, $, #; schema.table allowed)")
    return parts


def _filter_nodes(node: Any, where: str, depth: int = 0) -> None:
    """A row rule is a filter tree (PROTOCOL 7) whose leaves may also be ``{caller: <claim>}``."""
    from ..server import _OPS
    if depth > 32 or not isinstance(node, dict):
        raise DeclarationError(f"{where}: a filter tree of mappings, at most 32 deep")
    if "caller" in node:
        if set(node) != {"caller"} or not ENV.match(str(node["caller"])):
            raise DeclarationError(f"{where}: {{caller: <claim name>}}")
        if str(node["caller"]).lower() == "headers":
            raise DeclarationError(f"{where}: 'headers' is a reserved claim name (the request's headers), not a claim of a person")
        return
    if "op" in node and node["op"] not in _OPS:
        raise DeclarationError(f"{where}: the operation '{node['op']}' is not in the filter language")
    for n in node.get("args", []) + node.get("list", []):
        _filter_nodes(n, where, depth + 1)


def _refs(node: dict) -> list[str]:
    out = [node["col"]] if "col" in node else []
    for n in node.get("args", []) + node.get("list", []):
        out += _refs(n)
    return out


def read_file(path: Union[str, Path]) -> dict:
    """A YAML or JSON declaration file as a dict."""
    p = Path(path)
    text = p.read_text(encoding="utf-8")
    if p.suffix.lower() == ".json":
        return json.loads(text)
    try:
        import yaml
    except ImportError as e:   # pragma: no cover - the Kit installs pyyaml
        raise DeclarationError(f"{p.name}: reading YAML needs pyyaml (or write the file as JSON)") from e
    try:
        doc = yaml.safe_load(text)
    except yaml.YAMLError as e:
        raise DeclarationError(f"{p.name}: not valid YAML ({str(e).splitlines()[0]})") from None
    return doc or {}


def parse(doc: Union[dict, str, Path]) -> Declaration:
    """The declaration from a mapping or a file; raises :class:`DeclarationError` for a file that cannot be used."""
    path = ""
    if not isinstance(doc, dict):
        path = str(doc)
        doc = read_file(doc)
    _keys("kalpana-data", doc, {"sources", "tables", "masks", "unmask-claim"})
    _secretless("kalpana-data", doc)
    masks = {}
    for word, words in (doc.get("masks") or {}).items():
        if not REASON.match(str(word)):
            raise DeclarationError(f"masks: '{word}' is not a reason word (letters, digits, - and _)")
        masks[str(word)] = str(words)
    sources: dict[str, Source] = {}
    for name, s in (doc.get("sources") or {}).items():
        where = f"sources.{name}"
        if not NAME.match(str(name)):
            raise DeclarationError(f"{where}: a name of letters, digits, _, - and .")
        kind = (s or {}).get("kind") if isinstance(s, dict) else None
        if kind not in SOURCE_KEYS:
            raise DeclarationError(f"{where}: kind is sql or rest")
        _keys(where, s, SOURCE_KEYS[kind])
        auth = _keys(f"{where}.auth", s.get("auth") or {}, {"mode", "account", "forward", "claim"})
        mode = auth.get("mode", "service")
        if mode not in ("service", "caller"):
            raise DeclarationError(f"{where}.auth.mode is service or caller")
        for k in ("password-env", "token-env"):
            if k in s and not ENV.match(str(s[k])):
                raise DeclarationError(f"{where}.{k}: the name of an environment variable")
        if kind == "sql":
            if not s.get("driver") or not re.match(r"^[A-Za-z_][A-Za-z0-9_.]*$", str(s["driver"])):
                raise DeclarationError(f"{where}: driver names the DB-API module (sqlite3, oracledb, psycopg, ...)")
            if mode == "caller" and not s.get("session-user-sql"):
                raise DeclarationError(f"{where}: auth mode caller needs session-user-sql (the statement that makes the database apply the "
                                       "person's rights; {caller} is where the caller's id is bound)")
            if s.get("session-user-sql") and str(s["session-user-sql"]).count("{caller}") != 1:
                raise DeclarationError(f"{where}.session-user-sql holds {{caller}} exactly once (it is bound, never pasted)")
        else:
            if not str(s.get("base-url", "")).startswith(("https://", "http://")):
                raise DeclarationError(f"{where}: base-url is an http(s) address")
            for h in auth.get("forward") or []:
                if not HEADER.match(str(h)):
                    raise DeclarationError(f"{where}.auth.forward: '{h}' is not a header name")
            if mode == "caller" and not auth.get("forward"):
                raise DeclarationError(f"{where}: auth mode caller needs forward: [the request headers that carry the person's token]")
        sources[str(name)] = Source(str(name), kind, dict(s), mode, str(auth.get("account", "")))
    tables: dict[str, Table] = {}
    for name, t in (doc.get("tables") or {}).items():
        where = f"tables.{name}"
        if not NAME.match(str(name)):
            raise DeclarationError(f"{where}: a table name of letters, digits, _, - and . (PROTOCOL 2)")
        _keys(where, t, TABLE_KEYS)
        src = sources.get(str(t.get("source", "")))
        if src is None:
            raise DeclarationError(f"{where}: source '{t.get('source', '')}' is not declared under sources")
        cols = []
        for i, c in enumerate(t.get("columns") or []):
            _keys(f"{where}.columns[{i}]", c, COLUMN_KEYS)
            if not IDENT.match(str(c.get("name", ""))):
                raise DeclarationError(f"{where}.columns[{i}]: name is a plain name (letters, digits, _, $, #)")
            if c.get("type") not in COLUMN_TYPES or c.get("type") in ("list", "object"):
                raise DeclarationError(f"{where}.{c.get('name')}: type is one of string, integer, decimal, number, boolean, date, timestamp, time")
            if c.get("mask") is not None and not REASON.match(str(c["mask"])):
                raise DeclarationError(f"{where}.{c['name']}: mask is a reason word (letters, digits, - and _)")
            extra = {k: c[k] for k in ("label", "unit", "scale", "fmt", "grain", "nullable", "hint", "ref") if k in c}
            cols.append(Column(str(c["name"]), str(c["type"]), str(c["mask"]) if c.get("mask") is not None else None, extra))
        if not cols:
            raise DeclarationError(f"{where}: declare its columns (only declared columns are ever read)")
        names = [c.name for c in cols]
        if len(set(names)) != len(names):
            raise DeclarationError(f"{where}: a column is declared twice")
        key = [str(k) for k in (t.get("key") or [])]
        for k in key:
            if k not in names:
                raise DeclarationError(f"{where}: key column {k} is not declared")
        tab = Table(str(name), src.name, cols, key, str(t.get("title", "")), str(t.get("in_words", t.get("in-words", ""))),
                    limits=dict(t.get("limits") or {}), distinct=bool(t.get("distinct", False)), everyone=t.get("everyone") is True)
        if src.kind == "sql":
            given = [k for k in ("table", "select") if t.get(k)]
            if len(given) != 1 or t.get("get"):
                raise DeclarationError(f"{where}: a sql table gives exactly one of table or select")
            try:
                if t.get("table"):
                    check_ident(t["table"], "table")
                    tab.table = str(t["table"])
                else:
                    tab.select = check_select(t["select"])
            except ValueError as e:
                raise DeclarationError(f"{where}: {e}") from None
        else:
            if not str(t.get("get", "")).startswith("/") or t.get("table") or t.get("select") or "://" in str(t.get("get")):
                raise DeclarationError(f"{where}: a rest table gives get: /path under the source's base-url")
            tab.get, tab.rows_at, tab.next_at = str(t["get"]), str(t.get("rows-at", "")), str(t.get("next-at", ""))
            tab.params = {str(k): str(v) for k, v in (t.get("params") or {}).items()}
            for k in tab.params:
                if k not in names:
                    raise DeclarationError(f"{where}.params: column {k} is not declared")
        if t.get("row-rule") is not None:
            _filter_nodes(t["row-rule"], f"{where}.row-rule")
            for c in _refs(t["row-rule"]):
                if c not in names:
                    raise DeclarationError(f"{where}.row-rule: column {c} is not declared")
            tab.row_rule = t["row-rule"]
        if tab.row_rule is not None and tab.everyone:
            raise DeclarationError(f"{where}: give row-rule or everyone: true, not both")
        tables[str(name)] = tab
    unmask = str(doc.get("unmask-claim", "unmask"))
    if unmask.lower() == "headers":
        raise DeclarationError("unmask-claim: 'headers' is a reserved claim name (the request's headers)")
    return Declaration(sources, tables, masks, unmask, path)


def service_rule_problem(t: Table, src: Source) -> Optional[str]:
    """Why a service-account table does not load (K3), or None."""
    if SERVICE_TABLE_NEEDS_RULE and src.auth_mode == "service" and t.row_rule is None and not t.everyone:
        return ("read with the service account but declares no row-rule: give a row-rule over the caller's claims, or everyone: true "
                "when every signed-in person may read every row")
    return None
