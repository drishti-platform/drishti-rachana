// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// An application's shell as the painter hands it to its host (SPEC 2.18.1; ViewModel contract 1.10, AppView). The host draws the chrome: its
// own navigation (a rail, tabs, a menu), its addresses and its title bar. The painter draws page content only and gives the host a navigation
// MODEL: the sections and entries of the AppView (already filtered per reader by compileApp), which page is current, and the page facts the
// chrome needs. Nothing here builds an address, decides a right or reads a row.
//
// The events between pages (2.18.3.4) travel inside one reader's screen: `AppEvents` is the default in-page bus a host may use (every page
// open for the same reader hears an event, the sender included); a host with pages in several frames or tabs gives its own bus.

const isObj = (v) => v !== null && typeof v === 'object' && !Array.isArray(v);
const text = (v) => (v == null ? '' : String(v));

/** Whether two argument maps say the same (key order never matters). */
export function sameArgs(a, b) {
  const x = isObj(a) ? a : {}, y = isObj(b) ? b : {};
  const kx = Object.keys(x).filter((k) => x[k] != null && x[k] !== '').sort(), ky = Object.keys(y).filter((k) => y[k] != null && y[k] !== '').sort();
  return kx.length === ky.length && kx.every((k, i) => k === ky[i] && text(x[k]) === text(y[k]));
}

/**
 * The navigation model of an AppView for the host's chrome. `here` is the page shown now ({page, args}); an entry is current when it names
 * that page and either carries no args or the same args. A page no entry names is still a page (reached by go) and is listed in `pages`.
 * @param {Object} app the AppView (compileApp's answer, contract 1.10)
 * @param {{page?: string, args?: Object}} [here]
 * @returns {{name: string, version: number, title: string, start: string, current: ?string, sections: Array, pages: Array, events: string[]}}
 */
export function navModel(app, here) {
  if (!isObj(app) || !Array.isArray(app.pages)) throw new Error('navModel: an AppView is needed (compileApp answers one)');
  const at = isObj(here) ? here : {};
  const byId = new Map(app.pages.filter(isObj).map((p) => [text(p.id), p]));
  const current = at.page && byId.has(text(at.page)) ? text(at.page) : null;
  const sections = (Array.isArray(app.nav) ? app.nav : []).filter(isObj).map((s) => {
    const entries = (Array.isArray(s.entries) ? s.entries : []).filter((e) => isObj(e) && byId.has(text(e.page))).map((e) => {
      const page = byId.get(text(e.page));
      const out = { page: text(e.page), label: text(e.label || page.title), current: current === text(e.page) && (!isObj(e.args) || sameArgs(e.args, at.args)) };
      if (e.icon || page.icon) out.icon = text(e.icon || page.icon);
      if (isObj(e.args)) out.args = Object.assign({}, e.args);
      return out;
    });
    const sec = { entries };
    if (s.label != null) sec.label = text(s.label);
    if (s.icon) sec.icon = text(s.icon);
    return sec;
  }).filter((s) => s.entries.length);
  const named = new Set(sections.flatMap((s) => s.entries.map((e) => e.page)));
  const pages = app.pages.filter(isObj).map((p) => {
    const out = { id: text(p.id), title: text(p.title), sutra: text(p.sutra), inNav: named.has(text(p.id)) };
    if (p.icon) out.icon = text(p.icon);
    if (isObj(p.args)) out.args = Object.assign({}, p.args);
    return out;
  });
  return { name: text(app.name), version: Number(app.version) || 1, title: text(app.title || app.name), start: text(app.start), current, sections, pages,
    events: (Array.isArray(app.events) ? app.events : []).filter(isObj).map((e) => text(e.name)) };
}

/**
 * The page a `go` opens, checked against the AppView: {page, args, target} or {refused: words}. The host still decides (and builds the address);
 * this only says whether the application has the page at all (a page the reader may not use is not in the AppView: compileApp left it out).
 */
export function goTarget(app, effect) {
  const pages = isObj(app) && Array.isArray(app.pages) ? app.pages.filter(isObj) : [];
  const p = pages.find((x) => text(x.id) === text(effect && effect.page));
  if (!p) return { refused: `the application has no page '${text(effect && effect.page)}' for this reader` };
  const args = Object.assign({}, isObj(effect.args) ? effect.args : {}, isObj(p.args) ? p.args : {});        // the application's fixed args win: a link cannot change them
  return Object.assign({ page: text(p.id), args }, effect.target ? { target: effect.target } : {});
}

/**
 * The application state as the host keeps it for one reader (2.18.1): typed declarations, values per id, `session` or `user` memory. The host
 * passes a store for `user` values ({get(key), set(key, value)}: its view-state store); `session` values live as long as this object. Values are
 * reader input, never a right or a figure: they go to each bind as text (`app.state.<id>`), and a value that does not fit its type is dropped.
 */
export class AppState {
  constructor(app, store) {
    this.decls = new Map((isObj(app) && Array.isArray(app.state) ? app.state : []).filter(isObj).map((d) => [text(d.id), d]));
    this.store = store || null;
    this.prefix = 'app:' + text(app && app.name) + ':';
    this.session = new Map();
  }

  /** Whether a text fits a declared type. */
  static fits(type, v) {
    if (v == null || v === '') return true;
    const s = text(v);
    if (type === 'number') return /^-?\d+(\.\d+)?([eE][-+]?\d+)?$/.test(s);
    if (type === 'boolean') return s === 'true' || s === 'false';
    if (type === 'date') return /^\d{4}-\d{2}-\d{2}$/.test(s);
    return true;
  }

  get(id) {
    const d = this.decls.get(text(id));
    if (!d) return undefined;
    const v = d.remember === 'user' && this.store ? this.store.get(this.prefix + d.id) : this.session.get(d.id);
    return v === undefined ? undefined : v;
  }

  /** Writes a value (null clears it: the default stands); a value that does not fit is dropped (answers false). */
  set(id, value) {
    const d = this.decls.get(text(id));
    if (!d) return false;
    const v = value == null ? null : Array.isArray(value) ? value.map(text).join(',') : text(value);
    if (v !== null && !AppState.fits(d.type, v)) return false;
    if (d.remember === 'user' && this.store) this.store.set(this.prefix + d.id, v);
    else if (v === null) this.session.delete(d.id); else this.session.set(d.id, v);
    return true;
  }

  /** The values a bind carries: `app.state.<id>` to text, for every id with a value. */
  bindValues() {
    const out = {};
    for (const id of [...this.decls.keys()].sort()) { const v = this.get(id); if (v != null) out['app.state.' + id] = v; }
    return out;
  }

  /** Takes the state writes of a page (a ViewModel's state list, or a run of effects): the `app.state.<id>` ones only. */
  take(changes) {
    for (const [k, v] of Object.entries(isObj(changes) ? changes : {})) if (k.startsWith('app.state.')) this.set(k.slice('app.state.'.length), v);
  }
}

/** The default bus of application events for the pages of one reader in one window (2.18.3.4). */
export class AppEvents {
  constructor() { this.pages = new Set(); }

  /** A page that listens: fn({name, payload}). Answers a function that stops it. */
  listen(fn) { this.pages.add(fn); return () => this.pages.delete(fn); }

  /** Sends an event to every listening page, the sender included, one after the other. */
  async send(event) {
    const e = { name: text(event && event.name), payload: isObj(event && event.payload) ? Object.assign({}, event.payload) : {} };
    for (const fn of [...this.pages]) { try { await fn(e); } catch (x) { /* one page's failure never stops the others */ } }
    return { done: true, heard: this.pages.size };
  }
}
