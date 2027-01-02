# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The prompt kit as resources and a prompt, for a host with its own MCP surface (SAJHA itself takes the prompt from its catalogue,
prompts/dashboard.json, and has no hook for a plugin's resources). The files are the generated ones (spec/1/ai in a checkout, promptkit/
in the plugin zip; tools/docs/prompt_kit.py writes them): nothing here is written by hand.

    rachana://spec/1/grammar-card | functions | fix-guide | system | schema | kinds/<kind> | examples/<intent>
"""
from __future__ import annotations

import json
from pathlib import Path
from typing import Dict, List, Optional

_KIT = Path(__file__).resolve().parents[1]                       # tools/sajha
PREFIX = "rachana://spec/1/"
_PAGES = ("grammar-card", "functions", "fix-guide", "system")


def _folder() -> Path:
    packaged = _KIT / "promptkit"
    return packaged if packaged.is_dir() else _KIT.parents[1] / "spec" / "1" / "ai"


def _schema() -> Path:
    packaged = _folder() / "sutra.schema.json"
    return packaged if packaged.is_file() else _folder().parent / "sutra.schema.json"


def _intents() -> Dict[str, List[Path]]:
    out: Dict[str, List[Path]] = {}
    for f in sorted((_folder() / "examples").glob("*.sutra.yaml")):
        intent = f.read_text(encoding="utf-8").split("intent: ", 1)[1].split(".", 1)[0]
        out.setdefault(intent, []).append(f)
    return out


def resources() -> List[dict]:
    """The resources/list entries."""
    names = [(p, "text/markdown") for p in _PAGES] + [("schema", "application/schema+json")]
    names += [(f"kinds/{f.stem}", "text/markdown") for f in sorted((_folder() / "kinds").glob("*.md"))]
    names += [(f"examples/{i}", "application/yaml") for i in sorted(_intents())]
    return [{"uri": PREFIX + n, "name": n, "mimeType": m} for n, m in names]


def read(uri: str) -> Optional[dict]:
    """One resources/read content, or None for an address the kit does not list (no path of the caller's is ever opened)."""
    entry = next((r for r in resources() if r["uri"] == uri), None)
    if entry is None:
        return None
    name = entry["name"]
    if name == "schema":
        text = _schema().read_text(encoding="utf-8")
    elif name.startswith("examples/"):
        text = "---\n".join(f.read_text(encoding="utf-8") for f in _intents()[name.split("/", 1)[1]])
    else:
        text = (_folder() / f"{name}.md").read_text(encoding="utf-8")
    return {"uri": uri, "mimeType": entry["mimeType"], "text": text}


def prompt(question: str) -> dict:
    """The prompts/get answer of the ``dashboard`` prompt."""
    doc = json.loads((_KIT / "prompts" / "dashboard.json").read_text(encoding="utf-8"))
    return {"description": doc["description"], "messages": [
        {"role": "user", "content": {"type": "text", "text": doc["prompt_template"].replace("{question}", question)}}]}
