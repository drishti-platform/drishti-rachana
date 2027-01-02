// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The libraries and parts the application glue asks for are where Drishti Elements 5.3 has them. Runs against the vendored 5.3.0 pack (its
// libraries are in drishti-elements.js, its lazy parts under elements/), or the release tree named by DRISHTI_ELEMENTS_DIR (one bundle per library).
import test from 'node:test';
import assert from 'node:assert/strict';
import { createRequire } from 'node:module';
import { existsSync } from 'node:fs';
import { resolve } from 'node:path';
import { pathToFileURL } from 'node:url';
import { BULK_LIBRARY } from '../../src/app_bulk.js';
import { PROGRESS_LIBRARY } from '../../src/app_progress.js';
import { UPLOAD_LIBRARY } from '../../src/app_upload.js';
import { ROWS_LIBRARY, ROWS_PART } from '../../src/app_rows.js';
import { ROOT } from '../elements_pack.mjs';

const tree = process.env.DRISHTI_ELEMENTS_DIR;
const dir = tree || resolve(ROOT, 'js/vendor/drishti-elements/5.3.0');
const skip = existsSync(resolve(dir, 'elements')) ? false : 'no Drishti Elements 5.3 here';
const require = createRequire(import.meta.url);
const file = (lib, name) => require(resolve(dir, 'elements', lib, name));
// a library: its own bundle in a release tree, else the pack's global (drishti-inputs-runs is Drishti.elements.inputs_runs)
const library = async (lib) => {
  if (tree) return file(lib, `${lib.replace(/-/g, '_')}.js`);
  if (!(globalThis.Drishti && globalThis.Drishti.elements)) await import(pathToFileURL(resolve(dir, 'drishti-elements.js')).href);
  return globalThis.Drishti.elements[lib.replace(/^drishti-/, '').replace(/-/g, '_')];
};

test('Elements 5.3 holds the Save bar, the progress element, the file list and the rows editor where the glue looks', { skip }, async () => {
  assert.equal(typeof (await library(BULK_LIBRARY)).BulkBar, 'function');
  assert.equal(typeof (await library(PROGRESS_LIBRARY)).Progress, 'function');
  assert.equal(typeof (await library(UPLOAD_LIBRARY)).UploadList, 'function');
  assert.ok(await library(ROWS_LIBRARY));
  assert.equal(typeof file(ROWS_LIBRARY, `${ROWS_LIBRARY.replace('drishti-', 'drishti_')}-${ROWS_PART}.js`).Rows, 'function');
});
