#!/usr/bin/env python3
# Copyright (c) 2026 Ashutosh Sinha. Proprietary: see LICENSE.
"""The prompt kit (docs/AI_GENUI.md 2): the cards a model is given to write a Sutra, generated from the language's own tables
(spec/1/rachana.lang.json, spec/1/functions.yaml) and the reviewed text in tools/docs/prompt_kit/, so they cannot describe a language the
compiler does not accept. Every snippet is also a conformance case (conformance/1/problem/prompt-kit.yaml), compiled by all three compilers.

    python3 tools/docs/prompt_kit.py            write spec/1/ai/ and the conformance suite
    python3 tools/docs/prompt_kit.py --check    fail when they differ from what would be written
"""
import argparse
import json
import re
import sys
import textwrap
from pathlib import Path

import yaml

ROOT = Path(__file__).resolve().parents[2]
SOURCES = ROOT / "tools" / "docs" / "prompt_kit"
OUT = ROOT / "spec" / "1" / "ai"
SUITE = ROOT / "conformance" / "1" / "problem" / "prompt-kit.yaml"
# every Sutra writer writes the newest level, taken from the language's own tables
LEVEL = str(json.loads((ROOT / "spec" / "1" / "rachana.lang.json").read_text(encoding="utf-8"))["language"])
TODAY = "2027-01-01"                            # the prompt's catalogue dates: when it was first written
COLUMN_KEYS = ["label", "bind", "fmt", "tone", "total", "sub", "link", "bar", "heat", "icon"]      # the ones worth a model's tokens
PROMPT = ROOT / "tools" / "sajha" / "prompts" / "dashboard.json"

USUAL = ["sum", "count", "avg", "min", "max", "median", "first", "last", "sort", "map", "take", "group", "unique", "abs", "round",
         "floor", "ceiling", "if", "coalesce", "is_blank", "concat", "contains", "upper", "lower", "join", "len", "date", "shift_date"]

FIXES = [
    ("RCH-2008", "a key or kind newer than the `rachana:` level", "raise `rachana:` to the level named"),
    ("RCH-2009", "a level the compiler does not read", "write a level it reads; do not lower one without need"),
    ("RCH-2010", "a required key is missing", "add it (`version: 1`, `rows`, `value`...)"),
    ("RCH-2011", "an unknown key", "use the name in `expected`; spell keys as the card does"),
    ("RCH-2012", "a value of the wrong shape", "a list takes `[ {...} ]`, not a single mapping"),
    ("RCH-2020", "an unknown format or function name", "use a name listed in the card"),
    ("RCH-2021", "an unknown panel kind", "use a kind listed in the card"),
    ("RCH-2023", "an option this kind does not take", "read the kind's card"),
    ("RCH-2024", "two panels with one id", "give each panel its own id"),
    ("RCH-2029", "a value outside the allowed set", "use one of `expected`; numbers are not quoted"),
    ("RCH-2030", "a number out of range", "`span` is 1 to 12"),
    ("RCH-2034", "`type` written where `kind` is meant", "write `kind`"),
    ("RCH-2049", "an old spelling", "use the new one named"),
    ("RCH-2071", "a column the table does not have", "copy the column name exactly"),
    ("RCH-2101", "a bad expression", "`==` not `=`, lower-case `and`/`or`/`not`, balanced brackets, quote the expression"),
    ("RCH-2114", "an unknown fragment", "take the name from the search"),
    ("RCH-2141", "a link or action the Sutra may not write", "use a column's `ref`"),
    ("RGK-111", "a table that was not offered", "use only the tables described"),
    ("RGK-112", "a column that was not offered", "use only the columns described"),
]

SYSTEM = """# System block

You build dashboards as Rachana Sutras (YAML). Never write data rows: describe tables by name and columns, and let the host fill them.

1. Read the grammar card; ask for a kind's card or an example when unsure.
2. Write the smallest Sutra that answers the question: a few figures, one chart, one table.
3. Check it. Change only the lines a problem names; apply its `fix` when it has one.
4. After three failed checks, simplify (a plain table) or ask the user.
5. Publish only what passed, and give the user the link.

Do not invent tables, columns, functions or links. Links come only from a column's `ref`.
"""


def examples_of():
    """The reviewed examples, each at the newest level (`{level}` in examples.yaml)."""
    found = yaml.safe_load((SOURCES / "examples.yaml").read_text(encoding="utf-8"))
    return [{**e, "sutra": e["sutra"].replace("{level}", LEVEL)} for e in found]


def load():
    lang = json.loads((ROOT / "spec" / "1" / "rachana.lang.json").read_text(encoding="utf-8"))
    funcs = yaml.safe_load((ROOT / "spec" / "1" / "functions.yaml").read_text(encoding="utf-8"))["core"]
    kinds = yaml.safe_load((SOURCES / "kinds.yaml").read_text(encoding="utf-8"))
    examples = examples_of()
    core = {p["name"]: p for p in lang["panelKinds"] if p["profile"] == "core"}
    if set(core) != set(kinds):
        sys.exit(f"kinds.yaml and the language differ: missing {sorted(set(core) - set(kinds))}, unknown {sorted(set(kinds) - set(core))}")
    return lang, funcs, kinds, examples, core


def grammar_card(lang, funcs, core):
    sig = {f["name"]: f["signature"] for f in funcs}
    unknown = [n for n in USUAL if n not in sig]
    if unknown:
        sys.exit(f"USUAL names functions the language does not have: {unknown}")
    keys = {k: [x["name"] for x in v if x["profile"] == "core"] for k, v in lang["keys"].items()}
    unknown = [k for k in COLUMN_KEYS if k not in keys["column"]]
    if unknown:
        sys.exit(f"COLUMN_KEYS names keys a column does not have: {unknown}")
    names = [f["name"] for f in lang["formats"]]
    return "\n".join([
        f"# Rachana grammar card (level {LEVEL})", "",
        "A Sutra is YAML. Required: `rachana: " + LEVEL + "`, `sutra: a-name`, `version: 1`, `title: { id: \"'Text'\" }`, `panels: [ ... ]`.",
        "Other top-level keys: " + ", ".join(k for k in keys["sutra"] if k not in ("rachana", "sutra", "version", "title", "panels")) + ".",
        "Data: `data: { name: { table: name } }`, then read `$.name`. A panel reads `rows:`; inside a row, `@.column`.", "",
        "Panel keys: id, kind, title, span (1-12), height, show, columns, emits, waits. Column keys: " + ", ".join(COLUMN_KEYS) + ".", "",
        "## Panel kinds (required keys)", "",
        "; ".join(f"{k}({', '.join(core[k]['required'])})" if core[k]["required"] else k for k in sorted(core)), "",
        "## Controls", "", ", ".join(c["name"] for c in lang["controlKinds"]) + ". A control's value is `args.id`.", "",
        "## Expressions", "",
        "`+ - * / %`, `== != < <= > >=`, `and or not`, `in`, `if(c, a, b)`; text `'x'`; templates `\"${...}\"`.",
        "Rows that match: `$.t[?@.col == 'x']`. Largest first: `sort($.t, @.col, true)`. A value of a row: `@.col`.",
        "Often used: " + "; ".join(sig.get(n, n) for n in USUAL if n in sig), "",
        "## Formats and tones", "", "fmt: " + ", ".join(names) + ". tone: " + ", ".join(t["name"] for t in lang["tones"]) + ".", "",
        "## Five rules", "",
        "1. Quote an expression that starts with a quote, `{` or `@`.", "2. `rows` is a list; sort or filter it in the expression.",
        "3. Group bars with `group()`.", "4. Compare with `==`, never `=`.", "5. Copy column names exactly as the table gives them.", ""])


def functions_card(lang, funcs):
    by = {}
    for f in funcs:
        by.setdefault(f["family"], []).append(f["signature"])
    listed = {f["name"] for f in funcs}
    extra = [f["name"] for f in lang["functions"] if f["profile"] == "core" and f["name"] not in listed]
    if extra:
        by["other"] = extra
    lines = [f"# Functions (level {LEVEL})", ""]
    for family, sigs in by.items():
        lines += [f"## {family}", "", "; ".join(sigs), ""]
    return "\n".join(lines)


def kind_card(name, kind, spec):
    options = ", ".join(spec["optional"]) or "none"
    return (f"# kind: {name}\n\n{kind['about']}\n\nRequired: {', '.join(spec['required']) or 'none'}. Options: {options}.\n\n"
            f"```yaml\n- {kind['panel']}\n```\n\nMistake: {kind['mistake']}\n")


def known_codes(lang):
    """The codes that exist: the compiler's (rachana.lang.json) and the GenUI kit's (written in its sources)."""
    kit = "".join(f.read_text(encoding="utf-8") for f in (ROOT / "tools" / "sajha" / "drishti_rachana_genui").rglob("*.py"))
    return {c["code"] for c in lang["codes"] + lang["bundleCodes"]} | set(re.findall(r"\bRGK-\d{3}\b", kit))


def fix_guide(lang):
    unknown = [c for c, _, _ in FIXES if c not in known_codes(lang)]
    if unknown:
        sys.exit(f"FIXES names codes that do not exist: {unknown}")
    lines = ["# Fixing a problem", "",
             "Each problem has `code`, `message`, `range` (line, column), `expected` (valid names, nearest first) and sometimes `fix`:",
             "a ready edit; apply it (from the last to the first) and check again. Change only what is named. The usual repairs, chosen from",
             "how often codes occur in the conformance suite and from common mistakes; revisited with usage data:", "", "| Code | Means | Do |", "|---|---|---|"]
    return "\n".join(lines + [f"| `{c}` | {m} | {d} |" for c, m, d in FIXES]) + "\n"


def example_text(ex):
    columns = "; ".join(f"{t}({', '.join(f'{c}: {k}' for c, k in cols.items())})" for t, cols in ex["tables"].items())
    return f"# intent: {ex['intent']}. Tables: {columns}.\n{ex['sutra']}"


def case(ident, sutra, refused=None):
    # the conformance suite also runs the drishti profile, which wants a match block; a card does not show one
    head = sutra.replace("\nversion: 1\n", "\nversion: 1\nmatch: { kind: case }\n", 1)
    return (f"\n  - id: {ident}\n    kind: problem\n    source: \"the prompt kit\"\n    sutra: |\n"
            + textwrap.indent(head, "      ") + "    expect:\n"
            + (f"      ok: false\n      problems: [ {{ code: {refused} }} ]\n" if refused else "      ok: true\n"))


def suite(kinds, examples):
    body = []
    for name, k in kinds.items():
        key = f", key: {k['key']}" if k.get("key") else ""
        data = ", ".join(f"{t}: {{ table: {t}{key} }}" for t in k.get("data", ["t"]))
        body.append(case(f"kind-{name}", f"rachana: {LEVEL}\nsutra: card-{name}\nversion: 1\ntitle: {{ id: \"'Card'\" }}\n"
                                         f"data: {{ {data} }}\npanels:\n  - {k['panel']}\n", k.get("refused")))
    for ex in examples:
        body.append(case(f"example-{ex['intent']}-{ex['name']}", ex["sutra"]))
    return ("# Copyright (c) 2026 Ashutosh Sinha. Specification licence: ../../../LICENSE-SPEC.md (draft, not yet in force).\n"
            "# Generated by tools/docs/prompt_kit.py: do not edit.\n"
            f"suite: problem/prompt-kit\nsince: \"{LEVEL}\"\nprofile: [core, drishti]\nverified: true\n"
            "description: \"Every panel and example of the prompt kit compiles.\"\ncases:\n" + "".join(body))


def prompt(card):
    """The system block and the grammar card as an MCP prompt, in the catalogue format of SAJHA (config/prompts): `{question}` is the one
    placeholder (SAJHA replaces it by name, so the braces of the card stay)."""
    template = SYSTEM.split("\n", 2)[2] + "\n" + card + "\n## The question\n\n{question}\n"
    return json.dumps({"name": "dashboard", "description": "Build a dashboard as a Rachana Sutra that answers a question.",
                       "prompt_template": template, "arguments": [{"name": "question", "description": "What the user wants to see",
                                                                    "required": True}],
                       "metadata": {"category": "Generative UI", "tags": ["rachana", "genui", "dashboard"], "author": "Ashutosh Sinha",
                                    "version": LEVEL, "created_at": TODAY, "updated_at": TODAY}}, indent=2) + "\n"


def render():
    lang, funcs, kinds, examples, core = load()
    files = {OUT / "grammar-card.md": grammar_card(lang, funcs, core), OUT / "functions.md": functions_card(lang, funcs),
             OUT / "system.md": SYSTEM, OUT / "fix-guide.md": fix_guide(lang), SUITE: suite(kinds, examples)}
    files[PROMPT] = prompt(files[OUT / "grammar-card.md"])
    for name, k in kinds.items():
        files[OUT / "kinds" / f"{name}.md"] = kind_card(name, k, core[name])
    for ex in examples:
        files[OUT / "examples" / f"{ex['intent']}-{ex['name']}.sutra.yaml"] = example_text(ex)
    return files


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--check", action="store_true")
    a = ap.parse_args(argv)
    files = render()
    stale = [p for p in (OUT.rglob("*") if OUT.is_dir() else []) if p.is_file() and p not in files]
    wrong = [p for p, t in files.items() if not p.is_file() or p.read_text(encoding="utf-8") != t]
    if a.check:
        for p in wrong + stale:
            print(f"out of date: {p.relative_to(ROOT)}", file=sys.stderr)
        print("prompt kit: " + ("out of date (run tools/docs/prompt_kit.py)" if wrong or stale else f"current ({len(files)} files)"))
        return 1 if wrong or stale else 0
    for p in stale:
        p.unlink()
    for p, t in files.items():
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_text(t, encoding="utf-8")
    print(f"prompt kit: {len(files)} files")
    return 0


if __name__ == "__main__":
    sys.exit(main())
