// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The property edits of the Properties pane (canvas S5): what a form, a chip or a list of the pane means in the keys of Sutra level 1.7, as PRODUCERS for
// the one writer (`writer.change(label, producer, args)`): each takes the text now and answers `{text, select}` or `{error}` in words, patching only the
// key it touches through Elements' primitives (setKey, removeKey) so every other line keeps its bytes. No key is invented: the panel keys are those of
// SPEC 2.14.3 (`wells`, `sort`, `limit`, `format`, `filters`, `interact`), the document keys those of 2.14 and 2.15 (`filters`, `controls`, `interact`,
// `selection`, `measures`), the page keys those of 2.14.2; a value that the language would refuse is refused here in words, before it is written.

/** The wells of SPEC 2.14.3: the field wells and the measure wells. */
export const FIELD_WELLS = ["axis", "legend", "split", "rows", "columns", "details", "location", "latitude", "longitude", "key"];
/** The wells of a panel that hold measures. */
export const MEASURE_WELLS = ["values", "secondary", "target", "x", "y", "size", "colour"];
/** The filter operators of SPEC 2.14.4. */
export const FILTER_OPS = ["eq", "ne", "in", "not-in", "lt", "le", "gt", "ge", "between", "contains", "starts-with", "has", "any-of", "all-of", "is-null", "not-null", "top"];
/** The control kinds of SPEC 2.5 (and the analytic profile's `relative-date`). */
export const CONTROL_KINDS = ["dropdown", "multi-select", "cascading", "toggle", "segmented", "date", "date-range", "number-range", "slider", "top-n", "search", "text", "relative-date"];
/** The keys a page of the analytic profile takes (SPEC 2.14.2, 2.15.1). */
export const TIER_KEYS = ["order", "hide", "span", "wide"];
/** The keys a page may hold, in the order the writer keeps them. */
export const PAGE_KEYS = ["id", "title", "filters", "args", "tooltip", "drill-target", "layout", "interactions", "interact", "phone", "tablet", "panels"];
/** The words of `interact` (2.15.1, 2.15.2) and of `selection` (2.14). */
export const INTERACT_WORDS = ["filter", "highlight", "none"];
/** The values of selection (SPEC 2.14). */
export const SELECTION_WORDS = ["single", "crossfilter"];
const LAYOUT_WORDS = ["grid", "board", "statement"];
const BRUSH_WORDS = ["pick", "x"];
const AS_WORDS = ["filter", "highlight"];
const GROUP_NAME = /^[a-z][a-z0-9-]*$/;
const CONTROL_ID = /^[A-Za-z][A-Za-z0-9_]{0,31}$/;
const MEASURE_NAME = /^[A-Za-z][A-Za-z0-9 _.-]{0,63}$/;

/** Whether a value is a mapping: an object that is not null and not a list. */
export const isMap = (v) => v !== null && typeof v === "object" && !Array.isArray(v);
const plain = (v) => JSON.parse(JSON.stringify(v));
const names = (v) => (v === null || v === undefined ? [] : Array.isArray(v) ? v.map(String) : isMap(v) ? [] : [String(v)]);

/** The wells a panel holds as lists of names ({param} wells are left alone: not a list). {well: [names]} */
export function wellsOf(panel) {
  const out = {};
  const w = panel && isMap(panel.wells) ? panel.wells : {};
  for (const [k, v] of Object.entries(w)) if (!isMap(v)) out[k] = names(v);
  return out;
}

/** The visual of a panel among the host's visuals ({id, label, panel: {kind, type?, horizontal?, mode?}, wells: [..]}): the first whose panel words agree (the migrator's rule read the other way). null when none. */
export function visualOf(panel, visuals) {
  if (!panel || !panel.kind) return null;
  const same = (a, b) => String(a === undefined ? "" : a) === String(b === undefined ? "" : b);
  const fits = (v) => v.panel.kind === panel.kind && (v.panel.type === undefined || same(v.panel.type, panel.type === undefined ? "bar" : panel.type))
    && ["horizontal", "mode"].every((k) => v.panel[k] === undefined || same(v.panel[k], panel[k] === undefined ? (k === "mode" ? "sunburst" : false) : panel[k]));
  return (visuals || []).find(fits) || null;
}

/** What turning a panel into another visual keeps and drops: the wells the new visual takes are kept (in their order), the others are listed with their fields; the `format` keys the new visual's
 * family does not use are listed too. `known` (the format keys the new visual takes, from the format schemas; null when the host gives none) says which format keys stay. {spec, dropped: [{what, names}]} */
export function convertVisual(panel, visual, known = null) {
  const have = wellsOf(panel), keep = {}, dropped = [];
  for (const [well, list] of Object.entries(have)) {
    if (visual.wells.includes(well) && list.length) keep[well] = list;
    else if (list.length) dropped.push({ what: `the ${well} well`, names: list });
  }
  if (known && isMap(panel.format)) {
    const lost = Object.keys(panel.format).filter((k) => !known.includes(k));
    if (lost.length) dropped.push({ what: "format settings", names: lost });
  }
  return { spec: { ...visual.panel, wells: keep }, dropped, dropFormat: known && isMap(panel.format) ? Object.keys(panel.format).filter((k) => !known.includes(k)) : [] };
}

/**
 * The property producers. `deps` carries Elements' primitives and js-yaml: {yaml, setKey, removeKey}.
 * @returns {Object<string, function(string, Object): ({text: string, select: string[]}|{error: string})>}
 */
export function propertyCommands(deps) {
  const { yaml } = deps;
  const read = (text) => { try { const d = yaml.load(text.replace(/^﻿/, "")); return d && typeof d === "object" ? { doc: d } : { error: "the text is not a Sutra document" }; } catch (e) { return { error: `the text does not read (${String(e.reason || e.message).split("\n")[0]}); fix it in Advanced first` }; } };
  const at = (doc, path) => { let v = doc; for (const m of String(path || "").matchAll(/([^.[\]]+)|\[(\d+)\]/g)) { if (v === null || typeof v !== "object") return undefined; v = m[2] !== undefined ? v[Number(m[2])] : v[m[1]]; } return v; };
  const join = (path, key) => (path ? `${path}.${key}` : key);
  const nest = (keys, value) => keys.reduceRight((acc, k) => ({ [k]: acc }), value);

  /** `path.k1.k2... = value`, creating the maps in between; the deepest key that exists is patched in place, and a map written inline is replaced whole (the one key it is the value of). */
  function put(text, doc, path, keys, value) {
    let i = 0, cur = at(doc, path);
    while (i < keys.length - 1 && isMap(cur) && isMap(cur[keys[i]])) { cur = cur[keys[i]]; i++; }
    for (let d = i; d >= 0; d--) {
      const mapPath = [path, ...keys.slice(0, d)].filter(Boolean).join(".");
      let node = nest(keys.slice(d + 1), value);
      if (d < i) { node = plain(at(doc, mapPath)[keys[d]]); let t = node; for (const k of keys.slice(d + 1, -1)) { if (!isMap(t[k])) t[k] = {}; t = t[k]; } t[keys[keys.length - 1]] = value; }
      const r = deps.setKey(text, mapPath, keys[d], node);
      if (!r.error || !/inline/.test(r.error) || d === 0) return r;
    }
    return { error: "nothing was written" };
  }
  /** `path.k1.k2...` taken out; a map that would be left empty goes instead (up to `path`). */
  function drop(text, doc, path, keys) {
    let n = keys.length;
    while (n > 1) { const parent = at(doc, [path, ...keys.slice(0, n - 1)].filter(Boolean).join(".")); if (isMap(parent) && Object.keys(parent).length === 1) n--; else break; }
    return deps.removeKey(text, [path, ...keys.slice(0, n - 1)].filter(Boolean).join("."), keys[n - 1]);
  }
  const finish = (r, select) => (r.error ? r : { text: r.text, select });
  const needDoc = (text) => read(text);
  const panelOf = (r, path) => { const p = at(r.doc, path); return isMap(p) ? p : null; };
  const set = (text, path, key, value) => { const r = read(text); if (r.error) return r; return value === undefined ? (at(r.doc, path) && at(r.doc, path)[key] !== undefined ? deps.removeKey(text, path, key) : { text }) : put(text, r.doc, path, [key], value); };

  // ---- the wells
  /** One well of a panel set to a list of names ([]: the well goes; the last well gone, `wells` goes). */
  function setWell(text, { path, well, names: list }) {
    const r = needDoc(text);
    if (r.error) return r;
    const p = panelOf(r, path);
    if (!p) return { error: "nothing selected" };
    if (![...FIELD_WELLS, ...MEASURE_WELLS].includes(well)) return { error: `${well} is not a well` };
    const clean = [...new Set((list || []).map(String).filter(Boolean))];
    if (clean.length > 12) return { error: "a well holds at most 12 names" };
    if (isMap(p.wells && p.wells[well])) return { error: `the ${well} well is set by a field parameter; change it in Advanced` };
    if (!clean.length) return finish(p.wells && p.wells[well] !== undefined ? drop(text, r.doc, path, ["wells", well]) : { text }, [path]);
    return finish(put(text, r.doc, path, ["wells", well], clean), [path]);
  }
  /** A field added to a well (at the end, or at `index`). */
  function wellAdd(text, { path, well, name, index }) {
    const r = needDoc(text), p = r.error ? null : panelOf(r, path);
    if (r.error) return r;
    if (!p) return { error: "nothing selected" };
    const cur = wellsOf(p)[well] || [];
    if (cur.includes(String(name))) return { error: `${name} is in the ${well} well already` };
    const next = cur.slice(); next.splice(index === undefined ? next.length : index, 0, String(name));
    return setWell(text, { path, well, names: next });
  }
  /** A field taken out of a well. */
  function wellRemove(text, { path, well, name }) {
    const r = needDoc(text), p = r.error ? null : panelOf(r, path);
    if (r.error) return r;
    if (!p) return { error: "nothing selected" };
    return setWell(text, { path, well, names: (wellsOf(p)[well] || []).filter((n) => n !== String(name)) });
  }
  /** A field moved inside its well (reorder): from an index to an index. */
  function wellMove(text, { path, well, from, to }) {
    const r = needDoc(text), p = r.error ? null : panelOf(r, path);
    if (r.error) return r;
    if (!p) return { error: "nothing selected" };
    const cur = (wellsOf(p)[well] || []).slice();
    if (from < 0 || from >= cur.length || to < 0 || to >= cur.length) return { error: to < 0 ? "it is the first already" : "it is the last already" };
    cur.splice(to, 0, cur.splice(from, 1)[0]);
    return setWell(text, { path, well, names: cur });
  }

  // ---- Top N and sort
  /** The most rows a panel asks (1 to 100000), and the order it asks them in: `sort: { by, desc }`. n null: no limit; by "": no sort. A sort written as a list or a field parameter is left to Advanced. */
  function setTop(text, { path, n, by, desc = true }) {
    const r = needDoc(text), p = r.error ? null : panelOf(r, path);
    if (r.error) return r;
    if (!p) return { error: "nothing selected" };
    if (!isMap(p.wells) || !Object.keys(p.wells).length) return { error: "sort and limit belong to a panel with wells" };
    if (n !== null && n !== undefined && !(Number.isInteger(n) && n >= 1 && n <= 100000)) return { error: "the most rows is a whole number from 1 to 100000" };
    if (by && (Array.isArray(p.sort) || (isMap(p.sort) && isMap(p.sort.by)))) return { error: "the sort is written as a list or a parameter; change it in Advanced" };
    let out = { text };
    const step = (res) => { if (res.error) return false; out = res; return true; };
    if (by === "" || by === null) { if (p.sort !== undefined && !step(deps.removeKey(out.text, path, "sort"))) return out; }
    else if (by !== undefined && !step(put(out.text, r.doc, path, ["sort"], { by: String(by), desc: !!desc }))) return out;
    if (n === null) { if (p.limit !== undefined && !step(deps.removeKey(out.text, path, "limit"))) return out; }
    else if (n !== undefined && !step(put(out.text, r.doc, path, ["limit"], n))) return out;
    return { text: out.text, select: [path] };
  }

  // ---- Format
  /** One `format` key of a panel (value undefined: the key goes; the last key gone, `format` goes). `value` is what Elements' `formatChange` answers. */
  function setFormat(text, { path, key, value }) {
    const r = needDoc(text), p = r.error ? null : panelOf(r, path);
    if (r.error) return r;
    if (!p) return { error: "nothing selected" };
    if (!/^[A-Za-z][A-Za-z0-9]*$/.test(String(key))) return { error: `${key} is not a format setting` };
    if (value === undefined) {
      if (!isMap(p.format) || p.format[key] === undefined) return { text, select: [path] };
      return finish(drop(text, r.doc, path, ["format", key]), [path]);
    }
    return finish(put(text, r.doc, path, ["format", key], value), [path]);
  }
  /** The `format` keys of a panel the new visual does not take, removed (a conversion's last step); `format` goes when none is left. */
  function dropFormat(text, { path, keys }) {
    let cur = { text };
    for (const k of keys) { const r = setFormat(cur.text, { path, key: k, value: undefined }); if (r.error) return r; cur = r; }
    return { text: cur.text, select: [path] };
  }

  // ---- filters (document, page, panel) and controls
  function filterProblem(f, i) {
    const w = `filter ${i + 1}`;
    if (!isMap(f) || !f.field || !String(f.field).trim()) return `${w} needs a field`;
    if (!FILTER_OPS.includes(f.op)) return `${w}: ${f.op === undefined ? "choose an operator" : `${f.op} is not an operator`}`;
    const v = Array.isArray(f.values) ? f.values : f.values === undefined ? [] : [f.values];
    if (f.op === "is-null" || f.op === "not-null") return v.length ? `${w}: ${f.op} takes no values` : null;
    if (f.op === "top") return !(Number.isInteger(f.n) && f.n >= 1 && f.n <= 1000) ? `${w}: top needs n, a whole number from 1 to 1000` : !f.by ? `${w}: top needs a measure to rank by` : f.dir !== undefined && !["asc", "desc"].includes(f.dir) ? `${w}: dir is asc or desc` : null;
    if (f.op === "between") return v.length !== 2 ? `${w}: between takes two values` : null;
    return v.length ? null : `${w}: give at least one value`;
  }
  /** The filters of a level: "" (the document), "pages[n]" or a panel path. Each is `{ field, op, values }` (`top`: `{ field, op: top, n, by, dir }`). An empty list removes the key. */
  function setFilters(text, { path = "", filters }) {
    const r = needDoc(text);
    if (r.error) return r;
    if (path && !isMap(at(r.doc, path))) return { error: `there is no ${path}` };
    const list = filters || [];
    for (let i = 0; i < list.length; i++) { const bad = filterProblem(list[i], i); if (bad) return { error: bad }; }
    const clean = list.map((f) => { const o = { field: String(f.field), op: f.op }; if (f.op === "top") { o.n = f.n; o.by = String(f.by); if (f.dir) o.dir = f.dir; } else if (f.op !== "is-null" && f.op !== "not-null") o.values = (Array.isArray(f.values) ? f.values : [f.values]).map((x) => (typeof x === "number" ? x : /^-?\d+(\.\d+)?$/.test(String(x)) ? Number(x) : String(x))); return o; });
    return finish(set(text, path, "filters", clean.length ? clean : undefined), path ? [path] : []);
  }
  function controlProblem(c, i, all) {
    const w = `control ${i + 1}`;
    if (!isMap(c) || !CONTROL_ID.test(String(c.id || ""))) return `${w}: the id is a letter, then letters, digits and underscores (at most 32)`;
    if (c.id === "ctl") return `${w}: ctl is reserved`;
    if (all.findIndex((x) => x.id === c.id) !== i) return `${w}: the id ${c.id} is used twice`;
    if (!CONTROL_KINDS.includes(c.kind)) return `${w}: choose a kind`;
    return null;
  }
  /** The document's `controls:` (at most 12; an id is a letter then letters, digits and `_`, unique, never `ctl`). Keys written: id, kind, label, field, default, scope, page. */
  function setControls(text, { controls }) {
    const r = needDoc(text);
    if (r.error) return r;
    const list = controls || [];
    if (list.length > 12) return { error: "a Sutra has at most 12 controls" };
    for (let i = 0; i < list.length; i++) { const bad = controlProblem(list[i], i, list); if (bad) return { error: bad }; }
    const clean = list.map((c) => { const o = { id: c.id, kind: c.kind }; for (const k of ["label", "field", "scope", "page"]) if (c[k] !== undefined && c[k] !== "") o[k] = c[k]; if (c.default !== undefined && c.default !== "") o.default = c.default; return o; });
    return finish(set(text, "", "controls", clean.length ? clean : undefined), []);
  }

  // ---- interactions
  /** `interact` of the document ("") or a page: one of filter, highlight, none (absent is none: "" removes the key). */
  function setPageLink(text, { path = "", word }) {
    const r = needDoc(text);
    if (r.error) return r;
    if (path && !isMap(at(r.doc, path))) return { error: `there is no ${path}` };
    if (word !== "" && word !== undefined && !INTERACT_WORDS.includes(word)) return { error: `interact is one of ${INTERACT_WORDS.join(", ")}` };
    return finish(set(text, path, "interact", word === "" || word === undefined ? undefined : word), path ? [path] : []);
  }
  /** `perspective` of the document: the name of a perspective of the model ("" removes the key: every field). */
  function setPerspective(text, { name }) {
    const r = needDoc(text);
    if (r.error) return r;
    if (name && !/^[^\r\n]{1,64}$/.test(name)) return { error: "a perspective name is one line of 1 to 64 characters" };
    return finish(set(text, "", "perspective", name === "" || name === undefined ? undefined : name), []);
  }
  /** `selection` of the document: single or crossfilter ("" removes it). */
  function setSelectionMode(text, { word }) {
    const r = needDoc(text);
    if (r.error) return r;
    if (word !== "" && word !== undefined && !SELECTION_WORDS.includes(word)) return { error: `selection is one of ${SELECTION_WORDS.join(", ")}` };
    return finish(set(text, "", "selection", word === "" || word === undefined ? undefined : word), []);
  }
  /** `interact` of a panel: "none", a mapping { brush?, by?, group?, as?, to? } (no keys: the key goes). `to` is `{ panel id: filter | highlight | none }`. */
  function setPanelLink(text, { path, none, brush, by, group, as, to }) {
    const r = needDoc(text), p = r.error ? null : panelOf(r, path);
    if (r.error) return r;
    if (!p) return { error: "nothing selected" };
    if (none) return finish(set(text, path, "interact", "none"), [path]);
    const m = {};
    if (brush) { if (!BRUSH_WORDS.includes(brush)) return { error: `brush is one of ${BRUSH_WORDS.join(", ")}` }; m.brush = brush; }
    const fields = names(by);
    if (by !== undefined && by !== "" && !(fields.length >= 1 && fields.length <= 8)) return { error: "by names 1 to 8 fields" };
    if (fields.length) m.by = fields;
    if (group) { if (!GROUP_NAME.test(group)) return { error: "a link group is lower case letters, digits and -, starting with a letter" }; m.group = group; }
    if (as) { if (!AS_WORDS.includes(as)) return { error: `as is filter or highlight (write none for no linking)` }; m.as = as; }
    if (to && Object.keys(to).length) {
      const ids = new Set(); const collect = (v) => { if (Array.isArray(v)) v.forEach(collect); else if (v && typeof v === "object") { if (v.id !== undefined) ids.add(String(v.id)); Object.values(v).forEach(collect); } }; collect(r.doc);
      for (const [target, word] of Object.entries(to)) {
        if (!ids.has(target)) return { error: `${target} is no panel of this Sutra` };
        if (!INTERACT_WORDS.includes(word)) return { error: `a brush does filter, highlight or none to ${target}` };
      }
      m.to = { ...to };
    }
    return finish(set(text, path, "interact", Object.keys(m).length ? m : undefined), [path]);
  }

  // ---- drill: the hierarchy a panel drills down along, and the page a click drills through to
  /** `hierarchy` (a hierarchy of the model: "" removes it) and `drill-to` ({ page, field? }: `page` "" removes it) of a panel. Each argument left out (undefined) is left as it is. The page must be a page of this Sutra. */
  function setDrill(text, { path, hierarchy, page, field }) {
    const r = needDoc(text), p = r.error ? null : panelOf(r, path);
    if (r.error) return r;
    if (!p) return { error: "nothing selected" };
    let out = { text };
    if (hierarchy !== undefined) {
      if (hierarchy !== "" && !/^[^\s:#]+(?: [^\s:#]+)*$/.test(String(hierarchy))) return { error: "a hierarchy is the name the model gives it" };
      out = set(out.text, path, "hierarchy", hierarchy === "" ? undefined : String(hierarchy));
      if (out.error) return out;
    }
    if (page !== undefined) {
      const ids = (Array.isArray(r.doc.pages) ? r.doc.pages : []).filter(isMap).map((x) => String(x.id));
      if (page !== "" && !ids.includes(String(page))) return { error: `${page} is no page of this Sutra (drill-to names a page id)` };
      const m = page === "" ? undefined : { page: String(page), ...(field ? { field: String(field) } : {}) };
      const text2 = typeof out.text === "string" ? out.text : text;
      out = set(text2, path, "drill-to", m);
      if (out.error) return out;
    } else if (field !== undefined) {
      const cur = p["drill-to"];
      if (!isMap(cur)) return { error: "set the page a click opens first" };
      out = set(typeof out.text === "string" ? out.text : text, path, "drill-to", { page: cur.page, ...(field ? { field: String(field) } : {}) });
      if (out.error) return out;
    }
    return finish(out, [path]);
  }

  // ---- rename an id and follow its references
  const ID_WORD = /^[a-z][a-z0-9-]{0,62}$/;
  /** The ids of every page and panel of the document. */
  const allIds = (doc) => { const ids = new Set(); (function walk(v) { if (Array.isArray(v)) v.forEach(walk); else if (isMap(v)) { if (v.id !== undefined && (v.kind !== undefined || v.panels !== undefined)) ids.add(String(v.id)); Object.values(v).forEach(walk); } })(doc); return ids; };
  /** Every place that still says `old` (as a value, a key, or `$.old`), as paths: what the rename does not follow. */
  const mentions = (doc, old) => { const out = []; (function walk(v, at) { if (Array.isArray(v)) v.forEach((x, i) => walk(x, `${at}[${i}]`)); else if (isMap(v)) for (const [k, x] of Object.entries(v)) { if (k === old) out.push(`${at}.${k}`); walk(x, at ? `${at}.${k}` : k); } else if (typeof v === "string" && (v === old || v === `$.${old}`)) out.push(at); })(doc, ""); return out; };
  /** Renames the id of a panel or a page and follows what names it: a page's phone and tablet lists (order, hide, wide, span), a panel's `interact.to`, a panel's `tooltip` and `drill-to.page` (page ids). Any other place that still says the old id stops the rename, in words: nothing is written. */
  function renameId(text, { path, id }) {
    const r = needDoc(text);
    if (r.error) return r;
    const node = at(r.doc, path);
    if (!isMap(node) || node.id === undefined) return { error: "nothing selected has an id to rename" };
    const old = String(node.id), next = String(id || "").trim();
    if (!ID_WORD.test(next)) return { error: "an id is lower case letters, digits and -, starting with a letter" };
    if (next === old) return { text, select: [path] };
    if (allIds(r.doc).has(next)) return { error: `${next} is already an id of this Sutra` };
    const isPage = /^pages\[\d+\]$/.test(path), pages = Array.isArray(r.doc.pages) ? r.doc.pages : [];
    const panelPaths = [...(Array.isArray(r.doc.panels) ? r.doc.panels.map((_, i) => `panels[${i}]`) : []), ...pages.flatMap((pg, i) => (isMap(pg) && Array.isArray(pg.panels) ? pg.panels.map((_, j) => `pages[${i}].panels[${j}]`) : []))];
    let out = set(text, path, "id", next);
    const put1 = (p, key, value) => { if (!out.error) out = set(out.text, p, key, value); };
    if (!isPage) {
      pages.forEach((pg, i) => { if (!isMap(pg)) return; for (const tier of ["phone", "tablet"]) { const t = pg[tier]; if (!isMap(t)) continue;
        const was = (k) => Array.isArray(t[k]) && t[k].map(String).includes(old), spanned = isMap(t.span) && t.span[old] !== undefined;
        if (!["order", "hide", "wide"].some(was) && !spanned) continue;
        const n = { ...t };                                             // the tier is written whole under its page: a tier written inline stays one writable key
        for (const k of ["order", "hide", "wide"]) if (was(k)) n[k] = t[k].map((x) => (String(x) === old ? next : x));
        if (spanned) n.span = Object.fromEntries(Object.entries(t.span).map(([k, v]) => [k === old ? next : k, v]));
        put1(`pages[${i}]`, tier, n); } });
      panelPaths.forEach((pp) => { const p = at(r.doc, pp), it = isMap(p) ? p.interact : null; if (isMap(it) && isMap(it.to) && it.to[old] !== undefined) put1(pp, "interact", { ...it, to: Object.fromEntries(Object.entries(it.to).map(([k, v]) => [k === old ? next : k, v])) }); });
    } else {
      panelPaths.forEach((pp) => { const p = at(r.doc, pp); if (!isMap(p)) return; if (p.tooltip === old) put1(pp, "tooltip", next);
        if (isMap(p["drill-to"]) && p["drill-to"].page === old) put1(pp, "drill-to", { ...p["drill-to"], page: next }); });
    }
    if (out.error) return out;
    const again = read(out.text);
    if (again.error) return again;
    const left = mentions(again.doc, old);
    if (left.length) return { error: `${old} is also named at ${left.slice(0, 3).join(", ")}${left.length > 3 ? " ..." : ""}: change those in Advanced first, then rename` };
    return finish(out, [path]);
  }

  // ---- page settings
  /** A page key (`title`, `layout`, `tooltip`, `drill-target`; undefined or "": the key goes). `id` is never changed here (a reference names it). */
  function setPageKey(text, { path, key, value }) {
    const r = needDoc(text);
    if (r.error) return r;
    if (!/^pages\[\d+\]$/.test(path || "") || !isMap(at(r.doc, path))) return { error: `there is no page ${path}` };
    if (!["title", "layout", "tooltip", "drill-target"].includes(key)) return { error: `${key} is not a page setting of this pane` };
    if (key === "layout" && value !== undefined && value !== "" && !(LAYOUT_WORDS.includes(value) || (isMap(value) && value.grid === "placed"))) return { error: `layout is one of ${LAYOUT_WORDS.join(", ")}` };
    if (key === "tooltip" && value !== undefined && value !== "" && typeof value !== "boolean") return { error: "tooltip is true or false" };
    if (key === "drill-target" && value !== undefined && !Array.isArray(value)) return { error: "drill-target is a list of fields" };
    const gone = value === undefined || value === "" || (Array.isArray(value) && !value.length) || (key === "tooltip" && value === false);
    return finish(set(text, path, key, gone ? undefined : value), [path]);
  }

  /**
   * A page's phone or tablet tier (SPEC 2.14.2: `{ order, hide, span, wide }`, and `default`, `summary` for the phone): `key` is set to `value` (undefined or empty takes the key out,
   * and the tier with it when nothing is left). The ids must be panels of that page (RCH-2310); `span` maps an id to 1..12 columns.
   */
  function setTier(text, { path, tier, key, value }) {
    const r = needDoc(text);
    if (r.error) return r;
    const page = /^pages\[\d+\]$/.test(path || "") ? at(r.doc, path) : null;
    if (!isMap(page)) return { error: `there is no page ${path}` };
    const allowed = tier === "phone" ? [...TIER_KEYS, "default", "summary"] : tier === "tablet" ? TIER_KEYS : null;
    if (!allowed) return { error: "a tier is phone or tablet" };
    if (!allowed.includes(key)) return { error: `${key} is not a ${tier} setting (it takes ${allowed.join(", ")})` };
    const ids = new Set((page.panels || []).filter(isMap).map((p) => String(p.id)));
    const gone = value === undefined || value === "" || (Array.isArray(value) && !value.length) || (isMap(value) && !Object.keys(value).length);
    if (!gone) {
      if (key === "default" || key === "summary") { if (typeof value !== "string") return { error: `${key} is text` }; }
      else if (key === "span") {
        if (!isMap(value) || Object.values(value).some((n) => !Number.isInteger(n) || n < 1 || n > 12)) return { error: "span maps a panel id to 1 to 12 columns" };
        const bad = Object.keys(value).find((i) => !ids.has(i)); if (bad) return { error: `${tier} names the panel '${bad}', which is not on the page` };
      } else {
        if (!Array.isArray(value) || value.some((i) => typeof i !== "string")) return { error: `${key} is a list of panel ids` };
        const bad = value.find((i) => !ids.has(i)); if (bad) return { error: `${tier} names the panel '${bad}', which is not on the page` };
      }
    }
    return finish(gone ? (isMap(page[tier]) && page[tier][key] !== undefined ? drop(text, r.doc, path, [tier, key]) : { text }) : put(text, r.doc, path, [tier, key], value), [path]);
  }

  // ---- report-only measures
  /** A measure the document adds to the model: `name: expression` (`modelMeasures`: the names the model has; the same name is refused, DRS-9154), or `{ expr, format, description }` when it has more than the expression. Same name: replaced. */
  function setMeasure(text, { name, expr, format, description, modelMeasures }) {
    const r = needDoc(text);
    if (r.error) return r;
    if (!MEASURE_NAME.test(String(name || ""))) return { error: "a measure's name is a letter, then letters, digits, spaces, _ . or -" };
    if (!String(expr || "").trim()) return { error: "a measure needs its expression" };
    if ((modelMeasures || []).some((m) => String(m) === String(name))) return { error: `DRS-9154: '${name}' is a measure of the model: a report's own measure takes another name` };
    const value = format || description ? { expr: String(expr).trim(), ...(format ? { format } : {}), ...(description ? { description } : {}) } : String(expr).trim();
    if (!isMap(r.doc.measures)) return finish(set(text, "", "measures", { [name]: value }), []);
    return finish(put(text, r.doc, "measures", [name], value), []);
  }
  /** A measure taken out (the last one takes `measures` with it). */
  function removeMeasure(text, { name }) {
    const r = needDoc(text);
    if (r.error) return r;
    if (!isMap(r.doc.measures) || r.doc.measures[name] === undefined) return { error: `there is no measure ${name}` };
    return finish(drop(text, r.doc, "", ["measures", name]), []);
  }
  return { setWell, wellAdd, wellRemove, wellMove, setTop, setFormat, dropFormat, setFilters, setControls, setPageLink, setPerspective, setSelectionMode, setPanelLink, setPageKey, setDrill, renameId, setTier, setMeasure, removeMeasure };
}
