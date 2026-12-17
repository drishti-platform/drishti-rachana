/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
// A13 layout A: the pure parts of the catalogue card (the DOM is checked by studio_check.py in Chromium).
import test from "node:test";
import assert from "node:assert/strict";
import { chipsOf, checkLine, whereErrors } from "../src/rachana_studio_catalogue.js";
import { whereText } from "../src/rachana_studio_model.js";

test("chipsOf: tags then keywords, each word once (case ignored)", () => {
  assert.deepEqual(chipsOf({ tags: ["bar", "Rank"], keywords: ["rank", "top", " bar "] }), ["bar", "Rank", "top"]);
  assert.deepEqual(chipsOf({}), []);
});

test("checkLine: no problem found, or the first three problems", () => {
  const f = { library: "core", name: "data-table" };
  assert.deepEqual(checkLine(f, []), { ok: true, text: "Inserted core/data-table: no problem found", items: [] });
  const c = checkLine(f, [1, 2, 3, 4].map((n) => ({ message: `m${n}`, line: n, from: 0 })));
  assert.equal(c.ok, false);
  assert.match(c.text, /4 problems/);
  assert.deepEqual(c.items.map((i) => i.line), [1, 2, 3]);
});

test("whereErrors: a filter that cannot be written is worded at its field", () => {
  const frag = { params: { rows: { type: "table" }, title: { type: "text" } } }, tables = [{ name: "t", columns: [{ name: "n", type: "number" }, { name: "s", type: "text" }] }];
  assert.deepEqual(whereErrors(frag, { rows: { from: "t", where: [{ column: "n", op: ">", value: "x" }] } }, tables, whereText), { "rows.where": "n takes a number" });
  assert.deepEqual(whereErrors(frag, { rows: { from: "t", where: [{ column: "n", op: ">", value: "3" }] } }, tables, whereText), {});
  assert.deepEqual(whereErrors(frag, { rows: { from: "t" } }, tables, whereText), {});
});
