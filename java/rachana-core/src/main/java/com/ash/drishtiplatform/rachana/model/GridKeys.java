/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The plain layout words of a grid or live panel at language level 1.7 (SPEC 2.15.11): where the columns sit, what a heading or a cell says on hover,
 * and which of the grid's own furniture is on. Names and closed lists only. Nothing here computes, applies a rule or writes: the grid's own model
 * draws every word, the server adds up no figure for them, and each key is the Elements grid's own word (one spelling from Sutra to painter).
 *
 * <ul>
 *   <li>column: {@code group}, {@code columnGroupShow}, {@code movable}, {@code lockPosition}, {@code lockPinned}, {@code tooltipField}, {@code headerTooltip};</li>
 *   <li>panel: {@code rowNumbers}, {@code floatingFilters}, {@code pinRows}, {@code statusPanels}, {@code sideBar}, {@code groupFooters},
 *       {@code grandTotalRow}, {@code dir};</li>
 *   <li>the {@code pivot} mapping: {@code columnTotals}.</li>
 * </ul>
 *
 * <p>Language level 1.9 (SPEC 2.17) gives seven of them clearer names ({@link #RENAMED_19}): {@code showWhen}, {@code fixedPlace}, {@code fixedPin},
 * {@code filterRow}, {@code statusItems}, {@code sidePanel} and {@code grandTotalAt}. The earlier spellings stay valid at every level; at 1.9 an
 * earlier spelling is a warning ({@code RCH-2049}) naming the new key, and both spellings written is {@code RCH-2050}. The parser reads either into the
 * key of the Sutra's level, so the view carries the names of 1.9 for a Sutra of 1.9 and the names of 1.7 below it.
 */
public final class GridKeys {

    private GridKeys() {}

    /** The language level that brought them. */
    public static final String SINCE = "1.7";

    /** The language level that gave seven of the keys clearer names. */
    public static final String SINCE_19 = "1.9";

    /** The earlier spelling of each renamed key and its name from level 1.9, in the order of the key reference. */
    public static final Map<String, String> RENAMED_19 = Ordered.map("columnGroupShow", "showWhen", "lockPosition", "fixedPlace",
            "lockPinned", "fixedPin", "floatingFilters", "filterRow", "statusPanels", "statusItems", "sideBar", "sidePanel", "grandTotalRow", "grandTotalAt");

    /** The column keys of level 1.9. */
    public static final List<String> COLUMN_KEYS_19 = List.of("showWhen", "fixedPlace", "fixedPin");

    /** The panel keys of level 1.9. */
    public static final List<String> PANEL_KEYS_19 = List.of("filterRow", "statusItems", "sidePanel", "grandTotalAt");

    /** The key of 1.7 that a key of 1.9 renames, or the key itself. */
    public static String earlier(String key) {
        for (Map.Entry<String, String> e : RENAMED_19.entrySet()) {
            if (e.getValue().equals(key)) {
                return e.getKey();
            }
        }
        return key;
    }

    /** The key a Sutra of {@code level19} (true: 1.9 or later) writes for {@code key}, read in either spelling. */
    public static String spelled(String key, boolean level19) {
        String old = earlier(key);
        return level19 ? RENAMED_19.getOrDefault(old, old) : old;
    }

    /** The keys of a grid or live column. */
    public static final List<String> COLUMN_KEYS = List.of("group", "columnGroupShow", "movable", "lockPosition", "lockPinned", "tooltipField", "headerTooltip");

    /** The boolean keys of a panel, written only when true. */
    public static final List<String> FLAGS = List.of("rowNumbers", "floatingFilters", "pinRows", "groupFooters");

    /** All the panel keys of this level. */
    public static final List<String> PANEL_KEYS = List.of("rowNumbers", "floatingFilters", "pinRows", "statusPanels", "sideBar", "groupFooters", "grandTotalRow", "dir");

    /** The three built-in status panels. */
    public static final List<String> STATUS_PANELS = List.of("rows", "selected", "filtered");

    /** The two built-in panes of the side bar. */
    public static final List<String> SIDE_PANES = List.of("columns", "filters");

    /** Where the grand row sits. */
    public static final List<String> GRAND_ROW = List.of("top", "bottom");

    /** The reading direction. */
    public static final List<String> DIR = List.of("ltr", "rtl", "auto");

    /** Where a pivot's column totals sit against their members. */
    public static final List<String> COLUMN_TOTALS = List.of("before", "after");

    /** The key of the pivot mapping. */
    public static final String COLUMN_TOTALS_KEY = "columnTotals";

    private static final Pattern FIELD = Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,63}");
    private static final Pattern FIELD_BIND = Pattern.compile("@\\.([A-Za-z_][A-Za-z0-9_]*)");

    /** {@code base} (option to the level that brought it) and the panel keys of this level, for the kind's option table. */
    static Map<String, String> since(Map<String, String> base) {
        Map<String, String> out = new java.util.LinkedHashMap<>(base);
        PANEL_KEYS.forEach(k -> out.put(k, SINCE));
        PANEL_KEYS_19.forEach(k -> out.put(k, SINCE_19));
        return out;
    }

    /** Whether {@code kind} is drawn by the grid ({@code grid}, {@code live}). */
    public static boolean grid(PanelKind kind) {
        return kind == PanelKind.GRID || kind == PanelKind.LIVE;
    }

    /** A column's field: the field its bind reads ({@code @.notional}), else its label in letters and digits, else {@code c<n>}. */
    public static String fieldName(Column col, int index) {
        Matcher m = col.bind() == null ? null : FIELD_BIND.matcher(com.ash.drishtiplatform.rachana.internal.CoreText.strip(col.bind()));
        if (m != null && m.matches()) {
            return m.group(1);
        }
        String label = col.label() == null ? "" : col.label().replaceAll("[^A-Za-z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (!label.isEmpty() && (label.charAt(0) >= 'A' && label.charAt(0) <= 'Z' || label.charAt(0) >= 'a' && label.charAt(0) <= 'z')) {
            return label.length() > 64 ? label.substring(0, 64) : label;
        }
        return "c" + (index + 1);
    }

    /** The words of a column key, for the schema and the key reference; null for any other key. */
    public static String columnText(String key) {
        if (COLUMN_KEYS_19.contains(key)) {
            return columnText(earlier(key)).replace("(grid and live; language 1.7)", "(grid and live; language 1.9)");
        }
        if (RENAMED_19.containsKey(key)) {
            return "The earlier spelling of " + RENAMED_19.get(key) + ", valid at every level (a warning at 1.9): " + columnWords(key);
        }
        return columnWords(key);
    }

    private static String columnWords(String key) {
        return switch (key) {
            case "group" -> "A heading text: columns of the same text, side by side, sit under one spanning heading (grid and live; language 1.7)";
            case "columnGroupShow" -> "open: shown only while the column's group is open; closed: only while it is closed; needs group (grid and live; language 1.7)";
            case "movable" -> "false: the column's heading cannot be dragged to another place (grid and live; language 1.7)";
            case "lockPosition" -> "true: the column stays where it is: not moved, not pinned, and no heading is dropped across it (grid and live; language 1.7)";
            case "lockPinned" -> "true: the column keeps its pin (grid and live; language 1.7)";
            case "tooltipField" -> "A field of the rows (another column's field) whose value is the cell's tooltip (grid and live; language 1.7)";
            case "headerTooltip" -> "Plain text shown on hover over the column's heading (grid and live; language 1.7)";
            default -> null;
        };
    }

    /** The words of a panel key, for the schema and the key reference; null for any other option. */
    public static String panelText(String option) {
        if (PANEL_KEYS_19.contains(option)) {
            return panelWords(earlier(option)).replace("(grid and live; language 1.7)", "(grid and live; language 1.9)");
        }
        if (RENAMED_19.containsKey(option)) {
            return "The earlier spelling of " + RENAMED_19.get(option) + ", valid at every level (a warning at 1.9): " + panelWords(option);
        }
        return panelWords(option);
    }

    private static String panelWords(String option) {
        return switch (option) {
            case "rowNumbers" -> "true: a narrow pinned column of row numbers (grid and live; language 1.7)";
            case "floatingFilters" -> "true: a row of small filter inputs under the headings, one per column (grid and live; language 1.7)";
            case "pinRows" -> "true: the reader may pin a row to the top or the bottom from the cell menu (grid and live; language 1.7)";
            case "statusPanels" -> "A list of the built-in panels in a line under the grid: rows, selected, filtered (grid and live; language 1.7)";
            case "sideBar" -> "true, or a list of the built-in panes of a bar at the right edge: columns, filters (grid and live; language 1.7)";
            case "groupFooters" -> "true: a footer row closes each open group, with the group's own figures; needs group (grid and live; language 1.7)";
            case "grandTotalRow" -> "top or bottom: the grand row, with the figures the grid's groups and total columns carry; the grid sums none of it; needs group or a total column (grid and live; language 1.7)";
            case "dir" -> "ltr, rtl or auto (default): the reading direction of the grid; auto follows the page (grid and live; language 1.7)";
            default -> null;
        };
    }

    /** The words of the pivot key {@code columnTotals}. */
    public static final String COLUMN_TOTALS_TEXT = "before or after (default): where the total column of a column group sits against its members (grid and live pivot; language 1.7)";

    /** What is wrong with the 1.7 layout words of one column's mapping; each entry is {@code {code, words}}. */
    public static List<String[]> columnProblems(Map<String, Object> written) {
        List<String[]> out = new ArrayList<>();
        Map<String, Object> raw = new java.util.LinkedHashMap<>();
        written.forEach((k, v) -> raw.put(earlier(k), v));                // a key of 1.9 is checked as the key it renames, and named as written
        int at = out.size();
        text(out, raw, "group");
        word(out, raw, "columnGroupShow", List.of("open", "closed"));
        if (raw.containsKey("movable") && !Boolean.FALSE.equals(raw.get("movable"))) {
            out.add(new String[] {"RCH-2029", "a column's movable is false (a column is movable unless it says so)"});
        }
        for (String k : List.of("lockPosition", "lockPinned")) {
            if (raw.containsKey(k) && !(raw.get(k) instanceof Boolean)) {
                out.add(new String[] {"RCH-2029", "a column's " + k + " is true or false"});
            }
        }
        if (raw.containsKey("tooltipField") && !(raw.get("tooltipField") instanceof String s && FIELD.matcher(s).matches())) {
            out.add(new String[] {"RCH-2029", "a column's tooltipField is a field name of the rows (such as note), not '" + raw.get("tooltipField") + "'"});
        }
        text(out, raw, "headerTooltip");
        for (int i = at; i < out.size(); i++) {
            for (String k : COLUMN_KEYS_19) {
                if (written.containsKey(k)) {
                    out.get(i)[1] = out.get(i)[1].replace("a column's " + earlier(k) + " ", "a column's " + k + " ");
                }
            }
        }
        return out;
    }

    private static void text(List<String[]> out, Map<String, Object> raw, String key) {
        if (raw.containsKey(key) && !(raw.get(key) instanceof String s && !s.isBlank() && s.length() <= 200 && !s.contains("${"))) {
            out.add(new String[] {"RCH-2029", "a column's " + key + " is plain text of at most 200 characters, not '" + raw.get(key) + "'"});
        }
    }

    private static void word(List<String[]> out, Map<String, Object> raw, String key, List<String> words) {
        if (raw.containsKey(key) && !words.contains(String.valueOf(raw.get(key)))) {
            out.add(new String[] {"RCH-2029", "a column's " + key + " is one of " + String.join(", ", words) + ", not '" + raw.get(key) + "'"});
        }
    }

    /** Reads the words of one column's mapping (already checked); null when it writes none. */
    public static GridWords read(Map<String, Object> raw) {
        return read(raw, false);
    }

    /** Reads the words of one column's mapping, written in either spelling; {@code level19}: the view carries the names of 1.9. */
    public static GridWords read(Map<String, Object> written, boolean level19) {
        Map<String, Object> raw = new java.util.LinkedHashMap<>();
        written.forEach((k, v) -> raw.putIfAbsent(earlier(k), v));
        if (COLUMN_KEYS.stream().noneMatch(raw::containsKey)) {
            return null;
        }
        return new GridWords(raw.get("group") instanceof String s ? s : null, raw.get("columnGroupShow") instanceof String s ? s : null,
                Boolean.FALSE.equals(raw.get("movable")) ? Boolean.FALSE : null, Boolean.TRUE.equals(raw.get("lockPosition")), Boolean.TRUE.equals(raw.get("lockPinned")),
                raw.get("tooltipField") instanceof String s ? s : null, raw.get("headerTooltip") instanceof String s ? s : null, level19);
    }

    /** Why {@code value} is not valid for the panel key {@code option}; empty when it is. */
    public static java.util.Optional<String> problem(String written, Object value) {
        String what = "option '" + written + "' of grid panels";
        String option = earlier(written);
        if (FLAGS.contains(option) && !(value instanceof Boolean)) {
            return java.util.Optional.of(what + " must be true or false, not '" + value + "'");
        }
        if ("grandTotalRow".equals(option) && !GRAND_ROW.contains(String.valueOf(value))) {
            return java.util.Optional.of(what + " must be one of " + String.join(", ", GRAND_ROW) + ", not '" + value + "'");
        }
        if ("dir".equals(option) && !DIR.contains(String.valueOf(value))) {
            return java.util.Optional.of(what + " must be one of " + String.join(", ", DIR) + ", not '" + value + "'");
        }
        if ("statusPanels".equals(option) && !words(value, STATUS_PANELS, false)) {
            return java.util.Optional.of(what + " is a list of " + String.join(", ", STATUS_PANELS) + " (each once), not '" + value + "'");
        }
        if ("sideBar".equals(option) && !Boolean.TRUE.equals(value) && !words(value, SIDE_PANES, false)) {
            return java.util.Optional.of(what + " is true or a list of " + String.join(", ", SIDE_PANES) + " (each once), not '" + value + "'");
        }
        return java.util.Optional.empty();
    }

    private static boolean words(Object value, List<String> allowed, boolean empty) {
        if (!(value instanceof List<?> l) || l.isEmpty() && !empty || l.size() > allowed.size()) {
            return false;
        }
        Set<String> seen = new java.util.LinkedHashSet<>();
        return l.stream().allMatch(x -> x instanceof String s && allowed.contains(s) && seen.add(s));
    }

    /** The side bar's panes as the view carries them: {@code true} is both. */
    public static List<String> sidePanes(Object value) {
        return Boolean.TRUE.equals(value) ? SIDE_PANES : value instanceof List<?> l ? l.stream().map(String::valueOf).toList() : null;
    }

    /** The status panels as a list, or null. */
    public static List<String> statusPanels(Object value) {
        return value instanceof List<?> l ? l.stream().map(String::valueOf).toList() : null;
    }

    /**
     * What is wrong with the 1.7 layout words of a grid or live panel that its own words do not say (a partner missing, a name that is no field, a key on
     * another kind). Each entry is {@code {code, key, words}}; empty when it is right.
     */
    public static List<String[]> problems(PanelKind kind, Map<String, Object> options, List<Column> columns) {
        List<String[]> out = new ArrayList<>();
        boolean any = columns.stream().anyMatch(c -> c.gw() != null);
        if (!grid(kind)) {
            if (any) {
                out.add(new String[] {"RCH-2023", "columns", "the column keys " + String.join(", ", COLUMN_KEYS) + " are keys of a grid's or a live panel's columns, not of a '" + kind.id() + "' panel's"});
            }
            return out;
        }
        List<String> fields = new ArrayList<>();
        for (int i = 0; i < columns.size(); i++) {
            fields.add(fieldName(columns.get(i), i));
        }
        for (Column c : columns) {
            GridWords w = c.gw();
            if (w == null) {
                continue;
            }
            if (w.columnGroupShow() != null && w.group() == null) {
                out.add(new String[] {"RCH-2022", "columns", "a column's " + (w.named19() ? "showWhen" : "columnGroupShow") + " says when it shows within its group: write 'group' on the column too"});
            }
            if (w.tooltipField() != null && !fields.contains(w.tooltipField())) {
                out.add(new String[] {"RCH-2029", "columns", "a column's tooltipField '" + w.tooltipField() + "' is not a field of this panel's columns (" + String.join(", ", fields) + ")"});
            }
        }
        List<String> group = options.get("group") instanceof String s ? List.of(s) : options.get("group") instanceof List<?> l ? l.stream().map(String::valueOf).toList() : List.of();
        String grand = options.containsKey("grandTotalAt") ? "grandTotalAt" : "grandTotalRow";
        if (Boolean.TRUE.equals(options.get("groupFooters")) && group.isEmpty()) {
            out.add(new String[] {"RCH-2022", "groupFooters", "option 'groupFooters' closes each open group: write 'group' too"});
        }
        if (options.containsKey(grand) && group.isEmpty() && columns.stream().noneMatch(Column::total)) {
            out.add(new String[] {"RCH-2022", grand, "option '" + grand + "' shows the figures of the groups and of the columns marked total: write 'group' or mark a column with total: true"});
        }
        return out;
    }

    /** A {@code pivot} mapping without {@code columnTotals} (the pivot screen of a table has no such word; the grid's pivot carries it beside the spec). */
    public static Object withoutColumnTotals(Object raw) {
        if (raw instanceof Map<?, ?> m && m.containsKey(COLUMN_TOTALS_KEY)) {
            Map<Object, Object> rest = new java.util.LinkedHashMap<>(m);
            rest.remove(COLUMN_TOTALS_KEY);
            return rest;
        }
        return raw;
    }

    /** What is wrong with the key {@code columnTotals} of a pivot mapping (a raw mapping); empty when it is right or absent. */
    public static List<String> pivotProblems(Object raw) {
        if (raw instanceof Map<?, ?> m && m.containsKey(COLUMN_TOTALS_KEY)) {
            List<String> out = new ArrayList<>();
            if (!COLUMN_TOTALS.contains(String.valueOf(m.get(COLUMN_TOTALS_KEY)))) {
                out.add("'columnTotals' of a pivot is one of " + String.join(", ", COLUMN_TOTALS) + ", not '" + m.get(COLUMN_TOTALS_KEY) + "'");
            } else if (m.get("columns") == null) {
                out.add("'columnTotals' places the total column of a column group: write 'columns' in the pivot too");
            }
            return out;
        }
        return List.of();
    }
}
