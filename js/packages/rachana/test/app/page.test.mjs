// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// One page of an application painted (app_view.js): a page's `on` (SPEC 2.18.4, gate GU1 A2: only the list of the bind that carries the
// event runs), the effects of the fire cases replayed through the painter, page links, change requests, and every level 1.10 ViewModel and
// every page of the 60 application tasks handed to the panel painter with nothing of 1.10 left in it.
import test from 'node:test';
import assert from 'node:assert/strict';
import { AppPage, forPanelPainter, isAppView, PAGE_ROUTE } from '../../src/app_view.js';
import { tailOf, isAppEffect, TAIL_ACTION } from '../../src/app_effects.js';
import { level110, viewModels, evalApps, skip } from './cases.mjs';
import { fakePainter } from './fake_dom.mjs';

const hostRecorder = (extra) => {
  const calls = [];
  const host = Object.assign({}, ...['go', 'refresh', 'fire', 'export', 'run', 'notify', 'clipboard', 'log'].map((n) => ({ [n]: async (a) => { calls.push([n, a]); return { done: true }; } })), extra || {});
  return { calls, host };
};
const PAGE = { contract: '1.10', title: { id: 'desk-list' }, strip: [], keys: [], app: { name: 'desk', version: 1, page: 'list' },
  panels: [{ id: 'list', kind: 'table', data: { columns: ['Breach'], rows: [] }, empty: true }],
  on: { 'breach-changed': [{ do: 'refresh', scope: 'data', names: ['breaches'] }], enter: [{ do: 'set', state: 'app.state.desk', value: 'Rates' }] } };

test('a ViewModel of contract 1.10 or later is an application page; 1.9 and 1.1 are not', () => {
  assert.ok(isAppView({ contract: '1.10' }));
  assert.ok(isAppView({ contract: '1.12' }));
  assert.ok(!isAppView({ contract: '1.9' }));
  assert.ok(!isAppView({ contract: '1.1' }));
});

test('on.enter of the FIRST bind runs once; a later paint runs no on list', async () => {
  const p = fakePainter(), { host } = hostRecorder();
  const page = new AppPage({ painter: p, host });
  await page.paint(PAGE);
  assert.deepEqual(p.ran, [{ do: 'set', state: 'app.state.desk', value: 'Rates' }]);
  await page.paint(PAGE);
  assert.equal(p.ran.length, 1);
});

test('A2: an event runs only on.<name> of the bind that carries it, never the list of a plain bind', async () => {
  const p = fakePainter(), r = hostRecorder({ bind: async (req) => { r.calls.push(['bind', req]); return { on: { 'breach-changed': [] } }; } });
  const page = new AppPage({ painter: p, host: r.host });
  await page.paint(PAGE);                                         // the plain bind says refresh (evaluated without the event)
  const out = await page.hear({ name: 'breach-changed', payload: { id: 'B1', status: 'draft' } });
  assert.deepEqual(out.ran, []);
  assert.deepEqual(r.calls.find((c) => c[0] === 'bind')[1], { event: { name: 'breach-changed', payload: { id: 'B1', status: 'draft' } } });
  assert.ok(!r.calls.some((c) => c[0] === 'refresh'), 'the plain bind\'s refresh was not run');
});

test('A2: the event-bound answer\'s list runs, read by name whatever the key order', async () => {
  const p = fakePainter(), r = hostRecorder({ bind: async () => ({ viewModel: Object.assign({}, PAGE, { on: { zeta: [], 'breach-changed': [{ do: 'refresh', scope: 'data', names: ['breaches'] }], alpha: [{ do: 'go', page: 'x' }] } }) }) });
  const page = new AppPage({ painter: p, host: r.host });
  page.entered = true;
  await page.paint(PAGE);
  await page.hear({ name: 'breach-changed', payload: { status: 'submitted' } });
  assert.deepEqual(r.calls.filter((c) => c[0] !== 'log'), [['refresh', { scope: 'data', names: ['breaches'] }]]);
});

test('a host that cannot bind with an event runs nothing for it (and says so)', async () => {
  const p = fakePainter(), r = hostRecorder();
  const page = new AppPage({ painter: p, host: r.host });
  page.entered = true;
  await page.paint(PAGE);
  await page.hear({ name: 'breach-changed', payload: {} });
  assert.deepEqual(r.calls.map((c) => c[0]), ['log']);
});

test('the panel painter is handed no 1.10 field, and its host.run carries a list\'s tail back to the runner', async () => {
  const vm = Object.assign({}, PAGE, { state: [{ id: 'app.state.desk', value: 'FX', url: false, reads: [], remember: 'user' }],
    panels: [{ id: 'list', kind: 'table', data: { columns: ['Breach'], rows: [{ cells: [{ label: 'Breach', text: 'B1', route: { page: 'detail', args: { id: 'B1' } } }], on: { 'row-click': [{ do: 'set', state: 'app.state.desk', value: 'FX' }, { do: 'go', page: 'detail', args: { id: 'B1' } }] } }] } }] });
  const p = fakePainter(), r = hostRecorder({ pageHref: ({ page, args }) => `https://host.test/apps/desk/${page}?id=${args.id}` });
  const page = new AppPage({ painter: p, host: r.host });
  page.entered = true;
  await page.paint(vm);
  const out = p.viewModel;
  assert.equal(out.app, undefined);
  assert.equal(out.on, undefined);
  assert.equal(out.state[0].remember, undefined);
  const cell = out.panels[0].data.rows[0].cells[0];
  assert.deepEqual(cell.route, { route: PAGE_ROUTE + 'detail', args: { id: 'B1' } });
  assert.equal(p.options.links.route(cell.route), 'https://host.test/apps/desk/detail?id=B1');
  const list = out.panels[0].data.rows[0].on['row-click'];
  assert.equal(list[1].action, TAIL_ACTION);
  p.options.host.run(list[1], { panel: 'list', trigger: 'row-click' });
  await new Promise((res) => setTimeout(res, 0));
  assert.deepEqual(r.calls, [['go', { page: 'detail', args: { id: 'B1' } }]]);
  const ev = p.dispatch('elements-view:route', { route: cell.route });
  await new Promise((res) => setTimeout(res, 0));
  assert.ok(ev.defaultPrevented, 'a page link goes through the host\'s go');
  assert.deepEqual(r.calls[1], ['go', { page: 'detail', args: { id: 'B1' } }]);
});

test('a page link without a host address is its text (no relative address is made up)', async () => {
  const p = fakePainter(), r = hostRecorder({ pageHref: () => '/relative/detail' });
  const page = new AppPage({ painter: p, host: r.host });
  page.entered = true;
  await page.paint(PAGE);
  assert.equal(p.options.links.route({ route: PAGE_ROUTE + 'detail', args: {} }), null);
});

test('an edited row goes to the host as a change request; optimistic off paints the server\'s values at once, marked pending', async () => {
  const vm = Object.assign({}, PAGE, { on: undefined, panels: [{ id: 'limits', kind: 'table', data: { columns: ['Desk', 'Limit'], rows: [] },
    form: { key: 'desk', edit: 'cells', fields: [{ id: 'desk', type: 'text', readonly: true }, { id: 'limit', type: 'number' }], rules: [], action: 'limits.update-limit', rows: [{ key: 'FX', values: { desk: 'FX', limit: 100 } }] } }] });
  let release;
  const p = fakePainter(), r = hostRecorder({ change: (req) => { r.calls.push(['change', req]); return new Promise((res) => { release = res; }); } });
  const page = new AppPage({ painter: p, host: r.host });
  await page.paint(vm);
  const posted = p.options.host.post({ panel: 'limits', trigger: 'submit', values: { desk: 'FX', limit: 140 } });
  await new Promise((res) => setTimeout(res, 0));
  assert.deepEqual(r.calls.find((c) => c[0] === 'change')[1], { panel: 'limits', action: 'limits.update-limit', key: 'FX', values: { limit: 140 } });
  const drawn = p.viewModel.panels[0];
  assert.equal(drawn.form.rows[0].values.limit, 100, 'the server\'s value stands while the change travels');
  assert.equal(drawn.notices[0].id, 'rv-edit-pending');
  release({ outcome: 'sent', status: 'submitted' });
  const ans = await posted;
  assert.equal(ans.outcome, 'sent');
  assert.equal(p.viewModel.panels[0].notices[0].id, 'rv-edit-approval');
  assert.ok(r.calls.some((c) => c[0] === 'refresh'), 'a sent change reads the panel again');
});

test('submit from elsewhere: a flow only from its last shown step, through the host\'s flow', async () => {
  const flow = (step) => ({ id: 'f', kind: 'flow', form: { fields: [{ id: 'a' }, { id: 'b', step: 's2' }] }, data: { values: { a: 'x' }, status: 'draft', step, readonly: false, on: { submit: [{ do: 'go', page: 'detail' }] },
    steps: [{ id: 's1', label: 'One', shown: true }, { id: 's2', label: 'Two', shown: true }] } });
  const p = fakePainter(), r = hostRecorder({ flow: async (req) => { r.calls.push(['flow', req]); return { answer: { outcome: 'sent', status: 'submitted' } }; } });
  const page = new AppPage({ painter: p, host: r.host });
  page.entered = true;
  await page.paint(Object.assign({}, PAGE, { on: undefined, panels: [flow('s1')] }));
  assert.equal((await page.submit('f')).outcome, 'refused');
  await page.paint(Object.assign({}, PAGE, { on: undefined, panels: [flow('s2')] }));
  const ans = await page.submit('f');
  assert.equal(ans.outcome, 'sent');
  assert.deepEqual(r.calls.find((c) => c[0] === 'flow')[1], { op: 'send', panel: 'f', step: 's2', values: { a: 'x' } });
  assert.deepEqual(r.calls.find((c) => c[0] === 'go')[1], { page: 'detail', args: {} }, 'the flow\'s submit list ran once sent');
});

// ---- the conformance fire cases of level 1.10, replayed through the painter --------------------------------------------------------------

const listAt = (vm, step) => {                                                         // the list a trigger fires, as the panel painter finds it
  const panel = (vm.panels || []).find((x) => x.id === step.panel);
  if (!panel) return null;
  if (step.trigger === 'row-click') return panel.data.rows[step.mark || 0].on['row-click'];
  if (step.trigger === 'action') return (panel.actions || [])[step.mark || 0].effects;
  if (step.trigger === 'submit' || step.trigger === 'cancel') return (panel.data.on || {})[step.trigger] || null;
  return null;
};

test('the fire cases of level 1.10: the painter runs exactly the effects the reference runtime fired, in order', { skip }, async () => {
  const answers = (await level110()).filter((a) => a.kind === 'fire');
  assert.ok(answers.length >= 9, 'fire cases: ' + answers.length);
  let replayed = 0;
  for (const a of answers) {
    let vm = a.actual.viewModel;
    for (const [i, step] of a.c.steps.entries()) {
      const want = a.actual.steps[i].effects;
      if (step.event !== undefined) {                                                  // a page hearing enter or an event: the host binds with it (A2)
        const p = fakePainter(), r = hostRecorder({ bind: async () => ({ on: { [step.event]: want } }) });
        const page = new AppPage({ painter: p, host: r.host });
        page.entered = true;
        await page.paint(vm);
        if (step.event === 'enter') { await page.runner.run(want, {}); } else await page.hear({ name: step.event, payload: step.payload || {} });
        const seen = [...p.ran, ...r.calls.filter((c) => c[0] !== 'log').map((c) => c[1])];
        assert.equal(seen.length, want.length, a.case + ' step ' + i);
        replayed++;
      } else {
        const list = listAt(vm, step);
        if (!list || a.actual.steps[i].problems.length || step.trigger === 'next') { vm = a.actual.steps[i].viewModel; continue; }
        const values = step.values || {};
        const resolved = list.map((e) => {                                             // what the panel painter fills in from the submitted values
          if (!e.withEvent) return e;
          const out = Object.assign({}, e), into = e.do === 'go' ? 'args' : e.do === 'fire' ? 'payload' : 'with';
          out[into] = Object.assign({}, e[into] || {});
          for (const [k, f] of Object.entries(e.withEvent)) out[into][k] = values[f];
          delete out.withEvent;
          return out;
        });
        const p = fakePainter(), r = hostRecorder();
        const page = new AppPage({ painter: p, host: r.host });
        page.entered = true;
        await page.paint(vm);
        await page.runner.run(resolved, { panel: step.panel, trigger: step.trigger });
        const seen = [];
        for (const e of resolved) seen.push(isAppEffect(e) ? r.calls.find((c) => c[1] && (c[1].page === e.page || c[1].name === e.name || c[1] === e.text || (c[0] === 'run' && c[1].action === e.action))) && e : p.ran.find((x) => x === e));
        const strip = (e) => { const o = Object.assign({}, e); delete o.withEvent; return o; };
        assert.deepEqual(seen.map(strip), want.map(strip), a.case + ' step ' + i);
        replayed++;
      }
      vm = a.actual.steps[i].viewModel;
    }
  }
  assert.ok(replayed >= 8, 'steps replayed: ' + replayed);
});

// ---- every level 1.10 ViewModel and every page of the 60 tasks, handed to the panel painter ----------------------------------------------

const leftovers = (vm) => {
  const found = [];
  const walk = (v, path) => {
    if (Array.isArray(v)) { v.forEach((x, i) => walk(x, path + '/' + i)); return; }
    if (v === null || typeof v !== 'object') return;
    if (typeof v.do === 'string' && (isAppEffect(v) || v.contract !== undefined)) found.push(path + ' effect ' + v.do);
    if (typeof v.page === 'string' && v.route === undefined && path.match(/route$/)) found.push(path + ' page link');
    for (const k of ['scenario', 'whatIf', 'preview']) if (k in v) found.push(path + '/' + k);
    if ('remember' in v && /^\/state\/\d+$/.test(path)) found.push(path + '/remember');      // a control's remember (1.2) stays
    for (const k of Object.keys(v)) walk(v[k], path + '/' + k);
  };
  walk(vm, '');
  if (vm.app !== undefined) found.push('/app');
  if (vm.on !== undefined) found.push('/on');
  return found;
};

test('every ViewModel of the level 1.10 cases is painted with nothing of 1.10 left for the panel painter', { skip }, async () => {
  const vms = viewModels(await level110());
  assert.ok(vms.length >= 30, 'ViewModels: ' + vms.length);
  for (const { from, vm } of vms) {
    const p = fakePainter(), page = new AppPage({ painter: p, host: hostRecorder().host });
    page.entered = true;
    await page.paint(vm);
    assert.deepEqual(leftovers(p.viewModel), [], from);
    const { tails } = forPanelPainter(vm);
    for (const t of tails.values()) assert.ok(t.effects.length && isAppEffect(t.effects[0]), from);
  }
});

test('every page of the 60 application tasks compiles to a ViewModel the painter paints, and every AppView gives a navigation model', { skip }, async () => {
  const { navModel } = await import('../../src/app_shell.js');
  const pages = await evalApps();
  const tasks = new Set(pages.map((x) => x.task));
  assert.equal(tasks.size, 60);
  const failed = [];
  for (const x of pages) {
    if (!x.app.appView) { failed.push(x.task + ' app ' + JSON.stringify(x.app).slice(0, 200)); continue; }
    navModel(x.app.appView, { page: x.app.appView.start });
    if (!x.actual.viewModel) { failed.push(x.task + '/' + x.page + ' ' + JSON.stringify(x.actual).slice(0, 200)); continue; }
    const p = fakePainter(), page = new AppPage({ painter: p, host: hostRecorder().host });
    page.entered = true;
    await page.paint(x.actual.viewModel);
    const left = leftovers(p.viewModel);
    if (left.length) failed.push(x.task + '/' + x.page + ' ' + left.join(', '));
  }
  assert.deepEqual(failed, []);
});

test('tailOf never answers a carrier of another view', () => {
  const a = forPanelPainter({ panels: [{ id: 'p', kind: 'table', actions: [{ id: 'x', effects: [{ do: 'go', page: 'a' }] }] }] });
  const b = forPanelPainter({ panels: [{ id: 'p', kind: 'table', actions: [{ id: 'x', effects: [{ do: 'go', page: 'b' }] }] }] });
  const carrierA = a.vm.panels[0].actions[0].effects[0];
  assert.equal(tailOf(carrierA, b.tails), null);
  assert.equal(tailOf(carrierA, a.tails).effects[0].page, 'a');
});
