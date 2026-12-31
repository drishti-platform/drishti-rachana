// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Notices in the painter (SPEC 2.21.5; ViewModel contract 1.13: AppView.notices, ViewModel.on.notice [{kind, do}]). A notice is something
// the server tells a reader; the host keeps it in the reader's inbox and tells the open pages that listen. The painter decides nothing about
// it: the bind, for one notice, is as for an event (2.18.4, gate GU1 A2): the host binds the page again WITH the notice and only the entries
// of that kind of THAT answer run, each list in order through the page's one effect runner. The entries of a bind without the notice are
// never run (they were evaluated without it). A notice does not act for the reader and does not move them: only the effects of a page's `on:`
// (set, toggle, clear, notify, refresh, open, close) run; any other effect in a list is left out and logged (the compile refuses it,
// RCH-2157; this is the painter's own guard). A page whose view is below contract 1.13 hears no notice (there `notice` is an event name).
// The notice handed to the host's bind is the event the runtime's NoticeBinder reads, {name: 'notice', kind, payload: {title, at, ...fields}},
// data only: its kind, title and time and the fields its kind declares, at most 16 and 4 KB of text.

import { compareLevels, PAYLOAD_FIELDS, PAYLOAD_TEXT } from './app_effects.js';

const isObj = (v) => v !== null && typeof v === 'object' && !Array.isArray(v);
const text = (v) => (v == null ? '' : String(v));
const own = Object.prototype.hasOwnProperty;

/** The page trigger of level 1.13 a notice runs. */
export const NOTICE_TRIGGER = 'notice';
/** The contract from which a page hears notices. */
export const NOTICE_CONTRACT = '1.13';
/** The effects a notice's list runs (a page's `on:`, 2.18.4). */
export const NOTICE_EFFECTS = Object.freeze(['set', 'toggle', 'clear', 'notify', 'refresh', 'open', 'close']);
/** A notice kind: a dotted name (SPEC 2.21.1). */
export const KIND = /^[a-z][a-z0-9-]*(\.[a-z][a-z0-9-]*)+$/;
/** How many notice ids a page remembers as heard (a host that hands the same notice twice runs its lists once). */
export const HEARD_MEMORY = 256;

/** Whether a view hears notices (contract 1.13 or later, compared as numbers). */
export function hearsNotices(vm) { return isObj(vm) && typeof vm.contract === 'string' && compareLevels(vm.contract, NOTICE_CONTRACT) >= 0; }

/** The notice kinds of a view's application (AppView.notices) by kind: {kind, title, fields: {name: type}}; empty when it lists none. */
export function noticeKinds(vm) {
  const out = new Map();
  const list = isObj(vm) && isObj(vm.app) && Array.isArray(vm.app.notices) ? vm.app.notices : [];
  list.filter((n) => isObj(n) && KIND.test(text(n.kind))).forEach((n) => { if (!out.has(n.kind)) out.set(n.kind, { kind: n.kind, title: text(n.title), fields: isObj(n.fields) ? Object.assign({}, n.fields) : {} }); });
  return out;
}

/** The notice entries of an `on` (ViewModel.on.notice): [{kind, do}] with a dotted kind and an effect list, in the order written. */
export function noticeEntries(on) {
  const list = isObj(on) && own.call(on, NOTICE_TRIGGER) && Array.isArray(on[NOTICE_TRIGGER]) ? on[NOTICE_TRIGGER] : [];
  return list.filter((e) => isObj(e) && KIND.test(text(e.kind)) && Array.isArray(e.do)).map((e) => ({ kind: e.kind, do: e.do.slice() }));
}

/** The kinds a view listens to (pure): those its `on.notice` names; none below contract 1.13. */
export function listensTo(vm) {
  if (!hearsNotices(vm)) return [];
  return [...new Set(noticeEntries(vm.on).map((e) => e.kind))];
}

/** One effect list as a notice may run it (pure): {effects, left} with every effect outside NOTICE_EFFECTS left out. */
export function noticeEffects(list) {
  const effects = [], left = [];
  (Array.isArray(list) ? list : []).forEach((e) => { if (isObj(e) && NOTICE_EFFECTS.includes(e.do)) effects.push(e); else left.push(e); });
  return { effects, left };
}

const plain = (v) => (v === null || typeof v === 'string' || typeof v === 'boolean' || (typeof v === 'number' && Number.isFinite(v)));

/**
 * A notice as it is handed to the host's bind (pure): {ok, notice: {kind, title, at, fields, id?}} or {ok: false, why}. Only the fields its
 * kind declares are kept when the view lists the kind (else every field), each a plain value or a list of plain values; `title` and `at` are
 * the notice's own and never fields. More than 16 fields or 4 KB of text is refused, never cut.
 * @param {Object} n the notice as the host's inbox gives it: {kind, title?, at?, id?, fields?} (fields may also sit beside kind)
 * @param {Map} [kinds] the view's notice kinds (noticeKinds)
 */
export function noticeOf(n, kinds) {
  if (!isObj(n) || !KIND.test(text(n.kind))) return { ok: false, why: 'a notice without a kind' };
  const declared = kinds && kinds.get(n.kind);
  const given = isObj(n.fields) ? n.fields : Object.fromEntries(Object.keys(n).filter((k) => !['kind', 'title', 'at', 'id', 'fields'].includes(k)).map((k) => [k, n[k]]));
  const fields = {};
  for (const k of Object.keys(given)) {
    if (k === 'title' || k === 'at' || k === '__proto__' || k === 'constructor' || k === 'prototype') continue;
    if (declared && !own.call(declared.fields, k)) continue;
    const v = given[k];
    if (plain(v)) fields[k] = v;
    else if (Array.isArray(v) && v.every(plain)) fields[k] = v.slice();
  }
  if (Object.keys(fields).length > PAYLOAD_FIELDS) return { ok: false, why: `the notice carries ${Object.keys(fields).length} fields; at most ${PAYLOAD_FIELDS} are heard` };
  const title = n.title != null ? text(n.title) : declared ? declared.title : '';
  const size = title.length + text(n.at).length + Object.keys(fields).reduce((s, k) => s + k.length + (Array.isArray(fields[k]) ? fields[k].join(',') : text(fields[k])).length, 0);
  if (size > PAYLOAD_TEXT) return { ok: false, why: `the notice carries ${size} characters; at most ${PAYLOAD_TEXT} are heard` };
  const notice = { kind: n.kind, title, at: text(n.at), fields };
  if (n.id !== undefined && n.id !== null && text(n.id) !== '') notice.id = text(n.id);
  return { ok: true, notice };
}

/**
 * A notice as the bind hears it (pure; the runtime's NoticeBinder): {name: 'notice', kind, payload} with the title, the time and the fields
 * flat in payload (a notice kind may not declare a field named title or at, RCH-2334).
 * @param {{kind, title, at, fields}} notice a notice as noticeOf answers it
 */
export function bindEvent(notice) {
  return { name: NOTICE_TRIGGER, kind: notice.kind, payload: Object.assign({}, notice.fields, { title: notice.title, at: notice.at }) };
}

/**
 * The notices of one painted page. The page side is {host, vm() -> the view now, adopt(viewModel) -> paints a view the bind answered,
 * run(effects, where) -> Promise (the page's effect runner), log(text)}: an AppPage hands its own.
 */
export class NoticeEar {
  constructor(page) {
    this.page = page || {};
    this.heard = new Set();
  }

  /** @private */
  log(t) { if (typeof this.page.log === 'function') { try { this.page.log(t); } catch (e) { /* the host's log never stops a notice */ } } }

  /** Whether the page now listens to a kind. */
  listens(kind) { return listensTo(typeof this.page.vm === 'function' ? this.page.vm() : null).includes(text(kind)); }

  /**
   * A notice reached this page (the host's inbox). Answers {ran: [{kind, result}], heard: boolean}. Nothing runs when the page does not
   * listen to the kind, when the notice was heard before (same id), when it cannot travel, or when the host cannot bind with a notice.
   * @param {Object} n {kind, title?, at?, id?, fields?}
   */
  async hear(n) {
    const vm = typeof this.page.vm === 'function' ? this.page.vm() : null;
    const kind = text(n && n.kind);
    if (!hearsNotices(vm)) return { ran: [], heard: false };
    if (!listensTo(vm).includes(kind)) return { ran: [], heard: false };
    const got = noticeOf(n, noticeKinds(vm));
    if (!got.ok) { this.log(`the notice '${kind}' is not heard: ${got.why}`); return { ran: [], heard: false }; }
    if (got.notice.id) {
      if (this.heard.has(got.notice.id)) return { ran: [], heard: false };
      this.heard.add(got.notice.id);
      if (this.heard.size > HEARD_MEMORY) this.heard.delete(this.heard.values().next().value);
    }
    const host = this.page.host || {};
    if (typeof host.bind !== 'function') { this.log(`the notice '${kind}' is not heard: this host does not bind with a notice`); return { ran: [], heard: false }; }
    const ask = { event: bindEvent(got.notice) };
    const answer = (await host.bind(ask)) || {};
    if (isObj(answer.viewModel) && typeof this.page.adopt === 'function') this.page.adopt(answer.viewModel);
    const on = isObj(answer.on) ? answer.on : isObj(answer.viewModel) && isObj(answer.viewModel.on) ? answer.viewModel.on : {};
    const ran = [];
    for (const entry of noticeEntries(on).filter((e) => e.kind === kind)) {
      const { effects, left } = noticeEffects(entry.do);
      left.forEach((e) => this.log(`the effect '${text(isObj(e) ? e.do : e)}' does not run for a notice: it was left out`));
      if (!effects.length || typeof this.page.run !== 'function') continue;
      ran.push({ kind, result: await this.page.run(effects, { trigger: NOTICE_TRIGGER, kind }) });
    }
    return { ran, heard: true };
  }
}
