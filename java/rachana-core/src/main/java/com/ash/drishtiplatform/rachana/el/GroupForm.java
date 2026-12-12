/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.el;

import com.ash.drishtiplatform.rachana.api.Node;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code group(list, key, [aggregate], [by])}: grouping inside one document (FUNCTION_CATALOGUE.md section 4). Rachana reads the
 * expressions (the key and the aggregate's inputs, with {@code @} each element); the pivot engine groups and aggregates, through
 * its {@link FunctionProvider.Grouping} (spec/1/SPEC.md part 3); where the engine is not on the class path the call is refused
 * with the reason. Two ways to write it, one implementation:
 *
 * <ul>
 *   <li>{@code group($.LEGS, @.CURRENCY, sum(@.NOTIONAL))}: the key an expression over {@code @}, the aggregate any of the engine's
 *       over expressions of {@code @} ({@code avg(@.PRICE)}, {@code percentile(@.NOTIONAL, 0.95)}, {@code wavg(@.PRICE,
 *       @.QUANTITY)}, {@code count(@)}); a masked value makes its group's value masked, a masked key the whole result.</li>
 *   <li>{@code group($.TRADES, 'PRODUCT_TYPE', 'NOTIONAL', 'year')}: the key and the value as field paths in quotes (the form every
 *       shipped Sutra had): the value the sum of the field over the group (number-like text read as a number), the count of the
 *       elements when no value field is given; a group with a masked value has no value. {@code by} cuts an ISO date key to its
 *       {@code month} (2026-10) or {@code year} (2026) first, in either way of writing.</li>
 * </ul>
 *
 * One row {@code {label, value, count}} per distinct key, in key order ({@code count} the group's elements); elements without a
 * key are left out; at most {@value ListFunctions#MAX_GROUPS} groups; empty for anything but a list.
 */
final class GroupForm {

    private GroupForm() {}

    static Object group(Aggregates agg, List<Expr> args, EvalContext c) {
        Object v = args.get(0).eval(c);
        if (Values.masked(v)) {
            return Values.mask();
        }
        if (!(Values.simplify(v) instanceof Node arr && arr.isArray())) {
            return null;
        }
        String by = "";
        if (args.size() > 3) {
            Object b = args.get(3).eval(c);
            if (Values.masked(b)) {
                return Values.mask();
            }
            by = Values.text(b);
        }
        Expr.Call call = args.size() > 2 && args.get(2) instanceof Expr.Call k && aggregate(agg, k.name()) ? k : null;
        String field = null;
        if (call == null && args.size() > 2) {
            Object f = args.get(2).eval(c);
            if (Values.masked(f)) {
                return Values.mask();
            }
            field = Values.isNull(f) || Values.text(f).isBlank() ? null : Values.text(f);
        }
        Expr keyExpr = args.get(1);
        String keyPath = keyExpr instanceof Expr.Lit lit ? Values.text(lit.value()) : null;

        List<String> keys = new ArrayList<>(arr.size());
        List<List<Object>> columns = new ArrayList<>();
        List<Object> options = new ArrayList<>();
        List<Expr> perElement = new ArrayList<>();
        if (call != null) {
            for (Expr a : call.args()) {
                if (a instanceof Expr.Lit lit && !perElement.isEmpty()) {
                    options.add(lit.value());                      // percentile(@.X, 0.95): the 0.95
                } else {
                    perElement.add(a);
                }
            }
            perElement.forEach(e -> columns.add(new ArrayList<>(arr.size())));
        } else if (field != null) {
            columns.add(new ArrayList<>(arr.size()));
        }
        Map<String, Reference> refs = new LinkedHashMap<>();             // SPEC R-LINK: a key that is a reference keeps it on its group's label
        for (int i = 0; i < arr.size(); i++) {
            Node e = arr.get(i);
            Charged.tick(c);                                          // an element of an iterating form: 1 (SPEC 4.12 B1)
            if (keyPath != null) {
                Charged.tick(c);                                      // the key path is read without evaluating: its one written node is still charged (B0)
            }
            String k;
            Object kv;
            if (keyPath != null) {
                kv = e.at(keyPath);
                k = ((Node) kv).asText();
            } else {
                kv = Closure.each(keyExpr, c, e, i);
                if (Values.masked(kv)) {
                    return Values.mask();                            // a grouping by a hidden value would tell it
                }
                k = Values.isNull(kv) ? null : Values.text(kv);
            }
            if (k != null && !k.isBlank()) {
                k = "month".equals(by) && k.length() >= 7 ? k.substring(0, 7) : "year".equals(by) && k.length() >= 4 ? k.substring(0, 4) : k;
            }
            if (!"month".equals(by) && !"year".equals(by) && kv instanceof Reference r && k != null) {
                refs.putIfAbsent(k, r);
            }
            keys.add(k);
            if (call != null) {
                EvalContext row = c.withRow(e, i);
                for (int p = 0; p < perElement.size(); p++) {
                    columns.get(p).add(perElement.get(p).eval(row));
                }
            } else if (field != null) {
                columns.get(0).add(e.at(field));
            }
        }
        String aggregate = call != null ? call.name() : field != null ? "sum" : "count";
        List<FunctionProvider.Group> groups = agg.grouping().group(keys, columns, aggregate, options, ListFunctions.MAX_GROUPS);
        List<Node> out = new ArrayList<>(groups.size());
        for (FunctionProvider.Group g : groups) {
            Map<String, Object> row = new LinkedHashMap<>();
            Reference r = refs.get(g.key());
            row.put("label", r == null ? g.key() : Reference.of(g.key(), r.refKind(), r.refId()));
            Object value = g.value();
            row.put("value", call == null && Values.masked(value) ? null : value);   // the quoted form: a masked group has no value
            row.put("count", g.count());
            out.add(Node.of(row));
        }
        return Node.list(List.copyOf(out));
    }

    /** True for an aggregate's name, as the third argument of the expression form. */
    private static boolean aggregate(Aggregates agg, String name) {
        return agg.provided(name) || Aggregates.SHARED.contains(name) || Aggregates.EXPECTED.contains(name);
    }
}
