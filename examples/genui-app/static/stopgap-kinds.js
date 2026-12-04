// Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
//
// STOPGAP painters for three level 1.4 panel kinds that the vendored Drishti Elements 3.6.0-dev painter does not draw yet: `alert`, `prose`
// and `group`. The Rachana compiler (the vendored runtime bundle) builds them exactly as the specification says (LEVEL-1.4.md 2.11.3, 2.11.4,
// 2.11.6: Alert, Prose and Group data, never HTML); this file only draws that data, with the Elements theme tokens, through Elements'
// registerKind. When the Elements painter draws them itself, delete this file and its import in app.js and board.js: nothing else changes.
// Text is only ever set with textContent: no markup is built from data.
import { registerKind } from '/vendor/rachana/js/src/rachana_view.js';

const el = (tag, cls, text) => { const e = document.createElement(tag); if (cls) e.className = cls; if (text != null) e.textContent = text; return e; };

function spans(parent, list) {
  for (const s of list || []) {
    if (s.br) { parent.appendChild(document.createElement('br')); continue; }
    let node;
    if (s.href) { node = el('a', null, s.text); node.href = s.href; node.rel = 'noopener noreferrer'; }
    else if (s.code) node = el('code', null, s.text);
    else if (s.strong) node = el('strong', null, s.text);
    else if (s.em) node = el('em', null, s.text);
    else if (s.strike) node = el('s', null, s.text);
    else node = document.createTextNode(s.text || '');
    if (s.strong && node.tagName !== 'STRONG' && node.nodeType === 1) node.style.fontWeight = '700';
    parent.appendChild(node);
  }
}

function blocks(parent, list) {
  for (const b of list || []) {
    if (b.is === 'heading') { const h = el('h' + Math.min(6, (b.level || 2) + 1), 'gk-h'); h.id = b.anchor || ''; spans(h, b.spans); parent.appendChild(h); }
    else if (b.is === 'para') { const p = el('p', 'gk-p'); spans(p, b.spans); parent.appendChild(p); }
    else if (b.is === 'list') {
      const l = el(b.ordered ? 'ol' : 'ul', 'gk-l');
      for (const item of b.items || []) { const li = el('li'); blocks(li, item); l.appendChild(li); }
      parent.appendChild(l);
    } else if (b.is === 'code') { const pre = el('pre', 'gk-code'); pre.appendChild(el('code', null, b.text)); parent.appendChild(pre); }
    else if (b.is === 'quote') { const q = el('blockquote', 'gk-quote'); blocks(q, b.blocks); parent.appendChild(q); }
    else if (b.is === 'rule') parent.appendChild(el('hr', 'gk-rule'));
    else if (b.is === 'table') {
      const t = el('table', 'gk-table'); const head = el('tr');
      for (const c of b.columns || []) { const th = el('th'); spans(th, c.spans); head.appendChild(th); }
      t.appendChild(head);
      for (const r of b.rows || []) { const tr = el('tr'); for (const c of r) { const td = el('td'); spans(td, c); tr.appendChild(td); } t.appendChild(tr); }
      parent.appendChild(t);
    }
  }
}

registerKind('prose', {
  paint(body, panel) {
    const d = panel.data || {};
    const root = el('div', 'gk-prose');
    if (d.toc && d.toc.length) {
      const nav = el('nav', 'gk-toc');
      for (const t of d.toc) { const a = el('a', null, t.text); a.href = '#' + t.anchor; a.style.marginLeft = ((t.level || 1) - 1) * 12 + 'px'; nav.appendChild(a); }
      root.appendChild(nav);
    }
    blocks(root, d.blocks);
    body.replaceChildren(root);
  },
});

registerKind('alert', {
  paint(body, panel) {
    const d = panel.data || {};
    const box = el('div', 'gk-alert');
    box.dataset.tone = d.tone || 'muted';
    box.setAttribute('role', d.tone === 'bad' || d.tone === 'warn' ? 'alert' : 'status');
    if (d.heading) box.appendChild(el('strong', 'gk-alert-h', d.heading));
    const t = el('div', 'gk-alert-t'); markdown(t, d.text); box.appendChild(t);
    if (d.hint) box.appendChild(el('div', 'gk-alert-hint', d.hint));
    if (d.code) box.appendChild(el('code', 'gk-alert-code', d.code));
    body.replaceChildren(box);
  },
});

// an alert's text is a plain template result: **bold** is the only mark this stopgap draws
function markdown(parent, text) {
  String(text || '').split(/(\*\*[^*]+\*\*)/).forEach((part) => {
    if (part.startsWith('**') && part.endsWith('**')) parent.appendChild(el('strong', null, part.slice(2, -2)));
    else if (part) parent.appendChild(document.createTextNode(part));
  });
}

registerKind('group', {
  paint(body, panel) {
    const d = panel.data || {};
    const wrap = el('div', 'gk-group');
    wrap.dataset.layout = d.layout || 'stack';
    for (const item of d.groups || []) {
      const card = el('section', 'gk-card');
      if (item.title) card.appendChild(el('h3', 'gk-card-h', item.title));
      const inner = document.createElement('elements-view');          // the real painter draws the inner panels
      inner.viewModel = { title: { pill: null, id: '', with: null }, strip: [], panels: item.panels || [], keys: [], controls: [], contract: '1.1', datasets: {} };
      card.appendChild(inner);
      wrap.appendChild(card);
    }
    if (d.more) wrap.appendChild(el('p', 'gk-more', `${d.more} more not shown`));
    body.replaceChildren(wrap);
  },
});
