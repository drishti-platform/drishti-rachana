// Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
//
// One board in a <rachana-view>: the board (a Sutra and where its tables are read from) arrives over Server-Sent Events; every new version
// repaints in place. The Sutra is data: the Rachana runtime bundle (vendored) compiles and checks it again here and the Drishti Elements
// painter draws it. Tables are read from the backend's Data Protocol host; this page computes no figure. Host effects (a button a Sutra
// declares, such as Acknowledge) are handed to the backend's mock action endpoint.
import '/vendor/rachana/js/src/rachana_view.js';
import '/static/stopgap-kinds.js';     // draws alert, prose and group until Elements does (see that file)

const libraries = new Map();

async function filesOf(names) {
  const out = {};
  for (const n of names || []) {
    if (!libraries.has(n)) libraries.set(n, fetch(`/libraries/${encodeURIComponent(n)}.json`).then((r) => r.json()));
    Object.assign(out, await libraries.get(n));
  }
  return out;
}

export function mountBoard(view, id, hooks = {}) {
  const say = (k, v) => { if (hooks[k]) hooks[k](v); };
  view.host = {
    notify: (effect) => say('notify', effect),
    run: (effect, where) => {
      const name = effect.host || effect.action || effect.name || 'action';
      fetch(`/api/actions/${encodeURIComponent(name)}`, { method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ effect: effect.with || effect.args || {}, board: id }) })
        .then((r) => r.json()).then((d) => say('action', d)).catch((e) => say('error', String(e)));
    },
  };
  let version = 0;
  async function draw(board) {
    version = board.version;
    say('board', board);
    view.files = await filesOf(board.libraries);
    if (board.protocol) {
      const u = new URL(board.protocol, location.href);
      view.setAttribute('data', location.origin + u.pathname);
    }
    view.sutra = board.sutra;
  }
  view.addEventListener('rachana-view:error', (e) => say('error', String((e.detail && e.detail.error && e.detail.error.message) || (e.detail && e.detail.error) || 'error')));
  view.addEventListener('rachana-view:ready', (e) => say('ready', e.detail));
  const es = new EventSource(`/b/${encodeURIComponent(id)}/events`);
  es.addEventListener('open', () => say('state', 'live'));
  es.addEventListener('board', (e) => { draw(JSON.parse(e.data)).catch((err) => say('error', String((err && err.message) || err))); });
  es.addEventListener('error', () => say('state', es.readyState === EventSource.CLOSED ? 'closed' : 'reconnecting'));
  return { close: () => es.close(), version: () => version };
}
