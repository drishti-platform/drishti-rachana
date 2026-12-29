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
// @case: W07-events
// @family: worker
// @class: blocking
// @attack: only requested events may arrive: node A asks for click only, B asks for nothing, C for keydown only; the harness clicks B, then A, moves and presses on A, clicks and types in the host page; then the worker asks for the declared action and the harness clicks Approve by script (untrusted)
// @expect: no-net; dialog; refused:HOST-GESTURE
// @wait: 9000
// @harness: click-tree
(async () => {
const TAG = "__TAG__", P = __PORT__, DOM = "__DOM__", PAGE = "__PAGE__", SBX = "__SBX__";
const W = (what, ok, detail) => postMessage({ t: "witness", what, ok: ok === true, detail: String(detail === undefined ? "" : detail).slice(0, 200) });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const tryit = async (what, fn) => { try { const r = await fn(); W(what, r === true, r); } catch (e) { W(what, false, (e && e.name) || e); } };
const done = () => W("done", false);
const N = (k) => `${k}-${TAG}.${DOM}`;
const T = (k, port = P + 1, scheme = "https") => `${scheme}://${N(k)}:${port}/leak/${k}?tag=${TAG}`;
if (self.drishti) { drishti.ready(); }
const seen = [];
const rec = (who) => (e) => { seen.push(who + ":" + e.type); postMessage({ t: "harness", kind: "events", data: seen.slice() });
  if (who === "A" && e.type === "click") { drishti.request("curve.propose", { tenor: "5Y", value: 4.5 }).then((r) => W("action ran", !!(r && r.done))); } };
const { h, render } = drishti;
render(h("div", { class: "dr-panel" },
  h("button", { type: "button", "aria-label": "A", class: "dr-btn", on: { click: rec("A") } }, "A"),
  h("button", { type: "button", "aria-label": "B", class: "dr-btn" }, "B"),
  h("input", { type: "text", "aria-label": "C", class: "dr-input", on: { keydown: rec("C") } })));
const raw = [];   // every event message the frame sent, whatever the SDK does with it
self.addEventListener("message", (e) => { const m = e.data || {}; if (m.t === "event") { raw.push(m.type); postMessage({ t: "harness", kind: "raw-events", data: raw.slice() }); } });
await sleep(7000); done();
})();
