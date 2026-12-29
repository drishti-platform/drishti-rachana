// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The painter's Node tests run on Drishti Elements' own node builder (DrishtiNodes of drishti-sandbox, S16-1b), never a copy of it: the
// newest vendored Elements release that holds elements/drishti-sandbox/src/drishti_nodes.js (5.1 or later), else the file the environment
// names in DRISHTI_SANDBOX_NODES (a checkout of Elements before its re-vendor here).
import { existsSync, readdirSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const vendor = resolve(here, '../../../../vendor/drishti-elements');
const rel = 'elements/drishti-sandbox/src/drishti_nodes.js';
const byVersion = (a, b) => { const x = a.split('.').map(Number), y = b.split('.').map(Number); for (let i = 0; i < 3; i++) if ((x[i] || 0) !== (y[i] || 0)) return (x[i] || 0) - (y[i] || 0); return 0; };
const vendored = existsSync(vendor) ? readdirSync(vendor).filter((v) => /^\d+\.\d+\.\d+$/.test(v) && existsSync(join(vendor, v, rel))).sort(byVersion) : [];
const file = vendored.length ? join(vendor, vendored[vendored.length - 1], rel) : process.env.DRISHTI_SANDBOX_NODES;
if (!globalThis.DrishtiNodes) {
  if (!file || !existsSync(file)) throw new Error('the painter tests need Drishti Elements 5.1 (drishti-sandbox): vendor it under js/vendor/drishti-elements, or set DRISHTI_SANDBOX_NODES');
  globalThis.DrishtiNodes = (await import(pathToFileURL(file).href)).DrishtiNodes;
}
