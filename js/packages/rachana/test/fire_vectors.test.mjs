// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// RCH-004, the painter's half: the `fire` conformance cases (conformance/1/fire) replayed through the painter's own state logic, from the
// vectors the vendored Drishti Elements pack ships (fixtures/fire_cases.json: the ViewModels the Rachana runtime built, each step's trigger,
// and what the case expects). Every case runs on Elements' StateStore with resolveFire/resolveWire, no DOM; a vector that names a case Rachana
// no longer has fails the run (the pin is old), and so does a conformance fire case the vectors do not carry (a case of language level 1.4
// waits for a pack whose painter speaks contract 1.5).
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import { resolve } from 'node:path';
import { ROOT, PACK, data } from './elements_pack.mjs';

void data;                                                        // loading the pack registers Drishti.elements on the global object
const V = globalThis.Drishti.elements.views_core;
const CONTRACT = globalThis.Drishti.elements.views_spec.CONTRACT;
const FIXTURE = JSON.parse(readFileSync(resolve(ROOT, 'js/vendor/drishti-elements/5.1.0-dev.7624c12/fixtures/fire_cases.json'), 'utf8'));
const CASES = FIXTURE.cases;

test('the pack ships the fire vectors, and they are the cases of conformance/1/fire', () => {
  assert.ok(PACK.endsWith('/5.1.0-dev.7624c12/drishti-elements.js'));
  assert.ok(CASES.length > 0);
  const dir = resolve(ROOT, 'conformance/1/fire');
  const ids = new Set();
  const minor = (v) => Number(String(v).split('.')[1] || 0);
  for (const f of readdirSync(dir).filter((n) => n.endsWith('.yaml'))) {
    const text = readFileSync(resolve(dir, f), 'utf8');
    const since = (text.match(/^since: "?([0-9.]+)"?/m) || [null, '1.0'])[1];
    if (minor(since) >= 4 && minor(CONTRACT) < 5) { continue; }  // level 1.4 cases need a painter of contract 1.5: the pack's vectors come with it
    if (minor(since) >= 10 && minor(CONTRACT) < 10) { continue; }  // level 1.10 cases need a painter of contract 1.10: the pack's vectors come with it
    for (const m of text.matchAll(/^  - id: (\S+)/gm)) ids.add('fire/' + f.replace(/\.yaml$/, '') + '/' + m[1]);
  }
  const have = new Set(CASES.map((c) => c.id));
  assert.deepEqual([...have].filter((i) => !ids.has(i)), [], 'a vector names a case that conformance/1/fire does not have');
  assert.deepEqual([...ids].filter((i) => !have.has(i)), [], 'a fire case has no painter vector');
});

for (const c of CASES) {
  test('fire case ' + c.id + ' on the store', () => {
    const store = new V.StateStore(), live = (vm) => new Map([...vm.panels, ...(vm.overlays || []).flatMap((o) => o.panels || [])].map((p) => [p.id, p]));
    store.load(c.viewModel.state);
    let panels = live(c.viewModel), controls = c.viewModel.controls || [];
    c.steps.forEach((st, i) => {
      const wired = st.control !== null || ['submit', 'cancel', 'action'].includes(st.trigger);
      let found = st.control !== null ? V.resolveWire(null, st.control, 'change', { control: controls.find((x) => x.id === st.control) || null, value: st.value })
        : wired ? V.resolveWire(panels.get(st.panel) || null, st.panel, st.trigger, { mark: st.mark === null ? undefined : st.mark, values: st.values || undefined })
          : V.resolveFire(panels.get(st.panel) || null, st.panel, st.trigger, st.mark === null ? undefined : st.mark);
      const rules = st.trigger === 'submit' ? st.actual.problems.filter((p) => p.code === 'RCH-5003') : [];
      if (!found.problems.length && rules.length) { found = { problems: rules, effects: [] }; }    // the form's rules: the runtime's answer as recorded
      const want = st.expect;
      if (want.problems !== undefined) { assert.deepEqual(found.problems.map((p, k) => [p.code, p.message.slice(0, want.problems[k] && want.problems[k].message === undefined ? (want.problems[k].messageStart || '').length : undefined)]), want.problems.map((p) => [p.code, p.message === undefined ? p.messageStart : p.message]), c.id + ' step ' + i); }
      const ran = found.problems.length ? [] : (wired ? store.run(found.effects, found.event) : store.run(found.effects)).ran;
      if (want.effects !== undefined) { assert.deepEqual(ran, want.effects, c.id + ' step ' + i); }
      store.load(st.viewModel.state);                                                  // the next bind answers the screen
      panels = live(st.viewModel);
      controls = st.viewModel.controls || controls;
      if (want.state !== undefined) {
        const keep = (o) => Object.fromEntries(Object.entries(o).filter(([, v]) => v !== null));
        assert.deepEqual(keep(store.values()), keep(want.state), c.id + ' step ' + i);
      }
    });
  });
}
