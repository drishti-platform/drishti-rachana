// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The worker's end of a view (R4): it holds the Screens (the runtime bundle, the Data Protocol source (Elements' rdpSource, imported from the pack at `elements`) and the plan, decode, bind and diff
// work) so a host page's main thread only paints. It has no DOM and no meaning of its own: every request is one call of screen.js's Screen,
// every answer its result as plain data (structured clone). The page's end is worker_screen.js; view_worker.js wires this to a Worker.
//
// Messages in:  {id, op: 'open', runtime, formats, opts, client, elements} | {id, sid, op: 'load' | 'view' | 'setState' | 'controls' | 'check' | 'fire' | 'setFlows' | 'hear' | 'live' | 'close',
//               stateDelta?, ...}  Messages out: {id, ok: result} | {id, error: {message, code, problems, status, error}} | {push: 'live' | 'error', sid, ...}.
import { Screen, loadRuntime } from './screen.js';
import { RdpTables, elementsData } from './rdp.js';

const fault = (e) => ({ message: e && e.message ? e.message : String(e), code: e && e.code, problems: e && e.problems, status: e && e.status, error: e && e.error });

/** Serves screens over a port: {post(message), listen(handler)}. Returns the function that closes every screen. */
export function serveScreens(port) {
  const screens = new Map();
  let n = 0;
  const run = async (m) => {
    if (m.op === 'open') {
      const rt = await loadRuntime(m.runtime, m.formats, 'core');
      const client = m.client ? new RdpTables(await elementsData(m.elements), m.client) : null;
      const screen = new Screen(rt, Object.assign({}, m.opts, { client }));
      const sid = `s${++n}`;
      screens.set(sid, screen);
      return { sid, tables: screen.tables };
    }
    const screen = screens.get(m.sid);
    if (!screen) throw new Error('no such screen: ' + m.sid);
    if (m.stateDelta !== undefined) screen.stateDelta = m.stateDelta;
    switch (m.op) {
      case 'load': { const plan = await screen.load(); return { plan, historical: screen.historical }; }
      case 'view': return screen.view();
      case 'setState': return screen.setState(m.next);
      case 'controls': return screen.controls(m.next);
      case 'check': return screen.check(m.panel, m.values, m.trigger, m.flows);
      case 'fire': return screen.fire(m.steps, m.given);
      case 'setFlows': return screen.setFlows(m.flows);
      case 'hear': return screen.hear(m.event);
      case 'live':
        screen.live((change) => port.post({ push: 'live', sid: m.sid, change }), (e) => port.post({ push: 'error', sid: m.sid, error: fault(e) }));
        return true;
      case 'close': screen.close(); screens.delete(m.sid); return true;
      default: throw new Error('unknown op: ' + m.op);
    }
  };
  port.listen((m) => {
    if (!m || typeof m.op !== 'string') return;
    Promise.resolve().then(() => run(m)).then((ok) => port.post({ id: m.id, ok: ok === undefined ? null : ok }), (e) => port.post({ id: m.id, error: fault(e) }));
  });
  return () => { for (const s of screens.values()) { try { s.close(); } catch (e) { /* closing anyway */ } } screens.clear(); };
}
