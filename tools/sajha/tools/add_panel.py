# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""add_panel: framed streaming (spec/1/STREAMING.md), served by the current backend (standalone: drishti_rachana_genui.framed over
Core's StreamAssembler; drishti: RGK-194 until Drishti streams). The problems are the answer;
the ops go to the board's readers. schemas/add_panel.json."""
import sys
from pathlib import Path

_KIT = str(Path(__file__).resolve().parents[1])          # tools/sajha: the drishti_rachana_genui package beside this folder
if _KIT not in sys.path:
    sys.path.insert(0, _KIT)

from drishti_rachana_genui import backends  # noqa: E402
from drishti_rachana_genui.base import KitTool  # noqa: E402


class AddPanelTool(KitTool):
    TOOL = "add_panel"

    def run(self, arguments):
        return backends.current().panel(arguments)
