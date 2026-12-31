# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Approvals queue. Task ids: page ``queue``; controls ``box``, ``area``, ``kind``; panels ``items`` (table), ``item`` (facts), ``diff``, ``effect``, ``rules``,
``decide`` (form with comment), ``thread``."""
from .base import Adaptor, button, panel

ADAPTOR = Adaptor(
    screen="approvals", hand_route="/approvals, /approvals/{kind}/{id}", app_page="queue",
    tests={
        "test_approvals_browser.py": ("test_the_boxes_the_areas_the_kind_and_refresh_filter_the_list",
                                      "test_an_item_opens_with_its_diff_effect_rules_and_is_approved", "test_reject_needs_a_reason_and_withdraw_is_the_makers",
                                      "test_a_kind_asks_for_what_it_needs_and_a_question_is_a_thread", "test_the_top_bar_counts_what_waits_and_opens_the_queue"),
        "test_round3_browser.py": (), "test_ship_browser.py": (), "test_workbench_ux2_browser.py": (),      # they reach the screen through other flows
    },
    selectors={
        "[data-ap-meta]": panel("items"),
        "[data-ap-row]": panel("items", "tbody tr"),
        "[data-ap-kind]": "[data-ctl='kind']",
        "[data-ap-refresh]": button("Refresh"),
        "[data-ap-item]": panel("item"),
        "[data-ap-detail]": panel("item"),
        "[data-ap-item-title]": panel("item"),
        "[data-ap-item-status]": panel("item"),
        "[data-ap-item-link]": panel("item", "a"),
        "[data-ap-diff]": panel("diff"),
        "[data-ap-effect] li": panel("effect", "li"),
        "[data-ap-rules] li": panel("rules", "li"),
        "[data-ap-comment]": panel("decide", "[name=comment]"),
        "[data-ap-said]": ".dv-notice-t",
        "[data-ap-question]": panel("thread", "[name=question]"),
        "[data-ap-ask-btn]": panel("thread", button("Ask")),
        "[data-ap-thread]": panel("thread"),
    },
    patterns=(
        (r"\[data-ap-box=(inbox|sent|done|all)\]", r"[data-ctl='box'] [data-value='\1']"),
        (r"\[data-ap-group=([a-z]*|'')\]", r"[data-ctl='area'] [data-value=\1]"),
        (r"\[data-ap-act=(approve|reject|withdraw)\]", r"[data-action='\1']"),
        (r"\[data-ap-open='([^']+)'\]", r"[data-panel='items'] tbody tr:has-text('\1')"),
        (r"\[data-ap-param=([a-z]+)\]", r"[data-panel='decide'] [name=\1]"),
    ),
    gaps={"[data-ap-soon]": "a pinned due-soon list over the queue is one more table; its row order is the server's"},
    outside={"[data-approvals-top]": "the top bar's count belongs to the console shell, not to an application",
             "[data-approvals-tool]": "the top bar belongs to the console shell"},
    outside_tests=("test_the_top_bar_counts_what_waits_and_opens_the_queue",),
)
