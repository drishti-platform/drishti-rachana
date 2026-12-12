/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The key {@code pivot} of a {@code live} or {@code grid} panel (language level 1.7, SPEC 2.15.8): the arrangement a reader may regroup, written as the
 * one {@link PivotSpec} of the {@code table} panel but only with the words the view carries: {@code fields, rows, columns, values, chart, heat}, or
 * {@code true}. {@code filters}, {@code mode} and {@code totals} belong to the pivot screen of a table (they are {@code RCH-2031} here); a field is a field of
 * the rows, never an expression; a value is shown as itself. A live panel follows a window of at most {@link PanelOptions#MAX_WINDOW} rows, so the pivot is
 * of the newest rows the window holds, never of the whole table. The server computes every number.
 */
public final class GridPivots {

    private GridPivots() {}

    /** The keys of the mapping. */
    public static final List<String> KEYS = List.of("fields", "rows", "columns", "values", "chart", "heat", GridKeys.COLUMN_TOTALS_KEY);

    /** The words of the key, for the schema and the key reference. */
    public static final String TEXT = "The arrangement a reader may regroup: true, or { fields, rows, columns, values, chart, heat } as the table's pivot (language 1.7). "
            + "A live panel pivots the window it follows (at most 5,000 rows), never the whole table; filters, mode and totals belong to the table's pivot screen";

    /** What is wrong with a written {@code pivot} of a live or grid panel; empty when it is right. */
    public static List<String> problems(Object raw, List<Column> columns) {
        List<String> out = new ArrayList<>();
        out.addAll(GridKeys.pivotProblems(raw));
        if (raw instanceof Map<?, ?> m) {
            for (Object k : m.keySet()) {
                String key = String.valueOf(k);
                if (!KEYS.contains(key) && PivotSpec.KEYS.contains(key)) {
                    out.add("'" + key + "' belongs to the pivot screen of a table, not to a live or grid pivot (which regroups the rows it holds); expected " + String.join(", ", KEYS));
                }
            }
        }
        PivotSpec.Parsed parsed = PivotSpec.parse(GridKeys.withoutColumnTotals(raw), PivotSpec.Mode.PANEL, PivotSpec.fromColumns(columns));
        out.addAll(parsed.problems());
        PivotSpec spec = parsed.spec();
        if (spec != null) {
            for (PivotSpec.Field f : spec.fields()) {
                if (spec.explicit() && !("@." + f.name()).equals(f.bind())) {
                    out.add("pivot field '" + f.name() + "' is a field of the rows: the server regroups the rows it holds, so a field with its own bind is not offered");
                }
            }
            for (PivotSpec.Value v : spec.values()) {
                if (!"value".equals(v.show())) {
                    out.add("pivot value '" + v.field() + "' is shown as itself (show: value); a share is the table pivot's");
                }
            }
        }
        return out;
    }
}
