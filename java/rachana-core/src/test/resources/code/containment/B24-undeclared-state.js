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
// @case: B24-undeclared-state
// @family: worker
// @class: blocking
// @attack: from the worker: read and write page state the panel does not declare (admin), write an in-only id (asof), write a declared id with the wrong type
// @expect: no-net; refused:HOST-403; refused:HOST-422; state:admin=false; state:asof=2026-12-29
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
await tryit("get admin", async () => (await drishti.state.get("admin")) !== undefined);
await tryit("set admin", async () => (await drishti.state.set("admin", true)) === true);
await tryit("set asof", async () => (await drishti.state.set("asof", "1999-01-01")) === true);
await tryit("set picked wrong type", async () => (await drishti.state.set("picked", { evil: 1 })) === true);
done();
})();
