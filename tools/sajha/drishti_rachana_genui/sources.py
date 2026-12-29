# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The Kit's loader of reference data sources (``kalpana-data.yaml``, setting ``data_sources``): one file declares SQL and REST tables;
the Kit serves them through the application's Data Protocol host (drishti_rachana.sources) and describes them to the model from the same
file, through the existing ``register_table`` (names, types, units, words, key, limits: never rows).

    from drishti_rachana_genui import sources
    sources.install(my_data_host, "https://app.example.com/rdp/data")     # the app's DataHost and the address readers reach it at

Standalone backend only: with ``backend: drishti`` data comes through Drishti's own connectors, and a sources file is refused at start
(settings.Settings.load). Every read is one line of the Kit's audit (``rachana.genui.read``), never a cell value."""
from __future__ import annotations

import threading
from typing import Any, Optional
from urllib.parse import urlparse

from . import audit
from .settings import settings

_lock = threading.Lock()
_installed: Optional[Any] = None          # the drishti_rachana.sources.Sources in use
HOST: Optional[Any] = None                # the Kit's own DataHost when the application gave none (ensure)


def _audit(line: dict) -> None:
    fields = {k: v for k, v in line.items() if k not in ("kind", "at")}       # the audit event carries its own time
    audit.event("read", **fields)


def install(host: Any = None, base: str = "", path: str = "") -> Any:
    """Loads the file (``path``, else the setting ``data_sources``), adds its tables that are on to ``host`` (a DataHost; default the
    Kit's own, :data:`HOST`) and registers each for describe_data with the source ``{protocol: base, table}``. Returns the Sources
    (``.off`` names each table that is off, with the reason). Calling it again replaces the earlier tables."""
    global _installed, HOST
    from drishti_rachana import sources as core
    from drishti_rachana.server import DataHost
    from .backends import standalone

    s = settings()
    path = path or s.data_sources
    if not path:
        raise ValueError("no sources file: set data_sources (RACHANA_GENUI_DATA_SOURCES) or pass path")
    if s.backend != "standalone":
        raise ValueError("data_sources is for the standalone backend: with backend drishti the data comes through Drishti's own connectors")
    found = core.load(path, audit=_audit)
    with _lock:
        if _installed is not None:
            for name in list(_installed.readers):
                standalone.unregister_table(name)
            _installed.close()
        if host is None:
            HOST = HOST or DataHost("/data")
            host = HOST
        base = (base or s.public_url.rstrip("/") + "/data").rstrip("/")
        found.install(host)
        origin = "{0.scheme}://{0.netloc}".format(urlparse(base))
        if origin not in s.data_origins:
            s.data_origins.append(origin)                 # the board's page reads the tables from this host
        for entry in found.describe():
            name = entry["name"]
            standalone.register_table(name, entry["columns"], entry["in-words"], entry["title"], {"protocol": base, "table": name})
            standalone._TABLES[name].update({k: entry[k] for k in ("key", "can", "limits") if k in entry})
        _installed = found
    return found


def ensure() -> Optional[Any]:
    """The standalone backend's call: installs the file named by the setting once (into the Kit's own host) when the application
    has not installed it itself; nothing when no file is set."""
    if _installed is None and settings().data_sources and settings().backend == "standalone":
        return install()
    return _installed


def status() -> dict:
    """``{on: [...], off: {table: reason}}`` of the installed file (what ``data check`` reports)."""
    if _installed is None:
        return {"on": [], "off": {}}
    return {"on": sorted(_installed.readers), "off": dict(_installed.off)}


def reset() -> None:
    """Forget the installed file (tests, an application reloading it)."""
    global _installed, HOST
    from .backends import standalone
    with _lock:
        if _installed is not None:
            for name in list(_installed.readers):
                standalone.unregister_table(name)
            _installed.close()
        _installed, HOST = None, None
