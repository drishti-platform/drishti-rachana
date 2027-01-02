// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Framed streaming (spec/1/STREAMING.md) in the JavaScript runtime: a thin handle on the bundle's StreamAssembler (Core's, compiled by TeaVM; no
// logic here). Every call answers a step {accepted, state, ops, problems, held?, matched?, replaced?, assembled?, viewModel?}: `ops` go to the
// painter's stream, `problems` to the agent. Time is given in milliseconds by `clock` (default Date.now), and `tick()` is called while waiting.

function call(rt, op, req) {
  const r = JSON.parse(rt.stream(op, JSON.stringify(req)));
  if (r && r.error) {
    const e = new Error(r.error.message || r.error.code);
    e.code = r.error.code;
    throw e;
  }
  return r;
}

/** Builds a screen from a Sutra that arrives head first and then panel by panel, painting what already compiles. */
export class StreamAssembler {
  /**
   * @param {Object} rt the initialised runtime bundle (loadRuntime)
   * @param {Object} [o] {given?: {today, tables, ...}, files?, limits?: {maxPanels, headChars, panelChars, totalChars, quietMs, totalMs, attempts}, profile?, clock?: () => ms}
   */
  constructor(rt, o = {}) {
    this.rt = rt;
    this.clock = o.clock || (() => Date.now());
    const req = { profile: o.profile || 'core' };
    if (o.given) req.given = o.given;
    if (o.files) req.files = o.files;
    if (o.limits) req.limits = o.limits;
    this.id = call(rt, 'open', req).id;
  }

  /** begin_ui: the head (a Sutra mapping without panels) and the plan ([{id, title?, kind?}]) when there is one. */
  begin(head, plan) { return call(this.rt, 'begin', { id: this.id, head, plan, at: this.clock() }); }

  /** a plan on its own, right after the head. */
  plan(places) { return call(this.rt, 'plan', { id: this.id, plan: places, at: this.clock() }); }

  /**
   * add_panel: one panel, as it would stand under panels:. `host`: the problems a host's own rules found in the Sutra it would make; an error
   * among them refuses the frame before it is compiled, counted as an attempt.
   */
  panel(panel, host) { return call(this.rt, 'panel', { id: this.id, panel, host: host && host.length ? host : undefined, at: this.clock() }); }

  /** end_ui. `host`: the problems a host's own rules found in the assembled Sutra; an error among them ends the stream failed. */
  end(host) { return call(this.rt, 'end', { id: this.id, host: host && host.length ? host : undefined, at: this.clock() }); }

  /** Time passes: ends the stream when it was quiet for too long or took too long. */
  tick() { return call(this.rt, 'tick', { id: this.id, at: this.clock() }); }

  /** The document carrier: a piece of the text of `---` separated documents (`...` ends it). */
  feed(text) { return call(this.rt, 'feed', { id: this.id, text, at: this.clock() }); }

  /** The end of the text of the document carrier: the last document is taken, then the stream ends. */
  finish() { return call(this.rt, 'finish', { id: this.id, at: this.clock() }); }

  /** {state, assembled, streamed (the view the painter holds), viewModel (the whole compile, after the end)}. */
  view() { return call(this.rt, 'view', { id: this.id }); }

  /** Frees the stream. */
  close() { call(this.rt, 'close', { id: this.id }); }
}

/**
 * The end-of-stream equality check: whether the view the painter holds is the whole compile's (the `contract` stamp apart).
 * Both are JSON documents; key order does not matter.
 */
export function sameView(streamed, whole) {
  const canon = (v) => (Array.isArray(v) ? v.map(canon) : v && typeof v === 'object'
    ? Object.fromEntries(Object.keys(v).filter((k) => k !== 'contract').sort().map((k) => [k, canon(v[k])])) : v);
  const strip = (v) => canon(v);
  return !!streamed && !!whole && JSON.stringify(strip(streamed)) === JSON.stringify(strip(whole));
}
