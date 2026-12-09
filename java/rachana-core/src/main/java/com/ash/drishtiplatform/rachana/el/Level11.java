/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.el;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import com.ash.drishtiplatform.rachana.model.Ordered;
import java.util.LinkedHashMap;

/**
 * What language level 1.1 changes in Core's functions, bound by the parser at that level (level 1.0 keeps the functions as they were):
 * {@code range}, Python's sequence only, and {@code span}, the aggregate max − min that 1.0 spells {@code range} (DECISIONS PY4, EL1-1), positions and orders counted by code point (SPEC 4.13, XD4: {@code left}, {@code right}, {@code mid},
 * {@code find}, {@code search}, {@code pad}, {@code least}, {@code greatest}, {@code sort}), and the list aggregates {@code sum}, {@code avg}, {@code min} and
 * {@code max} exact over integers and decimals (SPEC 4.16 rule 7).
 */
final class Level11 {

    private Level11() {}

    private record Fn(int min, int max, ElFunction fn) {}

    private static final Map<String, Fn> FUNCTIONS = strictLists(Ordered.map("range", new Fn(1, 3, (a, c) -> Ranges.range(a)), "span", new Fn(1, 2, (a, c) -> FunctionTable.core().get("range").apply(a, c)), "left", new Fn(2, 2, (a, c) -> part("left", a, true)), "right", new Fn(2, 2, (a, c) -> part("right", a, false)), "mid", new Fn(3, 3, (a, c) -> mid(a)), "find", new Fn(2, 3, (a, c) -> position("find", a)), "search", new Fn(2, 3, (a, c) -> position("search", a)), "pad", new Fn(2, 4, Level11::pad), "least", new Fn(1, 64, (a, c) -> pick("least", a, true)), "greatest", new Fn(1, 64, (a, c) -> pick("greatest", a, false)), "sum", new Fn(1, 2, Level11::sum), "avg", new Fn(1, 2, Level11::avg), "min", new Fn(1, 8, (a, c) -> pickOne("min", a, c)), "max", new Fn(1, 8, (a, c) -> pickOne("max", a, c)), "standardize", new Fn(3, 3, Level11::standardize), "regex_extract", regexAsValueError("regex_extract", 2, 3), "regex_replace", regexAsValueError("regex_replace", 3, 3), "matches", regexAsValueError("matches", 2, 2), "matches_case", regexAsValueError("matches_case", 2, 2)));

    /**
     * Level 1.1 (SPEC 5.1): an aggregate over a list refuses a first argument that is not a list ({@code RCH-2102}); level 1.0 recorded
     * an empty answer (0 for a sum). The aggregate itself is Core's, or this level's own ({@code sum}, {@code span}).
     */
    private static Map<String, Fn> strictLists(Map<String, Fn> own) {
        Map<String, Fn> out = new LinkedHashMap<>(own);
        for (String name : com.ash.drishtiplatform.rachana.agg.CoreAggregates.LIST_FIRST) {
            Fn f = own.get(name);
            int[] arity = f != null ? new int[] {f.min(), f.max()} : FunctionTable.core().arityOf(name);
            ElFunction inner = f != null ? f.fn() : null;
            out.put(name, new Fn(arity[0], arity[1], (a, c) -> {
                com.ash.drishtiplatform.rachana.agg.CoreAggregates.requireList(name, a);
                return (inner != null ? inner : FunctionTable.core().get(name)).apply(a, c);
            }));
        }
        return Ordered.copy(out);
    }

    /** A refused pattern met at evaluation is the function's value error {@code RCH-2102} at level 1.1 (decision N5), not {@code RCH-4010}. */
    private static Fn regexAsValueError(String name, int min, int max) {
        return new Fn(min, max, regexAsValueError(name, FunctionTable.core().get(name)));
    }

    /** The regular-expression functions, whose refusals this level words as value errors over the instance's own table (its own caps). */
    private static final java.util.Set<String> REGEX = Ordered.set("regex_extract", "regex_replace", "matches", "matches_case");

    private static ElFunction regexAsValueError(String name, ElFunction base) {
        return ((a, c) -> {
            try {
                return base.apply(a, c);
            } catch (com.ash.drishtiplatform.rachana.RachanaException e) {
                if (e.code() != com.ash.drishtiplatform.rachana.RachanaCode.REGEX_REFUSED) {
                    throw e;
                }
                String m = e.getMessage();
                String code = e.code().code();
                throw new ElException(com.ash.drishtiplatform.rachana.RachanaCode.EL_EVAL, name + ": " + (m.startsWith(code + " ") ? m.substring(code.length() + 1) : m));
            }
        });
    }

    /** {@code standardize} is a real-number function at level 1.1: it returns a number (SPEC 4.16 rule 5; decision N5). */
    private static Object standardize(List<Object> a, EvalContext c) {
        Object r = Values.simplify(FunctionTable.core().get("standardize").apply(a, c));
        return r instanceof Number n && !(r instanceof Double) ? (Object) com.ash.drishtiplatform.rachana.internal.NumberText.toDouble(n) : r;
    }

    /** The forms level 1.1 binds instead of 1.0's. */
    static ElForm form(String name) {
        return "sort".equals(name) ? ListFunctions::sortByCodePoint : null;
    }

    /** The names level 1.1 binds its own function for. */
    static java.util.Set<String> names() {
        return FUNCTIONS.keySet();
    }

    /** True when level 1.1 binds its own {@code name}. */
    static boolean has(String name) {
        return FUNCTIONS.containsKey(name);
    }

    /** The argument counts: Core's own where level 1.1 only changes how a function computes; {@code range}'s widened (PY4). */
    static int[] arity(String name) {
        Fn f = FUNCTIONS.get(name);
        int[] core = FunctionTable.core().arityOf(name);
        return core == null ? new int[] {f.min(), f.max()} : new int[] {Math.min(core[0], f.min()), Math.max(core[1], f.max())};
    }

    static ElFunction function(String name, FunctionTable table) {
        if (REGEX.contains(name) && table != null && table.get(name) != null) {
            return regexAsValueError(name, table.get(name));          // the instance's own function, so its own regular-expression caps hold
        }
        return FUNCTIONS.get(name).fn();
    }

    /**
     * The literal-argument check of level 1.1 (null when none): {@code range} is only Python's sequence (EL1-1), so a list or a text
     * written as its argument, the 1.0 aggregate's {@code range(list, field)}, is refused with {@code span} named.
     */
    static String check(String name, List<Expr> args) {
        if ("range".equals(name)) {
            for (Expr e : args) {
                if (e instanceof Expr.ListLit || e instanceof Expr.Lit l && l.value() instanceof String) {
                    return Ranges.NOT_AN_AGGREGATE;
                }
            }
        }
        return null;
    }

    /** {@code left(s, n)}, {@code right(s, n)} by code point. */
    private static Object part(String fn, List<Object> a, boolean fromLeft) {
        String s = Args.text(fn, a.get(0));
        Integer n = Args.whole(fn, a.get(1));
        if (s == null || n == null) {
            return null;
        }
        if (n < 0) {
            throw Args.error(fn, "the count " + n + " is negative");
        }
        int len = TextOrder.length(s);
        int k = Math.min(n, len);
        return fromLeft ? TextOrder.sub(s, 0, k) : TextOrder.sub(s, len - k, len);
    }

    /** {@code mid(s, start, n)} by code point. */
    private static Object mid(List<Object> a) {
        String s = Args.text("mid", a.get(0));
        Integer start = Args.whole("mid", a.get(1));
        Integer n = Args.whole("mid", a.get(2));
        if (s == null || start == null || n == null) {
            return null;
        }
        if (start < 1) {
            throw Args.error("mid", "the start " + start + " is before the first character (1)");
        }
        if (n < 0) {
            throw Args.error("mid", "the count " + n + " is negative");
        }
        return TextOrder.sub(s, start - 1, (int) Math.min((long) start - 1 + n, Integer.MAX_VALUE));
    }

    /** {@code find}, {@code search}: the 1.0 function over UTF-16 units, its start and answer moved to code points. */
    private static Object position(String fn, List<Object> a) {
        String s = Args.text(fn, a.get(1));
        Integer start = a.size() > 2 ? Args.whole(fn, a.get(2)) : Integer.valueOf(1);
        if (s == null || start == null || Values.isNull(a.get(0))) {
            return null;
        }
        int len = TextOrder.length(s);
        if (start < 1 || start > len + 1) {
            throw Args.error(fn, "the start " + start + " is not from 1 to the text's length + 1");
        }
        List<Object> units = new ArrayList<>(a);
        if (a.size() > 2) {
            units.set(2, (long) TextOrder.offset(s, start - 1) + 1);
        }
        Object r = Values.simplify(FunctionTable.core().get(fn).apply(units, null));
        if (!(r instanceof Long at) || at <= 0) {
            return r;
        }
        return (long) s.codePointCount(0, (int) (at - 1)) + 1;
    }

    /** {@code pad} widened by code point. */
    private static Object pad(List<Object> a, EvalContext c) {
        String s = Args.text("pad", a.get(0));
        Integer n = Args.whole("pad", a.get(1));
        if (s == null || n == null) {
            return FunctionTable.core().get("pad").apply(a, c);
        }
        List<Object> units = new ArrayList<>(a);
        int extra = s.length() - TextOrder.length(s);
        if (extra > 0 && n >= 0) {
            units.set(1, (long) n + extra);
        }
        return FunctionTable.core().get("pad").apply(units, c);
    }

    /** {@code least}, {@code greatest}: texts by code point; numbers as at level 1.0. */
    private static Object pick(String fn, List<Object> a, boolean least) {
        for (Object v : a) {
            Object s = Values.simplify(v);
            if (s instanceof Number || s instanceof String str && !Double.isNaN(Values.number(str))) {
                return FunctionTable.core().get(fn).apply(a, null);
            }
        }
        String best = null;
        for (Object v : a) {
            if (Args.empty(v)) {
                continue;
            }
            Object s = Values.simplify(v);
            if (!(s instanceof String str)) {
                throw Args.typeError(fn, s, "a number, a date or text");
            }
            if (best == null || (least ? TextOrder.compare(str, best) < 0 : TextOrder.compare(str, best) > 0)) {
                best = str;
            }
        }
        return best;
    }

    /** {@code sum(list)}: exact over integers and decimals (SPEC 4.16 rule 7); with a double among the elements, the 1.0 sum. */
    private static Object sum(List<Object> a, EvalContext c) {
        Object xs = exactElements(a);
        if (xs instanceof List<?> ns && !ns.isEmpty()) {
            return Exact.held(total(ns));
        }
        return Values.masked(xs) ? xs : FunctionTable.core().get("sum").apply(a, c);
    }

    /**
     * {@code avg(list)}: over integers and decimals the exact sum divided by the count as {@code /} divides (SPEC 4.16 rules 3 and 7;
     * decimal128, half to even, the digits PROTOCOL 3.1 gives a host's {@code avg}); with a double among the elements, the 1.0 mean.
     */
    private static Object avg(List<Object> a, EvalContext c) {
        Object xs = exactElements(a);
        if (xs instanceof List<?> ns && !ns.isEmpty()) {
            return Exact.divide(total(ns), java.math.BigDecimal.valueOf(ns.size()));
        }
        return Values.masked(xs) ? xs : FunctionTable.core().get("avg").apply(a, c);
    }

    /**
     * {@code min(list)}, {@code max(list)}: over integers and decimals the exact element chosen, a decimal (SPEC 4.16 rule 7; the value
     * PROTOCOL 3.1 gives a host's {@code min} and {@code max}, printed as a function's result by rule 8); several arguments, or a
     * double among the elements, as at level 1.0.
     */
    private static Object pickOne(String fn, List<Object> a, EvalContext c) {
        Object xs = a.size() == 1 ? exactElements(a) : null;
        if (xs instanceof List<?> ns && !ns.isEmpty()) {
            java.math.BigDecimal best = null;
            for (Object o : ns) {
                java.math.BigDecimal d = (java.math.BigDecimal) o;
                if (best == null || ("min".equals(fn) ? d.compareTo(best) < 0 : d.compareTo(best) > 0)) {
                    best = d;
                }
            }
            return Exact.held(best);
        }
        return Values.masked(xs) ? xs : FunctionTable.core().get(fn).apply(a, c);
    }

    private static java.math.BigDecimal total(List<?> ns) {
        java.math.BigDecimal total = java.math.BigDecimal.ZERO;
        for (Object o : ns) {
            total = total.add((java.math.BigDecimal) o);
        }
        return total;
    }

    /**
     * The elements of {@code f(list)} or {@code f(list, 'FIELD')} when every value present is an integer or a decimal: their exact
     * values (empties skipped), the mask when one is masked, null when the call is not of that shape or a value is anything else (the
     * 1.0 function answers it).
     */
    private static Object exactElements(List<Object> a) {
        Object v = Values.simplify(a.get(0));
        String field = a.size() > 1 && Values.simplify(a.get(1)) instanceof String f ? f : null;
        if (a.size() > 2 || a.size() > 1 && field == null && Values.simplify(a.get(1)) != null || !(v instanceof com.ash.drishtiplatform.rachana.api.Node list && list.isArray())) {
            return null;
        }
        List<java.math.BigDecimal> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            com.ash.drishtiplatform.rachana.api.Node at = field == null ? list.get(i) : list.get(i).get(field);
            if (Values.masked(at)) {
                return Values.mask();
            }
            Object e = Values.simplify(at);
            if (e == null) {
                continue;
            }
            if (!(e instanceof java.math.BigDecimal || e instanceof Long || e instanceof Integer)) {
                return null;
            }
            out.add(e instanceof java.math.BigDecimal d ? d : java.math.BigDecimal.valueOf(((Number) e).longValue()));
        }
        return out;
    }
}
