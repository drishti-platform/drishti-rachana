// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The Arrow page keeps every protocol fact of PROTOCOL 3.2 and 5.2: <name>$reason, rachana.at, rachana.historical, rachana.notices.
// Run: node --test js/packages/rachana/test/
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';
import { dirname, resolve } from 'node:path';
import { data } from './elements_pack.mjs';

const arrowPage = data.rdpArrowPage;      // the page of an Arrow answer is Elements': Rachana keeps the test that it keeps every protocol fact

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '../../../..');
const A = createRequire(import.meta.url)(resolve(ROOT, 'js/vendor/apache-arrow/21.1.0/Arrow.es2015.min.js'));

function bytes(extra) {
  const reason = new A.Dictionary(new A.Utf8(), new A.Int32());
  const fields = [new A.Field('id', new A.Utf8(), true, new Map()), new A.Field('secret', new A.Utf8(), true, new Map()),
    new A.Field('secret$masked', new A.Bool(), true, new Map([['rachana.masked', 'secret']])),
    new A.Field('secret$reason', reason, true, new Map([['rachana.reason', 'secret']]))];
  const vecs = [A.vectorFromArray(['T0', 'T1', 'T2'], new A.Utf8()), A.vectorFromArray(['a', null, null], new A.Utf8()),
    A.vectorFromArray([false, true, true], new A.Bool()), A.vectorFromArray([null, 'desk', null], reason)];
  const schema = new A.Schema(fields, new Map([['rachana.table', 'sales'], ['rachana.epoch', 'e1'], ['rachana.seq', '5'], ...extra]));
  const t = new A.Table(schema, new A.RecordBatch(schema, A.makeData({ type: new A.Struct(fields), length: 3, children: vecs.map((v) => v.data[0]) })));
  return A.tableToIPC(t, 'stream');
}

test('Arrow page keeps the mask reason, version.at, historical and notices', () => {
  const notices = JSON.stringify([{ id: 'scope', text: 'Only your desks.', tone: 'ok' }]);
  const p = arrowPage(A, bytes([['rachana.at', 'p-77'], ['rachana.historical', 'true'], ['rachana.notices', notices]]));
  assert.deepEqual(p.columns, ['id', 'secret']);
  assert.equal(p.values[0][1], 'a');
  assert.deepEqual(p.values[1][1], { $masked: true, reason: 'desk' });
  assert.deepEqual(p.values[2][1], { $masked: true });
  assert.deepEqual(p.version, { epoch: 'e1', seq: 5, at: 'p-77' });
  assert.equal(p.historical, true);
  assert.deepEqual(p.notices, [{ id: 'scope', text: 'Only your desks.', tone: 'ok' }]);
});

test('Arrow page without the additions has none of them', () => {
  const p = arrowPage(A, bytes([]));
  assert.equal(p.historical, undefined); assert.equal(p.notices, undefined); assert.equal(p.version.at, undefined);
});
