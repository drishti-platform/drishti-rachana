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
 */
public record Column(String label, String bind, String fmt, String tone, boolean total, boolean link, String sub, java.util.Map<String, Object> route) {

    /** A column of level 1.4 before route links in cells: no route. */
    public Column(String label, String bind, String fmt, String tone, boolean total, boolean link, String sub) {
        this(label, bind, fmt, tone, total, link, sub, null);
    }

    /** A column of level 1.3 and before: one line per cell. */
    public Column(String label, String bind, String fmt, String tone, boolean total, boolean link) {
        this(label, bind, fmt, tone, total, link, null);
    }
}
