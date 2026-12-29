# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""check_code: a code panel's bundle checked against its panel's stored declaration (level 1.12): one implementation, the compiler's, on
both backends. Only on a card that holds the code layer (RGK-214 otherwise). schemas/check_code.json."""
import sys
from pathlib import Path

_KIT = str(Path(__file__).resolve().parents[1])          # tools/sajha: the drishti_rachana_genui package beside this folder
if _KIT not in sys.path:
    sys.path.insert(0, _KIT)

from drishti_rachana_genui import backends, elements, tooling  # noqa: E402
from drishti_rachana_genui.base import KitTool  # noqa: E402


class CheckCodeTool(KitTool):
    TOOL = "check_code"

    def run(self, arguments):
        b = backends.current()
        layers, err = b.usable()
        if err:
            return {"ok": False, "problems": [], **err}
        if "code" not in layers:
            return {"ok": False, "problems": [], "error": tooling.error("RGK-214", "the code layer is not on your card here: write Core or an "
                                                                         "offered element (get_language lists your layers)")}
        try:
            out = b.check_code(arguments)
        except (RuntimeError, ValueError) as e:
            return {"ok": False, "problems": [], "error": tooling.error("RGK-150", f"the bundle check is not available here: {str(e)[:160]}",
                                                                         "the compiler on V8 with check_code (drishti-rachana 1.12 bundle)")}
        if out.get("ok") and out.get("hash"):
            elements.remember_code_facts(str(out["hash"]), out.get("facts") or {})
        return out
