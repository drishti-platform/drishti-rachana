/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.app;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The stored form of a code panel (SPEC 2.20.6, language level 1.12) and its declaration hash: THE one canonical-JSON helper the compiler
 * and the store share (gate GA answer 11). A declaration is the object of {@code l3-contract/declaration-1.schema.json} › {@code codePanel};
 * its bytes are the canonical JSON of FORMAT 8 with every mapping's keys sorted by code point, and its hash is {@code sha256:} with the
 * lower-case hex SHA-256 of those bytes. Static, stateless.
 */
public final class CodeDeclarations {

    /** The keys of a stored code panel, as the contract's schema names them. */
    public static final List<String> KEYS = List.of("id", "kind", "bundle", "why", "alt", "reads", "state", "emits", "actions", "on");

    private CodeDeclarations() {
    }

    /** Strings by code point (not by UTF-16 unit: a key above U+FFFF sorts after U+FFFF). */
    public static final Comparator<String> CODE_POINT = (a, b) -> {
        int i = 0, j = 0;
        while (i < a.length() && j < b.length()) {
            int x = a.codePointAt(i), y = b.codePointAt(j);
            if (x != y) {
                return Integer.compare(x, y);
            }
            i += Character.charCount(x);
            j += Character.charCount(y);
        }
        return Integer.compare(a.length() - i, b.length() - j);
    };

    /**
     * The stored form of a declaration (rule 1 to 4): the parts absent written empty, {@code on} left out when null, the state lists and
     * the actions sorted by code point, every mapping's keys sorted. Plain values in, plain values out ({@code Map}, {@code List}, scalars).
     */
    public static Map<String, Object> stored(String id, String bundle, String why, String alt, Map<String, ?> reads, List<String> in, List<String> out,
            Map<String, ?> emits, List<String> actions, Map<String, ?> on) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("id", id);
        d.put("kind", "code");
        d.put("bundle", bundle);
        d.put("why", why);
        d.put("alt", alt);
        d.put("reads", reads == null ? Map.of() : reads);
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("in", sorted(in));
        state.put("out", sorted(out));
        d.put("state", state);
        d.put("emits", emits == null ? Map.of() : emits);
        d.put("actions", sorted(actions));
        if (on != null) {
            d.put("on", on);
        }
        return sortKeys(d);
    }

    /**
     * The stored form of a declaration given as plain JSON values (the contract's {@code codePanel}, in any key order, any list order, parts
     * absent or present): {@link #stored(String, String, String, String, Map, List, List, Map, List, Map)} of its parts. Idempotent: the
     * stored form of a stored form is itself, so {@link #hash} gives one answer for every spelling of one panel. A declaration that is not
     * a code panel's is refused, never coerced (two malformed ones would share a hash): a key outside {@link #KEYS}, {@code kind} other than
     * {@code code}, a text part that is not text, {@code reads}/{@code emits}/{@code on} that are not mappings, {@code state} other than
     * {@code {in, out}} lists of text, {@code actions} other than a list of text.
     *
     * @throws IllegalArgumentException naming the first part that is not a code panel's
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> stored(Map<String, ?> declaration) {
        Map<String, ?> d = declaration == null ? Map.of() : declaration;
        validate(d);
        Map<String, ?> state = d.get("state") instanceof Map<?, ?> m ? (Map<String, ?>) m : Map.of();
        return stored(text(d.get("id")), text(d.get("bundle")), text(d.get("why")), text(d.get("alt")), (Map<String, ?>) mapOrNull(d.get("reads")),
                texts(state.get("in")), texts(state.get("out")), (Map<String, ?>) mapOrNull(d.get("emits")), texts(d.get("actions")),
                (Map<String, ?>) mapOrNull(d.get("on")));
    }

    private static void validate(Map<String, ?> d) {
        for (Object k : d.keySet()) {
            if (!KEYS.contains(String.valueOf(k))) {
                throw new IllegalArgumentException("the declaration has '" + k + "', which a code panel's stored form does not (" + String.join(", ", KEYS) + ")");
            }
        }
        if (d.get("kind") != null && !"code".equals(d.get("kind"))) {
            throw new IllegalArgumentException("the declaration's kind is code, not '" + d.get("kind") + "'");
        }
        for (String k : List.of("id", "bundle", "why", "alt")) {
            if (d.get(k) != null && !(d.get(k) instanceof String)) {
                throw new IllegalArgumentException("the declaration's " + k + " is text");
            }
        }
        for (String k : List.of("reads", "emits", "on")) {
            if (d.get(k) != null && !(d.get(k) instanceof Map<?, ?>)) {
                throw new IllegalArgumentException("the declaration's " + k + " is a mapping");
            }
        }
        textList(d.get("actions"), "actions");
        Object st = d.get("state");
        if (st != null) {
            if (!(st instanceof Map<?, ?> m) || !List.of("in", "out").containsAll(m.keySet().stream().map(k -> String.valueOf((Object) k)).toList())) {
                throw new IllegalArgumentException("the declaration's state is {in, out}");
            }
            textList(m.get("in"), "state.in");
            textList(m.get("out"), "state.out");
        }
    }

    private static void textList(Object v, String what) {
        if (v != null && (!(v instanceof List<?> l) || !l.stream().allMatch(x -> x instanceof String))) {
            throw new IllegalArgumentException("the declaration's " + what + " is a list of text");
        }
    }

    private static String text(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    private static Map<?, ?> mapOrNull(Object v) {
        return v instanceof Map<?, ?> m ? m : null;
    }

    private static List<String> texts(Object v) {
        List<String> out = new ArrayList<>();
        if (v instanceof List<?> l) {
            l.forEach(x -> out.add(String.valueOf(x)));
        }
        return out;
    }

    private static List<String> sorted(List<String> l) {
        List<String> out = new ArrayList<>(l == null ? List.of() : l);
        out.sort(CODE_POINT);
        return out;
    }

    /** {@code v} with every mapping's keys sorted by code point, at every depth; lists keep their order. */
    @SuppressWarnings("unchecked")
    public static <T> T sortKeys(T v) {
        if (v instanceof Map<?, ?> m) {
            List<String> keys = new ArrayList<>();
            m.keySet().forEach(k -> keys.add(String.valueOf(k)));
            keys.sort(CODE_POINT);
            Map<String, Object> out = new LinkedHashMap<>();
            for (String k : keys) {
                out.put(k, sortKeys(m.get(k)));
            }
            return (T) out;
        }
        if (v instanceof List<?> l) {
            List<Object> out = new ArrayList<>(l.size());
            l.forEach(x -> out.add(sortKeys(x)));
            return (T) out;
        }
        return v;
    }

    /** The canonical JSON of FORMAT 8 of a plain value, its objects in their own order (call {@link #sortKeys} first for a declaration). */
    public static String json(Object v) {
        StringBuilder sb = new StringBuilder();
        write(v, sb);
        return sb.toString();
    }

    /**
     * THE declaration hash (rule 5), the only one: {@code sha256:} and the lower-case hex SHA-256 of the canonical JSON of the declaration's
     * stored form ({@link #stored(Map)}; a stored form is its own). The compiler, {@code check_code} (JVM and the tools bundle) and a host's
     * store all call this; the shared vectors {@code spec/1/l3-contract/declaration-hash-vectors.json} pin it on the JVM and in Node.
     */
    public static String hash(Map<String, ?> declaration) {
        return "sha256:" + com.ash.drishtiplatform.rachana.lib.Sha256.hex(json(stored(declaration)).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * The ladder of the generated path ({@code RGK-212}, SPEC 2.20.9), decided from the facts {@code check_code} reports of a bundle: a bundle
     * that lists no input event ({@code on} in {@code h} props), no {@code capture}, no {@code canvas}, no {@code measure} and is not marked
     * {@code interactive} (event props the check cannot name) draws without interaction, and is refused with the Core construct its stored
     * declaration's {@code reads} suggest. Null when the bundle interacts.
     *
     * @param stored the panel's stored form ({@link #stored})
     * @param inputEvents the input events the bundle lists
     * @param interactive the check saw event props it cannot name (they stay out of {@code inputEvents})
     */
    public static String ladder(Map<String, ?> stored, java.util.Collection<String> inputEvents, boolean capture, boolean canvas, boolean measure,
            boolean interactive) {
        if (inputEvents != null && !inputEvents.isEmpty() || capture || canvas || measure || interactive) {
            return null;
        }
        int reads = stored != null && stored.get("reads") instanceof Map<?, ?> r ? r.size() : 0;
        return "the code panel draws without interaction (no input event, capture, canvas or measure): "
                + (reads == 1 ? "write a table or a grid over its one read" : "write Core panels or an offered element")
                + ", or say in why what is needed that they do not give";
    }

    private static void write(Object v, StringBuilder sb) {
        if (v == null) {
            sb.append("null");
        } else if (v instanceof Boolean b) {
            sb.append(b ? "true" : "false");
        } else if (v instanceof Number n) {
            sb.append(number(n));
        } else if (v instanceof Map<?, ?> m) {
            sb.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> e : m.entrySet()) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                string(String.valueOf(e.getKey()), sb);
                sb.append(':');
                write(e.getValue(), sb);
            }
            sb.append('}');
        } else if (v instanceof List<?> l) {
            sb.append('[');
            for (int i = 0; i < l.size(); i++) {
                if (i > 0) {
                    sb.append(',');
                }
                write(l.get(i), sb);
            }
            sb.append(']');
        } else {
            string(String.valueOf(v), sb);
        }
    }

    /** FORMAT 9: a whole number as its digits; a double by N1 to N3 (Java's shortest text, whole values below 10^15 without a point). */
    static String number(Number n) {
        if (n instanceof Long || n instanceof Integer || n instanceof Short || n instanceof Byte || n instanceof java.math.BigInteger) {
            return n.toString();
        }
        if (n instanceof java.math.BigDecimal d) {
            String t = d.stripTrailingZeros().toPlainString();
            return "-0".equals(t) ? "0" : t;
        }
        double x = com.ash.drishtiplatform.rachana.internal.NumberText.toDouble(n);
        if (Double.isNaN(x) || Double.isInfinite(x)) {
            return "null";
        }
        if (x == com.ash.drishtiplatform.rachana.internal.CoreMath.rint(x) && Math.abs(x) < 1e15) {
            return Long.toString((long) x);
        }
        return com.ash.drishtiplatform.rachana.internal.NumberText.text(x);
    }

    private static void string(String s, StringBuilder sb) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\t' -> sb.append("\\t");
                case '\n' -> sb.append("\\n");
                case '\f' -> sb.append("\\f");
                case '\r' -> sb.append("\\r");
                default -> {
                    boolean lone = Character.isHighSurrogate(c) ? i + 1 >= s.length() || !Character.isLowSurrogate(s.charAt(i + 1))
                            : Character.isLowSurrogate(c) && (i == 0 || !Character.isHighSurrogate(s.charAt(i - 1)));
                    if (c < 0x20 || c == 0x7f || lone) {
                        String h = Integer.toHexString(c);
                        sb.append("\\u");
                        for (int k = h.length(); k < 4; k++) {
                            sb.append('0');
                        }
                        sb.append(h);
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append('"');
    }
}
