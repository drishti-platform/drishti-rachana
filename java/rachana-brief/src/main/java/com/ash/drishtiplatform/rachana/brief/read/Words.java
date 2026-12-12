/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.read;

import java.util.LinkedHashMap;
import java.util.Map;

/** The visual words of the passage grammar and what each means; the one table (the composer reads the word back from {@code want.visual}). */
final class Words {
    private Words() {}

    /** What a visual word says: the shape the person wants to see. */
    record Visual(String shape) {}

    static final Map<String, Visual> VISUALS;

    static {
        Map<String, Visual> b = new LinkedHashMap<>();
                for (String w : new String[] {"bar", "column"}) {
            b.put(w, new Visual("comparison"));
        }
        for (String w : new String[] {"line", "area"}) {
            b.put(w, new Visual("trend"));
        }
        for (String w : new String[] {"pie", "donut"}) {
            b.put(w, new Visual("share"));
        }
        b.put("scatter", new Visual("relation"));
        b.put("heatmap", new Visual("matrix"));
        b.put("treemap", new Visual("composition"));
        b.put("waterfall", new Visual("composition"));
        b.put("histogram", new Visual("distribution"));
        b.put("map", new Visual("geo"));
        b.put("table", new Visual("detail"));
        b.put("matrix", new Visual("matrix"));
        for (String w : new String[] {"card", "kpi", "gauge"}) {
            b.put(w, new Visual("headline"));
        }
        VISUALS = java.util.Collections.unmodifiableMap(b);
    }

    /** The role of the k-th field after "by" for a visual word. */
    static String role(String word, int k) {
        return switch (word) {
            case "table" -> "rows";
            case "matrix" -> k == 0 ? "rows" : k == 1 ? "columns" : "details";
            case "heatmap" -> k == 0 ? "axis" : "legend";
            case "map" -> k == 0 ? "location" : "details";
            case "scatter" -> "details";
            case "pie", "donut", "treemap" -> k == 0 ? "legend" : "details";
            default -> "axis";
        };
    }
}
