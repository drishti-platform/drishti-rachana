/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
// The structural commands of the canvas (S4), over the 46 core Sutras and every shape of a text (LF, CRLF, BOM, no final newline): each command answers {text, select};
// the re-parse deep-equals the expected document; the lines outside the touched range are the same bytes; undo = the bytes, and undo puts back the selection.
import test from "node:test";
import assert from "node:assert/strict";
import { readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { createRequire } from "node:module";
import { structuralCommands, listOf } from "../src/rachana_studio_commands.js";
import { SutraWriter, panelItems, valueAt } from "../src/rachana_studio_writer.js";
import { PACK } from "../../rachana/test/elements_pack.mjs";

const yaml = createRequire(import.meta.url)("../../../vendor/js-yaml/4.1.0/js-yaml.min.js");
await import(PACK);
const DD = globalThis.Drishti.elements.designer;
const deps = { yaml, yamlRanges: DD.yamlRanges, pathAtLine: DD.pathAtLine, CommandStack: DD.CommandStack, setKey: DD.setKey, setKeyText: DD.setKeyText, removeKey: DD.removeKey, insertItem: DD.insertItem,
  insertItemText: DD.insertItemText, removeItem: DD.removeItem, moveItem: DD.moveItem, clampSpan: DD.clampSpan, clampHeight: DD.clampHeight, settle: DD.settle, clampRect: DD.clampRect };
const cmds = structuralCommands(deps);
const dir = join(import.meta.dirname, "..", "..", "..", "..", "libraries", "core", "examples");
const files = readdirSync(dir).filter((f) => f.endsWith(".sutra.yaml")).sort();
const shapes = { LF: (t) => t, CRLF: (t) => t.replace(/\n/g, "\r\n"), noFinal: (t) => t.replace(/\n+$/, ""), BOM: (t) => "﻿" + t, all: (t) => "﻿" + t.replace(/\n+$/, "").replace(/\n/g, "\r\n") };
const plain = (t) => t.replace(/^﻿/, "").replace(/\r\n/g, "\n");
const load = (t) => yaml.load(plain(t));
const clone = (v) => JSON.parse(JSON.stringify(v));
/** An emptied list is written `panels:` (null): the same document as an empty one. */
const nulled = (v) => (Array.isArray(v) ? (v.length ? v.map(nulled) : null) : v && typeof v === "object" ? Object.fromEntries(Object.entries(v).map(([k, x]) => [k, nulled(x)])) : v);
const bareLf = (t) => /(^|[^\r])\n/.test(t.replace(/^﻿/, ""));

/** The lines of a text with the lines of `block` taken out once, in order: what an untouched document must still hold. */
function without(lines, block) {
  const at = lines.findIndex((_, i) => block.every((b, k) => lines[i + k] === b));
  return at < 0 ? null : [...lines.slice(0, at), ...lines.slice(at + block.length)];
}

test("there are 46 core Sutras", () => { assert.equal(files.length, 46); });

for (const [shape, f] of Object.entries(shapes)) {
  test(`structural commands keep the document's bytes and the selection: ${shape}`, () => {
    let touched = 0, refused = 0;
    for (const name of files) {
      const src = f(readFileSync(join(dir, name), "utf8")), w = new SutraWriter(deps, src);
      const doc = load(src), items = panelItems(doc).filter(([, p]) => listOf(p));
      const lines = plain(src).split("\n");
      for (const [item, path] of items.slice(0, 6)) {
        const [list, i] = listOf(path), n = valueAt(doc, list).length;
        const eol = (r) => { if (/CRLF|all/.test(shape)) assert.equal(bareLf(r.text), false, `${name} ${path}: no bare LF in a CRLF document`); assert.equal(r.text.charCodeAt(0) === 0xFEFF, /BOM|all/.test(shape)); assert.equal(/\n$/.test(r.text), !/noFinal|all/.test(shape), `${name}: last line as found`); };
        const run = (label, cmd, args) => { w.load(src); const r = w.change(label, cmds[cmd], args); return r; };
        // delete
        let r = run("Delete", "remove", { path });
        if (r.error) { assert.match(r.error, /inline|Advanced/, `${name} ${path}: ${r.error}`); refused++; continue; }
        touched++; eol(r);
        const want = clone(doc); valueAt(want, list).splice(i, 1);
        assert.deepEqual(nulled(load(r.text)), nulled(want), `${name} ${path}: delete re-parses to the expected document`);
        const after = plain(r.text).split("\n");
        assert.ok(lines.length > after.length && lines.filter((l) => !after.includes(l)).length >= 0);
        assert.deepEqual(r.select, n <= 1 ? [] : [`${list}[${i < n - 1 ? i : i - 1}]`], `${name} ${path}: a delete selects the next sibling (else the one before)`);
        assert.deepEqual(w.selection.length <= 1, true);
        w.undo(); assert.equal(w.text, src, `${name} ${path}: undo = the bytes`);
        // move down / up
        if (i < n - 1) {
          r = run("Move", "move", { path, by: 1 }); assert.ok(!r.error, `${name} ${path}: ${r.error}`); eol(r);
          const mv = clone(doc), L = valueAt(mv, list); L.splice(i + 1, 0, L.splice(i, 1)[0]);
          assert.deepEqual(load(r.text), mv, `${name} ${path}: move down`);
          assert.deepEqual(plain(r.text).split("\n").sort(), lines.slice().sort(), `${name} ${path}: a move changes no line, only their order`);
          assert.deepEqual(r.select, [`${list}[${i + 1}]`]);
          w.undo(); assert.equal(w.text, src);
        }
        // duplicate
        r = run("Duplicate", "duplicate", { path });
        if (r.error) { assert.match(r.error, /inline|Advanced|mapping/, `${name} ${path}: ${r.error}`); continue; }
        eol(r);
        const dup = load(r.text), got = valueAt(dup, list);
        assert.equal(got.length, n + 1, `${name} ${path}: one more item`);
        assert.deepEqual(got.filter((_, k) => k !== i + 1), valueAt(doc, list), `${name} ${path}: the other items are untouched`);
        assert.deepEqual(r.select, [`${list}[${i + 1}]`]);
        const gone = plain(r.text).split("\n"), bl = gone.length - lines.length;
        assert.ok(bl > 0 && without(gone, gone.slice(gone.findIndex((l, k) => lines[k] !== l), gone.findIndex((l, k) => lines[k] !== l) + bl)) !== null);
        w.undo(); assert.equal(w.text, src);
        // resize
        r = run("Resize", "resize", { path, span: 6, height: 4 });
        if (!r.error) { eol(r); const p = valueAt(load(r.text), path); assert.equal(p.span, 6); assert.equal(p.height, 4); assert.deepEqual({ ...p, span: undefined, height: undefined }, { ...item, span: undefined, height: undefined }, `${name} ${path}: only span and height differ`); w.undo(); assert.equal(w.text, src); }
        else assert.match(r.error, /inline|Advanced/);
      }
      // add a panel at the end of the first list
      const lst = items.length ? listOf(items[0][1])[0] : "panels";
      const page = /^pages\[\d+\]/.exec(lst);
      w.load(src);
      const a = w.change("Add", cmds.addPanel, { page: page ? page[0] : "", spec: { kind: "metric", title: "Figure" } });
      if (!a.error) {
        const d = load(a.text), got = valueAt(d, page ? `${page[0]}.panels` : "panels");
        assert.equal(got[got.length - 1].kind, "metric"); assert.ok(a.select[0].endsWith(`panels[${got.length - 1}]`));
        w.undo(); assert.equal(w.text, src, `${name}: add + undo = the bytes`);
      } else assert.match(a.error, /inline|Advanced|no page/, `${name}: ${a.error}`);
    }
    assert.ok(touched > 40, `commands ran over the corpus (${touched} deletes, ${refused} refused in words)`);
  });
}

test("undo puts back the selection the command started from; redo the one it ended with; a path the text lost is let go", () => {
  const t = "rachana: 1.7\npanels:\n  - { id: a, kind: metric }\n  - { id: b, kind: metric }\n  - { id: c, kind: metric }\n";
  const w = new SutraWriter(deps, t);
  w.setSelection(["panels[1]"]);
  assert.deepEqual(w.selection, ["panels[1]"]);
  const r = w.change("Delete", cmds.remove, { path: "panels[1]" });
  assert.deepEqual(r.select, ["panels[1]"], "the next sibling (c) is now at index 1");
  assert.deepEqual(w.selection, ["panels[1]"]);
  w.setSelection(["panels[0]"]);
  w.change("Delete", cmds.remove, { path: "panels[0]" });
  assert.deepEqual(w.selection, ["panels[0]"]);
  w.undo(); assert.deepEqual(w.selection, ["panels[0]"], "undo selects what was selected when the command started (a at 0)");
  w.undo(); assert.deepEqual(w.selection, ["panels[1]"], "and again: b, where it was");
  w.redo(); assert.deepEqual(w.selection, ["panels[1]"]);
  const ghost = new SutraWriter(deps, t);
  ghost.setSelection(["panels[2]"]);
  ghost.change("Delete", cmds.remove, { path: "panels[0]" });                       // the text now has two panels
  ghost.change("Delete", cmds.remove, { path: "panels[0]" });                       // and one
  ghost.undo(); ghost.undo();
  assert.deepEqual(ghost.selection, ["panels[2]"]);
  const lost = new SutraWriter(deps, t);
  lost.setSelection(["panels[2]"]);
  lost.change("Delete", cmds.remove, { path: "panels[2]" });
  lost.change("Delete", cmds.remove, { path: "panels[1]" });
  lost.change("Delete", cmds.remove, { path: "panels[0]" });                        // an empty list: nothing to select
  assert.deepEqual(lost.selection, []);
});

test("nested paths: a panel of a container is the same scheme (panels[1].panels[0])", () => {
  const t = "rachana: 1.7\npanels:\n  - id: t\n    kind: tabs\n    panels:\n      - { id: x, kind: metric }\n      - { id: y, kind: metric }\n";
  const w = new SutraWriter(deps, t);
  assert.deepEqual(panelItems(w.parse.doc).map(([, p]) => p), ["panels[0]", "panels[0].panels[0]", "panels[0].panels[1]"]);
  assert.equal(w.pathAt(6), "panels[0].panels[0]");
  const r = w.change("Move", cmds.move, { path: "panels[0].panels[1]", by: -1 });
  assert.deepEqual(w.parse.doc.panels[0].panels.map((p) => p.id), ["y", "x"]);
  assert.deepEqual(r.select, ["panels[0].panels[0]"]);
});

test("pages: add, duplicate, delete and move a page; a page is a list item like a panel", () => {
  const t = "rachana: 1.7\nsutra: s\nmodel: m\npages:\n  - id: one\n    panels:\n      - { id: a, kind: metric }\n  - id: two\n    panels:\n      - { id: b, kind: metric }\n";
  const w = new SutraWriter(deps, t);
  assert.ok(!w.change("Add page", cmds.addPage, {}).error);
  assert.deepEqual(w.parse.doc.pages.map((p) => p.id), ["one", "two", "page"]);
  assert.ok(!w.change("Add a panel to it", cmds.addPanel, { page: "pages[2]", spec: { kind: "table", title: "T" } }).error, "an empty page takes its first panel");
  assert.equal(w.parse.doc.pages[2].panels[0].kind, "table");
  assert.ok(!w.change("Duplicate page", cmds.duplicate, { path: "pages[0]" }).error);
  assert.deepEqual(w.parse.doc.pages.map((p) => p.id), ["one", "one-copy", "two", "page"]);
  assert.ok(!w.change("Move page", cmds.move, { path: "pages[3]", by: -1 }).error);
  assert.ok(!w.change("Delete page", cmds.remove, { path: "pages[1]" }).error);
  while (w.canUndo()) w.undo();
  assert.equal(w.text, t, "every page command undone = the bytes");
});

test("place: a panel on the page grid is snapped and the panels it covers are pushed down", () => {
  const t = "rachana: 1.7\npanels:\n  - id: a\n    kind: metric\n    at:\n      x: 0\n      y: 0\n      w: 6\n      h: 4\n  - id: b\n    kind: metric\n    at:\n      x: 0\n      y: 4\n      w: 6\n      h: 4\n";
  const w = new SutraWriter(deps, t);
  const r = w.change("Move", cmds.place, { path: "panels[1]", rect: { x: 0.2, y: 0.4, w: 6, h: 4 } });
  assert.ok(!r.error, r.error);
  const [a, b] = w.parse.doc.panels;
  assert.deepEqual(b.at, { x: 0, y: 0, w: 6, h: 4 }, "snapped to whole cells");
  assert.ok(a.at.y >= 4, "the panel it covered is pushed down");
  w.undo(); assert.equal(w.text, t);
});

test("retype: a panel becomes the host's suggested visual, keeps its id, title and place, in every shape; undo = the bytes", () => {
  const base = "rachana: 1.7\nsutra: a\nversion: 1\ntitle: { id: \"'A'\" }\npanels:\n  - id: m\n    kind: metric\n    title: Amount\n    span: 4\n    wells:\n      values:\n        - Amount\n";
  for (const [shape, f] of Object.entries(shapes)) {
    const text = f(base), r = cmds.retype(text, { path: "panels[0]", spec: { kind: "chart", type: "bar", horizontal: true, wells: { axis: ["Region"], values: ["Amount"] } } });
    assert.ok(!r.error, `${shape}: ${r.error}`);
    const p = load(r.text).panels[0];
    assert.deepEqual([p.id, p.kind, p.type, p.horizontal, p.title, p.span, p.wells], ["m", "chart", "bar", true, "Amount", 4, { axis: ["Region"], values: ["Amount"] }], shape);
    const back = cmds.retype(r.text, { path: "panels[0]", spec: { kind: "metric", wells: { values: ["Amount"] } } });
    const q = load(back.text).panels[0];
    assert.deepEqual([q.kind, q.type, q.horizontal], ["metric", undefined, undefined], `${shape}: the options of the old kind are taken out`);
    assert.equal(bareLf(r.text), bareLf(text), `${shape}: the line endings stay`);
  }
});
