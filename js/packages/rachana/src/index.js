/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
/**
 * The browser and Node runtime: the compiler built from the Java reference (TeaVM, no hand-written logic: dist/rachana.runtime.js and
 * dist/rachana.tools.js, built by tools/js/build_js.py), the tables of a view over Elements' rdpSource (rdp.js: no wire code of its own), a Sutra bound to its
 * tables (screen.js: the bundle's screen functions) and <rachana-view> (rachana_view.js: import it in a page that loaded Drishti Elements).
 */
export { RdpTables, elementsData, patchOf, liveTables } from './rdp.js';
export { LinkMap, loadLinkMap, addressOf, fillTemplate, underBase, checkMap, segment } from './links.js';
export { StaticHost, installStaticHost, parseCsv } from './static_files_host.js';
export { Screen, loadRuntime } from './screen.js';
export { serveScreens } from './screen_host.js';
export { StreamAssembler, sameView } from './stream.js';
export { WorkerLink, RemoteScreen, workerSupported, startWorker } from './worker_screen.js';
export const STATUS = "bundles built; data client and <rachana-view> (B2, B3), the worker bind (R4)";
