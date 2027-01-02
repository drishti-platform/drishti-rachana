# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Framed streaming (spec/1/STREAMING.md) in Python: a thin handle on the bundle's StreamAssembler (Core's, compiled by TeaVM and run on V8; no
logic here, so the answers are the JVM's byte for byte).

    from drishti_rachana.engine import Rachana
    from drishti_rachana.stream import StreamAssembler

    s = StreamAssembler(Rachana())
    step = s.begin({"sutra": "orders-screen", "version": 1}, plan=[{"id": "t", "kind": "table"}])
    step = s.panel({"id": "t", "kind": "table", "rows": "$.rows", "columns": [{"label": "Id", "bind": "@.id"}]})
    step = s.end()

Every call answers a step ``{"accepted", "state", "ops", "problems", "held"?, "matched"?, "replaced"?, "assembled"?, "viewModel"?}``: ``ops``
go to the painter's stream, ``problems`` to the agent. Time is read from ``clock`` (milliseconds; default the wall clock); call :meth:`tick`
while waiting. A tool pack serves ``begin_ui``, ``add_panel`` and ``end_ui`` by calling :meth:`begin`, :meth:`panel` and :meth:`end`."""
from __future__ import annotations

import json
import time
from typing import Any, Callable

from .engine import Rachana


class StreamError(RuntimeError):
    """The runtime could not take the call (a stream that is not open, a request that is not shaped as the call needs)."""


def same_view(streamed: dict[str, Any] | None, whole: dict[str, Any] | None) -> bool:
    """The end-of-stream equality check: whether the view the painter holds is the whole compile's (the ``contract`` stamp apart; key order does
    not matter)."""
    if not streamed or not whole:
        return False

    def canon(v: Any) -> str:
        return json.dumps({k: x for k, x in v.items() if k != "contract"}, sort_keys=True, ensure_ascii=False, separators=(",", ":"))

    return canon(streamed) == canon(whole)


class StreamAssembler:
    """One stream. ``engine`` is a :class:`drishti_rachana.engine.Rachana`; ``given`` is what the host gives the screen (``today``, ``tables``...),
    ``limits`` lowers Rachana's (``maxPanels``, ``headChars``, ``panelChars``, ``totalChars``, ``quietMs``, ``totalMs``, ``attempts``)."""

    def __init__(self, engine: Rachana, given: dict[str, Any] | None = None, files: dict[str, str] | None = None,
                 limits: dict[str, int] | None = None, profile: str = "core", clock: Callable[[], float] | None = None):
        self._engine = engine
        self._clock = clock or (lambda: time.time() * 1000)
        req: dict[str, Any] = {"profile": profile}
        if given:
            req["given"] = given
        if files:
            req["files"] = files
        if limits:
            req["limits"] = limits
        self._id = self._call("open", req)["id"]

    def _call(self, op: str, request: dict[str, Any]) -> dict[str, Any]:
        out = self._engine.stream(op, request)
        if isinstance(out, dict) and "error" in out:
            raise StreamError(out["error"].get("message") or out["error"].get("code"))
        return out

    def _step(self, op: str, **fields: Any) -> dict[str, Any]:
        return self._call(op, {"id": self._id, "at": int(self._clock()), **{k: v for k, v in fields.items() if v is not None}})

    def begin(self, head: dict[str, Any], plan: list[dict[str, Any]] | None = None) -> dict[str, Any]:
        """``begin_ui``: the head (a Sutra mapping without ``panels``; send ``rachana`` as text, a quoted level) and the plan when there is one."""
        return self._step("begin", head=head, plan=plan)

    def plan(self, places: list[dict[str, Any]]) -> dict[str, Any]:
        """A plan on its own, right after the head."""
        return self._step("plan", plan=places)

    def panel(self, panel: dict[str, Any], host: list[dict[str, Any]] | None = None) -> dict[str, Any]:
        """``add_panel``: one panel, as it would stand under ``panels:``. ``host``: the problems a host's own rules found in the Sutra it would
        make (the head, the panels drawn and this one); an error among them refuses the frame before it is compiled, counted as an attempt."""
        return self._step("panel", panel=panel, host=host or None)

    def end(self, host: list[dict[str, Any]] | None = None) -> dict[str, Any]:
        """``end_ui``. ``host``: the problems a host's own rules found in :meth:`assembled`; an error among them ends the stream failed."""
        return self._step("end", host=host or None)

    def tick(self) -> dict[str, Any]:
        """Time passes: ends the stream when it was quiet for too long or took too long."""
        return self._step("tick")

    def feed(self, text: str) -> dict[str, Any]:
        """The document carrier: a piece of the text of ``---`` separated documents (``...`` ends it)."""
        return self._step("feed", text=text)

    def finish(self) -> dict[str, Any]:
        """The end of the text of the document carrier: the last document is taken, then the stream ends."""
        return self._step("finish")

    def view(self) -> dict[str, Any]:
        """``{"state", "assembled", "streamed" (the view the painter holds), "viewModel" (the whole compile, after the end)}``."""
        return self._call("view", {"id": self._id})

    def streamed_view(self) -> dict[str, Any]:
        """The part of the view that is still streaming."""
        return self.view()["streamed"]

    def assembled(self) -> str:
        """The Sutra text assembled from the panels received so far."""
        return self.view()["assembled"]

    def close(self) -> None:
        """Frees the stream (its head, panels and the rows it was given); a finished stream is closed by its host."""
        self._call("close", {"id": self._id})


def open_streams(engine: Rachana) -> int:
    """How many streams the bundle still holds (not closed yet): a host's leak check."""
    return int(engine.stream("count", {})["open"])
