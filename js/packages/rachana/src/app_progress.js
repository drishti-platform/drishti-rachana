// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The panel kind `progress` (SPEC 2.21.2; ViewModel contract 1.13: Dataset.job, ProgressData {dataset, steps, cancel, on}): the runs of a job
// as the server reports them. The drawing is Drishti Elements' Progress (drishti-inputs-runs, Elements 5.3): the newest run as a bar or as
// steps, the earlier runs as a short list, each state in the host's words, Cancel on a running run, and the once-per-run rule (a run that
// ends raises done, failed or cancelled once; a run that had already ended when the panel first saw it raises nothing). This file is the
// glue: the `job:` entry's rows go to the element as they arrive; an end the element raises runs the panel's list of that end
// (`ProgressData.on`, as written) through the page's endList hook with the run as the values: the host's runtime fires it (the reference
// runtime's ProgressFire evaluates `when`, the words and a `set`'s `to` over the run as `@`, the one evaluator) and the page runs the effects
// it answers; Cancel goes to the host's jobCancel, which confirms it through the contract's front door, and a refusal
// is shown in the host's words. The painter decides nothing.

import { el, attr } from './nodes.js';

const isObj = (v) => v !== null && typeof v === 'object' && !Array.isArray(v);
const text = (v) => (v == null ? '' : String(v));
const own = Object.prototype.hasOwnProperty;

/** The panel kind that shows runs and their progress. */
export const PROGRESS_KIND = 'progress';
/** The Elements library that holds the progress element. */
export const PROGRESS_LIBRARY = 'drishti-inputs-runs';
/** The states after which a run does not change again. */
export const END_TRIGGERS = Object.freeze(['done', 'failed', 'cancelled']);
/** The words of this kind (a host may pass its own through options.messages). */
export const PROGRESS_WORDS = Object.freeze({ runUnpainted: 'The runs cannot be drawn here', runCancelRefused: 'The run was not cancelled: {why}' });
const say = (words, k, vars) => text((words && words[k]) || PROGRESS_WORDS[k]).replace(/\{(\w+)\}/g, (m, n) => (vars && vars[n] !== undefined ? String(vars[n]) : m));

/**
 * A progress panel's facts (pure): {id, dataset, steps, cancel, on}, `on` the lists of ProgressData.on by end (only non-empty ones); null
 * for any other panel.
 * @param {Object} panel a PanelView
 */
export function progressOf(panel) {
  if (!isObj(panel) || panel.kind !== PROGRESS_KIND || !isObj(panel.data) || typeof panel.data.dataset !== 'string' || !panel.data.dataset) return null;
  const d = panel.data, lists = isObj(d.on) ? d.on : {};
  const on = {};
  END_TRIGGERS.forEach((t) => { if (own.call(lists, t) && Array.isArray(lists[t]) && lists[t].length) on[t] = lists[t]; });
  return { id: text(panel.id), dataset: d.dataset, steps: (Array.isArray(d.steps) ? d.steps : []).slice(0, 12).map(text), cancel: d.cancel === true, on };
}

/** The `job:` facts of a dataset (pure): {action, scope, last} or null. */
export function jobOf(vm, dataset) {
  const ds = isObj(vm) && isObj(vm.datasets) ? vm.datasets[dataset] : null;
  const j = isObj(ds) && isObj(ds.job) ? ds.job : null;
  if (!j || typeof j.action !== 'string') return null;
  const last = Number.isInteger(j.last) && j.last >= 1 ? j.last : 1;
  return { action: j.action, scope: j.scope === 'all' ? 'all' : 'mine', last };
}

/** The rows of a dataset as records (pure): `rows`, or `fields` with `values`, or a plain list. */
export function runRows(ds) {
  if (Array.isArray(ds)) return ds.filter(isObj);
  if (!isObj(ds)) return [];
  if (Array.isArray(ds.rows)) return ds.rows.filter(isObj);
  const names = Array.isArray(ds.fields) ? ds.fields.map((f) => (isObj(f) ? text(f.name) : text(f))) : [];
  return (Array.isArray(ds.values) ? ds.values : []).map((v) => (Array.isArray(v) ? Object.fromEntries(names.map((n, i) => [n, v[i]])) : v)).filter(isObj);
}

/**
 * The kind painter Elements calls for a progress panel: paint(body, panel, ctx) (Elements' registerKind contract). Hooks: ctx.hook('jobCancel'),
 * ctx.hook('elementLibrary') (else ctx.library) the Elements loader; ctx.hook('endList')({panel, trigger, values}) runs an end's list; ctx.dataset(name) the entry's rows.
 */
export const progressKind = {
  paint(body, panel, ctx) {
    const doc = ctx.doc, words = Object.assign({}, PROGRESS_WORDS, ctx.messages || {});
    const hook = (n) => (typeof ctx.hook === 'function' ? ctx.hook(n) : null);
    const load = hook('elementLibrary') || (typeof ctx.library === 'function' ? ctx.library : null);
    let p = progressOf(panel), gone = false, stamp = 0, element = null, last = [];
    const box = el(doc, 'div', { class: 'rv-progress', 'data-progress': p ? p.id : text(panel && panel.id) });
    const note = el(doc, 'p', { class: 'rv-progress-note', role: 'alert', hidden: true });
    body.appendChild(box);
    body.appendChild(note);
    const tell = (words2) => { note.textContent = text(words2); note.hidden = !words2; };
    const emit = (n, d) => { if (typeof ctx.emit === 'function') ctx.emit(n, d); };
    const readRows = async () => {
      if (!p) return [];
      const ds = typeof ctx.dataset === 'function' ? ctx.dataset(p.dataset) : null;
      if (ds && typeof ds.rows === 'function') return runRows(await ds.rows());
      return runRows(ds);
    };
    const end = (trigger) => async (d) => {
      const run = isObj(d) && isObj(d.run) ? Object.assign({}, d.run) : {};
      if (gone || !p || !p.on[trigger]) return;
      const list = hook('endList');
      if (!list) { emit('error', { code: 'panel.fire', panel: p.id, error: new Error(`the host cannot run the ${trigger} list of '${p.id}'`) }); return; }
      try { await list({ panel: p.id, trigger, values: run }); } catch (e) { emit('error', { code: 'panel.fire', panel: p.id, error: e }); }
    };
    const cancel = async (d) => {
      const ask = hook('jobCancel'), id = text(d && d.id);
      if (!ask || !p) return;
      tell('');
      let ans;
      try { ans = (await ask({ panel: p.id, dataset: p.dataset, run: id })) || {}; } catch (x) { ans = { refused: true, words: text(x && x.message || x) }; }
      if (gone) return;
      if (ans.refused || ans.done === false) { if (element && typeof element.cancelRefused === 'function') element.cancelRefused(id); tell(say(words, 'runCancelRefused', { why: text(ans.words) })); }
    };
    const take = async () => {
      const my = ++stamp;
      const runs = await readRows();
      if (gone || my !== stamp || !element) return [];
      last = runs;
      element.setRows(runs);
      emit('drawn', { panel: p ? p.id : text(panel && panel.id), kind: PROGRESS_KIND });
      return runs;
    };
    const ready = (load ? Promise.resolve().then(() => load(PROGRESS_LIBRARY)) : Promise.reject(new Error('no loader'))).then(async (lib) => {
      if (gone || !p) return [];
      if (!lib || typeof lib.Progress !== 'function') throw new Error('the Elements progress element is not loaded');
      element = new lib.Progress(box, { rows: [], steps: p.steps, cancel: p.cancel && !!hook('jobCancel'), label: text(panel.title || p.id) });
      END_TRIGGERS.forEach((t) => element.on(t, end(t)));
      element.on('cancel', cancel);
      return take();
    }).catch((e) => {
      if (gone) return [];
      box.textContent = '';
      attr(doc, box, 'data-unpainted', '');
      box.appendChild(el(doc, 'p', { class: 'rv-progress-none', text: say(words, 'runUnpainted') }));
      emit('error', { code: 'panel.paint', panel: p && p.id, error: e });
      return [];
    });
    return {
      ready,
      /** a new bind or a new read of the entry: handed to the element (which raises each end once) */
      update(next) { p = progressOf(next) || p; return ready.then(() => take()); },
      /** the rows as last handed to the element */
      runs() { return last.slice(); },
      /** the Elements element (null until loaded) */
      component() { return element; },
      dispose() { gone = true; if (element && typeof element.destroy === 'function') element.destroy(); box.remove(); note.remove(); }
    };
  }
};
