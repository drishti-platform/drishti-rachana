# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The build loop's reasons: the brief and the plan of an application, read and checked here, and the build folders the kit keeps.

* **The brief** (``brief.yaml``, :data:`BRIEF_SCHEMA`): what the application is for, its readers, pages and intents, the contracts it uses,
  its state and events, acceptance sentences, findings. :func:`read_brief` checks it: the schema (``RGK-260``), the limits (``RGK-261``:
  40 pages, 60 intents a page, 40 acceptance sentences, 300 characters a sentence), unique ids, and the no-rows guard (``RGK-110``).
* **The plan** (``plan.yaml``, :data:`PLAN_SCHEMA`): the whole application decided before a page is written. :func:`read_plan` checks it
  against its brief and the application document (``RGK-264``, ``RGK-265``, ``RGK-267``, ``RGK-268``, ``RGK-269``); the backend adds what
  needs the caller (contracts offered, layers on the card, the skeleton check).
* **Work orders** (:func:`work_order`): the plan's slice for one page; names, types and words, never a row.
* **The score row** (:data:`COLUMNS`, :func:`score_row`): one line of ``kalpana-runs.tsv``; a column the kit does not measure is
  empty, never a guessed number.

**A person approves a shippable brief**: :meth:`BuildStore.approve_brief` is the host's, for its own screen, and no
tool calls it; a sent brief carries no approval (the schema has no such key). A brief with ``reference:`` is an evaluation task: it needs no
approval, plans and scores, and is never proposed, shared or promoted (``RGK-262``, :meth:`BuildStore.is_reference`).

The store keeps folders in memory, per process and per person (owner, folder), as the kit keeps its application versions."""
from __future__ import annotations

import copy
import hashlib
import json
import statistics
import threading
import time
from dataclasses import dataclass, field
from functools import lru_cache
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

import jsonschema

from . import apps

SCHEMAS = Path(__file__).resolve().parents[1] / "schemas" / "build"
BRIEF_SCHEMA = SCHEMAS / "app-brief-3.schema.json"
PLAN_SCHEMA = SCHEMAS / "app-plan-1.schema.json"

#: The limits of a brief
LIMITS = {"pages": 40, "intents_per_page": 60, "acceptance": 40, "sentence": 300, "bytes": 65536}
#: The budgets of a build; a host may change them (one process, one dict)
BUDGETS = {"plan_rounds": 3, "page_rounds": 6, "repair_rounds": 3, "escalations": 1, "calls": 400, "deadline_minutes": 30}
#: per person, the folders kept (the oldest goes first)
MAX_FOLDERS = 64

#: Library archetypes@1. Until the library is in the catalogue, these names are what a plan may pick; their signatures come with it.
ARCHETYPES_1 = ("list-detail", "admin-crud", "wizard", "approval-queue", "cockpit", "wall", "monitor", "settings")
LAYER_CARD = {"core": "sutra", "elements": "elements", "code": "code"}
ROLES = {"page": "page", "repair": "repair", "escalate": "planner"}

CODES = {
    "RGK-110": "a brief, plan or work order holds no row and no value: names and words only",
    "RGK-260": "the brief does not stand: mend what the problem names (schemas/build/app-brief-3.schema.json)",
    "RGK-261": "the brief is over a limit: 40 pages, 60 intents a page, 40 acceptance sentences, 300 characters a sentence",
    "RGK-262": "a brief with reference: is an evaluation task: it is never proposed, shared or promoted",
    "RGK-263": "the brief waits for a person's approval in the host's screen: no plan before it",
    "RGK-264": "the plan does not stand: mend what the problem names (schemas/build/app-plan-1.schema.json, the brief, the application)",
    "RGK-265": "the plan was written for another brief: take the digest put_brief answered and plan again",
    "RGK-266": "no build folder of that name for you: put_brief first",
    "RGK-267": "an archetype that is not in the library: pick one the answer lists, never invent one",
    "RGK-268": "no archetype fits: a person picks from mock-ups before this page is planned",
    "RGK-269": "an acceptance sentence that no page covers: name it in a page's covers",
    "RGK-270": "outside the plan: a page names only what its work order gives it",
    "RGK-271": "the ladder of a page: core before elements before code, a layer on your card, and a code page says why",
    "RGK-272": "budget reached: the run ends with what stands and the word incomplete",
    "RGK-273": "no frozen plan in the folder: plan_app first",
    "RGK-274": "the skeleton (the application document and one stub page a plan page) does not pass the application check",
    "RGK-275": "this backend keeps no build folders yet: use the standalone backend",
}

#: One row a run, in this order (``kalpana-runs.tsv``)
COLUMNS = ("run", "date", "toolchain", "task", "layer", "models", "pages", "counts", "first_pass_rate", "rounds_median", "rounds_max",
           "repaired_pages", "escalations", "failed_pages", "rewrite_page_operations", "hand_edits", "scenarios_passed",
           "scenarios_failed", "scenarios_not_judged", "accessibility_findings", "phone_findings", "containment_refusals", "tokens",
           "wall_seconds")
#: the columns the kit measures itself; the others are the runner's or a person's, empty here until they are measured
MEASURED = ("run", "date", "toolchain", "task", "layer", "pages", "rounds_median", "rounds_max", "repaired_pages", "escalations",
            "containment_refusals", "wall_seconds")
#: failed_pages is not measured here: the kit does not see check results until check_sutra reads the plan; a page that spent its rounds
#: is reported apart (``out_of_rounds``)
NAME_MAPS = ("fields", "pages")
ROW_WORDS = ("rows", "record", "records", "sample-row", "sample_rows", "sample", "value", "values", "secret", "token", "password")


def problem(code: str, message: str, path: str = "", file: str = "") -> Dict[str, Any]:
    """An error problem in the shape the compiler reports."""
    return {"code": code, "severity": "error", "message": message, "file": file, "path": path, "fix": {"hint": CODES.get(code, "")}}


def canonical(o: Any) -> str:
    """A value as JSON with sorted keys and no spaces, for digests."""
    return json.dumps(o, sort_keys=True, separators=(",", ":"), ensure_ascii=False)


def digest(o: Any) -> str:
    """The sha256: digest of a value's canonical JSON."""
    return "sha256:" + hashlib.sha256(canonical(o).encode("utf-8")).hexdigest()


@lru_cache(maxsize=None)
def _validator(path: str) -> jsonschema.Draft202012Validator:
    return jsonschema.Draft202012Validator(json.loads(Path(path).read_text(encoding="utf-8")))


def _parse(sent: Any, file: str, code: str) -> Tuple[Optional[dict], List[dict]]:
    """A brief or plan sent as a mapping or as YAML text (read as the server reads YAML: no aliases, no repeated keys, dates stay text)."""
    if isinstance(sent, str):
        if len(sent.encode("utf-8")) > LIMITS["bytes"]:
            return None, [problem(code, f"{file} is larger than {LIMITS['bytes']} bytes", "", file)]
        try:
            sent = apps.load_yaml(sent)
        except apps.Unreadable as e:
            return None, [problem("RCH-2001", f"{file} is not readable YAML ({e})", "", file)]
    if not isinstance(sent, dict):
        return None, [problem(code, f"{file} is a mapping", "", file)]
    if len(canonical(sent).encode("utf-8")) > LIMITS["bytes"]:
        return None, [problem(code, f"{file} is larger than {LIMITS['bytes']} bytes", "", file)]
    return copy.deepcopy(sent), []


def no_rows(node: Any, file: str, path: str = "", names: bool = False) -> List[dict]:
    """The RGK-110 guard over a brief or a plan: no key that holds data (rows, a record, a sample, values, a secret or token). The keys
    of a map of names (an event's ``fields``, the plan's ``pages``) are names the author chose, not data keys."""
    out: List[dict] = []
    if isinstance(node, dict):
        for k, v in node.items():
            if not names and str(k).lower() in ROW_WORDS:
                out.append(problem("RGK-110", f"{file} holds no {k}: names and words only, never a row, a value or a secret", f"{path}/{k}", file))
            else:
                out += no_rows(v, file, f"{path}/{k}", names=not names and str(k) in NAME_MAPS)
    elif isinstance(node, list):
        for i, v in enumerate(node):
            out += no_rows(v, file, f"{path}/{i}")
    return out


def _schema(doc: dict, schema: Path, code: str, file: str) -> List[dict]:
    """The schema's problems, said by rule and place; never by quoting the sent value (it may be anything, a row included)."""
    out = []
    for e in sorted(_validator(str(schema)).iter_errors(doc), key=lambda e: list(map(str, e.absolute_path))):
        at = "/" + "/".join(str(p) for p in e.absolute_path)
        if e.validator == "additionalProperties":
            what = e.message.split("(")[-1].rstrip(")") if "(" in e.message else "a key the schema does not name"
            words = f"no such key here: {what[:120]}"
        elif e.validator in ("maxLength", "maxItems", "maxProperties"):
            words = f"over its limit ({e.validator} {e.validator_value})"
        elif e.validator in ("minLength", "minItems", "minProperties"):
            words = f"too short or empty ({e.validator} {e.validator_value})"
        elif e.validator == "required":
            words = e.message[:160]
        elif e.validator in ("const", "enum", "type", "pattern"):
            words = f"not {'one of ' + ', '.join(map(str, e.validator_value)) if e.validator == 'enum' else ('the ' + e.validator + ' ' + str(e.validator_value))}"[:200]
        else:
            words = f"does not fit the schema ({e.validator})"
        p = problem(code, f"{file} {at if at != '/' else ''}: {words}".replace("  ", " "), at if at != "/" else "", file)
        p["rule"] = e.validator
        out.append(p)
        if len(out) >= 20:
            break
    return out


def _dupes(items: List[Any], key: str, path: str, file: str, code: str) -> List[dict]:
    seen, out = set(), []
    for i, x in enumerate(items or []):
        k = x.get(key) if isinstance(x, dict) else None
        if k in seen:
            out.append(problem(code, f"{file}: {key} '{k}' is named twice", f"{path}/{i}/{key}", file))
        seen.add(k)
    return out


# ---- the brief ------------------------------------------------------------------------------------------------------------

def read_brief(sent: Any, folder: str) -> Tuple[Optional[dict], List[dict]]:
    """(the brief, problems): None with problems when it does not stand. ``folder`` is the folder's name, which ``app:`` repeats."""
    doc, out = _parse(sent, "brief.yaml", "RGK-260")
    if doc is None:
        return None, out
    out += no_rows(doc, "brief.yaml")
    pages = doc.get("pages") if isinstance(doc.get("pages"), list) else []
    if len(pages) > LIMITS["pages"]:
        out.append(problem("RGK-261", f"{len(pages)} pages; at most {LIMITS['pages']}", "/pages", "brief.yaml"))
    for i, p in enumerate(pages):
        n = len(p.get("intents") or []) if isinstance(p, dict) else 0
        if n > LIMITS["intents_per_page"]:
            out.append(problem("RGK-261", f"page {i}: {n} intents; at most {LIMITS['intents_per_page']}", f"/pages/{i}/intents", "brief.yaml"))
    acc = doc.get("acceptance") if isinstance(doc.get("acceptance"), list) else []
    if len(acc) > LIMITS["acceptance"]:
        out.append(problem("RGK-261", f"{len(acc)} acceptance sentences; at most {LIMITS['acceptance']}", "/acceptance", "brief.yaml"))
    for p in _schema(doc, BRIEF_SCHEMA, "RGK-260", "brief.yaml"):
        if p.get("rule") in ("maxLength", "maxItems", "maxProperties"):   # a sentence over 300 characters, a list over its length
            p = problem("RGK-261", f"brief.yaml {p['path']} is over its limit ({LIMITS['sentence']} characters a sentence)", p["path"], "brief.yaml")
        out.append(p)
    if not out:
        if doc["app"] != folder:
            out.append(problem("RGK-260", f"brief.yaml names the application '{doc['app']}'; the folder is '{folder}'", "/app", "brief.yaml"))
        for key, path, k in (("pages", "/pages", "id"), ("acceptance", "/acceptance", "id"), ("states", "/states", "id"),
                             ("events", "/events", "name"), ("data", "/data", "use"), ("readers", "/readers", "role")):
            out += _dupes(doc.get(key) or [], k, path, "brief.yaml", "RGK-260")
        acts = doc.get("actions") or []
        out += [problem("RGK-260", f"brief.yaml: the action '{a}' is named twice", "/actions", "brief.yaml")
                for a in sorted({a for a in acts if acts.count(a) > 1})]
    if out:
        return None, out
    doc.setdefault("reference", None)
    doc.setdefault("findings", [])
    for k in ("data", "actions", "states", "events"):
        doc.setdefault(k, [])
    return doc, []


def brief_contracts(brief: dict) -> Tuple[List[str], List[str]]:
    """The tables and actions a brief names."""
    return sorted({d["use"] for d in brief.get("data") or []}), sorted(set(brief.get("actions") or []))


# ---- the plan -------------------------------------------------------------------------------------------------------------

def archetypes(catalogue_names: Optional[List[str]] = None) -> List[str]:
    """The archetypes a plan may pick, ``name@1``: the archetypes library's fragments when it is in the catalogue, else the eight names of ARCHETYPES_1."""
    names = catalogue_names if catalogue_names else list(ARCHETYPES_1)
    return [f"{n}@1" for n in names]


def app_document(text: str) -> Tuple[Optional[dict], List[dict]]:
    """The application document parsed, or the problems that refuse it."""
    if not isinstance(text, str) or not text.strip():
        return None, [problem("RGK-264", "plan_app needs the application document (app: its text)", "", "app")]
    try:
        doc = apps.load_yaml(text)
    except apps.Unreadable as e:
        return None, [problem("RCH-2001", f"the application document is not readable YAML ({e})", "", "app")]
    if not isinstance(doc, dict) or not isinstance(doc.get("pages"), dict):
        return None, [problem("RCH-2140", "the application document is a mapping with pages:", "/pages", "app")]
    return doc, []


def read_plan(sent: Any, brief: dict, brief_digest: str, app_text: str, known: List[str]) -> Tuple[Optional[dict], List[dict], List[dict]]:
    """(the plan, problems, needs-mockup pages) as far as the brief and the application document tell; the caller's part is the backend's."""
    plan, out = _parse(sent, "plan.yaml", "RGK-264")
    if plan is None:
        return None, out, []
    plan.pop("digest", None)                               # the digest is the kit's, written at the freeze
    out += no_rows(plan, "plan.yaml")
    out += _schema(plan, PLAN_SCHEMA, "RGK-264", "plan.yaml")
    if out:
        return None, out, []
    if plan["brief"] != brief_digest:
        return None, [problem("RGK-265", "plan.yaml names another brief than the folder's", "/brief", "plan.yaml")], []
    doc, more = app_document(app_text)
    if doc is None:
        return None, more, []
    name = brief["app"]
    if plan["app"] != f"{name}.app.yaml" or doc.get("app") != name:
        out.append(problem("RGK-264", f"the application of this folder is {name}.app.yaml (app: {name})", "/app", "plan.yaml"))
    reads, acts = set(plan["contracts"]["reads"]), set(plan["contracts"]["actions"])
    b_pages = {p["id"]: p for p in brief["pages"]}
    a_pages = {str(k): v for k, v in doc["pages"].items()}
    states = {s["id"] for s in brief["states"]} | {str(k) for k in (doc.get("state") or {})}
    events = {e["name"] for e in brief["events"]} | {str(k) for k in (doc.get("events") or {})}
    doc_actions = set(apps.strs(doc.get("actions")))
    for pid in sorted(set(b_pages) ^ set(plan["pages"])):
        where = "the brief" if pid in b_pages else "the plan"
        out.append(problem("RGK-264", f"page '{pid}' is in {where} only: the plan has exactly the brief's pages", f"/pages/{pid}", "plan.yaml"))
    for pid in sorted(set(plan["pages"]) ^ set(a_pages)):
        out.append(problem("RGK-264", f"page '{pid}' is not in both the plan and the application document's pages:", f"/pages/{pid}", "plan.yaml"))
    for a in sorted(acts - doc_actions):
        out.append(problem("RGK-264", f"the action '{a}' is in the plan's contracts and not in the application document's actions:",
                           "/contracts/actions", "plan.yaml"))
    for a in sorted(doc_actions - acts):
        out.append(problem("RGK-270", f"the application document lists the action '{a}', which the plan's contracts do not give",
                           "/actions", plan["app"]))
    covered, mockups = set(), []
    acc = {a["id"] for a in brief["acceptance"]}
    for pid, pg in sorted(plan["pages"].items()):
        at = f"/pages/{pid}"
        if pg["archetype"] is None:
            if not pg.get("mockup"):
                out.append(problem("RGK-264", f"page '{pid}': archetype null needs mockup: the reason no archetype fits", at, "plan.yaml"))
            else:
                mockups.append({"page": pid, "reason": pg["mockup"], "code": "RGK-268"})
        elif pg["archetype"] not in known:
            out.append(problem("RGK-267", f"page '{pid}': the archetype '{pg['archetype']}' is not in the library ({', '.join(known)})",
                               at + "/archetype", "plan.yaml"))
        if pg["layer"] == "code" and not pg.get("why"):
            out.append(problem("RGK-271", f"page '{pid}' is on the code layer: why: says what no element offers", at + "/why", "plan.yaml"))
        for k, have, what in (("reads", reads, "the plan's contracts.reads"), ("actions", acts, "the plan's contracts.actions"),
                              ("goes", set(plan["pages"]), "the plan's pages"), ("fires", events, "the brief's events"),
                              ("hears", events, "the brief's events")):
            for x in pg.get(k) or []:
                if x not in have:
                    out.append(problem("RGK-264", f"page '{pid}' {k} '{x}', which is not in {what}", f"{at}/{k}", "plan.yaml"))
        for k in ("reads", "writes"):
            for x in (pg.get("state") or {}).get(k) or []:
                if x not in states:
                    out.append(problem("RGK-264", f"page '{pid}' state.{k} '{x}', which is not a state of the brief", f"{at}/state/{k}", "plan.yaml"))
        b_args = [a["name"] for a in (b_pages.get(pid) or {}).get("args") or []]
        if pid in b_pages and sorted(pg.get("args") or []) != sorted(b_args):
            out.append(problem("RGK-264", f"page '{pid}' args {sorted(pg.get('args') or [])}; the brief's page has {sorted(b_args)}",
                               f"{at}/args", "plan.yaml"))
        for a in pg["covers"]:
            if a not in acc:
                out.append(problem("RGK-264", f"page '{pid}' covers '{a}', which is not an acceptance sentence of the brief", f"{at}/covers", "plan.yaml"))
        covered |= set(pg["covers"])
    for a in sorted(acc - covered):
        out.append(problem("RGK-269", f"the acceptance sentence {a} is covered by no page", "/pages", "plan.yaml"))
    return (None if out else plan), out, mockups


def skeleton(plan: dict, brief: dict, app_text: str) -> Dict[str, str]:
    """The application document and one stub page a plan page (no panel yet): its sutra and version as the document names them, its
    arguments with the brief's types, and a data entry for each table it reads. The application check then proves names, pages,
    arguments, tables and actions before any page is written."""
    doc = apps.load_yaml(app_text)
    name = doc["app"]
    level = apps.level(app_text) or "1.10"
    b_pages = {p["id"]: p for p in brief["pages"]}
    files = {f"{name}.app.yaml": app_text}
    for pid, page in (doc.get("pages") or {}).items():
        ref = str((page or {}).get("sutra", "")) if isinstance(page, dict) else ""
        m = apps.PAGE_REF.match(ref)
        if not m:
            continue
        pg = plan["pages"].get(str(pid)) or {}
        lines = [f"rachana: {level}", f"sutra: {m.group(1)}", f"version: {m.group(2)}", f"app: {name}",
                 f"title: {{id: \"'{pid}'\"}}"]                  # the page id (pattern-bound), never the brief's free text in an expression
        args = [a for a in (b_pages.get(str(pid)) or {}).get("args") or [] if a["name"] in (pg.get("args") or [])]
        if args:
            lines.append("args:")
            lines += [f"  {a['name']}: {{type: {_arg_type(a['type'])}, required: true}}" for a in args]
        if pg.get("reads"):
            lines.append("data:")
            lines += [f"  {_data_key(t)}: {{table: {t}}}" for t in pg["reads"]]
        lines.append("panels: []")
        files[f"pages/{m.group(1)}.sutra.yaml"] = "\n".join(lines) + "\n"
    return files


def _arg_type(t: str) -> str:
    return {"string": "text", "integer": "number", "decimal": "number", "datetime": "date"}.get(t, t)


def _data_key(table: str) -> str:
    return "".join(c if c.isalnum() else "_" for c in table)


# ---- work orders ----------------------------------------------------------------------------------------------------------

def work_order(b: "Build", page: str, role: str, round_no: int, tables: Dict[str, dict], offered_actions: Dict[str, dict],
               archetype_signature: Optional[dict], language: dict) -> Dict[str, Any]:
    """The plan's slice for one page; every name the page may use and nothing else. Columns are names, types, words and masks."""
    plan, brief = b.plan, b.brief
    pg = plan["pages"][page]
    doc = apps.load_yaml(b.app_text)
    ref = str((doc.get("pages") or {}).get(page, {}).get("sutra", ""))
    m = apps.PAGE_REF.match(ref)
    b_page = next(p for p in brief["pages"] if p["id"] == page)
    states = {s["id"]: s for s in brief["states"]}
    events = {e["name"]: e for e in brief["events"]}
    reads = []
    for t in pg.get("reads") or []:
        decl = tables.get(t) or {}
        reads.append({"table": t, "title": decl.get("title", t), "in-words": decl.get("in-words", ""),
                      "columns": [{k: c[k] for k in ("name", "type", "words", "label", "mask", "masked", "ref") if k in c}
                                  for c in decl.get("columns") or [] if isinstance(c, dict)]})
    return {
        "folder": b.folder, "page": page, "role": ROLES[role], "round": round_no, "plan": b.plan_digest, "app": brief["app"],
        "file": f"pages/{m.group(1)}.sutra.yaml" if m else "", "sutra": ref, "title": b_page["title"],
        "archetype": {"name": pg["archetype"], "signature": archetype_signature,
                      **({} if archetype_signature else {"note": "the archetypes library is not in this catalogue: the name only"})},
        "layer": pg["layer"], **({"why": pg["why"]} if pg.get("why") else {}), "phone": pg.get("phone") or "stacked",
        "intents": list(b_page["intents"]), **({"notes": b_page["notes"]} if b_page.get("notes") else {}),
        "reads": reads,
        "actions": [offered_actions[a] for a in pg.get("actions") or [] if a in offered_actions],
        "args": [a for a in b_page.get("args") or [] if a["name"] in (pg.get("args") or [])],
        "state": {k: [{"id": s, "type": states[s]["type"]} for s in (pg.get("state") or {}).get(k) or [] if s in states]
                  for k in ("reads", "writes")},
        "fires": [{"name": e, "fields": events.get(e, {}).get("fields") or {}} for e in pg.get("fires") or []],
        "hears": list(pg.get("hears") or []), "goes": list(pg.get("goes") or []), "overlays": list(pg.get("overlays") or []),
        "acceptance": [a for a in brief["acceptance"] if a["id"] in pg["covers"]],
        "app_file": {f"{brief['app']}.app.yaml": b.app_text},
        "language": language,
        "rules": ["name only the tables, actions, arguments, state, events, pages and overlays this order gives: anything else is "
                  "outside the plan (RGK-270)", f"write the page on the {pg['layer']} layer or a lower one (the ladder)",
                  "the page holds no row and no value: data comes from the tables named"],
        "budget": b.left(page),
    }


# ---- the store ------------------------------------------------------------------------------------------------------------

@dataclass
class Build:
    """One application being built by one person: brief, plan, rounds spent and approval."""
    owner: str
    folder: str
    brief: dict
    brief_digest: str
    started: float
    approved_by: Optional[str] = None
    approved_at: Optional[float] = None
    plan: Optional[dict] = None
    plan_digest: Optional[str] = None
    app_text: str = ""
    frozen_at: Optional[float] = None
    rounds: Dict[str, Dict[str, int]] = field(default_factory=dict)
    failed: List[str] = field(default_factory=list)
    calls: int = 0
    refusals: int = 0
    plan_rounds: int = 0

    @property
    def reference(self) -> bool:
        """Whether the brief is a reference build, which is never shipped."""
        return self.brief.get("reference") is not None

    @property
    def shippable(self) -> bool:
        """Whether it may ship: not a reference build, and approved."""
        return not self.reference and self.approved_by is not None

    def left(self, page: str) -> Dict[str, int]:
        """The rounds and calls still in the budget for a page."""
        r = self.rounds.get(page) or {}
        return {"page_rounds": BUDGETS["page_rounds"] - r.get("page", 0), "repair_rounds": BUDGETS["repair_rounds"] - r.get("repair", 0),
                "escalations": BUDGETS["escalations"] - r.get("escalate", 0), "calls": BUDGETS["calls"] - self.calls}

    def void_plan(self) -> Optional[Dict[str, Any]]:
        """What a changed brief discards (the frozen plan and its work orders), or None when nothing was frozen."""
        if self.plan_digest is None:
            return None
        gone = {"plan": self.plan_digest, "work_orders": sum(sum(r.values()) for r in self.rounds.values())}
        self.plan, self.plan_digest, self.app_text, self.frozen_at = None, None, "", None
        self.rounds, self.failed = {}, []
        return gone


class BuildStore:
    """The builds of this process, by owner and folder."""
    def __init__(self):
        self._lock = threading.Lock()
        self._folders: Dict[Tuple[str, str], Build] = {}

    def get(self, owner: str, folder: str) -> Optional[Build]:
        """The owner's build of a folder, or None."""
        with self._lock:
            return self._folders.get((owner, folder))

    def put_brief(self, owner: str, folder: str, brief: dict) -> Tuple[Build, Optional[Dict[str, Any]], bool]:
        """(the folder, what a changed brief voided, whether the brief changed). The same brief again keeps its approval and plan."""
        d = digest(brief)
        with self._lock:
            b = self._folders.get((owner, folder))
            if b is not None and b.brief_digest == d:
                return b, None, False
            voids = None
            if b is not None:
                voids = b.void_plan() or {}
                voids["brief"] = b.brief_digest
            nb = Build(owner, folder, brief, d, time.time())
            if b is not None:                              # a changed brief keeps the run's spent calls and refusals (no budget reset)
                nb.calls, nb.refusals, nb.started = b.calls, b.refusals, b.started
            self._folders[(owner, folder)] = nb
            mine = sorted((k for k in self._folders if k[0] == owner), key=lambda k: self._folders[k].started)
            for k in mine[:-MAX_FOLDERS]:
                self._folders.pop(k)
            return nb, voids, True

    def approve_brief(self, owner: str, folder: str, brief_digest: str, approver: str) -> Build:
        """The host's, for its own screen where a person reads the brief: never offered to a tool. A brief with reference: is never
        shippable and needs no approval; a stale digest is refused. Every approval and every refusal is an audit event."""
        from . import audit
        try:
            with self._lock:
                b = self._folders.get((owner, folder))
                if b is None:
                    raise ValueError("RGK-266:no build folder of that name")
                if b.reference:
                    raise ValueError("RGK-262:a brief with reference: is never shippable; it needs no approval")
                if b.brief_digest != brief_digest:
                    raise ValueError("RGK-265:the brief changed since it was read: read it again")
                if not approver or approver != owner:
                    raise ValueError("RGK-263:the person whose folder it is approves its brief, in the host's screen")
                b.approved_by, b.approved_at = approver, time.time()
        except ValueError as e:
            audit.event("approve-brief", folder=folder, digest=brief_digest, approver=approver, ok=False, code=str(e).partition(":")[0])
            raise
        audit.event("approve-brief", folder=folder, digest=brief_digest, approver=approver, ok=True)
        return b

    def freeze(self, b: Build, plan: dict, app_text: str) -> Tuple[str, Optional[Dict[str, Any]]]:
        """Freezes a plan and returns its digest and what it voided."""
        with self._lock:
            voids = b.void_plan()
            b.plan, b.app_text, b.frozen_at = plan, app_text, time.time()
            b.plan_digest = digest({"plan": plan, "app": app_text})
            b.plan_rounds = 0
            return b.plan_digest, voids

    def count_round(self, b: Build, page: str, role: str) -> Tuple[Optional[int], Optional[str]]:
        """(the round number, or None and why): the order of rounds (page rounds, then repair, then one escalation) and the budgets."""
        with self._lock:
            if b.frozen_at is not None and time.time() - b.frozen_at > BUDGETS["deadline_minutes"] * 60:
                return None, f"the deadline of {BUDGETS['deadline_minutes']} minutes since the freeze has passed"
            if b.calls >= BUDGETS["calls"]:
                return None, f"{BUDGETS['calls']} model calls for this application"
            if page in b.failed:
                return None, f"page '{page}' has failed: its rounds, repairs and escalation are spent"
            r = b.rounds.setdefault(page, {})
            cap = {"page": BUDGETS["page_rounds"], "repair": BUDGETS["repair_rounds"], "escalate": BUDGETS["escalations"]}[role]
            if role == "repair" and not r.get("page"):
                return None, "a repair round follows a page round"
            if role == "escalate" and not r.get("repair"):
                return None, "the escalation follows the repair rounds"
            if r.get(role, 0) >= cap:
                if role == "escalate":
                    b.failed.append(page)
                    return None, f"page '{page}' has failed after its escalation: the application is incomplete"
                return None, f"{cap} {role} rounds for page '{page}'" + ("; then repair" if role == "page" else "; then one escalation")
            r[role] = r.get(role, 0) + 1
            b.calls += 1
            return r[role], None

    def plan_round(self, b: Build, failed: bool) -> None:
        """Counts the planner's call, and a failed round."""
        with self._lock:
            b.calls += 1                                   # the planner's call
            if failed:
                b.plan_rounds += 1

    def refused(self, b: Optional[Build]) -> None:
        """Counts a refused call."""
        if b is not None:
            with self._lock:
                b.refusals += 1

    def is_reference(self, owner: str, app: str) -> bool:
        """Whether this person's kept brief for this application has reference: (then it is never proposed, shared or promoted). Per
        person: one person's evaluation task neither blocks nor reveals another's application of the same name."""
        with self._lock:
            b = self._folders.get((owner, app))
            return b is not None and b.reference

    def clear(self) -> None:
        """Forgets every build."""
        with self._lock:
            self._folders.clear()


STORE = BuildStore()


# ---- the score row --------------------------------------------------------------------------------------------------------

def score_row(b: Build, run: str, toolchain: str) -> Dict[str, Any]:
    """The score row of a folder as the kit knows it; a column it does not measure is "" (never a number made up)."""
    page_rounds = [r.get("page", 0) for p, r in sorted(b.rounds.items())]
    layers = sorted({pg["layer"] for pg in (b.plan or {}).get("pages", {}).values()})
    row = {c: "" for c in COLUMNS}
    row.update({"run": run, "date": time.strftime("%Y-%m-%d", time.gmtime()), "toolchain": toolchain, "task": b.folder,
                "layer": "+".join(layers), "pages": len(b.brief["pages"]),
                "rounds_median": (statistics.median(page_rounds) if page_rounds else ""), "rounds_max": (max(page_rounds) if page_rounds else ""),
                "repaired_pages": sum(1 for r in b.rounds.values() if r.get("repair")),
                "escalations": sum(r.get("escalate", 0) for r in b.rounds.values()),
                "containment_refusals": b.refusals, "wall_seconds": int(time.time() - b.started)})
    return row


def tsv(row: Dict[str, Any]) -> str:
    """A run row as one tab-separated line, tabs and line ends removed from values."""
    return "\t".join(str(row.get(c, "")).replace("\t", " ").replace("\n", " ").replace("\r", " ") for c in COLUMNS)
