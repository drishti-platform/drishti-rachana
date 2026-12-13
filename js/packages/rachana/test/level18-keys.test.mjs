// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Language level 1.8, the keys of a map (drill), a box (outliers, count) and a live chart (bucket) (SPEC 2.16.2 to 2.16.5) through the tools bundle,
// so the JavaScript runtime gives the JVM's answers, and ViewModel contract 1.8 is stamped and cut the same way.
// Run: node --test js/packages/rachana/test/   (the bundle: the reactor, or python3 tools/js/build_js.py)
import test from "node:test";
import assert from "node:assert/strict";
import { existsSync, readFileSync } from "node:fs";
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
    tools.init("core,drishti", JSON.stringify([readFileSync(join(root, "spec", "1", "formats.yaml"), "utf8")]));
  }
  return JSON.parse(tools[fn](JSON.stringify(req)));
}
const record = { groups: [{ group: "a", min: 1, q1: 2, median: 3, q3: 4, max: 5, beyond: [9, 11], n: 40 }], iso3: "AUS" };
const view = async (sutra, painter) => {
  const given = { record };
  if (painter) given.painter = painter;
  const out = await call("view", { sutra, since: "1.8", given });
  assert.ok(out.viewModel, JSON.stringify(out).slice(0, 300));
  return out.viewModel;
};
const check = async (sutra) => call("check", { sutra, file: "case.sutra.yaml", since: "1.8" });
const doc = (level, panel) => `rachana: ${level}\nsutra: keys\nversion: 1\nmatch: { kind: record }\npanels:\n  - ${panel}\n`;
const box = "{ id: b, kind: chart, type: box, rows: $.groups, x: group, y: [ min, q1, median, q3, max ], outliers: beyond, count: n }";
const map = "{ id: m, kind: map, highlight: $.iso3, drill: true }";

test("a box's outliers and count name fields; the view is contract 1.8 (SPEC 2.16.3)", { skip }, async () => {
  const vm = await view(doc("1.8", box));
  assert.equal(vm.panels[0].data.outliers, "beyond");
  assert.equal(vm.panels[0].data.count, "n");
  assert.equal(vm.contract, "1.8");
  const old = await view(doc("1.8", box), "1.7");
  assert.equal(old.panels[0].data.outliers, undefined);
  assert.equal(old.panels[0].data.count, undefined);
  assert.notEqual(old.contract, "1.8");
});

test("a map's drill is written only when true; a painter of 1.7 gets the map without it (SPEC 2.16.2)", { skip }, async () => {
  assert.equal((await view(doc("1.8", map))).panels[0].data.drill, true);
  assert.equal((await view(doc("1.8", map.replace("true", "false")))).panels[0].data.drill, undefined);
  assert.equal((await view(doc("1.8", map), "1.7")).panels[0].data.drill, undefined);
});

test("the words below 1.8 are RCH-2008, a wrong shape RCH-2029, a wrong place RCH-2023", { skip }, async () => {
  assert.equal((await check(doc("1.7", box))).problems[0].code, "RCH-2008");
  assert.equal((await check(doc("1.7", map))).problems[0].code, "RCH-2008");
  assert.equal((await check(doc("1.8", map.replace("true", "zoom")))).problems[0].code, "RCH-2029");
  assert.equal((await check(doc("1.8", map.replace("highlight: $.iso3", "region: $.iso3")))).problems[0].code, "RCH-2023");
  assert.equal((await check(doc("1.8", box.replace("type: box", "type: bar").replace("y: [ min, q1, median, q3, max ]", "y: median")))).problems[0].code, "RCH-2023");
});
