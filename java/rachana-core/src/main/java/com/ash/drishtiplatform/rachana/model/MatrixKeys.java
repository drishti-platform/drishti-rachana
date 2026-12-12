/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The matrix words of the pivot panel at language level 1.7 (SPEC 2.15.10): what a pivot says about its layout, written by the server, drawn by a painter that adds
 * nothing up. The names are those of the analytic-format spec ({@code stepped}, {@code valuesOn}, {@code rowSubtotals}, {@code columnSubtotals}, {@code expand}) and of the
 * pivot's own words ({@code by}, {@code across}, {@code value}, {@code heat}, {@code totals}).
 *
 * <ul>
 *   <li>{@code by}: 1 to {@link PanelOptions#MAX_BY} fields down the side, {@code across}: 0 to {@value #MAX_ACROSS} fields across the top (a list; {@code []} none; below 1.7 one field).</li>
 *   <li>{@code values}: 1 to {@value #MAX_VALUES} figures of the rows, each {@code { field, label, fmt }}; in place of {@code value}.</li>
 *   <li>{@code agg: none}: the rows are cells the server already worked out (one row per cell); {@code totalsFrom} (an expression giving the totals rows) writes every subtotal
 *       and total, so the binder never adds a figure that does not add up.</li>
 *   <li>{@code stepped} (default true), {@code valuesOn: columns | rows} (default columns), {@code rowSubtotals} and {@code columnSubtotals} (default true).</li>
 * </ul>
 */
public final class MatrixKeys {

    private MatrixKeys() {}

    /** The language level that brought them. */
    public static final String SINCE = "1.7";

    /** The most fields across the top. */
    public static final int MAX_ACROSS = 2;

    /** The most figures in a cell's place. */
    public static final int MAX_VALUES = 8;

    /** Where the figures of several values go. */
    public static final List<String> VALUES_ON = List.of("columns", "rows");

    /** The keys of one item of {@code values}. */
    public static final List<String> VALUE_KEYS = List.of("field", "label", "fmt", "tone", "icon", "bar", "heat");

    /** The keys of an item of {@code values} that are text (the others, {@code bar} and {@code heat}, are {@code true} or {@code false}). */
    public static final List<String> VALUE_TEXT_KEYS = List.of("field", "label", "fmt", "tone", "icon");

    /** Where a group's figures sit in the tabular layout. */
    public static final List<String> SUBTOTALS_AT = List.of("top", "bottom");

    /** The pivot words that level 1.7 added. */
    public static final List<String> WORDS = List.of("values", "stepped", "valuesOn", "rowSubtotals", "columnSubtotals", "totalsFrom", "subtotalsAt");

    /** The words of a key of this level as the schema and the key reference say them; null for any other option of a pivot. */
    public static String text(String option) {
        return switch (option) {
            case "values" -> "The figures of a cell, 1 to " + MAX_VALUES + ": { field, label, fmt, tone, icon, bar, heat }, each field read per row (in place of value); with several, the columns repeat for each. "
                    + "tone: a tone word, or (agg: none) a template over the cell's own row whose words are one; icon: (agg: none) an expression over that row giving a name of icons.yaml; "
                    + "bar and heat: true writes the data bar and the colour scale of that figure over its leaf cells (language 1.7)";
            case "subtotalsAt" -> "top (default): a group's figures sit on its own line before its rows; bottom: on a line under its rows (the tabular layout; language 1.7)";
            case "stepped" -> "true (default): the nested rows are one indented column; false: a column for each level (language 1.7)";
            case "valuesOn" -> "columns (default): the figures of several values sit side by side under each column; rows: one line for each value under each row (language 1.7)";
            case "rowSubtotals" -> "false: a group row of nested rows shows no figures; default true: its subtotal, written by the server (language 1.7)";
            case "columnSubtotals" -> "false: no Total column; default true: each row's total across the columns, written by the server (language 1.7)";
            case "totalsFrom" -> "An expression giving the totals rows the server worked out: a row names the by fields (and the across fields) of the group it totals, the others left out, and holds the figures; with agg: none and totals on it is required (language 1.7)";
            default -> null;
        };
    }

    /** Whether a pivot's options use the matrix layout (a word of this level, {@code agg: none}, or {@code across} written as a list). */
    public static boolean uses(Map<String, Object> options) {
        return WORDS.stream().anyMatch(options::containsKey) || "none".equals(options.get("agg")) || options.get("across") instanceof List<?>;
    }

    /** The fields across the top of a pivot, outermost first (none for a pivot without), as written: one field or a list. */
    public static List<String> across(Map<String, Object> options) {
        Object a = options.get("across");
        if (a instanceof List<?> l) {
            return l.stream().map(String::valueOf).toList();
        }
        return a == null ? List.of() : List.of(String.valueOf(a));
    }

    /**
     * What is wrong with the matrix words of a pivot panel (its options as read). Each entry is {@code {code, key, words}}; empty when it is right. A word below
     * level 1.7 is {@code RCH-2008}, reported by the reader and never reaches here.
     */
    public static List<String[]> problems(Map<String, Object> options) {
        List<String[]> out = new ArrayList<>();
        Object across = options.get("across");
        if (across instanceof List<?> l && l.size() > MAX_ACROSS) {
            out.add(new String[] {"RCH-2029", "across", "option 'across' of 'pivot' panels is one field or a list of 0 to " + MAX_ACROSS + " fields, not " + l.size()});
        } else if (across instanceof List<?> l && !l.stream().allMatch(x -> x instanceof String s && !s.isBlank())) {
            out.add(new String[] {"RCH-2029", "across", "option 'across' of 'pivot' panels is a field name or a list of field names"});
        }
        if (options.containsKey("values")) {
            Object v = options.get("values");
            if (!(v instanceof List<?> items) || items.isEmpty() || items.size() > MAX_VALUES) {
                out.add(new String[] {"RCH-2029", "values", "option 'values' of 'pivot' panels is a list of 1 to " + MAX_VALUES + " items { field, label, fmt }"});
            } else {
                for (Object i : items) {
                    if (!(i instanceof Map<?, ?> m) || !(m.get("field") instanceof String s) || s.isBlank()
                            || m.keySet().stream().anyMatch(k -> !VALUE_KEYS.contains(String.valueOf(k)))
                            || m.entrySet().stream().anyMatch(e -> VALUE_TEXT_KEYS.contains(String.valueOf(e.getKey())) ? !(e.getValue() instanceof String) : !(e.getValue() instanceof Boolean))) {
                        out.add(new String[] {"RCH-2029", "values", "each item of 'values' is { field, label, fmt, tone, icon, bar, heat } with a field, the first five text and bar and heat true or false (the keys are "
                                + String.join(", ", VALUE_KEYS) + ")"});
                        break;
                    }
                    if (!"none".equals(options.get("agg")) && (((Map<?, ?>) i).get("icon") != null || ((Map<?, ?>) i).get("tone") instanceof String t && t.contains("${"))) {
                        out.add(new String[] {"RCH-2023", "values", "the 'icon' and a templated 'tone' of a figure read the cell's own row: they go with 'agg: none' (the engine's figures have no row)"});
                        break;
                    }
                }
            }
            if (options.containsKey("value")) {
                out.add(new String[] {"RCH-2023", "values", "option 'values' and option 'value' both say what is in a cell: write one"});
            }
            if (Boolean.TRUE.equals(options.get("heat")) && v instanceof List<?> items && items.size() > 1) {
                out.add(new String[] {"RCH-2023", "heat", "option 'heat' colours the cells of one scale; with several 'values' write one"});
            }
        }
        boolean none = "none".equals(options.get("agg"));
        boolean totals = !Boolean.FALSE.equals(options.get("totals"));
        if (none && !options.containsKey("value") && !options.containsKey("values")) {
            out.add(new String[] {"RCH-2022", "agg", "'agg: none' reads the figure of each row: write 'value' or 'values'"});
        }
        if (none && totals && !options.containsKey("totalsFrom")) {
            out.add(new String[] {"RCH-2022", "totalsFrom", "with 'agg: none' the server writes every total: write 'totalsFrom' (an expression giving the totals rows) or 'totals: false'"});
        }
        if (!none && options.containsKey("totalsFrom")) {
            out.add(new String[] {"RCH-2023", "totalsFrom", "option 'totalsFrom' is the server's own totals: it belongs with 'agg: none'"});
        }
        if (options.containsKey("subtotalsAt")) {
            if (SUBTOTALS_AT.contains(String.valueOf(options.get("subtotalsAt"))) && Boolean.FALSE.equals(options.get("rowSubtotals"))) {
                out.add(new String[] {"RCH-2023", "subtotalsAt", "option 'subtotalsAt' places a group's subtotals, and 'rowSubtotals: false' shows none: write one"});
            }
        }
        return out;
    }
}
