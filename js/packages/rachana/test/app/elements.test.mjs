// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Element panels in the painter (SPEC 2.19.9, ViewModel contract 1.11): the elements pin against the loaded release, the options an element
// is handed (data places filled from the datasets), two-way binds, `on` lists with the event's detail, and the placeholder (alt and why).
// The views are written as the compiler writes them (conformance sutra/level-1-11/elements); the drawing is checked on a small document.
import test from 'node:test';
import assert from 'node:assert/strict';
import { pinProblem, elementOptions, bindWrites, bindTarget, detailAt, plainData, setAt, elementKind, elementKinds, isElementKind, stateValue } from '../../src/app_elements.js';
import { AppPage, forPanelPainter, registerKinds, PAINTER_CONTRACT } from '../../src/app_view.js';
import { fakeDocument, fakePainter } from './fake_dom.mjs';

const settle = async () => { for (let i = 0; i < 5; i++) await new Promise((r) => setTimeout(r, 0)); };
const PIN = { elementsVersion: '5.0.0', manifestVersion: 1, schemaSubset: 1, schemas: { 'drishti-grid-view/drishti_options.schema.json': '5eba8de965d4eed0b8443f70a051ad0a4fd81ea0e5971edf862498921766e39a' } };
const LOADED = Object.assign({}, PIN, { schemas: Object.assign({ 'drishti-chart-core/drishti_options.schema.json': 'aa'.repeat(32) }, PIN.schemas) });
const GRID = { kind: 'el.grid', options: { columns: [{ field: 'DESK' }, { field: 'PNL', type: 'number' }], pivot: { rows: ['DESK'], values: [{ colId: 'PNL', agg: 'sum' }] }, density: 'compact', title: 'Desks of FX' }, alt: 'A table of figures',
  on: { 'drill-through': [{ do: 'set', state: 'picked', event: 'context.coords.DESK' }] }, tag: 'drishti-grid', library: 'drishti-grid-view', data: [{ path: 'rows', shape: 'rows', dataset: 'pnl' }] };
const DATASETS = { pnl: [{ $i: 0, DESK: 'FX', PNL: 1.5 }, { $i: 1, DESK: 'Rates', PNL: -2 }], band: [{ $i: 0, green: 10, amber: 20 }], nodes: [{ id: 'A' }], edges: [{ source: 'A', target: 'B' }] };
const rowsOf = async (n) => DATASETS[n] || [];

/** The context the panel painter gives a kind: its document, fire, hooks and datasets. */
function ctxOf(o) {
  const fired = [], hooks = Object.assign({ elementsPin: () => null }, o && o.hooks);
  const ctx = { doc: (o && o.doc) || fakeDocument(), messages: {}, fired,
    fire: async (id, trigger, mark, values) => { fired.push({ id, trigger, mark, values }); return { effects: [], problems: [] }; },
    hook: (n) => (typeof hooks[n] === 'function' ? hooks[n] : null),
    dataset: (n) => (DATASETS[n] ? { rows: async () => DATASETS[n] } : null),
    library: (o && o.library) || undefined };
  return ctx;
}

test('the elements pin: the same release passes; another version, manifest, subset or schema file is said in words', () => {
  assert.equal(pinProblem(PIN, LOADED), null);
  assert.equal(pinProblem(null, LOADED), null, 'a view without element panels has no pin');
  assert.match(pinProblem(PIN, Object.assign({}, LOADED, { elementsVersion: '5.1.0' })), /made for Elements 5\.0\.0; this page has 5\.1\.0/);
  assert.match(pinProblem(PIN, Object.assign({}, LOADED, { manifestVersion: 2 })), /manifest 1.*manifest 2/);
  assert.match(pinProblem(PIN, Object.assign({}, LOADED, { schemaSubset: 2 })), /schema subset/);
  assert.match(pinProblem(PIN, Object.assign({}, LOADED, { schemas: { 'drishti-grid-view/drishti_options.schema.json': 'bb'.repeat(32) } })), /another release of drishti-grid-view/);
  assert.match(pinProblem(PIN, Object.assign({}, LOADED, { schemas: {} })), /another release of drishti-grid-view/, 'a file the page lacks');
  assert.equal(pinProblem(PIN, { elementsVersion: '5.0.0' }), null, 'a page that knows only the version: the version decides');
  assert.match(pinProblem(PIN, null), /cannot tell which Elements release/);
});

test('the options an element is handed: a deep copy of the bind\'s options with each data place filled (rows, record, a type\'s parts, a dotted path)', async () => {
  const d = { options: { spec: { kind: 'bar', x: 'DESK' }, title: 'T' }, data: [{ path: 'spec.data', shape: 'rows', dataset: 'pnl' }, { path: 'grandTotal', shape: 'record', dataset: 'band' },
    { path: 'data', shape: 'GraphData', parts: { nodes: 'nodes', edges: 'edges' } }, { path: 'missing', shape: 'rows', dataset: 'nope' }] };
  const o = await elementOptions(d, rowsOf);
  assert.deepEqual(o.spec, { kind: 'bar', x: 'DESK', data: [{ DESK: 'FX', PNL: 1.5 }, { DESK: 'Rates', PNL: -2 }] }, 'rows at the path, without the painter\'s place mark');
  assert.deepEqual(o.grandTotal, { green: 10, amber: 20 });
  assert.deepEqual(o.data, { edges: [{ source: 'A', target: 'B' }], nodes: [{ id: 'A' }] });
  assert.deepEqual(o.missing, [], 'a dataset the view lacks: no rows');
  assert.equal(d.options.spec.data, undefined, 'the view is not changed');
});

test('a data path never reaches a prototype', async () => {
  assert.equal(setAt({}, '__proto__.polluted', 1), false);
  assert.equal(setAt({}, 'a.constructor', 1), false);
  await elementOptions({ options: {}, data: [{ path: '__proto__.polluted', shape: 'rows', dataset: 'pnl' }] }, rowsOf);
  assert.equal({}.polluted, undefined);
});

test('a detail is plain data: live objects, functions and cycles are left out', () => {
  class Grid { constructor() { this.x = 1; } }
  const cyc = { a: 1 }; cyc.self = cyc;
  assert.deepEqual(plainData({ grid: new Grid(), f: () => 1, n: NaN, list: [1, 'a', true, null], deep: { k: 'v' } }), { n: null, list: [1, 'a', true, null], deep: { k: 'v' } });
  const c = plainData(cyc);
  assert.equal(c.a, 1);
  assert.equal(detailAt({ context: { kind: 'pivot', coords: { DESK: 'FX' } } }, 'context.coords.DESK'), 'FX');
  assert.equal(detailAt({ context: {} }, 'context.__proto__'), null);
  assert.deepEqual(detailAt({ value: 3 }, '.'), { value: 3 });
});

test('binds: the detail field into the state, as a set; a value that is no state value is not written', () => {
  const binds = [{ prop: 'value', event: 'moved', detail: 'value', state: 'state.scale' }, { prop: 'picked', event: 'change', detail: 'value', state: 'app.state.desk' }];
  assert.deepEqual(bindWrites(binds, 'moved', { value: 250 }), [{ do: 'set', state: 'scale', value: 250 }]);
  assert.deepEqual(bindWrites(binds, 'change', { value: ['FX', 'Rates'] }), [{ do: 'set', state: 'app.state.desk', value: ['FX', 'Rates'] }]);
  assert.deepEqual(bindWrites(binds, 'change', { value: { a: 1 } }), [], 'an object is no state value');
  assert.deepEqual(bindWrites(binds, 'moved', {}), [{ do: 'set', state: 'scale', value: null }], 'an absent field writes the empty value');
  assert.deepEqual(bindWrites(binds, 'other', { value: 1 }), []);
  assert.equal(bindTarget('ctl.region'), null);
  assert.ok(stateValue('2026-01-15') && stateValue(null) && !stateValue([null]) && !stateValue(Infinity));
});

test('an element panel: the custom element of the view with its options and data; its alt read by assistive technology', async () => {
  const body = fakeDocument().createElement('div'), ctx = ctxOf();
  const inst = elementKind.paint(body, { id: 'board', kind: 'el.grid', data: GRID }, ctx);
  await inst.ready;
  const grid = body.children[0];
  assert.equal(grid.tagName, 'DRISHTI-GRID');
  assert.equal(grid.getAttribute('data-element-panel'), 'board');
  assert.equal(grid.getAttribute('aria-label'), 'A table of figures');
  assert.equal(grid.options.density, 'compact');
  assert.deepEqual(grid.options.rows, [{ DESK: 'FX', PNL: 1.5 }, { DESK: 'Rates', PNL: -2 }]);
});

test('an element\'s event runs the panel\'s on list through the panel painter\'s fire, with the detail as plain data', async () => {
  const body = fakeDocument().createElement('div'), ctx = ctxOf();
  await elementKind.paint(body, { id: 'board', kind: 'el.grid', data: GRID }, ctx).ready;
  class Live {}
  body.children[0].dispatch('drishti:drill-through', { context: { kind: 'pivot', coords: { DESK: 'FX' } }, rows: 3, grid: new Live() });
  await settle();
  assert.deepEqual(ctx.fired, [{ id: 'board', trigger: 'drill-through', mark: 0, values: { context: { kind: 'pivot', coords: { DESK: 'FX' } }, rows: 3 } }]);
  body.children[0].dispatch('drishti:copied', { text: 'x' });
  await settle();
  assert.equal(ctx.fired.length, 1, 'an event without a list runs nothing');
});

test('a bound property: the bind\'s event writes the state through the page, then the event\'s own list runs', async () => {
  const writes = [], body = fakeDocument().createElement('div');
  const ctx = ctxOf({ hooks: { elementSet: async (effects, where) => { writes.push({ effects, where }); } } });
  const d = { kind: 'el.test-dial', options: { max: 1000, value: 250 }, alt: 'The scale', tag: 'drishti-test-dial', library: 'drishti-test-kit',
    bind: [{ prop: 'value', event: 'moved', detail: 'value', state: 'state.scale' }], on: { moved: [{ do: 'notify', text: 'moved' }] } };
  await elementKind.paint(body, { id: 'dial', kind: 'el.test-dial', data: d }, ctx).ready;
  assert.equal(body.children[0].options.value, 250, 'the property set from the state (the bind wrote it into the options)');
  body.children[0].dispatch('drishti:moved', { value: 400 });
  await settle();
  assert.deepEqual(writes, [{ effects: [{ do: 'set', state: 'scale', value: 400 }], where: { panel: 'dial', trigger: 'moved' } }]);
  assert.deepEqual(ctx.fired.map((f) => f.trigger), ['moved']);
});

test('a nested element\'s event that bubbles to the panel\'s node writes no bind and runs no list (gate GB)', async () => {
  const writes = [], body = fakeDocument().createElement('div');
  const ctx = ctxOf({ hooks: { elementSet: async (effects, where) => { writes.push({ effects, where }); } } });
  const d = { kind: 'el.test-dial', options: { max: 1000, value: 250 }, alt: 'The scale', tag: 'drishti-test-dial', library: 'drishti-test-kit',
    bind: [{ prop: 'value', event: 'moved', detail: 'value', state: 'state.scale' }], on: { moved: [{ do: 'notify', text: 'moved' }] } };
  await elementKind.paint(body, { id: 'dial', kind: 'el.test-dial', data: d }, ctx).ready;
  const panelNode = body.children[0], nested = panelNode.ownerDocument.createElement('drishti-other-dial');
  panelNode.appendChild(nested);
  panelNode.dispatch('drishti:moved', { value: 999 }, nested);
  await settle();
  assert.deepEqual(writes, [], 'no bind written from a nested element');
  assert.deepEqual(ctx.fired, [], 'no list run for a nested element');
  panelNode.dispatch('drishti:moved', { value: 400 });
  await settle();
  assert.equal(writes.length, 1, 'its own event still writes');
});

test('a pin that differs from the loaded release: the panel is its alt and one line that says why; no element is placed', async () => {
  const body = fakeDocument().createElement('div');
  const ctx = ctxOf({ hooks: { elementsPin: () => 'This panel was made for Elements 5.0.0; this page has 4.2.1' } });
  await elementKind.paint(body, { id: 'board', kind: 'el.grid', data: GRID }, ctx).ready;
  assert.equal(body.all((n) => n.tagName === 'DRISHTI-GRID').length, 0);
  assert.equal(body.find('role', 'note').textContent, 'A table of figuresThis panel was made for Elements 5.0.0; this page has 4.2.1');
});

test('a tag that is no custom element name, or a library that cannot load, is refused with the alt', async () => {
  for (const tag of ['script', 'img', 'drishti-grid onclick', 'Drishti-Grid']) {
    const body = fakeDocument().createElement('div');
    await elementKind.paint(body, { id: 'p', kind: 'el.x', data: Object.assign({}, GRID, { tag }) }, ctxOf()).ready;
    assert.equal(body.children.length, 1);
    assert.equal(body.children[0].getAttribute('role'), 'note', tag);
    assert.match(body.textContent, /cannot place/);
  }
  const doc = fakeDocument([]), body = doc.createElement('div');
  await elementKind.paint(body, { id: 'p', kind: 'el.grid', data: GRID }, ctxOf({ doc, library: async () => { throw new Error('offline'); } })).ready;
  assert.match(body.textContent, /The library drishti-grid-view could not be loaded/);
  const doc2 = fakeDocument([]), body2 = doc2.createElement('div'), asked = [];
  await elementKind.paint(body2, { id: 'p', kind: 'el.grid', data: GRID }, ctxOf({ doc: doc2, library: async (n) => { asked.push(n); doc2.defaultView.customElements.define('drishti-grid'); } })).ready;
  assert.deepEqual(asked, ['drishti-grid-view']);
  assert.equal(body2.children[0].tagName, 'DRISHTI-GRID', 'the library loaded defines the element');
});

test('words from the view are text, never markup', async () => {
  const body = fakeDocument().createElement('div');
  const evil = '<img src=x onerror="alert(1)">';
  await elementKind.paint(body, { id: 'p', kind: 'el.grid', data: Object.assign({}, GRID, { alt: evil }) }, ctxOf({ hooks: { elementsPin: () => evil } })).ready;
  assert.equal(body.all((n) => n.tagName === 'IMG').length, 0);
  assert.ok(body.outerHTML.includes('&lt;img src=x onerror="alert(1)">'));
});

test('update: the same element takes new options; another tag draws again', async () => {
  const body = fakeDocument().createElement('div'), ctx = ctxOf();
  const inst = elementKind.paint(body, { id: 'board', kind: 'el.grid', data: GRID }, ctx);
  await inst.ready;
  const first = body.children[0];
  await inst.update({ id: 'board', data: Object.assign({}, GRID, { options: Object.assign({}, GRID.options, { density: 'terminal' }) }) });
  assert.equal(body.children[0], first);
  assert.equal(first.options.density, 'terminal');
  await inst.update({ id: 'board', data: Object.assign({}, GRID, { tag: 'drishti-chart', library: 'drishti-chart-core' }) });
  assert.equal(body.children[0].tagName, 'DRISHTI-CHART');
  inst.dispose();
  assert.equal(body.children.length, 0);
});

test('the application page registers each Elements kind its view places, checks the pin and runs a bind\'s writes as the page\'s', async () => {
  assert.equal(PAINTER_CONTRACT, '1.13');
  const kinds = [], views = { registerKind: (n) => kinds.push(n) };
  const vm = { contract: '1.11', panels: [{ id: 'board', kind: 'host', data: GRID }, { id: 'g', kind: 'group', data: { panels: [{ id: 'd', kind: 'host', data: { kind: 'el.date', options: {}, alt: 'a day' } }] } }],
    state: [{ id: 'picked', value: null, url: false, reads: null }], datasets: {}, elements: PIN };
  assert.deepEqual(elementKinds(vm), ['el.grid', 'el.date']);
  assert.ok(isElementKind('el.grid') && !isElementKind('el.') && !isElementKind('grid'));
  const p = fakePainter();
  const page = new AppPage({ painter: p, host: {}, views, elements: LOADED });
  await page.paint(vm);
  assert.deepEqual(kinds, ['flow', 'code', 'progress', 'rachana-form', 'el.grid', 'el.date']);
  registerKinds(views, vm);
  assert.equal(kinds.length, 6, 'each kind once');
  assert.equal(p.options.host.elementsPin(), null);
  assert.equal(p.viewModel.elements, undefined, 'the panel painter is not handed the pin');
  await p.options.host.elementSet([{ do: 'set', state: 'picked', value: 'FX' }], { panel: 'board', trigger: 'drill-through' });
  assert.deepEqual(p.ran, [{ do: 'set', state: 'picked', value: 'FX' }]);
  const other = new AppPage({ painter: fakePainter(), host: { elements: () => ({ elementsVersion: '4.2.1' }) }, views });
  await other.paint(vm);
  assert.match(other.pinProblem(), /made for Elements 5\.0\.0; this page has 4\.2\.1/);
  assert.equal(forPanelPainter(vm).vm.elements, undefined);
  const paged = { contract: '1.11', panels: [{ id: 'g', kind: 'host', data: Object.assign({}, GRID, { options: { pagination: { page: '2' } } }) }, { id: 't', kind: 'table', data: { link: { page: 'detail' } } }] };
  const handed = forPanelPainter(paged).vm;
  assert.deepEqual(handed.panels[0].data.options, { pagination: { page: '2' } }, 'an element\'s options are never read as page links');
  assert.deepEqual(handed.panels[1].data.link, { route: 'rachana-app-page:detail' });
});
