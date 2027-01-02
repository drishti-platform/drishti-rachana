// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The ONE Sutra writer of Rachana Studio. The document is Sutra text; every change to it, whoever asks (a fragment inserted from the
// palette, the Advanced text typed, later the canvas and the passage composer), is one command on Elements' CommandStack that replaces
// the text: `edit(text, label)`. Nothing else assigns the text. A command keeps the text before and after as written, so
// undo(redo(x)) is x byte for byte, comments and key order included; the text is only ever produced by insertUse (the one emitter,
// line based) or typed by the person. Selection is a YAML PATH ("panels[2]") on this writer's single parse (js-yaml for the values,
// Elements' yamlRanges for the lines): the facts of the Properties pane, the lines of the Advanced text and the panel on the page all
// come from it. The classes it needs from Elements are given in (`deps`), so this file imports nothing from a pack.
import { insertUse } from "./rachana_studio_model.js";

/** The paths of the panels of a Sutra: panels[0], panels[1] ... and, in the analytic profile, pages[0].panels[1] (a page's own list). */
const PANEL_PATH = /^(pages\[\d+\]\.)?panels\[\d+\](\.panels\[\d+\])*$/;
/** Matches the document path of a panel item. */
export const PANEL_PATH_RE = PANEL_PATH;

/** Every panel item of a document with its path: the top-level `panels:` list, then each page's, and the panels a container (tabs, group) holds in its own `panels:` (the same scheme, nested). [[item, path]] */
export function panelItems(doc) {
  const out = [];
  if (!doc || typeof doc !== "object") return out;
  const list = (items, prefix) => { if (Array.isArray(items)) items.forEach((p, i) => { if (p && typeof p === "object") { out.push([p, `${prefix}panels[${i}]`]); list(p.panels, `${prefix}panels[${i}].`); } }); };
  list(doc.panels, "");
  if (Array.isArray(doc.pages)) doc.pages.forEach((pg, i) => { if (pg && typeof pg === "object") list(pg.panels, `pages[${i}].`); });
  return out;
}

/**
 * One parse of a Sutra text: {text, doc, problem, ranges}. `doc` is null when the text does not read (`problem` says where and why);
 * `ranges` maps a path to its first and last line (0-based) and is tolerant of text js-yaml refuses.
 * @param {string} text
 * @param {{yaml: Object, yamlRanges: function(string): Map}} deps
 */
export function parseSutra(text, deps) {
  let doc = null, problem = null;
  try { doc = deps.yaml.load(text); } catch (e) { problem = { line: (e.mark && e.mark.line + 1) || 1, message: String(e.reason || e.message || e).split("\n")[0] }; }
  return { text, doc, problem, ranges: deps.yamlRanges(text) };
}

/** The value a path names ("panels[2].with") in a document, or undefined. */
export function valueAt(doc, path) {
  let v = doc;
  for (const m of String(path || "").matchAll(/([^.[\]]+)|\[(\d+)\]/g)) {
    if (v === null || typeof v !== "object") return undefined;
    v = m[2] !== undefined ? v[Number(m[2])] : v[m[1]];
  }
  return v;
}

/** The read-only facts of one panel (a path of the parse), for the Properties pane: its id, its kind or fragment, its title and the plain
 * (scalar) keys written on it. null when the path names no panel. Nothing here interprets the Sutra: it reads what is written. */
export function panelFacts(parse, path) {
  const p = parse && parse.doc && PANEL_PATH.test(path || "") ? valueAt(parse.doc, path) : null;
  if (!p || typeof p !== "object") return null;
  const facts = [], line = parse.ranges.has(path) ? parse.ranges.get(path)[0] + 1 : null;
  for (const [k, v] of Object.entries(p)) {
    if (v === null || ["string", "number", "boolean"].includes(typeof v)) facts.push({ key: k, value: String(v) });
    else if (Array.isArray(v)) facts.push({ key: k, value: `${v.length} item${v.length === 1 ? "" : "s"}` });
    else facts.push({ key: k, value: "{ ... }" });
  }
  return { id: p.id === undefined ? "" : String(p.id), path, index: Number(path.match(/\[(\d+)\]$/)[1]), kind: p.kind || p.use || "", title: p.title || p.label || "", line, facts };
}

const toList = (v) => (v === null || v === undefined ? [] : Array.isArray(v) ? v.map(String) : [String(v)]);

/** Holds a Sutra as text and document together and applies edits that keep the author's formatting, with undo. */
export class SutraWriter {
  /** @param {{yaml: Object, yamlRanges: function, pathAtLine: function, CommandStack: function}} deps  @param {string} [text] */
  constructor(deps, text = "") {
    this.deps = deps;
    this.listeners = [];
    this.load(text);
  }

  /** A new document: the text is taken as it is, the history is empty, nothing is a command. */
  load(text) {
    this.stack = new this.deps.CommandStack({ limit: 200 });
    this.stack.on("change", () => this.fire("history"));
    this._text = String(text); this._parse = null; this._good = null; this.saved = this._text; this.origin = "load"; this.sel = [];
    this.fire("load");
  }

  /** What makes this document this one: its text, its parse, its history (the CommandStack with its 200 commands), its saved text, selection and read-only mark. An open item that is not the shown one is kept as this and put back by `restore`: each open item keeps its own undo. */
  snapshot() { return { stack: this.stack, _text: this._text, _parse: this._parse, _good: this._good, saved: this.saved, origin: this.origin, sel: this.sel.slice(), readOnly: !!this.readOnly }; }
  /** Puts a document taken by `snapshot` back as THE document of this writer (a "load" for every listener; the history is the one the snapshot kept). */
  restore(snap) {
    this.stack = snap.stack; this._text = snap._text; this._parse = snap._parse; this._good = snap._good; this.saved = snap.saved; this.origin = snap.origin; this.sel = snap.sel.slice(); this.readOnly = snap.readOnly;
    this.fire("load");
  }

  /** Listens to {type: load | edit | undo | redo | history, text}; answers the function that stops listening. */
  on(fn) { this.listeners.push(fn); return () => { this.listeners = this.listeners.filter((x) => x !== fn); }; }
  fire(type, label) { for (const fn of this.listeners.slice()) fn({ type, text: this._text, label }); }

  get text() { return this._text; }
  /** The one parse of the text now (made once per text). */
  get parse() { if (!this._parse) { this._parse = parseSutra(this._text, this.deps); if (!this._parse.problem) this._good = this._parse; } return this._parse; }
  /** The last parse that read (the page keeps showing it while the text does not read). */
  get lastGood() { this.parse; return this._good; }
  get dirty() { return this._text !== this.saved; }
  markSaved() { this.saved = this._text; this.fire("history"); }
  canUndo() { return this.stack.canUndo(); }
  canRedo() { return this.stack.canRedo(); }

  /**
   * THE write path. The text becomes `text` as one command (undo puts back the text as it was, byte for byte). Typing merges into one
   * command while `o.mergeKey` is the same and the strokes are close in time. With `o.base` (the text the caller worked from, for a
   * producer that awaited something) the edit is refused in words when the text moved since. {changed} or {error}; changed is false
   * when nothing changes.
   * With `o.select` (a path or a list of paths in the NEW text) the command also selects: its history entry holds the selection it started from and the one it ends with, so undo
   * puts back the first and redo the second (a path the text no longer has is let go, in silence).
   * @param {string} text  @param {string} label  @param {{mergeKey?: string, base?: string, select?: (string|string[]|null)}} [o]
   */
  edit(text, label, o = {}) {
    text = String(text);
    if (this.readOnly) return { error: "This item is read-only (a shipped sample): Save a copy, then change the copy" };
    if (o.base !== undefined && o.base !== this._text) return { error: "the text changed while this was being prepared; nothing was written" };
    if (text === this._text) return { changed: false };
    const from = this._text, before = this.sel.slice(), after = o.select === undefined ? undefined : toList(o.select);
    this.stack.run({ label, mergeKey: o.mergeKey,
      redo: () => { this.apply(text, "edit", label); if (after !== undefined) this.setSelection(after); },
      undo: () => { this.apply(from, "undo", label); this.setSelection(before); } });
    return { changed: true };
  }
  /**
   * A producer's change as one command: `producer(text, args)` runs on the text NOW and answers a text, `{text, select?}` or `{error}`.
   * Every emitter (a fragment insert, a canvas command, a property edit, the composer's ops) is a producer. `o.mergeKey` merges strokes of one field into one command. {text, select?} or {error}.
   */
  change(label, producer, args, o = {}) {
    let r;
    try { r = producer(this._text, args); } catch (e) { return { error: String((e && e.message) || e) }; }
    if (typeof r === "string") r = { text: r };
    if (!r || r.error || typeof r.text !== "string") return { error: (r && r.error) || "the change produced no text" };
    const w = this.edit(r.text, label, { ...(r.select !== undefined ? { select: r.select } : {}), ...(o.mergeKey ? { mergeKey: o.mergeKey } : {}) });
    return w.error ? w : r.select !== undefined ? { text: r.text, select: r.select } : { text: r.text };
  }
  /** Text typed in a pane that shows `\n` and no BOM, in this document's own line ending and BOM (what the document had is kept). */
  asDocument(typed) {
    const bom = this._text.charCodeAt(0) === 0xFEFF && typed.charCodeAt(0) !== 0xFEFF ? "\uFEFF" : "";
    return bom + (/\r\n/.test(this._text) ? typed.replace(/\r?\n/g, "\r\n") : typed);
  }
  /** The text as a pane shows it (`\n` endings, no BOM). */
  get paneText() { return this._text.replace(/^\uFEFF/, "").replace(/\r\n/g, "\n"); }
  /** Typed text from a pane, committed unless it is what the pane already shows (a CRLF document is no phantom command). */
  commitTyped(typed) { return typed === this.paneText ? { changed: false } : this.edit(this.asDocument(typed), "Edit text", { mergeKey: "advanced" }); }
  apply(text, type, label) { this._text = text; this._parse = null; this.fire(type, label); }
  undo() { if (!this.stack.canUndo()) return null; return this.stack.undo(); }
  redo() { if (!this.stack.canRedo()) return null; const c = this.stack.redo(); return c; }

  // ---- selection: a LIST of paths on this writer's parse (one today; many when multi-select arrives)
  get selection() { return this.sel.slice(); }
  /** The paths of a list the text now has (a path the text lost is let go). */
  valid(list) { const doc = this.parse.doc; return doc ? list.filter((p) => { const v = valueAt(doc, p); return v !== null && typeof v === "object"; }) : []; }
  /** Selects these paths (not a command: nothing goes on the history). Fires `select`. */
  setSelection(list) { const next = this.valid(toList(list)); if (next.join("\n") !== this.sel.join("\n")) { this.sel = next; this.fire("select"); } return this.sel.slice(); }

  /** A fragment inserted (at the end, or `at` = {list, index}): insertUse is the emitter, run through `change`. {text, select} or {error}. */
  insertFragment(frag, values, tables, at) {
    return this.change(`Insert ${frag.name}`, (t) => insertUse(t, frag, values, tables, this.deps.yaml, this.deps, at));
  }

  // ---- selection: a YAML path on this writer's parse
  /** The path of the panel written with the id the page paints (a host that gives no line for it: a text host). null when none: a panel a fragment made carries the line of its `use:` item instead. */
  pathOfPanel(id) {
    if (id === null || id === undefined || id === "") return null;
    const want = String(id), exact = panelItems(this.parse.doc).find(([p]) => p.id !== undefined && String(p.id) === want);
    return exact ? exact[1] : null;
  }
  /** The panel path whose lines hold a line (1-based), or null. */
  pathAt(line) { return this.deps.pathAtLine(this.parse.ranges, line - 1, (p) => PANEL_PATH.test(p)) || null; }
  /** The lines (1-based, first and last) of a path, or null. */
  linesOf(path) { const r = path ? this.parse.ranges.get(path) : null; return r ? [r[0] + 1, r[1] + 1] : null; }
  /** The id the page paints a path as (the panel's written id), or null for a `use:` item without one. */
  idOf(path) { const v = this.parse.doc ? valueAt(this.parse.doc, path) : null; return v && typeof v === "object" && v.id !== undefined ? String(v.id) : null; }
  facts(path) { return panelFacts(this.parse, path); }
}
