# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""describe_links: the link map of the data host (PROTOCOL 4.1): where a record of each kind opens for this user. The same document as
GET {base}/links, from one backend function (standalone: drishti_rachana_genui.links.document; drishti: the server's own map, per reader).
For hosts that reach the data only through MCP, and for debugging. Not part of describe_data: the model has no use for addresses.
schemas/describe_links.json is its definition."""
import sys
from pathlib import Path

_KIT = str(Path(__file__).resolve().parents[1])          # tools/sajha: the drishti_rachana_genui package beside this folder
if _KIT not in sys.path:
    sys.path.insert(0, _KIT)

from drishti_rachana_genui import backends  # noqa: E402
from drishti_rachana_genui.base import KitTool  # noqa: E402


class DescribeLinksTool(KitTool):
    TOOL = "describe_links"

    def run(self, arguments):
        return backends.current().links(arguments)
