// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// A form panel with the fields of level 1.13 the panel painter does not draw: a `file` field with an upload door (2.21.4, app_upload.js) and
// a `rows` field (2.21.7, app_rows.js). The view hands such a panel to this kind (forPanelPainter renames its kind; its form, lists and
// marks are kept as the server gave them). Its plain fields are drawn by the form's own field painter (Drishti Elements' drishti-inputs Form,
// the one the panel painter's form kind uses), its upload and rows fields by this painter beside them, in the order the form gives. A send
// gathers every field's value (an upload field sends only its handles, a rows field its records), holds the send while a file still travels
// or a rows field misses what it needs, and goes through the panel painter's own submit (ctx.fire), so the form's lists, the host's post and
// the server's FormAnswer work as for any form; the answer's problems are shown at their field and row. The painter decides nothing.

import { el, attr } from './nodes.js';
import { uploadOf, UploadField, paintUpload } from './app_upload.js';
import { rowsOf, RowsValue, paintRows } from './app_rows.js';

const isObj = (v) => v !== null && typeof v === 'object' && !Array.isArray(v);
const text = (v) => (v == null ? '' : String(v));

/** The kind a form panel with upload or rows fields is drawn by. */
export const APP_FORM_KIND = 'rachana-form';
/** The words of this kind (a host may pass its own through options.messages). */
export const FORM_WORDS = Object.freeze({ formSend: 'Send', formHeld: 'Not sent: see the fields' });
const say = (words, k) => text((words && words[k]) || FORM_WORDS[k]);

/** Whether a panel is a form this kind draws (pure): a `form` panel with at least one upload or rows field. */
export function needsAppForm(panel) {
  return isObj(panel) && panel.kind === 'form' && isObj(panel.form) && Array.isArray(panel.form.fields) && panel.form.fields.some((f) => uploadOf(f) || rowsOf(f));
}

/** The panel as this kind is handed it (pure): the same panel under APP_FORM_KIND, its own kind kept as `formKind`. */
export function asAppForm(panel) { return Object.assign({}, panel, { kind: APP_FORM_KIND, formKind: panel.kind }); }

/**
 * The kind painter Elements calls for a form with level 1.13 fields: paint(body, panel, ctx) (Elements' registerKind contract). Hooks:
 * ctx.hook('upload') the host's upload (UploadField's send), ctx.hook('pickFiles') its picker, ctx.hook('post') when the panel painter has no
 * fire. The send is ctx.fire(panel, 'submit', 0, values), answering {problems?}.
 */
export const appFormKind = {
  paint(body, panel, ctx) {
    const doc = ctx.doc, words = Object.assign({}, FORM_WORDS, ctx.messages || {});
    const hook = (n) => (typeof ctx.hook === 'function' ? ctx.hook(n) : null);
    const form = isObj(panel.form) ? panel.form : {};
    const fields = (Array.isArray(form.fields) ? form.fields : []).filter(isObj);
    const given = isObj(form.values) ? form.values : isObj(panel.data) && isObj(panel.data.values) ? panel.data.values : {};
    const box = el(doc, 'div', { class: 'rv-app-form', 'data-form': text(panel.id) });
    body.appendChild(box);
    const problemsAt = el(doc, 'div', { class: 'rv-app-form-problems', role: 'alert', hidden: true });
    const ups = new Map(), rows = new Map(), drawn = new Map();
    let plain = null, gone = false;
    const plainFields = fields.filter((f) => !uploadOf(f) && !rowsOf(f));
    const plainBox = plainFields.length ? el(doc, 'div', { class: 'rv-app-form-plain' }) : null;
    if (plainBox) box.appendChild(plainBox);
    fields.forEach((f) => {
      const u = uploadOf(f), r = rowsOf(f);
      if (!u && !r) return;
      const at = el(doc, 'div', { class: 'rv-app-form-field', 'data-field': text(f.id) }, [el(doc, 'span', { class: 'rv-app-form-label', text: text(f.label || f.id) })]);
      box.appendChild(at);
      if (u) {
        const field = new UploadField(u, hook('upload'), { panel: text(panel.id), words, changed: () => { const d = drawn.get(u.id); if (d) d.redraw(); } });
        ups.set(u.id, field);
        drawn.set(u.id, paintUpload(doc, at, field, { words, pick: hook('pickFiles') }));
      } else {
        const value = new RowsValue(r, given[r.id], { words });
        rows.set(r.id, value);
        drawn.set(r.id, paintRows(doc, at, value, { words }));
      }
    });
    box.appendChild(problemsAt);
    const show = (problems) => {
      const ps = (Array.isArray(problems) ? problems : []).filter((p) => isObj(p) && p.message);
      problemsAt.textContent = '';
      ps.forEach((p) => problemsAt.appendChild(el(doc, 'p', { 'data-field': p.field ? text(p.field) : null, text: (p.field ? text(p.field) + ': ' : '') + p.message })));
      attr(doc, problemsAt, 'hidden', ps.length ? null : true);
    };

    /** Every field's value as a send carries it. */
    const values = (typed) => {
      const out = Object.assign({}, typed || {});
      ups.forEach((f, id) => { out[id] = f.handles(); });
      rows.forEach((r, id) => { out[id] = r.value(); });
      return out;
    };
    const send = async (typed) => {
      const held = [];
      ups.forEach((f) => held.push(...f.problems()));
      rows.forEach((r, id) => held.push(...drawn.get(id).check()));
      if (held.length) { show([{ message: say(words, 'formHeld') }].concat(held)); return { outcome: 'refused', problems: held }; }
      show([]);
      const all = values(typed);
      let res;
      try {
        if (typeof ctx.fire === 'function') res = await ctx.fire(text(panel.id), 'submit', 0, all);
        else { const post = hook('post'); res = post ? await post({ panel: text(panel.id), trigger: 'submit', values: all }) : { problems: [{ message: 'This page sends no forms' }] }; }
      } catch (x) { res = { problems: [{ message: text(x && x.message || x) }] }; }
      if (gone) return res;
      const ps = res && Array.isArray(res.problems) ? res.problems : [];
      const left = [];
      rows.forEach((r, id) => { drawn.get(id).answered({ problems: ps.filter((p) => isObj(p) && (text(p.field) === id || text(p.field).startsWith(id + '['))) }); });
      ps.forEach((p) => { const f = isObj(p) ? text(p.field) : ''; if (![...rows.keys()].some((id) => f === id || f.startsWith(id + '['))) left.push(p); });
      if (plain && typeof plain.setErrors === 'function') plain.setErrors(Object.fromEntries(left.filter((p) => p.field && plainFields.some((f) => f.id === p.field)).map((p) => [p.field, p.message])));
      show(left.filter((p) => !p.field || !plainFields.some((f) => f.id === p.field) || !plain));
      return res;
    };

    const views = globalThis.Drishti && Drishti.elements && Drishti.elements.views_core;
    const lib = plainBox && typeof ctx.library === 'function' ? ctx.library('drishti-inputs-forms') : null;
    const ownSend = () => {
      box.appendChild(el(doc, 'div', { class: 'rv-app-form-moves' }, [el(doc, 'button', { type: 'button', class: 'dv-btn dv-btn-primary rv-app-form-send',
        text: text(form.submitLabel) || say(words, 'formSend'), on: { click: () => send(plain && typeof plain.getValue === 'function' ? plain.getValue() : {}) } })]));
    };
    const ready = Promise.resolve(lib).then((F) => {
      if (gone) return;
      if (!plainBox || !F || typeof F.Form !== 'function') { if (plainBox) attr(doc, plainBox, 'data-unpainted', ''); ownSend(); return; }
      const own = { id: text(panel.id), form: { fields: plainFields }, data: { values: given } };
      const schema = views && views.formSchema ? views.formSchema(own) : { type: 'object', properties: Object.fromEntries(plainFields.map((f) => [f.id, { type: 'string', title: f.label || f.id }])), required: plainFields.filter((f) => f.required).map((f) => f.id), order: plainFields.map((f) => f.id) };
      const value = Object.fromEntries(Object.entries(given).filter(([k, x]) => x !== null && x !== undefined && plainFields.some((f) => f.id === k)));
      plain = new F.Form(plainBox, { schema, value, label: text(panel.title || panel.id), doneText: '', resetButton: false, layout: 'stacked',
        submitLabel: text(form.submitLabel) || say(words, 'formSend'), onSubmit: (v) => send(v) });
      attr(doc, plainBox, 'data-drawn', '');
    }).then(() => { if (!gone && typeof ctx.emit === 'function') ctx.emit('drawn', { panel: text(panel.id), kind: APP_FORM_KIND }); })
      .catch((e) => { if (!gone && typeof ctx.emit === 'function') ctx.emit('error', { code: 'panel.paint', panel: text(panel.id), error: e }); });
    return {
      ready,
      /** the drishti-inputs Form of the plain fields (null when none) */
      component() { return plain; },
      /** every field's value as a send would carry it */
      values() { return values(plain && typeof plain.getValue === 'function' ? plain.getValue() : {}); },
      /** the upload field of an id, the rows value of an id */
      upload(id) { return ups.get(text(id)) || null; },
      rows(id) { return rows.get(text(id)) || null; },
      /** sends as the Send button does */
      send() { return send(plain && typeof plain.getValue === 'function' ? plain.getValue() : {}); },
      dispose() { gone = true; drawn.forEach((d) => d.dispose()); if (plain && typeof plain.destroy === 'function') { try { plain.destroy(); } catch (e) { /* never stops the view */ } } box.remove(); }
    };
  }
};
