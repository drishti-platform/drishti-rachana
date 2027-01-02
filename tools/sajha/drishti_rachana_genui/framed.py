# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Framed streaming for the kit (spec/1/STREAMING.md): the tools ``begin_ui``, ``add_panel`` and ``end_ui`` over Core's StreamAssembler
(``drishti_rachana.stream``, the bundle on V8; no streaming logic here, so the answers are the JVM's).

* **Session-scoped.** One stream is one assembler, held under the id of its board and owned by the caller who began it; another caller's
  call on that board is refused. Nothing is global but the store that holds the open streams (``boards.STORE.streams``), beside the boards.
* **Problems go to the agent** in the kit's own style (``{code, severity, message, path?, range?, expected?, fix?}``), as the answer of the
  call; **ops go to the host stream**: to the board's readers over its Server-Sent Events, and to every sink a host added
  (:func:`add_sink`, for a host that paints through its own channel).
* **The kit's rules at every frame.** The generated-Sutra rules (``checker.kit_check``, the one rule set ``check_sutra`` and ``publish_ui`` run)
  are run on the head before anything is opened, on the head with each panel before the assembler takes it, and on the assembled Sutra
  before the end: a frame they refuse is refused by the assembler as its check would refuse it (counted in the attempts), and no op of
  it leaves the kit (spec/1/STREAMING.md 2).
* **Limits** are the kit's settings (``max_panels``, ``max_attempts``, ``stream_*``); the assembler lowers Rachana's by them and never
  passes the painter's (spec 7: one place, Core's ``StreamLimits``).
* **Time.** ``tick`` is called from one daemon timer (:meth:`Streams.reap`) and before every call, so a quiet agent ends the stream with
  ``error`` and ``done`` (``RCH-5043``).
* **The end.** ``end_ui`` ends the stream; when the assembled Sutra also passes the kit's own rules (RGK) the board is settled as a normal
  board version (what ``publish_ui`` makes), and the page replaces the streamed panels with it. A finished stream is closed at once: the
  bundle frees its assembler and the rows it was given.

Kit codes: RGK-195 no such open stream (or not yours); RGK-196 a stream is already open on that board; RGK-197 the compiler on V8 has no
streaming (rebuild the bundle); RGK-198 the Sutra fails the kit's own rules (a head at begin_ui, the assembled Sutra at end_ui).
"""
from __future__ import annotations

import threading
from typing import Any, Callable, Dict, List, Optional, Tuple

import yaml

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
    """Stops sending stream operations to a function."""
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
    """One open stream: the assembler, its board, the head, the rows it was given, and whether the bundle has freed it."""

    def __init__(self, board: str, owner: str, assembler: Any, head: dict, tables: dict, protocol: Optional[str], title: str):
        self.board, self.owner, self.assembler, self.head = board, owner, assembler, head
        self.tables, self.protocol, self.title = tables, protocol, title
        self.lock = threading.Lock()
        self.state = "open"
        self.closed = False


def _problem(code: str, message: str) -> dict:
    return {"code": code, "severity": "error", "message": message, "range": {"start": {"line": 1, "column": 1}}, "path": ""}


def _limits() -> dict:
    """The kit's settings as the assembler's limits; the assembler lowers Rachana's by them and never passes the painter's."""
    s = settings()
    return {"maxPanels": s.max_panels, "headChars": s.stream_head_chars, "panelChars": s.stream_panel_chars,
            "totalChars": s.max_sutra_bytes, "quietMs": s.stream_quiet_seconds * 1000, "totalMs": s.stream_total_seconds * 1000,
            "attempts": s.max_attempts}


def _rules(text: str, tables: dict) -> Tuple[List[dict], dict]:
    """The kit's own rules (checker.kit_check, the rule set of check_sutra and publish_ui) on a Sutra text: (its errors, its plan)."""
    probs = checker._Problems(text)
    plan = checker.kit_check(text, checker.offered_tables(tables) or None, catalogue.load(settings().libraries), probs)
    return [p for p in probs.items if p.get("severity", "error") == "error"], plan


def _text(head: dict, panels: list) -> str:
    return yaml.safe_dump({**head, "panels": panels}, sort_keys=False, allow_unicode=True)


class Streams:
    """The open streams of one process, by board id. Held by the board store (``boards.STORE.streams``)."""

    def __init__(self):
        self.open: Dict[str, Open] = {}
        self.reserved: set = set()                        # boards a begin is opening now (RGK-196 for a second begin)
        self.lock = threading.Lock()
        self._timer: Optional[Tuple[threading.Thread, threading.Event]] = None

    # ---- the three tools -------------------------------------------------------------------------------------------
    def begin(self, args: dict) -> dict:
        """Starts a framed stream from a head; needs the compiler on V8."""
        eng = checker.engine()
        if eng is None or not hasattr(eng, "stream"):
            return {"streaming": False, "error": _problem("RGK-197", "framed streaming needs the compiler on V8 with the streaming bundle "
                    "(drishti-rachana 1.6.0 or later); use check_sutra and publish_ui instead")}
        head = dict(args.get("head") or {})
        try:
            tables, protocol = rows.resolve_all(args.get("tables") or {})
        except rows.SourceError as e:
            return {"streaming": False, "error": {"code": e.code, "message": str(e), "table": e.table}}
        refused, plan = _rules(_text(head, []), tables)
        if refused:                                          # nothing is opened, nothing is painted: the head goes back to the agent
            audit.event("stream-begin", board=args.get("board") or "", ok=False, codes=_codes({"problems": refused}))
            return {"streaming": False, "accepted": False, "state": "failed", "problems": refused,
                    "error": _problem("RGK-198", "the head fails the kit's own rules: mend what the problems name and begin again")}
        owner = audit.caller()
        wanted = args.get("board") or ""
        with self.lock:
            self._reap_locked()
            prior = self.open.get(wanted)
            if prior is not None and prior.owner != owner:
                return {"streaming": False, "error": _problem("RGK-195", f"board '{prior.board}' belongs to another user")}
            if (prior is not None and prior.state == "open") or wanted in self.reserved:
                return {"streaming": False, "error": _problem("RGK-196", f"a stream is already open on board '{wanted}': "
                        "end it with end_ui, or begin without board")}
            if wanted:
                self.reserved.add(wanted)
        try:
            return self._open(eng, args, head, tables, protocol, plan["libraries"], owner)
        finally:
            with self.lock:
                self.reserved.discard(wanted)

    def _open(self, eng, args: dict, head: dict, tables: dict, protocol: Optional[str], libraries: list, owner: str) -> dict:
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
        asm = None
        cat = catalogue.load(settings().libraries)
        try:
            with checker._elock:
                asm = StreamAssembler(eng, given=given, files=cat.library_files(libraries), limits=_limits())
                step = asm.begin(head, plan=args.get("plan"))
        except Exception as e:  # noqa: BLE001 - a bundle built before framed streaming has no rachana.stream
            if asm is not None:
                with checker._elock:
                    _close(asm)
            boards.STORE.close_stream(b.id)
            return {"streaming": False, "board": b.id, "error": {"code": "RGK-197", "message": "the compiler on V8 does not stream (the "
                    f"bundle is older than drishti-rachana 1.6.0: {str(e)[:120]}); use check_sutra and publish_ui instead"}}
        st = Open(b.id, owner, asm, head, tables, protocol, b.title)
        with self.lock:
            self.open[b.id] = st
            self._start_timer()
        audit.event("stream-begin", board=b.id, ok=step["accepted"], codes=_codes(step))
        out = self._answer(st, step)
        out["url"] = f"{boards.ensure_server(lambda: catalogue.load(settings().libraries))}/b/{b.id}"
        return out

    def panel(self, args: dict) -> dict:
        """Adds one panel to a stream and answers its problems."""
        st = self._get(args.get("board", ""))
        if isinstance(st, dict):
            return st
        frame = dict(args.get("panel") or {})
        refused, _ = _rules(_text(st.head, [frame]), st.tables)        # the head and this panel: what the kit allows of any Sutra
        with st.lock, checker._elock:
            step = st.assembler.panel(frame, host=refused)
        audit.event("stream-panel", board=st.board, ok=step["accepted"], codes=_codes(step))
        return self._answer(st, step)

    def end(self, args: dict) -> dict:
        """Compiles the panels as one Sutra and closes the stream."""
        st = self._get(args.get("board", ""))
        if isinstance(st, dict):
            return st
        with st.lock:
            with checker._elock:
                before = st.assembler.assembled()
            refused, plan = _rules(before, st.tables)                # the whole as it stands: the second line, before anything ends
            with checker._elock:
                step = st.assembler.end(host=refused)
        assembled = step.get("assembled") or before
        out = self._answer(st, step)
        out["assembled"] = assembled
        for k in ("matched", "replaced"):
            if k in step:
                out[k] = step[k]
        if step["state"] == "done":
            out.update(self._settle(st, assembled, plan))
        else:
            out["published"] = False
            if refused:
                out["error"] = _problem("RGK-198", "the assembled Sutra fails the kit's own rules: mend the panels it names and begin again")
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
                self._finish(st)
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
                if st.state != "open":
                    self.open.pop(bid, None)

    def _start_timer(self) -> None:
        """Under ``self.lock``: one timer while any stream is open. It clears itself under the same lock when it stops, so a begin never
        finds a timer that is about to stop."""
        if self._timer is None:
            stop = threading.Event()
            t = threading.Thread(target=self._run, args=(stop,), name="rachana-genui-stream-timer", daemon=True)
            self._timer = (t, stop)
            t.start()

    def _run(self, stop: threading.Event) -> None:
        while not stop.wait(1.0) and self._beat(stop):
            pass

    def _beat(self, stop: Optional[threading.Event] = None) -> bool:
        """One beat of the timer: reap; then, under the lock, stop (and forget the timer) when no stream is open. False: the timer stops."""
        try:
            self.reap()
        except Exception:  # noqa: BLE001 - the timer outlives a failed tick
            audit.log.exception("stream timer")
        with self.lock:
            if self.open and not (stop is not None and stop.is_set()):
                return True
            if self._timer is not None and (stop is None or self._timer[1] is stop):
                self._timer = None
            return False

    def clear(self) -> None:
        """Forget every stream (tests, a shutdown): each is closed in the bundle."""
        with self.lock:
            if self._timer is not None:
                self._timer[1].set()
                self._timer = None
            for st in self.open.values():
                self._finish(st, force=True)
            self.open.clear()
            self.reserved.clear()

    # ---- helpers ---------------------------------------------------------------------------------------------------
    def _get(self, board: str):
        with self.lock:
            self._reap_locked()
            st = self.open.get(board)
        if st is None or st.owner != audit.caller() or st.state != "open":
            return {"accepted": False, "problems": [_problem("RGK-195", f"no open stream on board '{board}' (it ended, expired, or is "
                    "not yours): begin_ui starts a new one")]}
        return st

    def _answer(self, st: Open, step: dict) -> dict:
        """One step as the call's answer (problems for the agent); its ops go to the host stream. A step that ends the stream closes it."""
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
            self._finish(st)
        out = {"board": st.board, "accepted": bool(step["accepted"]), "state": step["state"], "problems": step.get("problems") or []}
        if step.get("held"):
            out["held"] = step["held"]
        out["streaming"] = step["state"] == "open"
        return out

    @staticmethod
    def _finish(st: Open, force: bool = False) -> None:
        """Frees a finished stream in the bundle (its head, panels and rows); once."""
        if st.closed or (st.state == "open" and not force):
            return
        st.closed = True
        with checker._elock:
            _close(st.assembler)

    def _settle(self, st: Open, assembled: str, plan: dict) -> dict:
        """The stream is whole and passed the kit's rules: the board is a normal version of it."""
        s = settings()
        b = boards.STORE.publish(assembled, st.tables, st.protocol, plan["libraries"], st.title, st.board)
        url = boards.ensure_server(lambda: catalogue.load(settings().libraries))
        counts = {n: (len(t["rows"]) if "rows" in t else None) for n, t in st.tables.items()}
        return {"published": True, "version": b.version, "url": f"{url}/b/{b.id}", "expires_minutes": s.board_ttl_minutes,
                "tables": {n: {"rows": c} for n, c in counts.items()}, "fragments": plan["fragments"],
                "summary": f"Board {b.id} v{b.version}: {len(plan['fragments'])} fragments, streamed panel by panel"}


def _close(asm: Any) -> None:
    try:
        asm.close()
    except Exception:  # noqa: BLE001 - a stream the bundle no longer has is closed
        pass


def _codes(step: dict) -> list:
    return sorted({p.get("code", "") for p in step.get("problems") or []})
