/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.compose;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One patch of an existing Sutra text, with the names of Drishti Elements' {@code yaml-write}: {@code setKey(path, key, value)}, {@code removeKey(path, key)},
 * {@code insertItem(path, at, value)}, {@code removeItem(path, at)}, {@code moveItem(path, from, to)}. {@code path} is written as yaml-write writes one
 * ({@code pages[0].panels}); values are plain JSON values. The host applies a whole answer as one command, so undo gives back the bytes.
 */
public record Op(String op, String path, String key, Integer at, Integer from, Integer to, Object value) {

    public static Op setKey(String path, String key, Object value) {
        return new Op("setKey", path, key, null, null, null, value);
    }

    public static Op removeKey(String path, String key) {
        return new Op("removeKey", path, key, null, null, null, null);
    }

    public static Op insertItem(String path, int at, Object value) {
        return new Op("insertItem", path, null, at, null, null, value);
    }

    public static Op removeItem(String path, int at) {
        return new Op("removeItem", path, null, at, null, null, null);
    }

    public static Op moveItem(String path, int from, int to) {
        return new Op("moveItem", path, null, null, from, to, null);
    }

    /** The op as a JSON-ready map: only the fields the op uses. */
    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("op", op);
        m.put("path", path);
        if (key != null) {
            m.put("key", key);
        }
        if (at != null) {
            m.put("at", at);
        }
        if (from != null) {
            m.put("from", from);
            m.put("to", to);
        }
        if (value != null || op.equals("setKey") || op.equals("insertItem")) {
            m.put("value", value);
        }
        return m;
    }
}
