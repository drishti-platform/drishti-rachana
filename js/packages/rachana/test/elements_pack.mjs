// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The vendored Drishti Elements pack for the Node tests: the address of drishti-elements.js, its drishti-data-rdp library (rdpSource) and the
// tables of a view over it (what <rachana-view> makes in a page).
import { fileURLToPath, pathToFileURL } from 'node:url';
import { dirname, resolve } from 'node:path';
import { RdpTables, elementsData } from '../src/index.js';

export const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '../../../..');
export const PACK = pathToFileURL(resolve(ROOT, 'js/vendor/drishti-elements/4.0.0-dev.c31f08d7/drishti-elements.js')).href;
export const data = await elementsData(PACK);
/** The tables of a view over the vendored rdpSource; `welcomeMs: 1` keeps a test bridge from waiting for a host's welcome. */
export const tables = (o) => new RdpTables(data, Object.assign({ welcomeMs: 1 }, o));
