# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""search_fragments: find fragments by what the user asked (text) and by the shape of the data in hand (column names and types,
never rows). SAJHA's plugin loader registers the class SearchFragmentsTool; schemas/search_fragments.json is its definition."""
import sys
from pathlib import Path

_KIT = str(Path(__file__).resolve().parents[1])          # tools/sajha: the drishti_rachana_genui package beside this folder
if _KIT not in sys.path:
    sys.path.insert(0, _KIT)

from drishti_rachana_genui import backends  # noqa: E402
from drishti_rachana_genui.base import KitTool  # noqa: E402


class SearchFragmentsTool(KitTool):
    TOOL = "search_fragments"

    def run(self, arguments):
        return backends.current().search(arguments)
