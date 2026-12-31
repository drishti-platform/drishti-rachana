// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Many rows, one change (app_bulk.js, SPEC 2.21.6): a bulk panel's facts, the held cell changes and their ceiling, one save through the host
// with the problems at their cells, the Save bar on a small document, and a selection (`each:`) made into records. Synthetic data only.
import test from 'node:test';
import assert from 'node:assert/strict';
import { bulkOf, BulkEdits, cellProblems, eachOf, eachInputs, eachRecords, eachGate, recordValue, paintSaveBar, BULK_CEILING } from '../../src/app_bulk.js';
import { fakeDocument } from './fake_dom.mjs';

const LIMITS = { id: 'limits', kind: 'grid', data: { dataset: 'limits', rowKey: 'LIMIT_ID' },
  form: { edit: 'cells', bulk: 'limits.update-many', bulkMax: 3, fields: [{ id: 'LIMIT', label: 'Limit' }, { id: 'LIMIT_ID', readonly: true }] } };

test('a bulk panel\'s facts: the contract, its max, the row key and the fields the reader may change', () => {
  assert.deepEqual(bulkOf(LIMITS), { panel: 'limits', action: 'limits.update-many', max: 3, key: 'LIMIT_ID', fields: ['LIMIT'] });
  assert.equal(bulkOf(Object.assign({}, LIMITS, { form: Object.assign({}, LIMITS.form, { edit: 'beside' }) })), null, 'only edit: cells');
  assert.equal(bulkOf(Object.assign({}, LIMITS, { kind: 'form' })), null);
  assert.equal(bulkOf(Object.assign({}, LIMITS, { form: Object.assign({}, LIMITS.form, { bulkMax: 9000 }) })).max, BULK_CEILING);
});

test('cell changes are held per row, merged, never above max, and a save sends them once', async () => {
  const b = new BulkEdits(bulkOf(LIMITS));
  assert.deepEqual(b.change('L1', { LIMIT: 10 }, 4), { ok: true });
  assert.deepEqual(b.change('L1', { LIMIT: 12 }), { ok: true });
  assert.equal(b.change('L2', { LIMIT_ID: 'x' }).ok, false, 'a read-only field is not the reader\'s');
  b.change('L2', { LIMIT: 5 }); b.change('L3', { LIMIT: 6 });
  const full = b.change('L4', { LIMIT: 7 });
  assert.equal(full.ok, false); assert.match(full.why, /At most 3 rows/);
  assert.equal(b.count(), 3);
  assert.deepEqual(b.records()[0], { key: 'L1', values: { LIMIT: 12 }, version: 4 });
  assert.deepEqual(b.shown('L1', 'LIMIT', 1), { value: 12, changed: true });
  assert.deepEqual(b.shown('L9', 'LIMIT', 1), { value: 1, changed: false });
  const sent = [];
  const ans = await b.save(async (req) => { sent.push(req); return { outcome: 'refused', problems: [{ field: 'records[1].LIMIT', message: 'Above the desk ceiling' }, { message: 'Two rows were stale' }] }; });
  assert.equal(sent.length, 1); assert.equal(sent[0].action, 'limits.update-many'); assert.equal(sent[0].records.length, 3);
  assert.equal(ans.outcome, 'refused');
  assert.deepEqual(b.problems, [{ key: 'L2', field: 'LIMIT', message: 'Above the desk ceiling' }, { key: null, field: null, message: 'Two rows were stale' }]);
  assert.equal(b.count(), 3, 'a refused save keeps every change');
  b.change('L2', { LIMIT: 4 });
  assert.equal(b.problems.filter((p) => p.key === 'L2').length, 0, 'a cell typed again loses its problem');
  assert.equal((await b.save(async () => ({ outcome: 'cancelled' }))).outcome, 'cancelled');
  assert.equal(b.count(), 3, 'the person said no: nothing is lost');
  assert.equal((await b.save(async () => ({ outcome: 'sent', problems: [] }))).outcome, 'sent');
  assert.equal(b.count(), 0);
  b.change('L1', { LIMIT: 1 });
  assert.equal((await b.save(null)).outcome, 'refused', 'no host: refused in words');
  assert.equal(b.count(), 1);
});

test('problems name records[i].<field> or records[i].values.<field>; anything else belongs to the save', () => {
  const recs = [{ key: 'A' }, { key: 'B' }];
  assert.deepEqual(cellProblems({ problems: [{ field: 'records[1].values.LIMIT', message: 'x' }, { field: 'records[7].LIMIT', message: 'y' }, { field: 'name', message: 'z' }] }, recs),
    [{ key: 'B', field: 'LIMIT', message: 'x' }, { key: null, field: null, message: 'y' }, { key: null, field: null, message: 'z' }]);
});

test('the Save bar: hidden while nothing is held, then the count, Save and Discard', async () => {
  const doc = fakeDocument(), box = doc.createElement('div');
  const b = new BulkEdits(bulkOf(LIMITS));
  const clicks = [];
  const bar = paintSaveBar(doc, box, b, { save: () => clicks.push('save'), discard: () => clicks.push('discard') });
  assert.ok(bar.root.hasAttribute('hidden'));
  b.change('L1', { LIMIT: 3 }); b.change('L2', { LIMIT: 4 }); bar.redraw();
  assert.ok(!bar.root.hasAttribute('hidden'));
  assert.equal(bar.root.find('class', 'rv-bulk-count').textContent, '2 row(s) changed');
  bar.root.find('class', 'dv-btn dv-btn-primary rv-bulk-save').click();
  bar.root.find('class', 'dv-btn rv-bulk-discard').click();
  assert.deepEqual(clicks, ['save', 'discard']);
  b.problems = [{ key: 'L1', field: 'LIMIT', message: 'x' }, { key: null, field: null, message: 'Stale' }]; bar.redraw();
  assert.match(bar.root.find('class', 'rv-bulk-notes').textContent, /1 problem\(s\), shown at their cells.*Stale/);
});

test('a selection becomes records: @.<field> read over each selected row, other expressions through the host', () => {
  const effect = { do: 'host', action: 'access.set-roles-many', with: { changes: { each: 'queue', record: { user: '@.USER', roles: '@.PROPOSED_ROLES' } }, note: 'x' }, contract: { mode: 'write' } };
  assert.deepEqual(eachInputs(effect), ['changes']);
  assert.equal(eachOf({ each: 'q', record: {}, extra: 1 }), null);
  const spec = eachOf(effect.with.changes);
  const rows = [{ USER: 'ana', PROPOSED_ROLES: ['risk'] }, { USER: 'ben' }];
  assert.deepEqual(eachRecords(spec, rows), [{ user: 'ana', roles: ['risk'] }, { user: 'ben', roles: null }]);
  assert.throws(() => recordValue('upper(@.USER)', rows[0]), /cannot be read/);
  assert.equal(recordValue('upper(@.USER)', rows[0], (e, r) => r.USER.toUpperCase()), 'ANA');
  assert.match(eachGate(0, 5), /Select one or more/);
  assert.match(eachGate(6, 5), /At most 5 rows at a time: 6/);
  assert.equal(eachGate(2, 5), null);
});
