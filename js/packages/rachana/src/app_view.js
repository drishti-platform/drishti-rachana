// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// One page of an application painted (SPEC 2.18; ViewModel contract 1.10). The panels are painted by Drishti Elements' painter (<elements-view>);
// this object paints what level 1.10 adds on top of it and owns nothing the server owns:
//   - the effects (app_effects.js): one runner keeps a list's order; go, submit, refresh, fire and export go to the host; copy is run here;
//   - a page's `on` (2.18.4): `on.enter` of the FIRST bind runs once; an event is handed to the host, the host binds again WITH the event,
//     and only `on.<name>` of THAT answer runs. The `on` lists of a bind without the event are never run (they were evaluated without it);
//   - flows (app_flow.js), edits as change requests (app_edit.js), scenario and preview marks (app_whatif.js), page links (RouteRef.page);
//   - the navigation model of the application for the host's chrome (app_shell.js): the host draws the chrome;
//   - element panels (contract 1.11, app_elements.js): the custom element of HostPanel.tag with its options, data places, binds and events,
//     after the view's elements pin is compared with the Elements release the page loaded;
//   - code panels (contract 1.12, app_code.js): mounted by names through the sandbox host library, with the page's state store and the
//     panel's own `on` lists as its one effect runner; its alt and why where the sandbox is off or unhealthy;
//   - complete applications (contract 1.13): the `progress` kind (app_progress.js), forms with upload and rows fields (app_form.js), the
//     notices a page hears (app_notice.js), the Save bar of a bulk table and the selections a `host:` sends (app_bulk.js), and moves (drag
//     and "Move to…", in place: app_drag.js).
// Nothing is painted that the server did not return: a figure the ViewModel lacks is the panel's empty state (Elements draws it), never a sum.
//
// The host of an application page (every hook optional; a missing one means "not on this host" and is reported through log):
//   bind({event})      -> {viewModel} | {on}       the page bound again hearing an event (the on lists of that bind)
//   go({page, args, target}), refresh({scope, names}), fire({name, payload}), export({panel, format, fileName?, scenario?})
//   run(effect, where, {contract, pageConfirm?})   a host action; on a contract the HOST draws the confirmation, the server's words first
//   flow({op, panel, step, values})  -> {problems?, viewModel?, answer?}    next | back | send | cancel | keep: the host checks, keeps, sends, binds
//   change({action, key, values, version?, panel}) -> FormAnswer           an edited row: confirmed by the host, decided by its server
//   pageHref({page, args}) -> absolute address | null; notify, confirm, allowed, check, post, log, clipboard: as Elements' host hooks.
//   elements() -> the head of the loaded Elements kind manifest {elementsVersion, manifestVersion, schemaSubset, schemas} (or o.elements)
//   elementLibrary(name) -> Promise          loads an Elements library (else the panel painter's own loader)
//   codeVersion({name, version, page}) -> the stored version the sandbox mounts: 16 to 60 lower-case hex digits of its content hash, taken
//                                          only from the store's answer that opened this page; no answer: the code panel is its alt
//   codeStatus(panel, status)                 each change of a code panel's sandbox status
//   upload({action, panel, field, file, progress, signal}) -> the server's reply {handle, name, bytes, mediaType, checks} | {refused, words}
//   pickFiles({accept, multiple}) -> Promise<File[]>   the host's file picker (the painter makes no file input)
//   jobCancel({panel, dataset, run}) -> {done, words?} | {refused: true, words}   a running job's cancel, confirmed by the host
//   bulk({action, panel, records}) -> FormAnswer        one bulk save: the host names the contract's records input and confirms once
//   notices(kinds)                            the notice kinds this page listens to now (the host tells the page through page.notice(n))
//   evaluate(expr, row) -> value | {value} | {error}   an expression of an `each:` record over a selected row (else only `@.<field>`)
import { adaptEffects, tailOf, EffectRunner, compareLevels, TAIL_ACTION } from './app_effects.js';
import { flowKind, flowView } from './app_flow.js';
import { ChangeRequests, editOf, findPanel } from './app_edit.js';
import { markScenarios } from './app_whatif.js';
import { elementKind, elementKinds, pinProblem, isElementKind } from './app_elements.js';
import { codeKind, PageStore, CODE_KIND } from './app_code.js';
import { progressKind, PROGRESS_KIND } from './app_progress.js';
import { NoticeEar, listensTo } from './app_notice.js';
import { appFormKind, APP_FORM_KIND, needsAppForm, asAppForm } from './app_form.js';
import { bulkOf, BulkEdits, paintSaveBar, eachOf, eachInputs, eachRecords, eachGate } from './app_bulk.js';
import { dragOf, moveEvent, dropEvent, fillEvent, refusalOf, Moves, moveTargets, paintMoveMenu, datasetRows } from './app_drag.js';

/** The ViewModel contract this painter speaks. */
export const PAINTER_CONTRACT = '1.13';
/** The prefix of a page link handed to the panel painter as a route (its address comes from the host's pageHref, its click goes to the host's go). */
export const PAGE_ROUTE = 'rachana-app-page:';
/** The pause in typing after which a flow's draft is handed to the host to keep. */
export const KEEP_PAUSE_MS = 600;

const isObj = (v) => v !== null && typeof v === 'object' && !Array.isArray(v);

/** Whether a ViewModel needs this painter (contract 1.10 or later). */
export function isAppView(vm) { return isObj(vm) && typeof vm.contract === 'string' && compareLevels(vm.contract, '1.10') >= 0; }

/**
 * The ViewModel as a panel painter of contract 1.9 is handed it (pure): marks as notices, effect lists cut (adaptEffects), page links as routes
 * with the page prefix, and the 1.10 fields that painter does not read taken off (`app`, `on`, `StateView.remember`). Answers {vm, tails}.
 */
export function forPanelPainter(vm, changes, words, moves, bulks) {
  let v = markScenarios(vm, words);
  if (changes) v = changes.mark(v, words);
  if (moves) v = moves.mark(v, words);
  if (bulks && bulks.size) v = markBulk(v, bulks);
  const { vm: cut, tails } = adaptEffects(v);
  const walk = (x) => {
    if (Array.isArray(x)) return x.map(walk);
    if (!isObj(x)) return x;
    if (typeof x.page === 'string' && x.route === undefined && Object.keys(x).every((k) => ['page', 'args', 'target', 'anchor'].includes(k))) {
      const r = Object.assign({}, x, { route: PAGE_ROUTE + x.page });
      delete r.page;
      return r;
    }
    const out = {};
    const element = typeof x.kind === 'string' && (isElementKind(x.kind) || x.kind === CODE_KIND) && typeof x.alt === 'string';   // a HostPanel of 1.11 or 1.12
    for (const k of Object.keys(x)) out[k] = element && k === 'options' ? x[k] : walk(x[k]);            // an element's options are its own data, never page links
    return needsAppForm(out) ? asAppForm(out) : out;                                                    // a form with upload or rows fields (1.13)
  };
  const out = isObj(cut) ? walk(cut) : cut;
  if (isObj(out)) {
    delete out.app;
    delete out.elements;
    if (Array.isArray(out.state)) out.state = out.state.map((s) => { if (!isObj(s)) return s; const c = Object.assign({}, s); delete c.remember; return c; });
  }
  return { vm: out, tails };
}

/**
 * The view with each bulk panel's held changes drawn in its rows (pure): the reader's typed values in place, marked as not saved by the
 * panel's notice; the server's values stand everywhere else.
 */
export function markBulk(vm, bulks) {
  if (!isObj(vm)) return vm;
  const out = JSON.parse(JSON.stringify(vm));
  for (const [id, b] of bulks) {
    if (!b.edits.count()) continue;
    const p = findPanel(out, id);
    if (!p) continue;
    const name = isObj(p.data) ? p.data.dataset : null, ds = name && isObj(out.datasets) ? out.datasets[name] : null;
    const key = b.edits.spec.key;
    if (isObj(ds) && key) {
      const names = Array.isArray(ds.fields) ? ds.fields.map((f) => (isObj(f) ? String(f.name) : String(f))) : [];
      const put = (r) => { const h = b.edits.rows.get(String(r[key])); return h ? Object.assign({}, r, h.values) : r; };
      if (Array.isArray(ds.rows)) ds.rows = ds.rows.map((r) => (isObj(r) ? put(r) : r));
      else if (Array.isArray(ds.values)) ds.values = ds.values.map((v) => { if (!Array.isArray(v)) return isObj(v) ? put(v) : v; const r = put(Object.fromEntries(names.map((n, i) => [n, v[i]]))); return names.map((n) => r[n]); });
    }
    const note = { id: 'rv-bulk-held', text: (b.edits.words.bulkChanged || '').replace('{n}', String(b.edits.count())) + ': not saved yet', tone: 'accent' };
    p.notices = [note].concat(Array.isArray(p.notices) ? p.notices.filter((n) => !(isObj(n) && n.id === 'rv-bulk-held')) : []);
  }
  return out;
}

/** Whether a view has a table or grid whose form sends to an action (its submits are change requests) or gathers a bulk save (1.13). */
function hasEdit(vm) {
  let yes = false;
  const walk = (v) => { if (yes || v === null || typeof v !== 'object') return; if (Array.isArray(v)) { v.forEach(walk); return; } if (editOf(v) || bulkOf(v)) { yes = true; return; } for (const k of Object.keys(v)) if (k !== 'datasets') walk(v[k]); };
  walk(vm && vm.panels); walk(vm && vm.overlays);
  return yes;
}

const registered = new WeakMap();                 // per panel painter library: the kind names this painter registered
/**
 * Registers this painter's panel kinds with the panel painter of the page (Elements' registerKind), each once: `flow`, `code`, and every
 * Elements kind the view places (an `el.<name>` is registered when a view first places it). Answers whether the kinds could be registered.
 */
export function registerKinds(views, vm) {
  const v = views || (globalThis.Drishti && Drishti.elements && Drishti.elements.views_core);
  if (!v || typeof v.registerKind !== 'function') return false;
  const done = registered.get(v) || new Set();
  registered.set(v, done);
  const add = (name, def) => { if (!done.has(name)) { v.registerKind(name, def); done.add(name); } };
  add('flow', flowKind);
  add(CODE_KIND, codeKind);
  add(PROGRESS_KIND, progressKind);
  add(APP_FORM_KIND, appFormKind);
  elementKinds(vm).forEach((k) => add(k, elementKind));
  return true;
}

/** The Elements release the page loaded: the host's manifest head, else the version Elements reports, else null (unknown). */
function loadedElements(given, host) {
  if (isObj(given)) return given;
  if (typeof host.elements === 'function') { try { const h = host.elements(); if (isObj(h)) return h; } catch (e) { /* unknown */ } }
  const k = globalThis.Drishti && Drishti.elements && Drishti.elements.kernel;
  return k && typeof k.ELEMENTS_VERSION === 'string' ? { elementsVersion: k.ELEMENTS_VERSION } : null;
}

export class AppPage {
  /**
   * @param {Object} o {painter: the <elements-view> element (or an object with options, viewModel, handle), host, words?, views?: Elements' views_core}
   */
  constructor(o) {
    this.painter = o.painter;
    this.host = o.host || {};
    this.words = o.words || {};
    this.vm = null;                         // the server's view now (as the bind answered it, never changed here)
    this.current = new Map();
    this.previous = new Map();
    this.drafts = new Map();                // a flow's values typed so far, by panel id
    this.changes = new ChangeRequests();
    this.moves = new Moves();
    this.bulks = new Map();                 // panel id -> {edits: BulkEdits, bar} of a table or grid with form.bulk (1.13)
    this.picks = new Map();                 // panel id -> the keys selected now (the panel painter's select event)
    this.heardKinds = '';
    this.entered = false;
    const runHost = Object.assign(Object.create(this.host), { run: (e, where, ask) => this.runHost(e, where, ask) });
    if (typeof this.host.run !== 'function') delete runHost.run;
    this.runner = new EffectRunner(runHost, { runBase: (e, w) => this.runBase(e, w), submit: (p) => this.submit(p), panel: (id) => findPanel(this.vm, id) });
    this.ear = new NoticeEar({ host: this.host, vm: () => this.vm, adopt: (v) => { this.vm = v; this.changes.settle(v); this.moves.settle(); this.draw(); },
      run: (effects, where) => this.runner.run(effects, where), log: (t) => this.log(t) });
    this.views = o.views;
    this.elements = o.elements;             // the head of the loaded Elements kind manifest (else the host's elements(), else the version Elements reports)
    this.sandbox = o.sandbox;               // DrishtiSandbox (else the page's window.DrishtiSandbox)
    this.sandboxApi = o.sandboxApi;         // the sandbox's apiBase (else the library's default)
    this.store = new PageStore(() => this.vm, (effects, where) => this.runner.run(effects, where).catch((x) => this.log('a state write stopped: ' + (x && x.message))));
    registerKinds(o.views, null);
  }

  /** Words when the view's elements pin differs from the Elements release this page loaded; null when they agree (or the view has none). */
  pinProblem() { return pinProblem(isObj(this.vm) ? this.vm.elements : null, loadedElements(this.elements, this.host), this.words); }

  /** What a code panel is mounted with: the sandbox library, the names, the page's store; null when this view is no page of an application. */
  codeMount() {
    const app = isObj(this.vm) && isObj(this.vm.app) ? this.vm.app : null;
    const sandbox = this.sandbox || globalThis.DrishtiSandbox || null;
    if (!app) return { sandbox, app: '', page: '', version: '' };
    let version = '';                         // never the view's integer (gate GB ruling 7): the store's version comes only from the host
    if (typeof this.host.codeVersion === 'function') { try { const v = this.host.codeVersion({ name: app.name, version: app.version, page: app.page }); if (v) version = String(v); } catch (e) { /* no version */ } }
    const status = typeof this.host.codeStatus === 'function' ? (panel, s) => { try { this.host.codeStatus(panel, s); } catch (e) { /* the host's own error */ } } : undefined;
    return Object.assign({ sandbox, app: String(app.name), page: String(app.page), version, store: this.store }, this.sandboxApi ? { apiBase: this.sandboxApi } : {}, status ? { onStatus: status } : {});
  }

  /** Reports what could not be done (the host's log). */
  log(textOf, effect) { this.runner.log(textOf, effect); }

  /**
   * Paints a bind's ViewModel. The first paint of the page runs `on.enter` of that bind (2.18.4), once.
   * @param {Object} vm the ViewModel as the host's bind answered it
   */
  async paint(vm) {
    this.vm = vm;
    this.changes.settle(vm);
    this.moves.settle();
    this.draw();
    this.listen();
    if (!this.entered) {
      this.entered = true;
      const enter = isObj(vm) && isObj(vm.on) && Array.isArray(vm.on.enter) ? vm.on.enter : null;   // by name, never by key order
      if (enter && enter.length) await this.runner.run(enter, { trigger: 'enter' });
    }
    return vm;
  }

  /** @private hands the panel painter its view and its host */
  draw() {
    const vm = this.adopt(this.vm, true);
    registerKinds(this.views, this.vm);
    const p = this.painter;
    if (!p) return vm;
    const was = isObj(p.options) ? p.options : {};
    if (!this.base) {                                                       // the panel painter's own hooks (a <rachana-view>'s bind and check), kept once
      this.base = Object.assign({}, isObj(was.host) ? was.host : {});
      this.ownRoute = was.links && typeof was.links.route === 'function' ? was.links.route : null;
    }
    const page = this, host = this.host, base = this.base;
    const pick = (n) => (typeof host[n] === 'function' ? host[n].bind(host) : typeof base[n] === 'function' ? base[n].bind(base) : undefined);
    const hooks = {
      run: (e, where) => {
        const tail = tailOf(e, page.current) || tailOf(e, page.previous);
        if (tail) { page.runner.run(tail.effects, where || {}, { pageConfirm: tail.pageConfirm }).catch((x) => page.log('an effect list stopped: ' + (x && x.message), e)); return; }
        if (e && e.action === TAIL_ACTION) { page.log('an effect list of an older view was not run', e); return; }
        const run = pick('run');
        if (run) run(e, where, {});
      },
      notify: pick('notify'), confirm: pick('confirm'), allowed: pick('allowed'), check: pick('check'),
      post: pick('post') || hasEdit(this.vm) ? (req) => page.post(req) : undefined,
      flow: (req) => page.flowOp(req),
      flowDraft: (req) => page.draft(req),
      elementsPin: () => page.pinProblem(),
      elementSet: (effects, where) => page.runner.run(effects, where || {}),
      elementLibrary: typeof host.elementLibrary === 'function' ? (name) => host.elementLibrary(name) : undefined,
      codeMount: () => page.codeMount(),
      jobCancel: pick('jobCancel'), upload: pick('upload'), pickFiles: pick('pickFiles'),
      bind: typeof base.bind === 'function' ? (req) => Promise.resolve(base.bind(req)).then((next) => { const v = page.adopt(next); registerKinds(page.views, page.vm); return v; }) : undefined   // a state write's new bind
    };
    Object.keys(hooks).forEach((k) => { if (hooks[k] === undefined) delete hooks[k]; });
    p.options = Object.assign({}, was, { complete: true, host: Object.assign({}, base, hooks), links: Object.assign({}, was.links || {}, { route: (ref) => page.routeHref(ref) }) });
    p.viewModel = vm;
    if (!this.routes && typeof p.addEventListener === 'function') {
      this.routes = true;
      p.addEventListener('elements-view:route', (ev) => {
        const r = ev && ev.detail && ev.detail.route;
        if (isObj(r) && typeof r.route === 'string' && r.route.startsWith(PAGE_ROUTE)) {
          if (typeof ev.preventDefault === 'function') ev.preventDefault();
          this.runner.run([Object.assign({ do: 'go', page: r.route.slice(PAGE_ROUTE.length), args: isObj(r.args) ? r.args : {} }, r.target ? { target: r.target } : {})], { trigger: 'link' });
        }
      });
      p.addEventListener('elements-view:select', (ev) => { const d = ev && ev.detail; if (isObj(d) && d.panel != null) this.picks.set(String(d.panel), Array.isArray(d.keys) ? d.keys.slice() : []); });
      // the drag layer of the panel painter (Elements 5.3) raises the gesture; the painter checks it, draws it in place and runs the list
      ['move', 'reorder'].forEach((t) => p.addEventListener('elements-view:' + t, (ev) => { const d = ev && ev.detail; if (isObj(d)) this.move(String(d.panel), Object.assign({}, d, { trigger: t })); }));
      p.addEventListener('elements-view:drop', (ev) => { const d = ev && ev.detail; if (isObj(d)) this.drop(String(d.panel), d); });
      p.addEventListener('elements-view:move-to', (ev) => { const d = ev && ev.detail; if (isObj(d)) this.moveMenu(String(d.panel), d.key); });
    }
    this.bars();
    return vm;
  }

  /**
   * A new server view taken in (a bind the panel painter asked for, or a paint): kept as the page's view, and answered as the panel painter is
   * handed it. Its `on` lists are not run: they belong to a bind without an event (2.18.4, A2).
   */
  adopt(next, keepEntered) {
    if (!isObj(next)) return next;
    this.vm = next;
    if (!keepEntered) { this.changes.settle(next); this.moves.settle(); }
    const { vm, tails } = forPanelPainter(next, this.changes, this.words, this.moves, this.bulks);
    this.previous = this.current || new Map();                 // a carrier of the view still on screen stays answerable for one more paint
    this.current = tails;
    this.store.took();                                         // the code panels hear the states that changed
    return vm;
  }

  /** The address of a page link: the host's (absolute only), else none (the link is then its text, as the panel painter draws it). */
  routeHref(ref) {
    if (!isObj(ref) || typeof ref.route !== 'string') return null;
    if (!ref.route.startsWith(PAGE_ROUTE)) { return this.ownRoute ? this.ownRoute(ref) : null; }
    const h = typeof this.host.pageHref === 'function' ? this.host.pageHref({ page: ref.route.slice(PAGE_ROUTE.length), args: isObj(ref.args) ? ref.args : {} }) : null;
    return typeof h === 'string' && /^[a-z][a-z0-9+.-]*:/i.test(h) ? h : null;
  }

  /**
   * An event of the application reached this page (the host's bus, the sender included). A2: the host binds again WITH the event and only
   * the `on.<name>` list of that answer runs; a host that cannot bind with an event runs nothing (a list evaluated without the event would be wrong).
   * @param {{name: string, payload: Object}} event
   */
  async hear(event) {
    const name = String(event && event.name);
    if (typeof this.host.bind !== 'function') { this.log(`the event '${name}' is not heard: this host does not bind with an event`); return { ran: [] }; }
    const got = (await this.host.bind({ event: { name, payload: isObj(event.payload) ? Object.assign({}, event.payload) : {} } })) || {};
    if (isObj(got.viewModel)) { this.vm = got.viewModel; this.changes.settle(this.vm); this.draw(); }
    const on = isObj(got.on) ? got.on : isObj(got.viewModel) && isObj(got.viewModel.on) ? got.viewModel.on : {};
    const list = Object.prototype.hasOwnProperty.call(on, name) && Array.isArray(on[name]) ? on[name] : [];
    return list.length ? this.runner.run(list, { trigger: name }) : { ran: [] };
  }

  /** @private base effects run by the panel painter (state writes, notify, open, close, a plain host action), as a sent answer's effects. */
  async runBase(effects, where) {
    const h = this.painter && this.painter.handle;
    if (h && typeof h.answer === 'function') return h.answer(where && where.panel ? String(where.panel) : '', { outcome: 'sent', effects });
    this.log('the panel painter cannot run state effects here', effects[0]);
    return null;
  }

  /** The effect `submit` (2.18.3.2): the panel's own send; a flow only from its last shown step. Answers {outcome, problems?}. */
  async submit(id) {
    const panel = findPanel(this.vm, id);
    if (!panel) return { outcome: 'refused', problems: [{ message: `no panel '${id}' on this page` }] };
    if (panel.kind === 'flow') {
      const v = flowView(panel);
      if (!v.canSend) return { outcome: 'refused', problems: [{ message: 'A flow is sent from its last step' }] };
      const r = await this.flowOp({ op: 'send', panel: id, step: v.current, values: Object.assign({}, v.values, this.drafts.get(id) || {}) });
      return r && r.answer ? r.answer : { outcome: r && r.problems && r.problems.length ? 'refused' : 'sent', problems: (r && r.problems) || [] };
    }
    const h = this.painter && this.painter.handle, frame = h && h.frames && h.frames.get ? h.frames.get(String(id)) : null;
    const form = frame && frame.instance && typeof frame.instance.component === 'function' ? frame.instance.component() : null;
    if (!h || typeof h.fire !== 'function') return { outcome: 'refused', problems: [{ message: 'the form cannot be sent from here' }] };
    const res = await h.fire(String(id), 'submit', 0, form && typeof form.getValue === 'function' ? form.getValue() : {});
    return { outcome: res && res.outcome ? res.outcome : res && res.problems && res.problems.length ? 'refused' : 'sent', problems: (res && res.problems) || [] };
  }

  /** @private a flow's draft as the painter holds it (get, set) */
  draft(req) {
    if (req.op === 'set') {                                                  // kept here at once; handed to the host's server after a pause in typing
      const id = String(req.panel);
      this.drafts.set(id, Object.assign({}, req.values));
      this.keeping = this.keeping || new Map();
      clearTimeout(this.keeping.get(id));
      if (typeof this.host.flow === 'function') this.keeping.set(id, setTimeout(() => { this.keeping.delete(id); this.host.flow({ op: 'keep', panel: id, values: Object.assign({}, this.drafts.get(id) || {}) }); }, KEEP_PAUSE_MS));
      return null;
    }
    return this.drafts.get(String(req.panel)) || null;
  }

  /**
   * A flow's move, asked of the host (next, back, send, cancel). The host checks, keeps the draft, sends through the front door for writes and
   * binds again; its new view is painted. Then the flow's own lists run from the view the move was made on: a step's `next` (forward, no
   * problems) or `back`; `submit` once the answer is sent; `cancel`; and `step` when the new bind is on another step.
   */
  async flowOp(req) {
    if (typeof this.host.flow !== 'function') { this.log('this host does not keep flows: nothing was sent'); return { problems: [{ message: 'This host does not keep flows' }] }; }
    const before = findPanel(this.vm, req.panel), was = before ? flowView(before) : null;
    const r = (await this.host.flow(Object.assign({}, req))) || {};
    if (Array.isArray(r.problems) && r.problems.length) return r;
    const step = was && before.data.steps.find((s) => isObj(s) && s.id === was.current);
    if (req.op === 'send' || req.op === 'cancel') { this.drafts.delete(String(req.panel)); if (this.keeping) { clearTimeout(this.keeping.get(String(req.panel))); this.keeping.delete(String(req.panel)); } }
    if (isObj(r.viewModel)) await this.paint(r.viewModel);
    const lists = before && isObj(before.data.on) ? before.data.on : {};
    const run = (l, t) => (Array.isArray(l) && l.length ? this.runner.run(l, { panel: req.panel, trigger: t }) : null);
    if (req.op === 'next' && step) await run(step.next, 'next');
    if (req.op === 'back' && step) await run(step.back, 'back');
    if (req.op === 'send' && r.answer && r.answer.outcome === 'sent') await run(lists.submit, 'submit');
    if (req.op === 'cancel') await run(lists.cancel, 'cancel');
    const after = findPanel(this.vm, req.panel);
    if (after && was && flowView(after).current !== was.current && req.op !== 'send') {
      const l = isObj(after.data.on) ? after.data.on.step : null;
      await run(l, 'step');
    }
    return r;
  }

  /**
   * A form the panel painter posts (Elements' host.post). A table's or grid's form with an action is a change request (2.18.7): the host
   * confirms and its server decides; with optimistic off the row is painted again with the server's values at once, marked pending. Any other
   * form goes to the host's own post, or (none) is answered sent so the panel painter runs its list.
   */
  async post(req) {
    const panel = findPanel(this.vm, req.panel), e = editOf(panel), b = bulkOf(panel);
    if (b && req.trigger === 'submit' && this.heldByBulk(panel, b, req.values)) return { outcome: 'sent', effects: [] };
    if (!e || req.trigger !== 'submit') {
      if (typeof this.host.post === 'function') return this.host.post(req);
      return { outcome: req.trigger === 'cancel' ? 'cancelled' : 'sent' };
    }
    const change = ChangeRequests.request(panel, req.values);
    if (typeof this.host.change !== 'function') { this.log(`this host does not send changes to '${e.action}'`); return { outcome: 'refused', problems: [{ message: 'This host does not take changes' }] }; }
    this.changes.sent(panel.id, change);
    if (!e.optimistic) this.draw();                                        // the server's values stand while the change travels
    let ans;
    try { ans = await this.host.change(Object.assign({ panel: panel.id }, change)); } catch (x) { ans = { outcome: 'refused', problems: [{ message: String(x && x.message || x) }] }; }
    this.changes.answered(panel.id, change.key, ans);
    this.draw();
    if (ans && ans.outcome === 'sent' && typeof this.host.refresh === 'function') await this.host.refresh({ scope: 'panels', names: [panel.id] });
    return ans;
  }
}

// ---- level 1.13: notices, bulk saves, selections, moves (methods of AppPage, kept apart for reading) ----

Object.assign(AppPage.prototype, {
  /** A notice reached this page (the host's inbox): heard as an event is (2.21.5), only that kind's entries of the new bind run. */
  notice(n) { return this.ear.hear(n); },

  /** The notice kinds this page listens to now. */
  listens() { return listensTo(this.vm); },

  /** @private tells the host the kinds to send when they change (host.notices) */
  listen() {
    const kinds = this.listens(), id = kinds.join(',');
    if (id === this.heardKinds || typeof this.host.notices !== 'function') return;
    this.heardKinds = id;
    try { this.host.notices(kinds.slice()); } catch (e) { this.log('the host could not listen to notices: ' + (e && e.message)); }
  },

  /** @private a host effect: a selection (`each:`) made into records first; then the host runs it */
  async runHost(e, where, ask) {
    const names = eachInputs(e);
    let effect = e;
    if (names.length) {
      effect = Object.assign({}, e, { with: Object.assign({}, e.with) });
      for (const name of names) {
        const spec = eachOf(e.with[name]), rows = this.selected(spec.each);
        const gate = eachGate(rows.length, null, this.words);
        if (gate) { this.log(`'${e.action}' is not run: ${gate}`, e); return { done: false, why: gate, outcome: 'refused', words: gate }; }
        try { effect.with[name] = eachRecords(spec, rows, this.evaluator()); } catch (x) { this.log(String(x && x.message), e); return { done: false, outcome: 'refused', words: String(x && x.message) }; }
      }
    }
    return this.host.run(effect, where, ask);
  },

  /** @private an evaluate for `each:` records over the host's evaluate ({value} | {error} answers read as values; an error stops the send) */
  evaluator() {
    if (typeof this.host.evaluate !== 'function') return null;
    return (expr, row) => {
      const r = this.host.evaluate(expr, row);
      if (isObj(r) && 'error' in r) throw new Error(`the expression '${expr}' cannot be read: ${r.error}`);
      return isObj(r) && 'value' in r ? r.value : r;
    };
  },

  /** The rows selected now in a panel of the page (its select event's keys, read over its dataset by its row key). */
  selected(id) {
    const panel = findPanel(this.vm, id);
    if (!panel) return [];
    const h = this.painter && this.painter.handle;
    const keys = (this.picks.get(String(id)) || (h && h.picks && typeof h.picks.get === 'function' ? h.picks.get(String(id)) : null) || []).map(String);
    const d = isObj(panel.data) ? panel.data : {};
    const key = typeof panel.rowKey === 'string' ? panel.rowKey : typeof d.rowKey === 'string' ? d.rowKey : isObj(panel.form) && panel.form.key ? String(panel.form.key) : null;
    const name = isObj(panel.data) ? panel.data.dataset : null;
    if (!key || !name) return [];
    const rows = datasetRows(this.vm, name);
    return keys.map((k) => rows.find((r) => String(r[key]) === k)).filter(Boolean);
  },

  /** @private a cell change of a bulk panel held (not sent): true when it was this panel's to hold */
  heldByBulk(panel, b, values) {
    const v = isObj(values) ? values : {};
    if (!b.key || v[b.key] === undefined || v[b.key] === null) return false;          // no row key: a new row, the form's own action
    const exists = isObj(panel.data) && panel.data.dataset ? datasetRows(this.vm, panel.data.dataset).some((r) => String(r[b.key]) === String(v[b.key])) : true;
    if (!exists) return false;
    const entry = this.bulkOf(panel.id, b);
    const got = entry.edits.change(v[b.key], v, v.version);
    if (!got.ok) this.log(got.why);
    this.draw();
    return true;
  },

  /** @private the held changes of one bulk panel (made the first time) */
  bulkOf(id, b) {
    let entry = this.bulks.get(String(id));
    if (!entry) { entry = { edits: new BulkEdits(b, { words: this.words }), bar: null }; this.bulks.set(String(id), entry); }
    return entry;
  },

  /** @private the Save bars drawn beside the panel painter (host.barHost() names the place; else the painter's parent) */
  bars() {
    for (const [id, entry] of this.bulks) {
      if (!entry.bar) {
        const place = typeof this.host.barHost === 'function' ? this.host.barHost(id) : this.painter && this.painter.parent ? this.painter.parent : this.painter && this.painter.parentNode;
        const doc = place && place.ownerDocument;
        if (!place || !doc) continue;
        entry.bar = paintSaveBar(doc, place, entry.edits, { words: this.words, save: () => this.saveBulk(id), discard: () => this.discardBulk(id) });
      }
      entry.bar.redraw();
    }
  },

  /** Saves a bulk panel's held changes: one request through the host's bulk hook, one answer; then the panel is asked again. */
  async saveBulk(id) {
    const entry = this.bulks.get(String(id));
    if (!entry) return { outcome: 'refused', problems: [] };
    const run = entry.edits.save(typeof this.host.bulk === 'function' ? (req) => this.host.bulk(req) : null);
    if (entry.bar) entry.bar.redraw();
    const ans = await run;
    this.draw();
    if (ans && ans.outcome === 'sent' && typeof this.host.refresh === 'function') await this.host.refresh({ scope: 'panels', names: [String(id)] });
    return ans;
  },

  /** Takes back every held change of a bulk panel. */
  discardBulk(id) { const entry = this.bulks.get(String(id)); if (entry) { entry.edits.discard(); this.draw(); } },

  /**
   * A move gesture on a panel ({trigger: move | reorder, key, to?, lane?, parent?, before?}): checked, drawn in place (pending), then the
   * panel's list for it runs with the event; a refused list puts the item back with the server's words. Answers {ok, why?, ran?}.
   */
  async move(id, g) {
    const panel = findPanel(this.vm, id), spec = dragOf(panel);
    if (!spec) return { ok: false, why: 'this panel offers no move' };
    const got = moveEvent(spec, spec.dataset ? datasetRows(this.vm, spec.dataset) : [], g);
    if (!got.ok) return got;
    return this.runMove(spec.panel, got.trigger, got.event, spec.lists[got.trigger]);
  },

  /** A drop of a key of a type on a target panel ({type, key, at?}). */
  async drop(id, d) {
    const target = dragOf(findPanel(this.vm, id));
    const got = dropEvent(target, d && d.type, d && d.key, d && d.at);
    if (!got.ok) return got;
    return this.runMove(target.panel, 'drop', got.event, target.lists.drop);
  },

  /** @private the pending move and its list */
  async runMove(panel, trigger, event, list) {
    if (!Array.isArray(list) || !list.length) return { ok: false, why: `the panel has no '${trigger}' list` };
    if (trigger !== 'drop' && this.moves.busy(panel, event.key)) return { ok: false, why: 'a move of it is still travelling' };
    if (trigger !== 'drop') { this.moves.start(panel, trigger, event); this.draw(); }
    let ran;
    try { ran = await this.runner.run(fillEvent(list, event), { panel, trigger, event: Object.assign({}, event) }); } catch (x) { ran = { ran: [{ result: { outcome: 'refused', words: String(x && x.message || x) } }] }; }
    const refusal = refusalOf(ran);
    if (trigger !== 'drop') { this.moves.ran(panel, event.key, refusal); this.draw(); }
    return { ok: !refusal, ran, refused: refusal || undefined };
  },

  /** The places "Move to…" offers for a row of a panel. */
  moveTargets(id, key) {
    const panel = findPanel(this.vm, id), spec = dragOf(panel);
    if (!spec) return [];
    const others = [];
    const walk = (v) => { if (!v || typeof v !== 'object') return; if (Array.isArray(v)) { v.forEach(walk); return; } if (typeof v.kind === 'string' && v.id !== undefined) { const s = dragOf(v); if (s) others.push(s); } for (const k of Object.keys(v)) if (k !== 'datasets') walk(v[k]); };
    walk(this.vm && this.vm.panels);
    return moveTargets(spec, spec.dataset ? datasetRows(this.vm, spec.dataset) : [], key, others, this.words);
  },

  /** Draws "Move to…" for a row (the keyboard and menu way of every drag) where the host says (host.menuHost) or beside the painter. */
  moveMenu(id, key, box) {
    const place = box || (typeof this.host.menuHost === 'function' ? this.host.menuHost(id, key) : this.painter && (this.painter.parent || this.painter.parentNode));
    const doc = place && place.ownerDocument;
    if (!place || !doc) { this.log('there is no place to draw "Move to…"'); return null; }
    const places = this.moveTargets(id, key);
    return paintMoveMenu(doc, place, places, { key: String(key), words: this.words,
      choose: (p) => (p.drop ? this.drop(p.drop.panel, p.drop) : this.move(id, p.gesture)) });
  }
});
