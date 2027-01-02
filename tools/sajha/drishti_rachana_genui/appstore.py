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
from typing import Any, Dict, Iterable, List, Optional, Tuple

from . import actions as actions_mod
from . import apps, apps113, card, checker
from .settings import settings

EPHEMERAL, DRAFT, PROPOSED, APPROVED, REJECTED, RETIRED = "ephemeral", "draft", "proposed", "approved", "rejected", "retired"
#: The kit's approver permission (the server's mayApprove): sees proposals and approves them in the host's own screen
APPROVER = "genui:approve"


def offered_tables() -> List[str]:
    """The names of the tables the standalone data sources offer."""
    from .backends import standalone
    from . import sources
    sources.ensure()
    return sorted(standalone._TABLES)


def limits() -> apps.Limits:
    """The standalone backend's limits of a folder (the settings), the one reading for its check and every later read of a kept version."""
    s = settings()
    return apps.Limits(pages=s.max_app_pages, panels=s.max_panels, files=s.max_app_files, file_bytes=s.max_app_file_bytes)


def check(files: Dict[str, str], provenance: Optional[Dict[str, str]] = None, who_permissions: Optional[List[str]] = None) -> Dict[str, Any]:
    """``{ok, problems, compiled, compiled_note?, capability?, version?, lock?}`` as the server answers POST /apps/check."""
    perms = who_permissions if who_permissions is not None else card.permissions()
    folder, problems = apps.read(files, limits())
    if folder is None:
        return {"ok": False, "problems": problems, "compiled": False, "compiled_note": _NOTE}
    ctx = checker.layer_context()
    contracts = {a["name"]: a for a in actions_mod.describe(perms)}
    for path, root in folder.roots.items():
        if path.startswith("tests/"):
            continue
        seen = set()
        found = card.generated_check(root, ctx)
        if not path.endswith(".app.yaml"):                                  # level 1.13 (2.21.15): uploads, drags, bulk changes, job lists
            found += apps113.generated_app_check(root, folder.roots.get(f"{folder.capability['name']}.app.yaml"), contracts)
        for p in found:
            seen.add((p["code"], p["path"]))
            problems.append({"code": p["code"], "severity": "error", "message": p["message"], "file": path, "path": p["path"], "fix": p["fix"]})
        problems += [{**p, "file": path, "fix": {"hint": card.CODES.get(p["code"], "")}}     # pages and the application document alike
                     for p in checker.app_page_check(folder.files[path], root) if (p["code"], p["path"]) not in seen]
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


def compiler_names(files: Dict[str, str]) -> Tuple[Dict[str, str], Dict[str, str]]:
    """The folder's pages under the compiler's names, and the way back (as the server's ``GenUiAppCompiler.folder``): a folder holds
    ``pages/<name>.sutra.yaml``; Rachana names a page ``<name>.v<N>.sutra.yaml`` (``N``: the page's ``version``, 1 when absent)."""
    pages: Dict[str, str] = {}
    back: Dict[str, str] = {}
    for path, text in files.items():
        if path.startswith("pages/") and path.endswith(".sutra.yaml"):
            stem = path[len("pages/"):-len(".sutra.yaml")]
            try:
                root = apps.load_yaml(text)
            except Exception:  # noqa: BLE001 - as the server: an unreadable page is version 1 (the folder check already refused it)
                root = None
            v = root.get("version") if isinstance(root, dict) else None
            name = f"{stem}.v{1 if v is None else v}.sutra.yaml"
            pages[name] = text
            back[name] = path
    return pages, back


def _has_app_levels(eng: Any) -> bool:
    """Whether the bundle reads the application levels (1.10 and later); an older bundle has no ``app`` call."""
    try:
        levels = (eng.levels() or {}).get("levels") or []
        return any(apps.LEVEL.match(f"rachana: {lv}") and apps.at_least(str(lv), 1, 10) for lv in levels)
    except Exception:  # noqa: BLE001 - a bundle that cannot say its levels is an older one
        return False


def _compile(eng: Any, folder: apps.Folder):
    """The compiler's whole-application check (``app`` with ``check: whole``) on V8; (ran, problems). Pages go under the compiler's names
    and every problem comes back under the folder's. A bundle without the application levels: the host's checks only (not compiled); any
    other failure of the engine is a problem (RCH-2001), never a pass."""
    app_file = f"{folder.capability['name']}.app.yaml"
    if not _has_app_levels(eng):
        return False, []
    pages, back = compiler_names(folder.files)
    back[app_file] = app_file
    try:
        with checker._elock:
            r = eng._call("app", {"app": folder.files[app_file], "file": app_file, "check": "whole", "files": pages})
    except Exception as e:  # noqa: BLE001 - the engine failed on this folder: said as a problem
        return False, [{"code": "RCH-2001", "severity": "error", "file": app_file, "path": "",
                        "message": f"the application could not be compiled ({type(e).__name__}): mend the folder or report it"}]
    out = []
    for p in r.get("problems") or []:
        if p.get("severity", "error") == "error":
            f = str(p.get("file", "") or app_file)
            out.append({"code": p.get("code", "RCH-2000"), "severity": "error", "message": p.get("message", ""), "file": back.get(f, f),
                        "path": p.get("path", "")})
    return True, out


def _where(folder: apps.Folder, table: str) -> str:
    return next((p for p, t in folder.files.items() if p.startswith("pages/") and table in t), f"{folder.capability['name']}.app.yaml")


def _refuse(message: str) -> ValueError:
    return ValueError("RGK-217:" + message)


class AppStore:
    """Versions by hash, as the server keeps them (``GenUiApps``). A preview or a draft is its author's own, kept under (author, hash): two
    people sending the same content each keep their own, and nobody's send replaces another's. A version a person decided (proposed,
    approved, rejected, retired) is kept once under its hash and is never overwritten by a send: the same content sent again answers it
    unchanged. Every read is filtered as the server's ``visible``: a draft only for its author; proposed and retired for the author and
    approvers (``genui:approve``); approved for whoever holds every permission it requires, its author and approvers."""

    def __init__(self):
        self.versions: Dict[Tuple[str, str], Dict[str, Any]] = {}
        self.lock = threading.Lock()

    def _sweep(self) -> None:
        now = time.time()
        for k in [k for k, v in self.versions.items() if v["state"] == EPHEMERAL and v["expires"] < now]:
            self.versions.pop(k)

    @staticmethod
    def _perms(perms: Optional[Iterable[str]]) -> set:
        return set(card.permissions() if perms is None else perms)

    def _find(self, who: str, name: str, version: str, perms: set) -> Optional[Dict[str, Any]]:
        v = self.versions.get((who, version)) or self.versions.get(("", version))
        if v is None or v["app"] != name or not self.may_see(who, v, perms):
            return None
        return v

    def put(self, who: str, checked: Dict[str, Any], files: Dict[str, str], state: str, base: Optional[str], note: str = "",
            perms: Optional[Iterable[str]] = None) -> Dict[str, Any]:
        """Keeps a checked folder as ``ephemeral`` (a preview) or ``draft`` of ``who``. The server's base rule for a draft: a name never stored
        takes no base; a name with an approved version needs a base (a stale one is refused when proposed, not here); a base is a version
        the caller can see. The same content kept again by its author answers the kept version (a preview never downgrades a draft; a draft
        sent again with another base takes that base: the second draft made before an approval is rebased, not stuck); content a person
        already decided answers that version unchanged."""
        s = settings()
        mine = self._perms(perms)
        name = checked["capability"]["name"]
        h = checked["version"]
        with self.lock:
            self._sweep()
            decided = self.versions.get(("", h))
            if decided is not None:
                if decided["app"] == name and self.may_see(who, decided, mine):
                    return decided
                raise _refuse("a version with exactly this content exists: change something and send again")
            if state == DRAFT:
                known = any(v["app"] == name and v["state"] != EPHEMERAL for v in self.versions.values())
                approved = self._approved(name)
                if base is not None and (not known or self._find(who, name, base, mine) is None):
                    raise _refuse(f"no version {base} of '{name}' for you here (base)")
                if base is None and approved is not None:
                    raise _refuse(f"the application '{name}' has an approved version {approved['version']}: a draft names it as its base (base)")
            own = self.versions.get((who, h))
            if own is not None:
                if state == DRAFT:
                    if own["state"] == EPHEMERAL:
                        own.update({"state": DRAFT, "expires": None, "note": note[:400]})
                    own["base"] = base
                return own
            kept = [v for v in self.versions.values() if v["author"] == who and v["state"] in (EPHEMERAL, DRAFT)]
            if len(kept) >= s.max_apps:
                previews = sorted((v for v in kept if v["state"] == EPHEMERAL), key=lambda v: v["created"])
                if not previews:
                    raise ValueError(f"RGK-202:at most {s.max_apps} drafts and previews a person here; delete a draft first")
                self.versions.pop((who, previews[0]["version"]))
            v = {"app": name, "version": h, "state": state, "author": who, "base": base if state == DRAFT else None, "note": note[:400],
                 "files": {k: files[k] for k in sorted(files) if k != apps.LOCK}, "lock": checked["lock"], "capability": checked["capability"],
                 "created": time.time(), "expires": time.time() + s.board_ttl_minutes * 60 if state == EPHEMERAL else None}
            self.versions[(who, h)] = v
            return v

    def _approved(self, name: str) -> Optional[Dict[str, Any]]:
        return next((v for v in self.versions.values() if v["app"] == name and v["state"] == APPROVED), None)

    def get(self, who: str, name: str, version: str, perms: Optional[Iterable[str]] = None) -> Optional[Dict[str, Any]]:
        """A stored version the caller may see, else None."""
        mine = self._perms(perms)
        with self.lock:
            self._sweep()
            return self._find(who, name, version, mine)

    @staticmethod
    def may_see(who: str, v: Dict[str, Any], perms: Optional[Iterable[str]] = None) -> bool:
        """The server's ``visible``: see the class comment."""
        held = set(card.permissions() if perms is None else perms)
        if v["author"] == who:
            return True
        if v["state"] in (PROPOSED, RETIRED):
            return APPROVER in held
        if v["state"] == APPROVED:
            return APPROVER in held or all(r in held for r in v["capability"].get("requires") or [])
        return False

    def list(self, who: str, perms: Optional[Iterable[str]] = None) -> Dict[str, List[Dict[str, Any]]]:
        """The applications and versions visible to the caller."""
        mine = self._perms(perms)
        with self.lock:
            self._sweep()
            vs = sorted(self.versions.values(), key=lambda v: -v["created"])
        out: Dict[str, List[Dict[str, Any]]] = {}
        for v in vs:
            if self.may_see(who, v, mine):
                out.setdefault(v["app"], []).append(v)
        return out

    def approved(self, name: str, who: Optional[str] = None, perms: Optional[Iterable[str]] = None) -> Optional[Dict[str, Any]]:
        """The approved version; with ``who``, only when that person may see it."""
        with self.lock:
            v = self._approved(name)
        if v is not None and who is not None and not self.may_see(who, v, self._perms(perms)):
            return None
        return v

    def delete(self, who: str, name: str, version: str) -> bool:
        """The author removes their own preview or draft (the host's Drafts screen); a decided version is never removed here."""
        with self.lock:
            v = self.versions.get((who, version))
            if v is None or v["app"] != name:
                return False
            self.versions.pop((who, version))
            return True

    # ---- a person's decisions (the host's own screens; never a tool) -----------------------------------------------------
    def propose(self, who: str, name: str, version: str) -> Dict[str, Any]:
        """Moves the caller's draft to proposed; refused when it is not their draft."""
        with self.lock:
            v = self.versions.get((who, version))
            if v is None or v["app"] != name or v["state"] != DRAFT:
                raise _refuse("only the author proposes their own draft")
            if ("", version) in self.versions:
                raise _refuse("a version with exactly this content was already proposed")
            prior = self._approved(name)
            if prior is not None and v["base"] != prior["version"]:
                raise _refuse(f"stale: the draft's base is not the approved version {prior['version']}: send it again with that base")
            self.versions.pop((who, version))
            v["state"] = PROPOSED
            self.versions[("", version)] = v
            return v

    def approve(self, who: str, name: str, version: str, perms: Optional[Iterable[str]] = None) -> Dict[str, Any]:
        """Approves a proposed version; needs the approver permission."""
        if APPROVER not in self._perms(perms):
            raise _refuse(f"{who} may not approve applications (permission {APPROVER})")
        with self.lock:
            v = self.versions.get(("", version))
            if v is None or v["app"] != name or v["state"] != PROPOSED:
                raise _refuse("no proposed version of that name")
            if v["author"] == who:
                raise _refuse("four eyes: the author cannot approve their own proposal")
            prior = self._approved(name)
            if prior is not None and v["base"] != prior["version"]:
                raise _refuse("stale: the proposal's base is not the approved version")
            if prior is not None:
                prior["state"] = RETIRED
            v["state"] = APPROVED
            return v

    def clear(self) -> None:
        """Forgets every version."""
        with self.lock:
            self.versions.clear()


STORE = AppStore()
