/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The values an option of a panel kind may take, where the kind restricts them: {@code agg: sum|count|avg|min|max}
 * on {@code pivot}, {@code layout: tree|force} on {@code graph}, {@code colors: gain-loss|theme} on {@code waterfall},
 * a whole {@code bins} count on {@code histogram}, a whole {@code limit} on {@code table}, {@code search} true or false,
 * {@code rows}, {@code each}, {@code nodes}, {@code edges} and {@code source} as expression text, {@code markdown} text
 * as text, {@code fields} ({@code kv}, {@code status}) and {@code series} ({@code area}) as lists,
 * {@code markers} as a list of mappings with a {@code value}. The parser reports a value outside them as
 * {@code RCH-2029}, so a Sutra is rejected before it meets data rather than drawing something unexpected.
 */
public final class PanelOptions {

    /** Aggregations a pivot computes over its rows. */
    public static final List<String> AGGREGATIONS = List.of("sum", "count", "avg", "min", "max");
    /** How a graph places its nodes. */
    public static final List<String> GRAPH_LAYOUTS = List.of("tree", "force");
    /**
     * How a waterfall colours its steps: {@code gain-loss} (the default) draws rises in the theme's good colour and falls
     * in its bad one (green and red); {@code theme} uses its positive and negative colours (blue and orange in most
     * themes, which colour-blind readers tell apart). Totals are neutral either way.
     */
    public static final List<String> WATERFALL_COLORS = List.of("gain-loss", "theme");
    /** How an hbar panel draws its rows: bars (the default), or a donut of each row's share of the total. */
    public static final List<String> BAR_SHAPES = List.of("bars", "donut");
    /** Language 1.1: how a tree panel draws its hierarchy. */
    public static final List<String> TREE_MODES = List.of("grid", "org", "sunburst", "icicle");
    /** Language 1.1: what a chart panel draws. */
    public static final List<String> CHART_TYPES = List.of("bar", "line", "area", "scatter", "pie", "donut", "heatmap", "histogram");
    /** Language 1.1: how a chart's rows are combined per category (the painter combines them). */
    /** A pivot panel's aggregations: the engine's, and (language 1.7) {@code none}, the rows being cells the server already worked out. */
    public static final List<String> PIVOT_AGGREGATIONS = List.of("sum", "count", "avg", "min", "max", "none");
    /** The aggregations a {@code dataset:} may ask of a column. */
    public static final List<String> DATASET_AGGREGATIONS = List.of("sum", "count", "min", "max", "avg", "first", "last", "distinct");
    /** Language 1.1: how a chart stacks its bars and areas. */
    public static final List<String> CHART_STACKS = List.of("sum", "percent");
    /** Language 1.1: the most rows a dataset panel sends, and the default. */
    public static final int MAX_DATASET_ROWS = 50_000;
    /** The most rows of a panel's dataset. */
    public static final int DATASET_ROWS = 10_000;
    /** A field name of the rows (a dataset panel's word options). */
    private static final java.util.regex.Pattern FIELD = java.util.regex.Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,63}");
    private static final Set<String> FIELD_OPTIONS = Ordered.set("node", "parent", "path", "label", "x", "by");
    /** Language 1.7: the chart keys that name one field of the rows ({@link ChartKeys}); the other dataset kinds take these words for other things. */
    private static final Set<String> CHART_FIELD_OPTIONS = Ordered.set("split", "highlight", "toneBy", "selected", ChartKeys.OUTLIERS, ChartKeys.COUNT);
    private static final Set<String> FIELD_LISTS = Ordered.set("rowKey", "group", "y", "bars");
    /** Language 1.2: the rows a live panel reads and follows at a time, and the default. */
    public static final int MAX_WINDOW = 5_000;
    /** The rows of a live table read at a time. */
    public static final int WINDOW = 200;
    /**
     * Language 1.2: how a live panel offers the host's guarded edit path (PROTOCOL 16 Writes): {@code none} (the default), {@code cells}
     * (in the grid's cells) or {@code beside} (a record panel beside the grid). The columns offered are those the table's schema lists under
     * {@code write} for the reader; a table without {@code write} stays read only.
     */
    public static final List<String> LIVE_EDITS = List.of("none", "cells", "beside");

    /**
     * Language 1.5 (SPEC 2.13.3): how a grid holds its rows, the panel key {@code row-model}. {@code columnar} (the default) holds them by column, {@code client}
     * as plain rows, {@code auto} decides from the data. Rows held by the server ({@code mode: server} of the entry) and a live table's window are the
     * data entry's to say, never a panel's, so {@code server} and {@code window} are not words of the key.
     */
    public static final List<String> ROW_MODELS = List.of("columnar", "client", "auto");
    /** The key of the row model (language 1.5). */
    public static final String ROW_MODEL = "row-model";

    /** The most bins a histogram may ask for. */
    public static final int MAX_BINS = 200;

    private static final Map<PanelKind, Map<String, List<String>>> CHOICES = Ordered.map(
            PanelKind.SPANS, Map.of("mode", List.of("tree", "gantt", "timeline")), PanelKind.SEQUENCE, Map.of("axis", List.of("time", "ordinal")),
            PanelKind.THREAD, Map.of("markup", List.of("plain", "basic")),
            PanelKind.PIVOT, Ordered.map("agg", AGGREGATIONS, "valuesOn", MatrixKeys.VALUES_ON, "subtotalsAt", MatrixKeys.SUBTOTALS_AT),
            PanelKind.GRAPH, Map.of("layout", GRAPH_LAYOUTS),
            PanelKind.WATERFALL, Map.of("colors", WATERFALL_COLORS), PanelKind.HBAR, Map.of("shape", BAR_SHAPES),
            PanelKind.TREE, Map.of("mode", TREE_MODES), PanelKind.LIVE, Map.of("edit", LIVE_EDITS), PanelKind.GRID, Map.of(ROW_MODEL, ROW_MODELS),
            PanelKind.CHART, Ordered.map("type", CHART_TYPES, "agg", DATASET_AGGREGATIONS, "stack", CHART_STACKS, "labelPosition", ChartLooks.POSITIONS,
                    "labelStyle", ChartLooks.LABEL_STYLES, "legend", ChartLooks.LEGENDS),
            PanelKind.METRIC, Map.of("goodWhen", Keys17.GOOD_WHEN), PanelKind.GAUGE, Map.of("show", Keys17.SHOW));
    private static final Map<PanelKind, Set<String>> BOOLEANS = Ordered.map(PanelKind.PIVOT, Ordered.set("heat", "totals", "stepped", "rowSubtotals", "columnSubtotals"),
            PanelKind.TABLE, Set.of("search"), PanelKind.LADDER, Set.of("search"), PanelKind.LINE, Set.of("step"),
            PanelKind.GRID, Set.of("search"), PanelKind.CHART, Ordered.set("horizontal", "labels", "smooth"), PanelKind.MAP, Set.of("drill"), PanelKind.LIVE, Ordered.set("search", "top"));
    /** Options that name a list (or one object) by an expression: a number, a truth value or a YAML list never is one. */
    private static final Set<String> LIST_EXPRESSIONS = Ordered.set("rows", "each", "nodes", "edges", "source", "children", "spark", "totalFrom", "totalsFrom");
    /** What {@code expand: all} stands for: levels of a tree shown open (more than any tree is deep). */
    public static final int EXPAND_ALL = 99;
    /** The most fields a pivot panel may group its rows by. */
    public static final int MAX_BY = 6;
    /** Options written as a YAML list of mappings, with the keys each item takes. */
    private static final Map<PanelKind, Map<String, String>> LISTS = Ordered.map(
            PanelKind.KV, Map.of("fields", "{ label, bind, fmt, tone }"),
            PanelKind.STATUS, Map.of("fields", "{ label, bind, fmt, tone }"),
            PanelKind.AREA, Map.of("series", "{ label, value, tone }"));
    private static final Set<String> MARKER_KEYS = Ordered.set("label", "value", "tone");

    /** The keys of a histogram marker (for the generated language files). */
    public static Set<String> markerKeys() {
        return MARKER_KEYS;
    }

    /** The words of a chart key of language level 1.7 (SPEC 2.15.8) as the schema and the key reference say them; null for any other option. */
    public static String chartKeyText(String option) {
        return switch (option) {
            case "secondary" -> "combo: the field, or the list of fields, drawn as lines on the second axis (language 1.7)";
            case "split" -> "The field whose values each get a small chart: small multiples, in the order of the rows (language 1.7)";
            case "highlight" -> "The field that holds, per row, the part of the first y that belongs to the linked selection: it is drawn over the whole, the whole fades (language 1.7)";
            case "toneBy" -> "The field that holds each mark's tone word (pos, neg, ok, warn, bad, muted, ...): the server's conditional colour (language 1.7)";
            case "selected" -> "The field that is true on each selected mark: the others fade (language 1.7)";
            case "last" -> ChartLast.TEXT;
            case "outliers" -> "box: the field that holds, per box, the list of values beyond the whiskers, as the server worked them out (language 1.8)";
            case "count" -> "box: the field that holds, per box, the number of values the box stands for; the tooltip says it (language 1.8)";
            case "bucket" -> "A chart that follows a live table: the width of one time bucket, such as 5s or 1m; the server combines the rows of a bucket with agg (language 1.8)";
            default -> ChartLooks.text(option);
        };
    }

    private PanelOptions() {}

    /** The allowed values of {@code option} on {@code kind}; empty when any text is accepted. */
    public static List<String> choices(PanelKind kind, String option) {
        return CHOICES.getOrDefault(kind, Map.of()).getOrDefault(option, List.of());
    }

    /** Why {@code value} is not valid for {@code option} of {@code kind} panels; empty when it is. */
    public static Optional<String> problem(PanelKind kind, String option, Object value) {
        String what = "option '" + option + "' of '" + kind.id() + "' panels";
        if (Panel.WHERE.equals(option) && !(value instanceof String)) {
            return Optional.of(what + " is a condition written as text (such as oneOf(@.leg, ctl.legs)), not '" + value + "'");
        }
        if (LIST_EXPRESSIONS.contains(option) && !(value instanceof String)) {
            return Optional.of(what + " is an expression written as text (such as $.cashflows), not '" + value + "'");
        }
        if (kind == PanelKind.MARKDOWN && option.equals("text") && !(value instanceof String)) {
            return Optional.of(what + " is text (a template with ${expression} parts), not '" + value + "'");
        }
        if (kind == PanelKind.TABLE && option.equals("limit") && !(value instanceof Long n && n >= 1 && n <= Integer.MAX_VALUE)
                && !(value instanceof String s && s.contains("ctl."))) {
            return Optional.of(what + " must be a whole number of rows, 1 or more (or an expression over a top-n control, ctl.top), not '" + value + "'");
        }
        if (option.equals("expand") && (kind == PanelKind.PIVOT || kind == PanelKind.TABLE || kind == PanelKind.LADDER)
                && !(value instanceof Long n && n >= 1 && n <= Integer.MAX_VALUE || "all".equals(value))) {
            return Optional.of(what + " must be a whole number of levels shown open, 1 or more, or all, not '" + value + "'");
        }
        if (kind == PanelKind.PIVOT && option.equals("across") && !(value instanceof List<?>) && !fieldName(value)) {
            return Optional.of(what + " must be a field name or a list of 0 to " + MatrixKeys.MAX_ACROSS + " field names, not '" + value + "'");
        }
        if (kind == PanelKind.PIVOT && option.equals("by") && !byFields(value)) {
            return Optional.of(what + " must be a field name or a list of 1 to " + MAX_BY + " field names, not '" + value + "'");
        }
        if (kind == PanelKind.METRIC && (value instanceof List<?> || value instanceof Map<?, ?>)) {
            return Optional.of(what + " is one value written as text (an expression for value and delta), not a list or a mapping");
        }
        String items = LISTS.getOrDefault(kind, Map.of()).get(option);
        if (items != null && !(value instanceof List<?>)) {
            return Optional.of(what + " must be a list of " + items + ", not '" + value + "'");
        }
        if (kind == PanelKind.MAP) {
            Optional<String> bad = mapProblem(what, option, value);
            if (bad.isPresent()) {
                return bad;
            }
        }
        if (kind == PanelKind.PIVOT && option.equals("agg") && "none".equals(value)) {
            return Optional.empty();                                          // language 1.7 (SPEC 2.15.10): the rows are the server's own cells; below 1.7 the reader refuses it
        }
        List<String> allowed = choices(kind, option);
        if (!allowed.isEmpty() && !allowed.contains(String.valueOf(value))) {
            return Optional.of("option '" + option + "' of '" + kind.id() + "' panels must be one of " + String.join(", ", allowed)
                    + ", not '" + value + "'");
        }
        if (FlowOptions.is(kind)) {
            Optional<String> flow = FlowOptions.problem(what, option, value);                 // language 1.3: field names and shaped values
            if (flow.isPresent()) {
                return flow;
            }
        }
        if (GridKeys.grid(kind) && (GridKeys.PANEL_KEYS.contains(option) || GridKeys.PANEL_KEYS_19.contains(option))) {                                 // language 1.7, SPEC 2.15.11
            return GridKeys.problem(option, value);
        }
        if (kind == PanelKind.GRID || kind == PanelKind.TREE || kind == PanelKind.CHART || kind == PanelKind.LIVE || FlowOptions.is(kind)) {
            Optional<String> bad = datasetProblem(kind, what, option, value);
            if (bad.isPresent()) {
                return bad;
            }
        }
        if (BOOLEANS.getOrDefault(kind, Set.of()).contains(option) && !(value instanceof Boolean)) {
            return Optional.of("option '" + option + "' of '" + kind.id() + "' panels must be true or false, not '" + value + "'");
        }
        if (kind == PanelKind.HISTOGRAM && option.equals("bins")
                && !(value instanceof Long n && n >= 1 && n <= MAX_BINS)) {
            return Optional.of("option 'bins' of 'histogram' panels must be a whole number from 1 to " + MAX_BINS + ", not '" + value + "'");
        }
        if (kind == PanelKind.TREEMAP && Ordered.set("label", "value", "group", "color").contains(option)
                && !(value instanceof String s && FIELD.matcher(s).matches())) {
            return Optional.of(what + " is a field name of the rows (such as exposure), not '" + value + "'");
        }
        if (kind == PanelKind.BULLET && option.equals("warnAt") && !(value instanceof Number && com.ash.drishtiplatform.rachana.el.Values.number(value) > 0 && com.ash.drishtiplatform.rachana.el.Values.number(value) <= 1)) {
            return Optional.of(what + " is the share of a bound where its warning zone starts, above 0 and at most 1 (such as 0.8), not '" + value + "'");
        }
        if (kind == PanelKind.BULLET && Ordered.set("value", "min", "limit", "lower", "upper").contains(option) && (value instanceof List<?> || value instanceof Map<?, ?>)) {
            return Optional.of(what + " is one value written as text (an expression), not a list or a mapping");
        }
        if (kind == PanelKind.LINE && option.equals("layers")) {
            return layers(what, value);
        }
        if (kind == PanelKind.LINE && option.equals("by") && !(value instanceof String s && FIELD.matcher(s).matches())) {
            return Optional.of(what + " is a field name of the rows whose values split the series (such as curve), not '" + value + "'");
        }
        if (kind == PanelKind.HISTOGRAM && option.equals("markers")) {
            return markers(value);
        }
        if ((kind == PanelKind.TABLE || kind == PanelKind.LADDER) && option.equals("levels")) {
            return levels(what, value);
        }
        if ((kind == PanelKind.TABLE || kind == PanelKind.LADDER) && Ordered.set("crumb", "root", "empty").contains(option) && !(value instanceof String)) {
            return Optional.of(what + " is text" + ("empty".equals(option) ? " (the words shown when there are no rows)" : " (an expression)") + ", not '" + value + "'");
        }
        return Optional.empty();
    }

    /** Language 1.1: the word options of the dataset kinds (grid, tree, chart). */
    private static Optional<String> datasetProblem(PanelKind kind, String what, String option, Object value) {
        if ((FIELD_OPTIONS.contains(option) || kind == PanelKind.CHART && CHART_FIELD_OPTIONS.contains(option) || kind == PanelKind.TREE && "toneBy".equals(option))
                && !(value instanceof String s && FIELD.matcher(s).matches()) && !(kind == PanelKind.CHART && "split".equals(option) && value instanceof Map)) {   // split: a field, or (language 1.8) a mapping read by ChartLooks
            return Optional.of(what + " is a field name of the rows (such as notional), not '" + value + "'");
        }
        if (kind == PanelKind.CHART && ChartFmt.takes(option) && ChartFmt.uses(value)) {                                              // language 1.8, SPEC 2.16: a figure { field, fmt }
            return ChartFmt.problem(what, value, "y".equals(option) ? ChartFmt.MAX_Y : ChartKeys.MAX_SECONDARY);
        }
        if (kind == PanelKind.CHART && "labelDensity".equals(option) && !(value instanceof Long n && n >= 1 && n <= ChartLooks.MAX_DENSITY)) {   // language 1.8, SPEC 2.16.5
            return Optional.of(what + " is a whole number from 1 to " + ChartLooks.MAX_DENSITY + " (the percent of points labelled), not '" + value + "'");
        }
        if (kind == PanelKind.CHART && ChartLooks.MAPPINGS.contains(option) && !(value instanceof Map)) {
            return Optional.of(ChartLooks.read(option, value).get(0)[1]);
        }
        if (kind == PanelKind.CHART && ChartKeys.BUCKET.equals(option) && !(value instanceof String)) {                              // language 1.8, SPEC 2.16.3: the duration is read by ChartKeys
            return Optional.of(what + " is a duration written as text (such as 5s or 1m), not '" + value + "'");
        }
        if ((FIELD_LISTS.contains(option) || kind == PanelKind.CHART && ChartKeys.SECONDARY.equals(option)) && !fieldList(value)) {
            return Optional.of(what + " is a field name or a list of field names, not '" + value + "'");
        }
        if ("dataset".equals(option) && !(value instanceof String s && s.matches("[A-Za-z0-9][A-Za-z0-9_.:-]{0,63}"))) {
            return Optional.of(what + " is the dataset's name (letters, digits, _ . : -), not '" + value + "'");
        }
        if ("sort".equals(option) && !sortList(value)) {
            return Optional.of(what + " is a field name, or a list of field names each optionally followed by ' desc' (such as 'notional desc'), not '"
                    + value + "'");
        }
        if ("window".equals(option) && !(value instanceof Long n && n >= 1 && n <= MAX_WINDOW)) {
            return Optional.of(what + " must be a whole number of rows from 1 to " + MAX_WINDOW + ", not '" + value + "'");
        }
        if ("limit".equals(option) && !(value instanceof Long n && n >= 1 && n <= MAX_DATASET_ROWS)) {
            return Optional.of(what + " must be a whole number of rows from 1 to " + MAX_DATASET_ROWS + ", not '" + value + "'");
        }
        if (("top".equals(option) && kind != PanelKind.LIVE || "bins".equals(option)) && !(value instanceof Long n && n >= 1 && n <= MAX_BINS)) {
            return Optional.of(what + " must be a whole number from 1 to " + MAX_BINS + ", not '" + value + "'");
        }
        if ("open".equals(option) && !(value instanceof Long n && n >= -1 && n <= 99)) {
            return Optional.of(what + " must be a whole number of levels shown open (-1 for all), not '" + value + "'");
        }
        if (Ordered.set("xLabel", "yLabel", "fmt", "empty").contains(option) && !(value instanceof String)) {
            return Optional.of(what + " is text, not '" + value + "'");
        }
        return Optional.empty();
    }

    private static boolean fieldList(Object value) {
        if (value instanceof String s) {
            return FIELD.matcher(s).matches();
        }
        return value instanceof List<?> l && !l.isEmpty() && l.size() <= 12 && l.stream().allMatch(x -> x instanceof String s && FIELD.matcher(s).matches());
    }

    private static boolean sortList(Object value) {
        List<?> l = value instanceof List<?> x ? x : List.of(value);
        return !l.isEmpty() && l.size() <= 6 && l.stream().allMatch(x -> x instanceof String s && s.matches("[A-Za-z_][A-Za-z0-9_]{0,63}( (asc|desc))?"));
    }

    /** Language 1.2: the most series of a line panel ({@code layers}, or the values of {@code by}). */
    public static final int MAX_SERIES = 12;
    /** Language 1.2: how a layer of a line panel is drawn. */
    public static final List<String> LAYER_MARKS = List.of("line", "bar", "area", "point");
    private static final Set<String> LAYER_KEYS = Ordered.set("y", "label", "mark", "tone", "axis");

    /** {@code layers:} of a line panel: 1 to {@link #MAX_SERIES} mappings, each { y (a field), label, mark, tone, axis (left, right) }. */
    private static Optional<String> layers(String what, Object value) {
        String shape = " must be a list of 1 to " + MAX_SERIES + " layers, each { y: <field>, label, mark: " + String.join(" | ", LAYER_MARKS)
                + ", tone, axis: left | right }";
        if (!(value instanceof List<?> list) || list.isEmpty() || list.size() > MAX_SERIES) {
            return Optional.of(what + shape);
        }
        for (Object o : list) {
            if (!(o instanceof Map<?, ?> m) || !(m.get("y") instanceof String y) || !FIELD.matcher(y).matches()
                    || !m.keySet().stream().allMatch(k -> LAYER_KEYS.contains(String.valueOf(k)))
                    || m.get("mark") != null && !LAYER_MARKS.contains(String.valueOf(m.get("mark")))
                    || m.get("axis") != null && !List.of("left", "right").contains(String.valueOf(m.get("axis")))
                    || m.get("label") != null && !(m.get("label") instanceof String) || m.get("tone") != null && !(m.get("tone") instanceof String)) {
                return Optional.of(what + shape + "; not '" + o + "'");
            }
        }
        return Optional.empty();
    }

    /** The most levels a table's rows may drill into. */
    public static final int MAX_LEVELS = 6;
    /** The keys of one level of {@code levels:}. */
    public static final Set<String> LEVEL_KEYS = Ordered.set("rows", "title", "crumb", "columns");
    private static final Set<String> LEVEL_COLUMN_KEYS = Ordered.set("label", "bind", "fmt", "tone", "total", "link");

    /**
     * {@code levels:} of a table or ladder: 1 to {@link #MAX_LEVELS} mappings, each with {@code rows} (an expression read with {@code @}
     * the row of the level above), an optional {@code title}, {@code crumb} and {@code columns} (as a table's: label, bind, fmt, tone,
     * total, link).
     */
    private static Optional<String> levels(String what, Object value) {
        if (!(value instanceof List<?> list) || list.isEmpty() || list.size() > MAX_LEVELS) {
            return Optional.of(what + " must be a list of 1 to " + MAX_LEVELS + " levels, each { rows, title, crumb, columns }");
        }
        for (Object o : list) {
            if (!(o instanceof Map<?, ?> m) || !(m.get("rows") instanceof String)) {
                return Optional.of(what + ": every level is a mapping with rows (an expression such as \"@.cashflows\"), title, crumb and columns");
            }
            for (Object k : m.keySet()) {
                if (!LEVEL_KEYS.contains(String.valueOf(k))) {
                    return Optional.of(what + ": a level takes rows, title, crumb and columns, not '" + k + "'");
                }
            }
            if (m.get("columns") != null && !(m.get("columns") instanceof List<?>)) {
                return Optional.of(what + ": the columns of a level are a list of { label, bind, fmt, tone, total }");
            }
            if (m.get("columns") instanceof List<?> cols) {
                for (Object c : cols) {
                    if (!(c instanceof Map<?, ?> cm) || !(cm.get("bind") instanceof String)
                            || !cm.keySet().stream().allMatch(k -> LEVEL_COLUMN_KEYS.contains(String.valueOf(k)))) {
                        return Optional.of(what + ": a column of a level is { label, bind, fmt, tone, total, link } with a bind");
                    }
                }
            }
        }
        return Optional.empty();
    }

    /** What a link template may hold: the country's ISO 3166-1 alpha-3 or alpha-2 code, or a region's ISO 3166-2 code. */
    public static final List<String> MAP_TOKENS = List.of("{iso3}", "{iso2}", "{code}");
    private static final Set<String> SHADE_KEYS = Ordered.set("kind", "field", "by", "fmt", "label");

    private static Optional<String> mapProblem(String what, String option, Object value) {
        switch (option) {
            case "highlight", "region" -> {
                if (!(value instanceof String)) {
                    return Optional.of(what + " is an expression written as text (such as $.iso3), not '" + value + "'");
                }
            }
            case "link" -> {
                if (!(value instanceof Map<?, ?> m) || !(m.get("kind") instanceof String) || !(m.get("id") instanceof String id)
                        || MAP_TOKENS.stream().noneMatch(id::contains) || !m.keySet().stream().allMatch(k -> "kind".equals(k) || "id".equals(k))) {
                    return Optional.of(what + " is { kind: <entity kind>, id: <template> } where the template holds one of " + String.join(", ", MAP_TOKENS)
                            + " (for example id: \"JUR-{iso3}\")");
                }
            }
            case "shade" -> {
                if (!(value instanceof Map<?, ?> m) || !(m.get("kind") instanceof String) || !(m.get("field") instanceof String)
                        || !m.keySet().stream().allMatch(k -> SHADE_KEYS.contains(String.valueOf(k)))) {
                    return Optional.of(what + " is { kind: <entity kind>, field: <expression>, by: <expression naming the country>, fmt, label }");
                }
            }
            default -> { }
        }
        return Optional.empty();
    }

    /** Whether {@code option} of {@code kind} panels is written as a list or a mapping (every other option is one value). */
    public static boolean takesContainer(PanelKind kind, String option) {
        return "columns".equals(option) || Panel.PIVOT.equals(option) || kind == PanelKind.CHART && (ChartLast.KEY.equals(option) || ChartLooks.MAPPINGS.contains(option) || "split".equals(option)) || "body".equals(option) || "panels".equals(option) || ("by".equals(option) || "across".equals(option) || "values".equals(option)) && kind == PanelKind.PIVOT
                || "markers".equals(option) && kind == PanelKind.HISTOGRAM
                || kind == PanelKind.MAP && ("link".equals(option) || "shade".equals(option)) || LISTS.getOrDefault(kind, Map.of()).containsKey(option);
    }

    private static boolean byFields(Object value) {
        if (value instanceof List<?> list) {
            return !list.isEmpty() && list.size() <= MAX_BY && list.stream().allMatch(PanelOptions::fieldName);
        }
        return fieldName(value);
    }

    private static boolean fieldName(Object v) {
        return v instanceof String s && !s.isBlank();
    }

    private static Optional<String> markers(Object value) {
        if (!(value instanceof List<?> list)) {
            return Optional.of("option 'markers' of 'histogram' panels must be a list of { label, value, tone }");
        }
        for (Object o : list) {
            if (!(o instanceof Map<?, ?> m) || m.get("value") == null) {
                return Optional.of("each histogram marker must be a mapping with a 'value' expression (and optionally 'label' and 'tone')");
            }
            for (Object k : m.keySet()) {
                if (!MARKER_KEYS.contains(String.valueOf(k))) {
                    return Optional.of("unknown key '" + k + "' in a histogram marker; expected label, value, tone");
                }
            }
        }
        return Optional.empty();
    }
}
