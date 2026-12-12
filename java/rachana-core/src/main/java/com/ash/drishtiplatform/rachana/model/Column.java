/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

/**
 * A table, ladder or kv column.
 *
 * @param label header text
 * @param bind Rachana-EL expression evaluated per row ({@code @} is the row)
 * @param fmt named format, or null
 * @param tone colouring rule, or null
 * @param total sum this column into the total row
 * @param link wrap the value as a link to another entity
 * @param sub a template: the cell's second line, read with {@code @} the row (language level 1.4, SPEC 2.11.11), or null
 * @param route a route link written as the column's {@code link} (language level 1.4, SPEC 2.11.8): {@code {route?, args?, target?, anchor?}},
 *     each argument an expression and the anchor a template, read with {@code @} the row; or null
 * @param bar a data bar in the cell: the server writes {@code Cell.bar}, 0 to 1, the share of the column's largest absolute figure (language level 1.7, SPEC 2.15.9)
 * @param heat a colour scale: the server writes {@code Cell.level}, 0 to 1, where the figure lies between the column's smallest and largest (language level 1.7)
 * @param icon an expression giving the name of an icon of {@code icons.yaml}, read per row: the server writes {@code Cell.icon} (language level 1.7), or null
 * @param gw the plain layout words of a grid or live column (language level 1.7, SPEC 2.15.11), or null
 */
public record Column(String label, String bind, String fmt, String tone, boolean total, boolean link, String sub, java.util.Map<String, Object> route,
        boolean bar, boolean heat, String icon, GridWords gw) {

    /** A column without the grid layout words. */
    public Column(String label, String bind, String fmt, String tone, boolean total, boolean link, String sub, java.util.Map<String, Object> route,
            boolean bar, boolean heat, String icon) {
        this(label, bind, fmt, tone, total, link, sub, route, bar, heat, icon, null);
    }

    /** A column of level 1.6 and before: no bar, no heat, no icon. */
    public Column(String label, String bind, String fmt, String tone, boolean total, boolean link, String sub, java.util.Map<String, Object> route) {
        this(label, bind, fmt, tone, total, link, sub, route, false, false, null);
    }

    /** Whether it writes a word of language level 1.7 (a bar, a heat scale or an icon). */
    public boolean uses17() {
        return bar || heat || icon != null;
    }

    /** A column of level 1.4 before route links in cells: no route. */
    public Column(String label, String bind, String fmt, String tone, boolean total, boolean link, String sub) {
        this(label, bind, fmt, tone, total, link, sub, null);
    }

    /** A column of level 1.3 and before: one line per cell. */
    public Column(String label, String bind, String fmt, String tone, boolean total, boolean link) {
        this(label, bind, fmt, tone, total, link, null);
    }
}
