# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""check_sutra: the mandatory check of a composed Sutra: the kit's safety rules, then the compiler (RCH codes) with the libraries it
uses; problems with exact positions and the expected names; a check_token when it is clean. With files: an application folder, checked as the host checks it (check_app). schemas/check_sutra.json."""
import sys
from pathlib import Path

_KIT = str(Path(__file__).resolve().parents[1])          # tools/sajha: the drishti_rachana_genui package beside this folder
if _KIT not in sys.path:
    sys.path.insert(0, _KIT)

from drishti_rachana_genui import backends  # noqa: E402
from drishti_rachana_genui.base import KitTool  # noqa: E402


class CheckSutraTool(KitTool):
    TOOL = "check_sutra"

    def run(self, arguments):
        if arguments.get("files") is not None:                 # an application: every page, cross-page routes, state, actions
            return backends.current().check_app(arguments)
        return backends.current().check(arguments)
