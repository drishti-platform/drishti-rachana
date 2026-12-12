// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The structural commands of the canvas: move, resize, add, duplicate and delete a panel, and the same for pages. Each is a PRODUCER for the
// writer (`writer.change(label, producer, args)`): it takes the text now and answers `{text, select}` (the path of what is selected in the
// NEW text: an index path is good for one text only) or `{error}` in words. Each patches only the text range it touches, through Elements'
// patch primitives (yaml-write), so every other line keeps its bytes; the new node is the only text written (dumpYaml). Nothing here
// knows the Sutra's meaning beyond where the lists are: `panels:` (top level), `pages[n].panels` and `pages`.

/** The list a path is an item of, and its index: "pages[0].panels[2]" -> ["pages[0].panels", 2]; null for a path that is no list item. */
export function listOf(path) {
  const m = /^(.*)\[(\d+)\]$/.exec(String(path || ""));
  return m ? [m[1], Number(m[2])] : null;
}

/** The visual kinds the palette offers: what a new panel of that kind starts as (an id and the kind; its title for the person to change). */
export const VISUAL_KINDS = [
  { id: "metric", label: "Metric", title: "Figure" }, { id: "table", label: "Table", title: "Table" }, { id: "chart", label: "Bar chart", options: { type: "bar" }, title: "Bars" },
  { id: "chart", label: "Line chart", options: { type: "line" }, title: "Line" }, { id: "chart", label: "Pie chart", options: { type: "pie" }, title: "Pie" },
  { id: "markdown", label: "Text", title: "Notes", options: { text: "Write here." } }
];

/**
 * The commands over one text, as producers. `deps` carries Elements' primitives and js-yaml: {yaml, setKey, insertItem, removeItem, moveItem, clampSpan, clampHeight, settle}.
 * @returns {Object<string, function(string, Object): ({text: string, select: string[]}|{error: string})>}
 */
export function structuralCommands(deps) {
  const { yaml } = deps;
  const read = (text) => { try { const d = yaml.load(text); return d && typeof d === "object" ? { doc: d } : { error: "the text is not a Sutra document" }; } catch (e) { return { error: `the text does not read (${String(e.reason || e.message).split("\n")[0]}); fix it in Advanced first` }; } };
  const at = (doc, path) => { let v = doc; for (const m of String(path || "").matchAll(/([^.[\]]+)|\[(\d+)\]/g)) { if (v === null || typeof v !== "object") return undefined; v = m[2] !== undefined ? v[Number(m[2])] : v[m[1]]; } return v; };
  const ids = (doc) => { const out = new Set(); const walk = (v) => { if (Array.isArray(v)) v.forEach(walk); else if (v && typeof v === "object") { if (v.id !== undefined) out.add(String(v.id)); Object.values(v).forEach(walk); } }; walk(doc); return out; };
  const unique = (doc, base) => { const have = ids(doc); let id = base, n = 1; while (have.has(id)) id = `${base}-${++n}`; return id; };
  const done = (r, select) => (r.error ? r : { text: r.text, select });
  const sizeOf = (list) => (Array.isArray(list) ? list.length : 0);

  /** A panel (or page) moved by `by` places (-1 up, +1 down) or to `to`. */
  function move(text, { path, by, to }) {
    const l = listOf(path), r = read(text);
    if (!l || r.error) return r.error ? r : { error: "nothing selected to move" };
    const list = at(r.doc, l[0]), want = to !== undefined ? to : l[1] + (by || 0);
    if (!Array.isArray(list) || want < 0 || want >= list.length) return { error: want < 0 ? "it is the first already" : "it is the last already" };
    return done(deps.moveItem(text, l[0], l[1], want), [`${l[0]}[${want}]`]);
  }
  /** A copy of a panel (or page) right after it, with an id of its own. */
  function duplicate(text, { path }) {
    const l = listOf(path), r = read(text);
    if (!l || r.error) return r.error ? r : { error: "nothing selected to duplicate" };
    const item = at(r.doc, path);
    if (!item || typeof item !== "object") return { error: "that item is not a mapping that can be copied" };
    const copy = JSON.parse(JSON.stringify(item));
    if (copy.id !== undefined) copy.id = unique(r.doc, `${copy.id}-copy`);
    return done(deps.insertItem(text, l[0], l[1] + 1, copy), [`${l[0]}[${l[1] + 1}]`]);
  }
  /** A panel (or page) taken out; the next sibling (else the one before, else nothing) is selected. */
  function remove(text, { path }) {
    const l = listOf(path), r = read(text);
    if (!l || r.error) return r.error ? r : { error: "nothing selected to delete" };
    const n = sizeOf(at(r.doc, l[0]));
    return done(deps.removeItem(text, l[0], l[1]), n <= 1 ? [] : [`${l[0]}[${l[1] < n - 1 ? l[1] : l[1] - 1}]`]);
  }
  /** A new panel of a visual kind ({kind, options, title}) on a page (`page` = "pages[0]", or "" for the top-level `panels:`), at index `index` (default: the end). */
  function addPanel(text, { page = "", index, spec }) {
    const r = read(text);
    if (r.error) return r;
    const list = page ? `${page}.panels` : "panels", have = at(r.doc, list);
    if (page && !at(r.doc, page)) return { error: `there is no page ${page}` };
    const where = index === undefined ? sizeOf(have) : index;
    const item = { id: unique(r.doc, spec.id || spec.kind || "panel"), kind: spec.kind, ...(spec.options || {}), ...(spec.title ? { title: spec.title } : {}), ...(spec.wells ? { wells: spec.wells } : {}) };
    return done(deps.insertItem(text, list, where, item), [`${list}[${where}]`]);
  }
  /** A new page (the analytic profile's `pages:`), at the end or at `index`. Nothing is selected on it (selection is a panel). */
  function addPage(text, { index, title }) {
    const r = read(text);
    if (r.error) return r;
    const where = index === undefined ? sizeOf(r.doc.pages) : index, id = unique(r.doc, "page");
    return done(deps.insertItem(text, "pages", where, { id, ...(title ? { title } : {}), panels: [] }), []);
  }
  /** The width (`span`, 1 to 12) and height (`height`, 1 to 24 rows) of a panel, by `d` steps or to a value; clamped by Elements' rules. */
  function resize(text, { path, dSpan = 0, dHeight = 0, span, height }) {
    const r = read(text), p = r.error ? null : at(r.doc, path);
    if (r.error) return r;
    if (!p || typeof p !== "object") return { error: "nothing selected to resize" };
    let out = { text };
    if (span !== undefined || dSpan) { const next = deps.clampSpan(span !== undefined ? span : (Number(p.span) || 12) + dSpan, 1, 12); out = deps.setKey(out.text, path, "span", next); if (out.error) return out; }
    if (height !== undefined || dHeight) { const next = deps.clampHeight(height !== undefined ? height : (Number(p.height) || 6) + dHeight, 24) || 1; out = deps.setKey(out.text, path, "height", next); if (out.error) return out; }
    return { text: out.text, select: [path] };
  }
  /** A panel placed on the page grid (`at: { x, y, w, h }`): snapped to whole cells, kept inside 12 columns, and the panels it now covers pushed down (Elements' settle). */
  function place(text, { path, rect }) {
    const l = listOf(path), r = read(text);
    if (!l || r.error) return r.error ? r : { error: "nothing selected to place" };
    const list = at(r.doc, l[0]);
    const cell = deps.clampRect ? deps.clampRect({ x: Math.round(rect.x), y: Math.round(rect.y), w: Math.round(rect.w), h: Math.round(rect.h) }, { cols: 12, maxH: 24, minW: 1, minH: 1 })
      : { x: Math.max(0, Math.round(rect.x)), y: Math.max(0, Math.round(rect.y)), w: Math.max(1, Math.round(rect.w)), h: Math.max(1, Math.round(rect.h)) };
    const items = list.map((p, i) => (p && p.at && typeof p.at === "object" && i !== l[1] ? { id: String(i), x: p.at.x | 0, y: p.at.y | 0, w: p.at.w | 0, h: p.at.h | 0 } : null)).filter(Boolean);
    const was = new Map(items.map((i) => [i.id, { ...i }])), moved = { id: String(l[1]), ...cell };
    items.push(moved);
    const down = deps.settle(items, moved);                                          // the ids that went down; the rectangles changed in place
    let cur = text;
    for (const it of [moved, ...items.filter((x) => down.includes(x.id))]) {
      const w = deps.setKey(cur, `${l[0]}[${it.id}]`, "at", { x: it.x, y: it.y, w: it.w, h: it.h });
      if (w.error) return w;
      cur = w.text;
    }
    return { text: cur, select: [path] };
  }
  /** A panel becomes the visual the host suggested for its fields: kind, the options beside it (`type`, `horizontal`, `mode`) and its wells; id, title, place and the rest stay. */
  function retype(text, { path, spec }) {
    const r = read(text), p = r.error ? null : at(r.doc, path);
    if (r.error) return r;
    if (!p || typeof p !== "object") return { error: "nothing selected to change" };
    let out = { text };
    const step = (res) => { if (res.error) return false; out = res; return true; };
    if (!step(deps.setKey(out.text, path, "kind", spec.kind))) return out;
    for (const k of ["type", "horizontal", "mode"]) {
      if (spec[k] !== undefined) { if (!step(deps.setKey(out.text, path, k, spec[k]))) return out; }
      else if (p[k] !== undefined && !step(deps.removeKey(out.text, path, k))) return out;
    }
    const none = !spec.wells || !Object.keys(spec.wells).length;
    if (none ? p.wells !== undefined && !step(deps.removeKey(out.text, path, "wells")) : !step(deps.setKey(out.text, path, "wells", spec.wells))) return out;
    return { text: out.text, select: [path] };
  }
  return { move, duplicate, remove, addPanel, addPage, resize, place, retype };
}
