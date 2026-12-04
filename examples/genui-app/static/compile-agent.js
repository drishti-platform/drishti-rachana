// Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
//
// The page as a compiler. When the server's setting compiler.server is `browser`, check_sutra asks the open page to run the full compile
// check: this module receives the request (Server-Sent Events), runs it on the vendored Rachana tools bundle (the same TeaVM build the
// server would run on V8) and posts the verdict back. The libraries a Sutra uses are read from this server, as the board page does.
let bundle = null;
const libs = new Map();

async function tools() {
  if (!bundle) {
    bundle = await import('/vendor/rachana/js/bundle/rachana.tools.js');
    bundle.init('core', '[]');
  }
  return bundle;
}

async function filesOf(names) {
  const out = {};
  for (const n of names || []) {
    if (!libs.has(n)) libs.set(n, fetch(`/libraries/${encodeURIComponent(n)}.json`).then((r) => r.json()));
    Object.assign(out, await libs.get(n));
  }
  return out;
}

export function startCompileAgent(onEvent) {
  const es = new EventSource('/api/compiler/requests');
  es.addEventListener('compile', async (e) => {
    const msg = JSON.parse(e.data);
    const t0 = performance.now();
    let result;
    try {
      const b = await tools();
      const req = { ...msg.request };
      if (msg.libraries && msg.libraries.length) req.files = await filesOf(msg.libraries);
      result = JSON.parse(b[msg.fn](JSON.stringify(req)));
    } catch (err) {
      result = { ok: false, problems: [], error: String((err && err.message) || err) };
    }
    await fetch('/api/compiler/result', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ id: msg.id, result }) });
    if (onEvent) onEvent({ fn: msg.fn, ms: Math.round(performance.now() - t0) });
  });
  return es;
}
