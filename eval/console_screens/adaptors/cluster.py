# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""Admin, Cluster (net). Task ids: page ``net`` with tabs ``members``, ``map``, ``routing``, ``security``, ``files``; panels ``member-table``,
``summary``, ``explain`` (form), ``explained`` (facts), ``file-list``, ``file-edit``, ``problems``, ``diff``."""
from .base import Adaptor, button, panel

_RING = "the hash ring is a picture with no kind: a code panel only, alone on its page"

ADAPTOR = Adaptor(
    screen="admin-cluster", hand_route="/admin/net", app_page="net",
    tests={
        "test_admin_net_browser.py": ("test_the_tabs_move_by_click_and_by_arrow_keys_and_the_url_keeps_the_tab", "test_a_drain_is_sent_and_the_page_offers_undrain",
                                      "test_explain_shows_the_route_the_server_gives", "test_a_file_is_saved_with_its_version_and_a_bad_one_shows_its_line",
                                      "test_every_tab_fits_a_phone", "test_the_hash_ring_shows_each_member_by_state_with_this_node_and_the_console_s_server",
                                      "test_clicking_an_arc_selects_its_row_and_a_row_its_arc", "test_a_member_that_joins_grows_in_and_one_that_goes_fades_out",
                                      "test_at_phone_width_the_ring_is_above_the_table_and_nothing_scrolls_sideways"),
        "test_admin_net_stack_browser.py": ("test_the_console_learns_the_cluster_from_one_server", "test_a_trade_only_c_holds_opens_through_a_and_explain_names_that_route",
                                            "test_a_drain_moves_the_traffic_to_the_other_holder",
                                            "test_stopping_a_moves_the_console_to_another_server_and_the_page_live_view_and_search_carry_on"),
    },
    selectors={
        "[data-summary]": panel("summary"),
        "[data-console-servers]": panel("summary"),
        "[data-explain-form] button[type=submit]": panel("explain", "button[type=submit]"),
        "[data-ex-kind]": panel("explain", "[name=kind]"),
        "[data-ex-id]": panel("explain", "[name=id]"),
        "[data-ex-role]": panel("explain", "[name=role]"),
        "[data-explained]": panel("explained"),
        "[data-yaml]": panel("file-edit", "textarea"),
        "[data-save]": panel("file-edit", "button[type=submit]"),
        "[data-editor]": panel("file-edit"),
        "[data-problems]": panel("problems"),
        "[data-problems] li": panel("problems", "li"),
        "[data-diff]": panel("diff"),
        "[data-msg]": ".dv-notice-t",
    },
    patterns=(
        (r"#netTab(Members|Map|Routing|Security|Files)", r"[role=tab]:has-text('\1')"),
        (r"#netPane(Members|Map|Routing|Security|Files)", r"role=tabpanel[name='\1']"),
        (r"\[data-action=(drain|undrain)\]", r"[data-action='\1']"),
        (r"\[data-ex-(route|forward|unreachable|data)\]", r"[data-panel='explained'] dt:has-text('\1') + dd"),
        (r"\[data-file='([^']+)'\]", r"[data-panel='file-list'] tbody tr:has-text('\1')"),
    ),
    gaps={"[data-arc]": _RING, "[data-ring-count]": _RING, "[data-ring-caption]": _RING, "[data-traffic='n-b'] rect": "traffic bars are a chart without per-member hooks",
          "[data-rev]": "a list of revisions with a comparison is a domain picture"},
)
