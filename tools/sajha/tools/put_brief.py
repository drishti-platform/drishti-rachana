# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""put_brief: stores an application's brief (the build loop); a person approves a shippable brief, never a tool. schemas/put_brief.json."""
import sys
from pathlib import Path

_KIT = str(Path(__file__).resolve().parents[1])          # tools/sajha: the drishti_rachana_genui package beside this folder
if _KIT not in sys.path:
    sys.path.insert(0, _KIT)

from drishti_rachana_genui import backends, build, tooling  # noqa: E402
from drishti_rachana_genui.base import KitTool  # noqa: E402


class PutBriefTool(KitTool):
    TOOL = "put_brief"

    def run(self, arguments):
        b = backends.current()
        if not hasattr(b, "put_brief"):
            return {"error": tooling.error("RGK-275", f"the {b.name} backend keeps no build folders yet", build.CODES["RGK-275"])}
        return b.put_brief(arguments)
