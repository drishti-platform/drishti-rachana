/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * The schema check of an element's option values (SPEC 2.19.3): the reading of schema subset 1 that Elements ships as its reference
 * ({@code check_props}), here in Java so that the compiler and every bundle built from it read the schemas the same way. Its eleven frozen
 * codes map one to one onto {@code RCH-2162}..{@code 2173}; a place is a JSON Pointer below the option. Stateless.
 */
final class PropsCheck {

    /** The deepest nesting a value may have (SPEC 2.19.3, {@code deep}). */
    static final int MAX_DEPTH = 64;

    private PropsCheck() {
    }

    /** One refusal: the code of this level, the pointer below the panel's {@code props} ({@code /columns/0/cellStyle/color}) and the words. */
    record Problem(String code, String at, String message) {}

    /**
     * The problems of {@code value} written at {@code at} against {@code schema}, a schema of the file {@code doc} ({@code $ref}s resolve in
     * its {@code $defs}), added to {@code out} in document order: a place is checked to its first refusal.
     */
    static void check(Map<String, Object> schema, Object value, String at, Map<String, Object> doc, List<Problem> out) {
        if (depth(value, 0) > MAX_DEPTH) {
            out.add(new Problem("RCH-2173", at, "the value is nested deeper than " + MAX_DEPTH + " levels"));
            return;
        }
        walk(schema, value, at, doc, out, 0);
    }

    private static int depth(Object v, int d) {
        if (d > MAX_DEPTH) {
            return d;
        }
        int most = d;
        if (v instanceof Map<?, ?> m) {
            for (Object x : m.values()) {
                most = Math.max(most, depth(x, d + 1));
            }
        } else if (v instanceof List<?> l) {
            for (Object x : l) {
                most = Math.max(most, depth(x, d + 1));
            }
        }
        return most;
    }

    @SuppressWarnings("unchecked")
    private static void walk(Object raw, Object v, String at, Map<String, Object> doc, List<Problem> out, int depth) {
        if (depth > MAX_DEPTH) {
            out.add(new Problem("RCH-2173", at, "the value is nested deeper than " + MAX_DEPTH + " levels"));
            return;
        }
        if (!(raw instanceof Map<?, ?> rm)) {
            return;
        }
        Map<String, Object> s = (Map<String, Object>) rm;
        if (s.containsKey("x-code")) {
            out.add(new Problem("RCH-2163", at, "this part is set by a page's script, never by a Sutra"));
            return;
        }
        if (Boolean.TRUE.equals(s.get("x-host"))) {
            out.add(new Problem("RCH-2164", at, "this part names a place the host chooses (an address, a folder, a key), never a Sutra"));
            return;
        }
        if ("data".equals(s.get("x-class"))) {
            out.add(new Problem("RCH-2166", at, "this part takes its rows from the panel's data:, never from props"));
            return;
        }
        if (s.get("$ref") instanceof String ref) {
            Object target = doc.get("$defs") instanceof Map<?, ?> defs ? defs.get(ref.replace("#/$defs/", "")) : null;
            walk(target, v, at, doc, out, depth + 1);
            return;
        }
        if (s.get("anyOf") instanceof List<?> any) {
            for (Object alt : any) {
                List<Problem> tmp = new java.util.ArrayList<>();
                walk(alt, v, at, doc, tmp, depth + 1);
                if (tmp.isEmpty()) {
                    return;
                }
            }
            out.add(new Problem("RCH-2169", at, "the value matches none of the forms this place takes"));
            return;
        }
        if (s.containsKey("const") && !same(s.get("const"), v)) {
            out.add(new Problem("RCH-2170", at, "must be " + com.ash.drishtiplatform.rachana.parse.Json.write(s.get("const"))));
            return;
        }
        if (s.get("enum") instanceof List<?> words && words.stream().noneMatch(x -> same(x, v))) {
            StringBuilder w = new StringBuilder();
            for (Object x : words) {
                w.append(w.length() == 0 ? "" : ", ").append(com.ash.drishtiplatform.rachana.parse.Json.write(x));
            }
            out.add(new Problem("RCH-2170", at, "must be one of " + w));
            return;
        }
        if (s.get("type") != null && !typeHolds(s.get("type"), v)) {
            out.add(new Problem("RCH-2169", at, "must be " + (s.get("type") instanceof List<?> l ? String.join(" or ", l.stream().map(String::valueOf).toList())
                    : String.valueOf(s.get("type")))));
            return;
        }
        if (v instanceof Number n && !(v instanceof Boolean)) {
            BigDecimal x = decimal(n);
            if (s.get("minimum") instanceof Number min && x.compareTo(decimal(min)) < 0) {
                out.add(new Problem("RCH-2171", at, "at least " + text(min)));
            }
            if (s.get("maximum") instanceof Number max && x.compareTo(decimal(max)) > 0) {
                out.add(new Problem("RCH-2171", at, "at most " + text(max)));
            }
        }
        if (v instanceof String t && s.get("pattern") instanceof String p && !java.util.regex.Pattern.compile(p).matcher(t).find()) {
            out.add(new Problem("RCH-2172", at, "does not match " + p));
        }
        if (v instanceof List<?> l) {
            if (s.get("minItems") instanceof Number min && l.size() < min.longValue()) {
                out.add(new Problem("RCH-2171", at, "at least " + min + " items"));
            }
            if (s.get("maxItems") instanceof Number max && l.size() > max.longValue()) {
                out.add(new Problem("RCH-2171", at, "at most " + max + " items"));
            }
            if (s.get("items") != null) {
                for (int i = 0; i < l.size(); i++) {
                    walk(s.get("items"), l.get(i), at + "/" + i, doc, out, depth + 1);
                }
            }
        } else if (v instanceof Map<?, ?> m) {
            Map<String, Object> props = s.get("properties") instanceof Map<?, ?> pm ? (Map<String, Object>) pm : Map.of();
            if (s.get("required") instanceof List<?> req) {
                for (Object r : req) {
                    if (!m.containsKey(String.valueOf(r))) {
                        out.add(new Problem("RCH-2168", at, "needs " + r));
                    }
                }
            }
            for (Map.Entry<?, ?> e : m.entrySet()) {
                String k = String.valueOf(e.getKey());
                String below = at + "/" + k.replace("~", "~0").replace("/", "~1");
                if (props.containsKey(k)) {
                    walk(props.get(k), e.getValue(), below, doc, out, depth + 1);
                } else if (Boolean.FALSE.equals(s.get("additionalProperties"))) {
                    out.add(new Problem("RCH-2162", below, "no key " + k + " here"));
                } else if (s.get("additionalProperties") instanceof Map<?, ?> ap) {
                    walk(ap, e.getValue(), below, doc, out, depth + 1);
                }
            }
        }
    }

    /** The JSON type of a plain value, as {@code check_props} names it (a whole number is an {@code integer}). */
    static String typeOf(Object v) {
        if (v == null) {
            return "null";
        }
        if (v instanceof List<?>) {
            return "array";
        }
        if (v instanceof Map<?, ?>) {
            return "object";
        }
        if (v instanceof Boolean) {
            return "boolean";
        }
        if (v instanceof BigDecimal b) {
            return b.signum() == 0 || b.stripTrailingZeros().scale() <= 0 ? "integer" : "number";
        }
        if (v instanceof Number n) {
            return n instanceof Double d && (d.isNaN() || d.isInfinite() || d != com.ash.drishtiplatform.rachana.internal.CoreMath.rint(d))
                    ? "number" : "integer";
        }
        return "string";
    }

    static boolean typeHolds(Object want, Object v) {
        String t = typeOf(v);
        List<?> ws = want instanceof List<?> l ? l : List.of(want);
        for (Object w : ws) {
            if (t.equals(w) || "number".equals(w) && "integer".equals(t)) {
                return true;
            }
        }
        return false;
    }

    /** JSON equality: numbers by value, objects key by key, lists item by item. */
    static boolean same(Object a, Object b) {
        if (a instanceof Number x && b instanceof Number y && !(a instanceof Boolean) && !(b instanceof Boolean)) {
            return decimal(x).compareTo(decimal(y)) == 0;
        }
        if (a instanceof Map<?, ?> x && b instanceof Map<?, ?> y) {
            if (x.size() != y.size()) {
                return false;
            }
            for (Map.Entry<?, ?> e : x.entrySet()) {
                if (!y.containsKey(e.getKey()) || !same(e.getValue(), y.get(e.getKey()))) {
                    return false;
                }
            }
            return true;
        }
        if (a instanceof List<?> x && b instanceof List<?> y) {
            if (x.size() != y.size()) {
                return false;
            }
            for (int i = 0; i < x.size(); i++) {
                if (!same(x.get(i), y.get(i))) {
                    return false;
                }
            }
            return true;
        }
        return a == null ? b == null : a.equals(b);
    }

    private static BigDecimal decimal(Number n) {
        if (n instanceof BigDecimal d) {
            return d;
        }
        if (n instanceof Double || n instanceof Float) {
            return com.ash.drishtiplatform.rachana.internal.NumberText.decimal(com.ash.drishtiplatform.rachana.internal.NumberText.toDouble(n));
        }
        return n instanceof java.math.BigInteger b ? new BigDecimal(b) : BigDecimal.valueOf(n.longValue());
    }

    private static String text(Number n) {
        return decimal(n).stripTrailingZeros().toPlainString();
    }
}
