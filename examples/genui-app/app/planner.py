# Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
"""The mock agent ("planner"): answers a question the way a model with the five MCP tools would, with NO model: deterministic intent
matching (keywords and patterns), parameters pulled from the words (desk, legal entity, region, date, counterparty ...) and a fixed,
realistic sequence of tool calls, every one made through the mock MCP server's JSON-RPC handler and recorded in the trace:

  describe_data -> search_fragments (per need) -> get_fragment -> assemble the Sutra -> check_sutra -> (repair, check again) -> publish_ui

Swap this module for a real model that calls the same tools at POST /mcp (see README) and nothing else changes: the board, the data host and
the UI are the same. The agent never sees a row: publish_ui is given table SOURCES (the Data Protocol host); the page reads the rows."""
from __future__ import annotations

import difflib
import json
import re
import threading
import time
from typing import Any, Optional

import yaml

from . import compiler, mcp, mockdata as md, recipes
from .recipes import BY_ID, EXAMPLES, Params
from .sutra import Draft

ACTIONS: list[dict] = []
SESSIONS: dict[str, dict] = {}
_LOCK = threading.Lock()
STOP = {"a", "an", "the", "me", "show", "give", "of", "for", "to", "and", "i", "can", "with", "by", "is", "are", "what", "how", "my", "our"}

# What a slip looks like in a first draft, so the trace shows a check failing and the agent repairing it (a model's typical mistakes).
SLIPS = {"var-dashboard": ("value: var99,", "value: var_99,"), "limit-breaches": ("table: breaches", "table: breach"),
         "var-explain": ("y: value", "y: val")}


def ladder() -> list[dict]:
    return [{"id": e.id, "level": e.level, "title": e.title, "question": e.question, "shows": e.shows, "bonus": e.bonus, "refine": e.refine,
             "version": "1.4" if e.level >= 7 and e.id not in ("backtest-and-stress",) else "1.3"} for e in EXAMPLES]


def record_action(name: str, body: dict) -> dict:
    ACTIONS.append({"at": time.strftime("%H:%M:%S"), "action": name, "detail": body})
    return {"ok": True, "message": f"{name} recorded (mock: nothing outside this demo was changed)", "action": name}


# ---- the tool client: JSON-RPC to the mock MCP server, in process, traced ---------------------------------------------------------------
class Tools:
    def __init__(self) -> None:
        self.trace: list[dict] = []
        self.shapes: dict[str, dict] = {}
        self.said: list[str] = []
        self._id = 0

    def say(self, text: str) -> None:
        self.said.append(text)
        self.trace.append({"n": len(self.trace) + 1, "kind": "say", "text": text})

    def call(self, name: str, args: dict, why: str = "") -> dict:
        self._id += 1
        req = {"jsonrpc": "2.0", "id": self._id, "method": "tools/call", "params": {"name": name, "arguments": args}}
        t0 = time.perf_counter()
        res = mcp.handle_rpc(req)
        ms = round((time.perf_counter() - t0) * 1000, 1)
        out = (res or {}).get("result", {}).get("structuredContent")
        if out is None:
            out = {"error": json.loads(json.dumps((res or {}).get("result") or (res or {}).get("error")))}
        events = compiler.drain_events()
        self.trace.append({"n": len(self.trace) + 1, "kind": "tool", "tool": name, "why": why, "request": req, "response": out, "ms": ms,
                           "summary": summarize(name, out)})
        for ev in events:                              # the page compiled for check_sutra (compiler.server = browser): in the trace
            self.trace.append({"n": len(self.trace) + 1, "kind": "compile", "where": ev["where"], "fn": ev["fn"], "ms": ev["ms"],
                               "text": f"the page compiled on the vendored Rachana bundle ({ev['fn']}, {ev['ms']} ms) and posted the verdict back"})
        return out

    def shape(self, view: str) -> dict:
        return self.shapes[view]

    # recipes' view of the tools
    def frag(self, need: str, want: str, view: str, entry: Optional[str] = None) -> dict:
        res = self.call("search_fragments", {"query": need, "tables": {view: self.shape(view)}, "limit": 4}, why=f"find a fragment for: {need}")
        hit = next((r for r in res.get("results", []) if r["id"] == want), None)
        if hit is None:
            self.say(f"{want} is not among the top matches for '{need}'; I use it anyway from my notes of the catalogue.")
            return {"use": want, "with": {}}
        use = json.loads(json.dumps(hit["use"]))
        if entry and entry != view:
            use = json.loads(json.dumps(use).replace(f"$.{view}", f"$.{entry}"))
        if hit is not res["results"][0]:
            self.say(f"The best match for '{need}' is {res['results'][0]['id']}, but {want} fits the shape better for this question.")
        return use

    def get(self, fid: str) -> dict:
        return self.call("get_fragment", {"id": fid, "include_source": False, "include_example": False}, why=f"read the interface of {fid}")


def summarize(name: str, out: dict) -> str:
    if "error" in out:
        return "error"
    if name == "describe_data":
        return f"{len(out.get('tables', []))} tables: " + ", ".join(t["name"] for t in out.get("tables", [])[:6])
    if name == "search_fragments":
        return f"{out.get('count', 0)} fragments: " + ", ".join(r["id"] for r in out.get("results", [])[:3])
    if name == "get_fragment":
        return f"{out.get('id')}: " + ", ".join(list(out.get("params", {}))[:6]) if out.get("found") else "not found"
    if name == "check_sutra":
        return ("OK" if out.get("ok") else f"{len([p for p in out.get('problems', []) if p.get('severity') == 'error'])} errors") + f" (attempt {out['attempt']['n']})"
    if name == "publish_ui":
        return f"board {out.get('board')} v{out.get('version')}" if out.get("published") else "refused: " + out.get("error", {}).get("code", "")
    return ""


# ---- understanding the question ---------------------------------------------------------------------------------------------------------------------------
def extract(q: str, example_id: Optional[str] = None) -> Params:
    t = q.lower()
    p = Params()
    for e, region in md.ENTITIES:
        if e.lower() in t:
            p.entity = e
    for word, ent, reg in (("emea", "NB Europe PLC", "EMEA"), ("europe", "NB Europe PLC", "EMEA"), ("amer", "NB Americas LLC", "AMER"),
                           ("americas", "NB Americas LLC", "AMER"), ("apac", "NB Asia Pte", "APAC"), ("asia", "NB Asia Pte", "APAC")):
        if re.search(rf"\b{word}\b", t):
            p.entity, p.region = ent, reg
    for d in md.DESKS:
        if re.search(rf"\b{d.lower()}\b", t):
            p.desk = d
    for _, (_, books, _) in md.DESKS.items():
        for bk in books:
            if bk.lower() in t:
                p.book = bk
    m = re.search(r"\b(20\d\d-\d\d-\d\d)\b", q)
    if m and m.group(1) in md.dates():
        p.date = m.group(1)
    elif "yesterday" in t and example_id not in ("var-explain",):
        p.date = md.dates()[-2]
    for c in md.COUNTERPARTIES:
        if c[0].lower() in t or (c[0].split()[0].lower() in t and len(c[0].split()[0]) > 4 and c[0].split()[0].lower() not in ("great", "lotus")):
            p.counterparty = c[0]
    m = re.search(r"\b(?:rated|rating)\s+(aaa|aa|a|bbb|bb|b)\b", t) or re.search(r"\b(aaa|bbb)\b", t)
    if m:
        p.rating = m.group(1).upper()
    for s in sorted({c[4] for c in md.COUNTERPARTIES}):
        if re.search(rf"\b{re.escape(s.lower())}\b", t) or re.search(rf"\b{re.escape(s.lower().rstrip('s'))}s?\b", t) and len(s) > 4:
            p.sector = s
    for c in sorted({c[2] for c in md.COUNTERPARTIES}):
        if c.lower() in t:
            p.country = c
    if p.counterparty and p.sector == "Banks":
        p.sector = None
    if re.search(r"\bbreach", t):
        p.status = "Breach"
    elif re.search(r"\bwarning", t):
        p.status = "Warning"
    m = re.search(r"\btop\s+(\d+)", t)
    if m:
        p.top = int(m.group(1))
    return p


def score(q: str) -> list[tuple[int, Any]]:
    t = q.lower()
    qs = set(re.findall(r"[a-z0-9&]+", t)) - STOP
    out = []
    for e in EXAMPLES:
        s = 0
        for pat in e.patterns:
            w = 5 if pat.startswith("!") else 2
            if re.search(pat.lstrip("!"), t):
                s += w
        es = set(re.findall(r"[a-z0-9&]+", e.question.lower())) - STOP
        if es and len(qs & es) / len(es) >= 0.6:
            s += 6
        out.append((s, e))
    return sorted(out, key=lambda x: (-x[0], x[1].level))


REFINE = re.compile(r"^\s*(now|only|just|and|also|but|then|restrict|filter|limit|narrow|same|for|switch|change|reset|clear|all\b|back)", re.I)
RESET = re.compile(r"\b(reset|clear|all desks|every desk|everything|no filter|remove (the )?filters?|back to all)\b", re.I)


# ---- the answer ---------------------------------------------------------------------------------------------------------------------------------------------------
def answer(question: str, session_id: str, example_id: Optional[str] = None) -> dict:
    with _LOCK:                                  # one agent run at a time (the kit's attempt counters and boards are per process)
        sess = SESSIONS.setdefault(session_id, {"board": None, "example": None, "params": Params()})
        tools = Tools()
        ex = BY_ID.get(example_id) if example_id else None
        refined = False
        ranked = score(question)
        top_score, top_ex = ranked[0]
        if ex is None:
            if top_score >= 2:
                ex = top_ex
            elif sess["example"] and (REFINE.search(question) or extract(question, sess["example"]).given() or RESET.search(question)):
                ex, refined = BY_ID[sess["example"]], True
        params = extract(question, ex.id if ex else None)
        if refined:
            base = sess["params"]
            if RESET.search(question):
                base = Params()
            merged = {**base.given(), **params.given()}
            params = Params(**merged)
            tools.say(f"This refines the previous question ({ex.title}): I keep the screen and change its filters to {params.label() or 'none'}.")
        elif ex and top_score >= 2 and not example_id:
            tools.say(f"I read this as '{ex.title}' (level {ex.level} of the ladder)" + (f"; filters from your words: {params.label()}." if params.given() else "."))
        elif ex and example_id:
            tools.say(f"You picked the example '{ex.title}'.")
        if ex is None:
            return _help(tools, question, sess)
        try:
            return _build(tools, ex, params, sess, question, refined)
        except Exception as e:  # noqa: BLE001 - a recipe bug must not take the page down
            tools.say(f"I could not finish: {e}")
            return {"ok": False, "error": str(e), "trace": tools.trace, "example": ex.id}


def _plain(q: str) -> str:
    return " ".join(w for w in re.findall(r"[a-z0-9&]+", q.lower()) if w not in STOP)[:80]


def _build(tools: Tools, ex, params: Params, sess: dict, question: str, refined: bool) -> dict:
    p = params
    # 1. what data is there?
    tools.say("First I look at what data I may read: names, columns and types, never rows.")
    found = tools.call("describe_data", {"query": _plain(ex.title + " " + ex.question)[:60], "limit": 20}, why="which tables could answer this?")
    for t in found.get("tables", []):
        tools.shapes[t["name"]] = {"columns": [{"name": c["name"], "type": c["type"]} for c in t["columns"]]}
    for name in ex.tables:
        if name not in tools.shapes:
            r = tools.call("describe_data", {"table": name}, why=f"I need the columns of {name}")
            for t in r.get("tables", []):
                tools.shapes[t["name"]] = {"columns": [{"name": c["name"], "type": c["type"]} for c in t["columns"]]}
    # 2. find fragments, read them, assemble
    tools.say("Now I search the fragment catalogue for each part of the screen, with the shape of the table it would show.")
    b = type("Build", (), {})()
    b.p, b.frag, b.get, b.say = p, tools.frag, tools.get, tools.say
    draft: Draft = ex.build(b)
    text = draft.text()
    tools.say(f"I assemble a Sutra (Rachana {draft.level}): {len(draft.panels)} panels, {len(draft.controls)} dropdown controls, {len(draft.data)} data entries.")
    slip = SLIPS.get(ex.id)
    if slip and slip[0] in text and not sess.get("no_slip"):
        text = text.replace(slip[0], slip[1], 1)
    # 3. check, repair, check
    views = sorted(draft.data[k]["table"] for k in draft.data if "table" in draft.data[k])
    offered = {v: tools.shape(v) for v in dict.fromkeys(views)}
    verdict = None
    for attempt in range(1, 4):
        verdict = tools.call("check_sutra", {"sutra": text, "tables": offered}, why="the mandatory check before publishing")
        errs = [x for x in verdict.get("problems", []) if x.get("severity", "error") == "error"]
        if verdict.get("ok"):
            warn = [x for x in verdict.get("problems", []) if x.get("severity") == "warning"]
            tools.say("The check passes" + (f" with {len(warn)} warnings." if warn else "."))
            break
        tools.say(f"The check found {len(errs)} problem(s): {verdict.get('summary', '')[:200]} I change only the lines named.")
        new = repair(text, errs)
        if new == text:
            break
        text = new
    if not verdict or not verdict.get("ok"):
        return {"ok": False, "error": "the Sutra did not pass the check", "trace": tools.trace, "sutra": text, "example": ex.id}
    # 4. publish with table SOURCES: the page reads rows from the backend
    base = mcp.public_url() + mcp.DATA_BASE
    sources = {n: {"protocol": base, "table": n} for n in verdict["plan"]["tables"]}
    args: dict[str, Any] = {"sutra": text, "check_token": verdict["check_token"], "title": draft.title, "tables": sources}
    if sess.get("board"):
        args["board"] = sess["board"]
    pub = tools.call("publish_ui", args, why="publish it as a live board: the page will read the tables from the data host")
    if not pub.get("published") and args.get("board"):
        tools.say("The earlier board has expired; I publish a new one.")
        args.pop("board")
        pub = tools.call("publish_ui", args, why="publish as a new board")
    if not pub.get("published"):
        return {"ok": False, "error": pub.get("error", {}).get("message", "publish refused"), "trace": tools.trace, "sutra": text, "example": ex.id}
    sess.update(board=pub["board"], example=ex.id, params=p)
    tools.say(f"Published: board {pub['board']} version {pub['version']}. The rows never passed through me; the page fetches them from the data host.")
    return {"ok": True, "example": ex.id, "level": ex.level, "title": draft.title, "summary": draft.doc["summary"], "board": {"id": pub["board"], "version": pub["version"],
            "url": f"/b/{pub['board']}", "refined": refined}, "sutra": text, "params": p.given(), "trace": tools.trace, "refine": ex.refine,
            "tables": list(sources), "fragments": pub.get("fragments", []), "rachana": draft.level}


def repair(text: str, problems: list[dict]) -> str:
    """Fix what a problem names: the wrong name on its line becomes the nearest of the names the check said were expected."""
    lines = text.split("\n")
    for pr in problems:
        exp = pr.get("expected") or []
        line = pr.get("range", {}).get("start", {}).get("line", 0) - 1
        if not exp or not (0 <= line < len(lines)):
            continue
        names = re.findall(r"'([^']+)'", pr.get("message", ""))
        for bad in names:
            if bad in exp:
                continue
            near = difflib.get_close_matches(bad, exp, n=1, cutoff=0.4) or exp[:1]
            if bad in lines[line]:
                lines[line] = lines[line].replace(bad, near[0])
                break
            # the problem may point at the start of a long flow mapping: look a few lines around
            hit = next((i for i in range(max(0, line - 3), min(len(lines), line + 4)) if bad in lines[i]), None)
            if hit is not None:
                lines[hit] = lines[hit].replace(bad, near[0])
                break
    return "\n".join(lines)


def _help(tools: Tools, question: str, sess: dict) -> dict:
    """An unmatched question: a screen that says what the agent can do, with the examples as a table."""
    tools.say("I do not recognise this as a question I can answer from my data; I show what I can do instead.")
    found = tools.call("describe_data", {"query": "var exposure limits pnl", "limit": 5}, why="remind myself what data there is")
    d = Draft("what-i-can-do", "What I can answer", "Questions this assistant can answer, from the risk and banking data it can read.",
              "A help screen: the example questions, from one number to a full page, with what each shows.", level="1.4")
    rows = [{"level": e.level, "question": e.question, "shows": e.shows} for e in EXAMPLES if not e.bonus or True]
    d.entry("examples", "examples")
    d.data["examples"] = {"table": "examples"}
    d.panel(id="sorry", kind="alert", is_="info", heading="I could not match that question",
            text=f"'{question[:80]}' is not something I can answer yet. Try one of these, or refine the last screen with words like 'now only EMEA'.", icon="info")
    d.panel(id="can-do", kind="table", title="Questions I can answer", rows="$.examples", search=True, columns=[
        {"label": "Level", "bind": "@.level"}, {"label": "Question", "bind": "@.question"}, {"label": "What you get", "bind": "@.shows"}])
    text = d.text()
    shape = {"columns": [{"name": "level", "type": "number"}, {"name": "question", "type": "text"}, {"name": "shows", "type": "text"}]}
    v = tools.call("check_sutra", {"sutra": text, "tables": {"examples": shape}}, why="check even a help screen")
    args: dict[str, Any] = {"sutra": text, "check_token": v.get("check_token", ""), "title": d.title, "tables": {"examples": {"rows": rows}}}
    if sess.get("board"):
        args["board"] = sess["board"]
    pub = tools.call("publish_ui", args, why="publish the help screen; its 12 rows are written by me, so they go inline")
    if not pub.get("published") and args.get("board"):
        args.pop("board")
        pub = tools.call("publish_ui", args, why="publish as a new board")
    if not pub.get("published"):
        return {"ok": False, "error": "could not publish the help screen", "trace": tools.trace}
    sess.update(board=pub["board"])
    return {"ok": True, "example": None, "level": 0, "title": d.title, "summary": d.doc["summary"],
            "board": {"id": pub["board"], "version": pub["version"], "url": f"/b/{pub['board']}", "refined": False}, "sutra": text, "params": {},
            "trace": tools.trace, "refine": [], "tables": ["examples"], "fragments": [], "rachana": d.level}
