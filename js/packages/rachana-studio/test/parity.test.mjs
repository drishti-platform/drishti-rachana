/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
// The canvas parity table (C3 section 6), read at G4: every M row names the tests that prove it, and the names are looked up in the test files, so a renamed or
// removed proof fails here. A row with a `gap` is one the old designer did that the canvas does not (yet) prove: the gaps are listed, never hidden, and the
// list may only shrink (EXPECTED_GAPS). The old designer is removed only when no M row has a gap, or the lead takes the agreed fallback.
import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { join } from "node:path";

const HERE = join(import.meta.dirname, "..");
const table = JSON.parse(readFileSync(join(HERE, "test", "parity_rows.json"), "utf8"));
const rows = table.rows;
const read = (f) => readFileSync(join(HERE, f), "utf8");

// The M rows that still have a gap, in words (shrink-only: delete the number when the gap is closed and its proof is named).
const EXPECTED_GAPS = [1, 2, 3, 4, 5, 9, 10, 11, 13, 15, 18, 25];

test("the table has the 28 rows of C3 section 6, once each", () => {
  assert.deepEqual(rows.map((r) => r.n).sort((a, b) => a - b), Array.from({ length: 28 }, (_, i) => i + 1));
  assert.equal(rows.filter((r) => r.rank === "M").length, 20);
  assert.equal(rows.filter((r) => r.rank === "S").length, 8);
});

test("every proof a row names is a test that exists (file and exact words)", () => {
  let n = 0;
  const unchecked = [];
  for (const r of rows) for (const [file, needle] of r.proof) {
    if (file.startsWith("rupaka:")) {                 // a proof that lives in Rupaka's checkout: looked up when RUPAKA_HOME names it (the gates set it), else listed as not looked up here
      if (!process.env.RUPAKA_HOME) { unchecked.push(`row ${r.n}: ${file}`); n++; continue; }
      assert.ok(readFileSync(join(process.env.RUPAKA_HOME, file.slice(7)), "utf8").includes(needle), `row ${r.n}: "${needle}" is not in ${file}`);
      n++; continue;
    }
    assert.ok(read(file).includes(needle), `row ${r.n}: "${needle}" is not in ${file}`);
    n++;
  }
  if (unchecked.length && process.env.PARITY_REPORT) console.log(`not looked up (set RUPAKA_HOME):\n  ${unchecked.join("\n  ")}`);
  assert.ok(n >= 35, `${n} proofs`);
});

test("every M row has at least one proof, or says in words that it has none and why", () => {
  for (const r of rows.filter((x) => x.rank === "M")) assert.ok(r.proof.length || r.gap, `row ${r.n} has neither a proof nor a gap`);
  assert.deepEqual(rows.filter((r) => r.rank === "M" && !r.proof.length).map((r) => r.n), [], "no M row is without a proof");
});

test("the M rows that still have a gap are exactly the expected ones (the list only shrinks)", () => {
  const gaps = rows.filter((r) => r.rank === "M" && r.gap).map((r) => r.n).sort((a, b) => a - b);
  assert.deepEqual(gaps, EXPECTED_GAPS, "a closed gap leaves EXPECTED_GAPS and the table; a new one is a regression of the parity");
  if (process.env.PARITY_REPORT) for (const r of rows.filter((x) => x.gap)) console.log(`row ${r.n} (${r.rank}): ${r.what}\n    gap: ${r.gap}`);
});

test("at most six S rows are red: the S rows with no proof are the ones allowed to wait for Rupaka 1.1", () => {
  const red = rows.filter((r) => r.rank === "S" && !r.proof.length).map((r) => r.n);
  assert.ok(red.length <= 6, `S rows without proof: ${red}`);
});
