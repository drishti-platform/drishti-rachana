/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.el.check;

import com.ash.drishtiplatform.rachana.internal.CoreText;
import java.util.Locale;

/**
 * The types of checked mode (spec/1/SPEC.md §28 2.1; moved from DEL's {@code DelType}, SPEC.md §28 section 3.3.3): no implicit
 * casts, integer with decimal gives decimal, {@code date - date} gives integer days, booleans only where a condition is expected.
 * {@link #NUMBER} is a number whose kind is not known (a measure), {@link #ANY} a value whose type is not known (a field when the
 * expression is checked without a table or model).
 */
public enum ElType {
    /** A whole number. */
    INTEGER,
    /** An exact decimal. */
    DECIMAL,
    /** A number of either sort. */
    NUMBER,
    /** Text. */
    STRING,
    /** True or false. */
    BOOLEAN,
    /** A calendar date, as ISO text. */
    DATE,
    /** A date with a time, as ISO text. */
    TIMESTAMP,
    /** The type of an empty value; it fits every type. */
    NONE,
    /** A list of values. */
    LIST,
    /** A list of records. */
    TABLE,
    /** Not known until run time; it fits every type. */
    ANY;

    /** The lower-case name used in messages and the catalogue. */
    public String word() {
        return CoreText.lower(name());
    }

    /** Whether it is one of the number types. */
    public boolean numeric() {
        return this == INTEGER || this == DECIMAL || this == NUMBER;
    }

    /** Whether it is a date or a timestamp. */
    public boolean temporal() {
        return this == DATE || this == TIMESTAMP;
    }

    /** True when a value of this type can stand where {@code want} is expected ({@link #ANY} and {@link #NONE} fit anywhere). */
    public boolean fits(ElType want) {
        if (this == ANY || want == ANY || this == NONE) {
            return true;
        }
        if (want.numeric()) {
            return numeric();
        }
        if (want.temporal()) {
            return temporal();
        }
        return this == want;
    }

    /** True when two values may be compared or stand in the two branches of a conditional. */
    public boolean comparable(ElType other) {
        return fits(other) || other.fits(this);
    }

    /** The type of {@code a op b} for {@code + - * %}: integer only when both are. */
    public static ElType arithmetic(ElType a, ElType b) {
        if (a == ANY || b == ANY) {
            return a.numeric() || b.numeric() ? NUMBER : ANY;
        }
        if (a == INTEGER && b == INTEGER) {
            return INTEGER;
        }
        if (a == DECIMAL || b == DECIMAL) {
            return DECIMAL;
        }
        return NUMBER;
    }

    /**
     * The join of two types (SPEC 4.14 checked mode in detail, rule 1), whatever the order: {@link #ANY} with anything is {@link #ANY}; {@link
     * #NONE} gives the other; equal types that type; two numeric types as {@code +} joins them; {@code date} with {@code timestamp} gives
     * {@code timestamp}. Types that do not fit each other have no join: the caller reports them and keeps the first.
     */
    public static ElType join(ElType a, ElType b) {
        if (a == ANY || b == ANY) {
            return ANY;
        }
        if (a == NONE || a == b) {
            return b;
        }
        if (b == NONE) {
            return a;
        }
        if (a.numeric() && b.numeric()) {
            return arithmetic(a, b);
        }
        if (a.temporal() && b.temporal()) {
            return TIMESTAMP;
        }
        return a;
    }

    /** The type of a column type word ({@code string}, {@code integer}, {@code decimal}, {@code boolean}, {@code date}, {@code timestamp}). */
    public static ElType ofColumn(String type) {
        if (type == null) {
            return ANY;
        }
        return switch (CoreText.lower(type)) {
            case "string", "text" -> STRING;
            case "integer", "int", "long" -> INTEGER;
            case "decimal", "double", "number", "float" -> DECIMAL;
            case "boolean", "bool" -> BOOLEAN;
            case "date" -> DATE;
            case "timestamp", "datetime" -> TIMESTAMP;
            default -> ANY;
        };
    }

    /** The type a catalogue {@code returns:} word names; {@code same} is resolved by the caller. */
    public static ElType ofReturn(String word) {
        return switch (word == null ? "" : word) {
            case "integer" -> INTEGER;
            case "decimal" -> DECIMAL;
            case "number" -> NUMBER;
            case "string" -> STRING;
            case "boolean" -> BOOLEAN;
            case "date" -> DATE;
            case "timestamp" -> TIMESTAMP;
            default -> ANY;
        };
    }
}
