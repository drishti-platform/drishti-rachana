/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import com.ash.drishtiplatform.rachana.parse.Json;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.ash.drishtiplatform.rachana.model.Ordered;

/**
 * The JSON Schema (draft 2020-12) of the ViewModel, its panels' {@code data} and the live stream's frames
 * ({@code GET /api/v1/viewmodel/schema}, spec/1/SPEC.md (the ViewModel contract) section 9).
 *
 * <p>Generated from the records themselves at build time ({@code ViewCodeGenerator}, checked fresh by a test), so a field added to {@link ViewModel}, {@link PanelData}, {@link Frame} or
 * {@link Patch} is in the schema at once. Each record's {@link Include} rule decides what is required and what may be null:
 * a component that is always written is required, and nullable when it is a reference; one left out when null, empty or
 * default is optional and never null. On top of the generated shape sit the few rules the types cannot say: the panel
 * kind that goes with each {@code data} record ({@link #DATA_BY_KIND}), the closed sets of words ({@link #ENUMS}), the
 * tones, and the fields a ViewModel always carries ({@link #REQUIRED}). {@code ViewModelSchemaTest} validates real views
 * and frames against it, so these rules cannot drift from what the server sends.
 */
public final class ViewModelSchema {

    /** The record that carries a panel's {@code data}, per panel kind: every {@code PanelKind}, and every {@link PanelData} record. */
    public static final Map<String, Class<? extends PanelData>> DATA_BY_KIND = dataByKind();

    /** The tones a value may carry ({@code Cell.tone} and the tones of bars, steps, markers, events and candles). */
    public static final List<String> TONES = List.of("pos", "neg", "link", "accent", "ok", "warn", "bad", "muted", "inactive");

    /** How a contract-1.1 figure combines rows (a grid column's group figure, a measure). */
    public static final List<String> AGGS = List.of("sum", "count", "min", "max", "avg", "first", "last", "distinct");

    /** Closed sets of words, by {@code Record.component}. */
    static final Map<String, List<String>> ENUMS = Ordered.map("Patch.op", List.of("strip", "panel", "provenance", "deleted", "restored", "rows"), "KeyView.action", List.of("panel", "link", "raw", "impact", "denied"), "LinkItem.status", List.of("resolved", "pending", "missing", "denied", "inactive"), "PanelCompute.state", List.of("ready", "computing", "stale", "failed", "refused"), "Tabs.layout", List.of("tabs", "columns"), "Graph.layout", List.of("tree", "force"), "Surface.view", List.of("heatmap", "3d"), "GeoMap.mode", List.of("world", "region"), "DataField.type", List.of("string", "number", "boolean", "date", "datetime"), "PagesRef.mode", List.of("offset", "cursor"), "PagesRef.sort", List.of("client", "server"), "PagesRef.filter", List.of("client", "server"), "GridColumn.pinned", List.of("left", "right"), "GridColumn.agg", AGGS, "Measure.agg", AGGS, "Tree.mode", List.of("grid", "org", "sunburst", "icicle"), "DataChart.type", List.of("bar", "line", "area", "scatter", "pie", "donut", "heatmap", "histogram", "combo", "funnel", "box", "calendar"), "DataChart.stack", List.of("sum", "percent"), "Notice.tone", List.of("muted", "ok", "warn", "bad", "accent"),
            "Group.layout", List.of("stack", "columns", "grid"), "Block.is", List.of("heading", "para", "list", "code", "quote", "table", "rule", "image"),
            "ProseColumn.align", List.of("left", "center", "right"), "Image.fit", List.of("contain", "cover", "none"), "RouteRef.target", List.of("same", "new"),
            "PageView.chrome", List.of("full", "bare", "embed", "print"), "OverlayView.kind", List.of("dialog", "drawer"),
            "OverlayView.size", List.of("s", "m", "l"), "OverlayView.side", List.of("right", "left"), "FormAnswer.outcome", List.of("sent", "refused", "cancelled"),
            "FormProblem.severity", List.of("error", "warn"), "FeedState.state", ViewModel.FeedState.STATES, "LiveRef.flash", List.of("changes"), "Grid.rowModel", com.ash.drishtiplatform.rachana.model.PanelOptions.ROW_MODELS, "Grid.grandTotalRow", com.ash.drishtiplatform.rachana.model.GridKeys.GRAND_ROW, "Grid.dir", com.ash.drishtiplatform.rachana.model.GridKeys.DIR,
            "GridColumn.columnGroupShow", List.of("open", "closed"), "GridColumn.showWhen", List.of("open", "closed"), "Grid.grandTotalAt", com.ash.drishtiplatform.rachana.model.GridKeys.GRAND_ROW, "GridPivot.columnTotals", com.ash.drishtiplatform.rachana.model.GridKeys.COLUMN_TOTALS,
            "Alert.is", List.of("not-found", "denied", "unavailable", "needs-data", "needs-args", "not-yet", "soon", "error", "info"));

    /** Components written as a tone ({@link #TONES}); a Series' tone is the author's own word and stays free text. */
    static final List<String> TONED = List.of("Cell.tone", "Bar.tone", "Step.tone", "Marker.tone", "Event.tone", "Candles.tone", "GeoPoint.tone",
            "TreemapCell.tone", "Bullet.tone", "Band.tone", "Alert.tone");

    /** Fields the server always sends although the record would let them be left out. */
    static final Map<String, List<String>> REQUIRED = Ordered.map("ViewModel", List.of("ref", "title", "strip", "panels", "keys", "provenance", "timings", "contract"), "PanelView", List.of("id", "kind"), "Ref", List.of("kind", "id"), "LinkView", List.of("kind", "id"), "Patch", List.of("op"), "DataField", List.of("name"), "Grid", List.of("dataset"), "GridColumn", List.of("field"), "SortKey", List.of("field"), "Measure", List.of("field"), "Tree", List.of("dataset", "node"), "DataChart", List.of("dataset", "type"), "LiveRef", List.of("table"), "FeedState", List.of("state"), "Treemap", List.of("cells"), "TreemapCell", List.of("label", "value", "text"), "Bullet", List.of("text", "min", "max", "bands", "tone"), "Masked", List.of("$masked"), "Notice", List.of("id", "text"), "SpansData", List.of("dataset", "id", "start", "label"),
            "SpanMeasure", List.of("field"), "SequenceData", List.of("dataset", "id", "from", "at", "label"), "Participants", List.of("dataset", "id", "label"),
            "WordStyle", List.of("label"), "ThreadData", List.of("dataset", "id", "author", "at", "body"), "ThreadState", List.of("label"),
            "BoardData", List.of("dataset", "id", "column", "title", "columns"), "BoardColumn", List.of("value"),
            "BoardCounts", List.of("dataset", "column", "count"), "Prose", List.of("blocks"), "Block", List.of("is"), "Image", List.of("alt", "fit"),
            "Alert", List.of("is", "tone", "text"), "Span", List.of("text"), "PageView", List.of("chrome"), "Crumb", List.of("label"),
            "OverlayView", List.of("id", "kind", "title", "dismiss", "panels"), "HostPanel", List.of("kind", "options", "alt"),
            "FormAnswer", List.of("outcome"), "FormProblem", List.of("message", "severity"));

    /** The word of a mask reason or a notice's id (the Data Protocol's reason word): letters, digits, {@code _} and {@code -}, 1 to 64 characters. */
    static final String WORD = "^[A-Za-z0-9_-]{1,64}$";

    /** Shapes the types cannot say, by {@code Record.component} (contract 1.3): the mask tag's constant and the words' pattern. */
    static final Map<String, Map<String, Object>> SHAPES = Ordered.map("Masked.$masked", Ordered.map("const", true),
            "Masked.reason", Ordered.map("type", "string", "pattern", WORD), "Notice.id", Ordered.map("type", "string", "pattern", WORD));

    /** One line on each record, carried into the schema as its description. */
    static final Map<String, String> ABOUT = Ordered.map("ViewModel", "A bound view: everything a client renders, and nothing it must compute", "Cell", "One formatted value: text, an optional label, tone, link and the document path it came from", "LinkView", "A navigable link to another entity", "PanelView", "One panel: its id, kind and place, and its kind-specific data", "Provenance", "How the view was built: layout, source, generation, business date, freshness and masks", "KeyView", "A function key", "Frame", "One live-stream frame event: the patches that turn the client's view into the current one", "Patch", "One change to a rendered view", "Fields", "data of kv, status and provenance", "Table", "data of table and ladder", "Tabs", "data of tabs", "Chart", "data of line and area: numeric series over x labels", "Bars", "data of hbar", "Links", "data of links", "Text", "data of markdown", "Gauge", "data of gauge", "Surface", "data of surface: z[row][column] over x and y", "Waterfall", "data of waterfall", "Histogram", "data of histogram: bins computed on the server", "Scatter", "data of scatter", "Candles", "data of candlestick", "Graph", "data of graph", "Timeline", "data of timeline", "Pivot", "data of pivot", "Metric", "data of metric", "GeoMap", "data of map", "Dataset", "Rows by name that grid, tree and chart panels read (contract 1.1): raw values, formatted by the painter; one source", "DataField", "One field of a dataset: name, type, label and format", "Grid", "data of grid (contract 1.1): a dataset in a grid of typed columns, with groups, an order and a pivot", "Tree", "data of tree (contract 1.1): a hierarchy made of a dataset's rows", "DataChart", "data of chart (contract 1.1): a chart of a dataset", "Measure", "A figure made of a field's values", "GeoPoint", "A place drawn as a bubble over a map (contract 1.1)", "Masked", "A value the reader may not see (contract 1.3, PROTOCOL 3.2): the mask tag of a dataset value, and Cell.masked", "Notice", "A notice on a panel (contract 1.3, PROTOCOL 11): a fact about the reader's scope, derived from their rights and the request, never from rows", "AsOf", "The point of the data's history a view reads (contract 1.3, PROTOCOL 6.4): a business date, an instant, a host position, or more than one of them as the host resolved it");

    /** The schema's identifier. */
    public static final String ID = "https://ajsinha.github.io/drishti-rachana/spec/1/viewmodel.schema.json";

    private ViewModelSchema() {}

    private static Map<String, Class<? extends PanelData>> dataByKind() {
        Map<String, Class<? extends PanelData>> m = new LinkedHashMap<>();
        m.put("kv", PanelData.Fields.class);
        m.put("table", PanelData.Table.class);
        m.put("tabs", PanelData.Tabs.class);
        m.put("line", PanelData.Chart.class);
        m.put("area", PanelData.Chart.class);
        m.put("hbar", PanelData.Bars.class);
        m.put("ladder", PanelData.Table.class);
        m.put("links", PanelData.Links.class);
        m.put("status", PanelData.Fields.class);
        m.put("provenance", PanelData.Fields.class);
        m.put("markdown", PanelData.Text.class);
        m.put("gauge", PanelData.Gauge.class);
        m.put("surface", PanelData.Surface.class);
        m.put("waterfall", PanelData.Waterfall.class);
        m.put("histogram", PanelData.Histogram.class);
        m.put("scatter", PanelData.Scatter.class);
        m.put("candlestick", PanelData.Candles.class);
        m.put("graph", PanelData.Graph.class);
        m.put("timeline", PanelData.Timeline.class);
        m.put("pivot", PanelData.Pivot.class);
        m.put("metric", PanelData.Metric.class);
        m.put("map", PanelData.GeoMap.class);
        m.put("grid", PanelData.Grid.class);                  // contract 1.1
        m.put("tree", PanelData.Tree.class);
        m.put("chart", PanelData.DataChart.class);
        m.put("flow", PanelData.FlowPanel.class);             // contract 1.10: a form in steps (SPEC 2.18.5)
        m.put("form", PanelData.FormPanel.class);             // contract 1.2: a standalone form (the record spec/1/viewmodel.schema.json names; G4 R-1)
        m.put("live", PanelData.Grid.class);                  // contract 1.2: a grid over a live table
        m.put("treemap", PanelData.Treemap.class);
        m.put("bullet", PanelData.Bullet.class);
        m.put("spans", PanelData.SpansData.class);            // contract 1.4
        m.put("sequence", PanelData.SequenceData.class);
        m.put("thread", PanelData.ThreadData.class);
        m.put("board", PanelData.BoardData.class);
        m.put("group", PanelData.Group.class);                // contract 1.5
        m.put("prose", PanelData.Prose.class);
        m.put("image", PanelData.Image.class);
        m.put("alert", PanelData.Alert.class);
        m.put("host", PanelData.HostPanel.class);
        m.put("progress", PanelData.ProgressData.class);      // contract 1.13: the runs of a job (SPEC 2.21.2)
        return java.util.Collections.unmodifiableMap(m);
    }

    /**
     * The schema: a ViewModel at the root, every record under {@code $defs} ({@code Frame} for the live stream's events). Built from the
     * records at build time by {@code ViewCodeGenerator} (test sources) into {@code ViewModelSchemaText}; Core reads no record by reflection.
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> build() {
        return (Map<String, Object>) Json.read(ViewModelSchemaText.JSON);
    }
}
