# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The Drishti backend: the five tools over HTTP to a Drishti server (design i9c 3.3), as the user, with the user's own token.
No model is inside Drishti and none here: fragments, tables, the check and the boards are the server's, and every answer is already
filtered for the token's user. Names and shapes only: no route returns a row.

The token is never a setting. It comes from the environment (RACHANA_GENUI_DRISHTI_TOKEN: a developer's personal token) or from a
provider the host registers (set_token_provider: inside SAJHA, the caller's connected account); no token, no call.
D6: rows written by a model are refused here (every figure on a Drishti board comes from Drishti); tables are Drishti's, by name."""
from __future__ import annotations

import json
import os
import urllib.error
import urllib.parse
import urllib.request
from typing import Any, Callable, Dict, Optional, Tuple

from .. import audit
from ..settings import settings

PREFIX = "/api/v1/genui"
_provider: Optional[Callable[[], str]] = None


def set_token_provider(fn: Optional[Callable[[], str]]) -> None:
    """The host's way to the current user's Drishti token (None: back to the environment)."""
    global _provider
    _provider = fn


def _token() -> str:
    return ((_provider() if _provider else "") or os.environ.get("RACHANA_GENUI_DRISHTI_TOKEN", "")).strip()


def _err(code: str, message: str) -> Dict[str, Any]:
    return {"error": {"code": code, "message": message}}


class DrishtiBackend:
    name = "drishti"

    # --- the one HTTP call: (status, body) or (0, error answer)
    def _call(self, method: str, path: str, body: Any = None) -> Tuple[int, Dict[str, Any]]:
        s = settings()
        token = _token()
        if not s.drishti_url:
            return 0, _err("RGK-180", "the Drishti backend needs the setting drishti.url (RACHANA_GENUI_DRISHTI_URL)")
        if not token:
            return 0, _err("RGK-180", "no Drishti token: set RACHANA_GENUI_DRISHTI_TOKEN to your personal token (scope read + genui:use)")
        req = urllib.request.Request(s.drishti_url.rstrip("/") + path, method=method,
                                     data=None if body is None else json.dumps(body).encode(),
                                     headers={"Authorization": "Bearer " + token, "Accept": "application/json",
                                              "Content-Type": "application/json"})
        try:
            with urllib.request.urlopen(req, timeout=s.drishti_timeout) as r:
                return r.status, json.loads(r.read() or b"{}")
        except urllib.error.HTTPError as e:
            try:
                data = json.loads(e.read() or b"{}")
            except ValueError:
                data = {}
            err = data.get("error") if isinstance(data, dict) else None
            if isinstance(err, dict) and err.get("code") and err.get("message"):
                return e.code, data
            text = err if isinstance(err, str) and err else (e.reason or "refused")      # a sign-in filter or proxy may answer a string
            return e.code, _err(f"DRS-{e.code}", text)
        except (urllib.error.URLError, OSError, ValueError) as e:
            return 0, _err("RGK-181", f"Drishti at {s.drishti_url} did not answer: {getattr(e, 'reason', e)}")

    def search(self, a):
        body = {k: a[k] for k in ("query", "tables", "library", "category", "limit") if a.get(k) not in (None, "", {})}
        code, out = self._call("POST", PREFIX + "/fragments/search", body)
        audit.event("search", backend="drishti", query=a.get("query", ""), status=code)
        if code != 200:
            return {"results": [], "count": 0, **out}
        return out

    def get(self, a):
        ref = str(a["id"])
        lib, _, rest = ref.partition("/")
        if not rest:                                               # a bare name: ask the server which library has it
            code, found = self._call("POST", PREFIX + "/fragments/search", {"query": ref, "limit": 25})
            hits = [r for r in found.get("results", []) if r.get("name") == ref] if code == 200 else []
            if len(hits) != 1:
                return {"found": False, "id": ref, "nearest": [r["id"] for r in found.get("results", [])][:5]} if code in (200, 404) else found
            lib, rest = hits[0]["library"], hits[0]["name"]
        name = rest.split("@")[0]
        code, out = self._call("GET", f"{PREFIX}/fragments/{urllib.parse.quote(lib)}/{urllib.parse.quote(name)}")
        audit.event("get", backend="drishti", fragment=ref, status=code)
        if code == 404:
            return {"found": False, "id": ref, "nearest": []}
        if code != 200:
            return {"found": False, "id": ref, "nearest": [], **out}
        if a.get("tables"):                                        # the use mapped to the user's columns: the server's search does the fit
            _, s = self._call("POST", PREFIX + "/fragments/search", {"query": name, "library": lib, "tables": a["tables"], "limit": 5})
            hit = next((r for r in s.get("results", []) if r.get("name") == name), None)
            if hit and "use" in hit:
                out = {**out, "use": hit["use"]}
        if not a.get("include_source", True):
            out.pop("source", None)
        if not a.get("include_example", True):
            out.pop("example_sutra", None)
        return out

    def describe(self, a):
        table = a.get("table", "")
        if table:
            code, out = self._call("GET", f"{PREFIX}/tables/{urllib.parse.quote(table)}")
            if code == 404:
                return {"tables": [], "more": False}
        else:
            qs = urllib.parse.urlencode({k: a[k] for k in ("query", "domain", "limit") if a.get(k) not in (None, "")})
            code, out = self._call("GET", PREFIX + "/tables" + ("?" + qs if qs else ""))
        audit.event("describe", backend="drishti", query=a.get("query", ""), table=table, status=code)
        return out if code == 200 else {"tables": [], "more": False, **out}

    def check(self, a):
        code, out = self._call("POST", PREFIX + "/check", {"sutra": a["sutra"]})      # the tables are the server's: not sent
        if code != 200:
            return {"ok": False, "problems": [{"code": out["error"]["code"], "severity": "error", "message": out["error"]["message"]}],
                    "summary": out["error"]["message"], "attempt": {"n": 0, "max": 0}, "engine": "unavailable", "stop": code == 429}
        if out.get("ok") and not out.get("check_token"):
            out["check_token"] = out.get("sutra_hash", "")
        return out

    def publish(self, a):
        tables = a.get("tables") or {}
        if any("rows" in (t or {}) for t in tables.values()):
            return {"published": False, "error": {"code": "RGK-173", "message":
                    "rows written by a model are refused on Drishti: every figure on a Drishti board comes from Drishti; name the tables only"}}
        if tables:
            return {"published": False, "error": {"code": "RGK-174", "message":
                    "a board on Drishti reads Drishti tables by name: tool, protocol and row sources are not used (omit tables)"}}
        body = {k: a[k] for k in ("sutra", "title", "note") if a.get(k)}
        board = a.get("board")
        code, out = self._call("PUT" if board else "POST",
                               PREFIX + "/boards" + (f"/{urllib.parse.quote(board)}" if board else ""), body)
        audit.event("publish", backend="drishti", board=board or out.get("board", ""), status=code)
        if code in (200, 201) and "error" not in out:
            return {"published": True, **out}
        return {"published": False, **out}
