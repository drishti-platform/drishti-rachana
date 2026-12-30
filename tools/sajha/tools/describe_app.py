# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""describe_app: the routes and navigation the host offers, and the applications this person sees. schemas/describe_app.json."""
import sys
from pathlib import Path

_KIT = str(Path(__file__).resolve().parents[1])          # tools/sajha: the drishti_rachana_genui package beside this folder
if _KIT not in sys.path:
    sys.path.insert(0, _KIT)

from drishti_rachana_genui import backends  # noqa: E402
from drishti_rachana_genui.base import KitTool  # noqa: E402


class DescribeAppTool(KitTool):
    TOOL = "describe_app"

    def run(self, arguments):
        return backends.current().app_info(arguments)
