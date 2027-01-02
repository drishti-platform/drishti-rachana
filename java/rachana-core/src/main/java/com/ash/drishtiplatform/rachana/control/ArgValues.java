/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.control;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The page arguments a request gives (SPEC 2.11.1, language level 1.4), as {@link StateValues} carries the state: {@code args.<id>=text}
 * parameters, kept by the host in the address under names of its own choosing and sent back as these. A list's items are joined by commas.
 * A value for an id the Sutra does not declare, or one that does not fit its type, bounds or options, is not given.
 *
 * @param raw the text per argument id, in request order
 */
public record ArgValues(Map<String, String> raw) {

    /** The prefix of a request parameter that carries an argument's value. */
    public static final String PREFIX = com.ash.drishtiplatform.rachana.model.ArgEntry.PREFIX;
    /** None given. */
    public static final ArgValues NONE = new ArgValues(Map.of());
    /** The longest value a request may carry for one argument. */
    public static final int MAX_VALUE = ControlValues.MAX_VALUE;

    /** The values as sent, copied and unmodifiable. */
    public ArgValues {
        raw = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(raw));
    }

    /** Reads {@code args.<id>=value} parameters from a request's parameters (a repeated name's values joined by commas). */
    public static ArgValues of(Map<String, String[]> params) {
        Map<String, String> raw = new LinkedHashMap<>();
        params.forEach((k, v) -> {
            if (v == null || v.length == 0 || raw.size() >= com.ash.drishtiplatform.rachana.model.ArgEntry.MAX) {
                return;
            }
            if (k.startsWith(PREFIX) && k.length() > PREFIX.length() && k.length() <= 40) {
                String joined = String.join(",", v);
                raw.put(k.substring(PREFIX.length()), joined.length() > MAX_VALUE ? joined.substring(0, MAX_VALUE) : joined);
            }
        });
        return raw.isEmpty() ? NONE : new ArgValues(raw);
    }

    /** The text the request gave for argument {@code id}, or null. */
    public String get(String id) {
        return raw.get(id);
    }
}
