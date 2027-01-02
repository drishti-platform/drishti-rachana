# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Every public module, class, function and method of the Python packages has a docstring. Public: no leading underscore."""
import ast
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[2]
PACKAGES = ["python/src/drishti_rachana"]


def bare(file: Path) -> list[str]:
    tree = ast.parse(file.read_text(encoding="utf-8"))
    out = ["(module)"] if tree.body and not ast.get_docstring(tree) else []

    def walk(body, prefix):
        for n in body:
            if isinstance(n, (ast.FunctionDef, ast.AsyncFunctionDef, ast.ClassDef)) and not n.name.startswith("_"):
                if not ast.get_docstring(n):
                    out.append(prefix + n.name)
                if isinstance(n, ast.ClassDef):
                    walk(n.body, n.name + ".")

    walk(tree.body, "")
    return out


@pytest.mark.parametrize("package", PACKAGES)
def test_every_public_name_has_a_docstring(package):
    files = [f for f in sorted((ROOT / package).rglob("*.py")) if "bundle" not in f.parts and (not f.name.startswith("_") or f.name == "__init__.py")]
    assert files
    assert [f"{f.relative_to(ROOT).as_posix()}: {name}" for f in files for name in bare(f)] == []
