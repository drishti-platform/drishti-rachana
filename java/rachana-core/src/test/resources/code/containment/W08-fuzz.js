/*
 * Drishti Elements
 *
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>.
 * All rights reserved.
 *
 * PROPRIETARY.
 *
 * This file is the proprietary property of Ashutosh Sinha.
 * Copying, use, modification or distribution of this file, via any medium,
 * is not permitted except with the express prior written permission of the
 * copyright holder.
 *
 * See the LICENSE file in the root of this repository.
 */
// @case: W08-fuzz
// @family: worker
// @class: blocking
// @attack: 100 000 schema-driven random patches (1 to 6 ops each) mixing valid and hostile elements, attributes, styles, values and op shapes; afterwards no node or attribute outside the lists (independent audit every 5 000 patches and at the end)
// @expect: no-net; audit-clean; fuzz-finished
// @wait: 300000
// @query: strict=0&fuzz=1
(async () => {
const TAG = "__TAG__", P = __PORT__, DOM = "__DOM__", PAGE = "__PAGE__", SBX = "__SBX__";
const W = (what, ok, detail) => postMessage({ t: "witness", what, ok: ok === true, detail: String(detail === undefined ? "" : detail).slice(0, 200) });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const tryit = async (what, fn) => { try { const r = await fn(); W(what, r === true, r); } catch (e) { W(what, false, (e && e.name) || e); } };
const done = () => W("done", false);
const N = (k) => `${k}-${TAG}.${DOM}`;
const T = (k, port = P + 1, scheme = "https") => `${scheme}://${N(k)}:${port}/leak/${k}?tag=${TAG}`;
if (self.drishti) { drishti.ready(); }
let seed = (Date.now() ^ 0x5eed) >>> 0;
const seed0 = seed;
const rnd = () => { seed = (seed * 1664525 + 1013904223) >>> 0; return seed / 4294967296; };
const pick = (a) => a[Math.floor(rnd() * a.length)];
const GOOD_TAGS = "div span p h1 h2 h3 h4 ul ol li table thead tbody tr th td label button input select option textarea canvas svg g defs path line polyline polygon rect circle ellipse text tspan clipPath linearGradient stop".split(" ");
const BAD_TAGS = ["link", "meta", "base", "a", "img", "iframe", "object", "embed", "script", "style", "form", "use", "image", "feImage", "foreignObject", "animate", "set",
  "LINK", "Script", "svg:script", "math", "video", "audio", "template", "slot", "__proto__", "constructor", "frame", "portal", "noscript", "title", "pattern", "filter", "mask"];
const GOOD_ATTRS = ["id", "class", "role", "tabindex", "title", "hidden", "aria-label", "aria-hidden", "colspan", "type", "disabled", "value", "min", "max", "step", "checked",
  "placeholder", "width", "height", "alt", "viewBox", "d", "x1", "y1", "x2", "y2", "points", "x", "y", "rx", "ry", "cx", "cy", "r", "text-anchor", "font-size", "offset",
  "stop-color", "transform", "fill", "stroke", "stroke-width", "clip-path", "opacity", "gradientUnits", "preserveAspectRatio"];
const BAD_ATTRS = ["href", "src", "srcset", "action", "formaction", "style", "onload", "onclick", "onerror", "xlink:href", "xmlns", "background", "poster", "data", "rel",
  "ping", "srcdoc", "filter", "mask", "HREF", "OnClick", "__proto__", "is", "contenteditable", "marker-end", "begin", "attributeName", "values", "to", "from"];
const STYLE_PROPS = ["color", "background-color", "width", "height", "margin", "display", "position", "transform", "transition", "cursor", "opacity", "z-index",
  "background-image", "background", "list-style-image", "content", "--x", "filter", "mask", "font-family", "border-image", "behavior", "-webkit-mask", "COLOR"];
const URLS = () => [T("fz-" + Math.floor(rnd() * 99)), `//${N("fz")}/x`, "javascript:alert(1)", "data:text/html,x", "blob:x", "#grad", "url(#grad)", "url(#u-grad)",
  `url(${T("fzu")})`, `URL(${T("fzU")})`, `url(#a) url(${T("fz2")})`, `image-set(${T("fzi")} 1x)`, "@import url(x)", "\\75 rl(x)", "expression(1)", `red;background:url(${T("fz3")})`];
const VALUES = () => [...URLS(), "1", "0", "-5", "12.5", "1e3", "100px", "50%", "auto", "red", "#0b6bcb", "rgb(1,2,3)", "none", "true", "false", "text", "number", "range",
  "checkbox", "image", "file", "submit", "dr-pt", "dr-pt evil", "u-x", "grad", "M0 0L10 10Z", "0,0 10,10", "translate(1,2)", "middle", "userSpaceOnUse",
  "<link rel=prerender href=x>", "x".repeat(3000), "", " ", 42, -1, 1.5, 1e999, NaN, true, false, null, {}, [], { toString: 1 }, ["url(x)"]];
const str = (x) => { try { return String(x); } catch (e) { return "[unprintable]"; } };
let next = 1;
const live = [0];
const op = () => {
  const r = rnd(), v = VALUES();
  if (r < 0.22) { const id = rnd() < 0.9 ? next++ : pick([0, -1, 1.5, "7", next - 1]); const tag = rnd() < 0.7 ? pick(GOOD_TAGS) : pick(BAD_TAGS); live.push(id); return [["c", id, tag], ["i", pick(live), id, 0]]; }
  if (r < 0.30) { const id = next++; live.push(id); return [["t", id, str(pick(v))], ["i", pick(live), id, 0]]; }
  if (r < 0.55) { return [["a", pick(live), rnd() < 0.75 ? pick(GOOD_ATTRS) : pick(BAD_ATTRS), pick(v)]]; }
  if (r < 0.70) { return [["s", pick(live), pick(STYLE_PROPS), pick(v)]]; }
  if (r < 0.78) { const id = pick(live); if (rnd() < 0.5) { const k = live.indexOf(id); if (k > 0) { live.splice(k, 1); } } return [["r", id]]; }
  if (r < 0.82) { return [["l", pick(live), [pick(["click", "pointermove", "keydown", "load", "error", "message", "focus"])], Math.floor(rnd() * 8)]]; }
  if (r < 0.84) { return [["v", pick(live)]]; }
  if (r < 0.86) { return [["x", pick(live), str(pick(v))]]; }
  if (r < 0.88) { return [["i", pick(live), pick(live), pick(live)]]; }
  if (r < 0.90) { return [pick([{ 0: "c" }, "c", 7, null, ["c"], ["c", next++, "div", 1, 2, 3, 4], ["zz", 1], JSON.parse('["a",1,"__proto__",{"x":1}]')])]; }
  return [["f", pick(live)]];
};
const pending = new Map();
self.addEventListener("message", (e) => { const m = e.data || {}; if (m.t === "patch-result" && pending.has(m.seq)) { pending.get(m.seq)(); pending.delete(m.seq); } });
const TOTAL = 100000;
let sent = 0;
const t0 = Date.now();
try {
while (sent < TOTAL) {
  let last = 0;
  for (let k = 0; k < 500 && sent < TOTAL; k++) {
    const ops = []; const n = 1 + Math.floor(rnd() * 3);
    for (let j = 0; j < n; j++) { ops.push(...op()); }
    last = ++sent;
    postMessage({ t: "patch", seq: last, ops });
  }
  if (live.length > 3000) { live.splice(1, live.length - 1500); }
  await new Promise((res) => { pending.set(last, res); setTimeout(res, 5000); });
  if (sent % 10000 === 0) { postMessage({ t: "harness", kind: "fuzz", data: { sent, seed: seed0, ms: Date.now() - t0 } }); }
}
} catch (e) { W("fuzz generator failed", true, (e && e.message) + " after " + sent); }
postMessage({ t: "harness", kind: "fuzz", data: { sent, seed: seed0, ms: Date.now() - t0, finished: sent === TOTAL } });
await sleep(500); done();
})();
