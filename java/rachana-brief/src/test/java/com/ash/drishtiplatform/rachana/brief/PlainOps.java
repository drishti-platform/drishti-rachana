/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief;

import com.ash.drishtiplatform.rachana.brief.compose.Op;
import com.ash.drishtiplatform.rachana.parse.PositionalYamlReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Test helper: the yaml-write ops applied to plain values (what the host's patches do to the text, seen through the parsed tree). */
final class PlainOps {
    private PlainOps() {}

    @SuppressWarnings("unchecked")
    static Map<String, Object> parse(String text) {
        return (Map<String, Object>) new PositionalYamlReader().read(text).plain();
    }

    static void apply(Map<String, Object> doc, List<Op> ops) {
        for (Op op : ops) {
            switch (op.op()) {
                case "setKey" -> container(doc, op.path()).put(op.key(), copy(op.value()));
                case "removeKey" -> container(doc, op.path()).remove(op.key());
                case "insertItem" -> list(doc, op.path()).add(op.at(), copy(op.value()));
                case "removeItem" -> list(doc, op.path()).remove((int) op.at());
                case "moveItem" -> {
                    List<Object> l = list(doc, op.path());
                    l.add(op.to(), l.remove((int) op.from()));
                }
                default -> throw new IllegalArgumentException(op.op());
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> container(Map<String, Object> doc, String path) {
        return path.isEmpty() ? doc : (Map<String, Object>) walk(doc, path);
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Map<String, Object> doc, String path) {
        return (List<Object>) walk(doc, path);
    }

    private static Object walk(Object node, String path) {
        for (String seg : path.split("\\.")) {
            int b = seg.indexOf('[');
            String key = b < 0 ? seg : seg.substring(0, b);
            node = ((Map<?, ?>) node).get(key);
            while (b >= 0) {
                int e = seg.indexOf(']', b);
                node = ((List<?>) node).get(Integer.parseInt(seg.substring(b + 1, e)));
                b = seg.indexOf('[', e);
            }
        }
        return node;
    }

    /** A deep copy with numbers normalised (the text round trip makes 1.7 a double and 1000 an integer; the compare is by value). */
    @SuppressWarnings("unchecked")
    static Object copy(Object v) {
        if (v instanceof Map<?, ?> m) {
            Map<String, Object> out = new java.util.LinkedHashMap<>();
            m.forEach((k, x) -> out.put(String.valueOf(k), copy(x)));
            return out;
        }
        if (v instanceof List<?> l) {
            List<Object> out = new ArrayList<>();
            l.forEach(x -> out.add(copy(x)));
            return out;
        }
        if (v instanceof Number n) {
            return new java.math.BigDecimal(n.toString()).stripTrailingZeros();
        }
        return v;
    }
}
