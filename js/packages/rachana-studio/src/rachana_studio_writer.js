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

/** The paths of the panels of a Sutra: panels[0], panels[1] ... */
const PANEL_PATH = /^panels\[\d+\]$/;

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
  return { id: p.id === undefined ? "" : String(p.id), path, index: Number(path.match(/\[(\d+)\]/)[1]), kind: p.kind || p.use || "", title: p.title || p.label || "", line, facts };
}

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
    this._text = String(text); this._parse = null; this._good = null; this.saved = this._text; this.origin = "load";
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
   * command while `o.mergeKey` is the same and the strokes are close in time. false when nothing changes.
   * @param {string} text  @param {string} label  @param {{mergeKey?: string}} [o]
   */
  edit(text, label, o = {}) {
    text = String(text);
    if (text === this._text) return false;
    const from = this._text;
    this.stack.run({ label, mergeKey: o.mergeKey, redo: () => this.apply(text, "edit", label), undo: () => this.apply(from, "undo", label) });
    return true;
  }
  apply(text, type, label) { this._text = text; this._parse = null; this.fire(type, label); }
  undo() { if (!this.stack.canUndo()) return null; return this.stack.undo(); }
  redo() { if (!this.stack.canRedo()) return null; const c = this.stack.redo(); return c; }

  /** A fragment inserted: insertUse is the emitter; the result is one command. {text} or {error}. */
  insertFragment(frag, values, tables) {
    const r = insertUse(this._text, frag, values, tables, this.deps.yaml);
    if (r.error) return { error: r.error };
    this.edit(r.text, `Insert ${frag.name}`);
    return { text: r.text };
  }

  // ---- selection: a YAML path on this writer's parse
  /** The path of the panel the page calls `id` (a data-panel value): the panel written with that id; a panel a fragment made is its `use:` item. null when none. */
  pathOfPanel(id) {
    const doc = this.parse.doc, panels = doc && Array.isArray(doc.panels) ? doc.panels : [];
    if (id === null || id === undefined || id === "") return null;
    const at = panels.findIndex((p) => p && typeof p === "object" && p.id !== undefined && String(p.id) === String(id));
    if (at >= 0) return `panels[${at}]`;
    const uses = panels.map((p, i) => [p, i]).filter(([p]) => p && typeof p === "object" && p.use !== undefined);
    const named = uses.find(([p]) => p.id !== undefined && String(id).startsWith(String(p.id)));
    if (named) return `panels[${named[1]}]`;
    return uses.length === 1 ? `panels[${uses[0][1]}]` : null;
  }
  /** The panel path whose lines hold a line (1-based), or null. */
  pathAt(line) { return this.deps.pathAtLine(this.parse.ranges, line - 1, (p) => PANEL_PATH.test(p)) || null; }
  /** The lines (1-based, first and last) of a path, or null. */
  linesOf(path) { const r = path ? this.parse.ranges.get(path) : null; return r ? [r[0] + 1, r[1] + 1] : null; }
  /** The id the page paints a path as (the panel's written id), or null for a `use:` item without one. */
  idOf(path) { const v = this.parse.doc ? valueAt(this.parse.doc, path) : null; return v && typeof v === "object" && v.id !== undefined ? String(v.id) : null; }
  facts(path) { return panelFacts(this.parse, path); }
}
