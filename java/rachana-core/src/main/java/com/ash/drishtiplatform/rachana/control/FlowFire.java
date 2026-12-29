/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.control;

import com.ash.drishtiplatform.rachana.model.Form;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A flow panel's triggers fired as a painter fires them (level 1.10, SPEC 2.18.5; conformance kind {@code fire}): {@code next} checks the
 * current step's fields (each failing check {@link Fire#FORM_REFUSED}, and nothing runs), runs the step's {@code next} list and moves to the
 * next shown step; {@code back} runs the step's {@code back} list and moves to the shown step before; {@code submit} checks every shown step
 * and the flow's rules, then runs the flow's {@code on.submit}; {@code cancel} runs {@code on.cancel}. The step moved to is
 * {@link Result#step()}: the painter sends it with the draft at the next bind.
 */
public final class FlowFire {

    private FlowFire() {}

    /** The triggers of a flow panel. */
    public static final List<String> TRIGGERS = List.of("next", "back", "submit", "cancel");

    /** What a flow's trigger did: as {@link Fire.Result}, and the step the flow is at after it (null: unchanged). */
    public record Result(Fire.Result fired, String step) {}

    @SuppressWarnings("unchecked")
    static Result fire(Map<String, Object> p, Form form, String trigger, Map<String, Object> values, Map<String, Object> state, LocalDate today) {
        Map<String, Object> data = p.get("data") instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
        List<Map<String, Object>> steps = new ArrayList<>();
        if (data.get("steps") instanceof List<?> l) {
            l.forEach(x -> steps.add(x instanceof Map<?, ?> sm ? (Map<String, Object>) sm : Map.of()));
        }
        String at = String.valueOf(data.get("step"));
        int i = 0;
        while (i < steps.size() && !at.equals(String.valueOf(steps.get(i).get("id")))) {
            i++;
        }
        Map<String, Object> event = values == null ? Map.of() : values;
        Map<String, Object> on = data.get("on") instanceof Map<?, ?> om ? (Map<String, Object>) om : Map.of();
        switch (trigger) {
            case "next" -> {
                Set<String> asked = fields(form, steps, Set.of(at));
                List<Map<String, Object>> problems = problems(form, event, asked, true, today);
                if (!problems.isEmpty()) {
                    return new Result(new Fire.Result(state, List.of(), problems), null);
                }
                List<Map<String, Object>> effects = i < steps.size() ? Fire.run(steps.get(i).get("next"), state, event) : List.of();
                return new Result(new Fire.Result(state, effects, List.of()), shown(steps, i, 1));
            }
            case "back" -> {
                List<Map<String, Object>> effects = i < steps.size() ? Fire.run(steps.get(i).get("back"), state, event) : List.of();
                return new Result(new Fire.Result(state, effects, List.of()), shown(steps, i, -1));
            }
            case "submit" -> {
                Set<String> ids = new LinkedHashSet<>();
                steps.stream().filter(s -> Boolean.TRUE.equals(s.get("shown"))).forEach(s -> ids.add(String.valueOf(s.get("id"))));
                List<Map<String, Object>> problems = problems(form, event, fields(form, steps, ids), false, today);
                if (!problems.isEmpty()) {
                    return new Result(new Fire.Result(state, List.of(), problems), null);
                }
                return new Result(new Fire.Result(state, Fire.run(on.get("submit"), state, event), List.of()), null);
            }
            default -> {
                return new Result(new Fire.Result(state, Fire.run(on.get("cancel"), state, event), List.of()), null);
            }
        }
    }

    /** The id of the shown step {@code dir} (1 or -1) away from step {@code i}; null when there is none. */
    private static String shown(List<Map<String, Object>> steps, int i, int dir) {
        for (int j = i + dir; j >= 0 && j < steps.size(); j += dir) {
            if (Boolean.TRUE.equals(steps.get(j).get("shown"))) {
                return String.valueOf(steps.get(j).get("id"));
            }
        }
        return null;
    }

    /** The fields of {@code ids} (a field naming no step is on the first). */
    private static Set<String> fields(Form form, List<Map<String, Object>> steps, Set<String> ids) {
        Set<String> out = new LinkedHashSet<>();
        String first = steps.isEmpty() ? null : String.valueOf(steps.get(0).get("id"));
        if (form != null) {
            form.fields().forEach(f -> {
                if (ids.contains(f.step() == null ? first : f.step())) {
                    out.add(f.id());
                }
            });
        }
        return out;
    }

    /** The refusals of a step or of the send: a value for no field ({@link Fire#REFUSED}), then each failing check ({@link Fire#FORM_REFUSED}). */
    private static List<Map<String, Object>> problems(Form form, Map<String, Object> values, Set<String> asked, boolean step, LocalDate today) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (form == null) {
            return out;
        }
        for (String k : values.keySet()) {
            if (form.field(k).isEmpty()) {
                out.add(problem(Fire.REFUSED, "the flow has no field '" + k + "'"));
            }
        }
        for (Form.Issue i : form.check(values, asked, today == null ? LocalDate.now(ZoneOffset.UTC) : today)) {
            if (i.error() && (!step || i.field() != null && asked.contains(i.field()))) {
                out.add(problem(Fire.FORM_REFUSED, i.message()));
            }
        }
        return out;
    }

    private static Map<String, Object> problem(String code, String message) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("code", code);
        r.put("message", message);
        return r;
    }
}
