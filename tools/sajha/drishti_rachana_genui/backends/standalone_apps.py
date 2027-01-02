# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The application tools on the standalone backend: the card from the settings (:mod:`card`), the Elements manifests (:mod:`elements`), the
host's action contracts (:mod:`actions`), golden applications (:mod:`examples`), the kit's check and versions (:mod:`appstore`) and the drive
runner (:mod:`drive`) over synthetic rows made from the registered tables' columns. Every answer is as the caller (``audit.caller()`` and
the card's permissions); no answer holds a row."""
from __future__ import annotations

from typing import Any, Dict, List

import yaml

from .. import actions, appstore, apps, audit, card, drive, elements, examples, tooling
from ..settings import settings


def _layers_refusal(layer: str) -> Dict[str, Any]:
    return {"error": tooling.error("RGK-214", f"the {layer} layer is not on your card here: get_language lists the layers you may use")}


class StandaloneApps:
    """The application and language-card tools of the standalone backend."""
    def usable(self):
        """The layers the person may write, and no error: the standalone card is always there."""
        return card.usable_layers(), None

    # ---- discover ----------------------------------------------------------------------------------------------------
    def language(self, a):
        """get_language: the levels and layers this person may use."""
        s = settings()
        out = card.card(card.usable_layers(), card.offered_kinds(), card.ai_on(), {"pages": s.max_app_pages, "panels_per_page": s.max_panels})
        audit.event("language", layers=out["layers"])
        return out

    def elements(self, a):
        """search_elements: offered Elements kinds found by words."""
        if "elements" not in card.usable_layers():
            return {"results": [], "count": 0, **_layers_refusal("elements")}
        hits = elements.search(a.get("query", ""), a.get("limit") or 10, a.get("library", ""))
        audit.event("elements", query=a.get("query", ""), results=[h["kind"] for h in hits])
        return {"results": hits, "count": len(hits), "hint": "get_element gives a kind's typed props, events, binds and its option schema"}

    def element(self, a):
        """get_element: one offered Elements kind in full."""
        if "elements" not in card.usable_layers():
            return {"found": False, "kind": a.get("kind", ""), **_layers_refusal("elements")}
        out = elements.get(str(a.get("kind", "")))
        audit.event("element", element=a.get("kind", ""), found=out["found"])
        return out

    def actions(self, a):
        """describe_actions: the action contracts offered to this person."""
        found = [tooling.action_shape(x) for x in actions.describe(card.permissions(), a.get("name", ""))]
        audit.event("actions", count=len(found))
        if a.get("name") and not found:
            return {"actions": [], "count": 0, "error": tooling.error("RGK-203", f"the action {a['name']} is not offered to you here")}
        return {"actions": found, "count": len(found)}

    def app_info(self, a):
        """describe_app: the host's routes and navigation and the applications visible."""
        who = audit.caller()
        listed = appstore.STORE.list(who, card.permissions())
        items = [{"app": n, "approved": next((v["version"] for v in vs if v["state"] == appstore.APPROVED), None),
                  "versions": [{"version": v["version"], "state": v["state"], "mine": v["author"] == who} for v in vs]} for n, vs in sorted(listed.items())]
        out = {"shell": _SHELL, "routes": _ROUTES, "limits": card.card(card.usable_layers(), [], True)["limits"], "apps": items, "count": len(items)}
        name = a.get("app")
        if name:
            v = self._visible(who, name, a.get("version"))
            if v is None:
                return {**out, "error": tooling.error("RGK-217", f"no application {name} for you here")}
            folder, _ = apps.read(v["files"], appstore.limits())
            out["app"] = apps.inspect(folder) if folder else None
        audit.event("describe-app", app=name or "", count=len(items))
        return out

    def examples(self, a):
        """search_examples: golden applications within the person's layers."""
        layers = card.usable_layers()
        if a.get("name"):
            got = examples.get(str(a["name"]), layers)
            return {"results": [got] if got else [], "count": 1 if got else 0}
        hits = examples.search(a.get("query", ""), layers, a.get("limit") or 5, a.get("family", ""))
        audit.event("examples", query=a.get("query", ""), results=[h["name"] for h in hits])
        return {"results": hits, "count": len(hits), "hint": "search_examples with name gives a golden application's files"}

    # ---- validate, preview, inspect, diff, propose -------------------------------------------------------------------
    def check_app(self, a):
        """check_app: an application folder checked as the host checks it."""
        out = appstore.check(dict(a.get("files") or {}), a.get("provenance"))
        audit.event("check-app", ok=out["ok"], version=out.get("version", ""), codes=sorted({p["code"] for p in out["problems"]}))
        return tooling.app_summary(out)

    def preview(self, a):
        """preview_app: a folder that passes becomes an ephemeral application; refused with AI off."""
        if not card.ai_on():
            return {"previewed": False, "error": card.ai_refusal()}
        files = dict(a.get("files") or {})
        checked = appstore.check(files, a.get("provenance"))
        out = {"previewed": False, "ok": checked["ok"], "problems": checked["problems"], "compiled": checked["compiled"]}
        if not checked["ok"]:
            return out
        try:
            v = appstore.STORE.put(audit.caller(), checked, files, appstore.EPHEMERAL, None, perms=card.permissions())
        except ValueError as e:
            code, _, msg = str(e).partition(":")
            return {**out, "error": tooling.error(code, msg)}
        folder, _ = apps.read(files, appstore.limits())
        out.update({"previewed": True, "app": v["app"], "version": v["version"], "state": v["state"], "expires_minutes": settings().board_ttl_minutes,
                    "banner": "Generated; not reviewed", "smoke": tooling.smoke(folder, checked), "capability": checked["capability"]})
        audit.event("preview-app", app=v["app"], version=v["version"])
        return out

    def inspect(self, a):
        """inspect_app: the structure of a stored version or a passed folder."""
        if a.get("files"):
            folder, problems = apps.read(dict(a["files"]), appstore.limits())
            if folder is None:
                return {"ok": False, "problems": problems}
            return {"ok": True, **apps.inspect(folder, problems)}
        v = self._visible(audit.caller(), str(a.get("app", "")), a.get("version"))
        if v is None:
            return {"ok": False, "error": tooling.error("RGK-217", "no such application or version for you here")}
        folder, problems = apps.read(v["files"], appstore.limits())
        if folder is None:
            return {"ok": False, "version": v["version"], "state": v["state"], "problems": problems,
                    "error": tooling.error("RGK-219", "the version's files cannot be read here as a whole application (the limits changed?)")}
        audit.event("inspect-app", app=v["app"], version=v["version"])
        return {"ok": True, "version": v["version"], "state": v["state"], **apps.inspect(folder, problems)}

    def diff(self, a):
        """diff_app: two versions compared, capability first."""
        who, name = audit.caller(), str(a.get("app", ""))
        after = self._visible(who, name, a.get("to"))
        if after is None:
            return {"error": tooling.error("RGK-217", "no such version for you here")}
        frm = a.get("from") or after.get("base")
        before = self._visible(who, name, frm) if frm else None
        if frm and before is None:
            return {"error": tooling.error("RGK-217", f"no version {frm} for you here")}
        out = {"app": name, "from": before["version"] if before else None, "to": after["version"],
               **apps.diff(before["files"] if before else None, before["capability"] if before else None, after["files"], after["capability"])}
        audit.event("diff-app", app=name, to=after["version"], widens=out["widens"])
        return out

    def propose(self, a):
        """propose_app: stores the folder as a draft and prepares its proposal."""
        if not card.ai_on():
            return {"stored": False, "proposed": False, "error": card.ai_refusal()}
        files = dict(a.get("files") or {})
        checked = appstore.check(files, a.get("provenance"))
        if not checked["ok"]:
            return {"stored": False, "proposed": False, "problems": checked["problems"], "compiled": bool(checked.get("compiled")),
                    "error": tooling.error("RGK-171", "the application does not pass the check: mend what the problems name")}
        from .. import build
        if build.STORE.is_reference(audit.caller(), checked["capability"]["name"]):     # an evaluation task (brief with reference:) is never shipped
            return {"stored": False, "proposed": False, "compiled": bool(checked.get("compiled")),
                    "error": tooling.error("RGK-262", f"{checked['capability']['name']} is an evaluation task (its brief has reference:): "
                                           "it is never proposed, shared or promoted", build.CODES["RGK-262"])}
        try:
            v = appstore.STORE.put(audit.caller(), checked, files, appstore.DRAFT, a.get("base"), str(a.get("note") or ""), card.permissions())
        except ValueError as e:
            code, _, msg = str(e).partition(":")
            return {"stored": False, "proposed": False, "error": tooling.error(code, msg)}
        d = self.diff({"app": v["app"], "to": v["version"]})
        tests = self.test({"app": v["app"], "version": v["version"]})
        audit.event("propose-app", app=v["app"], version=v["version"])
        return tooling.proposal(v, None if "error" in d else d, tests, checked)

    # ---- drive, test, promote ----------------------------------------------------------------------------------------
    def _material(self, a):
        if "genui:drive" not in card.permissions():
            return None, {"error": tooling.error("RGK-216", "drive_app and test_app need genui:drive")}
        v = self._visible(audit.caller(), str(a.get("app", "")), a.get("version"))
        if v is None:
            return None, {"error": tooling.error("RGK-217", "no such application or version for you here")}
        folder, _ = apps.read(v["files"], appstore.limits())
        if folder is None:
            return None, {"error": tooling.error("RGK-219", "the version's files cannot be read here as a whole application")}
        from . import standalone
        data, not_offered = {}, []
        for t in folder.capability["tables"]:
            decl = standalone._TABLES.get(t)
            if decl is None:
                not_offered.append(t)
                continue
            data[t] = {"columns": decl["columns"], "rows": drive.synthetic_rows(decl["columns"], settings().drive_rows), "source": "the column types"}
        return (v, folder, data, not_offered), None

    def _dry(self):
        perms = card.permissions()
        return lambda action, values: actions.dry_run(action, values, perms)

    def drive(self, a):
        """drive_app: a dry run of a version under the person's rules."""
        got, err = self._material(a)
        if err:
            return err
        v, folder, data, not_offered = got
        steps = list(a.get("steps") or [])
        sc = apps.read_scenario("drive", yaml.safe_dump({"scenario": "drive", "steps": steps}))
        if not sc["ok"]:
            return {"app": v["app"], "version": v["version"], "ok": False, "problems": sc["problems"],
                    "error": tooling.error("RGK-219", "the steps cannot run as written")}
        r = drive.run(drive.Session(folder, data, self._dry(), card.permissions()), steps)
        audit.event("drive-app", app=v["app"], version=v["version"], steps=len(steps), ok=r["ok"])
        return tooling.session_answer(v["app"], v["version"], v["state"], r, data, not_offered)

    def test(self, a):
        """test_app: runs a version's scenario files."""
        got, err = self._material(a)
        if err:
            return err
        v, folder, data, not_offered = got
        results = tooling.run_scenarios(folder, data, self._dry(), card.permissions(), str(a.get("scenario") or ""))
        audit.event("test-app", app=v["app"], version=v["version"], scenarios=len(results))
        return tooling.test_answer(v["app"], v["version"], results, data, not_offered)

    def promote(self, a):
        """request_promotion: always refused (RGK-218), since the standalone backend has no modules."""
        return {"requested": False, "error": tooling.error("RGK-218", "promotion into a pack or module needs a Drishti server (backend drishti): "
                                                         "the standalone backend has no modules")}

    # ---- helpers -----------------------------------------------------------------------------------------------------
    @staticmethod
    def _visible(who: str, name: str, version) -> Dict[str, Any]:
        perms = card.permissions()
        if version:
            return appstore.STORE.get(who, name, str(version), perms)
        approved = appstore.STORE.approved(name, who, perms)
        if approved is not None:
            return approved
        mine: List[Dict[str, Any]] = appstore.STORE.list(who, perms).get(name) or []
        return mine[0] if mine else None


_SHELL = {"mode": "host-drawn", "about": "the host draws the chrome (title bar, navigation, sign-in); an application gives its pages and a "
          "navigation model (nav: sections with entries) and never draws a shell of its own", "navigation": "nav: [{label, entries: [{page}]}]"}
_ROUTES = {"page": "go: <page> with args: {name: expression}", "link": "link: {page, args} on a column or panel", "start": "start: <page>",
           "address": "the host makes every address; an application never writes one (RGK-135)"}
