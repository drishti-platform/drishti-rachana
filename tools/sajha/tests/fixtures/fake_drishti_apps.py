# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The fake Drishti server, grown by the application routes the kit's application tools call: the language card, the Elements kinds,
the action contracts, the application check and versions (with the lifecycle rule: once a version is approved, a draft's base must be
it, else DRS-4091), the driven session (synthetic rows, dry-run writes), promotion requests and the stream routes (a recording assembler:
head first, panels, end; the board is settled at the end). Shapes follow the server's controllers; the rules are the kit's own readings
of them (apps, card), so the tests check the kit's HTTP side and its answers, not the server."""
from __future__ import annotations

import copy
import urllib.parse

import fake_drishti
from app_fixture import ACTION
from drishti_rachana_genui import apps, card, drive, elements

P = fake_drishti.P
DRIVE_TOKEN = fake_drishti.SHAPES["token"]


class FakeDrishtiApps(fake_drishti.FakeDrishti):
    def __init__(self):
        super().__init__()
        self.layers = ["sutra"]
        self.ai = "on"
        self.has_language = True
        self.has_streams = True
        self.versions: dict[str, dict] = {}
        self.promotions: list[dict] = []
        self.streams: dict[str, dict] = {}
        self.tables = {"limit_use": [{"name": "LIMIT_NAME", "type": "text"}, {"name": "LIMIT_USD", "type": "number"},
                                     {"name": "USED_USD", "type": "number"}, {"name": "OWNER", "type": "text"}]}

    def who(self) -> str:
        return "alice" if self.token == DRIVE_TOKEN else "bob"

    # ---- the routes ----------------------------------------------------------------------------------------------------
    def route(self, method, path, body):
        raw = path
        q = dict(urllib.parse.parse_qsl(self.query))
        if path == P + "/language" and method == "GET":
            if not self.has_language:
                return 404, {"error": {"code": "DRS-404", "message": "no such route"}}
            kinds = elements.offered() if "elements" in self.layers else []
            card_ = {"layers": list(self.layers), "kinds": kinds, "ai": self.ai, "limits": dict(getattr(self, "limits", None) or
                                                                                               {"pages": 12, "panels_per_page": 60})}
            if getattr(self, "permissions", None) is not None:
                card_["permissions"] = list(self.permissions)
            return 200, card_
        if path == P + "/elements" and method == "GET":
            if "elements" not in self.layers:
                return 200, {"results": [], "count": 0, "error": {"code": "RGK-214", "message": "the elements layer is off on this server"}}
            hits = elements.search(q.get("query", ""), int(q.get("limit", 10)), q.get("library", ""))
            return 200, {"results": hits, "count": len(hits)}
        if path.startswith(P + "/elements/") and method == "GET":
            kind = urllib.parse.unquote(path.rsplit("/", 1)[1])
            got = elements.get(kind) if "elements" in self.layers else {"found": False}
            return (200, got) if got.get("found") else (404, {"error": {"code": "DRS-404", "message": "element not found"}})
        if path == P + "/actions" and method == "GET":
            return 200, {"actions": [self.action_doc()], "count": 1}
        if path.startswith(P + "/actions/") and method == "GET":
            name = urllib.parse.unquote(path.rsplit("/", 1)[1])
            return (200, self.action_doc()) if name == ACTION["name"] else (404, {"error": {"code": "DRS-404", "message": "action not found"}})
        if path == P + "/apps/check" and method == "POST":
            return 200, self.check((body or {}).get("files") or {}, (body or {}).get("provenance") or {})
        if path == P + "/apps" and method == "POST":
            return self.store(body or {})
        if path == P + "/apps" and method == "GET":
            out = {}
            for v in self.versions.values():
                if self.sees(v):
                    out.setdefault(v["app"], []).append(v)
            items = [{"app": n, "approved": next((v["version"] for v in vs if v["state"] == "approved"), None),
                      "versions": [{"version": v["version"], "state": v["state"], "author": v["author"]} for v in vs]} for n, vs in sorted(out.items())]
            return 200, {"apps": items, "count": len(items)}
        parts = path[len(P):].strip("/").split("/")
        if parts[0] == "apps" and len(parts) >= 2:
            return self.app_route(method, parts[1:], q, body)
        if parts[0] == "drive" and len(parts) >= 4:
            return self.drive(method, parts[1], parts[3], parts[5] if len(parts) > 5 else None, body)
        if parts[0] == "streams":
            return self.stream(method, parts[1:], body)
        return super().route(method, raw, body)

    def action_doc(self):
        return {"id": ACTION["name"], "module": "banking", "title": ACTION["title"], "about": ACTION["words"], "kind": "write", "approval": "four-eyes",
                "four_eyes": True, "confirm": "Send this request?", "requires": "limits.request",
                "input": [{"id": f, "label": f, "type": d["type"], "required": d["required"]} for f, d in ACTION["input"].items()]}

    def compiled(self):
        """compiler: "x1" (the server compiles applications), "none" (says it does not), "older" (a server that does not say)."""
        mode = getattr(self, "compiler", "none")
        if mode == "x1":
            return {"compiled": True}
        if mode == "older":
            return {}
        return {"compiled": False, "compiled_note": "the host's checks only"}

    def sees(self, v):
        """The server's GenUiApps.visible: a draft its author only; proposed and retired the author and approvers; approved whoever holds
        every permission it requires, its author and approvers."""
        who, held = self.who(), set(getattr(self, "permissions", None) or [])
        approver = who in getattr(self, "approvers", ())
        if v["author"] == who:
            return True
        if v["state"] in ("proposed", "retired"):
            return approver
        if v["state"] == "approved":
            return approver or all(r in held for r in v["capability"].get("requires") or [])
        return False

    def check(self, files, provenance):
        lim = getattr(self, "limits", None) or {}
        folder, problems = apps.read(files, apps.Limits(pages=lim.get("pages", 12), panels=lim.get("panels_per_page", 60)))
        if folder is None:
            return {"ok": False, "problems": problems, **self.compiled()}
        for p, root in folder.roots.items():
            used = apps.used_layers(root)
            for layer in used:
                if layer not in self.layers:
                    problems.append({"code": "RGK-214", "message": f"this page uses the {layer} layer: off", "file": p, "path": ""})
        problems += [{"code": "RGK-111", "message": f"table '{t}' was not offered to you", "file": "", "path": ""}
                     for t in folder.capability["tables"] if t not in self.tables]
        problems += [{"code": "RGK-203", "message": f"action '{a}' is not offered to you", "file": "", "path": "/actions"}
                     for a in folder.capability["actions"] if a != ACTION["name"]]
        out = {"ok": not problems, "problems": problems, **self.compiled(), "capability": folder.capability}
        if not problems:
            lock = apps.lock(folder, {a: {"module": "banking", "contract": "c0ffee"} for a in folder.capability["actions"]},
                             {k: None for k in folder.capability["kinds"]}, provenance)
            out.update({"version": apps.version_hash(folder.files, lock), "lock": lock})
        return out

    def store(self, body):
        r = self.check(body.get("files") or {}, body.get("provenance") or {})
        if not r["ok"]:
            return 422, {"error": {"code": r["problems"][0]["code"], "message": "the application does not pass the server's check"}, **r}
        name, base = r["capability"]["name"], body.get("base")
        same = self.versions.get(r["version"])
        if same is not None:                           # GenUiApps.store: one's own draft (its base updated, 2.7) or a decided version one sees
            if same["state"] == "draft" and same["author"] == self.who():
                if base is not None:
                    same["base"] = base
                return 200, self.answer(same)
            if same["state"] != "draft" and self.sees(same):
                return 200, self.answer(same)
            return 409, {"error": {"code": "DRS-409", "message": "a version with exactly this content exists"}}
        known = any(v["app"] == name for v in self.versions.values())
        approved = next((v for v in self.versions.values() if v["app"] == name and v["state"] == "approved"), None)
        if base is None and approved is not None:
            return 409, {"error": {"code": "DRS-409", "message": "the application has an approved version: a new version names its base"}}
        if base is not None and (not known or base not in self.versions or not self.sees(self.versions[base])):
            return 404, {"error": {"code": "DRS-404", "message": "base version not found"}}
        v = {"app": name, "version": r["version"], "state": "draft", "author": self.who(), "base": body.get("base"),
             "files": {k: t for k, t in body["files"].items() if k != apps.LOCK}, "lock": r["lock"], "capability": r["capability"]}
        self.versions[r["version"]] = v
        return 200, self.answer(v)

    @staticmethod
    def answer(v, files=False):
        out = {k: v[k] for k in ("app", "version", "state", "author", "base", "capability")}
        if files:
            out.update({"files": v["files"], "lock": v["lock"]})
        return out

    def approve(self, app, version):
        for v in self.versions.values():
            if v["app"] == app and v["state"] == "approved":
                v["state"] = "retired"
        self.versions[version]["state"] = "approved"

    def app_route(self, method, rest, q, body):
        name = rest[0]
        mine = [v for v in self.versions.values() if v["app"] == name and self.sees(v)]
        if len(rest) == 1 and method == "GET":
            a = next((v for v in mine if v["state"] == "approved"), None)
            return (200, self.answer(a, True)) if a else (404, {"error": {"code": "DRS-404", "message": "application not found"}})
        if rest[1:] == ["versions"] and method == "GET":
            return (200, {"app": name, "versions": [self.answer(v) for v in mine]}) if mine else (404, {"error": {"code": "DRS-404", "message": "x"}})
        if len(rest) == 3 and rest[1] == "versions" and method == "GET":
            v = next((x for x in mine if x["version"] == rest[2]), None)
            return (200, self.answer(v, True)) if v else (404, {"error": {"code": "DRS-404", "message": "version not found"}})
        if rest[1:] == ["diff"] and method == "GET":
            after = next((x for x in mine if x["version"] == q.get("to")), None)
            if after is None:
                return 404, {"error": {"code": "DRS-404", "message": "version not found"}}
            frm = q.get("from") or after["base"]
            before = next((x for x in mine if x["version"] == frm), None) if frm else None
            return 200, {"app": name, "from": before and before["version"], "to": after["version"],
                         **apps.diff(before and before["files"], before and before["capability"], after["files"], after["capability"])}
        if len(rest) == 4 and rest[3] == "promotion" and method == "POST":
            v = self.versions.get(rest[2])
            if v is None or v["state"] != "approved":
                return 409, {"error": {"code": "DRS-409", "message": "only an approved version can be promoted"}}
            r = {"id": f"p{len(self.promotions) + 1}", "app": name, "version": rest[2], "module": (body or {}).get("module"), "state": "requested"}
            self.promotions.append(r)
            return 200, r
        return 404, {"error": {"code": "DRS-404", "message": "no such route"}}

    def drive(self, method, name, version, action, body):
        if self.token != DRIVE_TOKEN:
            return 403, {"error": {"code": "DRS-403", "message": "the token needs genui:drive"}}
        v = self.versions.get(version)
        if v is None or v["app"] != name or not self.sees(v):
            return 404, {"error": {"code": "DRS-404", "message": "version not found"}}
        if method == "GET":
            data, not_offered = {}, []
            for t in v["capability"]["tables"]:
                if t in self.tables:
                    data[t] = {"table": t, "synthetic": True, "source": "the column types (no contract samples)",
                               "columns": [{"name": c["name"], "type": c["type"]} for c in self.tables[t]],
                               "rows": drive.synthetic_rows(self.tables[t], 5)}
                else:
                    not_offered.append(t)
            return 200, {"app": name, "version": version, "source": v["state"], "driven": True, "dry_run": True, "files": v["files"],
                         "capability": v["capability"], "scenarios": [], "data": data, "not_offered": not_offered}
        if action not in v["capability"]["actions"]:
            return 404, {"error": {"code": "DRS-404", "message": f"the application does not list the action {action}"}}
        inp = (body or {}).get("input") or {}
        probs = [{"field": f, "message": f"{f} is required", "severity": "error"} for f, d in ACTION["input"].items()
                 if d["required"] and inp.get(f) in (None, "")]
        return 200, {"action": action, "dry_run": True, "driven": True, "ok": not probs, "problems": probs, "fields": sorted(inp), "app": name,
                     "version": version}

    def stream(self, method, rest, body):
        if not self.has_streams:
            return 404, {"error": {"code": "DRS-404", "message": "no such route"}}
        if self.ai != "on":
            return 403, {"error": {"code": "RGK-215", "message": "AI is off"}}
        if not rest and method == "POST":
            head = (body or {}).get("head") or {}
            if not head.get("sutra"):
                return 200, {"board": "", "accepted": False, "state": "failed", "streaming": False,
                             "problems": [{"code": "RCH-5040", "severity": "error", "message": "the head is refused"}]}
            bid = "stream%03d" % (len(self.streams) + 1)
            self.streams[bid] = {"owner": self.token, "head": head, "panels": [], "state": "open", "ops": [{"op": "head"}]}
            return 200, {"board": bid, "accepted": True, "state": "open", "streaming": True, "problems": [],
                         "url": f"https://drishti.example/genui/boards/{bid}"}
        st = self.streams.get(rest[0])
        if st is None or st["owner"] != self.token or st["state"] != "open":
            return 404, {"error": {"code": "RGK-195", "message": "no open stream on that board (ended, expired, or not yours)"}}
        if rest[1:] == ["panels"]:
            panel = (body or {}).get("panel") or {}
            if panel.get("bad"):
                return 200, {"board": rest[0], "accepted": False, "state": "open", "streaming": True,
                             "problems": [{"code": "RCH-5045", "severity": "error", "message": "not a frame", "path": "/panels/0"}]}
            st["panels"].append(copy.deepcopy(panel))
            st["ops"].append({"op": "panel", "rows": [{"LIMIT_NAME": "a value the agent never sees"}]})
            return 200, {"board": rest[0], "accepted": True, "state": "open", "streaming": True, "problems": []}
        if rest[1:] == ["end"]:
            st["state"] = "done"
            self.boards[rest[0]] = {"version": 1, "sutra": "streamed"}
            return 200, {"board": rest[0], "accepted": True, "state": "done", "streaming": False, "problems": [], "published": True, "version": 1,
                         "url": f"https://drishti.example/genui/boards/{rest[0]}", "panels": len(st["panels"])}
        return 404, {"error": {"code": "DRS-404", "message": "no such route"}}


__all__ = ["FakeDrishtiApps", "card"]
