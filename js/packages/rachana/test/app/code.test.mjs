// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Code panels in the painter (SPEC 2.20.7, ViewModel contract 1.12; GenUI L3 contract 1.0 section 2): mounted by names through the sandbox
// host library with the page's state store and the panel's own `on` lists as the one effect runner; the alt, the why and the reason where
// the library is missing, the layer is off or the sandbox is not healthy. The sandbox library is a stand-in with its contract's shape.
import test from 'node:test';
import assert from 'node:assert/strict';
import { codeKind, PageStore } from '../../src/app_code.js';
import { AppPage } from '../../src/app_view.js';
import { fakeDocument, fakePainter } from './fake_dom.mjs';

const CODE = { kind: 'code', options: {}, alt: 'Curve editor: the points of the curve are in the table below', why: 'Drag points of a curve with the pointer; no element and no Core kind offers it',
  on: { 'point-moved': [{ do: 'set', state: 'picked', event: 'tenor' }] } };
const STATES = [{ id: 'picked', value: null, url: false, reads: null }, { id: 'bump', value: 2, url: false, reads: null }, { id: 'app.state.desk', value: 'FX', url: false, reads: null, remember: 'session' }];

/** A stand-in for DrishtiSandbox (contract 1.0): available's answer as given; mount records its options and answers a handle. */
function sandbox(answer) {
  const s = { mounted: [], stopped: [] };
  s.available = async () => answer;
  s.mount = async (box, opts) => { s.mounted.push(opts); const el = box.ownerDocument.createElement('section'); box.appendChild(el); return { status: {}, element: el, stop: (r) => s.stopped.push(r) }; };
  return s;
}

function ctxOf(mount) {
  const fired = [];
  return { doc: fakeDocument(), messages: {}, fired, fire: async (id, trigger, mark, values) => { fired.push({ id, trigger, mark, values }); return {}; },
    hook: (n) => (n === 'codeMount' ? () => mount : null) };
}

test('no sandbox library: the panel is its alt, its why and the reason; nothing is mounted', async () => {
  const body = fakeDocument().createElement('div');
  await codeKind.paint(body, { id: 'cp', kind: 'host', data: CODE }, ctxOf({ sandbox: null, app: 'curves', page: 'curve', version: '1' })).ready;
  assert.equal(body.find('role', 'note').textContent,
    CODE.alt + 'Why custom code: ' + CODE.why + 'Generated code is not available here: the sandbox library is not loaded');
});

test('the layer off or the sandbox unhealthy (available answers no): alt, why and the code with its reason; mount is never asked', async () => {
  const sb = sandbox({ ok: false, code: 'SBX-100', reason: 'the code layer is off' }), body = fakeDocument().createElement('div');
  await codeKind.paint(body, { id: 'cp', kind: 'host', data: CODE }, ctxOf({ sandbox: sb, app: 'curves', page: 'curve', version: 'a1b2c3d4e5f60718' })).ready;
  assert.equal(sb.mounted.length, 0);
  assert.match(body.textContent, /SBX-100: the code layer is off$/);
  assert.ok(body.textContent.includes('Why custom code: '));
});

test('a stored version that is not 16 to 60 lower-case hex digits (the view\'s integer, a short or upper-case prefix, none) mounts nothing', async () => {
  for (const version of ['1', 1, '', null, 'a1b2c3d4e5f6071', 'A1B2C3D4E5F60718', 'a1b2c3d4e5f60718'.padEnd(61, '0'), 'a1b2c3d4e5f6071g', ' a1b2c3d4e5f60718']) {
    const sb = sandbox({ ok: true }), body = fakeDocument().createElement('div');
    await codeKind.paint(body, { id: 'cp', kind: 'host', data: CODE }, ctxOf({ sandbox: sb, app: 'curves', page: 'curve', version })).ready;
    assert.equal(sb.mounted.length, 0, String(version));
    assert.match(body.textContent, /no stored version/, String(version));
    assert.ok(body.textContent.startsWith(CODE.alt), 'the panel is its alt');
  }
  for (const version of ['0123456789abcdef', 'f'.repeat(60)]) {
    const sb = sandbox({ ok: true }), body = fakeDocument().createElement('div');
    await codeKind.paint(body, { id: 'cp', kind: 'host', data: CODE }, ctxOf({ sandbox: sb, app: 'curves', page: 'curve', version })).ready;
    assert.equal(sb.mounted.length, 1, version);
  }
});

test('the application page never falls back to the view\'s integer version: no codeVersion hook, or one that answers nothing, mounts nothing', async () => {
  for (const host of [{}, { codeVersion: () => null }, { codeVersion: () => { throw new Error('no store answer'); } }, { codeVersion: ({ version }) => version }]) {
    const sb = sandbox({ ok: true }), p = fakePainter();
    const page = new AppPage({ painter: p, host, views: { registerKind() {} }, sandbox: sb });
    await page.paint({ contract: '1.12', app: { name: 'curves', version: 1, page: 'curve' }, panels: [{ id: 'cp', kind: 'host', data: CODE }], state: STATES, datasets: {} });
    const m = p.options.host.codeMount();
    const body = fakeDocument().createElement('div');
    await codeKind.paint(body, { id: 'cp', kind: 'host', data: CODE }, ctxOf(m)).ready;
    assert.equal(sb.mounted.length, 0, JSON.stringify(m.version));
    assert.match(body.textContent, /no stored version/);
  }
});

test('a code panel outside a page of an application is not mounted', async () => {
  const sb = sandbox({ ok: true }), body = fakeDocument().createElement('div');
  await codeKind.paint(body, { id: 'cp', kind: 'host', data: CODE }, ctxOf({ sandbox: sb, app: '', page: '', version: '' })).ready;
  assert.equal(sb.mounted.length, 0);
  assert.match(body.textContent, /only in a page of an application/);
});

test('mounted by names only, with the page\'s store; an emit runs the panel\'s own list through the panel painter\'s fire', async () => {
  const sb = sandbox({ ok: true }), body = fakeDocument().createElement('div'), store = { get() {}, set() {}, subscribe() { return () => {}; } };
  const ctx = ctxOf({ sandbox: sb, app: 'curves', page: 'curve', version: 'a1b2c3d4e5f60718', store });
  const inst = codeKind.paint(body, { id: 'cp', kind: 'host', data: CODE }, ctx);
  await inst.ready;
  assert.equal(sb.mounted.length, 1);
  const o = sb.mounted[0];
  assert.deepEqual({ app: o.app, version: o.version, page: o.page, panel: o.panel }, { app: 'curves', version: 'a1b2c3d4e5f60718', page: 'curve', panel: 'cp' });
  assert.equal(o.store, store);
  assert.deepEqual(Object.keys(o).sort(), ['app', 'effects', 'page', 'panel', 'store', 'version'], 'nothing of the bundle, no address');
  class Live {}
  await o.effects('point-moved', { tenor: '1Y', value: 0.03, live: new Live() });
  assert.deepEqual(ctx.fired, [{ id: 'cp', trigger: 'point-moved', mark: 0, values: { tenor: '1Y', value: 0.03 } }]);
  await o.effects('other', { a: 1 });
  assert.equal(ctx.fired.length, 1, 'an event without a list runs nothing');
  assert.equal(body.find('data-code-panel', 'cp').tagName, 'DIV');
  inst.dispose();
  assert.deepEqual(sb.stopped, ['the page was left']);
});

test('the page store: bare ids read the page\'s state, else the application\'s; a write is a set run by the page; changes reach the subscribers', () => {
  let vm = { state: STATES.map((s) => Object.assign({}, s)) };
  const writes = [], store = new PageStore(() => vm, (effects, where) => writes.push({ effects, where }));
  assert.equal(store.get('bump'), 2);
  assert.equal(store.get('desk'), 'FX', 'an application state by its bare id');
  assert.equal(store.get('nope'), null);
  assert.ok(store.set('bump', 3));
  assert.ok(store.set('desk', 'Rates'));
  assert.ok(!store.set('bump', { a: 1 }), 'an object is no state value');
  assert.ok(!store.set('nope', 1), 'a state the page lacks');
  assert.deepEqual(writes.map((w) => w.effects[0]), [{ do: 'set', state: 'bump', value: 3 }, { do: 'set', state: 'app.state.desk', value: 'Rates' }]);
  const heard = [];
  const off = store.subscribe((id, v) => heard.push([id, v]));
  store.took();
  vm = { state: [Object.assign({}, STATES[0]), Object.assign({}, STATES[1], { value: 3 }), Object.assign({}, STATES[2], { value: 'Rates' })] };
  store.took();
  assert.deepEqual(heard, [['bump', 3], ['desk', 'Rates']]);
  off();
  vm = { state: [Object.assign({}, STATES[1], { value: 4 })] };
  store.took();
  assert.equal(heard.length, 2);
});

test('the application page mounts with the view\'s names, the host\'s stored version and the page\'s own store', async () => {
  const sb = sandbox({ ok: true }), p = fakePainter(), statuses = [];
  const page = new AppPage({ painter: p, host: { codeVersion: ({ name, version }) => (name === 'curves' && version === 1 ? '0123456789abcdef' : null), codeStatus: (id, s) => statuses.push(id) },
    views: { registerKind() {} }, sandbox: sb, sandboxApi: '/api/genui/sandbox' });
  await page.paint({ contract: '1.12', app: { name: 'curves', version: 1, page: 'curve' }, panels: [{ id: 'cp', kind: 'host', data: CODE }], state: STATES, datasets: {} });
  const m = p.options.host.codeMount();
  assert.deepEqual({ app: m.app, page: m.page, version: m.version, apiBase: m.apiBase }, { app: 'curves', page: 'curve', version: '0123456789abcdef', apiBase: '/api/genui/sandbox' });
  assert.equal(m.sandbox, sb);
  assert.equal(m.store, page.store);
  m.onStatus('cp', {});
  assert.deepEqual(statuses, ['cp']);
  m.store.set('picked', '1Y');
  await new Promise((r) => setTimeout(r, 0));
  assert.deepEqual(p.ran, [{ do: 'set', state: 'picked', value: '1Y' }], 'the store writes through the page\'s runner');
});
