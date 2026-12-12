// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The StudioHost port: the ONE interface between Rachana Studio and whatever hosts it. Studio never joins, aggregates or fits data and
// never reads a server's files: it asks its host. Two hosts exist in this repository: the static-files host (`rachana studio <folder>`:
// a project folder over a small local API) and a fake host for tests. Rūpaka implements the port on its server (a later slice); the
// port is defined here and needs no module import in the host: every method is a plain function answering plain data (a promise).
//
// The port (version `STUDIO_HOST_PORT` = 1; a host says `port: 1`, and Studio refuses a host of another port in words: the bundle is
// vendored in the console and the host ships in Rūpaka, on different release clocks). Every method may be missing; `supports` says which;
// a missing optional method is a stated absence in the page, never a silent one. `ctx` is `{path}` (the document the call is for):
// a server host answers per model, as the person. Unknown keys in any answer are ignored, never an error.
//   libraries()                  -> {libraries: [{name, version, source, files}], problems: [text]}   the fragment libraries on offer
//   offer(ctx)                   -> {modelHref?, hierarchies?: [name | {name, levels?}], tables: [{name, label?, personal?, columns: [{name, type, masked?, role?, label?, description?, folder?, hidden?, key?}], declared?}], perspectives?: [{name, title?, fields?: ["table.column"], measures?: [name]}]}   the fields the person may use (label = the model's display name; hidden columns are left out of Fields; a perspective with both lists narrows the tree and the YAML suggestions); role = dimension | measure; modelHref: the page of the document's model, where a report-only measure is moved to the model
//   list()                       -> {documents: [{path, label}]}                                       the Sutras that can be opened
//   open(path)                   -> {path, text, readOnly?, version?, migrated?, reviewRequired?}                       version: an opaque token; migrated: the host converted an old report on open; reviewRequired: false = the workspace publishes without a second person (the button says Publish)
//   save(path, text, {version?, copy?}) -> {saved, version?, bytes?, path?, label?}                           a refused save (changed since opened) throws with words; `copy`: the person asked for a copy (a read-only item: a shipped sample): the host writes a NEW item of the person's and answers its `path`; `path`: the host wrote a NEW item (an old report is never rewritten in place), which the document is from now on
//   check(text, file)            -> {problems: [{severity, message, range?}]}                          the compiler bundle's check
//   preview(text, ctx, {signal}) -> {sutra: text} | {viewModel, marks?}                                what the Page pane paints: the text for <rachana-view>, or a ViewModel the host computed (with its marks: [{panel, masked?, cut?, noAccess?, dataAsOf?, warnings?}]);
//                                   each panel of a ViewModel may carry `srcLine` (the line, in the posted text, of the item that made it: the canvas selects by it) and `error` (a panel the host could not draw, in words);
//                                   the signal aborts a superseded request; a host that paints real data says `previewDelay` (ms of quiet before the draft is asked; default 300)
//   suggest(fields)              -> {visual: name|null, wells?}                                        a visual for dropped fields (a standalone Studio offers the palette only)
//   visuals(ctx)                 -> {visuals: [{id, label, panel: {kind, type?, horizontal?, mode?}, wells: [well names]}]}   the visuals of the host (the picker, and the wells each takes)
//   formatSchemas(ctx)           -> {types: {visual id: family}, families: {family: {types, order, properties}}}   the format schemas resolved (every $ref followed): the Format pane is generated from them
//   propose(path, text, note)    -> {proposed}                                                         four-eyes review; `open` answers `proposed: true` for an item that already waits for its reviewer (the button then says so; a save is still decided by the host)
//   create(kind, opts)            -> {path, label?} | {words, href?}  + New: a report is made (opens as a tab); other kinds answer in words with a link
//   addData()                    -> {added: [table names]}                                             the host's Add data drawer, resolved when it closes; Studio then asks offer(ctx) again
//   tests(text, ctx, {role?})    -> {total, passed, failed, errors, results: [{name, kind, target, expect, actual, status: pass|fail|error, message, role}]}   the document's `tests:` run by the host as the person (or the role): a failure is a finding in the Problems dock, a click goes to the panel
//   passage(op, args)            -> {state, words?, plan?, questions?}   op: read | compose | answer | describe
// `data` (the base URL of the preview's tables) and `runtime` (the runtime bundle's URL) are plain properties of a host that answers
// `{sutra}`; a host that answers `{viewModel}` needs neither.

/** The port's number: a host built for another number is refused. */
export const STUDIO_HOST_PORT = 1;

/** The port's methods: {name: {required, words}}. */
export const STUDIO_HOST_METHODS = Object.freeze({
  libraries: { required: true, words: "the fragment libraries" },
  offer: { required: true, words: "the fields on offer" },
  list: { required: true, words: "the documents that can be opened" },
  open: { required: true, words: "open a document" },
  save: { required: false, words: "save a document" },
  check: { required: true, words: "check a Sutra" },
  preview: { required: true, words: "what the Page paints" },
  suggest: { required: false, words: "a visual for dropped fields" },
  visuals: { required: false, words: "the visuals and their wells" },
  formatSchemas: { required: false, words: "the format schemas" },
  propose: { required: false, words: "propose for review" },
  create: { required: false, words: "make a new item" },
  tests: { required: false, words: "run the document's expected values" },
  addData: { required: false, words: "add data" },
  passage: { required: false, words: "the passage (words to plan)" }
});

/** The required methods a host lacks (an empty list: it is a StudioHost). */
export function missingMethods(host) {
  return Object.keys(STUDIO_HOST_METHODS).filter((m) => STUDIO_HOST_METHODS[m].required && typeof (host && host[m]) !== "function");
}

/** Why a host cannot be used (null: its port is this one). */
export function portProblem(host) {
  const p = host && host.port;
  return p === STUDIO_HOST_PORT ? null : `this Studio speaks StudioHost port ${STUDIO_HOST_PORT}; the host says ${p === undefined ? "nothing" : `port ${p}`}`;
}

/** Whether the host implements a method. */
export function supports(host, method) { return !!host && typeof host[method] === "function"; }

/** The host's answer to a method it lacks, in words for the pane that asked. */
export function absent(method) { return { unsupported: true, words: `This host does not offer: ${(STUDIO_HOST_METHODS[method] || { words: method }).words}.` }; }

/** The static-files host over Studio's local API (`call(path, body?)` answers JSON; `fetchText(path)` answers text). */
export function staticFilesHost(call, fetchText) {
  let project = null;
  const proj = async () => (project ??= await call("/api/project"));
  return {
    kind: "static-files", port: STUDIO_HOST_PORT, data: "/data", runtime: "/rachana/rachana.runtime.js",
    async libraries() { const p = await proj(); return { libraries: p.libraries, problems: p.problems }; },
    async offer(ctx) { const p = await proj(); return { tables: p.tables.map((t) => ({ name: t.name, columns: t.columns, rows: t.rows, declared: false })) }; },
    async list() { const p = await proj(); return { documents: p.sutras.map((path) => ({ path, label: path })) }; },
    async open(path) { return { path, text: await fetchText(`/api/file?path=${encodeURIComponent(path)}`) }; },   // no version: this host has no second writer
    async save(path, text, opts) { return call("/api/save", { path, text }); },
    async check(text, file) { return call("/api/check", { sutra: text, file: file || "case.sutra.yaml" }); },
    async preview(text, ctx) { return { sutra: text }; },
    async passage() { return { state: "none", words: "Composing a dashboard from a description arrives in the next release; build on the canvas or in Advanced." }; }
  };
}

/** A fake host for tests: in memory, every call recorded in `calls`. `seed.painting` answers preview as a ViewModel with marks;
 * a document has a version that moves with every save, and a save made on a stale version is refused (the opaque token). */
export function fakeHost(seed = {}) {
  const docs = new Map(Object.entries(seed.documents || { "case.sutra.yaml": "sutra: 1\npanels: []\n" })), calls = [], versions = new Map([...docs.keys()].map((k) => [k, "v1"]));
  const tables = seed.tables || [{ name: "sales", columns: [{ name: "region", type: "text" }, { name: "revenue", type: "number" }] }];
  const rec = (name, v) => { calls.push(name); return v; };
  return {
    kind: "fake", port: seed.port === undefined ? STUDIO_HOST_PORT : seed.port, calls, data: "/data", runtime: "/rachana/rachana.runtime.js", documents: docs, versions, tables,
    async libraries() { return rec("libraries", { libraries: seed.libraries || [], problems: [] }); },
    async offer(ctx) { this.offerCtx = ctx; return rec("offer", { tables: tables.map((t) => ({ ...t })) }); },
    async list() { return rec("list", { documents: [...docs.keys()].map((path) => ({ path, label: path })) }); },
    async open(path) { if (!docs.has(path)) throw new Error(`no such document: ${path}`); return rec("open", { path, text: docs.get(path), version: versions.get(path), ...(seed.readOnly && seed.readOnly.includes(path) ? { readOnly: true } : {}), ...(seed.migrated ? { migrated: true } : {}) }); },
    async save(path, text, opts) {
      if (opts && opts.copy) {                                                  // Save a copy: a NEW item whatever the document is
        const fresh = `${path}-copy`; docs.set(fresh, text); versions.set(fresh, "v1");
        return rec("save", { saved: fresh, path: fresh, version: "v1", bytes: text.length });
      }
      if (seed.readOnly && seed.readOnly.includes(path)) throw new Error(`${path} is read-only`);
      if (opts && opts.version !== undefined && opts.version !== versions.get(path)) throw new Error(`${path} changed since you opened it (version ${versions.get(path)}, yours ${opts.version}); open it again`);
      if (seed.saveAsNew) {                                                    // an old report is never rewritten: a NEW item holds the Sutra
        const fresh = `${path}-canvas`; docs.set(fresh, text); versions.set(fresh, "v1");
        return rec("save", { saved: fresh, path: fresh, version: "v1", bytes: text.length });
      }
      docs.set(path, text); const v = `v${Number(String(versions.get(path) || "v0").slice(1)) + 1}`; versions.set(path, v);
      return rec("save", { saved: path, version: v, bytes: text.length });
    },
    async check(text) { return rec("check", { problems: /\bbroken\b/.test(text) ? [{ severity: "error", message: "broken", range: { start: { line: 1, column: 1 } } }] : [] }); },
    async preview(text, ctx, o) { this.previewCtx = ctx; this.previewSignal = o && o.signal; return rec("preview", seed.painting ? { viewModel: { panels: seed.panels || [], text }, marks: [{ name: "partial", panel: "p1" }] } : { sutra: text }); },
    async suggest(fields) { return rec("suggest", { visual: fields && fields.length > 1 ? "bar" : null }); },
    ...(seed.visuals ? { async visuals() { return rec("visuals", { visuals: seed.visuals }); } } : {}),
    ...(seed.formatSchemas ? { async formatSchemas() { return rec("formatSchemas", seed.formatSchemas); } } : {}),
    async addData() { tables.push({ name: `added${tables.length}`, columns: [{ name: "k", type: "text" }] }); return rec("addData", { added: [tables[tables.length - 1].name] }); },
    // `seed.passage(op, args)` answers the passage as a pipeline would ({state, words?, passage?, plan, report, questions, conflicts, ops | text, textDigest}); none: no pipeline
    async passage(op, args) { return rec("passage", seed.passage ? await seed.passage(op, args || {}, this) : { state: "none", words: "Composing a dashboard from a description arrives in the next release; build on the canvas or in Advanced." }); }
  };
}
