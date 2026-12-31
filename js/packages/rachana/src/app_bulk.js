// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Many rows, one change (SPEC 2.21.6; ViewModel contract 1.13: PanelView.form.bulk, .bulkMax; a `host` effect's `with` value {each, record}).
// Two forms, one rule: the painter gathers, the host confirms once, the server decides and answers one FormAnswer.
//   (a) `form.bulk` on a table or grid with `edit: cells`: every cell change the reader makes (typed, pasted, filled down) is held here as a
//       record {key, values, version?}, never drawn as saved; the Save bar says how many rows changed; Save hands the records to the host's
//       `bulk` hook in one request; the answer's problems, which name `records[i].<field>`, are shown at their cells and the records stay held
//       until they are saved or discarded. Above the contract's `max` the painter accepts no further row and says so.
//   (b) `each:` in a `host:` effect's `with`: the selected rows of a `select: multi` panel, each turned into a record by the expressions of
//       `record` over the row (`@`). The action is drawn disabled, in words, while the selection is empty or above `max`.
// Everything is built with DOM calls and text nodes (nodes.js): nothing is parsed as markup.

import { el, attr } from './nodes.js';

const isObj = (v) => v !== null && typeof v === 'object' && !Array.isArray(v);
const text = (v) => (v == null ? '' : String(v));
const own = Object.prototype.hasOwnProperty;

/** The language's ceiling of records in one bulk request (SPEC 2.21.6: an input's `max` above 500 is refused). */
export const BULK_CEILING = 500;

/** The words of the bulk painter (a host may pass its own through options.messages). */
export const BULK_WORDS = Object.freeze({
  bulkChanged: '{n} row(s) changed', bulkSave: 'Save', bulkDiscard: 'Discard', bulkSaving: 'Saving', bulkFull: 'At most {max} rows change in one save: save or discard these first',
  bulkRefused: 'Not saved: {n} problem(s), shown at their cells', bulkNoHost: 'This page cannot save many rows at once', bulkBar: 'Changes not saved yet',
  eachEmpty: 'Select one or more rows first', eachTooMany: 'At most {max} rows at a time: {n} are selected'
});

const say = (words, k, vars) => text((words && words[k]) || BULK_WORDS[k]).replace(/\{(\w+)\}/g, (m, n) => (vars && vars[n] !== undefined ? String(vars[n]) : m));

/**
 * A panel's bulk facts (pure): {panel, action, max, key, fields} for a `table` or `grid` whose form has `edit: cells` and `bulk`; null for any
 * other panel. `max` is the contract's (`bulkMax`), never above BULK_CEILING; `key` the field that names a row (the form's `key`, else the
 * panel's `rowKey`); `fields` the ids the reader may change.
 * @param {Object} panel a PanelView
 */
export function bulkOf(panel) {
  if (!isObj(panel) || !['table', 'grid'].includes(panel.kind) || !isObj(panel.form)) return null;
  const f = panel.form;
  if (typeof f.bulk !== 'string' || !f.bulk || f.edit !== 'cells') return null;
  const m = f.bulkMax;
  const max = typeof m === 'number' && Number.isInteger(m) && m >= 1 ? Math.min(m, BULK_CEILING) : BULK_CEILING;
  const key = f.key ? text(f.key) : isObj(panel.data) && typeof panel.data.rowKey === 'string' ? panel.data.rowKey : typeof panel.rowKey === 'string' ? panel.rowKey : null;
  const fields = (Array.isArray(f.fields) ? f.fields : []).filter((x) => isObj(x) && !x.readonly && x.id).map((x) => text(x.id));
  return { panel: text(panel.id), action: f.bulk, max, key, fields };
}

/**
 * The cells a FormAnswer's problems name (pure). A problem's field `records[i].<field>` (or `records[i].values.<field>`) is the cell of the
 * i-th record sent; any other problem belongs to the whole save. Answers [{key, field, message}] with key and field null for the whole save.
 * @param {Object} answer the FormAnswer
 * @param {Object[]} records the records as they were sent, in order
 */
export function cellProblems(answer, records) {
  const ps = isObj(answer) && Array.isArray(answer.problems) ? answer.problems.filter((p) => isObj(p) && p.message) : [];
  const list = Array.isArray(records) ? records : [];
  return ps.map((p) => {
    const m = /^[A-Za-z_][A-Za-z0-9_]*\[(\d{1,4})\](?:\.values)?\.([A-Za-z][A-Za-z0-9_]{0,31})$/.exec(text(p.field));
    const r = m ? list[Number(m[1])] : null;
    return r ? { key: text(r.key), field: m[2], message: text(p.message) } : { key: null, field: null, message: text(p.message) };
  });
}

/**
 * The cell changes of one `form.bulk` panel, held until saved or discarded (no DOM). A row is one record: its later changes merge into it.
 * The host's save is bulk({action, panel, records}) -> FormAnswer.
 */
export class BulkEdits {
  /** @param {Object} spec the panel's bulk facts (bulkOf) */
  constructor(spec, o) {
    this.spec = spec;
    this.words = Object.assign({}, BULK_WORDS, (o && o.words) || {});
    this.rows = new Map();               // key -> {key, values, version?}, in the order first changed
    this.problems = [];                  // the last refused save's problems (cellProblems)
    this.saving = false;
    this.note = '';                      // the bar's own words (the ceiling reached)
  }

  /** How many rows hold a change. */
  count() { return this.rows.size; }

  /**
   * A cell change (or a row's changes) the reader made. Answers {ok: true} or {ok: false, why}: a new row above `max`, a field the form does
   * not let the reader change, a row without a key, or a save still travelling. Nothing is drawn as saved.
   * @param {string} key the row's key
   * @param {Object} values {field: value}
   * @param {*} [version] the row's version as the server gave it
   */
  change(key, values, version) {
    if (this.saving) return { ok: false, why: say(this.words, 'bulkSaving') };
    if (key === null || key === undefined || text(key) === '') return { ok: false, why: 'a row without a key cannot be changed here' };
    const k = text(key), v = isObj(values) ? values : {};
    const taken = Object.keys(v).filter((f) => this.spec.fields.includes(f) && f !== '__proto__');
    if (!taken.length) return { ok: false, why: 'no field the reader may change' };
    if (!this.rows.has(k) && this.rows.size >= this.spec.max) { this.note = say(this.words, 'bulkFull', { max: this.spec.max }); return { ok: false, why: this.note }; }
    const r = this.rows.get(k) || { key: k, values: {} };
    taken.forEach((f) => { r.values[f] = v[f]; });
    if (version !== undefined && version !== null && !own.call(r, 'version')) r.version = version;
    this.rows.set(k, r);
    this.problems = this.problems.filter((p) => !(p.key === k && taken.includes(p.field)));
    return { ok: true };
  }

  /** A row's changes taken back. */
  revert(key) { const gone = this.rows.delete(text(key)); if (gone) { this.problems = this.problems.filter((p) => p.key !== text(key)); this.note = ''; } return gone; }

  /** Every change taken back. */
  discard() { this.rows.clear(); this.problems = []; this.note = ''; }

  /** The records a save sends, in the order the rows were first changed: [{key, values, version?}]. */
  records() { return [...this.rows.values()].map((r) => Object.assign({ key: r.key, values: Object.assign({}, r.values) }, own.call(r, 'version') ? { version: r.version } : {})); }

  /** What a row shows for a field: the held value (marked changed) or the server's. */
  shown(key, field, serverValue) {
    const r = this.rows.get(text(key));
    return r && own.call(r.values, field) ? { value: r.values[field], changed: true } : { value: serverValue, changed: false };
  }

  /**
   * Saves through the host: one request with every record, one confirmation (the host's), one answer. A sent answer clears the held rows;
   * a refused one keeps them, with the problems at their cells. Answers the FormAnswer (or a refusal in words when there is no host).
   * @param {Function} bulk the host's bulk hook, or null
   */
  async save(bulk) {
    if (!this.rows.size || this.saving) return { outcome: 'refused', problems: [] };
    if (typeof bulk !== 'function') { const a = { outcome: 'refused', problems: [{ message: say(this.words, 'bulkNoHost') }] }; this.problems = cellProblems(a, []); return a; }
    const records = this.records();
    this.saving = true;
    let ans;
    try { ans = await bulk({ action: this.spec.action, panel: this.spec.panel, records }); } catch (x) { ans = { outcome: 'refused', problems: [{ message: text(x && x.message || x) }] }; }
    this.saving = false;
    if (isObj(ans) && ans.outcome === 'sent') { this.discard(); return ans; }
    if (isObj(ans) && ans.outcome === 'cancelled') return ans;                 // the person said no: everything stays held
    const a = isObj(ans) ? ans : { outcome: 'refused', problems: [] };
    this.problems = cellProblems(a, records);
    return a;
  }
}

/** A `with` value that is a selection (SPEC 2.21.6 b): {each, record} with record a mapping of expression texts; null for any other value. */
export function eachOf(value) {
  if (!isObj(value) || typeof value.each !== 'string' || !isObj(value.record)) return null;
  const keys = Object.keys(value);
  if (keys.some((k) => k !== 'each' && k !== 'record')) return null;
  return { each: value.each, record: Object.assign({}, value.record) };
}

/** The `with` names of an effect whose values are selections. */
export function eachInputs(effect) { return isObj(effect) && isObj(effect.with) ? Object.keys(effect.with).filter((k) => eachOf(effect.with[k])) : []; }

/**
 * One record field's value over a selected row (pure for the plain path): `@.<field>` reads the row's field (a missing one is null); any
 * other expression is handed to the evaluator (evaluate(expr, row) -> value), and without one the record cannot be made (throws).
 */
export function recordValue(expr, row, evaluate) {
  const m = /^\s*@\.([A-Za-z_][A-Za-z0-9_]*)\s*$/.exec(text(expr));
  if (m) return isObj(row) && own.call(row, m[1]) ? row[m[1]] : null;
  if (typeof evaluate === 'function') return evaluate(text(expr), row);
  throw new Error(`the expression '${text(expr)}' cannot be read on this page`);
}

/** The records of a selection (pure): one per selected row, each field of `record` read over the row. */
export function eachRecords(spec, rows, evaluate) {
  return (Array.isArray(rows) ? rows : []).filter(isObj).map((row) => Object.fromEntries(Object.keys(spec.record).map((f) => [f, recordValue(spec.record[f], row, evaluate)])));
}

/** Why an action whose list sends a selection is drawn disabled now (pure): words, or null when it may run. */
export function eachGate(count, max, words) {
  const n = typeof count === 'number' ? count : 0;
  if (n < 1) return say(words, 'eachEmpty');
  if (typeof max === 'number' && max >= 1 && n > max) return say(words, 'eachTooMany', { max, n });
  return null;
}

/**
 * Draws the Save bar of one bulk panel into a box: "7 rows changed", Save and Discard, the ceiling's words and the problems that belong to no
 * cell. Hidden while nothing is held. redraw() after each change.
 * @param {Document} doc
 * @param {Element} box
 * @param {BulkEdits} edits
 * @param {{words?: Object, save: Function, discard: Function}} o
 */
export function paintSaveBar(doc, box, edits, o) {
  const words = Object.assign({}, BULK_WORDS, (o && o.words) || {});
  const root = el(doc, 'div', { class: 'rv-bulk-bar', role: 'region', 'aria-label': say(words, 'bulkBar'), 'data-bulk': edits.spec.panel, hidden: true });
  box.appendChild(root);
  const count = el(doc, 'span', { class: 'rv-bulk-count', 'aria-live': 'polite' });
  const save = el(doc, 'button', { type: 'button', class: 'dv-btn dv-btn-primary rv-bulk-save', text: say(words, 'bulkSave'), on: { click: () => o && o.save && o.save() } });
  const discard = el(doc, 'button', { type: 'button', class: 'dv-btn rv-bulk-discard', text: say(words, 'bulkDiscard'), on: { click: () => o && o.discard && o.discard() } });
  const notes = el(doc, 'div', { class: 'rv-bulk-notes', role: 'alert', hidden: true });
  root.appendChild(count); root.appendChild(save); root.appendChild(discard); root.appendChild(notes);
  const redraw = () => {
    const n = edits.count();
    count.textContent = edits.saving ? say(words, 'bulkSaving') : say(words, 'bulkChanged', { n });
    attr(doc, root, 'hidden', n || edits.problems.length ? null : true);
    attr(doc, save, 'disabled', !n || edits.saving ? true : null);
    attr(doc, discard, 'disabled', !n || edits.saving ? true : null);
    attr(doc, root, 'aria-busy', edits.saving ? 'true' : null);
    notes.textContent = '';
    const loose = edits.problems.filter((p) => p.key === null).map((p) => p.message);
    const atCells = edits.problems.filter((p) => p.key !== null).length;
    if (atCells) loose.unshift(say(words, 'bulkRefused', { n: atCells }));
    if (edits.note) loose.push(edits.note);
    loose.forEach((t) => notes.appendChild(el(doc, 'p', { text: t })));
    attr(doc, notes, 'hidden', loose.length ? null : true);
  };
  redraw();
  return { root, redraw, dispose() { root.remove(); } };
}
