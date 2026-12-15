/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The words a chart panel gains at language level 1.7 (SPEC 2.15.8): four chart types and four keys. Names and closed lists only; the reading is in the
 * parser, the writing in the binder, the drawing in a painter. Every key names a <b>field of the rows</b> (the host or the data entry writes the
 * figure; a painter adds nothing up).
 *
 * <ul>
 *   <li>{@code combo}: bars of {@code y} on the first axis and lines of {@code secondary} on the second; {@code secondary} is required.</li>
 *   <li>{@code funnel}: stages down the page, {@code x} the stage, one {@code y}, in the order of the rows.</li>
 *   <li>{@code box}: one box per {@code x}; {@code y} is the five figures the server wrote, in the order {@link #BOX_FIGURES}.</li>
 *   <li>{@code calendar}: one cell per day, {@code x} a date field, one {@code y} the cell's shade.</li>
 *   <li>{@code split}: small multiples, one small chart per value of the field.</li>
 *   <li>{@code highlight}: the part of {@code y} that belongs to the linked selection, drawn over the whole (the whole fades).</li>
 *   <li>{@code toneBy}: the tone word of each mark (a field of text), the server's rule for a conditional colour.</li>
 *   <li>{@code selected}: whether the mark is selected (a field of true or false); the others fade.</li>
 * </ul>
 */
public final class ChartKeys {

    private ChartKeys() {}

    /** The language level that brought them. */
    public static final String SINCE = "1.7";

    /** The chart types of level 1.7 (also those the analytic profile has written since 1.6). */
    public static final List<String> TYPES = List.of("combo", "funnel", "box", "calendar");

    /** The five figures of a box, in the order of {@code y}. */
    public static final List<String> BOX_FIGURES = List.of("min", "q1", "median", "q3", "max");

    /** The keys of level 1.7 that name one field of the rows. */
    public static final List<String> FIELD_KEYS = List.of("split", "highlight", "toneBy", "selected");

    /** The language level that brought {@link #OUTLIERS}, {@link #COUNT} and {@link #BUCKET} (SPEC 2.16.2, 2.16.3). */
    public static final String SINCE_18 = "1.8";

    /** A box chart's field of the outlier values (a list of numbers per row; language 1.8, SPEC 2.16.2). */
    public static final String OUTLIERS = "outliers";

    /** A box chart's field of the number of values the box stands for (language 1.8, SPEC 2.16.2). */
    public static final String COUNT = "count";

    /** The key that sets the width of the time buckets of a chart that follows a live table (language 1.8, SPEC 2.16.3). */
    public static final String BUCKET = "bucket";

    /** The looks of language 1.8 (SPEC 2.16.5; {@link ChartLooks}): how the marks, labels, axes, legend and colours are arranged. */
    public static final List<String> LOOKS = List.of("labelDensity", "labelPosition", "labelStyle", "valueAxis", "categoryAxis", "legend", "tones");

    /** The key that names the fields of the second axis of a combo. */
    public static final String SECONDARY = "secondary";

    /** The most fields on the second axis. */
    public static final int MAX_SECONDARY = 6;

    private static final Set<String> SPLIT = Ordered.set("bar", "line", "area");
    /** The types that have a category or value axis of marks: the labels, axes and per-series tones of language 1.8. */
    private static final Set<String> AXES = Ordered.set("bar", "line", "area", "combo");
    private static final Set<String> LABEL_STYLE = Ordered.set("pie", "donut", "funnel");
    private static final Set<String> LEGEND = Ordered.set("bar", "line", "area", "combo", "pie", "donut", "heatmap");
    private static final Set<String> TONES = Ordered.set("bar", "line", "area", "combo", "pie", "donut", "funnel", "heatmap", "calendar");
    private static final Set<String> HIGHLIGHT = Ordered.set("bar", "line", "area", "combo");
    private static final Set<String> TONE_BY = Ordered.set("bar", "combo", "pie", "donut", "funnel", "box");
    /** The types whose line series a {@code smooth: true} curves. */
    private static final Set<String> SMOOTH = Ordered.set("line", "area", "combo");
    private static final Set<String> SELECTED = Ordered.set("bar", "combo", "pie", "donut", "funnel", "box");

    /**
     * What is wrong with the 1.7 words of a chart panel that reads {@code rows} (no {@code wells}: the wells say the fields of the others).
     * Each entry is {@code {code, key, words}}; empty when it is right.
     *
     * @param type the panel's {@code type} ({@code bar} when it writes none)
     * @param options the panel's options as read
     */
    public static List<String[]> problems(String type, Map<String, Object> options) {
        List<String[]> out = new ArrayList<>();
        List<String> y = ChartFmt.fields(options.get("y"));   // a figure written as { field, fmt } (language 1.8) counts as one
        boolean secondary = options.containsKey(SECONDARY);
        if (secondary && !"combo".equals(type)) {
            out.add(new String[] {"RCH-2023", SECONDARY, "option 'secondary' belongs to a chart of type combo (the fields drawn on the second axis), not '" + type + "'"});
        }
        switch (type) {
            case "combo" -> {
                if (!secondary) {
                    out.add(new String[] {"RCH-2022", SECONDARY, "a chart of type combo needs option 'secondary' (the field or fields drawn as lines on the second axis)"});
                }
                if (!ChartFmt.uses(options.get(SECONDARY)) && ChartFmt.fields(options.get(SECONDARY)).size() > MAX_SECONDARY) {   // items: their own check says it (PanelOptions)
                    out.add(new String[] {"RCH-2029", SECONDARY, "option 'secondary' of a combo chart holds at most " + MAX_SECONDARY + " fields"});
                }
                none(out, options, "stack", "a combo chart is not stacked");
                none(out, options, "horizontal", "a combo chart keeps its axes (the second axis is on the right)");
            }
            case "funnel" -> {
                one(out, y, "funnel", "the figure of each stage");
                none(out, options, "by", "a funnel has one figure per stage");
                none(out, options, "stack", "a funnel has one figure per stage");
                none(out, options, "horizontal", "a funnel is drawn down the page");
            }
            case "box" -> {
                if (y.size() != BOX_FIGURES.size()) {
                    out.add(new String[] {"RCH-2029", "y", "option 'y' of a box chart is the five figures the server wrote, in the order " + String.join(", ", BOX_FIGURES)
                            + " (" + y.size() + " given)"});
                }
                none(out, options, "by", "a box chart takes its figures from the rows; the server wrote them");
                none(out, options, "stack", "a box chart is not stacked");
                none(out, options, "agg", "a box chart takes the figures the server wrote; the painter combines no rows");
            }
            case "calendar" -> {
                one(out, y, "calendar", "the figure that shades a day");
                none(out, options, "by", "a calendar has one figure per day");
                none(out, options, "stack", "a calendar has one figure per day");
                none(out, options, "horizontal", "a calendar has its own layout");
            }
            default -> { }
        }
        allow(out, options, OUTLIERS, "box".equals(type), type);                                                            // language 1.8, SPEC 2.16.2
        allow(out, options, COUNT, "box".equals(type), type);
        bucket(out, options);
        for (String k : List.of("labelDensity", "labelPosition", "valueAxis", "categoryAxis")) {                              // language 1.8, SPEC 2.16.5: the looks
            allow(out, options, k, AXES.contains(type), type);
        }
        if (options.containsKey(ChartLast.KEY)) {                                                                              // the live path carries none of the looks (SPEC 2.16.5)
            for (String k : LOOKS) {
                none(out, options, k, "a chart that follows a live table over a window (option 'last') takes none of the looks of language 1.8");
            }
        }
        allow(out, options, "labelStyle", LABEL_STYLE.contains(type), type);
        allow(out, options, "legend", LEGEND.contains(type), type);
        allow(out, options, "tones", TONES.contains(type), type);
        allow(out, options, "split", SPLIT.contains(type), type);
        allow(out, options, "highlight", HIGHLIGHT.contains(type), type);
        allow(out, options, "toneBy", TONE_BY.contains(type), type);
        allow(out, options, "selected", SELECTED.contains(type), type);
        allow(out, options, "smooth", SMOOTH.contains(type) || !Boolean.TRUE.equals(options.get("smooth")), type);   // smooth: false curves nothing, so it is allowed anywhere
        return out;
    }

    /** The bucket of a chart that follows a live table (language 1.8, SPEC 2.16.3): a duration, with a {@code last} window, no wider than the narrowest window. */
    private static void bucket(List<String[]> out, Map<String, Object> options) {
        if (!options.containsKey(BUCKET)) {
            return;
        }
        if (!(options.get(BUCKET) instanceof String text)) {
            return;                                                          // not text: RCH-2029 is already given by the option's type
        }
        long ms = LiveOptions.millis(text);
        if (ms < 0) {
            out.add(new String[] {"RCH-2012", BUCKET, "option 'bucket' is a duration such as 5s, 1m or 1h (a whole number and ms, s, m or h), not '" + options.get(BUCKET) + "'"});
        } else if (!(options.get(ChartLast.KEY) instanceof Map<?, ?>)) {
            out.add(new String[] {"RCH-2023", BUCKET, "option 'bucket' belongs to a chart that follows a live table over a window: it needs option 'last'"});
        } else if (ChartLast.of(options.get(ChartLast.KEY)) instanceof ChartLast l && !l.choicesMs().isEmpty() && ms > l.choicesMs().get(0)) {
            out.add(new String[] {"RCH-2012", BUCKET, "option 'bucket' is no wider than the narrowest window of 'last' (" + l.choicesMs().get(0) + " ms), else that window holds less than one bucket"});
        }
    }

    private static void one(List<String[]> out, List<String> y, String type, String what) {
        if (y.size() != 1) {
            out.add(new String[] {"RCH-2029", "y", "option 'y' of a " + type + " chart is one field: " + what + " (" + y.size() + " given)"});
        }
    }

    private static void none(List<String[]> out, Map<String, Object> options, String key, String why) {
        if (options.containsKey(key)) {
            out.add(new String[] {"RCH-2023", key, "option '" + key + "' is not valid for this chart type: " + why});
        }
    }

    private static void allow(List<String[]> out, Map<String, Object> options, String key, boolean ok, String type) {
        if (!ok && options.containsKey(key)) {
            out.add(new String[] {"RCH-2023", key, "option '" + key + "' is not valid for a chart of type " + type});
        }
    }

    private static List<String> fields(Object v) {
        if (v instanceof String s) {
            return List.of(s);
        }
        if (v instanceof List<?> l) {
            return l.stream().map(String::valueOf).toList();
        }
        return List.of();
    }
}
