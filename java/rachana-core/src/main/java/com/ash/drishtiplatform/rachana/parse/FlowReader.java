/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.model.AppKeys;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.PanelKind;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * A {@code flow} panel's {@code flow:} (SPEC 2.18.5, language level 1.10): the form's grammar in steps. The 1.10 words are checked here
 * ({@code RCH-2149}, {@code RCH-2150}, {@code RCH-2022}); the form itself (fields, steps as {@code {id, label}}, rules, hints) by the form's
 * grammar ({@code RCH-2058}). Kept as {@link Flow}: the written form, each step's panels and its {@code next} and {@code back} lists.
 */
public final class FlowReader {

    private FlowReader() {}

    /** The compile result's option of a flow panel: {@link Flow}. */
    public static final String OPTION = "$flow";

    /**
     * A flow read: the form as written ({@code form}, plain), each step's panels and effect lists by step id, and the flow's own words.
     *
     * @param form the written {@code flow:} without the step words of 1.10, read by the form's grammar
     * @param steps per step id: its {@code when}, panels, {@code next}, {@code back}
     */
    public record Flow(Map<String, Object> form, Map<String, Step> steps, String action, String key, List<String> readonlyWhen, String cancel) {}

    /** One step's words of 1.10. */
    public record Step(String when, List<Panel> panels, List<Map<String, Object>> next, List<Map<String, Object>> back) {}

    /** The {@code flow:} of panel {@code m} read, or null when it has a problem (reported). */
    static Flow read(AppPage page, PNode panel, PNode flow, Function<PNode, Panel> panels, EffectsReader effects) {
        int before = page.problems.size();
        if (flow == null || !flow.isMap()) {
            page.problem("RCH-2022", "a flow panel needs flow: { steps, fields } (the form's grammar, in steps)", flow == null ? panel : flow);
            return null;
        }
        Map<String, PNode> m = flow.map();
        if (m.get("steps") == null || m.get("fields") == null) {
            page.problem("RCH-2022", "a flow names its steps and its fields: flow: { steps: [ ... ], fields: [ ... ] }", flow);
            return null;
        }
        for (String k : List.of("edit", "new", "new-label")) {
            if (m.containsKey(k)) {
                page.problem("RCH-2058", "'flow." + k + "' opens a table's form; a flow is a panel of its own, in steps", m.get(k));
                return null;
            }
        }
        PNode steps = m.get("steps");
        if (!steps.isList() || steps.list().size() < AppKeys.MIN_STEPS || steps.list().size() > AppKeys.MAX_STEPS) {
            page.problem("RCH-2149", "a flow has " + AppKeys.MIN_STEPS + " to " + AppKeys.MAX_STEPS + " steps" + (steps.isList() && steps.list().size() == 1
                    ? " (a form of one step is a form panel)" : ""), steps);
            return null;
        }
        Set<String> named = new LinkedHashSet<>();
        String first = null;
        for (PNode s : steps.list()) {
            if (s.isMap() && s.map().get("id") != null && first == null) {
                first = s.map().get("id").text();
            }
        }
        if (m.get("fields").isList()) {
            for (PNode f : m.get("fields").list()) {
                if (f.isMap()) {
                    named.add(f.map().get("step") == null ? first : String.valueOf(f.map().get("step").value()));
                }
            }
        }
        Map<String, Step> read = new LinkedHashMap<>();
        List<Object> plainSteps = new ArrayList<>();
        List<Object> stepRules = new ArrayList<>();
        boolean outer = page.inFlow;
        page.inFlow = true;
        try {
            for (int i = 0; i < steps.list().size(); i++) {
                PNode s = steps.list().get(i);
                if (!s.isMap()) {
                    page.problem("RCH-2149", "a step is { id, label, when?, panels?, rules?, next?, back? }", s);
                    continue;
                }
                for (Map.Entry<String, PNode> e : s.map().entrySet()) {
                    if (!AppKeys.FLOW_STEP_KEYS.contains(e.getKey())) {
                        page.problem("RCH-2149", "a step of a flow takes " + String.join(", ", AppKeys.FLOW_STEP_KEYS) + ", not '" + e.getKey() + "'"
                                + ("fields".equals(e.getKey()) ? " (a flow's fields are the form's one flat list, each naming its step)" : ""), e.getValue());
                    }
                }
                String id = s.map().get("id") == null ? null : s.map().get("id").text();
                if (id != null && !named.contains(id) && s.map().get("panels") == null) {
                    page.problem("RCH-2149", "the step '" + id + "' asks nothing: no field names it and it has no panels", s);
                }
                if (i == steps.list().size() - 1 && s.map().get("next") != null) {
                    page.problem("RCH-2149", "the last step has no next: its forward button is the send (submitLabel)", s.map().get("next"));
                }
                List<Panel> ps = new ArrayList<>();
                PNode sp = s.map().get("panels");
                if (sp != null) {
                    if (!sp.isList()) {
                        page.problem("RCH-2149", "a step's panels are a list of panels", sp);
                    } else {
                        for (PNode p : sp.list()) {
                            String kind = p.isMap() && p.map().get("kind") != null ? p.map().get("kind").text() : null;
                            if ("progress".equals(kind) && page.at113) {           // level 1.13 (SPEC 2.21.2): it reads a page's entry
                                page.problem(com.ash.drishtiplatform.rachana.model.AppKeys113.JOB, "a progress panel reads a job: entry of the page: it is not shown in a flow's step", p);
                                continue;
                            }
                            if ("flow".equals(kind) || "form".equals(kind) || "live".equals(kind)) {
                                page.problem("RCH-2149", "a step shows panels of the screen's data: a '" + kind + "' panel is not one (a flow is one form)", p);
                                continue;
                            }
                            Panel built = panels.apply(p);
                            if (built != null) {
                                ps.add(built);
                            }
                        }
                    }
                }
                List<Map<String, Object>> next = list(page, effects, s.map().get("next"), "next");
                List<Map<String, Object>> back = list(page, effects, s.map().get("back"), "back");
                String when = s.map().get(AppKeys.WHEN) == null ? null : EffectsReader.expression(s.map().get(AppKeys.WHEN));
                if (id != null) {
                    read.put(id, new Step(when, List.copyOf(ps), next, back));
                }
                Map<String, Object> plain = new LinkedHashMap<>();
                plain.put("id", id);
                if (s.map().get("label") != null) {
                    plain.put("label", s.map().get("label").plain());
                }
                plainSteps.add(plain);
                if (s.map().get("rules") != null && s.map().get("rules").plain() instanceof List<?> rl) {
                    stepRules.addAll(rl);
                }
            }
        } finally {
            page.inFlow = outer;
        }
        List<String> readonly = AppKeys.READONLY_DEFAULT;
        PNode ro = m.get("readonly-when");
        if (ro != null) {
            if (!ro.isList()) {
                page.problem("RCH-2149", "readonly-when lists status words (" + String.join(", ", AppKeys.STATUSES) + ")", ro);
            } else {
                List<String> words = new ArrayList<>();
                for (PNode w : ro.list()) {
                    if (!w.isScalar() || !AppKeys.STATUSES.contains(w.text())) {
                        page.problem("RCH-2149", "readonly-when lists status words (" + String.join(", ", AppKeys.STATUSES) + "), not '" + w.value() + "'", w);
                    } else {
                        words.add(w.text());
                    }
                }
                readonly = words;
            }
        }
        String cancel = null;
        PNode c = m.get("cancel");
        if (c != null) {
            if (!c.isScalar() || !AppKeys.CANCEL.contains(c.text())) {
                page.problem("RCH-2149", "cancel is keep (the draft stays) or discard (the host throws it away), not '" + c.value() + "'", c);
            } else {
                cancel = c.text();
            }
        }
        String key = m.get("key") == null ? null : EffectsReader.expression(m.get("key"));
        String action = m.get(AppKeys.ACTION) == null ? null : m.get(AppKeys.ACTION).text();
        if (page.at113 && page.member()) {
            Secrets113.action(page, m, steps);                            // level 1.13 (SPEC 2.21.3): the password feeds the secret input, on the last step
        }
        if (page.problems.size() > before) {
            return null;
        }
        Map<String, Object> form = new LinkedHashMap<>();
        for (Map.Entry<String, PNode> e : m.entrySet()) {
            if (!List.of("steps", "action", "key", "readonly-when", "cancel").contains(e.getKey())) {
                form.put(e.getKey(), e.getValue().plain());               // the form's own keys (an unknown one: the form's grammar says so)
            }
        }
        form.put("steps", plainSteps);
        if (!stepRules.isEmpty()) {
            List<Object> all = new ArrayList<>(form.get("rules") instanceof List<?> l ? l : List.of());
            all.addAll(stepRules);
            form.put("rules", all);
        }
        return new Flow(form, read, action, key, readonly, cancel);
    }

    private static List<Map<String, Object>> list(AppPage page, EffectsReader effects, PNode n, String what) {
        if (n == null) {
            return null;
        }
        if (!n.isList()) {
            page.problem("RCH-2012", "a step's " + what + " is a list of effects, run in order", n);
            return null;
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (PNode x : n.list()) {
            Object one = effects.effect(x, false, true);
            if (one instanceof Map<?, ?>) {
                @SuppressWarnings("unchecked")
                Map<String, Object> e = (Map<String, Object>) one;
                out.add(e);
            }
        }
        return out;
    }

    /** Whether {@code kind} is a flow (the panel {@link PanelKind#FLOW}). */
    static boolean is(PanelKind kind) {
        return kind == PanelKind.FLOW;
    }
}
