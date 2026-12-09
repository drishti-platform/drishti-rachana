#!/usr/bin/env python3
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The GenUI evaluation runner (AI_GENUI 6, i9c lane GE): a set of tasks (a question, the shapes of the tables in hand, assertions over the
ViewModel) run through the kit's real tools with a model, and measured.

    python3 eval/rachana_eval.py run                         # the mock model, the whole set
    python3 eval/rachana_eval.py run --record eval/replays/mock.jsonl --json report.json
    python3 eval/rachana_eval.py replay eval/replays/mock.jsonl     # offline: no model, no tools, only the compiler and the assertions
    python3 eval/rachana_eval.py run --tasks var-by-desk-ranked,limit-use-table

The model is a plug-in: ``Model.attempts(task, tools)`` yields the model's successive drafts (panels text) for a task; the mock
(``MockModel``) plays the drafts a task carries under ``mock.attempts`` (what a competent model writes after reading the catalogue), so
the set runs with no network, no key and the same answers every time. A real provider adapter implements the same one method.

What a run does per task: ``search_fragments`` with the task's table shapes (retrieval: is a fragment the task accepts in the top
three?), then the model's drafts through ``check_sutra`` (at most three attempts, the kit's own limit), then, when no draft is valid, the
floor (a plain table of the first table, made without a model); the valid Sutra is built into a ViewModel over the fixture rows by the
compiler (the tools bundle on Node: ``eval/node/engine.mjs``) and the task's assertions are checked on it. Nothing here calls a model
or the network; a failure is a finding and is reported, never hidden.

A recorded run (``--record``) keeps each task's drafts, problems and final Sutra; ``replay`` rebuilds the ViewModels from them and checks
the assertions again, so the set can be re-verified offline and a change of a library or the compiler shows as a changed result.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import subprocess
import sys
from collections import Counter
from pathlib import Path
from typing import Any, Iterable, Optional

import yaml

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
KIT = ROOT / "tools" / "sajha"
for p in (KIT, ROOT / "python" / "src"):
    if str(p) not in sys.path:
        sys.path.insert(0, str(p))

BUNDLE = ROOT / "js" / "packages" / "rachana" / "dist" / "rachana.tools.js"
MAX_ATTEMPTS = 3


# ---- the compiler, on Node --------------------------------------------------------------------------------------------------------
class NodeEngine:
    """The tools bundle on Node (eval/node/engine.mjs), spoken to in JSON lines; offers what the kit asks of its engine."""

    def __init__(self, bundle: Path = BUNDLE):
        if not bundle.is_file():
            raise FileNotFoundError(f"{bundle} is missing: build it with python3 tools/js/build_js.py")
        self._p = subprocess.Popen(["node", str(HERE / "node" / "engine.mjs"), str(bundle)], stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                   text=True, cwd=ROOT)
        self._n = 0

    def _ask(self, req: dict) -> dict:
        self._n += 1
        self._p.stdin.write(json.dumps({"id": self._n, **req}) + "\n")
        self._p.stdin.flush()
        line = self._p.stdout.readline()
        if not line:
            raise RuntimeError("the node engine stopped")
        out = json.loads(line)
        if "error" in out and "problems" not in out and "viewModel" not in out:
            raise RuntimeError(out["error"])
        return out

    def check(self, sutra: str, file: str = "board.sutra.yaml", level: Optional[str] = None, files: Optional[dict] = None) -> dict:
        return self._ask({"op": "check", "sutra": sutra, "file": file, "files": files or {}})

    def doc_lint(self, text: str, file: str, kind: Optional[str] = None, severity: Optional[str] = None) -> list:
        return self._ask({"op": "lint", "text": text, "file": file, "kind": kind, "severity": severity})["problems"]

    def view(self, sutra: str, files: dict, tables: dict) -> dict:
        return self._ask({"op": "view", "sutra": sutra, "files": files, "tables": tables})

    def close(self) -> None:
        try:
            self._p.stdin.close()
            self._p.wait(timeout=5)
        except Exception:  # noqa: BLE001
            self._p.kill()


# ---- tasks and fixtures ------------------------------------------------------------------------------------------------------------
def load_fixture(name: str) -> dict:
    return json.loads((HERE / "fixtures" / f"{name}.json").read_text(encoding="utf-8"))


def load_tasks(folder: Path = HERE / "tasks", only: Optional[Iterable[str]] = None) -> list[dict]:
    tasks: list[dict] = []
    for f in sorted(folder.glob("*.yaml")):
        doc = yaml.safe_load(f.read_text(encoding="utf-8")) or {}
        for t in doc.get("tasks", []):
            t.setdefault("domain", doc.get("domain", ""))
            t["file"] = f.name
            tasks.append(t)
    ids = [t["id"] for t in tasks]
    dup = sorted({i for i in ids if ids.count(i) > 1})
    if dup:
        raise ValueError(f"duplicate task ids: {dup}")
    if only:
        want = set(only)
        tasks = [t for t in tasks if t["id"] in want]
    return tasks


def table_names(task: dict) -> list[tuple[str, bool]]:
    """(name, as_record) per table of a task: a name, or {name, record: true}."""
    return [(t, False) if isinstance(t, str) else (t["name"], bool(t.get("record"))) for t in task.get("tables", [])]


def task_hash(task: dict) -> str:
    keep = {k: task.get(k) for k in ("id", "ask", "tables", "expect")}
    keep["fixtures"] = [load_fixture(n) for n, _ in table_names(task)]
    return hashlib.sha256(json.dumps(keep, sort_keys=True, default=str).encode()).hexdigest()[:16]


def shapes_of(task: dict) -> dict:
    return {n: {"columns": load_fixture(n)["columns"]} for n, _ in table_names(task)}


# ---- the Sutra a draft stands in ----------------------------------------------------------------------------------------------------
def compose(task: dict, panels: str) -> str:
    """The Sutra for a draft: the header an agent writes (doc, libraries, title, data) and the model's panels text."""
    level = (re.match(r"#\s*rachana:\s*([0-9.]+)", panels) or [None, "1.3"])[1]       # the level of every library; a draft may open with "# rachana: 1.2" to say otherwise
    panels = re.sub(r"^#\s*rachana:.*\n", "", panels)
    libs = sorted({m.group(1) for m in re.finditer(r"use:\s*([a-z][a-z0-9-]*)/", panels)})
    header = {"rachana": float(level), "sutra": task["id"], "version": 1,
              "doc": {"summary": task["ask"][:118], "category": task.get("domain") or "general",
                      "description": f"Answers the request: {task['ask']} Figures are as supplied by the source; nothing is computed on the board beyond layout."},
              "libraries": [f"{n}@1" for n in libs], "title": {"id": "'" + re.sub(r"['\"\\\\]", "", task["ask"])[:60] + "'"},
              "data": {n: ({"table": n, "as": "record"} if rec else {"table": n}) for n, rec in table_names(task)}}
    head = yaml.safe_dump(header, sort_keys=False, allow_unicode=True, width=1000)
    return head + "panels:\n" + "".join("  " + ln + "\n" if ln.strip() else "\n" for ln in panels.rstrip("\n").splitlines())


def floor_panels(task: dict) -> str:
    """The floor: a plain table of the first table, made without a model (design 3.2)."""
    name = table_names(task)[0][0]
    cols = [c["name"] for c in load_fixture(name)["columns"]]
    spec = ", ".join("{ label: %s, bind: \"@.%s\" }" % (c, c) for c in cols)
    return f"- {{ use: core/data-table@1, with: {{ rows: \"$.{name}\", columns: [{spec}], title: {name} }} }}\n"


# ---- the model --------------------------------------------------------------------------------------------------------------------
class Model:
    name = "model"

    def attempts(self, task: dict, tools: dict) -> Iterable[Optional[str]]:
        """The drafts (panels text) in order; ``None`` as the first answer declines the task."""
        raise NotImplementedError


class MockModel(Model):
    """Plays the drafts a task carries (``mock.attempts``); ``mock.decline`` declines. Deterministic: the same set gives the same run."""
    name = "mock"

    def attempts(self, task, tools):
        m = task.get("mock") or {}
        if m.get("decline"):
            yield None
            return
        yield from m.get("attempts", [])


# ---- assertions over the ViewModel -------------------------------------------------------------------------------------------------
LISTS = ("bars", "rows", "cells", "items", "nodes", "points", "events", "entries", "tiles", "cards", "spans", "tasks", "columns")


def strings(v: Any) -> Iterable[str]:
    if isinstance(v, str):
        yield v
    elif isinstance(v, dict):
        for x in v.values():
            yield from strings(x)
    elif isinstance(v, list):
        for x in v:
            yield from strings(x)


def items_of(panel: dict) -> list:
    data = panel.get("data") or {}
    for k in LISTS:
        if isinstance(data.get(k), list):
            return data[k]
    if isinstance(data.get("x"), list):
        return data["x"]
    return []


def label_of(item: Any) -> str:
    if isinstance(item, dict):
        if isinstance(item.get("cells"), list) and item["cells"]:
            return str(item["cells"][0].get("text", ""))
        for k in ("label", "name", "text", "title", "headline"):
            if k in item:
                return str(item[k])
    return str(item)


def value_of(item: Any) -> Optional[float]:
    if isinstance(item, dict):
        if isinstance(item.get("value"), (int, float)):
            return float(item["value"])
        if isinstance(item.get("cells"), list):
            for c in item["cells"][1:]:
                t = str(c.get("text", "")).replace(",", "").replace("−", "-").replace("%", "")
                try:
                    return float(t)
                except ValueError:
                    continue
    return None


def groups(n: float) -> list[str]:
    """The ways a figure is written: 8377000 -> 8,377,000 (and with one or two decimals), as the amount formats do."""
    i = int(round(n)) if float(n).is_integer() or abs(n) > 1000 else None
    out = []
    if i is not None:
        out.append(f"{abs(i):,}")
    out += [f"{abs(n):,.1f}", f"{abs(n):,.2f}", f"{abs(n):g}"]
    return out


def plain(s: str) -> str:
    return s.replace("−", "-").replace(" ", " ")


def panel_matches(p: dict, sel: dict) -> bool:
    if "kind" in sel and p.get("kind") != sel["kind"]:
        return False
    if "id" in sel and p.get("id") != sel["id"]:
        return False
    if "title" in sel and sel["title"].lower() not in str(p.get("title", "")).lower():
        return False
    return True


def reads_of(sutra: str) -> set[str]:
    """table.COLUMN pairs the Sutra reads: its column mappings and its $.table.COLUMN references."""
    out: set[str] = set()
    doc = yaml.safe_load(sutra) or {}
    for m in re.finditer(r"\$\.([A-Za-z_][A-Za-z0-9_]*)\.([A-Za-z_][A-Za-z0-9_]*)", sutra):
        out.add(f"{m.group(1)}.{m.group(2)}")

    def walk(v: Any) -> None:
        if isinstance(v, dict):
            src = v.get("from")
            if isinstance(src, str) and isinstance(v.get("columns"), dict):
                m = re.search(r"\$\.([A-Za-z_][A-Za-z0-9_]*)", src)
                if m:
                    for c in v["columns"].values():
                        out.add(f"{m.group(1)}.{c}")
            for x in v.values():
                walk(x)
        elif isinstance(v, list):
            for x in v:
                walk(x)

    walk(doc.get("panels"))
    return out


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
        needs = (task.get("mock") or {}).get("needs")
        shapes = shapes_of(task)
        if not needs:
            used = sorted({m.group(1) for m in re.finditer(r"use:\s*([a-z0-9-]+/[a-z0-9-]+)", final or "")})
            needs = [{"query": task["ask"], "want": used}] if used else []
        out = []
        for n in needs:
            tabs = {t: shapes[t] for t in (n.get("tables") or list(shapes))}
            got = self.tools["search_fragments"].execute({"query": n["query"], "tables": tabs, "limit": 3})["results"]
            ids = [r["id"].split("@")[0] for r in got]
            out.append({"query": n["query"], "want": n["want"], "top3": ids, "hit": any(w in ids for w in n["want"])})
        return out

    def run_task(self, task: dict, model: Model) -> dict:
        shapes = shapes_of(task)
        fixtures = {n: load_fixture(n)["rows"] for n, _ in table_names(task)}
        rec: dict[str, Any] = {"id": task["id"], "domain": task.get("domain", ""), "ask": task["ask"], "task_hash": task_hash(task), "attempts": []}
        final, outcome = None, "board"
        drafts = iter(model.attempts(task, self.tools))
        first = next(drafts, None)
        if first is None and (task.get("mock") or {}).get("decline"):
            outcome = "declined"
        else:
            tried = 0
            todo = ([first] if first is not None else []) + list(drafts)
            for panels in todo[:MAX_ATTEMPTS]:
                tried += 1
                text = compose(task, panels)
                r = self.tools["check_sutra"].execute({"sutra": text, "tables": shapes})
                errs = [p for p in r["problems"] if p.get("severity", "error") == "error"]
                rec["attempts"].append({"sutra": text, "ok": r["ok"], "codes": sorted({p["code"] for p in errs}),
                                        "problems": [f"{p['code']} {p['message']}" for p in errs[:5]]})
                if r["ok"]:
                    final = text
                    break
            if final is None:
                outcome = "fallback"
                final = compose(task, floor_panels(task))
                r = self.checker.check(final, shapes, count=False)
                rec["floor_ok"] = bool(r["ok"])
        rec["outcome"], rec["sutra"] = outcome, final
        rec["retrieval"] = self.retrieval(task, final) if outcome == "board" else []
        return self.evaluate(task, rec, fixtures)

    def evaluate(self, task: dict, rec: dict, fixtures: dict) -> dict:
        vm = None
        if rec["sutra"]:
            out = self.engine.view(rec["sutra"], self.files_for(rec["sutra"]), fixtures)
            vm = out.get("viewModel")
            rec["view_error"] = None if vm else json.dumps(out.get("error") or out)[:300]
        rec["assertions"] = check_assertions(task.get("expect", []), vm, rec["sutra"], rec["outcome"])
        rec["panels"] = [p.get("kind") for p in (vm or {}).get("panels", [])]
        rec["pass"] = rec["outcome"] != "fallback" and all(a["ok"] for a in rec["assertions"]) and (rec["outcome"] == "declined" or vm is not None)
        return rec


# ---- the report -------------------------------------------------------------------------------------------------------------------
def report(results: list[dict], label: str) -> dict:
    n = len(results)
    boards = [r for r in results if r["outcome"] in ("board", "fallback")]
    answered = [r for r in results if r["outcome"] != "declined"]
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
           "declined": sum(1 for r in results if r["outcome"] == "declined"),
           "attempts_mean": round(sum(len(r["attempts"]) for r in answered) / max(len(answered), 1), 2),
           "retrieval_at_3": round(sum(1 for x in ret if x["hit"]) / max(len(ret), 1), 3), "retrieval_needs": len(ret),
           "problem_codes": dict(codes.most_common()),
           "failures": [{"id": r["id"], "outcome": r["outcome"],
                         "why": [a["detail"] for a in r["assertions"] if not a["ok"]] or (r["attempts"][-1]["problems"] if r["attempts"] else ["no draft"])}
                        for r in results if not r["pass"]],
           "retrieval_misses": [{"id": r["id"], **x} for r in results for x in r["retrieval"] if not x["hit"]]}
    return rep


def render(rep: dict) -> str:
    L = [f"evaluation {rep['label']}: {rep['passed']}/{rep['tasks']} tasks pass ({rep['pass_rate'] * 100:.1f}%)",
         f"  first-try validity {rep['first_try_validity']:.1%} · valid within 3 attempts {rep['validity_within_3']:.1%} · fulfilment of valid boards {rep['fulfilment']:.1%}",
         f"  fallbacks {rep['fallbacks']} · declined {rep['declined']} · mean attempts {rep['attempts_mean']} · retrieval@3 {rep['retrieval_at_3']:.1%} of {rep['retrieval_needs']} needs",
         f"  problem codes of failed attempts: {rep['problem_codes'] or 'none'}"]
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
        fixtures = {n: load_fixture(n)["rows"] for n, _ in table_names(t)}
        rec = h.evaluate(t, {k: v for k, v in rec.items() if k not in ("assertions", "panels", "pass", "view_error")}, fixtures)
        if was is not None and was != rec["pass"]:
            notes.append(f"{rec['id']}: recorded pass={was}, replayed pass={rec['pass']}")
        out.append(rec)
    for t in tasks:
        if t["id"] not in {r["id"] for r in out}:
            notes.append(f"{t['id']}: not in the recording")
    return out, notes


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    sub = ap.add_subparsers(dest="cmd", required=True)
    r = sub.add_parser("run", help="run the set with a model (default: the mock)")
    r.add_argument("--tasks", help="comma-separated task ids")
    r.add_argument("--record", help="write the transcripts here (JSONL)")
    r.add_argument("--json", help="write the report here")
    ho = sub.add_parser("heldout", help="retrieval@3 on the held-out question set (eval/heldout/retrieval.yaml), reported on its own")
    ho.add_argument("--json")
    rp = sub.add_parser("replay", help="re-verify a recorded run offline")
    rp.add_argument("recording")
    rp.add_argument("--json")
    a = ap.parse_args(argv)
    h = Harness()
    try:
        if a.cmd == "heldout":
            rep = heldout(h)
            print(render_heldout(rep))
            if a.json:
                Path(a.json).write_text(json.dumps(rep, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
            return 0
        if a.cmd == "run":
            tasks = load_tasks(only=a.tasks.split(",") if a.tasks else None)
            results = [h.run_task(t, MockModel()) for t in tasks]
            rep = report(results, "mock")
            if a.record:
                Path(a.record).write_text("".join(json.dumps(x, ensure_ascii=False, sort_keys=True) + "\n" for x in results), encoding="utf-8")
        else:
            results, notes = replay(h, Path(a.recording), load_tasks())
            rep = report(results, "replay of " + Path(a.recording).name)
            rep["replay_notes"] = notes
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
