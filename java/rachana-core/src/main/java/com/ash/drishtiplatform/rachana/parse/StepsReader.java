/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.SutraProblem;
import com.ash.drishtiplatform.rachana.model.Ordered;
import com.ash.drishtiplatform.rachana.model.SourceLocation;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Reads the {@code steps:} of a table entry (language level 1.8, SPEC 2.16.6): an ordered list of 1 to {@value #MAX} steps, each a mapping with
 * exactly one key. Every shape problem of one entry is reported (never the first only): {@code RCH-2029} for a wrong shape, an unknown step key
 * (with the nearest known name as a hint) or a bad value; {@code RCH-2023} for a {@code where} as the first step and a {@code limit} as the last
 * (they are the entry's own {@code where} and {@code limit}). The columns, tables and expressions are checked when the plan is made
 * ({@link com.ash.drishtiplatform.rachana.table.TableSteps}).
 */
final class StepsReader {

    /** The most steps one entry takes. */
    static final int MAX = 32;
    /** The step keys, in the order the spec lists them. */
    static final List<String> KEYS = List.of("where", "add", "columns", "group", "join", "latest", "sort", "limit", "append", "pivot", "unpivot");
    private static final Pattern FIELD = Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,63}");
    private static final Pattern TABLE = Pattern.compile("[A-Za-z0-9_-]+(\\.[A-Za-z0-9_-]+)*");
    private static final Set<String> AGGS = Ordered.set("sum", "count", "min", "max", "avg", "distinct", "median", "percentile");
    private static final Set<String> MOVING = Ordered.set("sum", "avg", "min", "max", "stddev");
    private static final Set<String> PIVOT_AGGS = Ordered.set("sum", "avg", "min", "max", "first", "last", "count");

    private final String file;
    private final List<SutraProblem> problems;
    private final String entry;

    StepsReader(String file, List<SutraProblem> problems, String entry) {
        this.file = file;
        this.problems = problems;
        this.entry = entry;
    }

    /** The steps as plain values; null when any problem was found. */
    List<Map<String, Object>> read(PNode n) {
        int before = problems.size();
        if (!n.isList()) {
            problem("RCH-2029", "steps of data '" + entry + "' must be a list of 1 to " + MAX + " steps, each a mapping with one key (" + String.join(", ", KEYS) + ")", n);
            return null;
        }
        List<PNode> items = n.list();
        if (items.isEmpty() || items.size() > MAX) {
            problem("RCH-2029", "steps of data '" + entry + "' holds " + items.size() + " steps; it takes 1 to " + MAX, n);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            PNode s = items.get(i);
            Map<String, Object> one = step(i + 1, items.size(), s);
            if (one != null) {
                out.add(one);
            }
        }
        return problems.size() > before ? null : out;
    }

    private Map<String, Object> step(int at, int total, PNode s) {
        String where = "step " + at + " of data '" + entry + "'";
        if (!s.isMap() || s.map().size() != 1) {
            problem("RCH-2029", where + " must be a mapping with exactly one key (" + String.join(", ", KEYS) + ")", s);
            return null;
        }
        String key = s.map().keySet().iterator().next();
        PNode v = s.map().get(key);
        if (!KEYS.contains(key)) {
            String near = nearest(key);
            problem("RCH-2029", where + ": unknown step '" + key + "'" + (near == null ? "" : " (did you mean '" + near + "'?)") + ". The steps are " + String.join(", ", KEYS), s);
            return null;
        }
        if (key.equals("where") && at == 1) {
            problem("RCH-2023", where + ": a where as the first step is the entry's own where; write it as the entry's where", s);
            return null;
        }
        if (key.equals("limit") && at == total) {
            problem("RCH-2023", where + ": a limit as the last step is the entry's own limit; write it as the entry's limit", s);
            return null;
        }
        int before = problems.size();
        Object value = switch (key) {
            case "where" -> text(v, where + " (where)");
            case "add" -> add(v, where);
            case "columns" -> names(v, where + " (columns)", true);
            case "group" -> group(v, where);
            case "join" -> join(v, where, "join", true);
            case "latest" -> latest(v, where);
            case "sort" -> sort(v, where);
            case "limit" -> v.value() instanceof Long x && x > 0 && x <= Integer.MAX_VALUE ? (Object) x : bad(v, where + " (limit) must be a whole number above 0");
            case "append" -> append(v, where);
            case "pivot" -> pivot(v, where);
            default -> unpivot(v, where);
        };
        if (problems.size() > before || value == null) {
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(key, value);
        return out;
    }

    private Object add(PNode v, String where) {
        if (!v.isMap() || v.map().isEmpty()) {
            return bad(v, where + " (add) must be a mapping of new column name to an expression or a window value, { name: \"@.a * 2\" }");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        v.map().forEach((name, x) -> {
            if (!FIELD.matcher(name).matches()) {
                problem("RCH-2029", where + " (add): '" + name + "' is not a column name (letters, digits and _)", x);
            } else if (x.value() instanceof String t && !t.isBlank()) {
                out.put(name, t);
            } else if (x.isMap()) {
                Map<String, Object> w = window(x, where + " (add " + name + ")");
                if (w != null) {
                    out.put(name, w);
                }
            } else {
                problem("RCH-2029", where + " (add): '" + name + "' is an expression over @ (text) or a window value { moving | running | lag }", x);
            }
        });
        return out;
    }

    /** {@code { moving: sum|avg|min|max|stddev, field, window }}, {@code { running: sum, field }} or {@code { lag: n, field }}. */
    private Map<String, Object> window(PNode x, String where) {
        Map<String, PNode> m = x.map();
        List<String> kinds = List.of("moving", "running", "lag").stream().filter(m::containsKey).toList();
        if (kinds.size() != 1) {
            problem("RCH-2029", where + " must be one of { moving: avg, field: f, window: n }, { running: sum, field: f } or { lag: n, field: f }", x);
            return null;
        }
        String kind = kinds.get(0);
        Set<String> allowed = kind.equals("moving") ? Ordered.set("moving", "field", "window") : Ordered.set(kind, "field");
        for (String k : m.keySet()) {
            if (!allowed.contains(k)) {
                problem("RCH-2029", where + ": '" + k + "' is not a key of a " + kind + " value (" + String.join(", ", allowed) + ")", m.get(k));
                return null;
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(kind, m.get(kind).plain());
        String field = field(m.get("field"), where, "field");
        if (field == null) {
            return null;
        }
        out.put("field", field);
        switch (kind) {
            case "moving" -> {
                if (!(m.get("moving").value() instanceof String f) || !MOVING.contains(f)) {
                    problem("RCH-2029", where + ": moving is one of " + String.join(", ", MOVING), m.get("moving"));
                    return null;
                }
                if (!(m.get("window") != null && m.get("window").value() instanceof Long w && w >= 1 && w <= 100_000)) {
                    problem("RCH-2029", where + ": window is a number of rows from 1 to 100000", m.get("window") == null ? x : m.get("window"));
                    return null;
                }
                out.put("window", m.get("window").value());
            }
            case "running" -> {
                if (!"sum".equals(m.get("running").value())) {
                    problem("RCH-2029", where + ": running is sum", m.get("running"));
                    return null;
                }
            }
            default -> {
                if (!(m.get("lag").value() instanceof Long n && n >= 1 && n <= 100_000)) {
                    problem("RCH-2029", where + ": lag is a number of rows from 1 to 100000", m.get("lag"));
                    return null;
                }
            }
        }
        return out;
    }

    private Object group(PNode v, String where) {
        if (!v.isMap() || !Ordered.set("by", "values").containsAll(v.map().keySet()) || !v.map().containsKey("values")) {
            return bad(v, where + " (group) must be { by: [fields], values: [ { name, agg, field?, p? } ] }");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        if (v.map().containsKey("by")) {
            List<String> by = names(v.map().get("by"), where + " (group by)", false);
            if (by == null) {
                return null;
            }
            out.put("by", by);
        } else {
            out.put("by", List.of());
        }
        PNode vals = v.map().get("values");
        if (!vals.isList() || vals.list().isEmpty() || vals.list().size() > 64) {
            return bad(vals, where + " (group values) must be a list of 1 to 64 { name, agg, field?, p? }");
        }
        List<Object> list = new ArrayList<>();
        for (PNode one : vals.list()) {
            Map<String, Object> m = value(one, where);
            if (m != null) {
                list.add(m);
            }
        }
        out.put("values", list);
        return out;
    }

    private Map<String, Object> value(PNode one, String where) {
        if (!one.isMap() || !Ordered.set("name", "agg", "field", "p").containsAll(one.map().keySet())) {
            problem("RCH-2029", where + " (group values): each value is { name, agg, field?, p? }", one);
            return null;
        }
        Map<String, PNode> m = one.map();
        String name = field(m.get("name"), where, "name");
        String agg = m.get("agg") != null && m.get("agg").value() instanceof String a && AGGS.contains(a) ? (String) m.get("agg").value() : null;
        if (agg == null) {
            problem("RCH-2029", where + " (group values): agg is one of " + String.join(", ", AGGS), m.get("agg") == null ? one : m.get("agg"));
        }
        String field = null;
        if (m.containsKey("field")) {
            field = field(m.get("field"), where, "field");
        } else if (agg != null && !agg.equals("count")) {
            problem("RCH-2029", where + " (group values): '" + name + "' (" + agg + ") needs a field; only count may go without", one);
        }
        java.math.BigDecimal p = null;
        if ("percentile".equals(agg)) {
            Object pv = m.get("p") == null ? null : m.get("p").value();
            java.math.BigDecimal d = number(pv);
            if (d == null || d.signum() <= 0 || d.compareTo(java.math.BigDecimal.ONE) >= 0) {
                problem("RCH-2029", where + " (group values): a percentile needs p between 0 and 1 (not 0, not 1), such as 0.99", m.get("p") == null ? one : m.get("p"));
            } else {
                p = d;
            }
        } else if (m.containsKey("p")) {
            problem("RCH-2029", where + " (group values): p belongs to a percentile", m.get("p"));
        }
        if (name == null || agg == null || (field == null && m.containsKey("field")) || ("percentile".equals(agg) && p == null)) {
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("name", name);
        out.put("agg", agg);
        if (field != null) {
            out.put("field", field);
        }
        if (p != null) {
            out.put("p", p);
        }
        return out;
    }

    private Object join(PNode v, String where, String key, boolean hasHow) {
        Set<String> allowed = hasHow ? Ordered.set("table", "on", "how") : Ordered.set("table", "on");
        if (!v.isMap() || !allowed.containsAll(v.map().keySet()) || !v.map().containsKey("table") || !v.map().containsKey("on")) {
            return bad(v, where + " (" + key + ") must be { table: <host table>, on: [fields]" + (hasHow ? ", how: inner | left" : "") + " }");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        String table = table(v.map().get("table"), where + " (" + key + ")");
        List<String> on = names(v.map().get("on"), where + " (" + key + " on)", true);
        if (table == null || on == null) {
            return null;
        }
        out.put("table", table);
        out.put("on", on);
        if (hasHow && v.map().containsKey("how")) {
            Object how = v.map().get("how").value();
            if (!"inner".equals(how) && !"left".equals(how)) {
                return bad(v.map().get("how"), where + " (join how) is inner or left");
            }
            out.put("how", how);
        }
        return out;
    }

    private Object latest(PNode v, String where) {
        if (!v.isMap() || !Ordered.set("table", "on", "by", "tolerance").containsAll(v.map().keySet()) || !v.map().containsKey("table") || !v.map().containsKey("on")) {
            return bad(v, where + " (latest) must be { table: <host table>, on: <field>, by: [fields]?, tolerance: n? }");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        String table = table(v.map().get("table"), where + " (latest)");
        String on = field(v.map().get("on"), where, "on");
        List<String> by = v.map().containsKey("by") ? names(v.map().get("by"), where + " (latest by)", false) : List.of();
        if (table == null || on == null || by == null) {
            return null;
        }
        out.put("table", table);
        out.put("on", on);
        out.put("by", by);
        if (v.map().containsKey("tolerance")) {
            Object t = v.map().get("tolerance").value();
            java.math.BigDecimal d = number(t);
            if (d == null || d.signum() < 0) {
                return bad(v.map().get("tolerance"), where + " (latest tolerance) is a number of at least 0");
            }
            out.put("tolerance", d);
        }
        return out;
    }

    private Object sort(PNode v, String where) {
        if (!v.isList() || v.list().isEmpty() || v.list().size() > 16) {
            return bad(v, where + " (sort) must be a list of 1 to 16 items, each a field or \"field desc\"");
        }
        List<String> out = new ArrayList<>();
        for (PNode x : v.list()) {
            String t = x.value() instanceof String s ? s.trim() : null;
            String[] w = t == null ? new String[0] : t.split("\\s+");
            if (w.length < 1 || w.length > 2 || !FIELD.matcher(w[0]).matches() || (w.length == 2 && !w[1].equals("asc") && !w[1].equals("desc"))) {
                problem("RCH-2029", where + " (sort): an item is a field, or a field then asc or desc, such as \"pnl desc\"", x);
            } else {
                out.add(w[0] + (w.length == 2 ? " " + w[1] : " asc"));
            }
        }
        return out;
    }

    private Object append(PNode v, String where) {
        if (!v.isList() || v.list().isEmpty() || v.list().size() > 8) {
            return bad(v, where + " (append) must be a list of 1 to 8 host tables");
        }
        List<String> out = new ArrayList<>();
        for (PNode x : v.list()) {
            String t = table(x, where + " (append)");
            if (t != null) {
                out.add(t);
            }
        }
        return out;
    }

    private Object pivot(PNode v, String where) {
        if (!v.isMap() || !Ordered.set("rows", "columns", "values", "agg").equals(new java.util.LinkedHashSet<>(v.map().keySet()))) {
            return bad(v, where + " (pivot) must be { rows: [fields], columns: <field>, values: <field>, agg: " + String.join(" | ", PIVOT_AGGS) + " }");
        }
        List<String> rows = names(v.map().get("rows"), where + " (pivot rows)", true);
        String columns = field(v.map().get("columns"), where, "columns");
        String values = field(v.map().get("values"), where, "values");
        Object agg = v.map().get("agg").value();
        if (!(agg instanceof String a) || !PIVOT_AGGS.contains(a)) {
            return bad(v.map().get("agg"), where + " (pivot agg) is one of " + String.join(", ", PIVOT_AGGS));
        }
        if (rows == null || columns == null || values == null) {
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("rows", rows);
        out.put("columns", columns);
        out.put("values", values);
        out.put("agg", agg);
        return out;
    }

    private Object unpivot(PNode v, String where) {
        if (!v.isMap() || !Ordered.set("keep", "columns", "name", "value").equals(new java.util.LinkedHashSet<>(v.map().keySet()))) {
            return bad(v, where + " (unpivot) must be { keep: [fields], columns: [fields], name: <variable column>, value: <value column> }");
        }
        List<String> keep = v.map().get("keep").isList() && v.map().get("keep").list().isEmpty() ? List.of() : names(v.map().get("keep"), where + " (unpivot keep)", true);
        List<String> columns = names(v.map().get("columns"), where + " (unpivot columns)", true);
        String name = field(v.map().get("name"), where, "name");
        String value = field(v.map().get("value"), where, "value");
        if (keep == null || columns == null || name == null || value == null) {
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("keep", keep);
        out.put("columns", columns);
        out.put("name", name);
        out.put("value", value);
        return out;
    }

    // ---- small pieces ----------------------------------------------------------------------------------------------------

    private Object text(PNode v, String what) {
        if (v.value() instanceof String s && !s.isBlank()) {
            return s;
        }
        return bad(v, what + " must be an expression over @ (text), such as \"@.pnl > 0\"");
    }

    private List<String> names(PNode v, String what, boolean nonEmpty) {
        if (!v.isList() || (nonEmpty && v.list().isEmpty()) || v.list().size() > 64) {
            problem("RCH-2029", what + " must be a list of 1 to 64 field names", v);
            return null;
        }
        List<String> out = new ArrayList<>();
        for (PNode x : v.list()) {
            if (x.value() instanceof String s && FIELD.matcher(s).matches()) {
                out.add(s);
            } else {
                problem("RCH-2029", what + ": '" + x.text() + "' is not a field name (letters, digits and _)", x);
                return null;
            }
        }
        return out;
    }

    private String field(PNode v, String where, String what) {
        if (v != null && v.value() instanceof String s && FIELD.matcher(s).matches()) {
            return s;
        }
        problem("RCH-2029", where + ": " + what + " must be a field name (letters, digits and _)", v);
        return null;
    }

    private String table(PNode v, String where) {
        if (v != null && v.value() instanceof String s && s.length() <= 128 && TABLE.matcher(s).matches()) {
            return s;
        }
        problem("RCH-2029", where + ": table must be a host table name (letters, digits, _ and -, dots between parts, at most 128)", v);
        return null;
    }

    /** A number as a decimal, or null: the exact text the author wrote, no binary rounding. */
    private static java.math.BigDecimal number(Object v) {
        return v instanceof Long || v instanceof Integer || v instanceof Double || v instanceof java.math.BigDecimal ? new java.math.BigDecimal(v.toString()) : null;
    }

    private Object bad(PNode at, String message) {
        problem("RCH-2029", message, at);
        return null;
    }

    /** Names other tools use for a step of ours. */
    private static final Map<String, String> SAID = Ordered.map("filter", "where", "fliter", "where", "mutate", "add", "with", "add", "select", "columns", "groupby", "group", "group_by", "group", "order", "sort", "orderby", "sort", "order_by", "sort", "top", "limit", "head", "limit", "union", "append", "concat", "append", "stack", "append", "nearest", "latest", "asof", "latest", "melt", "unpivot");

    private static String nearest(String key) {
        if (SAID.containsKey(key)) {
            return SAID.get(key);
        }
        String best = null;
        int bestDistance = 3;
        for (String k : KEYS) {
            int d = distance(key, k);
            if (d < bestDistance) {
                bestDistance = d;
                best = k;
            }
        }
        return best;
    }

    private static int distance(String a, String b) {
        int[] prev = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            int[] cur = new int[b.length() + 1];
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            }
            prev = cur;
        }
        return prev[b.length()];
    }

    private void problem(String code, String message, PNode at) {
        problems.add(new SutraProblem(code, message, new SourceLocation(file, at == null ? 0 : at.line(), at == null ? 0 : at.column())));
    }
}
