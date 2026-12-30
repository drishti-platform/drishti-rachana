# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Admin, Data loads and Upload. Task ids: pages ``loads`` and ``upload``; panels ``history``, ``expectations``, ``filter``, ``ready``, ``checks``;
overlay ``settings`` holding the form panel ``settings-form``."""
from .base import Adaptor, button, overlay, panel

_NO_UPLOAD = "upload and job contracts come with level 1.13"

ADAPTOR = Adaptor(
    screen="admin-loads", hand_route="/admin/packs/{pack}/loads, /admin/loads/upload", app_page="loads",
    tests={
        "test_admin_loads_browser.py": ("test_history_steps_and_expectations_are_readable_and_filterable",
                                        "test_settings_are_edited_saved_and_reset_from_the_keyboard", "test_the_page_fits_a_phone_and_both_themes"),
        "test_admin_ready_browser.py": ("test_the_page_fills_from_the_name_and_a_refusal_blocks_push",
                                        "test_a_replace_of_existing_rows_needs_its_tick_then_pushes", "test_a_chosen_file_is_streamed_through_the_console",
                                        "test_a_tar_folder_can_be_given_its_pack", "test_a_tar_lists_its_tables_and_takes_no_table_or_date",
                                        "test_two_people_keep_their_own_forms"),
    },
    selectors={
        "[data-loads-table]": panel("history"),
        "[data-loads-table] tbody tr": panel("history", "tbody tr"),
        "[data-expectations] tbody tr": panel("expectations", "tbody tr"),
        ".loads-filter [data-path=status] drishti-select": panel("filter", "[name=status]"),
        ".loads-filter button[type=submit]": panel("filter", "button[type=submit]"),
        "[data-config-dialog]": overlay("settings"),
        "[name=roles]": "[name=roles]",
        "[name=email]": "[name=email]",
        "[data-config-save]": overlay("settings", "button[type=submit]"),
        "[data-config-reset]": overlay("settings", button("Reset")),
        "[data-ready-text]": panel("ready", "textarea"),
        "[data-ready-derived-kind]": panel("ready", ".dv-kv"),
        "[data-ready-derived-pack]": panel("ready", ".dv-kv"),
        "[data-ready-why]": panel("checks"),
        "[data-ready-push]": button("Push"),
    },
    patterns=((r"tr\[data-load='([^']+)'\]", r"[data-panel='history'] tbody tr:has-text('\1')"),),
    gaps={
        ".loads-steps summary": "a folded list of step results inside a table cell has no kind; a row overlay stands in",
        "[data-expect-add]": "rows that repeat inside one form are not in the language",
        "[data-ready-drop] input[type=file]": _NO_UPLOAD,
        "[data-src=\"inbox\"]": _NO_UPLOAD,
        "[data-ready-pick=\"eod.tar.gz\"]": _NO_UPLOAD,
        "[data-ready-board]": "a link to the inbox screen leaves the application",
    },
)
