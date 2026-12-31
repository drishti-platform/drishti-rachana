// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Drag and drop, in place (app_drag.js, SPEC 2.21.9): a panel's move facts, each gesture's typed event (keys only), a drop's type check, the
// event filled into the list, a pending move drawn at its target and a refused one back with the server's words, and "Move to…" (the
// keyboard and menu way). Synthetic data only.
import test from 'node:test';
import assert from 'node:assert/strict';
import { dragOf, moveEvent, dropEvent, fillEvent, refusalOf, Moves, moveTargets, paintMoveMenu, datasetRows } from '../../src/app_drag.js';
import { fakeDocument } from './fake_dom.mjs';
import { BOARD, LIST, BIN, TREE, dragView as view } from './level113_views.mjs';

test('a panel\'s move facts: a board\'s columns, a list\'s reorder, a tree\'s reparent, a drag type and the types a drop accepts', () => {
  const b = dragOf(BOARD);
  assert.deepEqual([b.key, b.board.column, b.board.columns.map((c) => c.value), b.drag, Object.keys(b.lists)], ['ID', 'STAGE', ['todo', 'doing', 'done'], 'task', ['move']]);
  assert.equal(dragOf(LIST).reorder, true);
  assert.deepEqual(dragOf(TREE).reparent, { node: 'N', parent: 'P', label: 'NAME' });
  assert.deepEqual(dragOf(BIN).drop, ['task']);
  assert.equal(dragOf({ id: 'x', kind: 'table', data: {} }), null, 'a panel that offers nothing');
  assert.equal(dragOf(Object.assign({}, LIST, { kind: 'chart' })), null, 'reorder only on a table, grid or ladder');
});

test('each gesture\'s event carries keys and stage values only, and a move to where the row is sends nothing', () => {
  const vm = view(), tasks = datasetRows(vm, 'tasks'), org = datasetRows(vm, 'org');
  assert.deepEqual(moveEvent(dragOf(BOARD), tasks, { trigger: 'move', key: 't1', to: 'doing' }), { ok: true, trigger: 'move', event: { key: 't1', from: 'todo', to: 'doing' } });
  assert.equal(moveEvent(dragOf(BOARD), tasks, { trigger: 'move', key: 't1', to: 'todo' }).ok, false);
  assert.equal(moveEvent(dragOf(BOARD), tasks, { trigger: 'move', key: 't1', to: 'nowhere' }).ok, false);
  assert.equal(moveEvent(dragOf(BOARD), tasks, { trigger: 'move', key: 'zz', to: 'doing' }).ok, false);
  assert.deepEqual(moveEvent(dragOf(LIST), tasks, { trigger: 'reorder', key: 't3', before: 't1' }).event, { key: 't3', before: 't1' });
  assert.equal(moveEvent(dragOf(LIST), tasks, { trigger: 'reorder', key: 't1', before: 't2' }).ok, false, 'already before t2');
  assert.deepEqual(moveEvent(dragOf(LIST), tasks, { trigger: 'reorder', key: 't1' }).event, { key: 't1' }, 'no before: last');
  assert.deepEqual(moveEvent(dragOf(TREE), org, { trigger: 'move', key: 'c', parent: 'a' }).event, { key: 'c', parent: 'a' });
  assert.match(moveEvent(dragOf(TREE), org, { trigger: 'move', key: 'a', parent: 'c' }).why, /under itself/);
  assert.equal(moveEvent(dragOf(LIST), tasks, { trigger: 'move', key: 't1', to: 'x' }).ok, false, 'a trigger the panel does not offer');
});

test('a drop carries a type and a key; a type the target does not accept is not dropped', () => {
  assert.deepEqual(dropEvent(dragOf(BIN), 'task', 't1', 'x9'), { ok: true, trigger: 'drop', event: { type: 'task', key: 't1', at: 'x9' } });
  assert.equal(dropEvent(dragOf(BIN), 'person', 't1').ok, false);
  assert.equal(dropEvent(dragOf(LIST), 'task', 't1').ok, false, 'a panel that takes no drop');
  assert.equal(dropEvent(dragOf(BIN), 'task', '').ok, false);
});

test('the event is filled where the list reads it; nothing is evaluated', () => {
  const filled = fillEvent(BOARD.on.move.concat(BIN.on.drop), { key: 't1', from: 'todo', to: 'doing' });
  assert.deepEqual(filled[0].with, { id: 't1', stage: 'doing' });
  assert.equal(filled[0].withEvent, undefined);
  assert.deepEqual(filled[2], { do: 'set', state: 'dropped', value: 't1' });
});

test('a ran list\'s refusal: the server\'s words, a person who said no, or none', () => {
  assert.deepEqual(refusalOf({ ran: [{ result: { done: true } }, { result: { outcome: 'refused', answer: { problems: [{ message: 'Locked' }] } } }] }), { words: 'Locked' });
  assert.deepEqual(refusalOf({ ran: [{ result: { outcome: 'cancelled' } }] }), { cancelled: true });
  assert.equal(refusalOf({ ran: [{ result: { done: true } }, { effect: {} }] }), null);
});

test('in place: a pending move is drawn at its target until the next bind; a refused one goes back with the server\'s words', () => {
  const vm = view(), m = new Moves();
  m.start('tasks', 'move', { key: 't1', from: 'todo', to: 'doing' });
  m.start('queue', 'reorder', { key: 't3', before: 't1' });
  let out = m.mark(vm);
  assert.equal(vm.datasets.tasks.values[0][2], 'todo', 'the server\'s view is not changed');
  const shown = datasetRows(out, 'tasks');
  assert.deepEqual(shown.map((r) => [r.ID, r.STAGE]), [['t3', 'doing'], ['t1', 'doing'], ['t2', 'todo']], 'the card in its new column, the row before its target');
  assert.match(out.panels[0].notices[0].text, /Moving t1: waiting for the server/);
  assert.ok(m.busy('tasks', 't1'));
  m.ran('tasks', 't1', { words: 'The task is locked' });
  m.ran('queue', 't3', { cancelled: true });
  out = m.mark(vm);
  assert.deepEqual(datasetRows(out, 'tasks').map((r) => [r.ID, r.STAGE]), [['t1', 'todo'], ['t2', 'todo'], ['t3', 'doing']], 'back where the server has it');
  assert.equal(out.panels[0].notices[0].text, 't1 was not moved: The task is locked');
  assert.equal(out.panels[1].notices, undefined, 'a cancelled move leaves no mark');
  m.settle(); assert.equal(m.mark(vm).panels[0].notices.length, 1, 'the words stay one more bind');
  m.settle(); assert.equal(m.mark(vm), vm, 'then nothing is left');
  m.start('org', 'move', { key: 'c', parent: 'a' });
  assert.deepEqual(datasetRows(m.mark(vm), 'org').find((r) => r.N === 'c').P, 'a');
  m.settle();
  assert.equal(m.items.size, 0, 'a bind answers every pending move');
});

test('"Move to…": the places of the panel\'s own move and the panels that accept its drag; a choice runs the move; Escape closes', () => {
  const vm = view(), tasks = datasetRows(vm, 'tasks');
  const places = moveTargets(dragOf(BOARD), tasks, 't1', [dragOf(BOARD), dragOf(BIN), dragOf(LIST)]);
  assert.deepEqual(places.map((p) => p.label), ['To Doing', 'To Done', 'To Bin']);
  assert.deepEqual(places[2].drop, { panel: 'bin', type: 'task', key: 't1' });
  assert.deepEqual(moveTargets(dragOf(LIST), tasks, 't2', []).map((p) => [p.label, p.gesture.before]), [['To the top', 't1'], ['Up one', 't1'], ['To the end', undefined]]);
  assert.deepEqual(moveTargets(dragOf(TREE), datasetRows(vm, 'org'), 'c', []).map((p) => p.label), ['To the top level', 'Under Top']);
  const doc = fakeDocument(), box = doc.createElement('div'), chosen = [];
  const menu = paintMoveMenu(doc, box, places, { key: 't1', choose: (p) => chosen.push(p.label) });
  assert.equal(menu.root.getAttribute('role'), 'menu');
  assert.equal(menu.root.getAttribute('data-count'), '3');
  menu.items[1].click();
  assert.deepEqual(chosen, ['To Done']);
  assert.equal(box.children.length, 0, 'the menu goes after a choice');
  const again = paintMoveMenu(doc, box, places, { key: 't1', choose: () => chosen.push('no') });
  again.root.dispatch('keydown', null); again.root.listeners.get('keydown')[0]({ key: 'Escape' });
  assert.equal(box.children.length, 0);
});
