/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
// The passage's ops (S6): the composer answers `ops` ([{op, path, key?, at?, from?, to?, value?}], the names of Elements' yaml-write), and Studio applies ALL of
// them as ONE producer of ONE `writer.change`: each op on the result of the one before; an error from any op is the producer's error, so no command is made and the
// text stays as it was. A whole-document `text` is the other answer (an empty document, or "take the passage"): the same command, one replacement.
// This file writes nothing of its own: every byte comes from the yaml-write primitives (`deps`).

export const OP_NAMES = ["setKey", "removeKey", "insertItem", "removeItem", "moveItem"];

/** One op over a text: {text} or {error}. @param {string} text @param {Object} op @param {Object} deps the yaml-write primitives */
export function applyOp(text, op, deps) {
  if (!op || typeof op !== "object" || !OP_NAMES.includes(op.op)) return { error: `the passage sent an operation Studio does not know (${op && op.op})` };
  const path = op.path === undefined ? "" : String(op.path);
  switch (op.op) {
    case "setKey": return deps.setKey(text, path, op.key, op.value);
    case "removeKey": return deps.removeKey(text, path, op.key);
    case "insertItem": return deps.insertItem(text, path, op.at, op.value);
    case "removeItem": return deps.removeItem(text, path, op.at);
    default: return deps.moveItem(text, path, op.from, op.to);
  }
}

/** All the ops, in order; the first error stops it and is the answer. @returns {{text: string}|{error: string}} */
export function applyOps(text, ops, deps) {
  let cur = text;
  for (let i = 0; i < ops.length; i++) {
    const r = applyOp(cur, ops[i], deps);
    if (r.error) return { error: `operation ${i + 1} of ${ops.length} (${ops[i].op} ${ops[i].path || "the document"}): ${r.error}` };
    cur = r.text;
  }
  return { text: cur };
}

/**
 * The producer of "Compose passage": `args` is the answer ({ops} | {text}) and `base` the text it was made for. A text that is no longer `base` is refused in words
 * (the answer would patch bytes that moved).
 */
export function composeProducer(deps) {
  return function composePassage(text, { ops, text: whole, base }) {
    if (base !== undefined && base !== text) return { error: "the document changed since the passage was composed; compose again" };
    if (typeof whole === "string") return { text: whole };
    if (!Array.isArray(ops)) return { error: "the passage answered neither operations nor a text" };
    return applyOps(text, ops, deps);
  };
}

// ---- the digests (the Java side's Canon/PanelHash, so a panel read back from the text is the panel the composer made) ----
const HEX = "0123456789abcdef";
const hex = (buf) => Array.from(new Uint8Array(buf), (b) => HEX[b >> 4] + HEX[b & 15]).join("");

/** SHA-256 of the UTF-8 bytes of a text, lower-case hex (the `textDigest` of a request: the text as held, CRLF and BOM untouched). */
export async function sha256(text, subtle = globalThis.crypto && globalThis.crypto.subtle) {
  if (!subtle) throw new Error("this page cannot compute a digest (no Web Crypto: open Studio from localhost or https)");
  return hex(await subtle.digest("SHA-256", new TextEncoder().encode(text)));
}

const plainNumber = (n) => { if (n === 0) return "0"; const s = String(n); if (!/e/i.test(s)) return s; return Number(n).toLocaleString("en-US", { useGrouping: false, maximumFractionDigits: 20 }); };
/** The canonical JSON of the Java side (keys sorted, numbers plain, no spaces) of a panel body without its `doc`. */
export function canonicalBody(v) {
  if (Array.isArray(v)) return "[" + v.map(canonicalBody).join(",") + "]";
  if (v && typeof v === "object") return "{" + Object.keys(v).sort().map((k) => JSON.stringify(k) + ":" + canonicalBody(v[k])).join(",") + "}";
  if (typeof v === "number") return plainNumber(v);
  if (typeof v === "string") return JSON.stringify(v);
  return String(v);
}
/** `PanelHash.of`: SHA-256 of the canonical JSON of the panel without `doc`. A panel whose hash differs from its `doc.passage.body` was changed on the canvas. */
export async function panelHash(panel, subtle) {
  const copy = { ...panel }; delete copy.doc;
  return sha256(canonicalBody(copy), subtle);
}
