#!/usr/bin/env python3
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Writes the generated block of Icons.java from spec/1/icons.yaml (the one table: Rachana icon name -> Bootstrap Icons id).

    python3 tools/icons/gen_icons.py          write
    python3 tools/icons/gen_icons.py --check  exit 1 when Icons.java is not what the table gives (the unit test runs the same read)
"""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
TABLE = ROOT / "spec" / "1" / "icons.yaml"
JAVA = ROOT / "java" / "rachana-core" / "src" / "main" / "java" / "com" / "ash" / "drishtiplatform" / "rachana" / "model" / "Icons.java"
BEGIN, END = "    // BEGIN GENERATED (tools/icons/gen_icons.py from spec/1/icons.yaml; do not edit)\n", "    // END GENERATED\n"
NAME = re.compile(r"^[a-z][a-z0-9]*(-[a-z0-9]+)*$")


def read_table(path=TABLE):
    """The table as a list of (name, id) in file order; rejects a duplicate or a malformed line."""
    pairs, seen = [], set()
    for n, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        k, _, v = line.partition(":")
        k, v = k.strip(), v.strip()
        if not NAME.match(k) or not NAME.match(v) or k in seen:
            raise SystemExit(f"{path}:{n}: bad or duplicate line {line!r}")
        seen.add(k)
        pairs.append((k, v))
    return pairs


def block(pairs):
    pairs = sorted(pairs)
    def rows(items):
        out, cur = [], "            "
        for i, s in enumerate(items):
            piece = '"' + s + '"' + (", " if i < len(items) - 1 else "")
            if len(cur) + len(piece) > 150:
                out.append(cur.rstrip()); cur = "            "
            cur += piece
        out.append(cur.rstrip())
        return "\n".join(out)
    return (BEGIN
            + "    /** The names, sorted. */\n    public static final List<String> NAMES = List.of(\n" + rows([k for k, _ in pairs]) + ");\n\n"
            + "    /** The Bootstrap Icons id of each name, in the order of {@link #NAMES} (the one table: spec/1/icons.yaml). */\n"
            + "    public static final List<String> IDS = List.of(\n" + rows([v for _, v in pairs]) + ");\n" + END)


def main():
    src = JAVA.read_text(encoding="utf-8")
    a, b = src.index(BEGIN) if BEGIN in src else -1, src.find(END)
    new = block(read_table())
    if a < 0:
        m = re.search(r"    /\*\* The names, sorted\. \*/\n    public static final List<String> NAMES = List\.of\(.*?\);\n", src, re.S)
        out = src[:m.start()] + new + src[m.end():]
    else:
        out = src[:a] + new + src[b + len(END):]
    if "--check" in sys.argv:
        sys.exit(0 if out == src else 1)
    JAVA.write_text(out, encoding="utf-8")


if __name__ == "__main__":
    main()
