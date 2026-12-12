/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
// The Properties edits (S5): each producer writes the keys of level 1.7 and no others, keeps every other byte, and undo gives the bytes back; the Format pane is
// generated from the eight format schemas of spec/1/analytic-format and every setting it offers, set through it, reads back as the value written and is valid
// against its own schema (schema -> form -> Sutra, table-driven).
import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync, readdirSync } from "node:fs";
import { join } from "node:path";
import { createRequire } from "node:module";
import { TIER_KEYS, propertyCommands, convertVisual, visualOf, wellsOf, FIELD_WELLS, MEASURE_WELLS, FILTER_OPS, CONTROL_KINDS, PAGE_KEYS } from "../src/rachana_studio_edits.js";
import { structuralCommands } from "../src/rachana_studio_commands.js";
import { SutraWriter } from "../src/rachana_studio_writer.js";
import { PACK } from "../../rachana/test/elements_pack.mjs";
import { formatFamilies, validAgainst } from "./format_families.mjs";

const yaml = createRequire(import.meta.url)("../../../vendor/js-yaml/4.1.0/js-yaml.min.js");
await import(PACK);
const DD = globalThis.Drishti.elements.designer;
const deps = { yaml, yamlRanges: DD.yamlRanges, pathAtLine: DD.pathAtLine, CommandStack: DD.CommandStack, setKey: DD.setKey, setKeyText: DD.setKeyText, removeKey: DD.removeKey, insertItem: DD.insertItem,
  insertItemText: DD.insertItemText, removeItem: DD.removeItem, moveItem: DD.moveItem, clampSpan: DD.clampSpan, clampHeight: DD.clampHeight, settle: DD.settle, clampRect: DD.clampRect, snap: DD.snap };
const cmds = propertyCommands(deps), structural = structuralCommands(deps);
const ROOT = join(import.meta.dirname, "..", "..", "..", "..");
const KEYS = JSON.parse(readFileSync(join(ROOT, "docs", "rachana-keys.json"), "utf8"));
const keysOf = (...sections) => new Set(sections.flatMap((s) => KEYS.sections[s].keys.map((k) => k.key)));

const DOC = `# a report
rachana: 1.7
profile: analytic
sutra: demo
version: 1
model: sales
measures:
  Margin: "Revenue - Cost"   # kept
pages:
  - id: main
    title: Main
    panels:
      - id: by-desk
        kind: chart
        type: bar
        span: 6
        wells:
          axis: [sales.desk]
          values: [Revenue, Cost]
      - id: total   # the figure
        kind: metric
        wells: { values: [Revenue] }
  - id: other
    panels: []
`;
const plainOf = (t) => yaml.load(t);
const PANEL = "pages[0].panels[0]";
const run = (cmd, args, text = DOC) => { const w = new SutraWriter(deps, text), r = w.change(cmd, cmds[cmd], args); return { w, r }; };
const sameOutside = (a, b, touched) => { const keep = (t) => t.split("\n").filter((l) => !touched.some((x) => l.includes(x))); assert.deepEqual(keep(a), keep(b)); };

test("wells: add, remove and reorder a field; the other lines keep their bytes; undo gives the bytes", () => {
  let { w, r } = run("wellAdd", { path: PANEL, well: "legend", name: "sales.book" });
  assert.ok(!r.error, r.error);
  assert.deepEqual(plainOf(w.text).pages[0].panels[0].wells.legend, ["sales.book"]);
  sameOutside(DOC, w.text, ["legend", "sales.book"]);
  assert.match(plainOf(w.text).pages[0].panels[0].wells.values.join(), /Revenue,Cost/);
  w.undo(); assert.equal(w.text, DOC);
  ({ w, r } = run("wellMove", { path: PANEL, well: "values", from: 1, to: 0 }));
  assert.deepEqual(plainOf(w.text).pages[0].panels[0].wells.values, ["Cost", "Revenue"]);
  assert.match(run("wellMove", { path: PANEL, well: "values", from: 0, to: -1 }).r.error, /first already/);
  ({ w, r } = run("wellRemove", { path: PANEL, well: "values", name: "Cost" }));
  assert.deepEqual(plainOf(w.text).pages[0].panels[0].wells.values, ["Revenue"]);
  ({ w, r } = run("setWell", { path: PANEL, well: "values", names: [] }));
  assert.equal(plainOf(w.text).pages[0].panels[0].wells.values, undefined);
  assert.deepEqual(plainOf(w.text).pages[0].panels[0].wells.axis, ["sales.desk"]);
  assert.match(run("wellAdd", { path: PANEL, well: "values", name: "Cost" }).r.error, /already/);
  assert.match(run("setWell", { path: PANEL, well: "nope", names: ["x"] }).r.error, /not a well/);
  // a well of an inline panel is written whole (the one line); the panel keeps its place
  ({ w, r } = run("wellAdd", { path: "pages[0].panels[1]", well: "target", name: "Budget" }));
  assert.ok(!r.error, r.error);
  assert.deepEqual(plainOf(w.text).pages[0].panels[1].wells, { values: ["Revenue"], target: ["Budget"] });
  assert.match(w.text, /- id: total   # the figure/, "the comment on the panel's own line stays");
});

test("a visual converted keeps the wells the new visual takes and lists what it drops; the panel's id, title and place stay", () => {
  const visuals = [{ id: "bar", panel: { kind: "chart", type: "bar", horizontal: true }, wells: ["axis", "legend", "split", "values", "details"] }, { id: "column", panel: { kind: "chart", type: "bar" }, wells: ["axis", "legend", "split", "values", "details"] },
    { id: "card", panel: { kind: "metric" }, wells: ["values", "target"] }, { id: "matrix", panel: { kind: "pivot" }, wells: ["rows", "columns", "values"] }];
  const panel = plainOf(DOC).pages[0].panels[0];
  assert.equal(visualOf(panel, visuals).id, "column");
  assert.equal(visualOf({ ...panel, horizontal: true }, visuals).id, "bar");
  assert.equal(visualOf({ kind: "nope" }, visuals), null);
  const c = convertVisual(panel, visuals[3]);
  assert.deepEqual(c.spec, { kind: "pivot", wells: { values: ["Revenue", "Cost"] } });
  assert.deepEqual(c.dropped, [{ what: "the axis well", names: ["sales.desk"] }]);
  const w = new SutraWriter(deps, DOC), r = w.change("Convert", structural.retype, { path: PANEL, spec: c.spec });
  assert.ok(!r.error, r.error);
  const p = plainOf(w.text).pages[0].panels[0];
  assert.deepEqual([p.id, p.kind, p.span, p.type, p.wells], ["by-desk", "pivot", 6, undefined, { values: ["Revenue", "Cost"] }]);
  w.undo(); assert.equal(w.text, DOC);
  const none = convertVisual(panel, { id: "text", panel: { kind: "markdown" }, wells: [] });
  assert.equal(none.dropped.length, 2);
  const w2 = new SutraWriter(deps, DOC); w2.change("Convert", structural.retype, { path: PANEL, spec: none.spec });
  assert.equal(plainOf(w2.text).pages[0].panels[0].wells, undefined, "no wells left: the key goes");
  assert.deepEqual(convertVisual({ ...panel, format: { stacked: true, labels: true } }, visuals[2], ["labels"]).dropped.at(-1), { what: "format settings", names: ["stacked"] });
});

test("top N and sort: limit 1 to 100000 and sort { by, desc }; a list or parameter sort is left to Advanced", () => {
  let { w, r } = run("setTop", { path: PANEL, n: 10, by: "Revenue", desc: true });
  assert.ok(!r.error, r.error);
  assert.deepEqual([plainOf(w.text).pages[0].panels[0].limit, plainOf(w.text).pages[0].panels[0].sort], [10, { by: "Revenue", desc: true }]);
  const again = new SutraWriter(deps, w.text); again.change("x", cmds.setTop, { path: PANEL, n: null, by: "" });
  assert.equal(again.text, DOC, "limit and sort taken out: the original bytes");
  assert.match(run("setTop", { path: PANEL, n: 0 }).r.error, /1 to 100000/);
  assert.match(run("setTop", { path: PANEL, n: 1.5 }).r.error, /whole number/);
  const listed = DOC.replace("        span: 6\n", "        span: 6\n        sort: [Revenue, Cost]\n");
  assert.match(run("setTop", { path: PANEL, by: "Cost" }, listed).r.error, /Advanced/);
});

test("filters at the document, a page and a panel: one list each; a filter the language refuses is refused in words", () => {
  const f = [{ field: "sales.desk", op: "in", values: ["A", "B"] }, { field: "sales.qty", op: "between", values: [1, "10"] }, { field: "sales.tag", op: "is-null" }, { field: "sales.desk", op: "top", n: 5, by: "Revenue" }];
  for (const [path, at] of [["", (d) => d], ["pages[0]", (d) => d.pages[0]], [PANEL, (d) => d.pages[0].panels[0]]]) {
    const { w, r } = run("setFilters", { path, filters: f });
    assert.ok(!r.error, `${path}: ${r.error}`);
    assert.deepEqual(at(plainOf(w.text)).filters, [{ field: "sales.desk", op: "in", values: ["A", "B"] }, { field: "sales.qty", op: "between", values: [1, 10] }, { field: "sales.tag", op: "is-null" }, { field: "sales.desk", op: "top", n: 5, by: "Revenue" }]);
    const gone = new SutraWriter(deps, w.text); gone.change("x", cmds.setFilters, { path, filters: [] });
    assert.equal(gone.text, DOC, `${path}: an empty list takes the key out, the original bytes`);
  }
  for (const [bad, words] of [[{ field: "a", op: "between", values: [1] }, /two values/], [{ field: "a", op: "is-null", values: [1] }, /no values/], [{ field: "a", op: "top", n: 0, by: "R" }, /1 to 1000/], [{ field: "a", op: "zip", values: [1] }, /not an operator/], [{ field: "", op: "eq", values: [1] }, /needs a field/], [{ field: "a", op: "eq" }, /at least one value/]])
    assert.match(run("setFilters", { path: "", filters: [bad] }).r.error, words);
  assert.ok(FILTER_OPS.includes("top"));
});

test("controls: at most 12, an id of letters, digits and _, unique, never ctl; the keys written are the control's own", () => {
  const { w, r } = run("setControls", { controls: [{ id: "desk", kind: "dropdown", label: "Desk", field: "sales.desk", default: "all" }, { id: "when", kind: "relative-date", scope: "report" }] });
  assert.ok(!r.error, r.error);
  assert.deepEqual(plainOf(w.text).controls, [{ id: "desk", kind: "dropdown", label: "Desk", field: "sales.desk", default: "all" }, { id: "when", kind: "relative-date", scope: "report" }]);
  assert.match(run("setControls", { controls: [{ id: "ctl", kind: "dropdown" }] }).r.error, /reserved/);
  assert.match(run("setControls", { controls: [{ id: "a", kind: "dropdown" }, { id: "a", kind: "date" }] }).r.error, /twice/);
  assert.match(run("setControls", { controls: [{ id: "1a", kind: "dropdown" }] }).r.error, /letter/);
  assert.match(run("setControls", { controls: [{ id: "a", kind: "nope" }] }).r.error, /kind/);
  assert.match(run("setControls", { controls: Array.from({ length: 13 }, (_, i) => ({ id: `c${i}`, kind: "search" })) }).r.error, /at most 12/);
  assert.ok(CONTROL_KINDS.includes("date-range"));
});

test("perspective: the document names the perspective of the model it reads; none removes it; undo gives the bytes", () => {
  let { w, r } = run("setPerspective", { name: "Desk view" });
  assert.equal(plainOf(w.text).perspective, "Desk view");
  assert.ok(w.text.includes("# kept") && w.text.includes("# the figure"), "every other byte stays");
  ({ w, r } = run("setPerspective", { name: "" }));
  assert.equal(plainOf(w.text).perspective, undefined);
  assert.match(run("setPerspective", { name: "a\nb" }).r.error, /one line of 1 to 64 characters/);
  const off = new SutraWriter(deps, DOC); off.change("x", cmds.setPerspective, { name: "Desk view" }); off.undo();
  assert.equal(off.text, DOC);
});

test("interactions: the page words, the way brushes combine, and a panel's interact (none, or brush/by/group/as/to)", () => {
  let { w, r } = run("setPageLink", { path: "", word: "filter" });
  assert.equal(plainOf(w.text).interact, "filter");
  ({ w, r } = run("setPageLink", { path: "pages[0]", word: "highlight" }));
  assert.equal(plainOf(w.text).pages[0].interact, "highlight");
  assert.match(run("setPageLink", { path: "", word: "lasso" }).r.error, /one of filter, highlight, none/);
  ({ w, r } = run("setSelectionMode", { word: "single" }));
  assert.equal(plainOf(w.text).selection, "single");
  ({ w, r } = run("setPanelLink", { path: PANEL, none: true }));
  assert.equal(plainOf(w.text).pages[0].panels[0].interact, "none");
  ({ w, r } = run("setPanelLink", { path: PANEL, brush: "pick", by: ["sales.desk"], group: "risk", as: "highlight", to: { total: "none" } }));
  assert.deepEqual(plainOf(w.text).pages[0].panels[0].interact, { brush: "pick", by: ["sales.desk"], group: "risk", as: "highlight", to: { total: "none" } });
  const off = new SutraWriter(deps, w.text); off.change("x", cmds.setPanelLink, { path: PANEL });
  assert.equal(off.text, DOC);
  for (const [a, words] of [[{ brush: "lasso" }, /brush is one of/], [{ as: "none" }, /filter or highlight/], [{ group: "Risk!" }, /lower case/], [{ to: { ghost: "none" } }, /no panel/], [{ to: { total: "dim" } }, /filter, highlight or none/]])
    assert.match(run("setPanelLink", { path: PANEL, ...a }).r.error, words);
});

test("page settings: title, layout, tooltip and drill-target; the id is never changed", () => {
  let { w } = run("setPageKey", { path: "pages[0]", key: "title", value: "Overview" });
  assert.equal(plainOf(w.text).pages[0].title, "Overview");
  ({ w } = run("setPageKey", { path: "pages[1]", key: "layout", value: "statement" }));
  assert.equal(plainOf(w.text).pages[1].layout, "statement");
  ({ w } = run("setPageKey", { path: "pages[1]", key: "tooltip", value: true }));
  assert.equal(plainOf(w.text).pages[1].tooltip, true);
  ({ w } = run("setPageKey", { path: "pages[1]", key: "drill-target", value: ["sales.desk"] }));
  assert.deepEqual(plainOf(w.text).pages[1]["drill-target"], ["sales.desk"]);
  assert.match(run("setPageKey", { path: "pages[0]", key: "id", value: "x" }).r.error, /not a page setting/);
  assert.match(run("setPageKey", { path: "pages[0]", key: "layout", value: "wall" }).r.error, /layout is one of/);
  assert.match(run("setPageKey", { path: "pages[7]", key: "title", value: "x" }).r.error, /no page/);
  const cleared = new SutraWriter(deps, run("setPageKey", { path: "pages[1]", key: "layout", value: "board" }).w.text);
  cleared.change("x", cmds.setPageKey, { path: "pages[1]", key: "layout", value: "" });
  assert.equal(cleared.text, DOC);
});

test("report-only measures: name: expression, a mapping when it has a format or a description; the comment on a line stays", () => {
  let { w, r } = run("setMeasure", { name: "Net", expr: "Revenue - Cost" });
  assert.ok(!r.error, r.error);
  assert.deepEqual(plainOf(w.text).measures, { Margin: "Revenue - Cost", Net: "Revenue - Cost" });
  assert.match(w.text, /Margin: "Revenue - Cost"   # kept/);
  ({ w } = run("setMeasure", { name: "Margin", expr: "Revenue * 0.2", format: "pct", description: "a fifth" }));
  assert.deepEqual(plainOf(w.text).measures.Margin, { expr: "Revenue * 0.2", format: "pct", description: "a fifth" });
  ({ w } = run("removeMeasure", { name: "Margin" }));
  assert.equal(plainOf(w.text).measures, undefined, "the last measure takes `measures` with it");
  assert.match(run("setMeasure", { name: "9x", expr: "1" }).r.error, /name is a letter/);
  assert.match(run("setMeasure", { name: "A", expr: " " }).r.error, /needs its expression/);
  const none = new SutraWriter(deps, DOC.replace(/measures:\n  Margin.*\n/, ""));
  none.change("x", cmds.setMeasure, { name: "Net", expr: "Revenue - Cost" });
  assert.deepEqual(plainOf(none.text).measures, { Net: "Revenue - Cost" });
});

test("a report measure may not take the name of a measure of the model: DRS-9154, in words, nothing written", () => {
  const { w, r } = run("setMeasure", { name: "Total revenue", expr: "sum(Revenue)", modelMeasures: ["Total revenue", "Cost"] });
  assert.match(r.error, /^DRS-9154: 'Total revenue' is a measure of the model: a report's own measure takes another name$/);
  assert.equal(w.text, DOC, "a refused change writes nothing");
  assert.ok(!run("setMeasure", { name: "Total revenue 2", expr: "sum(Revenue)", modelMeasures: ["Total revenue"] }).r.error, "another name is fine");
});

test("drill: a panel's hierarchy and its drill-to page and field; a page that is not in the Sutra is refused; one undo gives the bytes back", () => {
  let { w, r } = run("setDrill", { path: PANEL, hierarchy: "Desk and book" });
  assert.ok(!r.error, r.error);
  assert.equal(plainOf(w.text).pages[0].panels[0].hierarchy, "Desk and book");
  sameOutside(DOC, w.text, ["hierarchy"]);
  w.undo(); assert.equal(w.text, DOC);
  ({ w, r } = run("setDrill", { path: PANEL, page: "other", field: "sales.desk" }));
  assert.ok(!r.error, r.error);
  assert.deepEqual(plainOf(w.text).pages[0].panels[0]["drill-to"], { page: "other", field: "sales.desk" });
  ({ w, r } = run("setDrill", { path: PANEL, field: "sales.book" }, w.text));
  assert.deepEqual(plainOf(w.text).pages[0].panels[0]["drill-to"], { page: "other", field: "sales.book" }, "the field changes, the page stays");
  ({ w, r } = run("setDrill", { path: PANEL, page: "" }, w.text));
  assert.equal(plainOf(w.text).pages[0].panels[0]["drill-to"], undefined, "no page: drill-to goes");
  assert.match(run("setDrill", { path: PANEL, page: "nowhere" }).r.error, /nowhere is no page of this Sutra/);
  assert.match(run("setDrill", { path: PANEL, field: "x" }).r.error, /set the page a click opens first/);
  assert.match(run("setDrill", { path: PANEL, hierarchy: "a: b" }).r.error, /name the model gives it/);
  ({ w } = run("setDrill", { path: PANEL, hierarchy: "H" })); ({ w } = run("setDrill", { path: PANEL, hierarchy: "" }, w.text));
  assert.equal(plainOf(w.text).pages[0].panels[0].hierarchy, undefined);
});

const RENAME_DOC = `rachana: 1.7
profile: analytic
sutra: demo
version: 1
model: sales
pages:
  - id: main
    title: Main
    phone: { order: [by-desk, total], hide: [total], wide: [by-desk], span: { total: 6 } }
    panels:
      - id: by-desk   # the bars
        kind: chart
        interact: { to: { total: highlight } }
        drill-to: { page: detail }
      - id: total
        kind: metric
        tooltip: detail
  - id: detail
    title: Detail
    panels: []
`;
test("rename an id and follow it: the phone lists, a brush's targets, a tooltip and a drill-through; the comment on the line stays; one undo gives the bytes back", () => {
  let { w, r } = run("renameId", { path: "pages[0].panels[1]", id: "figure" }, RENAME_DOC);
  assert.ok(!r.error, r.error);
  const d = plainOf(w.text).pages[0];
  assert.equal(d.panels[1].id, "figure");
  assert.deepEqual(d.phone, { order: ["by-desk", "figure"], hide: ["figure"], wide: ["by-desk"], span: { figure: 6 } });
  assert.deepEqual(d.panels[0].interact, { to: { figure: "highlight" } });
  assert.match(w.text, /- id: by-desk   # the bars/, "an untouched line keeps its comment");
  w.undo(); assert.equal(w.text, RENAME_DOC);
  ({ w, r } = run("renameId", { path: "pages[1]", id: "drill-page" }, RENAME_DOC));
  assert.ok(!r.error, r.error);
  const e = plainOf(w.text).pages;
  assert.equal(e[1].id, "drill-page"); assert.deepEqual(e[0].panels[0]["drill-to"], { page: "drill-page" }); assert.equal(e[0].panels[1].tooltip, "drill-page");
});

test("rename an id: a taken or a badly written id, and a place the editor does not follow, are refused in words and nothing is written", () => {
  assert.match(run("renameId", { path: "pages[0].panels[1]", id: "by-desk" }, RENAME_DOC).r.error, /by-desk is already an id/);
  assert.match(run("renameId", { path: "pages[0].panels[1]", id: "Bad Id" }, RENAME_DOC).r.error, /lower case letters, digits and -/);
  const odd = RENAME_DOC.replace("        tooltip: detail\n", "        tooltip: detail\n        on: { click: { effect: goto-page, to: total } }\n");
  const { w, r } = run("renameId", { path: "pages[0].panels[1]", id: "figure" }, odd);
  assert.match(r.error, /^total is also named at pages\[0\]\.panels\[1\]\.on\.click\.to.*change those in Advanced first/);
  assert.equal(w.text, odd);
});

test("no key is invented: every key the producers write is a key of level 1.7 (rachana-keys.json, SPEC 2.14.2)", () => {
  const panelKeys = keysOf("panel", "analytic.panel"), docKeys = keysOf("sutra", "analytic");
  for (const k of ["wells", "sort", "limit", "format", "filters", "interact", "hierarchy", "drill-to"]) assert.ok(panelKeys.has(k), `panel key ${k}`);
  for (const k of ["filters", "controls", "interact", "selection", "measures", "pages"]) assert.ok(docKeys.has(k), `document key ${k}`);
  const spec = readFileSync(join(ROOT, "spec", "1", "LEVEL-1.6.md"), "utf8"), page = spec.slice(spec.indexOf("#### 2.14.2"), spec.indexOf("#### 2.14.3"));
  for (const k of ["title", "layout", "tooltip", "drill-target"]) assert.ok(page.includes(`| \`${k}\` |`) && PAGE_KEYS.includes(k), `page key ${k}`);
  for (const k of PAGE_KEYS.filter((x) => x !== "interact")) assert.ok(page.includes(`\`${k}\``), `PAGE_KEYS ${k} is in 2.14.2`);
  assert.ok(readFileSync(join(ROOT, "spec", "1", "LEVEL-1.7.md"), "utf8").includes("`interact`"), "interact on a page is 2.15.1");
  const wellSpec = spec.slice(spec.indexOf("**Wells.**"), spec.indexOf("**Wells.**") + 420);
  for (const w of [...FIELD_WELLS, ...MEASURE_WELLS]) assert.ok(new RegExp("[`,\\s]" + w + "[`,\\s]").test(wellSpec), `well ${w}`);
  const filt = spec.slice(spec.indexOf("#### 2.14.4"), spec.indexOf("#### 2.14.5"));
  for (const o of FILTER_OPS) assert.ok(new RegExp("[`,\\s]" + o + "[`,\\s.]").test(filt), `op ${o}`);
});

// ---- the Format pane over the eight schemas
const families = formatFamilies(yaml, join(ROOT, "spec", "1", "analytic-format"));
const sample = (f) => {
  if (f["x-rules"] === "rules") return [{ type: "gradient", apply: "Revenue", min: "#112233", max: "#445566" }, { type: "icons", apply: "Revenue", icons: "traffic", thresholds: [1, 5] }, { type: "values", apply: "Region", colours: { EMEA: "#112233" } }];
  if (f["x-rules"] === "conditional") return [{ measure: "Revenue", op: "lt", value: 1, colour: "#112233" }];
  if (f["x-json"]) return f.__type === "array" ? "[\"a\"]" : /series|Colour per/.test(f.title) ? "{\"Revenue\": \"#112233\"}" : "{}";
  if (f.type === "boolean") return true;
  if (f.type === "object") { const k = Object.keys(f.properties)[0]; return { [k]: sample(f.properties[k]) }; }
  if (f.type === "array") return [f.items.enum[0]];
  if (f.enum) return f.enum[0];
  if (f.type === "integer" || f.type === "number") return f.minimum !== undefined ? f.minimum : 1;
  if (f.pattern && /0-9a-fA-F/.test(f.pattern)) return "#112233";
  return "text";
};

test("there are eight format families", () => { assert.deepEqual(Object.keys(families).sort(), ["card", "chart", "code", "matrix", "other-chart", "slicer", "static", "table"]); });

for (const [name, fam] of Object.entries(families)) {
  test(`format family ${name}: every setting of every visual type, through the form, is the value written, valid against the schema, and takes the original bytes back when cleared`, () => {
    let settings = 0;
    for (const type of fam.types) {
      const sections = DD.formatSections(fam, type);
      assert.ok(sections.length, `${name}/${type} has sections`);
      for (const sec of sections) for (const key of Object.keys(sec.schema.properties)) {
        const field = { ...sec.schema.properties[key], __type: fam.properties[key] && fam.properties[key].type }, value = sample(field);
        const values = { [key]: value }, ch = DD.formatChange(sec, key, value, values);
        assert.ok(!ch.problem, `${name}/${type}/${key}: ${ch.problem}`);
        const w = new SutraWriter(deps, DOC), r = w.change("Format", cmds.setFormat, { path: PANEL, key: ch.key, value: ch.value });
        assert.ok(!r.error, `${name}/${type}/${key}: ${r.error}`);
        const written = plainOf(w.text).pages[0].panels[0].format;
        assert.deepEqual(written[ch.key], ch.value, `${name}/${type}/${key} reads back`);
        const problems = validAgainst(fam, type, written);
        assert.deepEqual(problems, [], `${name}/${type}/${key}: ${problems.join("; ")}`);
        assert.deepEqual(DD.formatValues(written, sec)[key] !== undefined, true, `${name}/${type}/${key} goes back into the form`);
        const off = w.change("Clear", cmds.setFormat, { path: PANEL, key: ch.key, value: undefined });
        assert.ok(!off.error, off.error);
        assert.equal(w.text, DOC, `${name}/${type}/${key}: cleared, the original bytes`);
        w.undo(); w.undo(); assert.equal(w.text, DOC);
        settings++;
      }
    }
    assert.ok(settings > 0);
  });
}

test("conditional formats (row 5): rules and conditional are drawn by Elements' rules editor, hold the list the key holds, and are written one command per change", () => {
  const env = { measures: ["Revenue"], fields: ["Region"], modelMeasures: ["Revenue", "Margin"] };
  for (const name of ["chart", "table", "matrix"]) {
    const fam = families[name];
    for (const type of fam.types) {
      const secs = DD.formatSections(fam, type, env), sec = secs.find((x) => x.schema.properties.rules);
      if (!sec) { assert.ok(name === "chart" && !["bar", "column"].includes(type), `${name}/${type} has the rules`); continue; }   // a chart takes them on bars and columns
      const rules = sec.schema.properties.rules;
      assert.equal(rules.widget, "drishti-rules");
      assert.equal(rules.options.control, "rules");
      assert.deepEqual(rules.options.measures, ["Revenue"]);
      assert.deepEqual(rules.options.fields, ["Region"]);
      assert.ok(!sec.json.includes("rules") && !sec.json.includes("conditional"), "neither is JSON text");
      if (sec.schema.properties.conditional) assert.equal(sec.schema.properties.conditional.options.control, "conditional");
    }
  }
  const sec = DD.formatSections(families.table, "table", env).find((x) => x.schema.properties.rules);
  const noShort = (f) => DD.formatSections(families.table, "table", { ...env, format: f }).flatMap((x) => Object.keys(x.schema.properties)).includes("conditional");
  assert.equal(noShort({}), false, "the short form is not offered for a panel that has none");
  assert.equal(noShort({ conditional: [{ measure: "Revenue", op: "lt", value: 0, colour: "#b3261e" }] }), true, "and is for a panel that has it");
  const list = [{ type: "rule", apply: "Revenue", op: "between", value: 1, to: 9, colour: "#b3261e", background: "#ffffff" }, { type: "icons", apply: "Revenue", icons: "arrows", thresholds: [0, 100], reverse: true }];
  const ch = DD.formatChange(sec, "rules", list, { rules: list });
  assert.deepEqual(ch, { key: "rules", value: list }, "the list in the editor is the value written");
  const w = new SutraWriter(deps, DOC);
  assert.ok(!w.change("Format rules", cmds.setFormat, { path: PANEL, key: ch.key, value: ch.value }).error);
  assert.deepEqual(plainOf(w.text).pages[0].panels[0].format.rules, list);
  assert.deepEqual(validAgainst(families.table, "table", plainOf(w.text).pages[0].panels[0].format), []);
  assert.deepEqual(DD.formatValues(plainOf(w.text).pages[0].panels[0].format, sec).rules, list, "and it goes back into the editor as it is");
  const removed = DD.formatChange(sec, "rules", [], { rules: [] });
  assert.deepEqual(removed, { key: "rules", value: undefined });
  assert.ok(!w.change("Format rules", cmds.setFormat, { path: PANEL, key: "rules", value: undefined }).error);
  assert.equal(w.text, DOC, "the last rule removed takes the key away to the original bytes");
});

test("a format written inline `format: { a: 1 }` takes a new key (the one key is replaced whole); a setting of a nested object is merged into it", () => {
  const inline = DOC.replace("        span: 6\n", "        span: 6\n        format: { stacked: true }\n");
  let { w, r } = run("setFormat", { path: PANEL, key: "labels", value: true }, inline);
  assert.ok(!r.error, r.error);
  assert.deepEqual(plainOf(w.text).pages[0].panels[0].format, { stacked: true, labels: true });
  const nested = DOC.replace("        span: 6\n", "        span: 6\n        format:\n          valueAxis: { min: 1 }\n");
  ({ w, r } = run("setFormat", { path: PANEL, key: "valueAxis", value: { min: 1, log: true } }, nested));
  assert.deepEqual(plainOf(w.text).pages[0].panels[0].format, { valueAxis: { min: 1, log: true } });
  assert.ok(wellsOf(plainOf(DOC).pages[0].panels[0]).values.length === 2);
});

// ---- the phone and tablet tiers of a page (SPEC 2.14.2): order, hide, span, wide; default and summary for the phone
test("tiers: every key of the phone and the tablet is written under the page, checked against the page's panels, and taken out again to the original bytes", () => {
  const cases = [["phone", "order", ["total", "by-desk"]], ["phone", "hide", ["total"]], ["phone", "span", { "by-desk": 12 }], ["phone", "wide", ["by-desk"]], ["phone", "default", "by-desk"], ["phone", "summary", "Revenue"],
    ["tablet", "order", ["total", "by-desk"]], ["tablet", "hide", ["by-desk"]], ["tablet", "span", { total: 6 }], ["tablet", "wide", ["total"]]];
  for (const [tier, key, value] of cases) {
    const { w, r } = run("setTier", { path: "pages[0]", tier, key, value });
    assert.ok(!r.error, `${tier}.${key}: ${r.error}`);
    assert.deepEqual(plainOf(w.text).pages[0][tier][key], value, `${tier}.${key}`);
    assert.deepEqual(plainOf(w.text).pages[1], { id: "other", panels: [] }, "the other page is untouched");
    assert.equal(w.change("Clear", cmds.setTier, { path: "pages[0]", tier, key, value: undefined }).error, undefined);
    assert.equal(w.text, DOC, `${tier}.${key}: cleared, the original bytes (the empty tier goes with its last key)`);
    w.undo(); w.undo(); assert.equal(w.text, DOC);
  }
  assert.deepEqual(TIER_KEYS, ["order", "hide", "span", "wide"]);
  assert.match(run("setTier", { path: "pages[0]", tier: "phone", key: "hide", value: ["nope"] }).r.error, /which is not on the page/);
  assert.match(run("setTier", { path: "pages[0]", tier: "phone", key: "span", value: { total: 13 } }).r.error, /1 to 12/);
  assert.match(run("setTier", { path: "pages[0]", tier: "tablet", key: "default", value: "x" }).r.error, /not a tablet setting/);
  assert.match(run("setTier", { path: "pages[0]", tier: "watch", key: "hide", value: [] }).r.error, /phone or tablet/);
  assert.match(run("setTier", { path: "pages[5]", tier: "phone", key: "hide", value: [] }).r.error, /there is no page/);
  // two keys of one tier share the one map
  const w = new SutraWriter(deps, DOC);
  w.change("a", cmds.setTier, { path: "pages[0]", tier: "phone", key: "hide", value: ["total"] }); w.change("b", cmds.setTier, { path: "pages[0]", tier: "phone", key: "wide", value: ["by-desk"] });
  assert.deepEqual(plainOf(w.text).pages[0].phone, { hide: ["total"], wide: ["by-desk"] });
});
