// Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
// The standalone board page (/b/<id>): the same <rachana-view> as the main page, nothing else.
import { mountBoard } from '/static/board.js';

const id = decodeURIComponent(location.pathname.split('/').filter(Boolean)[1] || '');
const $ = (x) => document.getElementById(x);
mountBoard($('view'), id, {
  board: (b) => { document.title = b.title || 'Board'; $('title').textContent = b.title || 'Board'; $('meta').textContent = `version ${b.version} · ${b.updated}`; $('problem').hidden = true; },
  state: (s) => { $('state').dataset.state = s; $('state').textContent = s; },
  error: (m) => { $('problem').textContent = m; $('problem').hidden = false; },
});
