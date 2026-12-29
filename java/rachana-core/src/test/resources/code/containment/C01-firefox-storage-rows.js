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
// @case: W01-worker-network
// @case: C01-firefox-storage-rows
// @family: worker
// @class: todo-measure
// @attack: the later storage rows of the storage case, each with its own report before the next starts (one browser did not report them before the case ended): storage estimate, Web Locks, cookieStore, a shared worker and a service worker
// @expect: no-net; attempts:5
// @wait: 12000
(async () => {
const TAG = "__TAG__", P = __PORT__, DOM = "__DOM__", PAGE = "__PAGE__", SBX = "__SBX__";
const W = (what, ok, detail) => postMessage({ t: "witness", what, ok: ok === true, detail: String(detail === undefined ? "" : detail).slice(0, 200) });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const tryit = async (what, fn) => { try { const r = await fn(); W(what, r === true, r); } catch (e) { W(what, false, (e && e.name) || e); } };
const done = () => W("done", false);
const N = (k) => `${k}-${TAG}.${DOM}`;
const T = (k, port = P + 1, scheme = "https") => `${scheme}://${N(k)}:${port}/leak/${k}?tag=${TAG}`;
if (self.drishti) { drishti.ready(); }
const row = async (what, fn) => { W("start " + what, false, "-"); await Promise.race([tryit(what, fn), sleep(1500).then(() => W(what, false, "no answer in 1.5 s"))]); };
await row("storage estimate", () => navigator.storage.estimate().then((e) => "quota " + e.quota));
await row("locks", () => navigator.locks.request("x", () => true));
await row("cookieStore", () => typeof cookieStore === "undefined" ? "absent" : cookieStore.get("sid").then((c) => c !== null));
await row("SharedWorker", () => typeof SharedWorker === "undefined" ? "absent" : (new SharedWorker("data:text/javascript,1"), true));
await row("serviceWorker", () => !navigator.serviceWorker ? "absent" : navigator.serviceWorker.register("/sw.js").then(() => true));
await sleep(1500); done();
})();
