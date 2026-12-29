// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Element panels in the painter (SPEC 2.19, the `elements` profile; ViewModel contract 1.11): a host panel whose HostPanel.kind is `el.<name>`
// places one custom element of Drishti Elements. The painter decides nothing the compile decided: the element is HostPanel.tag from
// HostPanel.library, its options are HostPanel.options as the bind wrote them, its rows come from the view's datasets at the places
// HostPanel.data names, its two-way binds are HostPanel.bind and its events run HostPanel.on through the panel painter's own fire (the event's
// detail fills the effects that read `event.<field>`). Before any element is drawn the view's elements pin (ViewModel.elements) is compared
// with the Elements release the page loaded; on any difference, or a tag that is not a custom element name, the panel is its alt and one
// line that says why. Everything is built with DOM calls and text nodes: nothing from the view or from an event is ever parsed as markup.

const isObj = (v) => v !== null && typeof v === 'object' && !Array.isArray(v);
const text = (v) => (v == null ? '' : String(v));
const own = Object.prototype.hasOwnProperty;

/** The prefix of every Elements kind (SPEC 2.19.1). */
export const ELEMENT_PREFIX = 'el.';
/** The event names of an element as the page hears them: `drishti:<event>` (Elements option-schema format 1, eventDetail.dom). */
export const DOM_EVENT_PREFIX = 'drishti:';
/** A custom element name as the HTML standard has it (lower case, one hyphen at least), narrowed to what Elements uses. */
export const TAG = /^[a-z][a-z0-9]*(-[a-z0-9]+)+$/;
/** A library name of Elements (`drishti-grid-view`). */
export const LIBRARY = /^[a-z][a-z0-9-]{0,63}$/;
/** Keys that are never written into an options object, whatever the view says (no prototype is reached through a data path). */
const FORBIDDEN = new Set(['__proto__', 'prototype', 'constructor']);
/** The deepest a detail is copied (deeper values are left out: a detail is data, never a live object). */
const DETAIL_DEPTH = 16;

/** The words the element painter uses (a host may pass its own through options.messages). */
export const ELEMENT_WORDS = Object.freeze({
  elPin: 'This panel was made for Elements {want}; this page has {have}',
  elPinFile: 'This panel was made for another release of {file}',
  elPinUnknown: 'This page cannot tell which Elements release it has loaded',
  elTag: 'This panel names an element this page cannot place',
  elLibrary: 'The library {library} could not be loaded'
});

const say = (words, k, vars) => text((words && words[k]) || ELEMENT_WORDS[k]).replace(/\{(\w+)\}/g, (m, n) => (vars && vars[n] !== undefined ? String(vars[n]) : m));

/** Whether a HostPanel kind is an Elements kind. */
export function isElementKind(kind) { return typeof kind === 'string' && kind.startsWith(ELEMENT_PREFIX) && kind.length > ELEMENT_PREFIX.length; }

/** Every Elements kind a view places (panels, groups, overlays and flow steps, in document order, each once). */
export function elementKinds(vm) {
  const out = [];
  const walk = (v) => {
    if (Array.isArray(v)) { v.forEach(walk); return; }
    if (!isObj(v)) return;
    if (v.kind === 'host' && isObj(v.data) && isElementKind(v.data.kind) && !out.includes(v.data.kind)) out.push(v.data.kind);
    for (const k of Object.keys(v)) if (k !== 'datasets' && k !== 'data') walk(v[k]);
    if (isObj(v.data)) walk(v.data.panels);
  };
  walk(isObj(vm) ? [vm.panels, vm.overlays] : null);
  return out;
}

/**
 * The difference between a view's elements pin and the Elements release the page loaded (pure): null when they agree, else the words.
 * `loaded` is the head of the release's kind manifest ({elementsVersion, manifestVersion, schemaSubset, schemas}), or only
 * {elementsVersion} when the page knows no more: then the version alone decides. No pin (a view without element panels): null.
 * @param {?Object} pin ViewModel.elements
 * @param {?Object} loaded what the page loaded
 * @param {Object} [words]
 */
export function pinProblem(pin, loaded, words) {
  if (!isObj(pin)) return null;
  if (!isObj(loaded) || typeof loaded.elementsVersion !== 'string' || !loaded.elementsVersion) return say(words, 'elPinUnknown');
  const want = text(pin.elementsVersion), have = loaded.elementsVersion;
  if (want !== have) return say(words, 'elPin', { want, have });
  if (loaded.manifestVersion !== undefined && loaded.manifestVersion !== pin.manifestVersion) return say(words, 'elPin', { want: want + ' (manifest ' + text(pin.manifestVersion) + ')', have: have + ' (manifest ' + text(loaded.manifestVersion) + ')' });
  if (loaded.schemaSubset !== undefined && loaded.schemaSubset !== pin.schemaSubset) return say(words, 'elPin', { want: want + ' (schema subset ' + text(pin.schemaSubset) + ')', have: have + ' (schema subset ' + text(loaded.schemaSubset) + ')' });
  if (isObj(loaded.schemas)) {
    const files = isObj(pin.schemas) ? Object.keys(pin.schemas).sort() : [];
    for (const f of files) if (!own.call(loaded.schemas, f) || loaded.schemas[f] !== pin.schemas[f]) return say(words, 'elPinFile', { file: f.split('/')[0] });
  }
  return null;
}

/** A copy of a value as plain data (pure): JSON values only, at most 16 levels; functions, nodes, symbols and cycles are left out. */
export function plainData(v, depth) {
  const d = depth === undefined ? DETAIL_DEPTH : depth;
  if (v === null || typeof v === 'string' || typeof v === 'boolean') return v;
  if (typeof v === 'number') return Number.isFinite(v) ? v : null;
  if (d <= 0 || typeof v !== 'object') return undefined;
  if (Array.isArray(v)) return v.map((x) => { const c = plainData(x, d - 1); return c === undefined ? null : c; });
  const proto = Object.getPrototypeOf(v);
  if (proto !== Object.prototype && proto !== null) return undefined;               // a live object (a grid, a node, a date): never data
  const out = {};
  for (const k of Object.keys(v)) {
    if (FORBIDDEN.has(k)) continue;
    const c = plainData(v[k], d - 1);
    if (c !== undefined) out[k] = c;
  }
  return out;
}

/** The part of an event's detail a bind's `detail` names (pure): `.` or empty the whole detail, else its dotted fields (null when absent). */
export function detailAt(detail, path) {
  const p = text(path);
  if (p === '' || p === '.') return detail === undefined ? null : detail;
  let v = detail;
  for (const k of p.split('.')) {
    if (!isObj(v) || FORBIDDEN.has(k) || !own.call(v, k)) return null;
    v = v[k];
  }
  return v === undefined ? null : v;
}

/** Whether a value may be written to a state (2.8 item 4; contract 1.2 state values): text, a finite number, a boolean, null, or a list of those. */
export function stateValue(v) {
  const scalar = (x) => x === null || typeof x === 'string' || typeof x === 'boolean' || (typeof x === 'number' && Number.isFinite(x));
  return scalar(v) || (Array.isArray(v) && v.every((x) => x !== null && scalar(x)));
}

/** The painter's state id of a bind's target (pure): `state.<id>` is the page's `<id>`, `app.state.<id>` stays as it is; anything else null. */
export function bindTarget(state) {
  const s = text(state);
  if (/^state\.[A-Za-z_][A-Za-z0-9_-]*$/.test(s)) return s.slice('state.'.length);
  if (/^app\.state\.[A-Za-z_][A-Za-z0-9_-]*$/.test(s)) return s;
  return null;
}

/**
 * The `set` effects a fired event makes through the panel's binds (pure): for each bind on that event, the detail field into its state;
 * a value that is not a state value is not written (2.19.5).
 * @param {Object[]} binds HostPanel.bind
 * @param {string} event the event's manifest name
 * @param {*} detail the event's detail (plain data)
 */
export function bindWrites(binds, event, detail) {
  const out = [];
  for (const b of Array.isArray(binds) ? binds : []) {
    if (!isObj(b) || b.event !== event) continue;
    const id = bindTarget(b.state), v = detailAt(detail, b.detail);
    if (id !== null && stateValue(v)) out.push({ do: 'set', state: id, value: Array.isArray(v) ? v.slice() : v });
  }
  return out;
}

/** Writes a value at a dotted path of an object (`spec.data`), making the objects on the way; a forbidden key writes nothing. Answers whether it wrote. */
export function setAt(obj, path, value) {
  const keys = text(path).split('.');
  if (!keys.length || keys.some((k) => k === '' || FORBIDDEN.has(k))) return false;
  let o = obj;
  for (const k of keys.slice(0, -1)) {
    if (!isObj(o[k])) o[k] = {};
    o = o[k];
  }
  o[keys[keys.length - 1]] = value;
  return true;
}

/** Rows as an element is handed them: plain objects without the painter's own place mark ($i). */
const cleanRows = (rows) => (Array.isArray(rows) ? rows : []).filter(isObj).map((r) => { const c = {}; for (const k of Object.keys(r)) if (k !== '$i' && !FORBIDDEN.has(k)) c[k] = r[k]; return c; });

/**
 * The options an element is handed (async, pure but for reading the datasets): a deep copy of HostPanel.options with each data place filled
 * from its dataset (shape `rows`: the rows; `record`: the first row or null; a type shape: each part's rows under its list name). A dataset
 * the view does not have fills its place with no rows.
 * @param {Object} d HostPanel
 * @param {function(string): Promise<Object[]>} rowsOf the rows of a dataset by name
 */
export async function elementOptions(d, rowsOf) {
  const opts = plainData(isObj(d && d.options) ? d.options : {}) || {};
  const read = async (name) => { try { return cleanRows(await rowsOf(text(name))); } catch (e) { return []; } };
  for (const place of Array.isArray(d && d.data) ? d.data : []) {
    if (!isObj(place) || typeof place.path !== 'string') continue;
    if (isObj(place.parts)) {
      const value = {};
      for (const part of Object.keys(place.parts).sort()) if (!FORBIDDEN.has(part)) value[part] = await read(place.parts[part]);
      setAt(opts, place.path, value);
    } else if (typeof place.dataset === 'string') {
      const rows = await read(place.dataset);
      setAt(opts, place.path, place.shape === 'record' ? (rows[0] || null) : rows);
    }
  }
  return opts;
}

const el = (doc, tag, attrs, kids) => {
  const n = doc.createElement(tag);
  for (const [k, v] of Object.entries(attrs || {})) {
    if (v === null || v === undefined || v === false) continue;
    if (k === 'text') n.textContent = String(v); else n.setAttribute(k, v === true ? '' : String(v));
  }
  (kids || []).forEach((c) => { if (c) n.appendChild(c); });
  return n;
};

/** The panel's alt and, when given, one line that says why the element is not drawn: muted words, never markup. */
export function altBox(doc, d, why, cls) {
  return el(doc, 'div', { class: 'rv-el-alt ' + (cls || ''), role: 'note', 'data-host-kind': text(d && d.kind) }, [
    el(doc, 'p', { class: 'dv-muted rv-el-alt-text', text: text(d && d.alt) }),
    why ? el(doc, 'p', { class: 'rv-el-why', text: why }) : null
  ]);
}

/**
 * The panel kind of every `el.<name>` (registered under each Elements kind a view places). Its hooks come from the application page
 * (options.host): elementsPin() -> words or null, elementSet(effects, where) runs a bind's writes, elementLibrary(name) -> Promise (optional:
 * the page's own loader; else the panel painter's ctx.library).
 */
export const elementKind = {
  paint(body, panel, ctx) {
    const doc = ctx.doc, words = Object.assign({}, ELEMENT_WORDS, ctx.messages || {});
    const hook = (n) => (typeof ctx.hook === 'function' ? ctx.hook(n) : null);
    const pid = text(panel && panel.id);
    let d = isObj(panel && panel.data) ? panel.data : {};
    let node = null, shown = null, gone = false, stamp = 0;
    const listeners = [];
    const clear = () => { listeners.splice(0).forEach(([n, fn]) => node && node.removeEventListener && node.removeEventListener(n, fn)); if (shown) shown.remove(); shown = null; node = null; };
    const refuse = (why) => { clear(); shown = altBox(doc, d, why); body.appendChild(shown); return shown; };
    const pinWhy = () => { const f = hook('elementsPin'); return f ? f() : say(words, 'elPinUnknown'); };

    const listen = (name, fn) => { const n = DOM_EVENT_PREFIX + name; node.addEventListener(n, fn); listeners.push([n, fn]); };
    const wire = () => {
      const binds = Array.isArray(d.bind) ? d.bind.filter(isObj) : [];
      const lists = isObj(d.on) ? d.on : {};
      const names = [...new Set(binds.map((b) => text(b.event)).concat(Object.keys(lists)))].filter((n) => /^[a-z][a-z0-9-]{0,63}$/.test(n));
      for (const name of names) {
        listen(name, async (ev) => {
          const detail = plainData(ev && ev.detail);
          const writes = bindWrites(binds, name, detail === undefined ? null : detail);
          const set = hook('elementSet');
          if (writes.length && set) await set(writes, { panel: pid, trigger: name });
          if (Array.isArray(lists[name]) && lists[name].length && typeof ctx.fire === 'function') await ctx.fire(pid, name, 0, detail === undefined ? null : detail);
        });
      }
    };
    const hand = async (target) => {
      const my = ++stamp;
      const opts = await elementOptions(d, (name) => { const ds = typeof ctx.dataset === 'function' ? ctx.dataset(name) : null; return ds && typeof ds.rows === 'function' ? ds.rows() : Promise.resolve([]); });
      if (gone || my !== stamp || node !== target) return;
      target.options = opts;
    };
    const draw = async () => {
      const why = pinWhy();
      if (why) return refuse(why);
      if (!TAG.test(text(d.tag)) || !LIBRARY.test(text(d.library))) return refuse(say(words, 'elTag'));
      const reg = doc.defaultView && doc.defaultView.customElements;
      if (reg && !reg.get(d.tag)) {
        const load = hook('elementLibrary') || (typeof ctx.library === 'function' ? ctx.library : null);
        try { if (!load) throw new Error('no loader'); await load(d.library); } catch (e) { if (!gone) refuse(say(words, 'elLibrary', { library: d.library })); return null; }
        if (gone) return null;
        if (!reg.get(d.tag)) return refuse(say(words, 'elLibrary', { library: d.library }));
      }
      clear();
      node = doc.createElement(d.tag);
      node.setAttribute('data-element-panel', pid);
      if (d.alt) node.setAttribute('aria-label', text(d.alt));
      shown = node;
      body.appendChild(node);
      wire();
      await hand(node);
      return node;
    };
    const ready = draw();
    return {
      ready,
      update(p) {
        const next = isObj(p && p.data) ? p.data : {};
        const same = node && next.tag === d.tag && next.library === d.library && JSON.stringify(next.bind || []) === JSON.stringify(d.bind || []) && JSON.stringify(Object.keys(next.on || {})) === JSON.stringify(Object.keys(d.on || {}));
        d = next;
        if (same && !pinWhy()) { if (d.alt) node.setAttribute('aria-label', text(d.alt)); return hand(node); }
        return draw();
      },
      dispose() { gone = true; clear(); }
    };
  }
};
