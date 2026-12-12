/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
// Test helper: the eight format families of spec/1/analytic-format resolved the way a host serves them ({types, order, properties}: every $ref followed, the
// allOf members merged in), and a small validator of a panel's `format` against a family and a visual type (type, enum, range, length, pattern, no other keys).
import { readFileSync, readdirSync } from "node:fs";
import { join } from "node:path";

export function formatFamilies(yaml, dir) {
  const files = {};
  for (const f of readdirSync(dir).filter((x) => x.endsWith(".yaml"))) files[f.replace(/\.yaml$/, "")] = yaml.load(readFileSync(join(dir, f), "utf8"));
  const pointer = (file, ref) => {
    const [name, frag] = ref.includes("#") ? ref.split("#") : [ref, ""];
    let node = files[name || file];
    for (const part of frag.split("/").filter(Boolean)) node = node[part];
    return [name || file, node];
  };
  const resolve = (file, node, depth = 0) => {
    if (depth > 12 || node === null || typeof node !== "object") return node;
    if (Array.isArray(node)) return node.map((x) => resolve(file, x, depth + 1));
    const out = {};
    if (node.$ref) { const [f, target] = pointer(file, node.$ref); Object.assign(out, resolve(f, target, depth + 1)); }
    for (const [k, v] of Object.entries(node)) if (k !== "$ref") out[k] = resolve(file, v, depth + 1);
    return out;
  };
  const out = {};
  for (const [name, root] of Object.entries(files)) {
    if (!root["x-types"]) continue;
    const props = {};
    for (const member of root.allOf || []) { const [f, t] = pointer(name, member.$ref); Object.assign(props, resolve(f, t).properties || {}); }
    for (const [k, v] of Object.entries(root.properties || {})) props[k] = resolve(name, v);
    out[name] = { types: root["x-types"], order: root["x-order"], properties: props };
  }
  return out;
}

const typeOk = (t, v) => (t === "integer" ? Number.isInteger(v) : t === "number" ? typeof v === "number" : t === "array" ? Array.isArray(v) : t === "object" ? v !== null && typeof v === "object" && !Array.isArray(v) : typeof v === t);
function check(schema, v, at, problems) {
  if (schema.type && !typeOk(schema.type, v)) { problems.push(`${at}: not ${schema.type}`); return; }
  if (schema.enum && !schema.enum.includes(v)) problems.push(`${at}: not one of ${schema.enum.join(", ")}`);
  if (typeof v === "number") { if (schema.minimum !== undefined && v < schema.minimum) problems.push(`${at}: below ${schema.minimum}`); if (schema.maximum !== undefined && v > schema.maximum) problems.push(`${at}: above ${schema.maximum}`); }
  if (typeof v === "string") { if (schema.maxLength && v.length > schema.maxLength) problems.push(`${at}: too long`); if (schema.pattern && !new RegExp(schema.pattern).test(v)) problems.push(`${at}: pattern`); }
  if (schema.type === "object" && schema.properties) for (const [k, x] of Object.entries(v)) { if (!schema.properties[k]) { if (schema.additionalProperties === false) problems.push(`${at}.${k}: unknown`); } else check(schema.properties[k], x, `${at}.${k}`, problems); }
  if (schema.type === "object" && !schema.properties && schema.additionalProperties && typeof schema.additionalProperties === "object") for (const [k, x] of Object.entries(v)) check(schema.additionalProperties, x, `${at}.${k}`, problems);
  if (schema.type === "array" && schema.items) v.forEach((x, i) => { if (!schema.items.oneOf) check(schema.items, x, `${at}[${i}]`, problems); });
}
/** The problems of a `format` for a visual type of a family (empty: valid). */
export function validAgainst(fam, type, format) {
  const problems = [];
  for (const [k, v] of Object.entries(format)) {
    const prop = fam.properties[k];
    if (!prop) { problems.push(`${k}: not a setting of ${type}`); continue; }
    if (Array.isArray(prop["x-types"]) && prop["x-types"].length && !prop["x-types"].includes(type)) problems.push(`${k}: not used by ${type}`);
    check(prop, v, k, problems);
  }
  return problems;
}
