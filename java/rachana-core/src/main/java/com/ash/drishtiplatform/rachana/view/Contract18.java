/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import java.util.ArrayList;
import java.util.List;

/**
 * What ViewModel contract 1.8 adds to panels (language level 1.8, SPEC 2.16): a map's {@code drill}, a box chart's {@code outliers} and {@code count}, and a live
 * chart's {@code bucketMs}. The stamp is 1.8 only when a document uses one of them; a painter of contract 1.7 gets the view with them cut, never refused (the map
 * then does not zoom, the box shows its five figures, the chart shows the rows it was given). Looks inside tabs and groups. Stateless.
 */
public final class Contract18 {

    private Contract18() {}

    /** Whether a panel of {@code panels}, or a panel nested in one, uses a word of contract 1.8. */
    public static boolean uses(List<ViewModel.PanelView> panels) {
        for (ViewModel.PanelView p : panels == null ? List.<ViewModel.PanelView>of() : panels) {
            if (p == null) {
                continue;
            }
            if (p.data() instanceof PanelData.DataChart c && c.uses18() || p.data() instanceof PanelData.GeoMap m && m.drill()) {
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

    /** Whether an overlay of {@code overlays} holds a panel that uses a word of contract 1.8. */
    public static boolean usesOverlays(List<ViewModel.OverlayView> overlays) {
        return overlays != null && overlays.stream().anyMatch(o -> o != null && uses(o.panels()));
    }

    /** The panels as a painter of contract 1.7 gets them: none of the words of 1.8, at any depth. */
    public static List<ViewModel.PanelView> forPainter17(List<ViewModel.PanelView> panels) {
        if (panels == null || !uses(panels)) {
            return panels;
        }
        List<ViewModel.PanelView> out = new ArrayList<>(panels.size());
        for (ViewModel.PanelView p : panels) {
            out.add(p == null ? null : cut(p));
        }
        return out;
    }

    /** The overlays as a painter of contract 1.7 gets them. */
    public static List<ViewModel.OverlayView> overlaysForPainter17(List<ViewModel.OverlayView> overlays) {
        if (!usesOverlays(overlays)) {
            return overlays;
        }
        List<ViewModel.OverlayView> out = new ArrayList<>(overlays.size());
        for (ViewModel.OverlayView o : overlays) {
            out.add(o == null ? null : new ViewModel.OverlayView(o.id(), o.kind(), o.title(), o.size(), o.side(), o.dismiss(), forPainter17(o.panels()), o.on()));
        }
        return out;
    }

    private static ViewModel.PanelView cut(ViewModel.PanelView p) {
        PanelData d = p.data();
        if (d instanceof PanelData.DataChart c) {
            return p.withData(c.forPainter17());
        }
        if (d instanceof PanelData.GeoMap m) {
            return p.withData(m.forPainter17());
        }
        if (d instanceof PanelData.Tabs t && t.tabs() != null) {
            List<PanelData.Tab> tabs = new ArrayList<>();
            for (PanelData.Tab tab : t.tabs()) {
                tabs.add(tab == null ? null : new PanelData.Tab(tab.title(), tab.fields(), forPainter17(tab.panels()), tab.icon()));
            }
            return p.withData(new PanelData.Tabs(t.layout(), tabs));
        }
        if (d instanceof PanelData.Group g && g.groups() != null) {
            List<PanelData.GroupItem> items = new ArrayList<>();
            for (PanelData.GroupItem i : g.groups()) {
                items.add(i == null ? null : new PanelData.GroupItem(i.title(), forPainter17(i.panels())));
            }
            return p.withData(new PanelData.Group(g.layout(), items, g.more()));
        }
        return p;
    }
}
