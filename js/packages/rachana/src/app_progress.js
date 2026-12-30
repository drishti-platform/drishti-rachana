// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The panel kind `progress` (SPEC 2.21.2; ViewModel contract 1.13: Dataset.job, ProgressData, PanelView.on done | failed | cancelled): the
// runs of a job as the server reports them. The painter draws the newest run as a bar or as steps and the earlier runs as a short list, each
// state in the host's words, and decides nothing: the runs, their states, steps, percent and words are the `job:` entry's rows; a run is
// drawn done, failed or cancelled only once its row says so. Cancel is offered on a running run when the panel says `cancel` and the host has
// a cancel hook; the host runs the contract's cancel through its front door and confirms it; the row shows the outcome when the server's next
// read gives it. A run that ends runs the panel's list of that end ONCE per run per open page (RunWatch): the painter fires it through the
// panel painter's own fire with the run as `@` when it first sees the run in that state, never again for the same run, and a run that had
// already ended when the page opened is never fired. Everything is built with DOM calls and text nodes (nodes.js): nothing is parsed as markup.

import { el, attr } from './nodes.js';

const isObj = (v) => v !== null && typeof v === 'object' && !Array.isArray(v);
const text = (v) => (v == null ? '' : String(v));
const own = Object.prototype.hasOwnProperty;

/** The panel kind of level 1.13 this module paints. */
export const PROGRESS_KIND = 'progress';
/** The run states of level 1.13 (SPEC 2.21.2). A painter treats the word as an open set (4.15 rule 3): any other word is drawn as it is, muted. */
export const RUN_STATES = Object.freeze(['queued', 'running', 'done', 'failed', 'cancelled']);
/** The states that end a run, each the name of the panel's trigger for it. */
export const END_TRIGGERS = Object.freeze(['done', 'failed', 'cancelled']);
/** The tone each state of level 1.13 is drawn in. */
export const STATE_TONES = Object.freeze({ queued: 'muted', running: 'accent', done: 'ok', failed: 'bad', cancelled: 'warn' });
/** The most earlier runs the short list draws (a `job:` entry reads at most 50; `last` 1..50). */
export const EARLIER_MAX = 49;
/** How many run ids a page remembers as fired (a page lives long; the oldest are forgotten first, far beyond any `last`). */
export const FIRED_MEMORY = 1000;

/** The words the progress painter uses (a host may pass its own through options.messages). */
export const PROGRESS_WORDS = Object.freeze({
  runQueued: 'Waiting to start', runRunning: 'Running', runDone: 'Finished', runFailed: 'Failed', runCancelled: 'Cancelled',
  runStep: 'Step {n} of {of}', runPercent: '{percent}%', runBy: 'Started by {by}', runNone: 'No runs yet', runEarlier: 'Earlier runs',
  runCancel: 'Cancel', runCancelling: 'Cancel asked', runCancelRefused: 'The run was not cancelled: {why}', runProgress: 'Progress of the run'
});

const say = (words, k, vars) => text((words && words[k]) || PROGRESS_WORDS[k]).replace(/\{(\w+)\}/g, (m, n) => (vars && vars[n] !== undefined ? String(vars[n]) : m));
const STATE_WORD = { queued: 'runQueued', running: 'runRunning', done: 'runDone', failed: 'runFailed', cancelled: 'runCancelled' };
const intOrNull = (v) => (typeof v === 'number' && Number.isInteger(v) && v >= 0 ? v : typeof v === 'string' && /^\d{1,9}$/.test(v) ? Number(v) : null);

/** Whether a run state ends the run (one of the three end triggers). */
export function isEnd(state) { return END_TRIGGERS.includes(text(state)); }

/**
 * A progress panel's facts (pure): {id, dataset, steps, cancel, on} for a PanelView of kind `progress` whose data names its dataset; null for
 * any other panel. `on` holds only the lists of the three end triggers (a list of any other name is not this kind's).
 * @param {Object} panel a PanelView
 */
export function progressOf(panel) {
  if (!isObj(panel) || panel.kind !== PROGRESS_KIND || !isObj(panel.data) || typeof panel.data.dataset !== 'string' || !panel.data.dataset) return null;
  const d = panel.data, lists = isObj(panel.on) ? panel.on : {};
  const on = {};
  END_TRIGGERS.forEach((t) => { if (own.call(lists, t) && Array.isArray(lists[t]) && lists[t].length) on[t] = lists[t]; });
  return { id: text(panel.id), dataset: d.dataset, steps: (Array.isArray(d.steps) ? d.steps : []).slice(0, 12).map(text), cancel: d.cancel === true, on };
}

/** The job a dataset of a view reads (Dataset.job {action, scope, last}), or null when the dataset is no `job:` entry. */
export function jobOf(vm, dataset) {
  const ds = isObj(vm) && isObj(vm.datasets) ? vm.datasets[dataset] : null;
  const j = isObj(ds) && isObj(ds.job) ? ds.job : null;
  if (!j || typeof j.action !== 'string') return null;
  return { action: j.action, scope: j.scope === 'all' ? 'all' : 'mine', last: intOrNull(j.last) || 1 };
}

/**
 * One run as the painter reads it (pure): the row's facts and nothing more. `percent` is kept only between 0 and 100; `step` and `of` only as
 * whole numbers; `result` only as a record (the contract's `output`, once the run is done). Answers null for a row without an id.
 * @param {Object} row a row of a `job:` entry: {id, state, step, of, percent, words, started, ended, by, result}
 */
export function runOf(row) {
  if (!isObj(row) || row.id === null || row.id === undefined || text(row.id) === '') return null;
  const pct = typeof row.percent === 'number' && Number.isFinite(row.percent) ? Math.min(100, Math.max(0, row.percent)) : null;
  return {
    id: text(row.id), state: text(row.state), step: intOrNull(row.step), of: intOrNull(row.of), percent: pct, words: text(row.words),
    started: text(row.started), ended: text(row.ended), by: text(row.by), result: isObj(row.result) ? Object.assign({}, row.result) : null
  };
}

/** The runs of a `job:` entry as rows (pure): a dataset's `rows`, or its `fields` and `values` read as records, in the order given (newest first). */
export function runRows(ds) {
  if (Array.isArray(ds)) return ds.map(runOf).filter(Boolean);
  if (!isObj(ds)) return [];
  if (Array.isArray(ds.rows)) return ds.rows.map(runOf).filter(Boolean);
  const names = Array.isArray(ds.fields) ? ds.fields.map((f) => (isObj(f) ? text(f.name) : text(f))) : [];
  const values = Array.isArray(ds.values) ? ds.values : [];
  return values.map((v) => runOf(Array.isArray(v) ? Object.fromEntries(names.map((n, i) => [n, v[i]])) : v)).filter(Boolean);
}

/**
 * What one run says, as data (pure). The step words are the panel's `steps` (the words for steps 1..n) when it gives them, else the run's
 * own words. The bar is the run's percent when it reports one, else its step of its steps; a running run with neither has an open bar.
 * @param {Object} run a run (runOf)
 * @param {string[]} steps the panel's step words
 * @param {Object} words the host's words
 */
export function runView(run, steps, words) {
  const known = RUN_STATES.includes(run.state);
  const of = run.of != null && run.of > 0 ? run.of : steps.length ? steps.length : null;
  const step = run.step != null && of != null ? Math.min(run.step, of) : run.step;
  const ended = isEnd(run.state);
  let bar = null;
  if (run.percent != null) bar = { value: run.percent, max: 100 };
  else if (step != null && of != null) bar = { value: run.state === 'done' ? of : step, max: of };
  else if (run.state === 'done') bar = { value: 1, max: 1 };
  return {
    id: run.id, state: run.state, tone: known ? STATE_TONES[run.state] : 'muted', ended,
    stateWords: known ? say(words, STATE_WORD[run.state]) : run.state,
    stepWords: step != null && step >= 1 && steps[step - 1] !== undefined ? steps[step - 1] : run.words,
    count: step != null && of != null ? say(words, 'runStep', { n: step, of }) : '',
    percentWords: run.percent != null ? say(words, 'runPercent', { percent: Math.round(run.percent) }) : '',
    step, of, bar, open: bar === null && (run.state === 'running' || run.state === 'queued'),
    words: run.words, started: run.started, ended_at: run.ended, by: run.by, result: run.result
  };
}

/**
 * The runs the page has seen, and which of them end now (once per run per open page, SPEC 2.21.2). The first `see` is the page opening: every
 * run that has already ended then is remembered as fired and never fires. After that a run fires the trigger of its state the first time it is
 * seen in an end state (a run that appears already ended after the page opened ended while the page was open), and never again, whatever its
 * row says later. A state outside the three ends fires nothing.
 */
export class RunWatch {
  constructor() { this.opened = false; this.fired = new Set(); }

  /**
   * The runs as the latest read gives them. Answers [{run, trigger}] in the order of the rows, oldest first (the order the runs ended in
   * when one read brings several).
   * @param {Object[]} runs runs (runOf), newest first
   */
  see(runs) {
    const list = (Array.isArray(runs) ? runs : []).filter((r) => isObj(r) && r.id);
    if (!this.opened) { this.opened = true; list.forEach((r) => { if (isEnd(r.state)) this.remember(r.id); }); return []; }
    const out = [];
    list.slice().reverse().forEach((r) => {
      if (!isEnd(r.state) || this.fired.has(r.id)) return;
      this.remember(r.id);
      out.push({ run: r, trigger: r.state });
    });
    return out;
  }

  /** @private one id remembered as fired; the oldest are forgotten beyond FIRED_MEMORY */
  remember(id) {
    this.fired.add(id);
    if (this.fired.size > FIRED_MEMORY) this.fired.delete(this.fired.values().next().value);
  }
}

/**
 * What the host's cancel hook is handed (pure): {panel, dataset, action, run}. The action is the entry's job; null when the dataset is no
 * `job:` entry of the view (the host then has nothing to cancel through).
 */
export function cancelRequest(vm, panel, runId) {
  const p = progressOf(panel), j = p ? jobOf(vm, p.dataset) : null;
  return p && j ? { panel: p.id, dataset: p.dataset, action: j.action, run: text(runId) } : null;
}

/** Whether a run offers Cancel (pure): the panel says `cancel`, the run is running, and the host can cancel. */
export function offersCancel(p, run, canCancel) { return !!(p && p.cancel && canCancel && run && run.state === 'running'); }

/**
 * The kind painter Elements calls for a `progress` panel: paint(body, panel, ctx) (Elements' registerKind contract). Its rows come from
 * ctx.dataset(name).rows(); an end fires through ctx.fire(panel, trigger, 0, run); Cancel goes to ctx.hook('jobCancel'): jobCancel({panel,
 * dataset, run}) -> {done, words?} | {refused: true, words}, the host resolving the entry's job and confirming the cancel (a missing hook means
 * no Cancel on this host). update(panel) draws the next read and fires the runs that ended since.
 */
export const progressKind = {
  paint(body, panel, ctx) {
    const doc = ctx.doc, words = Object.assign({}, PROGRESS_WORDS, ctx.messages || {});
    const hook = (n) => (typeof ctx.hook === 'function' ? ctx.hook(n) : null);
    const watch = new RunWatch(), asked = new Map();                    // asked: run id -> 'pending' | refusal words (until the server's read says more)
    let p = progressOf(panel), gone = false, stamp = 0;
    const box = el(doc, 'div', { class: 'rv-progress', 'data-progress': p ? p.id : text(panel && panel.id) });
    body.appendChild(box);

    const readRows = async () => {
      if (!p) return [];
      const ds = typeof ctx.dataset === 'function' ? ctx.dataset(p.dataset) : null;
      if (ds && typeof ds.rows === 'function') return runRows(await ds.rows());
      return runRows(ds);
    };

    const cancelButton = (run) => {
      const state = asked.get(run.id);
      const b = el(doc, 'button', { type: 'button', class: 'dv-btn rv-run-cancel', 'data-run': run.id, text: say(words, state === 'pending' ? 'runCancelling' : 'runCancel'),
        disabled: state === 'pending' ? true : null, on: { click: () => cancel(run) } });
      return b;
    };

    const cancel = async (run) => {
      const ask = hook('jobCancel');
      if (!ask || asked.get(run.id) === 'pending') return null;
      asked.set(run.id, 'pending');
      draw(last);
      let ans;
      try { ans = (await ask({ panel: p.id, dataset: p.dataset, run: run.id })) || {}; } catch (x) { ans = { refused: true, words: text(x && x.message || x) }; }
      if (gone) return ans;
      if (ans.refused || ans.done === false) asked.set(run.id, say(words, 'runCancelRefused', { why: text(ans.words) }));
      draw(last);
      return ans;
    };

    const runNode = (v, run, newest) => {
      const kids = [];
      const head = el(doc, 'div', { class: 'rv-run-head' }, [
        el(doc, 'span', { class: 'rv-run-state dv-chip dv-t-' + v.tone, 'data-state': v.state, text: v.stateWords }),
        v.count ? el(doc, 'span', { class: 'rv-run-count', text: v.count }) : null,
        v.percentWords ? el(doc, 'span', { class: 'rv-run-percent', text: v.percentWords }) : null,
        v.by ? el(doc, 'span', { class: 'rv-run-by dv-muted', text: say(words, 'runBy', { by: v.by }) }) : null,
        offersCancel(p, run, !!hook('jobCancel')) ? cancelButton(run) : null
      ]);
      kids.push(head);
      if (newest) {
        if (v.bar) kids.push(el(doc, 'progress', { class: 'rv-run-bar', value: String(v.bar.value), max: String(v.bar.max), 'aria-label': say(words, 'runProgress') }));
        else if (v.open) kids.push(el(doc, 'progress', { class: 'rv-run-bar', 'aria-label': say(words, 'runProgress') }));
        if (p.steps.length) {
          kids.push(el(doc, 'ol', { class: 'rv-run-steps' }, p.steps.map((s, i) => el(doc, 'li', {
            class: 'rv-run-step' + (v.step != null && (i + 1 < v.step || (v.state === 'done' && i + 1 <= v.step)) ? ' rv-run-step-done' : '') + (v.step === i + 1 && !v.ended ? ' rv-run-step-now' : ''),
            'aria-current': v.step === i + 1 && !v.ended ? 'step' : null, text: s }))));
        }
      }
      const said = newest ? v.stepWords : v.words;
      if (said) kids.push(el(doc, 'p', { class: 'rv-run-words', text: said }));
      if (newest && v.words && v.words !== said) kids.push(el(doc, 'p', { class: 'rv-run-words rv-run-detail dv-muted', text: v.words }));
      const when = v.ended_at || v.started;
      if (when) kids.push(el(doc, 'time', { class: 'rv-run-time dv-muted', datetime: when, text: when }));
      const refusal = asked.get(run.id);
      if (refusal && refusal !== 'pending') kids.push(el(doc, 'p', { class: 'rv-run-refused', role: 'alert', text: refusal }));
      return el(doc, newest ? 'div' : 'li', { class: newest ? 'rv-run rv-run-newest' : 'rv-run rv-run-past', 'data-run': v.id, 'data-state': v.state }, kids);
    };

    let last = [];
    const draw = (runs) => {
      box.textContent = '';
      if (!p) return;
      const newest = runs[0] || null;
      attr(doc, box, 'data-state', newest ? newest.state : null);
      attr(doc, box, 'aria-busy', newest && (newest.state === 'running' || newest.state === 'queued') ? 'true' : null);
      if (!newest) { box.appendChild(el(doc, 'p', { class: 'rv-progress-none dv-muted', text: say(words, 'runNone') })); return; }
      const live = el(doc, 'div', { class: 'rv-progress-now', 'aria-live': 'polite' });
      live.appendChild(runNode(runView(newest, p.steps, words), newest, true));
      box.appendChild(live);
      const earlier = runs.slice(1, 1 + EARLIER_MAX);
      if (earlier.length) {
        box.appendChild(el(doc, 'div', { class: 'rv-progress-earlier' }, [
          el(doc, 'h4', { class: 'rv-progress-earlier-title', text: say(words, 'runEarlier') }),
          el(doc, 'ul', { class: 'rv-run-list' }, earlier.map((r) => runNode(runView(r, p.steps, words), r, false)))
        ]));
      }
    };

    const fire = async (ends) => {
      for (const { run, trigger } of ends) {
        if (gone) return;
        if (p.on[trigger] && typeof ctx.fire === 'function') {
          try { await ctx.fire(p.id, trigger, 0, Object.assign({}, run)); } catch (e) { if (typeof ctx.emit === 'function') ctx.emit('error', { code: 'panel.fire', panel: p.id, error: e }); }
        }
      }
    };

    const take = async () => {
      const my = ++stamp;
      const runs = await readRows();
      if (gone || my !== stamp) return [];
      last = runs;
      runs.forEach((r) => { if (asked.get(r.id) === 'pending' && r.state !== 'running') asked.delete(r.id); });   // the server's read answers the cancel
      draw(runs);
      const ends = watch.see(runs);
      await fire(ends);
      if (typeof ctx.emit === 'function') ctx.emit('drawn', { panel: p ? p.id : text(panel && panel.id), kind: PROGRESS_KIND });
      return ends;
    };

    const ready = take().catch((e) => { if (!gone) { box.textContent = ''; box.appendChild(el(doc, 'p', { class: 'rv-progress-none', text: text(e && e.message) })); if (typeof ctx.emit === 'function') ctx.emit('error', { code: 'panel.paint', panel: p && p.id, error: e }); } return []; });
    return {
      ready,
      /** a new bind or a new read of the entry: drawn, and the runs that ended since fired (each once) */
      update(next) { p = progressOf(next) || p; return take(); },
      /** the runs as last drawn */
      runs() { return last.slice(); },
      /** asks the host to cancel a run (as the button does) */
      cancel(id) { const r = last.find((x) => x.id === text(id)); return r && offersCancel(p, r, !!hook('jobCancel')) ? cancel(r) : Promise.resolve(null); },
      dispose() { gone = true; box.remove(); }
    };
  }
};
