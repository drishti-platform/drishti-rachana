/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The report words of language level 1.7 (SPEC 2.15.9): what a painter draws of a figure, written by the server, named by one field or one word.
 * Names and closed lists only; the reading is in the parser, the writing in the binder, the drawing in a painter. Nothing here adds up a row in a
 * painter: {@code bar}, {@code heat} and {@code level} are computed over the rows sent, {@code goodWhen} turns the sign of a change into a tone on the server.
 *
 * <ul>
 *   <li>{@code metric}: {@code goodWhen: higher | lower} (which direction of the {@code delta} is good) and {@code spark} (an expression giving a list of numbers).</li>
 *   <li>{@code gauge}: {@code min}, {@code show: value | share} and {@code tone}.</li>
 *   <li>{@code table}: {@code totalFrom} (an expression giving the one row of totals); a table or ladder column: {@code bar}, {@code heat}, {@code icon}.</li>
 *   <li>{@code histogram}: {@code from}, {@code to}, {@code count}, three fields of the rows, each row one bin the server already computed.</li>
 * </ul>
 */
public final class Keys17 {

    private Keys17() {}

    /** The language level that brought them. */
    public static final String SINCE = "1.7";

    /** Which direction of a metric's delta is good. */
    public static final List<String> GOOD_WHEN = List.of("higher", "lower");

    /** What a gauge prints: the figure itself or its share of the span. */
    public static final List<String> SHOW = List.of("value", "share");

    /** The keys of a table or ladder column that level 1.7 added. */
    public static final List<String> COLUMN_KEYS = List.of("bar", "heat", "icon");

    /** The three fields of a binned histogram. */
    public static final List<String> BIN_FIELDS = List.of("from", "to", "count");

    private static final Pattern FIELD = Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,63}");

    /** The words of a key of this level as the schema and the key reference say them; null for any other option of {@code kind}. */
    public static String text(PanelKind kind, String option) {
        return switch (kind) {
            case METRIC -> switch (option) {
                case "goodWhen" -> "Which direction of the delta is good: higher (default) or lower; the server writes the delta's tone (ok or bad) from its sign (language 1.7)";
                case "valueIcon" -> "An expression giving the name of an icon (icons.yaml), read for the panel's row: the figure shows it beside the value (language 1.7); icon stays the panel's header icon";
                case "spark" -> "An expression giving a list of numbers: the line drawn small beside the figure (language 1.7)";
                default -> null;
            };
            case GAUGE -> switch (option) {
                case "min" -> "An expression for the figure at the start of the dial (default 0); the dial spans min to max (language 1.7)";
                case "show" -> "What the dial prints: share (default, the figure's share of the span, in fmt) or value (the figure, in fmt) (language 1.7)";
                case "tone" -> "The dial's tone: a tone word, or a template whose words are one; the server writes it, the painter adds no threshold of its own (language 1.7)";
                default -> null;
            };
            case TABLE -> "totalFrom".equals(option)
                    ? "An expression giving the one row of totals the server wrote: the columns marked total show its figures in their formats, in place of the sum of the rows (language 1.7)" : null;
            case TREE -> "toneBy".equals(option)
                    ? "The field of the node rows that holds each node's tone word (ok, warn, bad, ...), the server's conditional colour; sunburst and icicle modes (language 1.7)" : null;
            case HISTOGRAM -> switch (option) {
                case "from" -> "The field that holds a bin's lower edge: the rows are bins the server computed (with to and count; language 1.7)";
                case "to" -> "The field that holds a bin's upper edge (with from and count; language 1.7)";
                case "count" -> "The field that holds how many values fall in the bin (with from and to; language 1.7)";
                default -> null;
            };
            default -> null;
        };
    }

    /** The words of a column key of this level (table and ladder columns). */
    public static String columnText(String key) {
        return switch (key) {
            case "bar" -> "true: a data bar in the cell, the share of the column's largest absolute figure (the server writes it; table and ladder; language 1.7)";
            case "heat" -> "true: a colour scale, where the figure lies between the column's smallest and largest (the server writes it; table and ladder; language 1.7)";
            case "icon" -> "An expression giving the name of an icon (icons.yaml), read per row: the cell shows it (table and ladder; language 1.7)";
            default -> null;
        };
    }

    /**
     * What is wrong with the 1.7 words of a panel (its options as read, and its columns). Each entry is {@code {code, key, words}}; empty when it is right.
     * A word below level 1.7 is {@code RCH-2008}, reported by the reader, and never reaches here.
     */
    public static List<String[]> problems(PanelKind kind, Map<String, Object> options, List<Column> columns) {
        List<String[]> out = new ArrayList<>();
        boolean tables = kind == PanelKind.TABLE || kind == PanelKind.LADDER;
        for (Column c : columns) {
            if (!c.uses17()) {
                continue;
            }
            if (!tables) {
                out.add(new String[] {"RCH-2023", "columns", "'bar', 'heat' and 'icon' are keys of a table's or a ladder's columns, not of a '" + kind.id() + "' panel's"});
                break;
            }
            if (options.containsKey("children") || options.containsKey("levels")) {
                out.add(new String[] {"RCH-2023", "columns", "a column's 'bar', 'heat' and 'icon' are written over the rows of a flat table; this one has " + (options.containsKey("levels") ? "'levels'" : "'children'")});
                break;
            }
        }
        if (kind == PanelKind.TABLE && options.containsKey("totalFrom")) {
            if (columns.stream().noneMatch(Column::total)) {
                out.add(new String[] {"RCH-2022", "totalFrom", "option 'totalFrom' is the row of totals the server wrote: mark the columns that show a figure of it with total: true"});
            }
            if (options.containsKey("children") || options.containsKey("levels")) {
                out.add(new String[] {"RCH-2023", "totalFrom", "option 'totalFrom' is for a flat table, not one with 'children' or 'levels'"});
            }
        }
        if (kind == PanelKind.METRIC && options.containsKey("goodWhen")) {
            if (!options.containsKey("delta")) {
                out.add(new String[] {"RCH-2022", "goodWhen", "option 'goodWhen' says which direction of the delta is good: write 'delta' too"});
            }
            if (options.containsKey("deltaTone")) {
                out.add(new String[] {"RCH-2023", "deltaTone", "option 'deltaTone' and option 'goodWhen' both write the tone of the delta: write one"});
            }
        }
        if (kind == PanelKind.HISTOGRAM) {
            long named = BIN_FIELDS.stream().filter(options::containsKey).count();
            if (named > 0 && named < BIN_FIELDS.size()) {
                out.add(new String[] {"RCH-2022", BIN_FIELDS.stream().filter(options::containsKey).findFirst().orElse("from"),
                        "a histogram of bins the server computed needs 'from', 'to' and 'count' together"});
            }
            if (named > 0) {
                for (String f : BIN_FIELDS) {
                    if (options.containsKey(f) && !(options.get(f) instanceof String s && FIELD.matcher(s).matches())) {
                        out.add(new String[] {"RCH-2029", f, "option '" + f + "' of 'histogram' panels is a field name of the rows (such as lo), not '" + options.get(f) + "'"});
                    }
                }
                for (String f : List.of("value", "bins")) {
                    if (options.containsKey(f)) {
                        out.add(new String[] {"RCH-2023", f, "option '" + f + "' bins the rows in the painter's builder; with 'from', 'to' and 'count' the rows are already bins: write one way"});
                    }
                }
            }
        }
        return out;
    }
}
