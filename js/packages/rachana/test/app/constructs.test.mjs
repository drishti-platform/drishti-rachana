// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The constructs of level 1.10 in the painter, one by one: a flow (SPEC 2.18.5), what-if marks and the preview (2.18.8), edits as change
// requests (2.18.7). The flow's ViewModels are the compiler's (the conformance cases through the tools bundle); the drawing is checked on a
// small document (fake_dom.mjs) and pinned as a snapshot.
import test from 'node:test';
import assert from 'node:assert/strict';
import { flowView, flowKind, fieldText } from '../../src/app_flow.js';
import { markScenarios, previewDataset, runtimeEvaluate, sameInputs, WhatIfClock, scenarioPanels } from '../../src/app_whatif.js';
import { ChangeRequests, editOf, serverRow } from '../../src/app_edit.js';
import { casesOf, answer, bundle, skip } from './cases.mjs';
import { fakeDocument } from './fake_dom.mjs';

const flowCase = async (id) => {
  const c = casesOf('sutra/level-1-10/flows.yaml').find((x) => x.id === id) || casesOf('sutra/level-1-10/flows.yaml')[0];
  const a = await answer(c);
  return a.actual.viewModel.panels.find((p) => p.kind === 'flow');
};

test('a flow as data: every fact is the bind\'s (shown steps, current step, fields of the step, read only, status)', { skip }, async () => {
  const p = await flowCase('a-flow-starts-on-its-first-step');
  const v = flowView(p);
  assert.equal(v.status, 'draft');
  assert.equal(v.current, 'what');
  assert.ok(v.first && !v.last && !v.canSend);
  assert.deepEqual(v.fields.map((f) => f.id), ['cause', 'note']);
  assert.deepEqual(v.steps.map((s) => s.id), ['what', 'action', 'review']);
});

test('a step the bind says is not shown is skipped; a current step that is not shown falls to the first shown', () => {
  const p = { id: 'f', kind: 'flow', form: { fields: [{ id: 'a', step: 's1' }, { id: 'b', step: 's2' }, { id: 'c', step: 's3', shown: false }] },
    data: { values: {}, status: 'draft', step: 's2', readonly: false, steps: [{ id: 's1', label: 'One', shown: true }, { id: 's2', label: 'Two', shown: false }, { id: 's3', label: 'Three', shown: true }] } };
  const v = flowView(p);
  assert.deepEqual(v.steps.map((s) => s.id), ['s1', 's3']);
  assert.equal(v.current, 's1');
  assert.deepEqual(v.fieldsOf('s3').map((f) => f.id), [], 'a field the bind hides is not asked');
});

test('the last shown step sends; a read-only status offers no send', () => {
  const base = { id: 'f', kind: 'flow', form: { fields: [{ id: 'a' }, { id: 'b', step: 's2' }] }, data: { values: { a: 'x' }, status: 'draft', step: 's2', readonly: false, steps: [{ id: 's1', label: 'One', shown: true }, { id: 's2', label: 'Two', shown: true }] } };
  assert.ok(flowView(base).canSend);
  const ro = JSON.parse(JSON.stringify(base));
  ro.data.readonly = true; ro.data.status = 'submitted';
  assert.ok(!flowView(ro).canSend);
  assert.deepEqual(flowView(base).fieldsOf('s1').map((f) => f.id), ['a'], 'a field naming no step is on the first');
});

test('a field\'s value in words: an option\'s label, nothing given is the empty mark', () => {
  const f = { options: [{ value: 'hedge', label: 'Hedge it' }] };
  assert.equal(fieldText(f, 'hedge'), 'Hedge it');
  assert.equal(fieldText(f, null), 'Not given');
  assert.equal(fieldText({}, ['a', 'b']), 'a, b');
});

const fakeCtx = (doc, calls) => ({
  doc, messages: {}, emit: () => {},
  library: async () => ({ Form: class { constructor(el, o) { this.o = o; calls.form = o; el.setAttribute('data-form-fields', Object.keys(o.schema.properties).join(',')); } destroy() {} } }),
  hook: (n) => (n === 'flow' ? async (req) => { calls.push(req); return {}; } : n === 'flowDraft' ? (req) => (req.op === 'get' ? null : null) : null)
});

test('the flow kind draws a stepper and the current step\'s fields; Next asks the host to move (snapshot)', { skip }, async () => {
  const p = await flowCase('a-flow-starts-on-its-first-step');
  const doc = fakeDocument(), body = doc.createElement('div'), calls = [];
  const inst = flowKind.paint(body, p, fakeCtx(doc, calls));
  await new Promise((r) => setTimeout(r, 0));
  const steps = body.all((n) => n.tagName === 'LI');
  assert.deepEqual(steps.map((s) => s.getAttribute('data-step')), ['what', 'action', 'review']);
  assert.equal(steps[0].getAttribute('aria-current'), 'step');
  assert.equal(body.find('data-form-fields').getAttribute('data-form-fields'), 'cause,note');
  assert.equal(calls.form.submitLabel, 'Next');
  await calls.form.onSubmit({ cause: 'new-trade' });
  assert.deepEqual(calls[0], { op: 'next', panel: 'propose', step: 'what', values: { cause: 'new-trade', note: null, kind: null } });
  assert.equal(body.find('data-flow').getAttribute('data-status'), 'draft');
  const sent = await inst.send();
  assert.ok(sent.problems.length, 'a flow is sent only from its last step');
  assert.equal(body.all(() => true).filter((n) => n.tagName === 'BUTTON').map((b) => b.textContent).join('|'), 'Cancel', 'no Back on the first step');
});

test('a read-only flow draws every shown step\'s values with the status and no send (snapshot)', () => {
  const p = { id: 'f', kind: 'flow', form: { fields: [{ id: 'cause', label: 'Cause', options: [{ value: 'new-trade', label: 'New trade' }] }, { id: 'kind', label: 'Action', step: 's2' }, { id: 'pw', label: 'Secret', type: 'password', step: 's2' }] },
    data: { values: { cause: 'new-trade', kind: null, pw: null }, status: 'submitted', step: 's1', readonly: true, steps: [{ id: 's1', label: 'What', shown: true }, { id: 's2', label: 'Action', shown: true }] } };
  const doc = fakeDocument(), body = doc.createElement('div');
  flowKind.paint(body, p, fakeCtx(doc, []));
  assert.equal(body.outerHTML, '<div><div class="rv-flow" data-flow="f" data-status="submitted" data-step="s1" data-readonly><div class="rv-flow-head"><span class="rv-flow-status dv-chip dv-t-accent" data-status="submitted">Status: submitted</span><span class="rv-flow-count">Step 1 of 2</span></div><ol class="rv-steps" aria-label="f"><li class="rv-step rv-step-now" data-step="s1" aria-current="step">What</li><li class="rv-step" data-step="s2">Action</li></ol><div class="rv-flow-problems" role="alert" hidden></div><p class="rv-flow-ro">Read only in this status</p><section class="rv-flow-section" data-step="s1"><h4>What</h4><dl class="rv-flow-values"><dt>Cause</dt><dd data-field="cause">New trade</dd></dl></section><section class="rv-flow-section" data-step="s2"><h4>Action</h4><dl class="rv-flow-values"><dt>Action</dt><dd data-field="kind">Not given</dd><dt>Secret</dt><dd data-field="pw"></dd></dl></section></div></div>');
  assert.equal(body.all((n) => n.tagName === 'BUTTON').length, 0);
});

test('a later level\'s status word is drawn as it is (an open set)', () => {
  const p = { id: 'f', kind: 'flow', form: { fields: [] }, data: { values: {}, status: 'escalated', step: 'a', readonly: true, steps: [{ id: 'a', label: 'A', shown: true }, { id: 'b', label: 'B', shown: true }] } };
  const doc = fakeDocument(), body = doc.createElement('div');
  flowKind.paint(body, p, fakeCtx(doc, []));
  assert.match(body.outerHTML, /dv-t-muted" data-status="escalated">Status: escalated/);
});

test('what-if: a scenario panel gets the scenario mark; the 1.10 fields are taken off for the panel painter', () => {
  const vm = { panels: [{ id: 'c', kind: 'chart', data: { dataset: 'pnl' }, scenario: true }, { id: 't', kind: 'table', data: {} }],
    datasets: { pnl: { fields: [{ name: 'desk' }], values: [['FX']], whatIf: { action: 'risk.shock-pnl', inputs: { s: 25 }, every: 500 }, preview: true } } };
  const out = markScenarios(vm);
  assert.deepEqual(out.panels[0].notices.map((n) => n.id), ['rv-scenario', 'rv-preview']);
  assert.equal(out.panels[0].scenario, undefined);
  assert.equal(out.panels[1].notices, undefined);
  assert.equal(out.datasets.pnl.whatIf, undefined);
  assert.equal(out.datasets.pnl.preview, undefined);
  assert.deepEqual(scenarioPanels(vm), ['c']);
  assert.equal(vm.panels[0].scenario, true, 'the view given is not changed');
});

test('a preview is the runtime\'s evaluation over the last answer and the new inputs; one that cannot be evaluated is not drawn', { skip }, async () => {
  const rt = await bundle();
  const ev = runtimeEvaluate(rt);
  const ds = { fields: [{ name: 'desk' }, { name: 'pnl_base' }, { name: 'dv01' }, { name: 'pnl' }], values: [['FX', 10, 2, 10], ['Rates', 5, 1, 5]],
    whatIf: { action: 'risk.shock-pnl', inputs: { shift_bp: 0 }, every: 500, preview: { pnl: '@.pnl_base + @.dv01 * input.shift_bp * -1' } } };
  const p = previewDataset(ds, { shift_bp: 25 }, ev);
  assert.equal(p.preview, true);
  assert.deepEqual(p.values.map((r) => Number(r[3])), [-40, -20]);
  assert.deepEqual(p.whatIf.inputs, { shift_bp: 25 });
  const broken = JSON.parse(JSON.stringify(ds));
  broken.whatIf.preview = { pnl: 'nosuch(@.dv01)' };
  assert.equal(previewDataset(broken, { shift_bp: 25 }, ev), null);
  assert.equal(previewDataset(Object.assign({}, ds, { values: [] }), { shift_bp: 25 }, ev), null, 'no last answer: nothing is made up');
  assert.ok(sameInputs({ a: 1, b: 2 }, { b: 2, a: 1 }));
});

test('the what-if clock asks no sooner than every', async () => {
  let t = 0;
  const clock = new WhatIfClock(() => t), ran = [];
  await clock.ask('pnl', 200, () => ran.push(1));
  t = 50;
  const second = clock.ask('pnl', 200, () => ran.push(2));
  const third = clock.ask('pnl', 200, () => ran.push(3));
  assert.equal(await second, null, 'superseded by the newer call');
  t = 400;
  await third;
  assert.deepEqual(ran, [1, 3]);
});

test('edits: a row is one change request with the fields the reader may change; optimistic only changes the drawing', { skip }, async () => {
  const c = casesOf('sutra/level-1-10/forms-and-what-if.yaml').find((x) => x.id === 'a-table-form-carries-its-action');
  const vm = (await answer(c)).actual.viewModel, panel = vm.panels[0];
  assert.deepEqual(editOf(panel), { action: 'limits.update-limit', optimistic: false, key: 'desk', fields: panel.form.fields });
  const req = ChangeRequests.request(panel, { desk: 'FX', limit: 140 });
  assert.deepEqual(req, { action: 'limits.update-limit', key: 'FX', values: { limit: 140 } });
  const ch = new ChangeRequests();
  ch.sent(panel.id, req);
  assert.deepEqual(ch.shown(panel, 'FX', 'limit', 100), { value: 100, mark: 'pending' }, 'optimistic off: the server\'s value stands');
  const opt = Object.assign({}, panel, { form: Object.assign({}, panel.form, { optimistic: true }) });
  assert.deepEqual(ch.shown(opt, 'FX', 'limit', 100), { value: 140, mark: 'pending' });
  const marked = ch.mark(vm);
  assert.equal(marked.panels[0].notices[0].id, 'rv-edit-pending');
  ch.answered(panel.id, 'FX', { outcome: 'sent', status: 'submitted' });
  assert.equal(ch.mark(vm).panels[0].notices[0].id, 'rv-edit-approval');
  assert.deepEqual(serverRow(vm, panel, 'FX'), { desk: 'FX', limit: 100 });
  const applied = JSON.parse(JSON.stringify(vm));
  applied.panels[0].form.rows[0].values.limit = 140;
  ch.settle(applied);
  assert.equal(ch.mark(vm), vm, 'settled once the server\'s data says so');
  ch.sent(panel.id, req);
  ch.answered(panel.id, 'FX', { outcome: 'refused', problems: [{ message: 'over the cap' }] });
  assert.equal(ch.mark(vm).panels[0].notices[0].id, 'rv-edit-refused');
  assert.deepEqual(ch.shown(opt, 'FX', 'limit', 100).value, 100, 'a refused change puts the server\'s value back');
});
