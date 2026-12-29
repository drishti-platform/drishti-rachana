// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// What-if in the painter (SPEC 2.18.8; ViewModel contract 1.10: PanelView.scenario, Dataset.whatIf, Dataset.preview). A panel that reads a
// what-if entry is a scenario: it is drawn with the scenario mark, always. While a new answer is on its way the painter may draw a PREVIEW:
// the entry's `preview` expressions evaluated by the Rachana runtime (the compiler's own evaluator, never code here) over the last answer's
// rows and the new inputs, marked as a preview (`Dataset.preview`, the painter's own mark: a compile never sets it) and replaced by the
// server's answer as soon as it comes. A preview is never exported, kept, compared with a limit or handed to an effect; a preview that cannot
// be evaluated is not drawn (the painter waits for the answer). Nothing else is computed here.

const isObj = (v) => v !== null && typeof v === 'object' && !Array.isArray(v);

/** The host's words for the two marks (a host passes its own through the words option: scenarioMark, previewMark). */
export const WHATIF_WORDS = Object.freeze({ scenarioMark: 'Scenario: not an official figure', previewMark: 'Preview: an estimate until the answer comes' });

/** Whether two input maps say the same (key order never matters). */
export function sameInputs(a, b) {
  const x = isObj(a) ? a : {}, y = isObj(b) ? b : {};
  const kx = Object.keys(x).sort(), ky = Object.keys(y).sort();
  return kx.length === ky.length && kx.every((k, i) => k === ky[i] && JSON.stringify(x[k]) === JSON.stringify(y[k]));
}

/** Every panel of a view, nested ones too (tabs, groups, overlays, a flow's steps), with the list it sits in. */
export function eachPanel(vm, fn) {
  const seen = new Set();
  const walk = (v) => {
    if (Array.isArray(v)) { v.forEach(walk); return; }
    if (!isObj(v) || seen.has(v)) return;
    seen.add(v);
    if (typeof v.id === 'string' && typeof v.kind === 'string') fn(v);
    for (const k of Object.keys(v)) if (k !== 'datasets') walk(v[k]);
  };
  walk(vm && vm.panels);
  walk(vm && vm.overlays);
}

/** The datasets a panel reads by name (a grid's, a chart's or a tree's `data.dataset`). */
const readsDataset = (p) => (isObj(p.data) && typeof p.data.dataset === 'string' ? p.data.dataset : null);

/**
 * The view with its marks as panel notices, and its 1.10 what-if fields taken off for a panel painter of 1.9: a scenario panel gets the
 * scenario mark; a panel that reads a dataset with `preview: true` gets the preview mark too. Pure (the view given is not changed).
 * @param {Object} vm
 * @param {Object} [words]
 * @returns {Object}
 */
export function markScenarios(vm, words) {
  if (!isObj(vm)) return vm;
  const w = Object.assign({}, WHATIF_WORDS, words || {});
  const out = JSON.parse(JSON.stringify(vm));
  const previewing = new Set(Object.keys(isObj(out.datasets) ? out.datasets : {}).filter((n) => out.datasets[n] && out.datasets[n].preview === true));
  eachPanel(out, (p) => {
    const marks = [];
    if (p.scenario === true) marks.push({ id: 'rv-scenario', text: w.scenarioMark, tone: 'warn' });
    const ds = readsDataset(p);
    if (ds && previewing.has(ds)) marks.push({ id: 'rv-preview', text: w.previewMark, tone: 'accent' });
    if (marks.length) p.notices = marks.concat(Array.isArray(p.notices) ? p.notices.filter((n) => !(isObj(n) && /^rv-(scenario|preview)$/.test(n.id))) : []);
    delete p.scenario;
  });
  for (const d of Object.values(isObj(out.datasets) ? out.datasets : {})) if (isObj(d)) { delete d.whatIf; delete d.preview; }
  return out;
}

/** The scenario panels of a view, by id (an export of one writes the scenario mark in the file: the host's server does that). */
export function scenarioPanels(vm) {
  const ids = [];
  eachPanel(vm, (p) => { if (p.scenario === true) ids.push(p.id); });
  return ids;
}

/**
 * A preview of one dataset: the last answer's rows with each preview column evaluated over the row (`@`) and the new inputs (`input.<name>`).
 * `evaluate(expr, row)` is the runtime's (it answers {value} or {error}). Answers the dataset with `preview: true`, or null when there is no
 * preview, no last answer, or any value cannot be evaluated (the painter then waits for the answer and draws nothing it made up).
 * @param {Object} dataset the dataset as the last answer gave it (with whatIf)
 * @param {Object} inputs the new inputs, name to value
 * @param {function(string, Object): {value?: *, error?: string}} evaluate
 */
export function previewDataset(dataset, inputs, evaluate) {
  const wi = isObj(dataset) && isObj(dataset.whatIf) ? dataset.whatIf : null;
  if (!wi || !isObj(wi.preview) || typeof evaluate !== 'function') return null;
  const cols = Object.keys(wi.preview).sort();
  if (!cols.length) return null;
  const names = Array.isArray(dataset.fields) ? dataset.fields.map((f) => (isObj(f) ? f.name : f)) : null;
  const asRows = Array.isArray(dataset.rows) ? dataset.rows.map((r) => (isObj(r) ? Object.assign({}, r) : r))
    : Array.isArray(dataset.values) && names ? dataset.values.map((vals) => (Array.isArray(vals) ? Object.fromEntries(names.map((n, i) => [n, vals[i]])) : vals)) : null;
  if (!asRows || !asRows.length) return null;
  const next = [];
  for (const row of asRows) {
    if (!isObj(row)) { next.push(row); continue; }
    const r = Object.assign({}, row);
    for (const c of cols) {
      let got;
      try { got = evaluate(wi.preview[c], Object.assign({}, row, { input: Object.assign({}, inputs || {}) })); } catch (e) { return null; }
      if (!isObj(got) || got.error || !('value' in got)) return null;
      r[c] = got.value;
    }
    next.push(r);
  }
  const out = Object.assign({}, dataset, { whatIf: Object.assign({}, wi, { inputs: Object.assign({}, inputs || {}) }), preview: true });
  if (Array.isArray(dataset.rows)) out.rows = next;
  else out.values = next.map((r) => (isObj(r) ? names.map((n) => (n in r ? r[n] : null)) : r));
  return out;
}

/** An evaluate function over the runtime bundle (evaluate {expr, given: {row}}): what previewDataset needs. */
export function runtimeEvaluate(rt) {
  return (expr, row) => {
    const r = JSON.parse(rt.evaluate(JSON.stringify({ expr, given: { row } })));
    return r && r.error ? { error: String(r.error.message || r.error) } : r && 'value' in r ? { value: r.value } : { error: 'no value' };
  };
}

/** The least time between two computations of one entry (2.18.8 `every`, 200 to 10,000 ms): the host's server is asked no sooner. */
export class WhatIfClock {
  constructor(now) { this.now = now || (() => Date.now()); this.last = new Map(); this.waiting = new Map(); }

  /** Runs fn now, or once `every` ms after the last run (the newest call wins); answers a promise of fn's answer or null when superseded. */
  ask(name, every, fn) {
    const ms = Math.max(200, Math.min(10000, Number(every) || 500)), t = this.now(), last = this.last.has(name) ? this.last.get(name) : -Infinity;
    const prev = this.waiting.get(name);
    if (prev) { clearTimeout(prev.timer); prev.resolve(null); this.waiting.delete(name); }
    if (t - last >= ms) { this.last.set(name, t); return Promise.resolve(fn()); }
    return new Promise((resolve) => {
      const timer = setTimeout(() => { this.waiting.delete(name); this.last.set(name, this.now()); resolve(fn()); }, ms - (t - last));
      this.waiting.set(name, { timer, resolve });
    });
  }
}
