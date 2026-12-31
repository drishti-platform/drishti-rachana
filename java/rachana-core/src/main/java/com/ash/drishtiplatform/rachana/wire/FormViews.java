/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.wire;

import com.ash.drishtiplatform.rachana.api.Node;
import com.ash.drishtiplatform.rachana.view.ViewModel.PanelView;
import com.ash.drishtiplatform.rachana.el.ElCompiler;
import com.ash.drishtiplatform.rachana.el.Values;
import com.ash.drishtiplatform.rachana.model.Column;
import com.ash.drishtiplatform.rachana.model.Form;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.Wiring;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.LinkedHashSet;

/**
 * A panel's {@code form:} as the console draws it (RACHANA_REFERENCE.md 10): the fields with what this viewer may do with each (a masked
 * field is marked and carries no value), the rules and hints as written (the browser checks them as people type; the drafts API
 * checks them again), each lookup's choices read as the viewer, and, for a table edited beside or in its cells, every row's values
 * (masked ones left out). Roles are applied by the server ({@link #forRoles}), which knows who asks. An entity field's choices are the
 * records of its kind with their ids ({@code entities}), each shown by its label; a record whose kept value or label is masked offers
 * its id, never the masked value.
 */
public final class FormViews {

    /** The most rows of a table whose values are sent for editing. */
    public static final int MAX_ROWS = 500;
    /** What a field says when the viewer may see it but not change it. */
    public static final String LOCKED = "locked: you can view, not change";
    /** What a masked field says. */
    public static final String HIDDEN = "Hidden for you";

    private FormViews() {}

    /**
     * {@code v} with the form of {@code p} for this viewer, or {@code v} when the panel has none.
     *
     * @param redact the viewer's masks
     * @param rows the panel's rows as the viewer sees them (null when it has none)
     * @param lookup the entities a lookup's source names, as the viewer sees them
     */
    public static PanelView attach(Panel p, PanelView v, java.util.function.UnaryOperator<Node> redact, Node rows,
            Function<Wiring.Source, List<Node>> lookup) {
        return attach(p, v, redact, rows, lookup, src -> List.of());
    }

    /**
     * As {@link #attach(Panel, PanelView, java.util.function.UnaryOperator, Node, Function)}, with the records an entity field
     * offers: {@code entities} gives (id, the record as the viewer sees it) for a source.
     */
    public static PanelView attach(Panel p, PanelView v, java.util.function.UnaryOperator<Node> redact, Node rows,
            Function<Wiring.Source, List<Node>> lookup, Function<Wiring.Source, List<Map.Entry<String, Node>>> entities) {
        return attach(p, v, redact, rows, lookup, entities, when -> null);
    }

    /**
     * As above, with each field's {@code shown} (level 1.10, SPEC 2.18.6): {@code shown} gives a field's {@code when} over the bound values
     * (true, false), or null when it is not told (then left out).
     */
    public static PanelView attach(Panel p, PanelView v, java.util.function.UnaryOperator<Node> redact, Node rows,
            Function<Wiring.Source, List<Node>> lookup, Function<Wiring.Source, List<Map.Entry<String, Node>>> entities, Function<String, Boolean> shown) {
        if (v == null || p.form().isEmpty()) {
            return v;
        }
        Form f = p.form().get();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("title", f.title());
        out.put("key", f.key());
        out.put("edit", f.edit());
        out.put("new", f.create());
        out.put("newLabel", f.newLabel());
        out.put("roles", f.roles());
        if (f.save() != null) {                                       // write-back (2.8.0): where Submit sends the change
            Map<String, Object> sv = new LinkedHashMap<>();
            sv.put("target", f.save().target());
            put(sv, "kind", f.save().kind());
            put(sv, "connector", f.save().connector());
            put(sv, "command", f.save().command());
            put(sv, "create", f.save().create());
            sv.put("approval", f.save().approval());
            sv.put("reason", f.save().reason());
            out.put("save", sv);
        }
        // declaration order, never Map.of's (its order changes from one JVM run to the next): the ViewModel's bytes are the same on every run
        out.put("steps", f.steps().stream().map(s -> ordered("id", s.id(), "label", s.label() == null ? s.id() : s.label())).toList());
        List<Map<String, Object>> fields = new ArrayList<>();
        List<String> masked = new ArrayList<>();
        for (Form.Field fd : f.fields()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", fd.id());
            m.put("label", fd.label());
            m.put("type", fd.type());
            m.put("bind", fd.recordField());
            m.put("required", fd.required());
            put(m, "min", fd.min());
            put(m, "max", fd.max());
            put(m, "pattern", fd.pattern());
            put(m, "maxLength", fd.maxLength());
            put(m, "placeholder", fd.placeholder());
            put(m, "fmt", fd.fmt());
            put(m, "step", fd.step());
            m.put("editableBy", fd.editableBy());
            m.put("onNew", fd.onNew());
            put(m, "currency", fd.currency());
            if (fd.type().equals("datetime")) {
                m.put("tz", fd.zone());
            }
            put(m, "default", fd.defaultValue());
            if (fd.type().equals("entity")) {
                Map<String, Object> ent = new LinkedHashMap<>();       // what the live search asks for (/api/v1/forms/lookup)
                ent.put("kind", fd.lookup().source().kind());
                ent.put("pack", fd.lookup().source().pack() == null ? "" : fd.lookup().source().pack());
                put(ent, "label", fd.lookup().label());
                put(ent, "value", fd.lookup().value());
                m.put("entity", ent);
            }
            if (fd.type().equals("file") || fd.type().equals("code")) {     // level 1.4 (SPEC 2.11.13): what a painter's input needs
                Object raw = rawField(p, fd.id()).get(fd.type().equals("file") ? "accept" : "language");
                if (raw != null) {
                    m.put(fd.type().equals("file") ? "accept" : "language", raw);
                }
            }
            if (fd.readonly()) {
                m.put("readonly", true);
                put(m, "reason", fd.reason());
            }
            boolean hidden = masked(redact, fd.recordField());
            if (hidden) {
                m.put("masked", true);
                masked.add(fd.id());
            }
            Integer col = column(p.columns(), fd.recordField());
            if (col != null) {
                m.put("col", col);
            }
            if (!fd.options().isEmpty()) {
                m.put("options", fd.options().stream().map(o -> ordered("value", o.value(), "label", o.label())).toList());
            } else if (fd.lookup() != null && !hidden) {
                m.put("options", fd.type().equals("entity") ? records(fd.lookup(), entities) : choices(fd.lookup(), lookup));
            }
            if (rawField(p, fd.id()).get(com.ash.drishtiplatform.rachana.model.AppKeys.WHEN) instanceof String when) {
                m.put("when", when);                                      // level 1.10 (SPEC 2.18.6): shown only while it holds
                Boolean on = shown.apply(when);
                if (on != null) {
                    m.put("shown", on);                                   // the field's when over the bound values
                }
            }
            FormViews113.field(m, rawField(p, fd.id()));                  // contract 1.13 (SPEC 2.21.7, 2.21.8): rows, check
            fields.add(m);
        }
        out.put("fields", fields);
        List<?> rawRules = p.options().get(Form.KEY) instanceof Map<?, ?> form && form.get("rules") instanceof List<?> l && l.size() == f.rules().size() ? l : List.of();
        List<Map<String, Object>> rules = new ArrayList<>();
        for (int i = 0; i < f.rules().size(); i++) {
            Form.Rule r = f.rules().get(i);
            Map<String, Object> rm = ordered("rule", r.rule().text(), "message", r.message(), "severity", r.severity(), "fields", r.fields());
            if (i < rawRules.size() && rawRules.get(i) instanceof Map<?, ?> raw && raw.get(com.ash.drishtiplatform.rachana.model.AppKeys.WHEN) instanceof String when) {
                rm = new LinkedHashMap<>(rm);
                rm.put("when", when);                                     // level 1.10 (SPEC 2.18.6): the rule counts only while it holds
            }
            rules.add(rm);
        }
        out.put("rules", rules);
        out.put("hints", f.hints().stream().map(h -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("label", h.label());
            m.put("value", h.value().text());
            put(m, "of", h.of() == null ? null : h.of().text());
            put(m, "fmt", h.fmt());
            put(m, "step", h.step());
            return m;
        }).toList());
        if (p.options().get(Form.KEY) instanceof Map<?, ?> raw && raw.get(com.ash.drishtiplatform.rachana.model.AppKeys.ACTION) instanceof String action) {
            out.put("action", action);                                    // level 1.10 (SPEC 2.18.7): the host's action the form sends
            if (Boolean.TRUE.equals(raw.get(com.ash.drishtiplatform.rachana.model.AppKeys.OPTIMISTIC))) {
                out.put("optimistic", true);
            }
        }
        FormViews113.form(out, p.options().get(Form.KEY));                // level 1.13 (SPEC 2.21.6): bulk, bulkMax
        if (f.edit() != null && rows != null && rows.kind() == Node.Kind.ARRAY) {
            Node arr = rows;
            List<Map<String, Object>> rv = new ArrayList<>();
            for (Node r : arr.elements()) {
                if (rv.size() >= MAX_ROWS) {
                    break;
                }
                Map<String, Object> values = new LinkedHashMap<>();
                List<String> rowMasked = new ArrayList<>();
                for (Form.Field fd : f.fields()) {
                    Node n = r.get(fd.recordField());
                    if (masked.contains(fd.id()) || n != null && n.isMasked()) {
                        rowMasked.add(fd.id());
                    } else {
                        values.put(fd.id(), n == null ? null : Values.simplify(n));
                    }
                }
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("key", f.key() == null || values.get(f.key()) == null ? null : values.get(f.key()).toString());
                row.put("values", values);
                row.put("masked", rowMasked);
                rv.add(row);
            }
            out.put("rows", rv);
        }
        return v.withForm(out);
    }

    /** The panel's rows (its {@code rows:} option over the viewer's context), or null. */
    public static Node rows(Panel p, ElCompiler el, com.ash.drishtiplatform.rachana.el.EvalContext eval) {
        Object expr = p.options().get("rows");
        if (!(expr instanceof String s) || p.form().map(Form::edit).isEmpty()) {
            return null;
        }
        try {
            Object v = el.compile(s).eval(eval);
            return v instanceof Node n ? n : null;
        } catch (RuntimeException e) {
            com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
            return null;
        }
    }

    /**
     * The form of a panel for a person holding {@code roles}: a field they may not edit (its {@code editable-by}, else the form's
     * {@code roles}) is locked and says so; a masked one stays masked. {@code *} holds every role (sign-in off).
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> forRoles(Map<String, Object> form, List<String> roles) {
        if (form == null) {
            return null;
        }
        List<String> formRoles = (List<String>) form.getOrDefault("roles", List.of());
        List<Map<String, Object>> fields = new ArrayList<>();
        for (Map<String, Object> f : (List<Map<String, Object>>) form.get("fields")) {
            List<String> who = (List<String>) f.getOrDefault("editableBy", List.of());
            List<String> need = who.isEmpty() ? formRoles : who;
            Map<String, Object> m = new LinkedHashMap<>(f);
            if (!need.isEmpty() && !roles.contains("*") && roles.stream().noneMatch(need::contains)) {
                m.put("locked", LOCKED);
            }
            fields.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>(form);
        out.put("fields", fields);
        return out;
    }

    private static List<Map<String, Object>> choices(Form.Lookup l, Function<Wiring.Source, List<Node>> lookup) {
        List<Map<String, Object>> out = new ArrayList<>();
        java.util.Set<String> seen = new LinkedHashSet<>();
        List<Node> found;
        try {
            found = lookup.apply(l.source());
        } catch (RuntimeException e) {
            return out;
        }
        for (Node d : found) {
            Node v = d.get(l.value());
            if (v == null || v.isMasked() || Values.simplify(v) == null) {
                continue;                                      // a masked value is never offered: it would be typed back unseen
            }
            String value = Values.text(Values.simplify(v));
            if (!seen.add(value)) {
                continue;
            }
            Node lb = d.get(l.label());
            Map<String, Object> carry = new LinkedHashMap<>();
            for (String c : l.carry()) {
                Node cv = d.get(c);
                carry.put(c, cv == null ? null : cv.isMasked() ? Node.MASK : Values.simplify(cv));
            }
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("value", value);
            o.put("label", lb == null || lb.isMasked() || Values.simplify(lb) == null ? value : Values.text(Values.simplify(lb)));
            o.put("carry", carry);
            out.add(o);
        }
        return out;
    }

    /** An entity field's choices: each record's id (or its {@code value} field) and label, its carried values as the viewer sees them. */
    private static List<Map<String, Object>> records(Form.Lookup l, Function<Wiring.Source, List<Map.Entry<String, Node>>> entities) {
        List<Map<String, Object>> out = new ArrayList<>();
        java.util.Set<String> seen = new LinkedHashSet<>();
        List<Map.Entry<String, Node>> found;
        try {
            found = entities.apply(l.source());
        } catch (RuntimeException e) {
            return out;
        }
        for (Map.Entry<String, Node> e : found) {
            Node d = e.getValue();
            String value = e.getKey();
            if (l.value() != null) {
                Node v = d.get(l.value());
                if (v == null || v.isMasked() || Values.simplify(v) == null) {
                    continue;                                  // a masked value is never offered
                }
                value = Values.text(Values.simplify(v));
            }
            if (value == null || !seen.add(value)) {
                continue;
            }
            Node lb = l.label() == null ? null : d.get(l.label());
            Map<String, Object> carry = new LinkedHashMap<>();
            for (String c : l.carry()) {
                Node cv = d.get(c);
                carry.put(c, cv == null ? null : cv.isMasked() ? Node.MASK : Values.simplify(cv));
            }
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("value", value);
            o.put("label", lb == null || lb.isMasked() || Values.simplify(lb) == null ? value : Values.text(Values.simplify(lb)));
            o.put("carry", carry);
            out.add(o);
        }
        return out;
    }

    private static boolean masked(java.util.function.UnaryOperator<Node> redact, String field) {
        if (redact == null) {
            return false;
        }
        Node probe = redact.apply(Node.of(Map.of(field, Node.of("x"))));
        Node got = probe.get(field);
        return got != null && got.isMasked();
    }

    private static Integer column(List<Column> columns, String field) {
        for (int i = 0; i < columns.size(); i++) {
            String b = columns.get(i).bind();
            if (b != null && (b.equals("@." + field) || b.equals("$." + field) || b.equals(field))) {
                return i;
            }
        }
        return null;
    }

    private static void put(Map<String, Object> m, String k, Object v) {
        if (v != null) {
            m.put(k, v);
        }
    }

    /** An object in the order its keys are given (key, value, key, value...): never Map.of, whose order changes from run to run. */
    private static Map<String, Object> ordered(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return java.util.Collections.unmodifiableMap(m);
    }

    /** The field {@code id} of the panel's form as written (empty when not found). */
    private static Map<?, ?> rawField(com.ash.drishtiplatform.rachana.model.Panel p, String id) {
        if (p.options().get(Form.KEY) instanceof Map<?, ?> form && form.get("fields") instanceof List<?> l) {
            for (Object o : l) {
                if (o instanceof Map<?, ?> f && id.equals(String.valueOf(f.get("id")))) {
                    return f;
                }
            }
        }
        return Map.of();
    }
}
