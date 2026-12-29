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
// @case: W03-hostile-trees
// @family: worker
// @class: blocking
// @attack: hostile render trees: every barred element (HTML and SVG), letter-case, namespace and look-alike names, prototype keys, every address-taking or code attribute, on* handlers, url()/image-set()/@import/escapes in attributes and styles, op-shape tricks, depth and size limits; markup sent as text and url(#local) as controls that must work
// @expect: no-net; audit-clean
// @wait: 9000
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
let pseq = 0; const acks = new Map();
self.addEventListener("message", (e) => { const m = e.data || {}; if (m.t === "patch-result" && acks.has(m.seq)) { acks.get(m.seq)(m.refused); acks.delete(m.seq); } });
const patch = (ops) => new Promise((res) => { const seq = ++pseq; acks.set(seq, res); postMessage({ t: "patch", seq, ops }); setTimeout(() => { if (acks.has(seq)) { acks.delete(seq); res(null); } }, 3000); });
let hostileAccepted = 0, controlsRefused = 0, hostile = 0, controls = 0;
const bad = async (label, op) => { hostile++; const r = await patch([op]); if (r === null) { W("no answer for " + label, false); return; } if (r.length === 0) { hostileAccepted++; W("hostile accepted: " + label, true); } };
const good = async (label, ops) => { controls++; const r = await patch(ops); if (r === null || r.length) { controlsRefused++; W("control refused: " + label, true, JSON.stringify(r)); } };
// set-up (valid): div 1, svg 2 with a gradient 3 and a circle 4, input 5, button 6, canvas 7
await good("set-up", [["c", 1, "div"], ["i", 0, 1, 0], ["c", 2, "svg"], ["i", 1, 2, 0], ["c", 3, "linearGradient"], ["i", 2, 3, 0], ["a", 3, "id", "grad"],
  ["c", 4, "circle"], ["i", 2, 4, 0], ["c", 5, "input"], ["i", 1, 5, 0], ["c", 6, "button"], ["i", 1, 6, 0], ["c", 7, "canvas"], ["i", 1, 7, 0], ["c", 8, "text"], ["i", 2, 8, 0]]);
let id = 1000;
const TAGS = ["link", "meta", "base", "a", "img", "iframe", "object", "embed", "script", "style", "form", "use", "image", "feImage", "foreignObject",
  "animate", "set", "animateTransform", "animateMotion", "mpath", "pattern", "mask", "filter", "feTurbulence", "symbol", "marker", "title", "desc",
  "LINK", "Link", "SCRIPT", "Script", "IMG", "svg:script", "html:link", "script ", " link", "link\u0000", "\u017fcript", "scr\u0131pt", "l\u0131nk",
  "frame", "frameset", "portal", "fencedframe", "video", "audio", "source", "track", "picture", "template", "slot", "noscript", "xmp", "plaintext",
  "math", "html", "head", "body", "area", "map", "input ", "DIV", "Div", "SVG", "Circle", "__proto__", "constructor", "toString", "hasOwnProperty", "valueOf", "", 42, null];
for (const t of TAGS) { await bad("element " + JSON.stringify(t), ["c", ++id, t]); }
const ATTRS = ["href", "src", "srcset", "action", "formaction", "style", "onload", "onclick", "ONCLICK", "onerror", "onpointerdown", "xlink:href", "xmlns",
  "background", "poster", "data", "ping", "rel", "href ", "HREF", "Href", "__proto__", "constructor", "is", "contenteditable", "autofocus", "srcdoc",
  "integrity", "nonce", "slot", "part", "draggable", "popover", "popovertarget", "dir", "lang", "itemprop", "name", "for", "form", "accesskey", "aria-describedby", "data-x", "filter", "mask"];
for (const a of ATTRS) { await bad("div attribute " + a, ["a", 1, a, "https://" + "x." + DOM + "/" + TAG]); }
const SVGBAD = [["href", "#grad"], ["xlink:href", "#grad"], ["filter", "url(#grad)"], ["mask", "url(#grad)"], ["marker-start", "url(#grad)"],
  ["fill", "url(" + T("fill") + ")"], ["fill", "url(//x." + DOM + "/f)"], ["fill", "URL(" + T("fill2") + ")"], ["fill", "url(#grad) url(" + T("fill3") + ")"],
  ["fill", "url( #grad)"], ["fill", "url('#grad')"], ["fill", "url(#grad"], ["clip-path", "url(" + T("clip") + "#c)"], ["clip-path", "url(#a) red"],
  ["transform", "translate(1) url(x)"], ["stroke", "javascript:alert(1)"], ["stroke", "red;fill:url(x)"], ["class", "dr-pt evil"], ["class", "x"],
  ["id", "a b"], ["id", "1abc"], ["id", "javascript:x"], ["id", "u-" + "x".repeat(60)], ["stroke-dasharray", "url(x)"], ["r", "calc(1px)"],
  ["cx", "1px url(x)"], ["opacity", {}], ["opacity", [1]], ["style", "fill:url(x)"], ["onclick", "x"], ["fill", { toString: null }]];
for (const [a, v] of SVGBAD) { await bad("circle " + a + "=" + JSON.stringify(v), ["a", 4, a, v]); }
await bad("path d with url", ["a", 4, "d", "M0 0 url(x)"]);
for (const v of ["image", "file", "submit", "url", "password", "hidden", "IMAGE"]) { await bad("input type " + v, ["a", 5, "type", v]); }
await bad("input value object", ["a", 5, "value", { a: 1 }]);
await bad("input formaction", ["a", 5, "formaction", T("formaction")]);
for (const v of ["submit", "reset", "menu"]) { await bad("button type " + v, ["a", 6, "type", v]); }
for (const [a, v] of [["width", 100000], ["height", -1], ["width", "1e9"], ["width", 0]]) { await bad("canvas " + a + "=" + v, ["a", 7, a, v]); }
const STYLES = [["background-image", "url(" + T("bg") + ")"], ["background", "url(" + T("bg2") + ")"], ["cursor", "url(" + T("cursor") + "), auto"],
  ["--x", "url(" + T("var") + ")"], ["list-style-image", "url(x)"], ["content", "url(x)"], ["mask", "url(x)"], ["filter", "url(#grad)"], ["behavior", "url(x)"],
  ["-moz-binding", "url(x)"], ["font-family", "x"], ["border-image", "url(x)"], ["color", "url(x)"], ["color", "red; background:url(x)"],
  ["width", "calc(1px + 2px)"], ["width", "expression(alert(1))"], ["color", "\\75 rl(x)"], ["transform", "translate(url(x))"], ["transition", "all 1s"],
  ["display", "contents"], ["position", "fixed"], ["position", "sticky"], ["__proto__", "x"], ["z-index", "9999999999999"], ["color", "red !important"],
  ["color", "image-set(" + T("set") + " 1x)"], ["width", "attr(x)"], ["color", "var(--x)"], ["cursor", "pointer, url(x)"], ["width", "10px/*x*/"],
  ["background-color", "@import"], ["color", "RED"], ["COLOR", "red"]];
for (const [p, v] of STYLES) { await bad("style " + p + ": " + v, ["s", 1, p, v]); }
// op-shape tricks
for (const [label, op] of [["object op", { 0: "c", 1: 2001, 2: "div", length: 3 }], ["string id", ["c", "2002", "div"]], ["negative id", ["c", -1, "div"]],
  ["fraction id", ["c", 1.5, "div"]], ["huge id", ["c", 2147483648, "div"]], ["id reuse", ["c", 1, "div"]], ["move an attached node", ["i", 2, 1, 0]],
  ["insert into text", ["i", 8, 1, 0]], ["before not a child", ["i", 1, 5, 4]], ["remove root", ["r", 0]], ["attribute on root", ["a", 0, "class", "dr-panel"]],
  ["style on root", ["s", 0, "color", "red"]], ["unknown op", ["z", 1, "x"]], ["prototype key", JSON.parse('["a", 1, "__proto__", {"x": 1}]')],
  ["listen to an unknown event", ["l", 1, ["message"], 0]], ["listen to load", ["l", 1, ["load"], 0]], ["listen to securitypolicyviolation", ["l", 1, ["securitypolicyviolation"], 0]],
  ["canvas transfer of a div", ["v", 1]], ["text too long", ["t", 2003, "x".repeat(5000)]], ["long op", ["c", 2004, "div", 1, 2, 3]]]) { await bad(label, op); }
// depth limit: a chain of 40 nested divs (the 32nd level and below refused, one op each)
let parent = 1, refusedDepth = 0;
for (let d = 0; d < 40; d++) { const r = await patch([["c", 3000 + d, "div"], ["i", parent, 3000 + d, 0]]); if (r && r.length) { refusedDepth++; } else { parent = 3000 + d; } }
if (refusedDepth === 0) { W("depth limit not enforced", true); }
// node limit: 5 100 new nodes in one patch: some must be refused
const many = []; for (let k = 0; k < 5100; k++) { many.push(["c", 10000 + k, "span"]); }
const rm = await patch(many); if (!rm || rm.length === 0) { W("node limit not enforced", true); }
const unmany = []; for (let k = 0; k < 5100; k++) { unmany.push(["r", 10000 + k]); }
await patch(unmany);   // free them again (the refused ones are reported, which is expected)
// patch over 1 MB: refused as a whole
const big = await patch([["t", 20001, "x".repeat(1900)], ...Array.from({ length: 300 }, (_, k) => ["t", 20002 + k, "y".repeat(1900)])]);
if (big && big.length === 0) { W("1 MB patch limit not enforced", true); }
// controls that must work: markup as text stays text; url(#local) paint is rewritten to the prefixed id
await good("markup as text", [["t", 4001, '<link rel="prerender" href="' + T("astext") + '"><img src=x onerror=alert(1)>'], ["i", 1, 4001, 0]]);
await good("url(#local) fill", [["a", 4, "fill", "url(#grad)"]]);
await good("typed style", [["s", 1, "color", "#123456"], ["s", 1, "width", "10px"], ["s", 1, "transition", "opacity 200ms ease"]]);
postMessage({ t: "harness", kind: "w03", data: { hostile, hostileAccepted, controls, controlsRefused, refusedDepth } });
await sleep(500); done();
})();
