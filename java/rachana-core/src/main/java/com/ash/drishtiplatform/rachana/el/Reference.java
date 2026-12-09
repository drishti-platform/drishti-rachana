/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.el;

import com.ash.drishtiplatform.rachana.api.Node;
import java.util.Objects;

/**
 * A cell of a column the data host marks with {@code ref: {kind, id?}} (PROTOCOL 2, 4.1), read at language level 1.4 or later
 * (SPEC R-LINK, LEVEL-1.4): the cell's own value, carrying the record it names. It travels with the value the way a mask does: through
 * {@code @.col}, a record or list literal, {@code map}, {@code sort}, {@code take}, a filter, {@code let}, {@code if}, {@code group}'s
 * label and a fragment's column renames, because each of them hands the node on as it is. Every computation reads it as its value
 * ({@link Values#simplify}): a comparison, a sort, a grouping, a concatenation, a format, an event payload and a filter sent to the host
 * see the text or number and nothing else. Where the binder places a value in a cell, a title, a chart point or a pivot head, the node
 * is the link value {@link #link()}, as if the author had written {@code link(id, kind, label)}.
 */
public final class Reference implements Node {

    private final Object value;
    private final String kind;
    private final String id;

    private Reference(Object value, String kind, String id) {
        this.value = value;
        this.kind = kind;
        this.id = id;
    }

    /**
     * The cell {@code value} of a column of kind {@code kind}: a reference when the value and the id are given (not null, not masked, not
     * blank), the plain value otherwise.
     *
     * @param value the decoded cell (a text, a number or a boolean; anything else is returned as it is)
     * @param kind the kind its column names
     * @param id the id it names: the value's own text when the column is the id, the sibling column's text when the column is the label
     */
    public static Object of(Object value, String kind, String id) {
        if (!(value instanceof String || value instanceof Number || value instanceof Boolean) || Values.masked(value) || kind == null
                || kind.isBlank() || id == null || id.isBlank() || Node.MASK.equals(id)) {
            return value;
        }
        return new Reference(value, kind, id);
    }

    /** The link value of {@code v} when it is a reference, else null. */
    public static Link linkOf(Object v) {
        return v instanceof Reference r ? r.link() : null;
    }

    /** The link value it stands for where the binder places it: its id, its kind, and its own text as the label when that is not the id. */
    public Link link() {
        String text = asText();
        return new Link(id, kind, text.equals(id) ? null : text);
    }

    /** The kind its column names. */
    public String refKind() {
        return kind;
    }

    /** The id it names. */
    public String refId() {
        return id;
    }

    @Override
    public Kind kind() {
        return value instanceof Number ? Kind.NUMBER : value instanceof Boolean ? Kind.BOOLEAN : Kind.STRING;
    }

    @Override
    public Object value() {
        return value;
    }

    @Override
    public String asText() {
        return Node.of(value).asText();
    }

    @Override
    public double asDouble() {
        return Node.of(value).asDouble();
    }

    @Override
    public boolean asBoolean() {
        return Node.of(value).asBoolean();
    }

    @Override
    public Object unwrap() {
        return value;
    }

    /** Equal to the plain value it carries: a reference and the same value read without one are one value. */
    @Override
    public boolean equals(Object o) {
        return o instanceof Reference r ? Objects.equals(value, r.value) : Node.of(value).equals(o);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(value);
    }

    @Override
    public String toString() {
        return String.valueOf(value);
    }
}
