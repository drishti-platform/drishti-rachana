/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The figure item of a chart's {@code y} and {@code secondary} at language level 1.8 (SPEC 2.16): a figure may be written as a mapping {@code { field, fmt }} instead of a field
 * name, so that two figures of one chart carry two formats. {@code fmt} names a format as the panel's own {@code fmt} does and wins over it for that figure;
 * a figure written as a name takes the panel's {@code fmt}, as before. The names only: the format is applied by the painter (axis, label and tooltip of the
 * series), which owns no other reading of it. Names and the reading of the item; the writing is the binder's ({@code Measure.fmt} of the contract, which
 * has carried a figure's format since contract 1.1).
 *
 * <p>A list of names alone is read exactly as before, at every level.
 */
public final class ChartFmt {

    private ChartFmt() {}

    /** The language level that brought it. */
    public static final String SINCE = "1.8";

    /** The keys of a figure item. */
    public static final List<String> KEYS = List.of("field", "fmt");

    /** The most figures of a chart's y (as for a list of names). */
    public static final int MAX_Y = 12;

    /** The text of the key in the schema and the key reference. */
    public static final String TEXT = "The figure or figures of the chart: a field name, or a list of 1 to " + MAX_Y + " items, each a field name or (language 1.8) { field, fmt }: "
            + "the figure's own format, which wins over the panel's fmt for that figure (axis, label and tooltip)";

    private static final Pattern FIELD = Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,63}");

    /** Whether {@code y} is a list that holds at least one item written as a mapping (the form of level 1.8). */
    public static boolean uses(Object y) {
        return y instanceof List<?> l && l.stream().anyMatch(i -> i instanceof Map<?, ?>);
    }

    /** Whether {@code option} of a chart takes the figure item at level 1.8: the figures of {@code y} and of {@code secondary} (the second axis of a combo). */
    public static boolean takes(String option) {
        return "y".equals(option) || ChartKeys.SECONDARY.equals(option);
    }

    /** The field name of each figure of {@code y}, whether written as names or as items; empty for anything else. */
    public static List<String> fields(Object y) {
        List<String> out = new ArrayList<>();
        if (y instanceof String s) {
            out.add(s);
        } else if (y instanceof List<?> l) {
            for (Object i : l) {
                out.add(i instanceof Map<?, ?> m ? String.valueOf(m.get("field")) : String.valueOf(i));
            }
        }
        return out;
    }

    /** The format a figure item writes, or null for a name or an item without one. */
    public static String fmtOf(Object item) {
        return item instanceof Map<?, ?> m && m.get("fmt") instanceof String f ? f : null;
    }

    /** What is wrong with a {@code y} written with items (the words of a problem, without the code), or empty when it is right. */
    public static Optional<String> problem(String what, Object y) {
        return problem(what, y, MAX_Y);
    }

    /** As {@link #problem(String, Object)} for a list of at most {@code max} figures (the second axis of a combo holds {@link ChartKeys#MAX_SECONDARY}). */
    public static Optional<String> problem(String what, Object y, int max) {
        if (!(y instanceof List<?> l) || l.isEmpty() || l.size() > max) {
            return Optional.of(what + " is a field name or a list of 1 to " + max + " items, each a field name or { field, fmt }, not '" + y + "'");
        }
        for (Object i : l) {
            if (i instanceof String s && FIELD.matcher(s).matches()) {
                continue;
            }
            if (i instanceof Map<?, ?> m && m.get("field") instanceof String f && FIELD.matcher(f).matches()
                    && m.keySet().stream().allMatch(k -> KEYS.contains(String.valueOf(k)))
                    && (m.get("fmt") == null || m.get("fmt") instanceof String fm && !fm.isBlank())) {
                continue;
            }
            return Optional.of(what + " holds a figure that is neither a field name nor { field, fmt } with a field name of the rows and a format name (the keys are "
                    + String.join(", ", KEYS) + ")");
        }
        return Optional.empty();
    }
}
