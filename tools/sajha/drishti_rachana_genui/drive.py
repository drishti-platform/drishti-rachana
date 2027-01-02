# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Drive and test an application (``drive_app``, ``test_app``): the steps of the one scenario format (``eval/apps``, :func:`apps.read_scenario`)
taken over the application's own files and **synthetic rows**, every write a **dry run** through the host's action check.

What the runner knows is the application's structure (pages, args, state, panels, effects, forms and flows) and the synthetic rows the host
made for the session (from the contracts' samples or the column types; never a lake, never a source). It keeps them to itself: an answer
names pages, state names with ``set``/``empty``, panels, outcomes, problem codes and row counts, **never a value and never a row**.

Each assertion of an ``expect`` is judged ``pass`` or ``fail`` where the structure decides it, and ``not-judged`` (with why) where only a
painted screen could (a cell's look, a file's mark): a scenario with a ``fail`` fails; ``not-judged`` never counts as a pass in the totals."""
from __future__ import annotations

import re
from typing import Any, Callable, Dict, List, Optional

from . import apps

DryRun = Callable[[str, Dict[str, Any]], Dict[str, Any]]
PANEL_LISTS = ("panels", "overlays", "steps", "tabs")
STATE_WORDS = re.compile(r"^app\.state\.([A-Za-z_][A-Za-z0-9_-]*)\s+(set|empty)$")
FILTERED = re.compile(r"^filtered by app\.state\.([A-Za-z_][A-Za-z0-9_-]*)$")
NO_PAGE = re.compile(r"^no ([A-Za-z0-9_-]+) page$")


def synthetic_rows(columns: List[dict], n: int, key: str = "", samples: Optional[Dict[str, List[str]]] = None) -> List[dict]:
    """Rows from column types and samples, deterministic (as the server's GenUiSynthetic): row i of a column is its samples in turn, else a
    plain value of its type; a key column stays distinct."""
    rows = []
    for i in range(1, n + 1):
        row = {}
        for c in columns:
            name, t = c["name"], str(c.get("type") or "text")
            s = (samples or {}).get(name) or []
            if c.get("masked"):
                row[name] = None
            elif s:
                v = s[(i - 1) % len(s)]
                row[name] = f"{v}-{i}" if len(s) < i and name == key and t == "text" else _typed(t, v)
            elif t in ("number", "decimal", "amount"):
                row[name] = 100.0 * i
            elif t in ("integer", "count"):
                row[name] = i
            elif t == "boolean":
                row[name] = i % 2 == 1
            elif t == "date":
                row[name] = f"2026-01-{i:02d}"
            elif t in ("timestamp", "datetime"):
                row[name] = f"2026-01-{i:02d}T12:00:00Z"
            else:
                row[name] = f"{name}-{i}" if name == key else f"{name} {i}"
        rows.append(row)
    return rows


def _typed(t: str, v: str) -> Any:
    try:
        if t in ("number", "decimal", "amount"):
            return float(v)
        if t in ("integer", "count"):
            return int(v)
        if t == "boolean":
            return str(v).lower() == "true"
    except ValueError:
        pass
    return v


class Session:
    """One driven session: the application, its synthetic rows (kept here), the reader's permissions, the state of the screen."""

    def __init__(self, folder: apps.Folder, data: Dict[str, dict], dry_run: DryRun, permissions: List[str]):
        self.folder = folder
        self.cap = folder.capability
        self.data = data                                           # table -> {columns, rows}: never answered
        self.dry_run = dry_run
        self.perms = set(permissions)
        self.app_doc = folder.roots[f"{self.cap['name']}.app.yaml"]
        self.pages = {p["id"]: p for p in self.cap["pages"]}
        self.state: Dict[str, bool] = {str(n): bool(d.get("default")) if isinstance(d, dict) else False
                                       for n, d in (self.app_doc.get("state") or {}).items()} if isinstance(self.app_doc.get("state"), dict) else {}
        self.page: Optional[str] = None
        self.args: Dict[str, Any] = {}
        self.overlay: Optional[str] = None
        self.controls: Dict[str, bool] = {}
        self.outcome: Optional[str] = None
        self.last_write: Optional[str] = None
        self.last_open_refused: Optional[str] = None
        self.flow_step: Dict[str, int] = {}
        self.draft: Dict[str, bool] = {}
        self.status: Optional[str] = None
        self.cells_pending = False
        self.row: Optional[dict] = None
        self.event: Dict[str, Any] = {}
        self.writes = 0
        self.unknown: set = set()                          # states ("app.state.<n>") and controls set from an expression the runner cannot read
        self.unread_click = False                          # the last click was on rows of an expression the runner cannot read

    # ---- the page and its panels -------------------------------------------------------------------------------------
    def root(self) -> dict:
        """The root of the page now open."""
        return self.folder.roots.get(self.pages[self.page]["file"], {}) if self.page in self.pages else {}

    def panels(self) -> Dict[str, dict]:
        """The open page's panels by id, nested ones included."""
        out: Dict[str, dict] = {}

        def walk(lst: Any) -> None:
            if isinstance(lst, dict):                              # overlays: {id: {...}}
                lst = [{"id": k, **v} for k, v in lst.items() if isinstance(v, dict)]
            for p in lst if isinstance(lst, list) else []:
                if isinstance(p, dict):
                    if p.get("id") is not None:
                        out[str(p["id"])] = p
                    for k in PANEL_LISTS:
                        if k in p:
                            walk(p[k])
        r = self.root()
        for k in PANEL_LISTS:
            walk(r.get(k))
        return out

    def rows_of(self, panel: dict) -> List[dict]:
        """The rows a panel reads from the page's data."""
        ref = panel.get("rows") or panel.get("data")
        entry = ref[2:] if isinstance(ref, str) and ref.startswith("$.") else ref if isinstance(ref, str) else None
        d = (self.root().get("data") or {}).get(entry) if entry else None
        table = d.get("table") if isinstance(d, dict) else None
        return list((self.data.get(table) or {}).get("rows") or [])

    def may_open(self, page: str) -> bool:
        """Whether the session's permissions open a page."""
        req = self.pages[page].get("requires")
        return not req or req in self.perms

    # ---- expressions the runner can read (the rest is the compiler's) ------------------------------------------------
    def value(self, expr: Any) -> Any:
        """An expression of the application resolved against the session's state."""
        if not isinstance(expr, str):
            return expr
        e = expr.strip()
        if len(e) >= 2 and e[0] == e[-1] == "'":
            return e[1:-1].replace("''", "'")
        if e.startswith("@.") and self.row is not None:
            return self.row.get(e[2:])
        if e.startswith("args."):
            return self.args.get(e[5:])
        if e.startswith("event."):
            return self.event.get(e[6:])
        if e.startswith("app.state."):
            if e in self.unknown:
                return Unread(e)
            return "set" if self.state.get(e[10:]) else ""
        if re.fullmatch(r"-?[0-9]+(?:\.[0-9]+)?", e):
            return float(e) if "." in e else int(e)
        if e in ("true", "false"):
            return e == "true"
        if e == "[]":                                    # the empty list, a literal: no other list expression is read
            return []
        return Unread(e)

    # ---- effects -----------------------------------------------------------------------------------------------------
    def truth(self, expr: Any) -> Any:
        """An effect's ``when:`` as far as the runner reads it: a comparison ``a == b`` or ``a != b`` of two values it reads (``null`` is
        empty), or one value it reads; anything else is :class:`Unread`."""
        if isinstance(expr, bool):
            return expr
        e = str(expr).strip()
        m = re.fullmatch(r"(.+?)\s*(==|!=)\s*(.+)", e)
        if m:
            a, b = (None if x.strip() == "null" else self.value(x.strip()) for x in (m.group(1), m.group(3)))
            if isinstance(a, Unread) or isinstance(b, Unread):
                return Unread(e)
            same = (a in (None, "")) and (b in (None, "")) or a == b
            return same if m.group(2) == "==" else not same
        v = self.value(e)
        return v if isinstance(v, Unread) else bool(v)

    def effects(self, lst: Any, notes: List[str]) -> None:
        """Applies a list of effects, noting what could not be done."""
        for e in lst if isinstance(lst, list) else []:
            if not isinstance(e, dict):
                continue
            if "when" in e:
                t = self.truth(e["when"])
                if isinstance(t, Unread):                        # never a guess: what the effect would do is not judged
                    notes.append(f"not judged: an effect's when the runner cannot read ({str(t)[:60]})")
                    if "host" in e:
                        self.outcome = UNREAD
                        return
                    continue
                if not t:
                    continue
            if "go" in e:
                self.go(str(e["go"]), {k: self.value(v) for k, v in (e.get("args") or {}).items()}, notes)
            elif "set" in e:
                s = e["set"]
                name = str(s.get("state", "")) if isinstance(s, dict) else str(s)
                to = self.value(s.get("to") if isinstance(s, dict) else e.get("to"))
                if isinstance(to, Unread):                   # never a guess: the state is unknown, what depends on it is not judged
                    self.unknown.add(name)
                    notes.append(f"not judged: {name} is set from an expression the runner cannot read ({str(to)[:60]})")
                    continue
                self.unknown.discard(name)
                if name.startswith("app.state."):
                    self.state[name[10:]] = to not in (None, "")
                else:
                    self.controls[name] = True
            elif "clear" in e:
                name = str(e["clear"])
                self.unknown.discard(name)
                if name.startswith("app.state."):
                    self.state[name[10:]] = False
                else:
                    self.controls[name] = False
            elif "toggle" in e:
                name = str(e["toggle"])
                if name.startswith("app.state."):
                    self.state[name[10:]] = not self.state.get(name[10:], False)
            elif "host" in e:
                self.write(str(e["host"]), {k: self.value(v) for k, v in (e.get("with") or {}).items()}, notes)
                if self.outcome != "sent":
                    return                                       # a refused write stops its list, as the server's answer does
            elif "open" in e:
                self.overlay = str(e["open"])
            elif "close" in e:
                self.overlay = None
            elif "fire" in e:
                notes.append(f"fired {e['fire']}")

    def go(self, page: str, args: Dict[str, Any], notes: List[str]) -> None:
        """Opens a page with arguments, noting an unknown or forbidden one."""
        if page not in self.pages:
            notes.append(f"RCH-2141: no page {page}")
            return
        if not self.may_open(page):
            self.last_open_refused = "RCH-5001"
            notes.append(f"RCH-5001: page {page} needs {self.pages[page]['requires']}")
            return
        self.page, self.args, self.overlay, self.last_open_refused = page, args, None, None

    def write(self, action: str, values: Dict[str, Any], notes: List[str]) -> None:
        """Records a write the application asked for; nothing is written (dry run)."""
        self.writes += 1
        self.last_write = action
        unread = sorted(k for k, v in values.items() if isinstance(v, Unread))
        if unread:                                       # never sent as empty (the host would say "required"): not judged here
            self.outcome = UNREAD
            notes.append(f"not judged: the runner cannot read the expression of {', '.join(unread)} (the compiler and a painted page do); "
                         "nothing was sent")
            return
        r = self.dry_run(action, values)
        self.outcome = str(r.get("outcome") or ("sent" if r.get("ok") else "refused"))
        for p in r.get("problems") or []:
            notes.append(f"{p.get('code', '')}: {p.get('message', '')}"[:200])

    # ---- one step ----------------------------------------------------------------------------------------------------
    def step(self, s: dict) -> Dict[str, Any]:
        """Performs one step and judges its expect."""
        notes: List[str] = []
        verb = next((k for k in s if k != "expect"), None)
        v = s.get(verb) if verb else None
        ok = True
        if verb == "open":
            name = str(v)
            if name not in self.pages:
                ok = False
                notes.append(f"RCH-2141: no page {name}")
            elif not self.may_open(name):
                self.last_open_refused = "RCH-5001"
                notes.append(f"RCH-5001: page {name} needs {self.pages[name]['requires']}")
            else:
                self.go(name, {}, notes)
        elif verb == "as":
            words = str(v)
            for m in re.finditer(r"\b(with|without)\s+([A-Za-z0-9_.:-]+)", words):
                (self.perms.add if m.group(1) == "with" else self.perms.discard)(m.group(2))
        elif verb in ("click", "follow", "edit"):
            ok = self._row_verb(verb, v, notes)
        elif verb == "set":
            name = str(v.get("control", ""))
            r = self.root()
            controls = {str(c.get("id")) for c in r.get("controls") or [] if isinstance(c, dict)}
            if name.startswith("app.state."):
                self.state[name[10:]] = v.get("value") not in (None, "")
            elif name in controls or name in (r.get("state") or {}):
                self.controls[name] = v.get("value") not in (None, "")
            else:
                ok = False
                notes.append(f"RCH-2141: no control {name} on page {self.page}")
        elif verb in ("submit", "next", "complete"):
            ok = self._form(verb, v, notes)
        elif verb == "action":
            ok = self._action(str(v), notes)
        elif verb == "leave":
            if any(self.draft.values()):
                notes.append("the leave question: the draft is kept on the server")
            if isinstance(v, str):
                self.go(v, {}, notes)
        elif verb == "close":
            self.overlay = None
        return {"verb": verb, "ok": ok, "page": self.page, "notes": notes}

    def _row_verb(self, verb: str, v: dict, notes: List[str]) -> bool:
        p = self.panels().get(str(v.get("panel", "")))
        if p is None:
            notes.append(f"RCH-2141: no panel {v.get('panel')} on page {self.page}")
            return False
        rows = self.rows_of(p)
        n = int(v.get("row", 1))
        self.unread_click = False
        ref = p.get("rows") or p.get("data")
        if not rows and isinstance(ref, str) and not re.fullmatch(r"\$\.[A-Za-z_][A-Za-z0-9_]*", ref.strip()):
            self.unread_click, self.row = True, None       # never a guess: what the click does is not judged
            notes.append(f"not judged: the rows of panel {p.get('id')} are an expression the runner cannot read ({ref[:60]})")
            return True
        if n > len(rows):
            notes.append(f"row {n}: the panel has {len(rows)} synthetic rows")
            return False
        self.row = rows[n - 1] if rows else {}
        if verb == "follow":
            link = p.get("link") or next((c.get("link") for c in p.get("columns") or [] if isinstance(c, dict) and c.get("link")), None)
            if not isinstance(link, dict) or "page" not in link:
                notes.append(f"panel {p.get('id')} has no link to follow")
                return False
            self.go(str(link["page"]), {k: self.value(x) for k, x in (link.get("args") or {}).items()}, notes)
            return True
        if verb == "edit":
            ed = p.get("edit") if isinstance(p.get("edit"), dict) else {}
            action = ed.get("action") or (p.get("form") or {}).get("action")
            if not action:
                notes.append(f"panel {p.get('id')} is not editable through an action")
                return False
            key = p.get("rowKey") or (p.get("form") or {}).get("key")
            vals = {str(v.get("field")): v.get("value")}
            if key:
                vals[str(key)] = self.row.get(str(key))
            self.write(str(action), vals, notes)
            self.cells_pending = self.outcome == "sent"
            return True
        on = p.get("on") or {}
        self.effects(on.get("row-click") or on.get("select") or on.get("click") or [], notes)
        return True

    def _form(self, verb: str, v: dict, notes: List[str]) -> bool:
        pid = str(v.get("panel", ""))
        p = self.panels().get(pid)
        if p is None:
            notes.append(f"RCH-2141: no panel {pid} on page {self.page}")
            return False
        form = p.get("flow") if isinstance(p.get("flow"), dict) else p.get("form") if isinstance(p.get("form"), dict) else {}
        values = dict(v.get("values") or {})
        fields = [f for f in form.get("fields") or [] if isinstance(f, dict)]
        steps = [str(x.get("id")) for x in form.get("steps") or [] if isinstance(x, dict)]
        at = self.flow_step.get(pid, 0)
        here = [f for f in fields if not steps or f.get("step") == (steps[at] if at < len(steps) else None)] if verb == "next" else fields
        missing = [str(f["id"]) for f in here if f.get("required") and values.get(str(f["id"])) in (None, "")]
        for f in fields:
            fid = str(f.get("id"))
            if fid in values and f.get("type") in ("number", "integer", "amount") and isinstance(values[fid], str):
                try:
                    values[fid] = float(values[fid]) if f.get("type") != "integer" else int(values[fid])
                except ValueError:
                    pass
        if missing:
            self.outcome = "refused"
            notes.append(f"RCH-5010: required: {', '.join(missing)}")
            return True
        if verb == "next" and steps:
            self.flow_step[pid] = min(at + 1, len(steps) - 1)
            self.draft[pid] = True
            self.outcome = None
            return True
        self.event = values
        action = form.get("action")
        if action:
            self.write(str(action), values, notes)
        self.effects((p.get("on") or {}).get("submit") or [], notes)
        if verb == "complete" and self.outcome == "sent":
            self.status, self.draft[pid] = "submitted", False
        return True

    def _action(self, label: str, notes: List[str]) -> bool:
        for p in self.panels().values():
            for key in ("actions", "row-actions"):
                for a in p.get(key) or []:
                    if isinstance(a, dict) and str(a.get("label")) == label:
                        if key == "row-actions" and self.row is None:
                            rows = self.rows_of(p)
                            self.row = rows[0] if rows else {}
                        self.effects(a.get("do") or [], notes)
                        return True
        page = self.root().get("page")
        for a in [*(self.root().get("actions") or []), *((page.get("tools") or []) if isinstance(page, dict) else [])]:
            if isinstance(a, dict) and str(a.get("label")) == label:
                self.effects(a.get("do") or [], notes)
                return True
        notes.append(f"no action labelled {label!r} on page {self.page}")
        return False

    # ---- assertions --------------------------------------------------------------------------------------------------
    def judge(self, expect: dict) -> List[Dict[str, Any]]:
        """Each expectation with whether it holds and why not."""
        out = []
        for k, want in expect.items():
            res, why = self._judge(k, want)
            out.append({"assertion": k, "expected": want, "result": res, **({"why": why} if why else {})})
        return out

    def _judge(self, k: str, want: Any):
        if k in ("overlay", "state") and self.unread_click:
            return "not-judged", "the click was on rows the runner cannot read"
        if k == "page":
            return ("pass" if self.page == want else "fail"), ("" if self.page == want else f"the page is {self.page}")
        if k == "panel":
            return ("pass" if str(want) in self.panels() else "fail"), ""
        if k == "outcome" and self.outcome == UNREAD:
            return "not-judged", "the write's inputs hold an expression the runner cannot read"
        if k == "outcome":
            return ("pass" if self.outcome == want else "fail"), ("" if self.outcome == want else f"the outcome is {self.outcome}")
        if k == "dryRun" and self.outcome == UNREAD:
            return "not-judged", "nothing was sent"
        if k == "dryRun":
            return "pass", "every write of a driven session is a dry run"
        if k == "state":
            m = STATE_WORDS.match(str(want))
            if not m:
                return "not-judged", "the runner reads 'app.state.<name> set' or 'empty'"
            if "app.state." + m.group(1) in self.unknown:
                return "not-judged", f"app.state.{m.group(1)} was set from an expression the runner cannot read"
            got = self.state.get(m.group(1))
            return ("pass" if bool(got) == (m.group(2) == "set") else "fail"), ""
        if k == "rows":
            w = str(want)
            if w == "none written by the model":
                return "pass", "rows never come from a model (the host's check)"
            m = FILTERED.match(w)
            text = repr(self.root().get("data")) + repr([p.get("where") for p in self.panels().values()])
            if m:
                return ("pass" if f"app.state.{m.group(1)}" in text else "fail"), ""
            if w == "filtered to the picked key":
                return ("pass" if "args." in text else "fail"), ""
            return "not-judged", "a painted screen decides it"
        if k == "navigation":
            m = NO_PAGE.match(str(want))
            if not m:
                return "not-judged", "the runner reads 'no <page> page'"
            visible = [p for p in self.pages if self.may_open(p)]
            return ("pass" if m.group(1) not in visible else "fail"), ""
        if k == "open":
            return ("pass" if str(want).startswith("refused") and self.last_open_refused and self.last_open_refused in str(want) else "fail"), ""
        if k == "overlay":
            return ("pass" if self.overlay == want else "fail"), ""
        if k == "step":
            for pid, i in self.flow_step.items():
                p = self.panels().get(pid) or {}
                form = p.get("flow") if isinstance(p.get("flow"), dict) else p.get("form") or {}
                steps = [str(x.get("id")) for x in form.get("steps") or [] if isinstance(x, dict)]
                if steps and steps[i] == want:
                    return "pass", ""
            return "fail", ""
        if k == "draft":
            return ("pass" if want == "kept" and any(self.draft.values()) else "fail"), ""
        if k == "status":
            return ("pass" if self.status == want else "fail"), ""
        if k == "cell":
            return ("pass" if want == "pending" and self.cells_pending else "fail"), ""
        if k == "args":
            names = set(want) if isinstance(want, dict) else set()
            return ("pass" if names and names <= set(self.args) else "fail"), ""
        if k == "confirmation":
            return ("pass" if self.last_write else "fail"), "a write's confirmation is drawn by the host with the server's words"
        return "not-judged", "a painted screen decides it"

    def summary(self) -> Dict[str, Any]:
        """The session as it stands: page, overlay, state, controls and outcome."""
        return {"page": self.page, "overlay": self.overlay, "state": {n: ("unknown" if "app.state." + n in self.unknown else "set" if v else "empty")
                                                            for n, v in sorted(self.state.items())},
                "controls": {n: ("set" if v else "empty") for n, v in sorted(self.controls.items())}, "outcome": self.outcome,
                "writes": self.writes, "dry_run": True}


UNREAD = "not-judged"


class Unread(str):
    """An expression the runner cannot read (the rest is the compiler's): carried as itself, never turned into an empty value; a write that
    would send one is not sent and its step is not judged."""


def run(session: Session, steps: List[dict]) -> Dict[str, Any]:
    """Takes the steps; ``{steps: [{n, verb, ok, page, notes, assertions}], passed, failed, not_judged, state}`` (no value, no row)."""
    out, passed, failed, unjudged = [], 0, 0, 0
    for i, s in enumerate(steps, 1):
        r = session.step(s) if any(k != "expect" for k in s) else {"verb": None, "ok": True, "page": session.page, "notes": []}
        r["n"] = i
        if "expect" in s and isinstance(s["expect"], dict):
            r["assertions"] = session.judge(s["expect"])
            passed += sum(a["result"] == "pass" for a in r["assertions"])
            failed += sum(a["result"] == "fail" for a in r["assertions"])
            unjudged += sum(a["result"] == "not-judged" for a in r["assertions"])
        if not r["ok"]:
            failed += 1
        out.append(r)
    return {"steps": out, "passed": passed, "failed": failed, "not_judged": unjudged, "ok": failed == 0, "state": session.summary()}


def tables_answer(data: Dict[str, dict], not_offered: List[str]) -> Dict[str, Any]:
    """What a driven session says about its data: row counts and that they are synthetic; never a row."""
    return {"data": {n: {"rows": len(t.get("rows") or []), "synthetic": True, "source": t.get("source", "the column types")}
                     for n, t in sorted(data.items())}, "not_offered": sorted(not_offered)}
