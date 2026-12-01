// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// One Data Protocol wire reader (RCH-006): the vendored Drishti Elements' rdpSource. No file of Rachana outside js/vendor reads an Arrow IPC
// stream (tableFromIPC) or a server-sent event stream (EventSource): a second reader would be a second copy of the wire. Rachana's own
// pieces (rdp.js, screen.js, rachana_view.js) call rdpSource; data_client.js is gone.
// Run: node --test js/packages/rachana/test/
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readdirSync, readFileSync, existsSync, statSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, resolve, join, relative } from 'node:path';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '../../../..');
const SKIP = new Set(['node_modules', 'vendor', 'bundle', 'dist', 'target', '.git', '__pycache__']);
// the Sajha console's own session-event stream (its chat events), not a table read
const OTHER_STREAM = new Set(['tools/sajha/spa/app.js']);

function* files(dir) {
  for (const n of readdirSync(dir)) {
    if (SKIP.has(n)) continue;
    const p = join(dir, n);
    if (statSync(p).isDirectory()) yield* files(p);
    else if (/\.(m?js|html|py)$/.test(n)) yield p;
  }
}

test('no second wire reader outside the vendor folder, and data_client.js is gone', () => {
  assert.ok(!existsSync(resolve(ROOT, 'js/packages/rachana/src/data_client.js')), 'data_client.js is deleted');
  const me = fileURLToPath(import.meta.url), hits = [];
  for (const top of ['js/packages', 'python/src', 'tools', 'examples', 'docs']) {
    if (!existsSync(resolve(ROOT, top))) continue;
    for (const f of files(resolve(ROOT, top))) {
      const rel = relative(ROOT, f);
      if (f === me || OTHER_STREAM.has(rel)) continue;
      if (/tableFromIPC|EventSource/.test(readFileSync(f, 'utf8'))) hits.push(rel);
    }
  }
  assert.deepEqual(hits, [], 'a wire reader outside js/vendor: use rdpSource');
});
