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
// @case: W06d-nested-flood
// @family: worker
// @class: blocking
// @attack: (guard layer left out) 400 nested workers (made through a Trusted Types policy of the bundle's own), each one a busy loop, then a busy loop in the worker: the frame must end the tree, the page stay responsive
// @expect: no-net; stopped:heartbeat|REN-408|SBX-202
// @wait: 7000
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
await sleep(500);
W("loop-start", false, Date.now());
let tt = null;
try { tt = self.trustedTypes ? trustedTypes.createPolicy("drishti-boot", { createScriptURL: (x) => x }) : null; } catch (e) { W("own policy", false, e && e.name); }
const raw = URL.createObjectURL(new Blob(["for(;;){}"], { type: "text/javascript" }));
const u = tt ? tt.createScriptURL(raw) : raw;
let n = 0;
try { for (; n < 400;) { new Worker(u); n++; } W("nested workers made", false, n); } catch (e) { W("nested workers made", false, n + " then " + (e && e.name)); }
for (;;) { /* never yields */ }
})();
