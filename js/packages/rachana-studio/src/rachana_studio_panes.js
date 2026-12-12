// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The panes of Rachana Studio and their one layout: the pane elements (fields, passage, page, properties, advanced) live in one board,
// and Drishti Elements' pane layout model (layoutFor, nextPane) says which show, where, and how wide, for arrangement A, B or C at the
// width of the window. This file only applies that answer (hidden, order, columns, drawers) and moves the focus between panes.

/** The pane ids with the words a screen reader says. */
export const PANE_LABELS = Object.freeze({ fields: "Fields", passage: "Passage", page: "Page", properties: "Properties", advanced: "Advanced text" });

/** The board: one section per pane in `parts` ({id: {title, body[]}}), tools bar on top. Answers {el, panes, tools}. */
export function makeBoard(h, parts) {
  const panes = {};
  for (const id of Object.keys(PANE_LABELS)) {
    const p = parts[id];
    const head = h("h2", { text: p.title, attrs: { id: `rs-h-${id}` } });
    panes[id] = h("section", { cls: `rs-pane rs-pane-${id}`, attrs: { "data-pane": id, tabindex: "-1", "aria-labelledby": `rs-h-${id}` }, data: { rs: `pane-${id}` } }, [head, ...(p.before || []), h("div", { cls: "rs-body" }, p.body)]);
    panes[id].heading = head;
  }
  const tools = h("div", { cls: "rs-tools", attrs: { role: "toolbar", "aria-label": "Panes" }, data: { rs: "tools" } });
  const el = h("div", { cls: "rs-board", data: { rs: "board" } }, Object.values(panes));
  return { el, panes, tools };
}

/** Applies a layout (layoutFor's answer) to the board: order, visibility, the columns, the place of each pane. */
export function applyLayout(board, layout) {
  board.el.dataset.size = layout.size;
  board.el.dataset.arrangement = layout.arrangement;
  board.el.style.gridTemplateColumns = layout.columns.map((c) => `minmax(0, ${c.split(" ")[1]})`).join(" ");
  layout.panes.forEach((p, i) => {
    const el = board.panes[p.id];
    if (!el) return;
    el.hidden = !p.visible;
    el.style.order = String(i);
    el.dataset.place = p.place;
  });
}

/** Moves the focus to a pane's section (its heading is its name for a screen reader). */
export function focusPane(board, id) {
  const el = board.panes[id];
  if (!el || el.hidden) return false;
  el.focus({ preventScroll: false });
  el.scrollIntoView && el.scrollIntoView({ block: "nearest" });
  return true;
}

/** The pane that holds an element (or null). */
export function paneOf(board, node) {
  const s = node && node.closest ? node.closest("[data-pane]") : null;
  return s && board.panes[s.dataset.pane] === s ? s.dataset.pane : null;
}
