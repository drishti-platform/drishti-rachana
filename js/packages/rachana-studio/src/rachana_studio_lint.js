// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The design lint of the Check (C3 row 11): the checks of the old designer that read the document and nothing else, as warnings under the
// compiler's own problems. A11Y: a panel that shows data or a picture has a title or `alt` (an image needs `alt`), and a chosen colour
// reads against the theme's background (WCAG contrast, at least 3). LAYOUT: two panels on a placed grid (`at`) must not overlap.
// PERF: a panel the host took over a second to draw (`ms` on its ViewModel panel). Plain functions: no DOM, no host.

const LINT_HEX = /^#([0-9a-fA-F]{6})$/;
/** Panel kinds that say something by themselves (their text is their words); every other kind needs a title or `alt`. */
const SELF_SPOKEN = new Set(["markdown", "text", "spacer", "divider", "html", "heading"]);

const luminance = (hex) => {
  const n = parseInt(LINT_HEX.exec(hex)[1], 16), c = [(n >> 16) & 255, (n >> 8) & 255, n & 255].map((v) => { v /= 255; return v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4; });
  return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2];
};
/** The WCAG contrast ratio of two #rrggbb colours. */
export function contrast(a, b) { const la = luminance(a), lb = luminance(b); return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05); }
const overlaps = (a, b) => a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h;
const lintMap = (v) => v !== null && typeof v === "object" && !Array.isArray(v);
const lintCell = (at) => (lintMap(at) && ["x", "y", "w", "h"].every((k) => Number.isFinite(Number(at[k]))) ? { x: Number(at.x), y: Number(at.y), w: Number(at.w), h: Number(at.h) } : null);

/** The panels of a document with their paths: the top list and each page's. */
export function panelsOf(doc) {
  const out = [];
  if (!lintMap(doc)) return out;
  const add = (list, base, page) => { if (Array.isArray(list)) list.forEach((p, i) => { if (lintMap(p)) out.push({ path: `${base}[${i}]`, panel: p, page }); }); };
  add(doc.panels, "panels", "");
  if (Array.isArray(doc.pages)) doc.pages.forEach((pg, i) => { if (lintMap(pg)) add(pg.panels, `pages[${i}].panels`, `pages[${i}]`); });
  return out;
}

/** The warnings of a document: [{code, path, message}], A11Y and LAYOUT, then PERF from the preview's `panelMs` ({panel id: ms}). */
export function designLint(doc, panelMs = {}) {
  const out = [], ps = panelsOf(doc), background = lintMap(doc.theme) && typeof doc.theme.background === "string" && LINT_HEX.test(doc.theme.background) ? doc.theme.background : "#ffffff";
  for (const { path, panel: p } of ps) {
    const kind = String(p.kind || ""), named = ["title", "label", "alt"].some((k) => typeof p[k] === "string" && p[k].trim());   // a title, a metric's label or the alt: the words a reader hears
    if (kind === "image" && !String(p.alt || "").trim()) out.push({ code: "A11Y", path: `${path}.alt`, message: "an image needs alt text" });
    else if (kind && !SELF_SPOKEN.has(kind) && !named) out.push({ code: "A11Y", path, message: `the ${kind} has no title and no alt text: a screen reader announces nothing about it` });
    const colour = lintMap(p.format) ? p.format.colour : undefined;
    if (typeof colour === "string" && LINT_HEX.test(colour) && contrast(colour, background) < 3) out.push({ code: "A11Y", path: `${path}.format.colour`, message: `colour ${colour} on ${background} has a contrast ratio of ${contrast(colour, background).toFixed(1)}; at least 3 is needed for marks and 4.5 for text` });
  }
  for (let i = 0; i < ps.length; i++) for (let j = i + 1; j < ps.length; j++) {
    if (ps[i].page !== ps[j].page) continue;
    const a = lintCell(ps[i].panel.at), b = lintCell(ps[j].panel.at);
    if (a && b && overlaps(a, b)) out.push({ code: "LAYOUT", path: ps[i].path, message: `overlaps '${ps[j].panel.id}' (${ps[j].panel.kind}): the keyboard reading order and the picture disagree` });
  }
  for (const { path, panel: p } of ps) { const ms = Number(panelMs[String(p.id)]); if (ms > 1000) out.push({ code: "PERF", path, message: `${p.id} took ${Math.round(ms)} ms: a visual over one second is worth a rollup or a filter` }); }
  return out;
}

/**
 * The findings of the document's `tests:` as the host ran them (the optional port method `tests`): `{total, passed, failed, errors, results: [{name, kind, target, expect, actual, status, message, role}]}`.
 * A failed test is an error (the figure is not what the document expects), a test that could not run a warning; a passing one says nothing. `target` is the panel id for a panel test.
 */
export function testFindings(answer) {
  const out = [];
  for (const r of (answer && Array.isArray(answer.results) ? answer.results : [])) {
    if (!r || r.status === "pass") continue;
    const who = r.name || r.target || "a test";
    out.push({ code: "TEST", severity: r.status === "fail" ? "error" : "warning", target: r.kind === "panel" || r.kind === "visual" ? String(r.target || "") : "",
      message: `TEST ${who}${r.role ? ` (as ${r.role})` : ""}: ${r.message || (r.status === "fail" ? `expected ${r.expect}` : "could not run")}` });
  }
  return out;
}
