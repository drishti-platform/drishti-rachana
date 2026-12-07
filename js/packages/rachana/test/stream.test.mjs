// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Framed streaming (spec/1/STREAMING.md) through the bundle: the JavaScript runtime runs Core's StreamAssembler, so its answers are the JVM's.
// A good stream in both carriers, a refused panel mended, the time limits with an injected clock, and the end-of-stream equality.
// Run: node --test js/packages/rachana/test/   (the bundle: the reactor, or python3 tools/js/build_js.py)
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { dirname, resolve } from 'node:path';
import { StreamAssembler, sameView, loadRuntime } from '../src/index.js';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '../../../..');
const rt = await loadRuntime(pathToFileURL(resolve(ROOT, 'js/packages/rachana/dist/rachana.runtime.js')).href,
  [readFileSync(resolve(ROOT, 'spec/1/formats.yaml'), 'utf8')], 'core');

const HEAD = { rachana: '1.5', sutra: 'orders-screen', version: 1, data: { orders: { rows: [{ id: 'A-1', qty: 5 }, { id: 'A-2', qty: 7 }] } } };
const ORDERS = { id: 'orders', kind: 'grid', rows: '$.orders', 'row-model': 'client', columns: [{ label: 'Order', bind: '@.id' }] };
const TOTAL = { id: 'total', kind: 'metric', title: 'Orders', value: 'count($.orders)' };
const names = (s) => s.ops.map((o) => o.op);

function stream(extra) {
  let now = 0;
  const s = new StreamAssembler(rt, Object.assign({ clock: () => now }, extra));
  s.at = (t) => { now = t; return s; };
  return s;
}

test('tool calls draw the plan and each panel, and the end equals the whole', () => {
  const s = stream();
  const b = s.begin(HEAD, [{ id: 'orders', title: 'Orders', kind: 'grid' }, { id: 'total', kind: 'metric' }]);
  assert.deepEqual(names(b), ['paint', 'skeleton']);
  assert.equal(b.ops[1].panels[0].height, 420);
  const p1 = s.at(100).panel(ORDERS);
  assert.deepEqual(names(p1), ['panel-add']);
  assert.ok(p1.ops[0].datasets.orders, 'the grid brings its dataset');
  assert.equal(p1.ops[0].panel.data.rowModel, 'client');
  s.at(200).panel(TOTAL);
  const e = s.at(300).end();
  assert.deepEqual(names(e), ['done']);
  assert.equal(e.matched, true);
  const v = s.view();
  assert.equal(sameView(v.streamed, v.viewModel), true);
  assert.equal(v.state, 'done');
  s.close();
});

test('the documents carrier gives the same ops as the tool calls', () => {
  const tools = stream();
  const ops = [].concat(tools.begin(HEAD).ops, tools.panel(ORDERS).ops, tools.panel(TOTAL).ops, tools.end().ops);
  const docs = stream();
  const text = 'rachana: "1.5"\nsutra: orders-screen\nversion: 1\ndata:\n  orders: { rows: [ { id: A-1, qty: 5 }, { id: A-2, qty: 7 } ] }\n---\n'
    + 'id: orders\nkind: grid\nrows: $.orders\nrow-model: client\ncolumns: [ { label: Order, bind: "@.id" } ]\n---\n'
    + 'id: total\nkind: metric\ntitle: Orders\nvalue: "count($.orders)"\n';
  const got = [].concat(docs.feed(text).ops, docs.finish().ops);
  assert.deepEqual(got, ops);
});

test('a refused panel says why, and sending it again mends it', () => {
  const s = stream();
  s.begin(HEAD);
  const bad = s.at(10).panel({ id: 'orders', kind: 'gridd', rows: '$.orders' });
  assert.equal(bad.accepted, false);
  assert.equal(bad.problems[0].code, 'RCH-2021');
  assert.equal(bad.problems[0].place, 'orders');
  const ok = s.at(20).panel(ORDERS);
  assert.equal(ok.accepted, true);
  assert.equal(s.at(30).end().matched, true);
});

test('quiet for too long ends the stream with an error and done', () => {
  const s = stream();
  s.begin(HEAD, [{ id: 'orders' }]);
  assert.equal(s.at(29000).tick().accepted, true);
  const t = s.at(31000).tick();
  assert.deepEqual(names(t), ['error', 'done']);
  assert.equal(t.problems[0].code, 'RCH-5043');
  assert.equal(t.state, 'failed');
});

test('the layout of the head is painted again at the end, and the streamed view then equals the whole', () => {
  const s = stream();
  s.begin({ rachana: '1.5', sutra: 'layout-screen', version: 1, layout: { areas: ['header header', 'trades detail'], columns: [7, 5] } });
  s.at(1).panel({ id: 'summary', kind: 'kv', area: 'header', columns: [{ label: 'Book', bind: '$.BOOK' }] });
  s.at(2).panel({ id: 'trades', kind: 'table', area: 'trades', rows: '$.TRADES', columns: [{ label: 'Id', bind: '@.ID' }] });
  const e = s.at(3).end();
  assert.equal(e.matched, false);
  assert.deepEqual(names(e), ['paint', 'done']);
  const v = s.view();
  assert.equal(sameView(v.streamed, v.viewModel), true);
});

test('a head with panels is not a head; a stream that was never opened is an error', () => {
  const s = stream();
  const b = s.begin(Object.assign({ panels: [ORDERS] }, HEAD));
  assert.equal(b.problems[0].code, 'RCH-5045');
  assert.match(JSON.parse(rt.stream('panel', JSON.stringify({ id: 999, panel: ORDERS }))).error.message, /no open stream/);
});

test('a host\'s rules refuse a panel before it is drawn, and a closed stream is freed', () => {
  const count = () => JSON.parse(rt.stream('count', '{}')).open;
  const before = count();
  const s = stream();
  assert.equal(count(), before + 1);
  s.begin(HEAD);
  const p = s.at(1).panel(TOTAL, [{ code: 'RGK-135', severity: 'error', message: 'a hand-written link' }]);
  assert.equal(p.accepted, false);
  assert.deepEqual(p.ops, []);
  assert.equal(p.problems[0].place, 'total');
  assert.equal(s.at(2).panel(TOTAL).accepted, true);
  const e = s.at(3).end([{ code: 'RGK-110', severity: 'error', message: 'an address' }]);
  assert.equal(e.state, 'failed');
  assert.deepEqual(names(e), ['error', 'done']);
  s.close();
  assert.equal(count(), before);
});
