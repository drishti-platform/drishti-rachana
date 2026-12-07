# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""A test double of the V8 engine's ``stream(op, request)`` (the call ``drishti_rachana.stream.StreamAssembler`` makes) and of ``check``.
It follows spec/1/STREAMING.md for what the KIT depends on (the order of frames, the ops, the problems, the limits, the end) and nothing
more: the real meaning is Core's, run by the bundle, and ``test_stream_real.py`` runs the same calls on it when it is built. A panel
with ``bad: true`` is refused (RCH-5045-like problem with a place); a head with ``bad: true`` is refused (RCH-5040); the problems of the
host's own rules (``host``) refuse a panel or the end as the bundle does."""
from __future__ import annotations

import json
from typing import Any

import yaml


class FakeEngine:
    def __init__(self):
        self.streams: dict[int, dict] = {}
        self.n = 0

    # the compiler calls the kit's checker makes
    def check(self, text, file="case.sutra.yaml", level=None, files=None):
        return {"problems": []}

    def doc_lint(self, *a, **k):
        return []

    def version(self):
        return "fake"

    def levels(self):
        return {"default": "1.5"}

    def stream(self, op: str, r: dict[str, Any]) -> dict[str, Any]:
        if op == "open":
            self.n += 1
            self.streams[self.n] = {"limits": r.get("limits") or {}, "given": r.get("given") or {}, "files": r.get("files") or {}, "state": "new",
                                    "head": None, "panels": [], "tries": {}, "last": 0, "start": 0, "streamed": []}
            return {"id": self.n}
        if op == "close":
            self.streams.pop(r["id"], None)
            return {}
        if op == "count":
            return {"open": len(self.streams)}
        s = self.streams[r["id"]]
        at = int(r.get("at") or 0)
        if op == "view":
            return {"state": s["state"], "assembled": self._assembled(s), "streamed": {"panels": list(s["streamed"])}, "viewModel": {"panels": list(s["streamed"])}}
        step = {"accepted": False, "state": s["state"], "ops": [], "problems": []}
        lim = s["limits"]
        if s["state"] in ("done", "failed"):
            step["problems"].append(self._p("RCH-5041", "the stream has ended"))
            return step
        if s["state"] == "open" and (at - s["last"] > lim.get("quietMs", 30000) or at - s["start"] > lim.get("totalMs", 300000)):
            return self._fail(s, step, "RCH-5043", "the stream was quiet for too long")
        s["last"] = at
        if op == "begin":
            if s["state"] != "new":
                step["problems"].append(self._p("RCH-5041", "a second head"))
                return step
            head = r["head"]
            if "panels" in head or head.get("bad"):
                return self._fail(s, step, "RCH-5040" if head.get("bad") else "RCH-5045", "the head was refused")
            s.update(head=head, state="open", start=at)
            step.update(accepted=True, state="open", ops=[{"op": "paint", "viewModel": {"panels": []}}])
            if r.get("plan"):
                step["ops"].append({"op": "skeleton", "panels": [{"id": p["id"], "title": p.get("title", ""), "height": 220} for p in r["plan"]]})
            return step
        if s["state"] != "open":
            step["problems"].append(self._p("RCH-5041", "a frame before the head"))
            return step
        if op == "panel":
            p = r["panel"]
            pid = str(p.get("id") or "")
            host = [x for x in r.get("host") or [] if x.get("severity", "error") == "error"]
            if host or p.get("bad") or not (p.get("kind") or p.get("use")):
                s["tries"][pid] = s["tries"].get(pid, 0) + 1
                step["problems"].extend([{**x, "place": pid} for x in host]
                                        or [{**self._p("RCH-3001", f"panel '{pid}' is not a panel"), "place": pid, "path": "/panels/0"}])
                if s["tries"][pid] >= lim.get("attempts", 3):
                    step["problems"].append(self._p("RCH-5042", f"panel '{pid}' was refused 3 times: given up"))
                    step["ops"].append({"op": "error", "message": f"Panel {pid} could not be drawn", "place": pid})
                return step
            if len([x for x in s["panels"] if x.get("id") != pid]) >= lim.get("maxPanels", 60):
                return self._fail(s, step, "RCH-5042", "too many panels")
            known = any(x.get("id") == pid for x in s["panels"])
            s["panels"] = [p if x.get("id") == pid else x for x in s["panels"]] if known else s["panels"] + [p]
            view = {"id": pid, "kind": p.get("kind") or "fragment"}
            s["streamed"] = [view if x["id"] == pid else x for x in s["streamed"]] if known else s["streamed"] + [view]
            step.update(accepted=True, ops=[{"op": "panel-replace" if known else "panel-add", "panel": view,
                                              "datasets": {n: {"values": [list(x.values()) for x in rows[:3]]} for n, rows in s["given"].get("tables", {}).items()}}])
            return step
        if op == "tick":
            step.update(accepted=True)
            return step
        if op == "end":
            if any(x.get("severity", "error") == "error" for x in r.get("host") or []):
                self._fail(s, step, "RCH-5046", "the assembled Sutra is refused by the host's own rules")
                step["problems"].extend(r["host"])
                step["assembled"] = self._assembled(s)
                return step
            s["state"] = "done"
            step.update(accepted=True, state="done", ops=[{"op": "done"}], matched=True, replaced=[], assembled=self._assembled(s))
            return step
        raise ValueError(op)

    @staticmethod
    def _p(code, message):
        return {"code": code, "severity": "error", "message": message}

    def _fail(self, s, step, code, message):
        s["state"] = "failed"
        step.update(state="failed", ops=[{"op": "error", "message": message}, {"op": "done"}])
        step["problems"].append(self._p(code, message))
        return step

    @staticmethod
    def _assembled(s):
        doc = dict(s["head"] or {})
        doc["panels"] = list(s["panels"])
        return yaml.safe_dump(json.loads(json.dumps(doc)), sort_keys=False)
