// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// A Sutra bound to its tables, in the JavaScript runtime: the bundle's screen functions (Core's LiveScreen: the plan, decoding, keyed
// patches, binding, frames) driven by a DataClient (transport). One per view.

/** Loads the runtime bundle (an ES module built by tools/js/build_js.py) and initialises it once per bundle address. */
const loaded = new Map();
export function loadRuntime(bundleUrl, formatsTexts, profiles) {
  const key = bundleUrl;
  if (!loaded.has(key)) {
    loaded.set(key, import(bundleUrl).then((m) => { m.init(profiles || 'core', JSON.stringify(formatsTexts || [])); return m; }));
  }
  return loaded.get(key);
}

/** The runtime a <rachana-view> loaded (by its address, else the one loaded): the static-files host answers queries through it. */
export async function initialisedRuntime(bundleUrl) {
  const p = bundleUrl ? loaded.get(new URL(bundleUrl, globalThis.document ? globalThis.document.baseURI : undefined).href) || loaded.get(bundleUrl) : loaded.values().next().value;
  if (!p) throw Object.assign(new Error('no runtime bundle is loaded: a <rachana-view> loads it before it reads a table'), { status: 503, doc: { error: { code: 'rdp.host.unavailable', message: 'the runtime bundle is not loaded' } } });
  return p;
}

function call(rt, op, req) {
  const r = JSON.parse(rt.screen(op, JSON.stringify(req)));
  if (r && r.error) {
    const e = new Error(r.error.message || (r.error.problems || []).map((p) => `${p.code} ${p.message}`).join('; ') || r.error.code);
    e.code = r.error.code; e.problems = r.error.problems;
    throw e;
  }
  return r;
}

export class Screen {
  /**
   * @param {Object} rt the initialised runtime bundle
   * @param {Object} o {sutra: text, level?: the language level (default: the runtime's own default), today?: 'yyyy-mm-dd', ctl?: {}, record?: {}, client?: DataClient, files?: {path: text}}
   *   files: the libraries a Sutra uses, as FORMAT 5.7 gives them (`rachana_libs/<library>/<path>` to text, and `rachana.lock`)
   */
  constructor(rt, o) {
    this.rt = rt;
    this.client = o.client || null;
    this.ctl = Object.assign({}, o.ctl || {});
    const given = { ctl: this.ctl };
    if (o.today) given.today = o.today;
    if (o.record) given.record = o.record;
    const req = { sutra: o.sutra, since: o.level || JSON.parse(rt.levels()).default, profile: 'core', given };
    if (o.files) req.files = o.files;
    this.request = req;         // what open was given: a form's rules are asked of the runtime with it (check)
    const opened = call(rt, 'open', req);
    this.id = opened.id;
    this.tables = opened.tables;
    this.reads = new Map();     // table -> {version, live}
    this.stops = [];
    this.plan = null;
    this.historical = false;    // a table was read as of an earlier point (RCH-003)
    this.stateDelta = null;     // the state values the host's bind carries now (level 1.2): text per id, null for a cleared one
  }

  /** Reads every table through the plan (push-down where the table can); a table the host lacks is missing: its panels are error (RCH-2070, SPEC 2.4). */
  async load() {
    const schemas = {};
    if (this.client) {
      for (const t of this.tables) {
        try { schemas[t] = await this.client.schema(t); } catch (e) {
          if (e.code !== 'rdp.table.unknown') throw e;
          call(this.rt, 'missing', { id: this.id, name: t });
        }
      }
    }
    this.plan = call(this.rt, 'plan', { id: this.id, schemas: this.client ? schemas : undefined, ctl: this.ctl, state: this.stateDelta || undefined });
    for (const t of this.plan.tables) {
      if (!schemas[t.name] || this.reads.has(t.name)) continue;
      // a table read only by live panels (plan window, level 1.2): one page types the fields; the painter reads and follows it
      const { rows, version, historical } = t.window ? await this.client.page(t.name, t.query) : await this.client.read(t.name, t.query, schemas[t.name]);
      if (historical) this.historical = true;
      call(this.rt, 'table', { id: this.id, name: t.name, schema: schemas[t.name], rows });
      this.reads.set(t.name, { version, live: !!t.live && !t.window, schema: schemas[t.name] });
    }
    return this.plan;
  }

  /** The ViewModel now. */
  view() { return call(this.rt, 'view', { id: this.id, ctl: this.ctl, state: this.stateDelta || undefined }).viewModel; }

  /** Applies a keyed patch to a table: {frames} (maybe empty) or, when the screen's shape changed, {viewModel}. */
  patch(table, patch) { return call(this.rt, 'patch', { id: this.id, table, patch }); }

  /**
   * Follows every live table (PROTOCOL 8.3): messages applied in seq order, older ones dropped; a gap, another epoch or a skipped seq
   * reads the table again and continues from the new version (onChange receives {viewModel} then). onChange gets each result.
   */
  live(onChange, onError) {
    for (const [table, read] of this.reads) {
      if (!read.live || !read.version) continue;
      let last = read.version;
      // rows read through a pushed-down filter follow a filtered subscription where the table offers one (PROTOCOL 8.2)
      const q = (this.plan.tables.find((x) => x.name === table) || {}).query || {};
      const opts = q.filter && ((read.schema && read.schema.can) || []).includes('changes.filter') ? { filter: q.filter } : undefined;
      const start = () => {
        const stop = this.client.follow(table, last, (f) => {
          if (f.t === 'msg' && f.epoch === last.epoch && (f.first || f.seq) === last.seq + 1) {   // a conflated message starts at first
            last = { epoch: f.epoch, seq: f.seq };
            onChange(this.patch(table, f.data));
          } else if (f.t === 'msg' && f.epoch === last.epoch && f.seq <= last.seq) {
            // already applied
          } else {
            stop();
            this.resync(table).then((v) => { last = v; onChange({ viewModel: this.view() }); start(); }, onError);
          }
        }, onError, opts);
        this.stops.push(stop);
      };
      start();
    }
  }

  async resync(table) {
    const t = this.plan.tables.find((x) => x.name === table);
    const schema = await this.client.schema(table);
    const { rows, version } = await this.client.read(table, t.query, schema);
    call(this.rt, 'table', { id: this.id, name: table, schema, rows });
    return version;
  }

  /** New control values: the plan may change (pushed-down filters read them), so the tables are read again. */
  async controls(next) {
    Object.assign(this.ctl, next);
    this.stop();
    this.reads.clear();
    await this.load();
    return this.view();
  }

  /**
   * New state values (level 1.2, S1), as the painter's bind carries them: text per state id, null for a cleared one (its default stands). The plan may
   * read them (pushed-down filters), so the tables are read again, then the ViewModel is built.
   */
  async setState(next) {
    this.stateDelta = Object.assign({}, next);
    this.stop();
    this.reads.clear();
    await this.load();
    return this.view();
  }

  /**
   * The problems the runtime finds in the values a form panel is submitted with (the form's rules, required fields and limits: the reference
   * runtime's own `fire`, so nothing is evaluated in the browser). Answers [{code: 'RCH-5003', message}]; none when the values pass.
   */
  check(panel, values) {
    const r = JSON.parse(this.rt.fire(JSON.stringify(Object.assign({}, this.request, { steps: [{ panel, trigger: 'submit', values }] }))));
    if (r && r.error) throw new Error(typeof r.error === 'string' ? r.error : r.error.message || 'check failed');
    const step = (r.steps || [])[0] || {};
    return (step.problems || []).filter((p) => p.code === 'RCH-5003').map((p) => ({ code: p.code, message: p.message }));
  }

  stop() { this.stops.splice(0).forEach((s) => s()); }

  close() { this.stop(); call(this.rt, 'close', { id: this.id }); }
}
