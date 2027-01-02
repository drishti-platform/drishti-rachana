// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The libraries and parts the application glue asks for are where Drishti Elements 5.3 has them. Runs against the vendored 5.3.0 release,
// or the release folder named by DRISHTI_ELEMENTS_DIR; skipped while neither is there.
import test from 'node:test';
import assert from 'node:assert/strict';
import { createRequire } from 'node:module';
import { existsSync } from 'node:fs';
import { resolve } from 'node:path';
import { BULK_LIBRARY } from '../../src/app_bulk.js';
import { PROGRESS_LIBRARY } from '../../src/app_progress.js';
import { UPLOAD_LIBRARY } from '../../src/app_upload.js';
import { ROWS_LIBRARY, ROWS_PART } from '../../src/app_rows.js';
import { ROOT } from '../elements_pack.mjs';

const dir = process.env.DRISHTI_ELEMENTS_DIR || resolve(ROOT, 'js/vendor/drishti-elements/5.3.0');
const skip = existsSync(resolve(dir, 'elements')) ? false : 'no Drishti Elements 5.3 release here';
const require = createRequire(import.meta.url);
const file = (lib, name) => require(resolve(dir, 'elements', lib, name));
const bundle = (lib) => file(lib, `${lib.replace(/-/g, '_')}.js`);

test('Elements 5.3 holds the Save bar, the progress element, the file list and the rows editor where the glue looks', { skip }, () => {
  assert.equal(typeof bundle(BULK_LIBRARY).BulkBar, 'function');
  assert.equal(typeof bundle(PROGRESS_LIBRARY).Progress, 'function');
  assert.equal(typeof bundle(UPLOAD_LIBRARY).UploadList, 'function');
  bundle(ROWS_LIBRARY);
  assert.equal(typeof file(ROWS_LIBRARY, `${ROWS_LIBRARY.replace('drishti-', 'drishti_')}-${ROWS_PART}.js`).Rows, 'function');
});
