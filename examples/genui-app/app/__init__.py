# Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
"""GenUI sample application: a FastAPI backend with a mock MCP server and a deterministic mock agent (no real model, no Drishti).
Importing the package puts the vendored Rachana Python package and the GenUI kit (vendor/rachana) on the import path."""
import sys
from pathlib import Path

_VENDOR = Path(__file__).resolve().parents[1] / "vendor" / "rachana"
for _p in (_VENDOR / "kit", _VENDOR / "python"):
    if str(_p) not in sys.path:
        sys.path.insert(0, str(_p))
