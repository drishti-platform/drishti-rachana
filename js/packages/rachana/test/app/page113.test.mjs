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
import { progressView, noticeView, dragView, UPLOAD_FIELD, REPLY } from './level113_views.mjs';

const placed = () => { const p = fakePainter(), box = p.ownerDocument.createElement('div'); box.appendChild(p); return { p, box }; };

test('the page registers progress and the 1.13 form kind and hands the panel painter the job, upload and picker hooks', async () => {
  const kinds = [], views = { registerKind: (n) => kinds.push(n) };
  const { p } = placed();
  const host = { jobCancel: async () => ({ done: true }), upload: async () => REPLY, pickFiles: async () => [] };
  const page = new AppPage({ painter: p, host, views });
  await page.paint(progressView());
  assert.ok(kinds.includes('progress') && kinds.includes(APP_FORM_KIND));
  assert.equal(p.viewModel.panels[0].kind, 'progress');
  assert.equal(typeof p.options.host.jobCancel, 'function');
  assert.equal(typeof p.options.host.upload, 'function');
  assert.equal(typeof p.options.host.pickFiles, 'function');
  assert.equal(registerKinds(null, null), false, 'no panel painter library: nothing registered');
});

const formView = () => ({ contract: '1.13', title: { id: 'load' }, strip: [], keys: [], app: { name: 'ops', version: 1, page: 'load' }, datasets: {},
  panels: [{ id: 'load', kind: 'form', form: { submitLabel: 'Load', fields: [UPLOAD_FIELD,
    { id: 'lines', label: 'Lines', type: 'rows', rows: { min: 1, max: 5, fields: [{ id: 'account', type: 'text', required: true }, { id: 'amount', type: 'money' }] } }] },
    on: { submit: [{ do: 'host', action: 'loads.run', withEvent: { file: 'values.file' }, contract: { mode: 'job' } }] } }] });

test('a form with upload and rows fields goes to the 1.13 form kind; a send carries the handle and the records through the panel painter', async () => {
  const out = forPanelPainter(formView()).vm;
  assert.equal(out.panels[0].kind, APP_FORM_KIND);
  assert.equal(out.panels[0].formKind, 'form');
  const doc = fakeDocument(), body = doc.createElement('div'), fired = [];
  const ctx = { doc, hook: (n) => ({ upload: async () => REPLY })[n] || null, fire: async (id, trigger, mark, values) => { fired.push({ id, trigger, values }); return { problems: [{ field: 'lines[0].amount', message: 'An amount is needed' }, { message: 'Try later' }] }; } };
  const k = appFormKind.paint(body, out.panels[0], ctx);
  await k.ready;
  const held = await k.send();
  assert.equal(held.outcome, 'refused', 'no file yet and no row: the send is held');
  assert.equal(fired.length, 0);
  await k.upload('file').add([{ name: 'trades.jsonl.gz', size: 10 }]).sending[0];
  k.rows('lines').add(); k.rows('lines').set(0, 'account', 'cash');
  await k.send();
  assert.deepEqual(fired, [{ id: 'load', trigger: 'submit', values: { file: 'h-7f3a', lines: [{ account: 'cash' }] } }]);
  assert.deepEqual(k.rows('lines').server, [{ row: 0, field: 'amount', message: 'An amount is needed' }]);
  assert.match(body.textContent, /Try later/);
  assert.equal(JSON.stringify(k.values()).indexOf('ab'.repeat(32)), -1, 'the reply\'s hash never reaches the values');
  k.dispose();
});

test('a notice is heard through the host\'s bind; the page tells the host the kinds it listens to', async () => {
  const told = [], bound = [], { p } = placed();
  const host = { notices: (kinds) => told.push(kinds), bind: async (req) => { bound.push(req); return { on: noticeView().on }; } };
  const page = new AppPage({ painter: p, host });
  await page.paint(noticeView());
  assert.deepEqual(told, [['approvals.waiting', 'loads.failed']]);
  const heard = await page.notice({ kind: 'loads.failed', id: 'n1', title: 'A load failed', fields: { load: 'L1', reason: 'bad file' } });
  assert.equal(heard.heard, true);
  assert.deepEqual(bound[0].notice.fields, { load: 'L1', reason: 'bad file' });
  assert.deepEqual(p.ran.map((e) => e.text), ['Failed']);
  assert.equal((await page.notice({ kind: 'loads.failed', id: 'n1' })).heard, false, 'a notice handed twice runs once');
  await page.paint(noticeView());
  assert.equal(told.length, 1, 'the host is told again only when the kinds change');
});

const gridView = () => ({ contract: '1.13', title: { id: 'limits' }, strip: [], keys: [], app: { name: 'risk', version: 1, page: 'limits' },
  datasets: { limits: { fields: [{ name: 'LIMIT_ID' }, { name: 'LIMIT' }], values: [['L1', 10], ['L2', 20]], key: ['LIMIT_ID'] } },
  panels: [{ id: 'limits', kind: 'grid', data: { dataset: 'limits', rowKey: 'LIMIT_ID' }, form: { edit: 'cells', bulk: 'limits.update-many', bulkMax: 50, fields: [{ id: 'LIMIT' }] } }] });

test('a bulk grid: a cell change is held (drawn as typed, marked not saved), the Save bar counts it, one save goes through the host', async () => {
  const sent = [], refreshed = [], { p, box } = placed();
  const host = { bulk: async (req) => { sent.push(req); return { outcome: 'sent', problems: [] }; }, refresh: async (r) => refreshed.push(r) };
  const page = new AppPage({ painter: p, host });
  await page.paint(gridView());
  const ans = await p.options.host.post({ panel: 'limits', trigger: 'submit', values: { LIMIT_ID: 'L2', LIMIT: 25 } });
  assert.equal(ans.outcome, 'sent');
  assert.deepEqual(p.viewModel.datasets.limits.values[1], ['L2', 25], 'the typed value in place');
  assert.match(p.viewModel.panels[0].notices[0].text, /1 row\(s\) changed: not saved yet/);
  const bar = box.find('data-bulk', 'limits');
  assert.ok(bar && !bar.hasAttribute('hidden'));
  assert.equal(bar.find('class', 'rv-bulk-count').textContent, '1 row(s) changed');
  bar.find('class', 'dv-btn dv-btn-primary rv-bulk-save').click();
  await new Promise((r) => setTimeout(r, 0));
  assert.deepEqual(sent, [{ action: 'limits.update-many', panel: 'limits', records: [{ key: 'L2', values: { LIMIT: 25 } }] }]);
  assert.deepEqual(refreshed, [{ scope: 'panels', names: ['limits'] }]);
  assert.ok(bar.hasAttribute('hidden'), 'nothing held after a sent save');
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
