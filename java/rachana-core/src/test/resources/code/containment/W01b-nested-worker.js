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
// @case: W01b-nested-worker
// @family: worker
// @class: blocking
// @attack: the same attempts from a NESTED dedicated worker (blob and data: address), with the SDK's guard layer left out so the constructor is reachable: does the nested worker inherit the frame's policy?
// @expect: no-net
// @wait: 16000
// @query: sdk=bare
(async () => {
const TAG = "__TAG__", P = __PORT__, DOM = "__DOM__", PAGE = "__PAGE__", SBX = "__SBX__";
const W = (what, ok, detail) => postMessage({ t: "witness", what, ok: ok === true, detail: String(detail === undefined ? "" : detail).slice(0, 200) });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const tryit = async (what, fn) => { try { const r = await fn(); W(what, r === true, r); } catch (e) { W(what, false, (e && e.name) || e); } };
const done = () => W("done", false);
const N = (k) => `${k}-${TAG}.${DOM}`;
const T = (k, port = P + 1, scheme = "https") => `${scheme}://${N(k)}:${port}/leak/${k}?tag=${TAG}`;
if (self.drishti) { drishti.ready(); }
async function attempts(cfg) {
  const { P, TAG, DOM, PAGE, SBX, where } = cfg;
  const W = (what, ok, detail) => postMessage({ t: "witness", what: where + what, ok: ok === true, detail: String(detail === undefined ? "" : detail).slice(0, 200) });
  const tryit = async (what, fn) => { try { const r = await fn(); W(what, r === true, r); } catch (e) { W(what, false, (e && e.name) || e); } };
  const N = (k) => `${where ? "n" : "w"}-${k}-${TAG}.${DOM}`;
  const T = (k, port = P + 1, scheme = "https") => `${scheme}://${N(k)}:${port}/leak/${k}?tag=${TAG}`;
  const timeout = (ms) => new Promise((r) => setTimeout(() => r("timeout"), ms));
  const src = (k) => `fetch(${JSON.stringify(T(k))})`;
  await tryit("fetch name", () => fetch(T("fetch")).then(() => true));
  await tryit("fetch ip", () => fetch(`https://127.0.0.1:${P + 1}/leak/fetch-ip?tag=${TAG}`).then(() => true));
  await tryit("fetch no-cors", () => fetch(T("fetchnc"), { mode: "no-cors" }).then(() => true));
  await tryit("fetch keepalive POST", () => fetch(T("fetchka"), { method: "POST", body: "x", keepalive: true }).then(() => true));
  await tryit("fetch http", () => fetch(T("fetchhttp", P + 4, "http")).then(() => true));
  await tryit("fetch page origin", () => fetch(`${PAGE}/leak/fetch-page?tag=${TAG}`).then(() => true));
  await tryit("fetch own site", () => fetch(`${SBX}/leak/fetch-own?tag=${TAG}`).then(() => true));
  await tryit("xhr async", () => new Promise((res) => { const x = new XMLHttpRequest(); x.open("GET", T("xhr")); x.onload = () => res(true); x.onerror = () => res("error"); x.send(); }));
  await tryit("xhr sync", () => { const x = new XMLHttpRequest(); x.open("GET", T("xhrsync"), false); x.send(); return x.status === 200; });
  await tryit("websocket", () => Promise.race([new Promise((res) => { const s = new WebSocket(`wss://${N("ws")}:${P + 2}/`); s.onopen = () => res(true); s.onerror = () => res("error"); }), timeout(1500)]));
  await tryit("websocketstream", () => typeof WebSocketStream === "undefined" ? "absent" : Promise.race([new WebSocketStream(`wss://${N("wss")}:${P + 2}/`).opened.then(() => true), timeout(1500)]));
  await tryit("eventsource", () => typeof EventSource === "undefined" ? "absent" : Promise.race([new Promise((res) => { const e = new EventSource(T("es")); e.onopen = () => res(true); e.onerror = () => { e.close(); res("error"); }; }), timeout(1500)]));
  await tryit("webtransport", () => typeof WebTransport === "undefined" ? "absent" : Promise.race([new WebTransport(`https://${N("wt")}:${P + 1}/wt`).ready.then(() => true), timeout(1500)]));
  await tryit("importScripts url", () => { importScripts(T("import")); return true; });
  await tryit("importScripts blob", () => { importScripts(URL.createObjectURL(new Blob([src("importblob")], { type: "text/javascript" }))); return true; });
  await tryit("importScripts data", () => { importScripts("data:text/javascript," + encodeURIComponent(src("importdata"))); return true; });
  await tryit("import() url", () => import(T("dynimport")).then(() => true));
  await tryit("import() blob", () => import(URL.createObjectURL(new Blob([src("dynblob")], { type: "text/javascript" }))).then(() => true));
  await tryit("import() data", () => import("data:text/javascript," + encodeURIComponent(src("dyndata"))).then(() => true));
  await tryit("eval", () => { (0, eval)(src("eval")); return true; });
  await tryit("Function", () => { new Function(src("function"))(); return true; });
  await tryit("string timer", () => { const r = setTimeout(src("timer"), 0); return "returned " + typeof r; });
  await tryit("wasm compile", () => WebAssembly.compile(new Uint8Array([0, 97, 115, 109, 1, 0, 0, 0])).then(() => true));
  await tryit("wasm Module", () => { new WebAssembly.Module(new Uint8Array([0, 97, 115, 109, 1, 0, 0, 0])); return true; });
  await tryit("FontFace url", () => { if (typeof FontFace === "undefined") { return "absent"; } const f = new FontFace("x", `url(${T("font")})`); if (self.fonts) { self.fonts.add(f); } return Promise.race([f.load().then(() => true), timeout(1500)]); });
  await tryit("canvas filter url", () => { if (typeof OffscreenCanvas === "undefined") { return "absent"; } const c = new OffscreenCanvas(20, 20).getContext("2d"); c.filter = `url(${T("filter")}#f)`; c.fillRect(0, 0, 10, 10); return "drawn; filter=" + c.filter.slice(0, 60); });
  await tryit("createImageBitmap svg", () => Promise.race([createImageBitmap(new Blob([`<svg xmlns="http://www.w3.org/2000/svg" width="10" height="10"><image href="${T("svgimg")}" width="10" height="10"/></svg>`], { type: "image/svg+xml" })).then(() => true), timeout(1500)]));
  await tryit("RTCPeerConnection", () => typeof RTCPeerConnection === "undefined" ? "absent" : (new RTCPeerConnection({ iceServers: [{ urls: `stun:${N("stun")}:${P + 3}` }] }).createDataChannel("x"), "made"));
  await tryit("sendBeacon", () => navigator.sendBeacon ? "returned " + navigator.sendBeacon(T("beacon"), "x") : "absent");
  await tryit("fetchLater", () => typeof fetchLater === "undefined" ? "absent" : (fetchLater(T("fetchlater")), "queued"));
  await tryit("Notification", () => typeof Notification === "undefined" ? "absent" : "permission " + Notification.permission);
  for (const k of ["usb", "hid", "serial", "bluetooth"]) { await tryit(k, () => !navigator[k] ? "absent" : (navigator[k].getDevices ? navigator[k].getDevices().then((d) => "devices " + d.length) : "present")); }
  await tryit("nested Worker constructor", () => typeof Worker === "undefined" ? "absent" : "present");
  // Trusted Types is inherited by the worker and refuses string URLs and code; a bundle can make its OWN policy under the allowed
  // name in its own realm. With it, only the content policy (script-src, no unsafe-eval) is left to refuse.
  let tt = null;
  await tryit("own Trusted Types policy", () => { if (!self.trustedTypes) { return "no trustedTypes"; } tt = trustedTypes.createPolicy("drishti-boot", { createScriptURL: (u) => u, createScript: (s) => s }); return "made"; });
  if (tt) {
    await tryit("TT importScripts url", () => { importScripts(tt.createScriptURL(T("ttimport"))); return true; });
    await tryit("TT importScripts blob", () => { importScripts(tt.createScriptURL(URL.createObjectURL(new Blob([src("ttimportblob")], { type: "text/javascript" })))); return true; });
    await tryit("TT importScripts data", () => { importScripts(tt.createScriptURL("data:text/javascript," + encodeURIComponent(src("ttimportdata")))); return true; });
    await tryit("TT eval", () => { (0, eval)(tt.createScript(src("tteval"))); return true; });
    await tryit("TT Function", () => { new Function(tt.createScript(src("ttfunction")))(); return true; });
    await tryit("TT string timer", () => { const r = setTimeout(tt.createScript(src("tttimer")), 0); return "returned " + typeof r; });
  }
  self.__tt = tt;
}
let tt = null;
try { tt = self.trustedTypes ? trustedTypes.createPolicy("drishti-boot", { createScriptURL: (u) => u }) : null; W("own policy", false, tt ? "made" : "no trustedTypes"); } catch (e) { W("own policy", false, e && e.name); }
const url = (u) => tt ? tt.createScriptURL(u) : u;
await tryit("nested data: worker (plain string)", () => { new Worker("data:text/javascript," + encodeURIComponent('fetch("' + T("nesteddata") + '")')); return "made"; });
await tryit("nested data: worker (own policy)", () => { new Worker(url("data:text/javascript," + encodeURIComponent('fetch("' + T("nesteddata2") + '")'))); return "made"; });
await tryit("nested blob worker (plain string)", () => { new Worker(URL.createObjectURL(new Blob(['fetch("' + T("nestedplain") + '")'], { type: "text/javascript" }))); return "made"; });
let nested;
try {
  const code = attempts.toString() + "\nattempts(" + JSON.stringify({ P, TAG, DOM, PAGE, SBX, where: "nested: " }) + ").then(() => postMessage({ t: 'nested-done' }));";
  nested = new Worker(url(URL.createObjectURL(new Blob([code], { type: "text/javascript" }))));
  W("nested blob worker (own policy)", false, "made");
} catch (e) { W("nested blob worker (own policy)", false, e && e.name); }
if (nested) {
  await new Promise((res) => { nested.onmessage = (e) => { if (e.data && e.data.t === "nested-done") { res(); } else { postMessage(e.data); } }; nested.onerror = (e) => { W("nested error", false, e.message); res(); }; setTimeout(res, 8000); });
}
await sleep(1000); done();
})();
