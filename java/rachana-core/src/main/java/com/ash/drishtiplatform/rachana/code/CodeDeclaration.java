/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.code;

import com.ash.drishtiplatform.rachana.internal.CoreMath;
import com.ash.drishtiplatform.rachana.internal.NumberText;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The one canonical form of a code panel's stored declaration (level 1.12, 2.20.6; L3 contract 6.1) and its hash, shared by the compiler
 * that writes the stored form and the server that stores, compares and approves it. The bytes are the canonical JSON of CONFORMANCE
 * section 8: mapping keys sorted by code point at every depth, the lists {@code state.in}, {@code state.out} and {@code actions}
 * sorted by code point (their order means nothing), every other list (the effect lists of {@code on}) in written order, no space,
 * UTF-8, numbers in section 9's form. The hash is {@code sha256:} and the lower-case hex SHA-256 of those bytes.
 *
 * <p>Plain values in ({@code Map}, {@code List}, {@code String}, {@code Boolean}, numbers, null); no validation here (the compiler and
 * the store refuse a declaration outside the schema). Static, stateless, thread-safe.
 */
public final class CodeDeclaration {

    private static final char[] HEX = "0123456789abcdef".toCharArray();
    private static final Comparator<String> CODE_POINT = CodeDeclaration::compareCodePoints;

    private CodeDeclaration() {
    }

    /** The canonical JSON text of the declaration. */
    public static String canonical(Map<String, ?> declaration) {
        StringBuilder out = new StringBuilder();
        write(normalised(declaration), out);
        return out.toString();
    }

    /** {@code sha256:} and the lower-case hex SHA-256 of the canonical bytes. */
    public static String hash(Map<String, ?> declaration) {
        return "sha256:" + Sha256.hex(canonical(declaration).getBytes(StandardCharsets.UTF_8));
    }

    /** {@code sha256:} and the lower-case hex SHA-256 of a bundle's bytes exactly as submitted (contract 6.3), or null when the text is not UTF-8. */
    public static String bundleName(String script) {
        return CheckCode.utf8Problem(script) >= 0 ? null : "sha256:" + Sha256.hex(script.getBytes(StandardCharsets.UTF_8));
    }

    /** Sorts the order-free lists (rule 3 of 2.20.6); everything else as written. */
    private static Object normalised(Map<String, ?> d) {
        Map<String, Object> out = new LinkedHashMap<>(d);
        if (out.get("state") instanceof Map<?, ?> s) {
            Map<String, Object> st = new LinkedHashMap<>();
            s.forEach((k, v) -> st.put(String.valueOf(k), (k.equals("in") || k.equals("out")) ? sortedList(v) : v));
            out.put("state", st);
        }
        if (out.containsKey("actions")) {
            out.put("actions", sortedList(out.get("actions")));
        }
        return out;
    }

    private static Object sortedList(Object v) {
        if (!(v instanceof List<?> l) || !l.stream().allMatch(x -> x instanceof String)) {
            return v;
        }
        List<String> s = new ArrayList<>();
        for (Object x : l) {
            s.add((String) x);
        }
        s.sort(CODE_POINT);
        return s;
    }

    static int compareCodePoints(String x, String y) {
        int i = 0;
        int j = 0;
        while (i < x.length() && j < y.length()) {
            int a = x.codePointAt(i);
            int b = y.codePointAt(j);
            if (a != b) {
                return Integer.compare(a, b);
            }
            i += Character.charCount(a);
            j += Character.charCount(b);
        }
        return Integer.compare(x.length() - i, y.length() - j);
    }

    private static void write(Object v, StringBuilder out) {
        if (v == null) {
            out.append("null");
        } else if (v instanceof String s) {
            string(s, out);
        } else if (v instanceof Boolean b) {
            out.append(b.booleanValue());
        } else if (v instanceof Double || v instanceof Float) {
            out.append(number(((Number) v).doubleValue()));
        } else if (v instanceof Long || v instanceof Integer || v instanceof Short || v instanceof Byte || v instanceof BigInteger) {
            out.append(v);
        } else if (v instanceof BigDecimal bd) {
            BigDecimal s = bd.stripTrailingZeros();
            out.append(s.signum() == 0 ? "0" : s.toPlainString());
        } else if (v instanceof Map<?, ?> m) {
            List<String> keys = new ArrayList<>();
            for (Object k : m.keySet()) {
                keys.add(String.valueOf(k));
            }
            keys.sort(CODE_POINT);
            out.append('{');
            for (int i = 0; i < keys.size(); i++) {
                if (i > 0) {
                    out.append(',');
                }
                string(keys.get(i), out);
                out.append(':');
                write(m.get(keys.get(i)), out);
            }
            out.append('}');
        } else if (v instanceof List<?> l) {
            out.append('[');
            for (int i = 0; i < l.size(); i++) {
                if (i > 0) {
                    out.append(',');
                }
                write(l.get(i), out);
            }
            out.append(']');
        } else {
            throw new IllegalArgumentException("not a JSON value: " + v.getClass().getName());
        }
    }

    /** CONFORMANCE 9: N1 whole below 10^15 as integer digits, N6 negative zero as 0, else the shortest text. */
    private static String number(double d) {
        if (Double.isNaN(d) || Double.isInfinite(d)) {
            return "null";
        }
        if (d == CoreMath.rint(d) && Math.abs(d) < 1e15) {
            return Long.toString((long) d);
        }
        return NumberText.text(d);
    }

    /** CONFORMANCE 8.3. */
    private static void string(String s, StringBuilder out) {
        out.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\t' -> out.append("\\t");
                case '\n' -> out.append("\\n");
                case '\f' -> out.append("\\f");
                case '\r' -> out.append("\\r");
                default -> {
                    boolean lone = Character.isHighSurrogate(c) && !(i + 1 < s.length() && Character.isLowSurrogate(s.charAt(i + 1)))
                            || Character.isLowSurrogate(c) && !(i > 0 && Character.isHighSurrogate(s.charAt(i - 1)));
                    if (c < 0x20 || c == 0x7F || lone) {
                        out.append("\\u").append(HEX[c >> 12 & 0xf]).append(HEX[c >> 8 & 0xf]).append(HEX[c >> 4 & 0xf]).append(HEX[c & 0xf]);
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }
}
