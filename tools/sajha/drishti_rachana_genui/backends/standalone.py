# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The standalone backend: today's code of the five tools, moved here unchanged in behaviour. Fragments from the Rachana libraries on
disk, the kit's checker (rules + the compiler on V8), rows fetched by the kit from an allow-listed data tool (or a Data Protocol
host), boards on the kit's own board server. describe_data answers the tables the application registered (register_table) and those of
the data_sources file (sources.py), which are registered the same way."""
from __future__ import annotations

import json
from typing import Any, Dict

from .. import audit, boards, catalogue, checker, links, rows, streams
from ..settings import settings
from .standalone_apps import StandaloneApps
from .standalone_build import StandaloneBuild

_TABLES: Dict[str, Dict[str, Any]] = {}


def register_table(name: str, columns: list, in_words: str = "", title: str = "", source: Any = None, ref: Any = None) -> None:
    """Declare a table's shape for describe_data: columns are {name, type, ...} dicts (names and types, never rows). A column that
    holds ids of a kind carries ``ref: {kind, id?}`` (in its dict, or ``ref={"COLUMN": {kind, id?}}`` here): the one fact the data
    host states and describe_data repeats; the kind is the host's, never the model's. Which kinds open where: links.register_link."""
    cols = [dict(c) for c in columns]
    for c in cols:
        if c.get("ref") is not None:
            c["ref"] = links.check_ref(c["ref"], cols)
    for cname, r in (ref or {}).items():
        col = next((c for c in cols if c["name"] == cname), None)
        if col is None:
            raise ValueError(f"table '{name}' has no column '{cname}' for a ref")
        col["ref"] = links.check_ref(r, cols)
    _TABLES[name] = {"name": name, "title": title or name, "in-words": in_words, "columns": cols,
                     "source": source if source is not None else {"table": name}}


def unregister_table(name: str) -> None:
    """Removes a registered table."""
    _TABLES.pop(name, None)


class StandaloneBackend(StandaloneApps, StandaloneBuild):
    """Answers the tools from the kit's own libraries, checker and board server."""
    name = "standalone"

    def search(self, arguments):
        s = settings()
        cat = catalogue.load(s.libraries)
        limit = min(int(arguments.get("limit") or s.search_limit), 25)
        results = cat.search(arguments.get("query", ""), tables=arguments.get("tables") or None,
                             category=arguments.get("category", ""), library=arguments.get("library", ""), limit=limit,
                             allowed=s.allowed_libraries, kind=arguments.get("kind", ""))
        audit.event("search", query=arguments.get("query", ""), tables=sorted((arguments.get("tables") or {}).keys()),
                    results=[r["id"] for r in results])
        return {"results": results, "count": len(results),
                "categories": sorted({e.doc.get("category", "") for e in cat.entries.values()} - {""}),
                "hint": "get_fragment gives a fragment's whole interface; compose a Sutra with the 'use' of each result; then "
                        "check_sutra"}

    def get(self, arguments):
        s = settings()
        cat = catalogue.load(s.libraries)
        ref = str(arguments["id"])
        e = cat.find(ref)
        if e is None or (s.allowed_libraries and e.library not in s.allowed_libraries):
            return {"found": False, "id": ref, "nearest": cat.nearest(ref)}
        files = cat.libraries[e.library]["files"]
        out = {"found": True, **e.full_json(), "use": cat.use_of(e, cat.fit(e, arguments["tables"]) if arguments.get("tables") else None),
               "libraries_line": f"{e.library}@{e.major}"}
        if arguments.get("include_source", True):
            out["source"] = files.get(e.file, "")
        example = files.get(f"examples/{e.name}.sutra.yaml")
        if example and arguments.get("include_example", True):
            out["example_sutra"] = example
        audit.event("get", fragment=e.id)
        return out

    def describe(self, arguments):
        from .. import sources
        sources.ensure()                       # the tables of data_sources (kalpana-data.yaml), once
        s = settings()
        table, query = arguments.get("table", ""), str(arguments.get("query", "")).lower().split()
        limit = min(int(arguments.get("limit") or 20), 50)
        out = []
        for name, t in sorted(_TABLES.items()):
            t = {**t, "source-kind": "live-table" if t.get("live") else "snapshot"}
            text = " ".join([name, t.get("title", ""), t.get("in-words", "")] + [c["name"] for c in t["columns"]]).lower()
            if (table and name != table) or (query and not all(w in text for w in query)):
                continue
            out.append(dict(t))
        out = streams.order(streams.describe_feeds(arguments.get("query", ""), table) + out)       # a stream feed first, then live tables, then snapshots
        audit.event("describe", query=arguments.get("query", ""), table=table, tables=[t["name"] for t in out[:limit]])
        return {"tables": out[:limit], "more": len(out) > limit}

    def links(self, arguments=None):
        """The link map, the same document the board server serves at GET /links (one function: links.document)."""
        doc = links.document(settings().public_url)
        audit.event("links", kinds=sorted(doc["kinds"]))
        return doc

    def describe_table(self, arguments):
        """One table's columns, and for a table of the caller's board its profile: row count, distinct and empty counts per column. Counts
        only: no value of a row is answered."""
        name, board = str(arguments["table"]), arguments.get("board")
        data: Dict[str, Any] = {}
        if board:
            b, refused = self._own_board(board)
            if refused:
                return {"found": False, **refused}
            data = b.tables.get(name) or {}
        known = next((t for t in self.describe({"table": name, "limit": 50})["tables"] if t["name"] == name), None)
        rows = data.get("rows")
        if known is None and rows is None:
            return {"found": False, "name": name, "tables": sorted(set(_TABLES) | set(b.tables if board else ()))}
        entry = dict(known or {"name": name, **checker.describe_tables({name: data})[name]})
        columns = [dict(c) for c in entry["columns"]]
        out = {**entry, "found": True, "columns": columns}
        if rows is not None:
            out["rows"] = len(rows)
            for c in columns:
                values = [r.get(c["name"]) for r in rows]
                present = [v for v in values if v is not None and v != ""]
                c["empty"] = len(values) - len(present)
                c["distinct"] = len({json.dumps(v, sort_keys=True, default=str) for v in present})
        audit.event("describe_table", table=name, board=board or "")
        return out

    def _own_board(self, board_id):
        """(board, None) for the caller's own board; (None, {"error": ...}) for one that is unknown, expired or someone else's."""
        b = boards.STORE.get(board_id)
        if b is None or b.owner != audit.caller():               # the same words: a caller learns nothing about another's board
            return None, {"error": {"code": "RGK-172", "message": f"no board '{board_id}' (it may have expired)"}}
        return b, None

    def update(self, arguments):
        """A published board changed under its own link: a new Sutra, editing operations on its Sutra, new table sources or a new title.
        The result is checked like any publish; a refusal changes nothing."""
        b, refused = self._own_board(arguments["board"])
        if refused:
            return {"updated": False, **refused}
        ops = arguments.get("operations")
        if ("sutra" in arguments and ops) or not any(arguments.get(k) for k in ("sutra", "operations", "tables", "title")):
            return {"updated": False, "error": {"code": "RGK-175", "message": "give sutra or operations (not both), or new tables or a title"}}
        if b.streaming:
            return {"updated": False, "error": {"code": "RGK-172", "message": "the board is being streamed: end_ui first"}}
        sutra = arguments.get("sutra") or b.sutra
        for n, op in enumerate(ops or [], 1):
            done = checker.edit(sutra, op)
            if "text" not in done:
                return {"updated": False, "problems": done.get("problems", []), "error": {"code": "RGK-176", "message":
                        f"operation {n} was refused: nothing changed"}}
            sutra = done["text"]
        tables, protocol = b.tables, b.protocol
        if arguments.get("tables"):
            from .. import sources
            sources.ensure()
            try:
                tables, protocol = rows.resolve_all(arguments["tables"])
            except rows.SourceError as e:
                return {"updated": False, "error": {"code": e.code, "message": str(e), "table": e.table}}
        cat = catalogue.load(settings().libraries)
        verdict = checker.check(sutra, checker.offered_tables(tables) or None, cat, count=False)
        if not verdict["ok"]:
            return {"updated": False, "sutra": sutra, "problems": verdict["problems"], "summary": verdict["summary"],
                    "error": {"code": "RGK-171", "message": "the Sutra does not fit: the board is unchanged"}}
        url = boards.ensure_server(lambda: catalogue.load(settings().libraries))
        b = boards.STORE.publish(sutra, tables, protocol, verdict["plan"]["libraries"], arguments.get("title", ""), b.id)
        audit.event("update", board=b.id, version=b.version, sutra_hash=checker.sutra_hash(sutra), operations=len(ops or []))
        return {"updated": True, "board": b.id, "version": b.version, "url": f"{url}/b/{b.id}", "sutra": sutra,
                "summary": f"Board {b.id} is now v{b.version}; its open pages follow."}

    def check(self, arguments):
        return checker.check(arguments["sutra"], arguments.get("tables") or None)

    def check_code(self, arguments):
        return checker.check_code(arguments["script"], arguments["declaration"])

    # framed streaming (spec/1/STREAMING.md): the kit's own assembler session, beside its boards
    def begin(self, arguments):
        return boards.STORE.streams.begin(arguments)

    def panel(self, arguments):
        return boards.STORE.streams.panel(arguments)

    def end(self, arguments):
        return boards.STORE.streams.end(arguments)

    def publish(self, arguments):
        s = settings()
        sutra = arguments["sutra"]
        if not checker.token_ok(sutra, arguments.get("check_token", "")):
            return {"published": False, "error": {"code": "RGK-170", "message": "this exact Sutra has no passing check: call "
                    "check_sutra and pass its check_token (any change to the text needs a new check)"}}
        from .. import sources
        sources.ensure()
        try:
            tables, protocol = rows.resolve_all(arguments.get("tables") or {})
        except rows.SourceError as e:
            return {"published": False, "error": {"code": e.code, "message": str(e), "table": e.table}}
        cat = catalogue.load(s.libraries)
        # the check again, now against the columns the tables really have (a tool's answer may differ from what was described)
        verdict = checker.check(sutra, checker.offered_tables(tables) or None, cat, count=False)
        if not verdict["ok"]:
            return {"published": False, "error": {"code": "RGK-171", "message": "the Sutra does not fit the tables as fetched"},
                    "problems": verdict["problems"], "summary": verdict["summary"]}
        url = boards.ensure_server(lambda: catalogue.load(settings().libraries))
        try:
            b = boards.STORE.publish(sutra, tables, protocol, verdict["plan"]["libraries"], arguments.get("title", ""),
                                     arguments.get("board"))
        except (KeyError, PermissionError) as e:
            return {"published": False, "error": {"code": "RGK-172", "message": str(e).strip("'\"")}}
        counts = {n: (len(t["rows"]) if "rows" in t else None) for n, t in tables.items()}
        audit.event("publish", board=b.id, version=b.version, sutra_hash=checker.sutra_hash(sutra),
                    tables={n: {"rows": counts[n], "source": t["source"]} for n, t in tables.items()})
        return {"published": True, "board": b.id, "version": b.version, "url": f"{url}/b/{b.id}",
                "expires_minutes": s.board_ttl_minutes, "tables": {n: ({"rows": c, "stream": {"as_of": tables[n]["source"]["as_of"], "following": False}} if "stream" in tables[n]["source"] else {"rows": c})
                           for n, c in counts.items()},
                "fragments": verdict["plan"]["fragments"],
                "summary": f"Board {b.id} v{b.version}: {len(verdict['plan']['fragments'])} fragments over "
                           + ", ".join(f"{n} ({c if c is not None else 'Data Protocol'} rows)" for n, c in counts.items())}
