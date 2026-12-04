/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.rachana.el;

import com.ash.rachana.model.ArgEntry;
import java.util.List;

/**
 * The values a page's arguments hold (SPEC 2.11.1, language level 1.4): a default written in the Sutra and the text a request gives
 * ({@code args.<id>=<text>}), by the rules of {@link StateTypes} for {@code text}, {@code number}, {@code boolean}, {@code date} and
 * {@code list}, and {@code integer}: a number without a fraction. A value that does not fit the type, the bounds or {@code options} is
 * refused ({@link IllegalArgumentException}): the caller treats it as not given. Stateless.
 */
public final class ArgTypes {

    private ArgTypes() {}

    /** The value {@code v} as an argument of {@code type} (a literal or a request's text); null for empty. */
    public static Object of(String type, Object v) {
        if ("integer".equals(type)) {
            Object n = StateTypes.of("number", v);
            if (n == null) {
                return null;
            }
            double d = Values.number(n);
            if (Double.isNaN(d) || d != Math.rint(d) || Math.abs(d) > 9.007199254740991E15) {
                throw new IllegalArgumentException("'" + Values.text(n) + "' is not a whole number");
            }
            return Exact.literal(String.valueOf((long) d), 0, String.valueOf((long) d).length());
        }
        return StateTypes.of(type, v);
    }

    /** The value of {@code e} a request's {@code text} gives, checked against the type, the options and the bounds. */
    public static Object given(ArgEntry e, String text) {
        Object v = of(e.type(), text);
        if (v == null) {
            return null;
        }
        check(e, v);
        return v;
    }

    /** Refuses a value outside the argument's options or bounds. */
    public static void check(ArgEntry e, Object v) {
        if (v == null) {
            return;
        }
        if (!e.options().isEmpty()) {
            List<?> items = v instanceof com.ash.rachana.api.Node n && n.isArray() ? n.elements() : v instanceof List<?> l ? l : List.of(v);
            for (Object x : items) {
                String t = Values.text(x);
                if (!e.options().contains(t)) {
                    throw new IllegalArgumentException("'" + t + "' is not one of " + String.join(", ", e.options()));
                }
            }
        }
        if (e.min() != null && compare(e.type(), v, e.min()) < 0 || e.max() != null && compare(e.type(), v, e.max()) > 0) {
            throw new IllegalArgumentException("'" + Values.text(v) + "' is out of bounds");
        }
    }

    private static int compare(String type, Object v, Object bound) {
        if ("date".equals(type)) {
            return Values.text(v).compareTo(Values.text(bound));
        }
        return Double.compare(Values.number(v), Values.number(bound));
    }
}
