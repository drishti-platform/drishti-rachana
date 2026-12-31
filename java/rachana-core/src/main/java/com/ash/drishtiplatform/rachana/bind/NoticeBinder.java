/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

import com.ash.drishtiplatform.rachana.el.ElCompiler;
import com.ash.drishtiplatform.rachana.el.EvalContext;
import com.ash.drishtiplatform.rachana.el.Values;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A page's {@code on: notice} in the view (contract 1.13, SPEC 2.21.5): {@code [{kind, do}]}. A bind for one notice (the host binds
 * again with it) keeps only the entries of that notice's kind whose {@code when} holds, their effects evaluated with the notice as
 * {@code event}; any other bind lists every entry, so the painter knows the kinds the page hears.
 */
final class NoticeBinder {

    private NoticeBinder() {}

    /** {@code notice} the notice of this bind ({@code {name, kind, payload}}), or null. */
    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> bind(Binder binder, ElCompiler el, List<Map<String, Object>> entries, EvalContext eval, Map<String, Object> notice) {
        Object payload = notice == null ? null : notice.get("payload");
        EvalContext ctx = FlowBinder.withEntry(eval, "event", payload == null ? Map.of() : payload);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> entry : entries) {
            if (notice != null) {
                if (!String.valueOf(entry.get("kind")).equals(String.valueOf(notice.get("kind")))) {
                    continue;
                }
                if (entry.get("when") instanceof String w) {
                    boolean holds;
                    try {
                        holds = Values.truthy(el.compile(w).eval(ctx));
                    } catch (RuntimeException ex) {
                        com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(ex);
                        holds = false;
                    }
                    if (!holds) {
                        continue;
                    }
                }
            }
            Map<String, Object> v = new LinkedHashMap<>();
            v.put("kind", entry.get("kind"));
            v.put("do", binder.effects((List<Map<String, Object>>) entry.get("do"), ctx));
            out.add(v);
        }
        return out;
    }
}
