// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Rachana Studio: the canvas shell. One Drishti Elements DesignerShell (header, layout picker A / B / C, the command line of C, the
// status bar) holds one board of panes: Fields (the tables on offer and the fragments), Passage (the person's words; empty until the
// passage pipeline exists), Page (the live <rachana-view>, select only), Properties (the facts of the selection and the fragment
// form) and Advanced (the Sutra text with the compiler bundle's problems, and the changes). Elements' pane layout model says which
// panes show where, at the width of the window. Everything the Studio needs from outside comes through the StudioHost port
// (studio_host.js): it never reads a server itself. Every control is a Drishti Elements widget.
import { fragmentsOf, tablesOf, formSpec, insertUse, proposeMapping, editorProblems, panelFacts, fieldNodes } from "./rachana_studio_model.js";
import { staticFilesHost, missingMethods, supports, absent, portProblem } from "./studio_host.js";
import { makeBoard, applyLayout, focusPane, paneOf, PANE_LABELS } from "./rachana_studio_panes.js";

const HEADER = { "content-type": "application/json", "x-rachana-studio": "1" };

async function call(path, body) {
  const r = await fetch(path, body === undefined ? undefined : { method: "POST", headers: HEADER, body: JSON.stringify(body) });
  if (!r.ok) throw new Error(`${path}: ${r.status} ${(await r.text()).slice(0, 200)}`);
  return r.json();
}
const fetchText = async (path) => { const r = await fetch(path); if (!r.ok) throw new Error(`${path}: ${r.status}`); return r.text(); };

/** Starts Studio in `root` on a host (the static-files host by default). Answers the handle a host drives it with:
 * `open(path)` opens a document, `refreshOffer()` asks the host's offer again (after Add data, or when the person's rights changed),
 * `addData()` runs the host's Add data drawer and then asks the offer again, `destroy()` takes Studio down (its listeners are on `root`,
 * so a page can start and stop Studio any number of times). */
export async function startStudio(root, host = staticFilesHost(call, fetchText)) {
  const bad = portProblem(host);
  if (bad) throw new Error(`not a StudioHost of this Studio: ${bad}`);
  const lacking = missingMethods(host);
  if (lacking.length) throw new Error(`not a StudioHost: missing ${lacking.join(", ")}`);
  const E = window.Drishti.elements, core = E.core, inputs = E.inputs, D = E.designer, yaml = window.jsyaml, doc = root.ownerDocument;
  /** The arrangement of each shell layout, from Elements' rows (the shell names them: studio = A, side-by-side = B, terminal = C). */
  const ARRANGEMENT_OF = Object.fromEntries(Object.values(D.PANE_ARRANGEMENTS).map((a) => [a.shell, a.id]));
  const h = (tag, p, kids) => core.h(doc, tag, p, kids);
  const [{ libraries, problems: libProblems }, listed] = await Promise.all([host.libraries(), host.list()]);
  const offer = await host.offer({ path: listed.documents.length ? listed.documents[0].path : null });
  const project = { libraries, problems: libProblems, tables: offer.tables, sutras: listed.documents.map((d) => d.path) };
  const libs = project.libraries.map((l) => ({ ...l, ...fragmentsOf(l, yaml) }));
  const fragments = libs.flatMap((l) => l.fragments);
  const libFiles = {};
  for (const l of project.libraries) for (const [n, t] of Object.entries(l.files)) libFiles[`rachana_libs/${l.name}/${n}`] = t;

  const st = { path: null, saved: "", text: "", problems: [], frag: null, timer: null, checks: 0, version: undefined, migrated: false, arrangement: "B", tab: "page", advanced: false, passage: false, drawers: [], pane: null, selected: null };

  // ---- the shell: header, layout picker, command line (C), status bar
  const shell = new D.DesignerShell(root, { title: "Rachana Studio", label: "Rachana Studio", crumbs: ["Studio"], modes: false, preview: false, layout: "side-by-side",
    actions: [{ id: "advanced", label: "Advanced", title: "Show the Sutra text under the page", toggle: true, attrs: { "data-rs": "advanced" }, enabled: true },
      { id: "save", label: "Save", title: "Save the Sutra (Ctrl+S)", primary: true, attrs: { "data-rs": "save" } }] });
  const statusText = h("span", { attrs: { role: "status" }, data: { rs: "status" } });
  shell.statusBar.append(statusText);

  // ---- Fields: the tree of the host's offer, then the fragments of the libraries
  const treeHost = h("div", { cls: "rs-tree", data: { rs: "fields" } });
  const nodes = fieldNodes(offer);
  const Outline = (E.tree && E.tree.TreeOutline) || D.Outline;
  const outline = new Outline(treeHost, { title: "Field", label: "Tables and columns on offer", nodes, readOnly: true, openDepth: 0, fitRows: 12 });
  const addBtn = supports(host, "addData") ? h("button", { cls: "di-btn", text: "Add data", attrs: { type: "button", title: "Add a table through the host's Add data drawer" }, data: { rs: "add-data" }, on: { click: () => addData().catch(fail) } }) : null;
  const items = fragments.map((f) => ({ id: `${f.library}/${f.name}`, label: f.name, detail: [f.category, f.summary].filter(Boolean).join(" - "), group: f.library, frag: f }));
  const byId = new Map(items.map((i) => [i.id, i.frag]));
  const count = h("div", { cls: "rs-count", text: `${items.length} fragments from ${libs.map((l) => `${l.name} ${l.version}`).join(", ") || "no library"}` });
  const palBody = h("div", { data: { rs: "palette" } });
  const nav = new inputs.NavList(palBody, { items, label: "Fragments", placeholder: "Search fragments...", empty: "No fragment matches" });
  nav.on("change", ({ value }) => { if (byId.has(value) && byId.get(value) !== st.frag) chooseFragment(byId.get(value)); });
  const drawPalette = () => { if (st.frag) nav.setValue(`${st.frag.library}/${st.frag.name}`); };

  // ---- Passage: the words (empty until the passage pipeline exists); Plan and Questions are placeholders
  const aiInput = h("textarea", { cls: "di-field", attrs: { disabled: "", rows: "3", placeholder: "Describe the page in words...", "aria-label": "Describe the page in words" }, data: { rs: "ai" } });
  const passageNote = h("p", { cls: "rs-note", data: { rs: "passage-note" }, text: "..." });
  const passageBody = [h("h3", { text: "Describe in words" }), aiInput, passageNote, h("h3", { text: "Plan" }), h("p", { cls: "rs-note", text: "No plan yet." }), h("h3", { text: "Questions" }), h("p", { cls: "rs-note", text: "No questions." })];

  // ---- Page: the live preview
  const view = doc.createElement("rachana-view");
  if (host.data) view.setAttribute("data", host.data);
  if (host.runtime) view.setAttribute("runtime", host.runtime);
  view.setAttribute("complete", "");
  view.files = libFiles;
  const previewNote = h("div", { cls: "rs-note", data: { rs: "preview-note" } });
  const vmView = doc.createElement("elements-view");                   // a host that answers {viewModel} is painted by Elements' own painter
  vmView.hidden = true;
  view.addEventListener("rachana-view:ready", () => { previewNote.textContent = ""; root.dataset.painted = String(Number(root.dataset.painted || 0) + 1); markSelected(); });
  view.addEventListener("rachana-view:error", (e) => { previewNote.textContent = `The preview cannot show this text: ${e.detail.error.message}`; root.dataset.previewError = e.detail.error.message; });
  // select only: a click on a panel selects it; Properties shows its facts
  view.addEventListener("click", (e) => {
    const n = e.composedPath().find((x) => x.getAttribute && x.getAttribute("data-panel"));
    selectPanel(n ? n.getAttribute("data-panel") : null);
  });

  // ---- Properties: the facts of the selection, then the form of the chosen fragment
  const factsHost = h("div", { data: { rs: "facts" } });
  const formTitle = h("h3", { text: "Insert a fragment" });
  const formHost = h("div", { data: { rs: "form" } }, [h("p", { cls: "rs-note", text: "Choose a fragment under Fields to set its parameters and insert it." })]);

  // ---- Advanced: the Sutra text (with the check as its lint) and the changes
  const srcHost = h("div", { cls: "rs-code", data: { rs: "source" } });
  const diffHost = h("div", { data: { rs: "diff" } });
  const diffTitle = h("h3", { text: "Changes" });

  const board = makeBoard(h, {
    fields: { title: "Fields", body: [h("h3", { text: "Tables and columns" }), treeHost, ...(addBtn ? [addBtn] : []), h("h3", { text: "Fragments" }), count, palBody] },
    passage: { title: "Passage", body: passageBody },
    page: { title: "Page", body: [previewNote, view, vmView] },
    properties: { title: "Properties", body: [h("h3", { text: "Selection" }), factsHost, formTitle, formHost] },
    advanced: { title: "Advanced text", body: [h("div", { cls: "rs-code-wrap" }, [srcHost]), diffTitle, diffHost] }
  });
  const tabBtn = (id, text, cls) => h("button", { cls: `di-btn ${cls}`, text, attrs: { type: "button", "aria-pressed": "false" }, data: { rs: `tool-${id}` }, on: { click: () => toolClick(id) } });
  const tools = { tabPassage: tabBtn("tab-passage", "Passage", "rs-t-tab"), tabPage: tabBtn("tab-page", "Page", "rs-t-tab"), fields: tabBtn("fields", "Fields", "rs-t-drawer"), properties: tabBtn("properties", "Properties", "rs-t-drawer"), passage: tabBtn("passage", "Passage", "rs-t-dock") };
  board.tools.append(...Object.values(tools));
  shell.visual.append(board.tools, board.el);
  shell.setOpen(false);

  // ---- the layout: Elements' pane layout model applied to the board
  let layout = null;
  function relayout() {
    const width = root.clientWidth || window.innerWidth;
    layout = D.layoutFor(st.arrangement, width, { tab: st.tab, advanced: st.advanced, passage: st.passage, drawers: st.drawers });
    applyLayout(board, layout);
    const size = layout.size, a = layout.arrangement;
    tools.tabPassage.hidden = tools.tabPage.hidden = !(a === "A" && size !== "phone");
    tools.tabPassage.setAttribute("aria-pressed", String(st.tab === "passage")); tools.tabPage.setAttribute("aria-pressed", String(st.tab === "page"));
    tools.fields.hidden = tools.properties.hidden = size !== "tablet";
    tools.fields.setAttribute("aria-pressed", String(st.drawers.includes("fields"))); tools.properties.setAttribute("aria-pressed", String(st.drawers.includes("properties")));
    tools.passage.hidden = !(a === "C" && size !== "phone");
    tools.passage.setAttribute("aria-pressed", String(st.passage));
    board.tools.hidden = [tools.tabPassage, tools.tabPage, tools.fields, tools.properties, tools.passage].every((t) => t.hidden);
    root.dataset.arrangement = a; root.dataset.size = size;
    if (st.advanced && editor.cm) setTimeout(() => editor.cm.refresh(), 0);
  }
  function toolClick(id) {
    if (id === "tab-passage") st.tab = "passage"; else if (id === "tab-page") st.tab = "page";
    else if (id === "passage") st.passage = !st.passage;
    else if (st.drawers.includes(id)) closeDrawer(); else openDrawer(id);
    relayout();
  }
  /** At most one drawer is open (two would cover a tablet): opening one replaces the other; the focus goes back to where it was. */
  function openDrawer(id) { if (!st.drawers.length) st.back = st.pane; st.drawers = [id]; }
  function closeDrawer() { const back = st.back; st.drawers = []; st.back = null; return back; }
  shell.on("layout", ({ layout: l }) => { st.arrangement = ARRANGEMENT_OF[l] || "B"; relayout(); });
  shell.on("action", ({ id, pressed }) => { if (id === "advanced") { st.advanced = !!pressed; relayout(); if (pressed) focusPane(board, "advanced"); } else if (id === "save") save(); });
  const resizer = new ResizeObserver(() => relayout());
  resizer.observe(root);

  /** Reaches a pane: opens what must open (a tab, a dock, a drawer), then focuses it. */
  function goTo(id) {
    const row = layout.panes.find((p) => p.id === id);
    if (!row) return false;
    if (row.place === "tab") st.tab = id;
    else if (row.place === "dock" && id === "passage") st.passage = true;
    else if (row.place === "dock" && id === "advanced") { st.advanced = true; shell.buttons.advanced.setAttribute("aria-pressed", "true"); }
    else if (row.place === "drawer") { if (!st.drawers.includes(id)) openDrawer(id); }
    if (row.place !== "drawer" && st.drawers.length) closeDrawer();           // F6 leaving a drawer closes it
    relayout();
    st.pane = id;
    return focusPane(board, id);
  }
  const offs = [];
  const on = (type, fn) => { root.addEventListener(type, fn); offs.push(() => root.removeEventListener(type, fn)); };
  on("keydown", (e) => {
    if (e.key !== "F6") return;
    e.preventDefault();
    const from = paneOf(board, doc.activeElement) || st.pane;
    const to = D.nextPane(layout, from, e.shiftKey ? -1 : 1);
    if (to) goTo(to);
  });
  on("focusin", () => { const p = paneOf(board, doc.activeElement); if (p) st.pane = p; });
  on("keydown", (e) => {
    if (e.key !== "Escape" || !st.drawers.length || e.defaultPrevented) return;
    e.preventDefault();
    const back = closeDrawer();
    relayout();
    const target = back && !layout.panes.find((p) => p.id === back && p.place === "drawer") ? back : "page";
    st.pane = target; focusPane(board, target);
  });
  shell.on("command", ({ text }) => {
    const w = text.toLowerCase().replace(/^(focus|show|go)\s+/, "").trim();
    if (PANE_LABELS[w]) goTo(w); else shell.say(`Studio commands: ${Object.keys(PANE_LABELS).join(", ")}; layout A|B|C`, true);
  });

  // ---- the selection (select only)
  function selectPanel(id) {
    st.selected = id;
    markSelected();
    factsHost.textContent = "";
    const f = id ? panelFacts(st.text, id, yaml) : null;
    root.dataset.selected = id || "";
    if (!f) { factsHost.append(h("p", { cls: "rs-note", text: id ? `Panel ${id} is not written in this Sutra as a plain panel (a fragment's panels are the fragment's).` : "Nothing selected: click a panel on the page." })); return; }
    factsHost.append(h("p", { cls: "rs-fact-head", text: [f.id, f.kind, f.title].filter(Boolean).join(" - ") }),
      h("dl", { cls: "rs-facts" }, f.facts.flatMap((x) => [h("dt", { text: x.key }), h("dd", { text: x.value })])));
  }
  function markSelected() {
    const sr = view.querySelector("elements-view") && view.querySelector("elements-view").shadowRoot;
    if (!sr) return;
    sr.querySelectorAll("[data-panel]").forEach((n) => { const on = n.getAttribute("data-panel") === st.selected; n.toggleAttribute("data-rs-selected", on); n.style.outline = on ? "2px solid var(--d-accent, #4a90d9)" : ""; });
  }
  selectPanel(null);

  // ---- the editor (Advanced), with the host's check as its live lint
  const check = async (text) => {
    const mine = ++st.checks;
    const res = await host.check(text, st.path || "case.sutra.yaml");
    if (mine === st.checks) { st.problems = editorProblems(res); root.dataset.problems = String(st.problems.length); refreshState(); }
    return editorProblems(res);
  };
  const editor = new inputs.CodeEditor(srcHost, { mode: "yaml", value: "", height: 220, lint: check, lintDelay: 300, label: "Sutra source", keys: { "Ctrl-S": () => save(), "Cmd-S": () => save() } });
  const diff = new inputs.CodeDiff(diffHost, { original: "", value: "", mode: "yaml", layout: "unified", labels: ["Saved", "Editing"] });

  const dirty = () => st.text !== st.saved;
  const refreshState = () => {
    const word = !st.path ? "" : dirty() ? "Unsaved changes" : "Saved";
    shell.setActions({ save: !st.path ? "Open a Sutra first" : !supports(host, "save") ? "This host does not save" : dirty() ? true : "Nothing to save" });
    statusText.dataset.state = !st.path ? "" : dirty() ? "dirty" : "saved";
    statusText.textContent = word ? `${word} · Check ${st.problems.length} problem${st.problems.length === 1 ? "" : "s"}` : "";
    diffTitle.textContent = dirty() ? "Changes (unsaved)" : "Changes";
    diff.setTexts(st.saved, st.text);
    shell.setTitle(st.path || "");
    board.panes.page.heading.textContent = st.path ? `Page: ${st.path}` : "Page";
  };
  editor.on("change", ({ value }) => {
    st.text = value;
    refreshState();
    clearTimeout(st.timer);
    st.timer = setTimeout(() => paint(st.text).catch(fail), 350);
  });

  /** Paints what the host answers to preview: the text for <rachana-view>, or a ViewModel the host computed (with its marks). */
  async function paint(text) {
    const p = await host.preview(text, { path: st.path });
    if (p && p.sutra !== undefined) { view.hidden = false; vmView.hidden = true; view.sutra = p.sutra; }
    else if (p && p.viewModel) {
      view.hidden = true; vmView.hidden = false;
      vmView.viewModel = p.viewModel;
      if (p.marks) { vmView.marks = p.marks; vmView.setAttribute("data-marks", String(p.marks.length)); } else vmView.removeAttribute("data-marks");
      root.dataset.painted = String(Number(root.dataset.painted || 0) + 1);
    } else throw new Error("the host's preview answered neither {sutra} nor {viewModel}");
    return p;
  }
  async function openSutra(path) {
    if (st.path && dirty() && !window.confirm("Discard the unsaved changes of " + st.path + "?")) { fileSelect.setValue(st.path); return; }
    const o = await host.open(path);
    st.path = path; st.saved = o.text; st.text = o.text; st.version = o.version; st.migrated = !!o.migrated;
    editor.setValue(o.text);
    refreshState();
    await refreshOffer();
    await paint(o.text);
    if (st.migrated) core.toast({ text: `${path} was an older report; it is shown as a Sutra and saved as one` });
    selectPanel(null);
    if (st.frag) chooseFragment(st.frag);
  }
  const fileHost = h("div", { cls: "rs-file" });
  shell.crumbEl.after(fileHost);
  const fileSelect = new inputs.Select(fileHost, { options: project.sutras.map((p) => ({ value: p, label: p })), label: "Sutra", search: "auto", placeholder: "Open a Sutra" });
  fileSelect.on("change", ({ value }) => { if (value && value !== st.path) openSutra(value).catch(fail); });

  async function save() {
    if (!st.path || !dirty() || !supports(host, "save")) return;
    try {
      const r = await host.save(st.path, st.text, st.version === undefined ? undefined : { version: st.version });
      st.saved = st.text;
      if (r && r.version !== undefined) st.version = r.version;
      st.migrated = false;
      refreshState();
      core.toast({ text: `Saved ${st.path}` });
    } catch (e) { fail(e); }
  }
  on("keydown", (e) => { if ((e.ctrlKey || e.metaKey) && e.key === "s") { e.preventDefault(); save(); } });
  const fail = (e) => { statusText.dataset.state = "bad"; statusText.textContent = String(e.message || e); core.toast({ text: String(e.message || e) }); };

  /** Asks the host's offer again for the open document (after Add data, or when the person's rights changed) and redraws the Fields tree. */
  async function refreshOffer() {
    const o = await host.offer({ path: st.path });
    project.tables = o.tables;
    outline.setNodes(fieldNodes(o));
    if (st.frag) chooseFragment(st.frag);
    return o;
  }
  /** The host's Add data drawer; when it closes, what it added is on offer (the host answers {added: [names]}). */
  async function addData() {
    const r = await host.addData();
    await refreshOffer();
    const n = (r && r.added ? r.added : []).length;
    core.toast({ text: n ? `Added ${r.added.join(", ")}` : "No data was added" });
    return r;
  }

  // ---- the fragment's form
  let form = null;
  function chooseFragment(frag, values = null) {
    st.frag = frag;
    drawPalette();
    const tables = tablesOf(st.text, project.tables, yaml), spec = formSpec(frag, tables, values);
    formTitle.textContent = `Insert a fragment - ${frag.library}/${frag.name}@${frag.major}`;
    formHost.textContent = "";
    formHost.append(h("p", { cls: "rs-note", text: frag.summary }));
    const box = h("div");
    formHost.append(box);
    if (form) form.destroy();
    form = new inputs.Form(box, { schema: spec.schema, value: spec.values, submitLabel: "Insert into Sutra", resetButton: false, doneText: "", onSubmit: (v) => insert(frag, v) });
    form.on("change", ({ path, values: v }) => {
      const m = path.match(/^([\w-]+)\.from$/);
      if (!m) return;
      const t = tablesOf(st.text, project.tables, yaml).find((x) => x.name === v[m[1]].from);
      v[m[1]].columns = proposeMapping(frag.params[m[1]].columns || {}, t ? t.columns : []);
      chooseFragment(frag, v);
    });
    root.dataset.form = `${frag.library}/${frag.name}`;
  }
  function insert(frag, values) {
    const r = insertUse(st.text, frag, values, tablesOf(st.text, project.tables, yaml), yaml);
    if (r.error) { fail(new Error(r.error)); return; }
    editor.setValue(r.text);
    if (editor.cm) editor.cm.setCursor({ line: editor.cm.lineCount() - 1, ch: 0 });
    core.toast({ text: `Inserted ${frag.name}` });
  }

  drawPalette();
  relayout();
  const said = supports(host, "passage") ? await host.passage("read", {}) : absent("passage");
  passageNote.textContent = said.words || "";
  if (project.problems.length) previewNote.textContent = `Libraries not loaded: ${project.problems.join("; ")}`;
  if (project.sutras.length) { fileSelect.setValue(project.sutras[0]); await openSutra(project.sutras[0]); }
  root.dataset.ready = "yes";
  const handle = { open: (path) => openSutra(path), refreshOffer, addData, destroy() {
    clearTimeout(st.timer); offs.forEach((f) => f()); resizer.disconnect(); shell.destroy && shell.destroy(); root.textContent = ""; root.dataset.ready = "no";
    if (window.__studio && window.__studio.state === st) delete window.__studio;
  } };
  window.__studio = { handle, vmView, paint, state: st, nav, shell, board, editor, view, host, openSutra, chooseFragment, goTo, relayout, layout: () => layout, outline };
  return handle;
}
