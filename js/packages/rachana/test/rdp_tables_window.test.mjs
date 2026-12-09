// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Windowed subscriptions of a live table from JavaScript (PROTOCOL 16), through Elements' rdpSource: the minimal SSE form against the live test
// adapter (java/rachana-live's LiveReferenceServer, built by ./mvnw package): the window's patches and totals, setWindow moving it;
// and the bridge's sub with a window, win and a window's gap.
// Run: node --test js/packages/rachana/test/
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { readFileSync, readdirSync, existsSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, resolve, delimiter } from 'node:path';
import { liveTables } from '../src/index.js';
import { tables, data } from './elements_pack.mjs';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '../../../..');
const TARGET = resolve(ROOT, 'java/rachana-live/target');
const ready = existsSync(resolve(TARGET, 'runtime-classpath.txt'));

function startServer() {
  const jar = readdirSync(TARGET).find((f) => /^rachana-live-.*\.jar$/.test(f) && !/-(sources|tests)\.jar$/.test(f));
  const mp = [resolve(TARGET, jar), readFileSync(resolve(TARGET, 'runtime-classpath.txt'), 'utf8').trim()].join(delimiter);
  const p = spawn('java', ['--add-opens=java.base/java.nio=org.apache.arrow.memory.core', '-p', mp, '-m',
    'com.ash.drishtiplatform.rachana.live/com.ash.drishtiplatform.rachana.live.LiveReferenceServer', '--port', '0'], { stdio: ['ignore', 'pipe', 'inherit'] });
  return new Promise((ok, fail) => {
    p.stdout.once('data', (b) => { const m = /listening on (\S+)/.exec(String(b)); m ? ok({ p, base: m[1] }) : fail(new Error(String(b))); });
    p.once('exit', (c) => fail(new Error(`server exited ${c}`)));
  });
}

/** A change stream through Elements' own reader that says when the host has the subscription (a windowed stream's `subd` frame): a patch posted earlier is a gap on a host that keeps no history. */
function tapped(base) {
  let open;
  const opened = new Promise((r) => { open = r; });
  const subscribe = (table, after, onFrame, onError, x) => data.rdpFollow({ fetch: (u, i) => fetch(u, i), base, table, after, filter: x.filter, everyMs: x.everyMs, window: x.window,
    onFrame: (f) => { if (f.t === 'subd') open(); onFrame(f); }, onError });
  return { opened, subscribe };
}

const post = (base, path, body) => fetch(base + path, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });
const DECL = `rachana: 1
live-table: orders
snapshot: orders
stream: orders.live
key: id
version: v
columns: [ { name: id }, { name: v, type: integer }, { name: qty, type: integer } ]
`;

/** Frames as they arrive, awaited one at a time. */
function queue() {
  const items = [], waiting = [];
  return {
    push(f) { const w = waiting.shift(); if (w) w(f); else items.push(f); },
    next(ms = 5000) {
      if (items.length) return Promise.resolve(items.shift());
      return new Promise((ok, fail) => { const t = setTimeout(() => fail(new Error('no frame')), ms); waiting.push((f) => { clearTimeout(t); ok(f); }); });
    },
  };
}

test('a windowed SSE stream: the window\'s patches, the total, setWindow moves it', { skip: !ready && 'build java/rachana-live first' }, async () => {
  const { p, base } = await startServer();
  try {
    assert.equal((await post(base, '/_test/live', { name: 'orders', declaration: DECL,
      rows: [{ id: 'a', v: 1, qty: 1 }, { id: 'b', v: 1, qty: 2 }, { id: 'c', v: 1, qty: 3 }] })).status, 204);
    const origin = new URL(base).origin;
    const tap = tapped(base);
    const src = data.rdpSource({ base, origin, table: 'orders', live: true, window: { keys: [['a']] }, subscribe: tap.subscribe });
    const page = await src.page({ sort: [{ col: 'id' }] });
    assert.equal(page.rows.length, 3);
    const q = queue();
    const stop = src.subscribe((m) => q.push(m));
    try {
      await tap.opened;
      await post(base, '/_test/stream', { upsert: [{ id: 'b', v: 2, qty: 20 }] });
      const total = await q.next();
      assert.deepEqual([total.type, total.total, total.update, total.reason], ['patch', 3, [], undefined]);
      await post(base, '/_test/stream', { upsert: [{ id: 'a', v: 2, qty: 10 }] });
      assert.deepEqual((await q.next()).update, [{ id: 'a', v: 2, qty: 10 }]);
      await src.setWindow([['b']], false);
      await post(base, '/_test/stream', { upsert: [{ id: 'b', v: 3, qty: 30 }] });
      assert.deepEqual((await q.next()).update, [{ id: 'b', v: 3, qty: 30 }]);
      await post(base, '/_test/as', { reader: 'eve', view: {} });
      await assert.rejects(src.setWindow([['a']], false), (e) => e.code === 'rdp.table.unknown');
    } finally {
      stop();
    }
  } finally {
    p.kill();
  }
});

test('the bridge: sub carries the window, win moves it, a window\'s gap reaches the reader', async () => {
  const sent = [];
  let listener = null;
  const ch = { post: (m) => sent.push(m), listen: (h) => { listener = h; return () => {}; } };
  const src = data.rdpSource({ bridge: ch, table: 'orders', live: true, welcomeMs: 1, window: { keys: [['a']], top: true } });
  const frames = [];
  src.subscribe((m) => frames.push(m));
  const answer = async (t, body) => {                                 // the host answers the message of type t once it was sent
    for (let i = 0; i < 100 && !sent.find((m) => m.t === t); i++) await new Promise((ok) => setTimeout(ok, 5));
    const m = sent.find((x) => x.t === t);
    listener({ rdp: 1, t: 'res', re: m.id, body });
    return m;
  };
  await answer('schema', { name: 'orders', key: ['id'], can: ['changes', 'changes.window'], version: { epoch: 'e1', seq: 0 } });
  const sub = await answer('sub', { recovered: true, version: { epoch: 'e1', seq: 0 } });
  assert.deepEqual(sub.window, { keys: [['a']], top: true });
  await new Promise((ok) => setTimeout(ok, 10));
  const moved = src.setWindow([['b']], false);
  const win = await answer('win', {});
  assert.deepEqual([win.sub, win.keys, win.top], [sub.id, [['b']], false]);
  await moved;
  listener({ rdp: 1, t: 'gap', sub: sub.id, table: 'orders', epoch: 'e1', seq: 3, recoverable: false });
  assert.deepEqual(frames.map((f) => [f.type, f.reason]), [['resync', 'gap']]);
});

test('liveTables (the painter\'s options.tables): one page, a windowed follow in seq order, the window moved', { skip: !ready && 'build java/rachana-live first' }, async () => {
  const { p, base } = await startServer();
  try {
    assert.equal((await post(base, '/_test/live', { name: 'orders', declaration: DECL,
      rows: [{ id: 'a', v: 1, qty: 1 }, { id: 'b', v: 1, qty: 2 }, { id: 'c', v: 1, qty: 3 }] })).status, 204);
    const tap = tapped(base);
    const live = liveTables(tables({ base, origin: new URL(base).origin, subscribe: tap.subscribe }))({ table: 'orders', window: 2 });
    const page = await live.page({ sort: [{ col: 'id' }], limit: 2 });
    assert.deepEqual(page.rows.map((r) => r.id), ['a', 'b']);
    assert.ok(page.version && page.version.epoch);
    const q = queue();
    const f = live.follow(page.version, [['a'], ['b']], false, (patch) => q.push(patch), (e) => q.push({ gap: e }));
    try {
      assert.equal(await f.ready, true);
      await tap.opened;
      await post(base, '/_test/stream', { upsert: [{ id: 'a', v: 2, qty: 10 }] });
      assert.deepEqual((await q.next()).update, [{ id: 'a', v: 2, qty: 10 }]);
      await post(base, '/_test/stream', { upsert: [{ id: 'c', v: 2, qty: 30 }] });
      assert.deepEqual(await q.next(), { add: [], update: [], remove: [], total: 3 });
      await f.window([['c']], false);
      await post(base, '/_test/stream', { upsert: [{ id: 'c', v: 3, qty: 31 }] });
      assert.deepEqual((await q.next()).update, [{ id: 'c', v: 3, qty: 31 }]);
    } finally {
      f.stop();
    }
  } finally {
    p.kill();
  }
});
