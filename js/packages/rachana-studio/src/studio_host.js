// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The StudioHost port: the ONE interface between Rachana Studio and whatever hosts it. Studio never joins, aggregates or fits data and
// never reads a server's files: it asks its host. Two hosts exist in this repository: the static-files host (`rachana studio <folder>`:
// a project folder over a small local API) and a fake host for tests. Rūpaka implements the port on its server (a later slice); the
// port is defined here and needs no module import in the host: every method is a plain function answering plain data (a promise).
//
// The port (every method may be missing; `supports` says which; a missing optional method is a stated absence in the page, never a
// silent one):
//   libraries()                  -> {libraries: [{name, version, source, files}], problems: [text]}   the fragment libraries on offer
//   offer()                      -> {tables: [{name, label?, columns: [{name, type, masked?}], declared?}]}   the fields the person may use
//   list()                       -> {documents: [{path, label}]}                                       the Sutras that can be opened
//   open(path)                   -> {path, text, readOnly?}
//   save(path, text)             -> {saved, bytes?}
//   check(text, file)            -> {problems: [{severity, message, range?}]}                          the compiler bundle's check
//   preview(text)                -> {sutra: text} (a host that paints itself answers {viewModel})      what the Page pane paints
//   fit(fields)                  -> {visual: name|null}                                                the best visual for fields (palette only: null)
//   propose(path, text, note)    -> {proposed}                                                         four-eyes review
//   addData()                    -> {opened: boolean}                                                  the host's Add data drawer
//   passage(op, args)            -> {state, words?, plan?, questions?}   op: read | compose | answer | describe
// `data` (the base URL of the preview's tables) and `runtime` (the runtime bundle's URL) are plain properties of the host.

/** The port's methods: {name: {required, words}}. */
export const STUDIO_HOST_METHODS = Object.freeze({
  libraries: { required: true, words: "the fragment libraries" },
  offer: { required: true, words: "the fields on offer" },
  list: { required: true, words: "the documents that can be opened" },
  open: { required: true, words: "open a document" },
  save: { required: false, words: "save a document" },
  check: { required: true, words: "check a Sutra" },
  preview: { required: true, words: "what the Page paints" },
  fit: { required: false, words: "the best visual for fields" },
  propose: { required: false, words: "propose for review" },
  addData: { required: false, words: "add data" },
  passage: { required: false, words: "the passage (words to plan)" }
});

/** The required methods a host lacks (an empty list: it is a StudioHost). */
export function missingMethods(host) {
  return Object.keys(STUDIO_HOST_METHODS).filter((m) => STUDIO_HOST_METHODS[m].required && typeof (host && host[m]) !== "function");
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
    kind: "static-files", data: "/data", runtime: "/rachana/rachana.runtime.js",
    async libraries() { const p = await proj(); return { libraries: p.libraries, problems: p.problems }; },
    async offer() { const p = await proj(); return { tables: p.tables.map((t) => ({ name: t.name, columns: t.columns, rows: t.rows, declared: false })) }; },
    async list() { const p = await proj(); return { documents: p.sutras.map((path) => ({ path, label: path })) }; },
    async open(path) { return { path, text: await fetchText(`/api/file?path=${encodeURIComponent(path)}`) }; },
    async save(path, text) { return call("/api/save", { path, text }); },
    async check(text, file) { return call("/api/check", { sutra: text, file: file || "case.sutra.yaml" }); },
    async preview(text) { return { sutra: text }; },
    async fit() { return { visual: null }; },
    async passage() { return { state: "none", words: "Describing a page in words arrives with the GenAI release; until then, write in the Advanced text." }; }
  };
}

/** A fake host for tests: in memory, every call recorded in `calls`. */
export function fakeHost(seed = {}) {
  const docs = new Map(Object.entries(seed.documents || { "case.sutra.yaml": "sutra: 1\npanels: []\n" })), calls = [];
  const rec = (name, v) => { calls.push(name); return v; };
  return {
    kind: "fake", calls, data: "/data", runtime: "/rachana/rachana.runtime.js", documents: docs,
    async libraries() { return rec("libraries", { libraries: seed.libraries || [], problems: [] }); },
    async offer() { return rec("offer", { tables: seed.tables || [{ name: "sales", columns: [{ name: "region", type: "text" }, { name: "revenue", type: "number" }] }] }); },
    async list() { return rec("list", { documents: [...docs.keys()].map((path) => ({ path, label: path })) }); },
    async open(path) { if (!docs.has(path)) throw new Error(`no such document: ${path}`); return rec("open", { path, text: docs.get(path) }); },
    async save(path, text) { docs.set(path, text); return rec("save", { saved: path, bytes: text.length }); },
    async check(text) { return rec("check", { problems: /\bbroken\b/.test(text) ? [{ severity: "error", message: "broken", range: { start: { line: 1, column: 1 } } }] : [] }); },
    async preview(text) { return rec("preview", { sutra: text }); },
    async fit(fields) { return rec("fit", { visual: fields && fields.length > 1 ? "bar" : null }); },
    async passage(op) { return rec("passage", { state: "none", words: `passage ${op}: not built yet` }); }
  };
}
