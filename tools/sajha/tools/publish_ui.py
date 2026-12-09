# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""publish_ui: publish a checked Sutra and its tables as a live board. The rows are fetched here (from a SAJHA tool, as the caller,
or left to the page's Data Protocol host), never passed through the model; the board page (spa/) receives {sutra, tables} over SSE
and paints it with <rachana-view>. Publishing again with the same board id updates the open pages. schemas/publish_ui.json."""
import sys
from pathlib import Path

_KIT = str(Path(__file__).resolve().parents[1])          # tools/sajha: the drishti_rachana_genui package beside this folder
if _KIT not in sys.path:
    sys.path.insert(0, _KIT)

from drishti_rachana_genui import backends  # noqa: E402
from drishti_rachana_genui.base import KitTool  # noqa: E402


class PublishUiTool(KitTool):
    TOOL = "publish_ui"

    def run(self, arguments):
        return backends.current().publish(arguments)
