// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
// The evaluation runner's engine: the tools bundle (the compiler built from the Java reference) on Node, spoken to in JSON lines.
// One request per line on standard input, one answer per line on standard output:
//   {"id": 1, "op": "check", "sutra": "...", "file": "x.sutra.yaml", "files": {"rachana_libs/core/...": "..."}}
//   {"id": 2, "op": "view",  "sutra": "...", "files": {...}, "tables": {"sales": {"schema": [...], "rows": [...]}}, "today": "2026-01-15"}
//   {"id": 3, "op": "lint",  "text": "...", "file": "...", "kind": "fragment"}
//   {"id": 4, "op": "schema", "offer": {"fragments": [...], "tables": {...}, "formats": [...]}}   (the answer schema of a constrained model)
//   {"id": 5, "op": "read", "answer": "<the model's answer text>"}   (what the answer says: {ending, words, panels}, or {error})
// Offline: reads the bundle named by argv[2] (default js/packages/rachana/dist/rachana.tools.js) and nothing else.
import { createInterface } from "node:readline";
import { pathToFileURL } from "node:url";
import { resolve } from "node:path";

const bundle = resolve(process.argv[2] || "js/packages/rachana/dist/rachana.tools.js");
const tools = await import(pathToFileURL(bundle).href);
tools.init("core", "[]");
const level = JSON.parse(tools.levels()).default;

function answer(req) {
  switch (req.op) {
    case "check":
      return JSON.parse(tools.check(JSON.stringify({ sutra: req.sutra, file: req.file || "board.sutra.yaml", since: level, files: req.files || {} })));
    case "view":
      return JSON.parse(tools.view(JSON.stringify({ sutra: req.sutra, since: level, files: req.files || {},
        given: { record: {}, tables: req.tables || {}, ...(req.today ? { today: req.today } : {}) } })));
    case "lint":
      return JSON.parse(tools.docLint(JSON.stringify({ text: req.text, file: req.file, kind: req.kind, severity: req.severity })));
    case "schema": {
      const text = tools.answerSchema(JSON.stringify(req.offer || {}));
      const schema = JSON.parse(text);
      return schema.error ? { error: schema.error } : { schema, text };
    }
    case "read":
      return JSON.parse(tools.answerRead(String(req.answer ?? "")));
    case "levels":
      return JSON.parse(tools.levels());
    default:
      return { error: "unknown op " + req.op };
  }
}

const rl = createInterface({ input: process.stdin });
for await (const line of rl) {
  if (!line.trim()) continue;
  let req;
  try {
    req = JSON.parse(line);
    process.stdout.write(JSON.stringify({ id: req.id, ...answer(req) }) + "\n");
  } catch (e) {
    process.stdout.write(JSON.stringify({ id: req && req.id, error: String(e && e.message || e) }) + "\n");
  }
}
