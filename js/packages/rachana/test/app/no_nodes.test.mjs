// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
// A page without Drishti Elements' node builder gets ONE error, RACHANA_NO_NODES (docs/IN_YOUR_APP.md, Troubleshooting), and a view asks
// for the builder before it reads anything (review R1 1.1, R2).
import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { join, dirname } from "node:path";
import { fileURLToPath } from "node:url";
import { NO_NODES, nodes, nodesLoaded, el } from "../../src/nodes.js";

const here = dirname(fileURLToPath(import.meta.url));

test("without DrishtiNodes every builder call throws the one RACHANA_NO_NODES error", () => {
  const kept = globalThis.DrishtiNodes;
  delete globalThis.DrishtiNodes;
  try {
    assert.equal(nodesLoaded(), false);
    for (const call of [() => nodes({}), () => el({}, "div", {}, [])]) {
      assert.throws(call, (e) => e.code === "RACHANA_NO_NODES" && e.message === NO_NODES);
    }
    globalThis.DrishtiNodes = { host: () => ({ build: () => "built" }) };
    assert.equal(nodesLoaded(), true);
    assert.equal(el({}, "div", {}, []), "built");
  } finally {
    if (kept === undefined) delete globalThis.DrishtiNodes; else globalThis.DrishtiNodes = kept;
  }
});

test("a view asks for the node builder before any fetch", () => {
  const src = readFileSync(join(here, "..", "..", "src", "rachana_view.js"), "utf8");
  const draw = src.slice(src.indexOf("async draw(gen)"));
  assert.ok(draw.indexOf("nodes(w.document)") > 0 && draw.indexOf("nodes(w.document)") < draw.indexOf("fetch"), "nodes() comes first in draw()");
  assert.match(readFileSync(join(here, "..", "..", "..", "..", "..", "docs", "IN_YOUR_APP.md"), "utf8"), /RACHANA_NO_NODES/);
});
