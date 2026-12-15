/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.table;

import com.ash.drishtiplatform.rachana.el.ElCompiler;
import com.ash.drishtiplatform.rachana.el.ElException;
import com.ash.drishtiplatform.rachana.el.EvalContext;
import com.ash.drishtiplatform.rachana.el.Expr;
import com.ash.drishtiplatform.rachana.el.Values;
import com.ash.drishtiplatform.rachana.model.DataEntry;
import com.ash.drishtiplatform.rachana.model.Ordered;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Lowers the {@code steps:} of a table entry (language level 1.8, SPEC 2.16.6) to a plan of the frame contract of the math library (plan format v1,
 * canonical: keys sorted) and the host tables it reads. Rachana does no maths and has no frame engine: this class only writes the plan the host
 * runs; the host reads each source as the caller. The expressions are a small subset of Rachana-EL, each outside of it is {@code RCH-2074}.
 *
 * <p>Problems found while lowering (every one is reported, never the first only) go to the plan's {@code problems} list, each with {@code entry} and
 * {@code step}: {@code RCH-2070} an unknown table, {@code RCH-2071} a column the table (or an earlier step) lacks, {@code RCH-2074} an expression outside the
 * subset, {@code RCH-2029} an expression that does not compile. The columns that earlier steps make are tracked by name only; types are the host's check.
 */
public final class TableSteps {

    /** What lowering gives: the plan (nested sorted maps, written canonically by {@code Json.write}) and the source name to host table name map. */
    public record Lowered(Map<String, Object> plan, Map<String, String> sources) {
    }

    /** An expression outside the subset: the construct, in words. */
    private static final class Outside extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Outside(String what) {
            super(what, null, false, false);
        }
    }

    private static final Map<String, String> BINARY = Ordered.map("+", "add", "-", "sub", "*", "mul", "/", "div", "==", "eq", "!=", "ne", "<", "lt", "<=", "le",
            ">", "gt", ">=", "ge");
    private static final Map<String, String> CALLS = Ordered.map("abs", "abs", "sqrt", "sqrt", "ln", "ln", "exp", "exp");
    private static final Map<String, String> AGGS = Ordered.map("sum", "sum", "count", "count", "min", "min", "max", "max", "avg", "mean", "distinct", "n_unique",
            "median", "median", "percentile", "quantile");
    private static final Map<String, String> MOVING = Ordered.map("sum", "rolling_sum", "avg", "rolling_mean", "min", "rolling_min", "max", "rolling_max",
            "stddev", "rolling_std");

    private final DataEntry entry;
    private final Map<String, TableSchema> schemas;
    private final ElCompiler el;
    private final EvalContext ctx;
    private final List<Object> problems;
    private final Map<String, String> sources = new LinkedHashMap<>();
    private List<String> cols;
    private int step;
    private boolean failed;

    private TableSteps(DataEntry entry, Map<String, TableSchema> schemas, ElCompiler el, EvalContext ctx, List<Object> problems) {
        this.entry = entry;
        this.schemas = schemas;
        this.el = el;
        this.ctx = ctx;
        this.problems = problems;
    }

    /**
     * The plan of an entry that has steps.
     *
     * @param schemas the host's schemas by table name; null when the host has not said (the columns are then not checked)
     * @param problems where this entry's problems are added (the plan document's {@code problems})
     * @return the plan, or null when a problem was found
     */
    public static Lowered lower(DataEntry e, Map<String, TableSchema> schemas, ElCompiler el, EvalContext ctx, List<Object> problems) {
        return new TableSteps(e, schemas, el, ctx, problems).run();
    }

    private Lowered run() {
        sources.put(entry.name(), entry.table());
        TableSchema root = schemas == null ? null : schemas.get(entry.table());
        cols = root == null || root.columns().isEmpty() ? null : new ArrayList<>(root.names());
        Map<String, Object> cur = scan(entry.name());
        step = 0;
        if (entry.where() != null) {
            cur = filter(cur, entry.where());
        }
        for (Map<String, Object> s : entry.steps()) {
            step++;
            Map.Entry<String, Object> one = s.entrySet().iterator().next();
            cur = apply(one.getKey(), one.getValue(), cur);
        }
        return failed ? null : new Lowered(new TreeMap<>(Ordered.map("v", 1L, "root", cur)), sources);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> apply(String key, Object v, Map<String, Object> cur) {
        return switch (key) {
            case "where" -> filter(cur, (String) v);
            case "add" -> add(cur, (Map<String, Object>) v);
            case "columns" -> {
                List<String> names = (List<String>) v;
                need(names, "columns");
                List<Object> ex = new ArrayList<>();
                names.forEach(n -> ex.add(col(n)));
                cols = cols == null ? null : new ArrayList<>(names);
                yield node("select", List.of(cur), ex, Ordered.map());
            }
            case "group" -> group(cur, (Map<String, Object>) v);
            case "join" -> join(cur, (Map<String, Object>) v);
            case "latest" -> latest(cur, (Map<String, Object>) v);
            case "sort" -> sort(cur, (List<String>) v);
            case "limit" -> node("limit", List.of(cur), List.of(), Ordered.map("n", ((Number) v).longValue()));
            case "append" -> {
                List<Object> in = new ArrayList<>(List.of(cur));
                for (String t : (List<String>) v) {
                    in.add(scan(table(t)));
                }
                yield node("concat", in, List.of(), Ordered.map());
            }
            case "pivot" -> {
                Map<String, Object> p = (Map<String, Object>) v;
                List<String> rows = (List<String>) p.get("rows");
                List<String> need = new ArrayList<>(rows);
                need.add((String) p.get("columns"));
                need.add((String) p.get("values"));
                need(need, "pivot");
                cols = null;                                               // the columns of a pivot come from the data: later steps are checked by the host
                String agg = (String) p.get("agg");
                yield node("pivot", List.of(cur), List.of(), Ordered.map("index", rows, "on", p.get("columns"), "values", p.get("values"), "agg", agg.equals("avg") ? "mean" : agg));
            }
            default -> unpivot(cur, (Map<String, Object>) v);
        };
    }

    // ---- the steps -------------------------------------------------------------------------------------------------------

    private Map<String, Object> filter(Map<String, Object> cur, String text) {
        Map<String, Object> pred = expression(text);
        return pred == null ? cur : node("filter", List.of(cur), List.of(pred), Ordered.map());
    }

    private Map<String, Object> add(Map<String, Object> cur, Map<String, Object> v) {
        List<Object> ex = new ArrayList<>();
        List<String> made = new ArrayList<>();
        for (Map.Entry<String, Object> e : v.entrySet()) {
            Map<String, Object> x = e.getValue() instanceof String t ? expression(t) : window((Map<?, ?>) e.getValue());
            if (x != null) {
                ex.add(alias(x, e.getKey()));
            }
            made.add(e.getKey());
        }
        if (cols != null) {
            made.stream().filter(n -> !cols.contains(n)).forEach(cols::add);
        }
        return node("with_columns", List.of(cur), ex, Ordered.map());
    }

    private Map<String, Object> window(Map<?, ?> w) {
        String field = (String) w.get("field");
        need(List.of(field), "add");
        Map<String, Object> c = col(field);
        if (w.containsKey("moving")) {
            return expr(MOVING.get((String) w.get("moving")), List.of(c), Ordered.map("window", ((Number) w.get("window")).longValue()));
        }
        if (w.containsKey("running")) {
            return expr("cum_sum", List.of(c), Ordered.map());
        }
        return expr("shift", List.of(c), Ordered.map("n", ((Number) w.get("lag")).longValue()));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> group(Map<String, Object> cur, Map<String, Object> g) {
        List<String> by = (List<String>) g.get("by");
        List<String> need = new ArrayList<>(by);
        List<Object> ex = new ArrayList<>();
        List<String> made = new ArrayList<>(by);
        for (Object o : (List<Object>) g.get("values")) {
            Map<String, Object> v = (Map<String, Object>) o;
            String agg = (String) v.get("agg");
            Map<String, Object> input;
            if (v.get("field") == null) {
                input = expr("len", List.of(), Ordered.map());
            } else {
                need.add((String) v.get("field"));
                Map<String, Object> attrs = new TreeMap<>();
                if (agg.equals("percentile")) {
                    attrs.put("p", v.get("p"));
                    attrs.put("rule", "R7");
                }
                input = expr(AGGS.get(agg), List.of(col((String) v.get("field"))), attrs);
            }
            ex.add(alias(input, (String) v.get("name")));
            made.add((String) v.get("name"));
        }
        need(need, "group");
        cols = cols == null ? null : new ArrayList<>(made);
        return node("group_by", List.of(cur), ex, Ordered.map("keys", by));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> join(Map<String, Object> cur, Map<String, Object> j) {
        List<String> on = (List<String>) j.get("on");
        need(on, "join");
        String t = table((String) j.get("table"));
        Map<String, Object> out = node("join", List.of(cur, scan(t)), List.of(), Ordered.map("how", j.getOrDefault("how", "inner"), "on", on));
        right(t, on);
        return out;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> latest(Map<String, Object> cur, Map<String, Object> j) {
        List<String> by = (List<String>) j.get("by");
        List<String> need = new ArrayList<>(by);
        need.add((String) j.get("on"));
        need(need, "latest");
        String t = table((String) j.get("table"));
        Map<String, Object> attrs = new TreeMap<>(Ordered.map("on", j.get("on"), "by", by));
        if (j.get("tolerance") != null) {
            attrs.put("tolerance", j.get("tolerance"));
        }
        Map<String, Object> out = node("join_asof", List.of(cur, scan(t)), List.of(), attrs);
        right(t, need);
        return out;
    }

    private Map<String, Object> sort(Map<String, Object> cur, List<String> items) {
        List<String> by = new ArrayList<>();
        List<String> desc = new ArrayList<>();
        for (String i : items) {
            String[] w = i.split(" ");
            by.add(w[0]);
            if (w[1].equals("desc")) {
                desc.add(w[0]);
            }
        }
        need(by, "sort");
        return node("sort", List.of(cur), List.of(), Ordered.map("by", by, "descending", desc, "nulls_last", true));
    }

    private Map<String, Object> unpivot(Map<String, Object> cur, Map<String, Object> u) {
        @SuppressWarnings("unchecked")
        List<String> keep = (List<String>) u.get("keep");
        @SuppressWarnings("unchecked")
        List<String> on = (List<String>) u.get("columns");
        List<String> need = new ArrayList<>(keep);
        need.addAll(on);
        need(need, "unpivot");
        List<String> after = new ArrayList<>(keep);
        after.add((String) u.get("name"));
        after.add((String) u.get("value"));
        cols = cols == null ? null : after;
        return node("unpivot", List.of(cur), List.of(), Ordered.map("index", keep, "on", on, "variable", u.get("name"), "value", u.get("value")));
    }

    // ---- tables and columns ----------------------------------------------------------------------------------------------

    /** The host table a step names, noted as a source; an unknown table (when the host has said which it has) is {@code RCH-2070}. */
    private String table(String t) {
        if (schemas != null && schemas.get(t) == null) {
            problem("RCH-2070", "the host has no table '" + t + "' (data '" + entry.name() + "', step " + step + ")", null);
        }
        String old = sources.putIfAbsent(t, t);
        if (old != null && !old.equals(t)) {
            problem("RCH-2023", "the table '" + t + "' has the name of data '" + entry.name() + "', which reads another table; rename the entry (data '" + entry.name() + "', step " + step + ")", null);
        }
        return t;
    }

    /** The columns a right-hand table adds: all but the keys, a name already in use gets the suffix {@code _right}. */
    private void right(String t, List<String> keys) {
        TableSchema s = schemas == null ? null : schemas.get(t);
        if (cols == null || s == null || s.columns().isEmpty()) {
            cols = null;
            return;
        }
        for (String c : s.names()) {
            if (!keys.contains(c)) {
                cols.add(cols.contains(c) ? c + "_right" : c);
            }
        }
    }

    /** {@code RCH-2071} for each name the columns known here lack (checked from the schema where the host gives one). */
    private void need(List<String> names, String what) {
        if (cols == null) {
            return;
        }
        for (String n : names) {
            if (!cols.contains(n)) {
                problem("RCH-2071", "data '" + entry.name() + "', step " + step + " (" + what + "): no column '" + n + "' here; the columns are " + String.join(", ", cols), new ArrayList<>(cols));
            }
        }
    }

    // ---- expressions -----------------------------------------------------------------------------------------------------

    private Map<String, Object> expression(String text) {
        Expr x;
        try {
            x = el.compile(text);
        } catch (ElException ex) {
            problem("RCH-2029", "data '" + entry.name() + "', step " + step + ": the condition '" + text + "' does not compile: " + ex.getMessage(), null);
            return null;
        }
        List<String> reads = new ArrayList<>();
        try {
            Map<String, Object> out = expr(x, reads);
            need(reads, "expression");
            return out;
        } catch (Outside o) {
            problem("RCH-2074", "outside the table-steps subset: " + o.getMessage() + " (data '" + entry.name() + "', step " + step
                    + "); steps take field paths, literals, arithmetic, comparisons, logic, abs, sqrt, ln and exp", null);
            return null;
        }
    }

    private Map<String, Object> expr(Expr x, List<String> reads) {
        if (!FilterTree.readsRow(x)) {
            return lit(x.eval(ctx));
        }
        String c = FilterTree.column(x);
        if (c != null) {
            if (c.indexOf('.') >= 0) {
                throw new Outside("the nested field @." + c);
            }
            reads.add(c);
            return col(c);
        }
        return switch (x) {
            case Expr.Not n -> expr("not", List.of(expr(n.e(), reads)), Ordered.map());
            case Expr.Neg n -> expr("neg", List.of(expr(n.e(), reads)), Ordered.map());
            case Expr.Minus n -> expr("neg", List.of(expr(n.e(), reads)), Ordered.map());
            case Expr.And a -> expr("and", List.of(expr(a.l(), reads), expr(a.r(), reads)), Ordered.map());
            case Expr.Or o -> expr("or", List.of(expr(o.l(), reads), expr(o.r(), reads)), Ordered.map());
            case Expr.Binary b -> binary(b.op(), b.l(), b.r(), reads);
            case Expr.Op b -> binary(b.op(), b.l(), b.r(), reads);
            case Expr.Call c2 when CALLS.containsKey(c2.name()) && c2.args().size() == 1 && c2.named().isEmpty() ->
                    expr(CALLS.get(c2.name()), List.of(expr(c2.args().get(0), reads)), Ordered.map());
            case Expr.Call c2 -> throw new Outside("the call " + c2.name() + "(...)");
            case Expr.Power p -> throw new Outside("**");
            case Expr.Ternary t -> throw new Outside("a ? : choice");
            case Expr.Coalesce c2 -> throw new Outside("??");
            case Expr.In i -> throw new Outside("in");
            default -> throw new Outside(x.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT) + " (a path, a template or a whole row)");
        };
    }

    private Map<String, Object> binary(String op, Expr l, Expr r, List<String> reads) {
        if ((op.equals("==") || op.equals("!=")) && r instanceof Expr.Lit lit && lit.value() == null) {
            return expr(op.equals("==") ? "is_null" : "is_not_null", List.of(expr(l, reads)), Ordered.map());
        }
        String name = BINARY.get(op);
        if (name == null) {
            throw new Outside("the operator " + op);
        }
        return expr(name, List.of(expr(l, reads), expr(r, reads)), Ordered.map());
    }

    private Map<String, Object> lit(Object value) {
        Object v = Values.simplify(value);
        Map<String, Object> attrs = new TreeMap<>();
        if (v instanceof String s) {
            attrs.put("type", "string");
            attrs.put("value", s);
        } else if (v instanceof Boolean b) {
            attrs.put("type", "bool");
            attrs.put("value", b);
        } else if (v instanceof Long || v instanceof Integer || v instanceof BigInteger) {
            attrs.put("type", "int64");
            attrs.put("value", ((Number) v).longValue());
        } else if (v instanceof BigDecimal d) {
            if (d.stripTrailingZeros().scale() <= 0 && d.abs().compareTo(BigDecimal.valueOf(9007199254740991L)) <= 0) {
                attrs.put("type", "int64");
                attrs.put("value", d.longValueExact());
            } else {
                attrs.put("type", "float64");
                attrs.put("value", d);
            }
        } else if (v instanceof Double d) {
            attrs.put("type", "float64");
            attrs.put("value", d.isNaN() ? "NaN" : d.isInfinite() ? (d > 0 ? "Infinity" : "-Infinity") : (Object) d);
        } else if (v == null) {
            throw new Outside("a null literal outside x == null");
        } else {
            throw new Outside("a value of the kind " + v.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT) + " (frames take numbers, text and true or false)");
        }
        return expr("lit", List.of(), attrs);
    }

    // ---- nodes ----------------------------------------------------------------------------------------------------------

    private static Map<String, Object> scan(String source) {
        return node("scan", List.of(), List.of(), Ordered.map("source", source));
    }

    private static Map<String, Object> col(String name) {
        return expr("col", List.of(), Ordered.map("name", name));
    }

    private static Map<String, Object> alias(Map<String, Object> x, String name) {
        return expr("alias", List.of(x), Ordered.map("name", name));
    }

    private static Map<String, Object> expr(String op, List<?> args, Map<String, ?> attrs) {
        Map<String, Object> m = new TreeMap<>();
        m.put("op", op);
        m.put("args", new ArrayList<>(args));
        m.put("attrs", new TreeMap<>(attrs));
        return m;
    }

    private static Map<String, Object> node(String op, List<?> inputs, List<?> exprs, Map<String, ?> attrs) {
        Map<String, Object> m = new TreeMap<>();
        m.put("op", op);
        m.put("inputs", new ArrayList<>(inputs));
        m.put("exprs", new ArrayList<>(exprs));
        m.put("attrs", new TreeMap<>(attrs));
        return m;
    }

    private void problem(String code, String message, Object expected) {
        failed = true;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("message", message);
        if (expected != null) {
            m.put("expected", expected);
        }
        m.put("entry", entry.name());
        m.put("step", step);
        problems.add(m);
    }
}
