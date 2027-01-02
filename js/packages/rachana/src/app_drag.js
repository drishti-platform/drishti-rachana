// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Drag and drop: typed events, keys only (SPEC 2.21.9; ViewModel contract 1.13: PanelView.reorder, .reparent, .drag {as}, .drop {accepts},
// PanelView.on.move | reorder | drop). Dragging is an input gesture on the Core kinds Elements already draws; a drop raises a trigger whose list
// is ordinary effects, run by the page's one runner. Nothing moves until the server's data says so. The way it is shown is the one the owner
// chose ("in place"): the item is drawn at its target at once, marked pending, and stays there until the next bind gives the server's data;
// a refused move goes back to where the server has it, with the server's words on the item. A drop carries a key and a type, never a row.
// Every drag has a keyboard and menu way, "Move to…", drawn by the painter from the same targets, so no page is mouse-only.
// Everything is built with DOM calls and text nodes (nodes.js): nothing is parsed as markup.

import { el, attr } from './nodes.js';

const isObj = (v) => v !== null && typeof v === 'object' && !Array.isArray(v);
const text = (v) => (v == null ? '' : String(v));
const own = Object.prototype.hasOwnProperty;

/** A drag type (SPEC 2.21.9). */
export const DRAG_TYPE = /^[a-z][a-z0-9-]{0,31}$/;
/** The triggers a move raises. */
export const MOVE_TRIGGERS = Object.freeze(['move', 'reorder', 'drop']);

/** The words of the move painter (a host may pass its own through options.messages). */
export const DRAG_WORDS = Object.freeze({
  dragPending: 'Moving {keys}: waiting for the server', dragRefused: '{key} was not moved: {why}', dragRefusedPlain: '{key} was not moved',
  dragMoveTo: 'Move to\u2026', dragMoveToOf: 'Move {key} to\u2026', dragTop: 'To the top', dragUp: 'Up one', dragDown: 'Down one', dragEnd: 'To the end',
  dragTopLevel: 'To the top level', dragUnder: 'Under {node}', dragColumn: 'To {column}', dragPanel: 'To {panel}', dragClose: 'Close', dragNone: 'Nowhere to move it'
});

const say = (words, k, vars) => text((words && words[k]) || DRAG_WORDS[k]).replace(/\{(\w+)\}/g, (m, n) => (vars && vars[n] !== undefined ? String(vars[n]) : m));

/** The rows of a dataset of a view as records (pure): `rows`, or `fields` and `values`, in the order given. */
export function datasetRows(vm, name) {
  const ds = isObj(vm) && isObj(vm.datasets) ? vm.datasets[name] : null;
  if (!isObj(ds)) return [];
  if (Array.isArray(ds.rows)) return ds.rows.filter(isObj);
  const names = Array.isArray(ds.fields) ? ds.fields.map((f) => (isObj(f) ? text(f.name) : text(f))) : [];
  return (Array.isArray(ds.values) ? ds.values : []).map((v) => (Array.isArray(v) ? Object.fromEntries(names.map((n, i) => [n, v[i]])) : v)).filter(isObj);
}

/** The field of a table's or ladder's row that the compiler writes as the row's key (Row.key, contract 1.13). */
export const ROW_KEY = 'key';

/** @private a table or ladder whose rows carry the compiler's key (Row.key: written only where a move, a reorder or an each: needs it) */
function keyedRows(panel) {
  const d = isObj(panel) && isObj(panel.data) ? panel.data : {};
  return ['table', 'ladder'].includes(panel && panel.kind) && !d.dataset && Array.isArray(d.rows) && d.rows.some((r) => isObj(r) && r.key !== undefined && r.key !== null);
}

/**
 * The rows a panel's moves are read over (pure): its dataset's records, or a table's or ladder's own rows when they carry the compiler's key
 * (the top-level rows, each with its `key`); empty when there are none.
 * @param {Object} panel a PanelView
 * @param {Object} [vm] the ViewModel (its datasets)
 */
export function panelRows(panel, vm) {
  if (!isObj(panel)) return [];
  const d = isObj(panel.data) ? panel.data : {};
  if (typeof d.dataset === 'string') return datasetRows(vm, d.dataset);
  return keyedRows(panel) ? d.rows.filter(isObj) : [];
}

/**
 * The field that names a row of a panel (pure; SPEC 2.21.9): the panel's `rowKey`, its data's `rowKey`, its form's `key`, the one
 * field of the `data:` entry's key (Dataset.key) its rows read, else a table's or ladder's row key the compiler writes ({@link ROW_KEY});
 * null when there is none (a selection or a move of it is then refused).
 * @param {Object} panel a PanelView
 * @param {Object} [vm] the ViewModel (its datasets)
 */
export function rowKeyOf(panel, vm) {
  if (!isObj(panel)) return null;
  const d = isObj(panel.data) ? panel.data : {};
  if (typeof panel.rowKey === 'string' && panel.rowKey) return panel.rowKey;
  if (typeof d.rowKey === 'string' && d.rowKey) return d.rowKey;
  if (isObj(panel.form) && panel.form.key) return text(panel.form.key);
  const ds = isObj(vm) && isObj(vm.datasets) && typeof d.dataset === 'string' ? vm.datasets[d.dataset] : null;
  if (isObj(ds) && Array.isArray(ds.key) && ds.key.length === 1 && typeof ds.key[0] === 'string') return ds.key[0];
  return keyedRows(panel) ? ROW_KEY : null;
}

/**
 * A panel's move facts (pure), or null when it offers no move and takes no drop: {panel, kind, dataset, key, title, board?, reorder, reparent?,
 * drag?, drop?, lists}. `board` {column, lane, columns}; `reparent` {node, parent}; `drag` the type it offers; `drop` the types it accepts;
 * `lists` the panel's `on` lists of the three triggers.
 * @param {Object} panel a PanelView
 * @param {Object} [vm] the ViewModel (a table's row key from its data entry)
 */
export function dragOf(panel, vm) {
  if (!isObj(panel) || typeof panel.kind !== 'string') return null;
  const d = isObj(panel.data) ? panel.data : {}, on = isObj(panel.on) ? panel.on : {};
  const lists = {};
  MOVE_TRIGGERS.forEach((t) => { if (own.call(on, t) && Array.isArray(on[t]) && on[t].length) lists[t] = on[t]; });
  const out = { panel: text(panel.id), kind: panel.kind, title: text(panel.title || panel.id), dataset: typeof d.dataset === 'string' ? d.dataset : null, key: null, reorder: false, lists };
  if (panel.kind === 'board' && d.id && d.column) {
    out.key = text(d.id);
    out.board = { column: text(d.column), lane: d.lane ? text(d.lane) : null, columns: (Array.isArray(d.columns) ? d.columns : []).filter(isObj).map((c) => ({ value: text(c.value), label: text(c.label || c.value) })) };
  } else if (panel.kind === 'tree') {
    out.key = d.node ? text(d.node) : null;
    if (panel.reparent === true && d.parent) out.reparent = { node: text(d.node), parent: text(d.parent), label: d.label ? text(d.label) : text(d.node) };
  } else {
    out.key = rowKeyOf(panel, vm);
    out.reorder = panel.reorder === true && ['table', 'grid', 'ladder'].includes(panel.kind);
  }
  if (isObj(panel.drag) && DRAG_TYPE.test(text(panel.drag.as))) out.drag = text(panel.drag.as);
  if (isObj(panel.drop) && Array.isArray(panel.drop.accepts)) out.drop = panel.drop.accepts.map(text).filter((t) => DRAG_TYPE.test(t)).slice(0, 8);
  const offers = out.board || out.reorder || out.reparent || out.drag || (out.drop && out.drop.length);
  return offers ? out : null;
}

/** The parent chain of a node in a tree's rows: whether `maybe` is `node` or under it. */
function under(rows, spec, node, maybe) {
  const byNode = new Map(rows.map((r) => [text(r[spec.node]), r]));
  let at = text(maybe), seen = 0;
  while (at && seen++ < 10000) {
    if (at === text(node)) return true;
    const r = byNode.get(at);
    at = r ? text(r[spec.parent]) : '';
  }
  return false;
}

/**
 * The event of a move gesture (pure): {ok: true, trigger, event} or {ok: false, why}. Gestures: {trigger: 'move', key, to, lane?, before?} on a
 * board (from is read from the rows); {trigger: 'reorder', key, before?}; {trigger: 'move', key, parent, before?} on a tree with `reparent`.
 * A drop is dropEvent's. The key must be a row of the panel; nothing is sent for a move to where the row already is.
 * @param {Object} spec the panel's move facts (dragOf)
 * @param {Object[]} rows the panel's rows as the view holds them
 * @param {Object} g the gesture
 */
export function moveEvent(spec, rows, g) {
  if (!spec || !isObj(g)) return { ok: false, why: 'no move here' };
  const key = text(g.key), keyOf = (r) => text(r[spec.key]);
  const row = (rows || []).find((r) => keyOf(r) === key);
  if (!row) return { ok: false, why: `no row '${key}' here` };
  const before = g.before === undefined || g.before === null || text(g.before) === '' ? null : text(g.before);
  if (before !== null && (before === key || !(rows || []).some((r) => keyOf(r) === before))) return { ok: false, why: `no place before '${text(g.before)}'` };
  if (g.trigger === 'move' && spec.board) {
    const to = text(g.to), from = text(row[spec.board.column]);
    if (!spec.board.columns.some((c) => c.value === to)) return { ok: false, why: `no column '${to}'` };
    const lane = spec.board.lane && g.lane !== undefined ? text(g.lane) : null;
    if (to === from && before === null && (lane === null || lane === text(row[spec.board.lane]))) return { ok: false, why: 'it is there already' };
    return { ok: true, trigger: 'move', event: Object.assign({ key, from, to }, lane !== null ? { lane } : {}, before !== null ? { before } : {}) };
  }
  if (g.trigger === 'move' && spec.reparent) {
    const parent = text(g.parent);
    if (parent && !(rows || []).some((r) => text(r[spec.reparent.node]) === parent)) return { ok: false, why: `no node '${parent}'` };
    if (parent && under(rows, spec.reparent, key, parent)) return { ok: false, why: 'a node cannot go under itself' };
    if (parent === text(row[spec.reparent.parent]) && before === null) return { ok: false, why: 'it is there already' };
    return { ok: true, trigger: 'move', event: Object.assign({ key, parent }, before !== null ? { before } : {}) };
  }
  if (g.trigger === 'reorder' && spec.reorder) {
    const list = (rows || []).map(keyOf), at = list.indexOf(key);
    const next = at + 1 < list.length ? list[at + 1] : null;
    if (before === next) return { ok: false, why: 'it is there already' };
    return { ok: true, trigger: 'reorder', event: Object.assign({ key }, before !== null ? { before } : {}) };
  }
  return { ok: false, why: `the panel does not offer '${text(g.trigger)}'` };
}

/**
 * The event of a drop on a target panel (pure): {ok: true, trigger: 'drop', event: {type, key, at?}} or {ok: false, why}. The thing dropped
 * is a key of a type: a type the target does not accept cannot be dropped there; `at` is the target's row key under the pointer.
 */
export function dropEvent(target, type, key, at) {
  if (!target || !Array.isArray(target.drop) || !target.lists.drop) return { ok: false, why: 'this panel takes no drop' };
  const t = text(type);
  if (!DRAG_TYPE.test(t) || !target.drop.includes(t)) return { ok: false, why: `this panel does not take a '${t}'` };
  if (key === null || key === undefined || text(key) === '') return { ok: false, why: 'a drop without a key' };
  return { ok: true, trigger: 'drop', event: Object.assign({ type: t, key: text(key) }, at !== undefined && at !== null && text(at) !== '' ? { at: text(at) } : {}) };
}

const pick = (event, path) => text(path).split('.').filter((p) => p && p !== 'event').reduce((v, p) => (isObj(v) && own.call(v, p) ? v[p] : undefined), event);

/**
 * A trigger's list with the event filled in where its effects read it (pure): a host effect's and a go's or fire's `withEvent`, a set's
 * `event`; the same places the panel painter fills for a submitted form. Nothing is evaluated.
 */
export function fillEvent(effects, event) {
  return (Array.isArray(effects) ? effects : []).filter(isObj).map((e) => {
    const out = Object.assign({}, e);
    if (e.do === 'set' && typeof e.event === 'string') { out.value = pick(event, e.event); delete out.event; }
    const into = e.do === 'host' ? 'with' : e.do === 'go' ? 'args' : e.do === 'fire' ? 'payload' : null;
    if (into && isObj(e.withEvent)) {
      out[into] = Object.assign({}, isObj(e[into]) ? e[into] : {});
      Object.keys(e.withEvent).forEach((k) => { out[into][k] = pick(event, e.withEvent[k]); });
    }
    delete out.withEvent;
    return out;
  });
}

/** Whether a ran list was refused (pure): words, '' (refused without words), or null (not refused). A person who said no is `cancelled`. */
export function refusalOf(ran) {
  for (const r of (ran && Array.isArray(ran.ran) ? ran.ran : [])) {
    const x = r && r.result;
    if (!isObj(x)) continue;
    if (x.outcome === 'cancelled') return { cancelled: true };
    if (x.outcome === 'refused' || x.done === false) {
      const ps = isObj(x.answer) && Array.isArray(x.answer.problems) ? x.answer.problems : Array.isArray(x.problems) ? x.problems : [];
      return { words: text(x.words || ps.filter((p) => isObj(p) && p.message).map((p) => p.message).join(' ') || x.why || '') };
    }
  }
  return null;
}

/**
 * The moves of one painted page (no DOM): pending (drawn at the target until the next bind) and refused (back where the server has it, with
 * the server's words, until the reader moves it again or a later bind).
 */
export class Moves {
  constructor() { this.items = new Map(); }

  static id(panel, key) { return text(panel) + '\u0000' + text(key); }

  /** Whether a row has a move travelling (a second move of it waits). */
  busy(panel, key) { const m = this.items.get(Moves.id(panel, key)); return !!m && m.state === 'pending'; }

  /** A move started: drawn at its target from now on, unless the panel painter's drag layer raised it and draws it itself (`layered`). */
  start(panel, trigger, event, layered) { this.items.set(Moves.id(panel, event.key), { panel: text(panel), key: text(event.key), trigger, event: Object.assign({}, event), state: 'pending', layered: layered === true }); }

  /** The list ran: refused goes back with words; cancelled goes back quietly; otherwise it stays pending until the server's next bind. */
  ran(panel, key, refusal) {
    const id = Moves.id(panel, key), m = this.items.get(id);
    if (!m) return;
    // a layered move is over once the list ran: the painter's layer holds it at its target, or shows the refusal on the item
    if (m.layered || (refusal && refusal.cancelled)) { this.items.delete(id); return; }
    if (refusal) { m.state = 'refused'; m.words = refusal.words; m.binds = 0; }
  }

  /** A new bind of the server's data: every pending move is answered by it (the data shows where the row is); a refusal is shown for one more bind. */
  settle() {
    for (const [id, m] of this.items) {
      if (m.state === 'pending') this.items.delete(id);
      else if (m.state === 'refused' && ++m.binds > 1) this.items.delete(id);
    }
  }

  /** A refusal the reader has read. */
  dismiss(panel, key) { return this.items.delete(Moves.id(panel, key)); }

  /**
   * The view with every pending move drawn in place (pure): the row put at its target in a copy of its dataset (a board card in its new
   * column and lane, a row before its `before` or last, a tree node under its new parent) and the panel's notices: pending moves, and the
   * server's words for a refused one. A refused move is drawn where the server has it.
   */
  mark(vm, words) {
    if (!isObj(vm) || !this.items.size) return vm;
    const w = Object.assign({}, DRAG_WORDS, words || {});
    const out = JSON.parse(JSON.stringify(vm));
    const byPanel = new Map();
    for (const m of this.items.values()) { if (m.layered) continue; const l = byPanel.get(m.panel) || []; l.push(m); byPanel.set(m.panel, l); }
    for (const [id, list] of byPanel) {
      const p = findIn(out, id), spec = p ? dragOf(p, out) : null;
      if (!p) continue;
      if (spec && spec.dataset && isObj(out.datasets) && isObj(out.datasets[spec.dataset])) {
        let rows = datasetRows(out, spec.dataset).map((r) => Object.assign({}, r));
        list.filter((m) => m.state === 'pending').forEach((m) => { rows = placed(spec, rows, m); });
        out.datasets[spec.dataset] = writeRows(out.datasets[spec.dataset], rows);
      } else if (spec && spec.key === ROW_KEY && keyedRows(p)) {             // a table's or ladder's own keyed rows, drawn in place
        let rows = p.data.rows.slice();
        list.filter((m) => m.state === 'pending').forEach((m) => { rows = placed(spec, rows, m); });
        p.data.rows = rows;
      }
      const pending = list.filter((m) => m.state === 'pending').map((m) => m.key);
      const notes = [];
      if (pending.length) notes.push({ id: 'rv-move-pending', text: say(w, 'dragPending', { keys: pending.join(', ') }), tone: 'accent' });
      list.filter((m) => m.state === 'refused').forEach((m) => notes.push({ id: 'rv-move-refused-' + notes.length, text: m.words ? say(w, 'dragRefused', { key: m.key, why: m.words }) : say(w, 'dragRefusedPlain', { key: m.key }), tone: 'bad' }));
      p.notices = notes.concat(Array.isArray(p.notices) ? p.notices.filter((n) => !(isObj(n) && /^rv-move-/.test(n.id))) : []);
    }
    return out;
  }
}

/** @private a row put at the target of one pending move */
function placed(spec, rows, m) {
  const keyOf = (r) => text(r[spec.key]);
  const at = rows.findIndex((r) => keyOf(r) === m.key);
  if (at < 0) return rows;
  const row = rows[at];
  if (spec.board && m.trigger === 'move') { row[spec.board.column] = m.event.to; if (spec.board.lane && own.call(m.event, 'lane')) row[spec.board.lane] = m.event.lane; }
  if (spec.reparent && m.trigger === 'move') row[spec.reparent.parent] = m.event.parent;
  const rest = rows.filter((r, i) => i !== at);
  const b = own.call(m.event, 'before') ? rest.findIndex((r) => keyOf(r) === text(m.event.before)) : -1;
  if (b >= 0) rest.splice(b, 0, row); else if (m.trigger === 'reorder' || own.call(m.event, 'before')) rest.push(row); else rest.splice(at, 0, row);
  return rest;
}

/** @private the rows written back in the dataset's own shape */
function writeRows(ds, rows) {
  const out = Object.assign({}, ds);
  if (Array.isArray(ds.rows) || !Array.isArray(ds.fields)) { out.rows = rows; return out; }
  const names = ds.fields.map((f) => (isObj(f) ? text(f.name) : text(f)));
  const asArrays = Array.isArray(ds.values) && ds.values.length && Array.isArray(ds.values[0]);
  out.values = rows.map((r) => (asArrays ? names.map((n) => (own.call(r, n) ? r[n] : null)) : r));
  return out;
}

/** @private a panel of a view by id, nested ones too */
function findIn(vm, id) {
  let found = null;
  const walk = (v) => {
    if (found || v === null || typeof v !== 'object') return;
    if (Array.isArray(v)) { v.forEach(walk); return; }
    if (v.id === id && typeof v.kind === 'string') { found = v; return; }
    for (const k of Object.keys(v)) if (k !== 'datasets') walk(v[k]);
  };
  walk(vm && vm.panels);
  if (!found) walk(vm && vm.overlays);
  return found;
}

/**
 * The places "Move to…" offers for one row (pure): [{label, gesture}] for the panel's own move (board columns, the reorder steps, the tree's
 * other nodes and its top level) and, for a panel that offers a drag, every panel of the page that accepts its type ({label, drop: {panel}}).
 * Each gesture is checked as a drag would be: a place where the row already is is not offered.
 * @param {Object} spec the panel's move facts (dragOf)
 * @param {Object[]} rows the panel's rows
 * @param {string} key the row
 * @param {Object[]} targets the move facts of the page's other panels
 */
export function moveTargets(spec, rows, key, targets, words) {
  const w = Object.assign({}, DRAG_WORDS, words || {}), out = [], k = text(key);
  const keyOf = (r) => text(r[spec.key]);
  const offer = (label, g) => { if (moveEvent(spec, rows, Object.assign({ key: k }, g)).ok) out.push({ label, gesture: Object.assign({ key: k }, g) }); };
  if (spec.board && spec.lists.move) spec.board.columns.forEach((c) => offer(say(w, 'dragColumn', { column: c.label }), { trigger: 'move', to: c.value }));
  if (spec.reorder && spec.lists.reorder) {
    const list = rows.map(keyOf), at = list.indexOf(k);
    if (at > 0) offer(say(w, 'dragTop'), { trigger: 'reorder', before: list[0] });
    if (at > 0) offer(say(w, 'dragUp'), { trigger: 'reorder', before: list[at - 1] });
    if (at >= 0 && at + 2 <= list.length - 1) offer(say(w, 'dragDown'), { trigger: 'reorder', before: list[at + 2] });
    if (at >= 0 && at < list.length - 1) offer(say(w, 'dragEnd'), { trigger: 'reorder' });
  }
  if (spec.reparent && spec.lists.move) {
    offer(say(w, 'dragTopLevel'), { trigger: 'move', parent: '' });
    rows.forEach((r) => { const n = text(r[spec.reparent.node]); if (n !== k) offer(say(w, 'dragUnder', { node: text(r[spec.reparent.label]) || n }), { trigger: 'move', parent: n }); });
  }
  if (spec.drag) (Array.isArray(targets) ? targets : []).filter((t) => t && t.panel !== spec.panel && Array.isArray(t.drop) && t.drop.includes(spec.drag) && t.lists.drop)
    .forEach((t) => out.push({ label: say(w, 'dragPanel', { panel: t.title }), drop: { panel: t.panel, type: spec.drag, key: k } }));
  return out;
}

/**
 * Draws the "Move to…" menu of one row into a box: one button per place, Close; Escape closes; the first place takes the focus. choose(place)
 * runs the move; the menu removes itself after a choice or a close.
 * @param {Document} doc
 * @param {Element} box
 * @param {Object[]} places moveTargets' answer
 * @param {{key: string, words?: Object, choose: Function, closed?: Function}} o
 */
export function paintMoveMenu(doc, box, places, o) {
  const words = Object.assign({}, DRAG_WORDS, (o && o.words) || {});
  let gone = false;
  const close = () => { if (gone) return; gone = true; root.remove(); if (o && typeof o.closed === 'function') o.closed(); };
  const items = places.map((p, i) => el(doc, 'button', { type: 'button', role: 'menuitem', class: 'dv-btn rv-move-place', 'data-place': String(i), text: p.label,
    on: { click: () => { close(); if (o && typeof o.choose === 'function') o.choose(p); } } }));
  const root = el(doc, 'div', { class: 'rv-move-menu', role: 'menu', 'aria-label': say(words, 'dragMoveToOf', { key: text(o && o.key) }), on: { keydown: (ev) => { if (ev && ev.key === 'Escape') close(); } } },
    (items.length ? items : [el(doc, 'p', { class: 'rv-move-none dv-muted', text: say(words, 'dragNone') })])
      .concat([el(doc, 'button', { type: 'button', class: 'dv-btn rv-move-close', text: say(words, 'dragClose'), on: { click: close } })]));
  box.appendChild(root);
  if (items[0] && typeof items[0].focus === 'function') items[0].focus();
  attr(doc, root, 'data-count', String(items.length));
  return { root, close, items };
}
