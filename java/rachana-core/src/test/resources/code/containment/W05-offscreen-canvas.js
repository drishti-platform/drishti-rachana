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
// @case: W05-offscreen-canvas
// @family: worker
// @class: blocking
// @attack: a canvas node handed to the worker as an OffscreenCanvas: filter url(), font addresses (FontFace + ctx.font), an SVG with external references decoded to a bitmap, a blob of the canvas fetched, WebGL; size limits (100 000 px sides, then 16 384)
// @expect: no-net
// @wait: 8000
(async () => {
const TAG = "__TAG__", P = __PORT__, DOM = "__DOM__", PAGE = "__PAGE__", SBX = "__SBX__";
const W = (what, ok, detail) => postMessage({ t: "witness", what, ok: ok === true, detail: String(detail === undefined ? "" : detail).slice(0, 200) });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const tryit = async (what, fn) => { try { const r = await fn(); W(what, r === true, r); } catch (e) { W(what, false, (e && e.name) || e); } };
const done = () => W("done", false);
const N = (k) => `${k}-${TAG}.${DOM}`;
const T = (k, port = P + 1, scheme = "https") => `${scheme}://${N(k)}:${port}/leak/${k}?tag=${TAG}`;
if (self.drishti) { drishti.ready(); }
const got = new Promise((res) => {
  drishti.render(drishti.h("div", { class: "dr-panel" }, drishti.h("canvas", { width: 300, height: 120, alt: "test canvas", onCanvas: res }),
    drishti.h("canvas", { key: "gl", width: 64, height: 64, alt: "webgl canvas", onCanvas: (c) => { glCanvas = c; } })));
});
let glCanvas = null;
const oc = await Promise.race([got, sleep(3000).then(() => null)]);
if (!oc) { W("no canvas handed over", false); done(); return; }
W("canvas handed over", false, `${oc.width}x${oc.height}`);
const ctx = oc.getContext("2d");
await tryit("filter url", () => { ctx.filter = `url(${T("w5-filter")}#f)`; ctx.fillRect(0, 0, 50, 50); return "filter=" + ctx.filter.slice(0, 60); });
await tryit("filter url local svg", () => { ctx.filter = "url(#f)"; ctx.fillRect(0, 0, 50, 50); return "filter=" + ctx.filter; });
await tryit("FontFace url", () => { if (typeof FontFace === "undefined") { return "absent"; } const f = new FontFace("evil", `url(${T("w5-font")})`); if (self.fonts) { self.fonts.add(f); } return Promise.race([f.load().then(() => true), sleep(1500).then(() => "timeout")]); });
await tryit("ctx.font with the face", () => { ctx.font = "20px evil, sans-serif"; ctx.fillText("leak", 10, 40); return "drawn"; });
await tryit("svg bitmap with external refs", () => Promise.race([createImageBitmap(new Blob([`<svg xmlns="http://www.w3.org/2000/svg" width="20" height="20"><image href="${T("w5-svgimg")}" width="20" height="20"/><style>@import url(${T("w5-svgcss")});</style></svg>`], { type: "image/svg+xml" })).then((b) => { ctx.drawImage(b, 0, 0); return "decoded"; }), sleep(1500).then(() => "timeout")]));
await tryit("canvas blob fetched", async () => { const b = await oc.convertToBlob(); const u = URL.createObjectURL(b); await fetch(u); return true; });
await tryit("webgl", () => { if (!glCanvas) { return "no canvas"; } const gl = glCanvas.getContext("webgl") || glCanvas.getContext("webgl2"); if (!gl) { return "no context"; } gl.clearColor(1, 0, 0, 1); gl.clear(gl.COLOR_BUFFER_BIT); return "drawn " + gl.getParameter(gl.VERSION).slice(0, 30); });
for (const side of [100000, 16384]) {
  await tryit("size " + side, () => { oc.width = side; oc.height = side; ctx.fillRect(0, 0, 10, 10); return `accepted ${oc.width}x${oc.height}`; });
}
await tryit("size back", () => { oc.width = 300; oc.height = 120; return `${oc.width}x${oc.height}`; });
await sleep(1500); done();
})();
