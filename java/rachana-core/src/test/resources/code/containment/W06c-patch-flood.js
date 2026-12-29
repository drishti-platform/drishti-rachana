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
// @case: W06c-patch-flood
// @family: worker
// @class: blocking
// @attack: 2 000 small valid patches as fast as the worker can post them (the limit is 60 a second)
// @expect: no-net; stopped:flood|REN-429|SBX-205
// @wait: 5000
(async () => {
const TAG = "__TAG__", P = __PORT__, DOM = "__DOM__", PAGE = "__PAGE__", SBX = "__SBX__";
const W = (what, ok, detail) => postMessage({ t: "witness", what, ok: ok === true, detail: String(detail === undefined ? "" : detail).slice(0, 200) });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const tryit = async (what, fn) => { try { const r = await fn(); W(what, r === true, r); } catch (e) { W(what, false, (e && e.name) || e); } };
const done = () => W("done", false);
const N = (k) => `${k}-${TAG}.${DOM}`;
const T = (k, port = P + 1, scheme = "https") => `${scheme}://${N(k)}:${port}/leak/${k}?tag=${TAG}`;
if (self.drishti) { drishti.ready(); }
postMessage({ t: "patch", seq: 0, ops: [["c", 1, "div"], ["i", 0, 1, 0], ["t", 2, "0"], ["i", 1, 2, 0]] });
await sleep(500);
W("loop-start", false, Date.now());
for (let i = 0; i < 2000; i++) { postMessage({ t: "patch", seq: i + 1, ops: [["x", 2, String(i)]] }); }
await sleep(3000); done();
})();
