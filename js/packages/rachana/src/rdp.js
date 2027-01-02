// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The tables of a view, over Drishti Elements' rdpSource (drishti-data-rdp, vendored under js/vendor/drishti-elements): the ONE Data Protocol wire
// client. This file holds no wire code (no HTTP, Arrow, NDJSON, SSE or bridge reader: those are Elements'); it keeps one rdpSource per table
// and gives Screen the few calls it needs (schema, read every page, follow, write) and the painter its live tables (liveTables).
// Every meaning (the plan, the filter tree, decoding cells, keyed patches, binding, frames) is Core's, in the runtime bundle.
//
// Addresses: rdpSource calls only its `base` and the origins on `allow` (default: the page's own origin; PROTOCOL 9).

/**
 * Elements' drishti-data-rdp library (`Drishti.elements.data_rdp`): the one the page loaded with drishti-elements.js; in a worker (or in Node) the
 * pack at `url` is imported first, which registers it on the global object the same way.
 * @param {string} [url] the address of drishti-elements.js, for a context that did not load it
 */
export async function elementsData(url) {
  const have = () => globalThis.Drishti && globalThis.Drishti.elements && globalThis.Drishti.elements.data_rdp;
  if (!have() && url) await import(url);
  const data = have();
  if (!data || typeof data.rdpSource !== 'function') throw new Error('Drishti Elements (drishti-data-rdp) is not loaded: load drishti-elements.js before this module');
  return data;
}

/** The change a keyed patch of rdpSource carries, as the runtime's `patch` and the painter's live panel take it. */
export function patchOf(m) {
  const d = { add: m.add || [], update: m.update || [], remove: m.remove || [] };
  if (m.total !== undefined) d.total = m.total;
  if (m.reset !== undefined) d.reset = m.reset;
  if (m.top !== undefined) d.top = m.top;
  return d;
}

/** One host channel for the bridge of every table's source: each source reads the host's messages through its own listener, the channel has one. */
function shared(ch) {
  const heard = new Set();
  let stop = null;
  return {
    post: (m) => ch.post(m),
    listen: (h) => {
      if (!heard.size) stop = ch.listen((m) => { for (const f of Array.from(heard)) f(m); });
      heard.add(h);
      return () => { heard.delete(h); if (!heard.size && stop) { stop(); stop = null; } };
    }
  };
}

/** The tables of a Data Protocol host as data sources for the panels of a screen. */
export class RdpTables {
  /**
   * @param {Object} data Elements' drishti-data-rdp library (elementsData())
   * @param {Object} o rdpSource's options but `table`: base, origin, allow, fetch, headers, form, arrow, csrf, asOf, bridge, subscribe, everyMs
   */
  constructor(data, o) {
    this.data = data;
    this.o = Object.assign({}, o);
    this.asOf = this.o.asOf || null;
    this.sources = new Map();
    if (this.o.bridge) this.o.bridge = shared(this.o.bridge);
    else data.rdpSource(Object.assign({ table: '_' }, this.o));      // an address that is not allowed is refused here, before anything is asked
  }

  /** The rdpSource of a table (one per table and extra options, such as a followed filter), made once. */
  source(table, extra) {
    const key = table + '\u0000' + (extra ? JSON.stringify(extra) : '');
    if (!this.sources.has(key)) this.sources.set(key, this.data.rdpSource(Object.assign({ live: true }, this.o, extra, { table })));
    return this.sources.get(key);
  }

  /** The base document of the data host (PROTOCOL 4): read once, by the one Data Protocol client. */
  baseDocument() { return this.source('_').baseDocument(); }

  /** The schema document of a table (PROTOCOL 2). */
  schema(table) { return this.source(table).schema(); }

  /**
   * Every row a query document selects, page by page; the version is the first page's.
   * @returns {Promise<{rows: Object[], version: ?{epoch: string, seq: number}, historical: boolean}>}
   */
  async read(table, query, schema, extra) {
    const src = this.source(table, extra), doc = Object.assign({}, query || {}), rows = [];
    let version = null, historical = false;
    for (;;) {
      const page = await src.page(doc);
      if (!version && page.version) version = page.version;
      if (page.historical) historical = true;
      for (const r of page.rows) rows.push(r);
      if (typeof page.next !== 'string') break;
      doc.cursor = page.next;
    }
    return { rows, version, historical };
  }

  /** One page of a query, never the next ones (a live panel's window, SPEC 2.3). */
  page(table, query) { return this.source(table).page(query || {}); }

  /** A write to a live table (PROTOCOL 16); see rdpSource.write. */
  write(table, change) { return this.source(table).write(change); }
}

/**
 * The live tables of a view for Drishti Elements' painter (its options.tables; contract 1.2, panel kind live): for a dataset's live
 * reference {table, window, top, filter}, page(query) reads one page and follow(after, keys, top, onPatch, onGap) follows the table from the
 * version of that page with that window (PROTOCOL 16; a table whose schema has no changes is not followed, one without changes.window gets
 * every patch), passes each keyed patch on in seq order and calls onGap on a gap, another epoch or a skipped seq (the painter reads its page
 * again). The answer's window(keys, top) moves the window; stop() ends it. schema() is the table's schema document. write(change) is the
 * live panel's edit: onWrite (the view's hook) sees every change and its answer or error, and may refuse one first by returning false.
 * @param {RdpTables} tables
 * @param {function} [onWrite] ({table, change, answer?, error?, phase: 'before' | 'after'}) => false to refuse a change before it is sent
 */
export function liveTables(tables, onWrite) {
  const { RdpError, ulid } = tables.data;
  return (ref) => {
    const o = Object.assign({ live: true }, tables.o, { table: ref.table });
    const src = tables.data.rdpSource(o);          // one source per panel: its page's version is where its follow starts
    return {
      page: (query) => src.page(query || {}),
      /** The table's schema document: its `write` (the columns the reader may change, their rules, the reason) and `live` state (paused, stale). */
      schema: () => src.schema(),
      async write(change) {
        const c = Object.assign({ op: 'update' }, change);
        if (!c.id) c.id = ulid();
        if (onWrite && onWrite({ table: ref.table, change: c, phase: 'before' }) === false) {
          throw new RdpError(0, { code: 'rdp.write.forbidden', message: 'the page refused the change' });
        }
        try {
          const answer = await src.write(c);
          if (onWrite) onWrite({ table: ref.table, change: c, answer, phase: 'after' });
          return answer;
        } catch (error) {
          if (onWrite) onWrite({ table: ref.table, change: c, error, phase: 'after' });
          throw error;
        }
      },
      follow(after, keys, top, onPatch, onGap) {
        let ended = false, stop = () => {}, opened;
        const ready = new Promise((r) => { opened = r; });
        const gap = (e) => { if (!ended) { ended = true; stop(); onGap(e); } };
        src.can().then((can) => {
          if (ended || !can.includes('changes')) { opened(false); return; }
          if (can.includes('changes.window')) o.window = { keys: keys || [], top: !!top };      // read by the source when it subscribes
          stop = src.subscribe((m) => {
            if (m.type === 'patch') onPatch(patchOf(m));
            else if (m.type === 'resync') gap(m);
            else if (m.type === 'error') gap(m.error);
          });
          opened(true);
        }, () => opened(false));
        return {
          /** resolves true once the follow is asked for, false when the table is not followed */
          ready,
          window(k, t) { return src.setWindow(k, !!t); },
          stop() { ended = true; stop(); }
        };
      }
    };
  };
}
