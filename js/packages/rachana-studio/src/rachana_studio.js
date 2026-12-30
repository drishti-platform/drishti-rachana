// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Rachana Studio: the canvas shell. One Drishti Elements DesignerShell (header, layout picker A / B / C, the command line of C, the
// status bar) holds one board of panes: Fields (the tables on offer and the fragments), Passage (the person's words; empty until the
// passage pipeline exists), Page (the live <rachana-view>, select only), Properties (the facts of the selection and the fragment
// form) and Advanced (the Sutra text with the compiler bundle's problems, and the changes). Elements' pane layout model says which
// panes show where, at the width of the window. Everything the Studio needs from outside comes through the StudioHost port
// (studio_host.js): it never reads a server itself. Every control is a Drishti Elements widget.
import { fragmentsOf, tablesOf, formSpec, proposeMapping, insertUse, whereText, editorProblems, fieldNodes, fieldIndex, modelCompletions, lineMap, marksWords, errorWords } from "./rachana_studio_model.js";
import { SutraWriter, panelItems } from "./rachana_studio_writer.js";
import { structuralCommands, VISUAL_KINDS, listOf } from "./rachana_studio_commands.js";
import { dragResize } from "./rachana_studio_drag.js";
import { designLint, testFindings } from "./rachana_studio_lint.js";
import { propertyCommands } from "./rachana_studio_edits.js";
import { buildProperties } from "./rachana_studio_props.js";
import { buildCatalogue, whereErrors } from "./rachana_studio_catalogue.js";
import { buildPassage } from "./rachana_studio_passage_pane.js";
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
 * `destroy()` takes Studio down (its listeners are on `root`, so a page can start and stop Studio any number of times). */
export async function startStudio(root, host = staticFilesHost(call, fetchText)) {
  const bad = portProblem(host);
  if (bad) throw new Error(`not a StudioHost of this Studio: ${bad}`);
  const lacking = missingMethods(host);
  if (lacking.length) throw new Error(`not a StudioHost: missing ${lacking.join(", ")}`);
  const E = window.Drishti.elements, core = E.kernel, D = E.designer,
    inputs = { Select: E.inputs_core.Select, NavList: E.inputs_core.NavList, Form: E.inputs_forms.Form, CodeDiff: E.inputs_code.CodeDiff, CodeEditor: E.inputs_code.CodeEditor },      // Elements 4.0: one library per family
    yaml = window.jsyaml, doc = root.ownerDocument;
  /** The arrangement of each shell layout, from Elements' rows (the shell names them: studio = A, side-by-side = B, terminal = C). */
  const ARRANGEMENT_OF = Object.fromEntries(Object.values(D.PANE_ARRANGEMENTS).map((a) => [a.shell, a.id]));
  const h = (tag, p, kids) => core.h(doc, tag, p, kids);
  const [{ libraries, problems: libProblems }, listed] = await Promise.all([host.libraries(), host.list()]);
  const offer = await host.offer({ path: listed.documents.length ? listed.documents[0].path : null });
  const project = { libraries, problems: libProblems, tables: offer.tables, modelHref: offer.modelHref, hierarchies: offer.hierarchies, sutras: listed.documents.map((d) => d.path) };
  const labels = new Map(listed.documents.filter((d) => d.label && d.label !== d.path).map((d) => [d.path, d.label]));   // path -> the title the person knows the item by; the path (an id such as bi-xxxx) only when there is no title
  const nameOf = (p) => labels.get(p) || p;
  const libs = project.libraries.map((l) => ({ ...l, ...fragmentsOf(l, yaml) }));
  const fragments = libs.flatMap((l) => l.fragments);
  const libFiles = {};
  for (const l of project.libraries) for (const [n, t] of Object.entries(l.files)) libFiles[`rachana_libs/${l.name}/${n}`] = t;

  const writer = new SutraWriter({ yaml, yamlRanges: D.yamlRanges, pathAtLine: D.pathAtLine, CommandStack: D.CommandStack, setKey: D.setKey, setKeyText: D.setKeyText, removeKey: D.removeKey, insertItem: D.insertItem,
    insertItemText: D.insertItemText, removeItem: D.removeItem, moveItem: D.moveItem, clampSpan: D.clampSpan, clampHeight: D.clampHeight, settle: D.settle, clampRect: D.clampRect }, "");
  const cmds = { ...structuralCommands(writer.deps), ...propertyCommands(writer.deps) };            // the producers of the canvas and of the Properties: every one runs through writer.change
  let props = null;                                              // the Properties sections (built after the canvas commands exist)
  let canvasReady = false;                                       // the canvas bar exists (select() runs once before it is built)
  const st = { path: null, problems: [], frag: null, timer: null, checks: 0, testRuns: 0, testFindings: [], previews: 0, version: undefined, migrated: false, arrangement: "B", tab: "page", advanced: false, passage: false, drawers: [], pane: null, selected: null, selectedDom: null, lineOf: new Map(), abort: null, origin: null };
  Object.defineProperties(st, { text: { get: () => writer.text, enumerable: true }, saved: { get: () => writer.saved, enumerable: true } });

  // ---- the shell: header, layout picker, command line (C), status bar. No `label` option: Elements 5.0 keeps the shell's label
  // as a read-only default (words through the words hook), so a host value stops the shell; the title names the Studio.
  const shell = new D.DesignerShell(root, { title: "Rachana Studio", crumbs: ["Studio"], modes: false, preview: false, layout: "side-by-side", docs: true,
    newItems: [{ id: "report", label: "Report" }, { id: "board", label: "Board" }, { id: "theme", label: "Theme" }, { id: "table", label: "Table" }, { id: "model", label: "Model" }],
    actions: [{ id: "undo", label: "Undo", title: "Undo the last change (Ctrl+Z)", attrs: { "data-rs": "undo" } }, { id: "redo", label: "Redo", title: "Redo (Ctrl+Y)", attrs: { "data-rs": "redo" } },
      { id: "advanced", label: "Advanced", title: "Show the Sutra text under the page", toggle: true, attrs: { "data-rs": "advanced" }, enabled: true },
      { id: "save", label: "Save", title: "Save the Sutra (Ctrl+S)", primary: true, attrs: { "data-rs": "save" } },
      { id: "save-copy", label: "Save a copy", title: "Save a copy of this Sutra as a new item of yours", attrs: { "data-rs": "save-copy" } },
      { id: "propose", label: "Propose", title: "Save, then ask a second person to review it (four eyes)", attrs: { "data-rs": "propose" } }] });
  const statusText = h("span", { attrs: { role: "status" }, data: { rs: "status" } });
  shell.statusBar.append(statusText);

  // ---- Fields: the tree of the host's offer, then the fragments of the libraries
  const treeHost = h("div", { cls: "rs-tree", data: { rs: "fields" } });
  const perspectiveNow = () => { const d = writer.parse && writer.parse.doc; return d && typeof d.perspective === "string" ? d.perspective : ""; };   // the perspective the text names ("" = every field)
  let offered = offer;                                             // the host's last offer (Fields redraws from it when the perspective changes)
  const nodes = fieldNodes(offer, { perspective: perspectiveNow() });
  const Outline = (E.tree_core && E.tree_core.TreeOutline) || D.Outline;
  let fields = fieldIndex(offer);                                  // column node id -> {name, measure, date}: what the host's suggest is asked with
  const outline = new Outline(treeHost, { title: "Field", label: "Tables and columns on offer", nodes, readOnly: true, openDepth: 0, fitRows: 12,
    text: (n) => `${n.label} ${n.data.words || ""} ${n.kind}`, marks: (n) => n.data.marks || [],            // search reads the names, the display names and the descriptions
    button: (n) => (fields.has(n.id) ? { label: `Add ${n.label} to the page`, title: "Add to the page (Enter), or drag onto the page or onto a panel", attrs: { "data-field": n.id } } : null),
    activate: (n) => { if (fields.has(n.id)) dropFields([fields.get(n.id)], sel()); },
    wire: (n, line) => { if (fields.has(n.id)) { line.setAttribute("draggable", "true"); line.addEventListener("dragstart", (e) => { e.dataTransfer.setData("application/x-rachana-field", JSON.stringify(fields.get(n.id))); e.dataTransfer.setData("text/plain", n.label); e.dataTransfer.effectAllowed = "copy"; }); } } });
  // the Fields header: search over names, display names and descriptions; the perspective the document reads (the offer lists them; one is written as `perspective:`)
  const searchBox = h("div", { cls: "rs-fsearch", data: { rs: "fields-search" } }), perspBox = h("div", { cls: "rs-fpersp", data: { rs: "perspective" }, attrs: { hidden: "" } });
  const searchForm = new inputs.Form(searchBox, { schema: { type: "object", properties: { q: { type: "string", title: "Search fields", placeholder: "name, display name or description" } } }, value: { q: "" }, live: true, readOnly: false });
  searchForm.on("change", (e) => { outline.filter(String((e.values && e.values.q) || "")); });
  let perspSelect = null;
  const drawPerspective = () => {
    const names = (offered.perspectives || []).filter((x) => x && x.name);
    perspBox.hidden = !names.length;
    if (!names.length) { perspSelect = null; perspBox.textContent = ""; return; }
    const now = perspectiveNow();
    if (!perspSelect) {
      perspBox.textContent = "";
      perspSelect = new inputs.Select(perspBox, { options: [], label: "Perspective", value: now });
      perspSelect.on("change", ({ value }) => { if ((value || "") !== perspectiveNow()) run(value ? `Perspective ${value}` : "Perspective: every field", "setPerspective", { name: value || "" }, "perspective"); });
    }
    perspSelect.setOptions([{ value: "", label: "every field" }, ...names.map((x) => ({ value: x.name, label: x.title || x.name }))], names.some((x) => x.name === now) ? now : "");
  };
  let shownPerspective = perspectiveNow();
  /** Draws the Fields tree again from the last offer, for the perspective the text names now (the search stays). */
  const drawFields = () => {
    shownPerspective = perspectiveNow();
    fields = fieldIndex(offered);
    outline.setNodes(fieldNodes(offered, { perspective: shownPerspective }));
    const q = searchForm.getField ? searchForm.getField("q") : ""; if (q) outline.filter(String(q));
    drawPerspective();
  };
  const addBtn = supports(host, "addData") ? h("button", { cls: "di-btn", text: "Add data", attrs: { type: "button", title: "Add a table through the host's Add data drawer" }, data: { rs: "add-data" }, on: { click: () => addData().catch(fail) } }) : null;
  const items = fragments.map((f) => ({ id: `${f.library}/${f.name}`, label: f.name, detail: [f.category, f.summary].filter(Boolean).join(" - "), group: `${f.library} (${fragments.filter((x) => x.library === f.library).length})`, frag: f }));
  const byId = new Map(items.map((i) => [i.id, i.frag]));
  const count = h("div", { cls: "rs-count", text: `${items.length} fragments from ${libs.map((l) => `${l.name} ${l.version}`).join(", ") || "no library"}` });
  const palBody = h("div", { data: { rs: "palette" } });
  const nav = new inputs.NavList(palBody, { items, label: "Fragments", placeholder: "Search fragments...", empty: "No fragment matches" });
  nav.query.dataset.rs = "frag-search";
  nav.on("change", ({ value }) => { if (byId.has(value) && byId.get(value) !== st.frag) chooseFragment(byId.get(value)); });
  const drawPalette = () => { if (st.frag) nav.setValue(`${st.frag.library}/${st.frag.name}`); };

  // ---- Passage: the words, the Plan, the Questions (S6); all through host.passage, one writer command per compose
  const passage = buildPassage({ h, host, supports, absent, writer, select: (path) => select(path, "passage"), toast: (text) => core.toast({ text }) });
  const passageBody = passage.el;

  // ---- Page: the live preview
  const view = doc.createElement("rachana-view");
  if (host.data) view.setAttribute("data", host.data);
  if (host.runtime) view.setAttribute("runtime", host.runtime);
  view.setAttribute("complete", "");
  view.files = libFiles;
  const previewNote = h("div", { cls: "rs-note", data: { rs: "preview-note" } });
  const marksNote = h("div", { cls: "rs-note", data: { rs: "marks-note" }, attrs: { role: "status" } });          // what the host says about the answers: masked, partial, stale ...
  const canvasBar = h("div", { cls: "rs-canvasbar", attrs: { role: "toolbar", "aria-label": "Canvas" }, data: { rs: "canvasbar" } });
  const vmView = doc.createElement("elements-view");                   // a host that answers {viewModel} is painted by Elements' own painter
  vmView.hidden = true;
  const frame = h("div", { cls: "rs-frame", attrs: { hidden: "", "aria-hidden": "true" }, data: { rs: "frame" } }, ["e", "s", "se"].map((edge) => h("span", { cls: `rs-handle rs-handle-${edge}`, attrs: { title: edge === "e" ? "Drag to change the width" : edge === "s" ? "Drag to change the height" : "Drag to change the width and the height" }, data: { handle: edge } })));
  const stage = h("div", { cls: "rs-stage", data: { rs: "stage" } }, [view, vmView, frame]);       // the page and, over the selected panel, its three edges to drag
  view.addEventListener("rachana-view:ready", () => { previewNote.textContent = ""; root.dataset.painted = String(Number(root.dataset.painted || 0) + 1); markSelected(); });
  view.addEventListener("rachana-view:error", (e) => { previewNote.textContent = `The preview cannot show this text: ${e.detail.error.message}`; root.dataset.previewError = e.detail.error.message; });
  // select only: a click on a panel selects it; Properties shows its facts. A painting host's panels carry the line of the item that made them
  // (`srcLine`): the item is `pathAt(line)`, the road the Problems dock takes; with no line the panel's written id is the way (a text host).
  const onPanelClick = (e) => {
    const n = e.composedPath().find((x) => x.getAttribute && x.getAttribute("data-panel"));
    const dom = n ? n.getAttribute("data-panel") : null;
    const line = dom ? st.lineOf.get(dom) : null;
    select(dom ? (line ? writer.pathAt(line) : writer.pathOfPanel(dom)) : null, "page", dom);
  };
  let justDragged = false;                                         // a drag that ended on a panel is not a click on it
  const pathOfEvent = (e) => {
    const n = e.composedPath().find((x) => x.getAttribute && x.getAttribute("data-panel"));
    const dom = n ? n.getAttribute("data-panel") : null, line = dom ? st.lineOf.get(dom) : null;
    return dom ? (line ? writer.pathAt(line) : writer.pathOfPanel(dom)) : null;
  };
  for (const v of [view, vmView]) {
    v.addEventListener("click", (e) => { if (justDragged) { justDragged = false; return; } onPanelClick(e); });
    // a field dragged from Fields: onto a panel it joins that panel's wells, onto the page it makes the best visual
    v.addEventListener("dragover", (e) => { if (e.dataTransfer && [...e.dataTransfer.types].includes("application/x-rachana-field")) { e.preventDefault(); e.dataTransfer.dropEffect = "copy"; } });
    v.addEventListener("drop", (e) => { const raw = e.dataTransfer && e.dataTransfer.getData("application/x-rachana-field"); if (!raw) return; e.preventDefault(); dropFields([JSON.parse(raw)], pathOfEvent(e)); });
    // a panel dragged onto another panel of the same list takes its place (the pointer path of Earlier/Later)
    let from = null;
    v.addEventListener("pointerdown", (e) => { from = e.button === 0 ? pathOfEvent(e) : null; });
    v.addEventListener("pointerup", (e) => {
      const to = from ? pathOfEvent(e) : null, a = from; from = null;
      const la = a && listOf(a), lb = to && listOf(to);
      if (la && lb && a !== to && la[0] === lb[0]) { justDragged = true; run("Move panel", "move", { path: a, to: lb[1] }); }
    });
  }

  // ---- Properties: the facts of the selection, then the form of the chosen fragment
  const factsHost = h("div", { data: { rs: "facts" } });
  const cat = buildCatalogue({ h, inputs, core, doc });                // the fragment's card, its Parameters form, the YAML Insert writes and the check line (A13)
  const formHost = cat.formHost;

  // ---- Advanced: the Sutra text (with the check as its lint) and the changes
  const srcHost = h("div", { cls: "rs-code", data: { rs: "source" } });
  const diffHost = h("div", { data: { rs: "diff" } });
  const diffTitle = h("h3", { text: "Changes" });

  const board = makeBoard(h, {
    fields: { title: "Fields", body: [h("h3", { text: "Tables and columns" }), perspBox, searchBox, treeHost, ...(addBtn ? [addBtn] : []), h("h3", { text: "Fragments" }), count, palBody] },
    passage: { title: "Passage", body: passageBody },
    page: { title: "Page", body: [canvasBar, previewNote, stage, marksNote] },
    properties: { title: "Properties", body: [cat.el, h("h3", { text: "Selection" }), factsHost] },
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
    tools.tabPassage.hidden = tools.tabPage.hidden = !(a === "A" && size !== "phone") && size !== "phone";
    tools.tabPassage.setAttribute("aria-pressed", String(st.tab === "passage")); tools.tabPage.setAttribute("aria-pressed", String(st.tab === "page"));
    tools.fields.hidden = tools.properties.hidden = size === "wide";
    tools.fields.setAttribute("aria-pressed", String(st.drawers.includes("fields"))); tools.properties.setAttribute("aria-pressed", String(st.drawers.includes("properties")));
    tools.passage.hidden = !(a === "C" && size !== "phone");
    tools.passage.setAttribute("aria-pressed", String(st.passage));
    board.tools.hidden = [tools.tabPassage, tools.tabPage, tools.fields, tools.properties, tools.passage].every((t) => t.hidden);
    if (size === "phone") phoneSheets(layout);
    root.dataset.arrangement = a; root.dataset.size = size;
    placeFrame();
    if (st.advanced) setTimeout(() => pane.refresh(), 0);
  }
  /** A phone (S7): Passage | Page is a switch (one of the two shows); Fields and Properties are bottom sheets opened from the tools bar, one at a time. */
  function phoneSheets(l) {
    const tab = st.tab === "passage" ? "passage" : "page";
    board.panes.passage.hidden = tab !== "passage"; board.panes.page.hidden = tab !== "page";
    ["fields", "properties"].forEach((id) => { const el = board.panes[id]; el.hidden = !st.drawers.includes(id); el.dataset.place = "sheet"; });
    tools.tabPassage.setAttribute("aria-pressed", String(tab === "passage")); tools.tabPage.setAttribute("aria-pressed", String(tab === "page"));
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
  shell.on("action", ({ id, pressed }) => { if (id === "advanced") { st.advanced = !!pressed; relayout(); if (pressed) focusPane(board, "advanced"); } else if (id === "save") save(); else if (id === "save-copy") save({ copy: true }); else if (id === "propose") propose().catch(fail); else if (id === "undo") undo(); else if (id === "redo") redo(); });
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

  // ---- the selection: a YAML path on the writer's parse ("panels[2]"); the page, Properties and the Advanced lines all follow it
  /** Selects a panel path (null: nothing). `source` is where it came from (page, yaml, problem); `dom` is the id the page painted it as. */
  function select(path, source, dom) {
    if (path && !writer.parse.doc) path = null;
    writer.setSelection(path ? [path] : []);
    path = writer.selection[0] || null;
    st.selected = path;
    st.selectedDom = path ? (dom || writer.idOf(path)) : (dom || null);
    markSelected();
    factsHost.textContent = "";
    const f = path ? writer.facts(path) : null;
    root.dataset.selected = path || "";
    if (path && source !== "yaml" && pane) pane.highlight(path, st.advanced);
    if (!path && source !== "yaml" && pane) pane.editor.highlight(null);
    drawBar();
    passage.mark(path);
    if (props) props.redraw(st.origin);
    if (!f) { factsHost.append(h("p", { cls: "rs-note", text: st.selectedDom ? `Panel ${st.selectedDom} is not written in this Sutra as a plain panel (a fragment's panels are the fragment's).` : "Nothing selected: click a panel on the page." })); return; }
    factsHost.append(h("p", { cls: "rs-fact-head", text: [f.id, f.kind, f.title].filter(Boolean).join(" - ") }),
      h("p", { cls: "rs-note", text: `${path}${f.line ? `, line ${f.line}` : ""}` }),
      h("dl", { cls: "rs-facts" }, f.facts.flatMap((x) => [h("dt", { text: x.key }), h("dd", { text: x.value })])));
  }
  /** The mark of the selected panel is the painter's own attribute (`selected`, the panel ids): Studio writes nothing into its shadow root. */
  function markSelected() {
    const painter = vmView.hidden ? view.querySelector("elements-view") : vmView;
    if (!painter) { placeFrame(); return; }
    if (st.selectedDom) painter.setAttribute("selected", st.selectedDom); else painter.removeAttribute("selected");
    placeFrame();
    requestAnimationFrame(placeFrame);                                      // the painter lays the panels out after it is told
  }
  const painterOf = () => (vmView.hidden ? view.querySelector("elements-view") : vmView);
  /** The painted element of a panel (the painter's shadow root holds it; the id is the one the page paints). */
  const panelEl = (dom) => { const p = painterOf(), r = p && (p.shadowRoot || p); return r && dom ? r.querySelector(`[data-panel="${CSS.escape(dom)}"]`) : null; };
  /** The three edges over the selected panel: a frame the size of the painted panel, in Studio's own layer (nothing is written into the painter). */
  function placeFrame() {
    const el = st.selected && st.selectedDom ? panelEl(st.selectedDom) : null;
    if (!el || !listOf(st.selected || "")) { frame.hidden = true; return; }
    const a = el.getBoundingClientRect(), b = stage.getBoundingClientRect();
    frame.hidden = false;
    Object.assign(frame.style, { left: `${a.left - b.left}px`, top: `${a.top - b.top}px`, width: `${a.width}px`, height: `${a.height}px` });
  }
  /** The measure of the grid the selected panel sits in: one step is a column with its gap, a row. */
  function gridGeometry(el, path) {
    const grid = el.parentElement, cs = getComputedStyle(grid), gap = parseFloat(cs.columnGap) || 0, row = parseFloat(cs.getPropertyValue("--dv-row")) || 32;
    const p = writer.parse.doc ? (({ span, height }) => ({ span: Number(span) || 12, height: Number(height) || 0 }))(valueAtPath(path) || {}) : { span: 12, height: 0 };
    return { ...p, rows: D.rowsFromPixels(el.getBoundingClientRect().height, row, 24) || 1, colStep: (grid.clientWidth + gap) / 12, rowStep: row };
  }
  const valueAtPath = (path) => { let v = writer.parse.doc; for (const m of String(path || "").matchAll(/([^.[\]]+)|\[(\d+)\]/g)) { v = v == null ? v : m[2] !== undefined ? v[Number(m[2])] : v[m[1]]; } return v; };
  frame.addEventListener("pointerdown", (e) => {
    const edge = e.target.closest && e.target.closest("[data-handle]") && e.target.closest("[data-handle]").dataset.handle, path = sel(), el = path && st.selectedDom ? panelEl(st.selectedDom) : null;
    if (!edge || !el || e.button !== 0) return;
    e.preventDefault();
    const g = gridGeometry(el, path), w0 = el.getBoundingClientRect().width, h0 = el.getBoundingClientRect().height;
    let last = null;
    core.trackPointer(e, {
      start: () => { frame.dataset.resizing = edge; },
      move: (ev) => {
        last = dragResize(edge, ev.clientX - e.clientX, ev.clientY - e.clientY, g, D);
        frame.style.width = `${w0 + (last.span - g.span) * g.colStep}px`; frame.style.height = `${h0 + (last.height || g.rows) * g.rowStep - (g.height || g.rows) * g.rowStep}px`;
      },
      end: (ev, committed) => {
        delete frame.dataset.resizing;
        if (committed && last && !last.same) run("Resize", "resize", { path, ...(last.span !== g.span ? { span: last.span } : {}), ...(last.height !== g.height ? { height: last.height } : {}) });
        else placeFrame();
      }
    }, { capture: e.target });
  });

  // ---- the editor (Advanced): Elements' YamlPane over the writer's text. An edit of it is read after a pause and becomes a command.
  const commitTyped = () => { writer.commitTyped(pane.getText()); };
  const undo = () => { commitTyped(); if (writer.undo() === null) core.toast({ text: "Nothing to undo" }); };
  const redo = () => { commitTyped(); if (writer.redo() === null) core.toast({ text: "Nothing to redo" }); };
  const pane = new D.YamlPane(srcHost, { height: 220, delay: 20, label: "Sutra source", toYaml: (m) => m.text, fromYaml: (t) => ({ text: t }), pathOf: (p) => p,
    complete: (ctx) => modelCompletions(offered, perspectiveNow(), ctx),                   // the model's fields and measures, inside a well
    keys: { "Ctrl-S": () => save(), "Cmd-S": () => save(), "Ctrl-Z": undo, "Cmd-Z": undo, "Ctrl-Y": redo, "Shift-Ctrl-Z": redo, "Shift-Cmd-Z": redo } });
  const editor = pane.editor;
  pane.on("model", ({ model }) => { writer.commitTyped(model.text); });
  pane.on("cursor", ({ line }) => {
    if (!editor.cm || !editor.cm.hasFocus()) return;
    const path = writer.pathAt(line + 1);
    if (path !== st.selected) select(path, "yaml");
  });
  select(null);
  const diff = new inputs.CodeDiff(diffHost, { original: "", value: "", mode: "yaml", layout: "unified", labels: ["Saved", "Editing"] });

  // ---- the Problems dock: the host's check (the compiler bundle's), one line each; a click goes to the panel (or the line)
  const problemsList = h("ul", { cls: "rs-problems-list", attrs: { "aria-label": "Problems" } });
  const problemsBox = h("section", { cls: "rs-problems", attrs: { "aria-label": "Problems", hidden: "" }, data: { rs: "problems" } }, [h("h3", { text: "Problems" }), problemsList]);
  shell.visual.append(problemsBox);
  function drawProblems() {
    problemsList.textContent = "";
    st.problems.forEach((p) => problemsList.append(h("li", { cls: `rs-problem rs-problem-${p.severity}` }, [h("button", { cls: "di-btn di-link", text: `Line ${p.line}: ${p.message}`, attrs: { type: "button" }, data: { rs: "problem", line: String(p.line) }, on: { click: () => goToProblem(p) } })])));
    problemsBox.hidden = !st.problems.length;
  }
  function goToProblem(p) {
    const path = writer.pathAt(p.line);
    select(path, "problem");
    if (st.advanced && editor.cm) { editor.cm.setCursor({ line: p.line - 1, ch: p.from || 0 }); editor.cm.focus(); }
    else if (path) goTo("properties");
    else { st.advanced = true; shell.buttons.advanced.setAttribute("aria-pressed", "true"); relayout(); focusPane(board, "advanced"); if (editor.cm) editor.cm.setCursor({ line: p.line - 1, ch: p.from || 0 }); }
  }

  /** ONE debounce for the Check and the Page: after every change of the text (a load runs at once). Each answer has its own sequence number: a late answer never paints over a newer one. */
  function schedule(now) { clearTimeout(st.timer); st.timer = setTimeout(runBoth, now ? 0 : (Number(host.previewDelay) || 300)); }
  function runBoth() {
    const text = writer.text;
    runCheck(text).catch(fail);
    if (writer.parse.problem) { const pr = writer.parse.problem; previewNote.textContent = `The page shows the last text that read: line ${pr.line}: ${pr.message}`; return; }
    paint(text).catch(fail);
  }
  async function runCheck(text) {
    const mine = ++st.checks;
    let res;
    try { res = await host.check(text, st.path || "case.sutra.yaml"); } catch (e) { res = { problems: [{ severity: "error", code: "check", message: `the check could not run: ${e.message || e}` }] }; }
    if (mine !== st.checks) return;
    st.compiled = editorProblems(res);
    showProblems();
    if (st.inserted) { cat.setCheck(st.inserted, st.compiled, goToProblem); st.inserted = null; }
    scheduleTests(text);
  }

  /** The design lint (A11Y, LAYOUT, PERF) as warnings after the compiler's problems: each on the line of its panel; a click goes to the panel like any problem. */
  function lintProblems() {
    const d = writer.lastGood ? writer.lastGood.doc : null;
    if (!d) return [];
    return designLint(d, st.panelMs || {}).map((w) => { const panel = /^(?:panels|pages\[\d+\]\.panels)\[\d+\]/.exec(w.path), f = panel ? writer.facts(panel[0]) : null;
      return { line: Math.max(1, (f && f.line) || 1), severity: "warning", message: `${w.code}: ${w.message}`, code: w.code }; });
  }
  /** The document's `tests:` run by the host (the optional port method `tests`), a little after the text rests: a failed test is an error on its panel's line, one that could not run a warning; a click goes to the panel. */
  function testProblems() {
    return (st.testFindings || []).map((f) => { const path = f.target ? writer.pathOfPanel(f.target) : null, facts = path ? writer.facts(path) : null, at = writer.linesOf("tests");
      return { line: Math.max(1, (facts && facts.line) || (at && at[0]) || 1), severity: f.severity, message: f.message, code: f.code }; });
  }
  function scheduleTests(text) {
    clearTimeout(st.testTimer);
    const d = writer.lastGood ? writer.lastGood.doc : null;
    if (!supports(host, "tests") || !d || !Array.isArray(d.tests) || !d.tests.length) { if (st.testFindings && st.testFindings.length) { st.testFindings = []; showProblems(); } return; }
    st.testTimer = setTimeout(async () => {
      const mine = ++st.testRuns;
      let res;
      try { res = await host.tests(text, { path: st.path }, host.testRole ? { role: host.testRole } : undefined); } catch (e) { res = { results: [{ name: "tests", status: "error", message: `the tests could not run: ${e.message || e}` }] }; }
      if (mine !== st.testRuns) return;
      st.testFindings = testFindings(res); showProblems();
    }, Number(host.testsDelay) || 1200);
  }
  /** The compiler's problems, then the design lint's warnings (`data-problems` counts the compiler's; `data-lint` the lint's). */
  function showProblems() {
    const lint = lintProblems();
    st.problems = [...(st.compiled || []), ...testProblems(), ...lint];
    editor.setProblems(st.problems);
    root.dataset.problems = String((st.compiled || []).length); root.dataset.lint = String(lint.length);
    drawProblems(); refreshState();
  }
  const dirty = () => writer.dirty;
  const refreshState = () => {
    const word = !st.path ? "" : dirty() ? "Unsaved changes" : "Saved";
    shell.setActions({ save: !st.path ? "Open a Sutra first" : !supports(host, "save") ? "This host does not save" : st.readOnly ? "Read-only: use Save a copy" : dirty() ? true : "Nothing to save",
      "save-copy": !st.path ? "Open a Sutra first" : !supports(host, "save") ? "This host does not save" : true });
    statusText.dataset.state = !st.path ? "" : dirty() ? "dirty" : "saved";
    statusText.textContent = word ? `${word} · Check ${st.problems.length} problem${st.problems.length === 1 ? "" : "s"}` : "";
    diffTitle.textContent = dirty() ? "Changes (unsaved)" : "Changes";
    diff.setTexts(writer.saved, writer.text); drawTabs();
    shell.setLabel("propose", st.review === false ? "Publish" : "Propose");
    shell.setActions({ propose: !st.path ? "Open a Sutra first" : !supports(host, "propose") ? "This host does not propose for review" : st.proposed ? "Already proposed: it waits for its reviewer" : true });
    shell.setActions({ undo: writer.canUndo() ? true : "Nothing to undo", redo: writer.canRedo() ? true : "Nothing to redo" });
    shell.setTitle(st.path || "");
    board.panes.page.heading.textContent = st.path ? `Page: ${st.path}` : "Page";
  };
  /** Paints what the host answers to preview: the text for <rachana-view>, or a ViewModel the host computed (with its marks). A late answer is dropped. */
  async function paint(text) {
    const mine = ++st.previews;
    if (st.abort) st.abort.abort();                                              // a superseded request costs a real query: it is told to stop
    const ac = typeof AbortController === "function" ? new AbortController() : null;
    st.abort = ac;
    let p;
    try { p = await host.preview(text, { path: st.path }, ac ? { signal: ac.signal } : undefined); }
    catch (e) { if ((e && e.name === "AbortError") || mine !== st.previews) return null; throw e; }
    if (mine !== st.previews) return null;
    if (st.abort === ac) st.abort = null;
    if (p && p.sutra !== undefined) { view.hidden = false; vmView.hidden = true; view.sutra = p.sutra; previewNote.textContent = ""; marksNote.textContent = ""; st.lineOf = new Map(); }
    else if (p && p.viewModel) {
      view.hidden = true; vmView.hidden = false;
      st.lineOf = lineMap(p.viewModel);
      st.panelMs = Object.fromEntries([...(p.viewModel.panels || []).map((x) => [x && x.id, x && x.ms]), ...(p.marks || []).map((m) => [m && m.panel, m && m.ms])].filter(([id, ms]) => id !== undefined && id !== null && Number(ms) > 0).map(([id, ms]) => [String(id), Number(ms)]));
      const app = typeof window !== "undefined" && window.RachanaApp;              // a page of an application (contract 1.10): the application painter of <rachana-view>
      if (app && app.isAppView(p.viewModel)) { st.appPage = st.appPage || new app.AppPage({ painter: vmView, host: { log: (t) => { previewNote.textContent = t; } } }); st.appPage.paint(p.viewModel); }
      else vmView.viewModel = p.viewModel;
      if (p.marks) { vmView.marks = p.marks; vmView.setAttribute("data-marks", String(p.marks.length)); } else vmView.removeAttribute("data-marks");
      marksNote.textContent = marksWords(p.marks);
      previewNote.textContent = errorWords(p.viewModel);
      root.dataset.painted = String(Number(root.dataset.painted || 0) + 1);
      markSelected();
      if (st.compiled) showProblems();                                           // the PERF warnings come from this answer
    } else throw new Error("the host's preview answered neither {sutra} nor {viewModel}");
    return p;
  }
  /** The question before text is thrown away, on an Elements dialog. */
  const confirmDiscard = (path) => shell.confirm("Discard unsaved changes?", `${path} has changes that are not saved. Closing it throws them away.`, { yes: "Discard", no: "Keep editing" });

  // ---- open items (C3 row 15): each open Sutra is a tab and keeps its own document, history (undo), selection and state; the shown one is the live writer
  const META = ["path", "version", "migrated", "readOnly", "review", "proposed", "compiled"];
  const parked = new Map();                                    // path -> {snap, meta, selected}: the open items that are not shown
  const order = [];                                            // the open paths, in the order they were opened
  const parkCurrent = () => { if (st.path) parked.set(st.path, { snap: writer.snapshot(), meta: Object.fromEntries(META.map((k) => [k, st[k]])), selected: st.selected }); };
  function drawTabs() {
    shell.setDocs(order.map((p) => ({ id: p, label: `${p === st.path ? (dirty() ? "• " : "") : parked.get(p) && parked.get(p).snap.saved !== parked.get(p).snap._text ? "• " : ""}${nameOf(p)}`, href: `#${encodeURIComponent(p)}`, title: p, current: p === st.path })));
    root.dataset.tabs = String(order.length);
  }
  /** Brings a parked item back as the shown one (the one shown is parked first unless it was just closed). */
  function resume(path) {
    const t = parked.get(path); parked.delete(path);
    Object.assign(st, t.meta);
    writer.restore(t.snap);
    root.dataset.readonly = st.readOnly ? "yes" : "no"; readOnlyNote.hidden = !st.readOnly; if (editor.cm) editor.cm.setOption("readOnly", st.readOnly);
    showMigrated();
    fileSelect.setValue(path);
    select(t.selected || null, "tab");
    refreshOffer().catch(fail);
    schedule(true); drawTabs();
  }
  async function openSutra(path) {
    if (path === st.path) return;
    if (parked.has(path)) { parkCurrent(); resume(path); return; }
    const o = await host.open(path);
    if (o && (o.label || o.title)) { labels.set(path, String(o.label || o.title)); fileSelect.setOptions(project.sutras.map((x) => ({ value: x, label: nameOf(x) })), path); }
    parkCurrent();
    st.path = path; st.version = o.version; st.migrated = !!o.migrated; setReadOnly(!!o.readOnly && !o.migrated); st.review = o.reviewRequired; st.proposed = !!o.proposed; st.compiled = null; st.testFindings = [];   // a reopened item says whether it waits for its reviewer (the host knows; the button only shows it)
    writer.load(o.text);
    if (!order.includes(path)) order.push(path);
    await refreshOffer();
    showMigrated();
    select(null);
    if (st.frag) chooseFragment(st.frag);
    drawTabs();
  }
  /** Closes an open item: a changed one asks first (the question names the Sutra); the last one stays. */
  async function closeTab(path) {
    if (!order.includes(path)) return;
    if (order.length <= 1) { core.toast({ text: "The last open item stays: open another first." }); return; }
    const here = path === st.path, t = parked.get(path);
    if ((here ? dirty() : t && t.snap.saved !== t.snap._text) && !(await confirmDiscard(path))) return;
    const at = order.indexOf(path); order.splice(at, 1);
    if (!here) { parked.delete(path); drawTabs(); return; }
    const next = order[Math.min(at, order.length - 1)];
    st.path = null;                                              // the closed one is not parked: its changes were thrown away
    resume(next);
  }
  /** + New: a report is made by the host (a new item, opened as a tab); the other kinds have their own pages, which the host names. */
  async function newItem(kind) {
    if (!supports(host, "create")) { core.toast({ text: "This host does not make new items: start from its start page." }); return; }
    const r = await host.create(kind, {});
    if (r && r.path) {
      if (!project.sutras.includes(r.path)) { project.sutras.push(r.path); if (r.label) labels.set(r.path, r.label); fileSelect.setOptions(project.sutras.map((x) => ({ value: x, label: nameOf(x) })), st.path); }
      await openSutra(r.path); return;
    }
    const words = (r && r.words) || `A ${kind} is not made in the canvas.`;
    if (r && r.href) shell.dialog(`New ${kind}`, h("div", { cls: "dd-form" }, [h("p", { text: words }), h("p", {}, [h("a", { cls: "dd-btn dd-primary", text: `Open the ${kind} page`, attrs: { href: r.href, "data-rs": "new-link" } })])]));
    else core.toast({ text: words });
  }
  shell.on("new", ({ id }) => newItem(id).catch(fail));
  shell.on("close", ({ id }) => closeTab(id).catch(fail));
  root.addEventListener("click", (e) => { const a = e.target.closest && e.target.closest("[data-dd-doc]"); if (!a) return; e.preventDefault(); openSutra(a.getAttribute("data-dd-doc")).catch(fail); });
  /** A read-only item (a shipped sample, a proposal being reviewed): nothing writes it (the writer refuses, the text pane is locked); Save a copy makes a new item that is the person's. */
  function setReadOnly(flag) {
    st.readOnly = flag; writer.readOnly = flag;
    if (editor.cm) editor.cm.setOption("readOnly", flag);
    readOnlyNote.hidden = !flag;
    readOnlyNote.textContent = flag ? "This item is read-only (a shipped sample, or not yours to change). You can look at it and select in it; to change it, use Save a copy: that makes a new item of yours." : "";
    root.dataset.readonly = flag ? "yes" : "no";
  }
  const readOnlyNote = h("div", { cls: "rs-note rs-readonly", data: { rs: "readonly-note" }, attrs: { role: "status", hidden: "" } });
  shell.visual.append(readOnlyNote);
  const migratedNote = h("div", { cls: "rs-note rs-migrated", data: { rs: "migrated-note" }, attrs: { role: "status", hidden: "" } });
  const showMigrated = () => { migratedNote.hidden = !st.migrated; migratedNote.textContent = st.migrated ? "This was an older report. It is shown here as a Sutra and nothing is changed until you save; saving writes a NEW item and leaves the old report as it is." : ""; };
  const fileHost = h("div", { cls: "rs-file" });
  shell.crumbEl.after(fileHost);
  shell.visual.append(migratedNote);
  const fileSelect = new inputs.Select(fileHost, { options: project.sutras.map((p) => ({ value: p, label: nameOf(p) })), label: "Sutra", search: "auto", placeholder: "Open a Sutra" });
  fileSelect.on("change", ({ value }) => { if (value && value !== st.path) openSutra(value).catch(fail); });

  async function save(o = {}) {
    if (!st.path || !supports(host, "save") || (o.copy ? false : st.readOnly || !dirty())) return;
    try {
      const r = await host.save(st.path, writer.text, { ...(st.version === undefined ? {} : { version: st.version }), ...(o.copy ? { copy: true } : {}) });
      writer.markSaved();
      if (r && r.path !== undefined && r.path !== st.path) {                    // the host wrote a NEW item (an old report is never rewritten): this document is that item now
        const was = st.path; st.path = r.path; { const i = order.indexOf(was); if (i >= 0) order[i] = r.path; }
        if (r.label) labels.set(r.path, r.label);
        fileSelect.setOptions([...project.sutras.filter((x) => x !== r.path), r.path].map((x) => ({ value: x, label: nameOf(x) })), r.path);
        project.sutras.push(r.path);
      }
      if (r && r.version !== undefined) st.version = r.version;
      st.migrated = false; showMigrated();
      if (o.copy || (r && r.path !== undefined)) setReadOnly(false);               // a new item is the person's own
      refreshState();
      core.toast({ text: `Saved ${st.path}` });
    } catch (e) { fail(e); }
  }
  /** Four eyes: the unsaved changes are saved first (asked), then the host takes the proposal with the person's note for the reviewer (Elements' own dialog). */
  async function propose() {
    if (!st.path || !supports(host, "propose")) return;
    const verb = st.review === false ? "Publish" : "Propose";
    if (st.migrated) { core.toast({ text: "This is an older report shown as a Sutra: save it first (that writes a new item), then propose it." }); return; }
    if (dirty()) {
      if (!supports(host, "save") || !(await shell.confirm(`${verb} ${st.path}?`, `There are unsaved changes. Save them first, then ${verb.toLowerCase()}?`, { yes: "Save and continue", no: "Not now" }))) return;
      await save();
      if (dirty()) return;                                                      // the save was refused (said in words): nothing is proposed
    }
    shell.propose(st.path, async (note) => {
      const r = await host.propose(st.path, writer.text, note);
      st.proposed = !!(r && r.proposed !== false); refreshState();
      core.toast({ text: st.review === false ? `Published ${st.path}` : `Proposed ${st.path} for review` });
      return r;
    });
  }
  on("keydown", (e) => {
    if (!(e.ctrlKey || e.metaKey) || e.target.closest(".CodeMirror")) return;                 // inside the text the editor's own keys run the same functions
    const k = e.key.toLowerCase();
    if (k === "s") { e.preventDefault(); save(); } else if (k === "z" && !e.shiftKey) { e.preventDefault(); undo(); } else if (k === "y" || (k === "z" && e.shiftKey)) { e.preventDefault(); redo(); }
  });
  const fail = (e) => { statusText.dataset.state = "bad"; statusText.textContent = String(e.message || e); core.toast({ text: String(e.message || e) }); };

  /** Asks the host's offer again for the open document (after Add data, or when the person's rights changed) and redraws the Fields tree. */
  async function refreshOffer() {
    const o = await host.offer({ path: st.path });
    project.tables = o.tables; project.modelHref = o.modelHref; project.hierarchies = o.hierarchies;
    project.perspectives = o.perspectives; offered = o;
    drawFields();
    if (st.frag) chooseFragment(st.frag);
    if (props) props.redraw(null);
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
    const tables = tablesOf(writer.text, project.tables, yaml), spec = formSpec(frag, tables, values);
    cat.show(frag);
    formHost.textContent = "";
    const box = h("div");
    formHost.append(box);
    if (form) form.destroy();
    form = new inputs.Form(box, { schema: spec.schema, value: spec.values, submitLabel: `Insert ${frag.name}`, resetButton: false, doneText: "", onSubmit: (v) => insert(frag, v) });
    const submit = box.querySelector("[data-act=submit]"); if (submit) submit.dataset.rs = "frag-insert";
    const filter = box.querySelector("[data-path$='.where']"); if (filter) filter.dataset.rs = "frag-filter";
    const words = (v) => { form.setErrors(whereErrors(frag, v, tablesOf(writer.text, project.tables, yaml), whereText)); drawYaml(frag, v); };
    drawYaml(frag, spec.values);
    form.on("change", ({ path, values: v }) => {
      const m = path.match(/^([\w-]+)\.from$/);
      if (!m) { words(v); return; }
      const t = tablesOf(writer.text, project.tables, yaml).find((x) => x.name === v[m[1]].from);
      v[m[1]].columns = proposeMapping(frag.params[m[1]].columns || {}, t ? t.columns : []);
      chooseFragment(frag, v);
    });
    root.dataset.form = `${frag.library}/${frag.name}`;
  }
  /** The text Insert would write now (read-only, in the closed Advanced block): the Sutra with the use, and the new data entry when a filter is set. */
  function drawYaml(frag, values) {
    const r = insertUse(writer.text, frag, values, tablesOf(writer.text, project.tables, yaml), yaml, writer.deps, insertPlace());
    cat.setYaml(r.error ? `# ${r.error}\n` : r.text);
  }
  function insert(frag, values) {
    const r = writer.insertFragment(frag, values, tablesOf(writer.text, project.tables, yaml), insertPlace());
    if (r.error) { fail(new Error(r.error)); return; }
    if (r.select) select(r.select[0] || null, "command");
    core.toast({ text: `Inserted ${frag.name}` });
    st.inserted = frag;                                                // the first check after the insert says what it found
    schedule(true);
  }

  // ---- the canvas: structural commands by button and by key. Each is a producer run through writer.change (one command, the selection after it, undo puts the selection back).
  const sel = () => writer.selection[0] || null;
  /** Where a fragment goes: right after the selected panel, else the end of the page being edited (the end of `panels:` when the Sutra has no pages). */
  function insertPlace() {
    const l = sel() ? listOf(sel()) : null;
    if (l) return { list: l[0], index: l[1] + 1 };
    const pg = pageOf();
    return pg ? { list: `${pg}.panels` } : {};
  }
  /** Runs a producer as one command. `origin` names the Properties section the change came from (it is not drawn again: its form keeps the focus); `mergeKey` merges the strokes of one field. */
  function run(label, cmd, args, origin, mergeKey) {
    st.origin = origin || null;
    let r;
    try { r = writer.change(label, cmds[cmd], args, mergeKey ? { mergeKey } : {}); } finally { st.origin = null; }
    if (r.error) { if (!origin) core.toast({ text: r.error }); return r; }
    if (r.select !== undefined) select(Array.isArray(r.select) ? r.select[0] || null : r.select, "command");
    return r;
  }
  const pageOf = () => { const m = /^(pages\[\d+\])\./.exec(sel() || ""); return m ? m[1] : (writer.parse.doc && Array.isArray(writer.parse.doc.pages) && writer.parse.doc.pages.length ? "pages[0]" : ""); };
  const acts = {
    "move-up": () => run("Move earlier", "move", { path: sel(), by: -1 }), "move-down": () => run("Move later", "move", { path: sel(), by: 1 }),
    duplicate: () => run("Duplicate", "duplicate", { path: sel() }), delete: () => run("Delete", "remove", { path: sel() }),
    narrower: () => run("Narrower", "resize", { path: sel(), dSpan: -1 }), wider: () => run("Wider", "resize", { path: sel(), dSpan: 1 }),
    shorter: () => run("Shorter", "resize", { path: sel(), dHeight: -1 }), taller: () => run("Taller", "resize", { path: sel(), dHeight: 1 }),
    "add-page": () => run("Add page", "addPage", {}), "delete-page": () => { const m = /^(pages\[\d+\])/.exec(sel() || pageOf()); return m ? run("Delete page", "remove", { path: m[1] }) : null; }
  };
  const barBtns = {};
  const BAR = [["move-up", "Earlier", "Move the panel earlier (Alt+Up)"], ["move-down", "Later", "Move the panel later (Alt+Down)"], ["narrower", "Narrower", "One column narrower (Alt+Left)"], ["wider", "Wider", "One column wider (Alt+Right)"],
    ["shorter", "Shorter", "One row shorter (Alt+Shift+Up)"], ["taller", "Taller", "One row taller (Alt+Shift+Down)"], ["duplicate", "Duplicate", "Copy the panel (Ctrl+D)"], ["delete", "Delete", "Delete the panel (Delete)"], ["add-page", "Add page", "A new page"]];
  for (const [id, label, title] of BAR) { barBtns[id] = h("button", { cls: "di-btn", text: label, attrs: { type: "button", title }, data: { rs: `cmd-${id}` }, on: { click: () => acts[id]() } }); canvasBar.append(barBtns[id]); }
  const paletteHost = h("div", { cls: "rs-kinds", data: { rs: "kinds" } });
  canvasBar.prepend(paletteHost);
  const kindSelect = new inputs.Select(paletteHost, { options: VISUAL_KINDS.map((k, i) => ({ value: String(i), label: k.label })), label: "Add a panel", placeholder: "Add a panel...", search: "auto" });
  kindSelect.on("change", ({ value }) => { if (value === "" || value === null || value === undefined) return; const k = VISUAL_KINDS[Number(value)]; run(`Add ${k.label}`, "addPanel", { page: pageOf(), spec: { kind: k.id, options: k.options, title: k.title } }); kindSelect.setValue(""); });
  function drawBar() {
    if (!canvasReady) return;
    const path = sel(), l = path ? listOf(path) : null, have = l && writer.parse.doc ? (panelItems(writer.parse.doc).length ? true : false) : false;
    for (const id of Object.keys(barBtns)) barBtns[id].disabled = id === "add-page" ? !writer.parse.doc : !(have && l);
  }
  canvasReady = true;
  drawBar();
  // ---- Properties (S5): the visual, its fields, Top N, Format, filters, controls, interactions, page and measures; each edit is one producer on the one writer
  props = buildProperties({ h, inputs, D, host, supports, writer, cmds, structural: cmds, yaml, run, sel, offer: () => ({ tables: project.tables, modelHref: project.modelHref, hierarchies: project.hierarchies }), confirm: (t, x, o) => shell.confirm(t, x, o) });
  factsHost.after(props.el);
  props.load().catch(fail);
  /** The panel before or after the selected one in document order (ArrowUp / ArrowDown on the page selects it). */
  function neighbour(by) {
    const all = panelItems(writer.parse.doc).map(([, p]) => p), at = all.indexOf(sel());
    return all[at < 0 ? (by > 0 ? 0 : all.length - 1) : at + by] || sel();
  }
  on("keydown", (e) => {
    if (e.defaultPrevented || e.target.closest(".CodeMirror, input, textarea, select, [contenteditable]") || !writer.parse.doc || !(e.target.closest("[data-pane=page]") || e.target === doc.body)) return;   // the page is where these keys act
    const mod = e.ctrlKey || e.metaKey, k = e.key;
    let did = true;
    if (e.altKey && !mod && k === "ArrowUp") (e.shiftKey ? acts.shorter : acts["move-up"])();
    else if (e.altKey && !mod && k === "ArrowDown") (e.shiftKey ? acts.taller : acts["move-down"])();
    else if (e.altKey && !mod && k === "ArrowLeft") acts.narrower();
    else if (e.altKey && !mod && k === "ArrowRight") acts.wider();
    else if (mod && !e.altKey && k.toLowerCase() === "d" && sel()) acts.duplicate();
    else if ((k === "Delete" || k === "Backspace") && !mod && !e.altKey && sel() && !e.target.closest("button")) acts.delete();
    else if (e.shiftKey && !mod && !e.altKey && sel() && k === "ArrowLeft") acts.narrower();       // the old designer's keys: Shift+arrow resizes by one column or row, an arrow alone moves one place
    else if (e.shiftKey && !mod && !e.altKey && sel() && k === "ArrowRight") acts.wider();
    else if (e.shiftKey && !mod && !e.altKey && sel() && k === "ArrowUp") acts.shorter();
    else if (e.shiftKey && !mod && !e.altKey && sel() && k === "ArrowDown") acts.taller();
    else if (!e.shiftKey && !mod && !e.altKey && sel() && k === "ArrowLeft") acts["move-up"]();
    else if (!e.shiftKey && !mod && !e.altKey && sel() && k === "ArrowRight") acts["move-down"]();
    else if ((k === "ArrowUp" || k === "ArrowDown") && !mod && !e.altKey && !e.shiftKey) select(neighbour(k === "ArrowDown" ? 1 : -1), "key");
    else did = false;
    if (did) e.preventDefault();
  });

  /** Fields dropped (or added by button or Enter): onto a panel they join its wells, else a new panel of the visual the host suggests. The host fits; Studio only writes. */
  async function dropFields(dropped, target) {
    if (!supports(host, "suggest")) { core.toast({ text: "This host suggests no visual for fields: add a panel from Add a panel." }); return; }
    const byName = new Map([...fields.values()].map((f) => [f.name, f]));
    const own = target ? (() => { const doc = writer.parse.doc; let v = doc; for (const m of String(target).matchAll(/([^.[\]]+)|\[(\d+)\]/g)) { v = v == null ? v : m[2] !== undefined ? v[Number(m[2])] : v[m[1]]; } return v; })() : null;
    const held = own && own.wells ? Object.values(own.wells).flat().map((n) => byName.get(String(n))).filter(Boolean) : [];
    const answer = await host.suggest([...held, ...dropped]);
    if (!answer || !answer.visual || !answer.panel) { core.toast({ text: "No visual fits those fields together: nothing changed." }); return; }
    const { kind, ...beside } = answer.panel;
    if (own && own.kind) run("Add a field to the panel", "retype", { path: target, spec: { kind, ...beside, wells: answer.wells } });
    else run("Add a visual for the fields", "addPanel", { page: pageOf(), spec: { kind, options: beside, wells: answer.wells, title: dropped.map((f) => f.name).join(", ") } });
  }

  // ---- the writer's changes: every one reaches the text pane, the state, the check and the page, and a selection that no longer exists is let go
  writer.on((e) => {
    if (e.type === "history") { refreshState(); return; }
    if (e.type === "select") { if ((writer.selection[0] || null) !== st.selected) select(writer.selection[0] || null, "command"); return; }
    if (pane.getText() !== writer.paneText) pane.setText(writer.paneText);
    if (st.selected && !writer.facts(st.selected)) select(null);
    else if (st.selected && e.type !== "edit") select(st.selected, "history");
    if (props && e.type !== "load") props.redraw(st.origin);
    if (perspectiveNow() !== shownPerspective) drawFields();               // a text that names another perspective (typed, undone, or chosen above): the tree follows
    refreshState();
    schedule(e.type === "load");
  });
  pane.setText(writer.paneText);

  drawPalette();
  relayout();
  await passage.load();
  if (project.problems.length) previewNote.textContent = `Libraries not loaded: ${project.problems.join("; ")}`;
  if (project.sutras.length) { fileSelect.setValue(project.sutras[0]); await openSutra(project.sutras[0]); }
  root.dataset.ready = "yes";
  const handle = { open: (path) => openSutra(path), refreshOffer, addData, destroy() {
    clearTimeout(st.timer); pane.destroy(); offs.forEach((f) => f()); resizer.disconnect(); shell.destroy && shell.destroy(); root.textContent = ""; root.dataset.ready = "no";
    if (window.__studio && window.__studio.state === st) delete window.__studio;
  } };
  window.__studio = { handle, writer, cmds, props, passage, run, acts, dropFields, fields: () => fields, pane, select, vmView, paint, state: st, nav, shell, board, editor, view, host, openSutra, chooseFragment, goTo, relayout, layout: () => layout, outline };
  return handle;
}
