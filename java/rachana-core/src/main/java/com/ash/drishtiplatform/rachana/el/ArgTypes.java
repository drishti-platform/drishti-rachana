/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.el;

import com.ash.drishtiplatform.rachana.model.ArgEntry;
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
            String t = Values.text(n);
            java.math.BigDecimal d;
            try {
                d = new java.math.BigDecimal(t);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("'" + t + "' is not a whole number");
            }
            if (d.signum() != 0 && d.stripTrailingZeros().scale() > 0 || d.abs().compareTo(java.math.BigDecimal.valueOf(9_007_199_254_740_991L)) > 0) {
                throw new IllegalArgumentException("'" + t + "' is not a whole number");
            }
            String whole = d.toBigInteger().toString();
            return Exact.literal(whole, 0, whole.length());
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
            List<?> items = v instanceof com.ash.drishtiplatform.rachana.api.Node n && n.isArray() ? n.elements() : v instanceof List<?> l ? l : List.of(v);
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
