// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The painter makes every DOM node through Drishti Elements' one node builder (src/nodes.js, S16-1b): no source file of the package
// creates an element itself or writes markup.
import test from 'node:test';
import assert from 'node:assert/strict';
import { readdirSync, readFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const src = resolve(dirname(fileURLToPath(import.meta.url)), '../../src');

test('no source file creates an element or writes markup but through the node builder', () => {
  const bad = [];
  for (const f of readdirSync(src).filter((n) => n.endsWith('.js'))) {
    const s = readFileSync(join(src, f), 'utf8');
    for (const word of ['createElement(', 'createElementNS(', 'innerHTML', 'outerHTML', 'insertAdjacentHTML']) {
      if (s.includes(word)) bad.push(f + ': ' + word);
    }
  }
  assert.deepEqual(bad, []);
});
