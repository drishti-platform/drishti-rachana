# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""What the application tools share across both backends, so that their answers are written once: the action contracts in one shape, the
smoke answer of a preview, the proposal package, the drive and test answers, and the agent-facing error (``{code, message, fix}``)."""
from __future__ import annotations

from typing import Any, Dict, List, Optional

from . import apps, card, drive

NEXT_PROPOSE = ("a person proposes this draft in the host's application screen (Applications, Drafts): proposing, approving, sharing and "
                "promoting are a person's, never a tool's")


def error(code: str, message: str, hint: str = "") -> Dict[str, Any]:
    """An error in the shape every tool answers, with the code's hint."""
    return {"code": code, "message": message, "fix": {"hint": hint or card.CODES.get(code, "")}}


def action_shape(a: Dict[str, Any]) -> Dict[str, Any]:
    """One action contract as every backend answers it: name, title, words, mode, input fields (id, type, required, values?), confirm
    and four_eyes where the host says them. Names, words and shapes; never a value."""
    raw_input = a.get("input") or []
    if isinstance(raw_input, dict):
        fields = [{"id": f, "type": d.get("type", "text"), "required": bool(d.get("required")),
                   **({"values": list(d.get("enum") or d.get("values"))} if (d.get("enum") or d.get("values")) else {})}
                  for f, d in raw_input.items()]
    else:
        fields = [{"id": f.get("id"), "type": f.get("type", "text"), "required": bool(f.get("required")),
                   **({"values": _choices(f)} if _choices(f) else {})} for f in raw_input if isinstance(f, dict)]
    out = {"name": a.get("name") or a.get("id"), "title": a.get("title") or a.get("name") or a.get("id"),
           "words": a.get("words") or a.get("about") or a.get("title") or "",
           "mode": a.get("mode") or ("compute" if a.get("kind") == "compute" else "write"), "input": fields}
    for k in ("confirm", "four_eyes", "requires"):
        if a.get(k) not in (None, "", []):
            out[k] = a[k]
    return out


def _choices(f: Dict[str, Any]) -> List[Any]:
    """A field's allowed values: the server sends ``options`` (each a value, or ``{value, label}``); the kit's own contracts ``values``."""
    raw = f.get("options") if f.get("options") else f.get("values")
    if not isinstance(raw, list):
        return []
    return [x.get("value") if isinstance(x, dict) and "value" in x else x for x in raw]


def smoke(folder: apps.Folder, check: Dict[str, Any]) -> Dict[str, Any]:
    """The headless smoke answer of a preview: what can be told without a browser (compiled, per page: panels, kinds, element and code panels
    with their alt text), and what was not run (painting, layout, console) said plainly, never implied."""
    pages = []
    for p in folder.capability["pages"]:
        root = folder.roots.get(p["file"], {})
        panels: list = []
        for k in apps.PANEL_LISTS:
            if k in root:
                apps._panel_list(root[k], panels)
        no_alt = []
        for m in apps._walk(root):
            if isinstance(m.get("kind"), str) and (m["kind"].startswith("el.") or m["kind"] == "code") and not str(m.get("alt") or "").strip():
                no_alt.append(str(m.get("id", "")))
        pages.append({"page": p["id"], "panels": len(panels), "kinds": sorted({x["kind"] for x in panels if x["kind"]}),
                      "accessibility": {"ok": not no_alt, "without_alt": no_alt}})
    return {"compiled": bool(check.get("compiled")), "painted": "not-run",
            "painted_note": "a headless paint needs the host's browser; the host paints the preview when the author opens it",
            "layout": "not-run", "console": "not-run", "pages": pages,
            "problems": [p.get("code") for p in check.get("problems") or []]}


OLDER_SERVER_NOTE = ("the host's checks only: this Drishti server does not say whether it compiles applications (older than the "
                     "application compiler), so nothing here is a compile; a person's review decides")


def compiled_state(out: Dict[str, Any]) -> Dict[str, Any]:
    """The one rule for ``compiled``: true only when the checker says it compiled the folder (a Drishti server with the application
    compiler, or the engine here); a server that does not say is an older one: ``compiled: false`` with the note. Never implied."""
    if out.get("compiled") is True:
        out.pop("compiled_note", None)
    else:
        out["compiled"] = False
        out.setdefault("compiled_note", OLDER_SERVER_NOTE)
    return out


def proposal(stored: Dict[str, Any], diff: Optional[Dict[str, Any]], tests: Optional[Dict[str, Any]],
             checked: Optional[Dict[str, Any]] = None) -> Dict[str, Any]:
    """What propose_app hands back: the draft it stored, its diff and capability, the test results, whether the check compiled it; and that
    a person submits it. ``stored`` is true only for a draft of the caller: content that is already a decided version (proposed, approved,
    retired) answers that version with ``stored: false`` and says so; nothing was kept."""
    state_now = stored.get("state", "draft")
    out = {"stored": state_now == "draft", "proposed": False, "app": stored["app"], "version": stored["version"], "state": state_now,
           "base": stored.get("base"), "capability": stored.get("capability"), "diff": diff, "tests": tests, "next": NEXT_PROPOSE}
    if state_now != "draft":
        out["exists"] = True
        out["exists_note"] = (f"this content is already the {state_now} version {stored['version'][:12]}: nothing was stored; change "
                              "something to make a new draft")
    state = compiled_state(dict(checked or {}))
    out["compiled"] = state["compiled"]
    if "compiled_note" in state:
        out["compiled_note"] = state["compiled_note"]
    if diff is not None:
        out["widens"] = bool(diff.get("widens"))
    return out


def session_answer(app: str, version: str, source: str, run: Dict[str, Any], data: Dict[str, dict], not_offered: List[str]) -> Dict[str, Any]:
    """What drive_app answers for one run."""
    return {"app": app, "version": version, "source": source, "driven": True, "dry_run": True, **run, **drive.tables_answer(data, not_offered)}


def test_answer(app: str, version: str, results: List[Dict[str, Any]], data: Dict[str, dict], not_offered: List[str]) -> Dict[str, Any]:
    """What test_app answers: each scenario and the counts."""
    passed = sum(1 for r in results if r.get("ok"))
    return {"app": app, "version": version, "dry_run": True, "scenarios": results, "count": len(results), "passed": passed,
            "failed": len(results) - passed, "ok": bool(results) and passed == len(results),
            "assertions": {k: sum(r.get(k, 0) for r in results) for k in ("passed", "failed", "not_judged")},
            **drive.tables_answer(data, not_offered)}


def run_scenarios(folder: apps.Folder, data: Dict[str, dict], dry_run: drive.DryRun, permissions: List[str], only: str = "") -> List[Dict[str, Any]]:
    """Runs every scenario file of a folder and returns their results."""
    results = []
    for path in sorted(p for p in folder.files if p.startswith("tests/")):
        sc = apps.read_scenario(path, folder.files[path])
        if only and only not in (sc["name"], path):
            continue
        if not sc["ok"]:
            results.append({"file": path, "name": sc["name"], "ok": False, "problems": sc["problems"],
                            "error": error("RGK-219", "the scenario cannot run as written")})
            continue
        r = drive.run(drive.Session(folder, data, dry_run, permissions), sc["steps"])
        judged = r["passed"] + r["failed"] > 0
        one = {"file": path, "name": sc["name"], "ok": r["ok"] and r["passed"] > 0, "passed": r["passed"], "failed": r["failed"],
               "not_judged": r["not_judged"], "judged": judged, "steps": r["steps"]}
        if not judged:                                   # nothing was judged: never a pass
            one["note"] = "nothing in this scenario was judged here (no assertion the runner can read): it is not a pass"
        results.append(one)
    return results


def app_summary(out: Dict[str, Any]) -> Dict[str, Any]:
    """The one line ``check_sutra`` answers for an application folder (both backends write it here)."""
    if not out.get("summary"):
        cap = out.get("capability") or {}
        errors = sum(1 for p in out.get("problems") or [] if p.get("severity", "error") == "error")
        if out.get("ok"):
            out["summary"] = (f"application {cap.get('name', '')}: {len(cap.get('pages') or [])} pages checked, version "
                              f"{str(out.get('version', ''))[:12]}; {'compiled' if out.get('compiled') else 'not compiled here'}")
        else:
            out["summary"] = f"application refused: {errors} problem{'s' if errors != 1 else ''}, the first {((out.get('problems') or [{}])[0]).get('code', '')}"
    return out
