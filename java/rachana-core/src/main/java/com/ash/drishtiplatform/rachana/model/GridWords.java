/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

/**
 * The plain layout words a grid or live column may carry at language level 1.7 (SPEC 2.15.11, {@link GridKeys}); null on a {@link Column} that writes none.
 *
 * @param group the heading text the column sits under (columns of one text, side by side, share a spanning heading)
 * @param columnGroupShow {@code open} or {@code closed}: shown only while the group is open (or closed); needs {@code group}
 * @param movable false: the heading cannot be dragged (null: movable)
 * @param lockPosition true: the column stays where it is
 * @param lockPinned true: the column keeps its pin
 * @param tooltipField a field of the rows whose value is the cell's tooltip
 * @param headerTooltip plain text: the heading's tooltip
 * @param named19 whether the column wrote them at language level 1.9 or later, where the view carries the names of 1.9 ({@code showWhen},
 *     {@code fixedPlace}, {@code fixedPin}; {@link GridKeys#RENAMED_19})
 */
public record GridWords(String group, String columnGroupShow, Boolean movable, boolean lockPosition, boolean lockPinned, String tooltipField, String headerTooltip,
        boolean named19) {

    /** The words as read below level 1.9. */
    public GridWords(String group, String columnGroupShow, Boolean movable, boolean lockPosition, boolean lockPinned, String tooltipField, String headerTooltip) {
        this(group, columnGroupShow, movable, lockPosition, lockPinned, tooltipField, headerTooltip, false);
    }
}
