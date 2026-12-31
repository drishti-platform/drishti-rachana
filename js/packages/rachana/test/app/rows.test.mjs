// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The rows field's glue over Elements' Rows (SPEC 2.21.7): the field's facts become the editor's options, the value keeps only the declared
// fields, the editor's own check holds a send, and the server's problems go back to their cells. Node only, with a stand-in editor.

import test from 'node:test';
import assert from 'node:assert/strict';
import { rowsOf, rowsValue, rowsProblems, mountRows, ROWS_CEILING } from '../../src/app_rows.js';
import { fakeDocument } from './fake_dom.mjs';
import { Rows } from './fake_widgets.mjs';

const FIELD = { id: 'lines', label: 'Lines', type: 'rows', required: true,
  rows: { fields: [{ id: 'item', type: 'text', required: true }, { id: 'qty', type: 'number' }, { id: 'pw', type: 'password' }], max: 5 } };

test('a rows field\'s facts: the row fields it may hold, min (required means one), max under the ceiling', () => {
  const r = rowsOf(FIELD);
  assert.deepEqual(r.fields.map((f) => f.id), ['item', 'qty']);
  assert.equal(r.min, 1);
  assert.equal(r.max, 5);
  assert.equal(rowsOf({ id: 'x', type: 'rows', rows: { fields: [], max: 9999 } }).max, ROWS_CEILING);
  assert.equal(rowsOf({ id: 'x', type: 'text' }), null);
});

test('the value keeps only the declared fields, at most max rows; the problems of this field only', () => {
  const r = rowsOf(FIELD);
  assert.deepEqual(rowsValue(r, [{ item: 'a', qty: 2, extra: 1 }]), [{ item: 'a', qty: 2 }]);
  assert.equal(rowsValue(r, Array.from({ length: 9 }, () => ({ item: 'a' }))).length, 5);
  assert.deepEqual(rowsProblems(r, [{ field: 'lines[1].qty', message: 'too many' }, { field: 'other', message: 'x' }, { field: 'lines', message: 'none' }]),
    { 'lines[1].qty': 'too many', lines: 'none' });
});

test('the editor is mounted with the facts and the server\'s value; its check holds a send; the answer reaches its cells', () => {
  const at = fakeDocument().createElement('div');
  const m = mountRows({ Rows }, at, rowsOf(FIELD), [{ item: 'pen', qty: 1, pw: 'never' }]);
  assert.equal(at.widget.o.name, 'lines');
  assert.equal(at.widget.o.min, 1);
  assert.deepEqual(at.widget.o.rows, [{ item: 'pen', qty: 1 }]);
  assert.deepEqual(m.value(), [{ item: 'pen', qty: 1 }]);
  assert.deepEqual(m.problems(), []);
  m.editor.errors = { 'lines[0].item': 'Item is needed' };
  assert.deepEqual(m.problems(), [{ field: 'lines[0].item', message: 'Item is needed' }]);
  m.answered([{ field: 'lines[0].qty', message: 'out of stock' }]);
  assert.deepEqual(m.editor.problems, { 'lines[0].qty': 'out of stock' });
  assert.throws(() => mountRows({}, at, rowsOf(FIELD)), /not loaded/);
});
