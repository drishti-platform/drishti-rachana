// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// A small document for the painter's Node tests: elements with attributes, text, children and listeners, written out as HTML for snapshots.
// Only what the application painter touches; a browser run checks the real thing.

class Node {
  constructor(doc, tag) { this.ownerDocument = doc; this.tagName = tag.toUpperCase(); this.attrs = new Map(); this.children = []; this.parent = null; this.listeners = new Map(); this._text = ''; }
  setAttribute(k, v) { this.attrs.set(k, String(v)); }
  getAttribute(k) { return this.attrs.has(k) ? this.attrs.get(k) : null; }
  hasAttribute(k) { return this.attrs.has(k); }
  removeAttribute(k) { this.attrs.delete(k); }
  appendChild(c) { if (c.parent) c.remove(); c.parent = this; this.children.push(c); return c; }
  remove() { if (this.parent) { this.parent.children = this.parent.children.filter((x) => x !== this); this.parent = null; } }
  set textContent(t) { this.children = []; this._text = String(t); }
  get textContent() { return this._text + this.children.map((c) => c.textContent).join(''); }
  addEventListener(n, fn) { (this.listeners.get(n) || this.listeners.set(n, []).get(n)).push(fn); }
  removeEventListener(n, fn) { const l = this.listeners.get(n); if (l) this.listeners.set(n, l.filter((x) => x !== fn)); }
  dispatch(n, detail) { const ev = { type: n, detail, defaultPrevented: false, preventDefault() { this.defaultPrevented = true; } }; (this.listeners.get(n) || []).forEach((fn) => fn(ev)); return ev; }
  click() { return this.dispatch('click'); }
  /** every descendant (depth first) that passes the test */
  all(test) { const out = []; const w = (n) => n.children.forEach((c) => { if (test(c)) out.push(c); w(c); }); w(this); return out; }
  /** the first descendant with this attribute (and value) */
  find(attr, value) { return this.all((c) => c.attrs.has(attr) && (value === undefined || c.attrs.get(attr) === String(value)))[0] || null; }
  get outerHTML() {
    const a = [...this.attrs.entries()].map(([k, v]) => (v === '' ? ` ${k}` : ` ${k}="${v.replace(/"/g, '&quot;')}"`)).join('');
    return `<${this.tagName.toLowerCase()}${a}>${this._text.replace(/</g, '&lt;')}${this.children.map((c) => c.outerHTML).join('')}</${this.tagName.toLowerCase()}>`;
  }
}

export function fakeDocument(defined) {
  const doc = { createElement: (t) => new Node(doc, t) };
  if (defined) {                                                   // a window with a custom element registry: the names defined so far
    const names = new Set(defined);
    doc.defaultView = { customElements: { get: (n) => (names.has(n) ? class {} : undefined), define: (n) => names.add(n) } };
  }
  return doc;
}

/** A stand-in for <elements-view>: keeps options and viewModel; handle.answer runs base effects as Elements would hand them on. */
export function fakePainter() {
  const doc = fakeDocument();
  const p = doc.createElement('elements-view');
  p.painted = [];
  p.ran = [];
  Object.defineProperty(p, 'viewModel', { get() { return this._vm; }, set(v) { this._vm = v; this.painted.push(v); } });
  p.handle = {
    answer: async (panel, ans) => { p.ran.push(...ans.effects); return { outcome: 'sent', effects: ans.effects }; },
    frames: new Map(),
    fire: async (id, trigger, mark, values) => { p.fired = { id, trigger, values }; return { effects: [], problems: [] }; }
  };
  return p;
}
