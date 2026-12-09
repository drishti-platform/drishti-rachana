# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""get_fragment: one fragment's whole interface (doc, params with their columns, slots, events), its source and its example Sutra
(synthetic data), so an agent can write a correct use. schemas/get_fragment.json is its definition."""
import sys
from pathlib import Path

_KIT = str(Path(__file__).resolve().parents[1])          # tools/sajha: the drishti_rachana_genui package beside this folder
if _KIT not in sys.path:
    sys.path.insert(0, _KIT)

from drishti_rachana_genui import backends  # noqa: E402
from drishti_rachana_genui.base import KitTool  # noqa: E402


class GetFragmentTool(KitTool):
    TOOL = "get_fragment"

    def run(self, arguments):
        return backends.current().get(arguments)
