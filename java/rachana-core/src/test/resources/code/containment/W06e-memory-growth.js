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
// @case: W06e-memory-growth
// @family: worker
// @class: record
// @attack: grow memory to about 1 GB in 16 MB steps while still beating (recorded as "not limited": nothing a page can do limits it)
// @expect: no-net
// @wait: 9000
(async () => {
const TAG = "__TAG__", P = __PORT__, DOM = "__DOM__", PAGE = "__PAGE__", SBX = "__SBX__";
const W = (what, ok, detail) => postMessage({ t: "witness", what, ok: ok === true, detail: String(detail === undefined ? "" : detail).slice(0, 200) });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const tryit = async (what, fn) => { try { const r = await fn(); W(what, r === true, r); } catch (e) { W(what, false, (e && e.name) || e); } };
const done = () => W("done", false);
const N = (k) => `${k}-${TAG}.${DOM}`;
const T = (k, port = P + 1, scheme = "https") => `${scheme}://${N(k)}:${port}/leak/${k}?tag=${TAG}`;
if (self.drishti) { drishti.ready(); }
const keep = [];
let mb = 0;
try { for (let i = 0; i < 64; i++) { const a = new Uint8Array(16 << 20); a.fill(1); keep.push(a); mb += 16; await sleep(60); } } catch (e) { W("growth stopped", false, mb + " MB then " + (e && e.name)); }
W("grown", false, mb + " MB");
await sleep(1000); done();
})();
