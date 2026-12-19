// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The fragment catalogue card (A13, pick A): at the top of Properties, what a person reads about the fragment chosen under Fields - its name and category, its
// summary, description, "Use it when" list, tags, and a small preview of its golden view - then the Parameters form, the YAML Insert will write (Advanced,
// closed) and the check line after an Insert. Every control is an Elements part (core.h text and lists, di-chip, inputs.Form, inputs.CodeEditor); this module
// makes no widget of its own. The helpers above `buildCatalogue` are pure (the node tests read them).

/** The tags and keywords of a fragment as one list, each word once (case ignored), in the order written. */
export function chipsOf(frag) {
  const seen = new Set(), out = [];
  for (const w of [...(frag.tags || []), ...(frag.keywords || [])]) {
    const k = String(w).trim().toLowerCase();
    if (k && !seen.has(k)) { seen.add(k); out.push(String(w).trim()); }
  }
  return out;
}

/** The check line after an Insert: {ok, text, items:[{message, line, from}]} - "Inserted <lib>/<name>: no problem found", or the first three problems. */
export function checkLine(frag, problems) {
  const head = `${frag.library}/${frag.name}`;
  if (!problems || !problems.length) return { ok: true, text: `Inserted ${head}: no problem found`, items: [] };
  const items = problems.slice(0, 3).map((p) => ({ message: p.message, line: p.line, from: p.from }));
  return { ok: false, text: `Inserted ${head}: ${problems.length === 1 ? "1 problem" : `${problems.length} problems`}`, items };
}

/** The filter rows' words at their fields: {"<param>.where": message} for each table parameter whose rows cannot be written (from `whereText`). */
export function whereErrors(frag, values, tables, whereText) {
  const out = {};
  for (const [name, p] of Object.entries(frag.params)) {
    const v = values[name];
    if (p.type !== "table" || !v || !Array.isArray(v.where) || !v.where.length) continue;
    const t = tables.find((x) => x.name === v.from), w = whereText(v.where, t ? t.columns : []);
    if (w.error) out[`${name}.where`] = w.error;
  }
  return out;
}

/** The catalogue card: {el, show(frag, {preview, check}), clear(), setYaml(text), setCheck(frag, problems, goTo)}. `el` goes at the top of Properties. */
export function buildCatalogue({ h, inputs, core, doc }) {
  const empty = h("p", { cls: "rs-note", data: { rs: "frag-none" }, text: "Choose a fragment in Fields: its card and its parameters show here, above the selected panel's own properties." });
  const head = h("h3", { cls: "rs-card-head" }), chip = h("span", { cls: "di-chip" });
  const summary = h("p", { cls: "rs-card-summary" }), description = h("p", { data: { rs: "frag-description" } });
  const useHead = h("h4", { text: "Use it when" }), useList = h("ul", { data: { rs: "frag-use-when" } }), chips = h("div", { cls: "di-chips" });
  const preview = h("div", { cls: "rs-card-preview", data: { rs: "frag-preview" } });
  const view = doc.createElement("elements-view"); view.setAttribute("complete", ""); const noPreview = h("p", { cls: "rs-note", text: "No preview: this fragment has no golden view" });
  preview.append(view, noPreview);
  const card = h("section", { cls: "rs-card", data: { rs: "frag-card" }, attrs: { "aria-label": "Fragment" } }, [head, chip, summary, description, useHead, useList, chips, preview]);
  const paramsHead = h("h4", { text: "Parameters" }), formHost = h("div", { data: { rs: "frag-form" } });
  const code = h("div", { data: { rs: "frag-yaml" } });
  const advanced = h("details", { cls: "rs-advanced-yaml", data: { rs: "frag-advanced" } }, [h("summary", { text: "Advanced" }), code]);
  const status = h("div", { cls: "rs-check", data: { rs: "insert-check" }, attrs: { role: "status" } });
  const el = h("div", { cls: "rs-catalogue", data: { rs: "catalogue" } }, [empty, card, paramsHead, formHost, advanced, status]);
  let editor = null;
  const Code = inputs.CodeEditor;
  const none = () => { empty.hidden = false; for (const n of [card, paramsHead, formHost, advanced]) n.hidden = true; };
  none();
  return {
    el, formHost,
    /** Draws the card of a fragment; the Parameters form is the caller's, into `formHost`. */
    show(frag) {
      empty.hidden = true; for (const n of [card, paramsHead, formHost, advanced]) n.hidden = false;
      head.textContent = `${frag.library}/${frag.name}`;
      chip.textContent = frag.category || ""; chip.hidden = !frag.category;
      summary.textContent = frag.summary || ""; summary.style.fontWeight = "600";
      description.textContent = frag.description || ""; description.hidden = !frag.description;
      useList.textContent = ""; for (const t of frag.useWhen || []) useList.append(h("li", { text: String(t) }));
      useHead.hidden = useList.hidden = !(frag.useWhen || []).length;
      chips.textContent = ""; for (const w of chipsOf(frag)) chips.append(h("span", { cls: "di-chip", text: w }));
      view.hidden = !frag.golden; noPreview.hidden = !!frag.golden;
      if (frag.golden) view.viewModel = frag.golden;
      status.textContent = "";
    },
    clear: none,
    /** The YAML Insert would write (read-only), in the closed Advanced block. */
    setYaml(text) {
      if (!Code) { code.textContent = text; return; }
      if (!editor) editor = new Code(code, { value: text, mode: "yaml", readOnly: true, label: "The YAML Insert writes", height: 200 });
      else editor.setValue(text);
    },
    /** The check line after an Insert; each problem is a button that goes to its line. */
    setCheck(frag, problems, goTo) {
      const c = checkLine(frag, problems);
      status.textContent = "";
      status.append(h("span", { text: c.text }));
      if (c.items.length) {
        const ul = h("ul");
        for (const it of c.items) ul.append(h("li", {}, [h("button", { cls: "di-btn", text: `${it.message} (line ${it.line})`, attrs: { type: "button" }, on: { click: () => goTo(it) } })]));
        status.append(ul);
      }
      status.append(h("span", { cls: "rs-note", text: "Undo (Ctrl+Z) removes the insert." }));
      core.announce(c.text);
    }
  };
}
