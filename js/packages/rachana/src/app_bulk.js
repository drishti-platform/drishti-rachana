// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Many rows, one change (SPEC 2.21.6; ViewModel contract 1.13: PanelView.form.bulk, .bulkMax; a `host` effect's `with` value
// {each, record, max}). Two forms, one rule: the painter gathers, the host confirms once, the server decides and answers one FormAnswer.
//   (a) `form.bulk` on a table or grid with `edit: cells`: the Save bar is Drishti Elements' BulkBar (drishti-inputs-more, Elements 5.3). It
//       holds every cell change the reader makes as a record {key, values, version?}, counts the rows, refuses a row above the contract's
//       `max`, raises one `save` with the records, and shows the answer's problems (`records[i].<field>`) at their cells. The page
//       (app_view.js) hands it the cell changes and its save to the host's `bulk` hook; this file holds the pure facts and the mount.
//   (b) `each:` in a `host:` effect's `with`: the selected rows of a `select: multi` panel, each turned into a record by the expressions of
//       `record` over the row (`@`). The action does not run, in words, while the selection is empty or above `max`.

import { rowKeyOf } from './app_drag.js';

const isObj = (v) => v !== null && typeof v === 'object' && !Array.isArray(v);
const text = (v) => (v == null ? '' : String(v));
const own = Object.prototype.hasOwnProperty;

/** The language's ceiling of records in one bulk request (SPEC 2.21.6: an input's `max` above 500 is refused). */
export const BULK_CEILING = 500;
/** The Elements library that holds the Save bar. */
export const BULK_LIBRARY = 'drishti-inputs-more';

/** The words of the bulk glue (a host may pass its own through options.messages). */
export const BULK_WORDS = Object.freeze({
  bulkNoHost: 'This page cannot save many rows at once', bulkHeld: '{n} row(s) changed: not saved yet',
  eachEmpty: 'Select one or more rows first', eachTooMany: 'At most {max} rows at a time: {n} are selected'
});

const say = (words, k, vars) => text((words && words[k]) || BULK_WORDS[k]).replace(/\{(\w+)\}/g, (m, n) => (vars && vars[n] !== undefined ? String(vars[n]) : m));

/**
 * A panel's bulk facts (pure): {panel, action, max, key, fields} for a `table` or `grid` whose form has `edit: cells` and `bulk`; null for any
 * other panel. `max` is the contract's (`bulkMax`), never above BULK_CEILING; `key` the field that names a row (rowKeyOf); `fields` the ids
 * the reader may change.
 * @param {Object} panel a PanelView
 * @param {Object} [vm] the ViewModel (a table's row key from its data entry)
 */
export function bulkOf(panel, vm) {
  if (!isObj(panel) || !['table', 'grid'].includes(panel.kind) || !isObj(panel.form)) return null;
  const f = panel.form;
  if (typeof f.bulk !== 'string' || !f.bulk || f.edit !== 'cells') return null;
  const m = f.bulkMax;
  const max = typeof m === 'number' && Number.isInteger(m) && m >= 1 ? Math.min(m, BULK_CEILING) : BULK_CEILING;
  const key = rowKeyOf(panel, vm);
  const fields = (Array.isArray(f.fields) ? f.fields : []).filter((x) => isObj(x) && !x.readonly && x.id).map((x) => text(x.id));
  return { panel: text(panel.id), action: f.bulk, max, key, fields };
}

/** A FormAnswer's problems as the Save bar takes them (pure): {field path: words}; a problem without a field under ''. */
export function barProblems(answer) {
  const out = {};
  (isObj(answer) && Array.isArray(answer.problems) ? answer.problems : []).filter((p) => isObj(p) && p.message).forEach((p) => {
    const k = text(p.field);
    out[k] = own.call(out, k) && out[k] ? out[k] + '; ' + text(p.message) : text(p.message);
  });
  return out;
}

/**
 * Mounts Elements' BulkBar for one bulk panel. Answers the bar; its `save` goes to o.save(records), whose FormAnswer goes back to it
 * (saved, failed in words, or problems at their cells); `discard` and `change` go to o.changed().
 * @param {Object} lib the loaded drishti-inputs-more library (its BulkBar)
 * @param {Element} at where the bar is drawn
 * @param {Object} spec the panel's bulk facts (bulkOf)
 * @param {{save: function(Object[]): Promise<Object>, changed: function(): void, label?: string}} o
 */
export function mountBulkBar(lib, at, spec, o) {
  if (!lib || typeof lib.BulkBar !== 'function') throw new Error('the Elements Save bar is not loaded');
  const bar = new lib.BulkBar(at, { max: spec.max, label: o.label || spec.panel });
  bar.on('save', async (d) => {
    let ans;
    try { ans = await o.save(Array.isArray(d && d.records) ? d.records : []); } catch (x) { ans = { outcome: 'refused', problems: [{ message: text(x && x.message || x) }] }; }
    if (isObj(ans) && ans.outcome === 'sent') bar.saved();
    else if (isObj(ans) && ans.outcome === 'cancelled') bar.failed('');
    else if (isObj(ans) && Array.isArray(ans.problems) && ans.problems.length) bar.setProblems(barProblems(ans));
    else bar.failed(text(isObj(ans) && (ans.words || ans.message)));
    o.changed();
  });
  bar.on('discard', () => o.changed());
  return bar;
}

/** The words a bulk panel shows while it holds changes (pure). */
export function heldWords(n, words) { return say(words, 'bulkHeld', { n }); }

/**
 * A `with` value that is a selection (SPEC 2.21.6 b): {each, record, max?} with record a mapping of expression texts and max a whole number
 * from 1 (the contract input's own ceiling, written by the compile); null for any other value.
 */
export function eachOf(value) {
  if (!isObj(value) || typeof value.each !== 'string' || !isObj(value.record)) return null;
  if (Object.keys(value).some((k) => k !== 'each' && k !== 'record' && k !== 'max')) return null;
  const max = Number.isInteger(value.max) && value.max >= 1 ? Math.min(value.max, BULK_CEILING) : BULK_CEILING;
  return { each: value.each, record: Object.assign({}, value.record), max };
}

/** The `with` names of an effect whose values are selections. */
export function eachInputs(effect) { return isObj(effect) && isObj(effect.with) ? Object.keys(effect.with).filter((k) => eachOf(effect.with[k])) : []; }

/**
 * One field of a record over a selected row: `@.<field>` is read directly; any other expression goes to the host's evaluate (the page has
 * no evaluator of its own), and without one it cannot be read.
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

/** Why an action whose list sends a selection does not run now (pure): words, or null when it may run. */
export function eachGate(count, max, words) {
  const n = typeof count === 'number' ? count : 0;
  if (n < 1) return say(words, 'eachEmpty');
  if (typeof max === 'number' && max >= 1 && n > max) return say(words, 'eachTooMany', { max, n });
  return null;
}
