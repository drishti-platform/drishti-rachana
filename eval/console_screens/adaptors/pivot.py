# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Pivot workbench. Task ids: page ``pivot``; panel ``grid`` (grid with pivot by description). The field well, drag and drop and saved views are
offered kinds only at a later level, so most of what the hand-coded tests touch is a gap today."""
from .base import Adaptor, panel

_WELLS = "no field well or chips: the workbench kinds are not offered yet"
_VIEWS = "no saved views in a generated application yet"
_ROWS = "the lazy row-group screen's own controls have no offered kind"

ADAPTOR = Adaptor(
    screen="pivot", hand_route="/pivot", app_page="pivot",
    tests={
        "test_pivot_screen_browser.py": ("test_the_screen_opens_on_the_source_and_draws_the_engines_figures",),
        "test_pivot_rows_browser.py": ("test_a_group_opens_lazily_with_one_request_for_its_level",),
        "test_pivot_expand_browser.py": ("test_one_row_level_draws_no_plus_and_the_grand_total_is_right_per_column", "test_with_a_next_level_the_plus_opens_the_member"),
        "test_pivot_functions_browser.py": (), "test_pivot_switches_browser.py": (),      # every test there needs the workbench's own tools
    },
    selectors={
        "[data-pv-title]": panel("grid", ".dv-panel-title"),
        "[data-pv-grid] .dg-row": panel("grid", ".dg-row"),
        "[data-pv-grid] .dg-row [role=rowheader] .dg-text": panel("grid", ".dg-row [role=rowheader] .dg-text"),
    },
    gaps={".dg-zone[data-well='rows']": _WELLS, ".dg-zone[data-well='values']": _WELLS, ".dg-zone[data-well='columns'] .dg-pick": _WELLS,
          ".dg-views-pop": _VIEWS, "[data-pv-rows-toggle]": _ROWS, "[data-pvr-hide]": _ROWS, "[data-pvr-state]": _ROWS},
)
