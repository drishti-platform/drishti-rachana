#!/usr/bin/env python3
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Writes the generated block of ToneWords.java from Drishti Elements' token sheet (css/drishti_tokens.css): the tone colours of the default
theme (the first theme block, the one the sheet's `:root` selects). No colour is typed by hand in Rachana.

    python3 tools/tones/gen_tones.py [--elements <drishti-elements folder>]          write
    python3 tools/tones/gen_tones.py [--elements <folder>] --check                    exit 1 when ToneWords.java is not what the sheet gives

The Elements folder defaults to ../drishti-elements beside this repository (the platform folder's layout)."""
import argparse
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / "java" / "rachana-core" / "src" / "main" / "java" / "com" / "ash" / "drishtiplatform" / "rachana" / "format" / "ToneWords.java"
BEGIN = "    // BEGIN GENERATED (tools/tones/gen_tones.py from Drishti Elements css/drishti_tokens.css, the default theme; do not edit)\n"
END = "    // END GENERATED\n"
TONES = ["pos", "neg", "ok", "warn", "bad", "accent", "muted"]   # link is the colour of pos in every theme: one word for one colour


def palette(sheet: Path) -> dict:
    text = sheet.read_text(encoding="utf-8")
    m = re.search(r"@theme\s+(\S+)[^\n]*\n:root,[^{]*\{(.*?)\n\}", text, re.S)
    if not m:
        raise SystemExit(f"{sheet}: no default theme block (':root,' after an @theme line)")
    out = {}
    for t in TONES:
        h = re.search(rf"--d-{t}:\s*(#[0-9a-fA-F]{{6}})\s*;", m.group(2))
        if not h:
            raise SystemExit(f"{sheet}: theme '{m.group(1)}' has no --d-{t}: #rrggbb")
        out[t] = h.group(1).lower()
    return out


def block(pal: dict) -> str:
    rows = ",\n".join(f'            "{t}", "{h}"' for t, h in pal.items())
    return BEGIN + "    /** The default theme's tone colours, tone word then {@code #rrggbb}, pairs in order. */\n    static final String[] PALETTE = {\n" + rows + "\n    };\n" + END


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--elements", type=Path, default=ROOT.parent / "drishti-elements")
    ap.add_argument("--check", action="store_true")
    a = ap.parse_args()
    new = block(palette(a.elements / "css" / "drishti_tokens.css"))
    src = JAVA.read_text(encoding="utf-8")
    b, e = src.index(BEGIN), src.index(END) + len(END)
    out = src[:b] + new + src[e:]
    if a.check:
        if out != src:
            print("ToneWords.java is stale: run tools/tones/gen_tones.py", file=sys.stderr)
            return 1
        return 0
    JAVA.write_text(out, encoding="utf-8")
    return 0


if __name__ == "__main__":
    sys.exit(main())
