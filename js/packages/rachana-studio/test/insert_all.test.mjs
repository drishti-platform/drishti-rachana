/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
// A13: every typed fragment of every library under libraries/ inserts into an empty Sutra with the form's defaults and the compiler (the bundle's own
// check, at the newest language level, with the libraries as files) finds no error. The count is 192: a lower count means a fragment was skipped. A required value the form
// has no default for starts as the fragment's own example (a structure is typed as YAML); the test adds only a number, an enum option or a lambda.
import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";
import { existsSync } from "node:fs";
import { join } from "node:path";
import { fileURLToPath } from "node:url";
import { tools, distDir } from "../../rachana-cli/src/bundle.js";
import { languageLevels } from "../../rachana-cli/src/lint.js";
import { fragmentsOf, tablesOf, formSpec, insertUse } from "../src/rachana_studio_model.js";
import { findLibraries, bundleFiles } from "../server/library_files.js";
import { PACK } from "../../rachana/test/elements_pack.mjs";

const yaml = createRequire(import.meta.url)("../../../vendor/js-yaml/4.1.0/js-yaml.min.js");
await import(PACK);
const DD = globalThis.Drishti.elements.designer;
const deps = { yaml, yamlRanges: DD.yamlRanges, pathAtLine: DD.pathAtLine, CommandStack: DD.CommandStack, setKey: DD.setKey, setKeyText: DD.setKeyText, removeKey: DD.removeKey, insertItem: DD.insertItem, insertItemText: DD.insertItemText, removeItem: DD.removeItem, moveItem: DD.moveItem, clampSpan: DD.clampSpan, clampHeight: DD.clampHeight, settle: DD.settle, clampRect: DD.clampRect };
const LIBRARIES = fileURLToPath(new URL("../../../../libraries", import.meta.url));
const SINCE = (await languageLevels()).default;          // the newest level: the core library is written at it

/** A one-row fixture of the columns a fragment's table parameters want (a number column holds 1, a date a date, the rest a word). */
function fixture(frag) {
  const cols = new Map();
  for (const p of Object.values(frag.params)) {
    if (p.type !== "table") continue;
    for (const [k, c] of Object.entries(p.columns || {})) if (!cols.has(k)) cols.set(k, c.type);
  }
  if (!cols.size) cols.set("name", "text");
  const row = {}, columns = [];
  const NUM = new Set(["number", "integer", "decimal", "money"]);
  for (const [k, t] of cols) {
    columns.push({ name: k, type: NUM.has(t) ? "number" : t === "date" || t === "datetime" || t === "boolean" ? t : "text" });
    row[k] = NUM.has(t) ? 1 : t === "date" ? "2026-01-02" : t === "datetime" ? "2026-01-02T03:04:05Z" : t === "boolean" ? true : "x";
  }
  return { columns, row };
}

test("every typed fragment of every library inserts with the form's defaults and compiles with no error", { skip: !existsSync(join(distDir(), "rachana.tools.js")) && "no compiler bundle (python3 tools/js/build_js.py)" }, async () => {
  const libs = findLibraries(LIBRARIES);
  assert.ok(libs.length >= 10, `${libs.length} libraries`);
  const t = await tools("core"), files = bundleFiles(libs), failures = [];
  let count = 0;
  for (const lib of libs) {
    for (const frag of fragmentsOf(lib, yaml).fragments) {
      count++;
      const { columns, row } = fixture(frag);
      const live = /live|held-changes|blotter/.test(frag.name) || Object.values(frag.params).some((p) => p.live);
      const text0 = `rachana: ${SINCE}\nsutra: probe\nversion: 1\nstate:\n  picked: { type: text }\ndata:\n  t: ${live ? `{ table: t, key: ${columns[0].name} }` : `{ rows: [ ${JSON.stringify(row)} ] }`}\npanels: []\n`;
      const tables = [{ name: "t", columns, declared: true }];
      const { values } = formSpec(frag, tables);
      // a required parameter the form has no default for is what a person types: a number, the first option of an enum, a lambda for a function, else a word
      for (const [name, p] of Object.entries(frag.params)) {
        if (!p.required || (values[name] !== undefined && values[name] !== "")) continue;
        values[name] = p.type === "number" || p.type === "integer" ? "1" : p.type === "enum" ? p.options[0] : /^fn\(/.test(p.type) ? "lambda r: r" : "x";
      }
      const r = insertUse(text0, frag, values, tables, yaml, deps);
      if (r.error) { failures.push(`${lib.name}/${frag.name}: ${r.error}`); continue; }
      const out = JSON.parse(t.check(JSON.stringify({ sutra: r.text, file: "probe.v1.sutra.yaml", since: SINCE, files })));
      const errors = (out.problems || []).filter((p) => p.severity === "error");
      if (errors.length) failures.push(`${lib.name}/${frag.name}: ${errors[0].code} ${String(errors[0].message).split("\n")[0]}`);
    }
  }
  console.log(`insert_all: ${count} fragments, ${failures.length} with errors`);
  assert.deepEqual(failures, [], failures.join("\n"));
  assert.equal(count, 192, `${count} typed fragments (192 expected)`);
});
