# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The check of an agent's Sutra: the kit's safety rules (RGK codes, host codes in the sense of SPEC 6.2), then the compiler itself
(RCH codes) on V8, with the libraries the Sutra names. One result shape (AI_GENUI 3.1): ok, problems (sorted, at most 25), a summary
in words, the plan (tables and fragments read), the attempt count and, when ok, a check token that publish_ui requires.

Kit codes (a host's, SPEC 6.2):

    RGK-101  the Sutra is larger than the limit              RGK-111  a table that was not offered
    RGK-102  not a YAML mapping with a sutra: name           RGK-112  a column the offered table does not have
    RGK-103  more panels than the limit                      RGK-113  a $.name that no data: entry declares
    RGK-120  a library that is not allowed or not found      RGK-131  a page: block (the page is the host's)
    RGK-132  a chrome (shell) mode: page.chrome              RGK-133  overlays:, or an open or close effect
    RGK-134  a panel kind that is not Core's (a host kind)
    RGK-110  a data source an agent may not write            RGK-121  a fragment the catalogue does not have
             (url:, a long rows: list)                       RGK-130  text that looks like markup or script
    RGK-135  a hand-written link: link(...), a link kind, an entity address (links come from `ref` columns)
    RGK-175..177  update_dashboard: what to change (drishti_rachana_genui.backends)
    RGK-140  too many attempts: stop and simplify            RGK-150  the compiler is not available here
    RGK-136..139  advice, as warnings (drishti_rachana_genui.lint)
    RGK-160..167  publish_ui: a table source that cannot be read (drishti_rachana_genui.rows)

Rows are never an input: tables are described by name and columns only (GD4).
"""
from __future__ import annotations

import hashlib
import hmac
import json
import re
import threading
from typing import Any, Optional

import yaml

from . import audit, lint
from .base import report_progress
from .catalogue import Catalogue
from .settings import settings

MAX_PROBLEMS = 25
MARKUP = re.compile(r"(?i)<\s*(script|iframe|object|embed|style|link|meta|svg)\b|javascript:|\bon[a-z]+\s*=|data:text/html")
TABLE_REF = re.compile(r"\$\.([A-Za-z_][A-Za-z0-9_]*)")
ROW_REF = re.compile(r"@\.([A-Za-z_][A-Za-z0-9_]*)")
QUOTED = re.compile(r"""'(?:[^'\\]|\\.)*'|"(?:[^"\\]|\\.)*\"""", re.S)       # a quoted literal: prose, not a reference


def unquoted(v: str) -> str:
    """The expression without its quoted literals: a `$.word` inside quoted prose names no data entry."""
    return QUOTED.sub("''", v)


FIELD_REF = re.compile(r"\$\.([A-Za-z_][A-Za-z0-9_]*)\.([A-Za-z_][A-Za-z0-9_]*)")

_attempts: dict[tuple[str, str], int] = {}
_alock = threading.Lock()
_engine = None
_elock = threading.Lock()


def sutra_hash(text: str) -> str:
    """The hex SHA-256 of a Sutra's text."""
    return hashlib.sha256(text.encode("utf-8")).hexdigest()


def token_for(text: str) -> str:
    """The check token of a text: an HMAC with the deployment secret, proving this exact text passed."""
    return hmac.new(settings().secret.encode(), sutra_hash(text).encode(), hashlib.sha256).hexdigest()


def token_ok(text: str, token: str) -> bool:
    """Whether a check token belongs to this text, compared in constant time."""
    return bool(token) and hmac.compare_digest(token_for(text), token)


def engine():
    """The compiler on V8 (drishti_rachana.engine), one isolate per process, used under a lock; None when not installed or built."""
    global _engine
    with _elock:
        if _engine is None:
            try:
                from drishti_rachana.engine import Rachana
                _engine = Rachana()
            except Exception as e:  # noqa: BLE001 - reported as RGK-150
                _engine = e
        return None if isinstance(_engine, Exception) else _engine


def doc_lint(text: str, file: str, kind: str) -> list[dict]:
    """The RCH-2093 problems of one file's text, asked of the bundle (the compiler's own rule: no copy of it here); none when the bundle
    is not available, which RGK-150 reports for a check. Each carries ``file`` as the kit's problems do."""
    eng = engine()
    if eng is None:
        return []
    with _elock:
        return [{**p, "file": file} for p in eng.doc_lint(text, file, kind, "warning")]


def check_code(script: str, declaration: dict) -> dict:
    """``check_code`` (level 1.12, 2.20.5): a code panel's bundle checked against its panel's stored declaration by the compiler's own
    code on V8, the same code the Drishti server runs on the JVM (no copy of its rules here). The answer is the compiler's report
    ``{ok, hash, checker, problems, facts, declaration, ladder}``; ``RGK-150`` when the engine is not here. A pass names the bundle by its hash; a
    host still stores a bundle only after its own check of the stored declaration."""
    eng = engine()
    if eng is None or not hasattr(eng, "check_code"):
        return {"ok": False, "hash": None, "problems": [{"code": "RGK-150", "line": 0, "column": 0, "message":
                "the compiler is not available here (pip install 'drishti-rachana[v8]' and its bundle)"}], "facts": {}}
    with _elock:
        return eng.check_code(script, declaration)


def edit(sutra: str, operation: dict) -> dict:
    """One editing operation on a Sutra's text, by the compiler: ``{text}`` or ``{problems}``."""
    eng = engine()
    if eng is None:
        return {"problems": [{"code": "RGK-150", "severity": "error", "message": "the compiler is not available here"}]}
    with _elock:
        return eng.edit(sutra, operation)


def _index(text: str) -> dict[str, yaml.Node]:
    """JSON Pointer -> YAML node, for placing a problem."""
    out: dict[str, yaml.Node] = {}

    def walk(n: yaml.Node, p: str) -> None:
        out[p] = n
        if isinstance(n, yaml.MappingNode):
            for k, v in n.value:
                walk(v, f"{p}/{str(k.value).replace('~', '~0').replace('/', '~1')}")
        elif isinstance(n, yaml.SequenceNode):
            for i, v in enumerate(n.value):
                walk(v, f"{p}/{i}")
    try:
        root = yaml.compose(text)
        if root is not None:
            walk(root, "")
    except yaml.YAMLError:
        pass
    return out


class _Problems:
    def __init__(self, text: str):
        self.items: list[dict] = []
        self.where = _index(text)

    def add(self, code: str, message: str, path: str = "", severity: str = "error", **extra: Any) -> None:
        n = self.where.get(path)
        while n is None and path:
            path = path.rsplit("/", 1)[0]
            n = self.where.get(path)
        line, col = (n.start_mark.line + 1, n.start_mark.column + 1) if n is not None else (1, 1)
        p = {"code": code, "severity": severity, "message": message, "range": {"start": {"line": line, "column": col}}, "path": path}
        p.update({k: v for k, v in extra.items() if v})
        self.items.append(p)


def _walk_panels(panels: Any, path: str):
    """Every panel and use, with its pointer, including slot content and children."""
    if not isinstance(panels, list):
        return
    for i, p in enumerate(panels):
        if not isinstance(p, dict):
            continue
        here = f"{path}/{i}"
        yield p, here
        for key in ("panels", "children"):
            yield from _walk_panels(p.get(key), f"{here}/{key}")
        for sname, content in (p.get("slots") or {}).items() if isinstance(p.get("slots"), dict) else []:
            yield from _walk_panels(content, f"{here}/slots/{sname}")


def _strings(v: Any, path: str):
    if isinstance(v, str):
        yield v, path
    elif isinstance(v, dict):
        for k, x in v.items():
            yield from _strings(x, f"{path}/{k}")
    elif isinstance(v, list):
        for i, x in enumerate(v):
            yield from _strings(x, f"{path}/{i}")


# The panel kinds of Core (spec/1/rachana.lang.json, panelKinds of profile core). `links` and `provenance` belong to a profile and a
# dotted kind (bi.report) to a module: a generated Sutra uses none of them (RGK-134).
CORE_KINDS = frozenset((
    "alert area board bullet candlestick chart flow form gauge graph grid group hbar histogram image kv ladder line live map markdown "
    "metric pivot progress prose scatter sequence spans status surface table tabs thread timeline tree treemap waterfall").split())


def _effect_lists(node: Any, path: str):
    """Every effect list under one panel, control, action or tool: (effects, pointer)."""
    if not isinstance(node, dict):
        return
    on = node.get("on", node.get(True))        # YAML 1.1 reads a bare key on as true
    if isinstance(on, dict):
        for ev, lst in on.items():
            if isinstance(lst, list):
                yield lst, f"{path}/on/{ev}"
    if isinstance(node.get("do"), list):
        yield node["do"], f"{path}/do"
    for key in ("actions", "row-actions", "tools", "menu"):
        items = node.get(key)
        if isinstance(items, list):
            for i, a in enumerate(items):
                yield from _effect_lists(a, f"{path}/{key}/{i}")


def host_check(doc: dict, probs: "_Problems") -> None:
    """RGK-131..134: what a generated Sutra may not write, whatever level it declares (SPEC 2.12)."""
    page = doc.get("page")
    if "page" in doc:
        probs.add("RGK-131", "a generated Sutra asks for no page: the page belongs to the host that shows the answer", "/page")
        if isinstance(page, dict) and "chrome" in page:
            probs.add("RGK-132", "a generated Sutra asks for no chrome mode: the host decides its own chrome", "/page/chrome")
    if "overlays" in doc:
        probs.add("RGK-133", "a generated Sutra opens nothing over its host: overlays: and the open and close effects are the host's "
                  "page's", "/overlays")
    scopes: list[tuple[Any, str]] = []
    if isinstance(page, dict):
        scopes.append((page, "/page"))
    controls = doc.get("controls")
    if isinstance(controls, list):
        scopes += [(c, f"/controls/{i}") for i, c in enumerate(controls)]
    for p, here in _walk_panels(doc.get("panels"), "/panels"):
        scopes.append((p, here))
        kind = p.get("kind")
        if "use" not in p and isinstance(kind, str) and kind not in CORE_KINDS and not (kind.startswith("el.") or kind == "code"):
            probs.add("RGK-134", f"panel kind '{kind}' is the host's own component (a host kind): a generated Sutra uses Core's kinds",
                      f"{here}/kind", expected=sorted(CORE_KINDS))
    for node, here in scopes:
        for lst, lp in _effect_lists(node, here):
            for j, e in enumerate(lst):
                if isinstance(e, dict) and ("open" in e or "close" in e):
                    probs.add("RGK-133", "a generated Sutra opens nothing over its host: overlays: and the open and close effects "
                              "are the host's page's", f"{lp}/{j}")


_LINK_CALL = re.compile(r"(?<![A-Za-z0-9_.$@])link\(")
_ADDRESS = re.compile(r"https?://", re.I)
_EXPR = re.compile(r"[@$]\.|\$\{")
_LITERAL_HREF = re.compile(r"^(?:https?://|mailto:|#)", re.I)


def link_check(doc: Any, probs: "_Problems", app_routes: bool = False) -> None:
    """RGK-135: a generated Sutra never writes where a record opens. A link to a trade, a counterparty or any entity comes from the
    `ref` of a column (the data host's statement, shown by describe_data) and the host's link map; the model writes no kind and no
    address. Refused: a `link(...)` call, a link written as a mapping with a `kind` (or an `href`), an `href:` that is not a literal
    absolute http(s), mailto or #anchor address, and an address built from a column. A literal https link in prose is left alone;
    `link: URL` (a fragment's own parameter naming a column) is not a link written by hand. ``app_routes``: a page of an application, where
    ``link: {page, args}`` is a route the host addresses (level 1.10), never an address; any other key in it is still refused."""
    fix = "links to records come from the host: use a column that has a `ref` in describe_data and write no link, kind or address"

    def walk(node: Any, path: str, panel: bool = False) -> None:
        if isinstance(node, dict):
            if not panel and isinstance(node.get("kind"), str) and "id" in node and set(node) <= {"kind", "id", "label", "from"}:
                probs.add("RGK-135", f"a mapping with kind and id writes a link by hand; {fix}", path or "/")
            for k, v in node.items():
                here = f"{path}/{k}"
                if k == "link" and isinstance(v, dict) and app_routes and "page" in v and set(v) <= {"page", "args"}:
                    pass
                elif k == "link" and isinstance(v, dict):
                    probs.add("RGK-135", f"'link:' as a mapping writes a link and its kind by hand; {fix}", here)
                elif k == "href" and isinstance(v, str) and not (_LITERAL_HREF.match(v.strip()) and not _EXPR.search(v)):
                    probs.add("RGK-135", f"'href:' writes an entity address ({v[:40]!r}); {fix}", here)
                walk(v, here)
        elif isinstance(node, list):
            for i, x in enumerate(node):
                walk(x, f"{path}/{i}", path.endswith("/panels") or path == "/controls")   # a panel or a page control has its own kind and id
        elif isinstance(node, str):
            if _LINK_CALL.search(node):
                probs.add("RGK-135", f"link(...) writes a link and its kind by hand; {fix}", path)
            elif _ADDRESS.search(node) and _EXPR.search(node):
                probs.add("RGK-135", f"an address built from a column; {fix}", path)

    walk(doc, "")


def app_page_check(text: str, doc: Any) -> list[dict]:
    """The generated path's text and link rules on a page of an application, as on a lone Sutra: RGK-130 (markup or script), RGK-134 (a
    host kind), RGK-135 (a link written by hand; an application's ``link: {page, args}`` route is allowed). A page of an application may
    hold ``page:`` and overlays (level 1.10), so RGK-131..133 are not asked. Problems: ``{code, severity, message, path}``."""
    probs = _Problems(text)
    if not isinstance(doc, dict):
        return []
    for v, p in _strings(doc, ""):
        if MARKUP.search(v):
            probs.add("RGK-130", "text that looks like markup or script; a Sutra holds words and expressions only", p)
    for key in ("panels", "overlays"):
        for p, here in _walk_panels(doc.get(key), f"/{key}"):
            kind = p.get("kind")
            if "use" not in p and isinstance(kind, str) and kind not in CORE_KINDS and not (kind.startswith("el.") or kind == "code"):
                probs.add("RGK-134", f"panel kind '{kind}' is the host's own component (a host kind): a generated Sutra uses Core's kinds",
                          f"{here}/kind")
    link_check(doc, probs, app_routes=True)
    return [{"code": x["code"], "severity": "error", "message": x["message"], "path": x["path"]} for x in probs.items]


_layer_context: Optional[Any] = None


def set_layer_context(fn: Optional[Any]) -> None:
    """Who decides the layers of a check: ``fn() -> ctx`` (card.generated_check's context). None: the standalone card (the settings, the
    Elements manifests, the caller's permissions). The Drishti backend does not use it: its server checks layers itself."""
    global _layer_context
    _layer_context = fn


def layer_context() -> dict:
    """The layers, offered kinds and code facts a check runs under."""
    if _layer_context is not None:
        return _layer_context()
    from . import card, elements
    return {"layers": card.usable_layers(), "offered": elements.offered(), "manifest": elements.manifest(),
            "permissions": card.permissions(), "check_code": elements.code_facts()}


def layer_check(doc: dict, probs: "_Problems") -> None:
    """The generated path of levels 1.11 and 1.12 (card.generated_check): RGK-210..214 for element and code panels."""
    from . import card
    for p in card.generated_check(doc, layer_context()):
        probs.add(p["code"], p["message"], p["path"], fix=p["fix"])


def kit_check(text: str, tables: Optional[dict], cat: Catalogue, probs: _Problems) -> dict:
    """The kit's own rules; returns the plan (tables, fragments, libraries)."""
    s = settings()
    plan: dict[str, Any] = {"tables": [], "fragments": [], "libraries": []}
    if len(text.encode("utf-8")) > s.max_sutra_bytes:
        probs.add("RGK-101", f"the Sutra is {len(text.encode('utf-8'))} bytes; at most {s.max_sutra_bytes}: make it smaller")
        return plan
    try:
        doc = yaml.safe_load(text)
    except yaml.YAMLError as e:
        mark = getattr(e, "problem_mark", None)
        probs.items.append({"code": "RCH-2001", "severity": "error", "message": f"the text is not YAML: {getattr(e, 'problem', e)}",
                            "range": {"start": {"line": (mark.line + 1) if mark else 1, "column": (mark.column + 1) if mark else 1}},
                            "path": ""})
        return plan
    if not isinstance(doc, dict) or not isinstance(doc.get("sutra"), str):
        probs.add("RGK-102", "a Sutra is a YAML mapping with rachana:, sutra: <name>, version: and panels:")
        return plan
    for v, p in _strings(doc, ""):
        if MARKUP.search(v):
            probs.add("RGK-130", "text that looks like markup or script; a Sutra holds words and expressions only", p)
    host_check(doc, probs)
    layer_check(doc, probs)
    link_check(doc, probs)
    libs = doc.get("libraries") or []
    for i, ref in enumerate(libs if isinstance(libs, list) else []):
        name = str(ref).split("@")[0]
        if name not in cat.libraries:
            probs.add("RGK-120", f"library '{name}' is not installed here", f"/libraries/{i}", expected=sorted(cat.libraries))
        elif s.allowed_libraries and name not in s.allowed_libraries:
            probs.add("RGK-120", f"library '{name}' is not allowed for agents here", f"/libraries/{i}", expected=s.allowed_libraries)
        else:
            plan["libraries"].append(name)
    offered = tables or {}
    data = doc.get("data") or {}
    for dname, src in (data.items() if isinstance(data, dict) else []):
        here = f"/data/{dname}"
        if isinstance(src, str) or (isinstance(src, dict) and "url" in src):
            probs.add("RGK-110", f"data entry '{dname}' reads an address; an agent's Sutra reads offered tables only "
                      f"({{ table: <name> }})", here)
        elif isinstance(src, dict) and "rows" in src:
            n = len(src["rows"]) if isinstance(src["rows"], list) else 0
            if n > s.max_inline_rows:
                probs.add("RGK-110", f"data entry '{dname}' writes {n} rows; at most {s.max_inline_rows} written in the Sutra "
                          "(constants such as targets or labels): data from a tool is published as a table", here)
        elif isinstance(src, dict) and "table" in src:
            t = str(src["table"])
            plan["tables"].append(t)
            if offered and t not in offered:
                probs.add("RGK-111", f"table '{t}' was not offered", f"{here}/table", expected=sorted(offered))
    count = 0
    cols_of = {n: {c["name"] for c in (t.get("columns") or [])} for n, t in offered.items()}
    alias = {d: str(v.get("table")) for d, v in data.items() if isinstance(v, dict) and "table" in v} if isinstance(data, dict) else {}
    for p, here in _walk_panels(doc.get("panels"), "/panels"):
        count += 1
        if "use" not in p:
            continue
        ref = str(p["use"])
        e = cat.find(ref)
        if e is None:
            probs.add("RGK-121", f"fragment '{ref}' is not in the catalogue (search_fragments finds one)", f"{here}/use",
                      expected=cat.nearest(ref))
            continue
        plan["fragments"].append(e.id)
        if e.library not in plan["libraries"]:
            probs.add("RGK-120", f"fragment '{ref}' is in library '{e.library}', which libraries: does not list "
                      f"(add {e.library}@{e.major})", f"{here}/use")
        for pname, val in (p.get("with") or {}).items() if isinstance(p.get("with"), dict) else []:
            if isinstance(val, dict) and isinstance(val.get("columns"), dict):
                # the source is a path ($.t) or an expression over tables (sort($.t, @.X, true), $.t[?@.x > 1]): the tables it names
                # are looked up, and when it names one and does not build new rows (map), its columns are that table's
                src = str(val.get("from", ""))
                refs = sorted(set(TABLE_REF.findall(src)))
                t = alias.get(refs[0], refs[0]) if len(refs) == 1 and keeps_rows(src) else None
                if t in cols_of and cols_of[t]:
                    for local, caller in val["columns"].items():
                        if caller not in cols_of[t]:
                            probs.add("RGK-112", f"table '{t}' has no column '{caller}' (for {local})",
                                      f"{here}/with/{pname}/columns/{local}", expected=sorted(cols_of[t]))
                    if src != f"$.{refs[0]}":
                        for c in sorted(set(ROW_REF.findall(outer_level(src)))):
                            if c not in cols_of[t]:
                                probs.add("RGK-112", f"table '{t}' has no column '{c}' (read by the source expression)",
                                          f"{here}/with/{pname}/from", expected=sorted(cols_of[t]))
    declared = sorted(data) if isinstance(data, dict) else []
    for v, p in _strings(doc.get("panels"), "/panels"):
        v = unquoted(v)
        for name in sorted(set(TABLE_REF.findall(v))):
            if name not in declared:
                probs.add("RGK-113", f"'$.{name}' names no data entry; data: declares {declared or 'nothing'}: add "
                          f"'{name}: {{ table: <offered table> }}' to data: or read one of them", p, expected=declared)
        for m in FIELD_REF.finditer(v):
            t = alias.get(m.group(1), m.group(1))
            if t in cols_of and cols_of[t] and m.group(2) not in cols_of[t]:
                probs.add("RGK-112", f"table '{t}' has no column '{m.group(2)}'", p, expected=sorted(cols_of[t]))
    if count > s.max_panels:
        probs.add("RGK-103", f"{count} panels; at most {s.max_panels}: split the board or use fewer fragments", "/panels")
    for a in lint.lint(doc, offered):
        probs.add(a["code"], a["message"], a["path"], severity="warning")
    for d in doc_lint(text, "sutra.yaml", "sutra"):
        if d["path"] in ("/doc", "/doc/summary", "/doc/description"):
            probs.items.append({**d, "severity": "warning"})
    return plan


ROW_KEEPING = ("sort", "take", "drop")            # list functions whose result is still the table's rows
_BASE = re.compile(r"^\$\.[A-Za-z_][A-Za-z0-9_]*(\[\?.*\])?$", re.S)


def _first_arg(args: str) -> str:
    depth, quote = 0, ""
    for i, ch in enumerate(args):
        if quote:
            quote = "" if ch == quote else quote
        elif ch in "'\"":
            quote = ch
        elif ch in "([{":
            depth += 1
        elif ch in ")]}":
            depth -= 1
        elif ch == "," and depth == 0:
            return args[:i]
    return args


def keeps_rows(src: str) -> bool:
    """True when the source is the table's own rows: $.t, a filter over it, or sort/take/drop around one of those. Any other call
    (group, map, ...) builds its own rows, and its columns are not guessed."""
    src = src.strip()
    while True:
        m = re.match(r"^(%s)\((.*)\)$" % "|".join(ROW_KEEPING), src, re.S)
        if not m:
            break
        src = _first_arg(m.group(2)).strip()
    return bool(_BASE.match(src))


def outer_level(src: str) -> str:
    """The expression without the bodies of nested filters: '@.x' inside a filter within a filter reads a nested list, not the row."""
    out, stack, i = [], [], 0                          # stack: True for a filter bracket '[?', False for any other bracket
    while i < len(src):
        if src.startswith("[?", i):
            stack.append(True)
            i += 2
            if sum(stack) == 1:
                out.append("[?")
            continue
        ch = src[i]
        if ch == "[":
            stack.append(False)
        elif ch == "]" and stack:
            was_filter = stack.pop()
            if was_filter and sum(stack) == 0:
                out.append("]")
            i += 1
            continue
        if sum(stack) <= 1:
            out.append(ch)
        i += 1
    return "".join(out)


def check(text: str, tables: Optional[dict] = None, cat: Optional[Catalogue] = None, count: bool = True) -> dict:
    """Compiles and checks a Sutra with the kit's safety rules; answers problems and, when it passes, the token."""
    from . import catalogue as catalogue_mod
    s = settings()
    cat = cat or catalogue_mod.load(s.libraries)
    probs = _Problems(text)
    report_progress(0, 3, "checking the Sutra against the safety rules")
    plan = kit_check(text, tables, cat, probs)
    report_progress(1, 3, "safety rules checked")
    name = ""
    try:
        d = yaml.safe_load(text)
        name = str(d.get("sutra", "")) if isinstance(d, dict) else ""
    except yaml.YAMLError:
        pass
    key = (audit.caller(), name)
    with _alock:
        n = _attempts.get(key, 0) + (1 if count else 0)
        _attempts[key] = n
    engine_state = "not-run"
    if not any(p["severity"] == "error" for p in probs.items):
        r = engine()
        report_progress(2, 3, "compiling")
        if r is None:
            engine_state = "unavailable"
            probs.add("RGK-150", "the compiler is not available here (pip install 'drishti-rachana[v8]' and its bundle)",
                      severity="error" if s.require_engine else "warning")
        else:
            engine_state = "v8"
            res = r.check(text, file=f"{name or 'board'}.sutra.yaml", files=cat.library_files(plan["libraries"]), fix=True)
            for p in res.get("problems", []):
                probs.items.append({**p, "fix": {"edits": p["fix"]}} if p.get("fix") else p)
    report_progress(3, 3, "doc lint done")
    errors = [p for p in probs.items if p.get("severity", "error") == "error"]
    items = sorted(probs.items, key=lambda p: (p["range"]["start"]["line"], p["range"]["start"]["column"], p["code"]))
    ok = not errors
    stop = not ok and n > s.max_attempts
    result: dict[str, Any] = {"ok": ok, "problems": items[:MAX_PROBLEMS], "engine": engine_state,
                              "attempt": {"n": n, "max": s.max_attempts}, "sutra_hash": sutra_hash(text), "plan": plan}
    if len(items) > MAX_PROBLEMS:
        result["more"] = len(items) - MAX_PROBLEMS
    if stop:
        result["stop"] = True
        result["problems"].insert(0, {"code": "RGK-140", "severity": "error", "message": f"{n} attempts for '{name}'; stop: "
                                      "simplify the board (fewer fragments) or ask the user", "range": {"start": {"line": 1,
                                      "column": 1}}, "path": ""})
    if ok:
        result["check_token"] = token_for(text)
        with _alock:
            _attempts.pop(key, None)
    result["summary"] = summary(result)
    audit.event("check", sutra=name, sutra_hash=result["sutra_hash"], ok=ok, engine=engine_state,
                codes=sorted({p["code"] for p in items}), attempt=n)
    return result


def summary(r: dict) -> str:
    """A check's result in one sentence."""
    if r["ok"]:
        warn = [p for p in r["problems"] if p.get("severity") == "warning"]
        return (f"OK: {len(r['plan']['fragments'])} fragments over tables {', '.join(sorted(set(r['plan']['tables']))) or 'none'}"
                + (f"; {len(warn)} warnings" if warn else "") + ". Publish it with publish_ui and this check_token.")
    errs = [p for p in r["problems"] if p.get("severity", "error") == "error"]
    first = "; ".join(f"line {p['range']['start']['line']}: {p['message']}"
                      + (f" (expected one of {', '.join(map(str, p['expected'][:6]))})" if p.get("expected") else "")
                      for p in errs[:3])
    tail = " Stop and simplify." if r.get("stop") else " Change only the lines named and check again."
    return f"{len(errs)} error{'s' if len(errs) != 1 else ''}. {first}.{tail}"


def reset_attempts() -> None:
    """Forgets the counts of repeated checks."""
    with _alock:
        _attempts.clear()


def offered_tables(tables: dict[str, Any]) -> dict:
    """The tables a Sutra is offered ({name: {rows} or a Data Protocol source}), as kit_check takes them: every table by name, with the columns
    of the rows fetched (a table the page reads itself has none here, so its columns are not checked). publish_ui and the framed tools."""
    described = describe_tables({n: t for n, t in tables.items() if "rows" in t})
    return {n: described.get(n, {"columns": []}) for n in tables}


def describe_tables(tables: dict[str, Any]) -> dict:
    """Column schemas of fetched tables ({name: {rows}}), as check takes them: names and types only."""
    out = {}
    for n, t in tables.items():
        rows = t.get("rows") or []
        names: list[str] = []
        for r in rows[:200]:
            for k in r:
                if k not in names:
                    names.append(k)
        out[n] = {"columns": [{"name": c, "type": _type_of([r.get(c) for r in rows[:200]])} for c in names]}
    return out


def _type_of(vals: list) -> str:
    t = "text"
    for v in vals:
        if v is None:
            continue
        if isinstance(v, bool):
            return "boolean"
        if isinstance(v, (int, float)):
            t = "number"
            continue
        if isinstance(v, str) and re.match(r"^\d{4}-\d{2}-\d{2}$", v):
            t = "date"
            continue
        return "text"
    return t

