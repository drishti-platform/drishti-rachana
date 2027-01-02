// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// <rachana-view>: a Sutra compiled and bound in the page and painted by Drishti Elements' painter (<elements-view>, Elements 3.5 (tag v3.5.1),
// vendored under js/vendor/drishti-elements/5.3.0: load drishti-elements.js before this module). The element holds no meaning of its own:
// the bundle compiles, plans, binds and diffs; Elements' rdpSource (the one Data Protocol client) fetches; the painter paints.
//
//   <script src="/vendor/drishti-elements/5.3.0/drishti-elements.js"></script>
//   <script type="module" src="/rachana/src/rachana_view.js"></script>
//   <rachana-view src="/sutras/sales.sutra.yaml" data="/rdp/v1" runtime="/rachana/dist/rachana.runtime.js"
//                 formats="/spec/1/formats.yaml" live></rachana-view>
//
// Attributes: elements (the address of drishti-elements.js, for a worker; default the page's script tag), src (the Sutra's address), data (the Data Protocol base), runtime (the runtime bundle), formats (format tables, comma
// separated, Core's first), today (the as-of date), allow (other data origins, space separated),
// as-of (read as of an ISO time or a host's opaque position: every read carries it, the view is historical, never followed or written),
// worker (bind in a Web Worker: the runtime, the Data Protocol source (imported from the pack: the `elements` attribute or the page's drishti-elements script) and the plan, decode, bind and diff work run off the page's main thread,
// only painting stays on it; falls back to the main thread, same output, when Workers are unavailable, the page's fetch is wrapped or the host gave its own, or form="arrow"),
// live (follow the live tables), form (rows as json, arrow or ndjson; arrow needs js/vendor/apache-arrow's script loaded first and is
// asked only of tables that declare it). Properties: sutra (the text instead of src), record (the host's record), args (the page's arguments, name to text: a page of an application is opened with them), controls (values),
// host ({notify(effect, where), run(effect, where)}: the page's own handling of a Sutra's notify and host effects; the painter runs none), asOf (the as-of attribute), historical (read only: the last load read the past), linkResolver (link => absolute address or null), fetch (the host's fetch), files (the libraries a Sutra uses: {'rachana_libs/<library>/<path>': text}).
//
// Portable-view principles: every address the element is given is resolved once, against the page, to an absolute address; a link of
// the view gets its address only from the host's linkResolver and only when that address is absolute (a relative one would mean
// something else in every page that embeds the view): otherwise the link is a button that raises elements-view:link for the host.
// Live tables' edits (PROTOCOL 16): the painter's live panel saves a cell or record through options.tables(ref).write; the element sends
// it with Elements' rdpSource (the CSRF token from <meta name="rachana-csrf"> when the page has one), asks host.write({table, change}) first
// when the host has it (false refuses), and raises rachana-view:write {table, change, answer | error} after. element.write(table, change)
// does the same for a host's own button.
// RachanaView.registerKind(name, def) / registerKind(): a host's own panel kind for the painter (Elements' registerKind, passed through).
// Links (PROTOCOL 4.1): the view fetches the data host's link map (the base document's `links`) once per load, revalidates it with If-None-Match (refreshLinks()) and answers the painter's links.href from it; the host's linkResolver, when set, is asked first. No address is ever written in a Sutra or a page; a kind the map lacks is plain text.
// Applications (level 1.10): a ViewModel of contract 1.10 is painted through app_view.js (effects, a page's on, flows, edits as change requests,
// scenario and preview marks, page links); the host gains go, pageHref, fire, export, flow, change, clipboard and log (docs/IN_YOUR_APP.md),
// and element.hear({name, payload}) delivers an application event (the page binds again with it and runs only that bind's on list).
// Events: rachana-view:links {version, kinds, signIn, error}, rachana-view:ready {viewModel, worker, historical}, rachana-view:change {frames | viewModel}, rachana-view:error {error}, rachana-view:write,
// rachana-view:go | fire | export (level 1.10, as handed to the host), rachana-view:log {text, effect} (what this host could not do).
import { RdpTables, elementsData, liveTables } from './rdp.js';
import { LinkMap, loadLinkMap } from './links.js';
import { Screen, loadRuntime } from './screen.js';
import { workerSupported, startWorker } from './worker_screen.js';
import { AppPage, isAppView } from './app_view.js';
import { element, nodes } from './nodes.js';

/** The tag name of the custom element. */
export const RACHANA_VIEW = 'rachana-view';
const DATE = /^\d{4}-\d{2}-\d{2}$/, INSTANT = /^\d{4}-\d{2}-\d{2}T[\d:.]+(Z|[+-]\d{2}:?\d{2})$/;

/** The ViewModel of a historical read (contract 1.3): `asOf` as the page was given it (a date, an instant, else the host's own position) and `historical`, so the painter offers no action on it. */
export function stampReading(vm, asOf, historical) {
  if (!historical || !vm) return vm;
  return Object.assign({}, vm, { asOf: DATE.test(asOf || '') ? { date: asOf } : INSTANT.test(asOf || '') ? { instant: asOf } : asOf ? { position: String(asOf) } : vm.asOf, historical: true });
}
const ABSOLUTE = /^[a-z][a-z0-9+.-]*:/i;

/** Registers <rachana-view> (or another tag); nothing when there is no window or the tag is taken. */
export function defineRachanaView(o) {
  o = o || {};
  const w = o.window || (typeof window !== 'undefined' ? window : null), tag = o.tag || RACHANA_VIEW;
  if (!w || !w.customElements || w.customElements.get(tag)) return false;

  class RachanaView extends w.HTMLElement {
    static get observedAttributes() { return ['src', 'data', 'runtime', 'formats', 'today', 'allow', 'live', 'form', 'libraries', 'as-of', 'worker']; }

    constructor() { super(); this.client = null; this._sutra = null; this.record = null; this.controls = {}; this.linkResolver = null; this.links = null; this.fetch = null; this.files = null; this.host = null; this.screen = null; this.app = null; this.words = null; this.args = null; this._gen = 0; this._asOf = null; this.historical = false; this.worker = false; }

    get asOf() { return this._asOf != null ? this._asOf : this.getAttribute('as-of'); }

    set asOf(v) { this._asOf = v == null || v === '' ? null : String(v); if (this.isConnected) this.refresh(); }

    set sutra(text) { this._sutra = text; if (this.isConnected) this.refresh(); }

    get sutra() { return this._sutra; }

    connectedCallback() { this.refresh(); }

    disconnectedCallback() { this.dispose(); }

    attributeChangedCallback(n, a, b) { if (a !== b && this.isConnected) this.refresh(); }

    /** The <elements-view> child that paints. */
    get painter() { return this.querySelector('elements-view'); }

    dispose() { if (this.screen) { this.screen.close(); this.screen = null; } }

    /** Whether this view binds in a Web Worker: asked for, supported, and nothing it reads or does lives only on the page (a host's fetch, a wrapped fetch, an Arrow form). */
    workerWanted() {
      return this.hasAttribute('worker') && this.getAttribute('worker') !== 'off' && workerSupported(w) && !this.fetch && !w.__rachanaFetchWrapped && !!this.elementsUrl()
        && (this.getAttribute('form') || 'json') !== 'arrow';
    }

    /** The address of drishti-elements.js (the `elements` attribute, else the page's script tag for it): what a worker imports to read tables with rdpSource. */
    elementsUrl() {
      const a = this.getAttribute('elements');
      if (a) return this.abs(a);
      const tag = w.document.querySelector && w.document.querySelector('script[src*="drishti-elements"]');
      return tag && tag.src ? tag.src : null;
    }

    abs(address) { return address ? new URL(address, w.document.baseURI).href : null; }

    refresh() {
      const gen = ++this._gen;
      Promise.resolve().then(() => gen === this._gen && this.draw(gen)).catch((error) => this.fail(error));
    }

    async draw(gen) {
      this.dispose();
      nodes(w.document);                                                               // no node builder on the page: the one NO_NODES error (rachana-view:error), before any fetch
      const f = this.fetch || ((u, i) => w.fetch(u, i));
      const text = this._sutra != null ? this._sutra : this.getAttribute('src') ? await (await f(this.abs(this.getAttribute('src')))).text() : null;
      if (text == null) return;
      const formats = [];
      for (const u of (this.getAttribute('formats') || '').split(',').map((s) => s.trim()).filter(Boolean)) formats.push(await (await f(this.abs(u))).text());
      let files = this.files || undefined;
      if (!files && this.getAttribute('libraries')) {       // a built site: the manifest lists the library files the page uses ({files: ['rachana_libs/<library>/<path>', ...]})
        const m = await (await f(this.abs(this.getAttribute('libraries')))).json(), got = {};
        await Promise.all(m.files.map(async (n) => { got[n] = await (await f(this.abs(n))).text(); }));
        files = got;
      }
      const meta = w.document.querySelector && w.document.querySelector('meta[name="rachana-csrf"]');
      const runtime = this.abs(this.getAttribute('runtime') || 'rachana.runtime.js');
      const asOf = this.asOf || null;
      const clientOptions = this.getAttribute('data') ? { base: this.abs(this.getAttribute('data')), origin: w.location.origin,
        allow: (this.getAttribute('allow') || '').split(/\s+/).filter(Boolean), form: this.getAttribute('form') || 'json',
        csrf: meta ? meta.getAttribute('content') : null, asOf } : null;
      // the page's own client: the painter's live panels read, follow and write through it (a worker view's tables are read in the worker)
      const elements = this.elementsUrl();
      const client = clientOptions ? new RdpTables(await elementsData(elements), Object.assign({ fetch: f, arrow: w.Arrow || null }, clientOptions)) : null;
      this.client = client;
      const opts = { sutra: text, today: this.getAttribute('today') || undefined, ctl: this.controls, record: this.record, args: this.args || undefined, files };
      let screen = null;
      if (this.workerWanted()) {                                                       // bind in a Worker; a worker that cannot start leaves the main-thread path below
        const attr = this.getAttribute('worker');
        let link = null;
        try { link = startWorker(w, attr && !['on', 'true'].includes(attr) ? this.abs(attr) : new URL('./view_worker.js', import.meta.url).href); } catch (e) { link = null; }
        if (link) {
          try { screen = await link.open({ runtime, formats, opts, client: clientOptions, elements }); } catch (e) {
            link.terminate();
            if (!e.workerFailed) throw e;                                                // a Sutra's own problem is the same on either path
          }
        }
        if (gen !== this._gen) { if (screen) screen.close(); return; }
      }
      this.worker = !!screen;
      if (!screen) {
        const rt = await loadRuntime(runtime, formats, 'core');
        if (gen !== this._gen) return;
        screen = new Screen(rt, Object.assign({}, opts, { client }));
      }
      this.screen = screen;
      await screen.load();
      if (gen !== this._gen) { screen.close(); return; }
      this.historical = !!screen.historical;
      const vm = stampReading(await screen.view(), asOf, this.historical);
      let painter = this.painter;
      if (!painter) { painter = element(w.document, 'elements-view'); this.appendChild(painter); }
      // links: the host's own linkResolver first, then the link map of the data host (PROTOCOL 4.1), the one source of an address; no map, no address
      const links = client ? new LinkMap({ fetch: f, headers: client.o.headers, credentials: client.o.credentials }) : null;
      this.links = links;
      if (links) {
        const got = await loadLinkMap(client, links);
        if (gen !== this._gen) { screen.close(); return; }
        this.emit('links', { version: got.version, kinds: links.kinds, signIn: links.signIn, error: got.error });
      }
      const own = this.linkResolver, resolver = own || links ? (link) => (own && own(link)) || (links ? links.href(link) : null) : null;
      // the screen's state (level 1.2): a click that writes state sends it back here; the bundle builds the view again and the painter draws the panels that read it
      const hooks = () => this.host || {};
      const host = { bind: (req) => {
          if (!this.screen) return null;
          if (!req.controls) return Promise.resolve(this.screen.setState(req.state)).then((m) => stampReading(m, this.asOf, this.historical));
          Object.assign(this.controls, req.controls);                                  // a control's change (on.change): its new value, the state beside it
          this.screen.stateDelta = Object.assign({}, req.state);
          return Promise.resolve(this.screen.controls(req.controls)).then((m) => stampReading(m, this.asOf, this.historical));
        },
        check: (req) => (this.screen ? this.screen.check(req.panel, req.values) : []),      // a form's rules are the runtime's, never the painter's
        confirm: hooks().confirm ? (text) => hooks().confirm(text) : undefined, allowed: hooks().allowed ? (name) => hooks().allowed(name) : undefined,
        notify: (e, where) => { if (hooks().notify) hooks().notify(e, where); }, run: (e, where) => { if (hooks().run) hooks().run(e, where); } };
      painter.options = { complete: this.hasAttribute('complete'), host, tables: client ? liveTables(client, (e) => this.onWrite(e)) : undefined, links: { href: (link) => { const h = resolver ? resolver(link) : null; return h && ABSOLUTE.test(h) ? h : null; }, signIn: links ? links.signIn : null } };
      this.app = isAppView(vm) ? new AppPage({ painter, host: this.appHost(), words: this.words || undefined }) : null;
      await this.show(vm);
      this.emit('ready', { viewModel: vm, worker: this.worker, historical: this.historical });
      if (this.hasAttribute('live')) {
        screen.live((change) => {
          if (change.viewModel) this.show(change.viewModel);
          else if (change.frames && change.frames.length && painter.handle) change.frames.forEach((fr) => painter.handle.patch(fr));
          this.emit('change', change);
        }, (error) => this.fail(error));
      }
    }

    /** Revalidates the link map (If-None-Match); when it changed, the view is painted again with the new addresses. */
    async refreshLinks() {
      if (!this.links || !this.client) return { changed: false };
      const got = await loadLinkMap(this.client, this.links);
      if (got.changed && this.painter && this.painter.viewModel) { const vm = this.painter.viewModel; this.painter.viewModel = vm; }
      this.emit('links', { version: got.version, kinds: this.links.kinds, signIn: this.links.signIn, error: got.error });
      return got;
    }

    /** New control values: the tables are read again through the new plan and the view painted again. */
    async setControls(values) {
      Object.assign(this.controls, values);
      if (!this.screen) return null;
      const vm = stampReading(await this.screen.controls(values), this.asOf, this.historical);
      if (this.painter) await this.show(vm);
      return vm;
    }

    /** Paints a ViewModel: a page of an application (contract 1.10) through the application painter (app_view.js), any other straight to the panel painter. */
    show(vm) {
      if (this.app) return this.app.paint(vm);
      if (this.painter) this.painter.viewModel = vm;
      return Promise.resolve(vm);
    }

    /** An event of the application this page hears (level 1.10, SPEC 2.18.4): the page binds again with it and runs that bind's on list. */
    hear(event) { return this.app ? this.app.hear(event) : Promise.resolve({ ran: [] }); }

    /**
     * The host of an application page, over this view's screen and the page's own host hooks (this.host; confirm and allowed stay the panel
     * painter's own hooks, as for any view): go, fire, export, change, run, notify, pageHref, clipboard and log are the page host's (go, fire and export are also raised as rachana-view:go | fire | export); a page hears its
     * own fire when the page host has no bus; refresh, a bind with an event and a flow's moves are answered here with the runtime bundle (a
     * bind with an event and a flow's draft are the screen operation view with `event` or `flows`; a step is checked and moved by the reference
     * runtime's fire), and a flow's send goes to the page host's flow. Level 1.11 and 1.12: elements, elementLibrary, codeVersion and
     * codeStatus are the page host's (the loaded Elements release, its loader, the sandbox's names and status).
     */
    appHost() {
      const view = this, user = () => view.host || {};
      const stamp = (m) => stampReading(m, view.asOf, view.historical);
      const pass = (n) => (arg, where, more) => { const u = user(); return typeof u[n] === 'function' ? u[n](arg, where, more) : undefined; };
      const raised = (n, fallback) => async (arg, where) => {
        view.emit(n, arg);
        const u = user();
        if (typeof u[n] === 'function') return u[n](arg, where);
        return fallback ? fallback(arg) : { done: false };
      };
      const host = {
        go: raised('go'), export: raised('export'), fire: raised('fire', (e) => view.hear(e)),
        run: pass('run'), notify: pass('notify'), pageHref: pass('pageHref'),
        elements: () => { const u = user(); return typeof u.elements === 'function' ? u.elements() : null; },                        // level 1.11: the loaded Elements release
        elementLibrary: (name) => { const u = user(); return typeof u.elementLibrary === 'function' ? u.elementLibrary(name) : Promise.reject(new Error('no loader')); },
        codeVersion: pass('codeVersion'), codeStatus: pass('codeStatus'),                                                       // level 1.12: the sandbox's names and status
        clipboard: (t) => { const u = user(); if (typeof u.clipboard === 'function') return u.clipboard(t); if (w.navigator && w.navigator.clipboard) return w.navigator.clipboard.writeText(t); throw new Error('no clipboard'); },
        log: (t, e) => { const u = user(); if (typeof u.log === 'function') u.log(t, e); else view.emit('log', { text: t, effect: e }); },
        change: async (req) => { const u = user(); return typeof u.change === 'function' ? u.change(req) : { outcome: 'refused', problems: [{ message: 'This page has no server to send the change to' }] }; },
        refresh: async () => { if (!view.screen) return { done: false }; const m = stamp(await view.screen.setState(view.screen.stateDelta || {})); await view.show(m); return { done: true }; },
        bind: async (req) => {                                                     // the view built again WITH the event (screen operation view, event): its on lists hear it
          if (!view.screen || !req || !req.event) return {};
          const ev = Object.assign({ name: req.event.name, payload: req.event.payload || {} }, typeof req.event.kind === 'string' ? { kind: req.event.kind } : {});   // a notice carries its kind (1.13)
          return { viewModel: stamp(await view.screen.hear(ev)) };
        },
        fireList: async (req) => {                                                 // a panel's list fired by the reference runtime (a progress panel's end, 1.13): evaluated there, run by the page
          if (!view.screen || !req) return { effects: [], problems: [{ message: 'The page is not bound' }] };
          const r = await view.screen.fire([{ panel: req.panel, trigger: req.trigger, values: req.values || {} }]);
          const step = (r.steps || [])[0] || {};
          return { effects: Array.isArray(step.effects) ? step.effects : [], problems: Array.isArray(step.problems) ? step.problems : [] };
        },
        flow: async (req) => {
          const u = user(), sc = view.screen;
          if (req.op === 'keep') { if (typeof u.flow === 'function') u.flow(req); return {}; }
          if (req.op === 'cancel') { if (typeof u.flow === 'function') await u.flow(req); return {}; }
          if (!sc) return { problems: [{ message: 'The page is not bound' }] };
          const flows = Object.assign({}, sc.flows || {}), cur = Object.assign({}, flows[req.panel] || {});
          const given = Object.assign({}, flows, { [req.panel]: Object.assign({}, cur, { step: req.step, values: req.values || {} }) });
          if (req.op === 'next' || req.op === 'back') {
            const r = await sc.fire([{ panel: req.panel, trigger: req.op, values: req.values || {} }], { flows: given });
            const step = (r.steps || [])[0] || {};
            if ((step.problems || []).length) return { problems: step.problems };
            const moved = ((step.viewModel && step.viewModel.panels) || []).find((p) => p && p.id === req.panel);
            given[req.panel].step = moved && moved.data && moved.data.step ? moved.data.step : req.step;
            if (typeof u.flow === 'function') u.flow({ op: 'keep', panel: req.panel, step: given[req.panel].step, values: req.values || {} });
            return { viewModel: stamp(await sc.setFlows(given)) };
          }
          if (req.op === 'send') {
            const problems = await sc.check(req.panel, req.values || {}, 'submit', given);
            if (problems.length) return { problems };
            if (typeof u.flow !== 'function') return { problems: [{ message: 'This page has no server to send the flow to' }] };
            const ans = (await u.flow(req)) || { outcome: 'refused', problems: [{ message: 'The flow was not sent' }] };
            if (ans.outcome !== 'sent') return { problems: ans.problems || [], answer: ans };
            given[req.panel].status = ans.status || 'submitted';
            return { answer: ans, viewModel: stamp(await sc.setFlows(given)) };
          }
          return {};
        }
      };
      return host;
    }

    /** The edit hook of the live panels: the host's write({table, change}) may refuse first; every answer or error is raised. */
    onWrite(e) {
      if (e.phase === 'before' && this.historical) return false;                     // the past is read only
      if (e.phase === 'before') return this.host && this.host.write ? this.host.write({ table: e.table, change: e.change }) : true;
      this.emit('write', e.error ? { table: e.table, change: e.change, error: e.error } : { table: e.table, change: e.change, answer: e.answer });
      return true;
    }

    /** A host's own write to a live table of this view's data (PROTOCOL 16), through the same hook. */
    write(table, change) {
      if (!this.client) return Promise.reject(new Error('this view has no data address'));
      return liveTables(this.client, (e) => this.onWrite(e))({ table }).write(change);
    }

    fail(error) { this.emit('error', { error }); }

    emit(name, detail) { this.dispatchEvent(new w.CustomEvent(`rachana-view:${name}`, { detail, bubbles: true, composed: true })); }
  }
  RachanaView.registerKind = registerKind;
  w.customElements.define(tag, RachanaView);
  return true;
}

/** A host's own panel kind for the painter: Elements' registerKind (drishti-views-core), passed through; throws when Elements is not loaded. */
export function registerKind(name, def, o) {
  const v = typeof window !== 'undefined' && window.Drishti && window.Drishti.elements && window.Drishti.elements.views_core;
  if (!v || typeof v.registerKind !== 'function') throw new Error('registerKind: load drishti-elements.js before it');
  return v.registerKind(name, def, o);
}

defineRachanaView();
// the application painter, for a page that paints a host's ViewModel itself (Rachana Studio's preview): RachanaApp.AppPage, RachanaApp.isAppView
if (typeof window !== 'undefined' && !window.RachanaApp) window.RachanaApp = Object.freeze({ AppPage, isAppView });
