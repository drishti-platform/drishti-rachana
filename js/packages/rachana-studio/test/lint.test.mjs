/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
// The design lint of the Check (C3 row 11): A11Y, LAYOUT and PERF warnings read from the document, in the words of the old designer.
import test from "node:test";
import assert from "node:assert/strict";
import { designLint, contrast, panelsOf } from "../src/rachana_studio_lint.js";

const DOC = {
  theme: { background: "#ffffff" },
  pages: [{ id: "main", panels: [
    { id: "a", kind: "chart", at: { x: 0, y: 0, w: 6, h: 4 } },
    { id: "b", kind: "metric", label: "Revenue", at: { x: 5, y: 2, w: 4, h: 2 } },
    { id: "pic", kind: "image" },
    { id: "note", kind: "markdown", text: "words" },
    { id: "pale", kind: "chart", title: "Pale", format: { colour: "#eeeeee" } }] },
  { id: "two", panels: [{ id: "c", kind: "table", alt: "a table", at: { x: 0, y: 0, w: 6, h: 4 } }] }]
};

test("A11Y: a data panel with no title, label or alt; an image with no alt; a pale colour on the background", () => {
  const w = designLint(DOC).filter((x) => x.code === "A11Y");
  assert.deepEqual(w.map((x) => x.path), ["pages[0].panels[0]", "pages[0].panels[2].alt", "pages[0].panels[4].format.colour"]);
  assert.match(w[0].message, /^the chart has no title and no alt text: a screen reader announces nothing about it$/);
  assert.equal(w[1].message, "an image needs alt text");
  assert.match(w[2].message, /^colour #eeeeee on #ffffff has a contrast ratio of 1\.2; at least 3 is needed for marks and 4\.5 for text$/);
});

test("LAYOUT: two panels of one page that overlap on the placed grid, not panels of two pages", () => {
  const w = designLint(DOC).filter((x) => x.code === "LAYOUT");
  assert.deepEqual(w.map((x) => [x.path, x.message]), [["pages[0].panels[0]", "overlaps 'b' (metric): the keyboard reading order and the picture disagree"]]);
});

test("PERF: a panel the host took over a second to draw", () => {
  const w = designLint(DOC, { a: 1500, b: 900 }).filter((x) => x.code === "PERF");
  assert.deepEqual(w.map((x) => x.message), ["a took 1500 ms: a visual over one second is worth a rollup or a filter"]);
});

test("the contrast ratio is WCAG's; a document with no theme reads against white; a text with no panel has no lint", () => {
  assert.equal(contrast("#000000", "#ffffff").toFixed(1), "21.0");
  assert.equal(designLint({ panels: [{ id: "x", kind: "chart", title: "T", format: { colour: "#000000" } }] }).length, 0);
  assert.deepEqual(designLint({}), []);
  assert.deepEqual(panelsOf({ panels: [{ id: "x" }], pages: [{ panels: [{ id: "y" }] }] }).map((p) => p.path), ["panels[0]", "pages[0].panels[0]"]);
});
