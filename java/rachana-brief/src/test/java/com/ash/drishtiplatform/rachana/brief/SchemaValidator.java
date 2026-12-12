/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** The part of JSON Schema the three contract schemas use: type, enum, const, properties, required, additionalProperties, items, bounds, pattern, local $ref. */
final class SchemaValidator {
    private final Map<String, Object> root;

    SchemaValidator(Map<String, Object> root) {
        this.root = root;
    }

    List<String> validate(Object value) {
        List<String> errors = new ArrayList<>();
        check(root, value, "$", errors);
        return errors;
    }

    @SuppressWarnings("unchecked")
    private void check(Map<String, Object> s, Object v, String at, List<String> errors) {
        if (s.get("$ref") instanceof String ref) {
            Map<String, Object> t = root;
            for (String part : ref.substring(2).split("/")) {
                t = (Map<String, Object>) t.get(part);
            }
            check(t, v, at, errors);
            return;
        }
        if (s.containsKey("const") && !same(s.get("const"), v)) {
            errors.add(at + ": not " + s.get("const"));
        }
        if (s.get("enum") instanceof List<?> e && e.stream().noneMatch(x -> same(x, v))) {
            errors.add(at + ": " + v + " is not one of " + e);
        }
        if (s.containsKey("type") && !typeOk(s.get("type"), v)) {
            errors.add(at + ": wrong type for " + v);
            return;
        }
        if (v instanceof Map<?, ?> m) {
            Map<String, Object> props = (Map<String, Object>) s.getOrDefault("properties", Map.of());
            if (s.get("required") instanceof List<?> req) {
                for (Object k : req) {
                    if (!m.containsKey(k)) {
                        errors.add(at + ": missing " + k);
                    }
                }
            }
            for (Map.Entry<?, ?> e : m.entrySet()) {
                Object ps = props.get(e.getKey());
                Object extra = s.get("additionalProperties");
                if (ps instanceof Map<?, ?> pm) {
                    check((Map<String, Object>) pm, e.getValue(), at + "." + e.getKey(), errors);
                } else if (Boolean.FALSE.equals(extra)) {
                    errors.add(at + ": unknown key " + e.getKey());
                } else if (extra instanceof Map<?, ?> em) {
                    check((Map<String, Object>) em, e.getValue(), at + "." + e.getKey(), errors);
                }
            }
        } else if (v instanceof List<?> l) {
            if (s.get("maxItems") instanceof Number n && l.size() > n.intValue()) {
                errors.add(at + ": more than " + n + " items");
            }
            if (s.get("minItems") instanceof Number n && l.size() < n.intValue()) {
                errors.add(at + ": fewer than " + n + " items");
            }
            if (s.get("items") instanceof Map<?, ?> im) {
                for (int i = 0; i < l.size(); i++) {
                    check((Map<String, Object>) im, l.get(i), at + "[" + i + "]", errors);
                }
            }
        } else if (v instanceof String str) {
            if (s.get("maxLength") instanceof Number n && str.length() > n.intValue()) {
                errors.add(at + ": longer than " + n);
            }
            if (s.get("pattern") instanceof String p && !Pattern.compile(p).matcher(str).find()) {
                errors.add(at + ": " + str + " does not match " + p);
            }
        } else if (v instanceof Number num) {
            if (s.get("minimum") instanceof Number n && num.doubleValue() < n.doubleValue()) {
                errors.add(at + ": below " + n);
            }
            if (s.get("maximum") instanceof Number n && num.doubleValue() > n.doubleValue()) {
                errors.add(at + ": above " + n);
            }
        }
    }

    private static boolean same(Object a, Object b) {
        if (a instanceof Number x && b instanceof Number y) {
            return x.doubleValue() == y.doubleValue();
        }
        return a == null ? b == null : a.equals(b);
    }

    private static boolean typeOk(Object t, Object v) {
        if (t instanceof List<?> l) {
            return l.stream().anyMatch(x -> typeOk(x, v));
        }
        return switch ((String) t) {
            case "object" -> v instanceof Map;
            case "array" -> v instanceof List;
            case "string" -> v instanceof String;
            case "integer" -> v instanceof Integer || v instanceof Long;
            case "number" -> v instanceof Number;
            case "boolean" -> v instanceof Boolean;
            case "null" -> v == null;
            default -> false;
        };
    }
}
