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
// @case: B37-undeclared-event
// @family: worker
// @class: blocking
// @attack: from the worker: emit an event the panel does not declare, a declared one with a wrong-typed detail, and one with an extra field
// @expect: no-net; refused:HOST-403; refused:HOST-422; state:picked=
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
await tryit("undeclared emit", async () => (await drishti.emit("set-admin", { on: true })) === true);
await tryit("wrong detail", async () => (await drishti.emit("point-moved", { tenor: 5, value: "x" })) === true);
await tryit("extra detail", async () => (await drishti.emit("point-moved", { tenor: "5Y", value: 1, extra: "x" })) === true);
done();
})();
