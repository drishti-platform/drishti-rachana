/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.design.ops;

/**
 * An operation that cannot be applied: carries a stable code and, when the Sutra's text is to blame, the 1-based line.
 * Codes: {@code RCH-5020} the operation itself is malformed, {@code RCH-5021} no such panel, {@code RCH-5022} the panel
 * kind or option is unknown or not accepted, {@code RCH-5023} the value is not valid for the option, {@code RCH-5024} the
 * text cannot be edited in place (for example panels written as one flow list). A result that is not a valid Sutra keeps the
 * parser's own {@code RCH-2nnn} code.
 */
public final class OpException extends RuntimeException {

    /** The operation itself is malformed. */
    public static final String MALFORMED = "RCH-5020";
    /** No panel has the id the operation names. */
    public static final String NO_PANEL = "RCH-5021";
    /** The panel's kind or the option is unknown, or the kind does not take the option. */
    public static final String NOT_ACCEPTED = "RCH-5022";
    /** The value is not valid for the option. */
    public static final String BAD_VALUE = "RCH-5023";
    /** The Sutra's text cannot be changed by an operation. */
    public static final String UNEDITABLE = "RCH-5024";

    private static final long serialVersionUID = 1L;
    private final String code;
    private final int line;

    /** A refusal with no line. */
    public OpException(String code, String message) {
        this(code, message, 0);
    }

    /** A refusal at a line of the Sutra's text; 0 when unknown. */
    public OpException(String code, String message, int line) {
        super(message);
        this.code = code;
        this.line = line;
    }

    /** The problem code, {@code RCH-5020} to {@code RCH-5024}. */
    public String code() {
        return code;
    }

    /** The 1-based line in the Sutra's text, or 0 when the problem is not tied to one. */
    public int line() {
        return line;
    }
}
