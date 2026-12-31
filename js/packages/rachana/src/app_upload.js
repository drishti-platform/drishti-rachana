// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// A file field with an upload door (SPEC 2.21.4; ViewModel contract 1.13: FormField.upload {action, multiple} and the field's accept). The
// file list is Drishti Elements' UploadList (drishti-inputs-more, Elements 5.3): it draws the zone, the cards, each file's progress, the
// server's check words and Remove, and it holds no rule of the page. This file is the glue: each file the list raises `send` for goes to the
// host (host.upload), which sends the bytes to the server's door for that contract; the server's typed reply goes back to the list
// (setReply), or its refusal (setRefused). The field's value is the four facts of each accepted reply {handle, name, bytes, mediaType} (a
// list when `multiple` is above 1): the form reads <field>.name, .bytes and .mediaType, and the server trusts only the handle. Whatever else
// a reply carries (a content hash, check lines) never reaches the page's values.

const isObj = (v) => v !== null && typeof v === 'object' && !Array.isArray(v);
const text = (v) => (v == null ? '' : String(v));

/** The Elements library that holds the file list. */
export const UPLOAD_LIBRARY = 'drishti-inputs-more';
/** The most entries of an `accept` list (SPEC 2.21.4, the contract's 1..16). */
export const ACCEPT_MAX = 16;
/** The most files a contract lets one field hold (`max-files` 1..64): the painter's own ceiling whatever a view says. */
export const FILES_MAX = 64;
/** The facts of a reply a send carries (the form's rules and `event.<field>` read them; the server trusts only the handle). */
export const VALUE_FACTS = Object.freeze(['handle', 'name', 'bytes', 'mediaType']);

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

/** One reply as a send carries it (pure): the handle and the three facts; null without a handle. */
export function valueOf(reply) {
  if (!isObj(reply) || typeof reply.handle !== 'string' || !reply.handle) return null;
  const bytes = typeof reply.bytes === 'number' && Number.isFinite(reply.bytes) && reply.bytes >= 0 ? reply.bytes : null;
  return { handle: reply.handle, name: text(reply.name), bytes, mediaType: text(reply.mediaType) };
}

/** A field's value from the list's accepted replies (pure): a list when the field holds more than one file, else the one reply or null. */
export function uploadValue(spec, replies) {
  const vs = (Array.isArray(replies) ? replies : []).map(valueOf).filter(Boolean).slice(0, spec.multiple);
  return spec.multiple > 1 ? vs : vs[0] || null;
}

/**
 * Mounts Elements' UploadList for one upload field and wires it to the host. Answers {list, value(), busy(), problems(), dispose()}.
 * @param {Object} lib the loaded drishti-inputs-more library (its UploadList)
 * @param {Element} at where the list is drawn
 * @param {Object} spec the field's facts (uploadOf)
 * @param {{upload: Function|null, panel: string, words?: Object}} o upload: the host's upload hook
 */
export function mountUpload(lib, at, spec, o) {
  if (!lib || typeof lib.UploadList !== 'function') throw new Error('the Elements file list is not loaded');
  const opts = o || {}, words = opts.words || {};
  const list = new lib.UploadList(at, { accept: spec.accept, multiple: spec.multiple, label: spec.label, disabled: typeof opts.upload !== 'function' });
  const flights = new Map();                                    // card id -> AbortController of a file still going up
  let gone = false;
  list.on('send', async (d) => {
    const id = text(d && d.id), file = d && d.file;
    if (typeof opts.upload !== 'function') { list.setRefused(id, text(words.upNoHost) || 'This page cannot send files'); return; }
    const stop = typeof AbortController === 'function' ? new AbortController() : null;
    flights.set(id, stop);
    let reply;
    try {
      reply = await opts.upload({ action: spec.action, panel: text(opts.panel), field: spec.id, file,
        progress: (loaded, total) => { if (!gone) list.setProgress(id, loaded, total); }, signal: stop ? stop.signal : undefined });
    } catch (x) { reply = { refused: true, words: text(x && x.message || x) }; }
    flights.delete(id);
    if (gone) return;
    if (!isObj(reply) || reply.refused || !valueOf(reply)) list.setRefused(id, text(isObj(reply) && reply.words), isObj(reply) ? reply.checks : undefined);
    else list.setReply(id, reply);
  });
  list.on('remove', (d) => { const id = text(d && d.id), s = flights.get(id); if (s) s.abort(); flights.delete(id); });
  return {
    list,
    /** the field's value as a send carries it */
    value() { return uploadValue(spec, list.getValue()); },
    /** whether a file is still going up */
    busy() { return !!list.busy; },
    /** why a send is held now: a file still travelling, a required field without a file */
    problems() {
      if (list.busy) return [{ field: spec.id, message: text(words.upBusy) || 'A file is still being sent' }];
      if (spec.required && !list.getValue().length) return [{ field: spec.id, message: (text(words.upNeeded) || '{label} is needed').replace('{label}', spec.label) }];
      return [];
    },
    dispose() { gone = true; flights.forEach((s) => s && s.abort()); flights.clear(); if (typeof list.destroy === 'function') list.destroy(); }
  };
}
