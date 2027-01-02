# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The owner's rule (2026-12-10): every Sutra writer uses the LATEST language level, taken from Rachana (Core's Grammar.DEFAULT_LEVEL, the key
`language` of spec/1/rachana.lang.json), and DEFAULT_LEVEL stays the newest. No writer of this repository holds a level literal, and every
bundled library and example is written at a supported level: 1.2 or later (1.0 and 1.1 are retired) and no newer than the newest released
level, compared part by part (1.10 is newer than 1.9); never a draft level. A library may stay at an older supported level. Comparisons of a level in the compiler
(`atLeast(level, "1.4")`) are not writers and are not read here."""
import json
import re
from pathlib import Path

import yaml

ROOT = Path(__file__).resolve().parents[2]
NEWEST = str(json.loads((ROOT / "spec/1/rachana.lang.json").read_text(encoding="utf-8"))["language"])     # the runtime's newest level (may be a draft)
# The level the libraries and examples are written at: the newest RELEASED level, read from the release marker of CHANGELOG.md (each release
# heading names its language level, "## 1.11.0 (2026-12-30): language level 1.9"). A draft level never forces content forward.
_RELEASED = re.findall(r"^## \d+\.\d+\.\d+ \([0-9-]+\): language level (1\.\d+)$", (ROOT / "CHANGELOG.md").read_text(encoding="utf-8"), re.M)
LATEST = _RELEASED[0] if _RELEASED else NEWEST

# a writer: code that makes the text `rachana: 1.N`, or a string that is a level in a tool that writes Sutras
WRITER_ROOTS = ["tools/sajha", "tools/libraries", "js/packages/rachana-cli/src", "js/packages/rachana-studio/src", "js/packages/rachana/src",
                "python/src/drishti_rachana", "java", "tools/docs"]
SKIP_PARTS = {"test", "tests", "node_modules", "dist", "bundle", "target", "results", "spec", "conformance-cases"}
LITERAL = re.compile(r"""rachana:\s*1\.[2-9]|["']rachana["']\s*[:,]\s*["']?1\.[2-9]""")
LEVEL_CONSTANT = re.compile(r"""\bLEVEL\s*=\s*["']1\.[2-9]""")          # not in Java: Core's own schema tables name their levels
CODE = {".py", ".js", ".mjs", ".java"}


def writers():
    for root in WRITER_ROOTS:
        base = ROOT / root
        for p in (base.rglob("*") if base.exists() else []):
            if p.suffix not in CODE or not p.is_file():
                continue
            parts = set(p.relative_to(ROOT).parts)
            if root == "java":
                if "main" in parts and "src" in parts:             # the main code of the Java modules only
                    yield p
            elif not (parts & SKIP_PARTS):
                yield p


def test_no_sutra_writer_holds_a_level_literal():
    bad = []
    for p in writers():
        if p.name == Path(__file__).name:
            continue
        for n, line in enumerate(p.read_text(encoding="utf-8", errors="replace").splitlines(), 1):
            if line.lstrip().startswith(("*", "//", "#", "/*")):
                continue                                           # a comment is not a writer
            if LITERAL.search(line) or (p.suffix != ".java" and LEVEL_CONSTANT.search(line)):
                bad.append(f"{p.relative_to(ROOT)}:{n}: {line.strip()[:110]}")
    assert not bad, "a Sutra writer names a language level: take the newest from Rachana (Grammar.DEFAULT_LEVEL / spec/1/rachana.lang.json)\n" + "\n".join(bad)


def order(level) -> tuple:
    """A level as numbers, compared part by part ("1.10" after "1.9"); a level that does not read is below every level."""
    try:
        return tuple(int(x) for x in str(level).split("."))
    except ValueError:
        return (-1,)


def supported(level) -> bool:
    """A level a bundled library or example may be written at: 1.2 or later, and no newer than the newest released one (LATEST)."""
    return order("1.2") <= order(level) <= order(LATEST)


def test_levels_compare_part_by_part_and_a_supported_level_is_never_newer_than_the_newest_released():
    assert order("1.10") > order("1.9") and order("1.9") < order("1.12")
    assert supported("1.2") and supported(LATEST)
    assert not supported("1.1") and not supported("1.0") and not supported("x")
    newer = f"{order(LATEST)[0]}.{order(LATEST)[1] + 1}"
    assert not supported(newer), newer


def test_every_bundled_library_is_written_at_a_supported_level():
    wrong = []
    for lib in sorted((ROOT / "libraries").iterdir()):
        for p in sorted(lib.rglob("*.yaml")):
            top = yaml.safe_load(p.read_text(encoding="utf-8")) or {}
            if p.name.endswith(".rachana-lib.yaml"):
                if not supported(top["needs"]["language"]):
                    wrong.append(f"{p.relative_to(ROOT)}: needs.language {top['needs']['language']}")
                for f in top.get("exports", {}).get("fragments", []):
                    if not supported(f.get("needs", {}).get("language", LATEST)):
                        wrong.append(f"{p.relative_to(ROOT)}: fragment {f['name']} needs {f['needs']['language']}")
            elif "rachana" in top and not supported(top["rachana"]):
                wrong.append(f"{p.relative_to(ROOT)}: rachana {top['rachana']}")
    assert not wrong, f"libraries not at a supported level (1.2 to {LATEST}):\n" + "\n".join(wrong[:30])


def test_every_example_sutra_is_written_at_a_supported_level():
    """The Studio and the demos open these Sutras: each at a supported level, never newer than the newest released one."""
    wrong = []
    for p in sorted((ROOT / "examples").rglob("*.sutra.yaml")):
        top = yaml.safe_load(p.read_text(encoding="utf-8")) or {}
        if not supported(top.get("rachana")):
            wrong.append(f"{p.relative_to(ROOT)}: rachana {top.get('rachana')}")
    assert not wrong, f"example Sutras not at a supported level (1.2 to {LATEST}):\n" + "\n".join(wrong)
