# Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
"""Application configuration: config.yaml, overridable by GENUI_APP_<KEY> environment variables (port, host, as_of, seed)."""
from __future__ import annotations

import os
from pathlib import Path

import yaml

ROOT = Path(__file__).resolve().parents[1]
VENDOR = ROOT / "vendor"
_EL = sorted(d.name for d in (VENDOR / "drishti-elements").iterdir() if d.is_dir())
ELEMENTS_VERSION = _EL[-1]       # the one folder vendor/drishti-elements/<version> (refresh.py leaves exactly one)


def load() -> dict:
    cfg = yaml.safe_load((ROOT / "config.yaml").read_text(encoding="utf-8")) or {}
    for k in list(cfg):
        v = os.environ.get("GENUI_APP_" + k.upper())
        if v is not None and not isinstance(cfg[k], dict):
            cfg[k] = type(cfg[k])(v) if not isinstance(cfg[k], str) else v
    comp = cfg.get("compiler") or {}
    cfg["compiler"] = {"server": os.environ.get("GENUI_APP_COMPILER_SERVER", comp.get("server", "v8"))}
    return cfg


CONFIG = load()
