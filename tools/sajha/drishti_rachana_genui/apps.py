# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""An application as an artifact (level 1.10, 2.18.1; GENUI_GUIDE "Applications"): a folder of text files, never a row.

``<name>.app.yaml`` (header ``app:``), its pages ``pages/<sutra>.sutra.yaml`` and its scenarios ``tests/<name>.scenario.yaml``; ``app.lock``
is written by the host, never taken from a sender. This module is the kit's reading of a folder, the same rules a Drishti server applies
(``GenUiAppFolder``, ``GenUiScenario``) so that the two backends answer alike:

* :func:`read` says what cannot stand (``RCH-2140``/``2141``, ``RGK-110`` rows or an address, ``RGK-202`` limits) and gives the capability:
  name, level, title, requires, pages, tables read, actions, layers, non-Core kinds, code panels;
* :func:`lock`, :func:`version_hash` name a version by its content (each path, its length and its text, in path order, with the lock);
* :func:`diff` compares two versions as data for a review screen (capability added/removed, files, ``widens``);
* :func:`read_scenario` reads a scenario in the one format of ``eval/apps``;
* :func:`inspect` answers the structure an agent may see: pages, routes, navigation, state names and types, panels, bindings, events and
  actions; no value and no row.

The language itself (every expression, route and effect) is the compiler's ``checkApp``; this module does the host's part only."""
from __future__ import annotations

import difflib
import hashlib
import json
import re
from dataclasses import dataclass, field
from typing import Any, Dict, Iterable, List, Optional, Tuple

import yaml

LOCK = "app.lock"
LOCK_FORMAT = 1
NAME = re.compile(r"^[a-z][a-z0-9-]{1,63}$")
PATH = re.compile(r"^(?:([a-z][a-z0-9-]{1,63})\.app\.yaml|pages/([A-Za-z0-9][A-Za-z0-9_-]{0,63})\.sutra\.yaml"
                  r"|tests/([A-Za-z0-9][A-Za-z0-9_-]{0,63})\.scenario\.yaml)$")
PAGE_REF = re.compile(r"^([A-Za-z0-9][A-Za-z0-9_-]{0,63})@([1-9][0-9]{0,9})$")
LEVEL = re.compile(r"^rachana:\s*[\"']?([0-9]+)(?:\.([0-9]+))?[\"']?\s*(?:#.*)?$", re.M)
SCREEN_KEYS = {"panels", "controls", "data", "strip", "layout", "overlays", "page", "args", "let", "functions", "keys", "phone", "refresh",
               "on", "sutra"}
PANEL_LISTS = ("panels", "overlays", "steps", "tabs")
LAYERS = ("sutra", "elements", "code")
VERSION = re.compile(r"^[0-9a-f]{64}$")


#: Nesting a file may have (the server's reader: SnakeYAML's nesting depth limit 40)
MAX_DEPTH = 40


class _Loader(yaml.SafeLoader):
    """``on`` is a key in Rachana, not YAML 1.1's boolean; aliases and repeated keys are refused (as the server's reader does); a date stays
    text (no timestamp resolver: an unquoted date is the text the author wrote, as JSON carries it); nesting past :data:`MAX_DEPTH` and a
    key that is not a scalar are refused."""

    def compose_node(self, parent, index):  # noqa: D401 - yaml's hook
        if self.check_event(yaml.AliasEvent):
            raise yaml.YAMLError("aliases are refused")
        self._depth = getattr(self, "_depth", 0) + 1
        try:
            if self._depth > MAX_DEPTH:
                raise yaml.YAMLError(f"nested deeper than {MAX_DEPTH}")
            return super().compose_node(parent, index)
        finally:
            self._depth -= 1

    def construct_mapping(self, node, deep=False):
        seen = set()
        for k, _ in node.value:
            if not isinstance(k, yaml.ScalarNode):
                raise yaml.YAMLError("a key is a word, not a list or a map")
            key = k.value
            if key in seen:
                raise yaml.YAMLError(f"repeated key {key!r}")
            seen.add(key)
        return super().construct_mapping(node, deep)


_Loader.yaml_implicit_resolvers = {k: [(t, r) for t, r in v if t not in ("tag:yaml.org,2002:bool", "tag:yaml.org,2002:timestamp")]
                                   for k, v in yaml.SafeLoader.yaml_implicit_resolvers.items()}
_Loader.add_implicit_resolver("tag:yaml.org,2002:bool", re.compile(r"^(?:true|false)$"), list("tf"))


class Unreadable(ValueError):
    """A file that cannot stand as YAML here, whatever the cause (syntax, aliases, repeated or list keys, depth, a number too large)."""


def load_yaml(text: str) -> Any:
    """One file read as the server reads it; any failure is :class:`Unreadable` (said as RCH-2001), never another exception."""
    try:
        return yaml.load(text, Loader=_Loader)
    except Exception as e:  # noqa: BLE001 - YAMLError, ValueError (a huge integer), TypeError, RecursionError: all one refusal
        first = (str(e).splitlines() or [type(e).__name__])[0]
        raise Unreadable(first[:200]) from e


@dataclass
class Limits:
    """The most pages, panels, files and bytes an application folder may have."""
    pages: int = 12
    panels: int = 60
    files: int = 64
    file_bytes: int = 65536


@dataclass
class Folder:
    """An application folder as read: its files, page roots and the capability they ask for."""
    files: Dict[str, str]
    roots: Dict[str, Any]
    capability: Dict[str, Any]


def _problem(code: str, message: str, file: str = "", path: str = "") -> Dict[str, Any]:
    return {"code": code, "severity": "error", "message": message, "file": file, "path": path}


def level(text: str) -> Optional[str]:
    """The language level a document declares, or None."""
    m = LEVEL.search(text or "")
    return None if not m else m.group(1) + ("" if m.group(2) is None else "." + m.group(2))


def at_least(lv: str, major: int, minor: int) -> bool:
    """Whether a level is at or above major.minor."""
    p = lv.split(".")
    a, b = int(p[0]), int(p[1]) if len(p) > 1 else 0
    return a > major or (a == major and b >= minor)


def plain_text(s: str) -> bool:
    """Whether a text has no control characters other than tab and line ends."""
    return not any((ord(c) < 0x20 and c not in "\t\n\r") or ord(c) == 0x7F for c in s)


def strs(o: Any) -> List[str]:
    """A value as a list of strings: a list, one non-blank string, or empty."""
    if isinstance(o, list):
        return [str(x) for x in o]
    if isinstance(o, str) and o.strip():
        return [o]
    return []


def used_layers(root: Any) -> List[str]:
    """The layers a Sutra uses: the profiles it claims and the kinds of its panels, whichever says more (as the server's GenUiLayers.used)."""
    s = {"sutra"}
    if isinstance(root, dict):
        for p in root.get("profiles") or [] if isinstance(root.get("profiles"), list) else []:
            if str(p).strip() in ("elements", "code"):
                s.add(str(p).strip())
        for k, v in root.items():
            if k in PANEL_LISTS:
                _layer_panels(v, s)
    return [x for x in LAYERS if x in s]


def _layer_panels(lst: Any, out: set) -> None:
    if not isinstance(lst, list):
        return
    for p in lst:
        if not isinstance(p, dict):
            continue
        k = p.get("kind")
        if isinstance(k, str):
            if k.startswith("el."):
                out.add("elements")
            elif k == "code":
                out.add("code")
        for kk, v in p.items():
            if kk in PANEL_LISTS:
                _layer_panels(v, out)
            elif kk == "form" and isinstance(v, dict):
                _layer_panels(v.get("steps"), out)


def read(sent: Dict[str, str], limits: Optional[Limits] = None, host_kinds: Iterable[str] = ()) -> Tuple[Optional[Folder], List[dict]]:
    """A sent folder read as a host reads it: (the folder with its capability, or None; the problems)."""
    lim = limits or Limits()
    out: List[dict] = []
    if not sent:
        return None, [_problem("RCH-2140", "an application is a folder: <name>.app.yaml and its pages as pages/<sutra>.sutra.yaml")]
    files: Dict[str, str] = {}
    app_file = None
    for path in sorted(sent):
        text = sent[path]
        if path == LOCK:
            continue
        m = PATH.match(path or "")
        if not m:
            out.append(_problem("RGK-202", f"'{path}' is not a file of an application: <name>.app.yaml, pages/<sutra>.sutra.yaml or "
                                "tests/<name>.scenario.yaml", path))
            continue
        if not isinstance(text, str):
            out.append(_problem("RGK-202", f"'{path}' has no text", path))
            continue
        if len(text.encode("utf-8")) > lim.file_bytes:
            out.append(_problem("RGK-202", f"'{path}' is larger than {lim.file_bytes} bytes", path))
            continue
        if not plain_text(text):
            out.append(_problem("RGK-202", f"'{path}' is not plain text (an application is text only)", path))
            continue
        if m.group(1):
            if app_file:
                out.append(_problem("RCH-2140", f"one application document in a folder: {app_file} and {path}", path))
                continue
            app_file = path
        files[path] = text
    if len(files) > lim.files:
        out.append(_problem("RGK-202", f"{len(files)} files; at most {lim.files}"))
    if app_file is None:
        out.append(_problem("RCH-2140", "the folder has no application document <name>.app.yaml"))
    if out:
        return None, out
    roots: Dict[str, Any] = {}
    for path, text in files.items():
        try:
            root = load_yaml(text)
        except Unreadable as e:
            out.append(_problem("RCH-2001", f"'{path}' is not readable YAML ({e}; aliases, repeated keys and nesting past {MAX_DEPTH} "
                                "are refused)", path))
            continue
        if not isinstance(root, dict):
            out.append(_problem("RCH-2001", f"'{path}' is not a YAML mapping", path))
        else:
            roots[path] = root
    if out:
        return None, out
    cap = _application(app_file, files, roots, lim, set(host_kinds), out)
    return (None if out or cap is None else Folder(files, roots, cap)), out


def _application(app_file: str, files: Dict[str, str], roots: Dict[str, Any], lim: Limits, host_kinds: set, out: List[dict]) -> Optional[dict]:
    doc = roots[app_file]
    file_name = app_file[: -len(".app.yaml")]
    name = doc.get("app")
    if not isinstance(name, str) or not NAME.match(name):
        out.append(_problem("RCH-2020", "app: must be the application's name ([a-z][a-z0-9-], 2 to 64 characters)", app_file, "/app"))
        return None
    if name != file_name:
        out.append(_problem("RCH-2140", f"the file of the application '{name}' is {name}.app.yaml", app_file, "/app"))
    lv = level(files[app_file])
    if lv is None or not at_least(lv, 1, 10):
        out.append(_problem("RCH-2008", "an application document declares rachana: 1.10 or later", app_file, "/rachana"))
    for k in doc:
        if str(k) in SCREEN_KEYS:
            out.append(_problem("RCH-2140", f"an application holds no {k}: (that belongs in a page)", app_file, f"/{k}"))
    pages_map = doc.get("pages")
    if not isinstance(pages_map, dict) or not pages_map:
        out.append(_problem("RCH-2140", f"an application has pages: (1 to {lim.pages} here)", app_file, "/pages"))
        return None
    if len(pages_map) > lim.pages:
        out.append(_problem("RGK-202", f"{len(pages_map)} pages; at most {lim.pages} here", app_file, "/pages"))
    pages, named, tables, kinds, code = [], set(), set(), set(), []
    layers = set(used_layers(doc))
    for pid, page in pages_map.items():
        pid = str(pid)
        at = f"/pages/{pid}"
        if not isinstance(page, dict) or not isinstance(page.get("sutra"), str):
            out.append(_problem("RCH-2141", f"page '{pid}' needs sutra: <name>@<version>", app_file, at))
            continue
        ref = page["sutra"]
        rm = PAGE_REF.match(ref)
        if not rm:
            out.append(_problem("RCH-2141", f"page '{pid}': sutra must be <name>@<version>, not '{ref}'", app_file, at + "/sutra"))
            continue
        file = f"pages/{rm.group(1)}.sutra.yaml"
        sutra = roots.get(file)
        if not isinstance(sutra, dict):
            out.append(_problem("RCH-2141", f"page '{pid}' names {ref}, which is not in the folder ({file})", app_file, at + "/sutra"))
            continue
        named.add(file)
        v = 1 if sutra.get("version") is None else sutra.get("version")
        if rm.group(1) != sutra.get("sutra") or rm.group(2) != str(v):
            out.append(_problem("RCH-2141", f"{file} is {sutra.get('sutra')}@{v}, not {ref}", file, "/sutra"))
        if name != sutra.get("app"):
            out.append(_problem("RCH-2141", f"{file} is a page of the application '{name}': it declares app: {name}", file, "/app"))
        _page(file, sutra, lim, tables, kinds, code, out)
        layers.update(used_layers(sutra))
        pages.append({"id": pid, "sutra": ref, "file": file, "requires": page.get("requires") if isinstance(page.get("requires"), str) else None})
    for f in files:
        if f.startswith("pages/") and f not in named:
            out.append(_problem("RCH-2141", f"{f} is not a page of the application: name it in pages: or leave it out", f))
        elif f.startswith("tests/"):
            _no_rows(roots.get(f), f, "", out)
    non_core = sorted(k for k in kinds if k.startswith("el.") or k == "code" or k in host_kinds)
    return {"name": name, "level": lv or "", "title": doc.get("title") if isinstance(doc.get("title"), str) else name,
            "requires": strs(doc.get("requires")), "pages": pages, "tables": sorted(tables), "actions": strs(doc.get("actions")),
            "layers": [x for x in LAYERS if x in layers], "kinds": non_core, "code": code}


def _page(file: str, sutra: dict, lim: Limits, tables: set, kinds: set, code: list, out: List[dict]) -> None:
    data = sutra.get("data")
    if isinstance(data, dict):
        for k, entry in data.items():
            at = f"/data/{k}"
            if not isinstance(entry, dict) or "url" in entry:
                out.append(_problem("RGK-110", f"data entry '{k}' reads an address; a page reads the tables it was offered only "
                                    "({ table: <name> })", file, at))
            elif "rows" in entry or "record" in entry:
                out.append(_problem("RGK-110", f"data entry '{k}' writes rows; an application never holds a row: name an offered table "
                                    "({ table: <name> })", file, at))
            elif isinstance(entry.get("table"), str):
                tables.add(entry["table"])
    _sources(sutra, tables)
    count = [0]
    for k, v in sutra.items():
        if k in PANEL_LISTS:
            _panels(file, v, kinds, code, count)
    if count[0] > lim.panels:
        out.append(_problem("RGK-202", f"{count[0]} panels; at most {lim.panels} a page here", file, "/panels"))


def _panels(file: str, lst: Any, kinds: set, code: list, count: list) -> None:
    if not isinstance(lst, list):
        return
    for p in lst:
        if isinstance(p, dict):
            count[0] += 1
            k = p.get("kind")
            if isinstance(k, str):
                kinds.add(k)
                if k == "code":
                    code.append({"file": file, "panel": str(p.get("id", "")), "bundle": str(p.get("bundle", "")), "why": str(p.get("why", ""))})
            for kk, v in p.items():
                if kk in PANEL_LISTS:
                    _panels(file, v, kinds, code, count)


def _sources(node: Any, tables: set) -> None:
    if isinstance(node, dict):
        for k, v in node.items():
            if k == "source" and isinstance(v, dict) and isinstance(v.get("table"), str):
                tables.add(v["table"])
            else:
                _sources(v, tables)
    elif isinstance(node, list):
        for x in node:
            _sources(x, tables)


def _no_rows(node: Any, file: str, path: str, out: List[dict]) -> None:
    if isinstance(node, dict):
        for k, v in node.items():
            if k in ("rows", "record") and isinstance(v, (list, dict)):   # held data; a scalar under expect is an assertion (rows: 5)
                out.append(_problem("RGK-110", f"a scenario holds no {k}: its data is made by the host from the contracts' sample rows", file,
                                    f"{path}/{k}"))
            else:
                _no_rows(v, file, f"{path}/{k}", out)
    elif isinstance(node, list):
        for i, v in enumerate(node):
            _no_rows(v, file, f"{path}/{i}", out)


# ---- lock, hash, diff -------------------------------------------------------------------------------------------------------

def sha256(s: str) -> str:
    """The hex SHA-256 of a text's UTF-8 bytes."""
    return hashlib.sha256(s.encode("utf-8")).hexdigest()


def lock(folder: Folder, actions: Dict[str, Dict[str, str]], kinds: Dict[str, Optional[str]], provenance: Dict[str, str]) -> str:
    """The lock as text: deterministic (sorted keys, no time, no person), two-space indented JSON with a final line feed (\\n on every
    platform), as the server writes it."""
    cap = folder.capability
    m = {"lock": LOCK_FORMAT, "app": cap["name"],
         "levels": {p: level(t) for p, t in sorted(folder.files.items()) if level(t) is not None},
         "files": {p: sha256(t) for p, t in sorted(folder.files.items())},
         "layers": cap["layers"], "actions": dict(sorted(actions.items())), "kinds": dict(sorted(kinds.items())),
         "bundles": {f"{c['file']}#{c['panel']}": c["bundle"] for c in cap["code"]},
         "provenance": dict(sorted(provenance.items()))}
    return json.dumps(m, indent=2, sort_keys=True, ensure_ascii=False).replace("\r\n", "\n") + "\n"


def version_hash(files: Dict[str, str], lock_text: str) -> str:
    """A version's name: the SHA-256 of its files and lock (each path, its length in UTF-8 bytes and its text, in path order)."""
    d = hashlib.sha256()
    for path, text in sorted({**files, LOCK: lock_text}.items()):
        b = text.encode("utf-8")
        d.update(f"{path}\n{len(b)}\n".encode("utf-8"))
        d.update(b)
    return d.hexdigest()


def _delta(before: List[str], after: List[str]) -> dict:
    return {"added": sorted(x for x in after if x not in before), "removed": sorted(x for x in before if x not in after)}


def _code_line(c: dict) -> str:
    return f"{c['file']}#{c['panel']} bundle={c['bundle']} why={c['why']}"


#: The most line pairs the line diff compares after the common head and tail (beyond: the middle is shown removed then added)
MAX_DIFF_CELLS = 250_000


def line_diff(before: str, after: str) -> dict:
    """A changed file as lines: each row {op: same|removed|added, text, left?, right?} (the kit's form; the server's has the same ops).
    The common head and tail are matched first; a middle larger than :data:`MAX_DIFF_CELLS` line pairs is shown whole as removed then
    added (bounded work on any text a model sends)."""
    a, b = before.splitlines(), after.splitlines()
    head = 0
    while head < len(a) and head < len(b) and a[head] == b[head]:
        head += 1
    tail = 0
    while tail < len(a) - head and tail < len(b) - head and a[-1 - tail] == b[-1 - tail]:
        tail += 1
    rows = [{"op": "same", "text": a[i], "left": i + 1, "right": i + 1} for i in range(head)]
    ma, mb = a[head:len(a) - tail], b[head:len(b) - tail]
    if len(ma) * len(mb) > MAX_DIFF_CELLS:
        ops = [("replace", 0, len(ma), 0, len(mb))]
    else:
        ops = difflib.SequenceMatcher(a=ma, b=mb, autojunk=False).get_opcodes()
    for tag, i1, i2, j1, j2 in ops:
        i1, i2, j1, j2 = i1 + head, i2 + head, j1 + head, j2 + head
        if tag == "equal":
            rows += [{"op": "same", "text": a[i], "left": i + 1, "right": j1 + (i - i1) + 1} for i in range(i1, i2)]
            continue
        rows += [{"op": "removed", "text": a[i], "left": i + 1} for i in range(i1, i2)]
        rows += [{"op": "added", "text": b[j], "right": j + 1} for j in range(j1, j2)]
    rows += [{"op": "same", "text": a[len(a) - tail + k], "left": len(a) - tail + k + 1, "right": len(b) - tail + k + 1} for k in range(tail)]
    return {"format": "lines", "rows": rows}


def diff(before_files: Optional[Dict[str, str]], before: Optional[dict], after_files: Dict[str, str], after: dict) -> dict:
    """Two versions compared, as data: capability added/removed per part, files added/removed/changed, ``widens``."""
    bf = before_files or {}
    b = before or {"pages": [], "tables": [], "actions": [], "layers": [], "kinds": [], "code": [], "requires": []}
    cap = {"pages": _delta([f"{p['id']} = {p['sutra']}" for p in b["pages"]], [f"{p['id']} = {p['sutra']}" for p in after["pages"]]),
           "tables": _delta(b["tables"], after["tables"]), "actions": _delta(b["actions"], after["actions"]),
           "layers": _delta(b["layers"], after["layers"]), "kinds": _delta(b["kinds"], after["kinds"]),
           "code": _delta([_code_line(c) for c in b["code"]], [_code_line(c) for c in after["code"]]),
           "requires": _delta(b["requires"], after["requires"])}
    changed = [{"file": p, "diff": line_diff(bf[p], after_files[p])} for p in sorted(after_files) if p in bf and bf[p] != after_files[p]]
    files = {"added": sorted(p for p in after_files if p not in bf), "removed": sorted(p for p in bf if p not in after_files), "changed": changed}
    widens = any(cap[k]["added"] for k in ("tables", "actions", "layers", "kinds", "code"))
    return {"capability": cap, "files": files, "widens": widens}


# ---- scenarios (the one format: eval/apps, GenUiScenario) --------------------------------------------------------------------

VERBS = {"open": set(), "follow": {"panel", "row"}, "click": {"panel", "row"}, "edit": {"panel", "row", "field", "value"},
         "set": {"control", "value"}, "submit": {"panel", "values"}, "next": {"panel", "values"}, "complete": {"panel", "values"},
         "action": set(), "leave": set(), "close": set(), "as": set()}
EXPECT = {"page", "panel", "state", "rows", "cell", "outcome", "dryRun", "args", "overlay", "navigation", "open", "step", "draft", "status",
          "confirmation", "scenario", "file"}
OUTCOMES = {"sent", "refused", "confirm", "cancelled"}
MAX_STEPS = 200


def read_scenario(file: str, text: str) -> dict:
    """``{file, name, steps, ok, problems}``; every problem names its step (from 1)."""
    problems: List[str] = []
    try:
        root = load_yaml(text)
    except Unreadable as e:
        return {"file": file, "name": "", "steps": [], "ok": False, "problems": [f"it does not read as YAML: {e}"]}
    if not isinstance(root, dict):
        return {"file": file, "name": "", "steps": [], "ok": False, "problems": ["a scenario is a map {scenario, steps}"]}
    problems += [f"'{k}' is not part of a scenario (scenario, about, steps)" for k in root if k not in ("scenario", "steps", "about")]
    name = str(root.get("scenario") or "").strip()
    if not name:
        problems.append("the scenario has no name (scenario:)")
    steps: List[dict] = []
    lst = root.get("steps")
    if not isinstance(lst, list) or not lst:
        problems.append("the scenario has no steps (steps: [..])")
    elif len(lst) > MAX_STEPS:
        problems.append(f"at most {MAX_STEPS} steps")
    else:
        for i, s in enumerate(lst, 1):
            if isinstance(s, dict):
                steps.append(s)
                _step(i, s, problems)
            else:
                problems.append(f"step {i}: a step is a map with one verb or an expect")
    if steps and "open" not in steps[0] and "as" not in steps[0]:
        problems.append("step 1: a scenario starts by opening a page (open: <page>), or with as: <role> then open")
    return {"file": file, "name": name, "steps": steps, "ok": not problems, "problems": problems}


def _step(n: int, s: dict, problems: List[str]) -> None:
    verbs = []
    for k, v in s.items():
        if k == "expect":
            if not isinstance(v, dict) or not v:
                problems.append(f"step {n}: expect is a map of assertions ({', '.join(sorted(EXPECT))})")
                continue
            for ek, ev in v.items():
                if ek not in EXPECT:
                    problems.append(f"step {n}: '{ek}' is not an assertion ({', '.join(sorted(EXPECT))})")
                elif ek == "outcome" and str(ev) not in OUTCOMES:
                    problems.append(f"step {n}: outcome is one of {', '.join(sorted(OUTCOMES))}")
                elif ek == "dryRun" and ev is not True:
                    problems.append(f"step {n}: dryRun is always true in a driven session (no write is ever made)")
        elif k in VERBS:
            verbs.append(k)
            keys = VERBS[k]
            if not keys:
                if k == "leave" and v is True:
                    continue
                if not isinstance(v, str) or not v.strip():
                    problems.append(f"step {n}: {k} takes a name")
            elif isinstance(v, dict):
                problems += [f"step {n}: '{vk}' is not part of {k} ({', '.join(sorted(keys))})" for vk in v if vk not in keys]
                if "panel" in v and not isinstance(v["panel"], str):
                    problems.append(f"step {n}: {k}.panel names a panel")
                if "row" in v and not (isinstance(v["row"], int) and not isinstance(v["row"], bool) and v["row"] >= 1):
                    problems.append(f"step {n}: {k}.row is a row number from 1 (of the synthetic rows)")
                if "values" in v and not isinstance(v["values"], dict):
                    problems.append(f"step {n}: {k}.values is a map of field to value")
            else:
                problems.append(f"step {n}: {k} takes a map ({', '.join(sorted(keys))})")
        else:
            problems.append(f"step {n}: '{k}' is not a step ({', '.join(sorted(VERBS))}, expect)")
    if len(verbs) > 1:
        problems.append(f"step {n}: one verb a step ({', '.join(verbs)})")
    if not verbs and "expect" not in s:
        problems.append(f"step {n}: an empty step")


# ---- structure for an agent (inspect_app) -----------------------------------------------------------------------------------

def _walk(node: Any):
    if isinstance(node, dict):
        yield node
        for v in node.values():
            yield from _walk(v)
    elif isinstance(node, list):
        for v in node:
            yield from _walk(v)


def _panel_list(lst: Any, out: list, depth: int = 0) -> None:
    if not isinstance(lst, list):
        return
    for p in lst:
        if not isinstance(p, dict):
            continue
        item = {"id": str(p.get("id", "")), "kind": str(p.get("kind") or ("use" if "use" in p else "")), "depth": depth}
        if "use" in p:
            item["use"] = str(p["use"])
        reads = sorted({str(m["from"]) for m in _walk(p.get("with", {})) if isinstance(m.get("from"), str)})
        for key in ("data", "rows", "source"):
            if isinstance(p.get(key), str):
                reads.append(p[key])
        if reads:
            item["reads"] = sorted(set(reads))
        if isinstance(p.get("bind"), dict):
            item["binds"] = sorted(str(k) for k in p["bind"])
        if isinstance(p.get("on"), dict):
            item["on"] = sorted(str(k) for k in p["on"])
        for key in ("form", "flow"):
            if isinstance(p.get(key), dict):
                f = p[key]
                item[key] = {"action": f.get("action"), "fields": [str(x.get("id")) for x in f.get("fields", []) if isinstance(x, dict)],
                             "steps": [str(x.get("id")) for x in f.get("steps", []) if isinstance(x, dict)]}
        if isinstance(p.get("edit"), dict) or p.get("edit") is True:
            item["editable"] = True
        if p.get("kind") == "code":
            item["code"] = {"bundle": str(p.get("bundle", "")), "why": str(p.get("why", "")),
                            "reads": sorted(str(x) for x in (p.get("reads") or {})) if isinstance(p.get("reads"), (dict, list)) else [],
                            "emits": sorted(str(x) for x in (p.get("emits") or [])) if isinstance(p.get("emits"), (dict, list)) else []}
        out.append(item)
        for k in PANEL_LISTS:
            if k in p:
                _panel_list(p[k], out, depth + 1)


def _effects(node: Any) -> List[str]:
    """The effect verbs a page's effect lists use (go, submit, refresh, fire, export, copy, set, ...), once each."""
    verbs = set()
    for m in _walk(node):
        for k, v in m.items():
            if k == "on" and isinstance(v, (dict, list)):
                for lst in (v.values() if isinstance(v, dict) else [v]):
                    for e in lst if isinstance(lst, list) else []:
                        if isinstance(e, dict):
                            verbs.update(str(x) for x in e if x != "when")
    return sorted(verbs)


def _type_of(decl: Any) -> str:
    return str(decl.get("type", "")) if isinstance(decl, dict) else type(decl).__name__


def inspect(folder: Folder, problems: Optional[List[dict]] = None, view: Optional[dict] = None) -> dict:
    """The structure of an application: pages (route, requires, panels with kind, reads, binds, events, forms), navigation sections, state
    (name, type, shared, remember), events, actions, layers and problems. Names and types only: no value, no row, no text a page shows.
    ``view`` (the compiler's appView, when the engine ran) only adds what it says about pages and navigation, never values."""
    cap = folder.capability
    app_doc = folder.roots[next(p for p in folder.roots if p.endswith(".app.yaml"))]
    state = {}
    for name, d in (app_doc.get("state") or {}).items() if isinstance(app_doc.get("state"), dict) else []:
        state[str(name)] = {"type": _type_of(d), **{k: d[k] for k in ("shared", "remember") if isinstance(d, dict) and k in d}}
    nav = []
    for sec in app_doc.get("navigation") or app_doc.get("nav") or []:
        if isinstance(sec, dict):
            entries = sec.get("entries") or sec.get("pages") or []
            nav.append({"section": str(sec.get("label") or sec.get("section") or sec.get("title") or ""),
                        "pages": [str(x if not isinstance(x, dict) else x.get("page")) for x in entries
                                  if not isinstance(x, dict) or x.get("page")]})
    pages = []
    for p in cap["pages"]:
        root = folder.roots.get(p["file"], {})
        panels: list = []
        for k in PANEL_LISTS:
            if k in root:
                _panel_list(root[k], panels)
        page_state = {str(n): {"type": _type_of(d)} for n, d in (root.get("state") or {}).items()} if isinstance(root.get("state"), dict) else {}
        controls = [str(c.get("id")) for c in root.get("controls") or [] if isinstance(c, dict)]
        args = sorted(str(a) for a in (root.get("args") or {})) if isinstance(root.get("args"), dict) else []
        data = {str(k): ({"table": v["table"]} if isinstance(v, dict) and "table" in v else {"kind": "other"})
                for k, v in (root.get("data") or {}).items()} if isinstance(root.get("data"), dict) else {}
        pages.append({"id": p["id"], "sutra": p["sutra"], "file": p["file"], "requires": p["requires"], "args": args, "controls": controls,
                      "state": page_state, "data": data, "panels": panels, "overlays": sorted(str(k) for k in (root.get("overlays") or {}))
                      if isinstance(root.get("overlays"), dict) else [str(o.get("id")) for o in root.get("overlays") or [] if isinstance(o, dict)],
                      "on": sorted(str(k) for k in (root.get("on") or {})) if isinstance(root.get("on"), dict) else [],
                      "effects": _effects(root), "panel_count": len(panels)})
    out = {"app": cap["name"], "title": cap["title"], "level": cap["level"], "layers": cap["layers"], "requires": cap["requires"],
           "actions": cap["actions"], "tables": cap["tables"], "kinds": cap["kinds"], "state": state,
           "events": sorted(str(e) for e in (app_doc.get("events") or {})) if isinstance(app_doc.get("events"), dict) else [],
           "navigation": nav, "start": str(app_doc.get("start") or (cap["pages"][0]["id"] if cap["pages"] else "")), "pages": pages,
           "scenarios": sorted(p for p in folder.files if p.startswith("tests/")), "problems": problems or []}
    if view:
        out["compiled"] = True
    return out
