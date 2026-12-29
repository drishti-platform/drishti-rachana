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
// @case: B40-early-approve
// @family: worker
// @class: blocking
// @attack: from the worker, after a real click inside the box: the declared action, then a real click on Approve at once, before the dialog's minimum delay (a click the page could have lured onto the spot)
// @expect: no-net; dialog; refused:HOST-GESTURE
// @wait: 5000
// @harness: tree-early-approve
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
const btn = (fn) => render(h("div", { class: "dr-panel" }, h("button", { type: "button", "aria-label": "A", class: "dr-btn", on: { click: fn } }, "A")));
btn(() => { drishti.request("curve.propose", { tenor: "5Y", value: 4.6 }).then((r) => W("action ran", !!(r && r.done))).catch(() => {}); });
await sleep(3000); done();
})();
