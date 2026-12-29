/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import java.util.ArrayList;
import java.util.List;

/**
 * What ViewModel contract 1.9 changes in panels (language level 1.9, SPEC 2.17): seven layout words of a grid carry clearer names
 * ({@code showWhen}, {@code fixedPlace}, {@code fixedPin}, {@code filterRow}, {@code statusItems}, {@code sidePanel}, {@code grandTotalAt}). The stamp
 * is 1.9 only when a document carries one of them; a painter of contract 1.7 or 1.8 gets the same words under their names of 1.7, never refused (a
 * painter of 1.6 then gets none of them, by the cut of contract 1.7). Looks inside tabs and groups. Stateless.
 */
public final class Contract19 {

    private Contract19() {}

    /** Whether a panel of {@code panels}, or a panel nested in one, carries a name of contract 1.9. */
    public static boolean uses(List<ViewModel.PanelView> panels) {
        for (ViewModel.PanelView p : panels == null ? List.<ViewModel.PanelView>of() : panels) {
            if (p == null) {
                continue;
            }
            if (p.data() instanceof PanelData.Grid g && g.uses19()) {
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

    /** Whether an overlay of {@code overlays} holds a panel that carries a name of contract 1.9. */
    public static boolean usesOverlays(List<ViewModel.OverlayView> overlays) {
        return overlays != null && overlays.stream().anyMatch(o -> o != null && uses(o.panels()));
    }

    /** The panels as a painter of contract 1.7 or 1.8 gets them: the names of 1.7, at any depth. */
    public static List<ViewModel.PanelView> forPainter18(List<ViewModel.PanelView> panels) {
        if (panels == null || !uses(panels)) {
            return panels;
        }
        List<ViewModel.PanelView> out = new ArrayList<>(panels.size());
        for (ViewModel.PanelView p : panels) {
            out.add(p == null ? null : cut(p));
        }
        return out;
    }

    /** The overlays as a painter of contract 1.7 or 1.8 gets them. */
    public static List<ViewModel.OverlayView> overlaysForPainter18(List<ViewModel.OverlayView> overlays) {
        if (!usesOverlays(overlays)) {
            return overlays;
        }
        List<ViewModel.OverlayView> out = new ArrayList<>(overlays.size());
        for (ViewModel.OverlayView o : overlays) {
            out.add(o == null ? null : new ViewModel.OverlayView(o.id(), o.kind(), o.title(), o.size(), o.side(), o.dismiss(), forPainter18(o.panels()), o.on()));
        }
        return out;
    }

    private static ViewModel.PanelView cut(ViewModel.PanelView p) {
        PanelData d = p.data();
        if (d instanceof PanelData.Grid g) {
            return p.withData(g.forPainter18());
        }
        if (d instanceof PanelData.Tabs t && t.tabs() != null) {
            List<PanelData.Tab> tabs = new ArrayList<>();
            for (PanelData.Tab tab : t.tabs()) {
                tabs.add(tab == null ? null : new PanelData.Tab(tab.title(), tab.fields(), forPainter18(tab.panels()), tab.icon()));
            }
            return p.withData(new PanelData.Tabs(t.layout(), tabs));
        }
        if (d instanceof PanelData.Group g && g.groups() != null) {
            List<PanelData.GroupItem> items = new ArrayList<>();
            for (PanelData.GroupItem i : g.groups()) {
                items.add(i == null ? null : new PanelData.GroupItem(i.title(), forPainter18(i.panels())));
            }
            return p.withData(new PanelData.Group(g.layout(), items, g.more()));
        }
        return p;
    }
}
