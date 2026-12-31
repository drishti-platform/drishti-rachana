// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Line items in a form: the field type `rows` (SPEC 2.21.7; ViewModel contract 1.13: FormField.rows {fields, min, max, key?}). The reader adds,
// removes and reorders rows and types each row's fields; the value is a list of records holding only the row's declared fields, at most 200.
// The painter checks what it can see (the fewest rows, a required field left empty) to spare a round trip and decides nothing: the server
// checks again at the send, and its FormAnswer problems, which name `<field>[i].<row field>`, are shown at their row. Reordering has a button
// way (Move up, Move down) so no list is mouse-only. Everything is built with DOM calls and text nodes (nodes.js): nothing is parsed as markup.

import { el, attr } from './nodes.js';

const isObj = (v) => v !== null && typeof v === 'object' && !Array.isArray(v);
const text = (v) => (v == null ? '' : String(v));
const own = Object.prototype.hasOwnProperty;

/** The most rows a `rows` field holds (SPEC 2.21.7: `max` 1..200). */
export const ROWS_CEILING = 200;
/** The field types a row does not take (SPEC 2.21.7). */
export const NOT_IN_A_ROW = Object.freeze(['rows', 'file', 'password', 'code', 'hidden']);

/** The words of the rows painter (a host may pass its own through options.messages). */
export const ROWS_WORDS = Object.freeze({
  rowsAdd: 'Add a row', rowsRemove: 'Remove row {n}', rowsUp: 'Move row {n} up', rowsDown: 'Move row {n} down', rowsRow: 'Row {n}',
  rowsFewest: 'At least {min} row(s)', rowsMost: 'At most {max} rows', rowsNeeded: '{label} is needed', rowsNone: 'No rows yet'
});

const say = (words, k, vars) => text((words && words[k]) || ROWS_WORDS[k]).replace(/\{(\w+)\}/g, (m, n) => (vars && vars[n] !== undefined ? String(vars[n]) : m));

/**
 * A `rows` field's facts (pure): {id, label, fields, min, max, key, readonly} for a FormField of type `rows` with `rows.fields`; null for any
 * other field. Fields of a type a row does not take are left out; `required: true` with no `min` is `min: 1`.
 * @param {Object} field a FormField
 */
export function rowsOf(field) {
  if (!isObj(field) || field.type !== 'rows' || !isObj(field.rows) || !Array.isArray(field.rows.fields)) return null;
  const r = field.rows;
  const fields = r.fields.filter((f) => isObj(f) && f.id && !NOT_IN_A_ROW.includes(f.type)).slice(0, 20).map((f) => Object.assign({}, f, { id: text(f.id) }));
  const max = Number.isInteger(r.max) && r.max >= 1 ? Math.min(r.max, ROWS_CEILING) : 50;
  let min = Number.isInteger(r.min) && r.min >= 0 ? Math.min(r.min, max) : 0;
  if (field.required === true && min < 1) min = 1;
  const key = typeof r.key === 'string' && fields.some((f) => f.id === r.key) ? r.key : null;
  return { id: text(field.id), label: text(field.label || field.id), fields, min, max, key, readonly: field.readonly === true };
}

let SEQ = 0;

/** The rows of one `rows` field as the reader edits them (no DOM). Each row is {seq, values}; seq only names the row on screen. */
export class RowsValue {
  /**
   * @param {Object} spec the field's facts (rowsOf)
   * @param {Object[]} [start] the field's value as the bind gave it
   */
  constructor(spec, start, o) {
    this.spec = spec;
    this.words = Object.assign({}, ROWS_WORDS, (o && o.words) || {});
    this.rows = (Array.isArray(start) ? start : []).filter(isObj).slice(0, spec.max).map((r) => ({ seq: ++SEQ, values: this.only(r) }));
    this.server = [];                      // the last answer's problems, by row index: [{row, field, message}]
  }

  /** @private a record with only the row's declared fields */
  only(r) { const out = {}; this.spec.fields.forEach((f) => { if (isObj(r) && own.call(r, f.id)) out[f.id] = r[f.id]; }); return out; }

  /** Adds an empty row at the end. Answers false at `max`. */
  add() { if (this.spec.readonly || this.rows.length >= this.spec.max) return false; this.rows.push({ seq: ++SEQ, values: {} }); this.server = []; return true; }

  /** Removes the row at an index. */
  remove(i) { if (this.spec.readonly || i < 0 || i >= this.rows.length) return false; this.rows.splice(i, 1); this.server = []; return true; }

  /** Moves the row at an index up (-1) or down (+1). Answers false at either end. */
  move(i, by) {
    const j = i + by;
    if (this.spec.readonly || i < 0 || i >= this.rows.length || j < 0 || j >= this.rows.length) return false;
    const [r] = this.rows.splice(i, 1);
    this.rows.splice(j, 0, r);
    this.server = [];
    return true;
  }

  /** Sets one field of one row (a field the row does not declare is not kept). */
  set(i, field, value) {
    const r = this.rows[i];
    if (!r || this.spec.readonly || !this.spec.fields.some((f) => f.id === field)) return false;
    if (value === '' || value === undefined) delete r.values[field]; else r.values[field] = value;
    this.server = this.server.filter((p) => !(p.row === i && p.field === field));
    return true;
  }

  /** The field's value: a list of records with only the declared fields, in the order shown. */
  value() { return this.rows.map((r) => Object.assign({}, r.values)); }

  /**
   * What the painter sees before a send (the server checks again): fewer rows than `min`, more than `max`, a required row field left empty.
   * Answers [{field, message}] with field `<id>` or `<id>[i].<row field>`, as a FormAnswer names them.
   */
  problems() {
    const out = [], s = this.spec;
    if (this.rows.length < s.min) out.push({ field: s.id, message: say(this.words, 'rowsFewest', { min: s.min }) });
    if (this.rows.length > s.max) out.push({ field: s.id, message: say(this.words, 'rowsMost', { max: s.max }) });
    this.rows.forEach((r, i) => s.fields.forEach((f) => {
      if (f.required === true && (r.values[f.id] === undefined || r.values[f.id] === null || r.values[f.id] === '')) out.push({ field: `${s.id}[${i}].${f.id}`, message: say(this.words, 'rowsNeeded', { label: text(f.label || f.id) }) });
    }));
    return out;
  }

  /**
   * The server's answer taken in: problems naming `<id>[i].<row field>` are kept at their row; answers those that name the field as a whole
   * (shown with the field) as [{message}].
   */
  answered(answer) {
    const ps = isObj(answer) && Array.isArray(answer.problems) ? answer.problems.filter((p) => isObj(p) && p.message) : [];
    const whole = [];
    this.server = [];
    const id = this.spec.id.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    const re = new RegExp('^' + id + '\\[(\\d{1,4})\\]\\.([A-Za-z][A-Za-z0-9_]{0,31})$');
    ps.forEach((p) => {
      const m = re.exec(text(p.field));
      if (m && Number(m[1]) < this.rows.length) this.server.push({ row: Number(m[1]), field: m[2], message: text(p.message) });
      else if (text(p.field) === this.spec.id) whole.push({ message: text(p.message) });
    });
    return whole;
  }
}

/** The input a row field is typed in (pure): {tag, type?, options?} by the field's type. */
export function inputOf(field) {
  const t = text(field && field.type);
  if (t === 'boolean') return { tag: 'input', type: 'checkbox' };
  if (t === 'enum' || (Array.isArray(field && field.options) && field.options.length)) {
    const opts = (Array.isArray(field.options) ? field.options : []).map((o) => (isObj(o) ? { value: text(o.value), label: text(o.label == null ? o.value : o.label) } : { value: text(o), label: text(o) }));
    return { tag: 'select', options: opts };
  }
  if (['number', 'integer', 'money', 'percent', 'decimal'].includes(t)) return { tag: 'input', type: 'number' };
  if (t === 'date') return { tag: 'input', type: 'date' };
  if (t === 'textarea' || t === 'longtext') return { tag: 'textarea' };
  return { tag: 'input', type: 'text' };
}

/** A typed value as the row holds it: a number for a number input (empty stays empty), a boolean for a checkbox, else the text. */
export function typed(field, raw, checked) {
  const k = inputOf(field);
  if (k.type === 'checkbox') return checked === true;
  if (k.type === 'number') { if (raw === '' || raw === null || raw === undefined) return ''; const n = Number(raw); return Number.isFinite(n) ? n : text(raw); }
  return raw == null ? '' : text(raw);
}

/**
 * Draws one `rows` field into a box: a table of rows (the row fields as inputs, Move up, Move down, Remove), Add a row, and the problems at
 * their row. Every change goes to the RowsValue, then o.changed(value) and a redraw.
 * @param {Document} doc
 * @param {Element} box
 * @param {RowsValue} rows
 * @param {{words?: Object, changed?: Function}} [o]
 */
export function paintRows(doc, box, rows, o) {
  const words = Object.assign({}, ROWS_WORDS, (o && o.words) || {}), s = rows.spec;
  const changed = o && typeof o.changed === 'function' ? o.changed : () => {};
  const root = el(doc, 'div', { class: 'rv-rows', 'data-rows': s.id, role: 'group', 'aria-label': s.label });
  box.appendChild(root);
  let shown = [];                                                          // the painter's own problems after a tried send
  const after = () => { changed(rows.value()); redraw(); };
  const valueOf = (ev) => { const t = ev && ev.target; if (!t) return ''; return t.value !== undefined ? t.value : t.getAttribute ? t.getAttribute('value') : ''; };
  const cell = (i, f, value) => {
    const k = inputOf(f), label = text(f.label || f.id) + ' · ' + say(words, 'rowsRow', { n: i + 1 });
    const common = { class: 'dv-input rv-rows-input', 'data-field': f.id, 'aria-label': label, disabled: s.readonly || f.readonly ? true : null };
    let input;
    if (k.tag === 'select') {
      input = el(doc, 'select', Object.assign({}, common, { on: { change: (ev) => { rows.set(i, f.id, valueOf(ev)); after(); } } }),
        [el(doc, 'option', { value: '', text: '' })].concat(k.options.map((op) => el(doc, 'option', { value: op.value, selected: text(value) === op.value ? true : null, text: op.label }))));
    } else if (k.type === 'checkbox') {
      input = el(doc, 'input', Object.assign({}, common, { type: 'checkbox', checked: value === true ? true : null, on: { change: (ev) => { rows.set(i, f.id, typed(f, null, !!(ev && ev.target && ev.target.checked))); after(); } } }));
    } else if (k.tag === 'textarea') {
      input = el(doc, 'textarea', Object.assign({}, common, { value: value == null ? '' : text(value), on: { change: (ev) => { rows.set(i, f.id, typed(f, valueOf(ev))); after(); } } }));
    } else {
      input = el(doc, 'input', Object.assign({}, common, { type: k.type, value: value == null ? '' : text(value), on: { change: (ev) => { rows.set(i, f.id, typed(f, valueOf(ev))); after(); } } }));
    }
    const said = rows.server.filter((p) => p.row === i && p.field === f.id).map((p) => p.message)
      .concat(shown.filter((p) => p.field === `${s.id}[${i}].${f.id}`).map((p) => p.message));
    return el(doc, 'td', { class: 'rv-rows-cell' + (said.length ? ' rv-rows-bad' : ''), 'data-field': f.id }, [input].concat(said.map((t) => el(doc, 'p', { class: 'rv-rows-problem', role: 'alert', text: t }))));
  };
  const redraw = () => {
    root.textContent = '';
    const head = el(doc, 'thead', {}, [el(doc, 'tr', {}, s.fields.map((f) => el(doc, 'th', { scope: 'col', text: text(f.label || f.id) })).concat([el(doc, 'th', { scope: 'col', text: '' })]))]);
    const bodyRows = rows.rows.map((r, i) => el(doc, 'tr', { class: 'rv-rows-row', 'data-row': String(i), 'data-key': s.key && r.values[s.key] != null ? text(r.values[s.key]) : null },
      s.fields.map((f) => cell(i, f, r.values[f.id])).concat([el(doc, 'td', { class: 'rv-rows-moves' }, s.readonly ? [] : [
        el(doc, 'button', { type: 'button', class: 'dv-btn rv-rows-up', 'aria-label': say(words, 'rowsUp', { n: i + 1 }), text: '\u2191', disabled: i === 0 ? true : null, on: { click: () => { if (rows.move(i, -1)) after(); } } }),
        el(doc, 'button', { type: 'button', class: 'dv-btn rv-rows-down', 'aria-label': say(words, 'rowsDown', { n: i + 1 }), text: '\u2193', disabled: i === rows.rows.length - 1 ? true : null, on: { click: () => { if (rows.move(i, 1)) after(); } } }),
        el(doc, 'button', { type: 'button', class: 'dv-btn rv-rows-remove', 'aria-label': say(words, 'rowsRemove', { n: i + 1 }), text: '\u00d7', on: { click: () => { if (rows.remove(i)) after(); } } })
      ])])));
    root.appendChild(rows.rows.length ? el(doc, 'table', { class: 'dv-table rv-rows-table' }, [head, el(doc, 'tbody', {}, bodyRows)]) : el(doc, 'p', { class: 'rv-rows-none dv-muted', text: say(words, 'rowsNone') }));
    if (!s.readonly) root.appendChild(el(doc, 'button', { type: 'button', class: 'dv-btn rv-rows-add', text: say(words, 'rowsAdd'), disabled: rows.rows.length >= s.max ? true : null, on: { click: () => { if (rows.add()) after(); } } }));
    const whole = shown.filter((p) => p.field === s.id).map((p) => p.message);
    if (whole.length) root.appendChild(el(doc, 'div', { class: 'rv-rows-notes', role: 'alert' }, whole.map((t) => el(doc, 'p', { text: t }))));
    attr(doc, root, 'data-count', String(rows.rows.length));
  };
  redraw();
  return {
    root, redraw,
    /** the painter's own problems shown (a tried send); answers them */
    check() { shown = rows.problems(); redraw(); return shown.slice(); },
    /** the server's answer shown at the rows; answers the problems of the field as a whole */
    answered(answer) { const whole = rows.answered(answer); shown = whole.map((p) => ({ field: s.id, message: p.message })); redraw(); return whole; },
    dispose() { root.remove(); }
  };
}
