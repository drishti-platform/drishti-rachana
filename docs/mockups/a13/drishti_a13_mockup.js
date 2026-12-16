// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
// A13 catalogue mock-ups: the parts the three layouts share (the library nav with search, the fragment card, the golden preview,
// the insert form with one filter row, the check line). Static page, no server: data from drishti_a13_data.js (window.A13).
(function () {
  const D = window.A13, byKey = {};
  D.fragments.forEach((f) => { byKey[f.lib + "/" + f.name] = f; });
  const SAMPLE = ["core/data-table", "market-risk/var-trend-chart", "finance/limit-gauge"];
  const COLUMNS = [["ORDER_ID", "text"], ["DESK", "text"], ["TRADE_DATE", "date"], ["AMT_USD", "number"]];
  const OPS = { number: ["==", "!=", ">", ">=", "<", "<="], text: ["==", "!="], date: ["==", "!="] };
  const el = (tag, attrs, kids) => {
    const e = document.createElement(tag);
    Object.entries(attrs || {}).forEach(([k, v]) => { if (k === "cls") e.className = v; else if (k === "text") e.textContent = v; else if (k.startsWith("on")) e.addEventListener(k.slice(2), v); else e.setAttribute(k, v); });
    [].concat(kids || []).forEach((c) => e.append(c));
    return e;
  };
  const key = (f) => f.lib + "/" + f.name;
  const blob = (f) => [f.name, f.summary, f.description, f.useWhen.join(" "), f.tags.join(" "), f.keywords.join(" ")].join(" ").toLowerCase();
  const match = (f, q) => q.toLowerCase().split(/\s+/).filter(Boolean).every((w) => blob(f).includes(w));
  const libs = () => [...new Set(D.fragments.map((f) => f.lib))];

  /** Library groups with a search box; onPick(frag). `compact` lists names only. */
  function nav(onPick, o) {
    o = o || {};
    const q = el("input", { type: "search", placeholder: "Search name, words, tags", "data-rs": "frag-search", "aria-label": "Search fragments", cls: "di-input a13-search" });
    const list = el("div", { cls: "a13-nav", "data-rs": "frag-nav" });
    const root = el("div", { cls: "a13-navbox" }, [q, list]);
    let sel = null;
    function draw() {
      list.textContent = "";
      libs().forEach((lib) => {
        const items = D.fragments.filter((f) => f.lib === lib && match(f, q.value));
        if (!items.length) return;
        const open = q.value || o.open === lib || o.open === "all";
        const g = el("details", { cls: "a13-group" }, [el("summary", { text: lib + " (" + items.length + ")" })]);
        if (open) g.setAttribute("open", "");
        items.forEach((f) => g.append(el("button", { type: "button", cls: "a13-item" + (sel === key(f) ? " on" : ""), "data-frag": key(f), onclick: () => { sel = key(f); draw(); onPick(f); } },
          [el("b", { text: f.name }), el("small", { text: f.summary })])));
        list.append(g);
      });
      if (!list.children.length) list.append(el("p", { cls: "a13-muted", text: "No fragment matches \"" + q.value + "\"." }));
    }
    q.addEventListener("input", draw); draw();
    return { el: root, select: (f) => { sel = key(f); draw(); onPick(f); } };
  }

  /** The golden painted by Elements' own painter, the one Studio paints a host's ViewModel with. */
  function preview(f, o) {
    const box = el("div", { cls: "a13-preview " + ((o && o.size) || ""), "data-rs": "frag-preview" });
    const g = D.goldens[key(f)];
    if (!g) {
      box.append(el("p", { cls: "a13-muted", text: "No preview: this fragment has no golden view." }));
      return box;
    }
    const v = document.createElement("elements-view");
    v.viewModel = JSON.parse(JSON.stringify(g));
    box.append(v);
    return box;
  }
  function words(list, cls) { return el("ul", { cls: cls || "a13-list" }, list.map((t) => el("li", { text: t }))); }

  /** The card: summary, description, use-when, tags, then (when `o.preview`) the preview. */
  function card(f, o) {
    o = o || {};
    const c = el("div", { cls: "a13-card", "data-rs": "frag-card" }, [
      el("div", { cls: "a13-cardhead" }, [el("h3", { text: key(f) }), el("span", { cls: "di-chip", text: f.category })]),
      el("p", { cls: "a13-sum", text: f.summary }),
      el("p", { cls: "a13-desc", "data-rs": "frag-description", text: f.description }),
      el("h4", { text: "Use it when" }),
      (() => { const u = words(f.useWhen); u.dataset.rs = "frag-use-when"; return u; })(),
      el("div", { cls: "a13-tags" }, f.tags.concat(f.keywords).filter((x, i, a) => a.indexOf(x) === i).map((t) => el("span", { cls: "di-chip", text: t }))),
    ]);
    if (o.preview) c.append(preview(f, { size: o.size }));
    return c;
  }

  /** The insert form: the fragment's parameters in plain words, one optional filter row, Advanced (the YAML written), Insert. */
  function form(f, o) {
    o = o || {};
    const isTable = f.name === "data-table";
    const title = el("input", { cls: "di-input", value: f.name === "data-table" ? "Orders" : f.name.replace(/-/g, " "), "aria-label": "Title" });
    const table = el("select", { cls: "di-select", "aria-label": "Table" }, [el("option", { text: "orders" }), el("option", { text: "positions" })]);
    const rows = el("div", { cls: "a13-filters", "data-rs": "frag-filter" });
    const addRow = () => {
      const col = el("select", { cls: "di-select", "aria-label": "Column" }, COLUMNS.map(([c]) => el("option", { text: c })));
      const op = el("select", { cls: "di-select a13-op", "aria-label": "Condition" });
      const val = el("input", { cls: "di-input", value: "100", "aria-label": "Value" });
      const fill = () => { const t = COLUMNS.find((x) => x[0] === col.value)[1]; op.textContent = ""; OPS[t].forEach((x) => op.append(el("option", { text: x }))); };
      col.addEventListener("change", fill); fill(); col.value = "AMT_USD"; fill(); op.value = ">";
      const row = el("div", { cls: "a13-frow" }, [col, op, val, el("button", { type: "button", cls: "di-btn", "aria-label": "Remove this filter", text: "Remove", onclick: () => { row.remove(); sync(); } })]);
      [col, op, val].forEach((x) => x.addEventListener("input", sync)); rows.append(row); sync();
    };
    const yaml = el("pre", { cls: "a13-yaml" });
    const adv = el("details", { cls: "a13-adv" }, [el("summary", { text: "Advanced" }), yaml]);
    function whereText() { return [...rows.children].map((r) => { const [c, op, v] = r.querySelectorAll("select,input"); const t = COLUMNS.find((x) => x[0] === c.value)[1]; return c.value + " " + op.value + " " + (t === "number" ? v.value : "'" + v.value + "'"); }).join(" and "); }
    function sync() {
      const w = whereText();
      let t = "use:\n  - use: " + key(f) + "@1\n    as: " + f.name + "\n    with:\n";
      t = (isTable && w ? "data:\n  orders_2: { table: orders, where: \"" + w + "\" }\n" : "") + t;
      t += isTable ? "      rows: $." + (w ? "orders_2" : "orders") + "\n      title: " + title.value + "\n      columns: [{ label: Order, bind: \"@.ORDER_ID\" }, { label: Amount, bind: \"@.AMT_USD\" }]\n" : "      title: " + title.value + "\n";
      yaml.textContent = t; if (o.onChange) o.onChange();
    }
    const status = el("div", { cls: "a13-check", "data-rs": "insert-check", role: "status" });
    const ins = el("button", { type: "button", cls: "di-btn di-btn-primary", "data-rs": "frag-insert", text: "Insert " + f.name, onclick: () => {
      status.textContent = "";
      try { window.jsyaml.load(yaml.textContent); } catch (e) { status.append(el("span", { text: "Problem found: " + e.message })); return; }
      status.append(el("span", { cls: "a13-ok", text: "Inserted " + key(f) + ": no problem found" }), el("small", { text: " Undo (Ctrl+Z) removes the insert." }));
      if (o.onInsert) o.onInsert(f);
    } });
    const fields = [el("label", { cls: "a13-field" }, [el("span", { text: "Title" }), title])];
    if (isTable) {
      fields.push(el("label", { cls: "a13-field" }, [el("span", { text: "Rows from" }), table]));
      fields.push(el("div", { cls: "a13-field" }, [el("span", { text: "Only rows where" }), rows, el("button", { type: "button", cls: "di-btn", text: "+ Add a filter", onclick: addRow })]));
      addRow();
    } else fields.push(el("p", { cls: "a13-muted", text: "Choose the data in Fields, then change these words. (The filter rows are drawn on the data-table fragment in this mock-up.)" }));
    sync();
    return el("div", { cls: "a13-form", "data-rs": "frag-form" }, [el("h4", { text: "Parameters" })].concat(fields, [adv, el("div", { cls: "a13-actions" }, [ins]), status]));
  }
  window.A13UI = { el, nav, card, form, preview, SAMPLE, byKey, libs, match, key };
})();
