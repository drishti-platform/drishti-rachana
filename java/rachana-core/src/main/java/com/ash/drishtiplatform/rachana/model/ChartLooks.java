/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The looks of a chart (language level 1.8, SPEC 2.16.5): how its marks, labels, axes, legend and colours are arranged. Names the words and reads the
 * mappings; the arrangement is a painter's. A look never changes a figure (the server wrote it): {@code labelDensity}, {@code labelPosition},
 * {@code labelStyle}, {@code valueAxis}, {@code categoryAxis}, {@code legend}, {@code tones} and the mapping form of {@code split}.
 *
 * <p>Colour is a theme's: {@code tones} maps a figure (or a value of {@code by}) to a <b>tone word</b>, never to a hex colour.
 */
public final class ChartLooks {

    private ChartLooks() {}

    /** The language level that brought them. */
    public static final String SINCE = "1.8";

    /** The most labels shown, as a share of the points (percent) a painter may thin to. */
    public static final int MAX_DENSITY = 100;

    /** Where a data label sits. */
    public static final List<String> POSITIONS = List.of("outside", "inside", "centre");

    /** What a pie, donut or funnel label says. */
    public static final List<String> LABEL_STYLES = List.of("percent", "value", "name", "name-percent");

    /** Where the legend sits ({@code none} hides it). */
    public static final List<String> LEGENDS = List.of("bottom", "top", "right", "none");

    /** The tone words (as the flow kinds write them). */
    public static final Set<String> TONES = Ordered.set("pos", "neg", "link", "accent", "ok", "warn", "bad", "muted", "inactive");

    /** The keys of a value axis. */
    public static final List<String> VALUE_AXIS = List.of("min", "max", "log", "gridlines", "show");

    /** The keys of a category axis. */
    public static final List<String> CATEGORY_AXIS = List.of("rotate", "show");

    /** The keys of the mapping form of {@code split}. */
    public static final List<String> SPLIT = List.of("field", "columns", "max", "sharedAxis");

    /** The keys that are always a mapping. */
    public static final Set<String> MAPPINGS = Ordered.set("valueAxis", "categoryAxis", "tones");

    private static final Pattern FIELD = Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,63}");
    private static final Pattern WORD = Pattern.compile("[^\\s]{1,64}");

    /** The text of each key in the schema and the key reference (null for any other option). */
    public static String text(String key) {
        return switch (key) {
            case "labelDensity" -> "Share of the points that carry a label, in percent (1 to 100; 100 labels every point): a painter thins the labels of a long axis to it (language 1.8)";
            case "labelPosition" -> "Where a data label sits: outside, inside or centre of its mark (language 1.8)";
            case "labelStyle" -> "pie, donut, funnel: what a label says: percent, value, name or name-percent (language 1.8)";
            case "valueAxis" -> "The value axis: { min, max, log, gridlines, show } (language 1.8); a horizontal bar's value axis is the horizontal one";
            case "categoryAxis" -> "The category axis: { rotate (-90 to 90 degrees), show } (language 1.8)";
            case "legend" -> "Where the legend sits: bottom, top, right or none (language 1.8)";
            case "tones" -> "A tone word for a figure or for a value of by, { <figure or value>: <tone> }: the theme owns the colour, so a tone is never a hex colour (language 1.8)";
            default -> null;
        };
    }

    /** The text of {@code split} when it is the mapping form. */
    public static final String SPLIT_TEXT = "The field whose values each get a small chart: small multiples, in the order of the rows (language 1.7); "
            + "(language 1.8) or { field, columns (1 to 6), max (2 to 24), sharedAxis }";

    /**
     * What is wrong with a mapping look: {@code {code, words}} each; empty when it is right.
     *
     * @param key one of {@link #MAPPINGS}, or {@code split}
     * @param raw the value as read (plain maps and lists)
     */
    public static List<String[]> read(String key, Object raw) {
        List<String[]> out = new ArrayList<>();
        if (!(raw instanceof Map<?, ?> m) || m.isEmpty()) {
            out.add(new String[] {"RCH-2029", "option '" + key + "' is a mapping " + shape(key) + ", not '" + raw + "'"});
            return out;
        }
        List<String> keys = switch (key) {
            case "valueAxis" -> VALUE_AXIS;
            case "categoryAxis" -> CATEGORY_AXIS;
            case "split" -> SPLIT;
            default -> null;
        };
        for (Map.Entry<?, ?> e : m.entrySet()) {
            String k = String.valueOf(e.getKey());
            Object v = e.getValue();
            if (keys != null && !keys.contains(k)) {
                out.add(new String[] {"RCH-2011", "unknown key '" + k + "' in " + key + "; expected " + String.join(", ", keys)});
                continue;
            }
            String bad = keys == null ? tone(k, v) : member(key, k, v);
            if (bad != null) {
                out.add(new String[] {"RCH-2029", bad});
            }
        }
        if ("split".equals(key) && !m.containsKey("field")) {
            out.add(new String[] {"RCH-2022", "split written as a mapping needs 'field' (the field whose values each get a small chart)"});
        }
        return out;
    }

    private static String shape(String key) {
        return switch (key) {
            case "valueAxis" -> "{ min, max, log, gridlines, show }";
            case "categoryAxis" -> "{ rotate, show }";
            case "split" -> "{ field, columns, max, sharedAxis }";
            default -> "from a figure or a value to a tone word";
        };
    }

    private static String tone(String k, Object v) {
        if (!WORD.matcher(k).matches()) {
            return "option 'tones' has the key '" + k + "', which is not a figure or a value (1 to 64 characters, no spaces)";
        }
        return v instanceof String t && TONES.contains(t) ? null
                : "option 'tones' gives '" + k + "' the tone '" + v + "'; a tone is one of " + String.join(", ", TONES) + " (a theme owns the colour)";
    }

    private static String member(String key, String k, Object v) {
        boolean ok = switch (key + "." + k) {
            case "valueAxis.min", "valueAxis.max" -> v instanceof Number;
            case "valueAxis.log", "valueAxis.gridlines", "valueAxis.show", "categoryAxis.show", "split.sharedAxis" -> v instanceof Boolean;
            case "categoryAxis.rotate" -> v instanceof Long n && n >= -90 && n <= 90;
            case "split.field" -> v instanceof String s && FIELD.matcher(s).matches();
            case "split.columns" -> v instanceof Long n && n >= 1 && n <= 6;
            case "split.max" -> v instanceof Long n && n >= 2 && n <= 24;
            default -> true;
        };
        return ok ? null : key + "." + k + " is " + switch (key + "." + k) {
            case "valueAxis.min", "valueAxis.max" -> "a number";
            case "categoryAxis.rotate" -> "a whole number of degrees from -90 to 90";
            case "split.field" -> "a field name of the rows";
            case "split.columns" -> "a whole number from 1 to 6";
            case "split.max" -> "a whole number from 2 to 24";
            default -> "true or false";
        } + ", not '" + v + "'";
    }

    /** The field of a {@code split} written as a name or as a mapping; null when there is none. */
    public static String splitField(Object split) {
        return split instanceof String s ? s : split instanceof Map<?, ?> m && m.get("field") instanceof String f ? f : null;
    }

    /** The {@code multiples} of a {@code split} written as a mapping ({@code columns}, {@code max}, {@code sharedAxis}); null when it gives none. */
    public static Map<String, Object> multiples(Object split) {
        if (!(split instanceof Map<?, ?> m)) {
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : List.of("columns", "max", "sharedAxis")) {
            if (m.get(k) != null) {
                out.put(k, m.get(k) instanceof Long n ? (Object) n.intValue() : m.get(k));
            }
        }
        return out.isEmpty() ? null : out;
    }

    /** A mapping look as a plain map with its numbers as the contract writes them ({@code min}, {@code max} as numbers, integers as integers). */
    public static Map<String, Object> mapping(Object raw) {
        if (!(raw instanceof Map<?, ?> m) || m.isEmpty()) {
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        m.forEach((k, v) -> out.put(String.valueOf(k), v instanceof Long n && "rotate".equals(String.valueOf(k)) ? (Object) n.intValue() : v));
        return out;
    }
}
