// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The panel kind `progress` (app_progress.js, SPEC 2.21.2): a run as data, the bar and the steps, the once-per-run-per-open-page rule of the
// end lists, Cancel through the host, and the drawing on a small document (fake_dom.mjs). The views stand for the compiler's answers
// (level113_views.mjs) until the compiler of level 1.13 is built.
import test from 'node:test';
import assert from 'node:assert/strict';
import { progressOf, jobOf, runOf, runRows, runView, RunWatch, cancelRequest, offersCancel, progressKind, PROGRESS_WORDS, FIRED_MEMORY } from '../../src/app_progress.js';
import { fakeDocument } from './fake_dom.mjs';
import { RUNS, progressView } from './level113_views.mjs';

const runs = () => RUNS.map(runOf);
const panelOf = (vm) => vm.panels[0];

test('a progress panel\'s facts: its dataset, steps, cancel and only the three end lists', () => {
  const p = progressOf(Object.assign({}, panelOf(progressView()), { on: Object.assign({}, panelOf(progressView()).on, { click: [{ do: 'notify', text: 'x' }], cancelled: [] }) }));
  assert.deepEqual({ id: p.id, dataset: p.dataset, steps: p.steps, cancel: p.cancel }, { id: 'load-progress', dataset: 'runs', steps: ['Read', 'Check', 'Write'], cancel: true });
  assert.deepEqual(Object.keys(p.on), ['done', 'failed'], 'an empty list and a list of another trigger are not the kind\'s');
  assert.equal(progressOf({ id: 't', kind: 'table', data: { dataset: 'runs' } }), null);
  assert.equal(progressOf({ id: 'p', kind: 'progress', data: {} }), null);
});

test('the job an entry reads (Dataset.job), and none for an entry that is not a job', () => {
  const vm = progressView();
  assert.deepEqual(jobOf(vm, 'runs'), { action: 'loads.run', scope: 'mine', last: 5 });
  assert.equal(jobOf(vm, 'history'), null);
  assert.equal(jobOf(vm, 'nothing'), null);
});

test('a run as the painter reads it: its facts and nothing more; percent kept within 0..100; no id, no run', () => {
  const r = runOf(Object.assign({ extra: 'never kept', percent: 140 }, RUNS[0]));
  assert.equal(r.extra, undefined);
  assert.equal(r.percent, 40);
  assert.equal(runOf({ id: 'x', percent: 140 }).percent, 100);
  assert.equal(runOf({ id: 'x', percent: -3 }).percent, 0);
  assert.equal(runOf({ state: 'done' }), null);
  assert.deepEqual(runOf(RUNS[1]).result, { rows: 1200 });
  assert.equal(runOf({ id: 'x', result: [1, 2] }).result, null, 'a result is a record or nothing');
});

test('rows of an entry: given as rows, or as fields and values (newest first, as given)', () => {
  assert.deepEqual(runRows({ rows: RUNS }).map((r) => r.id), ['r2', 'r1']);
  const cols = { fields: [{ name: 'id' }, { name: 'state' }, { name: 'words' }], values: [['r9', 'queued', 'Waiting'], ['r8', 'failed', 'No rows']] };
  assert.deepEqual(runRows(cols).map((r) => [r.id, r.state, r.words]), [['r9', 'queued', 'Waiting'], ['r8', 'failed', 'No rows']]);
  assert.deepEqual(runRows(null), []);
});

test('a run as data: the step words are the panel\'s steps, the bar its percent, else its step of its steps', () => {
  const steps = ['Read', 'Check', 'Write'];
  const v = runView(runs()[0], steps, PROGRESS_WORDS);
  assert.deepEqual([v.stateWords, v.tone, v.stepWords, v.count, v.percentWords], ['Running', 'accent', 'Check', 'Step 2 of 3', '40%']);
  assert.deepEqual(v.bar, { value: 40, max: 100 });
  const noPct = runView(runOf({ id: 'a', state: 'running', step: 1, of: 3 }), steps, PROGRESS_WORDS);
  assert.deepEqual(noPct.bar, { value: 1, max: 3 });
  const done = runView(runs()[1], steps, PROGRESS_WORDS);
  assert.deepEqual([done.stateWords, done.tone, done.ended], ['Finished', 'ok', true]);
  assert.deepEqual(done.bar, { value: 3, max: 3 });
  const bare = runView(runOf({ id: 'b', state: 'running', words: 'Reading' }), [], PROGRESS_WORDS);
  assert.equal(bare.bar, null);
  assert.ok(bare.open, 'a running run with no percent and no steps has an open bar');
  assert.equal(bare.stepWords, 'Reading', 'without steps the run\'s own words are its step words');
});

test('a later level\'s state word is drawn as it is, muted (an open set), and fires nothing', () => {
  const v = runView(runOf({ id: 'x', state: 'paused' }), [], PROGRESS_WORDS);
  assert.deepEqual([v.stateWords, v.tone, v.ended], ['paused', 'muted', false]);
  const w = new RunWatch();
  w.see([]);
  assert.deepEqual(w.see([runOf({ id: 'x', state: 'paused' })]), []);
});

test('once per run per open page: a run ended when the page opened never fires; one that ends later fires once', () => {
  const w = new RunWatch();
  assert.deepEqual(w.see(runs()), [], 'the page opens: r1 had already ended');
  assert.deepEqual(w.see(runs()), []);
  const ended = [runOf(Object.assign({}, RUNS[0], { state: 'done', step: 3, result: { rows: 7 } })), runs()[1]];
  const fires = w.see(ended);
  assert.deepEqual(fires.map((f) => [f.run.id, f.trigger]), [['r2', 'done']]);
  assert.deepEqual(w.see(ended), [], 'never again for the same run');
  assert.deepEqual(w.see([runOf(Object.assign({}, RUNS[0], { state: 'failed' }))]), [], 'a run that fired does not fire again, whatever its row says later');
});

test('a run that appears already ended after the page opened ended while it was open: it fires; several fire oldest first', () => {
  const w = new RunWatch();
  w.see([]);
  const fires = w.see([runOf({ id: 'r5', state: 'cancelled' }), runOf({ id: 'r4', state: 'failed', words: 'No rows' }), runOf({ id: 'r3', state: 'running' })]);
  assert.deepEqual(fires.map((f) => [f.run.id, f.trigger]), [['r4', 'failed'], ['r5', 'cancelled']]);
});

test('the fired runs are remembered within a bound', () => {
  const w = new RunWatch();
  w.see([]);
  for (let i = 0; i < FIRED_MEMORY + 5; i++) w.see([runOf({ id: 'r' + i, state: 'done' })]);
  assert.equal(w.fired.size, FIRED_MEMORY);
});

test('Cancel: what the host is handed, and only on a running run of a panel that says cancel on a host that can cancel', () => {
  const vm = progressView();
  assert.deepEqual(cancelRequest(vm, panelOf(vm), 'r2'), { panel: 'load-progress', dataset: 'runs', action: 'loads.run', run: 'r2' });
  const p = progressOf(panelOf(vm));
  assert.ok(offersCancel(p, runs()[0], true));
  assert.ok(!offersCancel(p, runs()[0], false), 'no cancel hook: no Cancel');
  assert.ok(!offersCancel(p, runs()[1], true), 'a finished run is not cancelled');
  assert.ok(!offersCancel(Object.assign({}, p, { cancel: false }), runs()[0], true));
});

const ctxOf = (doc, rows, o) => {
  const fired = [], hooks = (o && o.hooks) || {};
  const ctx = {
    doc, messages: {}, emit: () => {}, fired,
    dataset: (name) => ({ rows: async () => (name === 'runs' ? ctx.rows : []) }),
    fire: async (panel, trigger, mark, value) => { fired.push({ panel, trigger, mark, value }); return { effects: [] }; },
    hook: (n) => hooks[n] || null
  };
  ctx.rows = rows;
  return ctx;
};

test('the kind draws the newest run as a bar with its steps and the earlier runs as a short list (snapshot)', async () => {
  const doc = fakeDocument(), body = doc.createElement('div'), vm = progressView();
  const ctx = ctxOf(doc, RUNS);
  const inst = progressKind.paint(body, panelOf(vm), ctx);
  await inst.ready;
  assert.equal(body.outerHTML, '<div><div class="rv-progress" data-progress="load-progress" data-state="running" aria-busy="true"><div class="rv-progress-now" aria-live="polite"><div class="rv-run rv-run-newest" data-run="r2" data-state="running"><div class="rv-run-head"><span class="rv-run-state dv-chip dv-t-accent" data-state="running">Running</span><span class="rv-run-count">Step 2 of 3</span><span class="rv-run-percent">40%</span><span class="rv-run-by dv-muted">Started by ana</span></div><progress class="rv-run-bar" value="40" max="100" aria-label="Progress of the run"></progress><ol class="rv-run-steps"><li class="rv-run-step rv-run-step-done">Read</li><li class="rv-run-step rv-run-step-now" aria-current="step">Check</li><li class="rv-run-step">Write</li></ol><p class="rv-run-words">Check</p><p class="rv-run-words rv-run-detail dv-muted">Checking 2 of 5 files</p><time class="rv-run-time dv-muted" datetime="2026-01-15T09:00:00Z">2026-01-15T09:00:00Z</time></div></div><div class="rv-progress-earlier"><h4 class="rv-progress-earlier-title">Earlier runs</h4><ul class="rv-run-list"><li class="rv-run rv-run-past" data-run="r1" data-state="done"><div class="rv-run-head"><span class="rv-run-state dv-chip dv-t-ok" data-state="done">Finished</span><span class="rv-run-count">Step 3 of 3</span><span class="rv-run-by dv-muted">Started by ana</span></div><p class="rv-run-words">Loaded 1200 rows</p><time class="rv-run-time dv-muted" datetime="2026-01-14T09:04:00Z">2026-01-14T09:04:00Z</time></li></ul></div></div></div>');
  assert.equal(body.all((n) => n.tagName === 'BUTTON').length, 0, 'no cancel hook on this host: no Cancel');
  assert.deepEqual(ctx.fired, [], 'r1 had ended when the page opened: its list is not run');
});

test('no runs yet: the panel says so', async () => {
  const doc = fakeDocument(), body = doc.createElement('div');
  const inst = progressKind.paint(body, panelOf(progressView([])), ctxOf(doc, []));
  await inst.ready;
  assert.equal(body.find('class', 'rv-progress-none dv-muted').textContent, 'No runs yet');
});

test('a run that ends after the page opened fires its list once, with the run as @, through the panel painter\'s fire', async () => {
  const doc = fakeDocument(), body = doc.createElement('div'), vm = progressView();
  const ctx = ctxOf(doc, RUNS);
  const inst = progressKind.paint(body, panelOf(vm), ctx);
  await inst.ready;
  ctx.rows = [Object.assign({}, RUNS[0], { state: 'done', step: 3, ended: '2026-01-15T09:05:00Z', result: { rows: 1200 } }), RUNS[1]];
  await inst.update(panelOf(vm));
  await inst.update(panelOf(vm));
  assert.equal(ctx.fired.length, 1);
  assert.deepEqual([ctx.fired[0].panel, ctx.fired[0].trigger, ctx.fired[0].mark], ['load-progress', 'done', 0]);
  assert.deepEqual(ctx.fired[0].value.result, { rows: 1200 });
  assert.equal(body.find('data-run', 'r2').getAttribute('data-state'), 'done');
});

test('an end with no list fires nothing (cancelled has none here)', async () => {
  const doc = fakeDocument(), body = doc.createElement('div'), vm = progressView();
  const ctx = ctxOf(doc, RUNS);
  const inst = progressKind.paint(body, panelOf(vm), ctx);
  await inst.ready;
  ctx.rows = [Object.assign({}, RUNS[0], { state: 'cancelled' }), RUNS[1]];
  await inst.update(panelOf(vm));
  assert.deepEqual(ctx.fired, []);
});

test('Cancel goes to the host; the run is drawn running until the server\'s read says otherwise; a refusal shows the host\'s words', async () => {
  const doc = fakeDocument(), body = doc.createElement('div'), vm = progressView(), asked = [];
  let answer = { done: true };
  const ctx = ctxOf(doc, RUNS, { hooks: { jobCancel: async (req) => { asked.push(req); return answer; } } });
  const inst = progressKind.paint(body, panelOf(vm), ctx);
  await inst.ready;
  const btn = body.find('class', 'dv-btn rv-run-cancel');
  assert.equal(btn.textContent, 'Cancel');
  await btn.listeners.get('click')[0]();
  assert.deepEqual(asked, [{ panel: 'load-progress', dataset: 'runs', run: 'r2' }]);
  assert.equal(body.find('data-run', 'r2').getAttribute('data-state'), 'running', 'nothing is drawn cancelled before the server says so');
  assert.equal(body.find('class', 'dv-btn rv-run-cancel').textContent, 'Cancel asked');
  assert.ok(body.find('class', 'dv-btn rv-run-cancel').hasAttribute('disabled'));
  await inst.cancel('r2');
  assert.equal(asked.length, 1, 'one cancel in flight per run');
  ctx.rows = [Object.assign({}, RUNS[0], { state: 'cancelled' }), RUNS[1]];
  await inst.update(panelOf(vm));
  assert.equal(body.all((n) => n.tagName === 'BUTTON').length, 0, 'a cancelled run offers no Cancel');

  const body2 = doc.createElement('div');
  answer = { refused: true, words: 'You may not cancel this run' };
  const ctx2 = ctxOf(doc, RUNS, { hooks: { jobCancel: async () => answer } });
  const inst2 = progressKind.paint(body2, panelOf(vm), ctx2);
  await inst2.ready;
  await inst2.cancel('r2');
  assert.equal(body2.find('class', 'rv-run-refused').textContent, 'The run was not cancelled: You may not cancel this run');
  assert.equal(body2.find('class', 'dv-btn rv-run-cancel').textContent, 'Cancel', 'after a refusal Cancel may be asked again');
});

test('a host\'s own words replace the painter\'s', async () => {
  const doc = fakeDocument(), body = doc.createElement('div');
  const ctx = Object.assign(ctxOf(doc, RUNS), { messages: { runRunning: 'En cours', runEarlier: 'Avant' } });
  const inst = progressKind.paint(body, panelOf(progressView()), ctx);
  await inst.ready;
  assert.equal(body.find('data-state', 'running').textContent.startsWith('En cours'), true);
  assert.equal(body.find('class', 'rv-progress-earlier-title').textContent, 'Avant');
});

test('dispose removes the panel and later reads draw nothing', async () => {
  const doc = fakeDocument(), body = doc.createElement('div');
  const ctx = ctxOf(doc, RUNS);
  const inst = progressKind.paint(body, panelOf(progressView()), ctx);
  await inst.ready;
  inst.dispose();
  assert.equal(body.children.length, 0);
  ctx.rows = [Object.assign({}, RUNS[0], { state: 'done' })];
  await inst.update(panelOf(progressView()));
  assert.deepEqual(ctx.fired, []);
});
