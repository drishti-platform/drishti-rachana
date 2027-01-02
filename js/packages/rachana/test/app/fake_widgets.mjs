// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Stand-ins for the Drishti Elements 5.3 widgets the painter mounts (UploadList, Rows, BulkBar, Progress), keeping each one's documented
// options, methods and events (docs/element-contracts in Drishti Elements): the painter's glue is tested here; the widgets themselves are
// tested in Elements. Each records what the painter asked of it.

class Widget {
  constructor(host, options) { this.host = host; this.o = Object.assign({}, options); this.handlers = new Map(); this.calls = []; this.destroyed = false; host.widget = this; }
  on(n, fn) { (this.handlers.get(n) || this.handlers.set(n, []).get(n)).push(fn); return () => {}; }
  emit(n, d) { return Promise.all((this.handlers.get(n) || []).map((fn) => fn(d))); }
  destroy() { this.destroyed = true; }
}

export class UploadList extends Widget {
  constructor(host, o) { super(host, o); this.items = []; this.seq = 0; }
  /** a file chosen: the list raises send {id, file} */
  choose(file) { const id = 'f' + (++this.seq); this.items.push({ id, name: file.name, state: 'sending' }); return this.emit('send', { id, file }); }
  setProgress(id, loaded, total) { this.calls.push(['progress', id, loaded, total]); }
  setReply(id, reply) { const it = this.items.find((x) => x.id === id); if (!it || it.state !== 'sending') return false; it.state = 'done'; it.reply = Object.assign({ checks: [] }, reply); return true; }
  setRefused(id, words, checks) { const it = this.items.find((x) => x.id === id); if (it && it.state === 'sending') { it.state = 'refused'; it.words = words; it.checks = checks; } }
  removeCard(id) { const it = this.items.find((x) => x.id === id); this.items = this.items.filter((x) => x.id !== id); return this.emit('remove', { id, handle: it && it.reply ? it.reply.handle : '' }); }
  get busy() { return this.items.some((x) => x.state === 'sending'); }
  getValue() { return this.items.filter((x) => x.state === 'done').map((x) => Object.assign({}, x.reply)); }
}

export class Rows extends Widget {
  constructor(host, o) { super(host, o); this.rows = (o.rows || []).map((r) => Object.assign({}, r)); this.problems = null; this.errors = {}; }
  getValue() { return this.rows.map((r) => Object.assign({}, r)); }
  setRows(rows) { this.rows = rows.map((r) => Object.assign({}, r)); }
  setProblems(p) { this.problems = p; }
  validate() { return { ok: !Object.keys(this.errors).length, errors: this.errors }; }
}

export class BulkBar extends Widget {
  constructor(host, o) { super(host, o); this.pending = new Map(); this.state = 'idle'; this.words = null; }
  change(key, field, value, o) {
    if (!this.pending.has(key) && this.pending.size >= this.o.max) return false;
    const r = this.pending.get(key) || { key, values: {} };
    r.values[field] = value;
    if (o && o.version !== undefined && r.version === undefined) r.version = o.version;
    this.pending.set(key, r);
    return true;
  }
  getValue() { return [...this.pending.values()].map((r) => Object.assign({}, r, { values: Object.assign({}, r.values) })); }
  /** the reader pressed Save */
  save() { this.state = 'saving'; return this.emit('save', { records: this.getValue() }); }
  saved() { this.state = 'saved'; this.pending.clear(); }
  failed(words) { this.state = 'failed'; this.words = words; }
  setProblems(p) { this.state = 'problems'; this.problems = p; return { cells: [], general: [] }; }
}

export class Progress extends Widget {
  constructor(host, o) { super(host, o); this.rowsSeen = []; this.refused = []; }
  setRows(rows) { this.rowsSeen.push(rows); }
  cancelRefused(id) { this.refused.push(id); }
}

/**
 * An elementLibrary hook over these stand-ins, laid out as Elements 5.3: drishti-inputs-runs, and drishti-inputs-forms (a Form for the
 * plain fields) whose Rows is only in its part `rows`, loaded by the kernel's loadPart (the stand-in kernel is set here).
 */
export function fakeLibraries(o) {
  const loaded = [];
  class Form extends Widget { getValue() { return Object.assign({}, this.o.value); } setErrors(e) { this.errors = e; } }
  const libs = { 'drishti-inputs-runs': { UploadList, BulkBar, Progress }, 'drishti-inputs-forms': { Form } };
  const load = async (name) => { loaded.push(name); if (o && o.missing && o.missing.includes(name)) throw new Error('not loaded'); return libs[name] || null; };
  load.loaded = loaded;
  globalThis.Drishti = globalThis.Drishti || {};
  globalThis.Drishti.elements = globalThis.Drishti.elements || {};
  globalThis.Drishti.elements.kernel = Object.assign({}, globalThis.Drishti.elements.kernel, {
    loadPart: async (name, part) => { loaded.push(name + ':' + part); return name === 'drishti-inputs-forms' && part === 'rows' ? { Rows } : null; }
  });
  return load;
}
