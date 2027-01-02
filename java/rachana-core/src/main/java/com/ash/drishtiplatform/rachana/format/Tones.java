/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.format;

import com.ash.drishtiplatform.rachana.internal.CoreText;
import com.ash.drishtiplatform.rachana.el.Values;

/**
 * Resolves a Sutra {@code tone:} and a value to a theme tone class: {@code pos}, {@code neg}, {@code link},
 * {@code accent}, {@code ok}, {@code warn}, {@code bad} or null. The console maps these to tokens and
 * always pairs colour with a sign or glyph.
 */
public final class Tones {

    /** Every tone a Sutra may name. */
    public static final java.util.List<String> NAMES = java.util.List.of("sign", "status", "pos", "neg", "link", "accent", "ok", "warn", "bad");

    private Tones() {}

    /** The tone a value takes: the tone as written, or the one a rule such as {@code sign} picks for the value; null for none. */
    public static String resolve(String tone, Object value) {
        if (tone == null) {
            return null;
        }
        return switch (tone) {
            case "sign" -> {
                double d = Values.number(value);
                yield Double.isNaN(d) || d == 0 ? null : d > 0 ? "pos" : "neg";
            }
            case "status" -> status(Values.text(value));
            case "pos", "neg", "link", "accent", "ok", "warn", "bad" -> tone;
            case "uc" -> tone;                      // "Under construction" (the under-construction registry): drawn as a chip
            default -> null;
        };
    }

    private static String status(String s) {
        String v = CoreText.lower(s);
        if (v.contains("fail") || v.contains("reject") || v.contains("dispute") || v.contains("breach")) {
            return "bad";
        }
        if (v.contains("pending") || v.contains("unmatched") || v.contains("warn")) {
            return "warn";
        }
        return v.isEmpty() ? null : "ok";
    }
}
