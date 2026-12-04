// Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
//
// The page: a question box with suggestions, the example ladder, the painted answer (<rachana-view> over a board), the Sutra and the agent
// trace. Plain JavaScript, no build step, no inline script, no eval, nothing from outside this server. Every string from the server is put
// in the page with textContent. The page computes no figure: the backend answers every table (and every filter change).
import { mountBoard } from '/static/board.js';
import { startCompileAgent } from '/static/compile-agent.js';

const $ = (id) => document.getElementById(id);
const el = (tag, cls, text) => { const e = document.createElement(tag); if (cls) e.className = cls; if (text != null) e.textContent = text; return e; };
const store = { get: (k) => { try { return localStorage.getItem(k); } catch (e) { return null; } }, set: (k, v) => { try { localStorage.setItem(k, v); } catch (e) { /* private mode */ } } };
const session = (() => { let s = store.get('genui-session'); if (!s) { s = Math.random().toString(36).slice(2) + Date.now().toString(36); store.set('genui-session', s); } return s; })();

let mounted = null;      // {id, close}
let examples = [];
let last = null;

function toast(text, tone) {
  const t = el('div', 'toast', text); if (tone) t.dataset.tone = tone;
  $('toasts').appendChild(t); setTimeout(() => t.remove(), 4500);
}

// ---- theme and settings -----------------------------------------------------------------------------------------------------------
function applyTheme(v) { if (v) document.documentElement.dataset.theme = v; else delete document.documentElement.dataset.theme; }
applyTheme(store.get('genui-theme') || '');

async function loadConfig() {
  const c = await (await fetch('/api/config')).json();
  document.title = c.product; $('product').textContent = c.product; $('tagline').textContent = c.tagline;
  $('asof').textContent = `as of ${c.as_of}`;
  showCompiler(c.compiler);
}

function showCompiler(c) {
  $('compiler-chip').textContent = `compiler: ${c.effective}${c.requested !== c.effective ? ` (asked ${c.requested})` : ''}`;
  $('compiler-chip').dataset.mode = c.effective;
  for (const r of document.querySelectorAll('input[name=cs]')) r.checked = r.value === c.requested;
  const bits = [`In use: ${c.effective}.`, c.v8_available ? 'mini-racer is installed.' : 'mini-racer is not installed.', `${c.browser_pages} page(s) can compile.`];
  if (c.note) bits.push(c.note);
  $('cs-status').textContent = bits.join(' ');
}

async function refreshActions() {
  const a = (await (await fetch('/api/actions')).json()).actions;
  const ul = $('actions'); ul.replaceChildren();
  if (!a.length) { ul.appendChild(el('li', 'muted', 'none yet')); return; }
  for (const x of a.slice(-8).reverse()) ul.appendChild(el('li', null, `${x.at} ${x.action} ${JSON.stringify(x.detail.effect || {})}`));
}

$('settings-btn').addEventListener('click', () => { refreshActions(); $('settings').showModal(); });
$('compiler-chip').addEventListener('click', () => { refreshActions(); $('settings').showModal(); });
$('theme').value = store.get('genui-theme') || '';
$('theme').addEventListener('change', (e) => { applyTheme(e.target.value); store.set('genui-theme', e.target.value); });
for (const r of document.querySelectorAll('input[name=cs]')) {
  r.addEventListener('change', async () => {
    const res = await fetch('/api/compiler', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ server: r.value }) });
    const c = await res.json();
    if (c.error) toast(c.error, 'bad'); else { showCompiler(c); toast(`check_sutra now compiles with: ${c.effective}`, 'ok'); }
  });
}

// ---- the ladder -----------------------------------------------------------------------------------------------------------------------
function renderLadder() {
  const ol = $('ladder'); ol.replaceChildren();
  examples.forEach((x, i) => {
    const li = el('li', 'card'); li.dataset.level = String(x.level);
    const b = el('button', 'card-btn'); b.type = 'button'; b.dataset.example = x.id;
    const head = el('div', 'card-head');
    head.append(el('span', 'num', String(i + 1)), el('span', 'badge', x.bonus ? `Level ${x.level} · bonus` : `Level ${x.level}`), el('span', 'badge badge-v', `Rachana ${x.version}`));
    b.append(head, el('div', 'card-q', x.question), el('div', 'card-s muted', `${x.title}: ${x.shows}`));
    b.addEventListener('click', () => ask(x.question, x.id));
    li.appendChild(b); ol.appendChild(li);
  });
  const sg = $('suggest'); sg.replaceChildren();
  for (const x of examples.filter((e) => !e.bonus).slice(0, 4)) sg.appendChild(chip(x.question, () => ask(x.question, x.id)));
}

function chip(text, fn) { const b = el('button', 'chip chip-btn', text); b.type = 'button'; b.addEventListener('click', fn); return b; }

// ---- asking --------------------------------------------------------------------------------------------------------------------------------
async function ask(question, example) {
  $('q').value = question;
  $('busy').hidden = false; $('ask-btn').disabled = true;
  try {
    const res = await fetch('/api/ask', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ question, session, example: example || null }) });
    const out = await res.json();
    last = out;
    renderResult(out);
  } catch (e) {
    toast(`Could not ask: ${e}`, 'bad');
  } finally { $('busy').hidden = true; $('ask-btn').disabled = false; }
}

function showTab(name) {
  for (const t of ['answer', 'sutra', 'trace']) { $('pane-' + t).hidden = t !== name; $('tab-' + t).setAttribute('aria-selected', String(t === name)); }
}
for (const t of ['answer', 'sutra', 'trace']) $('tab-' + t).addEventListener('click', () => showTab(t));

function renderResult(out) {
  $('start').hidden = true; $('result').hidden = false;
  renderTrace(out.trace || []);
  if (!out.ok) {
    $('r-title').textContent = 'The agent could not finish'; $('r-summary').textContent = out.error || ''; $('r-level').textContent = ''; $('r-state').textContent = '';
    $('r-open').hidden = true; $('refine').replaceChildren(); $('sutra-src').textContent = out.sutra || ''; showTab('trace'); return;
  }
  $('r-title').textContent = out.title; $('r-summary').textContent = out.summary;
  $('r-level').textContent = out.level ? `Level ${out.level} · Rachana ${out.rachana}` : 'help';
  $('r-open').hidden = false; $('r-open').href = out.board.url;
  $('sutra-src').textContent = out.sutra;
  $('sutra-meta').textContent = `Rachana ${out.rachana} · ${out.fragments.length} fragments · tables: ${out.tables.join(', ')}`;
  const rf = $('refine'); rf.replaceChildren();
  if (out.refine && out.refine.length) { rf.appendChild(el('span', 'muted', 'Refine: ')); for (const r of out.refine) rf.appendChild(chip(r, () => ask(r))); rf.appendChild(chip('Reset filters', () => ask('Reset all filters'))); }
  $('problem').hidden = true;
  const view = $('view');
  if (mounted && mounted.id === out.board.id) return;           // the same board: its new version repaints in place over SSE
  if (mounted) mounted.close();
  view.controls = {};
  mounted = { id: out.board.id, ...mountBoard(view, out.board.id, {
    state: (s) => { $('r-state').textContent = s; $('r-state').dataset.state = s; },
    error: (m) => { $('problem').textContent = m; $('problem').hidden = false; },
    board: () => { view.controls = {}; $('problem').hidden = true; },
    notify: (e) => toast(String(e.text || e.message || e), e.tone),
    action: (d) => { toast(d.message, 'ok'); refreshActions(); },
  }) };
}

function renderTrace(steps) {
  const ol = $('trace'); ol.replaceChildren();
  const tools = steps.filter((s) => s.kind === 'tool').length;
  $('trace-count').textContent = String(tools);
  for (const s of steps) {
    const li = el('li', `step step-${s.kind}`);
    if (s.kind === 'say') { li.appendChild(el('p', 'say', s.text)); }
    else if (s.kind === 'compile') { li.appendChild(el('p', 'compile', s.text)); }
    else {
      const d = el('details', 'tool'); const sm = el('summary');
      sm.append(el('span', 'tn', s.tool), el('span', 'ts', ' ' + s.summary), el('span', 'tm muted', `  ${s.ms} ms`));
      d.appendChild(sm);
      if (s.why) d.appendChild(el('p', 'why muted', s.why));
      d.append(el('h4', null, 'JSON-RPC request'), pre(s.request), el('h4', null, 'Result (structuredContent)'), pre(s.response));
      li.appendChild(d);
    }
    ol.appendChild(li);
  }
}

function pre(obj) { const p = el('pre', 'json'); p.textContent = JSON.stringify(obj, null, 1); return p; }

$('ask-form').addEventListener('submit', (e) => { e.preventDefault(); const q = $('q').value.trim(); if (q) ask(q); });
$('back').addEventListener('click', () => { $('result').hidden = true; $('start').hidden = false; });
$('copy').addEventListener('click', async () => {
  try { await navigator.clipboard.writeText($('sutra-src').textContent); toast('Sutra copied', 'ok'); } catch (e) { toast('Copy is not allowed here; select the text instead', 'warn'); }
});

startCompileAgent(() => fetch('/api/compiler').then((r) => r.json()).then(showCompiler));
loadConfig();
fetch('/api/examples').then((r) => r.json()).then((d) => { examples = d.examples; renderLadder(); });
