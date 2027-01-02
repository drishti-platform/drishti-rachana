// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The page's end of a view's worker (R4): RemoteScreen has the methods of screen.js's Screen (load, view, setState, controls, check, live,
// close, stateDelta) but each is a message to the worker (screen_host.js) answered by a promise; the painter and <rachana-view> await them
// either way, so the main thread differs from the worker path in where the work runs and nothing else. A worker that cannot start or dies
// rejects with `workerFailed` true: <rachana-view> then binds on the main thread.

const rebuild = (f) => Object.assign(new Error((f && f.message) || 'the worker failed'), { code: f && f.code, problems: f && f.problems, status: f && f.status, error: f && f.error });

/** A worker connection over a port {post(message), listen(handler), stop()}: requests by id, pushes by screen. */
export class WorkerLink {
  constructor(port) {
    this.port = port; this.n = 0; this.waiting = new Map(); this.pushes = new Map(); this.dead = null;
    port.listen((m) => this.receive(m));
  }

  receive(m) {
    if (!m) return;
    if (m.push) { const h = this.pushes.get(m.sid); if (h) h(m); return; }
    const w = this.waiting.get(m.id);
    if (!w) return;
    this.waiting.delete(m.id);
    if (m.error) w.fail(rebuild(m.error)); else w.ok(m.ok);
  }

  /** The worker is gone (its error event): every request waiting fails as a worker failure, so the view can fall back. */
  fail(reason) {
    this.dead = Object.assign(new Error('the worker failed: ' + (reason && reason.message ? reason.message : reason || 'unknown')), { workerFailed: true });
    for (const w of this.waiting.values()) w.fail(this.dead);
    this.waiting.clear();
  }

  call(message, transfer) {
    if (this.dead) return Promise.reject(this.dead);
    const id = ++this.n;
    return new Promise((ok, fail) => { this.waiting.set(id, { ok, fail }); this.port.post(Object.assign({ id }, message), transfer); });
  }

  /** Opens a screen in the worker: init is {runtime, formats, opts, client} (plain data: no functions). */
  async open(init) {
    const r = await this.call(Object.assign({ op: 'open' }, init));
    return new RemoteScreen(this, r.sid, r.tables);
  }

  terminate() { this.fail('terminated'); this.port.stop(); }
}

/** A Screen that runs in a Web Worker, driven over a message link. */
export class RemoteScreen {
  constructor(link, sid, tables) {
    this.link = link; this.sid = sid; this.tables = tables; this.plan = null; this.historical = false;
    this._delta = undefined;
  }

  /** The state values the host's bind carries (screen.js): sent with the next request so the worker's screen holds them too. */
  get stateDelta() { return this._delta === undefined ? null : this._delta; }

  set stateDelta(v) { this._delta = v; }

  ask(op, extra) {
    const m = Object.assign({ op, sid: this.sid }, extra);
    if (this._delta !== undefined) m.stateDelta = this._delta;
    return this.link.call(m);
  }

  async load() { const r = await this.ask('load'); this.plan = r.plan; this.historical = r.historical; return r.plan; }

  view() { return this.ask('view'); }

  setState(next) { this._delta = Object.assign({}, next); return this.ask('setState', { next }); }

  controls(next) { return this.ask('controls', { next }); }

  check(panel, values, trigger, flows) { return this.ask('check', { panel, values, trigger, flows }); }

  fire(steps, given) { return this.ask('fire', { steps, given }); }

  setFlows(flows) { return this.ask('setFlows', { flows }); }

  hear(event) { return this.ask('hear', { event }); }

  /** Follows the live tables in the worker; each change (and error) is passed here as the main-thread Screen passes it. */
  live(onChange, onError) {
    this.link.pushes.set(this.sid, (m) => { if (m.push === 'live') onChange(m.change); else if (onError) onError(rebuild(m.error)); });
    this.ask('live').catch((e) => { if (onError) onError(e); });
  }

  /** Closes the screen and ends the worker (one per view). */
  close() {
    this.link.pushes.delete(this.sid);
    const done = () => this.link.terminate();
    this.link.call({ op: 'close', sid: this.sid }).then(done, done);
  }
}

/** Whether a Web Worker can be started in this window (module workers; a window without Worker binds on the main thread). */
export function workerSupported(w) { return !!w && typeof w.Worker === 'function'; }

/** The link to a new module Worker at `url`; throws when it cannot be made (the caller falls back). */
export function startWorker(w, url) {
  const worker = new w.Worker(url, { type: 'module' });
  const link = new WorkerLink({ post: (m, t) => worker.postMessage(m, t || []), listen: (fn) => worker.addEventListener('message', (e) => fn(e.data)), stop: () => worker.terminate() });
  worker.addEventListener('error', (e) => link.fail(e && e.message));
  worker.addEventListener('messageerror', () => link.fail('a message could not be read'));
  return link;
}
