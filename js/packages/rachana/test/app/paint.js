// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The browser half of runners/app_browser.py: every ViewModel of views.json painted, one after the other, by the application painter over
// Drishti Elements' <elements-view>, in a wide and a narrow width. Per view: the console errors and warnings raised while it painted, the
// panels drawn, and the layout facts (a panel of no size, a panel wider than its page). window.__result holds the list.
import { AppPage } from '../../src/app_view.js';

const log = [];
for (const k of ['error', 'warn']) { const was = console[k]; console[k] = (...a) => { log.push([k, a.map((x) => (typeof x === 'string' ? x : JSON.stringify(x))).join(' ').slice(0, 400)]); was.apply(console, a); }; }
window.addEventListener('error', (e) => log.push(['error', String(e.message)]));
window.addEventListener('unhandledrejection', (e) => log.push(['error', 'unhandled: ' + String(e.reason && e.reason.message || e.reason)]));

const settle = () => new Promise((r) => setTimeout(r, 120));
const views = await (await fetch(new URLSearchParams(location.search).get('views'))).json();
const stage = document.getElementById('stage'), out = [];
for (const width of [1200, 390]) {
  stage.style.width = width + 'px';
  for (const { from, vm } of views) {
    log.length = 0;
    stage.textContent = '';
    const painter = document.createElement('elements-view');
    stage.appendChild(painter);
    const page = new AppPage({ painter, host: { log: (t) => log.push(['log', t]) } });
    page.entered = true;                                                    // painting only: no on.enter effects
    try { await page.paint(vm); } catch (e) { log.push(['error', 'paint: ' + e.message]); }
    await settle();
    const root = painter.shadowRoot || painter;
    const panels = [...root.querySelectorAll('[data-panel]')];
    const empty = panels.filter((p) => { const r = p.getBoundingClientRect(); return r.width === 0 && r.height === 0 && !p.closest('[hidden]'); }).map((p) => p.getAttribute('data-panel'));
    const edge = stage.getBoundingClientRect().right;                     // the page's own right edge (the stage starts after the body's margin)
    const wide = panels.filter((p) => p.getBoundingClientRect().right > edge + 2).map((p) => p.getAttribute('data-panel'));
    out.push({ from, width, panels: panels.length, flows: root.querySelectorAll('.rv-flow').length, marks: root.querySelectorAll('[data-tone]').length,
      errors: log.filter((l) => l[0] === 'error').map((l) => l[1]), warnings: log.filter((l) => l[0] === 'warn').map((l) => l[1]), empty, wide });
  }
}
window.__result = out;
