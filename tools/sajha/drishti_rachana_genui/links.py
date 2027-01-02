# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The link map of the standalone backend (PROTOCOL 4.1): where a record of a kind opens. ONE function, :func:`document`, builds the
map; the board server's ``GET /links`` and the ``describe_links`` tool both call it, so they cannot differ. Nothing here knows an
address: an application declares each kind it can open with :func:`register_link` (a template of ``{base}``, ``{kind}`` and ``{id}``
only, beginning with ``{base}``), exactly as it declares a table's ``ref`` columns with ``register_table``. A kind nobody registered
has no entry, so its cells stay plain text. The model never writes a kind or an address (check_sutra RGK-135)."""
from __future__ import annotations

import hashlib
import json
import re
from typing import Any, Dict, Optional

KIND = re.compile(r"^[A-Za-z0-9_.-]{1,64}$")
_NAMES = {"base", "kind", "id"}
_KINDS: Dict[str, Dict[str, str]] = {}
_BASE: Dict[str, str] = {"value": ""}


def check_ref(ref: Any, columns: Optional[list] = None) -> Dict[str, str]:
    """A column's ``ref`` ({kind, id?}) validated (the Data Protocol column field); ``id`` must name a sibling column."""
    if not isinstance(ref, dict) or not isinstance(ref.get("kind"), str) or not KIND.match(ref["kind"]):
        raise ValueError(f"a column ref is {{kind: <name>, id?: <column>}}: got {ref!r}")
    out = {"kind": ref["kind"]}
    if ref.get("id") is not None:
        if columns is not None and ref["id"] not in {c["name"] for c in columns}:
            raise ValueError(f"ref.id '{ref['id']}' is not a column of the table")
        out["id"] = str(ref["id"])
    return out


def register_link(kind: str, address: str, title: str = "") -> None:
    """Declare where a record of ``kind`` opens: ``address`` is a template with only {base}, {kind} and {id}, beginning with {base}."""
    if not KIND.match(kind or ""):
        raise ValueError(f"a kind is 1 to 64 of letters, digits, _ . -: got {kind!r}")
    if not isinstance(address, str) or not address.startswith("{base}") or not {m for m in re.findall(r"\{([^{}]*)\}", address)} <= _NAMES:
        raise ValueError("an address template begins with {base} and holds only {base}, {kind} and {id}")
    _KINDS[kind] = {"address": address, **({"title": title} if title else {})}


def unregister_link(kind: str) -> None:
    """Removes the link of a record kind."""
    _KINDS.pop(kind, None)


def set_base(base: str = "") -> None:
    """The origin (and path prefix) of every address; empty: the board server's own address."""
    _BASE["value"] = (base or "").rstrip("/")


def clear() -> None:
    """Removes every link kind and the base address."""
    _KINDS.clear()
    _BASE["value"] = ""


def document(default_base: str = "") -> Dict[str, Any]:
    """The link map (links.json of the Data Protocol): ``{links: 1, version, base, signIn, kinds}``; version is a hash of the content."""
    base = _BASE["value"] or default_base.rstrip("/")
    raw = {"base": base, "signIn": {"how": "page"}, "kinds": {k: dict(v) for k, v in sorted(_KINDS.items())}}
    version = hashlib.sha256(json.dumps(raw, sort_keys=True, separators=(",", ":")).encode()).hexdigest()[:16]
    return {"links": 1, "version": version, **raw}
