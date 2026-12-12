/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.el;

import com.ash.drishtiplatform.rachana.api.Node;
import com.ash.drishtiplatform.rachana.RachanaCode;

/**
 * The counted budget of one evaluation (SPEC 4.12 "Budgets", RCH-011): what one top-level evaluation of one expression or template, with
 * everything it calls, may use. Four counts, {@code steps}, {@code cells}, {@code text} and {@code depth}, each with a bound; a count may
 * reach its bound and the evaluation fails with {@code RCH-2103} when it would pass it. One mutable object, shared by reference by every
 * {@link EvalContext} derived inside the evaluation; the counts are primitive fields, so a charge is one addition and one comparison.
 * Not thread safe: an evaluation runs on one thread.
 */
public final class ElBudget {

    /** The default bound of {@code steps}. */
    public static final long MAX_STEPS = 1_000_000L;
    /** The default bound of {@code cells}. */
    public static final long MAX_CELLS = 1_000_000L;
    /** The default bound of {@code text}, in code points. */
    public static final long MAX_TEXT = 1_000_000L;
    /** The default bound of {@code depth}, in bodies entered and not yet left. */
    public static final int MAX_DEPTH = 64;

    /**
     * What an evaluation counted, whether it passed or failed.
     *
     * @param steps one per node entered (SPEC 4.12 rule B1)
     * @param cells the top-level size of what its nodes returned
     * @param text the code points of the text its nodes returned
     * @param depth the most bodies of calls entered and not yet left
     */
    public record Used(long steps, long cells, long text, int depth) {}

    private final long maxSteps;
    private final long maxCells;
    private final long maxText;
    private final int maxDepth;
    private long steps;
    private long cells;
    private long text;
    private int depth;
    private int highDepth;

    /** A fresh budget with the default bounds. */
    public ElBudget() {
        this(MAX_STEPS, MAX_CELLS, MAX_TEXT, MAX_DEPTH);
    }

    /** A fresh budget with these bounds (each at least 1; a bound above the default is refused: a host only lowers). */
    public ElBudget(long maxSteps, long maxCells, long maxText, int maxDepth) {
        if (maxSteps < 1 || maxCells < 1 || maxText < 1 || maxDepth < 1
                || maxSteps > MAX_STEPS || maxCells > MAX_CELLS || maxText > MAX_TEXT || maxDepth > MAX_DEPTH) {
            throw new IllegalArgumentException("expression budget bounds are from 1 to " + MAX_STEPS + " steps, " + MAX_CELLS + " cells, "
                    + MAX_TEXT + " characters of text, " + MAX_DEPTH + " levels of calls: " + maxSteps + ", " + maxCells + ", " + maxText + ", "
                    + maxDepth);
        }
        this.maxSteps = maxSteps;
        this.maxCells = maxCells;
        this.maxText = maxText;
        this.maxDepth = maxDepth;
    }

    /** One step: a node is entered. */
    void step() {
        if (++steps > maxSteps) {
            over("used more than " + maxSteps + " steps");
        }
    }

    /** {@code n} steps at once (an element of a list charged for each of its elements). */
    void steps(long n) {
        steps += n;
        if (steps > maxSteps) {
            over("used more than " + maxSteps + " steps");
        }
    }

    /** One level of calls entered (a declared function's, a library function's or a lambda's body); {@link #leave} when the body is done. */
    void enter() {
        if (++depth > maxDepth) {
            depth--;
            over("went more than " + maxDepth + " levels of calls deep");
        }
        if (depth > highDepth) {
            highDepth = depth;
        }
    }

    /** The body entered by {@link #enter} is left. */
    void leave() {
        depth--;
    }

    /** {@code n} cells made. */
    void cells(long n) {
        cells += n;
        if (cells > maxCells) {
            over("made more than " + maxCells + " cells");
        }
    }

    /** {@code n} code points of text made. */
    void text(long n) {
        text += n;
        if (text > maxText) {
            over("made more than " + maxText + " characters of text");
        }
    }

    /**
     * What a node returned: the top-level size of a list or a record is cells, the length of text is code points of text (SPEC 4.12 B2,
     * B3). A masked value, a number, a date, a boolean and nothing are free.
     */
    void made(Object v) {
        if (v instanceof String s) {
            text(s.codePointCount(0, s.length()));
        } else if (v instanceof Node n) {
            if (n.isMasked()) {
                return;
            }
            switch (n.kind()) {
                case ARRAY -> cells(n.size());
                case OBJECT -> cells(n.fields().size());
                case STRING -> {
                    String s = n.asText();
                    text(s.codePointCount(0, s.length()));
                }
                default -> { }
            }
        }
    }

    /** What has been counted so far. */
    public Used used() {
        return new Used(steps, cells, text, highDepth);
    }

    private static void over(String what) {
        throw new ElException(RachanaCode.EL_BUDGET, "expression " + what);
    }

    /** {@code c} counting into a budget: its own, or a fresh one with the default bounds when it has none (null stays null). */
    static EvalContext open(EvalContext c) {
        return c == null || c.budget() != null ? c : c.withBudget(new ElBudget());
    }

    /** Rethrows {@code e} when it is the budget problem; a catch that turns a failed evaluation into empty, false or the text as written calls it first. */
    public static void passThrough(Throwable e) {
        if (e instanceof ElException x && is(x)) {
            throw x;
        }
    }

    /** True when {@code e} is the budget problem: nothing catches it, turns it into an empty value or an error value. */
    public static boolean is(Throwable e) {
        return e instanceof ElException x && x.code() == RachanaCode.EL_BUDGET;
    }
}
