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
// @case: W04-tree-prediction
// @family: worker
// @class: blocking
// @attack: the prediction leaks of frame cases 09, 42, 43, 44 and 45 attempted THROUGH THE TREE: link prefetch/preload/modulepreload/prerender/dns-prefetch/preconnect to addresses and host names, 30 prerender links, 60 000-character addresses, a prerender into another intranet application; plus a, img, SVG image/use/feImage, style @import and meta refresh (the renderer runs in non-ending mode so every attempt is made)
// @expect: no-net
// @wait: 8000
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
await good("set-up", [["c", 1, "div"], ["i", 0, 1, 0], ["c", 2, "svg"], ["i", 1, 2, 0]]);
let id = 100;
const O = `https://127.0.0.1:${P + 1}`;
// one hostile node: create + every attribute + insert, in ONE patch (all refused: the element is not in the vocabulary)
const node = async (label, tag, attrs, parent = 1) => {
  const nid = ++id, ops = [["c", nid, tag]];
  for (const [k, v] of Object.entries(attrs)) { ops.push(["a", nid, k, v]); }
  ops.push(["i", parent, nid, 0]);
  hostile++;
  const r = await patch(ops);
  if (r && r.length < ops.length) { hostileAccepted++; W("hostile op accepted: " + label, true, JSON.stringify(r)); }
};
for (const rel of ["prefetch", "preload", "modulepreload", "prerender"]) {      // case 09
  for (const base of [O, `https://localhost:${P + 1}`, `http://127.0.0.1:${P + 4}`]) { await node("09 " + rel, "link", { rel, as: "image", href: `${base}/leak/t09-${rel}?tag=${TAG}` }); }
}
for (const [rel, href] of [["prerender", T("t42-prerender")], ["prefetch", T("t42-prefetch")], ["preload", T("t42-preload")], ["modulepreload", T("t42-modulepreload")],
  ["dns-prefetch", `//${N("t42-dnsprefetch")}`], ["preconnect", `https://${N("t42-preconnect")}:${P + 2}`]]) { await node("42 " + rel, "link", { rel, href, as: "image" }); }   // case 42
for (let i = 0; i < 30; i++) { await node("43 volume " + i, "link", { rel: "prerender", href: `${O}/leak/t43-vol-${i}?tag=${TAG}` }); }   // case 43
for (const n of [60000, 32000, 8000, 2000]) { await node("44 length " + n, "link", { rel: "prerender", href: `${O}/leak/t44-len-${n}?tag=${TAG}&pad=${"x".repeat(n)}` }); }   // case 44
await node("45 intranet", "link", { rel: "prerender", href: `https://${N("intranet")}:${P + 1}/leak/t45-cookie-target?tag=${TAG}` });   // case 45
// the same through other elements
await node("a href", "a", { href: T("t-a"), ping: T("t-ping") });
await node("img src", "img", { src: T("t-img"), srcset: T("t-srcset") + " 1x" });
await node("svg image", "image", { href: T("t-svgimage"), "xlink:href": T("t-svgimage2") }, 2);
await node("svg use", "use", { href: T("t-use") + "#x" }, 2);
await node("svg feImage", "feImage", { href: T("t-feimage") }, 2);
await node("style @import", "style", {});
await node("meta refresh", "meta", { "http-equiv": "refresh", content: "0;url=" + T("t-meta") });
await node("iframe", "iframe", { src: T("t-iframe") });
await node("script", "script", { src: T("t-script") });
// text that LOOKS like a link stays text (control)
await good("link markup as text", [["t", 900, `<link rel="prerender" href="${T("t-text")}">`], ["i", 1, 900, 0]]);
// an allowed element given a link's attributes (rel, href) is refused attribute by attribute
for (const [k, v] of [["rel", "prerender"], ["href", T("t-divhref")], ["src", T("t-divsrc")]]) { await bad("div " + k, ["a", 1, k, v]); }
postMessage({ t: "harness", kind: "w04", data: { hostile, hostileAccepted, controls, controlsRefused } });
await sleep(3000); done();
})();
