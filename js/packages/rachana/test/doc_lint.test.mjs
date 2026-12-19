// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
// The doc block lint (RCH-2093, SPEC 2.9) as the tools bundle exports it, `docLint`: the one checker the GenUI kit (tools/sajha) asks.
// The cases are the Python copy's, which is deleted (lane GR2): a thin doc at its places, a sample row and an example checked against the
// parameters, a screen's doc needing less than a fragment's, aggregates, and every fragment of the shipped libraries clean.
import test from "node:test";
import assert from "node:assert/strict";
import { existsSync, readFileSync, readdirSync } from "node:fs";
import { join, dirname } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const bundle = join(here, "..", "dist", "rachana.tools.js");
const root = join(here, "..", "..", "..", "..");
const skip = existsSync(bundle) ? false : "build the tools bundle first (python3 tools/js/build_js.py)";

let tools;
async function lint(text, file = "case.sutra.yaml", kind, severity) {
  tools ??= await import(bundle);
  tools.init("core", "[]");
  const out = JSON.parse(tools.docLint(JSON.stringify({ text, file, ...(kind ? { kind } : {}), ...(severity ? { severity } : {}) })));
  assert.equal(out.error, undefined, out.error);
  return out.problems;
}

const THIN = `rachana: 1.2
fragment: thin-one
version: 1
doc:
  summary: Bars.
  description: Bars.
  use-when: [bars]
  see-also: [Not A Name]
  surprise: 1
params:
  rows: { type: table, required: true, doc: The rows, columns: { label: { type: text, doc: L }, value: { type: number, doc: V } } }
panels: []
`;

test("a thin doc is reported at its place, with the JSON Pointer of the field", { skip }, async () => {
  const got = await lint(THIN, "thin.yaml");
  const at = new Map(got.map((p) => [p.path, p.range.start.line]));
  for (const want of ["/doc/summary", "/doc/description", "/doc/category", "/doc/use-when/0", "/doc/avoid-when", "/doc/keywords",
                      "/doc/data", "/doc/example", "/doc/see-also/0", "/doc/surprise"]) {
    assert.ok(at.has(want), want);
  }
  assert.equal(at.get("/doc/summary"), 5);
  assert.equal(at.get("/doc/surprise"), 9);
  assert.ok(got.every((p) => p.code === "RCH-2093" && p.severity === "warning"));
  assert.ok((await lint(THIN, "thin.yaml", "fragment", "error")).every((p) => p.severity === "error"));
});

test("a sample row needs the required columns and an example the required parameters", { skip }, async () => {
  const text = THIN.replace("  surprise: 1\n", "  data: { table: rows, in-words: One row per bar with its label, sample-row: { label: A } }\n"
    + "  example: { use: core/other@1, with: { nope: 1 } }\n");
  const msgs = Object.fromEntries((await lint(text, "thin.yaml")).map((p) => [p.path, p.message]));
  assert.match(msgs["/doc/data/sample-row"], /missing value/);
  assert.match(msgs["/doc/example/use"], /use of thin-one/);
  assert.ok("/doc/example/with/nope" in msgs);
  assert.match(msgs["/doc/example/with"], /required parameter 'rows'/);
});

test("a Sutra without a doc is reported, and a screen's doc needs less than a fragment's", { skip }, async () => {
  assert.deepEqual((await lint("rachana: 1.2\nsutra: s\nversion: 1\npanels: []\n")).map((p) => p.path), ["/doc"]);
  const screen = "rachana: 1.2\nsutra: s\nversion: 1\ndoc:\n  summary: The desk's risk at a glance today\n  description: Firm VaR, VaR "
    + "by desk and limit use for the morning meeting.\n  category: market-risk\n  use-when: [The morning risk meeting reads it]\n"
    + "  avoid-when: [\"Intraday trading: use the live blotter\"]\n  keywords: [var, desk, limits]\npanels: []\n";
  assert.deepEqual(await lint(screen), []);
});

test("aggregates are checked when written", { skip }, async () => {
  const screen = (agg) => "rachana: 1.2\nsutra: s\nversion: 1\ndoc:\n  summary: The desk's risk at a glance today\n  description: Firm VaR, VaR "
    + "by desk and limit use for the morning meeting.\n  category: market-risk\n  use-when: [The morning risk meeting reads it]\n"
    + "  avoid-when: [\"Intraday trading: use the live blotter\"]\n  keywords: [var, desk, limits]\n" + agg + "panels: []\n";
  assert.deepEqual(await lint(screen("  aggregates:\n    - { function: sum, of: rows.value }\n")), []);
  const bad = await lint(screen("  aggregates:\n    - { function: median, of: \"\" }\n    - 5\n"));
  assert.deepEqual(bad.map((p) => p.path), ["/doc/aggregates/0/function", "/doc/aggregates/0/of", "/doc/aggregates/1"]);
});

test("every fragment of the shipped libraries has a complete doc block", { skip }, async () => {
  let n = 0;
  for (const lib of readdirSync(join(root, "libraries"), { withFileTypes: true }).filter((d) => d.isDirectory())) {
    const dir = join(root, "libraries", lib.name, "fragments");
    if (!existsSync(dir)) continue;
    for (const f of readdirSync(dir).filter((x) => x.endsWith(".fragment.yaml"))) {
      n++;
      assert.deepEqual(await lint(readFileSync(join(dir, f), "utf8"), `${lib.name}/${f}`, "fragment", "error"), [], `${lib.name}/${f}`);
    }
  }
  assert.ok(n >= 90, `${n} fragments`);
});

test("the fragments that aggregate say so", { skip }, () => {
  const marked = ["core/drill-table", "core/pivot-table", "finance/position-table", "finance/sensitivity-heatmap", "finance/settlement-figures"];
  for (const m of marked) {
    const [lib, name] = m.split("/");
    assert.match(readFileSync(join(root, "libraries", lib, "fragments", `${name}.v1.fragment.yaml`), "utf8"), /^  aggregates:\n/m, m);
  }
});

// The answer schema (Sutra S3 c, AnswerSchema): the bundle prints the bytes the Java test's golden holds.
test("answerSchema is byte-equal to the golden of the Java AnswerSchema", { skip }, async () => {
  tools ??= await import(bundle);
  const offer = readFileSync(join(root, "conformance", "answer-schema.offer.json"), "utf8").trim();
  const golden = readFileSync(join(root, "conformance", "answer-schema.golden.json"), "utf8").trim();
  assert.equal(tools.answerSchema(offer), golden);
});
