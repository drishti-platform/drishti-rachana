/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Small helpers the contract values share to write and read their maps. Reading ignores what it does not know (rule 2.1.3). */
public final class Fields {
    private Fields() {}

    /** A sorted map from key, value pairs. */
    public static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new TreeMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }

    /** The maps of values, as a list. */
    public static List<Object> maps(List<? extends Value> values) {
        List<Object> out = new ArrayList<>();
        for (Value v : values) {
            out.add(v.toMap());
        }
        return out;
    }

    public static String str(Map<?, ?> m, String key) {
        return m.get(key) instanceof String s ? s : null;
    }

    public static Integer integer(Map<?, ?> m, String key) {
        return m.get(key) instanceof Number n ? Integer.valueOf(n.intValue()) : null;
    }

    public static boolean bool(Map<?, ?> m, String key) {
        return m.get(key) instanceof Boolean b && b;
    }

    public static List<String> strings(Map<?, ?> m, String key) {
        List<String> out = new ArrayList<>();
        if (m.get(key) instanceof List<?> l) {
            for (Object o : l) {
                if (o instanceof String s) {
                    out.add(s);
                }
            }
        }
        return List.copyOf(out);
    }

    /** A list of strings in which a null stands for a name that is still open (a question holds its place). */
    public static List<String> nullableStrings(Map<?, ?> m, String key) {
        List<String> out = new ArrayList<>();
        if (m.get(key) instanceof List<?> l) {
            for (Object o : l) {
                out.add(o instanceof String s ? s : null);
            }
        }
        return java.util.Collections.unmodifiableList(out);
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> obj(Map<?, ?> m, String key) {
        return m.get(key) instanceof Map<?, ?> o ? (Map<String, Object>) o : null;
    }

    /** The map items of a list, in order. */
    @SuppressWarnings("unchecked")
    public static List<Map<String, Object>> objects(Map<?, ?> m, String key) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (m.get(key) instanceof List<?> l) {
            for (Object o : l) {
                if (o instanceof Map<?, ?> x) {
                    out.add((Map<String, Object>) x);
                }
            }
        }
        return out;
    }
}
