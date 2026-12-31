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

/**
 * A {@code progress} panel's list when a run ends (level 1.13, SPEC 2.21.2), as a painter runs it: over the run as {@code @} and the
 * screen's state, a {@code when} decides, {@code notify}'s and {@code copy}'s words are rendered and a {@code set}'s {@code to} is
 * evaluated; the other effects are handed over as they are.
 */
final class ProgressFire {

    private ProgressFire() {}

    private static final ElCompiler EL = new ElCompiler(64);

    static List<Map<String, Object>> run(Object list, Map<String, Object> state, Map<String, Object> run) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (!(list instanceof List<?> l)) {
            return out;
        }
        for (Object o : l) {
            if (!(o instanceof Map<?, ?> m)) {
                continue;
            }
            Map<String, Object> e = new LinkedHashMap<>();
            m.forEach((k, v) -> e.put(String.valueOf(k), v));
            EvalContext ctx = EvalContext.of(Node.of(Map.of()), null).withState(state).withRow(Node.of(run == null ? Map.of() : run), 0);
            if (e.remove("when") instanceof String w && !Values.truthy(EL.compile(w).eval(ctx))) {
                continue;
            }
            String word = String.valueOf(e.get("do"));
            if (("notify".equals(word) || "copy".equals(word)) && e.get("text") instanceof String t) {
                e.put("text", Values.text(EL.template(t).render(ctx)));
            }
            if ("set".equals(word) && e.remove("to") instanceof String to) {
                Object v = Values.simplify(EL.compile(to).eval(ctx));
                v = v instanceof Node n ? (n.isMissing() ? null : n.unwrap()) : v;
                e.put("value", v);
                state.put(String.valueOf(e.get("state")), v);
            } else if ("toggle".equals(word)) {
                boolean v = !Boolean.TRUE.equals(state.get(String.valueOf(e.get("state"))));
                e.put("value", v);
                state.put(String.valueOf(e.get("state")), v);
            } else if ("clear".equals(word)) {
                e.put("value", null);
                state.put(String.valueOf(e.get("state")), null);
            }
            out.add(e);
        }
        return out;
    }
}
