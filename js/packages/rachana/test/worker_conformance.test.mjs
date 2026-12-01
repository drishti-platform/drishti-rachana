// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// R4 conformance: a Sutra bound in a Worker (screen_host.js behind view_worker.js, a real worker_threads Worker) and the same Sutra bound on the
// main thread (screen.js) give the same ViewModel, through load, controls, state, form checks, as-of and a missing table: the worker moves where
// the work runs, never what it answers. The data host is a StaticHost behind a local HTTP server (the runtime bundle evaluates the queries).
// Run: node --test js/packages/rachana/test/   (the bundle: the reactor, or python3 tools/js/build_js.py)
import { test, after } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { createServer } from 'node:http';
import { Worker } from 'node:worker_threads';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { dirname, resolve } from 'node:path';
import { StaticHost, parseCsv, loadRuntime, Screen, WorkerLink } from '../src/index.js';
import { PACK, tables, data } from './elements_pack.mjs';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '../../../..');
const RUNTIME = pathToFileURL(resolve(ROOT, 'js/packages/rachana/dist/rachana.runtime.js')).href;
const FORMATS = [readFileSync(resolve(ROOT, 'spec/1/formats.yaml'), 'utf8')];
const rt = await loadRuntime(RUNTIME, FORMATS, 'core');

const rows = parseCsv('region,desk,revenue,note\nNorth,A,100,x\nSouth,B,25.5,\nEast,C,9,"a, b"\nWest,D,1000,Y\n');
const host = new StaticHost({ sales: rows }, { sales: ['region', 'desk'] }, rt);
const queries = [];
const server = createServer((req, res) => {
  let body = '';
  req.on('data', (c) => { body += c; });
  req.on('end', () => {
    let path = req.url.replace(/^\/rdp/, '');
    let seenAsOf = false;
    if (req.method === 'GET' && path.includes('/rows')) {                            // the plain read (PROTOCOL 4) is a query like any other here
      const g = new URLSearchParams(path.split('?')[1] || ''), q = {};
      for (const k of ['limit', 'offset']) if (g.has(k)) q[k] = Number(g.get(k));
      for (const k of ['cursor', 'asOf']) if (g.has(k)) q[k] = g.get(k);
      queries.push(JSON.parse(JSON.stringify(q)));
      if (q.asOf) { seenAsOf = true; path = path.replace(/asOf=[^&]*&?/, '').replace(/[?&]$/, ''); }      // the test host holds one state: it answers a read of the past with it, saying so
    }
    if (req.method === 'POST' && path.endsWith('/query')) {
      const q = JSON.parse(body || '{}');
      queries.push(JSON.parse(JSON.stringify(q)));
      if (q.asOf) { seenAsOf = true; delete q.asOf; body = JSON.stringify(q); }       // the test host holds one state: it answers a read of the past with it, saying so
    }
    const r = host.handle(req.method, path, body);
    if (seenAsOf && r.doc) r.doc.historical = true;
    if (req.method === 'GET' && /^\/tables\/sales$/.test(path) && r.doc.can) r.doc.can = r.doc.can.concat('asof');      // the test host says it reads the past (PROTOCOL 6.4: a reader asks for it only then)
    res.writeHead(r.status, { 'Content-Type': 'application/json' });
    res.end(JSON.stringify(r.doc));
  });
});
await new Promise((ok) => server.listen(0, '127.0.0.1', ok));
const origin = `http://127.0.0.1:${server.address().port}`;
const clientOptions = { base: `${origin}/rdp`, origin, form: 'json' };
after(() => { server.closeAllConnections(); server.close(); });

const SUTRA = `rachana: 1.2
sutra: worker-parity
version: 1
title: { id: "'Parity'" }
data:
  sales: { table: sales, key: [region, desk] }
state:
  picked: { type: text, default: North }
panels:
  - { id: total, kind: metric, label: Revenue, value: "sum($.sales, 'revenue')" }
  - { id: picked, kind: metric, label: Picked, value: "state.picked" }
  - { id: list, kind: table, rows: "$.sales", columns: [ { label: Region, bind: region }, { label: Revenue, bind: revenue } ] }
  - { id: by-region, kind: hbar, title: Revenue, rows: "group($.sales, 'region', 'revenue')", label: label, value: value }
`;

/** A screen in a real Worker, over worker_threads. */
function workerLink() {
  const worker = new Worker(new URL('../src/view_worker.js', import.meta.url), { type: 'module' });
  const link = new WorkerLink({ post: (m) => worker.postMessage(m), listen: (fn) => worker.on('message', fn), stop: () => worker.terminate() });
  worker.on('error', (e) => link.fail(e.message));
  return link;
}

const direct = (extra, client) => new Screen(rt, Object.assign({ sutra: SUTRA, today: '2026-01-15', client: tables(Object.assign({}, clientOptions, client)) }, extra));
const remote = async (extra, client) => {
  const link = workerLink();
  const screen = await link.open({ runtime: RUNTIME, formats: FORMATS, opts: Object.assign({ sutra: SUTRA, today: '2026-01-15' }, extra), client: Object.assign({}, clientOptions, client), elements: PACK });
  return { link, screen };
};

test('the worker answers what the main thread answers: load, view, state, controls, a form check', async () => {
  const a = direct(), { link, screen: b } = await remote();
  try {
    await a.load(); await b.load();
    assert.deepEqual(await b.view(), a.view(), 'the first ViewModel');
    assert.equal(b.historical, false);
    assert.deepEqual(await b.setState({ picked: 'West' }), await a.setState({ picked: 'West' }), 'a state write');
    assert.deepEqual(await b.controls({}), await a.controls({}), 'controls');
    assert.deepEqual(await b.check('nope', {}).catch((e) => e.message), await Promise.resolve().then(() => a.check('nope', {})).catch((e) => e.message), 'a check of a form the Sutra lacks');
    const vm = await b.view();
    assert.ok(JSON.stringify(vm).includes('1134.5'), 'the sum is in the view: ' + JSON.stringify(vm).slice(0, 200));
  } finally { a.close(); b.close(); }
});

test('the worker reads the same rows: the queries it sends are the main thread\'s', async () => {
  queries.length = 0;
  const a = direct(); await a.load(); const main = JSON.stringify(queries); a.close();
  queries.length = 0;
  const { screen: b } = await remote(); await b.load(); const worker = JSON.stringify(queries); b.close();
  assert.equal(worker, main);
  assert.ok(main.length > 2, 'a query was sent');
});

test('as-of: both carry it in every query, both are historical when the host says so, and neither follows', async () => {
  queries.length = 0;
  const a = direct({}, { asOf: '2026-01-10T00:00:00Z' }); await a.load(); assert.equal(a.historical, true); a.close();
  const { screen: b } = await remote({}, { asOf: '2026-01-10T00:00:00Z' }); await b.load();
  assert.equal(b.historical, true, 'the worker screen reports the read as historical');
  assert.ok(queries.length >= 2 && queries.every((q) => q.asOf === '2026-01-10T00:00:00Z'), JSON.stringify(queries));
  const errors = [];
  b.live(() => {}, (e) => errors.push(e));
  b.close();
  const c = tables(Object.assign({}, clientOptions, { asOf: 'p7' }));
  let refused = null;
  c.source('sales').subscribe((m) => { if (m.type === 'error') refused = m.error; });
  await new Promise((ok) => setTimeout(ok, 20));
  assert.ok(refused instanceof data.RdpError && refused.code === 'rdp.asof.live', 'a live subscription with asOf is refused by name');
  await assert.rejects(c.write('sales', { key: {}, set: {} }), (e) => e.code === 'rdp.write.forbidden');
});

test('a Sutra\'s own problem is the same error through the worker', async () => {
  const bad = 'rachana: 1.2\nsutra: bad\nversion: 1\npanels:\n  - { id: x, kind: nonesuch }\n';
  let main = null, via = null;
  try { direct({ sutra: bad }); } catch (e) { main = e; }
  const link = workerLink();
  try { await link.open({ runtime: RUNTIME, formats: FORMATS, opts: { sutra: bad }, client: clientOptions, elements: PACK }); } catch (e) { via = e; } finally { link.terminate(); }
  assert.ok(main && via, 'both refuse');
  assert.equal(via.message, main.message);
  assert.equal(via.code, main.code);
  assert.ok(!via.workerFailed, 'a refusal is not a worker failure: no fallback hides it');
});

test('a worker that dies is a worker failure (the view then binds on the main thread)', async () => {
  const link = workerLink();
  const open = link.open({ runtime: 'file:///no/such/runtime.js', formats: FORMATS, opts: { sutra: SUTRA }, client: clientOptions, elements: PACK });
  link.fail('gone');
  await assert.rejects(open, (e) => e.workerFailed === true);
  await assert.rejects(link.call({ op: 'view', sid: 's1' }), (e) => e.workerFailed === true);
  link.terminate();
});
