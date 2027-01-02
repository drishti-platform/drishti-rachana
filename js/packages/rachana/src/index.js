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
export { APP_EFFECTS, adaptEffects, tailOf, EffectRunner, confirmationWords, copyText, payloadFits, compareLevels, levelOf } from './app_effects.js';
export { navModel, goTarget, sameArgs, AppState, AppEvents } from './app_shell.js';
export { flowView, flowKind, fieldText } from './app_flow.js';
export { ChangeRequests, editOf } from './app_edit.js';
export { markScenarios, previewDataset, runtimeEvaluate, WhatIfClock, scenarioPanels } from './app_whatif.js';
export { AppPage, isAppView, forPanelPainter, PAINTER_CONTRACT, PAGE_ROUTE, registerKinds } from './app_view.js';
export { elementKind, elementKinds, elementOptions, pinProblem, bindWrites, plainData } from './app_elements.js';
export { codeKind, PageStore } from './app_code.js';
export { progressKind, progressOf, jobOf, runRows, PROGRESS_KIND } from './app_progress.js';
export { uploadOf, uploadValue, mountUpload } from './app_upload.js';
export { NoticeEar, listensTo, noticeOf, hearsNotices, bindEvent } from './app_notice.js';
export { rowsOf, rowsValue, mountRows } from './app_rows.js';
export { bulkOf, mountBulkBar, barProblems, eachOf, eachRecords, eachGate } from './app_bulk.js';
export { dragOf, rowKeyOf, moveEvent, dropEvent, fillEvent, Moves, moveTargets, paintMoveMenu } from './app_drag.js';
export { appFormKind, needsAppForm, APP_FORM_KIND } from './app_form.js';
/** What this package does so far, in words. */
export const STATUS = "bundles built; data client and <rachana-view> (B2, B3), the worker bind (R4), applications (contract 1.10), element and code panels (contracts 1.11, 1.12), complete applications (contract 1.13: progress, upload, notices, bulk, rows, moves)";
