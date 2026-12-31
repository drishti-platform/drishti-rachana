// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Many rows, one change (SPEC 2.21.6): a bulk panel's facts, the Save bar glue over Elements' BulkBar, and `each:` selections with max.

import test from 'node:test';
import assert from 'node:assert/strict';
import { bulkOf, barProblems, mountBulkBar, eachOf, eachInputs, eachRecords, eachGate, recordValue, BULK_CEILING } from '../../src/app_bulk.js';
import { fakeDocument } from './fake_dom.mjs';
import { BulkBar } from './fake_widgets.mjs';

const GRID = { id: 'prices', kind: 'grid', data: { dataset: 'prices' }, form: { edit: 'cells', bulk: 'prices.save', bulkMax: 2, fields: [{ id: 'ID', readonly: true }, { id: 'PRICE' }] } };

test('a bulk panel\'s facts: the contract, max under the ceiling, the row key from the data entry, the fields the reader may change', () => {
  const vm = { datasets: { prices: { key: ['ID'] } } };
  assert.deepEqual(bulkOf(GRID, vm), { panel: 'prices', action: 'prices.save', max: 2, key: 'ID', fields: ['PRICE'] });
  assert.equal(bulkOf(GRID).key, null);
  assert.equal(bulkOf(Object.assign({}, GRID, { form: Object.assign({}, GRID.form, { bulkMax: 9999 }) }), vm).max, BULK_CEILING);
  assert.equal(bulkOf(Object.assign({}, GRID, { form: { edit: 'rows', bulk: 'x.y' } })), null);
});

test('the Save bar: one save with the records, then saved, cancelled, refused in words or problems at their cells', async () => {
  const at = fakeDocument().createElement('div');
  const answers = [{ outcome: 'refused', problems: [{ field: 'records[0].PRICE', message: 'below zero' }] }, { outcome: 'cancelled' }, { outcome: 'refused', words: 'no' }, { outcome: 'sent' }];
  const sent = [];
  let changed = 0;
  const bar = mountBulkBar({ BulkBar }, at, bulkOf(GRID, { datasets: { prices: { key: ['ID'] } } }), { save: async (r) => { sent.push(r); return answers.shift(); }, changed: () => { changed++; } });
  assert.equal(bar.o.max, 2);
  bar.change('a', 'PRICE', -1);
  await bar.save();
  assert.deepEqual(sent[0], [{ key: 'a', values: { PRICE: -1 } }]);
  assert.equal(bar.state, 'problems');
  assert.deepEqual(bar.problems, { 'records[0].PRICE': 'below zero' });
  await bar.save();
  assert.equal(bar.state, 'failed');
  await bar.save();
  assert.equal(bar.words, 'no');
  await bar.save();
  assert.equal(bar.state, 'saved');
  assert.equal(changed, 4);
  assert.deepEqual(barProblems({ problems: [{ message: 'whole' }, { field: 'records[1].X', message: 'a' }, { field: 'records[1].X', message: 'b' }] }), { '': 'whole', 'records[1].X': 'a; b' });
  assert.throws(() => mountBulkBar({}, at, bulkOf(GRID), {}), /not loaded/);
});

test('each: {each, record, max} is a selection (the compile writes max); any other key is not; max is honoured', () => {
  assert.deepEqual(eachOf({ each: 'people', record: { user: '@.ID' }, max: 50 }), { each: 'people', record: { user: '@.ID' }, max: 50 });
  assert.equal(eachOf({ each: 'people', record: { user: '@.ID' } }).max, BULK_CEILING);
  assert.equal(eachOf({ each: 'people', record: {}, extra: 1 }), null);
  assert.deepEqual(eachInputs({ with: { users: { each: 'p', record: { u: '@.ID' }, max: 3 }, reason: 'x' } }), ['users']);
  assert.equal(eachGate(0, 3), 'Select one or more rows first');
  assert.equal(eachGate(4, 3), 'At most 3 rows at a time: 4 are selected');
  assert.equal(eachGate(3, 3), null);
});

test('records over the selected rows: @.field read directly; any other expression through the host\'s evaluate, or refused', () => {
  const spec = eachOf({ each: 'p', record: { user: '@.ID', label: 'upper(@.NAME)' }, max: 5 });
  assert.deepEqual(eachRecords(spec, [{ ID: 'u1', NAME: 'ana' }], (e, r) => r.NAME.toUpperCase()), [{ user: 'u1', label: 'ANA' }]);
  assert.throws(() => recordValue('upper(@.NAME)', {}), /cannot be read/);
});
