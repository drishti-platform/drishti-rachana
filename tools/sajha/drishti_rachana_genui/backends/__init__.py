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
    name: str

    def search(self, args: Dict[str, Any]) -> Dict[str, Any]: ...
    def get(self, args: Dict[str, Any]) -> Dict[str, Any]: ...
    def describe(self, args: Dict[str, Any]) -> Dict[str, Any]: ...
    def links(self, args: Dict[str, Any]) -> Dict[str, Any]: ...
    def check(self, args: Dict[str, Any]) -> Dict[str, Any]: ...
    def check_code(self, args: Dict[str, Any]) -> Dict[str, Any]: ...  # a code panel's bundle (level 1.12): {script, declaration}
    def publish(self, args: Dict[str, Any]) -> Dict[str, Any]: ...
    def begin(self, args: Dict[str, Any]) -> Dict[str, Any]: ...      # begin_ui
    def panel(self, args: Dict[str, Any]) -> Dict[str, Any]: ...      # add_panel
    def end(self, args: Dict[str, Any]) -> Dict[str, Any]: ...        # end_ui


def use_named(name: str) -> Backend:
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
