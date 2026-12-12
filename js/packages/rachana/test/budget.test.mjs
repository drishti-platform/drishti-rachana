// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// RCH-011 counted budgets (SPEC 4.12): an evaluation given a `budget` answers `used` with the four names, and a lowered bound is the number
// in the error, through the bundle exactly as through the JVM.
// Run: node --test js/packages/rachana/test/   (the bundle: the reactor, or python3 tools/js/build_js.py)
import test from "node:test";
import assert from "node:assert/strict";
import { existsSync, readFileSync } from "node:fs";
import { join, dirname } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const root = join(here, "..", "..", "..", "..");
const bundle = join(root, "js", "packages", "rachana", "dist", "rachana.runtime.js");
const skip = existsSync(bundle) ? false : "build the runtime bundle first (python3 tools/js/build_js.py)";

let rt;
async function evaluate(req) {
  if (!rt) {
    rt = await import(bundle);
    rt.init("core", JSON.stringify([readFileSync(join(root, "spec", "1", "formats.yaml"), "utf8")]));
  }
  return JSON.parse(rt.evaluate(JSON.stringify(req)));
}
const given = { record: { a: 2, xs: [1, 2, 3], name: "abc" } };

test("an evaluation given a budget answers used, with the four names", { skip }, async () => {
  const out = await evaluate({ expr: "upper($.name)", given, budget: {} });
  assert.deepEqual(out.used, { steps: 3, cells: 0, text: 3, depth: 0 });
  assert.equal(out.value, "ABC");
});

test("a lowered bound is the number in the message, and RCH-2103 is never an empty value", { skip }, async () => {
  const over = await evaluate({ expr: "iferror(sum($.xs), 0)", given, budget: { steps: 5 } });
  assert.equal(over.error.code, "RCH-2103");
  assert.match(over.error.message, /used more than 5 steps/);
  const cells = await evaluate({ expr: "[1, 2, 3]", given, budget: { cells: 2 } });
  assert.match(cells.error.message, /made more than 2 cells/);
});

test("a bound above the default is refused", { skip }, async () => {
  const out = await evaluate({ expr: "1", given, budget: { steps: 2000000 } });
  assert.ok(out.error, JSON.stringify(out));
});
