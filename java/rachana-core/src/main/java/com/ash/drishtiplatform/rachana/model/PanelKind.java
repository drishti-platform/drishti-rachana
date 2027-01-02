/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * The panel kinds of the grammar. Each declares which options it requires and which it accepts,
 * so the validator can reject a Sutra before it ever meets data.
 */
public enum PanelKind {
    /** A record's fields as label and value. */
    KV(Set.of(), Ordered.set("rows", "columns", "fields")),
    /** Rows as a table. */
    TABLE(Set.of("rows"), Ordered.set("totalLabel", "totalFrom", "limit", "moreLabel", "link", "highlight", "search", "pivot", "children", "expand", "levels", "crumb", "root", "empty",
            "row-actions", "caption")),
    /** One tab for each item of {@code each}. */
    TABS(Set.of("each"), Ordered.set("tabTitle", "layout", "tabIcon")),
    /** A line chart. */
    LINE(Set.of(), Ordered.set("rows", "source", "x", "y", "mark", "footer", "unit", "fmt", "step", "values", "labels", "layers", "by")),
    /** A filled area over {@code x}. */
    AREA(Set.of("rows"), Ordered.set("x", "series", "limit", "limitLabel", "unit")),
    /** Bars, one per row; {@code shape: donut} draws the same rows as a ring of shares of their total. */
    HBAR(Set.of("rows"), Ordered.set("label", "value", "fmt", "tone", "shape")),
    /** Rows of labelled amounts, with a total. */
    LADDER(Set.of("rows"), Ordered.set("totalLabel", "highlight", "search", "pivot", "children", "expand", "levels", "crumb", "root", "empty", "row-actions", "caption")),
    /** The entity's links to others. */
    LINKS(Set.of(), Set.of()),
    /** Fields as status marks. */
    STATUS(Set.of(), Set.of("fields")),
    /** Where the data came from. */
    PROVENANCE(Set.of(), Set.of()),
    /** Text in Markdown. */
    MARKDOWN(Set.of("text"), Set.of()),
    /** One figure against a scale. */
    GAUGE(Set.of("value"), Ordered.set("max", "label", "fmt", "min", "show", "tone")),
    /** A grid of values over two axes (volatility surfaces, correlation matrices): heatmap, or 3D on request. */
    SURFACE(Ordered.set("rows", "y"), Ordered.set("fmt", "unit", "view")),
    /**
     * Ordered signed steps as floating bars (P&amp;L attribution): rises up, falls down, totals as full bars. Rises are
     * the theme's good colour and falls its bad one ({@code colors: gain-loss}, the default), or its positive and
     * negative ones ({@code colors: theme}, blue and orange, colour-blind friendly); totals are neutral.
     */
    WATERFALL(Set.of("rows"), Ordered.set("label", "value", "total", "sum", "fmt", "unit", "colors")),
    /** A distribution of numbers, binned on the server, with optional marker lines (VaR, ES, mean). */
    HISTOGRAM(Set.of("rows"), Ordered.set("value", "bins", "markers", "fmt", "unit", "from", "to", "count")),
    /** Two measures per row as points (risk against return), optionally sized and coloured by a group. */
    SCATTER(Ordered.set("rows", "x", "y"), Ordered.set("size", "label", "group", "fmt", "xFmt", "xLabel", "yLabel")),
    /** Open, high, low and close by date, with optional volume bars. */
    CANDLESTICK(Set.of("rows"), Ordered.set("x", "open", "high", "low", "close", "volume", "fmt", "unit")),
    /** Entities and the relations between them (a legal-entity hierarchy); a node that names an entity opens it. */
    GRAPH(Set.of("nodes"), Ordered.set("edges", "label", "group", "layout")),
    /** Dated events in order, each with a status tone and a short description. */
    TIMELINE(Set.of("rows"), Ordered.set("date", "label", "detail", "status", "tone")),
    /** A two-dimensional aggregate of the rows (by one field, across another) with totals and an optional heat scale. */
    PIVOT(Ordered.set("rows", "by", "across"), Ordered.set("value", "agg", "fmt", "tone", "heat", "totals", "expand", "values", "stepped", "valuesOn", "rowSubtotals", "columnSubtotals",
            "totalsFrom", "subtotalsAt")),
    /**
     * One large formatted, toned figure (a KPI tile), with an optional small change beside it ({@code delta}, with its own
     * format and tone), a {@code unit} and a {@code caption} under it.
     */
    METRIC(Set.of("value"), Ordered.set("label", "fmt", "tone", "delta", "deltaFmt", "deltaTone", "unit", "caption", "goodWhen", "spark", "valueIcon")),
    /**
     * A map of the world with a country highlighted ({@code highlight}) and a click on any country opening that country's entity
     * ({@code link}), optionally shaded by a field of every entity of a kind ({@code shade}); or, with {@code region}, the regions
     * of one country. Drawn from vendored Natural Earth shapes: nothing is fetched from outside.
     */
    MAP(Set.of(), Ordered.set("highlight", "region", "link", "shade", "fmt", "unit", "drill")),
    /**
     * Language 1.1 (ViewModel contract 1.1): the rows in a grid of typed columns, from a dataset the view carries. {@code columns} say
     * the fields (each column's {@code bind} read per row, raw; its {@code fmt} printed by the painter); without them every plain field
     * of the rows. {@code dataset} names it (panels naming one dataset share it), {@code rowKey} the fields that identify a row,
     * {@code group} and {@code sort} the grouping and order, {@code limit} the most rows sent (10,000; at most 50,000).
     */
    GRID(Set.of("rows"), Ordered.set("dataset", "rowKey", "group", "sort", "limit", "search", "empty", "bars", "row-model", "pivot", "rowNumbers", "floatingFilters", "pinRows", "statusPanels", "sideBar", "groupFooters", "grandTotalRow", "dir", "filterRow", "statusItems", "sidePanel", "grandTotalAt")),
    /**
     * Language 1.1: a hierarchy of the rows ({@code node} names a row's node, {@code parent} its parent or {@code path} its path); a
     * column's {@code fmt} formats its measure, and (level 1.2) {@code fmt} the measures whose column names none.
     */
    TREE(Ordered.set("rows", "node"), Ordered.set("parent", "path", "label", "mode", "open", "dataset", "rowKey", "limit", "fmt", "toneBy")),
    /** Language 1.1: a chart of the rows: {@code x}, the figures {@code y} (a field or a list), {@code by}, {@code agg}, {@code type}. */
    CHART(Ordered.set("rows", "x", "y"), Ordered.set("type", "by", "agg", "stack", "horizontal", "xLabel", "yLabel", "bins", "top", "fmt", "dataset",
            "rowKey", "limit", "secondary", "split", "highlight", "toneBy", "selected", "last", "labels", "smooth", "outliers", "count", "bucket",
            "labelDensity", "labelPosition", "labelStyle", "valueAxis", "categoryAxis", "legend", "tones")),
    /**
     * Language 1.2: a live table read a window at a time ({@code rows} names a {@code table} entry of {@code data:}). The view carries no
     * rows: the painter reads the first {@code window} rows (200; at most 5,000) in the panel's {@code sort} through the page's data client,
     * subscribes with that window and applies the patches as they come; {@code top} inserts new rows on top (a newest-first order).
     * {@code columns} each read one field ({@code bind: "@.qty"}); {@code bars} names the number fields drawn with a bar in the cell.
     */
    LIVE(Set.of("rows"), Ordered.set("dataset", "rowKey", "group", "sort", "search", "empty", "window", "top", "bars", "edit", "pivot", "rowNumbers", "floatingFilters", "pinRows", "statusPanels", "sideBar", "groupFooters", "grandTotalRow", "dir", "filterRow", "statusItems", "sidePanel", "grandTotalAt")),
    /** Language 1.2: rows as rectangles sized by {@code value}, nested by {@code group}, toned by the sign of {@code color}. */
    TREEMAP(Set.of("rows"), Ordered.set("label", "value", "group", "color", "fmt")),
    /**
     * Language 1.2: one figure on a band against a {@code limit} (one-sided, from {@code min}) or between {@code lower} and {@code upper}
     * (two-sided), with warning zones within {@code warnAt} (0.8) of a bound.
     */
    BULLET(Set.of("value"), Ordered.set("label", "fmt", "min", "limit", "lower", "upper", "warnAt", "tone", "caption")),
    /**
     * Language 1.2: a standalone form (its {@code form:}, required, with no {@code edit} or {@code new}): the fields drawn with Submit and
     * Cancel; {@code initial} maps a field to the expression of its starting value (over state and controls), {@code submitLabel} and
     * {@code cancelLabel} name the buttons; {@code on: { submit, cancel }} run only after the form's rules pass.
     */
    FORM(Set.of(), Ordered.set("initial", "submitLabel", "cancelLabel")),
    /**
     * Language 1.3: rows as spans of work (a tree of them, a Gantt chart or a timeline): {@code rowKey}, {@code start}, {@code end},
     * {@code parent}, {@code label}, {@code status}, {@code category}, {@code after} are field names; {@code measures} figures added up
     * the tree; {@code tones} a status word's tone.
     */
    SPANS(Ordered.set("rows", "rowKey", "start", "label"), Ordered.set("end", "parent", "status", "category", "after", "mode", "measures", "tones",
            "dataset", "limit", "empty", "where")),
    /** Language 1.3: messages between participants over a time or an ordinal axis ({@code from}, {@code to}, {@code at}, {@code label}). */
    SEQUENCE(Ordered.set("rows", "rowKey", "from", "at", "label"), Ordered.set("to", "category", "status", "critical", "axis", "participants",
            "statuses", "dataset", "limit", "empty", "where")),
    /** Language 1.3: a conversation: messages ({@code author}, {@code at}, {@code message}) grouped by {@code thread}. */
    THREAD(Ordered.set("rows", "rowKey", "author", "at", "message"), Ordered.set("thread", "role", "state", "labels", "markup", "states", "dataset",
            "limit", "empty", "where")),
    /** Language 1.3: cards ({@code card}) in the columns of {@code stages}, by the field {@code column}, optionally in {@code lane}s. */
    BOARD(Ordered.set("rows", "rowKey", "column", "card", "stages"), Ordered.set("lane", "chips", "measure", "fmt", "counts", "dataset", "limit",
            "empty", "where")),
    /**
     * Language 1.4 (SPEC 2.11.3): panels nested ({@code panels}), once, or once per element of {@code each} ({@code @} the element); its
     * {@code groupTitle} a template per element, {@code layout} {@code stack}, {@code columns} or {@code grid}, {@code limit} the elements kept.
     */
    GROUP(Set.of("panels"), Ordered.set("each", "groupTitle", "layout", "limit", "empty")),
    /** Language 1.4 (SPEC 2.11.4): a document: {@code text} is Markdown the server parses into blocks; {@code toc}, {@code level}. */
    PROSE(Set.of("text"), Ordered.set("toc", "level")),
    /** Language 1.4 (SPEC 2.11.7): a picture from a handle the host resolves ({@code src}), with its words ({@code alt}). */
    IMAGE(Ordered.set("src", "alt"), Ordered.set("caption", "fit", "link", "decorative")),
    /** Language 1.4 (SPEC 2.11.6): a state in words: {@code is} one word of a closed list, {@code text}; a heading, a code, a hint, links. */
    ALERT(Ordered.set("is", "text"), Ordered.set("heading", "code", "hint", "links")),
    /**
     * Language 1.4 (SPEC 2.11.14): a host kind, a module's own panel kind drawn by its own component. Never written as {@code host}: a panel
     * names the kind of the module's manifest ({@link HostKind}), whose options it takes; the view writes {@code kind: host}.
     */
    HOST(Set.of(), Set.of("alt")),
    /**
     * Language 1.10 (SPEC 2.18.5): a form in steps a reader walks through ({@code flow:} the form's grammar with its {@code steps}, required),
     * a draft and a status the server keeps; {@code initial}, {@code submitLabel}, {@code cancelLabel} as a form panel's.
     */
    FLOW(Set.of("flow"), Ordered.set("initial", "submitLabel", "cancelLabel")),
    /** The steps and state of a running job. */
    PROGRESS(Set.of("rows"), Ordered.set("steps", "cancel"));



    /** The language level that brought each kind not of level 1.0 (SUTRA_EXPANSION 6.2). */
    private static final java.util.Map<PanelKind, String> SINCE = Ordered.map(GRID, "1.1", TREE, "1.1", CHART, "1.1", LIVE, "1.2", TREEMAP, "1.2",
            BULLET, "1.2", FORM, "1.2", SPANS, "1.3", SEQUENCE, "1.3", THREAD, "1.3", BOARD, "1.3", GROUP, "1.4", PROSE, "1.4", IMAGE, "1.4", ALERT, "1.4", HOST, "1.4", FLOW, "1.10", PROGRESS, "1.13");

    /** The options a later level added to a kind of an earlier one, with that level: used below it they are {@code RCH-2008}. */
    private static final java.util.Map<PanelKind, java.util.Map<String, String>> OPTION_SINCE = Ordered.map(
            GRID, GridKeys.since(Ordered.map("bars", "1.2", "row-model", "1.5", "pivot", "1.7")), LIVE, GridKeys.since(Ordered.map("pivot", "1.7")), LINE, Ordered.map("layers", "1.2", "by", "1.2"), TREE, Ordered.map("fmt", "1.2", "toneBy", "1.7"),
            CHART, Ordered.map("secondary", "1.7", "split", "1.7", "highlight", "1.7", "toneBy", "1.7", "selected", "1.7", "last", "1.7", "labels", "1.7", "smooth", "1.7", "outliers", "1.8", "count", "1.8", "bucket", "1.8", "labelDensity", "1.8", "labelPosition", "1.8", "labelStyle", "1.8",
                    "valueAxis", "1.8", "categoryAxis", "1.8", "legend", "1.8", "tones", "1.8"), MAP, Ordered.map("drill", "1.8"),
            TABLE, Ordered.map("row-actions", "1.4", "caption", "1.4", "totalFrom", "1.7"), GAUGE, Ordered.map("min", "1.7", "show", "1.7", "tone", "1.7"),
            HISTOGRAM, Ordered.map("from", "1.7", "to", "1.7", "count", "1.7"), METRIC, Ordered.map("goodWhen", "1.7", "spark", "1.7", "valueIcon", "1.7"), LADDER, Ordered.map("row-actions", "1.4", "caption", "1.4"), TABS, java.util.Map.of("tabIcon", "1.4"),
            PIVOT, Ordered.map("values", "1.7", "stepped", "1.7", "valuesOn", "1.7", "rowSubtotals", "1.7", "columnSubtotals", "1.7", "totalsFrom", "1.7", "subtotalsAt", "1.7"));

    /** The options this kind accepts but does not require at a language level (a later level's option left out). */
    public Set<String> optional(String level) {
        Set<String> out = new java.util.TreeSet<>();
        for (String o : optional) {
            if (compareLevels(since(o), level) <= 0) {
                out.add(o);
            }
        }
        return out;
    }

    /** The language level that brought an option of this kind ({@link #since()} for the kind's own options). */
    public String since(String option) {
        return OPTION_SINCE.getOrDefault(this, java.util.Map.of()).getOrDefault(option, since());
    }

    /** The language level that brought this kind: {@code 1.0}, or {@code 1.1} for {@code grid}, {@code tree} and {@code chart}. */
    public String since() {
        return SINCE.getOrDefault(this, "1.0");
    }

    /** Whether the kind exists at this language level ({@code major.minor}). */
    public boolean at(String level) {
        return compareLevels(since(), level) <= 0;
    }

    /** The order of two language levels {@code 1.minor}. */
    public static int compareLevels(String a, String b) {
        return Integer.compare(minor(a), minor(b));
    }

    private static int minor(String level) {
        int dot = level == null ? -1 : level.indexOf('.');
        try {
            return dot < 0 ? 0 : Integer.parseInt(level.substring(dot + 1));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private final Set<String> required;
    private final Set<String> optional;

    PanelKind(Set<String> required, Set<String> optional) {
        this.required = required;
        this.optional = optional;
    }

    /** The options a panel of this kind must write. */
    public Set<String> required() {
        return required;
    }

    /** Options this kind accepts but does not require. */
    public Set<String> optional() {
        return optional;
    }

    /** Whether a panel of this kind takes the option. */
    public boolean accepts(String option) {
        return required.contains(option) || optional.contains(option) || ("source".equals(option) && readsData()) || Panel.WHEN.equals(option)
                || (Panel.WHERE.equals(option) && (required.contains("rows") || optional.contains("rows") || this == GROUP) && this != KV)
                || (Panel.ON_SELECT.equals(option) && (this == TABLE || this == LADDER || this == HBAR));
    }

    /**
     * Whether panels of this kind read the entity's data, and so may read a linked entity's instead ({@code source}):
     * every kind but {@code links} and {@code provenance} (which describe the view). A markdown panel reads data through
     * the {@code ${...}} parts of its text, so it may name a source too.
     */
    public boolean readsData() {
        return this != LINKS && this != PROVENANCE && this != HOST;
    }

    /** The word a Sutra writes in {@code kind:}. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The kind a Sutra's word names. */
    public static Optional<PanelKind> parse(String s) {
        for (PanelKind k : values()) {
            if (k.id().equals(s)) {
                return Optional.of(k);
            }
        }
        return Optional.empty();
    }
}
