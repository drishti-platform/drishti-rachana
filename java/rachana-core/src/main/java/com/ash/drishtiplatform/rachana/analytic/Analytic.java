/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.analytic;

import com.ash.drishtiplatform.rachana.model.Ordered;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The words of the {@code analytic} profile (spec/1/LEVEL-1.6.md): its name, the level it ships at, its top-level, panel and control keys, its
 * well names and filter operators. Every name here has {@code since: 1.6}: below that level it is {@code RCH-2008}; in a host that does not
 * bring the profile it is {@code RCH-2060}, naming the profile. Constants only.
 */
public final class Analytic {

    private Analytic() {}

    /** The profile's name, as a host registers it ({@code Profile.named}). */
    public static final String NAME = "analytic";

    /** The words after a name in the {@code RCH-2060} of a host that has not loaded the profile. */
    public static final String MISSING = "belongs to the profile 'analytic' (a Sutra that reads a semantic model); this host has not loaded it";

    /** The language level that brings the profile (Rachana 1.7 ships it). */
    public static final String SINCE = "1.6";

    /** The top-level keys the profile adds, in the order the schema lists them. */
    public static final List<String> TOP_KEYS = List.of("model", "links", "perspective", "measures", "theme", "dates", "as-of", "selection", "filters",
            "bookmarks", "tablet", "tests", "board", "statement", "pages");

    /** The panel keys the profile adds (a panel with {@code wells} also takes {@code sort} and {@code limit} in their query meaning). */
    public static final Set<String> PANEL_KEYS = Ordered.set("wells", "filters", "hierarchy", "drill-to", "interacts", "tooltip", "format", "at", "model", "alt");

    /** The keys of a panel that mean something else on a panel without {@code wells}: with {@code wells} they are the query's. */
    public static final Set<String> QUERY_KEYS = Ordered.set("sort", "limit");

    /** The chart types the profile adds to Core's. */
    public static final List<String> CHART_TYPES = com.ash.drishtiplatform.rachana.model.ChartKeys.TYPES;

    /** The control kind the profile adds (a window of the business calendar, computed by the host). */
    public static final String RELATIVE_DATE = "relative-date";

    /** The control keys the profile adds. */
    public static final Set<String> CONTROL_KEYS = Ordered.set("field", "style", "scope", "sync", "field-parameter", "windows", "page");

    /** The effects the profile adds: go to a page of the same Sutra, apply a bookmark. */
    public static final Set<String> EFFECTS = Ordered.set("goto-page", "apply-bookmark");

    /** The compile result's key for the profile's reading of the controls (see {@link Prepass.Result#controls}). */
    public static final String CONTROLS = "$analytic-controls";

    /** The most pages a Sutra holds, and the most entries a well holds. */
    public static final int MAX_PAGES = 30;
    /** The most fields one well of an analytic panel holds. */
    public static final int MAX_WELL = 12;

    /** Every well name. */
    public static final List<String> WELLS = List.of("axis", "legend", "split", "rows", "columns", "details", "location", "latitude", "longitude", "key",
            "values", "secondary", "target", "x", "y", "size", "colour");

    /** The wells whose entries are model fields (the rest are measures). */
    public static final Set<String> FIELD_WELLS = Ordered.set("axis", "legend", "split", "rows", "columns", "details", "location", "latitude", "longitude", "key");

    /**
     * The wells each panel kind takes. A chart's {@code secondary} is only for {@code type: combo}. The entries of a table's or grid's
     * {@code columns} may be fields or measures: the host splits them by the model's kind ({@code classify} in the lowered query).
     */
    public static final Map<String, List<String>> KIND_WELLS = Ordered.map(
            "chart", List.of("axis", "legend", "split", "values", "secondary", "details"),
            "line", List.of("axis", "legend", "values"), "area", List.of("axis", "legend", "values"), "hbar", List.of("axis", "values"),
            "scatter", List.of("details", "legend", "x", "y", "size"), "histogram", List.of("values"), "waterfall", List.of("axis", "values"),
            "treemap", List.of("axis", "legend", "values"), "tree", List.of("axis", "values", "colour"),
            "metric", List.of("values", "target"), "gauge", List.of("values", "target"), "bullet", List.of("values", "target"),
            "pivot", List.of("rows", "columns", "values"), "table", List.of("columns"), "grid", List.of("columns"),
            "map", List.of("location", "latitude", "longitude", "details", "values", "legend"));

    /** The filter operators: the model query's comparisons, plus {@code top}. */
    public static final List<String> OPS = List.of("eq", "ne", "in", "not-in", "lt", "le", "gt", "ge", "between", "contains", "starts-with", "has",
            "any-of", "all-of", "is-null", "not-null", "top");

    /** The operators that take no value. */
    public static final Set<String> NO_VALUE_OPS = Ordered.set("is-null", "not-null");

    /** The selection modes of a document, and how a mark on one panel reaches another. */
    public static final List<String> SELECTIONS = List.of("single", "crossfilter");
    /** What a click on an analytic panel does to the others: {@code filter} leaves rows out, {@code highlight} marks them, {@code none} does nothing. */
    public static final List<String> INTERACTIONS = List.of("filter", "highlight", "none");

    /** The layouts of a page. */
    public static final List<String> PAGE_LAYOUTS = List.of("grid", "board", "statement");

    /** The scopes of a control: its choice reaches this page's panels, or every page's. */
    public static final List<String> SCOPES = List.of("page", "report");

    /** The styles of a list control. */
    public static final List<String> STYLES = List.of("list", "dropdown", "tiles");

    /** The relative windows a {@code relative-date} control may offer (names of the business calendar the host computes). */
    public static final Pattern WINDOW = Pattern.compile("[a-z][a-z0-9-]{0,39}");

    /** A page id; a bookmark or hierarchy name; a field of the model ({@code table.column}, any depth; spaces allowed as in a model's display names). */
    public static final Pattern PAGE_ID = Pattern.compile("[a-z][a-z0-9-]{0,63}");
    public static final Pattern LABEL = Pattern.compile("[^\\s][^\\n]{0,119}");
    public static final Pattern MODEL = Pattern.compile("(table:)?[A-Za-z][A-Za-z0-9_.-]{0,99}(@[0-9]+(\\.[0-9]+){0,2})?");
    public static final Pattern ISO_DATE = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}");
    public static final Pattern RELATIVE = Pattern.compile("[a-z][a-z0-9-]{0,39}");
}
