/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief;

import com.ash.drishtiplatform.rachana.parse.Json;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Canonical JSON of the three contract values: compact, keys sorted at every depth, UTF-8, no floats, and the SHA-256 of the
 * text without its own {@code digest}. The one place that writes a contract value as text (the rest of the module builds maps).
 */
public final class Canon {
    private Canon() {}

    /** The canonical JSON text of a value as written (its digest field included, if it has one). */
    public static String json(Value v) {
        return Json.write(sorted(v.toMap()));
    }

    /** The canonical JSON text of a map (keys sorted at every depth). */
    public static String json(Map<String, Object> m) {
        return Json.write(sorted(m));
    }

    /** SHA-256, lower case hex, of the canonical JSON of the map without its {@code digest} key. */
    public static String digest(Map<String, Object> m) {
        Map<String, Object> copy = new TreeMap<>(m);
        copy.remove("digest");
        return sha256(Json.write(sorted(copy)));
    }

    /** SHA-256 of the UTF-8 bytes of a text, lower case hex. */
    public static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
    static Object sorted(Object o) {
        if (o instanceof Map<?, ?> m) {
            Map<String, Object> out = new TreeMap<>();
            for (Map.Entry<?, ?> e : m.entrySet()) {
                out.put((String) e.getKey(), sorted(e.getValue()));
            }
            return out;
        }
        if (o instanceof List<?> l) {
            List<Object> out = new ArrayList<>();
            for (Object x : l) {
                out.add(sorted(x));
            }
            return out;
        }
        if (o instanceof Double || o instanceof Float) {
            throw new IllegalArgumentException("no floats in a contract value");
        }
        return o;
    }
}
