/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

import com.ash.drishtiplatform.rachana.api.Node;
import com.ash.drishtiplatform.rachana.el.EvalContext;
import com.ash.drishtiplatform.rachana.el.Values;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.parse.FlowReader;
import com.ash.drishtiplatform.rachana.view.PanelData;
import com.ash.drishtiplatform.rachana.view.ViewModel;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A {@code flow} panel bound (level 1.10, SPEC 2.18.5): the form panel's data with the host's draft over it, the status the host gives
 * ({@code draft} when it gives none), which steps are shown, the current step and each step's panels and effect lists. Inside the flow
 * {@code flow.values.<field>}, {@code flow.step}, {@code flow.status} and {@code flow.key} read the draft.
 */
final class FlowBinder {

    private FlowBinder() {}

    /** The status a flow is in when the host gives none. */
    static final String DRAFT = "draft";

    @SuppressWarnings("unchecked")
    static PanelData bind(Binder binder, Panel p, BindContext c) {
        PanelData.FormPanel form = (PanelData.FormPanel) binder.form(p, c);
        if (!(p.options().get(FlowReader.OPTION) instanceof FlowReader.Flow flow)) {
            return form;
        }
        Map<String, Object> given = c.flows().getOrDefault(p.id(), Map.of());
        Map<String, Object> values = new LinkedHashMap<>(form.values());
        if (given.get("values") instanceof Map<?, ?> draft) {
            draft.forEach((k, v) -> {
                if (values.containsKey(String.valueOf(k))) {                // a value of a field of the flow; any other is dropped
                    values.put(String.valueOf(k), v);
                }
            });
        }
        p.form().ifPresent(f -> f.fields().forEach(x -> {
            if ("password".equals(x.type())) {
                values.put(x.id(), null);                                  // a secret is never written into a view
            }
        }));
        String status = given.get("status") instanceof String st && !st.isBlank() ? st : DRAFT;
        String key = null;
        if (flow.key() != null) {
            Object k = soft(binder, flow.key(), c.eval());
            key = k == null ? null : Values.text(k);
        }
        Map<String, Object> reading = new LinkedHashMap<>();
        reading.put("values", values);
        reading.put("status", status);
        reading.put("key", key);
        List<String> ids = new ArrayList<>(flow.steps().keySet());
        Map<String, Boolean> shown = new LinkedHashMap<>();
        EvalContext before = withFlow(c.eval(), reading);
        for (String id : ids) {
            FlowReader.Step s = flow.steps().get(id);
            shown.put(id, s.when() == null || Values.truthy(soft(binder, s.when(), before)));
        }
        String step = given.get("step") instanceof String gs && shown.getOrDefault(gs, false) ? gs
                : ids.stream().filter(shown::get).findFirst().orElse(ids.isEmpty() ? null : ids.get(0));
        reading.put("step", step);
        EvalContext eval = withFlow(c.eval(), reading);
        BindContext inside = c.withEval(eval);
        Map<String, String> labels = new LinkedHashMap<>();
        if (flow.form().get("steps") instanceof List<?> l) {
            for (Object x : l) {
                if (x instanceof Map<?, ?> m && m.get("id") != null) {
                    labels.put(String.valueOf(m.get("id")), m.get("label") == null ? String.valueOf(m.get("id")) : binder.rendered(String.valueOf(m.get("label")), eval));
                }
            }
        }
        List<PanelData.FlowStep> steps = new ArrayList<>();
        for (String id : ids) {
            FlowReader.Step s = flow.steps().get(id);
            List<ViewModel.PanelView> panels = new ArrayList<>();
            for (Panel sp : s.panels()) {
                panels.add(binder.bind(sp, inside));
            }
            steps.add(new PanelData.FlowStep(id, labels.getOrDefault(id, id), shown.get(id), panels,
                    s.next() == null ? null : binder.effects(s.next(), eval), s.back() == null ? null : binder.effects(s.back(), eval)));
        }
        boolean readonly = flow.readonlyWhen().contains(status);
        return new PanelData.FlowPanel(values, form.submitLabel(), form.cancelLabel(), form.on(), flow.action(), key, status, step, readonly,
                "discard".equals(flow.cancel()) ? "discard" : null, steps);
    }

    /** {@code eval} over a document that also holds {@code flow} (the draft as the flow's expressions read it). */
    private static EvalContext withFlow(EvalContext eval, Map<String, Object> reading) {
        return withEntry(eval, "flow", reading);
    }

    /** {@code eval} over a document that also holds {@code name} (a flow's draft, an application's event). */
    @SuppressWarnings("unchecked")
    static EvalContext withEntry(EvalContext eval, String name, Object reading) {
        Map<String, Object> root = new LinkedHashMap<>();
        Object plain = eval.root() == null ? null : eval.root().unwrap();
        if (plain instanceof Map<?, ?> m) {
            ((Map<String, Object>) m).forEach(root::put);
        }
        root.put(name, reading);
        return eval.withRoot(Node.of(root));
    }

    /** An expression's value, plain; null when it cannot be read. */
    private static Object soft(Binder binder, String x, EvalContext eval) {
        try {
            Object v = Values.simplify(binder.el().compile(x).eval(eval));
            return v instanceof Node n ? (n.isMissing() ? null : n.unwrap()) : v;
        } catch (RuntimeException ex) {
            com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(ex);   // the budget is never swallowed (SPEC 4.12 B5)
            return null;
        }
    }
}
