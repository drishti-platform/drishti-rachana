// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The Properties of the canvas (S5): what a person sets on the selected panel, the selected page and the document, drawn with Elements' widgets (Select, Form, the
// designer's Inspector for the Format pane) and written ONLY through the property producers (rachana_studio_edits.js) on the one writer. Nothing here joins, fits
// or computes: the host says which visuals there are and what each takes (`visuals`), what a visual's Format pane holds (`formatSchemas`) and checks a measure
// (`check` and `preview`, the same two calls the page makes); a host without them is said in words, never a silent gap. A section is a slot that is drawn again
// when the text changes under it, except the one a person is typing in (its form keeps its state and its focus).
import { PANEL_PATH_RE } from "./rachana_studio_writer.js";
import { isMap, FIELD_WELLS, MEASURE_WELLS, FILTER_OPS, CONTROL_KINDS, INTERACT_WORDS, SELECTION_WORDS, visualOf, convertVisual, wellsOf } from "./rachana_studio_edits.js";

const asList = (v) => (v === null || v === undefined || v === "" ? [] : Array.isArray(v) ? v : [v]);
const csv = (v) => asList(v).map(String).join(", ");
const fromCsv = (t) => String(t || "").split(",").map((x) => x.trim()).filter(Boolean);
const num = (x) => (/^-?\d+(\.\d+)?$/.test(String(x).trim()) ? Number(x) : String(x).trim());

/**
 * The Properties builder. `c` = {h, inputs, D, host, supports, writer, cmds, run(label, cmd, args, origin), sel(), offer(), confirm(title, text, {yes, no}), say(text)}.
 * @returns {{el: Element, redraw: function(?string): void, load: function(): Promise}} `redraw(origin)` draws every section again except `origin`.
 */
export function buildProperties(c) {
  const { h, inputs, D, host } = c;
  const el = h("div", { cls: "rs-props", data: { rs: "props" } });
  const names = ["id", "visual", "wells", "top", "format", "filters", "controls", "links", "page", "measures"];
  const slot = Object.fromEntries(names.map((n) => [n, h("details", { cls: "rs-prop", attrs: { open: "" }, data: { rs: `prop-${n}` } })]));
  el.append(...names.map((n) => slot[n]));
  const st = { visuals: null, families: null, words: {}, live: {} };
  const doc = () => (c.writer.lastGood ? c.writer.lastGood.doc : null);
  const at = (path) => { let v = doc(); for (const m of String(path || "").matchAll(/([^.[\]]+)|\[(\d+)\]/g)) { if (v === null || typeof v !== "object") return undefined; v = m[2] !== undefined ? v[Number(m[2])] : v[m[1]]; } return v; };
  const panelPath = () => { const p = c.sel(); return p && PANEL_PATH_RE.test(p) && isMap(at(p)) ? p : null; };
  const pagePath = () => { const m = /^(pages\[\d+\])/.exec(c.sel() || ""); const d = doc(); return m ? m[1] : d && Array.isArray(d.pages) && d.pages.length ? "pages[0]" : null; };
  const analytic = () => { const d = doc(); return !!(d && (d.model || Array.isArray(d.pages) || d.measures)); };

  /** The visuals and the format schemas, asked once (a host without them says so in each section). */
  async function load() {
    if (c.supports(host, "visuals") && !st.visuals) { try { st.visuals = (await host.visuals({})).visuals || []; } catch (e) { st.words.visuals = `The host could not list the visuals: ${e.message || e}`; st.visuals = []; } }
    if (c.supports(host, "formatSchemas") && !st.families) { try { st.families = await host.formatSchemas({}); } catch (e) { st.words.format = `The host could not give the format schemas: ${e.message || e}`; st.families = { types: {}, families: {} }; } }
    redraw(null);
  }
  const heading = (s, title) => { s.textContent = ""; s.append(h("summary", { text: title })); return s; };
  const note = (s, text) => s.append(h("p", { cls: "rs-note", text }));
  const live = (box, schema, value, onChange) => {
    const f = new inputs.Form(box, { schema, value, live: true, readOnly: false });
    f.on("change", (e) => onChange(e.path, e.value, e.values));
    return f;
  };
  const problemNote = (s) => { const p = h("p", { cls: "rs-note rs-bad", attrs: { role: "status" }, data: { rs: "prop-problem" } }); s.append(p); return (t) => { p.textContent = t || ""; }; };
  /** Runs a producer from a slot: the slot is not drawn again (its form keeps the focus); the others are. A refusal is said in the slot. */
  const go = (origin, say, label, cmd, args, mergeKey) => { const r = c.run(label, cmd, args, origin, mergeKey); say(r && r.error ? r.error : ""); return r; };

  // ---- the id (C3 row 3): the name a panel or a page is known by; renaming it follows the places that name it (the phone and tablet lists, a brush's targets, a tooltip, a drill-through)
  function drawId() {
    const s = heading(slot.id, "Name (id)"), say = problemNote(s), pp = panelPath(), pg = pagePath(), d = doc();
    if (!d || !analytic()) { note(s, "Renaming follows references in a Sutra of the analytic profile."); return; }
    const one = (path, what) => {
      const node = at(path); if (!isMap(node) || node.id === undefined) return;
      const box = h("div", { data: { rs: `rename-${what}` } });
      s.append(h("p", { cls: "rs-note", text: `${what === "panel" ? "Panel" : "Page"} ${node.id}` }), box);
      new inputs.Form(box, { schema: { type: "object", properties: { id: { type: "string", title: `New id of the ${what}` } } }, value: { id: String(node.id) }, submitLabel: `Rename the ${what}`, resetButton: false, doneText: "",
        onSubmit: (v) => { go(null, say, `Rename ${node.id}`, "renameId", { path, id: v.id }); } });
    };
    if (pp) one(pp, "panel");
    if (pg) one(pg, "page");
  }

  // ---- the visual (the picker; it asks before it drops wells or format settings)
  function drawVisual() {
    const s = heading(slot.visual, "Visual"), path = panelPath(), p = path && at(path);
    if (!p) { note(s, "Select a panel on the page to set its visual."); return; }
    if (!c.supports(host, "visuals")) { note(s, "This host does not list visuals: the visual is set in Advanced."); return; }
    if (st.words.visuals) { note(s, st.words.visuals); return; }
    if (!analytic()) { note(s, "The visual picker is for a Sutra of the analytic profile (a Sutra with a model)."); return; }
    const cur = visualOf(p, st.visuals), say = problemNote(s), box = h("div", { data: { rs: "visual-picker" } });
    s.append(box);
    const sel = new inputs.Select(box, { options: st.visuals.map((v) => ({ value: v.id, label: v.label || v.id })), label: "Visual", search: "auto", value: cur ? cur.id : "", placeholder: cur ? undefined : `${p.kind} (no visual of the host)` });
    sel.on("change", async ({ value }) => {
      const to = st.visuals.find((v) => v.id === value);
      if (!to || (cur && cur.id === to.id)) return;
      const known = formatKeys(to);
      const plan = convertVisual(p, to, known);
      if (plan.dropped.length) {
        const words = plan.dropped.map((d) => `${d.what}: ${d.names.join(", ")}`).join("; ");
        const yes = await c.confirm(`Change to ${to.label || to.id}?`, `${to.label || to.id} does not take ${words}. Changing the visual drops them (Undo brings them back).`, { yes: "Change and drop", no: "Keep the visual" });
        if (!yes) { sel.setValue(cur ? cur.id : ""); return; }
      }
      const r = go(null, say, `Visual ${to.label || to.id}`, "retype", { path, spec: plan.spec });
      if (!r.error && plan.dropFormat.length) go(null, say, "Drop format settings", "dropFormat", { path, keys: plan.dropFormat });
    });
  }
  /** The format keys a visual takes (its family's properties used by the visual's type); null when the host gave no schemas. */
  function formatKeys(v) {
    const fam = familyOf(v);
    return fam ? D.formatSections(fam, v.id).flatMap((sec) => Object.keys(sec.schema.properties)) : null;
  }
  function familyOf(v) {
    if (!v || !st.families || !st.families.types) return null;
    const name = st.families.types[v.id];
    return name ? st.families.families[name] : null;
  }

  // ---- the wells: chips, reorder, add
  const fieldChoices = (well, kind) => {
    const out = [], both = kind === "table" || kind === "grid", wantMeasure = MEASURE_WELLS.includes(well) || both, wantField = FIELD_WELLS.includes(well) || both;
    for (const t of (c.offer().tables || [])) for (const col of t.columns || []) {
      const m = col.role === "measure";
      if ((m && wantMeasure) || (!m && wantField)) out.push({ value: col.name, label: m ? col.name : `${t.label || t.name} . ${col.name}`, masked: !!col.masked });
    }
    return out;
  };
  function drawWells() {
    const s = heading(slot.wells, "Fields"), path = panelPath(), p = path && at(path), v = p && st.visuals ? visualOf(p, st.visuals) : null;
    if (!p) { note(s, "Select a panel on the page to set the fields it shows."); return; }
    if (!v) { note(s, c.supports(host, "visuals") && analytic() ? "This panel is not one of the host's visuals; its fields are set in Advanced." : "Fields are set for a panel of the analytic profile, in a host that lists visuals."); if (analytic()) drawDrill(s, path, p, problemNote(s)); return; }
    const say = problemNote(s), have = wellsOf(p);
    for (const well of v.wells) {
      const list = have[well] || [], param = isMap(p.wells && p.wells[well]);
      const row = h("div", { cls: "rs-well", data: { rs: `well-${well}` } }, [h("span", { cls: "rs-well-name", text: well })]);
      if (param) row.append(h("span", { cls: "rs-note", text: "set by a field parameter (Advanced)" }));
      list.forEach((name, i) => {
        const btn = (txt, label, fn, disabled) => h("button", { cls: "di-btn rs-chip-btn", text: txt, attrs: { type: "button", "aria-label": `${label} ${name}`, title: `${label} ${name}`, ...(disabled ? { disabled: "" } : {}) }, on: { click: fn } });
        row.append(h("span", { cls: "rs-chip", data: { rs: "chip", well, name } }, [h("span", { text: name }),
          btn("↑", "Move earlier", () => go(null, say, "Reorder field", "wellMove", { path, well, from: i, to: i - 1 }), i === 0), btn("↓", "Move later", () => go(null, say, "Reorder field", "wellMove", { path, well, from: i, to: i + 1 }), i === list.length - 1),
          btn("×", "Remove", () => go(null, say, "Remove field", "wellRemove", { path, well, name }))]));
      });
      if (!param) {
        const box = h("span", { cls: "rs-well-add" }), choices = fieldChoices(well, p.kind).filter((x) => !list.includes(x.value));
        row.append(box);
        const add = new inputs.Select(box, { options: choices.map((x) => ({ value: x.value, label: x.label })), label: `Add to ${well}`, placeholder: "Add a field...", search: "auto", value: "" });
        add.on("change", ({ value }) => { if (value) go(null, say, `Add ${value}`, "wellAdd", { path, well, name: value }); });
      }
      s.append(row);
    }
    drawDrill(s, path, p, say);
  }
  /** Drill (C3 row 4): the hierarchy the panel drills down along (the model's, from the offer's `hierarchies`; a name typed when the host lists none) and the page a click drills through to, with the field it carries. */
  function drawDrill(s, path, p, say) {
    const hs = (c.offer().hierarchies || []).map((x) => (typeof x === "string" ? x : x.name)).filter(Boolean), pages = (Array.isArray(doc().pages) ? doc().pages : []).filter(isMap).map((x) => String(x.id));
    const cur = isMap(p["drill-to"]) ? p["drill-to"] : {}, box = h("div", { data: { rs: "drill" } });
    s.append(h("h4", { text: "Drill" }), box);
    const schema = { type: "object", properties: {
      hierarchy: hs.length ? { type: "string", title: "Drill down along (a hierarchy of the model)", enum: hs, widget: "select", emptyLabel: "none" } : { type: "string", title: "Drill down along (a hierarchy of the model)" },
      page: { type: "string", title: "A click drills through to the page", enum: pages, widget: "select", emptyLabel: "none" },
      field: { type: "string", title: "carrying the field", ...(allFields().length ? { enum: allFields(), widget: "select", emptyLabel: "the clicked one" } : {}) } } };
    live(box, schema, { hierarchy: typeof p.hierarchy === "string" ? p.hierarchy : "", page: cur.page || "", field: cur.field || "" }, (key, v) => {
      go("wells", say, `Drill ${key}`, "setDrill", { path, [key]: v === undefined || v === null ? "" : String(v) });
    });
  }

  // ---- Top N and sort
  function drawTop() {
    const s = heading(slot.top, "Top N and sort"), path = panelPath(), p = path && at(path);
    if (!p) { note(s, "Select a panel on the page to limit its rows."); return; }
    if (!isMap(p.wells)) { note(s, "Sort and limit belong to a panel with fields."); return; }
    const say = problemNote(s), box = h("div"), mine = Object.values(wellsOf(p)).flat();
    s.append(box);
    const sortBy = isMap(p.sort) && typeof p.sort.by === "string" ? p.sort.by : typeof p.sort === "string" ? p.sort : "";
    if (Array.isArray(p.sort) || (isMap(p.sort) && isMap(p.sort.by))) { note(s, "The sort is written as a list or a parameter: change it in Advanced."); return; }
    const schema = { type: "object", properties: { limit: { type: "integer", title: "Show the first rows", minimum: 1, maximum: 100000, description: "Empty: all rows." },
      by: { type: "string", title: "Ordered by", enum: [...new Set([...mine, ...(sortBy && !mine.includes(sortBy) ? [sortBy] : [])])], widget: "select", emptyLabel: "no order written" }, desc: { type: "boolean", title: "Largest first" } } };
    live(box, schema, { limit: p.limit === undefined ? undefined : Number(p.limit), by: sortBy, desc: isMap(p.sort) ? p.sort.desc === true : true }, (path_, value, values) => {
      const n = values.limit === undefined || values.limit === null || values.limit === "" || Number.isNaN(values.limit) ? null : Number(values.limit);
      go("top", say, "Top N", "setTop", { path, n, by: values.by || "", desc: values.desc !== false }, "top");
    });
  }

  // ---- Format (the Inspector over the sections generated from the format schema)
  /** What the rules editor of the Format pane offers (Elements' `formatSections` env): the panel's measures (what a rule colours), its fields (what a colour per value colours) and the measures a rule may be judged on (the panel's, the report's, the model's), and the panel's format (the short form of conditional colours is drawn only when the panel already has it). */
  function formatEnv(p) {
    const have = wellsOf(p), pick = (wells) => [...new Set(wells.flatMap((w) => have[w] || []))];
    const measures = pick(MEASURE_WELLS), report = isMap(at("").measures) ? Object.keys(at("").measures) : [];
    return { measures, fields: pick(FIELD_WELLS), modelMeasures: [...new Set([...measures, ...report, ...modelMeasures()])], format: isMap(p.format) ? p.format : {} };
  }
  function drawFormat() {
    const s = heading(slot.format, "Format"), path = panelPath(), p = path && at(path), v = p && st.visuals ? visualOf(p, st.visuals) : null;
    if (!p) { note(s, "Select a panel on the page to format it."); return; }
    if (!c.supports(host, "formatSchemas")) { note(s, "This host does not give the format schemas: formats are set in Advanced."); return; }
    if (st.words.format) { note(s, st.words.format); return; }
    const fam = familyOf(v);
    if (!fam) { note(s, v ? `${v.label || v.id} has no format settings.` : "Choose a visual first: its format settings come from its type."); return; }
    const say = problemNote(s);
    for (const sec of D.formatSections(fam, v.id, { ...formatEnv(p), stateKey: path })) {
      const d = h("details", { cls: "rs-fmt", attrs: { ...(st.live[sec.id] ? { open: "" } : {}) }, data: { rs: "format-section", section: sec.id } }, [h("summary", { text: sec.title })]);
      d.addEventListener("toggle", () => { st.live[sec.id] = d.open; });
      s.append(d);
      const box = h("div");
      d.append(box);
      const insp = new D.Inspector(box, { schemaFor: () => sec.schema, valuesFor: () => D.formatValues(p.format, sec), empty: "", head: () => [] });
      insp.show([path]);
      insp.on("change", ({ path: fp, value, values }) => {
        const ch = D.formatChange(sec, fp, value, values);
        if (ch.problem) { say(ch.problem); return; }
        go("format", say, `Format ${ch.key}`, "setFormat", { path, key: ch.key, value: ch.value }, `format-${ch.key}`);
      });
    }
  }

  // ---- filters: document, page and panel; and the controls
  const filterSchema = (fields) => ({ type: "array", title: "Filters", items: { type: "object", properties: {
    field: fields.length ? { type: "string", title: "Field", enum: fields, widget: "select" } : { type: "string", title: "Field" },
    op: { type: "string", title: "Operator", enum: FILTER_OPS, widget: "select" }, values: { type: "string", title: "Values", description: "Comma separated; between takes two." },
    n: { type: "integer", title: "Top n", minimum: 1, maximum: 1000 }, by: { type: "string", title: "Ranked by (a measure)" }, dir: { type: "string", title: "Direction", enum: ["desc", "asc"], widget: "select", emptyLabel: "desc" } } } });
  const filterOut = (rows) => (rows || []).map((r) => { const o = { field: r.field, op: r.op }; if (r.op === "top") { o.n = r.n; o.by = r.by; if (r.dir) o.dir = r.dir; } else o.values = fromCsv(r.values).map(num); return o; });
  const filterIn = (list) => asList(list).map((f) => ({ field: f.field, op: f.op, values: csv(f.values), n: f.n, by: f.by, dir: f.dir }));
  const allFields = () => (c.offer().tables || []).flatMap((t) => (t.columns || []).map((col) => col.name));
  function filterBlock(s, title, level, list, origin) {
    const d = h("section", { cls: "rs-filters", data: { rs: `filters-${origin}` } }, [h("h4", { text: title })]), say = problemNote(d), box = h("div");
    d.append(box); s.append(d);
    live(box, { type: "object", properties: { filters: filterSchema(allFields()) } }, { filters: filterIn(list) }, (path, value, values) => {
      const rows = values.filters || [];
      const r = c.cmds.setFilters(c.writer.text, { path: level, filters: filterOut(rows) });
      if (r.error) { say(`Not written yet: ${r.error}`); return; }
      go(origin, say, `${title} filters`, "setFilters", { path: level, filters: filterOut(rows) }, `filters-${origin}`);
    });
  }
  function drawFilters() {
    const s = heading(slot.filters, "Filters");
    if (!doc() || !analytic()) { note(s, "Filters belong to a Sutra of the analytic profile."); return; }
    filterBlock(s, "Document", "", at("").filters, "filters-doc");
    const pg = pagePath(); if (pg) filterBlock(s, `Page ${at(pg).title || at(pg).id || pg}`, pg, at(pg).filters, "filters-page");
    const pp = panelPath(); if (pp) filterBlock(s, `Panel ${at(pp).id || pp}`, pp, at(pp).filters, "filters-panel"); else note(s, "Select a panel to filter just that panel.");
  }
  function drawControls() {
    const s = heading(slot.controls, "Controls");
    if (!doc() || !analytic()) { note(s, "Controls belong to a Sutra of the analytic profile."); return; }
    const say = problemNote(s), box = h("div");
    s.append(box);
    const schema = { type: "object", properties: { controls: { type: "array", title: "Controls", maxItems: 12, items: { type: "object", properties: {
      id: { type: "string", title: "Id", pattern: "^[A-Za-z][A-Za-z0-9_]{0,31}$" }, kind: { type: "string", title: "Kind", enum: CONTROL_KINDS, widget: "select" }, label: { type: "string", title: "Label" },
      field: { type: "string", title: "Field it filters", ...(allFields().length ? { enum: allFields(), widget: "select", emptyLabel: "none" } : {}) },
      scope: { type: "string", title: "Reaches", enum: ["page", "report"], widget: "select", emptyLabel: "page" }, default: { type: "string", title: "Starts as" } } } } } };
    live(box, schema, { controls: asList(at("").controls).map((x) => ({ ...x, default: x.default === undefined ? "" : String(x.default) })) }, (path, value, values) => {
      const r = c.cmds.setControls(c.writer.text, { controls: values.controls || [] });
      if (r.error) { say(`Not written yet: ${r.error}`); return; }
      go("controls", say, "Controls", "setControls", { controls: values.controls || [] }, "controls");
    });
  }

  // ---- interactions and page settings
  function drawLinks() {
    const s = heading(slot.links, "Interactions");
    if (!doc() || !analytic()) { note(s, "Interactions belong to a Sutra of the analytic profile."); return; }
    const say = problemNote(s), d = at(""), pg = pagePath(), page = pg ? at(pg) : null, box = h("div");
    s.append(box);
    const word = (title) => ({ type: "string", title, enum: INTERACT_WORDS, widget: "select", emptyLabel: "not written (none)" });
    const props = { doc: word("Linked brushing of the document"), selection: { type: "string", title: "A second brush", enum: SELECTION_WORDS, widget: "select", emptyLabel: "not written (crossfilter)" } };
    const value = { doc: d.interact === undefined ? "" : String(d.interact), selection: d.selection || "" };
    if (pg) { props.page = word(`Linked brushing of the page ${page.title || page.id || pg}`); value.page = page.interact || ""; }
    live(box, { type: "object", properties: props }, value, (path, v) => {
      if (path === "doc") go("links", say, "Interact", "setPageLink", { path: "", word: v || "" });
      else if (path === "page") go("links", say, "Interact on the page", "setPageLink", { path: pg, word: v || "" });
      else if (path === "selection") go("links", say, "Selection", "setSelectionMode", { word: v || "" });
    });
    const pp = panelPath(), p = pp && at(pp);
    if (!p) { note(s, "Select a panel to say how it joins the linking."); return; }
    const ids = []; (function walk(v) { if (Array.isArray(v)) v.forEach(walk); else if (isMap(v)) { if (v.id !== undefined && v !== p) ids.push(String(v.id)); Object.values(v).forEach(walk); } })(doc());
    const cur = p.interact, mapping = isMap(cur) ? cur : {}, box2 = h("div", { data: { rs: "panel-links" } }), say2 = problemNote(s);
    s.append(h("h4", { text: `Panel ${p.id || pp}` }), box2);
    const schema = { type: "object", properties: { mode: { type: "string", title: "Joins the linking", enum: ["default", "no", "set"], enumLabels: ["as the page says", "no (interact: none)", "as set below"], widget: "select" },
      brush: { type: "string", title: "Publishes", enum: ["pick", "x"], enumLabels: ["a mark or a row", "a range along x"], widget: "select", emptyLabel: "the painter's default" }, by: { type: "string", title: "By fields (comma separated)" },
      group: { type: "string", title: "Link group", pattern: "^[a-z][a-z0-9-]*$" }, as: { type: "string", title: "The others", enum: AS_WORDS_UI, widget: "select", emptyLabel: "as the page says" },
      to: { type: "array", title: "What a brush does to a panel", items: { type: "object", properties: { panel: { type: "string", title: "Panel", enum: ids, widget: "select" }, word: { type: "string", title: "Does", enum: INTERACT_WORDS, widget: "select" } } } } } };
    live(box2, schema, { mode: cur === "none" ? "no" : isMap(cur) ? "set" : "default", brush: mapping.brush || "", by: csv(mapping.by), group: mapping.group || "", as: mapping.as || "",
      to: Object.entries(mapping.to || {}).map(([panel, w]) => ({ panel, word: w })) }, (path, v, values) => {
      const to = Object.fromEntries((values.to || []).filter((r) => r.panel && r.word).map((r) => [r.panel, r.word]));
      go("links", say2, "Panel interact", "setPanelLink", values.mode === "no" ? { path: pp, none: true } : values.mode === "set" ? { path: pp, brush: values.brush || undefined, by: fromCsv(values.by), group: values.group || undefined, as: values.as || undefined, to } : { path: pp }, "links-panel");
    });
  }
  const AS_WORDS_UI = ["filter", "highlight"];
  function drawPage() {
    const s = heading(slot.page, "Page"), pg = pagePath();
    if (!doc() || !Array.isArray(doc().pages) || !pg) { note(s, "Page settings belong to a Sutra with pages."); return; }
    const say = problemNote(s), page = at(pg), box = h("div");
    s.append(h("p", { cls: "rs-note", text: `${pg} (id ${page.id})` }), box);
    const layout = typeof page.layout === "string" ? page.layout : isMap(page.layout) ? "grid-placed" : "";
    const schema = { type: "object", properties: { title: { type: "string", title: "Title" }, layout: { type: "string", title: "Layout", enum: ["grid", "board", "statement"], widget: "select", emptyLabel: "grid" },
      tooltip: { type: "boolean", title: "A tooltip page (shown over a panel's marks)" }, target: { type: "string", title: "Drill-through carries (fields, comma separated)" } } };
    live(box, schema, { title: page.title || "", layout: layout === "grid-placed" ? "" : layout, tooltip: page.tooltip === true, target: csv(page["drill-target"]) }, (path, v) => {
      const key = path === "target" ? "drill-target" : path;
      go("page", say, `Page ${key}`, "setPageKey", { path: pg, key, value: path === "target" ? fromCsv(v) : v }, `page-${key}`);
    });
    ["phone", "tablet"].forEach((tier) => drawTier(s, pg, page, tier));
  }

  /** A page's phone or tablet display: the panels in their order, each can be hidden, made wide or given a span; Earlier and Later write `order`. One command per click. */
  function drawTier(s, pg, page, tier) {
    const panels = (Array.isArray(page.panels) ? page.panels : []).filter(isMap).map((p) => String(p.id)), t = isMap(page[tier]) ? page[tier] : {};
    if (!panels.length) return;
    const order = [...(Array.isArray(t.order) ? t.order.map(String).filter((i) => panels.includes(i)) : []), ...panels.filter((i) => !(t.order || []).map(String).includes(i))];
    const hide = new Set((t.hide || []).map(String)), wide = new Set((t.wide || []).map(String)), span = isMap(t.span) ? t.span : {};
    const say = problemNote(s), box = h("details", { cls: "rs-tier", data: { rs: `tier-${tier}` } }, [h("summary", { text: `${tier === "phone" ? "Phone" : "Tablet"} display (${tier}:)` })]);
    const write = (key, value) => go(`tier-${tier}`, say, `${tier} ${key}`, "setTier", { path: pg, tier, key, value });
    const list = (set) => panels.filter((i) => set.has(i));
    order.forEach((id, n) => {
      const btn = (txt, label, fn, off) => h("button", { cls: "di-btn rs-chip-btn", text: txt, attrs: { type: "button", "aria-label": `${label} ${id} on the ${tier}`, ...(off ? { disabled: "" } : {}) }, on: { click: fn } });
      const hideBox = h("input", { attrs: { type: "checkbox", "aria-label": `Hide ${id} on the ${tier}`, ...(hide.has(id) ? { checked: "" } : {}) } });
      hideBox.addEventListener("change", () => { const next = new Set(hide); hideBox.checked ? next.add(id) : next.delete(id); write("hide", list(next)); });
      const wideBox = h("input", { attrs: { type: "checkbox", "aria-label": `${id} takes the whole width on the ${tier}`, ...(wide.has(id) ? { checked: "" } : {}) } });
      wideBox.addEventListener("change", () => { const next = new Set(wide); wideBox.checked ? next.add(id) : next.delete(id); write("wide", list(next)); });
      const sel = h("select", { cls: "di-field", attrs: { "aria-label": `Columns of ${id} on the ${tier}` } }, [h("option", { text: "span", attrs: { value: "" } }), ...Array.from({ length: 12 }, (_, i) => h("option", { text: String(i + 1), attrs: { value: String(i + 1), ...(span[id] === i + 1 ? { selected: "" } : {}) } }))]);
      sel.addEventListener("change", () => { const next = { ...span }; if (sel.value) next[id] = Number(sel.value); else delete next[id]; write("span", next); });
      const move = (d) => () => { const o = order.slice(); [o[n], o[n + d]] = [o[n + d], o[n]]; write("order", o); };
      box.append(h("div", { cls: "rs-tier-row", data: { rs: "tier-row", panel: id } }, [h("span", { cls: "rs-well-name", text: id }), btn("Earlier", "Move earlier", move(-1), n === 0), btn("Later", "Move later", move(1), n === order.length - 1),
        h("label", {}, [hideBox, h("span", { text: " hide" })]), h("label", {}, [wideBox, h("span", { text: " wide" })]), sel]));
    });
    s.append(box);
  }

  // ---- report-only measures, with Try it (the server's own check and its answer)
  /** The measures the model itself has (the offer's columns of role measure): a report's own measure may not take one of these names (DRS-9154, the server's rule, said before it is written). */
  const modelMeasures = () => (c.offer().tables || []).flatMap((t) => (t.columns || []).filter((col) => col.role === "measure").map((col) => col.name));
  function drawMeasures() {
    const s = heading(slot.measures, "Measures of this report");
    if (!doc() || !analytic()) { note(s, "Measures belong to a Sutra of the analytic profile."); return; }
    const say = problemNote(s), list = at("").measures, have = isMap(list) ? Object.entries(list) : [];
    for (const [name, def] of have) {
      s.append(h("div", { cls: "rs-measure", data: { rs: "measure", name } }, [h("strong", { text: name }), h("code", { text: isMap(def) ? def.expr : String(def) }),
        ...(c.offer().modelHref ? [h("a", { cls: "di-btn di-link", text: "Move to the model", attrs: { href: c.offer().modelHref, title: `Open the model to add ${name} there (every report then has it); remove it here after`, "aria-label": `Move the measure ${name} to the model` }, data: { rs: "move-measure", name } })] : []),
        h("button", { cls: "di-btn", text: "Remove", attrs: { type: "button", "aria-label": `Remove the measure ${name}` }, on: { click: () => go(null, say, `Remove measure ${name}`, "removeMeasure", { name }) } })]));
    }
    if (!have.length) note(s, "No measure of its own: this report uses the model's.");
    const box = h("div", { data: { rs: "measure-form" } }), out = h("p", { cls: "rs-note", attrs: { role: "status" }, data: { rs: "try-result" } });
    s.append(box, out);
    const draft = { name: "", expr: "", format: "", description: "" };
    live(box, { type: "object", properties: { name: { type: "string", title: "Name" }, expr: { type: "string", title: "Expression", description: "For example: Revenue - Cost" }, format: { type: "string", title: "Format" }, description: { type: "string", title: "Description" } } },
      draft, (path, v, values) => Object.assign(draft, values));
    const btn = (text, fn, rs) => h("button", { cls: "di-btn", text, attrs: { type: "button" }, data: { rs }, on: { click: fn } });
    s.append(h("div", { cls: "rs-actions" }, [
      btn("Try it", () => tryIt(draft, out).catch((e) => { out.textContent = String(e.message || e); }), "try-measure"),
      btn("Add the measure", () => { const r = go(null, say, `Add measure ${draft.name}`, "setMeasure", { name: draft.name, modelMeasures: modelMeasures(), expr: draft.expr, format: draft.format || undefined, description: draft.description || undefined }); if (!r.error) out.textContent = ""; }, "add-measure")]));
  }
  /** Try it: the measure is put on a COPY of the text with a probe panel that shows it, and the host's own `check` (the compiler) and `preview` (the answer as the person) say what happens. Nothing is written. */
  async function tryIt(m, out) {
    out.textContent = "";
    const probe = probeText(m);
    if (probe.error) { out.textContent = probe.error; return; }
    const checked = await host.check(probe.text, "try-it.sutra.yaml"), bad = (checked.problems || []).filter((p) => p.severity === "error");
    if (bad.length) { out.textContent = `The compiler says: ${bad[0].message}`; return; }
    const shown = await host.preview(probe.text, {});
    const panels = shown && shown.viewModel ? shown.viewModel.panels || [] : [];
    const mine = panels.find((p) => p.id === "try-it");
    if (!mine) { out.textContent = "This host does not show a figure for a probe; the compiler accepts the measure."; return; }
    if (mine.error) { out.textContent = `It does not compute: ${mine.error}`; return; }
    const figure = mine.value !== undefined ? mine.value : mine.text !== undefined ? mine.text : null;
    out.textContent = figure === null ? "It computes." : `It computes: ${typeof figure === "object" ? JSON.stringify(figure) : figure}`;
  }
  /** The text with the measure and a probe panel `try-it` (a metric of it) added, through the same producers as every edit. */
  function probeText(m) {
    let r = c.cmds.setMeasure(c.writer.text, { name: m.name, modelMeasures: modelMeasures(), expr: m.expr, format: m.format || undefined, description: m.description || undefined });
    if (r.error) return r;
    const d = (() => { try { return c.yaml.load(r.text.replace(/^﻿/, "")); } catch (e) { return null; } })();
    const page = d && Array.isArray(d.pages) && d.pages.length ? "pages[0]" : "";
    const added = c.structural.addPanel(r.text, { page, spec: { id: "try-it", kind: "metric", wells: { values: [m.name] } } });
    return added.error ? added : { text: added.text };
  }

  const draws = { id: drawId, visual: drawVisual, wells: drawWells, top: drawTop, format: drawFormat, filters: drawFilters, controls: drawControls, links: drawLinks, page: drawPage, measures: drawMeasures };
  /** Draws every section again, except the one named (the form a person is typing in). */
  function redraw(except) {
    for (const n of names) { if (n === except || (except && /^(filters|links)/.test(except) && n === except.split("-")[0])) continue; try { draws[n](); } catch (e) { slot[n].textContent = ""; slot[n].append(h("p", { cls: "rs-note rs-bad", text: `This section could not be drawn: ${e.message || e}` })); } }
  }
  redraw(null);
  return { el, redraw, load };
}
