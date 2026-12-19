#!/usr/bin/env python3
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The GenUI evaluation runner (AI_GENUI 6): the Sutra test set (``eval/tasks/*.jsonl``: a question, the tables in hand, assertions over the
ViewModel, accepted answers) run through the kit's real tools with a model, and scored (eval/scores.py).

    python3 eval/rachana_eval.py run                         # the mock model, the whole set
    python3 eval/rachana_eval.py run --record eval/replays/mock.jsonl --json report.json --scores line.jsonl --label mock
    python3 eval/rachana_eval.py replay eval/replays/mock.jsonl     # offline: no model, no tools, only the compiler and the assertions
    python3 eval/rachana_eval.py compare a.jsonl b.jsonl            # the ids whose outcome or pass differ (exit 1 if any)
    python3 eval/rachana_eval.py run --tasks var-by-desk-ranked,limit-use-table

The model is a plug-in (``Model.attempts(task, offer, tools)``, a generator): it yields a ``Draft`` (panels text) or an ``Ending`` (a
decline or a question back) and receives, by ``send()``, the problems the check found in its last draft. The mock (``MockModel``) plays the
drafts a task carries under ``mock``; a real adapter implements the same one method. Nothing here calls a model or the network.

What a run does per task: ``search_fragments`` with the task's table shapes (retrieval), the model's drafts through ``check_sutra`` (at
most three attempts, the kit's own limit; a draft naming another level than the task's is refused), then, when no draft is valid, the floor
(a plain table of the first table); the valid Sutra is built into a ViewModel over the fixture rows by the compiler (the tools bundle on
Node: ``eval/node/engine.mjs``) and the task's assertions, the data equality and the zero bars are checked on it. A failure is a finding.
"""
from __future__ import annotations

import argparse
import json
import math
import re
import subprocess
import sys
from collections import Counter
from dataclasses import dataclass
from datetime import date as _date
from pathlib import Path
from typing import Any, Generator, Iterable, Optional, Union

import yaml

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
KIT = ROOT / "tools" / "sajha"
for p in (KIT, ROOT / "python" / "src", HERE):
    if str(p) not in sys.path:
        sys.path.insert(0, str(p))

import scores  # noqa: E402
import taskset  # noqa: E402
from scores import (groups, items_of, label_of, panel_matches, plain, reads_of, strings, value_of)  # noqa: E402,F401  (the helpers the tests read as ev.*)
from taskset import (DEFAULT_LEVEL, MAX_ATTEMPTS, answerable, expected_ending, load_fixture, load_tasks, offer_of, shapes_of,  # noqa: E402,F401
                     table_names, task_hash)

BUNDLE = ROOT / "js" / "packages" / "rachana" / "dist" / "rachana.tools.js"
LEVEL_MARK = re.compile(r"^#\s*rachana:\s*([0-9.]+)[^\n]*\n?")


# ---- the compiler, on Node --------------------------------------------------------------------------------------------------------
class NodeEngine:
    """The tools bundle on Node (eval/node/engine.mjs), spoken to in JSON lines; offers what the kit asks of its engine."""

    def __init__(self, bundle: Path = BUNDLE):
        if not bundle.is_file():
            raise FileNotFoundError(f"{bundle} is missing: build it with python3 tools/js/build_js.py")
        self._p = subprocess.Popen(["node", str(HERE / "node" / "engine.mjs"), str(bundle)], stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                   text=True, cwd=ROOT)
        self._n = 0

    def _raw(self, req: dict) -> dict:
        """One request and its answer as written (an ``error`` in it is the engine's answer, not raised)."""
        self._n += 1
        self._p.stdin.write(json.dumps({"id": self._n, **req}) + "\n")
        self._p.stdin.flush()
        line = self._p.stdout.readline()
        if not line:
            raise RuntimeError("the node engine stopped")
        return json.loads(line)

    def _ask(self, req: dict) -> dict:
        out = self._raw(req)
        if "error" in out and "problems" not in out and "viewModel" not in out:
            raise RuntimeError(out["error"])
        return out

    def check(self, sutra: str, file: str = "board.sutra.yaml", level: Optional[str] = None, files: Optional[dict] = None) -> dict:
        return self._ask({"op": "check", "sutra": sutra, "file": file, "files": files or {}})

    def doc_lint(self, text: str, file: str, kind: Optional[str] = None, severity: Optional[str] = None) -> list:
        return self._ask({"op": "lint", "text": text, "file": file, "kind": kind, "severity": severity})["problems"]

    def view(self, sutra: str, files: dict, tables: dict) -> dict:
        return self._ask({"op": "view", "sutra": sutra, "files": files, "tables": tables})

    def answer_schema(self, offer: dict) -> dict:
        """The per-request answer schema of an offer (Java ``AnswerSchema`` through the bundle): ``{"schema": {...}, "text": "<the bundle's bytes>"}``."""
        return self._ask({"op": "schema", "offer": offer})

    def answer_read(self, text: str) -> dict:
        """What a constrained model's answer says (Java ``AnswerSchema.read`` through the bundle): ``{"ending": "declined"|"ask"|"",
        "words", "panels"}``, or ``{"error": ...}`` when the text is not the schema's object."""
        return self._raw({"op": "read", "answer": text})

    def close(self) -> None:
        try:
            self._p.stdin.close()
            self._p.wait(timeout=5)
        except Exception:  # noqa: BLE001
            self._p.kill()


# ---- the Sutra a draft stands in ----------------------------------------------------------------------------------------------------
def compose(task: dict, panels: str) -> str:
    """The Sutra for a draft: the header an agent writes (doc, libraries, title, data) and the model's panels text. The level is the task's."""
    panels = LEVEL_MARK.sub("", panels, count=1)
    level = task.get("level") or DEFAULT_LEVEL
    q = task["question"]
    libs = sorted({m.group(1) for m in re.finditer(r"use\"?:\s*\"?([a-z][a-z0-9-]*)/", panels)})
    header = {"rachana": float(level), "sutra": task["id"], "version": 1,
              "doc": {"summary": q[:118], "category": task.get("domain") or "general",
                      "description": f"Answers the request: {q} Figures are as supplied by the source; nothing is computed on the board beyond layout."},
              "libraries": [f"{n}@1" for n in libs], "title": {"id": "'" + re.sub(r"['\"\\\\]", "", q)[:60] + "'"},
              "data": {n: ({"table": n, "as": "record"} if rec else {"table": n}) for n, rec in table_names(task)}}
    head = yaml.safe_dump(header, sort_keys=False, allow_unicode=True, width=1000)
    return head + "panels:\n" + "".join("  " + ln + "\n" if ln.strip() else "\n" for ln in panels.rstrip("\n").splitlines())


def floor_panels(task: dict) -> str:
    """The floor: a plain table of the first table, made without a model."""
    t = task["tables"][0]
    cols = [c["name"] for c in load_fixture(t["fixture"])["columns"]]
    spec = ", ".join("{ label: %s, bind: \"@.%s\" }" % (c, c) for c in cols)
    return f"- {{ use: core/data-table@1, with: {{ rows: \"$.{t['name']}\", columns: [{spec}], title: {t['name']} }} }}\n"


# ---- the model --------------------------------------------------------------------------------------------------------------------
@dataclass(frozen=True)
class Draft:
    text: str
    tokens_in: int = 0
    tokens_out: int = 0
    seconds: float = 0.0


@dataclass(frozen=True)
class Ending:
    outcome: str                                                    # "declined" | "question"
    words: str = ""


class Model:
    name = "model"

    def attempts(self, task: dict, offer: dict, tools: dict) -> Generator[Union[Draft, Ending, str, None], Optional[list], None]:
        """Yields drafts (or an ending); after each failed check the harness sends the problems (``"<code> <message>"``) back."""
        raise NotImplementedError


class MockModel(Model):
    """Plays the drafts a task carries (``mock.attempts``), or its ending (``mock.ending``). Deterministic, and free of time: seconds are 0."""
    name = "mock"

    def attempts(self, task, offer, tools):
        m = task.get("mock") or {}
        if m.get("ending"):
            yield Ending(m["ending"], m.get("words", ""))
            return
        for text in m.get("attempts", []):
            yield Draft(text, 0, math.ceil(len(text) / 4), 0.0)


class ProviderModel(Model):
    """A model behind an OpenAI-compatible server (eval/providers/openai_compat.py), built from the resolved settings."""

    def __init__(self, client):
        self.client, self.name, self.stopped = client, "openai-compat", ""

    def attempts(self, task, offer, tools):
        from providers.openai_compat import ProviderError, SpendCapReached, prompt_for
        problems = None
        while True:
            try:
                r = self.client.chat(prompt_for(task, problems))
            except (SpendCapReached, ProviderError) as e:                  # the run goes on with the floor: no more drafts
                self.stopped = str(e)
                return
            problems = yield Draft(r.text.strip().strip("`").removeprefix("yaml").strip("\n") + "\n", r.tokens_in, r.tokens_out, r.seconds)


MODELS = {"mock": MockModel, "openai-compat": None, "direct": None}      # the two provider models are built in main() from the settings


def _norm(item: Any) -> Union[Draft, Ending]:
    if item is None:
        return Ending("declined")
    return Draft(item) if isinstance(item, str) else item


def _pull(gen, problems: Optional[list]):
    """The next item of a model's generator (``send`` when it takes it, ``next`` for a plain iterator); None when it is exhausted."""
    try:
        return gen.send(problems) if hasattr(gen, "send") else next(gen)
    except StopIteration:
        return StopIteration


def check_assertions(expect: list, vm: Optional[dict], sutra: Optional[str], outcome: str) -> list[dict]:
    """Every assertion of a task over the ViewModel built from the final Sutra: a list of {assertion, ok, detail}."""
    res = []
    panels = (vm or {}).get("panels", [])
    alltext = [plain(s) for s in strings(vm or {})]
    for a in expect or []:
        ok, detail = False, ""
        if "outcome" in a:
            ok, detail = outcome == a["outcome"], f"outcome is {outcome}"
        elif vm is None:
            ok, detail = False, f"no view ({outcome})"
        elif "panel" in a:
            sel = a["panel"]
            found = [p for p in panels if panel_matches(p, sel)]
            if "count" in a:
                ok, detail = len(found) == a["count"], f"{len(found)} panels of {sel}"
            else:
                for p in found:
                    its = items_of(p)
                    good = True
                    if "rows" in a and len(its) != a["rows"]:
                        good, detail = False, f"{len(its)} items, want {a['rows']}"
                    if good and "first" in a and not its:
                        good, detail = False, "no items"
                    if good and "first" in a and a["first"].lower() not in label_of(its[0]).lower():
                        good, detail = False, f"first is '{label_of(its[0])}', want '{a['first']}'"
                    if good and "last" in a and a["last"].lower() not in label_of(its[-1]).lower():
                        good, detail = False, f"last is '{label_of(its[-1])}', want '{a['last']}'"
                    if good and "sorted" in a:
                        vals = [value_of(i) for i in its]
                        if None in vals or not vals:
                            good, detail = False, "items carry no values to order"
                        else:
                            want = sorted(vals, reverse=a["sorted"] == "desc")
                            good = vals == want
                            detail = "" if good else f"values are {vals[:6]}, not {a['sorted']}ending"
                    if good and "has" in a:
                        texts = [plain(s) for s in strings(p)]
                        for w in ([a["has"]] if isinstance(a["has"], str) else a["has"]):
                            if not any(w.lower() in t.lower() for t in texts):
                                good, detail = False, f"the panel has no '{w}'"
                    if good:
                        ok, detail = True, ""
                        break
                else:
                    detail = detail or f"no panel of {sel} among {[(p.get('kind'), p.get('id')) for p in panels]}"
        elif "no_panel" in a:
            found = [p for p in panels if panel_matches(p, a["no_panel"])]
            ok, detail = not found, f"{len(found)} panels of {a['no_panel']}"
        elif "text" in a:
            ts = a["text"] if isinstance(a["text"], list) else [a["text"]]
            missing = [t for t in ts if not any(t.lower() in x.lower() for x in alltext)]
            ok, detail = not missing, f"missing {missing}"
        elif "figure" in a:
            fs = a["figure"] if isinstance(a["figure"], list) else [a["figure"]]
            missing = [f for f in fs if not any(g in x for x in alltext for g in groups(float(f)))]
            ok, detail = not missing, f"no text shows {missing}"
        elif "panels" in a:
            n, want = len(panels), a["panels"]
            lo, hi = (want, want) if isinstance(want, int) else (want.get("min", 0), want.get("max", 999))
            ok, detail = lo <= n <= hi, f"{n} panels"
        elif "reads" in a:
            have = reads_of(sutra or "")
            missing = [r for r in a["reads"] if r not in have]
            ok, detail = not missing, f"does not read {missing}"
        else:
            detail = f"unknown assertion {a}"
        res.append({"assertion": a, "ok": ok, "detail": "" if ok else detail})
    return res


# ---- the run ----------------------------------------------------------------------------------------------------------------------
class Harness:
    def __init__(self, engine: Optional[NodeEngine] = None):
        from drishti_rachana_genui import catalogue, checker
        from drishti_rachana_genui.settings import Settings, use
        self.engine = engine or NodeEngine()
        s = Settings.load({})
        s.libraries = [str(ROOT / "libraries")]
        s.require_engine = True
        s.audit_file = ""
        use(s)
        checker._engine = self.engine                        # the kit asks this engine for the compile and the doc lint
        self.checker = checker
        self.cat = catalogue.load(s.libraries)
        self.tools = {n: self._tool(n) for n in ("search_fragments", "get_fragment", "check_sutra")}
        self._accepted: dict = {}

    @staticmethod
    def _tool(name: str):
        import importlib.util
        spec = importlib.util.spec_from_file_location(name, KIT / "tools" / f"{name}.py")
        mod = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(mod)
        cls = next(v for v in vars(mod).values() if isinstance(v, type) and getattr(v, "TOOL", "") == name)
        return cls({})

    def files_for(self, sutra: str) -> dict:
        libs = [str(x).split("@")[0] for x in (yaml.safe_load(sutra) or {}).get("libraries", [])]
        return self.cat.library_files(libs)

    def retrieval(self, task: dict, final: Optional[str]) -> list[dict]:
        needs = task.get("retrieval")
        shapes = shapes_of(task)
        if not needs:
            used = sorted({m.group(1) for m in re.finditer(r"use\"?:\s*\"?([a-z0-9-]+/[a-z0-9-]+)", final or "")})
            needs = [{"query": task["question"], "want": used}] if used else []
        out = []
        for n in needs:
            tabs = {t: shapes[t] for t in (n.get("tables") or list(shapes))}
            got = self.tools["search_fragments"].execute({"query": n["query"], "tables": tabs, "limit": 3})["results"]
            ids = [r["id"].split("@")[0] for r in got]
            out.append({"query": n["query"], "want": n["want"], "top3": ids, "hit": any(w in ids for w in n["want"])})
        return out

    @staticmethod
    def fixture_rows(task: dict) -> dict:
        return {t["name"]: load_fixture(t["fixture"])["rows"] for t in task["tables"]}

    def run_task(self, task: dict, model: Model) -> dict:
        shapes = shapes_of(task)
        rec: dict[str, Any] = {"id": task["id"], "kind": task.get("kind", ""), "category": task.get("category", ""), "domain": task.get("domain", ""),
                               "question": task["question"], "task_hash": task_hash(task), "attempts": []}
        final, outcome, words = None, "board", None
        tin = tout = 0
        secs = 0.0
        gen = model.attempts(task, offer_of(task), self.tools)
        item = _pull(gen, None)
        while item is not StopIteration:
            d = _norm(item)
            if isinstance(d, Ending):
                outcome, words = d.outcome, d.words
                break
            tin, tout, secs = tin + d.tokens_in, tout + d.tokens_out, secs + d.seconds
            mark = LEVEL_MARK.match(d.text)
            if mark and mark.group(1) != task["level"]:
                msg = f"EVAL-LEVEL the draft is for level {mark.group(1)}; this task is level {task['level']}"
                rec["attempts"].append({"sutra": None, "ok": False, "codes": ["EVAL-LEVEL"], "problems": [msg]})
                problems = [msg]
            else:
                text = compose(task, d.text)
                r = self.tools["check_sutra"].execute({"sutra": text, "tables": shapes})
                errs = [p for p in r["problems"] if p.get("severity", "error") == "error"]
                problems = [f"{p['code']} {p['message']}" for p in errs[:5]]
                rec["attempts"].append({"sutra": text, "ok": r["ok"], "codes": sorted({p["code"] for p in errs}), "problems": problems})
                if r["ok"]:
                    final = text
                    break
            if len(rec["attempts"]) >= MAX_ATTEMPTS:
                break
            item = _pull(gen, problems)
        if hasattr(gen, "close"):
            gen.close()
        if final is None and outcome == "board":
            outcome = "fallback"
            final = compose(task, floor_panels(task))
            rec["floor_ok"] = bool(self.checker.check(final, shapes, count=False)["ok"])
        if words is not None:
            rec["ending_words"] = words
        rec["outcome"], rec["sutra"] = outcome, (final if outcome in ("board", "fallback") else None)
        rec["retrieval"] = self.retrieval(task, final) if outcome == "board" else []
        rec["t"] = {"rounds": len(rec["attempts"]), "tokens_in": tin, "tokens_out": tout, "seconds": round(secs, 3)}
        return self.evaluate(task, rec, self.fixture_rows(task))

    def accepted_views(self, task: dict, fixtures: dict, own: Optional[tuple] = None) -> list:
        """The ViewModels of the task's accepted answers (cached per process); ``own`` = (final Sutra, its ViewModel) is reused when it is one of them."""
        key = (task["id"], tuple(task.get("accepted", [])), task_hash(task))
        if key not in self._accepted:
            vms = []
            for text in task.get("accepted", []):
                s = compose(task, text)
                vms.append(own[1] if own and own[0] == s else self.engine.view(s, self.files_for(s), fixtures).get("viewModel"))
            self._accepted[key] = vms
        return self._accepted[key]

    def evaluate(self, task: dict, rec: dict, fixtures: dict) -> dict:
        vm = None
        if rec["sutra"]:
            out = self.engine.view(rec["sutra"], self.files_for(rec["sutra"]), fixtures)
            vm = out.get("viewModel")
            rec["view_error"] = None if vm else json.dumps(out.get("error") or out)[:300]
        rec["assertions"] = check_assertions(task.get("expect", []), vm, rec["sutra"], rec["outcome"])
        rec["panels"] = [p.get("kind") for p in (vm or {}).get("panels", [])]
        rec["bars"] = scores.bars_of(rec["sutra"] if rec["outcome"] == "board" else None, task, self.cat.find)
        ok = all(a["ok"] for a in rec["assertions"]) and not scores.broken(rec)
        if answerable(task):
            rec["m"] = rec["outcome"] == "board" and ok and vm is not None
            rec["d"] = bool(rec["m"] and scores.data_equal(vm, self.accepted_views(task, fixtures, (rec["sutra"], vm))))
            rec["pass"] = rec["m"]
        else:
            rec["m"], rec["d"] = ok and rec["outcome"] == expected_ending(task), None
            rec["pass"] = rec["m"]
        return rec


# ---- the report -------------------------------------------------------------------------------------------------------------------
def report(results: list[dict], label: str) -> dict:
    n = len(results)
    answered = [r for r in results if r["outcome"] not in ("declined", "question")]
    first_ok = [r for r in answered if r["attempts"] and r["attempts"][0]["ok"]]
    within = [r for r in answered if r["outcome"] == "board"]
    valid = [r for r in results if r["outcome"] == "board"]
    ful = [r for r in valid if all(a["ok"] for a in r["assertions"])]
    codes = Counter(c for r in results for a in r["attempts"] for c in a["codes"])
    ret = [x for r in results for x in r["retrieval"]]
    rep = {"label": label, "tasks": n, "passed": sum(1 for r in results if r["pass"]),
           "pass_rate": round(sum(1 for r in results if r["pass"]) / max(n, 1), 3),
           "first_try_validity": round(len(first_ok) / max(len(answered), 1), 3), "validity_within_3": round(len(within) / max(len(answered), 1), 3),
           "fulfilment": round(len(ful) / max(len(valid), 1), 3), "fallbacks": sum(1 for r in results if r["outcome"] == "fallback"),
           "declined": sum(1 for r in results if r["outcome"] == "declined"), "questions": sum(1 for r in results if r["outcome"] == "question"),
           "attempts_mean": round(sum(len(r["attempts"]) for r in answered) / max(len(answered), 1), 2),
           "retrieval_at_3": round(sum(1 for x in ret if x["hit"]) / max(len(ret), 1), 3), "retrieval_needs": len(ret),
           "problem_codes": dict(codes.most_common()),
           "failures": [{"id": r["id"], "outcome": r["outcome"],
                         "why": [a["detail"] for a in r["assertions"] if not a["ok"]] or (r["attempts"][-1]["problems"] if r["attempts"] else ["no draft"])}
                        for r in results if not r["pass"]],
           "retrieval_misses": [{"id": r["id"], **x} for r in results for x in r["retrieval"] if not x["hit"]]}
    secs = sorted(r["t"]["seconds"] for r in results if r.get("t", {}).get("seconds"))
    if secs:                                                        # a timed model (the mock is free of time): the speed of the run
        out_tokens = sum(r["t"]["tokens_out"] for r in results)
        rep["timing"] = {"tasks_timed": len(secs), "seconds_p50": _quantile(secs, 0.5), "seconds_p95": _quantile(secs, 0.95),
                         "tokens_out_per_second": round(out_tokens / max(sum(secs), 1e-9), 1)}
    return rep


def _quantile(xs: list, q: float) -> float:
    """The q-quantile of sorted values (nearest rank)."""
    return round(xs[min(len(xs) - 1, max(0, math.ceil(q * len(xs)) - 1))], 3)


def _pct(v: Optional[float]) -> str:
    return "-" if v is None else f"{v * 100:.1f}%"


def render(rep: dict) -> str:
    L = [f"evaluation {rep['label']}: {rep['passed']}/{rep['tasks']} tasks pass ({rep['pass_rate'] * 100:.1f}%)",
         f"  first-try validity {rep['first_try_validity']:.1%} · valid within 3 attempts {rep['validity_within_3']:.1%} · fulfilment of valid boards {rep['fulfilment']:.1%}",
         f"  fallbacks {rep['fallbacks']} · declined {rep['declined']} · questions {rep.get('questions', 0)} · mean attempts {rep['attempts_mean']} · retrieval@3 {rep['retrieval_at_3']:.1%} of {rep['retrieval_needs']} needs",
         f"  problem codes of failed attempts: {rep['problem_codes'] or 'none'}"]
    if "direct" in rep:
        d = rep["direct"]
        L.append(f"  direct profile: model {d['provider_model']} · seed {d['seed']} · card {d['card']} · {d['shots']} shots of {d['fragments']} fragments"
                 + (f" · stopped: {d['stopped']}" if d["stopped"] else ""))
    if "timing" in rep:
        t = rep["timing"]
        L.append(f"  seconds per task p50 {t['seconds_p50']} · p95 {t['seconds_p95']} · {t['tokens_out_per_second']} tokens out per second ({t['tasks_timed']} timed)")
    if "hosted_baseline" in rep:
        L.append(f"  hosted baseline: {rep['hosted_baseline']} · spent {rep['spent']}" + (f" · stopped: {rep['provider_stopped']}" if rep["provider_stopped"] else ""))
    for part in ("all", "heldout"):
        b = (rep.get("scores") or {}).get(part)
        if b and b["n"]:
            L.append(f"  {part}: C1 {_pct(b['C1'])} C3 {_pct(b['C3'])} M {_pct(b['M'])} D {_pct(b['D'])} Q {_pct(b['Q'])} worst {b['worst']} zero bars {'yes' if b['zero_bars'] else 'no'}")
    for f in rep["failures"]:
        L.append(f"  FAIL {f['id']} ({f['outcome']}): " + "; ".join(str(w) for w in f["why"])[:300])
    for m in rep["retrieval_misses"]:
        L.append(f"  MISS {m['id']}: '{m['query'][:50]}' wants {m['want']}, top3 {m['top3']}")
    return "\n".join(L)


def heldout(h: Harness) -> dict:
    """retrieval@3 on the held-out questions: text only, the ranker as a model's first call would meet it. Never tuned against."""
    qs = yaml.safe_load((Path(__file__).parent / "heldout" / "retrieval.yaml").read_text(encoding="utf-8"))["questions"]
    rows = []
    for q in qs:
        got = h.tools["search_fragments"].execute({"query": q["ask"], "limit": 3})["results"]
        ids = [r["id"].split("@")[0] for r in got]
        rows.append({"id": q["id"], "ask": q["ask"], "want": q["want"], "top3": ids, "hit": any(w in ids for w in q["want"])})
    return {"label": "held-out retrieval", "questions": len(rows), "hits": sum(1 for r in rows if r["hit"]),
            "retrieval_at_3": round(sum(1 for r in rows if r["hit"]) / max(len(rows), 1), 3), "misses": [r for r in rows if not r["hit"]]}


def render_heldout(rep: dict) -> str:
    L = [f"held-out retrieval@3 {rep['retrieval_at_3']:.1%} ({rep['hits']}/{rep['questions']})"]
    for m in rep["misses"]:
        L.append(f"  MISS {m['id']}: '{m['ask'][:60]}' wants {m['want']}, top3 {m['top3']}")
    return "\n".join(L)


def read_replay(path: Path) -> list[dict]:
    return [json.loads(x) for x in path.read_text(encoding="utf-8").splitlines() if x.strip()]


def replay(h: Harness, path: Path, tasks: list[dict]) -> tuple[list[dict], list[str]]:
    """Rebuilds each recorded task's ViewModel from its recorded final Sutra and checks the task's assertions again: no model, no tools."""
    by_id = {t["id"]: t for t in tasks}
    out, notes = [], []
    for rec in read_replay(path):
        t = by_id.get(rec["id"])
        if t is None:
            notes.append(f"{rec['id']}: no longer in the task set")
            continue
        if rec.get("task_hash") != task_hash(t):
            notes.append(f"{rec['id']}: the task or its tables changed since the recording (stale)")
        was = rec.get("pass")
        rec = h.evaluate(t, {k: v for k, v in rec.items() if k not in ("assertions", "panels", "pass", "view_error", "bars", "m", "d")}, h.fixture_rows(t))
        if was is not None and was != rec["pass"]:
            notes.append(f"{rec['id']}: recorded pass={was}, replayed pass={rec['pass']}")
        out.append(rec)
    for t in tasks:
        if t["id"] not in {r["id"] for r in out}:
            notes.append(f"{t['id']}: not in the recording")
    return out, notes


def compare(a: Path, b: Path) -> list[str]:
    """The ids whose outcome or pass differ between two recordings (or that only one holds)."""
    ra, rb = {r["id"]: r for r in read_replay(a)}, {r["id"]: r for r in read_replay(b)}
    out = [f"{i}: only in {a.name if i in ra else b.name}" for i in sorted(set(ra) ^ set(rb))]
    out += [f"{i}: {ra[i]['outcome']}/{ra[i]['pass']} -> {rb[i]['outcome']}/{rb[i]['pass']}" for i in sorted(set(ra) & set(rb))
            if (ra[i]["outcome"], ra[i]["pass"]) != (rb[i]["outcome"], rb[i]["pass"])]
    return out


def write_scores(path: str, results: list[dict], tasks: list[dict], label: str, day: Optional[str], model: Optional[dict]) -> dict:
    line = scores.score_line(results, tasks, label, day or _date.today().isoformat(), model, task_hash)
    Path(path).write_text(json.dumps(line, sort_keys=True, ensure_ascii=False) + "\n", encoding="utf-8")
    return line


def main(argv=None, opener=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    sub = ap.add_subparsers(dest="cmd", required=True)
    r = sub.add_parser("run", help="run the set with a model (default: the mock)")
    r.add_argument("--tasks", help="comma-separated task ids")
    r.add_argument("--model", default="mock", choices=sorted(MODELS))
    for opt in ("provider", "base-url", "key-env", "spend-cap", "retries", "settings", "seed", "extra", "card", "shots", "fragments"):
        r.add_argument("--" + opt, help="provider setting (CLI > env DRISHTI_EVAL_* > settings file > default)")
    r.add_argument("--provider-model", help="the model name sent to the provider server")
    r.add_argument("--record", help="write the transcripts here (JSONL)")
    r.add_argument("--json", help="write the report here")
    r.add_argument("--scores", help="write the one score line of the run here (JSONL)")
    r.add_argument("--label", help="the label of the score line (default: the model's name)")
    r.add_argument("--date", help="YYYY-MM-DD of the score line (default: today)")
    ho = sub.add_parser("heldout", help="retrieval@3 on the held-out question set (eval/heldout/retrieval.yaml), reported on its own")
    ho.add_argument("--json")
    rp = sub.add_parser("replay", help="re-verify a recorded run offline")
    rp.add_argument("recording")
    rp.add_argument("--json")
    rp.add_argument("--scores")
    rp.add_argument("--label")
    rp.add_argument("--date")
    cp = sub.add_parser("compare", help="the ids whose outcome or pass differ between two recordings")
    cp.add_argument("a")
    cp.add_argument("b")
    a = ap.parse_args(argv)
    if a.cmd == "compare":
        diff = compare(Path(a.a), Path(a.b))
        print("\n".join(diff) if diff else "the two recordings agree")
        return 1 if diff else 0
    if a.cmd == "run" and a.model in ("openai-compat", "direct"):
        from providers.openai_compat import OpenAiCompat, not_configured, resolve
        cli = {k: getattr(a, k, None) for k in ("provider", "base_url", "key_env", "spend_cap", "retries", "settings", "seed", "extra", "card", "shots", "fragments")}
        cli["model"] = a.provider_model
        s = resolve(cli)
        hosted = a.model == "openai-compat"                        # the hosted baseline needs a key; a local server for the direct profile may have none
        why = not_configured(s, need_key=hosted)
        if why:
            print(why + ("; hosted baseline: PENDING-KEY" if hosted else "; the direct profile is off"))
            return 0
        client = OpenAiCompat(s, opener=opener, need_key=hosted)
    h = Harness()
    try:
        if a.cmd == "heldout":
            rep = heldout(h)
            print(render_heldout(rep))
            if a.json:
                Path(a.json).write_text(json.dumps(rep, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
            return 0
        every = load_tasks()
        if a.cmd == "run":
            tasks = [t for t in every if not a.tasks or t["id"] in set(a.tasks.split(","))]
            if a.model == "direct":
                from providers.direct import DirectModel
                model = DirectModel(client, h.engine, Draft, Ending)
            else:
                model = ProviderModel(client) if a.model == "openai-compat" else MODELS[a.model]()
            results = sorted((h.run_task(t, model) for t in tasks), key=lambda x: x["id"])
            label = a.label or model.name
            rep = report(results, model.name)
            if a.model == "openai-compat":
                rep["hosted_baseline"] = "PENDING-KEY" if not client.s["key_env"] else "measured"      # the ship rule's "within 10 points of hosted" column
                rep["spent"], rep["provider_stopped"] = round(client.spent, 4), model.stopped
            elif a.model == "direct":
                rep["direct"] = {**model.record(), "stopped": model.stopped}
            if a.record:
                Path(a.record).write_text("".join(json.dumps(x, ensure_ascii=False, sort_keys=True) + "\n" for x in results), encoding="utf-8")
        else:
            tasks = every
            results, notes = replay(h, Path(a.recording), tasks)
            label = a.label or "replay"
            rep = report(results, "replay of " + Path(a.recording).name)
            rep["replay_notes"] = notes
        if a.scores:
            rep["scores"] = write_scores(a.scores, results, [t for t in tasks if t["id"] in {x["id"] for x in results}], label, a.date,
                                         model.record() if hasattr(locals().get("model"), "record") else {"name": getattr(locals().get("model"), "name", "mock")})["scores"]
        print(render(rep))
        for n in rep.get("replay_notes", []):
            print("  NOTE " + n)
        if a.json:
            Path(a.json).write_text(json.dumps(rep, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
        return 0 if not rep.get("replay_notes") else 1
    finally:
        h.engine.close()


if __name__ == "__main__":
    sys.exit(main())
