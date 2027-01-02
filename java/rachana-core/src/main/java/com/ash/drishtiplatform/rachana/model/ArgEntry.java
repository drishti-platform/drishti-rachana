/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.List;

/**
 * One argument of a page (SPEC 2.11.1, language level 1.4): a value the request gives ({@code args.<id>=<text>}) and the Sutra never
 * writes, read in expressions as {@code args.<id>}.
 *
 * @param id the argument's id
 * @param type one of {@link #TYPES}
 * @param dflt its value when the request gives none: a literal of the type, or null for none
 * @param required the page cannot be shown without it (never with a default)
 * @param options the closed list of values a {@code text} or {@code list} argument takes, or empty for any
 * @param min the lower bound of an {@code integer}, {@code number} or {@code date}, or null
 * @param max its upper bound, or null
 * @param label the argument's name for a reader (default: the id)
 * @param missing a template: the words shown when a required value is not given, or null
 */
public record ArgEntry(String id, String type, Object dflt, boolean required, List<String> options, Object min, Object max, String label,
        String missing) {

    /** The types an argument may have (SPEC 2.11.1). */
    public static final List<String> TYPES = List.of("text", "integer", "number", "boolean", "date", "list");

    /** The most arguments a page declares. */
    public static final int MAX = 16;

    /** The keys of one argument's declaration. */
    public static final java.util.Set<String> KEYS = Ordered.set("type", "default", "required", "options", "min", "max", "label", "missing", "doc");

    /** The prefix of a request parameter that carries an argument's value. */
    public static final String PREFIX = "args.";

    /** No options when null; copied. */
    public ArgEntry {
        options = options == null ? List.of() : List.copyOf(options);
    }

    /** The words that name it to a reader: its label, else its id. */
    public String name() {
        return label == null || label.isBlank() ? id : label;
    }
}
