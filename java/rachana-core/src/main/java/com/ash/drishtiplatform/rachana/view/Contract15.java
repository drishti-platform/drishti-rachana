/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What ViewModel contract 1.5 adds to panels (SPEC "Contract 1.5"; language level 1.4, SPEC 2.11): the kinds {@code group}, {@code prose},
 * {@code image} and {@code alert}, an {@code icon}, a {@code Timeline.moreLabel}, a row's {@code actions} and a cell's {@code sub}, at any
 * depth (inside a tab or a group). The stamp is 1.5 only when a document uses one of them; a document of a Sutra below level 1.4 never
 * does. Stateless.
 */
public final class Contract15 {

    private Contract15() {}

    /** Whether a panel of {@code panels}, or a panel nested in one, uses what contract 1.5 adds. */
    public static boolean uses(List<ViewModel.PanelView> panels) {
        for (ViewModel.PanelView p : panels == null ? List.<ViewModel.PanelView>of() : panels) {
            if (p != null && (ViewModel.KINDS_1_5.contains(p.kind()) || p.icon() != null || p.landmark() != null || iconAction(p.actions()) || disabled(p.actions())
                    || data(p.data()))) {
                return true;
            }
        }
        return false;
    }

    /** Whether a view of contract 1.5 has what a painter of contract 1.4 must be refused (SPEC "Contract 1.5": the four kinds, row actions). */
    public static String refusal(List<ViewModel.PanelView> panels) {
        for (ViewModel.PanelView p : panels == null ? List.<ViewModel.PanelView>of() : panels) {
            if (p == null) {
                continue;
            }
            if (ViewModel.KINDS_1_5.contains(p.kind())) {
                return "panel '" + p.id() + "' is a '" + p.kind() + "' panel";
            }
            if (p.data() instanceof PanelData.Table t && (t.rowActions() || rowActions(t.rows()))) {
                return "panel '" + p.id() + "' has row actions";
            }
            if (disabled(p.actions())) {
                return "panel '" + p.id() + "' has a disabled action";
            }
            if (p.data() instanceof PanelData.Tabs t && t.tabs() != null) {
                for (PanelData.Tab tab : t.tabs()) {
                    String inner = tab == null ? null : refusal(tab.panels());
                    if (inner != null) {
                        return inner;
                    }
                }
            }
        }
        return null;
    }

    /**
     * The panels as a painter of contract 1.4 gets them (SPEC "Contract 1.5"): no {@code icon} on a panel, an action or a tab, no
     * {@code moreLabel}, no cell {@code sub}. A view that would still carry what such a painter cannot draw is refused before
     * ({@link #refusal}).
     */
    public static List<ViewModel.PanelView> forPainter14(List<ViewModel.PanelView> panels) {
        if (panels == null || !uses(panels)) {
            return panels;
        }
        List<ViewModel.PanelView> out = new ArrayList<>(panels.size());
        for (ViewModel.PanelView p : panels) {
            out.add(p == null ? null : cut(p));
        }
        return out;
    }

    private static ViewModel.PanelView cut(ViewModel.PanelView p) {
        ViewModel.PanelView v = p.icon() == null ? p : p.withIcon(null);
        v = v.landmark() == null ? v : v.withLandmark(null);
        if (v.actions() != null && iconAction(v.actions())) {
            v = v.withActions(withoutIcons(v.actions()));
        }
        PanelData d = v.data();
        if (d instanceof PanelData.Timeline t && t.moreLabel() != null) {
            return v.withData(new PanelData.Timeline(t.events(), t.more()));
        }
        if (d instanceof PanelData.Table t && t.rows() != null) {
            return v.withData(t.withRows(rowsWithoutSub(t.rows())).withDeclared(null, false));
        }
        if (d instanceof PanelData.Tabs t && t.tabs() != null) {
            List<PanelData.Tab> tabs = new ArrayList<>();
            for (PanelData.Tab tab : t.tabs()) {
                tabs.add(tab == null ? null : new PanelData.Tab(tab.title(), tab.fields(), forPainter14(tab.panels())));
            }
            return v.withData(new PanelData.Tabs(t.layout(), tabs));
        }
        return v;
    }

    private static List<PanelData.Row> rowsWithoutSub(List<PanelData.Row> rows) {
        List<PanelData.Row> out = new ArrayList<>(rows.size());
        for (PanelData.Row r : rows) {
            if (r == null) {
                out.add(null);
                continue;
            }
            List<ViewModel.Cell> cells = r.cells() == null ? null : r.cells().stream().map(c -> c == null || c.sub() == null && c.route() == null ? c : c.withSub(null).withRoute(null)).toList();
            out.add(new PanelData.Row(cells, r.highlight(), r.path(), r.children() == null ? null : rowsWithoutSub(r.children()), r.pick(), r.crumb(),
                    r.kidsTotal(), r.ev(), r.set(), r.on(), r.actions()));
        }
        return out;
    }

    private static List<Map<String, Object>> withoutIcons(List<Map<String, Object>> actions) {
        List<Map<String, Object>> out = new ArrayList<>(actions.size());
        for (Map<String, Object> a : actions) {
            if (a != null && a.containsKey("icon")) {
                Map<String, Object> copy = new java.util.LinkedHashMap<>(a);
                copy.remove("icon");
                out.add(copy);
            } else {
                out.add(a);
            }
        }
        return out;
    }

    private static boolean disabled(List<Map<String, Object>> actions) {
        return actions != null && actions.stream().anyMatch(a -> a != null && a.get("disabled") != null);
    }

    private static boolean iconAction(List<Map<String, Object>> actions) {
        return actions != null && actions.stream().anyMatch(a -> a != null && a.get("icon") != null);
    }

    private static boolean rowActions(List<PanelData.Row> rows) {
        for (PanelData.Row r : rows == null ? List.<PanelData.Row>of() : rows) {
            if (r != null && (r.actions() != null || rowActions(r.children()))) {
                return true;
            }
        }
        return false;
    }

    private static boolean sub(List<PanelData.Row> rows) {
        for (PanelData.Row r : rows == null ? List.<PanelData.Row>of() : rows) {
            if (r != null && (r.cells() != null && r.cells().stream().anyMatch(c -> c != null && (c.sub() != null || c.route() != null)) || sub(r.children()))) {
                return true;
            }
        }
        return false;
    }

    private static boolean data(PanelData d) {
        if (d == null) {
            return false;
        }
        return switch (d) {
            case PanelData.Timeline t -> t.moreLabel() != null;
            case PanelData.Table t -> t.rowActions() || t.caption() != null || rowActions(t.rows()) || sub(t.rows());
            case PanelData.Tabs t -> t.tabs() != null && t.tabs().stream().anyMatch(tab -> tab != null && (tab.icon() != null || uses(tab.panels())));
            default -> false;
        };
    }
}
