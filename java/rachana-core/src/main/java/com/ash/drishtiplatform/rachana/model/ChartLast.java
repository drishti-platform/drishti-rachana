/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The key {@code last} of a {@code chart} panel (language level 1.7, SPEC 2.15.8): the time windows a reader may choose for a chart that follows a live
 * table, {@code last: { choices: [30s, 1m, 5m], default: 1m }}. The chart then reads the newest rows of the entry ({@code rows: $.<live entry>}, {@code x} a
 * date or time field) and shows the part inside the chosen window. Durations are written as {@code live.every} writes them; one to six, strictly ascending;
 * {@code default} is one of them (the first when left out). Throttle and stale are the entry's ({@code live.every}, {@code live.stale-after}); pausing is the
 * reader's. The word is {@code last}, never {@code window}: {@code window} counts rows.
 *
 * @param choicesMs the windows, ascending
 * @param defaultMs the window shown first, one of {@code choicesMs}
 */
public record ChartLast(List<Long> choicesMs, long defaultMs) {

    /** The key as written. */
    public static final String KEY = "last";

    /** The language level that brought it. */
    public static final String SINCE = "1.7";

    /** The most choices. */
    public static final int MAX_CHOICES = 6;

    /** The keys of the mapping. */
    public static final List<String> KEYS = List.of("choices", "default");

    /** The words of the key, for the schema and the key reference. */
    public static final String TEXT = "The time windows a reader may choose for a chart that follows a live table: { choices: [30s, 1m, 5m], default: 1m } (language 1.7; rows: $.<live entry>, x a date or time field)";

    /** A reading: the value, or what is wrong ({@code {code, words}}). */
    public record Read(ChartLast last, List<String[]> problems) {}

    /** Reads the value written under {@code last} (plain maps and lists, as YAML or JSON reads them). */
    public static Read read(Object raw) {
        List<String[]> out = new ArrayList<>();
        if (!(raw instanceof Map<?, ?> m)) {
            out.add(new String[] {"RCH-2012", "option 'last' is a mapping { choices: [30s, 1m, 5m], default: 1m }, not '" + raw + "'"});
            return new Read(null, out);
        }
        for (Object k : m.keySet()) {
            if (!KEYS.contains(String.valueOf(k))) {
                out.add(new String[] {"RCH-2011", "unknown key '" + k + "' in last; expected " + String.join(", ", KEYS)});
            }
        }
        List<Long> choices = new ArrayList<>();
        if (!(m.get("choices") instanceof List<?> l) || l.isEmpty()) {
            out.add(new String[] {"RCH-2012", "last.choices is a list of one to " + MAX_CHOICES + " durations such as [30s, 1m, 5m]"});
        } else {
            if (l.size() > MAX_CHOICES) {
                out.add(new String[] {"RCH-2012", "last.choices lists at most " + MAX_CHOICES + " durations, found " + l.size()});
            }
            for (Object o : l) {
                long ms = LiveOptions.millis(o == null ? null : String.valueOf(o));
                if (ms < 0) {
                    out.add(new String[] {"RCH-2012", "last.choices holds durations such as 30s, 1m or 1h (a whole number and ms, s, m or h), not '" + o + "'"});
                } else if (!choices.isEmpty() && ms <= choices.get(choices.size() - 1)) {
                    out.add(new String[] {"RCH-2012", "last.choices rises: '" + o + "' does not follow a shorter window"});
                } else {
                    choices.add(ms);
                }
            }
        }
        long def = choices.isEmpty() ? 0 : choices.get(0);
        if (m.get("default") != null) {
            long ms = LiveOptions.millis(String.valueOf(m.get("default")));
            if (ms < 0) {
                out.add(new String[] {"RCH-2012", "last.default is a duration such as 1m, not '" + m.get("default") + "'"});
            } else if (!choices.isEmpty() && !choices.contains(ms)) {
                out.add(new String[] {"RCH-2012", "last.default '" + m.get("default") + "' is none of the choices"});
            } else {
                def = ms;
            }
        }
        return new Read(out.isEmpty() ? new ChartLast(List.copyOf(choices), def) : null, out);
    }

    /** The value as the options of the panel hold it (plain values). */
    public Map<String, Object> toMap() {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("choicesMs", choicesMs);
        m.put("defaultMs", defaultMs);
        return m;
    }

    /** The value read back from {@link #toMap()}, or null. */
    public static ChartLast of(Object o) {
        if (o instanceof Map<?, ?> m && m.get("choicesMs") instanceof List<?> l && m.get("defaultMs") instanceof Number d) {
            return new ChartLast(l.stream().map(x -> ((Number) x).longValue()).toList(), d.longValue());
        }
        return null;
    }
}
