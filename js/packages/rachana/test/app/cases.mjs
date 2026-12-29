// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The level 1.10 conformance cases and the application tasks of eval/apps, answered by the tools bundle (the compiler built from the Java
// reference): the ViewModels and AppViews the painter's tests paint. Nothing here computes a view; the bundle does.
import { readFileSync, readdirSync, existsSync } from 'node:fs';
import { join, dirname } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { createRequire } from 'node:module';

export const ROOT = join(dirname(fileURLToPath(import.meta.url)), '..', '..', '..', '..', '..');
const BUNDLE = join(ROOT, 'js', 'packages', 'rachana', 'dist', 'rachana.tools.js');
export const skip = existsSync(BUNDLE) ? false : 'build the tools bundle first (python3 tools/js/build_js.py)';
const yaml = createRequire(import.meta.url)(join(ROOT, 'js', 'vendor', 'js-yaml', '4.1.0', 'js-yaml.min.js'));
const BY_KIND = { sutra: 'view', fire: 'fire', app: 'app', problem: 'check' };

let tools = null;
export async function bundle() {
  if (!tools) {
    tools = await import(pathToFileURL(BUNDLE).href);
    const formats = [join(ROOT, 'spec', '1', 'formats.yaml')];
    const drishti = join(ROOT, 'tools', 'conformance', 'profile', 'drishti-formats.yaml');
    if (existsSync(drishti)) formats.push(drishti);
    tools.init('core,drishti', JSON.stringify(formats.map((f) => readFileSync(f, 'utf8'))));
  }
  return tools;
}

/** The cases of one conformance file, merged as the driver merges them (since, profile and given from the file). */
export function casesOf(rel) {
  const doc = yaml.load(readFileSync(join(ROOT, 'conformance', '1', rel), 'utf8'));
  return doc.cases.map((c) => {
    const m = Object.assign({}, c);
    for (const k of ['since', 'profile']) if (m[k] === undefined && doc[k] !== undefined) m[k] = doc[k];
    const g = Object.assign({}, doc.given || {}, c.given || {});
    if (Object.keys(g).length) m.given = g;
    m.case = doc.suite + '#' + c.id;
    return m;
  });
}

/** A case answered by the bundle: {case, kind, actual}. */
export async function answer(c) {
  const t = await bundle();
  const msg = Object.fromEntries(Object.entries(c).filter(([k]) => !['expect', 'verified', 'source', 'note', 'tags', 'id', 'case'].includes(k)));
  return { case: c.case, kind: c.kind, c, actual: JSON.parse(t[BY_KIND[c.kind]](JSON.stringify(msg))) };
}

/** Every level 1.10 sutra and fire case, answered. */
export async function level110() {
  const files = readdirSync(join(ROOT, 'conformance', '1', 'sutra', 'level-1-10')).filter((f) => f.endsWith('.yaml')).map((f) => 'sutra/level-1-10/' + f);
  files.push('fire/level-1-10.yaml', 'app/level-1-10.yaml');
  const out = [];
  for (const f of files) for (const c of casesOf(f)) out.push(await answer(c));
  return out;
}

/** Every ViewModel the answers hold (a sutra's, a fire's first and each step's), with where it came from. */
export function viewModels(answers) {
  const out = [];
  for (const a of answers) {
    const v = a.actual || {};
    if (v.viewModel) out.push({ from: a.case, vm: v.viewModel });
    (v.steps || []).forEach((s, i) => { if (s.viewModel) out.push({ from: a.case + ' step ' + i, vm: s.viewModel }); });
  }
  return out;
}

const SAMPLE = { text: ['A-1', 'B-2'], number: [120, 61], integer: [3, 7], date: ['2026-01-14', '2026-01-15'], boolean: [true, false] };
/** Invented rows for a task's table (two per table, by column type): the tasks give names and types, never rows. */
export function inventedRows(table) {
  return [0, 1].map((i) => Object.fromEntries((table.columns || []).map((c) => [c.name, (SAMPLE[c.type] || SAMPLE.text)[i]])));
}

/** The 60 application tasks: for each, the AppView (compileApp) and every page's ViewModel over invented rows. */
export async function evalApps() {
  const t = await bundle();
  const E = join(ROOT, 'eval', 'apps');
  const tasks = new Map();
  for (const f of readdirSync(join(E, 'tasks'))) for (const line of readFileSync(join(E, 'tasks', f), 'utf8').split('\n')) if (line.trim()) { const x = JSON.parse(line); tasks.set(x.id, x); }
  const out = [];
  for (const d of readdirSync(join(E, 'expected')).sort()) {
    const task = tasks.get(d), root = join(E, 'expected', d);
    const appFile = readdirSync(root).find((x) => x.endsWith('.app.yaml'));
    const files = {}, pages = [];
    files[appFile] = readFileSync(join(root, appFile), 'utf8');
    for (const p of readdirSync(join(root, 'pages')).sort()) {
      const body = readFileSync(join(root, 'pages', p), 'utf8');
      const n = /^sutra:\s*(\S+)/m.exec(body)[1], v = /^version:\s*(\d+)/m.exec(body)[1];
      files[`${n}.v${v}.sutra.yaml`] = body;
      pages.push({ file: p, body });
    }
    if (task && task.actions && task.actions.length) files['actions.yaml'] = JSON.stringify({ contracts: task.actions });
    const app = JSON.parse(t.app(JSON.stringify({ since: '1.10', profile: 'core', app: files[appFile], file: appFile, files })));
    const tables = Object.fromEntries(((task && task.tables) || []).map((tb) => [tb.name, { rows: inventedRows(tb) }]));
    for (const p of pages) {
      const args = {};
      const am = /^args:\s*\n((?:\s{2,}.+\n)+)/m.exec(p.body) || /^args:\s*\{(.+)\}\s*$/m.exec(p.body);
      if (am) for (const m of am[1].matchAll(/([a-z][a-z0-9_]*):\s*\{\s*type:\s*(\w+)/g)) args[m[1]] = m[2] === 'number' || m[2] === 'integer' ? '1' : m[2] === 'date' ? '2026-01-15' : 'A-1';
      const got = JSON.parse(t.view(JSON.stringify({ since: '1.10', profile: 'core', sutra: p.body, files, given: { today: '2026-01-15', record: {}, tables, args } })));
      out.push({ task: d, page: p.file, app, actual: got });
    }
  }
  return out;
}
