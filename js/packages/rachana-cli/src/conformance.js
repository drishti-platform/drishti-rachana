/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
import { spawnSync } from "node:child_process";
import { existsSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const HERE = dirname(fileURLToPath(import.meta.url));

/** The flags `rachana conformance protocol` hands to the checker, as they are named there. */
const VALUE_FLAGS = ["base", "pending", "only", "skip", "cases", "out"];
const SWITCH_FLAGS = ["reference", "python", "live", "with-live"];

/**
 * rachana conformance protocol ...: the `protocol` cases (conformance/1/protocol, PROTOCOL 15) run against a Data Protocol host by the
 * one checker, tools/conformance/protocol_check.py; this launcher adds nothing. RACHANA_PROTOCOL_CHECK names another copy of the script;
 * PYTHON the interpreter (default: python3; the Arrow cases need pyarrow in it).
 */
export function protocolCommand(flags, env = process.env) {
  const script = env.RACHANA_PROTOCOL_CHECK ?? resolve(HERE, "../../../../tools/conformance/protocol_check.py");
  if (!existsSync(script)) return null;
  const args = [script];
  for (const k of SWITCH_FLAGS) if (flags[k]) args.push("--" + k);
  for (const k of VALUE_FLAGS) if (flags[k] !== undefined) args.push("--" + k, String(flags[k]));
  return [env.PYTHON ?? "python3", args];
}

/** The "conformance protocol" command: checks a Data Protocol host; returns the exit status (2 for usage). */
export async function conformance(pos, flags, io) {
  if (pos[0] !== "protocol") {
    io.err("rachana conformance: the command here is 'protocol' (--base <url>, or --reference, --python, --live for the reference hosts); the runtime cases run with the build (java) or python -m drishti_rachana conformance run");
    return 2;
  }
  if (!flags.base && !SWITCH_FLAGS.slice(0, 3).some((k) => flags[k])) {
    io.err("rachana conformance protocol: give --base <url> (a host with the test adapter of PROTOCOL 15), or --reference, --python or --live to start a reference host");
    return 2;
  }
  const cmd = protocolCommand(flags);
  if (!cmd) {
    io.err("rachana conformance protocol: tools/conformance/protocol_check.py is not next to this CLI: set RACHANA_PROTOCOL_CHECK to its path (the one checker)");
    return 2;
  }
  const r = spawnSync(cmd[0], cmd[1], { stdio: "inherit" });
  if (r.error) { io.err(`rachana conformance protocol: ${r.error.message}`); return 2; }
  return r.status ?? 1;
}
