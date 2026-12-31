// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Line items in a form (app_rows.js, SPEC 2.21.7): the field's facts, adding, removing and reordering rows within min and max, the value with
// only the declared fields, what the painter checks, the server's problems at their row, and the drawing on a small document. Synthetic data.
import test from 'node:test';
import assert from 'node:assert/strict';
import { rowsOf, RowsValue, paintRows, inputOf, typed, ROWS_CEILING } from '../../src/app_rows.js';
import { fakeDocument } from './fake_dom.mjs';

const LINES = { id: 'lines', label: 'Lines', type: 'rows', rows: { min: 1, max: 3, key: 'line_id', fields: [
  { id: 'line_id', type: 'text' }, { id: 'account', label: 'Account', type: 'enum', options: ['cash', 'fees'], required: true },
  { id: 'amount', label: 'Amount', type: 'money' }, { id: 'secret', type: 'password' }] } };

test('a rows field\'s facts: its row fields (none of the types a row does not take), min, max and key', () => {
  const s = rowsOf(LINES);
  assert.deepEqual(s.fields.map((f) => f.id), ['line_id', 'account', 'amount']);
  assert.deepEqual([s.min, s.max, s.key], [1, 3, 'line_id']);
  assert.equal(rowsOf({ id: 'x', type: 'text' }), null);
  assert.equal(rowsOf({ id: 'x', type: 'rows', rows: { fields: [{ id: 'a' }], max: 999 } }).max, ROWS_CEILING);
  assert.equal(rowsOf({ id: 'x', type: 'rows', required: true, rows: { fields: [{ id: 'a' }] } }).min, 1, 'required is min 1');
});

test('rows are added, moved and removed within max; the value keeps only the declared fields', () => {
  const v = new RowsValue(rowsOf(LINES), [{ line_id: 'a', account: 'cash', amount: 5, stray: 'never' }]);
  assert.deepEqual(v.value(), [{ line_id: 'a', account: 'cash', amount: 5 }]);
  assert.ok(v.add()); assert.ok(v.add()); assert.equal(v.add(), false, 'at max');
  v.set(1, 'line_id', 'b'); v.set(1, 'account', 'fees'); v.set(2, 'line_id', 'c');
  assert.equal(v.set(1, 'secret', 'x'), false, 'a field the row does not declare');
  assert.ok(v.move(2, -1));
  assert.deepEqual(v.value().map((r) => r.line_id), ['a', 'c', 'b']);
  assert.equal(v.move(0, -1), false);
  assert.deepEqual(v.problems(), [{ field: 'lines[1].account', message: 'Account is needed' }]);
  v.remove(0); v.remove(0); v.remove(0);
  assert.deepEqual(v.problems(), [{ field: 'lines', message: 'At least 1 row(s)' }]);
});

test('the server\'s problems land at their row; a problem of the whole field is answered back', () => {
  const v = new RowsValue(rowsOf(LINES), [{ line_id: 'a', account: 'cash' }, { line_id: 'b', account: 'fees' }]);
  const whole = v.answered({ problems: [{ field: 'lines[1].amount', message: 'An amount is needed' }, { field: 'lines', message: 'The sum must be 0' }, { field: 'other', message: 'x' }] });
  assert.deepEqual(v.server, [{ row: 1, field: 'amount', message: 'An amount is needed' }]);
  assert.deepEqual(whole, [{ message: 'The sum must be 0' }]);
  v.set(1, 'amount', 3);
  assert.deepEqual(v.server, [], 'typing at the cell clears its problem');
});

test('the input a row field is typed in, and the value it gives', () => {
  assert.deepEqual(inputOf({ type: 'boolean' }), { tag: 'input', type: 'checkbox' });
  assert.equal(inputOf({ type: 'enum', options: [{ value: 'a', label: 'A' }] }).options[0].label, 'A');
  assert.equal(inputOf({ type: 'money' }).type, 'number');
  assert.equal(typed({ type: 'money' }, '12.5'), 12.5);
  assert.equal(typed({ type: 'money' }, ''), '');
  assert.equal(typed({ type: 'boolean' }, null, true), true);
});

test('the drawing: a row per record with its inputs, the move buttons, Add a row, and the problems at their cell', () => {
  const doc = fakeDocument(), box = doc.createElement('div');
  const v = new RowsValue(rowsOf(LINES), [{ line_id: 'a', account: 'cash', amount: 5 }]);
  const seen = [];
  const d = paintRows(doc, box, v, { changed: (val) => seen.push(val.length) });
  assert.equal(d.root.getAttribute('data-count'), '1');
  d.root.find('class', 'dv-btn rv-rows-add').click();
  assert.equal(d.root.getAttribute('data-count'), '2');
  const input = d.root.all((n) => n.getAttribute && n.getAttribute('data-field') === 'amount' && n.localName === 'input')[1];
  input.dispatch('change', null, Object.assign(input, { value: '7' }));
  assert.equal(v.value()[1].amount, 7);
  const problems = d.check();
  assert.deepEqual(problems.map((p) => p.field), ['lines[1].account']);
  assert.match(d.root.textContent, /Account is needed/);
  d.root.all((n) => n.getAttribute && n.getAttribute('aria-label') === 'Remove row 2')[0].click();
  assert.deepEqual(seen, [2, 2, 1]);
  assert.equal(d.root.find('class', 'dv-btn rv-rows-add').hasAttribute('disabled'), false);
});
