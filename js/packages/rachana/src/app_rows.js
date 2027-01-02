// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Line items in a form: the field type `rows` (SPEC 2.21.7; ViewModel contract 1.13: FormField.rows {fields, min, max, key?}). The editor is
// Drishti Elements' Rows (the part `rows` of drishti-inputs-forms, Elements 5.3): a live form over one list of records, with its own controls, checks, keyboard
// and words, adding, removing and reordering within min and max. This file is the glue: the field's facts become the editor's options, the
// value is its records (only the row's declared fields, at most 200), a send is held while the editor's own check finds a problem, and the
// server's FormAnswer problems, which name `<field>[i].<row field>`, go back to it (setProblems). The painter decides nothing: the server
// checks again at the send.

const isObj = (v) => v !== null && typeof v === 'object' && !Array.isArray(v);
const text = (v) => (v == null ? '' : String(v));

/** The Elements library that holds the rows editor. */
export const ROWS_LIBRARY = 'drishti-inputs-forms';
/** The part of that library the editor is in (the kernel's loadPart). */
export const ROWS_PART = 'rows';
/** The most rows a `rows` field holds (SPEC 2.21.7: `max` 1..200). */
export const ROWS_CEILING = 200;
/** The field types a row does not take (SPEC 2.21.7). */
export const NOT_IN_A_ROW = Object.freeze(['rows', 'file', 'password', 'code', 'hidden']);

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

/** The records as a send carries them (pure): only the row's declared fields, at most `max`. */
export function rowsValue(spec, rows) {
  const ids = spec.fields.map((f) => f.id);
  return (Array.isArray(rows) ? rows : []).filter(isObj).slice(0, spec.max).map((r) => Object.fromEntries(ids.filter((k) => Object.prototype.hasOwnProperty.call(r, k)).map((k) => [k, r[k]])));
}

/** The server's problems of one rows field as the editor takes them (pure): {path: words} for `<field>` and `<field>[i].<row field>`. */
export function rowsProblems(spec, problems) {
  const out = {};
  (Array.isArray(problems) ? problems : []).forEach((p) => {
    const f = isObj(p) ? text(p.field) : '';
    if (p && p.message && (f === spec.id || f.startsWith(spec.id + '['))) out[f] = text(p.message);
  });
  return out;
}

/**
 * Mounts Elements' Rows for one rows field. Answers {editor, value(), problems(), answered(problems), dispose()}.
 * @param {Object} lib the loaded part `rows` of drishti-inputs-forms (its Rows)
 * @param {Element} at where the editor is drawn
 * @param {Object} spec the field's facts (rowsOf)
 * @param {Object[]} [given] the field's value as the server gave it
 */
export function mountRows(lib, at, spec, given) {
  if (!lib || typeof lib.Rows !== 'function') throw new Error('the Elements rows editor is not loaded');
  const editor = new lib.Rows(at, { fields: spec.fields, min: spec.min, max: spec.max, rows: rowsValue(spec, given), name: spec.id, label: spec.label, readonly: spec.readonly });
  return {
    editor,
    value() { return rowsValue(spec, editor.getValue()); },
    /** the editor's own check before a send (the server checks again): [{field, message}] */
    problems() {
      const r = editor.validate();
      return r && r.ok === false ? Object.keys(r.errors || {}).map((k) => ({ field: k, message: text(r.errors[k]) })) : [];
    },
    /** the server's answer: its problems of this field at their cells */
    answered(problems) { editor.setProblems(rowsProblems(spec, problems)); },
    dispose() { if (typeof editor.destroy === 'function') editor.destroy(); }
  };
}
