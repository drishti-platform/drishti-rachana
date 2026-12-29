/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Which panels read a what-if entry (level 1.10, SPEC 2.18.8): a scenario panel, marked {@code PanelView.scenario}. */
final class Scenarios {

    private Scenarios() {}

    /** Whether one of a panel's written options reads {@code $.<name>} for a name of {@code names}. */
    static boolean reads(Map<String, Object> options, Set<String> names) {
        return which(options, names) != null;
    }

    /** The first name of {@code names} a panel's written options read as {@code $.<name>}, or null. */
    static String which(Map<String, Object> options, Set<String> names) {
        for (String n : names) {
            if (mentions(options, Pattern.compile("\\$\\." + Pattern.quote(n) + "(?![A-Za-z0-9_-])"))) {
                return n;
            }
        }
        return null;
    }

    private static boolean mentions(Object x, Pattern p) {
        if (x instanceof String t) {
            return p.matcher(t).find();
        }
        if (x instanceof Map<?, ?> m) {
            return m.values().stream().anyMatch(v -> mentions(v, p));
        }
        if (x instanceof List<?> l) {
            return l.stream().anyMatch(v -> mentions(v, p));
        }
        return false;
    }
}
