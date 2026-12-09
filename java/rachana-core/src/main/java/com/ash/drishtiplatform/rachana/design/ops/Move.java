/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.design.ops;

import com.ash.drishtiplatform.rachana.SutraLayoutEditor;
import com.ash.drishtiplatform.rachana.SutraLayoutEditor.Placement;
import com.ash.drishtiplatform.rachana.model.Area;
import com.ash.drishtiplatform.rachana.model.Panel;
import java.util.ArrayList;
import java.util.List;

/**
 * Moves a panel to another place and/or column and sizes it, through {@link SutraLayoutEditor} (so the panels' own text
 * and the comments above them move with them). Without {@code before} and {@code after} it goes to the end of its column.
 *
 * @param panel the panel's id
 * @param area {@code main} or {@code right}; null keeps the panel's column
 * @param before place it before this panel (or null)
 * @param after place it after this panel (or null)
 * @param span width in columns of the 12-column grid (12 means the whole column); null keeps the current width
 * @param height height in grid rows (0 means as tall as its content); null keeps the current height
 */
public record Move(String panel, String area, String before, String after, Integer span, Integer height) implements Op {

    @Override
    public String name() {
        return "move";
    }

    @Override
    public void applyTo(SutraDoc doc) {
        List<Panel> panels = doc.sutra().panels();
        Panel moved = doc.panel(panel);
        if (before != null && after != null) {
            throw new OpException(OpException.MALFORMED, "'move' takes before or after, not both");
        }
        String near = before != null ? before : after;
        if (panel.equals(near)) {
            throw new OpException(OpException.BAD_VALUE, "a panel cannot be placed next to itself");
        }
        Area to = area != null ? OpChecks.area(area) : near != null ? doc.panel(near).area() : moved.area();
        if (span != null) {
            OpChecks.range(Panel.SPAN, (long) span, Panel.MAX_SPAN);
        }
        if (height != null && height != 0) {
            OpChecks.range(Panel.HEIGHT, (long) height, Panel.MAX_HEIGHT);
        }
        if (doc.usesBlocks()) {
            // a shared block's use is one written item standing for several panels: move the written panel by its lines, and set its keys
            doc.setPanelKey(panel, "area", to == Area.RIGHT ? "right" : null);
            if (span != null) {
                doc.setPanelKey(panel, Panel.SPAN, span == Panel.MAX_SPAN ? null : (long) span);
            }
            if (height != null) {
                doc.setPanelKey(panel, Panel.HEIGHT, height == 0 ? null : (long) height);
            }
            if (near != null || to != moved.area()) {
                doc.moveItem(panel, near, before != null);
            }
            return;
        }
        List<Panel> rest = new ArrayList<>(panels);
        rest.remove(moved);
        int at;
        if (near != null) {
            int target = -1;
            for (int i = 0; i < rest.size(); i++) {
                if (rest.get(i).id().equals(near)) {
                    target = i;
                }
            }
            at = before != null ? target : target + 1;
        } else {
            at = AddPanel.afterColumn(rest, to);
        }
        List<Placement> placements = new ArrayList<>();
        for (Panel p : rest) {
            placements.add(new Placement(p.id(), p.area(), p.span().orElse(null), p.height().orElse(null), false));
        }
        Placement now = new Placement(panel, to, span != null ? span : moved.span().orElse(null),
                height != null ? (height == 0 ? null : height) : moved.height().orElse(null), false);
        placements.add(Math.min(at, placements.size()), now);
        try {
            doc.replaceAll(new SutraLayoutEditor(doc.parser()).apply(doc.text(), placements, false, false).text());
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw new OpException(OpException.UNEDITABLE, e.getMessage());
        }
    }
}
