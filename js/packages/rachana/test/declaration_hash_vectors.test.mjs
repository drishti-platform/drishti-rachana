// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
// ONE declaration hash (SPEC 2.20.6), pinned by the vectors the JVM test reads too (DeclarationHashVectorsTest): here the canonical JSON of
// FORMAT 8 is written independently (keys by code point, the same escapes) and its SHA-256 must be the vector's hash; the tools bundle's
// check_code must answer the same hash for the declaration as sent (skipped until the bundle is built with `declaration` in its report).
import test from "node:test";
import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { existsSync, readFileSync } from "node:fs";
import { join, dirname } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const root = join(here, "..", "..", "..", "..");
const { vectors } = JSON.parse(readFileSync(join(root, "spec/1/l3-contract/declaration-hash-vectors.json"), "utf8"));
const bundle = join(here, "..", "dist", "rachana.tools.js");

function byCodePoint(a, b) {
  const x = Array.from(a), y = Array.from(b);
  for (let i = 0; i < Math.min(x.length, y.length); i++) {
    const d = x[i].codePointAt(0) - y[i].codePointAt(0);
    if (d) return d;
  }
  return x.length - y.length;
}

function str(s) {
  let out = '"';
  for (let i = 0; i < s.length; i++) {
    const c = s.charCodeAt(i);
    const lone = (c >= 0xd800 && c <= 0xdbff) ? !(i + 1 < s.length && (s.charCodeAt(i + 1) & 0xfc00) === 0xdc00)
      : (c >= 0xdc00 && c <= 0xdfff) && !(i > 0 && (s.charCodeAt(i - 1) & 0xfc00) === 0xd800);
    const esc = { 0x22: '\\"', 0x5c: "\\\\", 0x08: "\\b", 0x09: "\\t", 0x0a: "\\n", 0x0c: "\\f", 0x0d: "\\r" }[c];
    if (esc) out += esc;
    else if (c < 0x20 || c === 0x7f || lone) out += "\\u" + c.toString(16).padStart(4, "0");
    else out += s[i];
  }
  return out + '"';
}

function canonical(v) {
  if (v === null) return "null";
  if (Array.isArray(v)) return "[" + v.map(canonical).join(",") + "]";
  if (typeof v === "object") return "{" + Object.keys(v).sort(byCodePoint).map((k) => str(k) + ":" + canonical(v[k])).join(",") + "}";
  if (typeof v === "number") {
    assert.ok(Number.isInteger(v), "the vectors hold whole numbers only");
    return String(v);
  }
  if (typeof v === "boolean") return v ? "true" : "false";
  return str(String(v));
}

test("the vectors' stored forms hash to their hashes (canonical JSON written here, not by the bundle)", () => {
  assert.ok(vectors.length >= 3);
  for (const v of vectors) {
    assert.equal("sha256:" + createHash("sha256").update(canonical(v.stored), "utf8").digest("hex"), v.hash, v.name);
  }
});

const tools = existsSync(bundle) ? await import(bundle) : null;
const reportsHash = tools && tools.checkCode ? (() => {
  tools.init("core", "[]");
  return "declaration" in JSON.parse(tools.checkCode(JSON.stringify({ script: "0;", declaration: vectors[0].declaration })));
})() : false;

test("check_code in the tools bundle answers the vector's hash for the declaration as sent",
  { skip: reportsHash ? false : "build the tools bundle (python3 tools/js/build_js.py) from this branch first" }, () => {
    for (const v of vectors) {
      const out = JSON.parse(tools.checkCode(JSON.stringify({ script: "drishti.ready();\n", declaration: v.declaration })));
      assert.equal(out.declaration, v.hash, v.name);
      assert.ok("ladder" in out, "the ladder is part of the report");
    }
  });
