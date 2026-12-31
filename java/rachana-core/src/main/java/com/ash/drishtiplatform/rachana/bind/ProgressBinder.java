/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

import com.ash.drishtiplatform.rachana.api.Node;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.view.PanelData;
import com.ash.drishtiplatform.rachana.view.ViewModel;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A {@code progress} panel's view (contract 1.13, SPEC 2.21.2): the job entry's runs as a dataset of the entry's name (marked
 * {@code Dataset.job} by the view builder) and {@code ProgressData}. Its lists are read when a run ends, over the run as {@code @}: the
 * words of {@code notify} and {@code copy}, a {@code set}'s {@code to} and a {@code when} stay as written for the painter to evaluate then.
 */
final class ProgressBinder {

    private ProgressBinder() {}

    @SuppressWarnings("unchecked")
    static PanelData bind(Binder binder, Panel p, BindContext c) {
        String rows = p.option("rows").orElse("");
        String name = rows.trim().startsWith("$.") ? rows.trim().substring(2) : rows.trim();
        if (!c.datasets().containsKey(name)) {
            Node all = binder.eval(rows, c.eval()) instanceof Node n ? n : Node.missing();
            List<Map<String, Object>> runs = new ArrayList<>();
            if (all.isArray()) {
                for (int i = 0; i < all.size(); i++) {
                    if (all.get(i).unwrap() instanceof Map<?, ?> m) {
                        runs.add((Map<String, Object>) m);
                    }
                }
            }
            c.datasets().put(name, new ViewModel.Dataset(List.of("id"), List.of(), null, runs, 0, null, null, null, null, null, null));
        }
        List<String> steps = p.options().get("steps") instanceof List<?> l ? l.stream().map(String::valueOf).toList() : null;
        Map<String, Object> on = new LinkedHashMap<>();
        if (p.options().get(com.ash.drishtiplatform.rachana.model.Effects.KEY) instanceof Map<?, ?> lists) {
            lists.forEach((trigger, list) -> {
                List<Map<String, Object>> out = new ArrayList<>();
                if (list instanceof List<?> effects) {
                    for (Object o : effects) {
                        out.addAll(effect(binder, (Map<String, Object>) o, c));
                    }
                }
                on.put(String.valueOf(trigger), out);
            });
        }
        return new PanelData.ProgressData(name, steps, Boolean.TRUE.equals(p.options().get("cancel")), on);
    }

    /** One effect of a list for the view: as any effect's, its run-dependent parts as written. */
    private static List<Map<String, Object>> effect(Binder binder, Map<String, Object> e, BindContext c) {
        Map<String, Object> plain = new LinkedHashMap<>(e);
        Object when = plain.remove("when");
        List<Map<String, Object>> bound = binder.effects(List.of(plain), c.eval());
        if (bound.isEmpty()) {
            return bound;
        }
        Map<String, Object> v = new LinkedHashMap<>(bound.get(0));
        String word = String.valueOf(v.get("do"));
        if (("notify".equals(word) || "copy".equals(word)) && e.get("text") != null) {
            v.put("text", String.valueOf(e.get("text")));
        }
        if ("set".equals(word) && e.get("to") instanceof String to) {
            v.remove("value");
            v.put("to", to);
        }
        if (when != null) {
            v.put("when", String.valueOf(when));
        }
        return List.of(v);
    }
}
