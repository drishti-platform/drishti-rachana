/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * What contracts 1.11 and 1.12 add to a view (SPEC 2.19.9, 2.20.7): an element panel's {@code tag}, {@code library}, {@code data} and
 * {@code bind}, the view's elements pin, and a code panel's {@code why}. All of it only helps a painter that has the kind: a build for an
 * older painter cuts it, never refuses (that painter draws {@code alt}). Static, stateless.
 */
public final class Contract111 {

    private Contract111() {
    }

    /** The newest contract of the two the view needs: {@code 1.12}, {@code 1.11}, or null for neither. */
    public static String uses(ViewModel view) {
        int m = needs(view.panels(), view.overlays(), view.elements());
        return m == 0 ? null : "1." + m;
    }

    /** The minor the parts need: 12 for a code panel's why, 11 for an element panel's parts or a pin, 0 for neither. */
    static int needs(List<ViewModel.PanelView> panels, List<ViewModel.OverlayView> overlays, java.util.Map<String, Object> elements) {
        int[] most = {elements != null && !elements.isEmpty() ? 11 : 0};
        UnaryOperator<PanelData.HostPanel> look = h -> {
            if (h.why() != null) {
                most[0] = 12;
            } else if (h.tag() != null && most[0] < 11) {
                most[0] = 11;
            }
            return h;
        };
        panels(panels, look);
        if (overlays != null) {
            overlays.forEach(o -> panels(o == null ? null : o.panels(), look));
        }
        return most[0];
    }

    /** The view for a painter of contract {@code 1.<minor>}: below 1.12 no {@code why}; below 1.11 no tag, library, data, bind or pin. */
    public static ViewModel forPainter(ViewModel view, int minor) {
        if (minor >= 12) {
            return view;
        }
        ViewModel out = visit(view, h -> minor < 11 ? h.cut110() : h.cut111());
        return minor < 11 ? out.withElements(null) : out;
    }

    private static ViewModel visit(ViewModel view, UnaryOperator<PanelData.HostPanel> f) {
        ViewModel out = view.withPanels(panels(view.panels(), f));
        if (view.overlays() != null) {
            List<ViewModel.OverlayView> overlays = new ArrayList<>();
            for (ViewModel.OverlayView o : view.overlays()) {
                overlays.add(new ViewModel.OverlayView(o.id(), o.kind(), o.title(), o.size(), o.side(), o.dismiss(), panels(o.panels(), f), o.on()));
            }
            out = out.withOverlays(overlays);
        }
        return out;
    }

    private static List<ViewModel.PanelView> panels(List<ViewModel.PanelView> in, UnaryOperator<PanelData.HostPanel> f) {
        if (in == null) {
            return null;
        }
        List<ViewModel.PanelView> out = new ArrayList<>(in.size());
        for (ViewModel.PanelView p : in) {
            if (p == null) {
                out.add(null);
            } else if (p.data() instanceof PanelData.HostPanel h) {
                out.add(p.withData(f.apply(h)));
            } else if (p.data() instanceof PanelData.Group g) {
                List<PanelData.GroupItem> items = new ArrayList<>();
                g.groups().forEach(i -> items.add(new PanelData.GroupItem(i.title(), panels(i.panels(), f))));
                out.add(p.withData(new PanelData.Group(g.layout(), items, g.more())));
            } else {
                out.add(p);
            }
        }
        return out;
    }
}
