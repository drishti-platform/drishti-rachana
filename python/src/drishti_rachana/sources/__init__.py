# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Reference data sources for a Kit host: SQL (any DB-API 2.0 driver) and REST (JSON over GET) tables served through the Data Protocol by
:class:`~drishti_rachana.server.DataHost`, declared in ONE file (``kalpana-data.yaml``) that also tells the model each table's shape.

    from drishti_rachana.server import DataHost
    from drishti_rachana import sources

    host = DataHost("/rdp/data")
    found = sources.load("kalpana-data.yaml", audit=my_log)      # reads the file, checks every table's live shape (zero rows read)
    found.install(host)                                           # the tables that are on; the others are listed with the reason
    host.set_caller(lambda headers: my_sign_in(headers))          # whose rights a read runs with (or pass caller= to handle)

Read only in five layers, the reader's own rights by default, limits that refuse rather than cut, one audit line per read that never
holds a cell value. Guide: docs/KALPANA_FIRST_HOUR.md."""
from __future__ import annotations

import json
import logging
import os
import time
from pathlib import Path
from typing import Any, Callable, Optional, Union

from ..protocol import ProtocolError
from . import limits as L
from . import rights
from .contract import Declaration, DeclarationError, parse, service_rule_problem
from .rest import RestSource, RestTable
from .sql import SqlSource, SqlTable, check_query, out_value

__all__ = ["load", "Sources", "Reader", "DeclarationError"]
log = logging.getLogger("drishti_rachana.sources")
DEFAULT_MASK_WORDS = "not shown to this reader"


class Reader:
    """What :class:`DataHost` holds for a declared table: ``schema(caller)`` and ``page(query, caller)``. A SQL table answers a whole
    page (everything pushed down); a REST table answers its rows, which the host's evaluator pages, filters and groups."""

    def __init__(self, sources: "Sources", impl: Union[SqlTable, RestTable]) -> None:
        self.sources, self.impl, self.t = sources, impl, impl.t
        self.src = sources.decl.sources[self.t.source]

    @property
    def name(self) -> str:
        """The table's name."""
        return self.t.name

    def schema(self, caller: Any = None) -> dict:
        """The table's schema as this caller sees it, masked columns marked."""
        masked = rights.masked_for(self.sources.decl, self.t, caller)
        cols = []
        for c in self.t.columns:
            d = c.schema()
            if c.name in masked:
                d.update(masked=True, maskReason=masked[c.name])
            cols.append(d)
        doc: dict = {"name": self.t.name, "columns": cols, "can": self.impl.can(), "limits": self.impl.lim.report(self.impl.kind)}
        if self.t.title:
            doc["title"] = self.t.title
        if self.t.key:
            doc["key"] = list(self.t.key)
        return doc

    def page(self, q: dict, caller: Any = None) -> Any:
        """One page of rows for this caller: rights applied, limits enforced, the read logged."""
        started = time.monotonic()
        who = rights.caller_id(caller)
        code, count = "ok", None
        try:
            rights.require_caller(self.t, self.src.auth_mode, caller)
            self.sources.rate.take(who or "-")
            masked = rights.masked_for(self.sources.decl, self.t, caller)
            check_query(q, self.schema(caller), self.t.name, self.impl.lim.pageRows)
            if isinstance(self.impl, SqlTable):
                flt = rights.with_rule(q.get("filter"), self.t, caller)
                page = self.impl.read(q, caller, masked, flt, who)
                count = len(page.get("values") or page.get("rows") or [])
                return page
            forward = rights.forwarded(self.src.spec.get("auth", {}).get("forward") or [], caller) if self.src.auth_mode == "caller" else {}
            rows = self.impl.fetch(q, forward, who)
            if self.t.row_rule is not None:
                from ..server import _eval
                rule = rights.bind_rule(self.t.row_rule, caller)
                types = {c.name: c.type for c in self.t.columns}
                rows = [r for r in rows if _eval(rule, r, types)]
            by_name = {c.name: c for c in self.t.columns}
            for r in rows:
                for n, v in r.items():
                    r[n] = rights.mask_token(masked[n]) if n in masked else out_value(v, by_name[n])
            count = len(rows)
            return rows
        except ProtocolError as e:
            code = e.code
            raise
        except Exception as e:  # noqa: BLE001 - never a stack trace with values to the reader
            code = "rdp.internal"
            log.info("table %s: read failed (%s)", self.t.name, type(e).__name__)
            raise ProtocolError("rdp.internal", f"{self.t.name}: the read failed ({type(e).__name__})", table=self.t.name) from None
        finally:
            self.sources.audit_read(self, q if isinstance(q, dict) else {}, who, count, code, started)


class Sources:
    """The declared sources and tables of one file, with each table on (a :class:`Reader`) or off (the reason in words)."""

    def __init__(self, decl: Declaration, audit: Optional[Callable[[dict], None]] = None, env: Optional[dict] = None,
                 check_shapes: bool = True) -> None:
        self.decl, self.audit = decl, audit
        self.rate = L.Rate()
        self.engines: dict[str, Union[SqlSource, RestSource]] = {}
        self.readers: dict[str, Reader] = {}
        self.off: dict[str, str] = {}
        for name, s in decl.sources.items():
            folder = Path(decl.path).resolve().parent if decl.path else None
            self.engines[name] = SqlSource(s, env, folder) if s.kind == "sql" else RestSource(s, env)
        for name, t in decl.tables.items():
            src, eng = decl.sources[t.source], self.engines[t.source]
            try:
                lim = L.TableLimits.of(t.limits, (src.spec.get("limits") or {}))
            except (TypeError, ValueError) as e:
                self.off[name] = f"limits: {e}"
                continue
            impl: Union[SqlTable, RestTable] = SqlTable(decl, t, eng, lim) if src.kind == "sql" else RestTable(decl, t, eng, lim)
            why = eng.off or service_rule_problem(t, src) or (impl.check_shape() if check_shapes else None)
            if why:
                self.off[name] = why
                log.info("table %s is off: %s", name, why)
                continue
            self.readers[name] = Reader(self, impl)

    def mask_reasons(self) -> dict[str, str]:
        """The words shown for each reason a column is masked."""
        words = {}
        for t in self.decl.tables.values():
            for c in t.columns:
                if c.mask:
                    words[c.mask] = self.decl.masks.get(c.mask, DEFAULT_MASK_WORDS)
        return words

    def install(self, host: Any) -> list[str]:
        """Adds every table that is on to a :class:`DataHost` (its reason words to the host's ``maskReasons``); returns their names."""
        host.mask_reasons.update(self.mask_reasons())
        for name, r in self.readers.items():
            host.add_table(name, r, list(r.t.key) or None, r.t.title or None)
        return list(self.readers)

    def describe(self) -> list[dict]:
        """What the model is told: names, types, units, words, key, what each table can do and its limits. Never a row, a sample,
        a distinct value or a count of a filtered set."""
        out = []
        for name, r in self.readers.items():
            sch = r.schema(None)
            cols = []
            for c in r.t.columns:
                d = {k: v for k, v in c.schema().items() if k in ("name", "type", "unit", "scale", "label", "fmt", "grain", "ref", "hint")}
                if c.mask:
                    d["masked"] = True
                cols.append(d)
            entry = {"name": name, "title": r.t.title or name, "in-words": r.t.in_words, "columns": cols, "can": sch["can"],
                     "limits": sch["limits"]}
            if r.t.key:
                entry["key"] = list(r.t.key)
            out.append(entry)
        return out

    def audit_read(self, r: Reader, q: dict, who: str, count: Optional[int], code: str, started: float) -> None:
        """One line per read: time, caller, source, table, columns, the filter's SHAPE (no literal), rows, milliseconds, auth mode,
        service account, result code. Never a cell value. With no ``audit`` hook (or one that fails) the line goes to the log."""
        known = frozenset(c.name for c in r.t.columns)
        asked = q.get("columns") if isinstance(q.get("columns"), list) else None
        try:
            shape = rights.rule_shape(q.get("filter"), known)
        except Exception:  # noqa: BLE001 - a malformed filter never costs the audit line
            shape = "?"
        line = {"kind": "read", "at": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()), "caller": who or "-", "source": r.src.name, "table": r.t.name,
                "columns": ([c if isinstance(c, str) and c in known else "?" for c in asked[:256]] if asked
                            else sorted(known, key=[c.name for c in r.t.columns].index)),
                "filter": shape,
                "group": bool(q.get("group")), "rows": count, "ms": int((time.monotonic() - started) * 1000), "auth": r.src.auth_mode,
                "account": r.src.account if r.src.auth_mode == "service" else "", "result": code}
        if self.audit is None:
            log.info("read %s", json.dumps(line, sort_keys=True))
            return
        try:
            self.audit(line)
        except Exception:  # noqa: BLE001 - the log never breaks a read
            log.warning("audit hook failed; read %s", json.dumps(line, sort_keys=True))

    def close(self) -> None:
        """Closes the connection pools."""
        for e in self.engines.values():
            if isinstance(e, SqlSource):
                e.close()


def load(path_or_doc: Any, audit: Optional[Callable[[dict], None]] = None, env: Optional[dict] = None, check_shapes: bool = True) -> Sources:
    """Reads and checks the declaration (raises :class:`DeclarationError` for a file that cannot be used) and turns each table on or off."""
    return Sources(parse(path_or_doc), audit, env if env is not None else dict(os.environ), check_shapes)
