// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The progress kind's glue over Elements' Progress (SPEC 2.21.2): the job entry's rows go to the element; an end it raises runs the panel's
// ProgressData.on list through the host's endList (the runtime evaluates it over the run); Cancel goes to the host's jobCancel.

import test from 'node:test';
import assert from 'node:assert/strict';
import { progressOf, jobOf, runRows, progressKind } from '../../src/app_progress.js';
import { fakeDocument } from './fake_dom.mjs';
import { fakeLibraries } from './fake_widgets.mjs';
import { RUNS, progressView } from './level113_views.mjs';

const panelOf = (vm) => vm.panels[0];

function mount(vm, hooks, extra) {
  const doc = fakeDocument(), body = doc.createElement('div');
  const h = Object.assign({ elementLibrary: fakeLibraries() }, hooks || {});
  const ctx = Object.assign({ doc, hook: (n) => h[n] || null, dataset: (n) => vm.datasets[n], emit: (n, d) => { (ctx.emitted = ctx.emitted || []).push([n, d]); } }, extra || {});
  return { body, ctx, handle: progressKind.paint(body, panelOf(vm), ctx) };
}

test('a progress panel\'s facts: its lists come from ProgressData.on (data.on), never from the panel\'s on', () => {
  const p = progressOf(panelOf(progressView()));
  assert.deepEqual(Object.keys(p.on), ['done', 'failed']);
  assert.equal(p.cancel, true);
  assert.deepEqual(p.steps, ['Read', 'Check', 'Write']);
  assert.deepEqual(progressOf({ id: 'x', kind: 'progress', data: { dataset: 'r' }, on: { done: [{ do: 'notify', text: 'x' }] } }).on, {});
  assert.deepEqual(jobOf(progressView(), 'runs'), { action: 'loads.run', scope: 'mine', last: 5 });
  assert.equal(runRows({ fields: [{ name: 'id' }, { name: 'state' }], values: [['r1', 'done']] })[0].state, 'done');
});

test('the element gets the runs and the steps; Cancel is offered only with a host cancel', async () => {
  const vm = progressView();
  const { body, handle } = mount(vm, { jobCancel: async () => ({ done: true }) });
  await handle.ready;
  const el = handle.component();
  assert.deepEqual(el.o.steps, ['Read', 'Check', 'Write']);
  assert.equal(el.o.cancel, true);
  assert.equal(el.rowsSeen[0].length, RUNS.length);
  const no = mount(progressView());
  await no.handle.ready;
  assert.equal(no.handle.component().o.cancel, false);
  assert.ok(body.find('data-progress', 'load-progress'));
});

test('an end the element raises runs that end\'s list through the host\'s endList with the run as the values; no endList, nothing runs', async () => {
  const lists = [];
  const { handle, ctx } = mount(progressView(), { endList: async (req) => { lists.push(req); return { ran: [] }; } });
  await handle.ready;
  await handle.component().emit('done', { run: { id: 'r2', state: 'done', words: 'Loaded 1200 rows' } });
  await handle.component().emit('cancelled', { run: { id: 'r3', state: 'cancelled' } });
  assert.deepEqual(lists, [{ panel: 'load-progress', trigger: 'done', values: { id: 'r2', state: 'done', words: 'Loaded 1200 rows' } }]);
  const none = mount(progressView());
  await none.handle.ready;
  await none.handle.component().emit('failed', { run: { id: 'r2', state: 'failed' } });
  assert.equal(none.ctx.emitted.find(([n]) => n === 'error')[1].code, 'panel.fire');
  assert.ok(ctx.emitted.some(([n]) => n === 'drawn'));
});

test('Cancel goes to the host\'s jobCancel; a refusal is handed back to the element and said in words', async () => {
  const asked = [];
  const { body, handle } = mount(progressView(), { jobCancel: async (req) => { asked.push(req); return { refused: true, words: 'the run has ended' }; } });
  await handle.ready;
  await handle.component().emit('cancel', { id: 'r2' });
  assert.deepEqual(asked, [{ panel: 'load-progress', dataset: 'runs', run: 'r2' }]);
  assert.deepEqual(handle.component().refused, ['r2']);
  assert.match(body.textContent, /The run was not cancelled: the run has ended/);
});

test('a new read goes to the same element (it keeps its once-per-run memory); no Elements library: the panel says so', async () => {
  const vm = progressView();
  const { handle } = mount(vm);
  await handle.ready;
  vm.datasets.runs.rows = [{ id: 'r2', state: 'done' }];
  await handle.update(panelOf(vm));
  assert.equal(handle.component().rowsSeen.length, 2);
  const missing = mount(progressView(), { elementLibrary: fakeLibraries({ missing: ['drishti-inputs-more'] }) });
  await missing.handle.ready;
  assert.match(missing.body.textContent, /cannot be drawn here/);
});
