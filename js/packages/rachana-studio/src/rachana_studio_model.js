// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Rachana Studio's model: plain functions, no DOM, run in the page and in Node (the unit tests). It reads the typed parameters of a
// library's fragments (the YAML reader is handed in: js-yaml in the page), makes the form schema of a fragment's parameters (Drishti
// Elements' Form takes it), turns the form's values into the `use:` block, and puts that block into the Sutra's text. The meaning of
// a Sutra stays the compiler bundle's: nothing here parses a Sutra beyond finding its `data:` names, and the result is checked by
// the bundle like any text.

const FRAGMENT = /(?:^|\/)fragments\/([\w-]+)\.v(\d+)\.fragment\.yaml$/;
const VALUE_TYPES = new Set(["text", "number", "integer", "decimal", "boolean", "date", "datetime", "duration", "money"]);

/** The base golden view of a fragment (`goldens/<name>.viewmodel.json`, never the `-full` one) from the library's files: the parsed JSON, or null (a file that does not parse is also reported in `skipped`). */
function goldenOf(lib, name, skipped) {
  const want = `goldens/${name}.viewmodel.json`, key = Object.keys(lib.files).find((k) => k === want || k.endsWith(`/${want}`));
  if (key === undefined) return null;
  try { return JSON.parse(lib.files[key]); } catch (e) { skipped.push(`${key}: ${e.message.split("\n")[0]}`); return null; }
}

/** Whether a fragment answers a search: every word of `q` (case-insensitive) is found in its name, summary, description, use-when, tags or keywords. */
export function matches(frag, q) {
  const text = [frag.name, frag.summary, frag.description, ...(frag.useWhen || []), ...(frag.tags || []), ...(frag.keywords || [])].join(" ").toLowerCase();
  return String(q || "").toLowerCase().split(/\s+/).filter(Boolean).every((w) => text.includes(w));
}

/** The typed fragments of one library (as the server sends it: {name, version, files}): the highest major of each name. */
export function fragmentsOf(lib, yaml) {
  const best = new Map(), skipped = [];
  for (const [path, text] of Object.entries(lib.files)) {
    const m = path.match(FRAGMENT);
    if (!m) continue;
    let doc;
    try { doc = yaml.load(text); } catch (e) { skipped.push(`${path}: ${e.message.split("\n")[0]}`); continue; }
    const params = doc && doc.params;
    if (!params || typeof params !== "object" || !Object.values(params).every((v) => v && typeof v === "object" && v.type)) { skipped.push(`${path}: not in the typed form`); continue; }
    const major = Number(m[2]);
    if (!best.has(m[1]) || best.get(m[1]).major < major) {
      const d = (doc && doc.doc) || {};
      best.set(m[1], { library: lib.name, version: lib.version, name: m[1], major, summary: d.summary || "", description: d.description || "",
        category: d.category || "", tags: d.tags || [], useWhen: Array.isArray(d["use-when"]) ? d["use-when"] : [], keywords: Array.isArray(d.keywords) ? d.keywords : [],
        example: d.example && d.example.with && typeof d.example.with === "object" ? d.example.with : {}, golden: goldenOf(lib, m[1], skipped), params });
    }
  }
  return { fragments: [...best.values()].sort((a, b) => a.category.localeCompare(b.category) || a.name.localeCompare(b.name)), skipped };
}

/** The tables a Sutra can hand a fragment: its `data:` entries (columns from the project's data file or the rows written inline) and
 * the project's other data files (declared when the fragment is inserted). [{name, columns:[{name,type}], declared}] */
export function tablesOf(text, project, yaml) {
  const out = [], byName = new Map(project.map((t) => [t.name, t]));
  let doc = null;
  try { doc = yaml.load(text); } catch { doc = null; }
  const data = doc && typeof doc === "object" && doc.data && typeof doc.data === "object" ? doc.data : {};
  for (const [name, e] of Object.entries(data)) {
    let columns = [];
    if (e && e.table && byName.has(e.table)) columns = byName.get(e.table).columns;
    else if (e && Array.isArray(e.rows) && e.rows[0] && typeof e.rows[0] === "object")
      columns = Object.keys(e.rows[0]).map((n) => ({ name: n, type: e.rows.every((r) => typeof r[n] === "number") ? "number" : "text" }));
    out.push({ name, columns, declared: true });
  }
  const used = new Set(Object.values(data).map((e) => e && e.table));
  for (const t of project) if (!out.some((o) => o.name === t.name) && !used.has(t.name)) out.push({ name: t.name, columns: t.columns, declared: false });
  return out;
}

const NUMERIC = new Set(["number", "integer", "decimal", "money"]);
/** The conditions of a filter row. */
export const WHERE_OPS = ["==", "!=", ">", ">=", "<", "<="];
/** The conditions a column of this type takes: all six for a number, `==` and `!=` for the rest. */
export const opsFor = (type) => (NUMERIC.has(String(type || "")) ? WHERE_OPS : ["==", "!="]);

/** The filter rows (`[{column, op, value}]`) of a table parameter as the text of a `where:`: numbers bare, text and dates as `'v'`, joined by `and`. {text} (empty with no rows) or {error}. */
export function whereText(rows, columns) {
  const parts = [];
  for (const r of rows || []) {
    if (!r || !r.column) continue;
    const col = columns.find((c) => c.name === r.column);
    if (!col) return { error: `${r.column} is not a column of the table` };
    const op = r.op || "==", value = String(r.value ?? "");
    if (!opsFor(col.type).includes(op)) return { error: `${r.column} takes only == and !=` };
    if (NUMERIC.has(col.type)) {
      if (!/^-?\d+(\.\d+)?$/.test(value.trim())) return { error: `${r.column} takes a number` };
      parts.push(`${r.column} ${op} ${value.trim()}`);
    } else {
      if (value.includes("'")) return { error: "a quote cannot be used in a filter here; write it in Advanced" };
      parts.push(`${r.column} ${op} '${value}'`);
    }
  }
  return { text: parts.join(" and ") };
}

/** The parameter types whose value is a structure (a list of records, events, actions, a form, a phone tier): typed as YAML text in the form, read as YAML by `withOf`. */
const STRUCTURED = /^(emits|actions|form|steps|phone|pivot|record\{|list<record)/, PREFILLED = /^(emits|actions|form|steps|pivot|list<record)/;
/** A `columns` parameter that wants only column NAMES (`levels: [REGION, COUNTRY]`), told by the fragment's own example. */
const nameList = (frag, name) => frag.params[name].type === "columns" && Array.isArray((frag.example || {})[name]) && frag.example[name].every((x) => typeof x === "string");

const words = (s) => String(s).replace(/[-_]/g, " ").replace(/^./, (c) => c.toUpperCase());
const sameName = (a, b) => a.toLowerCase().replace(/[^a-z0-9]/g, "") === b.toLowerCase().replace(/[^a-z0-9]/g, "");

/** A proposed mapping of a table parameter's columns onto a table's: the same name, else the first unused column of the type. */
export function proposeMapping(want, columns) {
  const used = new Set(), out = {};
  for (const [key, spec] of Object.entries(want)) { const c = columns.find((x) => sameName(x.name, key)); if (c) { out[key] = c.name; used.add(c.name); } }
  for (const [key, spec] of Object.entries(want)) {
    if (out[key] || spec.optional) continue;
    const c = columns.find((x) => !used.has(x.name) && (spec.type === "number" ? x.type === "number" : x.type !== "number"));
    if (c) { out[key] = c.name; used.add(c.name); }
  }
  return out;
}

/** The first table-typed parameter's chosen table name in the values, if any (the `id` parameters name columns of it). */
function chosenTable(frag, values) {
  for (const [name, p] of Object.entries(frag.params)) if (p.type === "table" && values[name] && values[name].from) return values[name].from;
  return null;
}

/** The form of a fragment's parameters: {schema, values}. `values` are the form's current values (or none: the proposals). */
export function formSpec(frag, tables, values = null) {
  const names = tables.map((t) => t.name), colsOf = (n) => (tables.find((t) => t.name === n) || { columns: [] }).columns;
  const props = {}, required = [], init = {};
  const tableName = values ? chosenTable(frag, values) : (names[0] ?? null);
  for (const [name, p] of Object.entries(frag.params)) {
    const base = { title: words(name), description: p.doc || "" };
    if (p.required) required.push(name);
    if (p.type === "table") {
      const want = p.columns || {}, from = values && values[name] ? values[name].from : (names[0] ?? ""), cols = colsOf(from);
      // the column mapping is Drishti Elements' ColumnMap field: the fragment's own columns (targets) on the table's (text is its "string")
      const ty = (t) => (t === "text" ? "string" : t || ""), targets = Object.entries(want).map(([k, spec]) => ({ name: k, type: ty(spec.type), required: !spec.optional, description: spec.doc || "" }));
      props[name] = { ...base, type: "object", properties: { from: { type: "string", title: "Table", enum: names, widget: "select" }, ...(targets.length ? { columns: { type: "columnmap", title: "Column mapping", options: { targets, columns: cols.map((c) => ({ name: c.name, type: ty(c.type) })) } } } : {}),
        // the optional filter rows (A13): "Only rows where" a column meets a condition; written as a new data entry with `where:` by insertUse
        where: { type: "array", title: "Only rows where", addLabel: "+ Add a filter", description: "Each row keeps the rows whose column meets the condition; all rows must hold",
          items: { type: "object", properties: { column: { type: "string", title: "Column", enum: cols.map((c) => c.name), widget: "select" },
            op: { type: "string", title: "Condition", enum: WHERE_OPS, widget: "select" }, value: { type: "string", title: "Value" } }, required: ["column", "op", "value"] } } }, required: ["from"] };
      init[name] = values && values[name] ? values[name] : { from, columns: proposeMapping(want, cols) };
    } else if (p.type === "id") {
      const cols = colsOf(tableName);
      props[name] = { ...base, type: "string", ...(cols.length ? { enum: cols.map((c) => c.name), widget: "select" } : {}) };
      if (!values && cols.length) { const c = cols.find((x) => sameName(x.name, name)) || cols[0]; init[name] = c.name; }
    } else if (nameList(frag, name)) {
      const cols = colsOf(tableName);
      props[name] = { ...base, type: "array", items: { type: "string", title: "Column", ...(cols.length ? { enum: cols.map((c) => c.name), widget: "select" } : {}) }, ...(p.required ? { minItems: 1 } : {}) };
      if (!values) init[name] = cols.slice(0, 2).map((c) => c.name);
    } else if (p.type === "columns") {
      const cols = colsOf(tableName);
      props[name] = { ...base, type: "array", items: { type: "object", properties: { label: { type: "string", title: "Label" }, bind: { type: "string", title: "Column", ...(cols.length ? { enum: cols.map((c) => c.name), widget: "select" } : {}) },
        fmt: { type: "string", title: "Format" }, total: { type: "boolean", title: "Total" } }, required: ["label", "bind"] }, ...(p.required ? { minItems: 1 } : {}) };
      if (!values) init[name] = cols.slice(0, 4).map((c) => ({ label: words(c.name), bind: c.name, ...(c.type === "number" ? { fmt: "amount0", total: true } : {}) }));
    } else if (p.type === "enum") {
      props[name] = { ...base, type: "string", enum: p.options || [], widget: "select" };
      if (p.default !== undefined) init[name] = p.default;
    } else if (p.type === "boolean") {
      props[name] = { ...base, type: "boolean" };
      if (p.default !== undefined) init[name] = p.default;
    } else {
      // value and name classes: text typed as it is meant (a number or date is an expression or a literal); the compiler checks it
      const structured = STRUCTURED.test(p.type), hint = VALUE_TYPES.has(p.type) && p.type !== "text" ? `${p.type}: a value or an expression` : p.type === "format" ? "a format name" : structured ? "written as YAML, such as the example's" : "";
      props[name] = { ...base, type: "string", description: [p.doc, hint].filter(Boolean).join(" - ") };
      const ex = (frag.example || {})[name];
      if (p.default !== undefined) init[name] = String(p.default);
      else if (p.required && ex !== undefined && PREFILLED.test(p.type)) init[name] = typeof ex === "string" ? ex : JSON.stringify(ex);     // a required value with no default starts as the fragment's own example (JSON is YAML)
    }
  }
  return { schema: { type: "object", title: frag.name, properties: props, required }, values: values ?? init };
}

/** The `with:` mapping of a use, from the form's values: blank values left out (the fragment's default applies). */
export function withOf(frag, values, yaml = null) {
  const out = {};
  for (const [name, p] of Object.entries(frag.params)) {
    const v = values[name];
    if (v === undefined || v === null || v === "" || (Array.isArray(v) && !v.length)) continue;
    if (p.type === "table") {
      if (!v.from) continue;
      const map = {};
      for (const [k, c] of Object.entries(v.columns || {})) if (c && c !== k) map[k] = c;
      out[name] = Object.keys(map).length ? { from: `$.${v.from}`, columns: map } : `$.${v.from}`;
    } else if (p.type === "columns") {
      out[name] = v.map((c) => { if (typeof c === "string") return c; const o = { label: c.label, bind: `@.${c.bind}` }; if (c.fmt) o.fmt = c.fmt; if (c.total) o.total = true; return o; });
    } else if (p.type === "boolean") { if (v !== (p.default === undefined ? false : p.default) || p.required) out[name] = Boolean(v); }
    else if ((p.type === "number" || p.type === "integer") && /^-?\d+(\.\d+)?$/.test(String(v))) out[name] = Number(v);
    else if (p.default !== undefined && String(v) === String(p.default) && !p.required) continue;
    else if (yaml && STRUCTURED.test(p.type) && typeof v === "string") { try { out[name] = yaml.load(v); } catch { out[name] = String(v); } }   // the person's YAML text is the structure
    else out[name] = String(v);
  }
  return out;
}

/** One value as a single line of YAML in the style of the examples: `{ a: 1, b: [ x, y ] }`; each scalar is quoted by the YAML library. */
function line(yaml, v) {
  if (Array.isArray(v)) return `[ ${v.map((x) => line(yaml, x)).join(", ")} ]`;
  if (v && typeof v === "object") return `{ ${Object.entries(v).map(([k, x]) => `${line(yaml, k)}: ${line(yaml, x)}`).join(", ")} }`;
  const text = yaml.dump(v, { lineWidth: -1 }).trim();
  return typeof v === "string" && /^[^'"]/.test(text) && /[,[\]{}]/.test(text) ? JSON.stringify(v) : text;     // a word with a flow mark in it (Rates, bp) is quoted inside { } and [ ]
}

/** The block of a use, ready to sit under `panels:` at `indent`: `- use: lib/fragment@N` and its `with:`. */
export function useText(frag, values, yaml, indent = "  ") {
  const w = withOf(frag, values, yaml), out = [`${indent}- use: ${frag.library}/${frag.name}@${frag.major}`];
  const keys = Object.keys(w);
  if (keys.length) { out.push(`${indent}  with:`); for (const k of keys) out.push(`${indent}    ${k}: ${line(yaml, w[k])}`); }
  return out.join("\n") + "\n";
}

const blank = (l) => /^\s*$/.test(l);

/** The end (exclusive, trailing blank lines left out) of the top-level block that starts at line i. */
function blockEnd(lines, i) {
  let e = i + 1;
  while (e < lines.length && (blank(lines[e]) || /^\s/.test(lines[e]) || /^#/.test(lines[e]))) e++;
  while (e > i + 1 && (blank(lines[e - 1]) || /^#/.test(lines[e - 1]))) e--;
  return e;
}

/** The Sutra text with the use inserted at the end of `panels:` (or a new `panels:`) by Elements' `insertItemText` (`patch`: the one patch primitive, it touches only its own
 * lines and keeps the document's bytes), the table declared when it is only a project data file, and the library added to the Sutra's `libraries:` (a written list, or a new
 * line after `version:`). `at` says where, in the form of the canvas commands: `{list: "pages[1].panels", index}` (default: the end of the top-level `panels:`); the canvas
 * puts a fragment after the selected panel or at the end of the page being edited. {text, select} or {error}; `select` is the path of the new panel in the new text. */
export function insertUse(text, frag, values, tables, yaml, patch, at = {}) {
  let doc = null;
  try { doc = yaml.load(text.replace(/^\uFEFF/, "")); } catch (e) { return { error: `the text does not read (${String(e.reason || e.message).split("\n")[0]}); fix it in Advanced first` }; }
  const list = at.list || "panels";
  let held = doc;
  for (const m of list.matchAll(/([^.[\]]+)|\[(\d+)\]/g)) held = held == null || typeof held !== "object" ? undefined : m[2] !== undefined ? held[Number(m[2])] : held[m[1]];
  if (at.list && !Array.isArray(held)) return { error: `there is no list ${list} to add the fragment to` };
  const have = at.index !== undefined ? at.index : Array.isArray(held) ? held.length : 0;
  // filter rows (A13): a table parameter with rows reads a NEW data entry `<table>_<n>` { table, where }; the use's `from` names it, and the entry is declared below
  const filters = new Map(), use = { ...values }, taken = new Set([...tables.map((t) => t.name), ...Object.keys(doc && doc.data && typeof doc.data === "object" ? doc.data : {})]);
  for (const [name, p] of Object.entries(frag.params)) {
    const v = values[name];
    if (p.type !== "table" || !v || !v.from || !Array.isArray(v.where) || !v.where.length) continue;
    const t = tables.find((x) => x.name === v.from), w = whereText(v.where, t ? t.columns : []);
    if (w.error) return { error: w.error };
    if (!w.text) continue;
    const under = doc && doc.data && doc.data[v.from] ? doc.data[v.from].table : v.from;
    if (!under) return { error: `${v.from} has rows written in the text: a filter needs a data table; write the filter in Advanced` };
    let n = 2;
    while (taken.has(`${under}_${n}`)) n++;
    taken.add(`${under}_${n}`);
    filters.set(name, { entry: `${under}_${n}`, text: `{ table: ${under}, where: ${JSON.stringify(w.text)} }` });
    use[name] = { ...v, from: `${under}_${n}`, where: undefined };
  }
  const placed = patch.insertItemText(text, list, have, useText(frag, use, yaml, "").replace(/\n$/, "").split("\n"));
  if (placed.error) return { error: /inline/.test(placed.error) ? "panels: is written inline; Studio adds to a block list (edit it in Advanced)" : placed.error };
  // the document's own bytes are kept: a BOM, each line's ending (new lines take the first ending found), a missing final newline
  const bom = placed.text.charCodeAt(0) === 0xFEFF ? "\uFEFF" : "";
  const raw = placed.text.slice(bom.length).split("\n"), noFinal = raw[raw.length - 1] !== "" && raw.length > 0 && placed.text.length > bom.length;
  if (raw[raw.length - 1] === "") raw.pop();
  const lines = [], eols = [];
  raw.forEach((l, i) => { const cr = l.endsWith("\r"); lines.push(cr ? l.slice(0, -1) : l); eols.push(i === raw.length - 1 && noFinal ? "" : cr ? "\r\n" : "\n"); });
  const eol = eols.find((e) => e) || "\n";
  const put = (at, ...items) => { lines.splice(at, 0, ...items); eols.splice(at, 0, ...items.map(() => eol)); };
  const done = () => ({ text: bom + lines.map((l, i) => l + (i === lines.length - 1 && noFinal ? "" : eols[i] || eol)).join(""), select: [`${list}[${have}]`] });
  const wanted = Object.entries(frag.params).filter(([n, p]) => p.type === "table" && !filters.has(n)).map(([n]) => values[n] && values[n].from).filter(Boolean);
  const declare = [...new Set(wanted)].filter((n) => (tables.find((t) => t.name === n) || {}).declared === false), entries = declare.map((n) => `{ table: ${n} }`);
  for (const f of filters.values()) { declare.push(f.entry); entries.push(f.text); }
  if (declare.length) {
    const di = lines.findIndex((l) => /^data:/.test(l));
    if (di >= 0 && !/^data:\s*(#.*)?$/.test(lines[di])) return { error: "data: is written inline; Studio adds to a block of entries" };
    if (di >= 0) {
      const first = lines.slice(di + 1).find((l) => /^\s+\S/.test(l)), ind = first ? first.match(/^(\s*)/)[1] : "  ";
      put(blockEnd(lines, di), ...declare.map((n, k) => `${ind}${n}: ${entries[k]}`));
    } else {
      const pi = lines.findIndex((l) => /^(panels|pages):/.test(l)), at = pi < 0 ? lines.length : pi;
      put(at, "data:", ...declare.map((n, k) => `  ${n}: ${entries[k]}`));
    }
  }
  const li = lines.findIndex((l) => /^libraries:/.test(l)), entry = `${frag.library}@${frag.major}`;
  if (li < 0) {
    const vi = lines.findIndex((l) => /^version:/.test(l)), si = lines.findIndex((l) => /^sutra:/.test(l));
    put(Math.max(vi, si) + 1, `libraries: [${entry}]`);
  } else if (/^libraries:\s*\[/.test(lines[li])) {
    const m = lines[li].match(/^libraries:\s*\[(.*)\](.*)$/), have = m[1].split(",").map((x) => x.trim()).filter(Boolean);
    if (!have.some((x) => x.split("@")[0] === frag.library)) lines[li] = `libraries: [${[...have, entry].join(", ")}]${m[2]}`;
  } else if (/^libraries:\s*(#.*)?$/.test(lines[li])) {
    const e = blockEnd(lines, li), first = lines.slice(li + 1, e).find((l) => /^\s*- /.test(l)), ind = first ? first.match(/^(\s*)- /)[1] : "  ";
    if (!lines.slice(li + 1, e).some((l) => l.replace(/^\s*- /, "").trim().split("@")[0] === frag.library)) put(e, `${ind}- ${entry}`);
  }
  return done();
}

/** The bundle's problems as the code editor's: {line, from?, severity, message}. */
export function editorProblems(result) {
  return (result.problems || []).map((p) => ({ line: Math.max(1, (p.range && p.range.start && p.range.start.line) || 1),
    ...(p.range && p.range.start && p.range.start.column ? { from: Math.max(0, p.range.start.column - 1) } : {}), severity: p.severity === "error" ? "error" : "warning", message: `${p.code}: ${String(p.message).split("\n")[0]}` }));
}

/** The date parts a date column opens into (the model's, as the old designer's Fields pane listed them). */
export const DATE_PARTS = ["year", "quarter", "month", "week", "day"];
const isDate = (type) => /^(date|timestamp|datetime)/i.test(String(type || ""));

/** The perspective of the offer by name (`{name, title?, fields: ["table.column"], measures: [name]}`), or null when the offer lists none by that name or not its lists. */
export function perspectiveOf(offer, name) {
  const p = name ? (offer.perspectives || []).find((x) => x && x.name === name) : null;
  return p && Array.isArray(p.fields) && Array.isArray(p.measures) ? p : null;
}

/** Whether a column is on offer: a hidden column is left out, and a perspective keeps only the fields (and the measures) it names. */
export function shown(offer, perspective, table, col) {
  if (col.hidden) return false;
  const p = perspectiveOf(offer, perspective);
  if (!p) return true;
  return col.role === "measure" ? p.measures.includes(col.name) || p.fields.includes(`${table.name}.${col.name}`) : p.fields.includes(`${table.name}.${col.name}`);
}

/** The tree of the Fields pane from the host's offer: the measures first, then each table with its columns (a date opens into its parts; a column the model files in a
 * folder sits under the folder), display names for labels, descriptions as the row's mark, hidden columns left out, a perspective narrowing the list.
 * `opts.perspective` names the perspective the document reads. [{id, label, kind, children, words?, marks?}] */
export function fieldNodes(offer, opts = {}) {
  if (!(offer.tables || []).length && offer.words) return [{ id: "note", label: String(offer.words), kind: "note", children: [] }];   // a host that cannot offer says why, in words
  const column = (t, c) => {
    const node = { id: `c:${t.name}.${c.name}`, label: c.label || c.display || c.name, kind: c.masked ? "masked" : c.type || "column", words: [t.name, c.name, c.label || c.display, c.description].filter(Boolean).join(" "), children: [] };
    if (c.description) node.marks = [{ text: String(c.description).length > 40 ? `${String(c.description).slice(0, 38)}...` : String(c.description), title: String(c.description), detail: true }];
    if (isDate(c.type)) node.children = DATE_PARTS.map((part) => ({ id: `p:${t.name}.${c.name}.${part}`, label: part, kind: "part", words: `${t.name} ${c.name} ${part}`, children: [] }));
    return node;
  };
  const tables = (offer.tables || []).map((t) => {
    const cols = (t.columns || []).filter((c) => shown(offer, opts.perspective, t, c)), folders = new Map(), children = [];
    for (const c of cols) {
      const node = column(t, c);
      if (c.folder) {
        if (!folders.has(c.folder)) { const f = { id: `f:${t.name}/${c.folder}`, label: String(c.folder), kind: "folder", words: String(c.folder), children: [] }; folders.set(c.folder, f); children.push(f); }
        folders.get(c.folder).children.push(node);
      } else children.push(node);
    }
    return { t, node: { id: `t:${t.name}`, label: t.label || t.name, kind: "table", words: t.name, children }, measures: cols.length > 0 && cols.every((c) => c.role === "measure") };
  }).filter((x) => x.node.children.length || !(x.t.columns || []).length);
  const hs = (offer.hierarchies || []).map((x) => (typeof x === "string" ? { name: x } : x)).filter((x) => x && x.name);
  const hierarchies = hs.length ? [{ id: "h:hierarchies", label: "Hierarchies", kind: "folder", words: "hierarchies", children: hs.map((x) => ({ id: `h:${x.name}`, label: String(x.name), kind: "hierarchy", words: `${x.name} ${(x.levels || []).join(" ")}`, children: [],
    ...((x.levels || []).length ? { marks: [{ text: x.levels.join(" > "), title: `${x.name}: ${x.levels.join(" > ")}`, detail: true }] } : {}) })) }] : [];
  return [...tables.filter((x) => x.measures), ...tables.filter((x) => !x.measures)].map((x) => x.node).concat(hierarchies);
}

/** What the host's offer says of each column, by the id `fieldNodes` gives it: `{name, measure, date}` (what `suggest` is asked with); a date's parts are fields of their own, named `column.part`. */
export function fieldIndex(offer) {
  const out = new Map();
  for (const t of offer.tables || []) {
    for (const c of t.columns || []) {
      out.set(`c:${t.name}.${c.name}`, { name: c.name, measure: c.role === "measure", date: isDate(c.type) });
      if (isDate(c.type)) for (const part of DATE_PARTS) out.set(`p:${t.name}.${c.name}.${part}`, { name: `${c.name}.${part}`, measure: false, date: false });
    }
  }
  return out;
}

const WELL_KEYS = new Set(["axis", "legend", "split", "rows", "columns", "details", "location", "latitude", "longitude", "key", "values", "secondary", "target", "x", "y", "size", "colour", "field", "by"]);
/** The well (or `field:`/`by:` key) the cursor is in, from the text: the key of the line when the cursor is after `key:` (a value or the start of a flow list), or the key of the block
 * a list item `- name` belongs to. null when the cursor is somewhere else. `ctx` = {text, lineNo, ch}. */
export function wellAt(ctx) {
  const lines = String(ctx.text || "").split("\n"), line = lines[ctx.lineNo] || "", before = line.slice(0, ctx.ch);
  let m = /^\s*(?:-\s+)?([\w-]+):\s*(?:\[(?:[^\]]*,)?[^\[\],{}#]*|[^\[\],{}#]*)$/.exec(before);
  if (m && WELL_KEYS.has(m[1])) return m[1];
  m = /^(\s*)-\s+[^\s:#]*$/.exec(before);
  if (!m) return null;
  for (let i = ctx.lineNo - 1; i >= 0; i--) {
    const k = /^(\s*)([\w-]+):\s*$/.exec(lines[i]);
    if (k && k[1].length <= m[1].length) return WELL_KEYS.has(k[2]) ? k[2] : null;
    if (lines[i].trim() && !/^\s*-/.test(lines[i]) && !/^\s*#/.test(lines[i]) && (/^(\s*)/.exec(lines[i])[1].length < m[1].length)) return null;
  }
  return null;
}

/** The model's suggestions for the YAML pane (the code editor's `complete`): inside a well, a `field:` or a `by:` the fields and measures the offer shows (hidden left out, a perspective
 * narrowing them), matched on the word typed; elsewhere nothing. Each is {name, kind, description, insert?}: `kind` is `measure` or `field`; a name YAML would read otherwise is quoted. */
export function modelCompletions(offer, perspective, ctx) {
  if (!wellAt(ctx)) return [];
  const w = String(ctx.word || "").toLowerCase(), out = [];
  for (const t of offer.tables || []) for (const c of t.columns || []) {
    if (!shown(offer, perspective, t, c)) continue;
    const names = w.includes(".") ? [`${t.name}.${c.name}`] : [c.name, `${t.name}.${c.name}`];
    for (const name of names) {
      if (w && !name.toLowerCase().includes(w)) continue;
      out.push({ name, kind: c.role === "measure" ? "measure" : "field", description: [c.label || c.display, c.description, `${t.name}.${c.name}`].filter(Boolean).join(" - "), ...(/[,\[\]{}:#"']|^\s|\s$/.test(name) ? { insert: JSON.stringify(name) } : {}), s: name.toLowerCase().startsWith(w) ? 0 : 1 });
    }
  }
  return out.sort((a, b) => a.s - b.s || a.name.localeCompare(b.name)).map(({ s, ...e }) => e);
}

/** The line each painted panel of a ViewModel carries (`srcLine`, the line of the item that made it, in the posted text), by panel id: {id -> line}. The walk reaches the panels a
 * container paints inside its own data (tabs, groups, overlays), so a child is selected by its own item. */
export function lineMap(viewModel) {
  const out = new Map();
  const walk = (v, depth) => {
    if (!v || typeof v !== "object" || depth > 12) return;
    if (Array.isArray(v)) { for (const x of v) walk(x, depth + 1); return; }
    if (v.id !== undefined && Number(v.srcLine) > 0 && !out.has(String(v.id))) out.set(String(v.id), Number(v.srcLine));
    for (const x of Object.values(v)) if (x && typeof x === "object") walk(x, depth + 1);
  };
  walk(viewModel, 0);
  return out;
}

/** What a host's marks say, in words (masked, partial, stale ...): "" when there is nothing to say. Each mark is `{panel, masked?, cut?, noAccess?, dataAsOf?, warnings?, notes?}`. */
export function marksWords(marks) {
  const said = [];
  for (const m of Array.isArray(marks) ? marks : []) {
    const who = m.panel ? `${m.panel}: ` : "", bits = [];
    if (m.name) bits.push(m.text || m.name);
    if (Number.isFinite(m.rows) || Number.isFinite(m.ms)) bits.push([Number.isFinite(m.rows) ? `${m.rows} row${m.rows === 1 ? "" : "s"}` : "", Number.isFinite(m.ms) ? `${m.ms >= 1000 ? (m.ms / 1000).toFixed(1) + " s" : Math.round(m.ms) + " ms"}` : ""].filter(Boolean).join(" in "));   // what the question returned and how long it took
    if (Array.isArray(m.masked) && m.masked.length) bits.push(`masked ${m.masked.join(", ")}`);
    if (Array.isArray(m.noAccess) && m.noAccess.length) bits.push(`no access to ${m.noAccess.join(", ")}`);
    if (m.cut && typeof m.cut === "object") bits.push(`partial${m.cut.total ? `: first ${m.cut.rows ?? ""} of ${m.cut.total}`.replace(" first  of", " first of") : ""}`);
    else if (m.cut) bits.push("partial");
    if (m.dataAsOf && m.dataAsOf.stale) bits.push("stale");
    for (const w of Array.isArray(m.warnings) ? m.warnings : []) bits.push(String(w));
    if (bits.length) said.push(who + bits.join("; "));
  }
  return said.join(" | ");
}

/** The panels a host could not draw, in words: "" when all are drawn. */
export function errorWords(viewModel) {
  const bad = (viewModel && Array.isArray(viewModel.panels) ? viewModel.panels : []).filter((p) => p && p.error);
  return bad.map((p) => `${p.id || p.title || "a panel"}: ${p.error}`).join(" | ");
}
