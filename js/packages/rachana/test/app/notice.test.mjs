// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Notices in the painter (app_notice.js, SPEC 2.21.5): the bind for one notice (only the entries of that kind of THAT answer run, never the
// plain bind's), the notice as data, the effects a notice may run, a page below contract 1.13, and a notice handed twice.
import test from 'node:test';
import assert from 'node:assert/strict';
import { NoticeEar, noticeOf, noticeKinds, noticeEntries, listensTo, noticeEffects, hearsNotices, HEARD_MEMORY } from '../../src/app_notice.js';
import { noticeView } from './level113_views.mjs';

const WAITING = { kind: 'approvals.waiting', title: 'A request waits for you', at: '2026-01-15T10:00:00Z', fields: { request: 'R9', user: 'ana' } };

/** A page side for the ear: its view, the binds asked, the lists run, the views adopted and the log. */
const pageOf = (vm, bind) => {
  const p = { view: vm, binds: [], ran: [], adopted: [], logs: [] };
  p.side = {
    host: bind === null ? {} : { bind: async (req) => { p.binds.push(req); return bind ? bind(req) : { on: vm.on }; } },
    vm: () => p.view, adopt: (v) => { p.adopted.push(v); p.view = v; }, run: async (effects, where) => { p.ran.push({ effects, where }); return { ran: effects.length }; },
    log: (t) => p.logs.push(t)
  };
  return p;
};

test('a view hears notices from contract 1.13 (compared as numbers); below it notice is an event name', () => {
  assert.ok(hearsNotices(noticeView('1.13')));
  assert.ok(hearsNotices(noticeView('1.20')));
  assert.ok(!hearsNotices(noticeView('1.12')));
  assert.ok(!hearsNotices(noticeView('1.9')));
  assert.deepEqual(listensTo(noticeView('1.12')), []);
  assert.deepEqual(listensTo(noticeView()), ['approvals.waiting', 'loads.failed']);
});

test('the notice kinds of the application and the entries of a page\'s on.notice', () => {
  const k = noticeKinds(noticeView());
  assert.deepEqual([...k.keys()], ['approvals.waiting', 'loads.failed']);
  assert.deepEqual(k.get('loads.failed').fields, { load: 'text', reason: 'text' });
  const e = noticeEntries({ notice: [{ kind: 'a.b', do: [] }, { kind: 'Bad', do: [] }, { kind: 'c.d' }, 'x'] });
  assert.deepEqual(e, [{ kind: 'a.b', do: [] }]);
  assert.deepEqual(noticeEntries(null), []);
});

test('a notice as data: only its kind\'s declared fields, plain values; title and at are its own; too many fields or too much text is refused', () => {
  const kinds = noticeKinds(noticeView());
  const n = noticeOf({ kind: 'approvals.waiting', at: 'T', fields: { request: 'R9', user: 'ana', secret: 'x', title: 'forged' } }, kinds);
  assert.deepEqual(n, { ok: true, notice: { kind: 'approvals.waiting', title: 'A request waits for you', at: 'T', fields: { request: 'R9', user: 'ana' } } });
  assert.deepEqual(noticeOf({ kind: 'x.y', a: 1, b: { deep: true }, c: [1, 'two'], id: 7 }).notice, { kind: 'x.y', title: '', at: '', fields: { a: 1, c: [1, 'two'] }, id: '7' });
  const many = Object.fromEntries(Array.from({ length: 17 }, (_, i) => ['f' + i, i]));
  assert.equal(noticeOf({ kind: 'x.y', fields: many }).ok, false);
  assert.equal(noticeOf({ kind: 'x.y', fields: { big: 'x'.repeat(5000) } }).ok, false);
  assert.equal(noticeOf({ title: 'no kind' }).ok, false);
  assert.equal(noticeOf({ kind: 'x.y', fields: JSON.parse('{"__proto__": {"polluted": 1}}') }).notice.fields.polluted, undefined);
});

test('a notice runs only the effects of a page\'s on: (set, toggle, clear, notify, refresh, open, close)', () => {
  const { effects, left } = noticeEffects([{ do: 'refresh', scope: 'data', names: ['r'] }, { do: 'go', page: 'x' }, { do: 'host', action: 'a.b' }, { do: 'notify', text: 'n' }, { do: 'fire', name: 'e' }]);
  assert.deepEqual(effects.map((e) => e.do), ['refresh', 'notify']);
  assert.deepEqual(left.map((e) => e.do), ['go', 'host', 'fire']);
});

test('the bind for one notice: the host binds WITH the notice and only that kind\'s entries of THAT answer run, in order (case a-notice-heard)', async () => {
  const vm = noticeView();
  const answer = { on: { notice: [
    { kind: 'approvals.waiting', do: [{ do: 'refresh', scope: 'data', names: ['requests'] }, { do: 'notify', text: 'A request waits for you: ana' }] },
    { kind: 'loads.failed', do: [{ do: 'notify', text: 'Failed' }] }] } };
  const p = pageOf(vm, () => answer);
  const out = await new NoticeEar(p.side).hear(WAITING);
  assert.equal(out.heard, true);
  // the event NoticeBinder reads: {name: notice, kind, payload} with the title, the time and the fields flat in payload
  assert.deepEqual(p.binds, [{ event: { name: 'notice', kind: 'approvals.waiting', payload: { request: 'R9', user: 'ana', title: 'A request waits for you', at: '2026-01-15T10:00:00Z' } } }]);
  assert.deepEqual(p.ran, [{ effects: [{ do: 'refresh', scope: 'data', names: ['requests'] }, { do: 'notify', text: 'A request waits for you: ana' }], where: { trigger: 'notice', kind: 'approvals.waiting' } }]);
});

test('the plain bind\'s entries are never run: an answer without the kind runs nothing', async () => {
  const p = pageOf(noticeView(), () => ({ on: { notice: [] } }));
  const out = await new NoticeEar(p.side).hear(WAITING);
  assert.deepEqual(p.ran, []);
  assert.equal(out.heard, true);
});

test('an answer with a new view is painted (adopted) and its on.notice read', async () => {
  const next = noticeView();
  next.on.notice = [{ kind: 'approvals.waiting', do: [{ do: 'set', state: 'app.state.desk', value: 'R9' }] }];
  const p = pageOf(noticeView(), () => ({ viewModel: next }));
  await new NoticeEar(p.side).hear(WAITING);
  assert.equal(p.adopted.length, 1);
  assert.deepEqual(p.ran[0].effects, [{ do: 'set', state: 'app.state.desk', value: 'R9' }]);
});

test('a notice does not act for the reader or move them: other effects in an answer are left out and logged', async () => {
  const p = pageOf(noticeView(), () => ({ on: { notice: [{ kind: 'approvals.waiting', do: [{ do: 'go', page: 'x' }, { do: 'notify', text: 'n' }, { do: 'host', action: 'users.create', contract: { mode: 'write' } }] }] } }));
  await new NoticeEar(p.side).hear(WAITING);
  assert.deepEqual(p.ran[0].effects, [{ do: 'notify', text: 'n' }]);
  assert.deepEqual(p.logs, ["the effect 'go' does not run for a notice: it was left out", "the effect 'host' does not run for a notice: it was left out"]);
});

test('nothing is bound for a kind the page does not listen to, nor on a page below contract 1.13', async () => {
  const p = pageOf(noticeView());
  assert.deepEqual(await new NoticeEar(p.side).hear({ kind: 'other.kind', title: 'x' }), { ran: [], heard: false });
  const old = pageOf(noticeView('1.12'));
  assert.deepEqual(await new NoticeEar(old.side).hear(WAITING), { ran: [], heard: false });
  assert.deepEqual(p.binds.concat(old.binds), []);
});

test('a host that cannot bind with a notice runs nothing for it (and says so)', async () => {
  const p = pageOf(noticeView(), null);
  const out = await new NoticeEar(p.side).hear(WAITING);
  assert.deepEqual(out, { ran: [], heard: false });
  assert.deepEqual(p.logs, ["the notice 'approvals.waiting' is not heard: this host does not bind with a notice"]);
});

test('a notice that cannot travel is not heard (and is said)', async () => {
  const p = pageOf(noticeView());
  const out = await new NoticeEar(p.side).hear({ kind: 'approvals.waiting', fields: { request: 'x'.repeat(5000) } });
  assert.equal(out.heard, false);
  assert.match(p.logs[0], /at most 4096 are heard/);
  assert.deepEqual(p.binds, []);
});

test('a notice handed twice (same id) runs its lists once; the ids are remembered within a bound', async () => {
  const p = pageOf(noticeView());
  const ear = new NoticeEar(p.side);
  await ear.hear(Object.assign({ id: 'n1' }, WAITING));
  await ear.hear(Object.assign({ id: 'n1' }, WAITING));
  await ear.hear(Object.assign({ id: 'n2' }, WAITING));
  assert.equal(p.binds.length, 2);
  for (let i = 0; i < HEARD_MEMORY + 3; i++) await ear.hear(Object.assign({ id: 'm' + i }, WAITING));
  assert.equal(ear.heard.size, HEARD_MEMORY);
  assert.ok(ear.listens('loads.failed'));
  assert.ok(!ear.listens('x.y'));
});
