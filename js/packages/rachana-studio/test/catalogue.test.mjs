/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
// A13: the catalogue's model. fragmentsOf reads the use-when list, the keywords and the base golden; matches is the one search; the form takes filter rows
// ("Only rows where") and insertUse writes them as a new data entry `<table>_<n>` with a `where:`, the use reading that entry.
import test, { after } from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";
import { fragmentsOf, tablesOf, formSpec, insertUse, matches, whereText, opsFor, withOf } from "../src/rachana_studio_model.js";
import { PACK } from "../../rachana/test/elements_pack.mjs";

const yaml = createRequire(import.meta.url)("../../../vendor/js-yaml/4.1.0/js-yaml.min.js");
await import(PACK);
const DD = globalThis.Drishti.elements.designer;
const deps = { yaml, yamlRanges: DD.yamlRanges, pathAtLine: DD.pathAtLine, CommandStack: DD.CommandStack, setKey: DD.setKey, setKeyText: DD.setKeyText, removeKey: DD.removeKey, insertItem: DD.insertItem, insertItemText: DD.insertItemText, removeItem: DD.removeItem, moveItem: DD.moveItem, clampSpan: DD.clampSpan, clampHeight: DD.clampHeight, settle: DD.settle, clampRect: DD.clampRect };

const FRAG = (extra = "") => `rachana: 1.8
fragment: data-table
version: 1
doc:
  summary: A sortable table.
  description: Shows any list of records with the columns you choose.
  category: tables
  tags: [grid]
  use-when:
    - "A list of records is shown with chosen columns."
    - No more specific fragment fits.
  keywords: [records, rows]
${extra}params:
  rows: { type: table, required: true, doc: Rows, columns: { label: { type: text }, value: { type: number } } }
panels: []
`;
const GOLDEN = { contract: "1.0", panels: [{ id: "table", kind: "table" }] };
const LIB = (files = {}) => ({ name: "core", version: "1.0.1", files: { "fragments/data-table.v1.fragment.yaml": FRAG(), "goldens/data-table.viewmodel.json": JSON.stringify(GOLDEN), ...files } });
const PROJECT = [{ name: "trades", columns: [{ name: "desk", type: "text" }, { name: "notional", type: "number" }, { name: "label", type: "text" }, { name: "value", type: "number" }] }];

test("fragmentsOf: use-when, keywords and the base golden are read; a -full golden is never taken", () => {
  const { fragments, skipped } = fragmentsOf(LIB({ "goldens/data-table-full.viewmodel.json": "{\"full\":true}" }), yaml);
  const f = fragments[0];
  assert.deepEqual(f.useWhen, ["A list of records is shown with chosen columns.", "No more specific fragment fits."]);
  assert.deepEqual(f.keywords, ["records", "rows"]);
  assert.ok(Array.isArray(f.golden.panels) && f.golden.panels[0].id === "table");
  assert.equal(f.golden.full, undefined);
  assert.deepEqual(skipped, []);
  const bare = fragmentsOf({ name: "core", version: "1", files: { "fragments/data-table.v1.fragment.yaml": FRAG().replace(/  use-when:[\s\S]*?  keywords: \[records, rows\]\n/, "") } }, yaml).fragments[0];
  assert.deepEqual([bare.useWhen, bare.keywords, bare.golden], [[], [], null]);
});

test("fragmentsOf: a golden that does not parse is null with a skipped line", () => {
  const { fragments, skipped } = fragmentsOf(LIB({ "goldens/data-table.viewmodel.json": "{ not json" }), yaml);
  assert.equal(fragments[0].golden, null);
  assert.equal(skipped.length, 1);
  assert.match(skipped[0], /goldens\/data-table\.viewmodel\.json/);
});

test("matches: a description word, a use-when word, a tag and a keyword; two words need both", () => {
  const f = fragmentsOf(LIB(), yaml).fragments[0];
  for (const q of ["choose", "CHOSEN", "specific", "grid", "records", "sortable", "data-table"]) assert.ok(matches(f, q), q);
  assert.ok(matches(f, "records choose"));
  assert.ok(!matches(f, "records zebra"));
  assert.ok(matches(f, "") && matches(f, "   "));
});

test("formSpec: the filter rows have the table's columns and the six conditions, two for text", () => {
  const f = fragmentsOf(LIB(), yaml).fragments[0], tables = tablesOf("rachana: 1\n", PROJECT, yaml);
  const { schema, values } = formSpec(f, tables);
  const w = schema.properties.rows.properties.where;
  assert.equal(w.type, "array");
  assert.deepEqual(w.items.properties.column.enum, ["desk", "notional", "label", "value"]);
  assert.deepEqual(w.items.properties.op.enum, ["==", "!=", ">", ">=", "<", "<="]);
  assert.deepEqual(opsFor("number"), ["==", "!=", ">", ">=", "<", "<="]);
  assert.deepEqual(opsFor("text"), ["==", "!="]);
  assert.deepEqual(opsFor("date"), ["==", "!="]);
  assert.equal(values.rows.where, undefined);
});

test("whereText: numbers bare, text quoted, joined by and; a quote and a non-number refused with the words", () => {
  const cols = PROJECT[0].columns;
  assert.deepEqual(whereText([{ column: "desk", op: "==", value: "FX" }, { column: "notional", op: ">", value: "1000000" }], cols), { text: "desk == 'FX' and notional > 1000000" });
  assert.deepEqual(whereText([], cols), { text: "" });
  assert.deepEqual(whereText([{ column: "desk", op: "==", value: "O'Neil" }], cols), { error: "a quote cannot be used in a filter here; write it in Advanced" });
  assert.deepEqual(whereText([{ column: "notional", op: ">", value: "lots" }], cols), { error: "notional takes a number" });
  assert.deepEqual(whereText([{ column: "desk", op: ">", value: "A" }], cols), { error: "desk takes only == and !=" });
});

const SUTRA = "rachana: 1.8\nsutra: t\nversion: 1\npanels: []\n";
const values = (where) => ({ rows: { from: "trades", columns: { label: "label", value: "value" }, where } });

test("insertUse: with no rows the output is what it was (no filter entry, the plain table declared)", () => {
  const f = fragmentsOf(LIB(), yaml).fragments[0], tables = tablesOf(SUTRA, PROJECT, yaml);
  const a = insertUse(SUTRA, f, values(undefined), tables, yaml, deps), b = insertUse(SUTRA, f, values([]), tables, yaml, deps);
  assert.ok(!a.error, a.error);
  assert.equal(b.text, a.text);
  assert.ok(a.text.includes("data:\n  trades: { table: trades }\n") && a.text.includes("rows: $.trades\n"));
  assert.ok(!/_2/.test(a.text));
});

test("insertUse: filter rows declare trades_2 with the where text and the use reads it; a second insert takes trades_3", () => {
  const f = fragmentsOf(LIB(), yaml).fragments[0];
  const where = [{ column: "desk", op: "==", value: "FX" }, { column: "notional", op: ">", value: "1000000" }];
  const r = insertUse(SUTRA, f, values(where), tablesOf(SUTRA, PROJECT, yaml), yaml, deps);
  assert.ok(!r.error, r.error);
  assert.ok(r.text.includes(`  trades_2: { table: trades, where: "desk == 'FX' and notional > 1000000" }\n`), r.text);
  assert.ok(r.text.includes("rows: $.trades_2\n"), r.text);
  assert.ok(!r.text.includes("  trades: { table: trades }"), "only the filtered entry is declared");
  const doc = yaml.load(r.text);
  assert.equal(doc.data.trades_2.where, "desk == 'FX' and notional > 1000000");
  const again = insertUse(r.text, f, values(where), tablesOf(r.text, PROJECT, yaml).concat([{ name: "trades", columns: PROJECT[0].columns, declared: false }]), yaml, deps);
  assert.ok(!again.error, again.error);
  assert.ok(again.text.includes("trades_3: { table: trades, where:"), again.text);
  assert.ok(again.text.includes("rows: $.trades_3\n"));
});

test("insertUse: a filter over an entry that reads a data table reaches the table under it; a bad row is an error and writes nothing", () => {
  const f = fragmentsOf(LIB(), yaml).fragments[0], text = SUTRA.replace("panels: []\n", "data:\n  sales: { table: trades }\npanels: []\n");
  const r = insertUse(text, f, { rows: { from: "sales", columns: { label: "label", value: "value" }, where: [{ column: "desk", op: "==", value: "FX" }] } }, tablesOf(text, PROJECT, yaml), yaml, deps);
  assert.ok(!r.error, r.error);
  assert.ok(r.text.includes("  trades_2: { table: trades, where: \"desk == 'FX'\" }"), r.text);
  const bad = insertUse(text, f, { rows: { from: "sales", columns: { label: "label", value: "value" }, where: [{ column: "notional", op: ">", value: "x" }] } }, tablesOf(text, PROJECT, yaml), yaml, deps);
  assert.deepEqual(bad, { error: "notional takes a number" });
});

const STRUCT = `rachana: 1.8
fragment: lists
version: 1
doc: { summary: S, category: c, example: { use: core/lists@1, with: { rows: "$.t", levels: [desk, label], actions: [{ id: edit, label: Edit }] } } }
params:
  rows: { type: table, required: true, doc: R, columns: { desk: { type: text } } }
  levels: { type: columns, required: true, doc: Names }
  actions: { type: emits, required: true, doc: Actions }
panels: []
`;

test("structured parameters: a required value starts as the example, is read as YAML, and levels is a list of column names", () => {
  const f = fragmentsOf({ name: "core", version: "1", files: { "fragments/lists.v1.fragment.yaml": STRUCT } }, yaml).fragments[0];
  const tables = [{ name: "t", columns: [{ name: "desk", type: "text" }, { name: "label", type: "text" }], declared: true }];
  const { schema, values } = formSpec(f, tables);
  assert.deepEqual(schema.properties.levels.items.enum, ["desk", "label"]);
  assert.deepEqual(values.levels, ["desk", "label"]);
  assert.equal(values.actions, '[{"id":"edit","label":"Edit"}]');
  const w = withOf(f, values, yaml);
  assert.deepEqual(w.levels, ["desk", "label"]);
  assert.deepEqual(w.actions, [{ id: "edit", label: "Edit" }]);
  assert.equal(withOf(f, { ...values, actions: "[{ id: x" }, yaml).actions, "[{ id: x", "text that is not YAML stays as typed for the compiler to report");
});

test("a word with a flow mark in it is quoted inside the one-line form", () => {
  const f = fragmentsOf({ name: "core", version: "1", files: { "fragments/lists.v1.fragment.yaml": STRUCT.replace("[{ id: edit, label: Edit }]", "[{ id: edit, label: \"Rates, bp\" }]") } }, yaml).fragments[0];
  const tables = [{ name: "t", columns: [{ name: "desk", type: "text" }], declared: true }];
  const r = insertUse("rachana: 1.8\nsutra: t\nversion: 1\ndata:\n  t: { rows: [ { desk: x } ] }\npanels: []\n", f, formSpec(f, tables).values, tables, yaml, deps);
  assert.ok(!r.error, r.error);
  assert.deepEqual(yaml.load(r.text).panels[0].with.actions, [{ id: "edit", label: "Rates, bp" }]);
});
