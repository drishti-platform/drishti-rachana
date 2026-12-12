/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
import test, { after } from "node:test";
import assert from "node:assert/strict";
import { mkdtempSync, writeFileSync, readFileSync, existsSync, mkdirSync, rmSync, symlinkSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { createRequire } from "node:module";
import { deflateRawSync } from "node:zlib";
import { fragmentsOf, tablesOf, formSpec, withOf, proposeMapping, insertUse, editorProblems, fieldNodes, fieldIndex, modelCompletions, wellAt, lineMap, marksWords, errorWords } from "../src/rachana_studio_model.js";
import { SutraWriter, parseSutra, panelFacts, valueAt, panelItems } from "../src/rachana_studio_writer.js";
import { PACK } from "../../rachana/test/elements_pack.mjs";
import { STUDIO_HOST_METHODS, STUDIO_HOST_PORT, portProblem, missingMethods, supports, absent, fakeHost, staticFilesHost } from "../src/studio_host.js";
import { spawnSync } from "node:child_process";
import { createStudio, listen, within, tableInfo } from "../server/studio_server.js";
import { readZip, readLibrary, findLibraries, projectLibraries, bundleFiles } from "../server/library_files.js";
import { distDir } from "../../rachana-cli/src/bundle.js";

const yaml = createRequire(import.meta.url)("../../../vendor/js-yaml/4.1.0/js-yaml.min.js");
const hasBundle = existsSync(join(distDir(), "rachana.tools.js"));
const made = [];
const tmp = () => { const d = mkdtempSync(join(tmpdir(), "rachana-studio-")); made.push(d); return d; };
after(() => { for (const d of made) rmSync(d, { recursive: true, force: true }); });   // a test run leaves no temporary folder (G2 gate F16)

const FRAG = `rachana: 1.2
fragment: ranked-bars
version: 1
doc: { summary: Bars., category: charts }
params:
  rows: { type: table, required: true, doc: Rows, columns: { label: { type: text }, value: { type: number }, note: { type: text, optional: true } } }
  title: { type: text, default: Ranking, doc: Title }
  fmt: { type: format, default: amount0, doc: Format }
  heat: { type: boolean, default: false, doc: Heat }
  tone: { type: enum, options: [accent, ok], default: accent, doc: Tone }
  by: { type: id, doc: A column }
  columns: { type: columns, doc: Columns }
panels: []
`;
const LIB = { name: "core", version: "1.0.0", files: { "core.rachana-lib.yaml": "library: core\nversion: 1.0.0\n", "fragments/ranked-bars.v1.fragment.yaml": FRAG,
  "fragments/ranked-bars.v2.fragment.yaml": FRAG.replace("Bars.", "Bars two."), "fragments/old.v1.fragment.yaml": "rachana: 1\nfragment: old\nversion: 1\nparams:\n  x: text\n" } };
const PROJECT = [{ name: "sales", columns: [{ name: "region", type: "text" }, { name: "revenue", type: "number" }, { name: "units", type: "number" }] }];
const SUTRA = "rachana: 1.2\nsutra: demo\nversion: 1\ntitle: { id: \"'Demo'\" }\ndata:\n  orders: { rows: [ { A: x, B: 1 } ] }\n  other: { table: sales }\npanels:\n  - { id: a, kind: metric, label: A, value: 1 }\n\n# notes\n";

test("fragmentsOf: the highest major, typed form only, with the reason for a skip", () => {
  const { fragments, skipped } = fragmentsOf(LIB, yaml);
  assert.equal(fragments.length, 1);
  assert.equal(fragments[0].major, 2);
  assert.equal(fragments[0].summary, "Bars two.");
  assert.match(skipped[0], /old\.v1.*not in the typed form/);
});

test("tablesOf: written data entries (columns from rows or the data file) and the project's other files", () => {
  const t = tablesOf(SUTRA, PROJECT, yaml);
  assert.deepEqual(t.map((x) => [x.name, x.declared]), [["orders", true], ["other", true]]);
  assert.deepEqual(t[0].columns.map((c) => [c.name, c.type]), [["A", "text"], ["B", "number"]]);
  assert.equal(t[1].columns.length, 3);
  const t2 = tablesOf("rachana: 1\n", PROJECT, yaml);
  assert.deepEqual(t2.map((x) => [x.name, x.declared]), [["sales", false]]);
  assert.deepEqual(tablesOf("::: not yaml [", PROJECT, yaml).map((x) => x.name), ["sales"]);
});

test("proposeMapping: the same name first, then the first unused column of the type; optional ones only by name", () => {
  const want = { label: { type: "text" }, value: { type: "number" }, note: { type: "text", optional: true } };
  assert.deepEqual(proposeMapping(want, PROJECT[0].columns), { label: "region", value: "revenue" });
  assert.deepEqual(proposeMapping({ value: { type: "number" }, other: { type: "number" } }, PROJECT[0].columns), { value: "revenue", other: "units" });
});

test("formSpec: a table parameter is a table choice plus a column mapping; names of columns offer the table's columns", () => {
  const frag = fragmentsOf(LIB, yaml).fragments[0], tables = tablesOf("rachana: 1\n", PROJECT, yaml);
  const { schema, values } = formSpec(frag, tables);
  assert.deepEqual(schema.required, ["rows"]);
  assert.deepEqual(schema.properties.rows.properties.from.enum, ["sales"]);
  const cm = schema.properties.rows.properties.columns;
  assert.equal(cm.type, "columnmap");
  assert.deepEqual(cm.options.targets.map((t) => [t.name, t.type, t.required]), [["label", "string", true], ["value", "number", true], ["note", "string", false]]);
  assert.deepEqual(cm.options.columns.map((c) => c.name), ["region", "revenue", "units"]);
  assert.deepEqual(values.rows, { from: "sales", columns: { label: "region", value: "revenue" } });
  assert.deepEqual(schema.properties.by.enum, ["region", "revenue", "units"]);
  assert.equal(schema.properties.tone.widget, "select");
  assert.equal(values.title, "Ranking");
  assert.equal(values.columns.length, 3);
  assert.deepEqual(values.columns[1], { label: "Revenue", bind: "revenue", fmt: "amount0", total: true });
});

test("withOf: defaults left out, a mapping only where a name differs, columns as @.name, numbers as numbers", () => {
  const frag = fragmentsOf(LIB, yaml).fragments[0];
  const w = withOf(frag, { rows: { from: "sales", columns: { label: "region", value: "revenue", note: "" } }, title: "Ranking", fmt: "amount0", heat: false, tone: "ok", by: "", columns: [{ label: "R", bind: "region" }] });
  assert.deepEqual(w, { rows: { from: "$.sales", columns: { label: "region", value: "revenue" } }, tone: "ok", columns: [{ label: "R", bind: "@.region" }] });
  assert.deepEqual(withOf(frag, { rows: { from: "sales", columns: { label: "label", value: "value" } } }), { rows: "$.sales" });
  assert.equal(withOf({ params: { n: { type: "number" } } }, { n: "12" }).n, 12);
  assert.equal(withOf({ params: { n: { type: "number" } } }, { n: "sum($.a, 'b')" }).n, "sum($.a, 'b')");
});

test("insertUse: appended to panels, comments kept, the data file declared, the library added", () => {
  const frag = fragmentsOf(LIB, yaml).fragments[0], values = { rows: { from: "sales", columns: { label: "region", value: "revenue" } }, title: "Rev $ by region" };
  const tables = tablesOf(SUTRA.replace("  other: { table: sales }\n", ""), PROJECT, yaml);
  const r = insertUse(SUTRA.replace("  other: { table: sales }\n", ""), frag, values, tables, yaml, deps);
  assert.ok(!r.error, r.error);
  const lines = r.text.split("\n");
  assert.equal(lines[3], "libraries: [core@2]");                       // after version:
  assert.ok(r.text.includes("  orders: { rows: [ { A: x, B: 1 } ] }\n  sales: { table: sales }\n"));   // declared in the data block
  assert.ok(r.text.includes("  - { id: a, kind: metric, label: A, value: 1 }\n  - use: core/ranked-bars@2\n    with:\n      rows: { from: $.sales, columns: { label: region, value: revenue } }\n      title: Rev $ by region\n"));
  assert.ok(r.text.endsWith("\n\n# notes\n"), "the trailing blank line and comment stay after the block");
  assert.ok(yaml.load(r.text).panels.length === 2, "the result is YAML with the new panel");
});

test("insertUse: libraries list and block forms, a missing panels:, inline forms refused", () => {
  const frag = fragmentsOf(LIB, yaml).fragments[0], values = { rows: { from: "other", columns: { label: "region", value: "revenue" } } }, tables = tablesOf(SUTRA, PROJECT, yaml);
  const a = insertUse(SUTRA.replace("version: 1\n", "version: 1\nlibraries: [other@1]\n"), frag, values, tables, yaml, deps).text;
  assert.ok(a.includes("libraries: [other@1, core@2]"));
  const b = insertUse(SUTRA.replace("version: 1\n", "version: 1\nlibraries:\n  - other@1\n"), frag, values, tables, yaml, deps).text;
  assert.ok(b.includes("libraries:\n  - other@1\n  - core@2\n"));
  const c = insertUse(SUTRA.replace("version: 1\n", "version: 1\nlibraries: [core@2]\n"), frag, values, tables, yaml, deps).text;
  assert.equal(c.match(/core@2/g).length, 1, "the library is not listed twice");
  const d = insertUse("rachana: 1\nsutra: demo\nversion: 1\n", frag, values, [{ name: "other", columns: [], declared: true }], yaml, deps).text;
  assert.ok(d.endsWith("panels:\n  - use: core/ranked-bars@2\n    with:\n      rows: { from: $.other, columns: { label: region, value: revenue } }\n"));
  assert.match(insertUse("panels: [ { id: a } ]\n", frag, values, tables, yaml, deps).error, /inline/);
});

test("editorProblems: lines, columns, severities and codes", () => {
  const p = editorProblems({ problems: [{ code: "RCH-1", severity: "error", message: "bad\nmore", range: { start: { line: 4, column: 3 } } }, { code: "RCH-2", severity: "warning", message: "w" }] });
  assert.deepEqual(p, [{ line: 4, from: 2, severity: "error", message: "RCH-1: bad" }, { line: 1, severity: "warning", message: "RCH-2: w" }]);
});

function zip(entries) {                                       // a small ZIP writer for the reader's test: deflated and stored entries
  const parts = [], central = [];
  let off = 0;
  for (const [name, data, method] of entries) {
    const n = Buffer.from(name), body = method === 0 ? Buffer.from(data) : deflateRawSync(Buffer.from(data));
    const lh = Buffer.alloc(30); lh.writeUInt32LE(0x04034b50, 0); lh.writeUInt16LE(method, 8); lh.writeUInt32LE(body.length, 18); lh.writeUInt32LE(Buffer.byteLength(data), 22); lh.writeUInt16LE(n.length, 26);
    const ch = Buffer.alloc(46); ch.writeUInt32LE(0x02014b50, 0); ch.writeUInt16LE(method, 10); ch.writeUInt32LE(body.length, 20); ch.writeUInt32LE(Buffer.byteLength(data), 24); ch.writeUInt16LE(n.length, 28); ch.writeUInt32LE(off, 42);
    parts.push(lh, n, body); central.push(ch, n); off += 30 + n.length + body.length;
  }
  const cd = Buffer.concat(central), end = Buffer.alloc(22);
  end.writeUInt32LE(0x06054b50, 0); end.writeUInt16LE(entries.length, 10); end.writeUInt32LE(cd.length, 12); end.writeUInt32LE(off, 16);
  return Buffer.concat([...parts, cd, end]);
}

test("libraries: a folder, an .rlib and a folder of both are found; a bad one is a problem, not a crash", () => {
  const d = tmp();
  mkdirSync(join(d, "libs", "alpha", "fragments"), { recursive: true });
  writeFileSync(join(d, "libs", "alpha", "alpha.rachana-lib.yaml"), "rachana: 1\nlibrary: alpha\nversion: 1.2.0\n");
  writeFileSync(join(d, "libs", "alpha", "fragments", "x.v1.fragment.yaml"), "x");
  writeFileSync(join(d, "libs", "beta-2.0.0.rlib"), zip([["beta.rachana-lib.yaml", "library: beta\nversion: 2.0.0\n", 8], ["fragments/y.v1.fragment.yaml", "y", 0], ["fragments/", "", 0]]));
  writeFileSync(join(d, "libs", "junk.rlib"), "not a zip at all, no end record here");
  const problems = [], found = findLibraries(join(d, "libs"), problems);
  assert.deepEqual(found.map((l) => `${l.name} ${l.version}`), ["alpha 1.2.0", "beta 2.0.0"]);
  assert.equal(problems.length, 1);
  assert.deepEqual(Object.keys(bundleFiles([found[1]])).sort(), ["rachana_libs/beta/beta.rachana-lib.yaml", "rachana_libs/beta/fragments/y.v1.fragment.yaml"]);
  assert.equal(readLibrary(join(d, "libs", "alpha")).files["fragments/x.v1.fragment.yaml"], "x");
  assert.throws(() => readZip(zip([["../evil", "x", 0]])), /unsafe/);
  const p = projectLibraries(d, [join(d, "libs")], {});
  assert.deepEqual(p.libraries.map((l) => l.name).sort(), ["ai", "alpha", "beta", "core", "credit-risk", "finance", "genomics", "liquidity", "market-risk", "ops", "regulatory", "treasury"], "the bundled libraries (every first-party library of libraries/) are sources among the others");
  assert.equal(p.problems.length, 1, "only the junk archive");
  // another folder through RACHANA_LIBS, nothing rebuilt
  mkdirSync(join(d, "more", "gamma"), { recursive: true });
  writeFileSync(join(d, "more", "gamma", "gamma.rachana-lib.yaml"), "rachana: 1\nlibrary: gamma\nversion: 1.0.0\n");
  assert.ok(projectLibraries(d, [join(d, "libs")], { RACHANA_LIBS: join(d, "more") }).libraries.some((l) => l.name === "gamma"));
  // a same-name library with other contents is refused, never shadowing the bundled one
  mkdirSync(join(d, "shadow", "core"), { recursive: true });
  writeFileSync(join(d, "shadow", "core", "core.rachana-lib.yaml"), "rachana: 1\nlibrary: core\nversion: 9.9.9\n");
  const c = projectLibraries(d, [join(d, "shadow")], {});
  assert.ok(!c.libraries.some((l) => l.name === "core"));
  assert.match(c.problems.join("\n"), /library core is in .* and in .* different contents: refused/);
  rmSync(d, { recursive: true });
});

test("within: stays inside the folder, symbolic links resolved", () => {
  const d = tmp(), out = tmp();
  mkdirSync(join(d, "sub"));
  symlinkSync(out, join(d, "link"));
  assert.ok(within(d, "sub/a.sutra.yaml"));
  assert.equal(within(d, "../x.sutra.yaml"), null);
  assert.ok(within(d, "/etc/x.sutra.yaml").startsWith(d), "an absolute path is read as relative to the folder");
  assert.equal(within(d, "link/a.sutra.yaml"), null);
  assert.equal(within(d, "a\0b"), null);
  rmSync(d, { recursive: true }); rmSync(out, { recursive: true });
});

test("tableInfo: columns and their types from csv, jsonl and json", () => {
  const d = tmp();
  writeFileSync(join(d, "a.csv"), "k,n\nx,1\ny,2\n");
  writeFileSync(join(d, "b.jsonl"), '{"k":"x","n":1}\n{"k":"y","n":null}\n');
  writeFileSync(join(d, "c.json"), '[{"k":"x"}]');
  const t = tableInfo(d);
  assert.deepEqual(t.map((x) => [x.name, x.rows, x.columns.map((c) => c.type).join()]), [["a", 2, "text,number"], ["b", 2, "text,number"], ["c", 1, "text"]]);
  rmSync(d, { recursive: true });
});

test("the server: the project, the file, the save; Host, header, path and size rules", async () => {
  const d = tmp(), out = tmp();
  mkdirSync(join(d, "data")); mkdirSync(join(d, "rachana_libs", "demolib", "fragments"), { recursive: true });
  writeFileSync(join(d, "data", "sales.csv"), "region,revenue\nN,1\n");
  writeFileSync(join(d, "a.sutra.yaml"), SUTRA);
  writeFileSync(join(d, "rachana_libs", "demolib", "demolib.rachana-lib.yaml"), "library: demolib\nversion: 1.0.0\n");
  writeFileSync(join(d, "rachana_libs", "demolib", "fragments", "x.v1.fragment.yaml"), FRAG);
  writeFileSync(join(d, "rachana_libs", "demolib", "fragments", "e.sutra.yaml"), "an example inside a library is not a project Sutra");
  const studio = createStudio(d, { env: {} }), { server, url } = await listen(studio);
  const H = { "content-type": "application/json", "x-rachana-studio": "1" }, post = (p, b, h = H) => fetch(url + p, { method: "POST", headers: h, body: typeof b === "string" ? b : JSON.stringify(b) });
  try {
    const proj = await (await fetch(url + "api/project")).json();
    assert.deepEqual(proj.sutras, ["a.sutra.yaml"]);
    assert.equal(proj.level, undefined, "the level is the runtime's default, written in Core only");
    assert.equal(proj.tables[0].columns[1].type, "number");
    assert.equal(proj.libraries[0].name, "demolib");
    assert.equal((await fetch(url + "api/file?path=a.sutra.yaml")).status, 200);
    assert.equal((await fetch(url + "api/file?path=../" + out.split("/").pop() + "/x.sutra.yaml")).status, 404);
    assert.match(await (await fetch(url)).text(), /Rachana Studio/);
    assert.equal((await fetch(url + "studio/drishti_rachana-studio.js")).status, 200);
    assert.equal((await fetch(url + "vendor/js-yaml/4.1.0/js-yaml.min.js")).status, 200);
    assert.equal((await fetch(url + "data/sales.csv")).status, 200);
    // the writes
    assert.equal((await post("api/save", { path: "a.sutra.yaml", text: "new text\n" })).status, 200);
    assert.equal(readFileSync(join(d, "a.sutra.yaml"), "utf8"), "new text\n");
    assert.equal((await post("api/save", { path: "sub/b.sutra.yaml", text: "b" })).status, 200);
    assert.ok(existsSync(join(d, "sub", "b.sutra.yaml")));
    assert.equal((await post("api/save", { path: "../escape.sutra.yaml", text: "x" })).status, 403);
    assert.equal((await post("api/save", { path: "a.txt", text: "x" })).status, 400);
    assert.equal((await post("api/save", { path: ".hidden/a.sutra.yaml", text: "x" })).status, 400);
    assert.equal((await post("api/save", { path: "a.sutra.yaml" })).status, 400);
    assert.equal((await post("api/save", "{not json")).status, 400);
    assert.equal((await post("api/save", { path: "a.sutra.yaml", text: "x" }, { "content-type": "application/json" })).status, 403, "no Studio header");
    assert.equal((await post("api/save", { path: "a.sutra.yaml", text: "x".repeat(2.5 * 1024 * 1024) })).status, 413);
    assert.equal(readFileSync(join(d, "a.sutra.yaml"), "utf8"), "new text\n");
    assert.ok(!existsSync(join(d, "..", "escape.sutra.yaml")));
    assert.deepEqual(readdirNames(d).filter((n) => n.endsWith(".tmp")), [], "no temporary file is left");
    // Host check (DNS rebinding): only this machine and port
    const bad = await new Promise((ok) => { import("node:http").then(({ request }) => { const r = request(url + "api/project", { headers: { host: "evil.example" } }, (res) => ok(res.statusCode)); r.end(); }); });
    assert.equal(bad, 403);
    if (hasBundle) {
      const ok = await (await post("api/check", { sutra: "rachana: 1\nsutra: demo\nversion: 1\ntitle: { id: \"'T'\" }\npanels:\n  - { id: a, kind: metric, label: A, value: 1 }\n", file: "a.sutra.yaml" })).json();
      assert.equal(ok.ok, true);
      const no = await (await post("api/check", { sutra: "rachana: 1\nsutra: demo\nversion: 1\npanels:\n  - { id: a, kind: metric, label: A, value: \"1 +\" }\n" })).json();
      assert.equal(no.ok, false);
      assert.ok(no.problems[0].range.start.line >= 1);
    }
  } finally { server.close(); rmSync(d, { recursive: true }); rmSync(out, { recursive: true }); }
});

import { readdirSync } from "node:fs";
function readdirNames(d) { return readdirSync(d); }

// ---- the canvas: the StudioHost port, the Properties facts, the Fields tree, the one bundle
test("the StudioHost port: the fake host and the static-files host both carry every required method; a lacking host is named", async () => {
  const required = Object.entries(STUDIO_HOST_METHODS).filter(([, m]) => m.required).map(([n]) => n);
  assert.deepEqual(Object.entries(STUDIO_HOST_METHODS).filter(([, m]) => !m.required).map(([n]) => n).sort(), ["addData", "create", "formatSchemas", "passage", "propose", "save", "suggest", "tests", "visuals"]);
  assert.deepEqual(required.sort(), ["check", "libraries", "list", "offer", "open", "preview"]);
  const fake = fakeHost();
  assert.deepEqual(missingMethods(fake), []);
  assert.deepEqual(missingMethods(staticFilesHost(async () => ({}), async () => "")), []);
  assert.deepEqual(missingMethods({ offer() {} }).sort(), ["check", "libraries", "list", "open", "preview"]);
  assert.equal(supports(fake, "passage"), true);
  assert.equal(supports({ ...fake, passage: undefined }, "passage"), false);
  assert.match(absent("passage").words, /does not offer/);
});

test("the fake host answers the port's shapes and records its calls", async () => {
  const f = fakeHost({ documents: { "a.sutra.yaml": "sutra: 1\n" } });
  assert.deepEqual((await f.offer()).tables[0].columns.map((c) => c.name), ["region", "revenue"]);
  assert.deepEqual((await f.list()).documents, [{ path: "a.sutra.yaml", label: "a.sutra.yaml" }]);
  assert.equal((await f.open("a.sutra.yaml")).text, "sutra: 1\n");
  await assert.rejects(f.open("nope"));
  assert.equal((await f.save("a.sutra.yaml", "x")).saved, "a.sutra.yaml");
  assert.equal((await f.open("a.sutra.yaml")).text, "x");
  assert.equal((await f.check("broken")).problems.length, 1);
  assert.deepEqual(await f.preview("t"), { sutra: "t" });
  assert.equal((await f.suggest(["a", "b"])).visual, "bar");
  assert.equal((await f.passage("read")).state, "none");
  assert.deepEqual(f.calls.slice(0, 3), ["offer", "list", "open"]);
});

test("the port number: a host of another port is refused in words", () => {
  assert.equal(STUDIO_HOST_PORT, 1);
  assert.equal(portProblem(fakeHost()), null);
  assert.equal(portProblem(staticFilesHost(async () => ({}), async () => "")), null);
  assert.match(portProblem(fakeHost({ port: 2 })), /port 1; the host says port 2/);
  assert.match(portProblem({ offer() {} }), /says nothing/);
});

test("offer(ctx) and preview(text, ctx) get the document; preview answers {sutra} or {viewModel, marks}", async () => {
  const f = fakeHost({ documents: { "a.sutra.yaml": "x" } });
  await f.offer({ path: "a.sutra.yaml" }); assert.deepEqual(f.offerCtx, { path: "a.sutra.yaml" });
  assert.deepEqual(await f.preview("t", { path: "a.sutra.yaml" }), { sutra: "t" }); assert.deepEqual(f.previewCtx, { path: "a.sutra.yaml" });
  const p = await fakeHost({ painting: true }).preview("t", {});
  assert.equal(p.sutra, undefined); assert.ok(p.viewModel); assert.equal(p.marks[0].name, "partial");
});

test("version: open answers an opaque token, save moves it, a save on a stale token is refused in words; migrated is carried", async () => {
  const f = fakeHost({ documents: { "a.sutra.yaml": "one" }, migrated: true });
  const o = await f.open("a.sutra.yaml");
  assert.equal(o.version, "v1"); assert.equal(o.migrated, true);
  const s1 = await f.save("a.sutra.yaml", "two", { version: o.version });
  assert.equal(s1.version, "v2");
  await assert.rejects(f.save("a.sutra.yaml", "three", { version: o.version }), /changed since you opened it/);
  assert.equal((await f.open("a.sutra.yaml")).text, "two", "the refused save wrote nothing");
  assert.equal((await f.save("a.sutra.yaml", "four")).version, "v3", "a host that sends no token is not refused");
});

test("addData answers {added[]}; the next offer(ctx) has the new table", async () => {
  const f = fakeHost();
  const before = (await f.offer({ path: "case.sutra.yaml" })).tables.length;
  const r = await f.addData();
  assert.deepEqual(r.added, ["added1"]);
  assert.equal((await f.offer({ path: "case.sutra.yaml" })).tables.length, before + 1);
});

test("the static-files host maps the port onto Studio's local API", async () => {
  const seen = [];
  const call = async (path, body) => { seen.push([path, body && Object.keys(body).join()]); return path === "/api/project" ? { sutras: ["a.sutra.yaml"], tables: [{ name: "sales", rows: 1, columns: [{ name: "r", type: "text" }] }], libraries: [], problems: [] } : { problems: [] }; };
  const h = staticFilesHost(call, async (p) => `text of ${p}`);
  assert.deepEqual((await h.list()).documents.map((d) => d.path), ["a.sutra.yaml"]);
  assert.equal((await h.offer()).tables[0].name, "sales");
  assert.match((await h.open("a b.sutra.yaml")).text, /api\/file\?path=a%20b\.sutra\.yaml/);
  await h.check("t", "f"); await h.save("p", "t");
  assert.deepEqual(seen.filter(([p]) => p !== "/api/project"), [["/api/check", "sutra,file"], ["/api/save", "path,text"]]);
  assert.equal(h.suggest, undefined, "a standalone Studio offers the palette only: no suggest");
  assert.equal(h.port, STUDIO_HOST_PORT);
});

test("the Fields tree: tables with their columns, masked marked", () => {
  const n = fieldNodes({ tables: [{ name: "sales", columns: [{ name: "region", type: "text" }, { name: "ssn", type: "text", masked: true }] }] });
  assert.deepEqual(n.map((x) => [x.id, x.kind]), [["t:sales", "table"]]);
  assert.deepEqual(n[0].children.map((c) => [c.id, c.kind]), [["c:sales.region", "text"], ["c:sales.ssn", "masked"]]);
});

test("the Fields tree: measures first, display names, descriptions, folders, date parts, hidden left out, search words", () => {
  const offer = { tables: [
    { name: "trade", columns: [{ name: "desk", label: "Trading desk", description: "The desk that booked the trade", type: "text", folder: "Who" }, { name: "book", type: "text", folder: "Who" },
      { name: "secret", type: "text", hidden: true }, { name: "tdate", type: "date" }, { name: "cpty", type: "text", masked: true }] },
    { name: "Measures", columns: [{ name: "MTM", type: "number", role: "measure" }, { name: "Gone", type: "number", role: "measure", hidden: true }] }] };
  const n = fieldNodes(offer);
  assert.deepEqual(n.map((x) => x.id), ["t:Measures", "t:trade"], "the measures table comes first");
  assert.deepEqual(n[0].children.map((c) => c.id), ["c:Measures.MTM"], "a hidden measure is left out");
  const trade = n[1].children;
  assert.deepEqual(trade.map((c) => [c.id, c.kind]), [["f:trade/Who", "folder"], ["c:trade.tdate", "date"], ["c:trade.cpty", "masked"]], "hidden left out; the folder groups its columns; masked marked");
  assert.deepEqual(trade[0].children.map((c) => [c.id, c.label]), [["c:trade.desk", "Trading desk"], ["c:trade.book", "book"]], "the display name is the label");
  assert.equal(trade[0].children[0].marks[0].title, "The desk that booked the trade", "the description is the row's mark");
  assert.ok(/desk Trading desk The desk that booked/.test(trade[0].children[0].words), "search reads the name, the display name and the description");
  assert.deepEqual(trade[1].children.map((c) => c.id), ["p:trade.tdate.year", "p:trade.tdate.quarter", "p:trade.tdate.month", "p:trade.tdate.week", "p:trade.tdate.day"], "a date opens into its parts");
  const withH = fieldNodes({ ...offer, hierarchies: [{ name: "Desk and book", levels: ["trade.desk", "trade.book"] }, "Time"] });
  assert.deepEqual(withH.map((x) => x.id), ["t:Measures", "t:trade", "h:hierarchies"], "the model's hierarchies close the tree");
  assert.deepEqual(withH[2].children.map((x) => [x.id, x.kind]), [["h:Desk and book", "hierarchy"], ["h:Time", "hierarchy"]]);
  assert.equal(withH[2].children[0].marks[0].text, "trade.desk > trade.book", "the levels, in order");
  const idx = fieldIndex(offer);
  assert.equal(idx.has("h:Time"), false, "a hierarchy is shown, not dropped as a field");
  assert.deepEqual(idx.get("p:trade.tdate.month"), { name: "tdate.month", measure: false, date: false }, "a part is a field of its own");
  assert.deepEqual(idx.get("c:trade.tdate"), { name: "tdate", measure: false, date: true });
});

test("the Fields tree: a perspective keeps the fields and the measures it names, and only those", () => {
  const offer = { perspectives: [{ name: "Desk", title: "Desk view", fields: ["trade.desk"], measures: ["MTM"] }, { name: "NoLists" }],
    tables: [{ name: "trade", columns: [{ name: "desk", type: "text" }, { name: "book", type: "text" }] }, { name: "Measures", columns: [{ name: "MTM", type: "number", role: "measure" }, { name: "Notional", type: "number", role: "measure" }] }] };
  const ids = (p) => fieldNodes(offer, { perspective: p }).flatMap((t) => [t.id, ...t.children.map((c) => c.id)]);
  assert.deepEqual(ids("Desk"), ["t:Measures", "c:Measures.MTM", "t:trade", "c:trade.desk"]);
  assert.deepEqual(ids(""), ["t:Measures", "c:Measures.MTM", "c:Measures.Notional", "t:trade", "c:trade.desk", "c:trade.book"], "no perspective: every field");
  assert.deepEqual(ids("NoLists"), ids(""), "a perspective the offer gives no lists for narrows nothing");
  assert.deepEqual(ids("Ghost"), ids(""), "a name the offer does not list narrows nothing");
});

test("the YAML pane suggests the model's fields and measures inside a well, and nowhere else", () => {
  const offer = { perspectives: [{ name: "Desk", fields: ["trade.desk"], measures: ["MTM"] }], tables: [
    { name: "trade", columns: [{ name: "desk", label: "Trading desk", type: "text" }, { name: "book", type: "text" }, { name: "secret", type: "text", hidden: true }] },
    { name: "Measures", columns: [{ name: "MTM", type: "number", role: "measure", description: "Mark to market" }, { name: "Total, net", type: "number", role: "measure" }, { name: "Notional", type: "number", role: "measure" }] }] };
  const at = (text, word = "") => { const lines = text.split("\n"); return { text, lineNo: lines.length - 1, ch: lines[lines.length - 1].length, word }; };
  const names = (text, word, p = "") => modelCompletions(offer, p, at(text, word)).map((e) => e.name);
  const all = ["MTM", "Measures.MTM", "Measures.Notional", "Measures.Total, net", "Notional", "Total, net", "book", "desk", "trade.book", "trade.desk"];
  assert.deepEqual(names("wells:\n  values: [", "").sort(), [...all].sort(), "a flow list: every field and measure; the hidden one is left out");
  assert.equal(names("wells:\n  values: [x, MT", "MT")[0], "MTM", "the name that starts with the word comes first");
  assert.deepEqual(names("wells:\n  axis:\n    - ", "").sort(), [...all].sort(), "a block list item under a well");
  assert.deepEqual(names("wells:\n  axis: [trade.d", "trade.d"), ["trade.desk"], "a qualified word offers qualified names");
  assert.deepEqual(names("wells:\n  axis: [", "", "Desk").sort(), ["MTM", "Measures.MTM", "desk", "trade.desk"].sort(), "a perspective narrows the suggestions");
  assert.equal(modelCompletions(offer, "", at("wells:\n  values: [", "")).find((e) => e.name === "Total, net").insert, "\"Total, net\"", "a name YAML would misread is quoted");
  assert.equal(modelCompletions(offer, "", at("wells:\n  values: [", "")).find((e) => e.name === "MTM").kind, "measure");
  assert.match(modelCompletions(offer, "", at("wells:\n  values: [", "")).find((e) => e.name === "MTM").description, /Mark to market/);
  for (const t of ["title: ", "pages:\n  - ", "kind: ", "model: "]) assert.deepEqual(names(t, ""), [], `no suggestions for ${JSON.stringify(t)}`);
  assert.equal(wellAt(at("filters:\n  - field: ")), "field", "a filter's field");
});

test("a host that offers nothing says why in the Fields tree", () => {
  const n = fieldNodes({ tables: [], words: "No fields on offer: the text names no model yet." });
  assert.deepEqual(n.map((x) => [x.id, x.kind, x.label]), [["note", "note", "No fields on offer: the text names no model yet."]]);
  assert.deepEqual(fieldNodes({ tables: [] }), []);
});

test("the one bundle for classic-script hosts is current, and exports what the modules do", () => {
  const run = spawnSync("python3", [join(import.meta.dirname, "..", "..", "..", "..", "tools", "js", "build_studio.py"), "--check"], { encoding: "utf8" });
  assert.equal(run.status, 0, run.stderr);
  const src = readFileSync(join(import.meta.dirname, "..", "bundle", "drishti_rachana-studio.js"), "utf8");
  for (const name of ["startStudio", "staticFilesHost", "fakeHost", "missingMethods", "STUDIO_HOST_METHODS", "panelFacts", "fieldNodes", "insertUse"]) assert.match(src, new RegExp(`D\\.rachanaStudio = \\{[^}]*\\b${name}\\b`), name);
  assert.doesNotMatch(src, /^\s*(import|export) /m);
  const g = {}; new Function("window", "globalThis", src.replace(/\(typeof window !== "undefined" \? window : globalThis\);\s*$/, "(window);"))(g, g);
  assert.equal(typeof g.Drishti.rachanaStudio.startStudio, "function");
});

// ---- S2: the ONE writer
await import(PACK);
const DD = globalThis.Drishti.elements.designer;
const deps = { yaml, yamlRanges: DD.yamlRanges, pathAtLine: DD.pathAtLine, CommandStack: DD.CommandStack, setKey: DD.setKey, setKeyText: DD.setKeyText, removeKey: DD.removeKey, insertItem: DD.insertItem, insertItemText: DD.insertItemText, removeItem: DD.removeItem, moveItem: DD.moveItem, clampSpan: DD.clampSpan, clampHeight: DD.clampHeight, settle: DD.settle, clampRect: DD.clampRect };
const FRAGS = fragmentsOf(LIB, yaml).fragments;
const INS = { rows: { from: "sales", columns: { label: "region", value: "revenue" } }, title: "T" };

test("the Properties facts of a panel: a path of the writer's parse, what is written, nothing interpreted", () => {
  const text = "panels:\n  - id: p1\n    kind: table\n    title: Sales\n    cols: [a, b]\n    top: 5\n  - id: p2\n    kind: chart\n";
  const parse = parseSutra(text, deps), f = panelFacts(parse, "panels[0]");
  assert.deepEqual([f.id, f.path, f.index, f.kind, f.title, f.line], ["p1", "panels[0]", 0, "table", "Sales", 2]);
  assert.deepEqual(f.facts.map((x) => [x.key, x.value]), [["id", "p1"], ["kind", "table"], ["title", "Sales"], ["cols", "2 items"], ["top", "5"]]);
  assert.equal(panelFacts(parse, "panels[7]"), null);
  assert.equal(panelFacts(parse, "title"), null, "only panels");
  const bad = parseSutra("not: [valid", deps);
  assert.ok(bad.problem && bad.problem.line >= 1 && bad.doc === null);
  assert.equal(panelFacts(bad, "panels[0]"), null);
  assert.equal(valueAt(parse.doc, "panels[1].kind"), "chart");
});

test("the writer: one parse per text; selection is a path (by id, by `use:` for a fragment's panels, by line)", () => {
  const w = new SutraWriter(deps, SUTRA);
  assert.strictEqual(w.parse, w.parse, "one parse per text");
  assert.equal(w.pathOfPanel("a"), "panels[0]");
  assert.equal(w.pathOfPanel("zzz"), null);
  assert.equal(w.idOf("panels[0]"), "a");
  const t = "panels:\n  - { id: a, kind: metric }\n  - use: core/ranked-bars@2\n    as: rb\n    with: { x: 1 }\n";
  w.load(t);
  assert.equal(w.pathOfPanel("rb-bars"), null, "a panel a fragment made is placed by the compiler's source line (srcLine), never guessed from its id");
  assert.equal(w.pathOfPanel("a"), "panels[0]", "the exact written id stays for a host with no line");
  assert.equal(w.pathOfPanel("other"), null, "an unknown id selects nothing");
  w.load(t);
  assert.deepEqual(w.linesOf("panels[1]"), [3, 5]);
  assert.equal(w.pathAt(4), "panels[1]");
  assert.equal(w.pathAt(2), "panels[0]");
  assert.equal(w.pathAt(1), null);
});

test("the writer: every change is a command; undo and redo give the bytes back; typing merges; a no-op is no command", () => {
  const w = new SutraWriter(deps, SUTRA), seen = [];
  w.on((e) => { if (e.type !== "history") seen.push(e.type); });
  assert.equal(w.edit(SUTRA, "same").changed, false);
  assert.equal(w.canUndo(), false, "a no-op is no command");
  const frag = FRAGS[0], tables = tablesOf(w.text, PROJECT, yaml);
  const r = w.insertFragment(frag, INS, tables);
  assert.ok(!r.error);
  assert.equal(w.text, r.text);
  assert.ok(w.dirty);
  w.undo();
  assert.equal(w.text, SUTRA, "command + undo = the same bytes");
  assert.equal(w.dirty, false);
  w.redo();
  assert.equal(w.text, r.text, "redo = the same bytes");
  assert.deepEqual(seen.filter((x) => x !== "select"), ["edit", "undo", "edit"]);
  const t0 = w.text;
  w.edit(t0 + "# a\n", "Edit text", { mergeKey: "advanced" }); w.edit(t0 + "# ab\n", "Edit text", { mergeKey: "advanced" });
  w.undo();
  assert.equal(w.text, t0, "strokes close in time are one command");
  assert.match(w.insertFragment(frag, INS, tables).text, /core\/ranked-bars@2/);
  assert.equal(w.insertFragment(frag, INS, tables).error, undefined);
  const bad = new SutraWriter(deps, "panels: [ { id: a } ]\n");
  assert.match(bad.insertFragment(frag, INS, tables).error, /inline/);
  assert.equal(bad.canUndo(), false, "a refused insert is no command");
});

test("the writer: a text that does not read keeps the last good parse", () => {
  const w = new SutraWriter(deps, SUTRA);
  const good = w.parse;
  w.edit(SUTRA + "x: [unclosed\n", "Edit text");
  assert.ok(w.parse.problem, "the problem is named");
  assert.strictEqual(w.lastGood, good);
  w.undo();
  assert.strictEqual(w.parse.problem, null);
});

test("byte identity over the core examples: open, no-op, insert, undo, redo; the host's version token carries through open and save", async () => {
  const dir = join(import.meta.dirname, "..", "..", "..", "..", "libraries", "core", "examples");
  const files = readdirNames(dir).filter((f) => f.endsWith(".sutra.yaml"));
  assert.ok(files.length >= 20, `the corpus (${files.length})`);
  const docs = Object.fromEntries(files.map((f) => [f, readFileSync(join(dir, f), "utf8")]));
  const host = fakeHost({ documents: docs, libraries: [LIB] });
  const frag = FRAGS[0];
  for (const f of files) {
    const o = await host.open(f), w = new SutraWriter(deps, o.text);
    assert.equal(w.text, docs[f], `${f}: open is the bytes`);
    assert.equal(w.edit(o.text, "noop").changed, false);
    const r = w.insertFragment(frag, INS, tablesOf(w.text, PROJECT, yaml));
    if (!r.error) {
      w.undo(); assert.equal(w.text, docs[f], `${f}: insert + undo = the same bytes`);
      w.redo(); assert.equal(w.text, r.text, `${f}: redo`);
      w.undo();
    }
    const saved = await host.save(f, w.text, { version: o.version });
    assert.equal((await host.open(f)).text, docs[f], `${f}: open -> save with its version -> open: the same bytes`);
    assert.notEqual(saved.version, o.version);
    await assert.rejects(host.save(f, w.text, { version: o.version }), /changed since you opened it/, `${f}: a stale version is refused`);
  }
});

test("the writer: edit with `base` is refused when the text moved; change() runs a producer on the text now", () => {
  const w = new SutraWriter(deps, SUTRA);
  const base = w.text;
  assert.equal(w.edit(base + "# one\n", "one").changed, true);
  const r = w.edit(base + "# two\n", "two", { base });
  assert.match(r.error, /changed while/);
  assert.equal(w.text, base + "# one\n", "a refused edit writes nothing");
  assert.equal(w.edit(w.text + "# three\n", "three", { base: w.text }).changed, true, "base = the text now is accepted");
  const c = w.change("tag", (t, a) => ({ text: t + a.line, select: "panels[0]" }), { line: "# tag\n" });
  assert.equal(c.select, "panels[0]");
  assert.ok(w.text.endsWith("# tag\n"));
  assert.match(w.change("bad", () => ({ error: "no" })).error, /no/);
  assert.match(w.change("throws", () => { throw new Error("boom"); }).error, /boom/);
  const n = w.text; w.undo(); w.undo(); w.undo(); w.undo();
  assert.equal(w.text, SUTRA);
  w.redo(); assert.notEqual(w.text, SUTRA); void n;
});

test("insertUse keeps the document's bytes: CRLF, no final newline, BOM; commitTyped makes no phantom command", () => {
  const frag = FRAGS[0], tables = tablesOf(SUTRA, PROJECT, yaml);
  const variants = { lf: (t) => t, crlf: (t) => t.replace(/\n/g, "\r\n"), noFinal: (t) => t.replace(/\n+$/, ""), bom: (t) => "\uFEFF" + t, all: (t) => "\uFEFF" + t.replace(/\n+$/, "").replace(/\n/g, "\r\n") };
  for (const [name, f] of Object.entries(variants)) {
    const src = f(SUTRA), r = insertUse(src, frag, INS, tables, yaml, deps);
    assert.ok(!r.error, name);
    const ref = insertUse(SUTRA, frag, INS, tables, yaml, deps).text;
    assert.equal(r.text, f(ref), `${name}: the same change, in the document's own bytes`);
    assert.equal(r.text.includes("\r\n"), /crlf|all/.test(name), `${name}: line endings kept`);
    if (/crlf|all/.test(name)) assert.equal(/(^|[^\r])\n/.test(r.text), false, `${name}: no bare LF in a CRLF document`);
    assert.equal(r.text.charCodeAt(0) === 0xFEFF, /bom|all/.test(name), `${name}: BOM kept`);
    assert.equal(/\n$/.test(r.text), !/noFinal|all/.test(name), `${name}: final newline as found`);
    const w = new SutraWriter(deps, src);
    assert.ok(!w.insertFragment(frag, INS, tables).error);
    w.undo(); assert.equal(w.text, src, `${name}: insert + undo = the bytes`);
    assert.equal(w.commitTyped(w.paneText).changed, false, `${name}: the pane's own text is no phantom command`);
    assert.equal(w.canUndo(), false, `${name}: nothing new on the stack`);
  }
  const w = new SutraWriter(deps, variants.all(SUTRA));
  w.commitTyped(w.paneText + "# typed\n");
  assert.ok(w.text.startsWith("\uFEFF") && w.text.endsWith("# typed\r\n") && !/(^|[^\r])\n/.test(w.text), "typed text takes the document's CRLF and BOM");
});

// ---- S3: a painting host (Rūpaka): pages' panels, the source-line key, marks in words, save as a new item, abort
const PAGES = "rachana: 1.7\nsutra: draft\nversion: 1\nmodel: trades\npages:\n  - id: one\n    panels:\n      - { id: bar, kind: chart, wells: { axis: [a], values: [b] } }\n      - id: tab\n        kind: table\n  - id: two\n    panels:\n      - { id: other, kind: chart }\n";

test("the analytic profile: panels sit in pages; paths, lines and facts follow pages[n].panels[m]", () => {
  const w = new SutraWriter(deps, PAGES);
  assert.deepEqual(panelItems(w.parse.doc).map(([, p]) => p), ["pages[0].panels[0]", "pages[0].panels[1]", "pages[1].panels[0]"]);
  assert.equal(w.pathOfPanel("tab"), "pages[0].panels[1]");
  assert.equal(w.pathOfPanel("other"), "pages[1].panels[0]");
  assert.equal(w.pathAt(8), "pages[0].panels[0]", "the line of the item selects it (the source-line key's road)");
  assert.equal(w.pathAt(9), "pages[0].panels[1]");
  assert.equal(w.pathAt(13), "pages[1].panels[0]");
  assert.equal(w.pathAt(7), null, "the panels: line itself is no panel");
  const f = w.facts("pages[0].panels[1]");
  assert.deepEqual([f.id, f.kind, f.index, f.path], ["tab", "table", 1, "pages[0].panels[1]"]);
  assert.deepEqual(w.linesOf("pages[1].panels[0]"), [13, 13]);
});

test("a host's ViewModel: the source-line key by panel id, the marks and the unpainted panels in words", () => {
  const vm = { panels: [{ id: "bar", srcLine: 8 }, { id: "tab", srcLine: 9 }, { id: "x", kind: "table", error: "the canvas does not draw this yet" }, { id: "y", srcLine: 0 }] };
  assert.deepEqual([...lineMap(vm)], [["bar", 8], ["tab", 9]]);
  assert.equal(lineMap(null).size, 0);
  const nested = { panels: [{ id: "t", kind: "tabs", srcLine: 4, data: { options: { parts: [{ id: "x", srcLine: 6 }, { id: "y", srcLine: 7, data: { overlays: [{ id: "o", srcLine: 9 }] } }] } } }, { id: "g", srcLine: 11 }] };
  assert.deepEqual([...lineMap(nested)], [["t", 4], ["x", 6], ["y", 7], ["o", 9], ["g", 11]], "tabs, groups and overlays are walked");
  assert.equal(marksWords([{ panel: "bar", masked: ["trade.CPTY"], cut: { rows: 500, total: 1200 } }, { panel: "tab" }, { panel: "z", noAccess: ["x"], dataAsOf: { stale: true } }]),
    "bar: masked trade.CPTY; partial: first 500 of 1200 | z: no access to x; stale");
  assert.equal(marksWords([{ name: "partial", panel: "p1" }]), "p1: partial");
  assert.equal(marksWords(undefined), "");
  assert.equal(errorWords(vm), "x: the canvas does not draw this yet");
  assert.equal(errorWords({ panels: [] }), "");
});

test("the fake painting host: ViewModel and marks with panels; the abort signal; a save as a new item says its path; the port text names them", async () => {
  const host = fakeHost({ painting: true, panels: [{ id: "a", srcLine: 3 }], documents: { "old-report": PAGES }, migrated: true, saveAsNew: true });
  const ac = new AbortController();
  const p = await host.preview(PAGES, { path: "old-report" }, { signal: ac.signal });
  assert.deepEqual(p.viewModel.panels, [{ id: "a", srcLine: 3 }]);
  assert.strictEqual(host.previewSignal, ac.signal, "the signal reaches the host");
  const o = await host.open("old-report");
  assert.equal(o.migrated, true);
  const r = await host.save("old-report", PAGES + "# edited\n", { version: o.version });
  assert.deepEqual([r.saved, r.path], ["old-report-canvas", "old-report-canvas"]);
  assert.equal(host.documents.get("old-report"), PAGES, "the old item is never rewritten");
  assert.equal(host.documents.get("old-report-canvas"), PAGES + "# edited\n", "bytes in = bytes out");
  assert.equal((await host.open("old-report-canvas")).text, PAGES + "# edited\n");
  const src = readFileSync(join(import.meta.dirname, "..", "src", "studio_host.js"), "utf8");
  for (const w of ["srcLine", "previewDelay", "signal", "NEW item"]) assert.ok(src.includes(w), `the port text names ${w}`);
});

test("a read-only writer refuses every change in words and writes nothing; a copy of the host makes a new item (the fake host's readOnly and copy)", async () => {
  const w = new SutraWriter(deps, "sutra: 1\npanels: []\n");
  w.readOnly = true;
  const r = w.edit("sutra: 1\npanels: [x]\n", "Edit");
  assert.match(r.error, /read-only \(a shipped sample\): Save a copy/);
  assert.equal(w.text, "sutra: 1\npanels: []\n"); assert.equal(w.canUndo(), false);
  w.readOnly = false; assert.equal(w.edit("sutra: 1\npanels: [x]\n", "Edit").changed, true);
  const host = fakeHost({ readOnly: ["case.sutra.yaml"] });
  assert.equal((await host.open("case.sutra.yaml")).readOnly, true);
  await assert.rejects(host.save("case.sutra.yaml", "x", {}), /read-only/);
  const c = await host.save("case.sutra.yaml", "x", { copy: true });
  assert.equal(c.path, "case.sutra.yaml-copy"); assert.equal(host.documents.get(c.path), "x"); assert.equal(host.documents.get("case.sutra.yaml"), "sutra: 1\npanels: []\n");
});

test("undo goes back 200 changes (the old designer's table said 100: more, not less), and no further", () => {
  const w = new SutraWriter(deps, "sutra: 1\npanels: []\n");
  for (let i = 1; i <= 230; i++) w.edit(`sutra: 1\npanels: []\n# ${i}\n`, `Edit ${i}`);
  let n = 0;
  while (w.canUndo()) { w.undo(); n++; }
  assert.equal(n, 200);
  assert.equal(w.text, "sutra: 1\npanels: []\n# 30\n", "the 200 most recent changes were undone; the first 30 are the oldest and are let go");
  let m = 0; while (w.canRedo()) { w.redo(); m++; }
  assert.equal(m, 200); assert.equal(w.text, "sutra: 1\npanels: []\n# 230\n");
});

test("the page's note says what each question returned and how long it took: rows and time, with the other marks; a second or more in seconds", () => {
  assert.equal(marksWords([{ panel: "bars", rows: 12, ms: 140 }, { panel: "one", rows: 1 }, { panel: "slow", ms: 2300, masked: ["trade.CPTY"] }]), "bars: 12 rows in 140 ms | one: 1 row | slow: 2.3 s; masked trade.CPTY");
  assert.equal(marksWords([{ panel: "p" }]), "", "no rows, no time, no marks: nothing said");
});
