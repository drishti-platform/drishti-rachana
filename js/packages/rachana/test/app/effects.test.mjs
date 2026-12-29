// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Level 1.10's effects in the painter (SPEC 2.18.3, 2.18.9): the cut of every list for the panel painter, the tail put back with the
// submitted values, the runner's order and its refusals. No DOM, no bundle.
import test from 'node:test';
import assert from 'node:assert/strict';
import { adaptEffects, tailOf, EffectRunner, isAppEffect, compareLevels, levelOf, payloadFits, copyText, confirmationWords, TAIL_ACTION, COPY_MAX } from '../../src/app_effects.js';

const recorder = (extra) => {
  const calls = [];
  const host = Object.assign({ log: (t) => calls.push(['log', t]) }, ...['go', 'refresh', 'fire', 'export', 'run', 'notify', 'clipboard'].map((n) => ({ [n]: async (a) => { calls.push([n, a]); return { done: true }; } })), extra || {});
  const base = [];
  const panels = { runBase: async (e) => { base.push(...e); calls.push(['base', e.map((x) => x.do)]); }, submit: async (p) => { calls.push(['submit', p]); return { outcome: 'sent' }; }, panel: () => null };
  return { calls, host, panels, base };
};

test('levels compare as numbers, never as text (1.10 is after 1.9)', () => {
  assert.deepEqual(levelOf('1.10'), [1, 10]);
  assert.equal(compareLevels('1.10', '1.9'), 1);
  assert.equal(compareLevels('1.9', '1.10'), -1);
  assert.equal(compareLevels('1.10', '1.10'), 0);
  assert.equal(compareLevels('2.0', '1.12'), 1);
});

test('the six effects and a host effect on a contract are the runner\'s; the rest are the panel painter\'s', () => {
  for (const d of ['go', 'submit', 'refresh', 'fire', 'export', 'copy']) assert.ok(isAppEffect({ do: d }), d);
  assert.ok(isAppEffect({ do: 'host', action: 'a.b', contract: { mode: 'write' } }));
  for (const d of ['set', 'toggle', 'clear', 'notify', 'open', 'close']) assert.ok(!isAppEffect({ do: d }), d);
  assert.ok(!isAppEffect({ do: 'host', action: 'a.b' }));
});

test('a list is cut at its first app effect: the head stays for the panel painter, the tail is one carrier', () => {
  const vm = { contract: '1.10', panels: [{ id: 'list', kind: 'table', data: { rows: [{ cells: [], on: { 'row-click': [
    { do: 'set', state: 'app.state.desk', value: 'FX' }, { do: 'go', page: 'detail', args: { id: 'B1' } }, { do: 'notify', text: 'Opened' }] } }] } }],
    on: { enter: [{ do: 'refresh', scope: 'page' }] } };
  const frozen = JSON.stringify(vm);
  const { vm: out, tails } = adaptEffects(vm);
  assert.equal(JSON.stringify(vm), frozen, 'the view given is not changed');
  const list = out.panels[0].data.rows[0].on['row-click'];
  assert.equal(list.length, 2);
  assert.deepEqual(list[0], { do: 'set', state: 'app.state.desk', value: 'FX' });
  assert.equal(list[1].do, 'host');
  assert.equal(list[1].action, TAIL_ACTION);
  const t = tails.get(list[1].with.list);
  assert.deepEqual(t.effects.map((e) => e.do), ['go', 'notify']);
  assert.equal(out.on, undefined, 'the page on is not a gesture list: taken out of the copy');
});

test('a list with no app effect is left as it is', () => {
  const vm = { panels: [{ id: 'p', kind: 'table', actions: [{ id: 'a', label: 'A', effects: [{ do: 'set', state: 's', value: '1' }, { do: 'host', action: 'x.y', with: {} }] }] }] };
  const { vm: out, tails } = adaptEffects(vm);
  assert.deepEqual(out.panels[0].actions, vm.panels[0].actions);
  assert.equal(tails.size, 0);
});

test('the submitted values a tail reads (withEvent) travel through the carrier and land where each effect reads them', () => {
  const vm = { panels: [{ id: 'f', kind: 'form', data: { on: { submit: [
    { do: 'host', action: 'limits.reject', with: { breach: 'B1' }, withEvent: { comment: 'comment' }, contract: { mode: 'write' } },
    { do: 'fire', name: 'breach-changed', payload: { id: 'B1' }, withEvent: { status: 'status' } },
    { do: 'set', state: 'state.last', event: 'comment' },
    { do: 'go', page: 'detail', args: {}, withEvent: { id: 'id' } }] } } }] };
  const { vm: out, tails } = adaptEffects(vm);
  const carrier = out.panels[0].data.on.submit[0];
  assert.deepEqual(Object.keys(carrier.withEvent).sort(), ['0.comment', '1.status', '2.$event', '3.id']);
  const filled = Object.assign({}, carrier, { with: Object.assign({}, carrier.with, { '0.comment': 'Hedged', '1.status': 'closed', '2.$event': 'Hedged', '3.id': 'B7' }) });
  const t = tailOf(filled, tails);
  assert.deepEqual(t.effects[0].with, { breach: 'B1', comment: 'Hedged' });
  assert.deepEqual(t.effects[0].contract, { mode: 'write' }, 'the contract stays with the runner');
  assert.deepEqual(t.effects[1].payload, { id: 'B1', status: 'closed' });
  assert.equal(t.effects[2].value, 'Hedged');
  assert.deepEqual(t.effects[3].args, { id: 'B7' });
  assert.equal(tailOf({ do: 'host', action: 'other' }, tails), null);
});

test('an action whose list writes through a contract gives its own confirm to the tail (one question, the server\'s words first)', () => {
  const vm = { panels: [{ id: 'w', kind: 'table', data: { rows: [{ cells: [], actions: [{ id: 'approve', label: 'Approve', confirm: 'Sure?', effects: [{ do: 'host', action: 'limits.approve', with: { breach: 'B1' }, contract: { mode: 'write' } }] }] }] } }] };
  const { vm: out, tails } = adaptEffects(vm);
  const act = out.panels[0].data.rows[0].actions[0];
  assert.equal(act.confirm, undefined, 'the panel painter does not ask first');
  assert.equal(tails.get(act.effects[0].with.list).pageConfirm, 'Sure?');
});

test('the confirmation words: the server first, then the page, cut at 200', () => {
  assert.deepEqual(confirmationWords('Approve the action on breach B1', null), [{ from: 'server', text: 'Approve the action on breach B1' }]);
  const w = confirmationWords('Approve', 'x'.repeat(250));
  assert.equal(w[0].from, 'server');
  assert.equal(w[1].from, 'page');
  assert.equal(w[1].text.length, 200);
  assert.equal(w[1].cut, true);
});

test('a payload over 16 fields or 4 KB of text does not travel', () => {
  assert.ok(payloadFits({ id: 'B1' }).ok);
  assert.ok(!payloadFits(Object.fromEntries(Array.from({ length: 17 }, (_, i) => ['f' + i, 'v']))).ok);
  assert.ok(!payloadFits({ big: 'x'.repeat(5000) }).ok);
});

test('copy text is cut at 10,000 characters', () => {
  assert.deepEqual(copyText('abc'), { text: 'abc', cut: false });
  const c = copyText('y'.repeat(COPY_MAX + 5));
  assert.equal(c.text.length, COPY_MAX);
  assert.ok(c.cut);
});

test('the runner keeps the order: base effects batched to the panel painter, each app effect after the one before', async () => {
  const r = recorder();
  const run = new EffectRunner(r.host, r.panels);
  await run.run([{ do: 'set', state: 's', value: '1' }, { do: 'toggle', state: 't' }, { do: 'go', page: 'detail', args: { id: 'B2' } }, { do: 'notify', text: 'x' }, { do: 'refresh', scope: 'data', names: ['b'] }], { panel: 'list' });
  assert.deepEqual(r.calls.map((c) => c[0]), ['base', 'go', 'base', 'refresh']);
  assert.deepEqual(r.calls[0][1], ['set', 'toggle']);
  assert.deepEqual(r.calls[1][1], { page: 'detail', args: { id: 'B2' } });
  assert.deepEqual(r.calls[3][1], { scope: 'data', names: ['b'] });
});

test('after a submit, the rest of the list runs only when the answer is sent', async () => {
  const r = recorder();
  r.panels.submit = async (p) => { r.calls.push(['submit', p]); return { outcome: 'refused', problems: [{ message: 'Comment is required' }] }; };
  const out = await new EffectRunner(r.host, r.panels).run([{ do: 'submit', panel: 'close' }, { do: 'refresh', scope: 'page' }], {});
  assert.ok(out.stopped);
  assert.deepEqual(r.calls.map((c) => c[0]), ['submit']);
});

test('an effect the host does not offer is reported, never done another way', async () => {
  const r = recorder({ go: undefined });
  delete r.host.go;
  await new EffectRunner(r.host, r.panels).run([{ do: 'go', page: 'detail' }], {});
  assert.deepEqual(r.calls, [['log', "this host does not offer 'go': the effect is not run"]]);
});

test('an event too large is not sent, and the host is told', async () => {
  const r = recorder();
  await new EffectRunner(r.host, r.panels).run([{ do: 'fire', name: 'e', payload: { big: 'x'.repeat(5000) } }], {});
  assert.equal(r.calls.length, 1);
  assert.equal(r.calls[0][0], 'log');
});

test('copy is the painter\'s own: the clipboard gets the text; a cut one is said', async () => {
  const r = recorder();
  await new EffectRunner(r.host, r.panels).run([{ do: 'copy', text: 'z'.repeat(COPY_MAX + 1) }], {});
  assert.equal(r.calls[0][0], 'clipboard');
  assert.equal(r.calls[0][1].length, COPY_MAX);
  assert.equal(r.calls[1][0], 'notify');
});

test('export says when the panel is a scenario; a host effect on a contract carries its mode and the page\'s words', async () => {
  const r = recorder();
  r.panels.panel = (id) => (id === 'c' ? { id: 'c', kind: 'line', scenario: true } : null);
  const run = new EffectRunner(r.host, r.panels);
  await run.run([{ do: 'export', panel: 'c', format: 'csv' }], {});
  assert.deepEqual(r.calls[0], ['export', { panel: 'c', format: 'csv', scenario: true }]);
  let asked = null;
  r.host.run = async (e, w, more) => { asked = more; return { done: true }; };
  await run.run([{ do: 'host', action: 'limits.approve', with: {}, contract: { mode: 'write', approval: 'four-eyes' } }], {}, { pageConfirm: 'Check the desk first' });
  assert.deepEqual(asked, { contract: { mode: 'write', approval: 'four-eyes' }, pageConfirm: 'Check the desk first' });
});
