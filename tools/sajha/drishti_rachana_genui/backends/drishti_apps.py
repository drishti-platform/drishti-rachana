# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The application tools on the Drishti backend: HTTP to the server's GenUI routes, as the user, with the user's own token.

The server decides: the card (``GET /language``: the layers usable for this person now, the offered Elements kinds, whether AI is on), the
Elements kinds (``/elements``), the action contracts (``/actions``), the check and the versions (``/apps``), the driven session
(``/drive``: the version's files, its scenarios and synthetic rows made from the contracts' samples; writes are dry runs) and promotion
requests (``/apps/{app}/versions/{v}/promotion``). The kit writes the answers with the same functions as the standalone backend
(:mod:`card`, :mod:`tooling`, :mod:`apps`, :mod:`drive`), so the two answer alike. Synthetic rows stay in the kit: no answer holds a row.

Framed streaming (``begin_ui``, ``add_panel``, ``end_ui``) goes to the server's stream routes (``/streams``): the server assembles the panels
with Rachana's StreamAssembler as the caller, paints them to the board's readers and settles the board; the agent gets the problems."""
from __future__ import annotations

import re
import urllib.parse
from typing import Any, Dict, Optional, Tuple

import yaml

from .. import actions as actions_mod
from .. import apps, audit, card, drive, examples, tooling

PREFIX = "/api/v1/genui"
_OLDER_SERVER = {"layers": ["sutra"], "kinds": [], "ai": "on", "limits": {}}
_NO_STREAM = ("RGK-194", "this Drishti server does not stream panel by panel: compose the whole Sutra, check it with check_sutra and publish "
              "it with publish_ui")


_KIND = re.compile(r"^el\.[a-z][a-z0-9.-]{0,76}$")


def _q(v: Any, pattern: "re.Pattern[str]" = apps.NAME, what: str = "the application name") -> str:
    """One path segment from model input, through the one checker of the Drishti backend (:func:`drishti._seg`): the shape is matched
    before any request (``..`` and slashes never reach a path); ValueError otherwise."""
    from .drishti import _seg                          # drishti imports this module: read at the call
    return _seg(v, pattern, what)


def _board() -> "re.Pattern[str]":
    from .drishti import _BOARD
    return _BOARD


def _limits(c: Optional[dict]) -> apps.Limits:
    """The limits the server's check used (its card's), so that a folder it passed is read here with the same ones."""
    lim = (c or {}).get("limits") or {}
    d = apps.Limits()
    return apps.Limits(pages=int(lim.get("pages") or d.pages), panels=int(lim.get("panels_per_page") or lim.get("panels") or d.panels),
                       files=int(lim.get("files") or d.files), file_bytes=int(lim.get("file_bytes") or d.file_bytes))


class DrishtiApps:
    """The application and language-card tools of the Drishti backend."""
    # ---- the card --------------------------------------------------------------------------------------------------
    def _card(self) -> Tuple[Optional[dict], Optional[dict]]:
        code, out = self._call("GET", PREFIX + "/language")
        if code == 404 and (out.get("error") or {}).get("code") in ("DRS-404", None):
            return dict(_OLDER_SERVER), None                    # a server before the language route: Sutra only, as its check enforces
        if code != 200:
            return None, out
        return out, None

    def language(self, a):
        c, err = self._card()
        if err:
            return {"layers": ["sutra"], "levels": {}, "profiles": [], "ai": "off", **err}
        out = card.card(c.get("layers") or ["sutra"], c.get("kinds") or [], c.get("ai") == "on", c.get("limits") or {})
        audit.event("language", backend="drishti", layers=out["layers"])
        return out

    def _layers(self) -> Tuple[list, bool, Optional[dict]]:
        c, err = self._card()
        if err:
            return ["sutra"], False, err
        return list(c.get("layers") or ["sutra"]), c.get("ai") == "on", None

    def usable(self) -> Tuple[list, Optional[dict]]:
        layers, _, err = self._layers()
        return layers, err

    # ---- discover ----------------------------------------------------------------------------------------------------
    def elements(self, a):
        qs = urllib.parse.urlencode({k: a[k] for k in ("query", "limit", "library") if a.get(k) not in (None, "")})
        code, out = self._call("GET", PREFIX + "/elements" + ("?" + qs if qs else ""))
        audit.event("elements", backend="drishti", query=a.get("query", ""), status=code)
        return out if code == 200 else {"results": [], "count": 0, **out}

    def element(self, a):
        kind = str(a.get("kind", ""))
        if not _KIND.match(kind) or ".." in kind:
            return {"found": False, "kind": kind[:80], "error": tooling.error("RGK-182", "an Elements kind is el.<name>")}
        code, out = self._call("GET", f"{PREFIX}/elements/{_q(kind, _KIND, 'the kind')}")
        if code == 404:
            return {"found": False, "kind": kind, "nearest": [], **({"use": out["use"]} if isinstance(out, dict) and out.get("use") else {})}
        return out if code == 200 else {"found": False, "kind": kind, **out}

    def actions(self, a):
        name = a.get("name")
        if name:
            if not isinstance(name, str) or not actions_mod.NAME.match(name):
                return {"actions": [], "count": 0, "error": tooling.error("RGK-182", "an action name is [a-z][a-z0-9._-]")}
            code, out = self._call("GET", f"{PREFIX}/actions/{_q(name, actions_mod.NAME, 'the action')}")
            if code == 404:
                return {"actions": [], "count": 0, "error": tooling.error("RGK-203", f"the action {name} is not offered to you here")}
            return {"actions": [tooling.action_shape(out)], "count": 1} if code == 200 else {"actions": [], "count": 0, **out}
        code, out = self._call("GET", PREFIX + "/actions")
        if code != 200:
            return {"actions": [], "count": 0, **out}
        found = [tooling.action_shape(x) for x in out.get("actions") or []]
        return {"actions": found, "count": len(found)}

    def app_info(self, a):
        from .standalone_apps import _ROUTES, _SHELL
        c, err = self._card()
        code, listed = self._call("GET", PREFIX + "/apps")
        if code != 200:
            return {"apps": [], "count": 0, **listed}
        me = audit.caller()
        items = [{"app": x["app"], "approved": x.get("approved"), **({"source": x["source"]} if x.get("source") else {}),
                  "versions": [{"version": v["version"], "state": v["state"], "mine": v.get("author") == me} for v in x.get("versions") or []]}
                 for x in listed.get("apps") or []]
        out = {"shell": _SHELL, "routes": _ROUTES, "limits": card.card(["sutra"], [], True, (c or {}).get("limits") or {})["limits"],
               "apps": items, "count": len(items)}
        if a.get("app"):
            got, e = self._version_files(str(a["app"]), a.get("version"))
            if e:
                return {**out, **e}
            folder, _ = apps.read(got.get("files") or {}, _limits(c))
            out["app"] = apps.inspect(folder) if folder else None
        return out

    def examples(self, a):
        layers, _, err = self._layers()
        if err:
            return {"results": [], "count": 0, **err}
        if a.get("name"):
            got = examples.get(str(a["name"]), layers)
            return {"results": [got] if got else [], "count": 1 if got else 0}
        hits = examples.search(a.get("query", ""), layers, a.get("limit") or 5, a.get("family", ""))
        return {"results": hits, "count": len(hits), "hint": "search_examples with name gives a golden application's files"}

    # ---- validate, preview, inspect, diff, propose -------------------------------------------------------------------
    def check_app(self, a):
        code, out = self._call("POST", PREFIX + "/apps/check", {"files": dict(a.get("files") or {}), "provenance": a.get("provenance") or {}})
        audit.event("check-app", backend="drishti", status=code, ok=out.get("ok"))
        if code != 200:
            return tooling.app_summary(tooling.compiled_state({"ok": False, "problems": [{"code": out["error"]["code"], "severity": "error",
                                                                                         "message": out["error"]["message"]}], **out}))
        return tooling.app_summary(tooling.compiled_state(out))

    def preview(self, a):
        layers, ai, err = self._layers()
        if err:
            return {"previewed": False, **err}
        if not ai:
            return {"previewed": False, "error": card.ai_refusal()}
        checked = self.check_app(a)
        out = {"previewed": False, "ok": bool(checked.get("ok")), "problems": checked.get("problems") or [], "compiled": bool(checked.get("compiled"))}
        if not checked.get("ok"):
            return out
        c, _ = self._card()
        folder, problems = apps.read(dict(a.get("files") or {}), _limits(c))
        if folder is None:                              # the server passed what the kit cannot read: said, never a crash
            return {**out, "ok": False, "problems": problems}
        out.update({"previewed": True, "app": folder.capability["name"], "version": checked.get("version"), "state": "ephemeral", "kept": False,
                    "kept_note": "nothing is stored by a preview on Drishti: propose_app stores the draft the author opens",
                    "banner": "Generated; not reviewed", "smoke": tooling.smoke(folder, checked), "capability": checked.get("capability")})
        return out

    def inspect(self, a):
        c, _ = self._card()
        if a.get("files"):
            folder, problems = apps.read(dict(a["files"]), _limits(c))
            return {"ok": False, "problems": problems} if folder is None else {"ok": True, **apps.inspect(folder, problems)}
        got, e = self._version_files(str(a.get("app", "")), a.get("version"))
        if e:
            return {"ok": False, **e}
        folder, problems = apps.read(got.get("files") or {}, _limits(c))
        if folder is None:
            return {"ok": False, "version": got.get("version"), "state": got.get("state"), "problems": problems,
                    "error": tooling.error("RGK-219", "the version's files cannot be read here as a whole application")}
        audit.event("inspect-app", backend="drishti", app=got.get("app"), version=got.get("version"))
        return {"ok": True, "version": got.get("version"), "state": got.get("state"), **apps.inspect(folder, problems)}

    def diff(self, a):
        name = str(a.get("app", ""))
        if not apps.NAME.match(name):
            return {"error": tooling.error("RGK-182", "an application name is [a-z][a-z0-9-]")}
        qs = {"to": a.get("to")}
        if a.get("from"):
            qs["from"] = a["from"]
        code, out = self._call("GET", f"{PREFIX}/apps/{_q(name)}/diff?" + urllib.parse.urlencode(qs))
        if code == 404:
            return {"error": tooling.error("RGK-217", "no such version for you here")}
        return out if code == 200 else out

    def propose(self, a):
        layers, ai, err = self._layers()
        if err:
            return {"stored": False, "proposed": False, **err}
        if not ai:
            return {"stored": False, "proposed": False, "error": card.ai_refusal()}
        checked = self.check_app(a)                     # the server's own compile when it has one (compiled: true), said in the answer
        if not checked.get("ok"):
            return {"stored": False, "proposed": False, "problems": checked.get("problems") or [], "compiled": bool(checked.get("compiled")),
                    "error": tooling.error("RGK-171", "the application does not pass the server's check: mend what the problems name")}
        body = {"files": dict(a.get("files") or {}), "provenance": a.get("provenance") or {}, "note": str(a.get("note") or "")}
        if a.get("base"):
            body["base"] = a["base"]
        code, out = self._call("POST", PREFIX + "/apps", body)
        audit.event("propose-app", backend="drishti", status=code)
        if code != 200:
            return {"stored": False, "proposed": False, **({"problems": out["problems"]} if "problems" in out else {}), "error": out.get("error")}
        d = self.diff({"app": out["app"], "to": out["version"]})
        tests = self.test({"app": out["app"], "version": out["version"]})
        return tooling.proposal(out, None if "error" in d else d, tests, checked)

    # ---- drive, test, promote ----------------------------------------------------------------------------------------
    def _material(self, a):
        name, version = str(a.get("app", "")), str(a.get("version") or "")
        if not apps.NAME.match(name) or not apps.VERSION.match(version):
            return None, {"error": tooling.error("RGK-182", "drive_app and test_app name an application and a version (64 hex)")}
        code, out = self._call("GET", f"{PREFIX}/drive/{_q(name)}/versions/{_q(version, apps.VERSION, 'the version')}")
        if code in (401, 403):
            return None, {"error": tooling.error("RGK-216", "drive_app and test_app need a token with genui:drive"), "status": code}
        if code == 404:
            return None, {"error": tooling.error("RGK-217", "no such application or version for you here")}
        if code != 200:
            return None, out
        c, _ = self._card()
        folder, _ = apps.read(out.get("files") or {}, _limits(c))
        if folder is None:
            return None, {"error": tooling.error("RGK-219", "the version's files cannot be read")}
        data = {n: {"columns": t.get("columns") or [], "rows": t.get("rows") or [], "source": t.get("source", "")}
                for n, t in (out.get("data") or {}).items()}
        return (out, folder, data, list(out.get("not_offered") or [])), None

    def _dry(self, name: str, version: str):
        def call(action: str, values: Dict[str, Any]) -> Dict[str, Any]:
            vals = {k: v for k, v in values.items() if v is not None}
            entity = str(vals.pop("entity", None) or vals.get("id") or next(iter(vals.values()), "driven"))
            if not actions_mod.NAME.match(action):
                return {"outcome": "refused", "problems": [{"code": "RGK-182", "message": f"'{action[:64]}' is not an action name; nothing was sent"}]}
            code, out = self._call("POST", f"{PREFIX}/drive/{_q(name)}/versions/{_q(version, apps.VERSION, 'the version')}/actions/"
                                   f"{_q(action, actions_mod.NAME, 'the action')}", {"entity": entity, "input": vals})
            if code != 200:
                return {"outcome": "refused", "problems": [out.get("error") or {"code": f"DRS-{code}", "message": "refused"}]}
            return {"outcome": "sent" if out.get("ok") else "refused",
                    "problems": [{"code": "RGK-204", "message": str(p.get("message", ""))} for p in out.get("problems") or []]}
        return call

    def drive(self, a):
        got, err = self._material(a)
        if err:
            return err
        mat, folder, data, not_offered = got
        steps = list(a.get("steps") or [])
        sc = apps.read_scenario("drive", yaml.safe_dump({"scenario": "drive", "steps": steps}))
        if not sc["ok"]:
            return {"app": mat["app"], "version": mat["version"], "ok": False, "problems": sc["problems"],
                    "error": tooling.error("RGK-219", "the steps cannot run as written")}
        r = drive.run(drive.Session(folder, data, self._dry(mat["app"], mat["version"]), self._held(folder)), steps)
        return tooling.session_answer(mat["app"], mat["version"], mat.get("source", ""), r, data, not_offered)

    def test(self, a):
        got, err = self._material(a)
        if err:
            return err
        mat, folder, data, not_offered = got
        results = tooling.run_scenarios(folder, data, self._dry(mat["app"], mat["version"]), self._held(folder), str(a.get("scenario") or ""))
        return tooling.test_answer(mat["app"], mat["version"], results, data, not_offered)

    def _held(self, folder) -> list:
        """The permissions the reader of a driven session starts with: the ones the server's card says the caller holds (``permissions``).
        A server that does not say gives none: the kit never assumes a permission (the server serves every page of a version to whoever
        may see it, so a page in the files is not one the caller may open); a scenario gives them with ``as: a reader with <permission>``."""
        c, _ = self._card()
        return sorted(str(p) for p in (c or {}).get("permissions") or [])

    def promote(self, a):
        name, version = str(a.get("app", "")), str(a.get("version") or "")
        if not apps.NAME.match(name) or not apps.VERSION.match(version):
            return {"requested": False, "error": tooling.error("RGK-182", "request_promotion names an application and its approved version")}
        code, out = self._call("POST", f"{PREFIX}/apps/{_q(name)}/versions/{_q(version, apps.VERSION, 'the version')}/promotion",
                               {"module": a.get("module"), "note": a.get("note")})
        audit.event("promotion-request", backend="drishti", app=name, version=version, status=code)
        if code != 200:
            return {"requested": False, **out}
        return {"requested": True, **out, "next": "an approver exports the version into the module and releases it; a request decides nothing"}

    # ---- helpers -----------------------------------------------------------------------------------------------------
    def _version_files(self, name: str, version) -> Tuple[Optional[dict], Optional[dict]]:
        if not apps.NAME.match(name):
            return None, {"error": tooling.error("RGK-182", "an application name is [a-z][a-z0-9-]")}
        if version:
            if not apps.VERSION.match(str(version)):
                return None, {"error": tooling.error("RGK-182", "a version is 64 hex")}
            code, out = self._call("GET", f"{PREFIX}/apps/{_q(name)}/versions/{_q(version, apps.VERSION, 'the version')}")
        else:
            code, out = self._call("GET", f"{PREFIX}/apps/{_q(name)}")
            if code == 404:
                code, vs = self._call("GET", f"{PREFIX}/apps/{_q(name)}/versions")
                if code == 200 and vs.get("versions"):
                    return self._version_files(name, vs["versions"][0]["version"])
        if code == 404:
            return None, {"error": tooling.error("RGK-217", "no such application or version for you here")}
        if code != 200:
            return None, out
        return out, None

    # ---- framed streaming on the server -------------------------------------------------------------------------------
    def begin(self, a):
        layers, ai, err = self._layers()
        if err:
            return {"streaming": False, **err}
        if not ai:
            return {"streaming": False, "error": card.ai_refusal()}
        if a.get("tables"):
            return {"streaming": False, "error": tooling.error("RGK-174", "a board on Drishti reads Drishti tables by name: omit tables")}
        body = {k: a[k] for k in ("head", "plan", "title", "board") if a.get(k) not in (None, "", {})}
        code, out = self._call("POST", PREFIX + "/streams", body)
        audit.event("stream-begin", backend="drishti", status=code, board=out.get("board", ""))
        if code == 404 and (out.get("error") or {}).get("code") == "DRS-404":
            return {"streaming": False, "error": {"code": _NO_STREAM[0], "message": _NO_STREAM[1]}}
        return out if code == 200 else {"streaming": False, **out}

    def panel(self, a):
        board = str(a.get("board", ""))
        if not _board().match(board):
            return {"accepted": False, "streaming": False, "problems": [{"code": "RGK-195", "severity": "error", "message": "no open stream on that board"}]}
        code, out = self._call("POST", f"{PREFIX}/streams/{_q(board, _board(), 'the board id')}/panels", {"panel": a.get("panel") or {}})
        if code != 200:
            return {"accepted": False, "streaming": False, "problems": [_stream_problem(code, out)]}
        return out

    def end(self, a):
        board = str(a.get("board", ""))
        if not _board().match(board):
            return {"accepted": False, "streaming": False, "published": False,
                    "problems": [{"code": "RGK-195", "severity": "error", "message": "no open stream on that board"}]}
        code, out = self._call("POST", f"{PREFIX}/streams/{_q(board, _board(), 'the board id')}/end", {})
        audit.event("stream-end", backend="drishti", status=code, board=board)
        if code != 200:
            return {"accepted": False, "streaming": False, "published": False, "problems": [_stream_problem(code, out)]}
        return out


def _stream_problem(code: int, out: dict) -> dict:
    err = out.get("error") or {}
    if code == 404 and err.get("code") == "DRS-404":                  # the route is not there: a server that does not stream
        return {"code": _NO_STREAM[0], "severity": "error", "message": _NO_STREAM[1]}
    return {"code": err.get("code", f"DRS-{code}"), "severity": "error", "message": err.get("message", "refused")}
