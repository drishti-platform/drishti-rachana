# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Admin, Users. Task ids: page ``users``; panel ``users`` (table); overlay ``user-form`` holding the form panel ``user``."""
from .base import Adaptor, button, overlay, panel

_FIELDS = ("username", "displayName", "password", "enabled", "roles", "desk", "email")

ADAPTOR = Adaptor(
    screen="admin-users", hand_route="/admin/users", app_page="users",
    tests={"test_admin_forms_browser.py": ("test_a_new_user_needs_a_password_and_unticked_enabled_is_false", "test_the_searches_submit_their_old_names")},
    selectors={
        "[data-new]": button("New user"),
        "[data-dialog]": overlay("user-form"),
        "[data-msg]": ".dv-notice-t",
        "button[type=submit]": "button[type=submit]",
        "[data-search-fields] input[name=q]": panel("users", "input[type=search]"),
        "[name=roles][value=risk]": "[name=roles][value=risk]",
        **{f"[name={f}]": f"[name={f}]" for f in _FIELDS},
    },
    patterns=((r"tr\[data-user='([^']+)'\] \[data-(edit|reset|toggle|delete)\]", r"[data-panel='users'] tbody tr:has-text('\1') [data-action='\2']"),),
    gaps={
        "window.prompt": "the reset password is a secret field of a form, never a browser prompt",
        "window.confirm": "a write is confirmed by the host's own dialog, not the browser's",
        "?q= in the address": "test_the_searches_submit_their_old_names waits for the old query string; a generated page keeps state its own way",
        "/admin/audit": "the second half of that test is the audit screen, not this one",
    },
)
