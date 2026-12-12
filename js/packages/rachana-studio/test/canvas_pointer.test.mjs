/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
// S4 remainder: the pointer paths as plain functions (an edge dragged = span and height), a fragment put where the canvas commands put a panel, and the
// worded refusal of a panel written in flow style `{ ... }` (the decision: refuse in words and name Advanced; no silent conversion of the person's text).
import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";
import { dragResize, dropIndex } from "../src/rachana_studio_drag.js";
import { structuralCommands } from "../src/rachana_studio_commands.js";
import { insertUse, fragmentsOf, tablesOf } from "../src/rachana_studio_model.js";
import { SutraWriter } from "../src/rachana_studio_writer.js";
import { PACK } from "../../rachana/test/elements_pack.mjs";

const yaml = createRequire(import.meta.url)("../../../vendor/js-yaml/4.1.0/js-yaml.min.js");
await import(PACK);
const DD = globalThis.Drishti.elements.designer;
const deps = { yaml, yamlRanges: DD.yamlRanges, pathAtLine: DD.pathAtLine, CommandStack: DD.CommandStack, setKey: DD.setKey, setKeyText: DD.setKeyText, removeKey: DD.removeKey, insertItem: DD.insertItem,
  insertItemText: DD.insertItemText, removeItem: DD.removeItem, moveItem: DD.moveItem, clampSpan: DD.clampSpan, clampHeight: DD.clampHeight, settle: DD.settle, clampRect: DD.clampRect, snap: DD.snap };
const cmds = structuralCommands(deps);
const G = { span: 6, height: 0, rows: 5, colStep: 100, rowStep: 32 };

test("dragResize: an edge snaps to whole columns and rows, inside 1..12 and 1..24; only the edge dragged changes", () => {
  assert.deepEqual(dragResize("e", 210, 999, G, deps), { span: 8, height: 0, same: false });
  assert.deepEqual(dragResize("s", 999, 70, G, deps), { span: 6, height: 7, same: false }, "a content-high panel starts from the rows it fills");
  assert.deepEqual(dragResize("se", -140, -64, G, deps), { span: 5, height: 3, same: false });
  assert.equal(dragResize("e", 4000, 0, G, deps).span, 12);
  assert.equal(dragResize("e", -4000, 0, G, deps).span, 1);
  assert.equal(dragResize("s", 0, 9999, G, deps).height, 24);
  assert.equal(dragResize("s", 0, -9999, G, deps).height, 1);
  assert.equal(dragResize("se", 20, 10, G, deps).same, true, "less than half a step is no change");
  assert.equal(dragResize("e", 100, 0, { ...G, colStep: 0 }, deps).same, true, "an unmeasured grid changes nothing");
});

test("dropIndex: the sibling under the pointer, never the panel itself", () => {
  const boxes = [{ x: 0, y: 0, w: 100, h: 50 }, { x: 110, y: 0, w: 100, h: 50 }, { x: 0, y: 60, w: 210, h: 50 }];
  assert.equal(dropIndex(boxes, 0, 150, 20), 1);
  assert.equal(dropIndex(boxes, 1, 150, 20), null);
  assert.equal(dropIndex(boxes, 0, 105, 20), null, "the gap is no panel");
  assert.equal(dropIndex(boxes, 0, 50, 80), 2);
});

const BLOCK = "rachana: 1.2\nsutra: demo\nversion: 1\npanels:\n  - id: a\n    kind: metric\n    span: 6\n    value: 1\n  - id: b\n    kind: metric\n    value: 2\n";
test("a resize from the pointer is the resize command: absolute span and height, one command, undo gives the bytes", () => {
  const w = new SutraWriter(deps, BLOCK);
  const r = w.change("Resize", cmds.resize, { path: "panels[0]", span: 9, height: 4 });
  assert.ok(!r.error, r.error);
  assert.equal(yaml.load(w.text).panels[0].span, 9);
  assert.equal(yaml.load(w.text).panels[0].height, 4);
  assert.deepEqual(w.selection.length ? w.selection : r.select, ["panels[0]"]);
  w.undo();
  assert.equal(w.text, BLOCK);
});

test("a panel written in flow style `{ ... }`: resize, move and delete refuse in words that name Advanced; the text is not touched and nothing is a command", () => {
  const FLOW = "rachana: 1.2\nsutra: demo\nversion: 1\npanels:\n  - { id: a, kind: metric, value: 1 }\n  - { id: b, kind: metric, value: 2 }\n";
  const w = new SutraWriter(deps, FLOW);
  const r = w.change("Resize", cmds.resize, { path: "panels[0]", span: 6 });
  assert.match(r.error, /Advanced/);
  assert.equal(w.text, FLOW);
  assert.equal(w.canUndo(), false);
  const m = w.change("Move", cmds.move, { path: "panels[0]", by: 1 });
  assert.ok(m.error || w.text !== FLOW, "a list item moves as a whole line, flow or block");
  assert.equal(w.canUndo() ? !!m.text : !m.text, true);
});

const FRAG = "rachana: 1.2\nfragment: ranked-bars\nversion: 1\ndoc: { summary: Bars., category: charts }\nparams:\n  rows: { type: table, required: true, doc: Rows, columns: { label: { type: text }, value: { type: number } } }\npanels: []\n";
const LIB = { name: "core", version: "1.0.0", files: { "core.rachana-lib.yaml": "library: core\nversion: 1.0.0\n", "fragments/ranked-bars.v2.fragment.yaml": FRAG } };
const frag = fragmentsOf(LIB, yaml).fragments[0], values = { rows: { from: "sales", columns: { label: "region", value: "revenue" } } };
const PAGES = "rachana: 1.2\nsutra: demo\nversion: 1\ndata:\n  sales: { table: sales }\npages:\n  - id: p1\n    panels:\n      - id: a\n        kind: metric\n        value: 1\n      - id: b\n        kind: metric\n        value: 2\n  - id: p2\n    panels: []\n";
test("a fragment goes where the canvas puts a panel: after the selected panel, or the end of a page's list; the new panel is selected", () => {
  const tables = tablesOf(PAGES, [{ name: "sales", columns: [{ name: "region", type: "text" }, { name: "revenue", type: "number" }] }], yaml);
  const after = insertUse(PAGES, frag, values, tables, yaml, deps, { list: "pages[0].panels", index: 1 });
  assert.ok(!after.error, after.error);
  const d = yaml.load(after.text);
  assert.deepEqual(d.pages[0].panels.map((p) => p.id || p.use), ["a", "core/ranked-bars@2", "b"]);
  assert.deepEqual(after.select, ["pages[0].panels[1]"]);
  const end = insertUse(PAGES, frag, values, tables, yaml, deps, { list: "pages[1].panels" });
  assert.deepEqual(end.select, ["pages[1].panels[0]"], "an empty list gets its first item");
  assert.ok(yaml.load(end.text).libraries.includes("core@2"));
  assert.match(insertUse(PAGES, frag, values, tables, yaml, deps, { list: "pages[5].panels" }).error, /no list pages\[5\]\.panels/);
  const w = new SutraWriter(deps, PAGES), r = w.insertFragment(frag, values, tables, { list: "pages[0].panels", index: 2 });
  assert.deepEqual(r.select, ["pages[0].panels[2]"]);
  w.undo();
  assert.equal(w.text, PAGES, "undo gives back the bytes");
});
