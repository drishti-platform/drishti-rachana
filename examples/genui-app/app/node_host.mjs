// Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
// The Rachana compiler (the vendored tools bundle) in a Node process, one JSON request per line on stdin, one answer per line on stdout.
// Used by app/node_engine.py: the same bundle <rachana-view> runs in the browser, here for the server-side check_sutra.
import { createInterface } from 'node:readline';
import { pathToFileURL } from 'node:url';

const bundle = await import(pathToFileURL(process.argv[2]).href);
bundle.init('core', '[]');
const rl = createInterface({ input: process.stdin });
for await (const line of rl) {
  let out;
  try {
    const { fn, request } = JSON.parse(line);
    out = JSON.parse(bundle[fn](JSON.stringify(request)));
  } catch (e) {
    out = { error: String(e && e.message || e) };
  }
  process.stdout.write(JSON.stringify(out) + '\n');
}
