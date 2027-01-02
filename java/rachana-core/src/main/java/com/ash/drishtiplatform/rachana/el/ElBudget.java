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

    private long maxSteps;
    private long maxCells;
    private long maxText;
    private int maxDepth;
    private final boolean perEvaluation;
    private long steps;
    private long cells;
    private long text;
    private int depth;
    private int highDepth;

    /**
     * The four bounds of an evaluation (SPEC 4.12 B7): the settings {@code rachana.max-steps}, {@code rachana.max-cells},
     * {@code rachana.max-text} and {@code rachana.max-call-depth}. A host may only lower them: a value above the default or below 1 is
     * refused when the bounds are built.
     *
     * @param steps the bound of {@code steps}
     * @param cells the bound of {@code cells}
     * @param text the bound of {@code text}, in code points
     * @param depth the bound of {@code depth}, in levels of calls
     */
    public record Bounds(long steps, long cells, long text, int depth) {

        /** The defaults of SPEC 4.12. */
        public static final Bounds DEFAULTS = new Bounds(MAX_STEPS, MAX_CELLS, MAX_TEXT, MAX_DEPTH);

        /** Refuses a bound below 1 or above the default: a host may only lower them. */
        public Bounds {
            check("rachana.max-steps", steps, MAX_STEPS);
            check("rachana.max-cells", cells, MAX_CELLS);
            check("rachana.max-text", text, MAX_TEXT);
            check("rachana.max-call-depth", depth, MAX_DEPTH);
        }

        private static void check(String setting, long value, long max) {
            if (value < 1 || value > max) {
                throw new IllegalArgumentException(setting + " is from 1 to " + max + " (a host only lowers the bound), not " + value);
            }
        }

        /** The bounds a host's settings name; a setting not given keeps its default. Keys are the four setting names; values are whole numbers. */
        public static Bounds of(java.util.Map<String, ?> settings) {
            return new Bounds(whole(settings, "rachana.max-steps", MAX_STEPS), whole(settings, "rachana.max-cells", MAX_CELLS),
                    whole(settings, "rachana.max-text", MAX_TEXT), (int) whole(settings, "rachana.max-call-depth", MAX_DEPTH));
        }

        private static long whole(java.util.Map<String, ?> settings, String key, long fallback) {
            Object v = settings == null ? null : settings.get(key);
            if (v == null) {
                return fallback;
            }
            if (v instanceof Number n) {
                return n.longValue();
            }
            try {
                return Long.parseLong(String.valueOf(v).trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(key + " is a whole number, not '" + v + "'");
            }
        }

        /** A fresh budget with these bounds. */
        public ElBudget budget() {
            return new ElBudget(this);
        }
    }

    /** A fresh budget with the default bounds. */
    public ElBudget() {
        this(MAX_STEPS, MAX_CELLS, MAX_TEXT, MAX_DEPTH);
    }

    /** A fresh budget with these bounds. */
    public ElBudget(Bounds bounds) {
        this(bounds.steps(), bounds.cells(), bounds.text(), bounds.depth());
    }

    /**
     * A context's stand-in for "a fresh budget with these bounds at each evaluation": the first expression evaluated over a context that
     * holds it opens its own budget (SPEC 4.12 B7). It counts nothing itself.
     */
    public static ElBudget perEvaluation(Bounds bounds) {
        return new ElBudget(bounds, true);
    }

    private ElBudget(Bounds bounds, boolean perEvaluation) {
        this.maxSteps = bounds.steps();
        this.maxCells = bounds.cells();
        this.maxText = bounds.text();
        this.maxDepth = bounds.depth();
        this.perEvaluation = perEvaluation;
    }

    /** The bounds in force. */
    public Bounds bounds() {
        return new Bounds(maxSteps, maxCells, maxText, maxDepth);
    }

    /** True for the stand-in of {@link #perEvaluation}. */
    boolean isPerEvaluation() {
        return perEvaluation;
    }

    /** A budget a host hands over never raises a bound above the options': each bound becomes the lower of the two. */
    public ElBudget cap(Bounds options) {
        maxSteps = Math.min(maxSteps, options.steps());
        maxCells = Math.min(maxCells, options.cells());
        maxText = Math.min(maxText, options.text());
        maxDepth = Math.min(maxDepth, options.depth());
        return this;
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
        this.perEvaluation = false;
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
        if (c == null) {
            return null;
        }
        ElBudget b = c.budget();
        return b == null ? c.withBudget(new ElBudget()) : b.perEvaluation ? c.withBudget(new ElBudget(b.bounds())) : c;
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
