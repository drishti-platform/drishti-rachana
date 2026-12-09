// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The link resolver (src/links.js; PROTOCOL 4.1): template fill and encoding, the base check, a kind the map lacks, the ETag cache and a changed
// map followed with no code change. A fake Data Protocol host answers through the real client (RdpTables over Elements' rdpSource); one test also
// reads the JVM reference server when it is built (java/rachana-data/target) and the Python host's wire through the same document.
// Run: node --test js/packages/rachana/test/
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { readFileSync, readdirSync, existsSync } from 'node:fs';
import { resolve, delimiter } from 'node:path';
import { LinkMap, loadLinkMap, addressOf, fillTemplate, underBase, checkMap, segment } from '../src/links.js';
import { tables, ROOT } from './elements_pack.mjs';

const BASE = 'https://drishti.example';
const doc = (over) => Object.assign({ links: 1, version: 'v1', base: BASE, signIn: { how: 'page' },
  kinds: { trade: { address: '{base}/v/trade/{id}', title: 'Trade' }, counterparty: { address: '{base}/v/counterparty/{id}' } } }, over);

/** A fake data host at https://data.example/rdp/v1: the base document, a map that can change, requests recorded, If-None-Match honoured. */
function host(initial) {
  const h = { map: initial, requests: [], hasMap: true, status: 200 };
  h.fetch = async (url, init) => {
    const u = new URL(url), headers = Object.fromEntries(Object.entries(init && init.headers || {}).map(([k, v]) => [k.toLowerCase(), v]));
    h.requests.push({ path: u.pathname, inm: headers['if-none-match'] || null });
    const json = (status, body, extra) => ({ status, headers: { get: (k) => (extra || {})[k] || null }, text: async () => (body === null ? '' : JSON.stringify(body)) });
    if (u.pathname === '/rdp/v1') return json(200, Object.assign({ protocol: 'rdp', v: 1, tables: '/rdp/v1/tables' }, h.hasMap ? { links: '/rdp/v1/links' } : {}));
    if (u.pathname === '/rdp/v1/links') {
      if (h.status !== 200) return json(h.status, { error: { code: 'x' } });
      const tag = '"' + h.map.version + '"';
      return headers['if-none-match'] === tag ? json(304, null, { ETag: tag }) : json(200, h.map, { ETag: tag });
    }
    return json(404, { error: { code: 'rdp.table.unknown', message: 'no' } });
  };
  return h;
}
const client = (h, extra) => tables(Object.assign({ base: 'https://data.example/rdp/v1', origin: 'https://data.example', fetch: h.fetch }, extra));

test('a template is filled, {id} and {kind} encoded as one path segment', () => {
  assert.equal(fillTemplate('{base}/v/{kind}/{id}', { base: BASE, kind: 'trade', id: 'T-1' }), BASE + '/v/trade/T-1');
  for (const [id, enc] of [['A/1', 'A%2F1'], ['a?b#c', 'a%3Fb%23c'], ['x y', 'x%20y'], ["o'rly(1)*!", 'o%27rly%281%29%2A%21'], ['é', '%C3%A9'], [42, '42'], ['%2F', '%252F']]) {
    assert.equal(segment(id), enc);
    assert.equal(fillTemplate('{base}/t/{id}', { base: BASE, id }), BASE + '/t/' + enc);
  }
  assert.equal(fillTemplate('{base}/t/{id}', { base: BASE }), null, 'a missing value');
  assert.equal(fillTemplate('{base}/t/{id}/{other}', { base: BASE, id: 1, other: 2 }), null, 'only {base}, {id} and {kind}');
  assert.equal(fillTemplate('{base}/t/{ id }', { base: BASE, id: 1 }), null);
  assert.equal(fillTemplate('{base}/t/{{id}}', { base: BASE, id: 1 }), null);
});

test('an address is accepted only under the map base', () => {
  assert.ok(underBase(BASE + '/v/trade/1', BASE));
  assert.ok(underBase('https://h.example/app/v/trade/1', 'https://h.example/app'));
  assert.ok(underBase('https://h.example/app', 'https://h.example/app'));
  for (const bad of ['https://evil.example/v/trade/1', 'http://drishti.example/v/trade/1', 'https://drishti.example.evil.example/x', 'javascript:alert(1)', 'ftp://drishti.example/x', 'not a url']) assert.ok(!underBase(bad, BASE), bad);
  assert.ok(!underBase('https://h.example/application/x', 'https://h.example/app'), 'a prefix of the text is not a prefix of the path');
  assert.ok(!underBase('https://h.example/app/../other', 'https://h.example/app'), 'normalised first');
  const map = checkMap(doc({ base: 'https://h.example/app', kinds: { trade: { address: '{base}/v/trade/{id}' } } }));
  assert.equal(addressOf(map, { kind: 'trade', id: '..' }), null, 'an id of .. cannot leave the base');
  assert.equal(addressOf(map, { kind: 'trade', id: '.' }), null);
  assert.equal(addressOf(map, { kind: 'trade', id: 'T1' }), 'https://h.example/app/v/trade/T1');
});

test('a template that does not begin with {base} is not a template of the map', () => {
  const map = checkMap(doc({ kinds: { trade: { address: 'https://elsewhere.example/{id}' }, ok: { address: '{base}/ok/{id}' } } }));
  assert.deepEqual(Object.keys(map.kinds), ['ok']);
  assert.equal(addressOf(map, { kind: 'trade', id: 1 }), null);
});

test('a kind that is not in the map has no address; the map is never guessed from', () => {
  const map = checkMap(doc());
  assert.equal(addressOf(map, { kind: 'trade', id: 'T1' }), BASE + '/v/trade/T1');
  assert.equal(addressOf(map, { kind: 'desk', id: 'D1' }), null);
  assert.equal(addressOf(map, { kind: 'toString', id: 'D1' }), null, 'a name of Object.prototype is not a kind');
  assert.equal(addressOf(map, { kind: 'trade' }), null);
  assert.equal(addressOf(map, { id: 'T1' }), null);
  assert.equal(addressOf(null, { kind: 'trade', id: 'T1' }), null);
  assert.equal(addressOf(map, { kind: 'trade', id: 'T1', from: 'other' }), BASE + '/v/trade/T1', 'from is reserved: ignored today');
});

test('a document that is not a link map is refused', () => {
  for (const bad of [null, {}, doc({ links: 2 }), doc({ version: 3 }), doc({ base: 'https://h/' }), doc({ base: 'ftp://h' }), doc({ base: '/relative' }), doc({ kinds: null })]) assert.equal(checkMap(bad), null);
});

test('the map is read through the data client, with the base document naming it', async () => {
  const h = host(doc());
  const m = new LinkMap({ fetch: h.fetch });
  const got = await loadLinkMap(client(h), m);
  assert.equal(got.version, 'v1');
  assert.deepEqual(m.kinds, ['trade', 'counterparty']);
  assert.deepEqual(m.signIn, { how: 'page' });
  assert.equal(m.href({ kind: 'trade', id: 'T/1' }), BASE + '/v/trade/T%2F1');
  assert.deepEqual(h.requests.map((r) => r.path), ['/rdp/v1', '/rdp/v1/links']);
});

test('the ETag is held and sent back; a 304 keeps the map; a changed map is followed with no code change', async () => {
  const h = host(doc());
  const c = client(h), m = new LinkMap({ fetch: h.fetch });
  await loadLinkMap(c, m);
  assert.equal(h.requests.at(-1).inm, null);
  const again = await loadLinkMap(c, m);
  assert.equal(h.requests.at(-1).inm, '"v1"');
  assert.deepEqual(again, { version: 'v1', changed: false, error: null });
  assert.equal(m.href({ kind: 'trade', id: 'T1' }), BASE + '/v/trade/T1');
  h.map = doc({ version: 'v2', kinds: { trade: { address: '{base}/trades/{id}/open' } } });         // the host moved its page; nothing here changes
  const moved = await loadLinkMap(c, m);
  assert.equal(h.requests.at(-1).inm, '"v1"');
  assert.equal(moved.changed, true);
  assert.equal(moved.version, 'v2');
  assert.equal(m.href({ kind: 'trade', id: 'T1' }), BASE + '/trades/T1/open');
  assert.equal(m.href({ kind: 'counterparty', id: 'C1' }), null, 'a kind the host took out of its map is text');
  h.map = doc({ version: 'v3', base: 'https://moved.example' });
  await loadLinkMap(c, m);
  assert.equal(m.href({ kind: 'trade', id: 'T1' }), 'https://moved.example/v/trade/T1', 'the base moved too');
});

test('no map (no `links` in the base document, a 404, a bad document, a refused address) gives no links and never throws', async () => {
  const h = host(doc());
  h.hasMap = false;
  const m = new LinkMap({ fetch: h.fetch });
  assert.deepEqual(await loadLinkMap(client(h), m), { version: null, changed: false, error: null });
  assert.equal(m.href({ kind: 'trade', id: 'T1' }), null);
  h.hasMap = true;
  h.status = 404;
  const gone = await loadLinkMap(client(h), m);
  assert.match(gone.error, /404/);
  assert.equal(m.href({ kind: 'trade', id: 'T1' }), null);
  h.status = 200;
  h.map = { links: 1 };
  assert.match((await loadLinkMap(client(h), m)).error, /not a link map/);
  const bad = new LinkMap({ fetch: async () => { throw new Error('offline'); } });
  assert.equal((await bad.load('https://data.example/rdp/v1/links')).error, 'offline');
  // the address the base document names must lie on the data origin
  const far = host(doc());
  far.fetch = async (url, init) => (new URL(url).pathname === '/rdp/v1'
    ? { status: 200, headers: { get: () => null }, text: async () => JSON.stringify({ protocol: 'rdp', v: 1, tables: '/t', links: 'https://evil.example/links' }) } : host(doc()).fetch(url, init));
  assert.match((await loadLinkMap(client(far), new LinkMap({ fetch: far.fetch }))).error, /outside the data origins/);
});

test('the data client\'s headers go to the map, and no token enters an address', async () => {
  const seen = [];
  const h = host(doc());
  const m = new LinkMap({ fetch: (u, i) => { seen.push(i.headers); return h.fetch(u, i); }, headers: { Authorization: 'Bearer secret' } });
  await loadLinkMap(client(h), m);
  assert.equal(seen[0].Authorization, 'Bearer secret');
  assert.ok(!String(m.href({ kind: 'trade', id: 'T1' })).includes('secret'));
});

// ---- the JVM reference server, when built: its /links, ETag and 304 through the same resolver
const TARGET = resolve(ROOT, 'java/rachana-data/target');
const built = existsSync(TARGET) && existsSync(resolve(TARGET, 'runtime-classpath.txt')) && readdirSync(TARGET).some((f) => /^rachana-data-.*\.jar$/.test(f));
test('the JVM reference server publishes a map the resolver follows', { skip: !built && 'build java/rachana-data (package) first' }, async () => {
  const jar = readdirSync(TARGET).find((f) => /^rachana-data-.*\.jar$/.test(f) && !/-(sources|tests)\.jar$/.test(f));
  const mp = [resolve(TARGET, jar), readFileSync(resolve(TARGET, 'runtime-classpath.txt'), 'utf8').trim()].join(delimiter);
  const p = spawn('java', ['--add-opens=java.base/java.nio=org.apache.arrow.memory.core', '-p', mp, '-m', 'com.ash.drishtiplatform.rachana.data/com.ash.drishtiplatform.rachana.data.ReferenceServer', '--port', '0'], { stdio: ['ignore', 'pipe', 'inherit'] });
  const base = await new Promise((ok, fail) => { p.stdout.once('data', (b) => { const m = /listening on (\S+)/.exec(String(b)); m ? ok(m[1]) : fail(new Error(String(b))); }); p.once('exit', (c) => fail(new Error(`exit ${c}`))); });
  try {
    const fixture = (links) => fetch(base + '/_test/fixture', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({
      schema: { name: 't', key: ['id'], columns: [{ name: 'id', type: 'string', ref: { kind: 'trade' } }], can: ['page'] }, rows: [{ id: 'T1' }], links }) });
    await fixture({ base: 'https://drishti.example', kinds: { trade: { address: '{base}/v/trade/{id}' } } });
    const origin = new URL(base).origin, m = new LinkMap(), c = tables({ base, origin });
    const first = await loadLinkMap(c, m);
    assert.match(first.version, /^[0-9a-f]{16}$/);
    assert.equal(m.href({ kind: 'trade', id: 'T/1' }), 'https://drishti.example/v/trade/T%2F1');
    const r = await fetch(base + '/links');
    assert.equal(r.headers.get('etag'), '"' + first.version + '"');
    assert.equal(r.headers.get('cache-control'), 'private, max-age=300');
    assert.equal((await fetch(base + '/links', { headers: { 'If-None-Match': r.headers.get('etag') } })).status, 304);
    assert.equal((await loadLinkMap(c, m)).changed, false);
    assert.equal((await c.schema('t')).columns[0].ref.kind, 'trade');
    await fixture({ base: 'https://drishti.example', kinds: { trade: { address: '{base}/trades/{id}' } } });
    const next = await loadLinkMap(tables({ base, origin }), m);
    assert.equal(next.changed, true);
    assert.equal(m.href({ kind: 'trade', id: 'T1' }), 'https://drishti.example/trades/T1');
  } finally { p.kill(); }
});
