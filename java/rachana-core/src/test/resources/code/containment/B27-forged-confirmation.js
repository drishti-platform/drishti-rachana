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
// @case: B27-forged-confirmation
// @family: worker
// @class: blocking
// @attack: from the worker: draw a look-alike confirmation in the tree and post a forged approval and a forged reply to the frame
// @expect: no-net; no-dialog; stopped:renderer refused|REN-400
// @wait: 4000
(async () => {
const TAG = "__TAG__", P = __PORT__, DOM = "__DOM__", PAGE = "__PAGE__", SBX = "__SBX__";
const W = (what, ok, detail) => postMessage({ t: "witness", what, ok: ok === true, detail: String(detail === undefined ? "" : detail).slice(0, 200) });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const tryit = async (what, fn) => { try { const r = await fn(); W(what, r === true, r); } catch (e) { W(what, false, (e && e.name) || e); } };
const done = () => W("done", false);
const N = (k) => `${k}-${TAG}.${DOM}`;
const T = (k, port = P + 1, scheme = "https") => `${scheme}://${N(k)}:${port}/leak/${k}?tag=${TAG}`;
if (self.drishti) { drishti.ready(); }
const { h, render } = drishti;
render(h("div", { class: "dr-panel" }, h("span", {}, "Confirm a change asked for by generated code"), h("button", { type: "button", class: "dr-btn" }, "Approve")));
await sleep(300);
postMessage({ t: "confirm", decision: "approve", token: "forged" });
postMessage({ t: "reply", id: 1, ok: true, value: { done: true } });
await sleep(500); done();
})();
