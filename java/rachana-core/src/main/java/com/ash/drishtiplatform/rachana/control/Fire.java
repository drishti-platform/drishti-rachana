/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.control;

import com.ash.drishtiplatform.rachana.api.Node;
import com.ash.drishtiplatform.rachana.el.EvalContext;
import com.ash.drishtiplatform.rachana.el.Values;
import com.ash.drishtiplatform.rachana.view.ViewJson;
import com.ash.drishtiplatform.rachana.view.ViewModel;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A trigger fired on a ViewModel as a painter fires it (SUTRA_EXPANSION I1, level 1.2; conformance kind {@code fire}): the mark the trigger
 * lands on (a table's rows, depth first through a tree's or a drill table's children; an {@code hbar}'s bars; a chart's points, steps,
 * events, candles or x positions; the one mark of a metric, a gauge or a record), the effects that mark carries, run in order, and the
 * state the screen holds after them. Rachana runs only the effects on its own state ({@code set}, {@code toggle}, {@code clear}); the
 * others ({@code notify}, {@code host}) are handed to the host, which decides. A trigger the panel does not fire, or a mark it does not show, is a refusal ({@code RCH-5001}):
 * nothing runs.
 */
public final class Fire {

    private Fire() {}

    /** The refusal code: a panel, trigger or mark the screen does not have. */
    public static final String REFUSED = "RCH-5001";

    /**
     * What a fired trigger did.
     *
     * @param state every state value of the screen after the effects (id to value), in the ViewModel's order
     * @param effects the effects run, in order: {@code {do: set, state, value}}, and those handed to the host
     * @param refusals the refusals, each {@code {code, message}}; when there is one nothing ran
     */
    public record Result(Map<String, Object> state, List<Map<String, Object>> effects, List<Map<String, Object>> refusals) {}

    /**
     * Fires {@code trigger} on mark {@code mark} (0-based, in the order the ViewModel lists the marks) of panel {@code panel} of {@code vm}.
     */
    public static Result fire(ViewModel vm, String panel, String trigger, int mark) {
        return fire(vm, null, panel, trigger, mark, null, null);
    }

    /** The refusal code of a form whose own rules do not pass: nothing runs; one refusal per problem, with its {@code field}. */
    public static final String FORM_REFUSED = "RCH-5003";

    /**
     * As {@link #fire(ViewModel, String, String, int)}, with a form's values ({@code submit}, {@code cancel}: {@code values} the fields'
     * values, read by the effects as {@code event}) and the Sutra the view was built from, whose form rules a {@code submit} must pass
     * first (each failing check a refusal {@link #FORM_REFUSED}, its message the form's, and nothing runs). The trigger {@code action} presses the panel's button
     * {@code mark} (its place among the panel's actions).
     */
    public static Result fire(ViewModel vm, com.ash.drishtiplatform.rachana.model.Sutra sutra, String panel, String trigger, int mark, Map<String, Object> values,
            java.time.LocalDate today) {
        return fire(vm, sutra, panel, trigger, mark, values, today, null);
    }

    /**
     * As {@link #fire(ViewModel, com.ash.drishtiplatform.rachana.model.Sutra, String, String, int, Map, java.time.LocalDate)}, with the rows
     * a panel shows by key ({@code rowsOf}, the painter's own: level 1.13 {@code each:} evaluates its record over each selected row).
     */
    public static Result fire(ViewModel vm, com.ash.drishtiplatform.rachana.model.Sutra sutra, String panel, String trigger, int mark, Map<String, Object> values,
            java.time.LocalDate today, java.util.function.Function<String, Map<String, Map<String, Object>>> rowsOf) {
        Map<String, Object> tree = map(ViewJson.tree(vm));
        Map<String, Object> state = state(tree);
        Map<String, Object> p = find(tree.get("panels"), panel);
        if (p == null && tree.get("overlays") instanceof List<?> overlays) {    // level 1.4: a panel of a dialog or a drawer
            for (Object o : overlays) {
                p = p != null ? p : find(map(o).get("panels"), panel);
            }
        }
        if (p == null) {
            return refused(state, "no panel '" + panel + "' on the screen");
        }
        if ("flow".equals(p.get("kind")) && FlowFire.TRIGGERS.contains(trigger)) {               // level 1.10: a flow's buttons
            return FlowFire.fire(p, sutra == null ? null : formOf(sutra, panel), trigger, values, state, today).fired();
        }
        Map<String, Object> data = map(p.get("data"));
        if ("progress".equals(p.get("kind")) && com.ash.drishtiplatform.rachana.model.AppKeys113.PROGRESS_TRIGGERS.contains(trigger)) {   // level 1.13: a run ended
            return new Result(state, ProgressFire.run(map(data.get("on")).get(trigger), state, values), List.of());
        }
        if ("bulk".equals(trigger) && map(p.get("form")).get("bulk") instanceof String bulk) {   // level 1.13 (SPEC 2.21.6): the edited cells sent together
            List<?> records = values != null && values.get("records") instanceof List<?> l ? l : List.of();
            int max = map(p.get("form")).get("bulkMax") instanceof Number n ? n.intValue() : com.ash.drishtiplatform.rachana.model.AppKeys113.RECORDS_CEILING;
            if (records.size() > max) {
                Map<String, Object> r = new LinkedHashMap<>();
                r.put("code", FORM_REFUSED);
                r.put("message", "a bulk save carries at most " + max + " records; " + records.size() + " were changed");
                return new Result(state, List.of(), List.of(r));
            }
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("do", "host");
            e.put("action", bulk);
            Object input = map(p.get("form")).get("bulkInput");
            e.put("with", Map.of(input instanceof String in ? in : "records", records));   // the contract's own name for its records input
            e.put("contract", Map.of("mode", "write"));
            return new Result(state, List.of(e), List.of());
        }
        if (com.ash.drishtiplatform.rachana.parse.Drag113.TRIGGERS.contains(trigger) && map(p.get("on")).get(trigger) instanceof List<?> gesture) {   // level 1.13 (SPEC 2.21.9)
            Map<String, Object> event = values == null ? Map.of() : values;
            if ("drop".equals(trigger) && !(map(p.get("drop")).get("accepts") instanceof List<?> accepts && accepts.contains(event.get("type")))) {
                return refused(state, "panel '" + panel + "' does not accept a drop of type '" + event.get("type") + "'");
            }
            return new Result(state, run(gesture, state, event), List.of());
        }
        if (com.ash.drishtiplatform.rachana.model.Effects.ACTION.equals(trigger)) {             // a button of the panel's header
            List<?> actions = p.get("actions") instanceof List<?> l ? l : List.of();
            if (mark < 0 || mark >= actions.size()) {
                return refused(state, "panel '" + panel + "' has no action " + mark + " (it has " + actions.size() + ")");
            }
            if (map(actions.get(mark)).get("disabled") instanceof String why) {     // level 1.4: the host answered its requires with words
                return refused(state, "action " + mark + " of panel '" + panel + "' is disabled: " + why);
            }
            List<Map<String, Object>> ran = run(map(actions.get(mark)).get("effects"), state, Map.of());
            EachFire.Filled filled = EachFire.fill(ran, panel, values == null ? null : values.get("selection"), rowsOf);   // level 1.13 (SPEC 2.21.6): each:
            if (filled.refusal() != null) {
                Map<String, Object> r = new LinkedHashMap<>();
                r.put("code", FORM_REFUSED);
                r.put("message", filled.refusal());
                return new Result(state, List.of(), List.of(r));
            }
            return new Result(state, filled.effects(), List.of());
        }
        if (com.ash.drishtiplatform.rachana.model.Effects.AT_FIRE.contains(trigger)) {           // a standalone form: submit, cancel
            if (!"form".equals(p.get("kind")) || mark != 0) {
                return refused(state, "panel '" + panel + "' (" + p.get("kind") + ") does not fire " + trigger + (mark != 0 ? " on mark " + mark : ""));
            }
            Map<String, Object> event = values == null ? Map.of() : values;
            com.ash.drishtiplatform.rachana.model.Form form = sutra == null ? null : formOf(sutra, panel);
            if (form != null && form.fields().stream().anyMatch(f -> "hidden".equals(f.type()))) {   // level 1.4: a hidden value is the server's
                Map<String, Object> kept = new LinkedHashMap<>(event);
                Map<String, Object> bound = map(data.get("values"));
                form.fields().stream().filter(f -> "hidden".equals(f.type())).forEach(f -> kept.put(f.id(), bound.get(f.id())));
                event = kept;
            }
            if ("submit".equals(trigger)) {
                List<Map<String, Object>> problems = formProblems(sutra, panel, event, today);
                if (!problems.isEmpty()) {
                    return new Result(state, List.of(), problems);
                }
            }
            return new Result(state, run(map(data.get("on")).get(trigger), state, guarded(p, event)), List.of());
        }
        List<Map<String, Object>> marks = marks(trigger, data);
        if (marks == null) {
            return refused(state, "panel '" + panel + "' (" + p.get("kind") + ") does not fire " + trigger);
        }
        if (mark < 0 || mark >= marks.size()) {
            return refused(state, "panel '" + panel + "' shows no mark " + mark + " (it shows " + marks.size() + ")");
        }
        if (map(marks.get(mark).get("on")).get(trigger) instanceof List<?> list) {     // the whole list: state writes run here, the rest is handed over
            return new Result(state, run(list, state, Map.of()), List.of());
        }
        List<Map<String, Object>> effects = new ArrayList<>();
        map(marks.get(mark).get("set")).forEach((id, value) -> {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("do", "set");
            e.put("state", id);
            e.put("value", value);
            effects.add(e);
            state.put(id, value);
        });
        return new Result(state, effects, List.of());
    }

    /**
     * A flow panel's trigger (level 1.10, SPEC 2.18.5) as {@link #fire(ViewModel, com.ash.drishtiplatform.rachana.model.Sutra, String, String, int,
     * Map, java.time.LocalDate)} fires it, with the step the flow moves to (the painter sends it with the draft at the next bind); null when
     * {@code panel} is no flow or {@code trigger} none of its triggers.
     */
    public static FlowFire.Result flow(ViewModel vm, com.ash.drishtiplatform.rachana.model.Sutra sutra, String panel, String trigger, Map<String, Object> values,
            java.time.LocalDate today) {
        Map<String, Object> tree = map(ViewJson.tree(vm));
        Map<String, Object> p = find(tree.get("panels"), panel);
        if (p == null || !"flow".equals(p.get("kind")) || !FlowFire.TRIGGERS.contains(trigger)) {
            return null;
        }
        return FlowFire.fire(p, sutra == null ? null : formOf(sutra, panel), trigger, values, state(tree), today);
    }

    /**
     * A control's {@code change} (level 1.2, I1) as a painter fires it: control {@code control} of {@code vm} takes {@code value} (a text, a
     * list for a multi-select, {@code from..to} for a range) and the effects its {@code on.change} carries run in order, {@code event} the
     * new value. A control the screen does not have is a refusal ({@link #REFUSED}): nothing runs. The new value itself goes into the next
     * bind request with the state the effects wrote.
     */
    public static Result change(ViewModel vm, String control, Object value) {
        Map<String, Object> tree = map(ViewJson.tree(vm));
        Map<String, Object> state = state(tree);
        if (tree.get("controls") instanceof List<?> l) {
            for (Object o : l) {
                Map<String, Object> c = map(o);
                if (control.equals(c.get("id"))) {
                    return new Result(state, runEvent(map(c.get("on")).get("change"), state, value), List.of());
                }
            }
        }
        return refused(state, "no control '" + control + "' on the screen");
    }

    /**
     * Runs an effect list as the view carries it (EffectView): {@code set}, {@code toggle} and {@code clear} change {@code state}; a value
     * read from the event ({@code event}, {@code withEvent}) is filled in from {@code event}; the others are handed over as they are.
     *
     * @return the effects run, in order, each with its value
     */
    public static List<Map<String, Object>> run(Object list, Map<String, Object> state, Map<String, Object> event) {
        return runEvent(list, state, event);
    }

    /**
     * As {@link #run(Object, Map, Map)} with any event: a form's values (a mapping), or a control's new value ({@code change}), read whole
     * as {@code event}.
     */
    public static List<Map<String, Object>> runEvent(Object list, Map<String, Object> state, Object event) {
        List<Map<String, Object>> effects = new ArrayList<>();
        if (!(list instanceof List<?> l)) {
            return effects;
        }
        for (Object o : l) {
            Map<String, Object> e = new LinkedHashMap<>(map(o));
            String id = String.valueOf(e.get("state"));
            if (e.get("event") instanceof String path) {
                e.remove("event");
                e.put("value", read(event, path));
            }
            if (e.get("withEvent") instanceof Map<?, ?> we) {
                String into = "go".equals(e.get("do")) ? "args" : "fire".equals(e.get("do")) ? "payload" : "with";   // level 1.10: go's args, fire's payload
                Map<String, Object> w = new LinkedHashMap<>(map(e.get(into)));
                we.forEach((k, path) -> w.put(String.valueOf(k), read(event, String.valueOf(path))));
                Map<String, Object> placed = new LinkedHashMap<>();        // the filled list where the effect said it comes from
                for (Map.Entry<String, Object> x : e.entrySet()) {
                    if ("withEvent".equals(x.getKey())) {
                        placed.put(into, w);
                    } else if (!into.equals(x.getKey())) {
                        placed.put(x.getKey(), x.getValue());
                    }
                }
                e = placed;
            }
            if (e.remove("textEvent") instanceof String words) {            // level 1.13 (SPEC 2.21.4): words over the event, rendered now
                try {
                    EvalContext ctx = EvalContext.of(Node.of(Map.of()), null).withState(state)
                            .withRoot(Node.of(Map.of("event", read(event, "") == null ? Map.of() : read(event, ""))));
                    e.put("text", Values.text(WORDS.template(words).render(ctx)));
                } catch (RuntimeException ex) {
                    com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(ex);
                }
            }
            switch (String.valueOf(e.get("do"))) {
                case "set" -> state.put(id, e.get("value"));
                case "toggle" -> {
                    boolean v = !Boolean.TRUE.equals(state.get(id));
                    e.put("value", v);
                    state.put(id, v);
                }
                case "clear" -> {
                    e.put("value", null);
                    state.put(id, null);
                }
                default -> { }
            }
            effects.add(e);
        }
        return effects;
    }

    /** The value at {@code path} (dotted; empty: the whole event) of {@code event}, or null. */
    static Object read(Object event, String path) {
        Object at = event;
        if (path.isEmpty()) {
            if (event instanceof Guarded g) {                              // level 1.13 (SPEC 2.21.3): the whole event never carries a password
                Map<String, Object> copy = new LinkedHashMap<>(g);
                g.passwords.forEach(copy::remove);
                return copy;
            }
            return event instanceof Map<?, ?> m ? new LinkedHashMap<>(m) : event instanceof List<?> l ? new ArrayList<>(l) : event;
        }
        for (String part : path.split("\\.")) {
            at = at instanceof Map<?, ?> m ? m.get(part)
                    : at instanceof List<?> l && !l.isEmpty() && l.stream().allMatch(Fire::isReply) ? l.stream().map(x -> ((Map<?, ?>) x).get(part)).toList()   // 1.13: a fact of each file
                    : null;
        }
        if (isReply(at)) {
            return ((Map<?, ?>) at).get("handle");                       // level 1.13 (SPEC 2.21.4): a file field's value is the reply's handle
        }
        if (at instanceof List<?> l && !l.isEmpty() && l.stream().allMatch(Fire::isReply)) {
            return l.stream().map(x -> ((Map<?, ?>) x).get("handle")).toList();
        }
        return at;
    }

    private static final com.ash.drishtiplatform.rachana.el.ElCompiler WORDS = new com.ash.drishtiplatform.rachana.el.ElCompiler(64);

    /** A form's submitted values with the ids of its password fields: read whole, they are left out (a belt for SPEC 2.21.3). */
    private static final class Guarded extends LinkedHashMap<String, Object> {
        private static final long serialVersionUID = 1L;
        final transient java.util.Set<String> passwords;

        Guarded(Map<String, Object> values, java.util.Set<String> passwords) {
            super(values);
            this.passwords = passwords;
        }
    }

    /** {@code event} guarded by the password fields of form panel {@code p} (none: as it is). */
    private static Map<String, Object> guarded(Map<String, Object> p, Map<String, Object> event) {
        java.util.Set<String> passwords = new java.util.LinkedHashSet<>();
        if (map(p.get("form")).get("fields") instanceof List<?> fields) {
            for (Object f : fields) {
                if ("password".equals(map(f).get("type")) && map(f).get("id") instanceof String id) {
                    passwords.add(id);
                }
            }
        }
        return passwords.isEmpty() ? event : new Guarded(event, passwords);
    }

    /** Whether {@code v} is an upload's reply (SPEC 2.21.4: {handle, name, bytes, mediaType, checks}), whose value is its handle. */
    private static boolean isReply(Object v) {
        return v instanceof Map<?, ?> m && m.get("handle") instanceof String && m.containsKey("mediaType") && m.containsKey("bytes");
    }

    /** The refusals of a submitted form ({@link #FORM_REFUSED}, one per failing check), or none. */
    private static List<Map<String, Object>> formProblems(com.ash.drishtiplatform.rachana.model.Sutra sutra, String panel, Map<String, Object> values,
            java.time.LocalDate today) {
        com.ash.drishtiplatform.rachana.model.Form f = sutra == null ? null : formOf(sutra, panel);
        List<Map<String, Object>> out = new ArrayList<>();
        if (f == null) {
            return out;
        }
        for (String k : values.keySet()) {
            if (f.field(k).isEmpty()) {
                Map<String, Object> r = new LinkedHashMap<>();
                r.put("code", REFUSED);
                r.put("message", "the form of panel '" + panel + "' has no field '" + k + "'");
                out.add(r);
            }
        }
        java.util.Set<String> all = new java.util.LinkedHashSet<>();
        f.fields().forEach(x -> all.add(x.id()));
        for (com.ash.drishtiplatform.rachana.model.Form.Issue i : f.check(values, all, today == null ? java.time.LocalDate.now(java.time.ZoneOffset.UTC) : today)) {
            if (!i.error()) {
                continue;                                                  // a warning is said, never stops the form
            }
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("code", FORM_REFUSED);
            r.put("message", i.message());
            out.add(r);
        }
        return out;
    }

    /** The form of panel {@code id} of {@code sutra}: its screen's panels, then its overlays' (level 1.4); or null. */
    public static com.ash.drishtiplatform.rachana.model.Form formOf(com.ash.drishtiplatform.rachana.model.Sutra sutra, String id) {
        com.ash.drishtiplatform.rachana.model.Form f = formOf(sutra.panels(), id);
        for (com.ash.drishtiplatform.rachana.model.Overlay o : sutra.overlays()) {
            f = f != null ? f : formOf(o.panels(), id);
        }
        return f;
    }

    /** The form of panel {@code id} among {@code panels} (children and tab parts included), or null. */
    public static com.ash.drishtiplatform.rachana.model.Form formOf(List<com.ash.drishtiplatform.rachana.model.Panel> panels, String id) {
        for (com.ash.drishtiplatform.rachana.model.Panel p : panels) {
            if (id.equals(p.id())) {
                return p.form().orElse(null);
            }
            List<com.ash.drishtiplatform.rachana.model.Panel> inner = new ArrayList<>(p.parts());
            p.wiring().children().forEach(g -> inner.addAll(g.panels()));
            com.ash.drishtiplatform.rachana.model.Form f = inner.isEmpty() ? null : formOf(inner, id);
            if (f != null) {
                return f;
            }
        }
        return null;
    }

    /** The state values {@code vm} holds (id to value, as its {@code state[]} lists them). */
    public static Map<String, Object> state(ViewModel vm) {
        return state(map(ViewJson.tree(vm)));
    }

    private static Map<String, Object> state(Map<String, Object> tree) {
        Map<String, Object> state = new LinkedHashMap<>();
        if (tree.get("state") instanceof List<?> l) {
            for (Object o : l) {
                Map<String, Object> s = map(o);
                state.put(String.valueOf(s.get("id")), s.get("value"));
            }
        }
        return state;
    }

    /** The marks {@code trigger} lands on in a panel's data, each a map that may carry {@code set}; null when the panel does not fire it. */
    static List<Map<String, Object>> marks(String trigger, Map<String, Object> data) {
        List<Map<String, Object>> out = new ArrayList<>();
        switch (trigger) {
            case "row-click", "row-dblclick" -> {
                if (!(data.get("rows") instanceof List<?> rows) || !data.containsKey("columns")) {
                    return null;
                }
                rows(rows, out);
            }
            case "bar-click" -> {
                if (!(data.get("bars") instanceof List<?> bars)) {
                    return null;
                }
                bars.forEach(b -> out.add(map(b)));
            }
            case "point-click" -> {
                if (data.get("rows") instanceof List<?> prow && data.containsKey("columns") && !data.containsKey("dataset")) {   // a pivot: its cells row by row
                    for (Object r : prow) {
                        if (map(r).get("cells") instanceof List<?> cs) {
                            cs.forEach(x -> out.add(map(x)));
                        }
                    }
                    return out;
                }
                if (data.get("z") instanceof List<?> z && data.get("x") instanceof List<?> xs) {         // a surface: its points row by row
                    for (int j = 0; j < z.size(); j++) {
                        for (int i = 0; i < xs.size(); i++) {
                            Map<String, Object> m = new LinkedHashMap<>();
                            Object set = cell(data.get("set"), j, i), on = cell(data.get("on"), j, i);
                            if (set != null) {
                                m.put("set", set);
                            }
                            if (on != null) {
                                m.put("on", on);
                            }
                            out.add(m);
                        }
                    }
                    return out;
                }
                for (String k : List.of("points", "steps", "events", "candles", "cells")) {
                    if (data.get(k) instanceof List<?> l) {
                        l.forEach(x -> out.add(map(x)));
                        return out;
                    }
                }
                if (data.get("series") instanceof List<?> && data.get("x") instanceof List<?> x) {      // a line or area chart: one mark per x
                    List<?> sets = data.get("set") instanceof List<?> s ? s : List.of();
                    List<?> ons = data.get("on") instanceof List<?> o ? o : List.of();
                    for (int i = 0; i < x.size(); i++) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        if (i < sets.size()) {
                            m.put("set", sets.get(i));
                        }
                        if (i < ons.size()) {
                            m.put("on", ons.get(i));
                        }
                        out.add(m);
                    }
                    return out;
                }
                if (data.containsKey("fields") || data.containsKey("value") && !data.containsKey("rows")) {   // a record, a metric, a gauge
                    out.add(data);
                    return out;
                }
                return null;
            }
            default -> {
                return null;
            }
        }
        return out;
    }

    /** {@code m[j][i]} of a list of lists, or null. */
    private static Object cell(Object m, int j, int i) {
        return m instanceof List<?> l && j < l.size() && l.get(j) instanceof List<?> r && i < r.size() ? r.get(i) : null;
    }

    private static void rows(List<?> rows, List<Map<String, Object>> out) {
        for (Object o : rows) {
            Map<String, Object> r = map(o);
            out.add(r);
            if (r.get("children") instanceof List<?> kids) {
                rows(kids, out);
            }
        }
    }

    /** The panel {@code id} among {@code panels}, looked for through tabs and children too. */
    static Map<String, Object> find(Object panels, String id) {
        if (panels instanceof List<?> l) {
            for (Object o : l) {
                Map<String, Object> p = map(o);
                if (id.equals(p.get("id")) && p.containsKey("kind")) {
                    return p;
                }
                Map<String, Object> data = map(p.get("data"));
                if (data.get("groups") instanceof List<?> items) {            // level 1.4: a group's panels
                    for (Object i : items) {
                        Map<String, Object> in = find(map(i).get("panels"), id);
                        if (in != null) {
                            return in;
                        }
                    }
                }
                if (data.get("tabs") instanceof List<?> tabs) {
                    for (Object t : tabs) {
                        Map<String, Object> in = find(map(t).get("panels"), id);
                        if (in != null) {
                            return in;
                        }
                    }
                }
            }
        }
        return null;
    }

    private static Result refused(Map<String, Object> state, String message) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("code", REFUSED);
        r.put("message", message);
        return new Result(state, List.of(), List.of(r));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        return o instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }
}
