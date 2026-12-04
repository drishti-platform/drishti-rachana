# Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
"""Assembling a Sutra as the agent does: a small builder over the parts of the document (controls, data entries, panels), with the one
thing every filtered dashboard needs: the ``where`` of a data entry, written from the page's own dropdown controls. The where is
what the page sends to the backend (Data Protocol filter); the backend computes the answer for it."""
from __future__ import annotations

from typing import Any, Optional

import yaml

from . import mockdata as md

ALL = "All"


class Draft:
    def __init__(self, name: str, title: str, summary: str, description: str, level: str = "1.3", category: str = "market-risk",
                 libraries: tuple = ()):
        self.name, self.title, self.level = name, title, level
        self.doc = {"summary": summary, "description": description, "category": category}
        self.libraries = [l if "@" in l else l + "@1" for l in libraries]
        self.controls: list[dict] = []
        self.state: dict = {}
        self.data: dict = {}
        self.panels: list[dict] = []
        self.dims: dict[str, str] = {}          # control id -> the column it filters
        self.defaults: dict[str, str] = {}      # control id -> its starting value (a first read happens before the page has set any control)

    # ---- controls ------------------------------------------------------------------------------------------
    def control(self, cid: str, label: str, options: list[str], default: Optional[str] = None, column: Optional[str] = None,
                with_all: bool = True) -> str:
        opts = ([ALL] if with_all else []) + list(options)
        dflt = default if default in opts else opts[0]
        self.controls.append({"id": cid, "kind": "dropdown", "label": label, "options": opts, "default": dflt})
        self.defaults[cid] = dflt
        self.dims[cid] = column or cid
        return cid

    def where(self, skip: tuple = (), fixed: Optional[dict] = None) -> Optional[str]:
        """The condition of a data entry over the controls (all but ``skip``) and fixed values: the dropdowns' 'All' means no filter."""
        parts = []
        for cid, col in self.dims.items():
            if cid in skip:
                continue
            v = f"(ctl.{cid} ?? '{self.defaults[cid]}')"
            if col == "date":
                parts.append(f"@.date == {v}")
            else:
                parts.append(f"({v} == '{ALL}' || @.{col} == {v})")
        for col, val in (fixed or {}).items():
            parts.append(f"@.{col} == '{val}'")
        return " && ".join(parts) or None

    # ---- data and panels -----------------------------------------------------------------------------------
    def entry(self, name: str, view: Optional[str] = None, where: Optional[str] = None, record: bool = False,
              key: Optional[list] = None, live: bool = False, rows: Optional[list] = None) -> str:
        if rows is not None:
            e: dict[str, Any] = {"rows": rows}
        else:
            e = {"table": view or name}
            if not live:
                e["mode"] = "server"
        if record:
            e["as"] = "record"
        if key:
            e["key"] = key
        if live:
            e["live"] = True
        if where:
            e["where"] = where
        self.data[name] = e
        return name

    def panel(self, **kw: Any) -> dict:
        self.panels.append(kw)
        return kw

    def use(self, use: dict, **extra: Any) -> dict:
        """A fragment use as search_fragments answered it (``use`` and a ``with`` mapped to the columns) with the agent's own settings."""
        if "span" in extra and not _has_param(use["use"], "span"):
            extra.pop("span")                     # this fragment has no span: it takes the full width (the agent read its interface)
        item = {"use": use["use"], "with": {**use.get("with", {}), **extra}}
        self.panels.append(item)
        lib = use["use"].split("/")[0] + "@1"
        if lib not in self.libraries:
            self.libraries.append(lib)
        return item

    # ---- text ----------------------------------------------------------------------------------------------
    def to_dict(self) -> dict:
        d: dict[str, Any] = {"rachana": float(self.level) if self.level.count(".") == 1 else self.level, "sutra": self.name, "version": 1,
                             "doc": self.doc}
        if self.libraries:
            d["libraries"] = list(self.libraries)
        d["title"] = {"id": f"'{self.title}'"}
        if self.controls:
            d["controls"] = self.controls
        if self.state:
            d["state"] = self.state
        if self.data:
            d["data"] = self.data
        d["panels"] = self.panels
        return d

    def text(self) -> str:
        return yaml.safe_dump(_titled(_keys(self.to_dict())), sort_keys=False, default_flow_style=None, width=140, allow_unicode=True)


def _keys(v: Any) -> Any:
    """``is_`` (a Python-safe spelling) is written ``is``, the alert's key."""
    if isinstance(v, dict):
        return {("is" if k == "is_" else k): _keys(x) for k, x in v.items()}
    if isinstance(v, list):
        return [_keys(x) for x in v]
    return v


def _has_param(fragment: str, name: str) -> bool:
    from . import mcp
    info = mcp.call_tool("get_fragment", {"id": fragment, "include_source": False, "include_example": False})
    return name in (info.get("params") or {})


def _titled(doc: dict) -> dict:
    """A panel with no title would show its id in the frame: give the headerless ones a blank title."""
    def walk(panels: Any) -> None:
        for p in panels if isinstance(panels, list) else []:
            if isinstance(p, dict) and "kind" in p and "title" not in p and p["kind"] not in ("alert",):
                p["title"] = " "
            if isinstance(p, dict):
                walk(p.get("panels"))
    walk(doc.get("panels"))
    return doc
