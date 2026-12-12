/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

import com.ash.drishtiplatform.rachana.internal.CoreDecimal;
import com.ash.drishtiplatform.rachana.internal.NumberText;
import com.ash.drishtiplatform.rachana.internal.CoreText;
import com.ash.drishtiplatform.rachana.api.Node;
import com.ash.drishtiplatform.rachana.view.PanelData;
import com.ash.drishtiplatform.rachana.view.ViewModel.Cell;
import com.ash.drishtiplatform.rachana.view.ViewModel.LinkView;
import com.ash.drishtiplatform.rachana.el.Link;
import com.ash.drishtiplatform.rachana.el.Values;
import com.ash.drishtiplatform.rachana.format.Formats;
import com.ash.drishtiplatform.rachana.format.Tones;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.PanelOptions;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Binds the chart and aggregate panel kinds ({@code waterfall}, {@code histogram}, {@code scatter},
 * {@code candlestick}, {@code graph}, {@code timeline}, {@code pivot}) to a document. Each reads a list the Sutra
 * names, picks fields from its elements (a field name, a dotted path, or an expression over the row such as
 * {@code "@.dv01 * -1"}) and computes what the console draws: running totals, bins, aggregates. Rows without a usable
 * number are left out, never errors, and every kind stops at the {@link PanelLimits} it is given.
 *
 * <p>Stateless and thread-safe.
 */
final class ChartBinder {

    private static final MathContext SIGNIFICANT = new MathContext(6);

    private final Binder binder;
    private final Formats formats;
    private final LinkResolver catalog;
    private final PivotEngine pivotEngine;
    private final PanelLimits limits;

    ChartBinder(Binder binder, Formats formats, LinkResolver catalog, PanelLimits limits, PivotEngine pivotEngine) {
        this.pivotEngine = pivotEngine;
        this.binder = binder;
        this.formats = formats;
        this.catalog = catalog;
        this.limits = limits;
    }

    // ---- shared -------------------------------------------------------------------------------

    private Node list(Panel p, String option, BindContext c) {
        Object v = binder.eval(p.option(option).orElseThrow(), c.eval());
        Node n = v instanceof Node d ? d : Node.missing();
        return "rows".equals(option) ? binder.where(p, n, c.eval()) : n;
    }

    /**
     * Each kept row's place in the panel's data ({@code ev}, level 1.2): on a panel that emits on point-click, its row in {@code rows}
     * before {@code where} keeps some, which a click sends back; null when the panel emits nothing on point-click.
     */
    private String[] evs(Panel p, BindContext c) {
        if (!p.wiring().fires(com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK)) {
            return null;
        }
        Object v = binder.eval(p.option("rows").orElseThrow(), c.eval());
        Node all = v instanceof Node d ? d : Node.missing();
        int[] origin = binder.originals(p, all, c.eval());
        String[] out = new String[origin == null ? all.size() : origin.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = String.valueOf(origin == null ? i : origin[i]);
        }
        return out;
    }

    /**
     * What a point-click on a mark writes into the screen's state (level 1.2, I1 {@code set: { state, to }}), {@code @} the mark's row and
     * {@code #index} its place in the data before {@code where}; null when the panel's {@code on: point-click} writes no state.
     */
    private Map<String, Object> pointSet(Panel p, BindContext c, int[] at, Node row, int i) {
        if (at == null) {
            return null;
        }
        return binder.sets(com.ash.drishtiplatform.rachana.model.Effects.sets(p, com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK), c.eval().withRow(row, i < at.length ? at[i] : i));
    }

    /** The whole point-click effect list of a mark (see {@code Binder.on}), {@code @} its row; null when it is plain state writes. */
    private Map<String, Object> pointOn(Panel p, BindContext c, int[] at, Node row, int i) {
        if (at == null) {
            return null;
        }
        return binder.on(p, com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK, c.eval().withRow(row, i < at.length ? at[i] : i));
    }

    /** Each kept row's place in the panel's data when the panel's {@code on: point-click} has effects, else null. */
    private int[] pointRows(Panel p, BindContext c) {
        if (com.ash.drishtiplatform.rachana.model.Effects.list(p, com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK).isEmpty()) {
            return null;
        }
        Object v = binder.eval(p.option("rows").orElseThrow(), c.eval());
        Node all = v instanceof Node d ? d : Node.missing();
        int[] origin = binder.originals(p, all, c.eval());
        if (origin == null) {
            origin = new int[all.size()];
            for (int i = 0; i < origin.length; i++) {
                origin[i] = i;
            }
        }
        return origin;
    }

    private static String ev(String[] evs, int i) {
        return evs == null || i >= evs.length ? null : evs[i];
    }

    /** A row's value: an expression over the row when {@code spec} reads like one, else a field or dotted path. */
    private Object field(String spec, Node row, int index, BindContext c) {
        if (spec == null) {
            return null;
        }
        if (spec.startsWith("@") || spec.startsWith("$") || spec.indexOf('(') >= 0 || spec.indexOf(' ') >= 0) {
            return binder.eval(spec, c.eval().withRow(row, index));
        }
        if (spec.indexOf('.') >= 0) {
            return row.at(spec);
        }
        Node v = row.get(spec);
        // a panel's default field names (open, close, label, value, date ...) read the UPPER_SNAKE attribute when the row has that instead
        return v.isMissing() ? row.get(CoreText.upper(spec)) : v;
    }

    private static String text(Object v) {
        return Values.text(Values.simplify(v));
    }

    /** {@code v} in format {@code fmt}; with no format, six significant digits (bin edges must not print 0.30000000000000004). */
    private String format(String fmt, double v) {
        if (fmt == null) {
            return Double.isFinite(v) ? CoreDecimal.round(new BigDecimal(v), SIGNIFICANT).stripTrailingZeros().toPlainString() : "—";
        }
        return formats.format(fmt, Values.normalise(v));
    }

    /** The entity a value names: a link, or an id a pack recognises; null otherwise. */
    private LinkView linkOf(Object value) {
        Object v = Values.placed(value);
        if (v instanceof Link l) {
            return binder.linkView(l);
        }
        String id = text(v);
        return id.isEmpty() ? null : catalog.kindOf(id).map(k -> binder.linkView(k, id)).orElse(null);
    }

    // ---- waterfall ----------------------------------------------------------------------------

    PanelData waterfall(Panel p, BindContext c) {
        Node rows = list(p, "rows", c);
        String label = p.option("label").orElse("label");
        String value = p.option("value").orElse("value");
        String total = p.option("total").orElse("total");
        String fmt = p.option("fmt").orElse(null);
        // gain-loss (the default): rises in the theme's good colour, falls in its bad one; theme: its positive and
        // negative colours (colour-blind friendly). Totals are neutral either way.
        boolean gainLoss = !"theme".equals(p.option("colors").orElse("gain-loss"));
        String rise = gainLoss ? "ok" : "pos";
        String fall = gainLoss ? "bad" : "neg";
        List<PanelData.Step> steps = new ArrayList<>();
        double run = 0;
        boolean masked = false;
        int n = Math.min(rows.size(), limits.maxPoints());
        String[] evs = evs(p, c);
        int[] at = pointRows(p, c);
        for (int i = 0; i < n; i++) {
            Node row = rows.get(i);
            Object x = field(value, row, i, c);
            masked |= Values.masked(x);
            double v = Values.number(x);
            if (!Double.isFinite(v)) {
                continue;   // a step without a number is not a bar (nor a masked one: it is never added up)
            }
            String l = text(field(label, row, i, c));
            if (Values.truthy(field(total, row, i, c))) {
                steps.add(new PanelData.Step(l, v, 0, v, format(fmt, v), "muted", true, ev(evs, i), pointSet(p, c, at, row, i), pointOn(p, c, at, row, i)));
                run = v;
            } else {
                steps.add(new PanelData.Step(l, v, run, run + v, format(fmt, v), v < 0 ? fall : rise, false, ev(evs, i), pointSet(p, c, at, row, i), pointOn(p, c, at, row, i)));
                run += v;
            }
        }
        String sum = p.option("sum").orElse(null);
        if (sum != null && !steps.isEmpty()) {
            steps.add(new PanelData.Step(sum, run, 0, run, masked ? Node.MASK : format(fmt, run), "muted", true));
        }
        return new PanelData.Waterfall(steps, p.option("unit").orElse(null));
    }

    // ---- histogram ----------------------------------------------------------------------------

    /**
     * A histogram of bins the server computed (level 1.7, SPEC 2.15.9): each row is one bin, {@code from}, {@code to} and {@code count} fields of it; a
     * row whose edges or count are not numbers is dropped (counted in {@code dropped}); nothing is binned here.
     */
    private PanelData binnedHistogram(Panel p, BindContext c) {
        Node rows = list(p, "rows", c);
        String fmt = p.option("fmt").orElse(null);
        String fromF = p.option("from").orElseThrow();
        String toF = p.option("to").orElseThrow();
        String countF = p.option("count").orElseThrow();
        List<PanelData.Bin> bins = new ArrayList<>();
        int total = 0;
        int dropped = Math.max(0, rows.size() - limits.maxPoints());
        for (int i = 0; i < Math.min(rows.size(), limits.maxPoints()); i++) {
            Node row = rows.get(i);
            double from = Values.number(field(fromF, row, i, c));
            double to = Values.number(field(toF, row, i, c));
            double n = Values.number(field(countF, row, i, c));
            if (!Double.isFinite(from) || !Double.isFinite(to) || !Double.isFinite(n) || n < 0) {
                dropped++;
                continue;
            }
            bins.add(new PanelData.Bin(from, to, (int) Math.round(n), format(fmt, from) + " to " + format(fmt, to)));
            total += (int) Math.round(n);
        }
        return new PanelData.Histogram(bins, markers(p, c, fmt), total, dropped, fmt, p.option("unit").orElse(null));
    }

    PanelData histogram(Panel p, BindContext c) {
        if (p.options().containsKey("from")) {
            return binnedHistogram(p, c);
        }
        Node rows = list(p, "rows", c);
        String value = p.option("value").orElse(null);
        String fmt = p.option("fmt").orElse(null);
        double[] xs = new double[Math.min(rows.size(), limits.maxValues())];
        int count = 0;
        int dropped = Math.max(0, rows.size() - xs.length);
        double lo = Double.POSITIVE_INFINITY;
        double hi = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < xs.length; i++) {
            double v = Values.number(value == null ? rows.get(i) : field(value, rows.get(i), i, c));
            if (!Double.isFinite(v)) {
                dropped++;
                continue;
            }
            xs[count++] = v;
            lo = Math.min(lo, v);
            hi = Math.max(hi, v);
        }
        List<PanelData.Marker> markers = markers(p, c, fmt);
        if (count == 0) {
            return new PanelData.Histogram(List.of(), markers, 0, dropped, fmt, p.option("unit").orElse(null));
        }
        int k = p.options().get("bins") instanceof Number b ? b.intValue() : (int) Math.max(5, Math.min(40, Math.round(Math.sqrt(count))));
        if (hi == lo) {
            k = 1;
        }
        double width = (hi - lo) / k;
        int[] counts = new int[k];
        for (int i = 0; i < count; i++) {
            int at = width == 0 ? 0 : (int) ((xs[i] - lo) / width);
            counts[Math.min(k - 1, Math.max(0, at))]++;
        }
        List<PanelData.Bin> bins = new ArrayList<>(k);
        for (int b = 0; b < k; b++) {
            double from = lo + b * width;
            double to = b == k - 1 ? hi : lo + (b + 1) * width;
            bins.add(new PanelData.Bin(from, to, counts[b], format(fmt, from) + " to " + format(fmt, to)));
        }
        return new PanelData.Histogram(bins, markers, count, dropped, fmt, p.option("unit").orElse(null));
    }

    private List<PanelData.Marker> markers(Panel p, BindContext c, String fmt) {
        List<PanelData.Marker> out = new ArrayList<>();
        if (p.options().get("markers") instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> m && m.get("value") != null) {
                    double v;
                    try {
                        v = Values.number(binder.eval(String.valueOf(m.get("value")), c.eval()));
                    } catch (RuntimeException e) {
                        com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
                        v = Double.NaN;     // a marker the document cannot give is left out, the histogram still draws
                    }
                    if (Double.isFinite(v)) {
                        String tone = m.get("tone") == null ? "accent" : Tones.resolve(String.valueOf(m.get("tone")), v);
                        out.add(new PanelData.Marker(m.get("label") == null ? null : String.valueOf(m.get("label")), v, format(fmt, v),
                                tone == null ? "accent" : tone));
                    }
                }
            }
        }
        return out;
    }

    // ---- scatter ------------------------------------------------------------------------------

    PanelData scatter(Panel p, BindContext c) {
        Node rows = list(p, "rows", c);
        String[] evs = evs(p, c);
        int[] at = pointRows(p, c);
        String x = p.option("x").orElseThrow();
        String y = p.option("y").orElseThrow();
        String size = p.option("size").orElse(null);
        String label = p.option("label").orElse(null);
        String group = p.option("group").orElse(null);
        String fmt = p.option("fmt").orElse(null);
        String xFmt = p.option("xFmt").orElse(fmt);
        Set<String> groups = new LinkedHashSet<>();
        List<PanelData.Point> points = new ArrayList<>();
        int more = 0;
        for (int i = 0; i < rows.size(); i++) {
            Node row = rows.get(i);
            double xv = Values.number(field(x, row, i, c));
            double yv = Values.number(field(y, row, i, c));
            if (!Double.isFinite(xv) || !Double.isFinite(yv)) {
                continue;
            }
            if (points.size() >= limits.maxPoints()) {
                more++;
                continue;
            }
            Double sv = null;
            if (size != null) {
                double s = Values.number(field(size, row, i, c));
                sv = Double.isFinite(s) ? Math.abs(s) : null;
            }
            Object lv = label == null ? null : field(label, row, i, c);
            String g = group == null ? null : text(field(group, row, i, c));
            if (g != null && !g.isEmpty()) {
                groups.add(g);
            }
            points.add(new PanelData.Point(xv, yv, sv, format(xFmt, xv), format(fmt, yv), lv == null ? null : text(lv),
                    g == null || g.isEmpty() ? null : g, lv == null ? null : linkOf(lv), ev(evs, i), pointSet(p, c, at, row, i), pointOn(p, c, at, row, i)));
        }
        return new PanelData.Scatter(points, List.copyOf(groups), p.option("xLabel").orElse(x), p.option("yLabel").orElse(y), size != null, more);
    }

    // ---- candlestick --------------------------------------------------------------------------

    PanelData candlestick(Panel p, BindContext c) {
        Node rows = list(p, "rows", c);
        String[] evs = evs(p, c);
        int[] at = pointRows(p, c);
        String x = p.option("x").orElse("date");
        String[] ohlc = {p.option("open").orElse("open"), p.option("high").orElse("high"), p.option("low").orElse("low"),
            p.option("close").orElse("close")};
        String volume = p.option("volume").orElse(null);
        String fmt = p.option("fmt").orElse(null);
        List<PanelData.Candle> candles = new ArrayList<>();
        boolean anyVolume = false;
        for (int i = Math.max(0, rows.size() - limits.maxPoints()); i < rows.size(); i++) {
            Node row = rows.get(i);
            double[] v = new double[4];
            boolean ok = true;
            for (int k = 0; k < 4; k++) {
                v[k] = Values.number(field(ohlc[k], row, i, c));
                ok &= Double.isFinite(v[k]);
            }
            if (!ok) {
                continue;   // a bar needs all four prices
            }
            Double vol = null;
            if (volume != null) {
                double d = Values.number(field(volume, row, i, c));
                vol = Double.isFinite(d) ? d : null;
                anyVolume |= vol != null;
            }
            double hi = Math.max(v[1], Math.max(v[0], v[3]));
            double lo = Math.min(v[2], Math.min(v[0], v[3]));
            candles.add(new PanelData.Candle(text(field(x, row, i, c)), v[0], hi, lo, v[3], vol,
                    format(fmt, v[0]), format(fmt, hi), format(fmt, lo), format(fmt, v[3]), vol == null ? null : formats.format("amount0", Values.normalise(vol)),
                    ev(evs, i), pointSet(p, c, at, row, i), pointOn(p, c, at, row, i)));
        }
        String last = null;
        String change = null;
        String tone = null;
        if (!candles.isEmpty()) {
            PanelData.Candle end = candles.get(candles.size() - 1);
            double prev = candles.size() > 1 ? candles.get(candles.size() - 2).close() : end.open();
            last = format(fmt, end.close());
            double d = end.close() - prev;
            change = (d > 0 ? "+" : d < 0 ? "−" : "") + format(fmt, Math.abs(d)) + (prev == 0 ? "" : " (" + (d > 0 ? "+" : d < 0 ? "−" : "")
                    + formats.format("pct2", Math.abs(d / prev)) + ")");
            tone = Tones.resolve("sign", d);
        }
        return new PanelData.Candles(candles, anyVolume, last, change, tone, fmt, p.option("unit").orElse(null));
    }

    // ---- graph --------------------------------------------------------------------------------

    PanelData graph(Panel p, BindContext c) {
        Node nodes = list(p, "nodes", c);
        Node edges = p.option("edges").isPresent() ? list(p, "edges", c) : Node.missing();
        String label = p.option("label").orElse("label");
        String group = p.option("group").orElse("type");
        String self = c.doc().ref().id();
        List<PanelData.Node> out = new ArrayList<>();
        Set<String> ids = new LinkedHashSet<>();
        int more = 0;
        for (int i = 0; i < nodes.size(); i++) {
            Node n = nodes.get(i);
            String id = either(n, "id").asText();
            if (id.isEmpty() || !ids.add(id)) {
                continue;   // a node needs an id, once
            }
            if (out.size() >= limits.maxNodes()) {
                more++;
                ids.remove(id);
                continue;
            }
            String kind = either(n, "kind").asText();
            LinkView link = kind.isEmpty() ? linkOf(id) : binder.linkView(kind, id);
            String l = text(field(label, n, i, c));
            String g = text(field(group, n, i, c));
            out.add(new PanelData.Node(id, l.isEmpty() ? id : l, g.isEmpty() ? null : g, link, id.equals(self)));
        }
        List<PanelData.Edge> lines = new ArrayList<>();
        for (int i = 0; i < edges.size() && lines.size() < 2 * limits.maxNodes(); i++) {
            Node e = edges.get(i);
            String from = either(e, "from").asText();
            String to = either(e, "to").asText();
            if (ids.contains(from) && ids.contains(to)) {
                String l = either(e, "label").asText();
                lines.add(new PanelData.Edge(from, to, l.isEmpty() ? null : l));
            }
        }
        return new PanelData.Graph(out, lines, p.option("layout").orElse("tree"), more);
    }

    /** A node's or an edge's own field (id, kind, from, to, label), as the document writes it: lower case or UPPER_SNAKE (ID, FROM). */
    private static Node either(Node n, String field) {
        Node v = n.get(field);
        return v.isMissing() ? n.get(CoreText.upper(field)) : v;
    }

    // ---- timeline -----------------------------------------------------------------------------

    PanelData timeline(Panel p, BindContext c) {
        Node rows = list(p, "rows", c);
        String[] evs = evs(p, c);
        int[] at = pointRows(p, c);
        String date = p.option("date").orElse("date");
        String label = p.option("label").orElse("event");
        String detail = p.option("detail").orElse("description");
        String status = p.option("status").orElse("status");
        String tone = p.option("tone").orElse("status");
        List<PanelData.Event> events = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            Node row = rows.get(i);
            String d = text(field(date, row, i, c));
            String l = text(field(label, row, i, c));
            if (d.isEmpty() && l.isEmpty()) {
                continue;
            }
            Object sv = field(status, row, i, c);
            String s = text(sv);
            String dt = text(field(detail, row, i, c));
            events.add(new PanelData.Event(d, l, dt.isEmpty() ? null : dt, s.isEmpty() ? null : s, s.isEmpty() ? null : Tones.resolve(tone, sv),
                    ev(evs, i), pointSet(p, c, at, row, i), pointOn(p, c, at, row, i)));
        }
        boolean producersOrder = p.options().get(com.ash.drishtiplatform.rachana.parse.SutraBlocks.PANEL_LEVEL) instanceof String own   // SPEC 2.11.17: a lower fragment's level
                ? com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(own, "1.4") : c.atLeast("1.4");
        if (producersOrder) {                     // level 1.4 (SPEC 2.11.9 item 2): the producer's order; the last events kept, the rest worded
            int more = Math.max(0, events.size() - limits.maxEvents());
            String words = more == 0 ? null : formats.format("amount0", (long) more) + " earlier " + (more == 1 ? "event" : "events") + " not shown";
            return new PanelData.Timeline(more == 0 ? events : List.copyOf(events.subList(more, events.size())), more, words);
        }
        // ISO dates and timestamps sort as text; undated events keep their place at the start
        events.sort(Comparator.comparing(PanelData.Event::date));
        int more = Math.max(0, events.size() - limits.maxEvents());
        return new PanelData.Timeline(more == 0 ? events : List.copyOf(events.subList(more, events.size())), more);
    }

    // ---- pivot --------------------------------------------------------------------------------

    /** A group of a pivot's rows: its keys from the outermost level down, and the groups nested in it (none for a leaf). */
    private static final class Group {
        final String key;
        final List<String> path;
        final Map<String, Group> kids = new LinkedHashMap<>();

        Group(String key, List<String> path) {
            this.key = key;
            this.path = path;
        }
    }

    /** The fields a pivot groups its rows by, outermost first: {@code by} as one field name or a list of them. */
    static List<String> pivotBy(Panel p) {
        Object by = p.options().get("by");
        if (by instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        return List.of(String.valueOf(by));
    }

    /** Levels a tree shows open at first: {@code expand} (default 1), where {@code all} opens every level. */
    static int expandLevels(Panel p) {
        Object v = p.options().get("expand");
        if (v instanceof Number n) {
            return (int) Math.max(1, Math.min(n.longValue(), PanelOptions.EXPAND_ALL));
        }
        return "all".equals(v) ? PanelOptions.EXPAND_ALL : 1;
    }

    /** The pivot engine's function of a pivot panel's {@code agg} over the value column {@code v}. */
    private static String measure(String agg) {
        return switch (agg) {
            case "count" -> "count()";
            case "avg", "min", "max" -> agg + "(v)";
            default -> "sum(v)";
        };
    }

    /**
     * The pivot engine's function of a pivot panel's {@code value} written as a Rachana aggregate over the row ({@code sum(@.MTM)},
     * {@code percentile(@.PNL, 0.99)}; spec/1/SPEC.md part 3), over the value column {@code v}; refused in words for an aggregate of
     * two inputs or of text, which a panel's one value column cannot carry.
     */
    private static String measure(com.ash.drishtiplatform.rachana.el.Functions.AggregateCall call) {
        String args = call.options().isEmpty() ? "" : ", " + String.join(", ", call.options().stream().map(String::valueOf).toList());
        return switch (call.name()) {
            case "count" -> "sum(v)";                                     // v is 1 for a row whose input is not empty, else 0
            case "sum", "avg", "min", "max", "median", "percentile", "variance", "stddev", "variance_pop", "stddev_pop" ->
                    ("variance_pop".equals(call.name()) ? "var_pop" : call.name()) + "(v" + args + ")";
            default -> throw new com.ash.drishtiplatform.rachana.RachanaException(com.ash.drishtiplatform.rachana.RachanaCode.EL_EVAL, "a pivot panel's value is "
                    + "one aggregate of one number per row (sum, count, avg, min, max, median, percentile, variance, stddev); "
                    + call.name() + " is not (use a table's pivot: for it)");
        };
    }

    /** A grouping as its header shows it: a plain path over the row ({@code @.BOOK}, {@code @.LEG.CURRENCY}) by its field; else as written. */
    static String shown(String spec) {
        return spec != null && spec.matches("@\\.[A-Za-z_][A-Za-z0-9_.]*") ? spec.substring(2) : spec;
    }

    /** One figure of a pivot's cells: the expression of the rows it reads, its heading and its format. */
    private record Figure(String expr, String label, String fmt, com.ash.drishtiplatform.rachana.el.Functions.AggregateCall call, String tone, String icon, boolean bar, boolean heat) {

        Figure(String expr, String label, String fmt, com.ash.drishtiplatform.rachana.el.Functions.AggregateCall call) {
            this(expr, label, fmt, call, null, null, false, false);
        }
    }

    /** The figures of a pivot by the rows and the columns they sit under ({@code path} and {@code cols} empty: every row, every column); NaN when there is none. */
    private interface Figures {
        double at(List<String> path, List<String> cols, int measure);

        /** The row a cell was read from (agg none: the data row or the totals row of that place), or null when the engine worked it out. */
        default com.ash.drishtiplatform.rachana.el.EvalContext rowOf(List<String> path, List<String> cols) {
            return null;
        }
    }

    /** The separator inside a column's key of several across fields. */
    private static final String JOIN = "\u001f";

    /**
     * A pivot panel (Rachana {@code kind: pivot}): its rows grouped by {@code by} (nested when a list) and {@code across}, every cell,
     * subtotal and total computed by the pivot engine (drishti-bicompute; SPEC.md section 26.10: nothing else aggregates) over the
     * rows held in memory, each from its own rows. {@code by}, {@code across} and {@code value} take field names or Rachana paths over
     * the row ({@code "@.BOOK"}, {@code upper(@.DESK)}); {@code value} may be an aggregate of the engine written in Rachana
     * ({@code sum(@.MTM)}, {@code percentile(@.PNL, 0.99)}), which then replaces {@code agg}. The groups keep the order the rows first
     * show them; at most {@code pivotColumns} columns are drawn (the rest still count in the row totals and the grand total) and
     * {@code pivotRows} leaf rows.
     *
     * <p>Language 1.7, the matrix (SPEC 2.15.10): {@code values} (1 to 8 figures in a cell, each its own aggregate), {@code across} as a list of 0 to 2
     * fields, {@code rowSubtotals}, {@code columnSubtotals}, and {@code agg: none}, where each row is a cell the server already worked out and
     * {@code totalsFrom} gives every subtotal and total: the binder then adds nothing up. {@code stepped}, {@code valuesOn} and {@code measures} are
     * written for the painter, which arranges and never computes.
     */
    PanelData pivot(Panel p, BindContext c) {
        Node rows = list(p, "rows", c);
        List<String> bys = pivotBy(p);
        List<String> acrosses = com.ash.drishtiplatform.rachana.model.MatrixKeys.across(p.options());
        boolean matrix = com.ash.drishtiplatform.rachana.model.MatrixKeys.uses(p.options());
        boolean several = p.options().get("values") instanceof List<?>;
        String agg = several ? p.option("agg").orElse("sum") : null;
        String panelFmt = p.option("fmt").orElse(null);
        List<Figure> figures = new ArrayList<>();
        if (several) {
            for (Object item : (List<?>) p.options().get("values")) {
                Map<?, ?> m = (Map<?, ?>) item;
                String f = String.valueOf(m.get("field"));
                com.ash.drishtiplatform.rachana.el.Functions.AggregateCall call = f.indexOf('(') > 0
                        ? com.ash.drishtiplatform.rachana.el.Functions.aggregateCall(binder.compile(f)).orElse(null) : null;
                figures.add(new Figure(f, m.get("label") == null ? shown(f) : String.valueOf(m.get("label")), m.get("fmt") == null ? panelFmt : String.valueOf(m.get("fmt")), call,
                        m.get("tone") == null ? null : String.valueOf(m.get("tone")), m.get("icon") == null ? null : String.valueOf(m.get("icon")), Boolean.TRUE.equals(m.get("bar")),
                        Boolean.TRUE.equals(m.get("heat"))));
            }
        } else {
            String value = p.option("value").orElse(null);
            com.ash.drishtiplatform.rachana.el.Functions.AggregateCall call = value != null && value.indexOf('(') > 0
                    ? com.ash.drishtiplatform.rachana.el.Functions.aggregateCall(binder.compile(value)).orElse(null) : null;
            agg = call != null ? call.name() : value == null ? "count" : p.option("agg").orElse("sum");
            figures.add(new Figure(value, null, agg.equals("count") ? null : panelFmt, call));
        }
        boolean none = "none".equals(agg);
        String tone = p.option("tone").orElse(null);
        boolean heat = Boolean.TRUE.equals(p.options().get("heat"));
        boolean totals = !Boolean.FALSE.equals(p.options().get("totals"));
        boolean rowSubs = !Boolean.FALSE.equals(p.options().get("rowSubtotals"));
        boolean colSubs = totals && !Boolean.FALSE.equals(p.options().get("columnSubtotals")) && !acrosses.isEmpty();
        boolean nested = bys.size() > 1;
        int k = bys.size(), a = acrosses.size(), mc = figures.size();
        String[] functions = new String[mc];
        for (int m = 0; m < mc; m++) {
            Figure f = figures.get(m);
            functions[m] = none ? null : f.call() != null ? measure(f.call()) : measure(f.expr() == null ? "count" : agg);
        }
        List<PivotEngine.Field> fields = new ArrayList<>();
        for (int j = 0; j < k; j++) {
            fields.add(new PivotEngine.Field("b" + j, "string", bys.get(j), ""));
        }
        for (int j = 0; j < Math.max(1, a); j++) {
            fields.add(new PivotEngine.Field(a == 2 ? "x" + j : "x", "string", a == 0 ? "" : acrosses.get(j), ""));
        }
        fields.add(new PivotEngine.Field("v", "number", figures.get(0).expr() == null ? "rows" : figures.get(0).expr(), ""));
        Group root = new Group("", List.of());
        LinkedHashSet<String> columns = new LinkedHashSet<>();
        List<List<Object[]>> data = new ArrayList<>();
        for (int m = 0; m < mc; m++) {
            data.add(new ArrayList<>());
        }
        Map<String, double[]> cellsOfRows = new LinkedHashMap<>();           // agg none: the rows' own figures, by place
        Map<String, com.ash.drishtiplatform.rachana.el.EvalContext> rowsOfCells = new java.util.HashMap<>();   // agg none: the row each place was read from (a figure's tone and icon read it)
        boolean[] hidden = new boolean[mc];
        int xs = Math.max(1, a);
        int n = Math.min(rows.size(), limits.maxValues());
        for (int i = 0; i < n; i++) {
            Node row = rows.get(i);
            double[] v = new double[mc];
            boolean any = false;
            boolean[] ok = new boolean[mc];
            for (int m = 0; m < mc; m++) {
                Figure f = figures.get(m);
                Object x;
                if (f.call() != null) {
                    Object in = f.call().input().eval(c.eval().withRow(row, i));
                    x = "count".equals(f.call().name()) && !Values.masked(in) ? (Values.isNull(in) ? 0 : 1) : in;
                } else {
                    x = f.expr() == null ? 1 : field(f.expr(), row, i, c);
                }
                boolean mask = Values.masked(x);
                hidden[m] |= mask;
                v[m] = mask ? 0 : Values.number(x);           // its group still shows; the values are masked below
                ok[m] = Double.isFinite(v[m]);
                any |= ok[m];
            }
            if (!any && !none) {
                continue;                                   // agg none: a row of null figures is still a cell the server wrote: it names its group and its column
            }
            List<String> parts = new ArrayList<>(a);
            for (int j = 0; j < a; j++) {
                parts.add(key(field(acrosses.get(j), row, i, c)));
            }
            String col = String.join(JOIN, parts);
            boolean shown = a == 0 || columns.contains(col) || columns.size() < limits.pivotColumns();
            if (shown && a > 0) {
                columns.add(col);
            }
            Group at = root;
            List<String> path = new ArrayList<>(k);
            for (int j = 0; j < k; j++) {
                String key = key(field(bys.get(j), row, i, c));
                path.add(key);
                List<String> here = List.copyOf(path);
                at = at.kids.computeIfAbsent(key, kk -> new Group(String.join("\u001f", here), here));
            }
            if (none) {
                if (shown) {
                    rowsOfCells.put(place(path, parts), c.eval().withRow(row, i));
                }
                if (shown && cellsOfRows.put(place(path, parts), v) != null) {
                    throw new IllegalArgumentException("RCH-2029 pivot panel '" + p.id() + "' has two rows for the cell " + describe(path, parts)
                            + " (with 'agg: none' each cell is one row: the server writes one row for each)");
                }
                continue;
            }
            for (int m = 0; m < mc; m++) {
                if (!ok[m]) {
                    continue;
                }
                Object[] r = new Object[k + xs + 1];
                for (int j = 0; j < k; j++) {
                    r[j] = path.get(j);
                }
                for (int j = 0; j < xs; j++) {
                    r[k + j] = a == 0 ? "" : shown ? parts.get(j) : MORE;          // a column past the limit: in the totals, not drawn
                }
                r[k + xs] = v[m];
                data.get(m).add(r);
            }
        }
        List<String> cols = List.copyOf(columns);
        List<List<String>> colParts = new ArrayList<>();
        for (String col : cols) {
            colParts.add(List.of(col.split(JOIN, -1)));
        }
        Figures figs;
        if (none) {
            Node trows = p.option("totalsFrom").isPresent() && totals ? binder.eval(p.option("totalsFrom").get(), c.eval()) instanceof Node t ? t : Node.missing() : Node.missing();
            java.util.Set<String> totalPlaces = new java.util.LinkedHashSet<>();
            for (int i = 0; i < trows.size(); i++) {
                Node row = trows.get(i);
                List<String> path = new ArrayList<>();
                for (int j = 0; j < k && present(field(bys.get(j), row, i, c)); j++) {
                    path.add(key(field(bys.get(j), row, i, c)));
                }
                List<String> parts = new ArrayList<>();
                for (int j = 0; j < a && present(field(acrosses.get(j), row, i, c)); j++) {
                    parts.add(key(field(acrosses.get(j), row, i, c)));
                }
                double[] v = new double[mc];
                for (int m = 0; m < mc; m++) {
                    Object x = figures.get(m).expr() == null ? null : field(figures.get(m).expr(), row, i, c);
                    hidden[m] |= Values.masked(x);
                    v[m] = x == null || Values.masked(x) ? Double.NaN : Values.number(x);
                }
                if (!totalPlaces.add(place(path, parts))) {
                    throw new IllegalArgumentException("RCH-2029 pivot panel '" + p.id() + "' has two totals rows for " + describe(path, parts) + " ('totalsFrom' gives one row for each total)");
                }
                rowsOfCells.putIfAbsent(place(path, parts), c.eval().withRow(row, i));
                cellsOfRows.putIfAbsent(place(path, parts), v);                // a row of the data for the same place keeps its own figure
            }
            figs = new Figures() {
                @Override
                public double at(List<String> path, List<String> cp, int m) {
                    double[] v = cellsOfRows.get(place(path, cp));
                    return v == null ? Double.NaN : v[m];
                }

                @Override
                public com.ash.drishtiplatform.rachana.el.EvalContext rowOf(List<String> path, List<String> cp) {
                    return rowsOfCells.get(place(path, cp));
                }
            };
        } else {
            List<Map<String, Map<String, Object>>> engine = new ArrayList<>();
            for (int m = 0; m < mc; m++) {
                engine.add(engineCells(fields, data.get(m), k, xs, a == 0 ? 1 : a, functions[m]));
            }
            figs = (path, cp, m) -> figure(engine.get(m), path.isEmpty() ? "*" : rowKey(path), colKey(cp, a));
        }
        List<PanelData.PivotRow> out = new ArrayList<>();
        double[] range = {Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};
        int[] leaves = {0, 0};                                         // leaf groups shown, leaf groups in all
        List<List<String>> places = a == 0 ? List.of(List.of()) : colParts;
        Layout layout = new Layout(figures, places, tone, totals, rowSubs, colSubs, several, matrix);
        emitGroups(root, nested, figs, layout, out, range, leaves);
        List<Cell> foot = null;
        if (totals) {
            foot = new ArrayList<>();
            for (List<String> cp : places) {
                for (int m = 0; m < mc; m++) {
                    foot.add(figure(figs.at(List.of(), cp, m), figures.get(m), tone, figs.rowOf(List.of(), cp)));
                }
            }
            if (colSubs) {
                for (int m = 0; m < mc; m++) {
                    foot.add(figure(figs.at(List.of(), List.of(), m), figures.get(m), tone, figs.rowOf(List.of(), List.of())));
                }
            }
        }
        int more = leaves[1] - leaves[0];
        List<String> levels = nested ? bys.stream().map(ChartBinder::shown).toList() : null;
        Integer expand = nested ? expandLevels(p) : null;
        String by = String.join(" › ", bys.stream().map(ChartBinder::shown).toList());
        String acrossHead = a == 0 ? null : String.join(" › ", acrosses.stream().map(ChartBinder::shown).toList());
        if (!matrix) {
            if (hidden[0]) {
                return maskedPivot(by, cols, out, foot, agg, more, levels, expand, nested ? shown(acrosses.get(0)) : null);
            }
            return new PanelData.Pivot(by, cols, marked(p, c, cols, 1, out), foot, agg, heat, Double.isFinite(range[0]) ? range[0] : null,
                    Double.isFinite(range[1]) ? range[1] : null, more, levels, expand, nested ? shown(acrosses.get(0)) : null);
        }
        for (int m = 0; m < mc; m++) {                                  // a masked figure reads the mask in every cell, the empty ones too, and no total is added up
            if (hidden[m]) {
                out = masked(out, foot, mc, m);
                foot = foot == null ? null : maskedFoot(foot, mc, m);
            }
        }
        out = scaled(out, figures, mc);                                  // K2: each figure's data bar and colour scale over its leaf cells
        String valuesOn = p.option("valuesOn").orElse(null);
        Boolean stepped = p.options().get("stepped") instanceof Boolean b ? b : null;
        List<List<String>> paths = a == 2 ? colParts : null;
        return new PanelData.Pivot(by, cols, marked(p, c, cols, mc, out), foot, agg, heat && mc == 1, mc == 1 && Double.isFinite(range[0]) ? range[0] : null,
                mc == 1 && Double.isFinite(range[1]) ? range[1] : null, more, levels, expand, acrossHead, stepped, valuesOn,
                several ? figures.stream().map(Figure::label).toList() : null, paths, p.option("subtotalsAt").orElse(null));
    }

    /** How a pivot's rows and totals are laid out: its figures, the places of its columns and which totals it shows. */
    private record Layout(List<Figure> figures, List<List<String>> places, String tone, boolean totals, boolean rowSubs, boolean colSubs, boolean several, boolean matrix) {}

    /** A cell's place among the figures the server wrote: the keys of its rows and of its columns. */
    private static String place(List<String> path, List<String> cols) {
        return path.size() + ":" + String.join(JOIN, path) + "|" + cols.size() + ":" + String.join(JOIN, cols);
    }

    /** Whether a totals row names the field: the row has it. A null there is the null group (its key, as in the data rows); only a field the row lacks is left out. */
    private static boolean present(Object v) {
        return !(v instanceof Node nd && nd.isMissing());
    }

    /** A cell's place in words for a problem: its row group and its column. */
    private static String describe(List<String> path, List<String> cols) {
        return "(" + (path.isEmpty() ? "all rows" : String.join(" / ", path)) + ", " + (cols.isEmpty() ? "all columns" : String.join(" / ", cols)) + ")";
    }

    /** A column's key as the engine writes it: the first {@code across} coordinates ({@code x=…}, or {@code x0=…|x1=…}); {@code *} for every column. */
    private String colKey(List<String> cols, int across) {
        if (cols.isEmpty()) {
            return "*";
        }
        if (across < 2) {
            return "x=" + cols.get(0);
        }
        Map<String, String> m = new java.util.TreeMap<>();
        for (int j = 0; j < cols.size(); j++) {
            m.put("x" + j, cols.get(j));
        }
        return pivotEngine.key(m);
    }

    /**
     * A pivot's cells as marks (level 1.2) on a panel with point-click: each cell with a figure carries what a click writes or runs and,
     * on a panel that emits on point-click, {@code ev} (its place among the cells, row by row: {@code row * cells + cell}), {@code @} the cell
     * ({@link Binder#pivotMark}); an empty cell keeps its place and carries nothing. With several figures a cell is one figure of a column
     * ({@code measures} of them for each column).
     */
    private List<PanelData.PivotRow> marked(Panel p, BindContext c, List<String> cols, int measures, List<PanelData.PivotRow> rows) {
        boolean emits = p.wiring().fires(com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK);
        if (!emits && com.ash.drishtiplatform.rachana.model.Effects.list(p, com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK).isEmpty()) {
            return rows;
        }
        List<PanelData.PivotRow> out = new ArrayList<>(rows.size());
        for (int r = 0; r < rows.size(); r++) {
            PanelData.PivotRow row = rows.get(r);
            List<Cell> cells = new ArrayList<>(row.cells().size());
            for (int k = 0; k < row.cells().size(); k++) {
                Double v = k < row.values().size() ? row.values().get(k) : null;
                int at = r * row.cells().size() + k;
                if (v == null) {
                    cells.add(row.cells().get(k));
                    continue;
                }
                Object[] m = binder.point(p, Binder.pivotMark(row.label(), row.path(), cols.isEmpty() ? "" : cols.get(k / measures), v), at, c.eval());
                @SuppressWarnings("unchecked")
                Map<String, Object> set = (Map<String, Object>) m[0], on = (Map<String, Object>) m[1];
                cells.add(row.cells().get(k).withMark(emits ? String.valueOf(at) : null, set, on));
            }
            out.add(new PanelData.PivotRow(row.label(), cells, row.values(), row.total(), row.path(), row.group(), row.rowTotals()));
        }
        return out;
    }

    /** The column of the rows past the drawn columns (never a value a row has: the key text never starts with a NUL). */
    private static final String MORE = "\u0000more";

    /** Every cell, subtotal and total of the rows, by the pivot engine: {@code rowKey|colKey} to the cell's entry. */
    private Map<String, Map<String, Object>> engineCells(List<PivotEngine.Field> fields, List<Object[]> data,
            int k, int xs, int across, String function) {
        List<Object> rowDims = new ArrayList<>();
        for (int j = 0; j < k; j++) {
            rowDims.add("b" + j);
        }
        List<Object> colDims = new ArrayList<>();
        for (int j = 0; j < xs; j++) {
            colDims.add(across == 2 ? "x" + j : "x");
        }
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("source", "panel");
        view.put("rows", rowDims);
        view.put("columns", colDims);
        Map<String, Object> value = new LinkedHashMap<>();                 // fixed key order, never Map.of's
        value.put("measure", function);
        value.put("as", "v");
        Map<String, Object> expand = new LinkedHashMap<>();
        expand.put("rows", Math.max(1, k));
        expand.put("columns", Math.max(1, xs));
        view.put("values", List.of(value));
        view.put("expandTo", expand);
        return pivotEngine.cells(view, fields, data);
    }

    /** The engine's figure of a row key and a column key ({@code *}: the total), NaN when the cell has none. */
    @SuppressWarnings("unchecked")
    private static double figure(Map<String, Map<String, Object>> cells, String rowKey, String colKey) {
        Map<String, Object> e = cells.get(rowKey + "|" + colKey);
        Object v = e == null ? null : ((Map<String, Object>) e.get("values")).get("v");
        return v instanceof Number num ? NumberText.toDouble(num) : Double.NaN;
    }

    /** A group's row key as the engine writes it: its levels' coordinates ({@code b0=…|b1=…}). */
    private String rowKey(List<String> path) {
        Map<String, String> m = new java.util.TreeMap<>();
        for (int j = 0; j < path.size(); j++) {
            m.put("b" + j, path.get(j));
        }
        return pivotEngine.key(m);
    }

    /**
     * The rows of a pivot in tree order: a group row (its subtotals, unless {@code rowSubtotals: false}) before the groups and rows in it, at most
     * {@code pivotRows} leaf rows in all (a group with none of them shown is left out too). {@code leaves} counts the
     * leaf rows shown and those that exist.
     */
    private void emitGroups(Group parent, boolean nested, Figures figs, Layout lay, List<PanelData.PivotRow> out, double[] range, int[] leaves) {
        int mc = lay.figures().size();
        for (Group g : parent.kids.values()) {
            boolean leaf = g.kids.isEmpty();
            if (leaf) {
                leaves[1]++;
                if (leaves[0] >= limits.pivotRows()) {
                    continue;
                }
                leaves[0]++;
            }
            boolean figured = leaf || lay.rowSubs();                          // a group row shows its subtotals unless the Sutra says rowSubtotals: false
            List<Cell> texts = new ArrayList<>(lay.places().size() * mc);
            List<Double> values = new ArrayList<>(lay.places().size() * mc);
            for (List<String> cp : lay.places()) {
                for (int m = 0; m < mc; m++) {
                    double v = figured ? figs.at(g.path, cp, m) : Double.NaN;
                    if (Double.isFinite(v)) {
                        if (leaf) {
                            range[0] = Math.min(range[0], v);
                            range[1] = Math.max(range[1], v);
                        }
                        texts.add(figure(v, lay.figures().get(m), lay.tone(), figs.rowOf(g.path, cp)));
                        values.add(v);
                    } else {
                        texts.add(Cell.of(null, ""));
                        values.add(null);
                    }
                }
            }
            Cell total = null;
            List<Cell> totalCells = null;
            if (lay.totals() && figured && (lay.colSubs() || !lay.matrix() && !lay.places().isEmpty())) {
                if (lay.several()) {
                    totalCells = new ArrayList<>(mc);
                    for (int m = 0; m < mc; m++) {
                        totalCells.add(figure(figs.at(g.path, List.of(), m), lay.figures().get(m), lay.tone(), figs.rowOf(g.path, List.of())));
                    }
                } else {
                    total = figure(figs.at(g.path, List.of(), 0), lay.figures().get(0), lay.tone(), figs.rowOf(g.path, List.of()));
                }
            }
            int at = out.size();
            out.add(new PanelData.PivotRow(g.path.get(g.path.size() - 1), texts, values, total, nested ? g.path : null, nested ? !leaf : null, totalCells));
            if (!leaf) {
                emitGroups(g, nested, figs, lay, out, range, leaves);
                if (out.size() == at + 1) {
                    out.remove(at);                                  // none of its rows fit under the limit
                }
            }
        }
    }

    /** The rows with every cell and total of figure {@code m} (of {@code count}) reading the mask. */
    private static List<PanelData.PivotRow> masked(List<PanelData.PivotRow> rows, List<Cell> foot, int count, int m) {
        Cell mask = Cell.of(null, Node.MASK);
        List<PanelData.PivotRow> out = new ArrayList<>(rows.size());
        for (PanelData.PivotRow r : rows) {
            List<Cell> cells = new ArrayList<>(r.cells());
            List<Double> values = new ArrayList<>(r.values());
            for (int i = m; i < cells.size(); i += count) {
                cells.set(i, mask);
                values.set(i, null);
            }
            List<Cell> tot = r.rowTotals() == null ? null : new ArrayList<>(r.rowTotals());
            if (tot != null && m < tot.size()) {
                tot.set(m, mask);
            }
            out.add(new PanelData.PivotRow(r.label(), cells, values, r.total(), r.path(), r.group(), tot));
        }
        return out;
    }

    private static List<Cell> maskedFoot(List<Cell> foot, int count, int m) {
        List<Cell> out = new ArrayList<>(foot);
        for (int i = m; i < out.size(); i += count) {
            out.set(i, Cell.of(null, Node.MASK));
        }
        return out;
    }

    /** A pivot whose value field is masked: the groups stay, every value and total reads the mask (never added up). */
    private static PanelData maskedPivot(String by, List<String> columns, List<PanelData.PivotRow> rows, List<Cell> foot, String agg,
            int more, List<String> levels, Integer expand, String across) {
        Cell mask = Cell.of(null, Node.MASK);
        List<PanelData.PivotRow> out = new ArrayList<>(rows.size());
        List<Cell> cells = java.util.Collections.nCopies(columns.size(), mask);
        List<Double> values = java.util.Collections.nCopies(columns.size(), (Double) null);
        rows.forEach(r -> out.add(new PanelData.PivotRow(r.label(), cells, values, r.total() == null ? null : mask, r.path(), r.group())));
        List<Cell> footer = foot == null ? null : java.util.Collections.nCopies(foot.size(), mask);
        return new PanelData.Pivot(by, columns, out, footer, agg, false, null, null, more, levels, expand, across);
    }

    private static String key(Object v) {
        String s = text(v);
        return s.isEmpty() ? "(none)" : s;
    }

    /**
     * A figure's cell with the figure's own words (language 1.7, SPEC 2.15.10): {@code tone} (a tone word, or with agg none a template over the cell's own row, whose words are one)
     * in place of the panel's, and {@code icon} (agg none: an expression over that row giving a name of icons.yaml; an unknown name draws none).
     */
    private Cell figure(double v, Figure f, String panelTone, com.ash.drishtiplatform.rachana.el.EvalContext row) {
        if (!Double.isFinite(v)) {
            return Cell.of(null, "");
        }
        String word = panelTone;
        if (f.tone() != null) {
            word = f.tone().contains("${") ? row == null ? null : binder.rendered(f.tone(), row).trim() : f.tone();
        }
        Cell cell = new Cell(null, format(f.fmt(), v), Tones.resolve(word, v), null, false, null);
        if (f.icon() != null && row != null) {
            String name = binder.iconName(f.icon(), row);
            if (name != null) {
                cell = cell.with17(null, null, name);
            }
        }
        return cell;
    }

    /**
     * The data bar and the colour scale of the figures that ask for them ({@code bar}, {@code heat}), over the leaf cells of each figure: a bar is the share of the largest absolute
     * figure, a level where the figure lies between the smallest and the largest. Group (subtotal) rows, row totals and the footer carry none.
     */
    private static List<PanelData.PivotRow> scaled(List<PanelData.PivotRow> rows, List<Figure> figures, int mc) {
        if (figures.stream().noneMatch(f -> f.bar() || f.heat())) {
            return rows;
        }
        double[] max = new double[mc], lo = new double[mc], hi = new double[mc];
        java.util.Arrays.fill(lo, Double.POSITIVE_INFINITY);
        java.util.Arrays.fill(hi, Double.NEGATIVE_INFINITY);
        for (PanelData.PivotRow r : rows) {
            if (Boolean.TRUE.equals(r.group()) || r.values() == null) {
                continue;
            }
            for (int i = 0; i < r.values().size(); i++) {
                Double v = r.values().get(i);
                int m = i % mc;
                if (v != null && Double.isFinite(v)) {
                    max[m] = Math.max(max[m], Math.abs(v));
                    lo[m] = Math.min(lo[m], v);
                    hi[m] = Math.max(hi[m], v);
                }
            }
        }
        List<PanelData.PivotRow> out = new ArrayList<>(rows.size());
        for (PanelData.PivotRow r : rows) {
            if (Boolean.TRUE.equals(r.group()) || r.values() == null) {
                out.add(r);
                continue;
            }
            List<Cell> cells = new ArrayList<>(r.cells());
            for (int i = 0; i < cells.size() && i < r.values().size(); i++) {
                Double v = r.values().get(i);
                int m = i % mc;
                if (v == null || !Double.isFinite(v) || !(figures.get(m).bar() || figures.get(m).heat())) {
                    continue;
                }
                Double bar = figures.get(m).bar() ? (Double) (max[m] == 0 ? 0.0 : Math.abs(v) / max[m]) : null;
                Double level = figures.get(m).heat() ? (Double) (hi[m] == lo[m] ? 0.5 : (v - lo[m]) / (hi[m] - lo[m])) : null;
                if (max[m] == 0 && figures.get(m).bar()) {
                    bar = null;                                           // an all-zero figure has no bar
                }
                cells.set(i, cells.get(i).with17(bar, level, cells.get(i).icon()));
            }
            out.add(new PanelData.PivotRow(r.label(), cells, r.values(), r.total(), r.path(), r.group(), r.rowTotals()));
        }
        return out;
    }

    private Cell cell(double v, String fmt, String tone) {
        return Double.isFinite(v) ? new Cell(null, format(fmt, v), Tones.resolve(tone, v), null, false, null) : Cell.of(null, "");
    }
}
