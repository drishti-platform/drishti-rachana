/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.compose;

import com.ash.drishtiplatform.rachana.parse.Json;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The one writer of a whole Sutra text (canonical: block style, two-space indent, LF, keys in the order given, one final newline). It is used only for an
 * empty document or "take the passage"; a document that already has text is changed by {@link Op}s, never rewritten (comments and key order stay).
 */
public final class SutraYaml {
    private SutraYaml() {}

    private static final Pattern PLAIN = Pattern.compile("[A-Za-z][A-Za-z0-9 ._/()@+-]*");
    private static final Set<String> WORDS = java.util.Collections.unmodifiableSet(new java.util.LinkedHashSet<>(java.util.Arrays.asList("true", "false", "null", "yes", "no", "on", "off", "y", "n", "~")));

    /** The document as text. */
    public static String dump(Map<String, Object> doc) {
        StringBuilder sb = new StringBuilder();
        map(doc, 0, sb);
        return sb.toString();
    }

    /** A value as one scalar or flow text (for a place that needs no block). */
    static String scalar(Object v) {
        if (v == null) {
            return "null";
        }
        if (v instanceof BigDecimal d) {
            return d.toPlainString();
        }
        if (v instanceof Number || v instanceof Boolean) {
            return v.toString();
        }
        String s = v.toString();
        if (PLAIN.matcher(s).matches() && !s.endsWith(" ") && !WORDS.contains(s.toLowerCase(Locale.ROOT))) {
            return s;
        }
        return Json.quote(s);
    }

    private static void map(Map<?, ?> m, int indent, StringBuilder sb) {
        String pad = " ".repeat(indent);
        for (Map.Entry<?, ?> e : m.entrySet()) {
            sb.append(pad).append(key(String.valueOf(e.getKey()))).append(':');
            value(e.getValue(), indent, sb);
        }
    }

    private static void value(Object v, int indent, StringBuilder sb) {
        if (v instanceof Map<?, ?> m && !m.isEmpty()) {
            sb.append('\n');
            map(m, indent + 2, sb);
        } else if (v instanceof List<?> l && !l.isEmpty()) {
            sb.append('\n');
            list(l, indent + 2, sb);
        } else if (v instanceof Map<?, ?>) {
            sb.append(" {}\n");
        } else if (v instanceof List<?>) {
            sb.append(" []\n");
        } else {
            sb.append(' ').append(scalar(v)).append('\n');
        }
    }

    private static void list(List<?> l, int indent, StringBuilder sb) {
        String pad = " ".repeat(indent);
        for (Object o : l) {
            if (o instanceof Map<?, ?> m && !m.isEmpty()) {
                StringBuilder inner = new StringBuilder();
                map(m, indent + 2, inner);
                sb.append(pad).append("- ").append(inner.substring(indent + 2));
            } else if (o instanceof List<?> sub && !sub.isEmpty()) {
                StringBuilder inner = new StringBuilder();
                list(sub, indent + 2, inner);
                sb.append(pad).append("- ").append(inner.substring(indent + 2));
            } else if (o instanceof Map<?, ?>) {
                sb.append(pad).append("- {}\n");
            } else if (o instanceof List<?>) {
                sb.append(pad).append("- []\n");
            } else {
                sb.append(pad).append("- ").append(scalar(o)).append('\n');
            }
        }
    }

    private static String key(String k) {
        return k.matches("[A-Za-z][A-Za-z0-9_.-]*") && !WORDS.contains(k.toLowerCase(Locale.ROOT)) ? k : Json.quote(k);
    }
}
