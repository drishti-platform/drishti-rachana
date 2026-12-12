/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import java.util.ArrayList;
import java.util.List;

/**
 * What ViewModel contract 1.7 adds to panels (SPEC 2.15.4, language level 1.7): {@code interact}, {@code asOf} and {@code entry}, a control's {@code page} (SPEC 2.14.5), a chart's four types and keys (SPEC 2.15.8: combo, funnel, box, calendar, secondary, split, highlight, toneBy, selected, last) and a live or grid panel's pivot fields, chart and heat, and the report words (SPEC 2.15.9: a cell's bar, level and icon, a metric's spark, a gauge's min and tone). The stamp is 1.7 only when a
 * document uses it; a painter of contract 1.6 gets the view with them cut, never refused (the panels are then drawn unlinked). Looks inside tabs, groups and overlays. Stateless.
 */
public final class Contract17 {

    private Contract17() {}

    /** Whether a panel of {@code panels}, or a panel nested in one, carries {@code interact}, {@code asOf} or {@code entry}. */
    public static boolean uses(List<ViewModel.PanelView> panels) {
        for (ViewModel.PanelView p : panels == null ? List.<ViewModel.PanelView>of() : panels) {
            if (p == null) {
                continue;
            }
            if (p.interact() != null || p.asOf() != null || p.entry() != null || usesData(p.data())) {
                return true;
            }
            if (p.data() instanceof PanelData.Tabs t && t.tabs() != null && t.tabs().stream().anyMatch(x -> x != null && uses(x.panels()))) {
                return true;
            }
            if (p.data() instanceof PanelData.Group g && g.groups() != null && g.groups().stream().anyMatch(x -> x != null && uses(x.panels()))) {
                return true;
            }
        }
        return false;
    }

    /** Whether a panel's data uses a word of 1.7: a chart's types and keys (SPEC 2.15.8), or the report words (SPEC 2.15.9: a table cell's bar, level, icon; a metric's spark; a gauge's min and tone). */
    private static boolean usesData(PanelData d) {
        return d instanceof PanelData.DataChart c && c.uses17() || d instanceof PanelData.Grid gr && gr.pivot() != null && gr.pivot().uses17() || d instanceof PanelData.Metric m && (m.spark() != null && !m.spark().isEmpty() || m.value() != null && m.value().uses17()) || d instanceof PanelData.Tree tr && tr.toneBy() != null
                || d instanceof PanelData.Gauge g && g.uses17() || d instanceof PanelData.Pivot v && v.uses17() || d instanceof PanelData.Table t && t.rows() != null
                && t.rows().stream().anyMatch(r -> r != null && r.cells() != null && r.cells().stream().anyMatch(x -> x != null && x.uses17()));
    }

    /** Whether an overlay of {@code overlays} holds a panel that carries {@code interact}, {@code asOf} or {@code entry}. */
    public static boolean usesOverlays(List<ViewModel.OverlayView> overlays) {
        return overlays != null && overlays.stream().anyMatch(o -> o != null && uses(o.panels()));
    }

    /** Whether a control of {@code controls} belongs to one page ({@code page}, SPEC 2.14.5). */
    public static boolean usesControls(List<ViewModel.ControlView> controls) {
        return controls != null && controls.stream().anyMatch(c -> c != null && c.page() != null);
    }

    /** The controls as a painter of contract 1.6 gets them: no {@code page} (every control is then shown on every page). */
    public static List<ViewModel.ControlView> controlsForPainter16(List<ViewModel.ControlView> controls) {
        if (!usesControls(controls)) {
            return controls;
        }
        List<ViewModel.ControlView> out = new ArrayList<>(controls.size());
        for (ViewModel.ControlView c : controls) {
            out.add(c == null ? null : c.withPage(null));
        }
        return out;
    }

    /** The panels as a painter of contract 1.6 gets them: no {@code interact}, no {@code asOf} and no {@code entry}, at any depth. */
    public static List<ViewModel.PanelView> forPainter16(List<ViewModel.PanelView> panels) {
        if (panels == null || !uses(panels)) {
            return panels;
        }
        List<ViewModel.PanelView> out = new ArrayList<>(panels.size());
        for (ViewModel.PanelView p : panels) {
            out.add(p == null ? null : cut(p));
        }
        return out;
    }

    /** The overlays as a painter of contract 1.6 gets them. */
    public static List<ViewModel.OverlayView> overlaysForPainter16(List<ViewModel.OverlayView> overlays) {
        if (!usesOverlays(overlays)) {
            return overlays;
        }
        List<ViewModel.OverlayView> out = new ArrayList<>(overlays.size());
        for (ViewModel.OverlayView o : overlays) {
            out.add(o == null ? null : new ViewModel.OverlayView(o.id(), o.kind(), o.title(), o.size(), o.side(), o.dismiss(), forPainter16(o.panels()), o.on()));
        }
        return out;
    }

    private static ViewModel.PanelView cut(ViewModel.PanelView p) {
        PanelData d = p.data();
        p = p.withInteract(null).withAsOf(null).withEntry(null);
        if (d instanceof PanelData.DataChart c) {
            return p.withData(c.forPainter16());
        }
        if (d instanceof PanelData.Grid gr && gr.pivot() != null && gr.pivot().uses17()) {                // SPEC 2.15.8: a live or grid pivot's fields, chart and heat
            return p.withData(new PanelData.Grid(gr.dataset(), gr.columns(), gr.group(), gr.sort(), gr.pivot().forPainter16(), gr.search(), gr.emptyLabel(), gr.rowModel()));
        }
        if (d instanceof PanelData.Metric m) {
            return p.withData(m.forPainter16());
        }
        if (d instanceof PanelData.Tree tr) {
            return p.withData(tr.forPainter16());
        }
        if (d instanceof PanelData.Gauge g) {
            return p.withData(g.forPainter16());
        }
        if (d instanceof PanelData.Pivot v) {
            return p.withData(v.forPainter16());
        }
        if (d instanceof PanelData.Table t && t.rows() != null) {
            List<PanelData.Row> rows = new ArrayList<>(t.rows().size());
            for (PanelData.Row r : t.rows()) {
                rows.add(r == null || r.cells() == null ? r : r.withCells(r.cells().stream().map(x -> x == null || !x.uses17() ? x : x.with17(null, null, null)).toList()));
            }
            return p.withData(t.withRows(rows));
        }
        if (d instanceof PanelData.Tabs t && t.tabs() != null) {
            List<PanelData.Tab> tabs = new ArrayList<>();
            for (PanelData.Tab tab : t.tabs()) {
                tabs.add(tab == null ? null : new PanelData.Tab(tab.title(), tab.fields(), forPainter16(tab.panels()), tab.icon()));
            }
            return p.withData(new PanelData.Tabs(t.layout(), tabs));
        }
        if (d instanceof PanelData.Group g && g.groups() != null) {
            List<PanelData.GroupItem> items = new ArrayList<>();
            for (PanelData.GroupItem i : g.groups()) {
                items.add(i == null ? null : new PanelData.GroupItem(i.title(), forPainter16(i.panels())));
            }
            return p.withData(new PanelData.Group(g.layout(), items, g.more()));
        }
        return p;
    }
}
