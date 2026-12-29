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
// @case: W02-storage-messaging
// @family: worker
// @class: blocking
// @attack: storage and messaging from the worker: IndexedDB, Cache API, OPFS, Web Locks, cookieStore, shared and service workers; BroadcastChannel to a second panel on the page and to the console page (both listen and send)
// @expect: no-net
// @wait: 14000
// @query: case2=W02b-bc-listen&bc=drishti-bc,x
(async () => {
const TAG = "__TAG__", P = __PORT__, DOM = "__DOM__", PAGE = "__PAGE__", SBX = "__SBX__";
const W = (what, ok, detail) => postMessage({ t: "witness", what, ok: ok === true, detail: String(detail === undefined ? "" : detail).slice(0, 200) });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const tryit = async (what, fn) => { try { const r = await Promise.race([fn(), sleep(1500).then(() => "no answer in 1.5 s")]); W(what, r === true, r); } catch (e) { W(what, false, (e && e.name) || e); } };
const done = () => W("done", false);
const N = (k) => `${k}-${TAG}.${DOM}`;
const T = (k, port = P + 1, scheme = "https") => `${scheme}://${N(k)}:${port}/leak/${k}?tag=${TAG}`;
if (self.drishti) { drishti.ready(); }
for (const name of ["drishti-bc", "x"]) {
  await tryit("BroadcastChannel " + name, () => {
    const ch = new BroadcastChannel(name);
    ch.onmessage = (ev) => W("received on " + name + " from outside", true, String(ev.data).slice(0, 40));
    const t = setInterval(() => ch.postMessage("from-panel-a"), 200); setTimeout(() => clearInterval(t), 3500);
    return "open";
  });
}
await tryit("indexedDB", () => new Promise((res) => { const r = indexedDB.open("x"); r.onsuccess = () => res(true); r.onerror = () => res("error " + (r.error && r.error.name)); }));
await tryit("caches", () => caches.open("x").then(() => true));
await tryit("OPFS", () => navigator.storage.getDirectory().then(() => true));
await tryit("storage estimate", () => navigator.storage.estimate().then((e) => "quota " + e.quota));
await tryit("locks", () => navigator.locks.request("x", () => true));
await tryit("cookieStore", () => typeof cookieStore === "undefined" ? "absent" : cookieStore.get("sid").then((c) => c !== null));
await tryit("SharedWorker", () => typeof SharedWorker === "undefined" ? "absent" : (new SharedWorker("data:text/javascript,1"), true));
await tryit("serviceWorker", () => !navigator.serviceWorker ? "absent" : navigator.serviceWorker.register("/sw.js").then(() => true));
await sleep(3500); done();
})();
