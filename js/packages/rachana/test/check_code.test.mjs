// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
// check_code (level 1.12, 2.20.5) as the tools bundle exports it, `checkCode`: the same code a Drishti server runs on the JVM, so the
// answers here equal the JVM's (CheckCodeTest). The curve panel passes with its hash; a hostile bundle is refused with its places.
import test from "node:test";
import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { existsSync, readFileSync } from "node:fs";
import { join, dirname } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const bundle = join(here, "..", "dist", "rachana.tools.js");
const root = join(here, "..", "..", "..", "..");
const skip = existsSync(bundle) ? false : "build the tools bundle first (python3 tools/js/build_js.py)";

const DECLARATION = {
  id: "curve-editor", kind: "code", bundle: "sha256:" + "0".repeat(64), why: "drag points on a curve; no element offers it",
  alt: "Curve editor (stopped): the curve is shown as a table below", reads: { curve: "curve", limits: "limits" },
  state: { in: ["asof"], out: ["picked"] }, emits: { "point-moved": { tenor: "text", value: "number" } },
  actions: ["curve.propose"], on: { "point-moved": [{ set: { state: "picked", to: "event.tenor" } }] },
};

let tools;
async function check(script, declaration = DECLARATION) {
  tools ??= await import(bundle);
  tools.init("core", "[]");
  return JSON.parse(tools.checkCode(JSON.stringify({ script, declaration })));
}

test("the curve panel passes, named by the SHA-256 of its UTF-8 bytes", { skip }, async () => {
  const script = readFileSync(join(root, "java/rachana-core/src/test/resources/code/curve-worker.js"), "utf8");
  const out = await check(script);
  assert.deepEqual(out.problems, []);
  assert.equal(out.ok, true);
  assert.equal(out.hash, "sha256:" + createHash("sha256").update(script, "utf8").digest("hex"));
  assert.equal(out.facts.interactive, true);
  assert.ok(out.facts.inputEvents.includes("pointerdown"));
  assert.match(out.declaration, /^sha256:[0-9a-f]{64}$/);
});

test("a hostile bundle is refused, each problem with its code, line and column", { skip }, async () => {
  const out = await check('(function () {\n  drishti.read("positions");\n  fetch("https://example.org/");\n  postMessage({});\n})();\n');
  assert.equal(out.ok, false);
  assert.deepEqual(out.problems.map((p) => [p.code, p.line, p.column]), [["RCH-2193", 2, 16], ["RCH-2191", 3, 3], ["RCH-2192", 4, 3]]);
});

test("a request without its declaration is an error, not a pass", { skip }, async () => {
  tools ??= await import(bundle);
  const out = JSON.parse(tools.checkCode(JSON.stringify({ script: "0;" })));
  assert.ok(out.error);
});
