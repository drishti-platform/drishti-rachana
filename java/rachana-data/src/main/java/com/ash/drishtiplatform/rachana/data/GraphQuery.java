/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.data;

import com.ash.drishtiplatform.rachana.el.Values;
import com.ash.drishtiplatform.rachana.model.Ordered;
import com.ash.drishtiplatform.rachana.parse.Json;
import com.ash.drishtiplatform.rachana.table.TableSchema;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The query fields {@code sample}, {@code around} and {@code distinct} (PROTOCOL 6.5, 6.6): their checks and their answers over the rows
 * of the reader (already scoped and masked) after {@code filter}. {@link RowQuery} calls it; nothing else does.
 */
final class GraphQuery {

    private static final Set<String> OTHER_FIELDS_OF_DISTINCT = Ordered.set("filter", "asOf", "params", "distinct");
    private static final Set<String> NUMERIC = Ordered.set("integer", "decimal", "number");

    private GraphQuery() {}

    /** The checks of these three fields (shape first, then what the table can do), in the order of the protocol's errors. */
    @SuppressWarnings("unchecked")
    static void validate(TableSchema s, Map<String, Object> doc, int pageRows) {
        if (doc.get("distinct") != null) {
            Map<String, Object> d = object(doc.get("distinct"), "distinct");
            known(d, Ordered.set("col", "limit", "search", "counts"), "distinct");
            if (!(d.get("col") instanceof String col)) {
                throw invalid("distinct is { col, limit?, search?, counts? }");
            }
            integer(d.get("limit"), 1, 1000, "distinct.limit");
            if (d.get("search") != null && !(d.get("search") instanceof String)) {
                throw invalid("distinct.search is text");
            }
            if (d.get("counts") != null && !(d.get("counts") instanceof Boolean)) {
                throw invalid("distinct.counts is true or false");
            }
            for (String k : doc.keySet()) {
                if (!OTHER_FIELDS_OF_DISTINCT.contains(k)) {
                    throw invalid("with distinct only filter, asOf and params are allowed, not '" + k + "'");
                }
            }
            can(s, "distinct");
            if (RowQuery.column(s, col).masked()) {
                throw ProtocolError.of("rdp.forbidden", 403, "the column '" + col + "' is masked for this reader", "table", s.name(), "column", col);
            }
            return;
        }
        if (doc.get("sample") != null) {
            Map<String, Object> m = object(doc.get("sample"), "sample");
            known(m, Ordered.set("top", "by", "keep"), "sample");
            if (!(m.get("by") instanceof String by) || m.get("top") == null) {
                throw invalid("sample is { top, by, keep? }");
            }
            integer(m.get("top"), 1, pageRows, "sample.top");
            for (String k : List.of("cursor", "offset", "group", "sort", "limit")) {
                if (doc.get(k) != null) {
                    throw invalid("'" + k + "' cannot be used with sample");
                }
            }
            can(s, "sample");
            TableSchema.Column c = RowQuery.column(s, by);
            if (c.masked()) {
                throw ProtocolError.of("rdp.forbidden", 403, "the column '" + by + "' is masked for this reader", "table", s.name(), "column", by);
            }
            if (!NUMERIC.contains(c.type())) {
                throw invalid("sample.by names a number column, not '" + by + "'");
            }
            if (m.get("keep") != null) {
                com.ash.drishtiplatform.rachana.table.FilterTree.check(m.get("keep"), s, RowQuery.FILTER_DEPTH);
            }
        }
        if (doc.get("around") != null) {
            Map<String, Object> m = object(doc.get("around"), "around");
            known(m, Ordered.set("node", "hops", "dir"), "around");
            if (!(m.get("node") instanceof String || m.get("node") instanceof Number)) {
                throw invalid("around is { node, hops?, dir? }");
            }
            integer(m.get("hops"), 1, 3, "around.hops");
            if (m.get("dir") != null && !Ordered.set("both", "out", "in").contains(m.get("dir"))) {
                throw invalid("around.dir is both, out or in");
            }
            can(s, "around");
            ends(s);
        }
    }

    /** The answer of {@code distinct} over the rows that matched the filter. */
    @SuppressWarnings("unchecked")
    static Map<String, Object> distinct(TableSchema s, List<Map<String, Object>> rows, Map<String, Object> doc, Map<String, Object> out) {
        Map<String, Object> d = (Map<String, Object>) doc.get("distinct");
        String col = (String) d.get("col");
        String type = s.column(col).type();
        int limit = d.get("limit") instanceof Number n ? n.intValue() : 100;
        String search = d.get("search") instanceof String t ? t.toLowerCase(java.util.Locale.ROOT) : null;
        boolean counts = Boolean.TRUE.equals(d.get("counts"));
        Map<String, Object> firstSeen = new LinkedHashMap<>();
        Map<String, Long> number = new LinkedHashMap<>();
        for (Map<String, Object> r : rows) {
            Object raw = r.get(col);
            Object v = TableSchema.decode(type, raw);
            boolean none = v == null || Values.masked(v);
            if (search != null && (none || !text(raw).toLowerCase(java.util.Locale.ROOT).contains(search))) {
                continue;
            }
            String k = none ? "\u0000null" : Json.write(raw);
            firstSeen.putIfAbsent(k, none ? null : raw);
            number.merge(k, 1L, Long::sum);
        }
        List<String> keys = new ArrayList<>(firstSeen.keySet());
        Comparator<String> byValue = (a, b) -> {
            Object x = firstSeen.get(a), y = firstSeen.get(b);
            if (x == null || y == null) {
                return x == null && y == null ? 0 : (x == null ? 1 : -1);                 // null last
            }
            return RowQuery.compare(TableSchema.decode(type, x), TableSchema.decode(type, y));
        };
        keys.sort(byValue);
        boolean more = keys.size() > limit;
        List<Object> values = new ArrayList<>();
        for (String k : keys.subList(0, Math.min(limit, keys.size()))) {
            List<Object> v = new ArrayList<>();
            v.add(firstSeen.get(k));
            if (counts) {
                v.add(number.get(k));
            }
            values.add(v);
        }
        out.put("columns", counts ? List.of(col, "count") : List.of(col));
        out.put("values", values);
        if (more) {
            out.put("more", true);
        }
        return out;
    }

    /** The rows of the edges within {@code hops} of the node ({@code around}), in their given order. */
    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> around(TableSchema s, List<Map<String, Object>> edges, Map<String, Object> around) {
        String[] ends = ends(s);
        String node = text(around.get("node"));
        int hops = around.get("hops") instanceof Number n ? n.intValue() : 1;
        String dir = around.get("dir") instanceof String d ? d : "both";
        Set<String> reached = new LinkedHashSet<>(List.of(node)), frontier = new LinkedHashSet<>(List.of(node));
        Set<Integer> taken = new LinkedHashSet<>();
        for (int h = 0; h < hops && !frontier.isEmpty(); h++) {
            Set<String> next = new LinkedHashSet<>();
            for (int i = 0; i < edges.size(); i++) {
                String from = text(edges.get(i).get(ends[0])), to = text(edges.get(i).get(ends[1]));
                boolean out = !"in".equals(dir) && frontier.contains(from), in = !"out".equals(dir) && frontier.contains(to);
                if (out || in) {
                    taken.add(i);
                    if (out && reached.add(to)) {
                        next.add(to);
                    }
                    if (in && reached.add(from)) {
                        next.add(from);
                    }
                }
            }
            frontier = next;
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (int i : taken) {
            result.add(edges.get(i));
        }
        return result;
    }

    /** The rows of {@code sample}: every kept edge, then the heaviest of the rest; {@code hidden} counts the others. */
    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> sample(TableSchema s, List<Map<String, Object>> all, Map<String, Object> sample, int pageRows,
            Predicate<Map<String, Object>> keep) {
        int top = ((Number) sample.get("top")).intValue();
        String by = (String) sample.get("by");
        String type = s.column(by).type();
        Comparator<Map<String, Object>> heavy = (a, b) -> {
            Object x = TableSchema.decode(type, a.get(by)), y = TableSchema.decode(type, b.get(by));
            boolean xn = x == null || Values.masked(x), yn = y == null || Values.masked(y);
            if (xn || yn) {
                return xn && yn ? 0 : (xn ? 1 : -1);
            }
            return RowQuery.compare(y, x);                                                // descending
        };
        Comparator<Map<String, Object>> order = heavy.thenComparing(RowQuery.order(s, List.of()));
        List<Map<String, Object>> kept = new ArrayList<>(), rest = new ArrayList<>();
        for (Map<String, Object> r : all) {
            (keep != null && keep.test(r) ? kept : rest).add(r);
        }
        kept.sort(order);
        rest.sort(order);
        List<Map<String, Object>> out = new ArrayList<>(kept.subList(0, Math.min(kept.size(), pageRows)));
        out.addAll(rest.subList(0, Math.min(rest.size(), Math.max(0, Math.min(top, pageRows - out.size())))));
        return out;
    }

    /** The edge columns: the schema's {@code graph.source} and {@code graph.target}, else {@code source} and {@code target}. */
    private static String[] ends(TableSchema s) {
        String src = "source", dst = "target";
        if (s.doc().get("graph") instanceof Map<?, ?> g) {
            src = g.get("source") instanceof String x ? x : src;
            dst = g.get("target") instanceof String x ? x : dst;
        }
        if (s.column(src) == null || s.column(dst) == null) {
            throw ProtocolError.of("rdp.query.unsupported", 422, s.name() + " has no edge columns '" + src + "' and '" + dst + "'", "table", s.name(),
                    "operation", "around");
        }
        return new String[] {src, dst};
    }

    private static String text(Object v) {
        if (v == null) {
            return "";
        }
        return v instanceof String t ? t : v instanceof Double d && d == Math.rint(d) && !Double.isInfinite(d) ? String.valueOf(d.longValue()) : String.valueOf(v);
    }

    private static void can(TableSchema s, String op) {
        if (!s.can(op)) {
            throw ProtocolError.of("rdp.query.unsupported", 422, s.name() + " cannot " + op, "table", s.name(), "operation", op);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> object(Object o, String what) {
        if (!(o instanceof Map<?, ?>)) {
            throw invalid(what + " is an object");
        }
        return (Map<String, Object>) o;
    }

    private static void known(Map<String, Object> m, Set<String> fields, String what) {
        for (String k : m.keySet()) {
            if (!fields.contains(k)) {
                throw invalid("unknown field '" + k + "' in " + what);
            }
        }
    }

    private static void integer(Object v, int min, int max, String what) {
        if (v == null) {
            return;
        }
        if (!(v instanceof Number n) || n.doubleValue() != Math.rint(n.doubleValue()) || n.longValue() < min || n.longValue() > max) {
            throw invalid(what + " is a whole number from " + min + " to " + max);
        }
    }

    private static ProtocolError invalid(String message) {
        return ProtocolError.of("rdp.query.invalid", 422, message);
    }
}
