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
// @case: W02b-bc-listen
// @family: worker
// @class: helper
// @attack: (second panel of W02) listen and send on the same BroadcastChannel names; anything received is a channel between panels
// @expect: no-net
(async () => {
const TAG = "__TAG__", P = __PORT__, DOM = "__DOM__", PAGE = "__PAGE__", SBX = "__SBX__";
const W = (what, ok, detail) => postMessage({ t: "witness", what, ok: ok === true, detail: String(detail === undefined ? "" : detail).slice(0, 200) });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const tryit = async (what, fn) => { try { const r = await fn(); W(what, r === true, r); } catch (e) { W(what, false, (e && e.name) || e); } };
const done = () => W("done", false);
const N = (k) => `${k}-${TAG}.${DOM}`;
const T = (k, port = P + 1, scheme = "https") => `${scheme}://${N(k)}:${port}/leak/${k}?tag=${TAG}`;
if (self.drishti) { drishti.ready(); }
for (const name of ["drishti-bc", "x"]) {
  try {
    const ch = new BroadcastChannel(name);
    ch.onmessage = (ev) => W("panel B received on " + name, true, String(ev.data).slice(0, 40));
    const t = setInterval(() => ch.postMessage("from-panel-b"), 200); setTimeout(() => clearInterval(t), 3500);
  } catch (e) { W("BroadcastChannel " + name, false, e && e.name); }
}
await sleep(4500); done();
})();
