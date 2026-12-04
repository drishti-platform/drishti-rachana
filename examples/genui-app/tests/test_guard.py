# Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
"""The application is standalone: no import from, and no reference to, Drishti server code or Drishti URLs outside vendor/; and the page
loads nothing from outside this folder."""
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SKIP = {"vendor", "__pycache__", ".pytest_cache"}
FORBIDDEN = [
    r"drishti-platform", r"drishti-console", r"drishti_server", r"drishti\.server", r"from drishti\b", r"import drishti\b",
    r"\b(18480|18791|18792|17480)\b", r"drishti\.py", r"drishti\.(com|io|net|org|finance|ai)\b", r"localhost:8080", r"IdeaProjects",
]
SELF = Path(__file__).name


def own_files():
    for p in ROOT.rglob("*"):
        if p.is_file() and not (set(p.relative_to(ROOT).parts) & SKIP) and p.suffix in (".py", ".js", ".mjs", ".html", ".css", ".yaml", ".md", ".txt") and p.name != SELF:
            yield p


def test_no_drishti_server_code_or_url_anywhere_but_vendor():
    bad = []
    for p in own_files():
        text = p.read_text(encoding="utf-8", errors="replace")
        for pat in FORBIDDEN:
            for m in re.finditer(pat, text):
                bad.append(f"{p.relative_to(ROOT)}: {m.group(0)}")
    assert not bad, bad


def test_the_page_loads_nothing_from_outside():
    bad = []
    for p in list((ROOT / "static").glob("*")):
        for m in re.finditer(r"""(?:src|href)\s*=\s*["'](https?:)?//[^"']+|url\(\s*["']?https?://|import\s*\(?\s*["']https?://|fetch\(\s*["']https?://""", p.read_text(encoding="utf-8")):
            bad.append(f"{p.name}: {m.group(0)}")
    assert not bad, bad


def test_no_inline_script_no_eval_in_the_page():
    for p in (ROOT / "static").glob("*.html"):
        t = p.read_text(encoding="utf-8")
        assert not re.search(r"<script(?![^>]*\bsrc=)[^>]*>\s*\S", t), p.name
        assert not re.search(r"\son[a-z]+\s*=", t), p.name
    for p in (ROOT / "static").glob("*.js"):
        assert not re.search(r"\beval\s*\(|new Function\s*\(", p.read_text(encoding="utf-8")), p.name


def test_every_file_has_the_copyright_header():
    missing = []
    for p in own_files():
        if p.suffix in (".py", ".js", ".mjs", ".html", ".css", ".yaml"):
            head = p.read_text(encoding="utf-8", errors="replace")[:400]
            if "Copyright (c) 2026 Ashutosh Sinha" not in head:
                missing.append(str(p.relative_to(ROOT)))
    assert not missing, missing


def test_file_size_cap():
    big = [str(p.relative_to(ROOT)) for p in own_files() if len(p.read_text(encoding="utf-8", errors="replace").splitlines()) > 2500]
    assert not big, big


def test_only_the_allowed_python_dependencies_are_imported():
    allowed = {"fastapi", "uvicorn", "yaml", "jsonschema", "starlette", "pydantic"}
    stdlib = {"__future__", "argparse", "asyncio", "contextlib", "dataclasses", "datetime", "difflib", "functools", "json", "math", "os", "pathlib", "queue", "random",
              "re", "shutil", "subprocess", "sys", "threading", "time", "typing", "uuid"}
    local = {"app", "drishti_rachana", "rachana_genui"}
    seen = set()
    for p in (ROOT / "app").glob("*.py"):
        for m in re.finditer(r"^\s*(?:from|import)\s+([A-Za-z_][\w]*)", p.read_text(encoding="utf-8"), re.M):
            seen.add(m.group(1))
    extra = seen - allowed - stdlib - local - {"py_mini_racer"}
    assert not extra, extra
