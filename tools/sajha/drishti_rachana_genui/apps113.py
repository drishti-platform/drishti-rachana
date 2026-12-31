# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The generated path of level 1.13 (spec/1/LEVEL-1.13.md 2.21.15): the host's refusals of a generated page of an application, beside
the language's own codes (the compiler's).

- ``RGK-250`` a ``file`` field without an upload contract, or one the application's ``actions:`` does not list (at the field, or its ``upload``).
- ``RGK-251`` a ``drop``, ``move`` or ``reorder`` list that ends in neither a ``host:`` nor a state write (at the trigger).
- ``RGK-252`` a ``form.bulk`` or an ``each:`` whose contract's ``records`` input allows more records than the site's limit for generated
  applications (default 200; a records input without ``max`` allows any number).
- ``RGK-253`` a ``job:`` entry with ``scope: all`` where the application's ``requires`` lacks the contract's ``watch`` (at the ``scope``).
- ``RGK-254`` ``links:`` naming an application the author cannot open (at the entry of ``links``, in the application document).

The shared cases are spec/1/genui/generated-apps-1-13-cases.json; a Drishti server's generated-path rules read the same file."""
from __future__ import annotations

from typing import Any, Dict, Iterable, List, Optional

BULK_MAX_DEFAULT = 200
CODES = {
    "RGK-250": "a file field needs an upload contract the application lists in actions:",
    "RGK-251": "a drag list must end in a host: action or a state write",
    "RGK-252": "a bulk change larger than this site allows for generated applications: use a contract with a smaller max",
    "RGK-253": "scope: all needs the contract's watch permission in the application's requires",
    "RGK-254": "a link to an application you cannot open",
}
_DRAG = ("drop", "move", "reorder")


def _walk(node: Any, path: str):
    """Every mapping of ``node`` with its JSON Pointer, the node first."""
    if isinstance(node, dict):
        yield node, path
        for k, v in node.items():
            yield from _walk(v, f"{path}/{str(k).replace('~', '~0').replace('/', '~1')}")
    elif isinstance(node, list):
        for i, v in enumerate(node):
            yield from _walk(v, f"{path}/{i}")


def _ends_in_a_write(effects: Any) -> bool:
    if not isinstance(effects, list) or not effects or not isinstance(effects[-1], dict):
        return False
    last = effects[-1]
    if isinstance(last.get("host"), str):
        return True
    if isinstance(last.get("set"), dict) and "state" in last["set"]:
        return True
    return isinstance(last.get("toggle"), str) or isinstance(last.get("clear"), str)


def _records_max(contract: Optional[Dict[str, Any]]) -> Optional[float]:
    """The most records the contract's records input allows (inf without max); None when it has none or is unknown."""
    if not isinstance(contract, dict):
        return None
    for d in (contract.get("input") or {}).values():
        if isinstance(d, dict) and d.get("type") == "records":
            m = d.get("max")
            return float(m) if isinstance(m, (int, float)) and not isinstance(m, bool) else float("inf")
    return None


def generated_app_check(doc: Any, app: Optional[Dict[str, Any]], contracts: Dict[str, Dict[str, Any]], bulk_max: Optional[int] = None,
                        author_apps: Optional[Iterable[str]] = None) -> List[Dict[str, Any]]:
    """The 1.13 refusals of one generated page ``doc`` of application ``app`` (its document, parsed). ``contracts``: name -> contract as the
    host's resolver serves it; ``bulk_max``: the site's limit (``drishti.genui.bulk.max-records``, default 200); ``author_apps``: the
    applications the author may open (None: every one). Problems are ``{code, severity, message, path, file?}``; ``file`` names the
    application document when the problem is there."""
    out: List[Dict[str, Any]] = []
    limit = BULK_MAX_DEFAULT if bulk_max is None else bulk_max
    app = app if isinstance(app, dict) else {}
    listed = set(app.get("actions") or [])

    def no(code: str, message: str, path: str, file: Optional[str] = None) -> None:
        p = {"code": code, "severity": "error", "message": message, "path": path, "fix": {"hint": CODES[code]}}
        if file:
            p["file"] = file
        out.append(p)

    if isinstance(doc, dict):
        for node, at in _walk(doc, ""):
            if node.get("type") == "file" and "id" in node:                   # a field of a form, a flow step or a grid
                up = node.get("upload")
                if not isinstance(up, str):
                    no("RGK-250", f"the file field '{node.get('id')}' names no upload contract: a generated page has no unnamed upload door", at)
                elif up not in listed:
                    no("RGK-250", f"the upload contract '{up}' is not in the application's actions:", at + "/upload")
            on = node.get("on")
            if isinstance(on, dict):
                for t in _DRAG:
                    lst = on.get(t)
                    effects = lst.get("do") if t == "drop" and isinstance(lst, dict) else lst
                    if lst is not None and not _ends_in_a_write(effects):
                        no("RGK-251", f"the {t} list ends in neither a host: action nor a state write: a drag that does nothing misleads",
                           f"{at}/on/{t}")
            form = node.get("form")
            if isinstance(form, dict) and isinstance(form.get("bulk"), str):
                n = _records_max(contracts.get(form["bulk"]))
                if n is not None and n > limit:
                    no("RGK-252", f"the contract {form['bulk']} takes up to {'any number of' if n == float('inf') else int(n)} records; generated "
                       f"applications here take at most {limit}", at + "/form/bulk")
            if isinstance(node.get("host"), str) and isinstance(node.get("with"), dict):
                for k, v in node["with"].items():
                    if isinstance(v, dict) and "each" in v:
                        n = _records_max(contracts.get(node["host"]))
                        if n is not None and n > limit:
                            no("RGK-252", f"the contract {node['host']} takes up to {'any number of' if n == float('inf') else int(n)} records; "
                               f"generated applications here take at most {limit}", f"{at}/with/{k}/each")
        data = doc.get("data")
        if isinstance(data, dict):
            requires = set(app.get("requires") or [])
            for name, entry in data.items():
                if isinstance(entry, dict) and isinstance(entry.get("job"), str) and entry.get("scope") == "all":
                    watch = (contracts.get(entry["job"]) or {}).get("watch")
                    if isinstance(watch, str) and watch not in requires:
                        no("RGK-253", f"scope: all lists every run of {entry['job']}, and only holders of {watch} see them: add it to the "
                           "application's requires or use scope: mine", f"/data/{name}/scope")
    if author_apps is not None and app.get("app"):
        mine = set(author_apps)
        for i, link in enumerate(app.get("links") or []):
            target = str(link).split("@", 1)[0]
            if target not in mine:
                no("RGK-254", f"the application '{target}' is not one you can open", f"/links/{i}", f"{app['app']}.app.yaml")
    return out
