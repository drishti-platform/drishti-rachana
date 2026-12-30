// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// A file field with an upload door (app_upload.js, SPEC 2.21.4): the field's facts, the local accept test, the reply as the page may hold it
// (never the hash), the files and their states, the value and the handles a send carries, and the drawing on a small document.
import test from 'node:test';
import assert from 'node:assert/strict';
import { uploadOf, accepts, replyOf, sizeWords, UploadField, paintUpload, FILES_MAX } from '../../src/app_upload.js';
import { fakeDocument } from './fake_dom.mjs';
import { UPLOAD_FIELD, UPLOAD_FIELD_MANY, REPLY } from './level113_views.mjs';

const file = (name, size, type) => ({ name, size: size || 10, type: type || '' });
/** A host send that waits until the test answers it: sends[i].answer(reply), sends[i].req the request. */
const deferredHost = () => {
  const sends = [];
  const send = (req) => new Promise((resolve, reject) => { sends.push({ req, answer: resolve, fail: reject }); });
  return { sends, send };
};
const tick = () => new Promise((r) => setTimeout(r, 0));

test('a file field\'s upload facts; a file field without a door, or another type, is not this module\'s', () => {
  assert.deepEqual(uploadOf(UPLOAD_FIELD), { id: 'file', label: 'File', action: 'loads.file', multiple: 1, accept: ['.jsonl', '.gz', '.zip'], required: false });
  assert.equal(uploadOf({ id: 'f', type: 'file' }), null);
  assert.equal(uploadOf({ id: 'f', type: 'text', upload: { action: 'loads.file', multiple: 1 } }), null);
  assert.equal(uploadOf({ id: 'f', type: 'file', upload: { action: 'loads.file', multiple: 500 } }).multiple, FILES_MAX);
  assert.equal(uploadOf({ id: 'f', type: 'file', upload: { action: 'loads.file', multiple: 0 } }).multiple, 1);
});

test('the local accept test: endings at the end of the name in any case, media types and type/*; an empty list takes every file', () => {
  const acc = ['.jsonl', '.gz', 'application/pdf', 'image/*'];
  assert.ok(accepts(acc, file('trades.JSONL.GZ')));
  assert.ok(accepts(acc, file('a.jsonl')));
  assert.ok(!accepts(acc, file('a.jsonl.txt')));
  assert.ok(!accepts(acc, file('.gz')), 'a name that is only the ending is no file of that kind');
  assert.ok(accepts(acc, file('doc', 1, 'application/pdf')));
  assert.ok(accepts(acc, file('p', 1, 'image/png')));
  assert.ok(!accepts(acc, file('p', 1, 'text/plain')));
  assert.ok(accepts([], file('anything.bin')));
});

test('a reply as the page may hold it: the handle and the four facts, never the hash; no handle, no file', () => {
  const r = replyOf(REPLY);
  assert.deepEqual(r, { handle: 'h-7f3a', name: 'trades.jsonl.gz', bytes: 1024, mediaType: 'application/gzip', checks: [] });
  assert.equal(r.sha256, undefined);
  assert.equal(replyOf({ name: 'x' }), null);
  assert.equal(replyOf({ handle: '' }), null);
  const c = replyOf({ handle: 'h', checks: [{ name: 'rows', ok: 'yes', words: 'x'.repeat(900) }, 'junk'] }).checks;
  assert.deepEqual(c.map((x) => [x.name, x.ok, x.words.length]), [['rows', false, 500]], 'ok only when the reply says true; words cut; junk left out');
});

test('a size in words', () => {
  assert.equal(sizeWords(999), '999 bytes');
  assert.equal(sizeWords(12800), '12.5 KB');
  assert.equal(sizeWords(500 * 1024 * 1024), '500 MB');
  assert.equal(sizeWords(null), '');
});

test('a chosen file goes to the host with the contract, the panel and the field; the reply becomes the value, the handle the send', async () => {
  const h = deferredHost(), changes = [];
  const f = new UploadField(uploadOf(UPLOAD_FIELD), h.send, { panel: 'start', changed: () => changes.push(f.files.map((x) => x.state).join(',')) });
  const chosen = file('trades.jsonl.gz', 1024, 'application/gzip');
  const { sending } = f.add([chosen]);
  assert.equal(h.sends.length, 1);
  assert.deepEqual([h.sends[0].req.action, h.sends[0].req.panel, h.sends[0].req.field, h.sends[0].req.file], ['loads.file', 'start', 'file', chosen]);
  assert.ok(f.busy());
  assert.equal(f.value(), null, 'a file still travelling is never a value');
  assert.deepEqual(f.problems().map((p) => p.message), ['A file is still being sent']);
  h.sends[0].req.progress(512, 1024);
  assert.equal(f.files[0].percent, 50);
  h.sends[0].answer(REPLY);
  await Promise.all(sending);
  assert.deepEqual(f.value(), { handle: 'h-7f3a', name: 'trades.jsonl.gz', bytes: 1024, mediaType: 'application/gzip', checks: [] });
  assert.equal(f.handles(), 'h-7f3a');
  assert.ok(!f.busy());
  assert.deepEqual(f.problems(), []);
  assert.deepEqual(changes.slice(-1), ['taken']);
});

test('a file the server refuses never becomes a value; its words are shown', async () => {
  const h = deferredHost();
  const f = new UploadField(uploadOf(UPLOAD_FIELD), h.send);
  const { sending } = f.add([file('a.jsonl')]);
  h.sends[0].answer({ refused: true, words: 'The file is not JSON lines' });
  await Promise.all(sending);
  assert.equal(f.value(), null);
  assert.equal(f.files[0].state, 'refused');
  assert.equal(f.files[0].why, 'Refused: The file is not JSON lines');
  const g = new UploadField(uploadOf(UPLOAD_FIELD), async () => ({ name: 'no handle' }));
  await Promise.all(g.add([file('b.jsonl')]).sending);
  assert.equal(g.files[0].why, 'Refused by the server', 'a reply without a handle is a refusal');
  const k = new UploadField(uploadOf(UPLOAD_FIELD), async () => { throw new Error('The connection closed'); });
  await Promise.all(k.add([file('c.jsonl')]).sending);
  assert.equal(k.files[0].why, 'Refused: The connection closed');
});

test('an ending the field does not take is said, never sent; a host without a door refuses with words', async () => {
  const h = deferredHost();
  const f = new UploadField(uploadOf(UPLOAD_FIELD_MANY), h.send);
  const r = f.add([file('notes.txt'), file('a.gz')]);
  assert.deepEqual(r.notes, ['notes.txt is not a file this field takes (.jsonl, .gz, .zip)']);
  assert.equal(h.sends.length, 1);
  const none = new UploadField(uploadOf(UPLOAD_FIELD), null);
  await Promise.all(none.add([file('a.gz')]).sending);
  assert.equal(none.files[0].why, 'This page cannot send files');
  assert.equal(none.value(), null);
});

test('multiple: at most that many files are held; the value is the list of taken replies in the order of the files', async () => {
  let n = 0;
  const f = new UploadField(uploadOf(UPLOAD_FIELD_MANY), async (req) => ({ handle: 'h' + (++n), name: req.file.name, bytes: 1, mediaType: 'application/x-ndjson', checks: [{ name: 'rows', ok: true, words: 'Rows found' }] }));
  const r = f.add([file('1.jsonl'), file('2.jsonl'), file('3.jsonl'), file('4.jsonl')]);
  assert.deepEqual(r.notes, ['This field holds at most 3 file(s)']);
  await Promise.all(r.sending);
  assert.deepEqual(f.value().map((x) => x.name), ['1.jsonl', '2.jsonl', '3.jsonl']);
  assert.deepEqual(f.handles(), ['h1', 'h2', 'h3']);
  assert.equal(f.add([file('5.jsonl')]).sending.length, 0, 'full: nothing more is sent');
  f.remove(f.files[1].seq);
  assert.deepEqual(f.value().map((x) => x.handle), ['h1', 'h3'], 'Remove takes the handle out of the value');
  await Promise.all(f.add([file('5.jsonl')]).sending);
  assert.deepEqual(f.handles(), ['h1', 'h3', 'h4']);
});

test('one file: a new taken choice replaces the field\'s file; a choice the field does not take leaves it', async () => {
  let n = 0;
  const f = new UploadField(uploadOf(UPLOAD_FIELD), async (req) => ({ handle: 'h' + (++n), name: req.file.name }));
  await Promise.all(f.add([file('1.jsonl')]).sending);
  await Promise.all(f.add([file('bad.txt')]).sending);
  assert.equal(f.handles(), 'h1');
  await Promise.all(f.add([file('2.jsonl'), file('3.jsonl')]).sending);
  assert.equal(f.handles(), 'h2');
  assert.equal(f.files.length, 1);
});

test('Remove while a file travels stops its send; its late answer is not the field\'s', async () => {
  const h = deferredHost();
  const f = new UploadField(uploadOf(UPLOAD_FIELD_MANY), h.send);
  const { sending } = f.add([file('a.jsonl')]);
  const signal = h.sends[0].req.signal;
  f.remove(f.files[0].seq);
  assert.ok(signal && signal.aborted, 'the host\'s send is told to stop');
  h.sends[0].answer(REPLY);
  await Promise.all(sending);
  assert.deepEqual(f.value(), []);
  assert.equal(f.files.length, 0);
});

test('the value is a copy: a change to it does not reach the field', async () => {
  const f = new UploadField(uploadOf(UPLOAD_FIELD), async () => Object.assign({}, REPLY, { checks: [{ name: 'rows', ok: true, words: 'ok' }] }));
  await Promise.all(f.add([file('a.gz')]).sending);
  const v = f.value();
  v.handle = 'forged'; v.checks[0].ok = false;
  assert.equal(f.handles(), 'h-7f3a');
  assert.equal(f.value().checks[0].ok, true);
});

test('the drawing: drop area with the host\'s picker, each file with its progress, check words and Remove (snapshot)', async () => {
  const doc = fakeDocument(), box = doc.createElement('div'), h = deferredHost();
  let painted = null;
  const f = new UploadField(uploadOf(UPLOAD_FIELD_MANY), h.send, { changed: () => painted && painted.redraw() });
  const picked = [];
  painted = paintUpload(doc, box, f, { pick: async (o) => { picked.push(o); return [file('trades.jsonl.gz', 1024)]; } });
  assert.equal(box.outerHTML, '<div><div class="rv-upload" data-upload="files" data-action="loads.file" data-held="0"><div class="rv-upload-drop" role="group" aria-label="Files"><button type="button" class="dv-btn rv-upload-choose">Choose files</button><span class="rv-upload-hint dv-muted">or drop them here</span><span class="rv-upload-accept dv-muted">.jsonl, .gz, .zip</span></div><ul class="rv-upload-files" aria-label="Files" aria-live="polite"></ul><div class="rv-upload-notes" role="alert" hidden></div></div></div>');
  await box.find('class', 'dv-btn rv-upload-choose').listeners.get('click')[0]();
  assert.deepEqual(picked, [{ accept: ['.jsonl', '.gz', '.zip'], multiple: 3 }]);
  h.sends[0].req.progress(256, 1024);
  assert.equal(box.find('class', 'rv-upload-file').outerHTML, '<li class="rv-upload-file" data-state="sending" data-file="trades.jsonl.gz"><span class="rv-upload-name">trades.jsonl.gz</span><span class="rv-upload-size dv-muted">1 KB</span><progress class="rv-upload-bar" value="25" max="100" aria-label="trades.jsonl.gz"></progress><span class="rv-upload-state">Sending 25%</span><button type="button" class="dv-btn rv-upload-remove" aria-label="Remove trades.jsonl.gz">×</button></li>');
  assert.equal(box.find('class', 'rv-upload').getAttribute('aria-busy'), 'true');
  h.sends[0].answer(Object.assign({}, REPLY, { checks: [{ name: 'rows', ok: true, words: '1,200 rows found' }, { name: 'dates', ok: false, words: 'Two rows have no date' }] }));
  await tick();
  assert.equal(box.find('class', 'rv-upload-file').outerHTML, '<li class="rv-upload-file" data-state="taken" data-file="trades.jsonl.gz"><span class="rv-upload-name">trades.jsonl.gz</span><span class="rv-upload-size dv-muted">1 KB</span><span class="rv-upload-state dv-chip dv-t-ok">Taken</span><ul class="rv-upload-checks"><li class="rv-upload-check dv-t-ok" data-ok="true">1,200 rows found</li><li class="rv-upload-check dv-t-warn" data-ok="false">Two rows have no date</li></ul><button type="button" class="dv-btn rv-upload-remove" aria-label="Remove trades.jsonl.gz">×</button></li>');
  assert.equal(box.find('class', 'rv-upload').getAttribute('aria-busy'), null);
  box.find('class', 'dv-btn rv-upload-remove').listeners.get('click')[0]();
  assert.equal(box.all((n) => n.tagName === 'LI').length, 0);
});

test('a drop hands the dropped files to the field; the field\'s notes are shown and cleared', async () => {
  const doc = fakeDocument(), box = doc.createElement('div');
  let painted = null;
  const f = new UploadField(uploadOf(UPLOAD_FIELD_MANY), async (req) => ({ handle: 'h', name: req.file.name }), { changed: () => painted && painted.redraw() });
  painted = paintUpload(doc, box, f, {});
  assert.equal(box.all((n) => n.tagName === 'BUTTON').length, 0, 'no picker on this host: a drop only');
  const area = box.find('class', 'rv-upload-drop');
  const ev = area.dispatch('drop', null);
  assert.equal(ev.defaultPrevented, true);
  const ev2 = { preventDefault() {}, dataTransfer: { files: [file('a.txt'), file('b.gz')] } };
  area.listeners.get('drop')[0](ev2);
  await tick();
  assert.equal(box.find('class', 'rv-upload-notes').textContent, 'a.txt is not a file this field takes (.jsonl, .gz, .zip)');
  assert.equal(box.find('class', 'rv-upload-notes').hasAttribute('hidden'), false);
  assert.equal(box.find('data-state', 'taken').getAttribute('data-file'), 'b.gz');
  area.listeners.get('drop')[0]({ preventDefault() {}, dataTransfer: { files: [file('c.gz')] } });
  await tick();
  assert.equal(box.find('class', 'rv-upload-notes').hasAttribute('hidden'), true);
});
