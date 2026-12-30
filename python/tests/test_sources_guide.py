# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""docs/KALPANA_FIRST_HOUR.md runs as a test: from a fresh copy of examples/kalpana-data, every ```console command is run and its output
compared with the page, every `<!-- browser: GET <path> as <user> -->` block is fetched from the guide's host over loopback, and every
`<!-- file: <name> -->` block equals the shipped file. Ports are moved to free ones; epochs, cursors and milliseconds are compared by shape.

    KALPANA_GUIDE_RECORD=1 python -m pytest -q python/tests/test_sources_guide.py     # writes the real outputs into the page
"""
import base64
import json
import os
import re
import shlex
import shutil
import socket
import subprocess
import sys
import urllib.request
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[2]
GUIDE = ROOT / "docs" / "KALPANA_FIRST_HOUR.md"
EXAMPLE = ROOT / "examples" / "kalpana-data"
PORTS = ("19610", "19611")
PASSWORDS = {"ana": "ana-demo", "ben": "ben-demo"}
RECORD = os.environ.get("KALPANA_GUIDE_RECORD") == "1"
pytest.importorskip("yaml")


def blocks(lines):
    """[(kind, meta, start, end)]: the lines between a fence's opening (start) and closing (end) line."""
    out, i, pending = [], 0, None
    while i < len(lines):
        m = re.match(r"<!-- (browser|file): (.+?) -->", lines[i])
        if m:
            pending = (m.group(1), m.group(2))
        elif lines[i].startswith("```"):
            lang = lines[i][3:].strip()
            j = i + 1
            while not lines[j].startswith("```"):
                j += 1
            if lang == "console":
                out.append(("console", None, i, j))
            elif pending and lang in ("json", "yaml"):
                out.append((pending[0], pending[1], i, j))
            pending = None
            i = j
        i += 1
    return out


def norm(text):
    text = re.sub(r'"epoch": "[0-9a-f]+"', '"epoch": "E"', text)
    text = re.sub(r'"next": "\d+:\d+"', '"next": "N"', text)
    text = re.sub(r'"at": "[0-9T:Z-]+"', '"at": "T"', text)
    return re.sub(r'"ms": \d+', '"ms": 0', text)


def fmt(doc):
    """JSON with one line per field, per row and per column (still JSON)."""
    def inner(v):
        return json.dumps(v, ensure_ascii=False)
    lines = []
    for k, v in doc.items():
        if isinstance(v, list) and v and all(isinstance(x, (list, dict)) for x in v):
            lines.append(f'  "{k}": [\n' + ",\n".join("    " + inner(x) for x in v) + "\n  ]")
        else:
            lines.append(f"  {inner(k)}: {inner(v)}")
    return "{\n" + ",\n".join(lines) + "\n}"


def free_port():
    s = socket.socket()
    s.bind(("127.0.0.1", 0))
    p = s.getsockname()[1]
    s.close()
    return str(p)


def test_the_first_hour_guide_runs_end_to_end(tmp_path):
    work = tmp_path / "kalpana-data"
    shutil.copytree(EXAMPLE, work, ignore=shutil.ignore_patterns("ledger.db", "kalpana-audit.jsonl", "__pycache__"))
    ports = {PORTS[0]: free_port(), PORTS[1]: free_port()}

    def to_test(s):
        for a, b in ports.items():
            s = s.replace(a, b)
        return s

    def to_page(s):
        for a, b in ports.items():
            s = s.replace(b, a)
        return s
    yml = work / "kalpana-data.yaml"
    yml.write_text(to_test(yml.read_text(encoding="utf-8")), encoding="utf-8")
    env = {**os.environ, "PYTHONPATH": str(ROOT / "python" / "src"), "PYTHONIOENCODING": "utf-8"}
    lines = GUIDE.read_text(encoding="utf-8").splitlines()
    edits, problems, background = {}, [], []
    try:
        for kind, meta, start, end in blocks(lines):
            body = lines[start + 1:end]
            if kind == "file":
                want = (EXAMPLE / meta).read_text(encoding="utf-8").rstrip("\n").splitlines()
                if body != want:
                    problems.append(f"{meta}: the page does not show the shipped file")
                    edits[(start, end)] = want
                continue
            if kind == "browser":
                m = re.match(r"GET (\S+) as (\w+)$", meta)
                path, who = m.group(1), m.group(2)
                req = urllib.request.Request(f"http://127.0.0.1:{ports[PORTS[0]]}{path}", headers={
                    "Authorization": "Basic " + base64.b64encode(f"{who}:{PASSWORDS[who]}".encode()).decode()})
                with urllib.request.urlopen(req, timeout=10) as r:
                    got = fmt(json.loads(r.read()))
                got = to_page(got).splitlines()
                if not body or json.loads(norm("\n".join(body))) != json.loads(norm("\n".join(got))):
                    problems.append(f"browser {meta}: the page differs from the host's answer")
                edits[(start, end)] = got
                continue
            new, i = [], 0
            while i < len(body):
                cmd = body[i]
                assert cmd.startswith("$ "), f"line {start + 2 + i}: a console block starts with '$ '"
                j = i + 1
                while j < len(body) and not body[j].startswith("$ "):
                    j += 1
                expected = body[i + 1:j]
                argv = shlex.split(to_test(cmd[2:].rstrip(" &")))
                if argv[0] == "python":
                    argv[0] = sys.executable
                if cmd.rstrip().endswith("&"):
                    p = subprocess.Popen(argv, cwd=work, env=env, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
                    background.append(p)
                    got = [to_page(p.stdout.readline().rstrip("\n"))]
                else:
                    r = subprocess.run(argv, cwd=work, env=env, capture_output=True, text=True, timeout=120)
                    got = [to_page(x.rstrip()) for x in (r.stdout + r.stderr).rstrip("\n").splitlines()]
                if [norm(x) for x in expected] != [norm(x) for x in got]:
                    problems.append(f"{cmd}: the output differs from the page")
                new += [cmd] + got
                i = j
            edits[(start, end)] = new
    finally:
        for p in background:
            p.terminate()
            p.wait(timeout=10)
    if RECORD:
        out = list(lines)
        for (start, end), new in sorted(edits.items(), reverse=True):
            out[start + 1:end] = new
        GUIDE.write_text("\n".join(out) + "\n", encoding="utf-8")
        return
    assert not problems, "\n".join(problems) + "\n(re-record with KALPANA_GUIDE_RECORD=1 after checking the change is right)"


def test_the_guide_yaml_parses_and_loads():
    import yaml
    from drishti_rachana.sources.contract import parse
    text = GUIDE.read_text(encoding="utf-8")
    for block in re.findall(r"```yaml\n(.*?)```", text, re.S):
        if block.strip():
            yaml.safe_load(block)
    decl = parse(EXAMPLE / "kalpana-data.yaml")
    assert set(decl.tables) == {"positions", "quotes"} and set(decl.sources) == {"ledger", "pricing"}
