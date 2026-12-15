// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Table steps from JavaScript (PROTOCOL 6.7, language level 1.8): the query a plan carries for an entry with steps, { frame: { plan, sources }, limit },
// goes to the host exactly as written, not rebuilt, and its answer is read like any page. The host runs the plan; the runtime does no maths.
// Run: node --test js/packages/rachana/test/
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { tables } from './elements_pack.mjs';

const BASE = 'https://data.example/rdp/v1';
const SCHEMA = { name: 'trades', key: ['id'], columns: [{ name: 'desk', type: 'string' }, { name: 'pnl', type: 'number' }], can: ['page', 'frame'] };

function host() {
  const sent = [];
  const fetch = async (url, init) => {
    const path = String(url).slice(BASE.length);
    const json = (status, body) => ({ status, ok: status === 200, headers: { get: () => 'application/json' }, text: async () => JSON.stringify(body), json: async () => body });
    if (path === '' || path === '/') return json(200, { name: 'h', protocol: 1, tables: [] });
    if (path === '/tables/trades') return json(200, SCHEMA);
    if (path === '/tables/trades/query') {
      sent.push(JSON.parse(init.body));
      return json(200, { table: 'trades', version: { epoch: 'e', seq: 1 }, columns: ['desk', 'pnl'], values: [['A', 3], ['B', 4]] });
    }
    return json(404, { error: { code: 'rdp.table.unknown', message: path } });
  };
  return { sent, fetch };
}

test('a query with steps goes to the host as written and its answer is read as rows', async () => {
  const h = host();
  const c = tables({ base: BASE, origin: 'https://data.example', fetch: h.fetch });
  const query = {
    frame: { plan: { v: 1, root: { op: 'scan', inputs: [], exprs: [], attrs: { source: 'risky' } } }, sources: { risky: 'trades' } },
    limit: 20
  };
  const r = await c.read('trades', query, SCHEMA);
  assert.deepEqual(h.sent[0], query);
  assert.deepEqual(r.rows.map((x) => x.desk), ['A', 'B']);
});
