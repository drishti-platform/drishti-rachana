/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import java.util.ArrayList;
import java.util.List;

/**
 * What ViewModel contract 1.6 adds to panels (SPEC "Contract 1.6", language level 1.5): a grid's {@code rowModel}. The stamp is 1.6 only when a
 * document uses it; a painter of contract 1.5 gets the view with it cut, never refused (the grid then holds its rows as the painter's default
 * does). Looks inside tabs, groups and overlays. Stateless.
 */
public final class Contract16 {

    private Contract16() {}

    /** Whether a panel of {@code panels}, or a panel nested in one, carries a row model. */
    public static boolean uses(List<ViewModel.PanelView> panels) {
        for (ViewModel.PanelView p : panels == null ? List.<ViewModel.PanelView>of() : panels) {
            if (p == null) {
                continue;
            }
            if (p.data() instanceof PanelData.Grid g && g.rowModel() != null) {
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

    /** Whether an overlay of {@code overlays} holds a panel that carries a row model. */
    public static boolean usesOverlays(List<ViewModel.OverlayView> overlays) {
        return overlays != null && overlays.stream().anyMatch(o -> o != null && uses(o.panels()));
    }

    /** The panels as a painter of contract 1.5 gets them: no {@code rowModel} on a grid, at any depth. */
    public static List<ViewModel.PanelView> forPainter15(List<ViewModel.PanelView> panels) {
        if (panels == null || !uses(panels)) {
            return panels;
        }
        List<ViewModel.PanelView> out = new ArrayList<>(panels.size());
        for (ViewModel.PanelView p : panels) {
            out.add(p == null ? null : cut(p));
        }
        return out;
    }

    /** The overlays as a painter of contract 1.5 gets them. */
    public static List<ViewModel.OverlayView> overlaysForPainter15(List<ViewModel.OverlayView> overlays) {
        if (!usesOverlays(overlays)) {
            return overlays;
        }
        List<ViewModel.OverlayView> out = new ArrayList<>(overlays.size());
        for (ViewModel.OverlayView o : overlays) {
            out.add(o == null ? null : new ViewModel.OverlayView(o.id(), o.kind(), o.title(), o.size(), o.side(), o.dismiss(), forPainter15(o.panels()), o.on()));
        }
        return out;
    }

    private static ViewModel.PanelView cut(ViewModel.PanelView p) {
        PanelData d = p.data();
        if (d instanceof PanelData.Grid g && g.rowModel() != null) {
            return p.withData(new PanelData.Grid(g.dataset(), g.columns(), g.group(), g.sort(), g.pivot(), g.search(), g.emptyLabel(), null));
        }
        if (d instanceof PanelData.Tabs t && t.tabs() != null) {
            List<PanelData.Tab> tabs = new ArrayList<>();
            for (PanelData.Tab tab : t.tabs()) {
                tabs.add(tab == null ? null : new PanelData.Tab(tab.title(), tab.fields(), forPainter15(tab.panels()), tab.icon()));
            }
            return p.withData(new PanelData.Tabs(t.layout(), tabs));
        }
        if (d instanceof PanelData.Group g && g.groups() != null) {
            List<PanelData.GroupItem> items = new ArrayList<>();
            for (PanelData.GroupItem i : g.groups()) {
                items.add(i == null ? null : new PanelData.GroupItem(i.title(), forPainter15(i.panels())));
            }
            return p.withData(new PanelData.Group(g.layout(), items, g.more()));
        }
        return p;
    }
}
