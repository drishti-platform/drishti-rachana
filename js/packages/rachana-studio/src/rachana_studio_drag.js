// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The pointer paths of the canvas, as plain functions: what a drag of a panel's edge means in the keys the Sutra has (`span`, 1 to 12
// columns, and `height`, in rows) and where a drag of a panel's body drops it among its siblings. No DOM here: the page measures, these
// answer, and the answer goes through the same structural commands as the buttons and the keys (`resize`, `move`).

/** The span and height a pressed edge gives. `g` is the geometry measured on the page: {span, height, rows, colStep, rowStep}: the panel's
 * written span and height (height 0 = as tall as its content), the rows it fills on screen now, and the size of one step in pixels
 * (a column and its gap, a row and its gap). `edge` is "e", "s" or "se"; (dx, dy) the pointer's travel since the press. `deps` carries
 * Elements' clampSpan, clampHeight and snap. Only the edge dragged changes; an edge that lands where the panel is says so with `same`. */
export function dragResize(edge, dx, dy, g, deps) {
  const out = { span: g.span, height: g.height };
  const cols = edge.includes("e") ? deps.snap(dx, g.colStep) : 0, rows = edge.includes("s") ? deps.snap(dy, g.rowStep) : 0;
  if (cols) out.span = deps.clampSpan(g.span + cols, 1, 12);
  if (rows) out.height = deps.clampHeight((g.height || g.rows) + rows, 24) || 1;
  out.same = out.span === g.span && out.height === g.height;
  return out;
}

/** Where a panel dropped at a point lands among the panels of its list: the index of the sibling under the pointer (null: not over a sibling).
 * `boxes` are the siblings' rectangles in list order [{x, y, w, h}]; `from` the index being dragged. */
export function dropIndex(boxes, from, px, py) {
  const at = boxes.findIndex((b, i) => i !== from && px >= b.x && px <= b.x + b.w && py >= b.y && py <= b.y + b.h);
  return at < 0 ? null : at;
}
