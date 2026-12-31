/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.control;

import com.ash.drishtiplatform.rachana.api.Node;
import com.ash.drishtiplatform.rachana.el.ElCompiler;
import com.ash.drishtiplatform.rachana.el.EvalContext;
import com.ash.drishtiplatform.rachana.el.Values;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Selected rows sent as records (level 1.13, SPEC 2.21.6 (b)), as a painter sends them: a {@code host} effect's {@code with} value
 * {@code {each, record, max?}} becomes one record per selected row of panel {@code each}, in the order of the selection, each field of
 * {@code record} evaluated over the row as {@code @}. More rows selected than {@code max} is a refusal ({@link Fire#FORM_REFUSED}) and
 * nothing runs.
 */
final class EachFire {

    private EachFire() {}

    private static final ElCompiler EL = new ElCompiler(64);
    private static final int CEILING = com.ash.drishtiplatform.rachana.model.AppKeys113.RECORDS_CEILING;

    /** What filling did: the effects, or the refusal's words (then no effect runs). */
    record Filled(List<Map<String, Object>> effects, String refusal) {}

    /**
     * {@code effects} with every {@code each:} value filled; {@code selection} the panel's selected keys as the painter reports them,
     * {@code rowsOf} a panel's rows by key (null: none known).
     */
    static Filled fill(List<Map<String, Object>> effects, String panel, Object selection, Function<String, Map<String, Map<String, Object>>> rowsOf) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> e : effects) {
            if (!"host".equals(e.get("do")) || !(e.get("with") instanceof Map<?, ?> with) || with.values().stream().noneMatch(EachFire::isEach)) {
                out.add(e);
                continue;
            }
            Map<String, Object> w = new LinkedHashMap<>();
            for (Map.Entry<?, ?> f : with.entrySet()) {
                if (!(f.getValue() instanceof Map<?, ?> each) || !isEach(each)) {
                    w.put(String.valueOf(f.getKey()), f.getValue());
                    continue;
                }
                String named = String.valueOf(each.get("each"));
                List<?> keys = selection instanceof Map<?, ?> byPanel ? (byPanel.get(named) instanceof List<?> l ? l : List.of())   // the selection of each panel
                        : selection instanceof List<?> l && named.equals(panel) ? l : List.of();                                    // one list: the firing panel's
                int cap = each.get("max") instanceof Number max ? Math.min(max.intValue(), CEILING) : CEILING;
                if (keys.size() > cap) {
                    return new Filled(List.of(), "at most " + cap + " rows are sent as " + f.getKey() + "; " + keys.size() + " are selected");
                }
                Map<String, Map<String, Object>> rows = rowsOf == null ? null : rowsOf.apply(named);
                List<Map<String, Object>> records = new ArrayList<>();
                for (Object k : keys) {
                    Map<String, Object> row = rows == null ? null : rows.get(String.valueOf(k));
                    if (row == null) {                                      // never a record of nulls: nothing is sent
                        return new Filled(List.of(), rows == null ? "the rows of panel '" + named + "' are not known here: nothing is sent"
                                : "the selected key '" + k + "' names no row of panel '" + named + "': nothing is sent");
                    }
                    EvalContext ctx = EvalContext.of(Node.of(Map.of()), null).withRow(Node.of(row == null ? Map.of() : row), 0);
                    Map<String, Object> rec = new LinkedHashMap<>();
                    ((Map<?, ?>) each.get("record")).forEach((name, x) -> {
                        Object v = Values.simplify(EL.compile(String.valueOf(x)).eval(ctx));
                        rec.put(String.valueOf(name), v instanceof Node n ? (n.isMissing() ? null : n.unwrap()) : v);
                    });
                    records.add(rec);
                }
                w.put(String.valueOf(f.getKey()), records);
            }
            Map<String, Object> copy = new LinkedHashMap<>(e);
            copy.put("with", w);
            out.add(copy);
        }
        return new Filled(out, null);
    }

    private static boolean isEach(Object v) {
        return v instanceof Map<?, ?> m && m.get("each") instanceof String && m.get("record") instanceof Map<?, ?>;
    }
}
