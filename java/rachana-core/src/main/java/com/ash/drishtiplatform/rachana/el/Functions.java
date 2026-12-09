/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.el;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;

/**
 * The one table of Rachana-EL functions, filled by the families: {@link LogicFunctions} and {@link InfoFunctions}, {@link MathFunctions}
 * and {@link NumberFunctions}, {@link TextFunctions} and {@link TextParts}, {@link DateFunctions} and {@link DateParts}, {@link ListFunctions}
 * and {@link ListMore}, {@link Distributions} and {@link FinanceFunctions} (FUNCTION_CATALOGUE.md sections 1, 2, 3, 6, 8 and 9).
 * Rachana's own functions are scalars (one value from values). Every aggregate ({@code sum}, {@code count}, {@code avg},
 * {@code min} and {@code max} over one list, {@code median}, {@code percentile} …), the grouping behind {@code group(...)}, and
 * {@code measure(...)} and {@code cell(...)} come from the pivot engine, registered into this table by a {@link FunctionProvider}
 * ({@link Aggregates}; spec/1/SPEC.md parts 1 to 3). Functions are pure and cheap; an empty argument gives an empty result unless the
 * function says otherwise, a masked one a masked result, and a value of the wrong type (text where a number is needed)
 * raises {@code RCH-2102} naming the function and the value, which {@code iferror(...)} turns into a fallback.
 *
 * <p>Three kinds of entry: an <b>eager</b> function ({@link ElFunction}) gets its arguments evaluated; a <b>form</b>
 * ({@link ElForm}) gets them unevaluated, to evaluate lazily or once per list element with {@code @} bound
 * ({@code switch}, {@code iferror}, {@code map}, {@code reduce}, {@code sort}); a <b>syntax</b> entry is built by the
 * parser itself ({@code if}, {@code ifs}, {@code let}). An old spelling ({@code startsWith}, {@code days} …) is read for
 * existing Sutras and is the same entry as its one name.
 */
public final class Functions {

    /** The table of Core alone, which the static methods below read. */
    private static FunctionTable core() {
        return FunctionTable.core();
    }

    /**
     * One function of the table as the function catalogue (Help → Functions, {@code FUNC}) lists it.
     *
     * @param name its one name
     * @param family {@code logic}, {@code math}, {@code text}, {@code dates}, {@code lists} (Rachana's own), or {@code aggregates}
     * @param runs {@code R} (Rachana: a scalar, or one of Core's aggregates over a list) or {@code E} (a host's engine, through a provider)
     * @param source who implements it: {@code Rachana}, or the provider's own words; {@code none on the class path} when refused
     * @param args its arguments as a provider writes them (empty for Rachana's own: the reference documents them)
     * @param form a provided aggregate's {@code mergeable} or {@code holistic}, or {@code measure}; empty for a scalar
     * @param description a provided function's one line; empty for Rachana's own
     */
    public record Entry(String name, String family, String runs, String source, String args, String form, String description) {}

    /**
     * An expression that is one call of a provided aggregate over expressions of {@code @}, as a Sutra pivot panel's {@code value}
     * writes it ({@code sum(@.MTM)}, {@code percentile(@.PNL, 0.99)}, {@code count(@)}): the pivot engine aggregates the rows, Rachana
     * reads each row's input.
     *
     * @param name the aggregate's name
     * @param input the expression read from each row (the call's first argument)
     * @param options the call's further arguments, each written as a literal ({@code 0.99})
     */
    public record AggregateCall(String name, Expr input, List<Object> options) {}

    /**
     * {@code e} as an aggregate call, or empty when it is not one (a field, a path, a scalar function); a call whose further arguments
     * are not literals is not one either.
     */
    public static java.util.Optional<AggregateCall> aggregateCall(Expr e) {
        return core().aggregateCall(e);
    }

    /**
     * Every function of the table under its one name (old spellings left out), in name order: what the generated function catalogue
     * lists. {@code min} and {@code max} are listed once, as the engine's aggregates over one list; {@code group} as the engine's.
     */
    public static List<Entry> catalogue() {
        return core().catalogue();
    }

    private Functions() {}

    /** Each Core function of the catalogue with the language level that brought it ({@code 1.0} for nearly all; {@code span} is {@code 1.1}). */
    public static Map<String, String> sinceLevels() {
        return CoreParams.sinceLevels();
    }

    /** Every function of Rachana-EL with its argument count: {name: [min, max]}, old spellings included. */
    public static Map<String, int[]> arity() {
        return core().arity();
    }

    /**
     * The spellings read for compatibility with existing Sutras, each with the one name to write instead
     * ({@code startsWith} → {@code starts_with}); never offered for new work.
     */
    public static Map<String, String> oldSpellings() {
        return core().oldSpellings();
    }

    /** The one name of {@code name}: itself, or the name an old spelling stands for ({@code startsWith} is {@code starts_with}). */
    public static String oneName(String name) {
        return core().oneName(name);
    }

    /** True for a function given a masked argument as it is ({@code coalesce}, {@code nonblank}), not masked for it: Core's own only. */
    static boolean passesMask(String name) {
        return core().passesMask(name);
    }

    /** The value of a literal argument, or {@link #NOT_LITERAL} for anything computed. */
    static Object literal(List<Expr> args, int i) {
        return i < args.size() && args.get(i) instanceof Expr.Lit lit ? lit.value() : NOT_LITERAL;
    }

    /** What {@link #literal} gives for an argument that is not written as a literal. */
    static final Object NOT_LITERAL = new Object();

    /** What the families register into, with the parts of one table their functions use; each name once. */
    static final class Table {
        final Map<String, int[]> arity = new TreeMap<>();
        final Map<String, ElFunction> functions = new LinkedHashMap<>();
        final Map<String, ElForm> forms = new LinkedHashMap<>();
        final Set<String> syntax = new LinkedHashSet<>();
        final Set<String> passMask = new LinkedHashSet<>();
        final Map<String, Function<List<Expr>, String>> checks = new LinkedHashMap<>();
        final Map<String, String> old = new LinkedHashMap<>();
        final Map<String, String> family = new LinkedHashMap<>();
        private final Aggregates aggregates;
        private final Calendars calendars;
        private final Regexes regexes;
        private String current = "";

        Table(Aggregates aggregates, Calendars calendars, Regexes regexes) {
            this.aggregates = aggregates;
            this.calendars = calendars;
            this.regexes = regexes;
        }

        /** The aggregates of the table being built (its profiles' providers). */
        Aggregates aggregates() {
            return aggregates;
        }

        /** The calendars of the table being built. */
        Calendars calendars() {
            return calendars;
        }

        /** The compiled patterns of the table being built, under its caps. */
        Regexes regexes() {
            return regexes;
        }

        /** The family the names registered next belong to (the catalogue's sections). */
        Table family(String name) {
            current = name;
            return this;
        }

        private void name(String name, int min, int max) {
            if (arity.putIfAbsent(name, new int[] {min, max}) != null) {
                throw new IllegalStateException("Rachana-EL function " + name + " is registered twice");
            }
            family.put(name, current);
        }

        /** An eager function: its arguments evaluated, a masked one making the result masked. */
        Table fn(String name, int min, int max, ElFunction f) {
            name(name, min, max);
            functions.put(name, f);
            return this;
        }

        /** A form: its arguments unevaluated. */
        Table form(String name, int min, int max, ElForm f) {
            name(name, min, max);
            forms.put(name, f);
            return this;
        }

        /** A name the parser builds itself. */
        Table syntax(String name, int min, int max) {
            name(name, min, max);
            syntax.add(name);
            return this;
        }

        /** {@code name} sees a masked argument as it is (it decides itself what a mask means). */
        Table passesMask(String name) {
            passMask.add(name);
            return this;
        }

        /** A check of the literal arguments, run when an expression compiles. */
        Table check(String name, Function<List<Expr>, String> c) {
            checks.put(name, c);
            return this;
        }

        /** {@code oldName} read for compatibility: the same entry as {@code name}, with its own argument count. */
        Table old(String oldName, String name, int min, int max) {
            name(oldName, min, max);
            if (functions.containsKey(name)) {
                functions.put(oldName, functions.get(name));
            }
            if (checks.containsKey(name)) {
                checks.put(oldName, checks.get(name));
            }
            old.put(oldName, name);
            return this;
        }

        /** {@code oldName} read for compatibility with the results it always gave ({@code f}, sharing the one name's core). */
        Table old(String oldName, String name, int min, int max, ElFunction f) {
            name(oldName, min, max);
            functions.put(oldName, f);
            old.put(oldName, name);
            return this;
        }
    }
}
