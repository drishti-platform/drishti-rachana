/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.compose;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * How a visual word of the passage becomes a panel of the analytic profile (LEVEL-1.6 2.14.3): the kind, the chart type, the wells the kind takes, and the
 * width in the 12-column grid. The one table; a word the composer does not know is a question, never a guess.
 */
final class Kinds {
    private Kinds() {}

    /** {@code kind} and {@code type} (null when the kind has none), {@code horizontal} for a bar, the wells the kind takes, the default {@code span}. */
    record Kind(String kind, String type, boolean horizontal, List<String> wells, int span) {}

    private static final List<String> CHART = List.of("axis", "legend", "split", "values", "details");
    private static final Map<String, Kind> BY_WORD;

    static {
        Map<String, Kind> b = new LinkedHashMap<>();
        b.put("bar", new Kind("chart", "bar", true, CHART, 6));
        b.put("column", new Kind("chart", "bar", false, CHART, 6));
        b.put("line", new Kind("chart", "line", false, CHART, 6));
        b.put("area", new Kind("chart", "area", false, CHART, 6));
        b.put("pie", new Kind("chart", "pie", false, CHART, 6));
        b.put("donut", new Kind("chart", "donut", false, CHART, 6));
        b.put("heatmap", new Kind("chart", "heatmap", false, CHART, 6));
        b.put("histogram", new Kind("histogram", null, false, List.of("values"), 6));
        b.put("scatter", new Kind("scatter", null, false, List.of("details", "legend", "x", "y", "size"), 6));
        b.put("treemap", new Kind("treemap", null, false, List.of("axis", "legend", "values"), 6));
        b.put("waterfall", new Kind("waterfall", null, false, List.of("axis", "values"), 6));
        b.put("map", new Kind("map", null, false, List.of("location", "details", "values", "legend"), 6));
        b.put("table", new Kind("table", null, false, List.of("columns"), 12));
        b.put("matrix", new Kind("pivot", null, false, List.of("rows", "columns", "values"), 12));
        b.put("card", new Kind("metric", null, false, List.of("values"), 3));
        b.put("kpi", new Kind("metric", null, false, List.of("values"), 3));
        b.put("gauge", new Kind("gauge", null, false, List.of("values"), 3));
        BY_WORD = java.util.Collections.unmodifiableMap(b);
    }

    /** The word that writes a panel's kind, type and direction (the first one written: card for a metric), or null. */
    static String wordOf(String kind, String type, boolean horizontal) {
        for (Map.Entry<String, Kind> e : BY_WORD.entrySet()) {
            Kind k = e.getValue();
            if (k.kind().equals(kind) && java.util.Objects.equals(k.type(), type) && k.horizontal() == horizontal) {
                return e.getKey();
            }
        }
        return null;
    }

    static Kind of(String word) {
        return BY_WORD.get(word);
    }

    /** The well a role goes to for this kind, or null when the kind has no place for it. */
    static String well(Kind k, String role) {
        if (k.kind().equals("table")) {
            return "columns";                                            // a table lists fields and measures together
        }
        if (k.wells().contains(role)) {
            return role;
        }
        return switch (role) {
            case "legend", "split", "details", "rows" -> k.wells().contains("axis") ? "axis" : k.wells().contains("details") ? "details" : null;
            case "columns" -> k.wells().contains("legend") ? "legend" : null;
            default -> null;
        };
    }
}
