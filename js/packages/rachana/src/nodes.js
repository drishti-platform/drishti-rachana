// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The painter makes its DOM nodes through Drishti Elements' ONE node builder (DrishtiNodes of drishti-sandbox, S16-1b; contract 9.2 C8):
// the builder the sandbox frame's renderer uses too, against a closed policy (createElementNS, createTextNode, setAttribute, the CSSOM;
// never markup). The host policy is the render vocabulary widened for the painter's own chrome. A name outside it throws.

/** The one error of a page without the node builder (docs/IN_YOUR_APP.md, Troubleshooting): every page loads drishti-sandbox. */
export const NO_NODES = 'Drishti Elements 5.1 (drishti-sandbox) is not loaded: DrishtiNodes is missing; load drishti_nodes.js of drishti-sandbox before rachana_view.js';

/** True when the page has loaded Drishti Elements' node builder (DrishtiNodes of drishti-sandbox, 5.1 or later). */
export function nodesLoaded() {
  const N = globalThis.DrishtiNodes;
  return !!N && typeof N.host === 'function';
}

/** The host node builder of a document; throws NO_NODES when Drishti Elements' drishti-sandbox (5.1 or later) is not loaded. */
export function nodes(doc) {
  if (!nodesLoaded()) throw Object.assign(new Error(NO_NODES), { code: 'RACHANA_NO_NODES' });
  return globalThis.DrishtiNodes.host(doc);
}

/** One element with its attributes, `text`, `style`, `on` listeners and kids (the builder's props; a text value is written as text). */
export function el(doc, tag, attrs, kids) {
  const a = Object.assign({}, attrs || {});
  if (a.text !== null && a.text !== undefined && a.text !== false) a.text = String(a.text);
  return nodes(doc).build(tag, a, kids);
}

/** Sets (value) or removes (null) one attribute of a node the builder made; throws on a name outside the policy. */
export function attr(doc, node, name, value) {
  const r = nodes(doc).attr(node, name, value);
  if (r !== true) throw new TypeError('the painter\'s node builder: ' + r + ': ' + name);
}

/** A bare element (a custom element of a page, such as elements-view); throws with the builder's reason. */
export function element(doc, tag) {
  const n = nodes(doc).element(tag);
  if (typeof n === 'string') throw new TypeError('the painter\'s node builder: ' + n + ': ' + tag);
  return n;
}
