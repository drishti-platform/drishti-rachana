# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Admin, Users. Task ids: page ``users``; panel ``users`` (table); overlay ``user-form`` holding the form panel ``user``."""
from .base import Adaptor, button, overlay, panel

_FIELDS = ("username", "displayName", "password", "enabled", "roles", "desk", "email")

ADAPTOR = Adaptor(
    screen="admin-users", hand_route="/admin/users", app_page="users",
    tests={"test_admin_forms_browser.py": ("test_a_new_user_needs_a_password_and_unticked_enabled_is_false", "test_the_searches_submit_their_old_names"),
           "test_admin_users_browser.py": ("test_editing_a_user_shows_its_values_and_saves_them", "test_resetting_a_password_sends_what_was_typed",
                                           "test_disable_and_enable_say_what_was_done", "test_your_own_account_cannot_be_deleted")},
    selectors={
        "[data-new]": button("New user"),
        "[data-dialog]": overlay("user-form"),
        "[data-msg]": ".dv-notice-t",
        "button[type=submit]": "button[type=submit]",
        "[data-search-fields] input[name=q]": panel("users", "input[type=search]"),
        "[name=roles][value=risk]": "[name=roles][value=risk]",
        **{f"[name={f}]": f"[name={f}]" for f in _FIELDS},
    },
    patterns=((r"tr\[data-user='([^']+)'\] \[data-(edit|reset|toggle|delete)\]", r"[data-panel='users'] tbody tr:has-text('\1') [data-action='\2']"),
              (r"tr\[data-user='([^']+)'\]", r"[data-panel='users'] tbody tr:has-text('\1')")),
    gaps={"?q= in the address": "test_the_searches_submit_their_old_names waits for the old query string; a generated page keeps state its own way"},
    outside={"/admin/audit": "the second half of the search test is the audit screen"},
    differs={"window.prompt": "the reset password is a secret field of a form, never a browser prompt",
             "window.confirm": "a write is confirmed by the host's own dialog, not the browser's",
             "[data-admin] data-me": "the reader's own row is the one whose self column is true",
             "disabled Delete on the own row": "an application may leave the action out; either counts"},
)
