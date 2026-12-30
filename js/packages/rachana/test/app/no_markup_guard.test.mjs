// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The painter makes every DOM node through Drishti Elements' one node builder (src/nodes.js, S16-1b): no source file of the package,
// in any folder under src/, creates an element itself, writes markup, parses markup or sets a raw attribute.
// The sink list is Drishti Elements' own (tests/test_elements_trusted_types.py and the drishti-sandbox source rule, contract 7.2:
// innerHTML, outerHTML, insertAdjacentHTML, document.write, new Function, eval, setAttributeNS, DOMParser, createContextualFragment)
// widened with srcdoc, setHTMLUnsafe, parseHTMLUnsafe, createHTMLDocument, a raw setAttribute( and element creation.
import test from 'node:test';
import assert from 'node:assert/strict';
import { readdirSync, readFileSync, statSync } from 'node:fs';
import { dirname, join, relative, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const src = resolve(dirname(fileURLToPath(import.meta.url)), '../../src');

const SINKS = ['createElement(', 'createElementNS(', 'innerHTML', 'outerHTML', 'insertAdjacentHTML', 'document.write', 'DOMParser',
  'createContextualFragment', 'setHTMLUnsafe', 'parseHTMLUnsafe', 'createHTMLDocument', 'srcdoc', 'setAttribute(', 'setAttributeNS',
  'eval(', 'Function('];

// one line allowed per entry, only with its reason: '<file relative to src>:<sink>' -> why it is safe. Empty: no source line needs one.
const ALLOWED = new Map();

function files(dir) {
  const out = [];
  for (const n of readdirSync(dir)) {
    const p = join(dir, n);
    if (statSync(p).isDirectory()) out.push(...files(p));
    else if (/\.(m?js)$/.test(n)) out.push(p);
  }
  return out;
}

// code only: block and line comments go, so a comment that names a sink is not a hit (a URL's // inside a string is not code either way)
const code = (s) => s.replace(/\/\*[\s\S]*?\*\//g, '').replace(/(^|[^:'"\\])\/\/.*$/gm, '$1');

test('no source file creates an element, writes or parses markup, or sets a raw attribute but through the node builder', () => {
  const all = files(src), bad = [];
  assert.ok(all.length > 10, 'the guard reads the package sources (' + all.length + ' files)');
  for (const f of all) {
    const s = code(readFileSync(f, 'utf8')), name = relative(src, f).split('\\').join('/');
    for (const word of SINKS) if (s.includes(word) && !ALLOWED.has(name + ':' + word)) bad.push(name + ': ' + word);
  }
  assert.deepEqual(bad, []);
});

test('the guard sees what it is meant to see', () => {
  for (const s of ['x.innerHTML = t', 'document.write(b)', 'n.setAttribute(\'on\' + k, v)', 'new DOMParser()', 'f.srcdoc = h',
    'r.createContextualFragment(h)', 'e.setHTMLUnsafe(h)', 'new Function(t)']) {
    assert.ok(SINKS.some((w) => code(s).includes(w)), s);
  }
  assert.equal(SINKS.some((w) => code('// innerHTML is never used\nconst a = 1; /* srcdoc */').includes(w)), false);
});
