// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Language level 1.8 (SPEC 2.16: a chart figure written { field, fmt }) through the tools bundle, so the JavaScript runtime gives the JVM's answers;
// and the rule that the level only adds a name: every shipped example that uses no library reads the same written at 1.7 as at 1.8.
// Run: node --test js/packages/rachana/test/   (the bundle: the reactor, or python3 tools/js/build_js.py)
import test from "node:test";
import assert from "node:assert/strict";
import { existsSync, readFileSync, readdirSync, statSync } from "node:fs";
import { join, dirname } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const root = join(here, "..", "..", "..", "..");
const bundle = join(root, "js", "packages", "rachana", "dist", "rachana.tools.js");
const skip = existsSync(bundle) ? false : "build the tools bundle first (python3 tools/js/build_js.py)";

let tools;
async function call(fn, req) {
  if (!tools) {
    tools = await import(bundle);
    tools.init("core", JSON.stringify([readFileSync(join(root, "spec", "1", "formats.yaml"), "utf8")]));
  }
  return JSON.parse(tools[fn](JSON.stringify(req)));
}
const view = async (sutra) => {
  const out = await call("view", { sutra, since: "1.8", given: { record: {} } });
  assert.ok(out.viewModel, JSON.stringify(out).slice(0, 300));
  return out.viewModel;
};
const check = async (sutra) => call("check", { sutra, file: "case.sutra.yaml", since: "1.8" });
const walk = (dir) => (existsSync(dir) ? readdirSync(dir).flatMap((n) => { const p = join(dir, n); return statSync(p).isDirectory() ? walk(p) : p.endsWith(".sutra.yaml") ? [p] : []; }) : []);

const sutra = (level, y) => `rachana: ${level}\nsutra: fmt\nversion: 1\ndata:\n  m: { rows: [ { month: a, revenue: 1, margin: 0.5 } ] }\npanels:\n  - { id: c, kind: chart, rows: $.m, x: month, y: ${y}, agg: sum, type: bar, fmt: pct2 }\n`;

test("a figure item carries its own format; a name takes the panel's (SPEC 2.16)", { skip }, async () => {
  const vm = await view(sutra("1.8", "[ { field: revenue, fmt: amount0 }, margin, { field: margin } ]"));
  assert.deepEqual(vm.panels[0].data.y, [
    { field: "revenue", agg: "sum", fmt: "amount0" },
    { field: "margin", agg: "sum", fmt: "pct2" },
    { field: "margin", agg: "sum", fmt: "pct2" },
  ]);
  assert.notEqual(vm.contract, "1.8");                                              // the field is Measure.fmt of contract 1.1: no new contract
});

test("an item below 1.8 is RCH-2008 in words; a wrong item is RCH-2029; names alone read at every level", { skip }, async () => {
  const old = await check(sutra("1.7", "[ { field: revenue, fmt: amount0 } ]"));
  assert.equal(old.ok, false);
  assert.equal(old.problems[0].code, "RCH-2008");
  assert.match(old.problems[0].message, /needs Rachana 1\.8/);
  for (const y of ["[ { field: revenue, colour: red } ]", "[ { fmt: amount0 } ]", "[ { field: revenue, fmt: 3 } ]"]) {
    const bad = await check(sutra("1.8", y));
    assert.equal(bad.ok, false, y);
    assert.equal(bad.problems[0].code, "RCH-2029", y);
  }
  assert.equal((await check(sutra("1.7", "[revenue, margin]"))).ok, true);
});

const combo = (level, secondary, type = "combo") => `rachana: ${level}\nsutra: fmt\nversion: 1\ndata:\n  m: { rows: [ { month: a, revenue: 1, margin: 0.5 } ] }\npanels:\n  - { id: c, kind: chart, rows: $.m, x: month, y: revenue, secondary: ${secondary}, agg: sum, type: ${type}, fmt: amount0 }\n`;

test("a secondary item carries its own format; a name takes the panel's (SPEC 2.16.1a)", { skip }, async () => {
  const vm = await view(combo("1.8", "[ { field: margin, fmt: pct2 }, revenue ]"));
  assert.deepEqual(vm.panels[0].data.secondary, [
    { field: "margin", agg: "sum", fmt: "pct2" },
    { field: "revenue", agg: "sum", fmt: "amount0" },
  ]);
});

test("a secondary item below 1.8 is RCH-2008; a wrong item or more than six is RCH-2029; on a bar chart RCH-2023", { skip }, async () => {
  const old = await check(combo("1.7", "[ { field: margin, fmt: pct2 } ]"));
  assert.equal(old.ok, false);
  assert.equal(old.problems[0].code, "RCH-2008");
  for (const s of ["[ { field: margin, colour: red } ]", "[ { fmt: pct2 } ]", "[ { field: margin, fmt: 3 } ]", "[ a, b, c, d, e, f, { field: g } ]"]) {
    const bad = await check(combo("1.8", s));
    assert.equal(bad.ok, false, s);
    assert.equal(bad.problems[0].code, "RCH-2029", s);
  }
  assert.ok((await check(combo("1.8", "[ { field: margin } ]", "bar"))).problems.some((p) => p.code === "RCH-2023"));
});

test("every shipped example that uses no library reads the same written at 1.7 as at 1.8", { skip }, async () => {
  const files = [...walk(join(root, "examples")), ...readdirSync(join(root, "libraries")).flatMap((l) => walk(join(root, "libraries", l, "examples")))];
  let compared = 0;
  const differ = [];
  for (const f of files) {
    const text = readFileSync(f, "utf8");
    if (/^libraries:/m.test(text) || /\buse:/.test(text) || !/^rachana: 1\.[89]$/m.test(text)) continue;     // a fragment's level is its library's
    const now = await view(text.replace(/^rachana: 1\.[89]$/m, "rachana: 1.8"));     // the examples are written at the newest level: read at 1.8 and at 1.7
    let before;
    try { before = await view(text.replace(/^rachana: 1\.[89]$/m, "rachana: 1.7")); } catch { continue; }     // one that uses a word of 1.8 or 1.9 has no 1.7 reading
    if (JSON.stringify(now) !== JSON.stringify(before)) differ.push(f);
    compared++;
  }
  assert.deepEqual(differ, []);
  assert.ok(compared >= 3, `only ${compared} examples were compared`);
});
