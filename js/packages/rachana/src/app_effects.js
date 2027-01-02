// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Level 1.10's effects in the painter (SPEC 2.18.3, 2.18.9; ViewModel contract 1.10): which effects leave the page, the one list runner that
// keeps their order, and the shape the panel painter (Drishti Elements' <elements-view>) is handed. The runner computes nothing: every effect
// arrives evaluated in the ViewModel; `go`, `submit`, `refresh`, `fire` and `export` go to the host, which decides; `copy` is the one effect the
// painter runs itself; a `host` effect on an action contract goes to the host, which draws the confirmation with the server's words first.
//
// How a list reaches the panel painter. Elements runs set, toggle, clear, notify, open, close and host itself and does not know the six effects
// of 1.10. So `adaptEffects` cuts every effect list at its first "app effect" (one of the six, or a `host` effect on a contract): the head stays
// for Elements, the rest becomes ONE host effect (`rachana.app-effects`) that names the tail in a table. Elements hands that effect to
// options.host.run in its turn, after the head ran, with the submitted values filled in (withEvent); the runner then runs the tail in order.
// A list that holds `submit` runs what follows it only once the answer's outcome is `sent` (2.18.3.2).

/** Contract 1.10's six effects (SPEC 2.18.3). */
export const APP_EFFECTS = Object.freeze(['go', 'submit', 'refresh', 'fire', 'export', 'copy']);
/** The effects a panel painter of contract 1.9 runs itself or hands on (2.8 item 4, 2.11.5). */
export const BASE_EFFECTS = Object.freeze(['set', 'toggle', 'clear', 'notify', 'host', 'open', 'close']);
/** The action name of the one host effect that carries a list's tail to the runner. */
export const TAIL_ACTION = 'rachana.app-effects';
/** SPEC 2.18.3.6: the most a `copy` puts on the clipboard. */
export const COPY_MAX = 10000;
/** SPEC 2.18.9: the most of a Sutra's own `confirm:` a write contract's confirmation shows, after the server's words. */
export const PAGE_CONFIRM_MAX = 200;
/** SPEC 2.18.3.4: an event's payload, evaluated: at most 16 fields and 4 KB of text. */
export const PAYLOAD_FIELDS = 16;
/** The most characters one text value of an effect payload may hold. */
export const PAYLOAD_TEXT = 4096;

const isObj = (v) => v !== null && typeof v === 'object' && !Array.isArray(v);

/** A level or contract as numbers (1.10 is ten, never one): [major, minor]. Text comparison of levels is never used. */
export function levelOf(v) {
  const m = /^(\d+)(?:\.(\d+))?/.exec(String(v == null ? '' : v));
  return m ? [Number(m[1]), Number(m[2] || 0)] : [0, 0];
}

/** -1, 0 or 1: a level against another, as numbers. */
export function compareLevels(a, b) {
  const x = levelOf(a), y = levelOf(b);
  return x[0] !== y[0] ? Math.sign(x[0] - y[0]) : Math.sign(x[1] - y[1]);
}

/** Whether an effect is one the runner handles (one of the six, or a host effect on an action contract), not the panel painter. */
export function isAppEffect(e) {
  return isObj(e) && (APP_EFFECTS.includes(e.do) || (e.do === 'host' && isObj(e.contract)));
}

/** Whether a value is an effect list (every item an EffectView: an object with a known `do`). An empty list is not one (nothing to cut). */
export function isEffectList(v) {
  return Array.isArray(v) && v.length > 0 && v.every((e) => isObj(e) && typeof e.do === 'string' && (APP_EFFECTS.includes(e.do) || BASE_EFFECTS.includes(e.do)));
}

/**
 * The ViewModel as the panel painter is handed it, and the table of tails. Pure: the ViewModel given is not changed.
 * Every effect list anywhere in the view (a row's, a mark's, an action's, a control's, a form's, a flow's next and back) is cut at its first
 * app effect; an action whose list holds a write contract loses its own `confirm` to the tail (the host shows it after the server's words, one
 * question, 2.18.9). The page's own `on` (2.18.4) is not a list of a gesture: it is left to the page runner and taken out of the copy.
 * @param {Object} vm a ViewModel of contract 1.10 (or older: then nothing changes but the copy)
 * @returns {{vm: Object, tails: Map<string, {effects: Object[], pageConfirm: ?string}>}}
 */
let SEQ = 0;                                  // carriers are named once per page lifetime: a carrier of an older view never names a newer tail
/** The view model with its application effects rewritten into the form the painter takes; the first confirm of a list guards the rest. */
export function adaptEffects(vm) {
  const tails = new Map();
  const cut = (list, pageConfirm) => {
    const at = list.findIndex(isAppEffect);
    if (at < 0) return list.map(walk);
    const tail = list.slice(at), token = 't' + (++SEQ), withEvent = {};
    tail.forEach((e, j) => {
      if (isObj(e.withEvent)) Object.keys(e.withEvent).sort().forEach((k) => { withEvent[j + '.' + k] = e.withEvent[k]; });
      if (e.do === 'set' && typeof e.event === 'string') withEvent[j + '.$event'] = e.event;
    });
    tails.set(token, { effects: tail.map((e) => Object.assign({}, e)), pageConfirm: typeof pageConfirm === 'string' ? pageConfirm : null });
    const carrier = { do: 'host', action: TAIL_ACTION, with: { list: token } };
    if (Object.keys(withEvent).length) carrier.withEvent = withEvent;
    return list.slice(0, at).map(walk).concat([carrier]);
  };
  const walk = (v) => {
    if (Array.isArray(v)) return isEffectList(v) ? cut(v, null) : v.map(walk);
    if (!isObj(v)) return v;
    const out = {};
    const effectsKey = Object.keys(v).find((k) => isEffectList(v[k]) && v[k].some((e) => e.do === 'host' && isObj(e.contract)));
    const movesConfirm = typeof v.confirm === 'string' && effectsKey !== undefined;      // an action whose list writes through a contract
    for (const k of Object.keys(v)) {
      if (movesConfirm && k === 'confirm') continue;
      out[k] = movesConfirm && k === effectsKey ? cut(v[k], v.confirm) : walk(v[k]);
    }
    return out;
  };
  const copy = isObj(vm) ? walk(Object.assign({}, vm, { on: undefined })) : vm;
  if (isObj(copy)) delete copy.on;
  return { vm: copy, tails };
}

/**
 * The tail a carrier effect names, with the submitted values Elements filled in (its `with`, keys `<place>.<name>`) put back where each
 * effect reads them: a go's args, a fire's payload, a host effect's with, a set's value. Answers null for an effect that is no carrier.
 * @param {Object} carrier the host effect Elements handed to options.host.run
 * @param {Map} tails the table adaptEffects answered
 */
export function tailOf(carrier, tails) {
  if (!isObj(carrier) || carrier.do !== 'host' || carrier.action !== TAIL_ACTION || !isObj(carrier.with)) return null;
  const t = tails.get(String(carrier.with.list));
  if (!t) return null;
  const filled = {};
  for (const k of Object.keys(carrier.with)) {
    const m = /^(\d+)\.(.+)$/.exec(k);
    if (m) (filled[m[1]] = filled[m[1]] || {})[m[2]] = carrier.with[k];
  }
  const effects = t.effects.map((e, j) => {
    const f = filled[String(j)];
    if (!f) return e;
    const out = Object.assign({}, e);
    delete out.withEvent;
    if (e.do === 'set' && '$event' in f) { out.value = f.$event; delete out.event; }
    const into = e.do === 'go' ? 'args' : e.do === 'fire' ? 'payload' : e.do === 'host' ? 'with' : null;
    if (into) {
      out[into] = Object.assign({}, isObj(e[into]) ? e[into] : {});
      Object.keys(f).filter((k) => k !== '$event').forEach((k) => { out[into][k] = f[k]; });
    }
    return out;
  });
  return { effects, pageConfirm: t.pageConfirm };
}

/** A fire's payload as it may travel (2.18.3.4): {ok} or {ok: false, why} when it has more than 16 fields or 4 KB of text once evaluated. */
export function payloadFits(payload) {
  const p = isObj(payload) ? payload : {};
  if (Object.keys(p).length > PAYLOAD_FIELDS) return { ok: false, why: `the event carries ${Object.keys(p).length} fields; at most ${PAYLOAD_FIELDS} travel` };
  const size = Object.keys(p).reduce((s, k) => s + k.length + (p[k] == null ? 0 : (Array.isArray(p[k]) ? p[k].join(',') : String(p[k])).length), 0);
  if (size > PAYLOAD_TEXT) return { ok: false, why: `the event carries ${size} characters; at most ${PAYLOAD_TEXT} travel` };
  return { ok: true };
}

/** A copy's text as the clipboard gets it (2.18.3.6): cut at 10,000 characters, and whether it was cut. */
export function copyText(text) {
  const t = text == null ? '' : String(text);
  return t.length > COPY_MAX ? { text: t.slice(0, COPY_MAX), cut: true } : { text: t, cut: false };
}

/**
 * The words of a write contract's confirmation, in the order the host shows them (2.18.9): the server's words first (the contract's
 * `confirm`, filled in by the server from the inputs), then the page's own words, marked as the page's, at most 200 characters.
 * @param {?string} serverWords what the host's server answered for this action and these inputs
 * @param {?string} pageWords the Sutra's own `confirm:` on the action, if any
 * @returns {Array<{from: 'server'|'page', text: string, cut?: boolean}>}
 */
export function confirmationWords(serverWords, pageWords) {
  const out = [];
  out.push({ from: 'server', text: serverWords == null || serverWords === '' ? '' : String(serverWords) });
  if (typeof pageWords === 'string' && pageWords.trim()) {
    const cut = pageWords.length > PAGE_CONFIRM_MAX;
    out.push(Object.assign({ from: 'page', text: cut ? pageWords.slice(0, PAGE_CONFIRM_MAX) : pageWords }, cut ? { cut: true } : {}));
  }
  return out;
}

/**
 * Runs effect lists in order for one painted page. The host is the page's: {go, refresh, fire, export, run, notify, clipboard, log}, each
 * optional (a missing hook means the effect is not available on this host: it is reported through `log`, never done another way). The
 * panel side is {runBase(effects, where) -> Promise, submit(panel) -> Promise<{outcome, problems?}>, panel(id) -> PanelView|null}.
 */
export class EffectRunner {
  constructor(host, panels) {
    this.host = host || {};
    this.panels = panels;
  }

  /** Reports what could not be done, through the host's log (a host without one is told nothing; nothing else happens). */
  log(text, effect) { if (typeof this.host.log === 'function') { try { this.host.log(text, effect); } catch (e) { /* the host's log never stops a list */ } } }

  /**
   * Runs a list in order. Base effects run by the panel painter in batches (state writes rebind once per batch); each app effect waits for the
   * one before it. Answers what ran: [{effect, result}] and whether the list stopped (a refused submit).
   * @param {Object[]} effects evaluated EffectViews
   * @param {Object} where {panel?, trigger?, mark?}
   * @param {{pageConfirm?: string}} [o]
   */
  async run(effects, where, o) {
    const ran = [];
    let batch = [];
    const flush = async () => { if (batch.length) { const b = batch; batch = []; await this.panels.runBase(b, where || {}); b.forEach((e) => ran.push({ effect: e })); } };
    for (const e of Array.isArray(effects) ? effects : []) {
      if (!isAppEffect(e)) { batch.push(e); continue; }
      await flush();
      const result = await this.one(e, where || {}, o || {});
      ran.push({ effect: e, result });
      if (e.do === 'submit' && !(result && result.outcome === 'sent')) return { ran, stopped: true };
    }
    await flush();
    return { ran, stopped: false };
  }

  /** @private one app effect */
  async one(e, where, o) {
    const h = this.host;
    const call = async (name, arg) => {
      if (typeof h[name] !== 'function') { this.log(`this host does not offer '${e.do}': the effect is not run`, e); return { done: false }; }
      return (await h[name](arg, where)) || { done: true };
    };
    switch (e.do) {
      case 'go': return call('go', Object.assign({ page: e.page, args: isObj(e.args) ? Object.assign({}, e.args) : {} }, typeof e.app === 'string' && e.app ? { app: e.app } : {}, e.target ? { target: e.target } : {}));   // app: another application's page (1.13)
      case 'refresh': return call('refresh', Object.assign({ scope: e.scope || 'page' }, Array.isArray(e.names) ? { names: e.names.slice() } : {}));
      case 'fire': {
        const fits = payloadFits(e.payload);
        if (!fits.ok) { this.log(`the event '${e.name}' is not sent: ${fits.why}`, e); return { done: false, why: fits.why }; }
        return call('fire', { name: e.name, payload: isObj(e.payload) ? Object.assign({}, e.payload) : {} });
      }
      case 'export': {
        const p = this.panels.panel ? this.panels.panel(e.panel) : null;
        return call('export', Object.assign({ panel: e.panel, format: e.format }, e.fileName !== undefined ? { fileName: e.fileName } : {}, p && p.scenario === true ? { scenario: true } : {}));
      }
      case 'copy': {
        const c = copyText(e.text);
        const clip = typeof h.clipboard === 'function' ? h.clipboard : (t) => globalThis.navigator && navigator.clipboard ? navigator.clipboard.writeText(t) : Promise.reject(new Error('no clipboard'));
        try { await clip(c.text); } catch (x) { this.log('the text could not be put on the clipboard', e); return { done: false }; }
        if (c.cut && typeof h.notify === 'function') h.notify({ do: 'notify', text: `Copied the first ${COPY_MAX.toLocaleString('en')} characters; the rest was cut`, tone: 'warn' }, where);
        return { done: true, cut: c.cut };
      }
      case 'submit': return this.panels.submit(e.panel);
      case 'host': {                                                                         // a write (or compute) contract: the host asks, the host runs
        if (typeof h.run !== 'function') { this.log(`this host does not run '${e.action}'`, e); return { done: false }; }
        const ask = Object.assign({ contract: Object.assign({}, e.contract) }, o.pageConfirm ? { pageConfirm: confirmationWords('', o.pageConfirm)[1].text } : {});
        return (await h.run(e, where, ask)) || { done: true };
      }
      default: return { done: false };
    }
  }
}
