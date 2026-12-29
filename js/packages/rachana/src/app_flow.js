// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The panel kind `flow` (SPEC 2.18.5; ViewModel contract 1.10, FlowPanel and FlowStep): a form in steps with a draft the server keeps and a
// status the server owns. The painter draws a stepper and one step at a time with the form's own field painter (Drishti Elements'
// drishti-inputs Form, the one Elements' form kind uses), holds what the reader types until it is sent, and decides nothing: which steps are
// shown (`shown`), which step is current (`step`), the status and whether the flow is read only all come from the bind; every move (next,
// back), check, keep, send and cancel is asked of the host (options.host.flow), whose answer is a new bind. A field the bind did not give is
// drawn empty, never filled in here.

const isObj = (v) => v !== null && typeof v === 'object' && !Array.isArray(v);
const text = (v) => (v == null ? '' : String(v));

/** The status words of level 1.10 and the tone each is drawn in; any other word (a later level's) is drawn as it is, muted (SPEC 4.15 rule 3). */
export const STATUS_TONES = Object.freeze({ draft: 'muted', submitted: 'accent', approved: 'ok', rejected: 'bad' });

/** The words the flow painter uses (a host may pass its own through options.messages: flowNext, flowBack, flowSend, flowCancel, flowStatus, flowReadonly, flowStep). */
export const FLOW_WORDS = Object.freeze({ flowNext: 'Next', flowBack: 'Back', flowSend: 'Send', flowCancel: 'Cancel', flowStatus: 'Status', flowReadonly: 'Read only in this status',
  flowStep: 'Step {n} of {of}', flowEmpty: 'Not given' });

const say = (words, k, vars) => text((words && words[k]) || FLOW_WORDS[k]).replace(/\{(\w+)\}/g, (m, n) => (vars && vars[n] !== undefined ? String(vars[n]) : m));

/**
 * What a flow panel says, as data (pure). Every fact is the bind's: the shown steps in order, the current one (the bind's `step`; when the bind
 * names a step that is not shown, the first shown one: the bind is then out of date and the next answer corrects it), its fields (the form's
 * fields naming that step, or none: the first step; a field the bind says is not shown, or `hidden`, is left out), first/last, read only, status.
 * @param {Object} panel a PanelView of kind flow
 */
export function flowView(panel) {
  const d = isObj(panel && panel.data) ? panel.data : {}, form = isObj(panel && panel.form) ? panel.form : {};
  const all = (Array.isArray(d.steps) ? d.steps : []).filter(isObj);
  const shown = all.filter((s) => s.shown !== false);
  const firstId = all.length ? text(all[0].id) : '';
  const cur = shown.find((s) => text(s.id) === text(d.step)) || shown[0] || null;
  const at = cur ? shown.indexOf(cur) : -1;
  const fields = (Array.isArray(form.fields) ? form.fields : []).filter(isObj);
  const fieldsOf = (id) => fields.filter((f) => text(f.step || firstId) === text(id) && f.shown !== false && f.type !== 'hidden');
  const readonly = d.readonly === true;
  return {
    id: text(panel && panel.id), status: text(d.status || 'draft'), readonly, action: d.action == null ? null : text(d.action), key: d.key == null ? null : text(d.key),
    steps: shown.map((s) => ({ id: text(s.id), label: text(s.label), panels: Array.isArray(s.panels) ? s.panels : [], hasNext: Array.isArray(s.next), hasBack: Array.isArray(s.back) })),
    current: cur ? text(cur.id) : null, index: at, first: at <= 0, last: at === shown.length - 1,
    fields: cur ? fieldsOf(cur.id) : [], fieldsOf, values: isObj(d.values) ? Object.assign({}, d.values) : {},
    canSend: !readonly && at >= 0 && at === shown.length - 1,
    submitLabel: d.submitLabel ? text(d.submitLabel) : null, cancelLabel: d.cancelLabel ? text(d.cancelLabel) : null, discard: d.cancel === 'discard'
  };
}

/** The value of a field as words for the read-only drawing: an option's label, a list joined, a boolean as yes/no; nothing given is the empty mark. */
export function fieldText(field, value, words) {
  if (value === null || value === undefined || value === '') return say(words, 'flowEmpty');
  const opts = (Array.isArray(field && field.options) ? field.options : []).filter(isObj);
  const one = (v) => { const o = opts.find((x) => text(x.value) === text(v)); return o ? text(o.label == null ? o.value : o.label) : text(v); };
  if (Array.isArray(value)) return value.map(one).join(', ');
  if (typeof value === 'boolean') return value ? 'Yes' : 'No';
  return one(value);
}

const el = (doc, tag, attrs, kids) => {
  const n = doc.createElement(tag);
  for (const [k, v] of Object.entries(attrs || {})) {
    if (v === null || v === undefined || v === false) continue;
    if (k === 'text') n.textContent = text(v); else if (k === 'on') Object.entries(v).forEach(([e, fn]) => n.addEventListener(e, fn)); else n.setAttribute(k, v === true ? '' : text(v));
  }
  (kids || []).filter(Boolean).forEach((c) => n.appendChild(c));
  return n;
};

/**
 * The kind painter Elements calls for a `flow` panel: paint(body, panel, ctx) (Elements' registerKind contract). `ctx.hook('flow')` is the
 * host's flow hook: flow({op, panel, step, values}) with op next | back | send | cancel | keep, answering {problems?} (a refused move, shown at
 * the fields) or nothing (the host binds again and the view is painted anew). The draft typed so far is kept by `ctx.hook('flowDraft')` when the
 * host has it (the painter's own copy, so a new bind of the same step keeps what was typed until the host's server gives the draft back).
 */
export const flowKind = {
  paint(body, panel, ctx) {
    const doc = ctx.doc, words = Object.assign({}, FLOW_WORDS, ctx.messages || {}), v = flowView(panel);
    const hook = (n) => (typeof ctx.hook === 'function' ? ctx.hook(n) : null);
    const ask = hook('flow'), keep = hook('flowDraft');
    const typed = Object.assign({}, v.values, keep ? keep({ op: 'get', panel: v.id }) || {} : {});
    const box = el(doc, 'div', { class: 'rv-flow', 'data-flow': v.id, 'data-status': v.status, 'data-step': v.current || '' });
    body.appendChild(box);
    const head = el(doc, 'div', { class: 'rv-flow-head' }, [
      el(doc, 'span', { class: 'rv-flow-status dv-chip dv-t-' + (STATUS_TONES[v.status] || 'muted'), 'data-status': v.status, text: say(words, 'flowStatus') + ': ' + v.status }),
      v.index >= 0 ? el(doc, 'span', { class: 'rv-flow-count', text: say(words, 'flowStep', { n: v.index + 1, of: v.steps.length }) }) : null
    ]);
    box.appendChild(head);
    box.appendChild(el(doc, 'ol', { class: 'rv-steps', 'aria-label': text(panel.title || v.id) }, v.steps.map((s, i) => el(doc, 'li', {
      class: 'rv-step' + (i < v.index ? ' rv-step-done' : '') + (i === v.index ? ' rv-step-now' : ''), 'data-step': s.id, 'aria-current': i === v.index ? 'step' : null, text: s.label }))));
    const problemsAt = el(doc, 'div', { class: 'rv-flow-problems', role: 'alert', hidden: true });
    box.appendChild(problemsAt);
    const show = (problems) => {
      const ps = (Array.isArray(problems) ? problems : []).filter((p) => isObj(p) && p.message);
      problemsAt.textContent = '';
      ps.forEach((p) => problemsAt.appendChild(el(doc, 'p', { text: p.message })));
      if (ps.length) problemsAt.removeAttribute('hidden'); else problemsAt.setAttribute('hidden', '');
      return ps;
    };
    const go = async (op, values) => {
      if (!ask) { show([{ message: 'This host does not keep flows: nothing was sent' }]); return { problems: [{ message: 'no flow host' }] }; }
      const r = (await ask({ op, panel: v.id, step: v.current, values: Object.assign({}, values || typed) })) || {};
      show(r.problems);
      return r;
    };
    if (v.readonly) {                                                                             // every shown step's values, read only, with the status; no send
      box.setAttribute('data-readonly', '');
      box.appendChild(el(doc, 'p', { class: 'rv-flow-ro', text: say(words, 'flowReadonly') }));
      v.steps.forEach((s) => {
        const fs = v.fieldsOf(s.id);
        if (!fs.length) return;
        box.appendChild(el(doc, 'section', { class: 'rv-flow-section', 'data-step': s.id }, [el(doc, 'h4', { text: s.label }),
          el(doc, 'dl', { class: 'rv-flow-values' }, fs.flatMap((f) => [el(doc, 'dt', { text: f.label || f.id }), el(doc, 'dd', { 'data-field': f.id, text: f.type === 'password' ? '' : fieldText(f, v.values[f.id], words) })]))]));
      });
      return { dispose() { box.remove(); } };
    }
    const cur = v.steps[v.index] || null;
    let stepView = null, form = null, gone = false;
    if (cur && cur.panels.length && doc.createElement) {                                           // a step's own panels: painted by the panel painter, as bound
      stepView = doc.createElement('elements-view');
      stepView.setAttribute('data-step-panels', cur.id);
      box.appendChild(stepView);
      const vm = { contract: '1.9', title: { id: v.id + '-' + cur.id }, strip: [], keys: [], panels: cur.panels };
      try { stepView.options = { complete: true, header: 'none' }; stepView.viewModel = vm; } catch (e) { /* a page without Elements draws the fields alone */ }
    }
    const fieldsAt = el(doc, 'div', { class: 'rv-flow-fields', 'data-step': v.current || '' });
    box.appendChild(fieldsAt);
    const back = !v.first ? el(doc, 'button', { type: 'button', class: 'dv-btn rv-flow-back', text: say(words, 'flowBack'), on: { click: () => go('back') } }) : null;
    const cancel = el(doc, 'button', { type: 'button', class: 'dv-btn rv-flow-cancel', text: v.cancelLabel || say(words, 'flowCancel'), on: { click: () => go('cancel') } });
    box.appendChild(el(doc, 'div', { class: 'rv-flow-moves' }, [back, cancel]));
    const forward = (values) => go(v.canSend ? 'send' : 'next', values);
    const remember = (values) => { Object.assign(typed, values || {}); if (keep) keep({ op: 'set', panel: v.id, values: Object.assign({}, typed) }); };
    const views = globalThis.Drishti && Drishti.elements && Drishti.elements.views_core;
    const lib = typeof ctx.library === 'function' ? ctx.library('drishti-inputs-forms') : null;
    Promise.resolve(lib).then((F) => {
      if (gone) return;
      const own = { id: v.id, form: { fields: v.fields }, data: { values: typed } };
      const schema = views && views.formSchema ? views.formSchema(own) : { type: 'object', properties: Object.fromEntries(v.fields.map((f) => [f.id, { type: 'string', title: f.label || f.id }])), required: v.fields.filter((f) => f.required).map((f) => f.id), order: v.fields.map((f) => f.id) };
      const value = Object.fromEntries(Object.entries(typed).filter(([k, x]) => x !== null && x !== undefined && v.fields.some((f) => f.id === k)));
      if (!F || typeof F.Form !== 'function') { fieldsAt.setAttribute('data-unpainted', ''); return; }
      form = new F.Form(fieldsAt, {
        schema, value, label: text(panel.title || v.id), doneText: '', resetButton: false, layout: 'stacked',
        submitLabel: v.canSend ? (v.submitLabel || say(words, 'flowSend')) : say(words, 'flowNext'),
        check: async (values) => { remember(values); return {}; },                                 // the step's checks are the host's (next answers its problems)
        onSubmit: (values) => { remember(values); return forward(typed); }
      });
      if (typeof form.on === 'function') form.on('change', (e) => remember(e && (e.values || (e.detail && e.detail.values))));
      fieldsAt.setAttribute('data-drawn', '');
      if (typeof ctx.emit === 'function') ctx.emit('drawn', { panel: v.id, kind: 'flow' });
    }).catch((e) => { if (!gone) { fieldsAt.textContent = 'The fields could not be drawn'; if (typeof ctx.emit === 'function') ctx.emit('error', { code: 'panel.paint', panel: v.id, error: e }); } });
    return {
      /** the drishti-inputs Form of the current step, for a host that needs it */
      component() { return form; },
      /** what the reader typed so far (the draft as the painter holds it) */
      values() { return Object.assign({}, typed); },
      /** sends from elsewhere (the effect submit): only from the last shown step (2.18.3.2) */
      send() { return v.canSend ? go('send') : Promise.resolve({ problems: [{ message: 'A flow is sent from its last step' }] }); },
      dispose() { gone = true; if (form && typeof form.destroy === 'function') { try { form.destroy(); } catch (e) { /* never stops the view */ } } box.remove(); }
    };
  }
};
