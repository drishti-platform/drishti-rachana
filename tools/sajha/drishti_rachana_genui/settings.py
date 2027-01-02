# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The kit's settings: one place, read from the environment (a deployment sets them beside SAJHA's own), optionally from one JSON
file named by ``RACHANA_GENUI_CONFIG``. Every limit has a default that is safe for a shared server. Nothing here is a secret except
``RACHANA_GENUI_SECRET`` (the key of the check tokens), which is generated per process when not given."""
from __future__ import annotations

import json
import os
import secrets
from dataclasses import dataclass, field, fields
from pathlib import Path
from typing import Optional

KIT = Path(__file__).resolve().parents[1]              # tools/sajha
CHECKOUT_LIBRARIES = KIT.parents[1] / "libraries"      # a drishti-rachana checkout; absent when the folder was copied elsewhere


def _list(v: str) -> list[str]:
    return [x.strip() for x in v.replace(os.pathsep, ",").split(",") if x.strip()]


@dataclass
class Settings:
    """The kit's settings, read from the configuration file and the environment."""
    #: Which backend answers the tools: standalone (the kit's own libraries, checker and board server) or drishti (HTTP to a Drishti server)
    backend: str = "standalone"
    #: The Drishti server (backend drishti), e.g. https://drishti.example:18480. Config-file key: "drishti.url". The user's token is
    #: never a setting: RACHANA_GENUI_DRISHTI_TOKEN, or the host's token provider (backends.drishti.set_token_provider)
    drishti_url: str = ""
    drishti_timeout: int = 30
    #: Where Drishti's Data Protocol base is, as a path on drishti.url (or a full address): describe_links reads {it}/links.
    #: Config-file key: "drishti.protocol". A setting, never a literal in code
    drishti_protocol: str = "/rdp/v1"
    #: Library folders or .rlib files (RACHANA_LIBS, path-separated); default: the checkout's libraries/, else the wheel's search
    libraries: list[str] = field(default_factory=list)
    #: Libraries an agent may use (empty: every library found)
    allowed_libraries: list[str] = field(default_factory=list)
    #: SAJHA tools publish_ui may call, as the caller, to fetch a table's rows (empty: none; set it)
    data_tools: list[str] = field(default_factory=list)
    #: SAJHA streaming tools a board may follow as a live table (RACHANA_GENUI_STREAM_TOOLS; empty: none, the default). Needs SAJHA 8.22.0 or later
    #: with streams switched on; every other kit tool works from SAJHA 8.0.0
    stream_tools: list[str] = field(default_factory=list)
    #: Most stream tables on one board
    max_stream_tables: int = 4
    #: Origins of Data Protocol hosts a board may read from directly (the page's own origin is always allowed)
    data_origins: list[str] = field(default_factory=list)
    #: The board server: address it binds, and the address readers use (default http://<host>:<port>)
    host: str = "127.0.0.1"
    port: int = 8765
    public_url: str = ""
    #: Limits (AI_GENUI 3.2 rule 5 and GENUI_KIT 6)
    max_sutra_bytes: int = 65536
    max_panels: int = 60
    max_tables: int = 12
    max_rows: int = 50000            # rows per table pushed to a board
    max_inline_rows: int = 200       # rows an agent may write itself (labels, targets): never data from a tool (GD4)
    max_attempts: int = 3            # check attempts per caller and Sutra name before stop; also the sends of one streamed panel
    #: Framed streaming (spec/1/STREAMING.md 7): a host may lower these, never raise them past the painter's (200 panels)
    stream_head_chars: int = 32768
    stream_panel_chars: int = 16384
    stream_quiet_seconds: int = 30   # quiet this long: the stream ends with an error and done
    stream_total_seconds: int = 300  # the whole stream
    max_boards: int = 500
    board_ttl_minutes: int = 1440
    search_limit: int = 10
    #: Publishing needs a check by the compiler on V8 (drishti-rachana[v8] and its bundle); off only for development and tests
    require_engine: bool = True
    #: Where audit lines go (JSON lines); empty: the logger only
    audit_file: str = ""
    #: The tool-call log (calls.py): a folder for one JSON line per tool call (tool, start, milliseconds, outcome code, byte counts,
    #: request id; never an argument value, a row, a file body, a prompt or a token). Empty, the default: off, nothing written
    call_log_folder: str = ""
    #: The Kit's reference data sources: the kalpana-data.yaml file of SQL and REST tables (standalone backend only; empty: none).
    #: Config-file key: "data.sources" (docs/KALPANA_FIRST_HOUR.md)
    data_sources: str = ""
    #: Applications (level 1.10 and later; GENUI_GUIDE "Applications"). The layers this deployment offers an agent, lowest first: sutra
    #: (always on), elements (level 1.11 element panels) and code (level 1.12 code panels, only with a sandbox site). Default: sutra only
    layers: list[str] = field(default_factory=lambda: ["sutra"])
    #: The sandbox site code panels run in (standalone backend; the code layer needs it). Empty: the code layer is not offered
    sandbox_origin: str = ""
    #: The caller's permissions when the host registers no provider (card.set_permissions_provider); genui:code lets a page hold a code
    #: panel, genui:drive lets drive_app and test_app run
    permissions: list[str] = field(default_factory=lambda: ["genui:drive"])
    #: Whether this deployment lets an agent generate (off: approved applications still run and can be inspected, driven and tested;
    #: nothing new is previewed, proposed or streamed: RGK-215)
    ai: bool = True
    #: The Elements kind manifests (drishti_kinds.json files) the elements layer offers; empty: none (search_elements finds nothing)
    elements: list[str] = field(default_factory=list)
    #: Elements kinds the site offers (empty: every kind its manifest marks genui: offered)
    elements_offered: list[str] = field(default_factory=list)
    #: Folders of golden applications search_examples serves (default: the checkout's examples/apps when present)
    examples: list[str] = field(default_factory=list)
    #: Drafts and previews the standalone backend keeps per person (previews expire after board_ttl_minutes and make room first)
    max_apps: int = 200
    max_app_pages: int = 12
    max_app_files: int = 64
    max_app_file_bytes: int = 65536
    #: Synthetic rows a driven session gives each table (from the column types and samples; never real rows)
    drive_rows: int = 5
    secret: str = ""

    @staticmethod
    def load(env: Optional[dict] = None) -> "Settings":
        """Reads the settings from the file named by RACHANA_GENUI_CONFIG and the environment."""
        env = os.environ if env is None else env
        s = Settings()
        cfg = env.get("RACHANA_GENUI_CONFIG")
        if cfg:
            for k, v in json.loads(Path(cfg).read_text(encoding="utf-8")).items():
                k = k.replace(".", "_")
                if k in {f.name for f in fields(Settings)}:
                    setattr(s, k, v)
        for f in fields(Settings):
            name = "RACHANA_LIBS" if f.name == "libraries" else "RACHANA_GENUI_" + f.name.upper()
            if name not in env:
                continue
            raw = env[name]
            if f.type in ("list[str]",):
                setattr(s, f.name, _list(raw))
            elif f.type == "int":
                setattr(s, f.name, int(raw))
            elif f.type == "bool":
                setattr(s, f.name, raw.strip().lower() in ("1", "true", "yes", "on"))
            else:
                setattr(s, f.name, raw)
        if s.backend not in ("standalone", "drishti"):
            raise ValueError(f"backend must be standalone or drishti, not {s.backend!r}")
        if s.backend == "drishti" and s.data_sources:
            raise ValueError("data_sources (kalpana-data.yaml) is for the standalone backend: with backend drishti the data comes only "
                             "through Drishti's own connectors and its Data Protocol; remove data_sources or use backend standalone")
        if not s.libraries and CHECKOUT_LIBRARIES.is_dir():
            s.libraries = [str(CHECKOUT_LIBRARIES)]
        if not s.examples and (CHECKOUT_LIBRARIES.parent / "examples" / "apps").is_dir():
            s.examples = [str(CHECKOUT_LIBRARIES.parent / "examples" / "apps")]
        bad = [x for x in s.layers if x not in ("sutra", "elements", "code")]
        if bad:
            raise ValueError(f"layers: unknown layer {bad[0]!r} (the layers are sutra, elements, code)")
        if not s.secret:
            s.secret = secrets.token_hex(32)
        if not s.public_url:
            s.public_url = f"http://{s.host}:{s.port}"
        return s


_current: Optional[Settings] = None


def settings() -> Settings:
    """The settings of this process, loaded once."""
    global _current
    if _current is None:
        _current = Settings.load()
    return _current


def use(s: Settings) -> Settings:
    """Replace the process's settings (tests, an embedding application)."""
    global _current
    _current = s
    return s
