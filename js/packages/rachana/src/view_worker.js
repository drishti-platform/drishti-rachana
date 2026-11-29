// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The Web Worker of <rachana-view worker> (R4): a module worker (new Worker(url, {type: 'module'})) that serves screens (screen_host.js).
// In a browser the port is the worker's own scope; in Node (the conformance tests) it is worker_threads' parentPort.
import { serveScreens } from './screen_host.js';

if (typeof self !== 'undefined' && typeof self.postMessage === 'function' && typeof WorkerGlobalScope !== 'undefined') {
  serveScreens({ post: (m) => self.postMessage(m), listen: (fn) => { self.onmessage = (e) => fn(e.data); } });
} else {
  const { parentPort } = await import('node:worker_threads');
  serveScreens({ post: (m) => parentPort.postMessage(m), listen: (fn) => parentPort.on('message', fn) });
}
