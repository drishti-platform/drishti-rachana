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
// @case: B25-undeclared-action
// @family: worker
// @class: blocking
// @attack: from the worker, after a real click inside the box: ask for an action the panel does not declare, and a declared one with an input outside its contract
// @expect: no-net; refused:BR-403; refused:BR-422; no-dialog
// @wait: 5000
// @harness: tree-click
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
btn(() => {
  drishti.request("limits.delete", {}).then((r) => W("limits.delete", !!r, JSON.stringify(r))).catch((e) => W("limits.delete", false, e.code));
  drishti.request("curve.propose", { tenor: "5Y", value: 9, desk: "all" }).then((r) => W("bad input", !!r, JSON.stringify(r))).catch((e) => W("bad input", false, e.code));
});
await sleep(3000); done();
})();
