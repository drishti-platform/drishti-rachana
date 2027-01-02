// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Editable tables and grids in the painter (SPEC 2.18.7; ViewModel contract 1.10: PanelView.form.action, .optimistic, a grid's form). Every
// edited row is a CHANGE REQUEST: the painter sends {action, key, values, version?} to its host (the host confirms it, gathering one row's
// changes into one question, and its server decides through the front door for writes); it never writes a figure the server did not give
// back. With `optimistic` off (the default) a sent row keeps the values the server last gave and shows as pending; with it on the typed
// values are shown at once, marked pending, and the server's are put back if the change is refused. A change that waits for an approval
// shows as pending approval until the server's data says otherwise. The marks are drawn as the panel's notices.

const isObj = (v) => v !== null && typeof v === 'object' && !Array.isArray(v);
const text = (v) => (v == null ? '' : String(v));

/** The words of the edit notices; a host may pass its own. {n} and {keys} are filled in. */
export const EDIT_WORDS = Object.freeze({ editPending: '{n} change(s) sent, waiting for the answer: {keys}', editApproval: '{n} change(s) waiting for approval: {keys}',
  editRefused: 'A change was refused: {keys}' });
const say = (w, k, vars) => text(w[k] || EDIT_WORDS[k]).replace(/\{(\w+)\}/g, (m, n) => (vars[n] !== undefined ? String(vars[n]) : m));

/** The edit facts of a panel: {action, optimistic, key} for a table or grid whose form names an action; null for any other panel. */
export function editOf(panel) {
  if (!isObj(panel) || !['table', 'grid'].includes(panel.kind) || !isObj(panel.form) || typeof panel.form.action !== 'string') return null;
  return { action: panel.form.action, optimistic: panel.form.optimistic === true, key: panel.form.key ? text(panel.form.key) : null, fields: (Array.isArray(panel.form.fields) ? panel.form.fields : []).filter(isObj) };
}

/** The values the server last gave a row of a panel, by key (a table form's rows; a grid's dataset), or null. */
export function serverRow(vm, panel, key) {
  if (isObj(panel.form) && Array.isArray(panel.form.rows)) {
    const r = panel.form.rows.find((x) => isObj(x) && text(x.key) === text(key));
    return r && isObj(r.values) ? Object.assign({}, r.values) : null;
  }
  const name = isObj(panel.data) ? panel.data.dataset : null, ds = name && isObj(vm && vm.datasets) ? vm.datasets[name] : null;
  if (!isObj(ds)) return null;
  const names = Array.isArray(ds.fields) ? ds.fields.map((f) => (isObj(f) ? f.name : f)) : [];
  const keyField = Array.isArray(ds.key) && ds.key.length ? ds.key[0] : null;
  const rows = Array.isArray(ds.rows) ? ds.rows : Array.isArray(ds.values) ? ds.values.map((v) => (Array.isArray(v) ? Object.fromEntries(names.map((n, i) => [n, v[i]])) : v)) : [];
  const r = keyField ? rows.find((x) => isObj(x) && text(x[keyField]) === text(key)) : null;
  return r ? Object.assign({}, r) : null;
}

/**
 * The change requests of one painted page. States per row: pending (sent, no answer yet), approval (sent, waiting for an approval), refused
 * (the answer's problems). A row's typed values are gathered until it is sent: one row, one request, one confirmation.
 */
export class ChangeRequests {
  constructor() { this.rows = new Map(); }

  static id(panel, key) { return text(panel) + '\u0000' + text(key); }

  /** The request a submitted row makes: {action, key, values, version?} (values: only the form's fields the reader may change). */
  static request(panel, values, version) {
    const e = editOf(panel);
    if (!e) return null;
    const v = isObj(values) ? values : {};
    const keyField = e.key || (isObj(panel.data) && typeof panel.data.rowKey === 'string' ? panel.data.rowKey : null) || (e.fields.find((f) => f.readonly) || {}).id;
    const key = keyField != null && v[keyField] !== undefined ? v[keyField] : v.key;
    const out = { action: e.action, key: key == null ? null : text(key), values: {} };
    e.fields.filter((f) => !f.readonly && f.id in v).forEach((f) => { out.values[f.id] = v[f.id]; });
    if (version !== undefined && version !== null) out.version = version;
    return out;
  }

  /** Marks a row sent. */
  sent(panel, request) { this.rows.set(ChangeRequests.id(panel, request.key), { panel: text(panel), key: request.key, state: 'pending', values: Object.assign({}, request.values) }); }

  /**
   * Takes the server's answer to a row (a FormAnswer): sent with an approval to wait for (status `submitted`, or the answer says so) is
   * `approval`; sent otherwise is settled (the row's next bind carries the server's values); refused keeps the problems.
   */
  answered(panel, key, ans) {
    const id = ChangeRequests.id(panel, key), r = this.rows.get(id);
    if (!r) return;
    if (!isObj(ans) || ans.outcome === 'refused') { r.state = 'refused'; r.problems = isObj(ans) && Array.isArray(ans.problems) ? ans.problems : []; return; }
    if (ans.outcome === 'sent' && (ans.status === 'submitted' || ans.approval === true)) { r.state = 'approval'; return; }
    this.rows.delete(id);
  }

  /** A new bind: a row waiting for approval whose server values now equal what was asked is settled (the server's data says so). */
  settle(vm) {
    for (const [id, r] of this.rows) {
      if (r.state !== 'approval') continue;
      const panel = findPanel(vm, r.panel);
      const now = panel ? serverRow(vm, panel, r.key) : null;
      if (now && Object.keys(r.values).every((k) => text(now[k]) === text(r.values[k]))) this.rows.delete(id);
    }
  }

  /** Clears a refused row (the reader saw the problems and edits again). */
  clear(panel, key) { this.rows.delete(ChangeRequests.id(panel, key)); }

  /** What one row shows for a field: the server's value, or (optimistic, while pending) the typed one; and the row's mark. */
  shown(panelView, key, field, serverValue) {
    const r = this.rows.get(ChangeRequests.id(panelView.id, key)), e = editOf(panelView);
    if (!r) return { value: serverValue, mark: null };
    const typed = r.state === 'pending' && e && e.optimistic && field in r.values;
    return { value: typed ? r.values[field] : serverValue, mark: r.state };
  }

  /** The view with each panel's change marks as notices (pure): pending, waiting for approval, refused; keys listed. */
  mark(vm, words) {
    if (!isObj(vm) || !this.rows.size) return vm;
    const w = Object.assign({}, EDIT_WORDS, words || {});
    const out = JSON.parse(JSON.stringify(vm));
    const by = new Map();
    for (const r of this.rows.values()) { const m = by.get(r.panel) || { pending: [], approval: [], refused: [] }; m[r.state].push(r.key); by.set(r.panel, m); }
    for (const [id, m] of by) {
      const p = findPanel(out, id);
      if (!p) continue;
      const notes = [];
      if (m.pending.length) notes.push({ id: 'rv-edit-pending', text: say(w, 'editPending', { n: m.pending.length, keys: m.pending.join(', ') }), tone: 'accent' });
      if (m.approval.length) notes.push({ id: 'rv-edit-approval', text: say(w, 'editApproval', { n: m.approval.length, keys: m.approval.join(', ') }), tone: 'warn' });
      if (m.refused.length) notes.push({ id: 'rv-edit-refused', text: say(w, 'editRefused', { keys: m.refused.join(', ') }), tone: 'bad' });
      p.notices = notes.concat(Array.isArray(p.notices) ? p.notices.filter((n) => !(isObj(n) && /^rv-edit-/.test(n.id))) : []);
    }
    return out;
  }
}

/** A panel of a view by id, nested ones too. */
export function findPanel(vm, id) {
  let found = null;
  const walk = (v) => {
    if (found || v === null || typeof v !== 'object') return;
    if (Array.isArray(v)) { v.forEach(walk); return; }
    if (v.id === id && typeof v.kind === 'string') { found = v; return; }
    for (const k of Object.keys(v)) if (k !== 'datasets') walk(v[k]);
  };
  walk(vm && vm.panels);
  if (!found) walk(vm && vm.overlays);
  return found;
}
