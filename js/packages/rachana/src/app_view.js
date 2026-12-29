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
//     panel's own `on` lists as its one effect runner; its alt and why where the sandbox is off or unhealthy.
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
import { adaptEffects, tailOf, EffectRunner, compareLevels, TAIL_ACTION } from './app_effects.js';
import { flowKind, flowView } from './app_flow.js';
import { ChangeRequests, editOf, findPanel } from './app_edit.js';
import { markScenarios } from './app_whatif.js';
import { elementKind, elementKinds, pinProblem, isElementKind } from './app_elements.js';
import { codeKind, PageStore, CODE_KIND } from './app_code.js';

/** The ViewModel contract this painter speaks. */
export const PAINTER_CONTRACT = '1.12';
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
export function forPanelPainter(vm, changes, words) {
  let v = markScenarios(vm, words);
  if (changes) v = changes.mark(v, words);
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
    return out;
  };
  const out = isObj(cut) ? walk(cut) : cut;
  if (isObj(out)) {
    delete out.app;
    delete out.elements;
    if (Array.isArray(out.state)) out.state = out.state.map((s) => { if (!isObj(s)) return s; const c = Object.assign({}, s); delete c.remember; return c; });
  }
  return { vm: out, tails };
}

/** Whether a view has a table or grid whose form sends to an action (its submits are change requests). */
function hasEdit(vm) {
  let yes = false;
  const walk = (v) => { if (yes || v === null || typeof v !== 'object') return; if (Array.isArray(v)) { v.forEach(walk); return; } if (editOf(v)) { yes = true; return; } for (const k of Object.keys(v)) if (k !== 'datasets') walk(v[k]); };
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
    this.entered = false;
    this.runner = new EffectRunner(this.host, { runBase: (e, w) => this.runBase(e, w), submit: (p) => this.submit(p), panel: (id) => findPanel(this.vm, id) });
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
    this.draw();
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
    }
    return vm;
  }

  /**
   * A new server view taken in (a bind the panel painter asked for, or a paint): kept as the page's view, and answered as the panel painter is
   * handed it. Its `on` lists are not run: they belong to a bind without an event (2.18.4, A2).
   */
  adopt(next, keepEntered) {
    if (!isObj(next)) return next;
    this.vm = next;
    if (!keepEntered) this.changes.settle(next);
    const { vm, tails } = forPanelPainter(next, this.changes, this.words);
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
    const panel = findPanel(this.vm, req.panel), e = editOf(panel);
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
