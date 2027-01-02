/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import com.ash.drishtiplatform.rachana.view.ViewModel.Cell;
import com.ash.drishtiplatform.rachana.view.ViewModel.LinkView;
import java.util.List;
import java.util.Map;

/** Kind-specific panel content. One record per panel kind (some kinds share one). */
public sealed interface PanelData {

    /** Label/value fields for {@code kv}, {@code status} and {@code provenance}. */
    record Fields(List<Cell> fields, @Include(Include.Rule.NON_NULL) String ev, @Include(Include.Rule.NON_EMPTY) Map<String, Object> set,
            @Include(Include.Rule.NON_EMPTY) Map<String, Object> on) implements PanelData {

        /** As it was before {@code on} (contract 1.2): {@code on} is the whole effect list a click on the mark runs (trigger to its effects, evaluated for the mark) when it holds more than state writes. */
        public Fields(List<Cell> fields, String ev, Map<String, Object> set) {
            this(fields, ev, set, null);
        }

        /** As it was before {@code set} (contract 1.2): {@code set} is what a point-click on the mark writes into the screen's state. */
        public Fields(List<Cell> fields, String ev) {
            this(fields, ev, null);
        }

        /** As it was before {@code ev} (contract 1.2): a record nobody clicks; {@code ev} is "0" on a panel that emits on point-click. */
        public Fields(List<Cell> fields) {
            this(fields, null);
        }
    }

    /**
     * {@code table} and {@code ladder}.
     *
     * @param columns header labels
     * @param numeric per column, whether it is right-aligned
     * @param rows the rows
     * @param total total row, or null
     * @param more "N more trades", or null
     * @param search the panel offers a filter box in its heading (Sutra option {@code search: false} turns it off)
     * @param pivot Pivot (the pivot screen) the Sutra opts into ({@code pivot:}): its fields and the arrangement it opens with; null without one
     * @param expand levels shown open at first (Sutra {@code expand}); present only on a tree, a table whose Sutra says {@code children}
     * @param levels the deeper levels a row drills into (Sutra {@code levels}): each level's title and columns; null for a plain table
     * @param root the first step of the breadcrumb (Sutra {@code root}, read against the document), or null
     * @param emptyLabel the words shown when there are no rows (Sutra {@code empty}), or null for the usual "No data available"
     * @param caption the table's own accessible caption, which may differ from the panel's title (Sutra {@code caption}, contract 1.5, SPEC 2.11.22), or null
     * @param rowActions the table declares row actions (Sutra {@code row-actions}) and no row carries any (no rows, or none of the viewer's): a painter
     *     draws the Actions column header all the same; left out when a row shows it
     */
    @Include(Include.Rule.NON_NULL)
    record Table(List<String> columns, List<Boolean> numeric, List<Row> rows, Row total, String more, boolean search,
            java.util.Map<String, Object> pivot, Integer expand, List<Level> levels, String root, String emptyLabel, String caption,
            @Include(Include.Rule.NON_DEFAULT) boolean rowActions) implements PanelData {

        /** A table without a caption and without declared row actions. */
        public Table(List<String> columns, List<Boolean> numeric, List<Row> rows, Row total, String more, boolean search,
                java.util.Map<String, Object> pivot, Integer expand, List<Level> levels, String root, String emptyLabel) {
            this(columns, numeric, rows, total, more, search, pivot, expand, levels, root, emptyLabel, null, false);
        }

        /** The same table with other rows (a viewer's answer, a cut for an older painter). */
        public Table withRows(List<Row> next) {
            return new Table(columns, numeric, next, total, more, search, pivot, expand, levels, root, emptyLabel, caption, rowActions);
        }

        /** Whether a row (or a row below it) carries actions: a painter can then see that the table has them. */
        public boolean rowsHaveActions() {
            return anyActions(rows);
        }

        private static boolean anyActions(List<Row> list) {
            for (Row r : list == null ? List.<Row>of() : list) {
                if (r != null && (r.actions() != null || anyActions(r.children()))) {
                    return true;
                }
            }
            return false;
        }

        /** The same table with a caption and the declaration of its row actions (contract 1.5). */
        public Table withDeclared(String nextCaption, boolean nextRowActions) {
            return new Table(columns, numeric, rows, total, more, search, pivot, expand, levels, root, emptyLabel, nextCaption, nextRowActions);
        }

        /** A table with no row actions, caption or footer extras. */
        public Table(List<String> columns, List<Boolean> numeric, List<Row> rows, Row total, String more, boolean search,
                java.util.Map<String, Object> pivot, Integer expand) {
            this(columns, numeric, rows, total, more, search, pivot, expand, null, null, null);
        }

        /** A searchable table with no pivot and nothing to expand. */
        public Table(List<String> columns, List<Boolean> numeric, List<Row> rows, Row total, String more) {
            this(columns, numeric, rows, total, more, true, null, null);
        }

        /** A table with no pivot and nothing to expand. */
        public Table(List<String> columns, List<Boolean> numeric, List<Row> rows, Row total, String more, boolean search) {
            this(columns, numeric, rows, total, more, search, null, null);
        }

        /** A table with nothing to expand. */
        public Table(List<String> columns, List<Boolean> numeric, List<Row> rows, Row total, String more, boolean search,
                java.util.Map<String, Object> pivot) {
            this(columns, numeric, rows, total, more, search, pivot, null);
        }
    }

    /**
     * One row of a table.
     * @param cells one per column
     * @param highlight draw this row highlighted
     * @param path document path of the row, for live patches
     * @param children the rows nested under this one (Sutra {@code children}), each with its own children; absent for a leaf
     * @param pick the value a click on the row sets in a control ({@code on-select}); absent when the panel does not select
     * @param crumb on a table with {@code levels}: the row's name in the breadcrumb ("Leg 2 · Float"), else absent
     * @param kidsTotal on a table with {@code levels}: the total row of the rows this one drills into, else absent
     * @param set what a click on the row writes into the screen's state (contract 1.2, I1 {@code set: { state, to }}): state id to the
     *     value, evaluated for this row; absent when the panel's {@code on: row-click} writes no state
     */
    record Row(List<Cell> cells, boolean highlight, String path, @Include(Include.Rule.NON_EMPTY) List<Row> children,
            @Include(Include.Rule.NON_NULL) String pick, @Include(Include.Rule.NON_NULL) String crumb,
            @Include(Include.Rule.NON_NULL) Row kidsTotal, @Include(Include.Rule.NON_NULL) String ev,
            @Include(Include.Rule.NON_EMPTY) Map<String, Object> set,
            @Include(Include.Rule.NON_EMPTY) Map<String, Object> on,
            @Include(Include.Rule.NON_EMPTY) List<Map<String, Object>> actions, @Include(Include.Rule.NON_NULL) String key) {

        /** A row without its key (contract 1.13 writes it only on a table or ladder that offers reorder or drag, or whose rows an each: sends). */
        public Row(List<Cell> cells, boolean highlight, String path, List<Row> children, String pick, String crumb, Row kidsTotal, String ev,
                Map<String, Object> set, Map<String, Object> on, List<Map<String, Object>> actions) {
            this(cells, highlight, path, children, pick, crumb, kidsTotal, ev, set, on, actions, null);
        }

        /** The same row with its key (contract 1.13, SPEC 2.21.9: the text the painter sends for a move, a reorder, a drag or a selection), or none. */
        public Row withKey(String next) {
            return new Row(cells, highlight, path, children, pick, crumb, kidsTotal, ev, set, on, actions, next);
        }

        /** A row of contract 1.4: no actions of its own. */
        public Row(List<Cell> cells, boolean highlight, String path, List<Row> children, String pick, String crumb, Row kidsTotal, String ev,
                Map<String, Object> set, Map<String, Object> on) {
            this(cells, highlight, path, children, pick, crumb, kidsTotal, ev, set, on, null);
        }

        /** The same row with other cells (a column's bar, colour scale or icon written into them, contract 1.7). */
        public Row withCells(List<Cell> next) {
            return new Row(next, highlight, path, children, pick, crumb, kidsTotal, ev, set, on, actions, key);
        }

        /** The same row with the actions kept for it (contract 1.5, SPEC 2.11.10: {@code row-actions}), or none (null or empty). */
        public Row withActions(List<Map<String, Object>> next) {
            return new Row(cells, highlight, path, children, pick, crumb, kidsTotal, ev, set, on, next == null || next.isEmpty() ? null : next, key);
        }

        /** As it was before {@code on} (contract 1.2): {@code on} is the whole effect list a click on the mark runs (trigger to its effects, evaluated for the mark) when it holds more than state writes. */
        public Row(List<Cell> cells, boolean highlight, String path, List<Row> children, String pick, String crumb, Row kidsTotal, String ev, Map<String, Object> set) {
            this(cells, highlight, path, children, pick, crumb, kidsTotal, ev, set, null);
        }

        /** A row that writes no state. */
        public Row(List<Cell> cells, boolean highlight, String path, List<Row> children, String pick, String crumb, Row kidsTotal, String ev) {
            this(cells, highlight, path, children, pick, crumb, kidsTotal, ev, null);
        }

        /** The same row writing {@code next} into the screen's state when clicked (none: null or empty). */
        public Row withSet(Map<String, Object> next) {
            return new Row(cells, highlight, path, children, pick, crumb, kidsTotal, ev, next, null, actions, key);   // as before contract 1.5: the set replaces the effect list
        }

        /** A row without an event key ({@code ev}: on a panel that emits on row-click, the row's place in the data, sent back by a click). */
        public Row(List<Cell> cells, boolean highlight, String path, List<Row> children, String pick, String crumb, Row kidsTotal) {
            this(cells, highlight, path, children, pick, crumb, kidsTotal, null);
        }

        /** A row with no extras beyond its children and pick value. */
        public Row(List<Cell> cells, boolean highlight, String path, List<Row> children, String pick) {
            this(cells, highlight, path, children, pick, null, null);
        }

        /** A row with no pick value. */
        public Row(List<Cell> cells, boolean highlight, String path, List<Row> children) {
            this(cells, highlight, path, children, null);
        }

        /** A row without children. */
        public Row(List<Cell> cells, boolean highlight, String path) {
            this(cells, highlight, path, null, null);
        }
    }

    /**
     * One level a table's rows drill into (Sutra {@code levels}).
     *
     * @param title what the rows of the level are ("Cash flows")
     * @param columns header labels of the level
     * @param numeric per column, whether it is right-aligned
     */
    record Level(String title, List<String> columns, List<Boolean> numeric) {}

    /**
     * {@code tabs}.
     *
     * @param layout {@code tabs} or {@code columns}
     * @param tabs one per element
     */
    record Tabs(String layout, List<Tab> tabs) implements PanelData {}

    /**
     * One tab of a tabs panel.
     * @param title the tab's heading
     * @param fields the tab's own fields (the tabs panel's {@code body})
     * @param panels the panels inside the tab ({@code panels:}), bound with {@code @} the tab's element; absent without any
     */
    record Tab(String title, List<Cell> fields, @Include(Include.Rule.NON_EMPTY) List<ViewModel.PanelView> panels,
            @Include(Include.Rule.NON_NULL) String icon) {

        /** No panels inside when null. */
        public Tab {
            panels = panels == null ? List.of() : panels;
        }

        /** A tab of contract 1.4: no icon. */
        public Tab(String title, List<Cell> fields, List<ViewModel.PanelView> panels) {
            this(title, fields, panels, null);
        }

        /** A tab with fields only. */
        public Tab(String title, List<Cell> fields) {
            this(title, fields, List.of());
        }
    }

    /**
     * {@code line} and {@code area}.
     *
     * @param x axis labels
     * @param series one or more series
     * @param mark x label to highlight, or null
     * @param markText caption for the mark ({@code 5Y point 3.60%}), or null
     * @param limit horizontal limit line value, or null
     * @param limitLabel caption for the limit
     * @param source the entity the points came from, or null
     * @param unit axis unit
     * @param step drawn as steps (a value holds until the next point: a notional schedule), or null for a plain line
     */
    @Include(Include.Rule.NON_NULL)
    record Chart(List<String> x, List<Series> series, String mark, String markText, Double limit, String limitLabel,
            LinkView source, String unit, Boolean step, @Include(Include.Rule.NON_EMPTY) List<String> ev,
            @Include(Include.Rule.NON_EMPTY) List<Map<String, Object>> set,
            @Include(Include.Rule.NON_EMPTY) List<Map<String, Object>> on) implements PanelData {

        /** As it was before {@code on} (contract 1.2): {@code on} is the whole effect list a click on the mark runs (trigger to its effects, evaluated for the mark) when it holds more than state writes. */
        public Chart(List<String> x, List<Series> series, String mark, String markText, Double limit, String limitLabel, LinkView source, String unit, Boolean step, List<String> ev, List<Map<String, Object>> set) {
            this(x, series, mark, markText, limit, limitLabel, source, unit, step, ev, set, null);
        }

        /** As it was before {@code set} (contract 1.2): beside {@code x}, what a point-click on each point writes into the screen's state. */
        public Chart(List<String> x, List<Series> series, String mark, String markText, Double limit, String limitLabel, LinkView source, String unit,
                Boolean step, List<String> ev) {
            this(x, series, mark, markText, limit, limitLabel, source, unit, step, ev, null);
        }


        /** A chart with no extra layers. */
        public Chart(List<String> x, List<Series> series, String mark, String markText, Double limit, String limitLabel, LinkView source, String unit) {
            this(x, series, mark, markText, limit, limitLabel, source, unit, null);
        }

        /** As it was before {@code ev} (contract 1.2): {@code ev}, beside {@code x}, is each point's row in the data on a panel that emits on point-click. */
        public Chart(List<String> x, List<Series> series, String mark, String markText, Double limit, String limitLabel, LinkView source, String unit,
                Boolean step) {
            this(x, series, mark, markText, limit, limitLabel, source, unit, step, null);
        }
    }

    /** One line or area of a chart, one value per {@code x}. */
    record Series(String label, List<Double> values, String tone, @Include(Include.Rule.NON_NULL) String mark,
            @Include(Include.Rule.NON_NULL) String axis, @Include(Include.Rule.NON_EMPTY) List<String> ev) {

        /**
         * A series of contract 1.0: a line on the left axis.
         *
         * <p>Contract 1.2 (a line panel's {@code layers} or {@code by}): {@code mark} {@code bar}, {@code area} or {@code point} (none: a
         * line), {@code axis} {@code right} (none: the left), {@code ev} beside {@code x} each point's row in the data (null where the
         * series has no point) on a panel split {@code by} a field that emits on point-click.
         */
        public Series(String label, List<Double> values, String tone) {
            this(label, values, tone, null, null, null);
        }
    }

    /** {@code hbar}: bars scaled to the largest absolute value. */
    @Include(Include.Rule.NON_NULL)
    record Bars(List<Bar> bars, String shape, String total) implements PanelData {

        /** Bars with no title column or footer. */
        public Bars(List<Bar> bars) {
            this(bars, null, null);
        }
    }

    /** One horizontal bar. */
    record Bar(String label, double value, String text, String tone, @Include(Include.Rule.NON_NULL) String ev,
            @Include(Include.Rule.NON_EMPTY) Map<String, Object> set,
            @Include(Include.Rule.NON_EMPTY) Map<String, Object> on) {

        /** As it was before {@code on} (contract 1.2): {@code on} is the whole effect list a click on the mark runs (trigger to its effects, evaluated for the mark) when it holds more than state writes. */
        public Bar(String label, double value, String text, String tone, String ev, Map<String, Object> set) {
            this(label, value, text, tone, ev, set, null);
        }

        /** A bar that writes no state ({@code set}: what a click on it writes into the screen's state, contract 1.2, I1). */
        public Bar(String label, double value, String text, String tone, String ev) {
            this(label, value, text, tone, ev, null);
        }

        /** The same bar writing {@code next} into the screen's state when clicked (none: null or empty). */
        public Bar withSet(Map<String, Object> next) {
            return new Bar(label, value, text, tone, ev, next);
        }

        /** A bar without an event key ({@code ev}: on an hbar that emits on bar-click, the bar's row in the data). */
        public Bar(String label, double value, String text, String tone) {
            this(label, value, text, tone, null);
        }
    }

    /** {@code links}. */
    record Links(List<LinkItem> links) implements PanelData {}

    /**
     * A link from the record to another, as a links panel shows it.
     * @param label {@code Netting set}
     * @param text the target id or name
     * @param link the target
     * @param badge short summary from the target ({@code EE 4.1m})
     * @param status {@code resolved}, {@code pending} or {@code missing}
     */
    record LinkItem(String label, String text, LinkView link, String badge, String status) {}

    /** {@code markdown}. */
    record Text(String text) implements PanelData {}

    /**
     * {@code surface}: {@code z[row][column]} over {@code x} (the columns' labels) and {@code y} (one per row);
     * null where the document has no number. {@code view} is {@code heatmap} (default) or {@code 3d}. On a panel that emits on point-click
     * (contract 1.2) {@code ev}, {@code set} and {@code on} lie beside {@code z}: each point's place among the marks (row by row:
     * {@code row * x.size() + column}; null where there is no number), what a click writes into the state, and its whole effect list.
     */
    @Include(Include.Rule.NON_NULL)
    record Surface(List<String> x, List<String> y, List<List<Double>> z, Double min, Double max, String fmt, String unit, String view,
            List<List<String>> ev, List<List<Map<String, Object>>> set, List<List<Map<String, Object>>> on) implements PanelData {

        /** A surface without labels for its axes. */
        public Surface(List<String> x, List<String> y, List<List<Double>> z, Double min, Double max, String fmt, String unit, String view) {
            this(x, y, z, min, max, fmt, unit, view, null, null, null);
        }
    }

    /**
     * {@code metric}: one headline figure.
     *
     * @param value the figure (its label is the panel's {@code label})
     * @param delta the change against a previous value, or null
     * @param unit a short unit, or null
     * @param caption small text under the figure, or null
     * @param spark the figure's series, in order, drawn as a small line beside it (Sutra {@code spark}, contract 1.7, SPEC 2.15.9), or none
     */
    record Metric(Cell value, Cell delta, String unit, String caption, @Include(Include.Rule.NON_NULL) String ev, @Include(Include.Rule.NON_EMPTY) Map<String, Object> set,
            @Include(Include.Rule.NON_EMPTY) Map<String, Object> on, @Include(Include.Rule.NON_EMPTY) List<Double> spark) implements PanelData {

        /** A metric of contract 1.6: no series. */
        public Metric(Cell value, Cell delta, String unit, String caption, String ev, Map<String, Object> set, Map<String, Object> on) {
            this(value, delta, unit, caption, ev, set, on, null);
        }

        /** This metric as a painter of contract 1.6 draws it: no series, no icon. */
        public Metric forPainter16() {
            boolean icon = value != null && value.uses17();
            return (spark == null || spark.isEmpty()) && !icon ? this : new Metric(icon ? value.with17(null, null, null) : value, delta, unit, caption, ev, set, on, null);
        }

        /** As it was before {@code on} (contract 1.2): {@code on} is the whole effect list a click on the mark runs (trigger to its effects, evaluated for the mark) when it holds more than state writes. */
        public Metric(Cell value, Cell delta, String unit, String caption, String ev, Map<String, Object> set) {
            this(value, delta, unit, caption, ev, set, null);
        }

        /** As it was before {@code set} (contract 1.2): {@code set} is what a point-click on the mark writes into the screen's state. */
        public Metric(Cell value, Cell delta, String unit, String caption, String ev) {
            this(value, delta, unit, caption, ev, null);
        }

        /** As it was before {@code ev} (contract 1.2): a figure nobody clicks; {@code ev} is "0" on a panel that emits on point-click. */
        public Metric(Cell value, Cell delta, String unit, String caption) {
            this(value, delta, unit, caption, null);
        }
    }

    /**
     * {@code map}: the world, or one country's regions, with a place highlighted, shaded by a measure, and clickable.
     *
     * @param mode {@code world} or {@code region}
     * @param highlight the country to highlight as the document names it (an ISO code or a name), or null
     * @param region for {@code region} mode, the country whose regions are drawn, as the document names it
     * @param link what a click opens, or null when the map is only a picture
     * @param shade the per-country figures that colour the map, or null
     * @param unit the unit of the figures, or null
     * @param points places drawn as bubbles over the map (contract 1.1), left out when there are none
     * @param drill whether a click on a shaded country zooms to it and draws a crumb back (contract 1.8, SPEC 2.16.1); the painter asks and computes nothing
     */
    @Include(Include.Rule.NON_NULL)
    record GeoMap(String mode, String highlight, String region, GeoLink link, GeoShade shade, String unit,
            @Include(Include.Rule.NON_EMPTY) List<GeoPoint> points, @Include(Include.Rule.NON_DEFAULT) boolean drill) implements PanelData {

        /** A map without points (contract 1.0). */
        public GeoMap(String mode, String highlight, String region, GeoLink link, GeoShade shade, String unit) {
            this(mode, highlight, region, link, shade, unit, null, false);
        }

        /** A map before {@code drill} (contract 1.1). */
        public GeoMap(String mode, String highlight, String region, GeoLink link, GeoShade shade, String unit, List<GeoPoint> points) {
            this(mode, highlight, region, link, shade, unit, points, false);
        }

        /** The map as a painter of contract 1.7 draws it: no {@code drill}, and no shade item whose code is a region code (ISO 3166-2 such as `AU-NSW`, SPEC 2.16.2). */
        public GeoMap forPainter17() {
            if (!drill) {
                return this;
            }
            GeoShade s = shade;
            if (s != null && s.items() != null && s.items().stream().anyMatch(i -> isRegionCode(i))) {
                s = new GeoShade(s.label(), s.unit(), s.items().stream().filter(i -> !isRegionCode(i)).toList(), s.note());
            }
            return new GeoMap(mode, highlight, region, link, s, unit, points, false);
        }

        private static boolean isRegionCode(ShadeItem i) {
            return i != null && i.code() != null && i.code().matches("[A-Za-z]{2}-[A-Za-z0-9]{1,3}");
        }
    }

    /**
     * A place drawn as a bubble over a map (contract 1.1): where it is, its figure (the bubble's size) and the figure's text.
     *
     * @param label its name (the bubble's tooltip)
     * @param lat its latitude in degrees
     * @param lon its longitude in degrees
     * @param value its figure (sizes the bubble), or none
     * @param text the figure as the reader reads it, or none
     * @param tone its tone, or none
     * @param link what a click opens, or none
     */
    @Include(Include.Rule.NON_DEFAULT)
    record GeoPoint(String label, @Include(Include.Rule.ALWAYS) double lat, @Include(Include.Rule.ALWAYS) double lon, Double value, String text, String tone, LinkView link) {}

    /**
     * What a click on the map opens.
     *
     * @param kind the entity kind
     * @param template the id template ({@code JUR-{iso3}})
     * @param codes the codes (of the template's token) for which an entity exists: the others are not clickable
     * @param note why nothing is clickable (no access to the kind, or none listed), or null
     */
    @Include(Include.Rule.NON_NULL)
    record GeoLink(String kind, String template, List<String> codes, String note) {}

    /**
     * The figures that shade a map.
     *
     * @param label the legend's title
     * @param items one figure per place that has one
     * @param note why the map is not shaded (masked, no access, not read in time), or null
     */
    @Include(Include.Rule.NON_NULL)
    record GeoShade(String label, String unit, List<ShadeItem> items, String note) {}

    /** One place's figure: its code, the number and the formatted text. */
    record ShadeItem(String code, double value, String text) {}

    /**
     * {@code gauge}: one figure on a dial from {@code min} to {@code max}.
     *
     * @param min the figure at the start of the dial (Sutra {@code min}, contract 1.7, SPEC 2.15.9), or none (0)
     * @param tone the dial's tone, as the server wrote it (Sutra {@code tone}, contract 1.7): a painter adds no threshold of its own when it is present; or none
     */
    record Gauge(double value, double max, String text, String label, @Include(Include.Rule.NON_NULL) String ev, @Include(Include.Rule.NON_EMPTY) Map<String, Object> set,
            @Include(Include.Rule.NON_EMPTY) Map<String, Object> on, @Include(Include.Rule.NON_NULL) Double min, @Include(Include.Rule.NON_NULL) String tone) implements PanelData {

        /** A gauge of contract 1.6: from 0, and the painter's own colour. */
        public Gauge(double value, double max, String text, String label, String ev, Map<String, Object> set, Map<String, Object> on) {
            this(value, max, text, label, ev, set, on, null, null);
        }

        /** Whether it uses a word of contract 1.7: a start of the dial or a tone. */
        public boolean uses17() {
            return min != null || tone != null;
        }

        /** This gauge as a painter of contract 1.6 draws it: from 0, in its own colour. */
        public Gauge forPainter16() {
            return uses17() ? new Gauge(value, max, text, label, ev, set, on, null, null) : this;
        }

        /** As it was before {@code on} (contract 1.2): {@code on} is the whole effect list a click on the mark runs (trigger to its effects, evaluated for the mark) when it holds more than state writes. */
        public Gauge(double value, double max, String text, String label, String ev, Map<String, Object> set) {
            this(value, max, text, label, ev, set, null);
        }

        /** As it was before {@code set} (contract 1.2): {@code set} is what a point-click on the mark writes into the screen's state. */
        public Gauge(double value, double max, String text, String label, String ev) {
            this(value, max, text, label, ev, null);
        }

        /** As it was before {@code ev} (contract 1.2): a gauge nobody clicks; {@code ev} is "0" on a panel that emits on point-click. */
        public Gauge(double value, double max, String text, String label) {
            this(value, max, text, label, null);
        }
    }

    /**
     * {@code waterfall}: ordered steps as floating bars.
     *
     * @param steps in order; a total step is drawn from zero
     * @param unit axis unit, or null
     */
    @Include(Include.Rule.NON_NULL)
    record Waterfall(List<Step> steps, String unit) implements PanelData {}

    /**
     * One step of a waterfall.
     * @param label {@code Carry}
     * @param value the signed contribution, or the level of a total
     * @param from where the bar starts (the running total before a contribution, zero for a total)
     * @param to where the bar ends (the running total after it)
     * @param text the value formatted
     * @param tone {@code pos} (up), {@code neg} (down) or {@code link} (a total)
     * @param total drawn as a full bar from zero
     */
    record Step(String label, double value, double from, double to, String text, String tone, boolean total, @Include(Include.Rule.NON_NULL) String ev,
            @Include(Include.Rule.NON_EMPTY) Map<String, Object> set,
            @Include(Include.Rule.NON_EMPTY) Map<String, Object> on) {

        /** As it was before {@code on} (contract 1.2): {@code on} is the whole effect list a click on the mark runs (trigger to its effects, evaluated for the mark) when it holds more than state writes. */
        public Step(String label, double value, double from, double to, String text, String tone, boolean total, String ev, Map<String, Object> set) {
            this(label, value, from, to, text, tone, total, ev, set, null);
        }

        /** As it was before {@code set} (contract 1.2): {@code set} is what a point-click on the mark writes into the screen's state. */
        public Step(String label, double value, double from, double to, String text, String tone, boolean total, String ev) {
            this(label, value, from, to, text, tone, total, ev, null);
        }

        /** As it was before {@code ev} (contract 1.2): {@code ev} is the step's row in the data on a panel that emits on point-click. */
        public Step(String label, double value, double from, double to, String text, String tone, boolean total) {
            this(label, value, from, to, text, tone, total, null);
        }
    }

    /**
     * {@code histogram}: the distribution of a list of numbers.
     *
     * @param bins equal-width bins from the smallest value to the largest
     * @param markers vertical lines (VaR, expected shortfall, mean)
     * @param count how many numbers were binned
     * @param dropped values left out (not numbers, or beyond the configured maximum)
     * @param fmt the format of bin edges and markers
     * @param unit axis unit
     */
    @Include(Include.Rule.NON_NULL)
    record Histogram(List<Bin> bins, List<Marker> markers, int count, int dropped, String fmt, String unit) implements PanelData {}

    /** One bin: {@code [from, to)}, the last one closed; {@code label} is its range formatted. */
    record Bin(double from, double to, int count, String label) {}

    /** A marker line at {@code value}, {@code text} formatted, {@code tone} its colour. */
    record Marker(String label, double value, String text, String tone) {}

    /**
     * {@code scatter}: one point per row.
     *
     * @param points the points
     * @param groups the distinct groups, in first-seen order (a colour each)
     * @param xLabel horizontal axis title
     * @param yLabel vertical axis title
     * @param sized whether points carry a size
     * @param more points left out beyond the configured maximum
     */
    @Include(Include.Rule.NON_NULL)
    record Scatter(List<Point> points, List<String> groups, String xLabel, String yLabel, boolean sized, int more) implements PanelData {}

    /** A point: its measures and their text, an optional size, label, group and the entity the label names. */
    @Include(Include.Rule.NON_NULL)
    record Point(double x, double y, Double size, String xText, String yText, String label, String group, LinkView link, String ev,
            @Include(Include.Rule.NON_EMPTY) Map<String, Object> set,
            @Include(Include.Rule.NON_EMPTY) Map<String, Object> on) {

        /** As it was before {@code on} (contract 1.2): {@code on} is the whole effect list a click on the mark runs (trigger to its effects, evaluated for the mark) when it holds more than state writes. */
        public Point(double x, double y, Double size, String xText, String yText, String label, String group, LinkView link, String ev, Map<String, Object> set) {
            this(x, y, size, xText, yText, label, group, link, ev, set, null);
        }

        /** As it was before {@code set} (contract 1.2): {@code set} is what a point-click on the mark writes into the screen's state. */
        public Point(double x, double y, Double size, String xText, String yText, String label, String group, LinkView link, String ev) {
            this(x, y, size, xText, yText, label, group, link, ev, null);
        }

        /** As it was before {@code ev} (contract 1.2): {@code ev} is the point's row in the data on a panel that emits on point-click. */
        public Point(double x, double y, Double size, String xText, String yText, String label, String group, LinkView link) {
            this(x, y, size, xText, yText, label, group, link, null);
        }
    }

    /**
     * {@code candlestick}: open, high, low and close by date, oldest first.
     *
     * @param candles the bars
     * @param volume whether candles carry volume
     * @param last the last close, formatted
     * @param change the change over the last bar, formatted, with its {@code tone}
     */
    @Include(Include.Rule.NON_NULL)
    record Candles(List<Candle> candles, boolean volume, String last, String change, String tone, String fmt, String unit)
            implements PanelData {}

    /**
     * One bar: the four prices and the volume as numbers (for the chart) and as text (for the Data table: a client formats nothing).
     *
     * @param openText the open price in the panel's {@code fmt}; likewise {@code highText}, {@code lowText}, {@code closeText}
     * @param volumeText the volume as text, or null without a volume
     */
    @Include(Include.Rule.NON_NULL)
    record Candle(String x, double open, double high, double low, double close, Double volume,
            String openText, String highText, String lowText, String closeText, String volumeText, String ev, @Include(Include.Rule.NON_EMPTY) Map<String, Object> set,
            @Include(Include.Rule.NON_EMPTY) Map<String, Object> on) {

        /** As it was before {@code on} (contract 1.2): {@code on} is the whole effect list a click on the mark runs (trigger to its effects, evaluated for the mark) when it holds more than state writes. */
        public Candle(String x, double open, double high, double low, double close, Double volume, String openText, String highText, String lowText, String closeText, String volumeText, String ev, Map<String, Object> set) {
            this(x, open, high, low, close, volume, openText, highText, lowText, closeText, volumeText, ev, set, null);
        }

        /** As it was before {@code set} (contract 1.2): {@code set} is what a point-click on the mark writes into the screen's state. */
        public Candle(String x, double open, double high, double low, double close, Double volume, String openText, String highText, String lowText,
                String closeText, String volumeText, String ev) {
            this(x, open, high, low, close, volume, openText, highText, lowText, closeText, volumeText, ev, null);
        }

        /** As it was before {@code ev} (contract 1.2): {@code ev} is the candle's row in the data on a panel that emits on point-click. */
        public Candle(String x, double open, double high, double low, double close, Double volume, String openText, String highText, String lowText,
                String closeText, String volumeText) {
            this(x, open, high, low, close, volume, openText, highText, lowText, closeText, volumeText, null);
        }

        /** A bar without its texts (a client then prints the numbers as they are). */
        public Candle(String x, double open, double high, double low, double close, Double volume) {
            this(x, open, high, low, close, volume, null, null, null, null, null);
        }
    }

    /**
     * {@code graph}: nodes and the edges between them.
     *
     * @param nodes the entities
     * @param edges the relations; an edge to a node that is not listed is left out
     * @param layout {@code tree} (layered from the roots) or {@code force}
     * @param more nodes left out beyond the configured maximum
     */
    record Graph(List<Node> nodes, List<Edge> edges, String layout, int more) implements PanelData {}

    /**
     * One node of a graph.
     * @param id the node's identifier (the entity id when it names one)
     * @param label what the node shows
     * @param group its category (colour and legend)
     * @param link the entity it opens, or null
     * @param focus the node is the entity this view shows
     */
    @Include(Include.Rule.NON_NULL)
    record Node(String id, String label, String group, LinkView link, boolean focus) {}

    /** An edge between two nodes of a graph. */
    @Include(Include.Rule.NON_NULL)
    record Edge(String from, String to, String label) {}

    /**
     * {@code timeline}: dated events (oldest first below language level 1.4; from 1.4 in the order of the rows, SPEC 2.11.9 item 2); {@code more}
     * events left out beyond the configured maximum, and from level 1.4 {@code moreLabel}, the words for them (contract 1.5).
     */
    record Timeline(List<Event> events, int more, @Include(Include.Rule.NON_NULL) String moreLabel) implements PanelData {

        /** A timeline of contract 1.4: the painter words {@code more} itself. */
        public Timeline(List<Event> events, int more) {
            this(events, more, null);
        }
    }

    /**
     * One event of a timeline.
     * @param date the date or timestamp as written
     * @param label {@code Confirmed}
     * @param detail a short description, or null
     * @param status the status text, or null
     * @param tone the status tone ({@code ok}, {@code warn}, {@code bad}), or null
     */
    @Include(Include.Rule.NON_NULL)
    record Event(String date, String label, String detail, String status, String tone, String ev, @Include(Include.Rule.NON_EMPTY) Map<String, Object> set,
            @Include(Include.Rule.NON_EMPTY) Map<String, Object> on) {

        /** As it was before {@code on} (contract 1.2): {@code on} is the whole effect list a click on the mark runs (trigger to its effects, evaluated for the mark) when it holds more than state writes. */
        public Event(String date, String label, String detail, String status, String tone, String ev, Map<String, Object> set) {
            this(date, label, detail, status, tone, ev, set, null);
        }

        /** As it was before {@code set} (contract 1.2): {@code set} is what a point-click on the mark writes into the screen's state. */
        public Event(String date, String label, String detail, String status, String tone, String ev) {
            this(date, label, detail, status, tone, ev, null);
        }

        /** As it was before {@code ev} (contract 1.2): {@code ev} is the event's row in the data on a panel that emits on point-click. */
        public Event(String date, String label, String detail, String status, String tone) {
            this(date, label, detail, status, tone, null);
        }
    }

    /**
     * {@code pivot}: an aggregate of the rows by one field (down) and across another.
     *
     * @param by the row field's name (the corner heading)
     * @param columns the column keys, in first-seen order
     * @param rows one per row key, in first-seen order
     * @param totals the column totals and the grand total (last), or null when totals are off; with {@code measures}, one figure per column and measure
     *     (column by column) and then the grand total of each measure
     * @param agg the aggregation
     * @param heat colour cells by value
     * @param min the smallest cell value (heat scale)
     * @param max the largest cell value
     * @param more row keys left out beyond the configured maximum
     * @param levels the fields the rows group by, outermost first; present only when there is more than one (nested groups)
     * @param expand levels shown open at first (Sutra {@code expand}); present only with {@code levels}
     * @param across the column field's name; present only with {@code levels}; in the matrix, the across fields joined by " › "
     * @param stepped the matrix layout of nested rows (contract 1.7, SPEC 2.15.10): true, one indented column; false, a column for each level; or none (the painter's choice)
     * @param valuesOn where the figures of several measures go (contract 1.7): {@code columns} or {@code rows}, or none (columns)
     * @param measures the heading of each figure of a cell (contract 1.7): the cells of a row are column by column, each with one cell per measure; none for the one figure of a pivot without {@code values}
     * @param columnPaths with two across fields (contract 1.7), the keys of each column from the outermost down; none otherwise
     * @param subtotalsAt where a group's figures sit in the tabular layout (contract 1.7, SPEC 2.15.10): {@code bottom}, on a line under its rows; none (top, before them)
     */
    @Include(Include.Rule.NON_NULL)
    record Pivot(String by, List<String> columns, List<PivotRow> rows, List<Cell> totals, String agg, boolean heat, Double min, Double max,
            int more, List<String> levels, Integer expand, String across, Boolean stepped, String valuesOn, List<String> measures,
            List<List<String>> columnPaths, String subtotalsAt) implements PanelData {

        /** A pivot with no column paths. */
        public Pivot(String by, List<String> columns, List<PivotRow> rows, List<Cell> totals, String agg, boolean heat, Double min, Double max,
                int more, List<String> levels, Integer expand, String across, Boolean stepped, String valuesOn, List<String> measures,
                List<List<String>> columnPaths) {
            this(by, columns, rows, totals, agg, heat, min, max, more, levels, expand, across, stepped, valuesOn, measures, columnPaths, null);
        }

        /** A pivot with one measure, not stepped. */
        public Pivot(String by, List<String> columns, List<PivotRow> rows, List<Cell> totals, String agg, boolean heat, Double min,
                Double max, int more, List<String> levels, Integer expand, String across) {
            this(by, columns, rows, totals, agg, heat, min, max, more, levels, expand, across, null, null, null, null, null);
        }

        /** A pivot with no levels and one field across. */
        public Pivot(String by, List<String> columns, List<PivotRow> rows, List<Cell> totals, String agg, boolean heat, Double min,
                Double max, int more) {
            this(by, columns, rows, totals, agg, heat, min, max, more, null, null, null);
        }

        /** Whether it uses a word of contract 1.7: the matrix layout, or a cell's bar, colour scale or icon. */
        public boolean uses17() {
            return stepped != null || valuesOn != null || measures != null || columnPaths != null || subtotalsAt != null
                    || rows != null && rows.stream().anyMatch(r -> r != null && r.usesCell17()) || totals != null && totals.stream().anyMatch(x -> x != null && x.uses17());
        }

        /** The pivot as a painter of contract 1.6 draws it: the figures of its first measure, the Total column as {@code total}, none of the layout words. */
        public Pivot forPainter16() {
            if (!uses17()) {
                return this;
            }
            int m = measures == null || measures.isEmpty() ? 1 : measures.size();
            List<PivotRow> cut = new java.util.ArrayList<>();
            for (PivotRow r : rows == null ? List.<PivotRow>of() : rows) {
                cut.add(r == null ? null : r.forPainter16(m));
            }
            List<Cell> foot = null;
            if (totals != null) {
                foot = new java.util.ArrayList<>();
                int n = columns == null ? 0 : columns.size();
                for (int c = 0; c < n && c * m < totals.size(); c++) {
                    foot.add(totals.get(c * m));
                }
                if (totals.size() > n * m) {
                    foot.add(totals.get(n * m));
                }
            }
            return new Pivot(by, columns, cut, foot == null ? null : foot.stream().map(x -> x == null || !x.uses17() ? x : x.with17(null, null, null)).toList(), agg, heat, min, max, more,
                    levels, expand, across);
        }
    }

    /**
     * One row of a pivot.
     * @param label the row key
     * @param cells one per column: the aggregate formatted and toned (text empty where no row falls); with {@code measures}, one per column and measure, column by column
     * @param values the aggregates (null where no row falls), for the heat scale and export
     * @param total the row total, or null when totals are off
     * @param path in a nested pivot, the keys from the outermost level down to this row; null in a single-level pivot
     * @param group in a nested pivot, true for a group row (its cells are the subtotals of the rows after it that extend its path)
     * @param rowTotals with {@code measures} (contract 1.7), the row's total of each measure, or none when the Total column is off or the group row shows no figures
     */
    @Include(Include.Rule.NON_NULL)
    record PivotRow(String label, List<Cell> cells, List<Double> values, Cell total, List<String> path, Boolean group, List<Cell> rowTotals) {

        /** A pivot row that is no group. */
        public PivotRow(String label, List<Cell> cells, List<Double> values, Cell total, List<String> path, Boolean group) {
            this(label, cells, values, total, path, group, null);
        }

        /** A flat pivot row. */
        public PivotRow(String label, List<Cell> cells, List<Double> values, Cell total) {
            this(label, cells, values, total, null, null, null);
        }

        /** Whether a cell of the row uses a word of contract 1.7 (a bar, a colour scale, an icon). */
        boolean usesCell17() {
            return cells != null && cells.stream().anyMatch(x -> x != null && x.uses17()) || total != null && total.uses17()
                    || rowTotals != null && rowTotals.stream().anyMatch(x -> x != null && x.uses17());
        }

        private static Cell cut(Cell x) {
            return x == null || !x.uses17() ? x : x.with17(null, null, null);
        }

        /** The row as a painter of contract 1.6 draws it: the first measure of each column, and the first measure's total. */
        PivotRow forPainter16(int measures) {
            if (rowTotals == null && measures <= 1 && !usesCell17()) {
                return this;
            }
            List<Cell> first = new java.util.ArrayList<>();
            List<Double> firstValues = new java.util.ArrayList<>();
            for (int i = 0; cells != null && i < cells.size(); i += measures) {
                first.add(cells.get(i));
                firstValues.add(values != null && i < values.size() ? values.get(i) : null);
            }
            return new PivotRow(label, first.stream().map(PivotRow::cut).toList(), firstValues, cut(rowTotals == null || rowTotals.isEmpty() ? total : rowTotals.get(0)), path, group);
        }
    }

    // ---- contract 1.1: panels that read a dataset (ViewModel.datasets) -------------------------------------------------------------

    /**
     * {@code grid} (contract 1.1): a dataset's rows in a grid of typed columns (virtual rows, sort, filter, row groups, a pivot computed
     * by the painter, export). Its figures are formatted by the painter with each column's {@code fmt}.
     *
     * @param dataset the dataset it reads (ViewModel.datasets)
     * @param columns the columns, in order; none: every field of the dataset
     * @param group the fields the rows are grouped by, outermost first
     * @param sort the order of the rows
     * @param pivot a pivot of the rows, or none
     * @param search whether the panel offers a filter box
     * @param emptyLabel the words shown when the dataset has no rows, or none
     * @param rowModel how the grid holds its rows ({@code columnar}, {@code client} or {@code auto}), written only when the Sutra wrote {@code row-model}
     *     (contract 1.6, SPEC 2.13.3); none: the painter's default
     * @param rowNumbers a narrow pinned column of row numbers (contract 1.7, SPEC 2.15.11)
     * @param floatingFilters a row of filter inputs under the headings (contract 1.7)
     * @param pinRows the reader may pin a row to the top or the bottom (contract 1.7)
     * @param statusPanels the built-in panels of the line under the grid: {@code rows}, {@code selected}, {@code filtered} (contract 1.7), or none
     * @param sideBar the built-in panes of the bar at the right edge: {@code columns}, {@code filters} (contract 1.7), or none
     * @param groupFooters a footer row closes each open group (contract 1.7)
     * @param grandTotalRow {@code top} or {@code bottom}: the grand row (contract 1.7), or none
     * @param dir {@code ltr}, {@code rtl} or {@code auto}: the reading direction (contract 1.7), or none (auto)
     * @param filterRow a row of filter inputs under the headings (contract 1.9, the name of 1.9 for {@code floatingFilters})
     * @param statusItems the built-in items of the line under the grid (contract 1.9, for {@code statusPanels}), or none
     * @param sidePanel the built-in panes of the panel at the right edge (contract 1.9, for {@code sideBar}), or none
     * @param grandTotalAt {@code top} or {@code bottom}: the grand row (contract 1.9, for {@code grandTotalRow}), or none
     */
    @Include(Include.Rule.NON_DEFAULT)
    record Grid(String dataset, List<GridColumn> columns, List<String> group, List<SortKey> sort, GridPivot pivot, boolean search,
            String emptyLabel, String rowModel, boolean rowNumbers, boolean floatingFilters, boolean pinRows, List<String> statusPanels,
            List<String> sideBar, boolean groupFooters, String grandTotalRow, String dir, boolean filterRow, List<String> statusItems,
            List<String> sidePanel, String grandTotalAt) implements PanelData {

        /** A grid with the layout words of contract 1.7, in their names of 1.7. */
        public Grid(String dataset, List<GridColumn> columns, List<String> group, List<SortKey> sort, GridPivot pivot, boolean search,
                String emptyLabel, String rowModel, boolean rowNumbers, boolean floatingFilters, boolean pinRows, List<String> statusPanels,
                List<String> sideBar, boolean groupFooters, String grandTotalRow, String dir) {
            this(dataset, columns, group, sort, pivot, search, emptyLabel, rowModel, rowNumbers, floatingFilters, pinRows, statusPanels, sideBar, groupFooters,
                    grandTotalRow, dir, false, null, null, null);
        }

        /** Whether it carries a name of contract 1.9 (language level 1.9, SPEC 2.17), on the grid or on a column. */
        public boolean uses19() {
            return filterRow || statusItems != null || sidePanel != null || grandTotalAt != null || columns != null && columns.stream().anyMatch(c -> c != null && c.uses19());
        }

        /** The grid as a painter of contract 1.7 or 1.8 reads it: the same words under their names of 1.7. */
        public Grid forPainter18() {
            if (!uses19()) {
                return this;
            }
            return new Grid(dataset, columns == null ? null : columns.stream().map(c -> c == null ? null : c.forPainter18()).toList(), group, sort, pivot, search,
                    emptyLabel, rowModel, rowNumbers, floatingFilters || filterRow, pinRows, statusPanels != null ? statusPanels : statusItems,
                    sideBar != null ? sideBar : sidePanel, groupFooters, grandTotalRow != null ? grandTotalRow : grandTotalAt, dir);
        }

        /** A grid with no row model (contract 1.1 to 1.5). */
        public Grid(String dataset, List<GridColumn> columns, List<String> group, List<SortKey> sort, GridPivot pivot, boolean search, String emptyLabel) {
            this(dataset, columns, group, sort, pivot, search, emptyLabel, null);
        }

        /** A grid as written before contract 1.7: none of the layout words. */
        public Grid(String dataset, List<GridColumn> columns, List<String> group, List<SortKey> sort, GridPivot pivot, boolean search, String emptyLabel,
                String rowModel) {
            this(dataset, columns, group, sort, pivot, search, emptyLabel, rowModel, false, false, false, null, null, false, null, null);
        }

        /** Whether the grid's own layout words (not its pivot's) use contract 1.7. */
        public boolean usesLayout17() {
            return rowNumbers || floatingFilters || pinRows || statusPanels != null || sideBar != null || groupFooters || grandTotalRow != null || dir != null
                    || filterRow || statusItems != null || sidePanel != null || grandTotalAt != null
                    || columns != null && columns.stream().anyMatch(c -> c != null && c.uses17());
        }

        /** Whether it uses a word of contract 1.7: the layout words, or a pivot's. */
        public boolean uses17() {
            return usesLayout17() || pivot != null && pivot.uses17();
        }

        /** The grid as a painter of contract 1.6 reads it: none of the layout words, the plain pivot. */
        public Grid forPainter16() {
            return new Grid(dataset, columns == null ? null : columns.stream().map(c -> c == null ? null : c.forPainter16()).toList(), group, sort,
                    pivot == null ? null : pivot.forPainter16(), search, emptyLabel, rowModel);
        }
    }

    /**
     * A column of a {@code grid}.
     *
     * @param field the dataset's field it shows
     * @param label its heading, or none (the field's label, else its name)
     * @param fmt its format, or none (the field's)
     * @param tone {@code sign} (positive and negative toned) or a tone word for every value, or none
     * @param width its width in pixels, or 0 (the painter's)
     * @param pinned {@code left} or {@code right}, or none
     * @param agg how a group's figure is made of its rows' ({@code sum}, {@code count}, {@code min}, {@code max}, {@code avg},
     *     {@code first}, {@code last}, {@code distinct}), or none
     * @param hidden whether it starts hidden
     * @param bar whether each number is drawn with a bar in its cell, as long as the value is large against the column's largest (contract
     *     1.2; the text still says the value)
     * @param group the heading the column sits under (contract 1.7, SPEC 2.15.11)
     * @param columnGroupShow {@code open} or {@code closed}: shown only while its group is open (or closed) (contract 1.7)
     * @param movable false: the heading cannot be dragged (contract 1.7); none: movable
     * @param lockPosition the column stays where it is (contract 1.7)
     * @param lockPinned the column keeps its pin (contract 1.7)
     * @param tooltipField a field of the rows whose value is the cell's tooltip (contract 1.7)
     * @param headerTooltip the heading's tooltip (contract 1.7)
     * @param showWhen {@code open} or {@code closed} (contract 1.9, the name of 1.9 for {@code columnGroupShow})
     * @param fixedPlace the column stays where it is (contract 1.9, for {@code lockPosition})
     * @param fixedPin the column keeps its pin (contract 1.9, for {@code lockPinned})
     */
    @Include(Include.Rule.NON_DEFAULT)
    record GridColumn(String field, String label, String fmt, String tone, int width, String pinned, String agg, boolean hidden, boolean bar,
            String group, String columnGroupShow, @Include(Include.Rule.NON_NULL) Boolean movable, boolean lockPosition, boolean lockPinned, String tooltipField, String headerTooltip,
            String showWhen, boolean fixedPlace, boolean fixedPin) {

        /** A column with the layout words of contract 1.7, in their names of 1.7. */
        public GridColumn(String field, String label, String fmt, String tone, int width, String pinned, String agg, boolean hidden, boolean bar,
                String group, String columnGroupShow, Boolean movable, boolean lockPosition, boolean lockPinned, String tooltipField, String headerTooltip) {
            this(field, label, fmt, tone, width, pinned, agg, hidden, bar, group, columnGroupShow, movable, lockPosition, lockPinned, tooltipField, headerTooltip, null, false, false);
        }

        /** Whether it carries a name of contract 1.9. */
        public boolean uses19() {
            return showWhen != null || fixedPlace || fixedPin;
        }

        /** The column as a painter of contract 1.7 or 1.8 reads it: the same words under their names of 1.7. */
        public GridColumn forPainter18() {
            return uses19() ? new GridColumn(field, label, fmt, tone, width, pinned, agg, hidden, bar, group, columnGroupShow != null ? columnGroupShow : showWhen, movable,
                    lockPosition || fixedPlace, lockPinned || fixedPin, tooltipField, headerTooltip) : this;
        }

        /** A column as written before contract 1.7: none of the layout words. */
        public GridColumn(String field, String label, String fmt, String tone, int width, String pinned, String agg, boolean hidden, boolean bar) {
            this(field, label, fmt, tone, width, pinned, agg, hidden, bar, null, null, null, false, false, null, null);
        }

        /** Whether it uses a layout word of contract 1.7. */
        public boolean uses17() {
            return group != null || columnGroupShow != null || movable != null || lockPosition || lockPinned || tooltipField != null || headerTooltip != null || uses19();
        }

        /** The column as a painter of contract 1.6 reads it. */
        public GridColumn forPainter16() {
            return uses17() ? new GridColumn(field, label, fmt, tone, width, pinned, agg, hidden, bar) : this;
        }

        /** A column without a bar (contract 1.1). */
        public GridColumn(String field, String label, String fmt, String tone, int width, String pinned, String agg, boolean hidden) {
            this(field, label, fmt, tone, width, pinned, agg, hidden, false);
        }
    }

    /**
     * One key of an order.
     *
     * @param field the field
     * @param desc whether descending
     */
    @Include(Include.Rule.NON_DEFAULT)
    record SortKey(String field, boolean desc) {}

    /**
     * A pivot of a dataset, computed by the painter: rows by {@code rows}, columns by {@code columns}, cells the {@code values}.
     *
     * @param rows the fields down the side, outermost first
     * @param columns the fields across the top, outermost first
     * @param values the figures
     * @param fields the fields the reader may regroup by (contract 1.7; a live or grid panel's {@code pivot}), or none: every field of the dataset
     * @param chart {@code bar}, {@code line} or {@code heatmap}: the chart the pivot opens with (contract 1.7), or none
     * @param heat whether the figures are shaded by their size (contract 1.7)
     * @param columnTotals {@code before} or {@code after}: where a column group's total sits against its members (contract 1.7, SPEC 2.15.11), or none (after)
     */
    @Include(Include.Rule.NON_DEFAULT)
    record GridPivot(List<String> rows, List<String> columns, List<Measure> values, List<String> fields, String chart, boolean heat, String columnTotals) {

        /** A pivot as written before the column totals. */
        public GridPivot(List<String> rows, List<String> columns, List<Measure> values, List<String> fields, String chart, boolean heat) {
            this(rows, columns, values, fields, chart, heat, null);
        }

        /** A pivot as written before contract 1.7 (no field list, chart or heat). */
        public GridPivot(List<String> rows, List<String> columns, List<Measure> values) {
            this(rows, columns, values, null, null, false);
        }

        /** Whether it uses a word of contract 1.7. */
        public boolean uses17() {
            return fields != null && !fields.isEmpty() || chart != null || heat || columnTotals != null;
        }

        /** The pivot as a painter of contract 1.6 reads it. */
        public GridPivot forPainter16() {
            return uses17() ? new GridPivot(rows, columns, values) : this;
        }
    }

    /**
     * A figure made of a field's values: a pivot's value, a tree's measure, a chart's series.
     *
     * @param field the field
     * @param agg how rows are combined ({@code sum}, {@code count}, {@code min}, {@code max}, {@code avg}, {@code first}, {@code last},
     *     {@code distinct}), or none: the value as it is
     * @param label its name, or none (the field's)
     * @param fmt its format, or none (the field's)
     */
    @Include(Include.Rule.NON_DEFAULT)
    record Measure(String field, String agg, String label, String fmt) {}

    /**
     * {@code tree} (contract 1.1): a hierarchy made of a dataset's rows, each naming its node and its parent (or its path), drawn as a
     * tree grid, an org chart, a sunburst or an icicle. A node's measures are its row's; a node no row names adds up its children's.
     *
     * @param dataset the dataset it reads
     * @param node the field that names a row's node
     * @param parent the field that names its parent (empty at the top), or none when {@code path} is given
     * @param path the field that holds a row's path from the top (a list, or text with {@code /} between the steps), or none
     * @param label the field shown as a node's name, or none ({@code node})
     * @param measures the figures shown on each node
     * @param mode {@code grid} (the default), {@code org}, {@code sunburst} or {@code icicle}
     * @param open the depth open at first (0: the painter's), -1 for all
     */
    @Include(Include.Rule.NON_DEFAULT)
    record Tree(String dataset, String node, String parent, String path, String label, List<Measure> measures, String mode, int open, String toneBy)
            implements PanelData {

        /** A tree of contract 1.6: no tone field. */
        public Tree(String dataset, String node, String parent, String path, String label, List<Measure> measures, String mode, int open) {
            this(dataset, node, parent, path, label, measures, mode, open, null);
        }

        /** The tree as a painter of contract 1.6 draws it: no tone field. */
        public Tree forPainter16() {
            return toneBy == null ? this : new Tree(dataset, node, parent, path, label, measures, mode, open);
        }
    }

    /**
     * {@code chart} (contract 1.1): a chart of a dataset. {@code x} the category or time down the axis, {@code y} the figures (one series
     * each), {@code by} a field whose values split the series; with an {@code agg} the rows are combined per {@code x} and {@code by}.
     *
     * @param dataset the dataset it reads
     * @param type {@code bar}, {@code line}, {@code area}, {@code scatter}, {@code pie}, {@code donut}, {@code heatmap}, {@code histogram} or, from contract 1.7,
     *             {@code combo}, {@code funnel}, {@code box} or {@code calendar}
     * @param x the field along the horizontal axis (a pie's and a donut's category; a heatmap's columns)
     * @param y the figures (a heatmap's and a histogram's: the first)
     * @param by the field whose values split the series (a heatmap's rows), or none
     * @param stack {@code sum} or {@code percent} to stack bars and areas, or none
     * @param horizontal whether bars lie along the vertical axis
     * @param xLabel the horizontal axis's title, or none
     * @param yLabel the vertical axis's title, or none
     * @param bins a histogram's number of bins, or 0 (the painter's)
     * @param limit the most categories drawn, largest first (the rest left out), or 0 (all)
     * @param secondary the figures drawn as lines on the second axis of a {@code combo} (contract 1.7), or none
     * @param split the field whose values each get a small chart (small multiples; contract 1.7), or none
     * @param highlight the field that holds, per row, the part of the first figure that belongs to the linked selection: drawn over the whole, the whole fades (contract 1.7), or none
     * @param toneBy the field that holds each mark's tone word (the server's conditional colour; contract 1.7), or none
     * @param selected the field that is true on each selected mark: the others fade (contract 1.7), or none
     * @param last the time windows a reader may choose for a chart that follows a live table (contract 1.7; its dataset then carries {@code live}), or none
     * @param labels whether each mark shows its figure (the painter owns where; contract 1.7)
     * @param smooth whether the line series are curved (line, area and combo; contract 1.7)
     * @param outliers a box's field of the values beyond the whiskers, a list of numbers per row (the server worked them out; contract 1.8), or none
     * @param count a box's field of the number of values each box stands for (the tooltip says it; contract 1.8), or none
     * @param bucketMs the width of one time bucket, in milliseconds, of a chart that follows a live table: the server combines the rows of a bucket with
     *                 the chart's agg, the painter never adds up (contract 1.8), or 0
     * @param labelDensity the share of the points that carry a label, in percent, 1 to 100 (the painter thins the labels of a long axis to it; contract 1.8), or none
     * @param labelPosition where a data label sits: {@code outside}, {@code inside} or {@code centre} (contract 1.8), or none
     * @param labelStyle what a pie, donut or funnel label says: {@code percent}, {@code value}, {@code name} or {@code name-percent} (contract 1.8), or none
     * @param legend where the legend sits: {@code bottom}, {@code top}, {@code right} or {@code none} (contract 1.8), or none
     * @param valueAxis the value axis: {@code min}, {@code max}, {@code log}, {@code gridlines}, {@code show} (contract 1.8), or none
     * @param categoryAxis the category axis: {@code rotate}, {@code show} (contract 1.8), or none
     * @param tones a tone word for a figure or for a value of {@code by}: the theme owns the colour (contract 1.8), or none
     * @param multiples the small multiples' {@code columns}, {@code max} and {@code sharedAxis} when {@code split} is written as a mapping (contract 1.8), or none
     */
    @Include(Include.Rule.NON_DEFAULT)
    record DataChart(String dataset, String type, String x, List<Measure> y, String by, String stack, boolean horizontal, String xLabel,
            String yLabel, int bins, int limit, List<Measure> secondary, String split, String highlight, String toneBy, String selected,
            LastWindow last, boolean labels, boolean smooth, String outliers, String count, long bucketMs, Integer labelDensity, String labelPosition,
            String labelStyle, String legend, Map<String, Object> valueAxis, Map<String, Object> categoryAxis, Map<String, String> tones, Map<String, Object> multiples) implements PanelData {
        /** The chart of contract 1.8 before its looks (none of {@code labelDensity} to {@code multiples}). */
        public DataChart(String dataset, String type, String x, List<Measure> y, String by, String stack, boolean horizontal, String xLabel,
                String yLabel, int bins, int limit, List<Measure> secondary, String split, String highlight, String toneBy, String selected,
                LastWindow last, boolean labels, boolean smooth, String outliers, String count, long bucketMs) {
            this(dataset, type, x, y, by, stack, horizontal, xLabel, yLabel, bins, limit, secondary, split, highlight, toneBy, selected, last, labels, smooth, outliers, count, bucketMs,
                    null, null, null, null, null, null, null, null);
        }

        /** The chart of contract 1.7 (before {@code outliers}, {@code count} and {@code bucketMs}). */
        public DataChart(String dataset, String type, String x, List<Measure> y, String by, String stack, boolean horizontal, String xLabel,
                String yLabel, int bins, int limit, List<Measure> secondary, String split, String highlight, String toneBy, String selected,
                LastWindow last, boolean labels, boolean smooth) {
            this(dataset, type, x, y, by, stack, horizontal, xLabel, yLabel, bins, limit, secondary, split, highlight, toneBy, selected, last, labels, smooth, null, null, 0);
        }

        /** The chart of contract 1.7 before {@code labels} and {@code smooth}. */
        public DataChart(String dataset, String type, String x, List<Measure> y, String by, String stack, boolean horizontal, String xLabel,
                String yLabel, int bins, int limit, List<Measure> secondary, String split, String highlight, String toneBy, String selected, LastWindow last) {
            this(dataset, type, x, y, by, stack, horizontal, xLabel, yLabel, bins, limit, secondary, split, highlight, toneBy, selected, last, false, false);
        }

        /** The chart as written before contract 1.7 (none of its words). */
        public DataChart(String dataset, String type, String x, List<Measure> y, String by, String stack, boolean horizontal, String xLabel,
                String yLabel, int bins, int limit) {
            this(dataset, type, x, y, by, stack, horizontal, xLabel, yLabel, bins, limit, null, null, null, null, null, null, false, false);
        }

        /** The chart of contract 1.7 before the live window (no {@code last}). */
        public DataChart(String dataset, String type, String x, List<Measure> y, String by, String stack, boolean horizontal, String xLabel,
                String yLabel, int bins, int limit, List<Measure> secondary, String split, String highlight, String toneBy, String selected) {
            this(dataset, type, x, y, by, stack, horizontal, xLabel, yLabel, bins, limit, secondary, split, highlight, toneBy, selected, null);
        }

        /** Whether it uses a word of contract 1.7: one of its four types or four keys. */
        public boolean uses17() {
            return com.ash.drishtiplatform.rachana.model.ChartKeys.TYPES.contains(type) || secondary != null && !secondary.isEmpty() || split != null
                    || highlight != null || toneBy != null || selected != null || last != null || labels || smooth;
        }

        /** Whether it uses a word of contract 1.8: a box's outliers or count, a live chart's bucket, a look. */
        public boolean uses18() {
            return outliers != null || count != null || bucketMs > 0 || looks18();
        }

        /** Whether it uses a look of contract 1.8 (SPEC 2.16.5). */
        public boolean looks18() {
            return labelDensity != null || labelPosition != null || labelStyle != null || legend != null || valueAxis != null || categoryAxis != null || tones != null || multiples != null;
        }

        /** The chart as a painter of contract 1.7 draws it: none of the 1.8 keys (a box without its outliers, a live chart as the rows it was asked for). */
        public DataChart forPainter17() {
            return !uses18() ? this : new DataChart(dataset, type, x, y, by, stack, horizontal, xLabel, yLabel, bins, limit, secondary, split, highlight, toneBy, selected,
                    last, labels, smooth);
        }

        /** The chart as a painter of contract 1.6 draws it: its first figure as bars (a box: its median), none of the 1.7 keys. */
        public DataChart forPainter16() {
            if (!uses17()) {
                return this;
            }
            boolean newType = com.ash.drishtiplatform.rachana.model.ChartKeys.TYPES.contains(type);
            List<Measure> figures = y == null || !newType ? y : y.isEmpty() ? y : "box".equals(type) && y.size() > 2 ? List.of(y.get(2)) : List.of(y.get(0));
            return new DataChart(dataset, newType ? "bar" : type, x, figures, by, stack, horizontal || "funnel".equals(type), xLabel, yLabel, bins, limit);
        }
    }

    /**
     * The windows of time of a chart that follows a live table (contract 1.7, SPEC 2.15.8).
     *
     * @param choicesMs the windows a reader may choose, in milliseconds, ascending
     * @param defaultMs the one shown first, one of {@code choicesMs}
     */
    record LastWindow(List<Long> choicesMs, long defaultMs) {}

    /**
     * Language 1.2: a standalone form ({@code form} panel): the panel's {@code form} (PanelView.form) drawn as fields with Submit and
     * Cancel. {@code values} are the fields' starting values ({@code initial:} over the screen's state and controls, then each field's
     * default); {@code on} the effect lists of {@code submit} and {@code cancel} (EffectView; an effect may read a submitted value,
     * {@code event}), run only after the form's own rules pass.
     */
    record FormPanel(@Include(Include.Rule.ALWAYS) Map<String, Object> values, @Include(Include.Rule.NON_NULL) String submitLabel,
            @Include(Include.Rule.NON_NULL) String cancelLabel,
            @Include(Include.Rule.NON_EMPTY) Map<String, Object> on) implements PanelData {}

    /**
     * {@code progress} (contract 1.13, SPEC 2.21.2): the runs of a job entry, read from the view's dataset of that name.
     *
     * @param dataset the job entry's dataset
     * @param steps the words of steps 1..n, or null (the run's words)
     * @param cancel whether a Cancel is offered on a running run the reader may cancel
     * @param on the lists run when a run ends ({@code done}, {@code failed}, {@code cancelled}): their templates and expressions as written,
     *     evaluated over the run ({@code @}) when it ends
     */
    record ProgressData(String dataset, @Include(Include.Rule.NON_NULL) List<String> steps, boolean cancel,
            @Include(Include.Rule.NON_EMPTY) Map<String, Object> on) implements PanelData {}

    /**
     * {@code flow} (contract 1.10, SPEC 2.18.5): a form in steps. {@link FormPanel}'s fields plus the flow's own; the form itself is in
     * {@code PanelView.form}.
     *
     * @param action the host's write contract a send goes to, or none
     * @param key the key's value (the record the flow is about), or none
     * @param status the status the server gives ({@code draft} when it gives none); an open set for a painter
     * @param step the current step's id: the draft's, else the first shown
     * @param readonly the status is one of {@code readonly-when}: every shown step's values read only, no send
     * @param cancel {@code discard} when cancel throws the draft away; none for {@code keep}
     * @param steps the steps, each with whether it is shown
     */
    record FlowPanel(@Include(Include.Rule.ALWAYS) Map<String, Object> values, @Include(Include.Rule.NON_NULL) String submitLabel,
            @Include(Include.Rule.NON_NULL) String cancelLabel, @Include(Include.Rule.NON_EMPTY) Map<String, Object> on,
            @Include(Include.Rule.NON_NULL) String action, @Include(Include.Rule.NON_NULL) String key, String status, String step, boolean readonly,
            @Include(Include.Rule.NON_NULL) String cancel, List<FlowStep> steps) implements PanelData {}

    /**
     * A step of a flow (contract 1.10): the form's step ({@code id}, {@code label}) plus whether it is shown, its panels bound and its
     * {@code next} and {@code back} effect lists.
     */
    record FlowStep(String id, String label, boolean shown, @Include(Include.Rule.NON_EMPTY) List<com.ash.drishtiplatform.rachana.view.ViewModel.PanelView> panels,
            @Include(Include.Rule.NON_NULL) List<Map<String, Object>> next, @Include(Include.Rule.NON_NULL) List<Map<String, Object>> back) {}

    /**
     * {@code treemap} (contract 1.2): rectangles sized by a figure, nested by {@code group}.
     *
     * @param cells the rows with a positive figure, in their order
     * @param total the figures' sum, formatted, or none
     */
    @Include(Include.Rule.NON_NULL)
    record Treemap(List<TreemapCell> cells, String total) implements PanelData {}

    /**
     * One rectangle of a treemap.
     *
     * @param label its name
     * @param group its outer level, or none
     * @param value its size
     * @param text the size formatted
     * @param tone {@code pos} or {@code neg} by the sign of the panel's {@code color} figure, or none
     * @param ev its row in the panel's data on a panel that emits on point-click, or none
     * @param set what a point-click on it writes into the state, or none
     */
    @Include(Include.Rule.NON_NULL)
    record TreemapCell(String label, String group, double value, String text, String tone, String ev, Map<String, Object> set) {}

    /**
     * {@code bullet} (contract 1.2): one figure on a band, against one bound ({@code upper}) or two.
     *
     * @param value the figure, or null when it is not a number
     * @param text the figure formatted
     * @param label its caption, or none
     * @param min the scale's start
     * @param max the scale's end
     * @param bands the zones behind it ({@code ok}, {@code warn}), in order
     * @param lower the lower bound, or none
     * @param lowerText the lower bound formatted, or none
     * @param upper the upper bound (the limit), or none
     * @param upperText the upper bound formatted, or none
     * @param tone the figure's zone: {@code ok}, {@code warn} or {@code bad} (past a bound)
     * @param caption words under it, or none
     */
    @Include(Include.Rule.NON_NULL)
    record Bullet(Double value, String text, String label, double min, double max, List<Band> bands, Double lower, String lowerText, Double upper,
            String upperText, String tone, String caption) implements PanelData {}

    /**
     * A zone of a bullet's band.
     *
     * @param from where it starts
     * @param to where it ends
     * @param tone {@code ok} or {@code warn}
     */
    record Band(double from, double to, String tone) {}

    /**
     * {@code spans} (contract 1.4): rows as spans of work in a tree, a Gantt chart or a timeline. Every value that names a column is a
     * field name of the dataset; the dataset's rows are the painter's.
     *
     * @param dataset the dataset it reads
     * @param id the field that identifies a span
     * @param start the field holding when a span starts
     * @param end the field holding when it ends, or none
     * @param parent the field that names a span's parent, or none
     * @param label the field shown as a span's name
     * @param status the field holding a span's status word, or none
     * @param kind the field holding a span's kind (a word the painter may draw differently), or none
     * @param after the field that names the span a span follows, or none
     * @param mode {@code tree} (the default), {@code gantt} or {@code timeline}
     * @param measures the figures shown on each span
     * @param tones a status word's tone
     */
    @Include(Include.Rule.NON_NULL)
    record SpansData(String dataset, String id, String start, String end, String parent, String label, String status, String kind, String after,
            String mode, List<SpanMeasure> measures, Map<String, String> tones) implements PanelData {}

    /** A figure of a span: the field, its words, its format and whether a parent's figure is the sum of its children's. */
    @Include(Include.Rule.NON_NULL)
    record SpanMeasure(String field, String label, String fmt, Boolean additive) {}

    /**
     * {@code sequence} (contract 1.4): messages between participants along a time or an ordinal axis.
     *
     * @param dataset the dataset it reads
     * @param id the field that identifies a message
     * @param from the field holding the sending participant
     * @param to the field holding the receiving participant, or none
     * @param at the field holding when (or in what order) it happened
     * @param label the field shown on the message
     * @param kind the field holding the message's kind, or none
     * @param status the field holding its status word, or none
     * @param critical the boolean field marking a message on the critical path, or none
     * @param axis {@code time} (the default) or {@code ordinal}
     * @param participants the dataset of participants, or none (they are the values of from and to)
     * @param statuses a status word's words, tone, line and end
     */
    @Include(Include.Rule.NON_NULL)
    record SequenceData(String dataset, String id, String from, String to, String at, String label, String kind, String status, String critical,
            String axis, Participants participants, Map<String, WordStyle> statuses) implements PanelData {}

    /** The participants of a sequence: a dataset and its fields. */
    @Include(Include.Rule.NON_NULL)
    record Participants(String dataset, String id, String label, String group) {}

    /** What a status word of a sequence looks like: its words, tone, line ({@code solid}, {@code dashed}, {@code dotted}) and end. */
    @Include(Include.Rule.NON_NULL)
    record WordStyle(String label, String tone, String line, String end) {}

    /**
     * {@code thread} (contract 1.4): messages in conversations.
     *
     * @param dataset the dataset it reads
     * @param id the field that identifies a message
     * @param author the field holding who wrote it
     * @param at the field holding when
     * @param body the field holding its text
     * @param thread the field messages are grouped by, or none
     * @param role the field holding the author's role, or none
     * @param state the field holding the message's state word, or none
     * @param labels the list field holding its labels, or none
     * @param markup {@code plain} (the default) or {@code basic}
     * @param states a state word's words and tone
     */
    @Include(Include.Rule.NON_NULL)
    record ThreadData(String dataset, String id, String author, String at, String body, String thread, String role, String state, String labels,
            String markup, Map<String, ThreadState> states) implements PanelData {}

    /** What a state word of a thread looks like. */
    @Include(Include.Rule.NON_NULL)
    record ThreadState(String label, String tone) {}

    /**
     * {@code board} (contract 1.4): cards in columns (and lanes).
     *
     * @param dataset the dataset it reads
     * @param id the field that identifies a card
     * @param column the field holding the column a card is in
     * @param title the field shown as the card's title
     * @param columns the columns, in order
     * @param lane the field holding a card's lane, or none
     * @param chips the fields shown as chips on a card
     * @param measure the figure field a column adds up, or none
     * @param fmt its format, or none
     * @param counts the host's column counts, when not every card is sent
     */
    @Include(Include.Rule.NON_NULL)
    record BoardData(String dataset, String id, String column, String title, List<BoardColumn> columns, String lane, List<String> chips,
            String measure, String fmt, BoardCounts counts) implements PanelData {}

    /** A column of a board: the value cards hold and the words shown. */
    @Include(Include.Rule.NON_NULL)
    record BoardColumn(String value, String label) {}

    /** The host's counts of a board: a dataset of {@code column}, {@code count} and optionally {@code lane}. */
    @Include(Include.Rule.NON_NULL)
    record BoardCounts(String dataset, String column, String count, String lane) {}

    // ---- contract 1.5: what language level 1.4 adds (SPEC 2.11) ---------------------------------------------------------------------

    /**
     * {@code group} (contract 1.5, SPEC 2.11.3): panels nested, once, or once per element of {@code each}.
     *
     * @param layout {@code stack}, {@code columns} or {@code grid} (the inner panels' {@code span} over 12 columns)
     * @param groups one item without {@code each}; one per element kept with it, up to the group's {@code limit}
     * @param more the elements left out beyond the limit
     */
    record Group(String layout, List<GroupItem> groups, int more) implements PanelData {}

    /** One item of a group: its title ({@code groupTitle} rendered for the element), or none, and its panels, bound. */
    record GroupItem(@Include(Include.Rule.NON_NULL) String title, List<ViewModel.PanelView> panels) {}

    /**
     * {@code prose} (contract 1.5, SPEC 2.11.4): a document parsed from Markdown on the server into blocks; never HTML.
     *
     * @param blocks the blocks, in order
     * @param toc the headings as a contents list, when the panel asks for one
     * @param more the blocks left out beyond the limit
     */
    record Prose(List<Block> blocks, @Include(Include.Rule.NON_EMPTY) List<TocEntry> toc, int more) implements PanelData {}

    /** An entry of a prose contents list: the heading's level, its text and its anchor. */
    record TocEntry(int level, String text, String anchor) {}

    /**
     * One block of a document: {@code is} says which, and the fields of that kind are written: {@code heading} (level, anchor, spans),
     * {@code para} (spans), {@code list} (ordered, start, items: each a list of blocks), {@code code} (lang, text), {@code quote}
     * (blocks), {@code table} (columns, rows: each a list of cells, a cell a list of spans), {@code rule} (nothing), {@code image} (image).
     */
    @Include(Include.Rule.NON_NULL)
    record Block(String is, Integer level, String anchor, List<Span> spans, Boolean ordered, Integer start, List<List<Block>> items, String lang,
            String text, List<Block> blocks, List<ProseColumn> columns, List<List<List<Span>>> rows, ImageView image) {

        /** An alert block with this state and nothing else. */
        public static Block of(String is) {
            return new Block(is, null, null, null, null, null, null, null, null, null, null, null, null);
        }
    }

    /** A column of a prose table: its heading's spans and its alignment ({@code left}, {@code center}, {@code right}), or none. */
    @Include(Include.Rule.NON_NULL)
    record ProseColumn(List<Span> spans, String align) {}

    /**
     * A run of text with its marks: emphasis, strong, struck through, code; {@code br} a hard line break; {@code href} a link's address
     * ({@code http}, {@code https}, {@code mailto} or a {@code #anchor}), {@code route} a page of the host, {@code image} a picture in the
     * text.
     */
    @Include(Include.Rule.NON_DEFAULT)
    record Span(@Include(Include.Rule.ALWAYS) String text, boolean em, boolean strong, boolean strike, boolean code, boolean br, String href,
            RouteRef route, ImageView image) {

        /** Text with no marks. */
        public static Span plain(String text) {
            return new Span(text, false, false, false, false, false, null, null, null);
        }
    }

    /**
     * {@code image} (contract 1.5, SPEC 2.11.7): a picture the host resolved from a handle, with its words.
     *
     * @param image the picture, or none when the host does not know the handle or the reader may not see it (the panel is then empty)
     * @param alt the words for a reader who cannot see it ({@code ""} for a decorative picture)
     * @param caption words under it, or none
     * @param fit {@code contain}, {@code cover} or {@code none}
     * @param link where a click goes, or none
     */
    @Include(Include.Rule.NON_NULL)
    record Image(ImageView image, String alt, String caption, String fit, RouteRef link) implements PanelData {}

    /** A picture as the host gives it: the address it serves the picture at, and its size when known. */
    @Include(Include.Rule.NON_NULL)
    record ImageView(String url, Integer width, Integer height) {}

    /**
     * A page of the host by its route, or this page with other arguments (contract 1.5, SPEC 2.11.8): the host builds the address.
     *
     * @param route the route's dotted name, or none (this page)
     * @param args the arguments, name to text
     * @param target {@code same} or {@code new}, or none (the host's default)
     * @param anchor the place in that page the address ends at (SPEC 2.11.8: the host writes the fragment), without a {@code #}; or none
     * @param page a page of this page's application (contract 1.10, SPEC 2.18.3.1), its id; or none. Last: a field a contract adds is
     *     written after the fields of its record (SPEC 2.18.12)
     */
    @Include(Include.Rule.NON_NULL)
    record RouteRef(String route, @Include(Include.Rule.NON_EMPTY) Map<String, String> args, String target, String anchor, String page, String app) {

        /** A link to a page of this page's application, or of the host (not of another application: contract 1.13, SPEC 2.21.10). */
        public RouteRef(String route, Map<String, String> args, String target, String anchor, String page) {
            this(route, args, target, anchor, page, null);
        }

        /** A link without an anchor. */
        public RouteRef(String route, Map<String, String> args, String target) {
            this(route, args, target, null);
        }

        /** A link to a page of the host (not one of an application's: contract 1.10, SPEC 2.18.3.1). */
        public RouteRef(String route, Map<String, String> args, String target, String anchor) {
            this(route, args, target, anchor, null);
        }
    }

    /**
     * {@code alert} (contract 1.5, SPEC 2.11.6), and {@code ViewModel.pageState}: a state the author or the host states in words.
     *
     * @param is the state's word ({@code not-found}, {@code denied}, {@code unavailable}, {@code needs-data}, {@code needs-args},
     *     {@code not-yet}, {@code soon}, {@code error}, {@code info})
     * @param tone the tone the compiler gives it
     * @param heading a heading, or none
     * @param text the words
     * @param code the host's own code, shown as written, or none
     * @param hint what the reader may do, or none
     * @param icon an icon by name, or none
     * @param links at most four links
     */
    @Include(Include.Rule.NON_NULL)
    record Alert(String is, String tone, String heading, String text, String code, String hint, String icon,
            @Include(Include.Rule.NON_EMPTY) List<AlertLink> links) implements PanelData {}

    /** A link of an alert: its words and the page it opens. */
    record AlertLink(String label, RouteRef link) {}

    /**
     * A panel of a host kind (contract 1.5, SPEC 2.11.14): a module's own component, drawn by the painter's registered kind
     * ({@code registerKind}); a painter without it shows {@code alt}.
     *
     * @param kind the host kind's name ({@code bi.report})
     * @param options its manifest's options in written order, evaluated over the screen (an expression's value, a template's text)
     * @param alt the text alternative
     * @param on the effect lists of its events, trigger to {@code [EffectView]}, the event's values filled in when it fires
     * @param tag an element panel's custom element (contract 1.11, SPEC 2.19.9), from the manifest; null for another host panel
     * @param library the library of {@code tag} (contract 1.11)
     * @param data an element panel's data places, each with the dataset that fills it (contract 1.11)
     * @param bind an element panel's two-way binds (contract 1.11)
     * @param why a code panel's {@code why}, for the host's bar (contract 1.12, SPEC 2.20.7)
     */
    @Include(Include.Rule.NON_NULL)
    record HostPanel(String kind, @Include(Include.Rule.ALWAYS) Map<String, Object> options, String alt,
            @Include(Include.Rule.NON_EMPTY) Map<String, Object> on, String tag, String library, @Include(Include.Rule.NON_EMPTY) List<ElementData> data,
            @Include(Include.Rule.NON_EMPTY) List<ElementBind> bind, String why) implements PanelData {

        /** A host kind's panel of contract 1.10 and before (no element, no code panel). */
        public HostPanel(String kind, Map<String, Object> options, String alt, Map<String, Object> on) {
            this(kind, options, alt, on, null, null, null, null, null);
        }

        /** The same panel for a painter of contract 1.10 and before: no tag, library, data, bind or why (SPEC 2.19.9, 2.20.7). */
        public HostPanel cut110() {
            return new HostPanel(kind, options, alt, on);
        }

        /** The same panel for a painter of contract 1.11: no why (SPEC 2.20.7). */
        public HostPanel cut111() {
            return new HostPanel(kind, options, alt, on, tag, library, data, bind, null);
        }
    }

    /**
     * A data place of an element panel (contract 1.11, SPEC 2.19.9): the dataset that fills it, or for a type shape the dataset of each of
     * its lists.
     *
     * @param path the place, as the manifest writes it
     * @param shape {@code rows}, {@code record} or a type's name
     * @param dataset the entry that fills it (shapes {@code rows} and {@code record})
     * @param parts a type shape's lists, each to its entry
     */
    @Include(Include.Rule.NON_NULL)
    record ElementData(String path, String shape, String dataset, Map<String, String> parts) {}

    /**
     * A two-way bind of an element panel (contract 1.11, SPEC 2.19.5): the painter sets {@code prop} from the state and, on {@code event},
     * writes {@code detail} of the event's detail to the state.
     *
     * @param prop the element's property
     * @param event the event that writes it back
     * @param detail the detail field it reads
     * @param state {@code state.<id>} or {@code app.state.<id>}
     */
    record ElementBind(String prop, String event, String detail, String state) {}
}
