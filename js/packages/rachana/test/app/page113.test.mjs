// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The application page wired for contract 1.13 (app_view.js with app_progress, app_form, app_notice, app_bulk and app_drag): the kinds it
// registers and the host hooks it hands on, a form with upload and rows fields sent through the panel painter, notices heard through the
// host's bind, a bulk table's held changes and its one save, a selection made into records before the host runs the contract, and moves
// drawn in place, refused back, and offered as "Move to…". The views stand for the compiler's answers until the compiler of 1.13 is built.
import test from 'node:test';
import assert from 'node:assert/strict';
import { AppPage, forPanelPainter, registerKinds } from '../../src/app_view.js';
import { appFormKind, APP_FORM_KIND } from '../../src/app_form.js';
import { datasetRows } from '../../src/app_drag.js';
import { fakeDocument, fakePainter } from './fake_dom.mjs';
import { fakeLibraries } from './fake_widgets.mjs';
import { progressView, noticeView, dragView, UPLOAD_FIELD, REPLY } from './level113_views.mjs';
import { casesOf, answer as compiled, skip } from './cases.mjs';

const placed = () => { const p = fakePainter(), box = p.ownerDocument.createElement('div'); box.appendChild(p); return { p, box }; };

test('the page registers progress and the 1.13 form kind and hands the panel painter the job, upload, library and end-list hooks', async () => {
  const kinds = [], views = { registerKind: (n) => kinds.push(n) };
  const { p } = placed();
  const host = { jobCancel: async () => ({ done: true }), upload: async () => REPLY, elementLibrary: fakeLibraries() };
  const page = new AppPage({ painter: p, host, views });
  await page.paint(progressView());
  assert.ok(kinds.includes('progress') && kinds.includes(APP_FORM_KIND));
  assert.equal(p.viewModel.panels[0].kind, 'progress');
  assert.equal(typeof p.options.host.jobCancel, 'function');
  assert.equal(typeof p.options.host.upload, 'function');
  assert.equal(typeof p.options.host.elementLibrary, 'function');
  assert.equal(typeof p.options.host.endList, 'function');
  assert.equal(p.options.host.pickFiles, undefined, 'the file list picks its own files (Elements)');
  assert.equal(registerKinds(null, null), false, 'no panel painter library: nothing registered');
});

test('a progress end list is fired by the panel painter host\'s runtime (fireList) and its effects run through the page', async () => {
  const fired = [], { p } = placed();
  p.options = { host: { fireList: async (req) => { fired.push(req); return { effects: [{ do: 'notify', text: 'Loaded 1200 rows' }], problems: [] }; } } };
  const page = new AppPage({ painter: p, host: {} });
  await page.paint(progressView());
  await p.options.host.endList({ panel: 'load-progress', trigger: 'done', values: { id: 'r2', words: '1200 rows' } });
  assert.deepEqual(fired, [{ panel: 'load-progress', trigger: 'done', values: { id: 'r2', words: '1200 rows' } }]);
  assert.deepEqual(p.ran.map((e) => e.text), ['Loaded 1200 rows']);
  const logs = [], { p: q } = placed();
  const bare = new AppPage({ painter: q, host: { log: (t) => logs.push(t) } });
  await bare.paint(progressView());
  await q.options.host.endList({ panel: 'load-progress', trigger: 'done', values: {} });
  assert.match(logs[0], /does not fire lists/);
});

const formView = () => ({ contract: '1.13', title: { id: 'load' }, strip: [], keys: [], app: { name: 'ops', version: 1, page: 'load' }, datasets: {},
  panels: [{ id: 'load', kind: 'form', form: { submitLabel: 'Load', fields: [UPLOAD_FIELD,
    { id: 'lines', label: 'Lines', type: 'rows', rows: { min: 1, max: 5, fields: [{ id: 'account', type: 'text', required: true }, { id: 'amount', type: 'money' }] } }] },
    on: { submit: [{ do: 'host', action: 'loads.run', withEvent: { file: 'values.file' }, contract: { mode: 'job' } }] } }] });

test('a form with upload and rows fields: Elements draws both; a send carries the reply\'s four facts and the records through the panel painter', async () => {
  const out = forPanelPainter(formView()).vm;
  assert.equal(out.panels[0].kind, APP_FORM_KIND);
  assert.equal(out.panels[0].formKind, 'form');
  const doc = fakeDocument(), body = doc.createElement('div'), fired = [], libs = fakeLibraries();
  const hooks = { upload: async () => REPLY, elementLibrary: libs };
  const ctx = { doc, hook: (n) => hooks[n] || null, fire: async (id, trigger, mark, values) => { fired.push({ id, trigger, values }); return { problems: [{ field: 'lines[0].amount', message: 'An amount is needed' }, { message: 'Try later' }] }; } };
  const k = appFormKind.paint(body, out.panels[0], ctx);
  await k.ready;
  assert.deepEqual(libs.loaded.sort(), ['drishti-inputs-forms', 'drishti-inputs-forms:rows', 'drishti-inputs-runs']);
  k.rows('lines').editor.errors = { 'lines[0].account': 'Account is needed' };          // the editor's own check (Elements)
  const held = await k.send();
  assert.equal(held.outcome, 'refused', 'the editor finds a problem: the send is held');
  assert.deepEqual(held.problems, [{ field: 'lines[0].account', message: 'Account is needed' }]);
  assert.equal(fired.length, 0);
  await k.upload('file').list.choose({ name: 'trades.jsonl.gz' });
  k.rows('lines').editor.errors = {};
  k.rows('lines').editor.setRows([{ account: 'cash' }]);
  await k.send();
  assert.deepEqual(fired, [{ id: 'load', trigger: 'submit', values: { file: { handle: 'h-7f3a', name: 'trades.jsonl.gz', bytes: 1024, mediaType: 'application/gzip' }, lines: [{ account: 'cash' }] } }]);
  assert.deepEqual(k.rows('lines').editor.problems, { 'lines[0].amount': 'An amount is needed' });
  assert.match(body.textContent, /Try later/);
  assert.equal(JSON.stringify(k.values()).indexOf('ab'.repeat(32)), -1, 'the reply\'s hash never reaches the values');
  k.dispose();
});

test('a form whose Elements library cannot be loaded leaves its field unpainted, in words, and holds the send', async () => {
  const doc = fakeDocument(), body = doc.createElement('div'), fired = [];
  const hooks = { upload: async () => REPLY, elementLibrary: fakeLibraries({ missing: ['drishti-inputs-runs'] }) };
  const k = appFormKind.paint(body, forPanelPainter(formView()).vm.panels[0], { doc, hook: (n) => hooks[n] || null, fire: async (...a) => { fired.push(a); return {}; } });
  await k.ready;
  assert.ok(body.find('data-unpainted'));
  assert.equal((await k.send()).outcome, 'refused');
  assert.equal(fired.length, 0);
});

test('a notice is bound as the event the runtime reads ({name: notice, kind, payload}); the page tells the host the kinds it listens to', async () => {
  const told = [], bound = [], { p } = placed();
  const host = { notices: (kinds) => told.push(kinds), bind: async (req) => { bound.push(req); return { on: noticeView().on }; } };
  const page = new AppPage({ painter: p, host });
  await page.paint(noticeView());
  assert.deepEqual(told, [['approvals.waiting', 'loads.failed']]);
  const heard = await page.notice({ kind: 'loads.failed', id: 'n1', title: 'A load failed', at: 'T', fields: { load: 'L1', reason: 'bad file' } });
  assert.equal(heard.heard, true);
  assert.deepEqual(bound[0], { event: { name: 'notice', kind: 'loads.failed', payload: { load: 'L1', reason: 'bad file', title: 'A load failed', at: 'T' } } });
  assert.deepEqual(p.ran.map((e) => e.text), ['Failed']);
  assert.equal((await page.notice({ kind: 'loads.failed', id: 'n1' })).heard, false, 'a notice handed twice runs once');
  await page.paint(noticeView());
  assert.equal(told.length, 1, 'the host is told again only when the kinds change');
});

const gridView = () => ({ contract: '1.13', title: { id: 'limits' }, strip: [], keys: [], app: { name: 'risk', version: 1, page: 'limits' },
  datasets: { limits: { fields: [{ name: 'LIMIT_ID' }, { name: 'LIMIT' }], values: [['L1', 10], ['L2', 20]], key: ['LIMIT_ID'] } },
  panels: [{ id: 'limits', kind: 'grid', data: { dataset: 'limits' }, form: { edit: 'cells', bulk: 'limits.update-many', bulkMax: 50, fields: [{ id: 'LIMIT' }] } }] });

test('a bulk grid: the Save bar is Elements\' BulkBar; a cell change goes to it (drawn as typed, marked not saved); one save goes through the host', async () => {
  const sent = [], refreshed = [], { p, box } = placed();
  const host = { bulk: async (req) => { sent.push(req); return { outcome: 'sent', problems: [] }; }, refresh: async (r) => refreshed.push(r), elementLibrary: fakeLibraries() };
  const page = new AppPage({ painter: p, host });
  await page.paint(gridView());
  const ans = await p.options.host.post({ panel: 'limits', trigger: 'submit', values: { LIMIT_ID: 'L2', LIMIT: 25 } });
  assert.equal(ans.outcome, 'sent');
  const bar = box.find('data-bulk', 'limits').widget;
  assert.equal(bar.o.max, 50);
  assert.deepEqual(bar.getValue(), [{ key: 'L2', values: { LIMIT: 25 } }], 'the row key comes from the data entry (Dataset.key)');
  assert.deepEqual(p.viewModel.datasets.limits.values[1], ['L2', 25], 'the typed value in place');
  assert.match(p.viewModel.panels[0].notices[0].text, /1 row\(s\) changed: not saved yet/);
  await bar.save();
  assert.deepEqual(sent, [{ action: 'limits.update-many', panel: 'limits', records: [{ key: 'L2', values: { LIMIT: 25 } }] }]);
  assert.deepEqual(refreshed, [{ scope: 'panels', names: ['limits'] }]);
  assert.equal(bar.state, 'saved');
  assert.deepEqual(p.viewModel.datasets.limits.values[1], ['L2', 20], 'the server\'s value until its next bind says more');
});

test('a selection (each:) is made into records before the host runs the contract; an empty one runs nothing', async () => {
  const ran = [], { p } = placed();
  const vm = { contract: '1.13', title: { id: 'q' }, strip: [], keys: [], app: { name: 'access', version: 1, page: 'q' },
    datasets: { queue: { fields: [{ name: 'USER' }, { name: 'ROLES' }], values: [['ana', 'risk'], ['ben', 'ops']] } },
    panels: [{ id: 'queue', kind: 'table', select: 'multi', rowKey: 'USER', data: { dataset: 'queue' } }] };
  const page = new AppPage({ painter: p, host: { run: async (e) => { ran.push(e); return { done: true }; } } });
  await page.paint(vm);
  const effect = { do: 'host', action: 'access.set-roles-many', with: { changes: { each: 'queue', record: { user: '@.USER', roles: '@.ROLES' } } }, contract: { mode: 'write' } };
  const none = await page.runner.run([effect], { trigger: 'action' });
  assert.equal(none.ran[0].result.done, false);
  assert.equal(ran.length, 0);
  p.dispatch('elements-view:select', { panel: 'queue', keys: ['ben'] });
  await page.runner.run([effect], { trigger: 'action' });
  assert.deepEqual(ran[0].with, { changes: [{ user: 'ben', roles: 'ops' }] });
  const capped = { do: 'host', action: 'access.set-roles-many', with: { changes: { each: 'queue', record: { user: '@.USER' }, max: 1 } }, contract: { mode: 'write' } };
  p.dispatch('elements-view:select', { panel: 'queue', keys: ['ana', 'ben'] });
  const over = await page.runner.run([capped], { trigger: 'action' });
  assert.equal(over.ran[0].result.words, 'At most 1 rows at a time: 2 are selected', 'the compile\'s max is honoured');
  p.dispatch('elements-view:select', { panel: 'queue', keys: ['ben', 'zed'] });
  const lost = await page.runner.run([effect], { trigger: 'action' });
  assert.match(lost.ran[0].result.words, /1 selected row\(s\) are no longer on the page/, 'a selected key without its row refuses, never drops');
  assert.equal(ran.length, 1);
});

test('a go to another application carries app to the host, only when the view links it; its page links do too', async () => {
  const went = [], logs = [], { p } = placed();
  const vm = { contract: '1.13', title: { id: 'q' }, strip: [], keys: [], app: { name: 'ops', version: 1, page: 'q', links: ['access-review@1'] }, datasets: {},
    panels: [{ id: 't', kind: 'text', text: 'x', link: { page: 'request', app: 'access-review@1', args: { user: 'ana' } } }] };
  const page = new AppPage({ painter: p, host: { go: async (to) => { went.push(to); return { done: true }; }, pageHref: (to) => 'https://h/apps/' + (to.app || 'ops') + '/' + to.page, log: (t) => logs.push(t) } });
  await page.paint(vm);
  await page.runner.run([{ do: 'go', app: 'access-review@1', page: 'request', args: { user: 'ana' } }], { trigger: 'action' });
  assert.deepEqual(went, [{ page: 'request', args: { user: 'ana' }, app: 'access-review@1' }]);
  const refused = await page.runner.run([{ do: 'go', app: 'payroll@2', page: 'home' }], { trigger: 'action' });
  assert.equal(refused.ran[0].result.done, false);
  assert.equal(went.length, 1);
  assert.match(logs[0], /payroll@2/);
  const link = p.viewModel.panels[0].link;
  assert.equal(link.app, 'access-review@1');
  assert.equal(page.routeHref(link), 'https://h/apps/access-review@1/request');
  assert.equal(page.routeHref(Object.assign({}, link, { app: 'payroll@2' })), null);
  p.dispatch('elements-view:route', { route: link });
  await new Promise((r) => setTimeout(r, 0));
  assert.equal(went[1].app, 'access-review@1', 'a page link of another application is never opened as this one\'s page');
});

test('a move is drawn in place while the list runs, goes back with the server\'s words when refused, and "Move to…" runs one', async () => {
  const { p, box } = placed();
  let answer, during;
  const host = { run: async (e) => { during = datasetRows(p.viewModel, 'tasks').find((r) => r.ID === 't1'); return answer(e); }, refresh: async () => {} };
  const page = new AppPage({ painter: p, host });
  await page.paint(dragView());
  answer = () => ({ done: false, outcome: 'refused', words: 'The task is locked' });
  const r = await page.move('tasks', { trigger: 'move', key: 't1', to: 'done' });
  assert.equal(during.STAGE, 'done', 'pending at its target while the server is asked');
  assert.equal(r.ok, false);
  assert.equal(datasetRows(p.viewModel, 'tasks').find((x) => x.ID === 't1').STAGE, 'todo', 'back where the server has it');
  assert.equal(p.viewModel.panels[0].notices[0].text, 't1 was not moved: The task is locked');
  assert.equal((await page.move('tasks', { trigger: 'move', key: 't1', to: 'todo' })).ok, false, 'a move to where it is sends nothing');
  answer = (e) => { assert.deepEqual(e.with, { id: 't1', stage: 'doing' }); return { done: true, outcome: 'sent' }; };
  const menu = page.moveMenu('tasks', 't1');
  assert.deepEqual(menu.items.map((i) => i.textContent), ['To Doing', 'To Done', 'To Bin']);
  menu.items[0].click();
  await new Promise((res) => setTimeout(res, 0));
  assert.equal(datasetRows(p.viewModel, 'tasks').find((x) => x.ID === 't1').STAGE, 'doing', 'sent: in place until the next bind');
  await page.paint(dragView());
  assert.equal(datasetRows(p.viewModel, 'tasks').find((x) => x.ID === 't1').STAGE, 'todo', 'the next bind is the server\'s word');
  const dropped = await page.drop('bin', { type: 'task', key: 't2' });
  assert.equal(dropped.ok, true);
  assert.equal((await page.drop('bin', { type: 'person', key: 't2' })).ok, false);
  assert.ok(box.children.length >= 1);
});

test('a compiled table\'s rows are moved by the key the compiler writes on each row (Row.key); an each: over it is refused in words', { skip }, async () => {
  const c = casesOf('sutra/level-1-13/views.yaml').find((x) => x.id === 'drag-and-drop-keys');
  c.given = Object.assign({}, c.given, { tables: Object.assign({}, c.given.tables, { tasks: [{ ID: 'T1', TITLE: 'Check', STAGE: 'open' }, { ID: 'T2', TITLE: 'Sign', STAGE: 'open' }] }) });
  const vm = (await compiled(c)).actual.viewModel;
  assert.deepEqual(vm.panels[0].data.rows.map((r) => r.key), ['T1', 'T2'], 'the compiler\'s view: a table with no dataset, each row keyed');
  const { p } = placed();
  let sent, during;
  const host = { run: async (e) => { sent = e; during = p.viewModel.panels[0].data.rows.map((r) => r.key); return { done: true, outcome: 'sent' }; }, refresh: async () => {} };
  const page = new AppPage({ painter: p, host });
  await page.paint(vm);
  const r = await page.move('list', { trigger: 'reorder', key: 'T2', before: 'T1' });
  assert.equal(r.ok, true, JSON.stringify(r));
  assert.deepEqual(sent.with, { key: 'T2' }, 'the list hears the row\'s key');
  assert.deepEqual(during, ['T2', 'T1'], 'drawn in place while the server is asked');
  assert.equal((await page.move('list', { trigger: 'reorder', key: 'T9' })).ok, false, 'a key the page has no row of sends nothing');
  assert.equal((await page.move('list', { trigger: 'reorder', key: 'T1', before: 'T2' })).ok, false, 'where it is already');
  page.picks.set('list', ['T1']);
  assert.match(page.selected('list').why, /carry only their keys/);
});

test('a move dragged in the panel painter is answered by answerMove and drawn once: no pending mark or refusal note of the page\'s own', async () => {
  const { p } = placed();
  const answered = [];
  p.handle.answerMove = (panel, key, result) => answered.push([panel, key, result]);
  let reply, during;
  const host = { run: async () => { during = { stage: datasetRows(p.viewModel, 'tasks').find((r) => r.ID === 't1').STAGE, notices: p.viewModel.panels[0].notices }; return reply; }, refresh: async () => {} };
  const page = new AppPage({ painter: p, host });
  await page.paint(dragView());
  const settle = () => new Promise((res) => setTimeout(res, 0));
  reply = { done: true, outcome: 'sent' };
  p.dispatch('elements-view:move', { panel: 'tasks', key: 't1', to: 'done' });
  await settle();
  assert.deepEqual(during, { stage: 'todo', notices: undefined }, 'the painter\'s layer draws it: the page adds no drawing');
  assert.deepEqual(answered, [['tasks', 't1', {}]]);
  reply = { done: false, outcome: 'refused', words: 'The task is locked' };
  p.dispatch('elements-view:move', { panel: 'tasks', key: 't1', to: 'doing' });
  await settle();
  assert.deepEqual(answered[1], ['tasks', 't1', { refused: 'The task is locked' }]);
  assert.equal(p.viewModel.panels[0].notices, undefined, 'the words are on the item, not said a second time');
  p.dispatch('elements-view:move', { panel: 'tasks', key: 'nobody', to: 'done' });
  await settle();
  assert.equal(answered[2][1], 'nobody');
  assert.ok(answered[2][2].refused, 'a gesture the page cannot run is answered too, never left saving');
  reply = { done: true, outcome: 'sent' };
  p.dispatch('elements-view:drop', { panel: 'bin', type: 'task', key: 't2' });
  await settle();
  assert.deepEqual(answered[3], ['bin', 't2', {}]);
});
