/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.el;

import com.ash.drishtiplatform.rachana.api.Node;
import com.ash.drishtiplatform.rachana.RachanaException;
import java.util.List;

/**
 * Logic and references (FUNCTION_CATALOGUE.md section 1, and section 2's tests on a range or a list): {@code if},
 * {@code ifs}, {@code switch}, {@code iferror}, {@code let}, {@code coalesce}, {@code nonblank}, {@code within},
 * {@code one_of}, {@code link}. {@code if}, {@code ifs} and {@code let} are built by the parser ({@code if} and
 * {@code ifs} as the conditional {@code ?:}, so only the branch taken is evaluated; {@code let} binds names).
 */
final class LogicFunctions {

    private LogicFunctions() {}

    static void register(Functions.Table t) {
        t.syntax("if", 2, 3).syntax("ifs", 2, 64).syntax("let", 2, 64);
        t.form("switch", 3, 64, LogicFunctions::switchOf);
        t.form("iferror", 2, 2, LogicFunctions::iferror);
        t.fn("coalesce", 1, 8, (a, c) -> a.stream().filter(v -> !Values.isNull(v)).findFirst().orElse(null)).passesMask("coalesce");
        t.fn("nonblank", 1, 8, (a, c) -> a.stream().filter(v -> !Values.isNull(v) && !Values.text(Values.simplify(v)).isBlank())
                .findFirst().orElse(null)).passesMask("nonblank");
        t.fn("within", 2, 2, (a, c) -> within(a.get(0), Values.text(a.get(1))));
        t.fn("one_of", 2, 2, (a, c) -> oneOf(a.get(0), a.get(1)));
        t.old("oneOf", "one_of", 2, 2);                                  // read for compatibility: existing Sutras write oneOf
        t.fn("link", 1, 3, LogicFunctions::link);
        // list attributes (TAGS: ["fx", "rates"], or a promoted column's JSON text): the one implementation of the list filters that
        // grids, forms, BI and Rachana offer as contains / any of / all of (RACHANA_REFERENCE.md, Lists)
        t.fn("has", 2, 2, (a, c) -> listMatch(a.get(0), List.of(a.get(1)), true));
        t.fn("any_of", 2, 2, (a, c) -> listMatch(a.get(0), choices(a.get(1)), false));
        t.fn("all_of", 2, 2, (a, c) -> listMatch(a.get(0), choices(a.get(1)), true));
    }

    /** A list attribute's values: an array's elements, a list's JSON text read as the list, a single value a list of one; null none. */
    static List<Object> listItems(Object v) {
        Object s = Values.simplify(v);
        if (s == null) {
            return List.of();
        }
        if (s instanceof Node n && n.kind() == Node.Kind.ARRAY) {
            List<Object> out = new java.util.ArrayList<>();
            for (int i = 0; i < n.size(); i++) {
                if (!Values.isNull(n.get(i))) {
                    out.add(n.get(i));
                }
            }
            return out;
        }
        List<String> parsed = com.ash.drishtiplatform.rachana.format.ListValues.of(s instanceof Node ? Values.text(s) : s);
        return parsed != null ? new java.util.ArrayList<>(parsed) : List.of(s);
    }

    private static List<Object> choices(Object v) {
        Object s = Values.simplify(v);
        return s instanceof Node n && n.kind() == Node.Kind.ARRAY ? listItems(s) : s == null ? List.of() : List.of(s);
    }

    /**
     * {@code has(list, value)}: the list holds the value; {@code any_of(list, values)}: it holds at least one of them; {@code all_of(list,
     * values)}: it holds every one. Equality as {@code ==} (numbers numerically, otherwise as text); no value chosen holds everything.
     */
    private static boolean listMatch(Object list, List<Object> wanted, boolean all) {
        if (wanted.isEmpty()) {
            return true;
        }
        List<Object> items = listItems(list);
        for (Object w : wanted) {
            boolean in = items.stream().anyMatch(i -> Values.equal(i, w));
            if (all && !in) {
                return false;
            }
            if (!all && in) {
                return true;
            }
        }
        return all;
    }

    /**
     * {@code switch(x, v1, a1, v2, a2, ..., [else])}: the answer {@code a} of the first value {@code v} equal to {@code x}
     * (equality as {@code ==}: numbers numerically, otherwise as text; an empty {@code x} equals a {@code null} case), else
     * the last argument when their count is even, else empty. Only the answer chosen is evaluated; a masked {@code x}, or a
     * masked case reached before the match, makes the result masked.
     */
    private static Object switchOf(List<Expr> args, EvalContext c) {
        Object x = args.get(0).eval(c);
        if (Values.masked(x)) {
            return Values.mask();
        }
        int pairs = (args.size() - 1) / 2;
        for (int i = 0; i < pairs; i++) {
            Object v = args.get(1 + 2 * i).eval(c);
            if (Values.masked(v)) {
                return Values.mask();
            }
            if (Values.equal(x, v)) {
                return args.get(2 + 2 * i).eval(c);
            }
        }
        return (args.size() - 1) % 2 == 1 ? args.get(args.size() - 1).eval(c) : null;
    }

    /**
     * {@code iferror(x, y)}: {@code y} when {@code x} fails (raises a problem, such as a value of the wrong type or a bad
     * pattern), divides by zero (empty), is not a number (NaN) or is empty; otherwise {@code x}. A masked {@code x} stays
     * masked. {@code y} is evaluated only when needed.
     */
    private static Object iferror(List<Expr> args, EvalContext c) {
        Object x;
        try {
            x = args.get(0).eval(c);
        } catch (RachanaException e) {
            if (ElBudget.is(e)) {
                throw e;                                           // the budget is not an error value (SPEC 4.12 B5)
            }
            return args.get(1).eval(c);
        }
        if (Values.masked(x)) {
            return x;
        }
        return Args.empty(x) ? args.get(1).eval(c) : x;
    }

    /**
     * {@code within(value, range)}: the value lies in a {@code from..to} range (a date-range or number-range control; either end
     * may be empty, and an empty range holds everything). Numbers compare as numbers, anything else as text, so ISO dates order.
     */
    private static boolean within(Object value, String range) {
        int cut = range.indexOf("..");
        String from = cut < 0 ? range.trim() : range.substring(0, cut).trim();
        String to = cut < 0 ? "" : range.substring(cut + 2).trim();
        if (from.isEmpty() && to.isEmpty()) {
            return true;
        }
        Object v = Values.simplify(value);
        if (v == null) {
            return false;
        }
        double x = Values.number(v);
        boolean numeric = !Double.isNaN(x) && (from.isEmpty() || !Double.isNaN(Values.number(from)))
                && (to.isEmpty() || !Double.isNaN(Values.number(to)));
        if (numeric) {
            return (from.isEmpty() || x >= Values.number(from)) && (to.isEmpty() || x <= Values.number(to));
        }
        String t = Values.text(v);
        String day = t.length() > 10 && t.charAt(10) == 'T' ? t.substring(0, 10) : t;     // a timestamp is compared by its date
        return (from.isEmpty() || day.compareTo(from) >= 0) && (to.isEmpty() || day.compareTo(to) <= 0);
    }

    /** {@code one_of(value, list)}: the value is one of a multi-select control's choices; nothing chosen holds everything. */
    private static boolean oneOf(Object value, Object choices) {
        Object list = Values.simplify(choices);
        if (list instanceof Node n && n.kind() == Node.Kind.ARRAY) {
            if (n.size() == 0) {
                return true;
            }
            for (int i = 0; i < n.size(); i++) {
                if (Values.equal(value, n.get(i))) {
                    return true;
                }
            }
            return false;
        }
        return list == null || Values.text(list).isEmpty() || Values.equal(value, list);
    }

    private static Object link(List<Object> a, EvalContext c) {
        String id = Values.text(a.get(0));
        if (id.isEmpty()) {
            return null;
        }
        String kind = a.size() > 1 && !Values.isNull(a.get(1)) ? Values.text(a.get(1)) : null;
        String label = a.size() > 2 && !Values.isNull(a.get(2)) ? Values.text(a.get(2)) : null;
        return new Link(id, kind, label);
    }
}
