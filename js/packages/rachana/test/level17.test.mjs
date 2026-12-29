// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Language level 1.7 (SPEC 2.15: linked brushing `interact`, the page clock `as-of`; ViewModel contract 1.7) through the tools bundle, so the
// JavaScript runtime gives the JVM's answers; and the rule that the level only adds names: every shipped example that uses no library reads the
// same at 1.7 as at 1.6 (the library fragments' goldens are held by tools/libraries/build.py and LibrariesCheckTest, which compile each example at
// the newest level and compare it with its golden ViewModel).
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
  const out = await call("view", { sutra, since: "1.7", given: { record: {} } });
  assert.ok(out.viewModel, JSON.stringify(out).slice(0, 300));
  return out.viewModel;
};
const check = async (sutra) => call("check", { sutra, file: "case.sutra.yaml", since: "1.7" });

const HEAD = "rachana: 1.7\nsutra: desk-board\nversion: 1\ndata:\n  trades: { rows: [ { id: T-1, desk: Rates, qty: 5 } ], as-of: follow }\n";
const GRID = "  - { id: trades, kind: grid, rows: $.trades, columns: [ { label: Trade, bind: \"@.id\" }, { label: Desk, bind: \"@.desk\" } ]";

test("the page word and a panel's mapping reach the view as one mapping per panel; the clock reaches the panels that read the entry", { skip }, async () => {
  const vm = await view(HEAD + "interact: filter\npanels:\n" + GRID + " }\n  - { id: by-desk, kind: chart, type: bar, rows: $.trades, x: desk, y: qty, interact: { brush: pick, by: [desk], group: risk, as: highlight } }\n  - { id: muted, kind: grid, rows: $.trades, interact: none }\n");
  const byId = Object.fromEntries(vm.panels.map((p) => [p.id, p]));
  assert.deepEqual(byId.trades.interact, { as: "filter" });
  assert.deepEqual(byId["by-desk"].interact, { as: "highlight", brush: "pick", by: ["desk"], group: "risk" });
  assert.deepEqual(byId.muted.interact, { as: "none" });
  assert.equal(byId.trades.asOf, "follow");
  assert.equal(byId.trades.entry, "trades");                                       // contract 1.7: the base entry of the panel's rows
  assert.equal(byId["by-desk"].entry, "trades");
  assert.equal(vm.contract, "1.7");
});

test("to is the per-pair form of the mapping; a mapping needs a page that links (GL1)", { skip }, async () => {
  const vm = await view(HEAD + "interact: filter\npanels:\n" + GRID + " }\n  - { id: by-desk, kind: chart, type: bar, rows: $.trades, x: desk, y: qty, interact: { brush: pick, by: [desk], to: { trades: highlight } } }\n");
  assert.deepEqual(vm.panels[1].interact, { as: "filter", brush: "pick", by: ["desk"], to: { trades: "highlight" } });
  const unlinked = await check(HEAD + "panels:\n" + GRID + ", interact: { brush: pick } }\n");
  assert.equal(unlinked.ok, false);
  assert.equal(unlinked.problems[0].code, "RCH-2012");
  assert.match(unlinked.problems[0].message, /write interact: filter/);
  const none = await view(HEAD + "panels:\n" + GRID + ", interact: none }\n");
  assert.equal(none.panels[0].interact, undefined);                                // none on a page that links nothing writes nothing
  const nowhere = await check(HEAD + "interact: filter\npanels:\n" + GRID + ", interact: { to: { nowhere: none } } }\n");
  assert.equal(nowhere.problems[0].code, "RCH-2304");
});

test("by is checked against the declared fields and the written rows, never against the panel's columns (GL1)", { skip }, async () => {
  const ok = await check(HEAD.replace("rows: [ { id: T-1, desk: Rates, qty: 5 } ], as-of: follow", "table: trades") + "interact: filter\npanels:\n" + GRID + ", interact: { by: [anything] } }\n");
  assert.equal(ok.ok, true, JSON.stringify(ok.problems));                       // a host table: the host's rows
  const cols = await check("rachana: 1.7\nsutra: desk-board\nversion: 1\ninteract: filter\npanels:\n  - { id: g, kind: grid, rows: $.items, columns: [ { label: Id, bind: \"@.id\" } ], interact: { by: [desk] } }\n");
  assert.equal(cols.ok, true, JSON.stringify(cols.problems));
});

test("a Sutra that writes none of the names has the view of level 1.6, and the stamp it had", { skip }, async () => {
  const plain = "sutra: desk-board\nversion: 1\ndata:\n  trades: { rows: [ { id: T-1, desk: Rates } ] }\npanels:\n" + GRID + " }\n";
  const a = await view("rachana: 1.7\n" + plain);
  const b = await view("rachana: 1.6\n" + plain);
  assert.deepEqual(a, b);
  assert.notEqual(a.contract, "1.7");
  assert.equal(a.panels[0].interact, undefined);
});

test("the keys below level 1.7 and the words that are wrong are refused in words", { skip }, async () => {
  const at16 = await check(HEAD.replace("rachana: 1.7", "rachana: 1.6") + "panels:\n" + GRID + ", interact: none }\n");
  assert.deepEqual(at16.problems.map((p) => p.code), ["RCH-2008", "RCH-2008"]);          // the entry's as-of and the panel's interact
  const bad = await check(HEAD + "panels:\n" + GRID + ", interact: { brush: lasso } }\n");
  assert.equal(bad.ok, false);
  assert.match(bad.problems[0].message, /brush of panel 'trades' is pick or x, not 'lasso'/);
  const lacks = await check(HEAD.replace(", as-of: follow", ", fields: { id: { type: string }, desk: { type: string } }") + "panels:\n" + GRID + ", interact: { brush: pick, by: [region] } }\n");
  assert.equal(lacks.problems[0].code, "RCH-2029");
  assert.match(lacks.problems[0].message, /names 'region', which the panel's rows do not have/);
});

function walk(d, out = []) {
  if (!existsSync(d)) return out;
  for (const n of readdirSync(d)) { const p = join(d, n); statSync(p).isDirectory() ? walk(p, out) : p.endsWith(".sutra.yaml") && out.push(p); }
  return out;
}

test("every shipped example that uses no library reads the same at 1.7 as at 1.6", { skip }, async () => {
  const files = [...walk(join(root, "examples")), ...readdirSync(join(root, "libraries")).flatMap((l) => walk(join(root, "libraries", l, "examples")))];
  let compared = 0;
  const differ = [];
  for (const f of files) {
    const text = readFileSync(f, "utf8");
    if (/^libraries:/m.test(text) || /\buse:/.test(text) || !/^rachana: 1\.[789]$/m.test(text)) continue;     // a fragment's level is its library's
    const now = await view(text.replace(/^rachana: 1\.[789]$/m, "rachana: 1.7"));     // the examples are written at the newest level: read at 1.7 and at 1.6
    let before;
    try { before = await view(text.replace(/^rachana: 1\.[789]$/m, "rachana: 1.6")); } catch { continue; }     // one that uses a word of 1.7, 1.8 or 1.9 has no 1.6 reading
    if (JSON.stringify(now) !== JSON.stringify(before)) differ.push(f);
    compared++;
  }
  assert.deepEqual(differ, []);
  assert.ok(compared >= 3, `only ${compared} examples were compared`);
});
