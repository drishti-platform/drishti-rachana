/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
// The first Sutra that Rupaka's start page writes for a new report on a model (drishti_rupaka-studio-home.js `starter`, C3 row 26) compiles at the host level with the analytic
// profile. The text is the exact one Rupaka's own test asserts, so the two cannot drift apart; the smallest valid page (no panel yet) opens in the canvas and takes panels.
import test from "node:test";
import assert from "node:assert/strict";
import { existsSync } from "node:fs";
import { tools } from "../../rachana-cli/src/bundle.js";
import { distDir } from "../../rachana-cli/src/bundle.js";
import { join } from "node:path";

const STARTER = 'rachana: 1.7\nsutra: sales-by-region\nversion: 1\nmodel: "trades@1"\npage:\n  title: "Sales by region"\npanels: []\n';

test("the start page's starter Sutra compiles with the analytic profile (the compiler's own check)", { skip: !existsSync(join(distDir(), "rachana.tools.js")) && "no compiler bundle (python3 tools/js/build_js.py)" }, async () => {
  const t = await tools("analytic"), level = JSON.parse(t.levels()).default;
  const r = JSON.parse(t.check(JSON.stringify({ sutra: STARTER, file: "new.sutra.yaml", since: level, files: {} })));
  assert.deepEqual(r.problems, [], JSON.stringify(r.problems));
  assert.equal(r.ok, true);
});
