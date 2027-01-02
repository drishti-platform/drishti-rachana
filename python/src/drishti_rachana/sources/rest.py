# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""A REST source of the Kit (docs/KALPANA_FIRST_HOUR.md): an HTTP service that answers JSON, read with ``GET`` only (no method setting
exists), through the standard library (``urllib``, ``ssl``: the trust store, a client certificate, a proxy).

* No push-down except ``params``: an equality on a declared column becomes that query parameter. The answer, up to the cap, goes through
  the host's own evaluator (filter, sort, paging, group), so it answers exactly as an in-memory table does.
* Over the cap (rows or bytes) the read is **refused** (``rdp.limit.rows``), never cut: a truncated sum is a wrong number.
* ``auth: {mode: caller, forward: [Authorization]}``: the person's own token is forwarded, only the headers named and only to this
  source's origin. ``mode: service``: ``token-env`` names the environment variable of the service token (sent as a bearer token)."""
from __future__ import annotations

import json
import logging
import os
import socket
import ssl
import threading
import time
import urllib.error
import urllib.request
from typing import Any, Optional
from urllib.parse import urlencode, urljoin, urlsplit

from ..protocol import ProtocolError
from . import limits as L
from .contract import Declaration, Source, Table

log = logging.getLogger("drishti_rachana.sources.rest")


def _origin(url: str) -> tuple[str, str]:
    u = urlsplit(url)
    return u.scheme.lower(), (u.hostname or "").lower() + (f":{u.port}" if u.port else "")


class _NoRedirect(urllib.request.HTTPRedirectHandler):
    """A redirect is never followed: it could carry a forwarded token to another origin."""

    def redirect_request(self, *a: Any, **k: Any) -> None:
        return None


class RestSource:
    """One ``kind: rest`` source: its base address, TLS, proxy, time-out and (off by default) a cache keyed by caller."""

    def __init__(self, src: Source, env: Optional[dict] = None) -> None:
        self.src, self.spec, self.env = src, src.spec, os.environ if env is None else env
        self.base = str(self.spec["base-url"]).rstrip("/")
        self.origin = _origin(self.base)
        self.timeout_ms = int(self.spec.get("timeout-ms", L.QUERY_MS))
        self.cache_seconds = float(self.spec.get("cache-seconds", 0) or 0)
        self._cache: dict[tuple, tuple[float, Any, int]] = {}
        self._lock = threading.Lock()
        self.off: Optional[str] = None
        if self.spec.get("token-env") and self.spec["token-env"] not in self.env:
            self.off = f"the environment variable {self.spec['token-env']} (token-env) is not set"
        try:
            self.opener = self._opener()
        except (OSError, ssl.SSLError, ValueError) as e:
            self.off = f"TLS settings cannot be used ({type(e).__name__})"

    def read_only_state(self) -> str:
        """How writes are prevented: a REST source is only ever read with GET."""
        return "enforced: GET only"

    def _opener(self) -> urllib.request.OpenerDirector:
        tls = self.spec.get("tls") or {}
        ctx = ssl.create_default_context(cafile=tls.get("ca-file") or None)
        if tls.get("cert-file"):
            ctx.load_cert_chain(tls["cert-file"], tls.get("key-file") or None)
        if tls.get("verify") is False:                 # for a test service only; the guide says so
            ctx.check_hostname = False
            ctx.verify_mode = ssl.CERT_NONE
        handlers: list = [urllib.request.HTTPSHandler(context=ctx), _NoRedirect()]
        proxy = self.spec.get("proxy")
        handlers.append(urllib.request.ProxyHandler({"http": proxy, "https": proxy} if proxy else {}))
        return urllib.request.build_opener(*handlers)

    def headers(self, caller_headers: dict) -> dict:
        """The headers of a request to the service: declared ones, the service token, or the forwarded caller headers."""
        h = {"Accept": "application/json"}
        for k, v in (self.spec.get("headers") or {}).items():
            h[str(k)] = str(v)
        if self.spec.get("token-env") and self.src.auth_mode != "caller":   # caller mode: the person's own headers only, never the service's
            h["Authorization"] = "Bearer " + self.env[self.spec["token-env"]]
        h.update(caller_headers)
        return h

    def get(self, url: str, headers: dict, table: str, ms: int, max_bytes: int, cache_key: str) -> tuple[Any, int]:
        """One GET of ``url`` (on this source's origin only): the JSON and the number of bytes the service sent for it (what the byte
        limit counts); errors in words, never the answer's content."""
        if _origin(url) != self.origin:
            raise ProtocolError("rdp.unavailable", f"{table}: the service named an address outside its origin; not followed", table=table)
        key = (cache_key, url)
        if self.cache_seconds > 0:
            with self._lock:
                hit = self._cache.get(key)
            if hit and time.monotonic() - hit[0] < self.cache_seconds:
                return hit[1], hit[2]
        req = urllib.request.Request(url, headers=headers, method="GET")
        timeout = min(ms, self.timeout_ms) / 1000
        try:
            with self.opener.open(req, timeout=timeout) as r:
                body = r.read(max_bytes + 1)
        except urllib.error.HTTPError as e:
            code = e.code
            e.close()
            if code == 401:
                raise ProtocolError("rdp.auth.required", f"{table}: the service did not accept the credentials", table=table) from None
            if code == 403:
                raise ProtocolError("rdp.table.unknown", f"no table '{table}'", table=table) from None     # PROTOCOL 9.1: as missing
            if code == 429:
                raise ProtocolError("rdp.limit.rate", f"{table}: the service asks to slow down", table=table, retry=True,
                                    retry_after_ms=1000) from None
            if 300 <= code < 400:
                raise ProtocolError("rdp.unavailable", f"{table}: the service answered a redirect, which is not followed", table=table) from None
            raise ProtocolError("rdp.unavailable", f"{table}: the service answered HTTP {code}", table=table, retry=code >= 500) from None
        except (socket.timeout, TimeoutError):
            raise L.too_slow(table, int(timeout * 1000)) from None
        except urllib.error.URLError as e:
            if isinstance(e.reason, (socket.timeout, TimeoutError)):
                raise L.too_slow(table, int(timeout * 1000)) from None
            raise ProtocolError("rdp.unavailable", f"{table}: the service cannot be reached ({type(e.reason).__name__})", table=table,
                                retry=True) from None
        except OSError as e:
            raise ProtocolError("rdp.unavailable", f"{table}: the service cannot be reached ({type(e).__name__})", table=table,
                                retry=True) from None
        if len(body) > max_bytes:
            raise L.too_big(table, f"the service answered more than {max_bytes} bytes")
        try:
            doc = json.loads(body)
        except ValueError:
            raise ProtocolError("rdp.unavailable", f"{table}: the service did not answer JSON", table=table) from None
        if self.cache_seconds > 0:
            with self._lock:
                self._cache[key] = (time.monotonic(), doc, len(body))
                if len(self._cache) > 1000:
                    self._cache.pop(next(iter(self._cache)))
        return doc, len(body)


def _at(doc: Any, path: str) -> Any:
    for part in [p for p in (path or "").split(".") if p]:
        if isinstance(doc, dict):
            doc = doc.get(part)
        elif isinstance(doc, list) and part.isdigit() and int(part) < len(doc):
            doc = doc[int(part)]
        else:
            return None
    return doc


def pushed_params(flt: Optional[dict], params: dict) -> dict:
    """The query parameters an equality filter on a declared ``params`` column gives: only top-level conjuncts (``&&``) of the form
    ``{col} == {lit}``; the whole filter is still evaluated on the answer."""
    if not flt or not params:
        return {}
    terms = flt["args"] if flt.get("op") == "&&" else [flt]
    out = {}
    for n in terms:
        if not isinstance(n, dict) or n.get("op") != "==" or len(n.get("args", [])) != 2:
            continue
        a, b = n["args"]
        if "lit" in a and "col" in b:
            a, b = b, a
        if "col" in a and "lit" in b and a["col"] in params and isinstance(b["lit"], (str, int, float)) and not isinstance(b["lit"], bool):
            out[params[a["col"]]] = str(b["lit"])
    return out


class RestTable:
    """The reader of one declared table over a REST source: ``read`` returns the rows (projected to the declared columns, masks
    applied, the row rule applied) for the host's evaluator."""

    kind = "rest"

    def __init__(self, decl: Declaration, t: Table, source: RestSource, lim: L.TableLimits) -> None:
        self.decl, self.t, self.source, self.lim = decl, t, source, lim
        self.off: Optional[str] = source.off

    def can(self) -> list[str]:
        """The operations this table offers."""
        return ["page", "sort", "filter", "offset", "count", "group"] + (["distinct"] if self.t.distinct else [])

    def check_shape(self) -> Optional[str]:
        """None: a REST table is not asked anything at start."""
        return None             # no request at start: a REST table is checked by `data check` and at its first read

    def fetch(self, q: dict, forward: dict, caller_id: str) -> list[dict]:
        """Fetches the rows for a query, forwarding the caller's own headers when the source reads as the caller."""
        t, s = self.t, self.source
        if s.src.auth_mode == "caller":
            named = (s.spec.get("auth") or {}).get("forward") or []
            have = {str(k).lower() for k, v in forward.items() if str(v)}
            if not named or any(str(h).lower() not in have for h in named):
                # never read with anything else (a service token-env would be the service account's rights audited as the caller)
                raise ProtocolError("rdp.auth.required", f"{t.name} is read with the reader's own credentials: the request carries none",
                                    table=t.name)
        qp = pushed_params(q.get("filter"), t.params)
        url = s.base + t.get + (("&" if "?" in t.get else "?") + urlencode(sorted(qp.items())) if qp else "")
        rows: list = []
        budget = self.lim.restBytes
        started = time.monotonic()
        pages = 0
        while url:
            left = self.lim.queryMs - int((time.monotonic() - started) * 1000)
            if left <= 0:
                raise L.too_slow(t.name, self.lim.queryMs)
            if budget <= 0:                                  # a negative size would read the whole answer
                raise L.too_big(t.name, f"the service answered more than {self.lim.restBytes} bytes")
            doc, got_bytes = s.get(url, s.headers(forward), t.name, left, budget, caller_id)   # a cache (off by default) is kept per caller
            budget -= got_bytes                              # the bytes the service sent, not the size of the JSON written again
            got = _at(doc, t.rows_at) if t.rows_at else doc
            if not isinstance(got, list) or not all(isinstance(r, dict) for r in got):
                raise ProtocolError("rdp.unavailable", f"{t.name}: the service's answer holds no list of rows at '{t.rows_at or '.'}'",
                                    table=t.name)
            rows += got
            if len(rows) > self.lim.restRows and L.REFUSE_OVER_CAP:
                raise L.too_big(t.name, f"the service answered more than {self.lim.restRows} rows")
            nxt = _at(doc, t.next_at) if t.next_at else None
            url = urljoin(url, str(nxt)) if isinstance(nxt, str) and nxt else ""
            pages += 1
            if pages > 1000:
                raise L.too_big(t.name, "more than 1000 pages")
        names = [c.name for c in t.columns]
        return [{n: r.get(n) for n in names} for r in rows]
