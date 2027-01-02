# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Every public module, class, function and method of the Python packages and of the GenUI kit has a docstring, and every JavaScript
export a comment. Public: no leading
underscore. Two things are said once and not repeated: a kit tool's module docstring covers its one class and run(), and a backend method is
described where it is declared (the Backend protocol, else the standalone mixins), not again on each implementation."""
import ast
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
PACKAGES = ["python/src/drishti_rachana", "tools/sajha/drishti_rachana_genui"]
TOOLS = "tools/sajha/tools"
DEFS = (ast.FunctionDef, ast.AsyncFunctionDef, ast.ClassDef)
DECLARERS = {"Backend": [], "StandaloneApps": ["Backend"], "StandaloneBuild": ["Backend"]}     # class -> what may cover its methods


def _declared() -> dict[str, set[str]]:
    """The documented methods of the classes that declare the backend's operations."""
    out = {name: set() for name in DECLARERS}
    for f in (ROOT / PACKAGES[1] / "backends").glob("*.py"):
        for c in ast.parse(f.read_text(encoding="utf-8")).body:
            if isinstance(c, ast.ClassDef) and c.name in out:
                out[c.name] |= {n.name for n in c.body if isinstance(n, DEFS) and ast.get_docstring(n)}
    return out


def bare(file: Path) -> list[tuple[str, ast.AST | None]]:
    """The public names of a file that lack a docstring, each with its node (None for the module)."""
    tree = ast.parse(file.read_text(encoding="utf-8"))
    rel = file.relative_to(ROOT).as_posix()
    tool, backend = rel.startswith(TOOLS + "/"), "/backends/" in rel
    declared = _declared() if backend else {}
    out = [("(module)", None)] if tree.body and not ast.get_docstring(tree) else []

    def walk(body, prefix, cls):
        for n in body:
            if not isinstance(n, DEFS) or n.name.startswith("_"):
                continue
            covered = tool and (n.name.endswith("Tool") if isinstance(n, ast.ClassDef) else n.name == "run")
            covered = covered or backend and cls is not None and any(
                n.name in names for owner, names in declared.items() if owner != cls and owner in DECLARERS.get(cls, DECLARERS))
            if not ast.get_docstring(n) and not covered:
                out.append((prefix + n.name, n))
            if isinstance(n, ast.ClassDef):
                walk(n.body, n.name + ".", n.name)

    walk(tree.body, "", None)
    return out


def files(folder: str) -> list[Path]:
    return [f for f in sorted((ROOT / folder).rglob("*.py")) if "bundle" not in f.parts and (not f.name.startswith("_") or f.name == "__init__.py")]


def test_every_public_name_has_a_docstring():
    found = [f for folder in [*PACKAGES, TOOLS] for f in files(folder)]
    assert len(found) > 50
    assert [f"{f.relative_to(ROOT).as_posix()}: {name}" for f in found for name, _ in bare(f)] == []


def test_every_javascript_export_has_a_comment():
    declaration = re.compile(r"export (default )?(async )?(function\*? ?|const |let |var |class )\w")
    sources = [f for package in sorted((ROOT / "js/packages").iterdir()) for folder in ("src", "server")
               for f in sorted((package / folder).rglob("*.js"))]
    assert len(sources) > 10
    bare_exports = []
    for f in sources:
        lines = f.read_text(encoding="utf-8").split("\n")
        for i, line in enumerate(lines):
            if declaration.match(line):
                above = next((x.strip() for x in reversed(lines[:i]) if x.strip()), "")
                if not (above.endswith("*/") or above.startswith("//")):
                    bare_exports.append(f"{f.relative_to(ROOT).as_posix()}:{i + 1}: {line[:80]}")
    assert bare_exports == []
