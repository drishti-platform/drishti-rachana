/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.analytic;

import com.ash.drishtiplatform.rachana.parse.PNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads a {@code filters:} list (the document's, a page's or a panel's; one word at all three levels): each entry is {@code {field, op,
 * values}}, or for {@code op: top} {@code {field, op, n, by, dir}} (SPEC 2.14.4). The operators are the model query's comparisons
 * ({@link Analytic#OPS}). An entry is kept in a fixed key order so the lowered query is the same on every run.
 */
final class Filters {

    static final String CODE = "RCH-2302";
    static final int MAX = 100;
    static final int MAX_VALUES = 1000;

    private Filters() {}

    /** The filters of {@code n} in the canonical form, or null when it has a problem (reported) or is absent. */
    static List<Map<String, Object>> read(PNode n, String what, Report report) {
        if (n == null || n.value() == null) {
            return null;
        }
        if (!n.isList()) {
            report.problem(CODE, what + " is a list of { field, op, values }", n);
            return null;
        }
        if (n.list().size() > MAX) {
            report.problem(CODE, what + " holds at most " + MAX + " filters; this one holds " + n.list().size(), n);
            return null;
        }
        List<Map<String, Object>> out = new ArrayList<>();
        boolean ok = true;
        for (PNode f : n.list()) {
            Map<String, Object> one = filter(f, what, report);
            if (one == null) {
                ok = false;
            } else {
                out.add(one);
            }
        }
        return ok ? out : null;
    }

    private static Map<String, Object> filter(PNode f, String what, Report report) {
        if (!f.isMap()) {
            report.problem(CODE, "a filter of " + what + " is { field, op, values }", f);
            return null;
        }
        Map<String, PNode> m = f.map();
        boolean ok = true;
        for (Map.Entry<String, PNode> e : m.entrySet()) {
            if (!List.of("field", "op", "values", "n", "by", "dir").contains(e.getKey())) {
                report.problem("RCH-2011", "unknown key '" + e.getKey() + "' in a filter; it takes field, op, values (and n, by, dir for top)", e.getValue());
                ok = false;
            }
        }
        PNode field = m.get("field");
        if (field == null || field.text() == null || field.text().isBlank() || field.text().length() > 200) {
            report.problem(CODE, "a filter names its field (table.column or a measure's name)", field == null ? f : field);
            return null;
        }
        PNode op = m.get("op");
        if (op == null || op.text() == null || !Analytic.OPS.contains(op.text())) {
            report.problem(CODE, "a filter's op is one of " + String.join(", ", Analytic.OPS) + (op == null || op.text() == null ? "" : ", not '" + op.text() + "'"),
                    op == null ? f : op);
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("field", field.text());
        out.put("op", op.text());
        if ("top".equals(op.text())) {
            return ok && top(m, f, out, report) ? out : null;
        }
        for (String k : List.of("n", "by", "dir")) {
            if (m.containsKey(k)) {
                report.problem(CODE, "'" + k + "' belongs to op: top", m.get(k));
                ok = false;
            }
        }
        PNode values = m.get("values");
        List<Object> list = new ArrayList<>();
        if (values != null && values.value() != null) {
            List<PNode> items = values.isList() ? values.list() : List.of(values);
            if (items.size() > MAX_VALUES) {
                report.problem(CODE, "a filter holds at most " + MAX_VALUES + " values", values);
                return null;
            }
            for (PNode v : items) {
                if (v.isMap() || v.isList()) {
                    report.problem(CODE, "a filter's values are numbers, text or true and false", v);
                    ok = false;
                } else {
                    list.add(v.value());
                }
            }
        }
        if (Analytic.NO_VALUE_OPS.contains(op.text()) && !list.isEmpty()) {
            report.problem(CODE, "op: " + op.text() + " takes no values", values);
            ok = false;
        } else if (!Analytic.NO_VALUE_OPS.contains(op.text()) && list.isEmpty()) {
            report.problem(CODE, "op: " + op.text() + " needs values", values == null ? f : values);
            ok = false;
        } else if ("between".equals(op.text()) && list.size() != 2) {
            report.problem(CODE, "op: between takes two values (from and to)", values == null ? f : values);
            ok = false;
        }
        out.put("values", list);
        return ok ? out : null;
    }

    private static boolean top(Map<String, PNode> m, PNode f, Map<String, Object> out, Report report) {
        boolean ok = true;
        PNode n = m.get("n");
        if (!(n != null && n.value() instanceof Long l && l >= 1 && l <= 1000)) {
            report.problem(CODE, "op: top needs n, a whole number from 1 to 1000", n == null ? f : n);
            ok = false;
        }
        PNode by = m.get("by");
        if (by == null || by.text() == null || by.text().isBlank()) {
            report.problem(CODE, "op: top needs by, the measure that ranks the values", by == null ? f : by);
            ok = false;
        }
        PNode dir = m.get("dir");
        if (dir != null && !(dir.text() != null && List.of("asc", "desc").contains(dir.text()))) {
            report.problem(CODE, "dir is asc or desc", dir);
            ok = false;
        }
        if (m.containsKey("values")) {
            report.problem(CODE, "op: top takes no values: it keeps the n values with the highest (or lowest) measure", m.get("values"));
            ok = false;
        }
        if (ok) {
            out.put("n", ((Long) n.value()).intValue());
            out.put("by", by.text());
            out.put("dir", dir == null ? "desc" : dir.text());
        }
        return ok;
    }
}
