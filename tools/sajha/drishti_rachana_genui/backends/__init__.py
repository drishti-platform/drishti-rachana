# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The kit's two backends behind one protocol. The nine tools (search_fragments, get_fragment, describe_data, describe_links,
check_sutra, publish_ui, and the framed streaming tools begin_ui, add_panel and end_ui) are thin: each calls the current backend, chosen
by the setting `backend`:

  standalone  the kit's own libraries, checker and board server (a Flask/FastAPI app or an agent with its own data)
  drishti     HTTP to a Drishti server (`drishti.url`) with the user's own token; fragments, tables, checks and boards are Drishti's

Every method takes the tool's arguments and returns the tool's answer (schemas/*.json), so the two are interchangeable."""
from __future__ import annotations

from typing import Any, Dict, Protocol, runtime_checkable

NAMES = ("standalone", "drishti")


@runtime_checkable
class Backend(Protocol):
    """Where the kit's tools are answered: the standalone kit or a Drishti server."""
    name: str

    def search(self, args: Dict[str, Any]) -> Dict[str, Any]:
        """search_fragments: ready panels found by words, tables and category."""
        ...
    def get(self, args: Dict[str, Any]) -> Dict[str, Any]:
        """get_fragment: one fragment's whole interface."""
        ...
    def describe(self, args: Dict[str, Any]) -> Dict[str, Any]:
        """describe_data: the tables the person may read."""
        ...
    def links(self, args: Dict[str, Any]) -> Dict[str, Any]:
        """describe_links: where a record of each kind opens."""
        ...
    def check(self, args: Dict[str, Any]) -> Dict[str, Any]:
        """check_sutra: problems of a composed Sutra, and the token publish needs."""
        ...
    def check_code(self, args: Dict[str, Any]) -> Dict[str, Any]:
        """check_code: a code panel's bundle checked against its declaration (level 1.12)."""
        ...  # a code panel's bundle (level 1.12): {script, declaration}
    def publish(self, args: Dict[str, Any]) -> Dict[str, Any]:
        """publish_ui: a checked Sutra becomes a live board."""
        ...
    def begin(self, args: Dict[str, Any]) -> Dict[str, Any]:
        """begin_ui: starts a screen drawn while it is written."""
        ...      # begin_ui
    def panel(self, args: Dict[str, Any]) -> Dict[str, Any]:
        """add_panel: adds one panel to that screen."""
        ...      # add_panel
    def end(self, args: Dict[str, Any]) -> Dict[str, Any]:
        """end_ui: compiles the panels sent into the board."""
        ...        # end_ui


def use_named(name: str) -> Backend:
    """The backend of this name (standalone or drishti); raises ValueError for another."""
    if name == "standalone":
        from .standalone import StandaloneBackend
        return StandaloneBackend()
    if name == "drishti":
        from .drishti import DrishtiBackend
        return DrishtiBackend()
    raise ValueError(f"unknown backend {name!r}: one of {', '.join(NAMES)}")


def current() -> Backend:
    """The backend the settings name now (cheap: backends hold no state beyond the process's stores)."""
    from ..settings import settings
    return use_named(settings().backend)
