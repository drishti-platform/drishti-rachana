# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The real compiler on V8 for the kit's tests, through Node (V8 too) when mini-racer is not installed: the built tools bundle, the same
calls as :class:`drishti_rachana.engine.Rachana` (``_call``, ``levels``), one Node process per call. ``available()`` is false without Node
or the bundle; the tests that need it skip then."""
from __future__ import annotations

import json
import shutil
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parents[4]
BUNDLE = ROOT / "python" / "src" / "drishti_rachana" / "bundle" / "rachana.tools.js"
_RUNNER = """
const m = await import(process.argv[1]);
let req = '';
for await (const c of process.stdin) req += c;
const {fn, profiles, body} = JSON.parse(req);
m.init(profiles, '[]');
const out = fn === 'levels' ? m.levels() : m[fn](JSON.stringify(body));
process.stdout.write(typeof out === 'string' ? out : JSON.stringify(out));
"""


def available() -> bool:
    return shutil.which("node") is not None and BUNDLE.is_file()


class NodeEngine:
    def __init__(self, profiles: str = "core"):
        self.profiles = profiles

    def _run(self, fn: str, body):
        p = subprocess.run(["node", "--input-type=module", "-e", _RUNNER, BUNDLE.as_uri()], input=json.dumps({"fn": fn, "profiles": self.profiles,
                           "body": body}), capture_output=True, text=True, timeout=120, check=False)
        if p.returncode != 0:
            raise RuntimeError(p.stderr.strip().splitlines()[-1] if p.stderr.strip() else f"node exited {p.returncode}")
        return json.loads(p.stdout)

    def _call(self, fn: str, request: dict) -> dict:
        return self._run(fn, request)

    def levels(self) -> dict:
        return self._run("levels", None)
