# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The language card and card gating (standalone backend; the Drishti backend asks its server, GET /api/v1/genui/language).

**The card** is what ``get_language`` hands a model: the levels and layers this person may use here, the application constructs, the
limits, the ladder and the codes with their fix hints. A layer that is off is **absent** from the card, never shown as "off"
(LEVEL-1.12 2.20.8): ``elements`` needs the setting ``layers`` to name it and at least one offered kind; ``code`` needs the setting, a
sandbox site (``sandbox_origin``) and the permission ``genui:code``.

**Gating** is the same card applied to every tool: ``search_elements`` and ``get_element`` answer only with the elements layer on; a page
that uses a layer the card leaves out is refused (``RGK-214``); an element kind the site does not offer is refused (``RGK-211``); the ladder
(``RGK-210``, ``RGK-212``) and the code permission (``RGK-213``) follow LEVEL-1.11 2.19.10 and LEVEL-1.12 2.20.9.

**AI off** (setting ``ai`` false, or ``drishti.ai.enabled`` false on the server): approved applications still run, and every tool that
reads, inspects, drives or tests still answers; the tools that would make something new (``preview_app``, ``propose_app``, ``begin_ui``)
refuse with ``RGK-215``.

Kit codes added here: RGK-215 AI is off; RGK-216 the caller lacks genui:drive; RGK-217 no such application or version (or not yours);
RGK-218 promotion needs a Drishti server; RGK-219 a scenario that cannot run."""
from __future__ import annotations

from typing import Any, Callable, Dict, Iterable, List, Optional

from .settings import settings

_permissions: Optional[Callable[[], Iterable[str]]] = None

LEVELS = {"sutra": "1.10", "elements": "1.11", "code": "1.12"}
LIMITS = {"pages": 12, "panels_per_page": 60, "rounds_per_app": 24, "checks_per_page": 3, "overlays_per_page": 4, "code_panels_per_page": 3}

# The ladder of LEVEL-1.11 2.19.10: an element panel of these kinds is refused (RGK-210) when everything it writes is covered.
LADDER: Dict[str, Dict[str, Any]] = {
    "el.grid": {"core": "grid", "options": {"columns", "title", "subtitle", "label", "density", "layout", "rowNumbers", "filterRow", "pinRows",
                                            "statusItems", "sidePanel", "groupFooters", "grandTotalAt", "pivot"},
                "column_keys": {"field", "header", "type", "format", "width", "pinned", "hidden", "agg"}, "data": {"rows"}},
    "el.chart": {"core": "chart", "options": {"spec", "height"}, "data": {"spec.data"},
                 "spec_kinds": {"bar", "line", "area", "scatter", "pie", "donut", "heatmap", "histogram", "waterfall", "candlestick", "gauge",
                                "treemap", "map", "calendar"},
                 "spec_keys": {"kind", "title", "x", "y", "series", "stack", "orient", "legend", "data"},
                 "named": {"line", "area", "scatter", "histogram", "waterfall", "candlestick", "gauge", "treemap", "map"}},
    "el.graph": {"core": "graph", "options": {"title", "layout", "height"}, "data": {"data"}},
    "el.form": {"core": "form", "options": {"schema", "value", "submitLabel", "cancelLabel", "label", "layout", "readOnly", "steps"}, "data": set()},
    # offered from Elements 5.3: each row applies once the loaded manifest offers the kind (RGK-211 before)
    "el.tree": {"core": "tree", "options": {"title", "label", "density", "openDepth", "emptyText", "mode"}, "data": {"data"}, "literal": {"mode": "grid"}},
    "el.tabs": {"core": "tabs", "options": {"tabs", "value", "label"}, "data": set()},
    "el.split": {"core": "layout.split", "options": {"panes", "direction", "label"}, "data": set(), "literal": {"direction": "horizontal"},
                 "panes": 2},
    "el.accordion": {"core": "layout.sections", "options": {"sections", "collapsible", "label"}, "data": set()},
}
# The seven control rows of the same table: the element is refused when it writes only the input options, and at most one bind or one
# on.change whose effects only set a state. el.button-group's buttons and el.tree-picker's nodes stand for options when they are flat.
INPUT_LADDER: Dict[str, str] = {"el.select": "control dropdown (controls:)", "el.multiselect": "control multi-select (controls:)",
                                "el.switch": "control toggle (controls:)", "el.button-group": "control segmented (controls:)",
                                "el.date": "control date (controls:)", "el.date-range": "control date-range (controls:)",
                                "el.tree-picker": "control cascading (controls:)"}
INPUT_OPTIONS = {"label", "value", "options", "default", "disabled", "required", "min", "max"}

CODES = {
    "RGK-210": "an element panel where a Core kind covers it: write the Core kind the message names",
    "RGK-211": "an element kind not offered here: search_elements lists the offered kinds",
    "RGK-212": "a code panel that draws without interaction: write Core or an offered element, or say in why what is needed",
    "RGK-213": "a code panel needs the permission genui:code",
    "RGK-214": "a layer this card leaves out: write the page with the layers get_language lists",
    "RGK-215": "AI is off here: nothing new is previewed, proposed or streamed; approved applications still run",
    "RGK-216": "drive_app and test_app need the scope genui:drive",
    "RGK-217": "no such application or version for you: list them with describe_app",
    "RGK-218": "promotion into a module needs a Drishti server",
    "RGK-219": "the scenario cannot run as written: mend the steps its problems name",
}


def set_permissions_provider(fn: Optional[Callable[[], Iterable[str]]]) -> None:
    """The host's way to the caller's permissions (inside SAJHA: the caller's roles); None: the setting ``permissions``."""
    global _permissions
    _permissions = fn


def permissions() -> List[str]:
    """The person's permissions, sorted."""
    return sorted(set(_permissions() if _permissions else settings().permissions))


def usable_layers() -> List[str]:
    """The layers this person may use here now, lowest first (sutra always)."""
    s = settings()
    out = ["sutra"]
    if "elements" in s.layers and offered_kinds():
        out.append("elements")
    if "code" in s.layers and s.sandbox_origin.strip() and "genui:code" in permissions():
        out.append("code")
    return out


def offered_kinds() -> List[str]:
    """The Elements kinds offered here, sorted."""
    from . import elements
    return sorted(elements.offered())


def ai_on() -> bool:
    """Whether AI is on for this deployment."""
    return bool(settings().ai)


def ai_refusal() -> Dict[str, Any]:
    """The refusal answered when AI is off."""
    return {"code": "RGK-215", "message": "AI is off on this deployment: nothing new is previewed, proposed or streamed. Approved applications "
            "still run; describe_app, inspect_app, drive_app and test_app still answer", "fix": {"hint": "ask an administrator, or work on a stored version"}}


def card(usable: List[str], kinds: List[str], ai: bool, extra_limits: Optional[dict] = None,
         app_level: Optional[str] = None) -> Dict[str, Any]:
    """The card for these layers (one writer for both backends: the Drishti backend passes the server's layers and kinds). ``app_level``:
    the level of the application a page is written for; its pages are at that level, so the card says it."""
    layers = [x for x in ("sutra", "elements", "code") if x in usable]
    profiles = [{"layer": "sutra", "level": LEVELS["sutra"], "constructs": [
        "app: document <name>.app.yaml with title, pages (id: {sutra: <name>@<version>, requires?}), navigation, state (type, shared, remember: "
        "session), events, actions, start",
        f"a page: pages/<sutra>.sutra.yaml with rachana: {app_level or LEVELS['sutra']}, sutra, version, app: <name>; data: {{ <entry>: {{ table: <offered table> }} }}",
        "effects: go, submit, refresh, fire, export, copy, set, toggle, clear, notify, open, close; host: <write action> with: {inputs}",
        "flows: form.steps (flat fields, each naming its step); the server keeps the draft and owns the status",
        "edit: on a grid sends change requests through a write action (no optimistic paint)",
        "what-if: data { what-if: <compute action> } with a preview: expression, marked as a preview and never stored",
        "event: page on.<event>.when reads event.<field> of a declared event"]}]
    if "elements" in layers:
        profiles.append({"layer": "elements", "level": LEVELS["elements"], "constructs": [
            "kind: el.<name> with props, data, bind, on and alt (search_elements, get_element)",
            "only offered kinds; option classes value, expression and data; code-only options are refused"],
            "kinds": sorted(kinds)})
    if "code" in layers:
        profiles.append({"layer": "code", "level": LEVELS["code"], "constructs": [
            "kind: code with bundle (sha256 of one script), why (required), alt (required), reads, state, emits, actions, on",
            "the bundle uses only the SDK object (drishti.h, render, the bridge calls) and only what the panel declares; check_code first",
            "the bridge answers declared reads as the reader; writes only as a declared action the person confirms"],
            "limits": {"code_panels_per_page": LIMITS["code_panels_per_page"]}})
    return {"levels": {x: LEVELS[x] for x in layers}, "level": app_level or LEVELS[layers[-1]], "layers": layers, "profiles": profiles,
            "ai": "on" if ai else "off", "limits": {**LIMITS, **(extra_limits or {})},
            "ladder": "Core first, then an offered element, then code: each step up is refused where the step below covers the need",
            "rules": ["rows never come from a model: name offered tables only", "no address written by hand", "save, share, approve and promote "
                      "are a person's: propose_app prepares, a person submits", "every write in a preview, drive or test is a dry run"],
            "codes": {k: v for k, v in CODES.items() if not (k in ("RGK-212", "RGK-213") and "code" not in layers)}}


# ---- the generated path: RGK-210..214 and RGK-134 widened (LEVEL-1.11 2.19.10, LEVEL-1.12 2.20.9) -------------------------------

def _panels(lst: Any, path: str):
    if not isinstance(lst, list):
        return
    for i, p in enumerate(lst):
        if isinstance(p, dict):
            yield p, f"{path}/{i}"
            for k in ("panels", "overlays", "steps", "tabs"):
                if k in p:
                    yield from _panels(p[k], f"{path}/{i}/{k}")
            if isinstance(p.get("form"), dict):
                yield from _panels(p["form"].get("steps"), f"{path}/{i}/form/steps")


def _sets_a_state(effect: Any) -> bool:
    return isinstance(effect, dict) and set(effect) - {"when"} == {"set"} and isinstance(effect["set"], dict) and "state" in effect["set"]


def _flat_items(items: Any, allowed: Optional[set]) -> bool:
    """A literal list of objects, each with the same keys (within ``allowed`` when given) and no children."""
    if not isinstance(items, list) or not all(isinstance(i, dict) for i in items):
        return False
    keys = {frozenset(i) for i in items}
    if len(keys) > 1 or any("children" in i for i in items):
        return False
    return allowed is None or all(set(i) <= allowed for i in items)


def _covered_input(kind: str, p: dict) -> Optional[str]:
    props = p.get("props") or {}
    if not isinstance(props, dict) or p.get("data"):
        return None
    extra = set(props) - INPUT_OPTIONS
    if kind == "el.button-group" and "buttons" in extra:
        if not _flat_items(props["buttons"], {"value", "label"}):
            return None
        extra.discard("buttons")
    if kind == "el.tree-picker" and "nodes" in extra:
        if not _flat_items(props["nodes"], None):
            return None
        extra.discard("nodes")
    if extra:
        return None
    bind, on = p.get("bind"), p.get("on")
    if bind and on:
        return None
    if bind and (not isinstance(bind, dict) or len(bind) > 1):
        return None
    if on:
        if not isinstance(on, dict) or set(on) != {"change"} or not isinstance(on["change"], list):
            return None
        if not all(_sets_a_state(e) for e in on["change"]):
            return None
    return INPUT_LADDER[kind]


def _covered_button(p: dict) -> Optional[str]:
    props = p.get("props") or {}
    if not isinstance(props, dict) or set(props) - {"label", "variant", "disabled"} or p.get("data") or p.get("bind"):
        return None
    if "disabled" in props and props["disabled"] is not False:
        return None
    on = p.get("on") or {}
    if not isinstance(on, dict) or set(on) - {"click"}:
        return None
    effects = on.get("click", [])
    if not isinstance(effects, list) or not all(isinstance(e, dict) for e in effects):
        return None
    if any("set" in e and not _sets_a_state(e) for e in effects):          # set: <control> is not a header action's
        return None
    return "a header action (actions:)"


def _covered(kind: str, p: dict) -> Optional[str]:
    """The Core kind to write when the ladder covers this element panel, else None (it climbs)."""
    if kind in INPUT_LADDER:
        return _covered_input(kind, p)
    if kind == "el.button":
        return _covered_button(p)
    row = LADDER.get(kind)
    if row is None or p.get("bind") or p.get("on"):
        return None
    props = p.get("props") or {}
    if not isinstance(props, dict) or set(props) - row["options"]:
        return None
    data = p.get("data") or {}
    if not isinstance(data, dict):
        return None
    if kind == "el.grid":
        if set(data) - row["data"]:
            return None
        for c in props.get("columns") or []:
            if not isinstance(c, dict) or set(c) - row["column_keys"]:
                return None
        return row["core"]
    if kind == "el.chart":
        spec = props.get("spec") or {}
        if not isinstance(spec, dict) or spec.get("kind") not in row["spec_kinds"] or set(spec) - row["spec_keys"]:
            return None
        if set(data) - {"spec.data"}:
            return None
        return spec["kind"] if spec["kind"] in row["named"] else "chart"
    if kind == "el.graph":
        if set(data) - {"data"}:
            return None
        d = data.get("data")
        if d is not None and (not isinstance(d, dict) or set(d) - {"nodes", "edges"}):
            return None
        return row["core"]
    if kind == "el.form":
        if data:
            return None
        return "flow" if "steps" in props else "form"
    if kind in ("el.tree", "el.tabs", "el.split", "el.accordion"):
        if set(data) - row["data"]:
            return None
        if any(k in props and props[k] != v for k, v in row.get("literal", {}).items()):
            return None                                                       # an org chart, a vertical split: Core has no such shape
        if "panes" in row and not (isinstance(props.get("panes"), list) and len(props["panes"]) == row["panes"]):
            return None
        return row["core"]
    return None


def generated_check(doc: Any, ctx: Dict[str, Any]) -> List[Dict[str, Any]]:
    """The host's refusals of a generated Sutra before the compiler runs. ``ctx``: ``layers`` (usable), ``offered`` (element kinds),
    ``manifest`` (kind -> manifest entry, may be empty), ``host_kinds`` (a module's kinds), ``permissions``, ``check_code`` (bundle -> the
    part of its check_code report the rules read: ``{ladder}``, RGK-212's words or null). Problems are ``{code, severity, message, path, fix}``."""
    out: List[Dict[str, Any]] = []
    if not isinstance(doc, dict):
        return out
    layers = set(ctx.get("layers") or ["sutra"])
    offered = set(ctx.get("offered") or [])
    manifest = ctx.get("manifest") or {}
    perms = set(ctx.get("permissions") or [])
    facts = ctx.get("check_code") or {}
    host_kinds = set(ctx.get("host_kinds") or [])

    def no(code: str, message: str, path: str) -> None:
        out.append({"code": code, "severity": "error", "message": message, "path": path, "fix": {"hint": CODES.get(code, "")}})

    for key in ("panels", "overlays", "steps", "tabs"):
        for p, at in _panels(doc.get(key), f"/{key}"):
            kind = p.get("kind")
            if not isinstance(kind, str):
                continue
            if kind.startswith("el."):
                if "elements" not in layers:
                    no("RGK-214", f"'{kind}' is an Elements kind and the elements layer is not offered to you here: write a Core kind", at + "/kind")
                    continue
                entry = manifest.get(kind)
                if kind not in offered or (entry is not None and entry.get("genui") != "offered"):
                    why = (entry or {}).get("use") or "search_elements lists the kinds offered here"
                    no("RGK-211", f"'{kind}' is not offered to you here: {why}", at + "/kind")
                    continue
                core = _covered(kind, p)
                if core:
                    write = f"kind: {core}" if " " not in core else core      # a control or a header action is written in its own list
                    no("RGK-210", f"'{kind}' writes only what Core's {core} says: write {write} (an element is for what Core cannot say)",
                       at + "/kind")
            elif kind == "code":
                if "code" not in layers:
                    no("RGK-214", "a code panel and the code layer is not offered to you here (switched off, no sandbox, or not for you): "
                       "write Core or an offered element", at + "/kind")
                    continue
                if "genui:code" not in perms:
                    no("RGK-213", "a code panel in a generated page needs the permission genui:code", at + "/kind")
                    continue
                f = facts if "ladder" in facts else facts.get(str(p.get("bundle", ""))) or {}
                if f.get("ladder"):                      # check_code's own verdict (CodeDeclarations.ladder): no copy of the rule here
                    no("RGK-212", str(f["ladder"]), at + "/bundle")
            elif kind in host_kinds or (ctx.get("core") is not None and kind not in ctx["core"]):
                no("RGK-134", f"'{kind}' is a module's host kind, not Core and not an Elements kind: a generated Sutra writes Core kinds"
                   + (" or the el.* kinds search_elements lists" if "elements" in layers else ""), at + "/kind")
    return out
