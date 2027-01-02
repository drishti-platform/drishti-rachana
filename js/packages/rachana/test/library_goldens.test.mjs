// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// The JavaScript runtime (the bundle every host but the JVM runs, Python included) draws every example of the bundled `ops` and `ai`
// libraries exactly as the JVM recorded it in `libraries/<name>/goldens/`, so a fragment means the same in every runtime.
// Run: node --test js/packages/rachana/test/library_goldens.test.mjs
import test from "node:test";
import assert from "node:assert/strict";
import { existsSync, readFileSync, readdirSync, statSync } from "node:fs";
import { join, dirname, relative } from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const root = join(here, "..", "..", "..", "..");
const built = join(root, "js", "packages", "rachana", "dist", "rachana.tools.js");
const committed = join(root, "python", "src", "drishti_rachana", "bundle", "rachana.tools.js");
const bundle = existsSync(built) ? built : committed;

/** Every file under a library as `rachana_libs/<name>/<path>` to text: how a host hands a library to the runtime. */
function libraryFiles(name) {
  const base = join(root, "libraries", name), files = {};
  const walk = (dir) => {
    for (const entry of readdirSync(dir)) {
      const at = join(dir, entry);
      if (statSync(at).isDirectory()) walk(at);
      else files[`rachana_libs/${name}/${relative(base, at).split("\\").join("/")}`] = readFileSync(at, "utf8");
    }
  };
  walk(base);
  return files;
}

const tools = await import(pathToFileURL(bundle));
tools.init("core", JSON.stringify([readFileSync(join(root, "spec", "1", "formats.yaml"), "utf8")]));
const since = JSON.parse(tools.levels()).default;

for (const name of ["ops", "ai"]) {
  const files = libraryFiles(name);
  for (const file of readdirSync(join(root, "libraries", name, "examples")).filter((f) => f.endsWith(".sutra.yaml"))) {
    const example = file.replace(".sutra.yaml", "");
    test(`${name}/${example} reads as its golden`, () => {
      const sutra = readFileSync(join(root, "libraries", name, "examples", file), "utf8");
      const out = JSON.parse(tools.view(JSON.stringify({ sutra, since, files, given: { record: {} } })));
      assert.ok(out.viewModel, JSON.stringify(out).slice(0, 600));
      const golden = JSON.parse(readFileSync(join(root, "libraries", name, "goldens", `${example}.viewmodel.json`), "utf8"));
      assert.deepEqual(out.viewModel, golden);
    });
  }
}
