/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How a live data entry is shown (language level 1.5, SPEC 2.13.1): the keys of the {@code live} mapping, for every live table whatever
 * feeds it. A {@code null} component is the key left out (its default stands). Immutable.
 *
 * @param everyMs the least time between paints of the entry's changes, in milliseconds; sent to the host as {@code conflate.everyMs}
 *     (PROTOCOL 8.4); null: one animation frame
 * @param flash {@code changes} or {@code none}; null: {@code none}
 * @param tail for an appending table, the rows kept; null: the table's {@code append.window}
 * @param staleAfterMs after this long without a message or heartbeat the panels that read the entry say they are stale; null: the host's
 */
public record LiveOptions(Long everyMs, String flash, Integer tail, Long staleAfterMs) {

    /** The key names, as written. */
    public static final String EVERY = "every", FLASH = "flash", TAIL = "tail", STALE_AFTER = "stale-after";

    /** The words {@code flash} takes. */
    public static final List<String> FLASHES = List.of("changes", "none");

    /** The most rows {@code tail} may keep (the Data Protocol's patch limit of rows per table window, PROTOCOL 13, is the host's; this bounds a typo). */
    public static final int MAX_TAIL = 1_000_000;

    /** A duration as written: a whole number and its unit, {@code ms}, {@code s}, {@code m} or {@code h}. */
    public static final String DURATION_PATTERN = "^[0-9]{1,9}(ms|s|m|h)$";

    private static final Pattern DURATION = Pattern.compile("^([0-9]{1,9})(ms|s|m|h)$");

    /** Whether any key is given. */
    public boolean any() {
        return everyMs != null || flash != null || tail != null || staleAfterMs != null;
    }

    /** The milliseconds a duration written as {@code 500ms}, {@code 30s}, {@code 5m} or {@code 1h} stands for, or -1 when it is not one (or is zero). */
    public static long millis(String text) {
        Matcher m = text == null ? null : DURATION.matcher(text.trim());
        if (m == null || !m.matches()) {
            return -1;
        }
        long n = Long.parseLong(m.group(1));
        long ms = switch (m.group(2)) { case "ms" -> n; case "s" -> n * 1_000; case "m" -> n * 60_000; default -> n * 3_600_000; };
        return ms > 0 ? ms : -1;
    }
}
