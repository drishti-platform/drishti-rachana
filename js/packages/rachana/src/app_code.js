// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Code panels in the painter (SPEC 2.20, the `code` profile; ViewModel contract 1.12; GenUI L3 contract 1.0, section 2): a host panel whose
// HostPanel.kind is `code` is mounted through the sandbox host library (DrishtiSandbox of Drishti Elements' drishti-sandbox) by names only:
// the application, its stored version (a hex prefix of the store's content hash, from the host; never the view's integer), the page and
// the panel. The view carries no bundle, no address and no declaration; the library learns them
// from the server's mount answer and draws its own bar, frame and refusals. The painter hands it the page's state store and one effect
// runner: a valid emit runs the panel's own `on.<event>` list through the panel painter's fire (contract 2 rule 6). Where the library is not
// loaded, the layer is off or the sandbox is not healthy, nothing is mounted: the panel is its alt, its why and one line with the reason.

import { altBox, plainData, stateValue } from './app_elements.js';

const isObj = (v) => v !== null && typeof v === 'object' && !Array.isArray(v);
const text = (v) => (v == null ? '' : String(v));

/** The panel kind of a code panel (SPEC 2.20.7). */
export const CODE_KIND = 'code';
/** A name the sandbox takes for an application, page or panel (contract 2: names only). */
const NAME = /^[A-Za-z0-9][A-Za-z0-9_.-]{0,99}$/;
/** The stored version a code panel is mounted at: a prefix of the store's content hash (gate GB ruling 7), never the view's integer. */
export const CODE_VERSION = /^[0-9a-f]{16,60}$/;

/** The words the code panel painter uses (a host may pass its own through options.messages). */
export const CODE_WORDS = Object.freeze({
  codeWhy: 'Why custom code: {why}',
  codeNoLibrary: 'Generated code is not available here: the sandbox library is not loaded',
  codeNoApp: 'Generated code runs only in a page of an application',
  codeNoVersion: 'Generated code is not available here: the host gave no stored version of the application',
  codeOff: 'Generated code is not available here'
});

const say = (words, k, vars) => text((words && words[k]) || CODE_WORDS[k]).replace(/\{(\w+)\}/g, (m, n) => (vars && vars[n] !== undefined ? String(vars[n]) : m));

/**
 * The page's state as the sandbox reads and writes it (contract 2: {get, set, subscribe}). A code panel names states by their bare id
 * (SPEC 2.20.3): the page's own state `<id>`, else the application's `app.state.<id>`. Reads come from the view now; a write is a `set` run by
 * the page (the page binds again and the new view is taken in through `took`, which tells the subscribers what changed).
 */
export class PageStore {
  /**
   * @param {function(): ?Object} view the page's ViewModel now
   * @param {function(Object[], Object): *} write runs `set` effects ({do, state, value}) as the page's own
   */
  constructor(view, write) { this.view = view; this.write = write; this.subs = new Set(); this.last = new Map(); }

  /** @private the painter's id of a bare id: the page's own, else the application's; null when the view holds neither */
  idOf(id) {
    const states = (isObj(this.view()) && Array.isArray(this.view().state) ? this.view().state : []).filter(isObj);
    const s = text(id);
    if (states.some((x) => x.id === s && !x.remember)) return s;
    if (states.some((x) => x.id === 'app.state.' + s)) return 'app.state.' + s;
    if (states.some((x) => x.id === s)) return s;
    return null;
  }

  /** The value of a state by its bare id (null when empty or not held). */
  get(id) {
    const key = this.idOf(id);
    if (key === null) return null;
    const s = this.view().state.find((x) => isObj(x) && x.id === key);
    const v = s ? s.value : null;
    return v === undefined ? null : Array.isArray(v) ? v.slice() : v;
  }

  /** Writes a state by its bare id, as an effect `set` would; a value that is no state value, or a state the page lacks, is not written. */
  set(id, value) {
    const key = this.idOf(id);
    if (key === null || !stateValue(value)) return false;
    this.write([{ do: 'set', state: key, value: Array.isArray(value) ? value.slice() : value }], { trigger: 'code' });
    return true;
  }

  /** Calls fn(id, value) for each state whose value changed in a new view (by its bare id); answers the unsubscribe. */
  subscribe(fn) { this.subs.add(fn); return () => this.subs.delete(fn); }

  /** A new view was taken in: tells the subscribers each state that changed. */
  took() {
    const states = (isObj(this.view()) && Array.isArray(this.view().state) ? this.view().state : []).filter(isObj);
    for (const s of states) {
      const bare = s.id.startsWith('app.state.') ? s.id.slice('app.state.'.length) : s.id;
      const now = JSON.stringify(s.value === undefined ? null : s.value);
      if (this.last.has(s.id) && this.last.get(s.id) !== now) this.subs.forEach((fn) => { try { fn(bare, s.value === undefined ? null : s.value); } catch (e) { /* a subscriber's own error */ } });
      this.last.set(s.id, now);
    }
  }
}

/**
 * The panel kind `code`. Its hooks come from the application page (options.host): codeMount() -> {sandbox, app, version, page, store,
 * apiBase?} or null (no library, not a page of an application). The panel's own `on` lists run through the panel painter's fire.
 */
export const codeKind = {
  paint(body, panel, ctx) {
    const doc = ctx.doc, words = Object.assign({}, CODE_WORDS, ctx.messages || {});
    const hook = (n) => (typeof ctx.hook === 'function' ? ctx.hook(n) : null);
    const pid = text(panel && panel.id);
    let d = isObj(panel && panel.data) ? panel.data : {};
    let handle = null, shown = null, gone = false;
    const why = () => (d.why ? say(words, 'codeWhy', { why: text(d.why) }) : '');
    const refuse = (reason) => {
      if (shown) shown.remove();
      shown = altBox(doc, d, null, 'rv-code-alt');
      if (why()) shown.appendChild(textP(doc, 'rv-code-why', why()));
      shown.appendChild(textP(doc, 'rv-el-why', reason));
      body.appendChild(shown);
      return null;
    };
    const ready = (async () => {
      const m = hook('codeMount') ? hook('codeMount')() : null;
      const box = m && m.sandbox;
      if (!box || typeof box.mount !== 'function' || typeof box.available !== 'function') return refuse(say(words, 'codeNoLibrary'));
      if (!NAME.test(text(m.app)) || !NAME.test(text(m.page)) || !NAME.test(pid)) return refuse(say(words, 'codeNoApp'));
      if (!CODE_VERSION.test(text(m.version))) return refuse(say(words, 'codeNoVersion'));
      let a;
      try { a = await box.available(m.apiBase ? { apiBase: m.apiBase } : undefined); } catch (e) { a = { ok: false, code: 'SBX-109', reason: 'the server could not be asked' }; }
      if (gone) return null;
      if (!a || a.ok !== true) return refuse((a && a.code ? a.code + ': ' : '') + text((a && a.reason) || say(words, 'codeOff')));
      const holder = doc.createElement('div');
      holder.setAttribute('class', 'rv-code');
      holder.setAttribute('data-code-panel', pid);
      body.appendChild(holder);
      shown = holder;
      const effects = (event, detail) => {
        const lists = isObj(d.on) ? d.on : {};
        if (!Array.isArray(lists[event]) || !lists[event].length || typeof ctx.fire !== 'function') return null;
        const plain = plainData(detail);
        return ctx.fire(pid, text(event), 0, plain === undefined ? null : plain);
      };
      handle = await box.mount(holder, Object.assign({ app: text(m.app), version: text(m.version), page: text(m.page), panel: pid, store: m.store, effects },
        m.apiBase ? { apiBase: m.apiBase } : {}, typeof m.onStatus === 'function' ? { onStatus: (s) => m.onStatus(pid, s) } : {}));
      if (gone && handle && typeof handle.stop === 'function') handle.stop('the page was left');
      return handle;
    })();
    return {
      ready,
      update(p) { d = isObj(p && p.data) ? p.data : d; },                         // the mount stands: its declaration is the server's, not the view's
      dispose() { gone = true; if (handle && typeof handle.stop === 'function') handle.stop('the page was left'); if (shown) shown.remove(); shown = null; }
    };
  }
};

function textP(doc, cls, words) {
  const p = doc.createElement('p');
  p.setAttribute('class', cls);
  p.textContent = String(words);
  return p;
}
