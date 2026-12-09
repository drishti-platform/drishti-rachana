# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""describe_data: the tables this user may read: names, columns and types, which are masked, the contract in words, a synthetic
sample row; never a row of data. standalone: the tables the application registered; drishti: the kinds and virtual tables the
token's user may open. schemas/describe_data.json is its definition."""
import sys
from pathlib import Path

_KIT = str(Path(__file__).resolve().parents[1])          # tools/sajha: the drishti_rachana_genui package beside this folder
if _KIT not in sys.path:
    sys.path.insert(0, _KIT)

from drishti_rachana_genui import backends  # noqa: E402
from drishti_rachana_genui.base import KitTool  # noqa: E402


class DescribeDataTool(KitTool):
    TOOL = "describe_data"

    def run(self, arguments):
        return backends.current().describe(arguments)
