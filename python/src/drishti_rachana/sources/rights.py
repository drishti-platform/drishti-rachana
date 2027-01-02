# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Whose rights a read runs with (docs/KALPANA_FIRST_HOUR.md, "Rights and the log").

* The **caller** is what the host's own sign-in hands :meth:`DataHost.handle` (or :meth:`DataHost.set_caller` derives from the request):
  a mapping of claims (``{"id": "ana", "desks": ["RATES"], "headers": {...}}``), an object with such attributes, or a plain id.
* A **row rule** is a filter tree over the table's columns whose leaves may be ``{caller: <claim>}``; the claim's value is put in as a
  literal and the rule is AND-ed into every read. A claim the caller lacks matches nothing (fail closed).
* A **mask** (``mask: <reason>`` on a column) hides the column from every caller whose ``unmask`` claim does not list that reason:
  the column is never read for that caller, its cells are ``{"$masked": true, "reason": <reason>}`` (PROTOCOL 3.2, 11).
* **Forwarded headers** (REST ``auth: {mode: caller, forward: [...]}``): only the headers named, only from the caller's own request,
  only to that source's origin. ``headers`` is a reserved claim name (no row rule reads it): a host passes only what it forwards."""
from __future__ import annotations

from typing import Any, Optional

from ..protocol import ProtocolError
from .contract import Declaration, Table


def claims_of(caller: Any) -> dict:
    """The caller's claims as a mapping (empty for no caller)."""
    if caller is None:
        return {}
    if isinstance(caller, dict):
        return caller
    if isinstance(caller, str):
        return {"id": caller}
    got = getattr(caller, "claims", None)
    if isinstance(got, dict):
        return got
    return {k: v for k, v in vars(caller).items() if not k.startswith("_")} if hasattr(caller, "__dict__") else {"id": str(caller)}


def caller_id(caller: Any) -> str:
    """The caller's id from its claims, or '' when anonymous."""
    c = claims_of(caller)
    for k in ("id", "sub", "user", "user_id"):
        if c.get(k):
            return str(c[k])
    return ""


def needs_caller(t: Table, mode: str) -> bool:
    """Whether the table can only be read with a signed-in caller."""
    return mode == "caller" or t.row_rule is not None


def require_caller(t: Table, mode: str, caller: Any) -> None:
    """Raises rdp.auth.required when the table needs a caller and none is signed in."""
    if needs_caller(t, mode) and not caller_id(caller):
        raise ProtocolError("rdp.auth.required", f"{t.name} is read with the reader's own rights: sign in first", table=t.name)


def _empty(v: Any) -> bool:
    """A claim value that names nothing: absent, or a text of only blanks (``starts_with ""`` would match every row)."""
    return v is None or (isinstance(v, str) and not v.strip())


def bind_rule(node: dict, caller: Any) -> dict:
    """The row rule with each ``{caller: claim}`` replaced by the claim's value (a list becomes a ``list`` of literals; one value under
    ``in``/``not-in`` a list of one). A claim the caller lacks, or holds empty (an empty or blank text, a list of none), makes the whole
    rule match nothing (fail closed)."""
    claims = claims_of(caller)
    missing = []

    def walk(n: dict, under_in: bool) -> dict:
        if "caller" in n:
            v = claims.get(n["caller"])
            if isinstance(v, (list, tuple, set)):
                v = [x for x in v if not _empty(x)]
            if _empty(v) or v == []:
                missing.append(n["caller"])
                return {"lit": None}
            if isinstance(v, list):
                return {"list": [{"lit": x} for x in sorted(v, key=str)]}
            return {"list": [{"lit": v}]} if under_in else {"lit": v}
        out = dict(n)
        if "args" in n:
            out["args"] = [walk(a, n.get("op") in ("in", "not-in") and i == 1) for i, a in enumerate(n["args"])]
        if "list" in n:
            out["list"] = [walk(a, False) for a in n["list"]]
        return out
    bound = walk(node, False)
    return {"lit": False} if missing else bound


def with_rule(q_filter: Optional[dict], t: Table, caller: Any) -> Optional[dict]:
    """The filter a read runs: the reader's own filter AND-ed with the table's row rule (bound to this caller)."""
    if t.row_rule is None:
        return q_filter
    rule = bind_rule(t.row_rule, caller)
    return rule if not q_filter else {"op": "&&", "args": [rule, q_filter]}


def masked_for(decl: Declaration, t: Table, caller: Any) -> dict[str, str]:
    """{column: reason} of the columns this caller may not see."""
    seen = claims_of(caller).get(decl.unmask_claim) or []
    seen = [seen] if isinstance(seen, str) else list(seen)
    return {c.name: c.mask for c in t.columns if c.mask and c.mask not in seen}


def mask_token(reason: str) -> dict:
    """What a masked cell holds: no value, only the reason."""
    return {"$masked": True, "reason": reason}


def forwarded(spec_forward: list, caller: Any) -> dict:
    """The headers of the caller's own request that a REST source in caller mode forwards: only those named."""
    have = {str(k).lower(): v for k, v in (claims_of(caller).get("headers") or {}).items()}
    return {h: str(have[h.lower()]) for h in spec_forward if h.lower() in have}


SHAPE_DEPTH = 32                        # deeper than this the audit line says "?deep" (a request may nest without end)


def rule_shape(node: Any, known: frozenset = frozenset(), depth: int = 0) -> Any:
    """The shape of a filter for the audit line: operators and declared column names, never a literal (and never a name the table
    does not declare: a request may put anything there). Never raises: a malformed filter still gets its audit line."""
    if node is None:
        return None
    if not isinstance(node, dict):
        return "?"
    if depth >= SHAPE_DEPTH:
        return "?deep"
    if "col" in node:
        c = node["col"]
        return {"col": c if isinstance(c, str) and c in known else "?"}
    if "lit" in node or "caller" in node:
        return "?"
    if "list" in node:
        return "?list"
    op = node.get("op")
    args = node.get("args", [])
    return {"op": op if isinstance(op, str) and len(op) <= 16 else "?",
            "args": [rule_shape(a, known, depth + 1) for a in args[:64]] if isinstance(args, list) else "?"}
