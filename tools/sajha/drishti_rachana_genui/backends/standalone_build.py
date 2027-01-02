# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The build loop on the standalone backend: ``put_brief``, ``plan_app``, ``get_work_order`` and ``score_run``.

The loop's policy lives here, not in a runner: every answer carries ``next``, the lawful next steps, each said with who takes it
(``agent`` or ``person``). Every answer is as the caller (``audit.caller()``, the card's permissions and layers); the contracts a plan may
name are the ones offered to the caller; no answer holds a row. Approving a brief is a person's, in the host's screen
(:meth:`build.BuildStore.approve_brief`): no method here approves, proposes or promotes."""
from __future__ import annotations

import json
from pathlib import Path
from typing import Any, Dict, List

from .. import actions, apps, appstore, audit, build, card, catalogue, tooling
from ..settings import settings

KIT = Path(__file__).resolve().parents[2]


def _refusal(code: str, message: str, **more: Any) -> Dict[str, Any]:
    return {**more, "error": tooling.error(code, message, build.CODES.get(code, ""))}


def _step(tool: str, by: str, words: str) -> Dict[str, str]:
    return {"tool": tool, "by": by, "words": words}


def _toolchain() -> str:
    try:
        return "rachana-genui " + json.loads((KIT / "plugin.json").read_text(encoding="utf-8"))["version"]
    except Exception:  # noqa: BLE001 - the toolchain column is words
        return "rachana-genui"


class StandaloneBuild:
    """The guided-build tools of the standalone backend: brief, plan, work orders, score."""
    # ---- put_brief ---------------------------------------------------------------------------------------------------
    def put_brief(self, a):
        """put_brief: stores an application's brief as a draft."""
        if not card.ai_on():
            return {"stored": False, "error": card.ai_refusal()}
        who, folder = audit.caller(), str(a.get("folder", ""))
        brief, problems = build.read_brief(a.get("brief"), folder)
        if brief is not None:
            problems = self._offered_problems(*build.brief_contracts(brief), "brief.yaml", ("/data", "/actions"))
        if problems:
            build.STORE.refused(build.STORE.get(who, folder))
            audit.event("put-brief", folder=folder, ok=False, codes=sorted({p["code"] for p in problems}))
            return {"stored": False, "folder": folder, "problems": problems,
                    "error": tooling.error(problems[0]["code"], "the brief is not stored: mend what the problems name",
                                           build.CODES.get(problems[0]["code"], "")),
                    "next": [_step("put_brief", "agent", "mend the brief and send it again")]}
        b, voids, changed = build.STORE.put_brief(who, folder, brief)
        audit.event("put-brief", folder=folder, ok=True, digest=b.brief_digest, reference=b.reference, changed=changed)
        out = {"stored": True, "folder": folder, "digest": b.brief_digest, "changed": changed, "reference": b.reference,
               "approved": b.approved_by is not None, "shippable": b.shippable, "pages": len(brief["pages"]),
               "acceptance": len(brief["acceptance"]), "findings": len(brief["findings"])}
        if voids:
            out["voids"] = voids
        if b.reference:
            out["reference_note"] = ("an evaluation task (reference:): it needs no approval, it plans and scores, and it is never proposed, "
                                     "shared or promoted (RGK-262)")
            out["next"] = [_step("plan_app", "agent", f"plan the application against brief {b.brief_digest}")]
        elif b.approved_by is None:
            out["next"] = [_step("", "person", "a person reads this brief (one page) and approves it in the host's screen; no tool approves"),
                           _step("plan_app", "agent", "after the approval: plan the application against this digest"),
                           _step("put_brief", "agent", "or change the brief (an approval holds for the exact brief only)")]
        else:
            out["next"] = [_step("plan_app", "agent", f"plan the application against brief {b.brief_digest}")]
        return out

    # ---- plan_app ----------------------------------------------------------------------------------------------------
    def plan_app(self, a):
        """plan_app: checks and freezes the plan of an application."""
        if not card.ai_on():
            return {"frozen": False, "status": "refused", "error": card.ai_refusal()}
        who, folder = audit.caller(), str(a.get("folder", ""))
        b = build.STORE.get(who, folder)
        if b is None:
            return _refusal("RGK-266", f"no build folder {folder} for you here", frozen=False, status="refused",
                            next=[_step("put_brief", "agent", "store the brief first")])
        if not b.reference and b.approved_by is None:
            return _refusal("RGK-263", "the brief waits for a person's approval", frozen=False, status="refused", folder=folder,
                            next=[_step("", "person", "a person reads and approves the brief in the host's screen")])
        if b.calls >= build.BUDGETS["calls"]:
            return _refusal("RGK-272", f"{build.BUDGETS['calls']} model calls for this application", frozen=False, status="incomplete",
                            folder=folder, next=[_step("score_run", "agent", "record the run as incomplete")])
        if b.plan_rounds >= build.BUDGETS["plan_rounds"]:
            return _refusal("RGK-272", f"{build.BUDGETS['plan_rounds']} plans with problems for this brief: a person reads the brief and "
                            "the problems", frozen=False, status="incomplete", folder=folder,
                            next=[_step("", "person", "a person reads the brief and the plan's problems; a changed brief starts again"),
                                  _step("score_run", "agent", "record the run as incomplete")])
        known = build.archetypes(self._archetype_names())
        plan, problems, mockups = build.read_plan(a.get("plan"), b.brief, b.brief_digest, str(a.get("app") or ""), known)
        skeleton = None
        if plan is not None:
            problems += self._offered_problems(plan["contracts"]["reads"], plan["contracts"]["actions"], "plan.yaml",
                                               ("/contracts/reads", "/contracts/actions"))
            usable = card.usable_layers()
            for pid, pg in sorted(plan["pages"].items()):
                if build.LAYER_CARD[pg["layer"]] not in usable:
                    problems.append(build.problem("RGK-271", f"page '{pid}' is on the {pg['layer']} layer, which your card leaves out "
                                                  f"(usable: {', '.join(usable)})", f"/pages/{pid}/layer", "plan.yaml"))
            if not problems:
                files = build.skeleton(plan, b.brief, str(a["app"]))
                checked = appstore.check(files)
                skeleton = {"ok": checked["ok"], "compiled": bool(checked.get("compiled")), "pages": len(files) - 1,
                            "problems": checked["problems"]}
                if "compiled_note" in checked:
                    skeleton["compiled_note"] = checked["compiled_note"]
                if not checked["ok"]:
                    problems.append(build.problem("RGK-274", "the skeleton does not pass the application check: its problems are in "
                                                  "skeleton.problems", "", "plan.yaml"))
        build.STORE.plan_round(b, failed=bool(problems))
        contained = any(p["code"] in ("RGK-111", "RGK-203", "RGK-270", "RGK-271") for p in problems)
        if contained:
            build.STORE.refused(b)
        out: Dict[str, Any] = {"folder": folder, "brief": b.brief_digest, "archetypes": known, "problems": problems}
        if skeleton is not None:
            out["skeleton"] = skeleton
        if problems:
            out.update({"frozen": False, "status": "problems", "error": tooling.error(problems[0]["code"], "the plan is not frozen: mend "
                        "what the problems name (nothing was frozen in part)", build.CODES.get(problems[0]["code"], "")),
                        "next": [_step("plan_app", "agent", "the planner mends the plan and sends it again (at most 3 times), then a "
                                       "critic reads it")]})
        elif mockups:
            out.update({"frozen": False, "status": "needs-mockup", "needs_mockup": mockups,
                        "error": tooling.error("RGK-268", "no archetype fits a page: a person picks from mock-ups first",
                                               build.CODES["RGK-268"]),
                        "next": [_step("", "person", "a person draws two or three mock-ups of each page named and picks one; the pick "
                                       "becomes an archetype of the library only by a person's decision"),
                                 _step("plan_app", "agent", "then plan again with an archetype for those pages")]})
        else:
            d, voids = build.STORE.freeze(b, plan, str(a["app"]))
            out.update({"frozen": True, "status": "frozen", "digest": d, "pages": sorted(plan["pages"]),
                        "next": [_step("get_work_order", "agent", f"one work order a page ({', '.join(sorted(plan['pages']))}); pages "
                                       "are independent and may be written in parallel"),
                                 _step("check_sutra", "agent", "check each page written with files: the application document and "
                                       "the page")]})
            out["skeleton_proven"] = bool(skeleton and skeleton.get("compiled"))
            if not out["skeleton_proven"]:              # the host's checks only: not the compiler's proof of the skeleton
                out["skeleton_note"] = ("the skeleton was not compiled here (no compiler of application levels): names, pages, "
                                        "arguments, tables and actions are the host's checks only")
                out["next"].insert(0, _step("", "agent", "compile the skeleton on an engine (a kit with the compiler, or a Drishti "
                                            "server) before the first work order"))
            if voids:
                out["voids"] = voids
        audit.event("plan-app", folder=folder, status=out["status"], codes=sorted({p["code"] for p in problems}))
        return out

    # ---- get_work_order ----------------------------------------------------------------------------------------------
    def work_order(self, a):
        """get_work_order: one page's slice of the frozen plan."""
        who, folder, page = audit.caller(), str(a.get("folder", "")), str(a.get("page", ""))
        role = str(a.get("role") or "page")
        b = build.STORE.get(who, folder)
        if b is None:
            return _refusal("RGK-266", f"no build folder {folder} for you here", next=[_step("put_brief", "agent", "store the brief first")])
        if b.plan is None:
            return _refusal("RGK-273", "the folder has no frozen plan", folder=folder,
                            next=[_step("plan_app", "agent", "freeze a plan first")])
        if page not in b.plan["pages"]:
            build.STORE.refused(b)
            return _refusal("RGK-270", f"page '{page}' is not in the frozen plan ({', '.join(sorted(b.plan['pages']))})", folder=folder,
                            next=[_step("plan_app", "agent", "a new page needs a new plan (it voids the frozen one)")])
        n, why = build.STORE.count_round(b, page, role)
        if n is None:
            audit.event("work-order", folder=folder, page=page, role=role, ok=False)
            return _refusal("RGK-272", why, folder=folder, page=page, incomplete=True, failed=list(b.failed),
                            next=[_step("score_run", "agent", "record the run: what stands, and the word incomplete")])
        offered = {x["name"]: tooling.action_shape(x) for x in actions.describe(card.permissions())}
        from . import standalone
        pg = b.plan["pages"][page]
        layer_card = build.LAYER_CARD[pg["layer"]]
        ladder = list(card.LEVELS)                              # sutra, elements, code: the page's layer and the ones below it
        usable = [x for x in card.usable_layers() if x in ladder and ladder.index(x) <= ladder.index(layer_card)]
        lang = card.card(usable, card.offered_kinds() if "elements" in usable else [], card.ai_on(), app_level=apps.level(b.app_text))
        order = build.work_order(b, page, role, n, standalone._TABLES, offered, self._archetype_signature(pg["archetype"]), lang)
        audit.event("work-order", folder=folder, page=page, role=role, round=n, ok=True)
        order["next"] = [_step("check_sutra", "agent", f"write {order['file']} from this order alone and check it with files (the "
                                                      "application document in app_file and the page)"),
                         _step("get_work_order", "agent", {"page": "if the check refuses: another page round; after the page rounds, "
                                                           "role repair from the compiler's messages only",
                                                           "repair": "if the check still refuses: another repair round, then role "
                                                           "escalate (the planner)",
                                                           "escalate": "if this fails, the page has failed and the application is "
                                                           "incomplete"}[role])]
        return order

    # ---- score_run ---------------------------------------------------------------------------------------------------
    def score_run(self, a):
        """score_run: the run's row of kalpana-runs.tsv."""
        who, folder = audit.caller(), str(a.get("folder", ""))
        b = build.STORE.get(who, folder)
        if b is None:
            return _refusal("RGK-266", f"no build folder {folder} for you here")
        run = str(a.get("run") or f"{folder}-{(b.plan_digest or b.brief_digest)[7:19]}")
        row = build.score_row(b, run, _toolchain())
        audit.event("score-run", folder=folder, run=run)
        # the kit does not see check results yet: a run is "not-judged" unless a page spent every round (then it is incomplete)
        complete = False if (b.plan is None or b.failed) else "not-judged"
        return {"folder": folder, "run": run, "row": row, "columns": list(build.COLUMNS), "header": "\t".join(build.COLUMNS),
                "tsv": build.tsv(row), "measured": list(build.MEASURED),
                "not_measured": [c for c in build.COLUMNS if c not in build.MEASURED],
                "complete": complete, "out_of_rounds": list(b.failed), "corpus": b.reference,
                "counts_note": "whether an evaluation task counts is judged by the evaluation runner after its scenarios, never "
                               "by the kit; an application with a failed page never counts",
                "next": [_step("", "agent", "the evaluation runner appends tsv to eval/results/kalpana-runs.tsv and fills the columns "
                                            "not_measured names (an empty column is not measured, never zero)")]}

    # ---- helpers -----------------------------------------------------------------------------------------------------
    @staticmethod
    def _offered_problems(reads: List[str], acts: List[str], file: str, paths) -> List[dict]:
        tables = set(appstore.offered_tables())
        offered = {x["name"] for x in actions.describe(card.permissions())}
        out = [build.problem("RGK-111", f"table '{t}' is not offered to you: name it under findings instead", paths[0], file)
               for t in reads if t not in tables]
        out += [build.problem("RGK-203", f"action '{x}' is not offered to you (describe_actions): name it under findings instead",
                              paths[1], file) for x in acts if x not in offered]
        return out

    @staticmethod
    def _archetype_names() -> List[str]:
        try:
            cat = catalogue.load(settings().libraries)
            lib = cat.libraries.get("archetypes")
            if not lib:
                return []
            return sorted({e.name for e in cat.entries.values() if e.library == "archetypes" and e.major == 1})
        except Exception:  # noqa: BLE001 - no library: the fixed names
            return []

    @staticmethod
    def _archetype_signature(ref) -> Any:
        if not ref:
            return None
        try:
            cat = catalogue.load(settings().libraries)
            e = cat.find(f"archetypes/{ref}")
            return None if e is None or e.library != "archetypes" else e.shape()
        except Exception:  # noqa: BLE001
            return None
