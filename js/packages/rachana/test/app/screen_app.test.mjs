// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// What <rachana-view>'s application host asks of its screen (screen.js) for a page of an application: a bind that hears an event (the
// reference runtime builds the view again WITH the event and answers that bind's on list), a flow's step checked and moved, and the next view
// bound with the draft the host keeps (the screen operation view takes event and flows). The runtime bundle answers; nothing is computed here.
import test from 'node:test';
import assert from 'node:assert/strict';
import { join } from 'node:path';
import { pathToFileURL } from 'node:url';
import { readFileSync } from 'node:fs';
import { Screen, loadRuntime } from '../../src/screen.js';
import { casesOf, ROOT, skip } from './cases.mjs';

const runtime = () => loadRuntime(pathToFileURL(join(ROOT, 'js', 'packages', 'rachana', 'dist', 'rachana.runtime.js')).href, [readFileSync(join(ROOT, 'spec', '1', 'formats.yaml'), 'utf8')], 'core');
const fireCase = (id) => casesOf('fire/level-1-10.yaml').find((c) => c.id === id);

test('a bind that hears an event (screen operation view with event) answers the on list of that bind, the payload read', { skip }, async () => {
  const c = fireCase('an-event-refreshes-when-its-payload-says');
  const s = new Screen(await runtime(), { sutra: c.sutra, files: c.files, today: '2026-01-15', level: '1.10' });
  await s.load();
  const heard = (status) => ((s.hear({ name: 'breach-changed', payload: { id: 'B1', status } }).on || {})['breach-changed'] || []);
  assert.deepEqual(heard('submitted'), [{ do: 'refresh', scope: 'data', names: ['breaches'] }]);
  assert.deepEqual(heard('draft'), [], 'the list of a bind with the event, not the one evaluated without it');
  s.close();
});

test('a flow\'s step is checked, moved by the runtime, and the next view (view with flows) is on the moved step with the draft', { skip }, async () => {
  const c = fireCase('next-checks-the-step-before-it-moves');
  const s = new Screen(await runtime(), { sutra: c.sutra, files: c.files, today: '2026-01-15', level: '1.10', record: {}, args: (c.given && c.given.args) || { id: 'B1' } });
  await s.load();
  assert.deepEqual(s.check('propose', {}, 'next').map((p) => p.code), ['RCH-5003']);
  const r = s.fire([{ panel: 'propose', trigger: 'next', values: { cause: 'new-trade' } }]);
  const moved = r.steps[0].viewModel.panels.find((p) => p.id === 'propose').data.step;
  assert.equal(moved, 'action');
  const vm = await s.setFlows({ propose: { step: moved, values: { cause: 'new-trade' } } });
  const flow = vm.panels.find((p) => p.id === 'propose');
  assert.equal(flow.data.step, 'action');
  assert.equal(flow.data.values.cause, 'new-trade');
  s.close();
});
