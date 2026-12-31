// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The upload field's glue over Elements' UploadList (SPEC 2.21.4): the host sends each file, the reply goes back to the list, the value is the
// four facts of each reply. Node only, with a stand-in list (fake_widgets.mjs).

import test from 'node:test';
import assert from 'node:assert/strict';
import { uploadOf, valueOf, uploadValue, mountUpload, FILES_MAX } from '../../src/app_upload.js';
import { fakeDocument } from './fake_dom.mjs';
import { UploadList } from './fake_widgets.mjs';
import { UPLOAD_FIELD, UPLOAD_FIELD_MANY, REPLY } from './level113_views.mjs';

const lib = { UploadList };
const place = () => fakeDocument().createElement('div');

test('an upload field\'s facts: the door, how many files, the accept list; any other field is not one', () => {
  assert.deepEqual(uploadOf(UPLOAD_FIELD), { id: 'file', label: 'File', action: 'loads.file', multiple: 1, accept: ['.jsonl', '.gz', '.zip'], required: false });
  assert.equal(uploadOf(UPLOAD_FIELD_MANY).multiple, 3);
  assert.equal(uploadOf({ id: 'f', type: 'file', upload: { action: 'a.b', multiple: 999 } }).multiple, FILES_MAX);
  assert.equal(uploadOf({ id: 'f', type: 'file' }), null);
  assert.equal(uploadOf({ id: 'f', type: 'text', upload: { action: 'a.b' } }), null);
});

test('the value carries the handle and the three facts, never a hash or the checks; one file or a list', () => {
  assert.deepEqual(valueOf(REPLY), { handle: 'h-7f3a', name: 'trades.jsonl.gz', bytes: 1024, mediaType: 'application/gzip' });
  assert.equal(valueOf({ name: 'x' }), null);
  const one = uploadOf(UPLOAD_FIELD), many = uploadOf(UPLOAD_FIELD_MANY);
  assert.deepEqual(uploadValue(one, []), null);
  assert.deepEqual(uploadValue(one, [REPLY]).handle, 'h-7f3a');
  assert.deepEqual(uploadValue(many, [REPLY, Object.assign({}, REPLY, { handle: 'h-2' })]).map((v) => v.handle), ['h-7f3a', 'h-2']);
});

test('each file the list raises goes to the host\'s upload with the contract; the reply is handed back to the list', async () => {
  const asked = [];
  const upload = async (req) => { asked.push(req); req.progress(512, 1024); return Object.assign({}, REPLY); };
  const at = place(), m = mountUpload(lib, at, uploadOf(UPLOAD_FIELD), { upload, panel: 'load' });
  assert.deepEqual(at.widget.o, { accept: ['.jsonl', '.gz', '.zip'], multiple: 1, label: 'File', disabled: false });
  await m.list.choose({ name: 'trades.jsonl.gz' });
  assert.equal(asked[0].action, 'loads.file');
  assert.equal(asked[0].panel, 'load');
  assert.equal(asked[0].field, 'file');
  assert.deepEqual(m.list.calls[0], ['progress', 'f1', 512, 1024]);
  assert.deepEqual(m.value(), { handle: 'h-7f3a', name: 'trades.jsonl.gz', bytes: 1024, mediaType: 'application/gzip' });
  assert.deepEqual(m.problems(), []);
});

test('a refused file never becomes a value; a field without a host upload is drawn off and refuses', async () => {
  const m = mountUpload(lib, place(), uploadOf(UPLOAD_FIELD), { upload: async () => ({ refused: true, words: 'not a gzip file' }) });
  await m.list.choose({ name: 'x.gz' });
  assert.equal(m.list.items[0].state, 'refused');
  assert.equal(m.list.items[0].words, 'not a gzip file');
  assert.equal(m.value(), null);
  const off = mountUpload(lib, place(), uploadOf(UPLOAD_FIELD), {});
  assert.equal(off.list.o.disabled, true);
  await off.list.choose({ name: 'x.gz' });
  assert.equal(off.list.items[0].state, 'refused');
  const thrown = mountUpload(lib, place(), uploadOf(UPLOAD_FIELD), { upload: async () => { throw new Error('the door is shut'); } });
  await thrown.list.choose({ name: 'x.gz' });
  assert.equal(thrown.list.items[0].words, 'the door is shut');
});

test('a send is held while a file travels and when a required field has none; Remove stops a travelling file', async () => {
  let release, seen;
  const upload = (req) => { seen = req; return new Promise((r) => { release = r; }); };
  const spec = Object.assign(uploadOf(UPLOAD_FIELD), { required: true });
  const m = mountUpload(lib, place(), spec, { upload });
  assert.equal(m.problems()[0].message, 'File is needed');
  const going = m.list.choose({ name: 'a.gz' });
  await Promise.resolve();
  assert.equal(m.busy(), true);
  assert.equal(m.problems()[0].message, 'A file is still being sent');
  await m.list.removeCard('f1');
  assert.equal(seen.signal.aborted, true);
  release(REPLY);
  await going;
  assert.throws(() => mountUpload({}, place(), spec, {}), /not loaded/);
});
