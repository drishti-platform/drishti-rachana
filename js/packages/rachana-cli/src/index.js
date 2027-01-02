/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
/**
 * The command line: rachana new / dev / build / lint / preview / studio / lib / serve / conformance protocol. Each command is a function over the compiler bundle
 * (the tools bundle, generated from the Java reference); no language logic is written here. `lib` hands over to the jar,
 * which holds the one library implementation (LibraryTool).
 */
import { lint, findSutras } from "./lint.js";
import { scaffold } from "./scaffold.js";
import { build } from "./build.js";
import { preview } from "./serve.js";
import { lib } from "./lib.js";
import { studio } from "./studio.js";
import { serve } from "./server.js";
import { conformance } from "./conformance.js";

/** What this package does so far, in words. */
export const STATUS = "lint, new, build, painter included, preview, studio, lib, serve, conformance protocol";

const HELP = `rachana <command>
  new <dir> [--template <name>]                 a starter folder: a Sutra, sample data, rachana.yaml
  lint [paths] [--format text|json|sarif] [--strict] [--fixes] [--libs <path>,...]   compile and lint, each Sutra at the level its rachana: key declares; exit 1 on errors (--fixes: also the certain repairs)
  build [--src <dir>] [--out site] [--libs <path>,...]            a static site: Sutras, data, runtime bundle, pages
  preview <file> [--data <dir>] [--port <n>]    one screen in the browser (dev <dir> serves a folder)
  studio [folder] [--libs <path>,...] [--data <dir>] [--port <n>]   Rachana Studio: edit the folder's Sutras with a live preview and a fragment palette
  lib build|sign|keygen|pack|verify|lock|contracts|check-host ...   libraries (needs a JVM: RACHANA_JAR or RACHANA_CLASSPATH)
  serve --config <rachana-server.yaml> [--port <n>] [--jar <file>] [--check]   the standalone server (needs a JVM: --jar or RACHANA_SERVER_JAR)
  conformance protocol --base <url> [--with-live] [--pending a,b] [--only g] [--skip g]   the protocol cases against a Data Protocol host (needs python3; --reference, --python, --live start a reference host)
`;

/** Splits argv into positional arguments and --flags (a flag takes a value unless it is a known switch). */
export function parseArgs(argv, switches = ["strict", "fixes", "help", "test-once", "check", "reference", "python", "live", "with-live"]) {
  const pos = [], flags = {};
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    if (a.startsWith("--")) {
      const k = a.slice(2);
      if (switches.includes(k)) flags[k] = true;
      else if (i + 1 < argv.length) flags[k] = argv[++i];
      else throw new UsageError(`--${k} needs a value`);
    } else pos.push(a);
  }
  return { pos, flags };
}

import { UsageError } from "./errors.js";
export { UsageError };

/** Runs a command line; returns the exit status (0 done, 1 problems, 2 usage). */
export async function main(argv, io = { out: (s) => process.stdout.write(s + "\n"), err: (s) => process.stderr.write(s + "\n") }) {
  const [cmd, ...rest] = argv;
  try {
    if (!cmd || cmd === "help" || cmd === "--help") { io.out(HELP); return cmd ? 0 : 2; }
    if (cmd === "lib") return await lib(rest, io);
    const { pos, flags } = parseArgs(rest);
    switch (cmd) {
      case "new": return await scaffold(pos[0], flags.template, io);
      case "lint": return await lint(pos.length ? pos : ["."], flags, io);
      case "build": return await build(flags.src ?? pos[0] ?? ".", flags.out ?? "site", io, flags);
      case "studio": return await studio(pos[0] ?? ".", flags, io);
      case "serve": return await serve(flags, io);
      case "conformance": return await conformance(pos, flags, io);
      case "preview": case "dev": return await preview(pos[0] ?? ".", flags, io);
      default: io.err(`rachana: unknown command '${cmd}'\n${HELP}`); return 2;
    }
  } catch (e) {
    if (e instanceof UsageError) { io.err(`rachana: ${e.message}`); return 2; }
    throw e;
  }
}

export { findSutras };
