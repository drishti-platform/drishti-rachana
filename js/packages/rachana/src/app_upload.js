// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// A file field with an upload door (SPEC 2.21.4; ViewModel contract 1.13: FormField.upload {action, multiple} and the field's accept). The
// painter holds no file's bytes and decides nothing: it hands each chosen file to its host (host.upload), which sends the bytes to the
// server's door for that contract and gives back the server's typed reply {handle, name, bytes, mediaType, checks}. The field's value is the
// reply (a list of replies when `multiple` is above 1); the form reads its facts as <field>.name, .bytes, .mediaType and .checks, and a send
// carries only the handle. A file the server refuses never becomes a value. The painter draws each file's progress, the server's check words
// and Remove; it never draws a file as taken before the server's reply. Only the four facts of a reply and its handle are kept: whatever else
// a reply carries (a content hash among them) never reaches the page's values.
//
// The painter makes no file input of its own (the node builder offers none): the files come from the host's picker (host.pickFiles) or a drop
// on the field. A local test of the accepted endings and media types spares the reader a round trip and decides nothing: the server sniffs
// the content again. Everything is built with DOM calls and text nodes (nodes.js): nothing is parsed as markup.

import { el, attr } from './nodes.js';

const isObj = (v) => v !== null && typeof v === 'object' && !Array.isArray(v);
const text = (v) => (v == null ? '' : String(v));

/** The most entries of an `accept` list (SPEC 2.21.4, the contract's 1..16). */
export const ACCEPT_MAX = 16;
/** The most files a contract lets one field hold (`max-files` 1..64): the painter's own ceiling whatever a view says. */
export const FILES_MAX = 64;
/** The facts of a reply a page may read; the handle travels with them as the value. Nothing else of a reply is kept. */
export const REPLY_FACTS = Object.freeze(['name', 'bytes', 'mediaType', 'checks']);
/** The most check lines of one reply the painter keeps, and the longest words of one. */
export const CHECKS_MAX = 32;
export const CHECK_WORDS_MAX = 500;

/** The words the upload painter uses (a host may pass its own through options.messages). */
export const UPLOAD_WORDS = Object.freeze({
  upChoose: 'Choose files', upChooseOne: 'Choose a file', upDrop: 'or drop them here', upDropOne: 'or drop it here',
  upSending: 'Sending {percent}%', upSendingOpen: 'Sending', upReady: 'Taken', upRefused: 'Refused: {why}', upRefusedPlain: 'Refused by the server',
  upRemove: 'Remove {name}', upTooMany: 'This field holds at most {n} file(s)', upNotAccepted: '{name} is not a file this field takes ({accept})',
  upNoHost: 'This page cannot send files', upBusy: 'A file is still being sent', upFiles: 'Files', upCheckOk: 'passed', upCheckBad: 'did not pass'
});

const say = (words, k, vars) => text((words && words[k]) || UPLOAD_WORDS[k]).replace(/\{(\w+)\}/g, (m, n) => (vars && vars[n] !== undefined ? String(vars[n]) : m));

/**
 * A file field's upload facts (pure): {id, label, action, multiple, accept, required} for a FormField of type `file` with an `upload`; null for
 * any other field (a file field without a door keeps level 1.4's meaning and is not this module's).
 * @param {Object} field a FormField
 */
export function uploadOf(field) {
  if (!isObj(field) || field.type !== 'file' || !isObj(field.upload) || typeof field.upload.action !== 'string' || !field.upload.action) return null;
  const m = field.upload.multiple;
  const multiple = typeof m === 'number' && Number.isInteger(m) && m >= 1 ? Math.min(m, FILES_MAX) : 1;
  const accept = (Array.isArray(field.accept) ? field.accept : []).slice(0, ACCEPT_MAX).map(text).filter(Boolean);
  return { id: text(field.id), label: text(field.label || field.id), action: field.upload.action, multiple, accept, required: field.required === true };
}

/**
 * Whether a chosen file matches an accept list (pure): an entry `.ext` matches the end of the file's name, any case (`.gz` takes
 * `trades.jsonl.gz`); an entry `type/sub` matches the file's media type, `type/*` any of that type. An empty list takes every file (the
 * contract's own list then applies at the server). The server decides by content whatever this answers.
 * @param {string[]} accept the field's accept list
 * @param {{name?: string, type?: string}} file a File (or its name and type)
 */
export function accepts(accept, file) {
  const list = (Array.isArray(accept) ? accept : []).map((a) => text(a).trim().toLowerCase()).filter(Boolean);
  if (!list.length) return true;
  const name = text(file && file.name).toLowerCase(), type = text(file && file.type).toLowerCase();
  return list.some((a) => {
    if (a.startsWith('.')) return name.length > a.length && name.endsWith(a);
    if (a.endsWith('/*')) return type.startsWith(a.slice(0, -1));
    return a.includes('/') && type === a;
  });
}

/**
 * A server's reply as the page may hold it (pure): {handle, name, bytes, mediaType, checks: [{name, ok, words}]} with nothing else, or null
 * when the reply carries no handle (then the file was not taken). A check's `ok` is true only when the reply says true.
 * @param {Object} reply the host's answer for one file
 */
export function replyOf(reply) {
  if (!isObj(reply) || typeof reply.handle !== 'string' || !reply.handle) return null;
  const bytes = typeof reply.bytes === 'number' && Number.isFinite(reply.bytes) && reply.bytes >= 0 ? reply.bytes : null;
  const checks = (Array.isArray(reply.checks) ? reply.checks : []).filter(isObj).slice(0, CHECKS_MAX)
    .map((c) => ({ name: text(c.name), ok: c.ok === true, words: text(c.words).slice(0, CHECK_WORDS_MAX) }));
  return { handle: reply.handle, name: text(reply.name), bytes, mediaType: text(reply.mediaType), checks };
}

/** A size in words (1,234 bytes; 12.5 KB; 3.2 MB; 1.1 GB), the way the field lists a file. */
export function sizeWords(bytes) {
  if (typeof bytes !== 'number' || !Number.isFinite(bytes) || bytes < 0) return '';
  if (bytes < 1024) return bytes.toLocaleString('en') + ' bytes';
  const units = ['KB', 'MB', 'GB', 'TB'];
  let v = bytes / 1024, u = 0;
  while (v >= 1024 && u < units.length - 1) { v /= 1024; u++; }
  return (v >= 100 ? Math.round(v) : Math.round(v * 10) / 10).toLocaleString('en') + ' ' + units[u];
}

let SEQ = 0;

/**
 * The files of one upload field and their state (no DOM). Each file is {seq, name, bytes, state, percent, reply, why}: state `sending` (the
 * host is sending it; percent when the host reports progress), `taken` (the server's reply holds a handle) or `refused` (the server's words, or
 * the field's own: too many files, an ending it does not take). The host's send is send({action, panel, field, file, progress(loaded, total),
 * signal}) -> the server's reply | {refused: true, words}; a reply without a handle is a refusal.
 */
export class UploadField {
  /**
   * @param {Object} spec the field's upload facts (uploadOf)
   * @param {Function} send the host's send (host.upload), or null (no door on this host: every file is refused with words)
   * @param {{panel?: string, words?: Object, changed?: Function}} [o] changed() is called after every change of a file's state
   */
  constructor(spec, send, o) {
    this.spec = spec;
    this.send = typeof send === 'function' ? send : null;
    this.panel = o && o.panel ? text(o.panel) : '';
    this.words = Object.assign({}, UPLOAD_WORDS, (o && o.words) || {});
    this.changed = o && typeof o.changed === 'function' ? o.changed : () => {};
    this.files = [];
    this.notes = [];                                  // the field's own refusals of the last choice (not files: they never travelled)
  }

  /** The files the field counts against `multiple`: those sending and those taken. */
  held() { return this.files.filter((f) => f.state === 'sending' || f.state === 'taken').length; }

  /** Whether a file is still being sent (the form holds its send meanwhile). */
  busy() { return this.files.some((f) => f.state === 'sending'); }

  /**
   * Files the reader chose or dropped. Each that the field may take is handed to the host at once; the others are said, never sent. With
   * `multiple` 1 a new choice replaces the field's file. Answers {sending: [promise], notes: [words]}.
   * @param {Iterable} chosen File objects (or {name, type, size} for a host that sends them itself)
   */
  add(chosen) {
    const list = Array.from(chosen || []).filter(Boolean);
    this.notes = [];
    if (this.spec.multiple === 1 && list.length) {                 // one file: a taken choice replaces the field's file; a refused one leaves it
      list.splice(1);
      if (accepts(this.spec.accept, list[0])) this.files.slice().forEach((f) => this.remove(f.seq, true));
    }
    const sending = [];
    for (const file of list) {
      if (!accepts(this.spec.accept, file)) { this.notes.push(say(this.words, 'upNotAccepted', { name: text(file.name), accept: this.spec.accept.join(', ') })); continue; }
      if (this.held() >= this.spec.multiple) { this.notes.push(say(this.words, 'upTooMany', { n: this.spec.multiple })); break; }
      sending.push(this.start(file));
    }
    this.changed();
    return { sending, notes: this.notes.slice() };
  }

  /** @private one file handed to the host */
  async start(file) {
    const f = { seq: ++SEQ, name: text(file.name), bytes: typeof file.size === 'number' ? file.size : null, state: 'sending', percent: null, reply: null, why: '' };
    this.files.push(f);
    if (!this.send) { f.state = 'refused'; f.why = say(this.words, 'upNoHost'); this.changed(); return f; }
    const abort = typeof AbortController === 'function' ? new AbortController() : null;
    f.abort = abort;
    const progress = (loaded, total) => {
      if (f.state !== 'sending' || typeof loaded !== 'number' || typeof total !== 'number' || !(total > 0)) return;
      f.percent = Math.min(100, Math.max(0, Math.round((loaded / total) * 100)));
      this.changed();
    };
    let ans;
    try { ans = await this.send({ action: this.spec.action, panel: this.panel, field: this.spec.id, file, progress, signal: abort ? abort.signal : undefined }); } catch (x) { ans = { refused: true, words: text(x && x.message || x) }; }
    if (!this.files.includes(f)) return f;                         // removed while it travelled: its answer is not this field's any more
    delete f.abort;
    const reply = ans && !ans.refused ? replyOf(ans) : null;
    if (reply) { f.state = 'taken'; f.reply = reply; f.percent = 100; if (!f.name) f.name = reply.name; if (reply.bytes != null) f.bytes = reply.bytes; }
    else { f.state = 'refused'; f.why = ans && ans.words ? say(this.words, 'upRefused', { why: text(ans.words) }) : say(this.words, 'upRefusedPlain'); }
    this.changed();
    return f;
  }

  /** Removes a file (its send is stopped when it still travels; a taken file's handle leaves the value; the server's sweep keeps the rest). */
  remove(seq, quiet) {
    const f = this.files.find((x) => x.seq === seq);
    if (!f) return false;
    if (f.abort) { try { f.abort.abort(); } catch (e) { /* already stopped */ } }
    this.files = this.files.filter((x) => x !== f);
    if (!quiet) this.changed();
    return true;
  }

  /**
   * The field's value as the form holds it: the reply of the taken file (or null) with `multiple` 1, else the list of taken replies in the
   * order of the files. A refused or still travelling file is never part of it.
   */
  value() {
    const taken = this.files.filter((f) => f.state === 'taken').map((f) => Object.assign({}, f.reply, { checks: f.reply.checks.map((c) => Object.assign({}, c)) }));
    return this.spec.multiple === 1 ? (taken[0] || null) : taken;
  }

  /** The handles a send carries (what `event.<field>` becomes in a `host:` effect's `with`). */
  handles() { const v = this.value(); return Array.isArray(v) ? v.map((r) => r.handle) : v ? v.handle : null; }

  /** Problems that hold the form's send: a file still travelling (whether a required field has a file is the form's own rule). */
  problems() {
    const out = [];
    if (this.busy()) out.push({ field: this.spec.id, message: say(this.words, 'upBusy') });
    return out;
  }
}

/**
 * Draws one upload field into a box: the drop area with the host's picker, the files with their progress, the server's check words and
 * Remove, and the field's own notes. The drawing follows the UploadField: redraw() after each change (the field's `changed`).
 * @param {Document} doc
 * @param {Element} box where the field is drawn
 * @param {UploadField} field
 * @param {{words?: Object, pick?: Function}} [o] pick({accept, multiple}) -> Promise<File[]>: the host's picker (else only a drop)
 * @returns {{redraw: Function, dispose: Function, root: Element}}
 */
export function paintUpload(doc, box, field, o) {
  const words = Object.assign({}, UPLOAD_WORDS, (o && o.words) || {}), spec = field.spec;
  const pick = o && typeof o.pick === 'function' ? o.pick : null;
  const one = spec.multiple === 1;
  const root = el(doc, 'div', { class: 'rv-upload', 'data-upload': spec.id, 'data-action': spec.action });
  box.appendChild(root);
  const choose = async () => {
    if (!pick) return null;
    let files = null;
    try { files = await pick({ accept: spec.accept.slice(), multiple: spec.multiple }); } catch (e) { files = null; }
    return files && files.length ? field.add(files) : null;
  };
  const drop = el(doc, 'div', { class: 'rv-upload-drop', role: 'group', 'aria-label': spec.label, on: {
    dragover: (ev) => { if (ev && typeof ev.preventDefault === 'function') ev.preventDefault(); },
    drop: (ev) => {
      if (ev && typeof ev.preventDefault === 'function') ev.preventDefault();
      const files = ev && ev.dataTransfer && ev.dataTransfer.files;
      if (files && files.length) field.add(files);
    }
  } }, [
    pick ? el(doc, 'button', { type: 'button', class: 'dv-btn rv-upload-choose', text: say(words, one ? 'upChooseOne' : 'upChoose'), on: { click: () => choose() } }) : null,
    el(doc, 'span', { class: 'rv-upload-hint dv-muted', text: say(words, one ? 'upDropOne' : 'upDrop') }),
    spec.accept.length ? el(doc, 'span', { class: 'rv-upload-accept dv-muted', text: spec.accept.join(', ') }) : null
  ]);
  root.appendChild(drop);
  const list = el(doc, 'ul', { class: 'rv-upload-files', 'aria-label': say(words, 'upFiles'), 'aria-live': 'polite' });
  root.appendChild(list);
  const notes = el(doc, 'div', { class: 'rv-upload-notes', role: 'alert', hidden: true });
  root.appendChild(notes);

  const fileNode = (f) => {
    const kids = [el(doc, 'span', { class: 'rv-upload-name', text: f.name }), f.bytes != null ? el(doc, 'span', { class: 'rv-upload-size dv-muted', text: sizeWords(f.bytes) }) : null];
    if (f.state === 'sending') {
      kids.push(f.percent != null ? el(doc, 'progress', { class: 'rv-upload-bar', value: String(f.percent), max: '100', 'aria-label': f.name }) : el(doc, 'progress', { class: 'rv-upload-bar', 'aria-label': f.name }));
      kids.push(el(doc, 'span', { class: 'rv-upload-state', text: f.percent != null ? say(words, 'upSending', { percent: f.percent }) : say(words, 'upSendingOpen') }));
    } else if (f.state === 'taken') {
      kids.push(el(doc, 'span', { class: 'rv-upload-state dv-chip dv-t-ok', text: say(words, 'upReady') }));
      if (f.reply.checks.length) {
        kids.push(el(doc, 'ul', { class: 'rv-upload-checks' }, f.reply.checks.map((c) => el(doc, 'li', { class: 'rv-upload-check ' + (c.ok ? 'dv-t-ok' : 'dv-t-warn'), 'data-ok': c.ok ? 'true' : 'false',
          text: c.words || (c.name + ': ' + say(words, c.ok ? 'upCheckOk' : 'upCheckBad')) }))));
      }
    } else {
      kids.push(el(doc, 'span', { class: 'rv-upload-state rv-upload-refused dv-t-bad', role: 'alert', text: f.why }));
    }
    kids.push(el(doc, 'button', { type: 'button', class: 'dv-btn rv-upload-remove', 'aria-label': say(words, 'upRemove', { name: f.name }), text: '\u00d7', on: { click: () => field.remove(f.seq) } }));
    return el(doc, 'li', { class: 'rv-upload-file', 'data-state': f.state, 'data-file': f.name }, kids);
  };

  const redraw = () => {
    list.textContent = '';
    field.files.forEach((f) => list.appendChild(fileNode(f)));
    notes.textContent = '';
    field.notes.forEach((n) => notes.appendChild(el(doc, 'p', { text: n })));
    attr(doc, notes, 'hidden', field.notes.length ? null : true);
    attr(doc, root, 'aria-busy', field.busy() ? 'true' : null);
    attr(doc, root, 'data-held', String(field.held()));
  };
  redraw();
  return { root, redraw, choose, dispose() { field.files.slice().forEach((f) => field.remove(f.seq, true)); root.remove(); } };
}
