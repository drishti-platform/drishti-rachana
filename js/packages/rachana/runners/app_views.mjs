// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// Writes the ViewModels runners/app_browser.py paints: every level 1.10 conformance ViewModel and every page of the 60 application tasks,
// as the tools bundle compiles them. Usage: node js/packages/rachana/runners/app_views.mjs <out.json>
import { writeFileSync } from 'node:fs';
import { level110, viewModels, evalApps } from '../test/app/cases.mjs';

const vms = viewModels(await level110());
for (const x of await evalApps()) if (x.actual.viewModel) vms.push({ from: x.task + '/' + x.page, vm: x.actual.viewModel });
writeFileSync(process.argv[2], JSON.stringify(vms));
console.log(JSON.stringify({ views: vms.length }));
