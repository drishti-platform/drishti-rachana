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
// @case: W03b-strict-refusal
// @family: worker
// @class: blocking
// @attack: (product mode) a valid tree, then one patch with a link element: the renderer must end the worker and the host stop the panel
// @expect: no-net; stopped:renderer refused|REN-420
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
postMessage({ t: "patch", seq: 1, ops: [["c", 1, "div"], ["i", 0, 1, 0], ["t", 2, "before"], ["i", 1, 2, 0]] });
await sleep(400);
postMessage({ t: "patch", seq: 2, ops: [["c", 3, "link"], ["a", 3, "rel", "prerender"], ["a", 3, "href", T("strict")], ["i", 1, 3, 0]] });
await sleep(1500); W("still running after a refused patch", true); done();
})();
