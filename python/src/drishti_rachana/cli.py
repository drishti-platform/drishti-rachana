# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""``python -m drishti_rachana`` command line: ``lint`` (compile and lint Sutras on V8; needs the ``v8`` extra), ``conformance run``
(conformance/CONFORMANCE.md 2) and ``data`` (the Kit's reference data sources, docs/KALPANA_FIRST_HOUR.md: ``introspect``, ``check``,
``query``, ``describe``). The program named ``rachana`` is the Node CLI (``js/packages/rachana-cli``); Python installs no script of that name."""
from __future__ import annotations

import argparse
import sys
from pathlib import Path
from typing import Optional, Sequence

from .conformance.runner import EXIT_USAGE, NoneAdapter, Options, UsageError, run


def _csv(s: Optional[str]) -> tuple[str, ...]:
    return tuple(x for x in (s or "").split(",") if x)


def build_parser() -> argparse.ArgumentParser:
    """The argument parser of python -m drishti_rachana."""
    p = argparse.ArgumentParser(prog="python -m drishti_rachana")
    top = p.add_subparsers(dest="group", required=True)
    lint = top.add_parser("lint", help="compile and lint Sutra files (exit 1 on errors; needs drishti-rachana[v8])")
    lint.add_argument("paths", nargs="*", default=["."], help="files or folders (*.sutra.yaml); default: the current folder")
    lint.add_argument("--format", choices=("text", "json", "sarif"), default="text")
    lint.add_argument("--strict", action="store_true", help="warnings fail too")
    lint.add_argument("--profiles", default="core")
    lint.add_argument("--fixes", action="store_true", help="show the certain repair of a problem that has one (SPEC 6.1); no file is changed")
    lint.add_argument("--libs", default="", help="more fragment libraries: paths (comma-separated) of an unpacked library, an .rlib or a folder of them; also RACHANA_LIBS; the bundled libraries/ are always offered")
    conf = top.add_parser("conformance", help="conformance suite").add_subparsers(dest="action", required=True)
    r = conf.add_parser("run", help="run the suite through an adapter and write results/<runtime>.jsonl")
    r.add_argument("--cases", default="conformance/1")
    r.add_argument("--runtime")
    r.add_argument("--out")
    r.add_argument("--summary")
    r.add_argument("--profiles", default="core")
    r.add_argument("--language")
    r.add_argument("--only")
    r.add_argument("--kinds")
    r.add_argument("--timeout", type=int, default=10000)
    r.add_argument("--adapter", default="none", help="'none' (every case unsupported) or module:Class")
    r.add_argument("--cmd", help="third-party program speaking RUNNER 5 on stdin/stdout (not implemented yet)")
    r.add_argument("--record", action="store_true")
    data = top.add_parser("data", help="the Kit's reference data sources (kalpana-data.yaml)").add_subparsers(dest="action", required=True)
    d = data.add_parser("introspect", help="draft table declarations from a SQL source's catalogue (zero rows read)")
    d.add_argument("file", help="kalpana-data.yaml (its sources: are read; its tables: may be empty)")
    d.add_argument("--source", required=True, help="the sql source to read the catalogue of")
    d.add_argument("--table", action="append", default=[], help="a table or view (repeat); SQLite lists them all when none is named")
    d = data.add_parser("check", help="each source and table: on or off with the reason, the live shape, read-only state, rights, limits")
    d.add_argument("file")
    d.add_argument("--as", dest="caller", default="", help="also read one page of every table as this caller (an id or a JSON object of claims)")
    d.add_argument("--claim", action="append", default=[], help="a claim of the caller: name=value or name=v1,v2 (repeat)")
    d.add_argument("--header", action="append", default=[], help="a header of the caller's own request ('Name: value'; repeat): what a "
                   "REST source in caller mode may forward")
    d = data.add_parser("query", help="one page of a table as a named caller, through the same reader the host uses")
    d.add_argument("file")
    d.add_argument("table")
    d.add_argument("--as", dest="caller", default="", help="the caller: an id or a JSON object of claims")
    d.add_argument("--claim", action="append", default=[], help="a claim of the caller: name=value or name=v1,v2 (repeat)")
    d.add_argument("--header", action="append", default=[], help="a header of the caller's own request ('Name: value'; repeat): what a "
                   "REST source in caller mode may forward")
    d.add_argument("--filter", default="", help="a filter tree (PROTOCOL 7) as JSON")
    d.add_argument("--sort", default="", help="columns, comma separated; a - prefix is descending")
    d.add_argument("--columns", default="", help="columns, comma separated")
    d.add_argument("--group", dest="group_doc", default="", help="a group document (PROTOCOL 6.3) as JSON")
    d.add_argument("--limit", type=int, default=20)
    d = data.add_parser("describe", help="what the model is told about the tables (names and shapes, never rows)")
    d.add_argument("file")
    return p


def _caller(text: str, claims: Sequence[str], headers: Sequence[str] = ()) -> Optional[dict]:
    import json
    c: dict = {}
    if text.strip().startswith("{"):
        c = json.loads(text)
    elif text:
        c = {"id": text}
    for item in claims:
        k, _, v = item.partition("=")
        c[k.strip()] = [x for x in v.split(",") if x] if "," in v else v
    for h in headers:
        k, _, v = h.partition(":")
        c.setdefault("headers", {})[k.strip()] = v.strip()
    return c or None


def _yaml_draft(source: str, found: list[dict]) -> str:
    """A declaration draft in YAML (written here, so drafting needs no YAML library)."""
    import re
    out = [f"# Drafted by `data introspect` from source {source}. Edit before use: words, units, key, masks and whose rows",
           "# each reader sees (a row-rule over the caller's claims, or everyone: true). Undeclared columns are never read.", "tables:"]
    for t in found:
        name = re.sub(r"[^A-Za-z0-9_.-]", "_", t["table"].lower())
        out += [f"  {name}:", f"    source: {source}", f"    table: {t['table']}", "    key: []                 # the column(s) naming one row",
                f"    title: {t['table'].replace('_', ' ').title()}", '    in_words: ""            # one line for people and the model',
                "    everyone: false         # true: every signed-in reader sees every row; or replace with a row-rule", "    columns:"]
        for c in t["columns"]:
            extra = f", scale: {c['scale']}" if "scale" in c else ""
            out.append(f"      - {{ name: {c['name']}, type: {c['type']}{extra} }}")
    return "\n".join(out) + "\n"


def _page_text(doc: dict) -> str:
    """A page as JSON with one line per field and per row (readable in a terminal, still JSON)."""
    import json
    lines = []
    for k, v in doc.items():
        if k in ("values", "rows") and isinstance(v, list):
            inner = ",\n".join("    " + json.dumps(r, ensure_ascii=False) for r in v)
            lines.append(f'  "{k}": [\n{inner}\n  ]' if v else f'  "{k}": []')
        else:
            lines.append(f"  {json.dumps(k)}: {json.dumps(v, ensure_ascii=False)}")
    return "{\n" + ",\n".join(lines) + "\n}"


def _describe_text(tables: list) -> str:
    """The describe answer as JSON with one line per field and per column (readable in a terminal, still JSON)."""
    import json
    out = []
    for t in tables:
        fields = []
        for k, v in t.items():
            if k == "columns":
                fields.append('      "columns": [\n' + ",\n".join("        " + json.dumps(c, ensure_ascii=False) for c in v) + "\n      ]")
            else:
                fields.append(f"      {json.dumps(k)}: {json.dumps(v, ensure_ascii=False)}")
        out.append("    {\n" + ",\n".join(fields) + "\n    }")
    return '{\n  "tables": [\n' + ",\n".join(out) + "\n  ]\n}"


def data_main(a: argparse.Namespace) -> int:
    """Runs a "data" command (introspect, check, query, describe) and returns the exit status."""
    import json
    from . import sources
    from .server import DataHost
    if a.action == "introspect":
        from .sources.contract import parse
        from .sources.sql import SqlSource, introspect
        decl = parse(a.file)
        src = decl.sources.get(a.source)
        if src is None or src.kind != "sql":
            print(f"rachana: {a.source} is not a sql source of {a.file}", file=sys.stderr)
            return EXIT_USAGE
        eng = SqlSource(src, None, Path(a.file).resolve().parent)
        try:
            print(_yaml_draft(a.source, introspect(eng, a.table)), end="")
        finally:
            eng.close()
        return 0
    found = sources.load(a.file)
    try:
        if a.action == "describe":
            print(_describe_text(found.describe()))
            return 0
        caller = _caller(a.caller, a.claim, a.header)
        host = DataHost("")
        found.install(host)
        if a.action == "query":
            q: dict = {"limit": a.limit}
            if a.filter:
                q["filter"] = json.loads(a.filter)
            if a.sort:
                q["sort"] = [{"col": x.lstrip("-"), "dir": "desc" if x.startswith("-") else "asc"} for x in a.sort.split(",") if x]
            if a.columns:
                q["columns"] = [x for x in a.columns.split(",") if x]
            if a.group_doc:
                q["group"] = json.loads(a.group_doc)
                q.pop("limit")
            r = host.handle("POST", f"/tables/{a.table}/query", body=json.dumps(q).encode(), caller=caller)
            print(_page_text(json.loads(r.body)))
            return 0 if r.status == 200 else 1
        decl = found.decl
        probe_failed = False
        print(f"{Path(a.file).name}: {len(decl.sources)} source(s), {len(decl.tables)} table(s)")
        for name, src in decl.sources.items():
            eng = found.engines[name]
            where = src.spec.get("driver") if src.kind == "sql" else src.spec.get("base-url")
            auth = (f"service account {src.account or '(unnamed)'}" if src.auth_mode == "service"
                    else "the caller's own rights" + (f" (forwards {', '.join(src.spec['auth'].get('forward') or [])})" if src.kind == "rest" else
                                                     " (session-user-sql)"))
            state = f"off: {eng.off}" if eng.off else "on"
            print(f"source {name} ({src.kind}, {where}): {state}; read-only: {eng.read_only_state()}; auth: {auth}")
        for name, t in decl.tables.items():
            src = decl.sources[t.source]
            masks = ", ".join(f"{c.name} ({c.mask})" for c in t.columns if c.mask) or "none"
            if t.row_rule is not None:
                from .sources.contract import _refs
                rule = "row-rule over " + (", ".join(sorted(set(_refs(t.row_rule)))) or "the caller")
            else:
                rule = "every row to every reader (everyone: true)" if t.everyone else ((("the database's own" if src.kind == "sql" else "the service's own") + " (caller mode)")
                                                                    if src.auth_mode == "caller" else "none")
            if name in found.off:
                print(f"table {name} ({t.source}): OFF - {found.off[name]}")
                continue
            lim = found.readers[name].impl.lim
            shape = f"{len(t.columns)} declared columns found" if src.kind == "sql" else "checked at each read (REST)"
            print(f"table {name} ({t.source}): on; shape: {shape}; rows: {rule}; masks: {masks}; limits: pageRows {lim.pageRows}, "
                  f"queryMs {lim.queryMs}")
            if caller is not None:
                r = host.handle("POST", f"/tables/{name}/query", body=json.dumps({"limit": 1}).encode(), caller=caller)
                doc = json.loads(r.body)
                who = (caller or {}).get("id", "?")
                probe_failed = probe_failed or r.status != 200
                print(f"  as {who}: " + (f"{doc.get('total')} row(s) readable" if r.status == 200 else f"{doc['error']['code']}: {doc['error']['message']}"))
        return 0 if not found.off and not probe_failed and not any(e.off for e in found.engines.values()) else 1
    finally:
        found.close()


def _adapter(spec: str):
    if spec == "none":
        return NoneAdapter()
    import importlib
    mod, _, cls = spec.partition(":")
    if not cls:
        raise UsageError("--adapter is 'none' or module:Class")
    return getattr(importlib.import_module(mod), cls)()


SUFFIX = ".sutra.yaml"


def find_sutras(paths: Sequence[str]) -> list[Path]:
    """The files given and the *.sutra.yaml files under the folders given; raises FileNotFoundError for a path that is neither."""
    out: list[Path] = []
    for p in map(Path, paths):
        if p.is_file():
            out.append(p)
        elif p.is_dir():
            out += sorted(f for f in p.rglob("*" + SUFFIX) if not any(x.startswith(".") or x == "node_modules" for x in f.relative_to(p).parts))
        else:
            raise FileNotFoundError(f"no such file or folder: {p}")
    return out


def lint_files(files: Sequence[Path], profiles: str = "core", level: Optional[str] = None, libs: Optional[dict] = None,
               fix: bool = False) -> list[dict]:
    """``[{"file", "ok", "problems"}]`` per file, from the bundle's ``check``: the same problem objects as the JVM and Node."""
    from .engine import Rachana
    r = Rachana(profiles=profiles)
    results = []
    for f in files:
        res = r.check(f.read_text(encoding="utf-8"), file=str(f), level=level, files=libs, fix=fix)
        results.append({"file": str(f), "ok": res["ok"], "problems": res["problems"]})
    return results


def sarif(results: list[dict]) -> dict:
    """Lint results as a SARIF 2.1.0 log."""
    level = {"error": "error", "warning": "warning"}
    return {"version": "2.1.0", "$schema": "https://json.schemastore.org/sarif-2.1.0.json",
            "runs": [{"tool": {"driver": {"name": "rachana", "informationUri": "https://github.com/drishti-platform/drishti-rachana"}},
                      "results": [{"ruleId": p["code"], "level": level.get(p["severity"], "note"), "message": {"text": p["message"]},
                                   "locations": [{"physicalLocation": {"artifactLocation": {"uri": r["file"]},
                                                  "region": {"startLine": p.get("range", {}).get("start", {}).get("line", 1),
                                                             "startColumn": p.get("range", {}).get("start", {}).get("column", 1)}}}]}
                                  for r in results for p in r["problems"]]}]}


def lint_main(paths: Sequence[str], fmt: str = "text", strict: bool = False, profiles: str = "core", libs: str = "", fixes: bool = False) -> int:
    """Each Sutra is read at the level its ``rachana:`` key declares (SPEC 2.1: the key ``rachana`` set to 1 is 1.0, set to 1.2 it is 1.2)."""
    import json
    from .libraries import bundle_files, project_libraries
    files = find_sutras(paths)
    root = Path(paths[0]) if paths and Path(paths[0]).is_dir() else Path(".")
    libraries, lib_problems = project_libraries(root, [x for x in libs.split(",") if x])
    for m in lib_problems:
        print(f"rachana: {m}", file=sys.stderr)
    results = lint_files(files, profiles, None, bundle_files(libraries), fixes)
    bad = len(lib_problems) + sum(1 for r in results for p in r["problems"] if p["severity"] == "error" or (strict and p["severity"] == "warning"))
    if fmt == "json":
        print(json.dumps(results, indent=2, ensure_ascii=False))
    elif fmt == "sarif":
        print(json.dumps(sarif(results), indent=2, ensure_ascii=False))
    else:
        for r in results:
            for p in r["problems"]:
                st = p.get("range", {}).get("start", {})
                first = p["message"].splitlines()[0] if p["message"] else ""
                print(f"{r['file']}:{st.get('line', 1)}:{st.get('column', 1)}: {p['severity']} {p['code']}: {first}")
                for f in p.get("fix") or []:
                    a, b = f["range"]["start"], f["range"]["end"]
                    print(f"    fix: {a['line']}:{a['column']}-{b['line']}:{b['column']} {json.dumps(f['text'], ensure_ascii=False)}")
        print(f"{len(results)} file(s), {bad} failing problem(s)")
    return 1 if bad else 0


def main(argv: Optional[Sequence[str]] = None) -> int:
    """Runs a command line and returns the exit status: 0 done, 1 problems found, 2 usage."""
    try:
        a = build_parser().parse_args(argv)
    except SystemExit as e:
        return EXIT_USAGE if e.code else 0
    if a.group == "data":
        from .sources import DeclarationError
        try:
            return data_main(a)
        except (DeclarationError, FileNotFoundError, ValueError) as e:
            print(f"rachana: {e}", file=sys.stderr)
            return EXIT_USAGE
    if a.group == "lint":
        try:
            return lint_main(a.paths, a.format, a.strict, a.profiles, a.libs, a.fixes)
        except (ImportError, FileNotFoundError) as e:
            print(f"rachana: {e}", file=sys.stderr)
            return EXIT_USAGE
    try:
        if a.cmd:
            raise UsageError("--cmd (RUNNER 5) is not implemented yet")  # TODO(B5/R2): the stdin/stdout driver
        o = Options(cases=Path(a.cases), runtime=a.runtime, out=Path(a.out) if a.out else None,
                    summary=Path(a.summary) if a.summary else None, profiles=_csv(a.profiles) or ("core",),
                    language=a.language, only=_csv(a.only), kinds=_csv(a.kinds) or None,
                    timeout_ms=a.timeout, record=a.record)
        return run(_adapter(a.adapter), o)
    except UsageError as e:
        print(f"rachana: {e}", file=sys.stderr)
        return EXIT_USAGE


if __name__ == "__main__":
    sys.exit(main())
