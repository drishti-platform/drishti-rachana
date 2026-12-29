// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The navigation model the painter hands the host's chrome (SPEC 2.18.1; shell A: the host draws the chrome), from the AppViews compileApp
// gives for the conformance cases; application state and the in-page event bus.
import test from 'node:test';
import assert from 'node:assert/strict';
import { navModel, goTarget, sameArgs, AppState, AppEvents } from '../../src/app_shell.js';
import { casesOf, answer, skip } from './cases.mjs';

const appViews = async () => {
  const out = [];
  for (const c of casesOf('app/level-1-10.yaml')) { const a = await answer(c); if (a.actual && a.actual.appView) out.push({ id: c.case, app: a.actual.appView }); }
  return out;
};

test('every AppView of the conformance cases gives a navigation model; every entry names a page of the application', { skip }, async () => {
  const views = await appViews();
  assert.ok(views.length >= 5, 'some AppViews: ' + views.length);
  for (const { id, app } of views) {
    const m = navModel(app, { page: app.start });
    const ids = new Set(m.pages.map((p) => p.id));
    assert.equal(m.current, app.start, id);
    for (const s of m.sections) for (const e of s.entries) { assert.ok(ids.has(e.page), id + ' ' + e.page); assert.equal(typeof e.label, 'string'); }
    assert.equal(m.pages.length, app.pages.length, id);
  }
});

test('the reader\'s rights are the AppView\'s: a page left out by compileApp is in no section', { skip }, async () => {
  const views = await appViews();
  const v = views.find((x) => x.id.endsWith('#navigation-permissions-and-fixed-arguments'));
  assert.ok(v, 'the permissions case answers an AppView');
  const m = navModel(v.app, {});
  assert.ok(!m.pages.some((p) => p.id === 'audit'));
  assert.ok(!m.sections.some((s) => s.entries.some((e) => e.page === 'audit')));
});

const APP = { name: 'desk', version: 1, title: 'Limits desk', start: 'list', state: [{ id: 'desk', type: 'text', remember: 'user' }, { id: 'n', type: 'number', remember: 'session' }],
  pages: [{ id: 'list', sutra: 'desk-list@1', title: 'Breaches' }, { id: 'detail', sutra: 'desk-detail@1', title: 'Breach' }, { id: 'fx', sutra: 'desk-list@1', title: 'FX', args: { desk: 'FX' } }],
  nav: [{ label: 'Work', entries: [{ page: 'list', label: 'Breaches' }, { page: 'list', label: 'Rates', args: { desk: 'Rates' } }] }], events: [{ name: 'breach-changed', payload: { id: 'text' } }], actions: [] };

test('an entry with args is current only for the same args, whatever their key order', () => {
  const m = navModel(APP, { page: 'list', args: { desk: 'Rates' } });
  assert.deepEqual(m.sections[0].entries.map((e) => e.current), [true, true]);
  const n = navModel(APP, { page: 'list', args: { desk: 'FX' } });
  assert.deepEqual(n.sections[0].entries.map((e) => e.current), [true, false]);
  assert.ok(sameArgs({ a: '1', b: '2' }, { b: '2', a: '1' }));
  assert.ok(!sameArgs({ a: '1' }, { a: '2' }));
  assert.deepEqual(n.pages.find((p) => p.id === 'detail').inNav, false);
});

test('go: a page the application lacks is refused; the application\'s fixed args win over a link\'s', () => {
  assert.ok(goTarget(APP, { page: 'nope' }).refused);
  assert.deepEqual(goTarget(APP, { page: 'fx', args: { desk: 'Rates', id: '7' } }), { page: 'fx', args: { desk: 'FX', id: '7' } });
});

test('application state: user values in the host\'s store, session values here, a value that does not fit is dropped', () => {
  const kept = new Map();
  const s = new AppState(APP, { get: (k) => kept.get(k), set: (k, v) => kept.set(k, v) });
  assert.ok(s.set('desk', 'FX'));
  assert.equal(kept.get('app:desk:desk'), 'FX');
  assert.ok(!s.set('n', 'twelve'));
  assert.ok(s.set('n', 12));
  assert.ok(!s.set('unknown', 'x'));
  assert.deepEqual(s.bindValues(), { 'app.state.desk': 'FX', 'app.state.n': '12' });
  s.take({ 'app.state.n': null, 'state.page': 'x' });
  assert.deepEqual(s.bindValues(), { 'app.state.desk': 'FX' });
});

test('an event reaches every listening page, the sender included', async () => {
  const bus = new AppEvents(), heard = [];
  bus.listen((e) => heard.push(['a', e.name, e.payload.id]));
  bus.listen((e) => heard.push(['b', e.name, e.payload.id]));
  const r = await bus.send({ name: 'breach-changed', payload: { id: 'B1' } });
  assert.equal(r.heard, 2);
  assert.deepEqual(heard, [['a', 'breach-changed', 'B1'], ['b', 'breach-changed', 'B1']]);
});
