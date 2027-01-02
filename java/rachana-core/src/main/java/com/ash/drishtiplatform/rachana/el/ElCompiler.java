/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.el;

import com.ash.drishtiplatform.rachana.internal.Lru;

/**
 * Compiles Rachana-EL source to {@link Expr} trees, caching by source text: the same few hundred
 * expressions are evaluated millions of times, so they are parsed once. Thread-safe. Each compiler reads one
 * {@link FunctionTable} (Core's alone unless given another: a {@code Rachana} instance gives its own) and holds its own cache, so
 * two instances never share a compiled expression.
 */
public final class ElCompiler {

    private final Lru<String, Expr> exprs;
    private final Lru<String, Template> templates;
    private final ElLimits limits;
    private final FunctionTable table;
    private final String level;
    private final ElBudget.Bounds bounds;

    /** A compiler at this library's language level. */
    public ElCompiler(long maxEntries, ElLimits limits, FunctionTable table) {
        this(maxEntries, limits, table, com.ash.drishtiplatform.rachana.profile.Grammar.LEVEL);
    }

    /**
     * A compiler at a language level (SUTRA_EXPANSION 6.2). Rachana 1.x has one level, {@code Grammar.LEVEL} (1.2): every expression is
     * read at it, through the one parse ({@code Parser.parseWithSpans}), whole (text left after an expression is refused), and a problem
     * is worded {@code expression '<source>': <reason>}.
     *
     * @throws IllegalArgumentException for a level this runtime does not implement ({@code Grammar.LEVELS})
     */
    public ElCompiler(long maxEntries, ElLimits limits, FunctionTable table, String level) {
        this(maxEntries, limits, table, level, null);
    }

    /** As the constructor above, with the bounds of an evaluation's budget (SPEC 4.12 B7; the defaults when null). */
    public ElCompiler(long maxEntries, ElLimits limits, FunctionTable table, String level, ElBudget.Bounds bounds) {
        this.bounds = bounds == null ? ElBudget.Bounds.DEFAULTS : bounds;
        this.exprs = new Lru<>(maxEntries);
        this.templates = new Lru<>(maxEntries);
        this.limits = limits;
        this.table = table == null ? FunctionTable.core() : table;
        this.level = level == null ? com.ash.drishtiplatform.rachana.profile.Grammar.LEVEL : level;
        if (!com.ash.drishtiplatform.rachana.profile.Grammar.LEVELS.contains(this.level)) {
            throw new IllegalArgumentException("language level '" + this.level + "' is not one of "
                    + String.join(", ", com.ash.drishtiplatform.rachana.profile.Grammar.LEVELS));
        }
    }

    /** The bounds of the budget of one evaluation over this compiler's instance (the options' {@code rachana.max-*} settings). */
    public ElBudget.Bounds budgetBounds() {
        return bounds;
    }

    /**
     * {@code c} ready to evaluate under this compiler's bounds: a context with no budget counts each expression evaluated over it into a
     * fresh budget of the options' bounds; a budget a host handed over is lowered to them, never raised.
     */
    public EvalContext budgeted(EvalContext c) {
        if (c == null) {
            return null;
        }
        if (c.budget() == null) {
            return c.withBudget(ElBudget.perEvaluation(bounds));
        }
        if (!c.budget().isPerEvaluation()) {
            c.budget().cap(bounds);
        }
        return c;
    }

    /** The language level this compiler reads. */
    public String level() {
        return level;
    }

    /** A compiler with Core's functions only. */
    public ElCompiler(long maxEntries, ElLimits limits) {
        this(maxEntries, limits, FunctionTable.core());
    }

    /** A compiler with this cache size, default limits and Core's functions. */
    public ElCompiler(long maxEntries) {
        this(maxEntries, ElLimits.DEFAULTS);
    }

    /** A compiler with a cache of 10,000 expressions, default limits and Core's functions. */
    public ElCompiler() {
        this(10_000);
    }

    /**
     * The compiled form of an expression, cached by its text.
     * @throws ElException ({@code RCH-2101}) with the offset of the problem, including an expression beyond the
     *     {@linkplain ElLimits limits} (too deeply nested or too long)
     */
    public Expr compile(String source) {
        try {
            return bare(source);
        } catch (ElException e) {
            throw whole("expression", source, e);
        }
    }

    /** The expression without the prefix on a problem (a template's part: the template words it). */
    Expr bare(String source) {
        String d = Declarations.inForce().id();                  // a Sutra's declared names (level 1.2): cached apart from every other Sutra's
        String at = Declarations.inForce().level() != null ? Declarations.inForce().level() : level;   // a Sutra below its host reads at its own
        return exprs.get(d.isEmpty() ? source : d + "\u0000" + source, s -> Parser.parseWithSpans(source, limits, table, java.util.Set.of(), at).expr());
    }

    /** The words of a problem (SPEC 6.3): {@code expression '<source>': <reason> at <offset>}; an evaluation problem is left as it is. */
    private static ElException whole(String what, String source, ElException e) {
        if (e.position() < 0) {
            return e;
        }
        String m = e.getMessage();
        String code = e.code() == null ? "" : e.code().code();
        String words = m.startsWith(code + " ") ? m.substring(code.length() + 1) : m;
        return new ElException(e.position(), e.end(), what + " '" + source + "': " + words);
    }

    /** The function table expressions are compiled against. */
    public FunctionTable functions() {
        return table;
    }

    /** The bounds every compiled expression is held to. */
    public ElLimits limits() {
        return limits;
    }

    /** Compiles text with embedded {@code ${expr}} parts. Text without {@code ${} is returned as is. */
    public Template template(String source) {
        String d = Declarations.inForce().id();
        String key = d.isEmpty() ? source : d + "\u0000" + source;
        try {
            return templates.get(key, k -> Template.parse(source, this));
        } catch (ElException e) {
            throw whole("template", source, e);
        }
    }

    /** How many compiled expressions the cache holds now. */
    public long size() {
        return exprs.size();
    }
}
