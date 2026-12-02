# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""<rachana-view> and the flow kinds (level 1.3) in Chromium: a Sutra with a `sequence`, a `thread` and a `board` panel is painted by
Drishti Elements; the three kinds are lazy parts of the vendored pack (drishti_tree-sequence, drishti_views-threads, drishti_views-board),
so each panel must show its content, not an empty or an error state.

Usage: uv run --with playwright==1.64.0 python js/packages/rachana/runners/flow_browser.py [--browsers chromium,firefox,webkit]
Needs: python3 tools/js/build_js.py (the runtime bundle in js/packages/rachana/dist); the browsers as for view_browser.py."""
import sys

from static_page import run

SHOWS = """([panel, words]) => { const R = document.querySelector('elements-view').shadowRoot; const p = R.querySelector('[data-panel=' + panel + ']');
  const t = p ? p.innerText : ''; return words.every((w) => t.includes(w)); }"""


def check(page):
    for panel, words in (("seq", ["GET /trades", "select"]), ("conv", ["Please look at this.", "On it."]), ("kanban", ["Reconcile", "Report"])):
        page.wait_for_function(SHOWS, arg=[panel, words], timeout=15000)
    return "a sequence, a thread and a board painted from the vendored pack's lazy parts"


def main(argv):
    return run(argv, "/js/packages/rachana/test/flow.html", check)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
