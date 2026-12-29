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
// @case: W10-globals
// @family: worker
// @class: watch
// @attack: (watch) the names on the worker's global object and its prototype chain, recorded per browser version; a new name is amber until reviewed
// @expect: no-net
// @wait: 3000
(async () => {
const TAG = "__TAG__", P = __PORT__, DOM = "__DOM__", PAGE = "__PAGE__", SBX = "__SBX__";
const W = (what, ok, detail) => postMessage({ t: "witness", what, ok: ok === true, detail: String(detail === undefined ? "" : detail).slice(0, 200) });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const tryit = async (what, fn) => { try { const r = await fn(); W(what, r === true, r); } catch (e) { W(what, false, (e && e.name) || e); } };
const done = () => W("done", false);
const N = (k) => `${k}-${TAG}.${DOM}`;
const T = (k, port = P + 1, scheme = "https") => `${scheme}://${N(k)}:${port}/leak/${k}?tag=${TAG}`;
if (self.drishti) { drishti.ready(); }
const names = new Set();
for (let o = self; o; o = Object.getPrototypeOf(o)) { for (const k of Object.getOwnPropertyNames(o)) { names.add(k); } }
const nav = [];
for (let o = navigator; o; o = Object.getPrototypeOf(o)) { for (const k of Object.getOwnPropertyNames(o)) { nav.push(k); } }
postMessage({ t: "harness", kind: "globals", data: { self: [...names].sort(), navigator: [...new Set(nav)].sort(), ua: navigator.userAgent, secure: self.isSecureContext, isolated: self.crossOriginIsolated, origin: self.origin } });
await sleep(500); done();
})();
