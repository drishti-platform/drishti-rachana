# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Framed streaming for the kit (spec/1/STREAMING.md): the tools ``begin_ui``, ``add_panel`` and ``end_ui`` over Core's StreamAssembler
(``drishti_rachana.stream``, the bundle on V8; no streaming logic here, so the answers are the JVM's).

* **Session-scoped.** One stream is one assembler, held under the id of its board and owned by the caller who began it; another caller's
  call on that board is refused. Nothing is global but the store that holds the open streams (``boards.STORE.streams``), beside the boards.
* **Problems go to the agent** in the kit's own style (``{code, severity, message, path?, range?, expected?, fix?}``), as the answer of the
  call; **ops go to the host stream**: to the board's readers over its Server-Sent Events, and to every sink a host added
  (:func:`add_sink`, for a host that paints through its own channel).
* **Limits** are the kit's settings (``max_panels``, ``max_attempts``, ``stream_*``), never above the painter's (spec 7).
* **Time.** ``tick`` is called from one daemon timer (:meth:`Streams.reap`) and before every call, so a quiet agent ends the stream with
  ``error`` and ``done`` (``RCH-5043``).
* **The end.** ``end_ui`` ends the stream; when the assembled Sutra also passes the kit's own rules (RGK) the board is settled as a normal
  board version (what ``publish_ui`` makes), and the page replaces the streamed panels with it.

Kit codes: RGK-195 no such open stream (or not yours); RGK-196 a stream is already open on that board; RGK-197 the compiler on V8 has no
streaming (rebuild the bundle); RGK-198 the assembled Sutra fails the kit's own rules.
"""
from __future__ import annotations

import threading
import time
from typing import Any, Callable, Dict, List, Optional

from . import audit, boards, catalogue, checker, rows
from .settings import settings

Sink = Callable[[str, List[dict], dict], None]
_sinks: List[Sink] = []
_slock = threading.Lock()


def add_sink(fn: Sink) -> None:
    """``fn(board_id, ops, step)`` hears the ops of every step (a host that paints through its own channel, as the GenUI sample does)."""
    with _slock:
        _sinks.append(fn)


def remove_sink(fn: Sink) -> None:
    with _slock:
        if fn in _sinks:
            _sinks.remove(fn)


_row_source: Optional[Callable[[str, dict], Optional[list]]] = None


def set_row_source(fn: Optional[Callable[[str, dict], Optional[list]]]) -> None:
    """A host that holds the rows of a table its page reads itself (``{protocol, table}``) says them here: ``fn(name, source) -> rows or None``.
    The assembler is given them so that a streamed panel travels with its dataset; the board still reads the table itself when it settles."""
    global _row_source
    _row_source = fn


class Open:
    """One open stream: the assembler, its board, the rows it was given, and the time of its last call."""

    def __init__(self, board: str, owner: str, assembler: Any, tables: dict, protocol: Optional[str], libraries: list, title: str):
        self.board, self.owner, self.assembler = board, owner, assembler
        self.tables, self.protocol, self.libraries, self.title = tables, protocol, libraries, title
        self.lock = threading.Lock()
        self.state = "open"


def _problem(code: str, message: str) -> dict:
    return {"code": code, "severity": "error", "message": message, "range": {"start": {"line": 1, "column": 1}}, "path": ""}


def _limits() -> dict:
    s = settings()
    return {"maxPanels": min(s.max_panels, 200), "headChars": s.stream_head_chars, "panelChars": s.stream_panel_chars,
            "totalChars": s.max_sutra_bytes, "quietMs": s.stream_quiet_seconds * 1000, "totalMs": s.stream_total_seconds * 1000,
            "attempts": s.max_attempts}


class Streams:
    """The open streams of one process, by board id. Held by the board store (``boards.STORE.streams``)."""

    def __init__(self):
        self.open: Dict[str, Open] = {}
        self.lock = threading.Lock()
        self._timer: Optional[threading.Thread] = None
        self._stop = threading.Event()

    # ---- the three tools -------------------------------------------------------------------------------------------
    def begin(self, args: dict) -> dict:
        s = settings()
        eng = checker.engine()
        if eng is None or not hasattr(eng, "stream"):
            return {"streaming": False, "error": _problem("RGK-197", "framed streaming needs the compiler on V8 with the streaming bundle "
                    "(drishti-rachana 1.6.0 or later); use check_sutra and publish_ui instead")}
        head = dict(args.get("head") or {})
        try:
            tables, protocol = rows.resolve_all(args.get("tables") or {})
        except rows.SourceError as e:
            return {"streaming": False, "error": {"code": e.code, "message": str(e), "table": e.table}}
        names = [str(x).split("@")[0] for x in head.get("libraries") or [] if isinstance(x, str)]
        cat = catalogue.load(s.libraries)
        libraries = [n for n in names if n in cat.libraries]
        owner = audit.caller()
        with self.lock:
            self._reap_locked()
            prior = self.open.get(args.get("board") or "")
            if prior is not None and prior.owner != owner:
                return {"streaming": False, "error": _problem("RGK-195", f"board '{prior.board}' belongs to another user")}
            if prior is not None and prior.state == "open":
                return {"streaming": False, "error": _problem("RGK-196", f"a stream is already open on board '{prior.board}': "
                        "end it with end_ui, or begin without board")}
        try:
            b = boards.STORE.open_stream(args.get("title") or str(head.get("sutra") or ""), tables, protocol, libraries, args.get("board"))
        except (KeyError, PermissionError) as e:
            return {"streaming": False, "error": _problem("RGK-195", str(e).strip("'\""))}
        from drishti_rachana.stream import StreamAssembler
        given = {"tables": {n: t["rows"] for n, t in tables.items() if "rows" in t}}
        if _row_source is not None:
            for n, src in (args.get("tables") or {}).items():
                if n not in given["tables"]:
                    got = _row_source(n, dict(src))
                    if got is not None:
                        given["tables"][n] = got
        try:
            with checker._elock:
                asm = StreamAssembler(eng, given=given, files=cat.library_files(libraries), limits=_limits())
                step = asm.begin(head, plan=args.get("plan"))
        except Exception as e:  # noqa: BLE001 - a bundle built before framed streaming has no rachana.stream
            boards.STORE.close_stream(b.id)
            return {"streaming": False, "board": b.id, "error": {"code": "RGK-197", "message": "the compiler on V8 does not stream (the "
                    f"bundle is older than drishti-rachana 1.6.0: {str(e)[:120]}); use check_sutra and publish_ui instead"}}
        st = Open(b.id, owner, asm, tables, protocol, libraries, b.title)
        with self.lock:
            self.open[b.id] = st
            self._start_timer()
        audit.event("stream-begin", board=b.id, ok=step["accepted"], codes=_codes(step))
        out = self._answer(st, step)
        out["url"] = f"{boards.ensure_server(lambda: catalogue.load(settings().libraries))}/b/{b.id}"
        return out

    def panel(self, args: dict) -> dict:
        st = self._get(args.get("board", ""))
        if isinstance(st, dict):
            return st
        with st.lock, checker._elock:
            step = st.assembler.panel(dict(args.get("panel") or {}))
        audit.event("stream-panel", board=st.board, ok=step["accepted"], codes=_codes(step))
        return self._answer(st, step)

    def end(self, args: dict) -> dict:
        st = self._get(args.get("board", ""))
        if isinstance(st, dict):
            return st
        with st.lock, checker._elock:
            step = st.assembler.end()
            assembled = st.assembler.assembled()
        out = self._answer(st, step)
        out["assembled"] = assembled
        for k in ("matched", "replaced"):
            if k in step:
                out[k] = step[k]
        if step["state"] == "done":
            out.update(self._settle(st, assembled))
        else:
            out["published"] = False
        audit.event("stream-end", board=st.board, state=step["state"], published=out.get("published"), codes=_codes(step))
        return out

    # ---- time ------------------------------------------------------------------------------------------------------
    def reap(self) -> None:
        """Time passes: every open stream is ticked (a quiet one ends with error and done), and finished ones are forgotten."""
        with self.lock:
            self._reap_locked()

    def _reap_locked(self) -> None:
        for bid, st in list(self.open.items()):
            if st.state != "open":
                self.open.pop(bid, None)
                continue
            if st.lock.acquire(blocking=False):
                try:
                    with checker._elock:
                        step = st.assembler.tick()
                    if step["ops"]:
                        self._answer(st, step)
                finally:
                    st.lock.release()

    def _start_timer(self) -> None:
        if self._timer is None or not self._timer.is_alive():
            self._stop.clear()
            self._timer = threading.Thread(target=self._run, name="rachana-genui-stream-timer", daemon=True)
            self._timer.start()

    def _run(self) -> None:
        while not self._stop.wait(1.0):
            self.reap()
            with self.lock:
                if not self.open:
                    return

    def clear(self) -> None:
        """Forget every stream (tests, a shutdown)."""
        self._stop.set()
        with self.lock:
            for st in self.open.values():
                try:
                    st.assembler.close()
                except Exception:  # noqa: BLE001
                    pass
            self.open.clear()

    # ---- helpers ---------------------------------------------------------------------------------------------------
    def _get(self, board: str):
        with self.lock:
            self._reap_locked()
            st = self.open.get(board)
        if st is None or st.owner != audit.caller():
            return {"accepted": False, "problems": [_problem("RGK-195", f"no open stream on board '{board}' (it ended, expired, or is "
                    "not yours): begin_ui starts a new one")]}
        return st

    def _answer(self, st: Open, step: dict) -> dict:
        """One step as the call's answer (problems for the agent); its ops go to the host stream."""
        ops = step.get("ops") or []
        if ops:
            boards.STORE.push_ops(st.board, ops)
            with _slock:
                sinks = list(_sinks)
            for fn in sinks:
                try:
                    fn(st.board, ops, step)
                except Exception:  # noqa: BLE001 - a sink never breaks a tool call
                    audit.log.exception("stream sink failed")
        if step["state"] in ("done", "failed"):
            st.state = step["state"]
            if step["state"] == "failed":
                boards.STORE.close_stream(st.board)
        out = {"board": st.board, "accepted": bool(step["accepted"]), "state": step["state"], "problems": step.get("problems") or []}
        if step.get("held"):
            out["held"] = step["held"]
        out["streaming"] = step["state"] == "open"
        return out

    def _settle(self, st: Open, assembled: str) -> dict:
        """The stream is whole: the kit's own rules over the assembled Sutra, then the board is a normal version of it."""
        s = settings()
        cat = catalogue.load(s.libraries)
        described = checker.describe_tables({n: t for n, t in st.tables.items() if "rows" in t})
        verdict = checker.check(assembled, described or None, cat, count=False)
        if not verdict["ok"]:
            boards.STORE.close_stream(st.board)
            return {"published": False, "error": _problem("RGK-198", "the assembled Sutra fails the kit's own rules: mend the panels it "
                    "names and begin again"), "problems": verdict["problems"]}
        b = boards.STORE.publish(assembled, st.tables, st.protocol, verdict["plan"]["libraries"], st.title, st.board)
        url = boards.ensure_server(lambda: catalogue.load(settings().libraries))
        counts = {n: (len(t["rows"]) if "rows" in t else None) for n, t in st.tables.items()}
        return {"published": True, "version": b.version, "url": f"{url}/b/{b.id}", "expires_minutes": s.board_ttl_minutes,
                "tables": {n: {"rows": c} for n, c in counts.items()}, "fragments": verdict["plan"]["fragments"],
                "summary": f"Board {b.id} v{b.version}: {len(verdict['plan']['fragments'])} fragments, streamed panel by panel"}


def _codes(step: dict) -> list:
    return sorted({p.get("code", "") for p in step.get("problems") or []})
