# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The standalone backend's applications: the check of a folder as the caller, and the versions the kit keeps (in memory, per process).

The check is the server's (``GenUiAppCheck``) in the kit: the folder stands (:mod:`apps`), every layer it uses is on the caller's card
(``RGK-214``, with the ladder and the code rules of :mod:`card`), every table it reads was offered (``RGK-111``), every action it lists is
offered (``RGK-203``), code panels carry ``why`` and a bundle (``RGK-213``); then the compiler's ``checkApp`` where the engine is present
(``compiled`` says whether it ran: without it the answer is the host's checks only, never a statement of trust).

Versions are named by content (:func:`apps.version_hash`). A preview is **ephemeral** (the author only, ``board_ttl_minutes``); a stored
version is a **draft** of its author. Proposing, approving and promoting are a person's in the host's own screens (token-never): the kit
offers :meth:`AppStore.propose` and :meth:`AppStore.approve` to that host, never to a tool, and approval refuses the proposer (four eyes)
and a stale base."""
from __future__ import annotations

import threading
import time
from typing import Any, Dict, List, Optional

from . import actions as actions_mod
from . import apps, card, checker
from .settings import settings

EPHEMERAL, DRAFT, PROPOSED, APPROVED, REJECTED, RETIRED = "ephemeral", "draft", "proposed", "approved", "rejected", "retired"


def offered_tables() -> List[str]:
    from .backends import standalone
    from . import sources
    sources.ensure()
    return sorted(standalone._TABLES)


def check(files: Dict[str, str], provenance: Optional[Dict[str, str]] = None, who_permissions: Optional[List[str]] = None) -> Dict[str, Any]:
    """``{ok, problems, compiled, compiled_note?, capability?, version?, lock?}`` as the server answers POST /apps/check."""
    s = settings()
    perms = who_permissions if who_permissions is not None else card.permissions()
    lim = apps.Limits(pages=s.max_app_pages, panels=s.max_panels, files=s.max_app_files, file_bytes=s.max_app_file_bytes)
    folder, problems = apps.read(files, lim)
    if folder is None:
        return {"ok": False, "problems": problems, "compiled": False, "compiled_note": _NOTE}
    ctx = checker.layer_context()
    for path, root in folder.roots.items():
        if path.startswith("tests/"):
            continue
        for p in card.generated_check(root, ctx):
            problems.append({"code": p["code"], "severity": "error", "message": p["message"], "file": path, "path": p["path"], "fix": p["fix"]})
    per_page: Dict[str, int] = {}
    for c in folder.capability["code"]:
        per_page[c["file"]] = per_page.get(c["file"], 0) + 1
        if not c["why"].strip():
            problems.append(apps._problem("RGK-213", f"code panel '{c['panel']}' has no why: say what no element offers (the reviewer reads it)", c["file"]))
        if not c["bundle"].strip():
            problems.append(apps._problem("RGK-213", f"code panel '{c['panel']}' names no bundle", c["file"]))
    problems += [apps._problem("RGK-202", f"{n} code panels; at most {card.LIMITS['code_panels_per_page']} a page", f)
                 for f, n in per_page.items() if n > card.LIMITS["code_panels_per_page"]]
    mine = set(offered_tables())
    problems += [apps._problem("RGK-111", f"table '{t}' was not offered to you", _where(folder, t)) for t in folder.capability["tables"] if t not in mine]
    offered = {a["name"]: a for a in actions_mod.describe(perms)}
    app_file = f"{folder.capability['name']}.app.yaml"
    problems += [apps._problem("RGK-203", f"action '{a}' is not offered to you (describe_actions lists the ones you may use)", app_file, "/actions")
                 for a in folder.capability["actions"] if a not in offered]
    compiled = False
    eng = checker.engine()
    if eng is not None and not problems:
        compiled, more = _compile(eng, folder)
        problems += more
    out: Dict[str, Any] = {"ok": not problems, "problems": problems, "compiled": compiled}
    if not compiled:
        out["compiled_note"] = _NOTE
    out["capability"] = folder.capability
    if not problems:
        pins = {a: {"contract": apps.sha256(repr(sorted(offered[a]["input"].items())))} for a in folder.capability["actions"]}
        lock = apps.lock(folder, pins, {k: None for k in folder.capability["kinds"]}, dict(provenance or {}))
        out["version"] = apps.version_hash(folder.files, lock)
        out["lock"] = lock
    return out


_NOTE = "the host's checks only: the compiler of application levels did not run here"


def _compile(eng: Any, folder: apps.Folder):
    """The compiler's whole-application check (``app`` with ``check: whole``) on V8; (ran, problems)."""
    app_file = f"{folder.capability['name']}.app.yaml"
    try:
        with checker._elock:
            r = eng._call("app", {"app": folder.files[app_file], "file": app_file, "check": "whole",
                                  "files": {p: t for p, t in folder.files.items() if p.endswith(".sutra.yaml")}})
    except Exception:  # noqa: BLE001 - a bundle without the application levels: the host's checks only
        return False, []
    out = []
    for p in r.get("problems") or []:
        if p.get("severity", "error") == "error":
            out.append({"code": p.get("code", "RCH-2000"), "severity": "error", "message": p.get("message", ""), "file": p.get("file", ""),
                        "path": p.get("path", "")})
    return True, out


def _where(folder: apps.Folder, table: str) -> str:
    return next((p for p, t in folder.files.items() if p.startswith("pages/") and table in t), f"{folder.capability['name']}.app.yaml")


class AppStore:
    """Versions by hash. Nothing per person is shared: every read is filtered by author or state."""

    def __init__(self):
        self.versions: Dict[str, Dict[str, Any]] = {}
        self.lock = threading.Lock()

    def _sweep(self) -> None:
        now = time.time()
        for h in [h for h, v in self.versions.items() if v["state"] == EPHEMERAL and v["expires"] < now]:
            self.versions.pop(h)

    def put(self, who: str, checked: Dict[str, Any], files: Dict[str, str], state: str, base: Optional[str], note: str = "") -> Dict[str, Any]:
        """Keeps a checked folder as ``ephemeral`` (a preview) or ``draft``; the same content kept again answers the kept version."""
        s = settings()
        name = checked["capability"]["name"]
        with self.lock:
            self._sweep()
            approved = self._approved(name)
            if state == DRAFT and approved is not None and base != approved["version"]:
                raise ValueError("RGK-217:" + (f"the application '{name}' has an approved version {approved['version']}: a draft names it as "
                                               "its base (base)" if base is None else f"base {base} is not the approved version (stale)"))
            h = checked["version"]
            prior = self.versions.get(h)
            if prior is not None and prior["author"] == who and (prior["state"] == state or state == EPHEMERAL):
                return prior
            if len(self.versions) >= s.max_apps:
                raise ValueError(f"RGK-202:at most {s.max_apps} application versions here; delete a draft first")
            v = {"app": name, "version": h, "state": state, "author": who, "base": base, "note": note[:400], "files": {k: files[k] for k in sorted(files) if k != apps.LOCK}, "lock": checked["lock"], "capability": checked["capability"],
                 "created": time.time(), "expires": time.time() + s.board_ttl_minutes * 60 if state == EPHEMERAL else None}
            self.versions[h] = v
            return v

    def _approved(self, name: str) -> Optional[Dict[str, Any]]:
        return next((v for v in self.versions.values() if v["app"] == name and v["state"] == APPROVED), None)

    def get(self, who: str, name: str, version: str) -> Optional[Dict[str, Any]]:
        with self.lock:
            self._sweep()
            v = self.versions.get(version)
        if v is None or v["app"] != name or not self.may_see(who, v):
            return None
        return v

    @staticmethod
    def may_see(who: str, v: Dict[str, Any]) -> bool:
        return v["author"] == who or v["state"] in (PROPOSED, APPROVED)

    def list(self, who: str) -> Dict[str, List[Dict[str, Any]]]:
        with self.lock:
            self._sweep()
            vs = sorted(self.versions.values(), key=lambda v: -v["created"])
        out: Dict[str, List[Dict[str, Any]]] = {}
        for v in vs:
            if self.may_see(who, v):
                out.setdefault(v["app"], []).append(v)
        return out

    def approved(self, name: str) -> Optional[Dict[str, Any]]:
        with self.lock:
            return self._approved(name)

    # ---- a person's decisions (the host's own screens; never a tool) -----------------------------------------------------
    def propose(self, who: str, name: str, version: str) -> Dict[str, Any]:
        v = self.get(who, name, version)
        if v is None or v["author"] != who or v["state"] != DRAFT:
            raise ValueError("RGK-217:only the author proposes their own draft")
        v["state"] = PROPOSED
        return v

    def approve(self, who: str, name: str, version: str) -> Dict[str, Any]:
        v = self.get(who, name, version)
        if v is None or v["state"] != PROPOSED:
            raise ValueError("RGK-217:no proposed version of that name")
        if v["author"] == who:
            raise ValueError("RGK-217:four eyes: the author cannot approve their own proposal")
        with self.lock:
            prior = self._approved(name)
            if prior is not None and v["base"] != prior["version"]:
                raise ValueError("RGK-217:stale: the proposal's base is not the approved version")
            if prior is not None:
                prior["state"] = RETIRED
            v["state"] = APPROVED
        return v

    def clear(self) -> None:
        with self.lock:
            self.versions.clear()


STORE = AppStore()
