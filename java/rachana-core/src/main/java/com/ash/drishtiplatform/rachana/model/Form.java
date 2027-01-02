/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import com.ash.drishtiplatform.rachana.RachanaException;
import com.ash.drishtiplatform.rachana.el.SafeRegex;
import com.ash.drishtiplatform.rachana.internal.NumberText;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.LinkedHashSet;

/**
 * A panel's {@code form:} (RACHANA_REFERENCE.md 10): the typed fields people may edit, the rules they must keep (an error stops the
 * draft, a warning is said and kept), the hints computed as they type, and how the form opens: {@code edit: beside} (a form beside
 * the table for the clicked row), {@code edit: cells} (the table's cells), {@code new: drawer} (a guided drawer in steps). Besides text,
 * numbers, dates, choices and lookups, a field may be {@code money} (an amount in a fixed currency or the currency another field holds),
 * {@code datetime} (a date and a time in a named time zone) or {@code entity} (a linked record of any pack's kind, picked by search: its
 * id is kept, its label shown); a field's {@code default} is a value or, written {@code =notional * 0.01}, an expression. Masks
 * and roles decide what each person may edit: a masked field is never editable or shown, a field with {@code editable-by} is
 * locked for anyone else, a {@code readonly} field says why. Saving keeps a draft only; 2.8.0 writes through connectors.
 *
 * @param title the form's heading (the editor says "Edit {key}" when absent)
 * @param key the field that names the record (needed by the edit modes)
 * @param edit how a record is edited: {@code beside}, {@code cells}, or null (not editable)
 * @param create how a new record starts: {@code drawer}, or null
 * @param newLabel the New button's text
 * @param roles the roles that may edit every field without its own {@code editable-by} (empty: anyone who sees the screen)
 * @param steps the drawer's steps, in order (empty: one step)
 * @param fields the fields, in order
 * @param rules the field and cross-field rules
 * @param hints the values computed as people type
 * @param save where a submitted form goes (APPROVALS_GUIDE.md › The design and its reasons, section 18.1), or null: the form keeps drafts only
 */
public record Form(String title, String key, String edit, String create, String newLabel, List<String> roles, List<Step> steps,
        List<Field> fields, List<Rule> rules, List<Hint> hints, Save save) {

    /** A form without {@code save:} (drafts only). */
    public Form(String title, String key, String edit, String create, String newLabel, List<String> roles, List<Step> steps,
            List<Field> fields, List<Rule> rules, List<Hint> hints) {
        this(title, key, edit, create, newLabel, roles, steps, fields, rules, hints, null);
    }

    /**
     * Where a submitted form goes (APPROVALS_GUIDE.md › The design and its reasons, sections 5 and 18.1): {@code target} {@code overlay} (a correction kept by the host, laid
     * over the source), {@code owned} (the host is the record's system of record) or {@code source} (a command of the connector's
     * {@code writes:}: {@code command} for an edit, {@code create} for a new record); {@code kind} is the kind of the records the form
     * edits (the page's kind when absent: a form on a book's trades names {@code trade}); {@code approval} the approvals it needs
     * (0, 1 or 2; the site's policy may raise it, never lower it); {@code reason} true when a reason must come with it; {@code stamp}
     * the record's fields the host sets from the approvals when the change is released (who approved, when), or null.
     */
    public record Save(String kind, String target, String connector, String command, String create, int approval, boolean reason, Stamp stamp) {
        public static final List<String> TARGETS = List.of("overlay", "owned", "source");

        /** A save with no approver stamp. */
        public Save(String kind, String target, String connector, String command, String create, int approval, boolean reason) {
            this(kind, target, connector, command, create, approval, reason, null);
        }

        /** The record fields the stamp sets (empty: none). */
        public List<String> stampFields() {
            return stamp == null ? List.of() : stamp.fields();
        }
    }

    /**
     * {@code save.stamp} (APPROVALS_GUIDE.md): the record's fields the host writes from the approvals when an approved change is released,
     * as ordinary values of the same change, in the same transaction: {@code by} the approvers (in the order they approved, joined by
     * {@code , }), {@code at} when the last approval was given (an ISO-8601 instant), {@code status} a status field set to its approved
     * value ({@code status: {field: STATUS, value: APPROVED}}), so no client ever sends the status an approval gives. Server-set only: no
     * form field may bind them, a client value for them is refused, and they take no part in the conflict check.
     *
     * @param by the record field that holds who approved, or null
     * @param at the record field that holds when, or null
     * @param status the record field set to {@code statusValue} on approval, or null
     * @param statusValue the value written into {@code status} (text), or null when there is no status
     */
    public record Stamp(String by, String at, String status, String statusValue) {

        /** A stamp of who approved and when, with no status. */
        public Stamp(String by, String at) {
            this(by, at, null, null);
        }

        /** The fields it sets, in the order {@code by}, {@code at}, {@code status}. */
        public List<String> fields() {
            List<String> out = new ArrayList<>();
            if (by != null) {
                out.add(by);
            }
            if (at != null) {
                out.add(at);
            }
            if (status != null) {
                out.add(status);
            }
            return List.copyOf(out);
        }
    }

    public static final String KEY = "form";
    public static final List<String> TYPES = List.of("text", "number", "date", "enum", "bool", "textarea", "lookup", "money",
            "datetime", "entity");
    /**
     * The types language level 1.4 adds (SPEC 2.11.13): {@code password} (a secret, never written into a view), {@code checklist} (any
     * number of the options), {@code radio} (one of the options, all shown), {@code file} (a handle the host gives for a file it keeps),
     * {@code code} (text in an editor for a {@code language}) and {@code hidden} (carried, never shown; the server's value is kept).
     */
    public static final List<String> TYPES_14 = List.of("password", "checklist", "radio", "file", "code", "hidden");
    /** The longest {@code code} value. */
    public static final int MAX_CODE = 100_000;
    /** The most entries of a file field's {@code accept}. */
    public static final int MAX_ACCEPT = 16;

    /** The types a field may have at a level ({@code level14}: those of 1.4 added). */
    public static List<String> types(boolean level14) {
        if (!level14) {
            return TYPES;
        }
        List<String> out = new ArrayList<>(TYPES);
        out.addAll(TYPES_14);
        return List.copyOf(out);
    }

    /** The types whose {@code options} read a source. */
    public static final List<String> SOURCED = List.of("lookup", "entity");
    public static final List<String> EDIT_MODES = List.of("beside", "cells");
    public static final List<String> NEW_MODES = List.of("drawer");
    public static final int MAX_FIELDS = 60;
    public static final int MAX_TEXT = 4000;
    /**
     * A field's {@code pattern} runs on Core's linear-time engine ({@link SafeRegex}: no look-around, no back-references) with Core's
     * caps; a value is at most {@link #MAX_TEXT} characters, so it is never cut.
     */
    private static final SafeRegex.Limits PATTERN_LIMITS = SafeRegex.Limits.DEFAULTS;

    private static final Pattern ID = Pattern.compile("^[a-z][a-z0-9_]{0,39}$");
    private static final Pattern BIND = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]{0,63}$");
    private static final Pattern ROLE = Pattern.compile("^[a-z0-9][a-z0-9_-]{0,39}$");
    private static final Set<String> TOP = Ordered.set("title", "key", "edit", "new", "new-label", "roles", "steps", "fields", "rules", "hints", "save");
    private static final Set<String> SAVE = Ordered.set("kind", "target", "connector", "command", "create", "approval", "reason", "stamp");
    private static final Set<String> STAMP = Ordered.set("by", "at", "status");
    private static final Set<String> STAMP_STATUS = Ordered.set("field", "value");
    private static final Pattern NAME = Pattern.compile("^[a-z0-9][a-z0-9-]{0,63}$");
    private static final Set<String> FIELD = Ordered.set("id", "label", "type", "bind", "required", "min", "max", "pattern", "max-length",
            "options", "editable-by", "readonly", "reason", "step", "placeholder", "fmt", "new", "currency", "tz", "default");
    /** A field's keys at level 1.4: {@code accept} (a file's) and {@code language} (code's) added. */
    private static final Set<String> FIELD_14 = Ordered.set("id", "label", "type", "bind", "required", "min", "max", "pattern", "max-length",
            "options", "editable-by", "readonly", "reason", "step", "placeholder", "fmt", "new", "currency", "tz", "default", "accept", "language", "initial");
    private static final Pattern ACCEPT = Pattern.compile("^([a-z]+/[a-z0-9.+*-]+|\\.[A-Za-z0-9]{1,10})$");
    private static final Pattern LANGUAGE = Pattern.compile("^[a-z][a-z0-9+#-]{0,31}$");
    private static final Pattern CURRENCY = Pattern.compile("^[A-Z]{3}$");
    private static final Pattern AMOUNT = Pattern.compile("^\\s*(-?[0-9][0-9,]*(?:\\.[0-9]+)?)\\s*(k|m|mm|bn|b)?\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Set<String> LOOKUP = Ordered.set("source", "value", "label", "carry");
    private static final Set<String> SOURCE = Ordered.set("pack", "kind", "where", "search", "limit");
    private static final Set<String> RULE = Ordered.set("rule", "message", "severity", "fields");
    private static final Set<String> HINT = Ordered.set("label", "value", "of", "fmt", "step");

    /** The keys a form is read with, by place ({@code form}, {@code form.save}, {@code form.field}, ...): the parser's own sets, for the generated language files. */
    public static Map<String, Set<String>> keySets() {
        return keySets(false);
    }

    /** As {@link #keySets()} at a level ({@code level14}: a field's keys of 1.4 added). */
    public static Map<String, Set<String>> keySets(boolean level14) {
        Map<String, Set<String>> m = new java.util.LinkedHashMap<>();
        m.put("form", TOP);
        m.put("form.save", SAVE);
        m.put("form.field", level14 ? FIELD_14 : FIELD);
        m.put("form.lookup", LOOKUP);
        m.put("form.lookup.source", SOURCE);
        m.put("form.rule", RULE);
        m.put("form.hint", HINT);
        return java.util.Collections.unmodifiableMap(m);
    }

    /** One step of the drawer. */
    public record Step(String id, String label) {}

    /** One choice of an enum field. */
    public record Option(String value, String label) {}

    /**
     * Where a lookup's (or an entity field's) choices come from: the entities of a kind a condition keeps, as the viewer may see them.
     * {@code value} names the field kept; an entity field may leave it out, and the entity's own id is kept.
     */
    public record Lookup(Wiring.Source source, String value, String label, List<String> carry) {}

    /**
     * One field.
     *
     * @param bind the record's field it edits (upper snake, as the record names it); the field's id when absent
     * @param editableBy the roles that may edit it (empty: the form's {@code roles})
     * @param readonly shown, never edited; {@code reason} says why
     * @param onNew whether the New drawer asks for it (default true)
     * @param currency a money field's currency: a code (USD) or the id of the field holding it
     * @param tz a datetime field's time zone (UTC when absent)
     * @param defaultValue what a new record starts with: a value, or {@code =<expression>} over the other fields
     */
    public record Field(String id, String label, String type, String bind, boolean required, Object min, Object max, String pattern,
            Integer maxLength, List<Option> options, Lookup lookup, List<String> editableBy, boolean readonly, String reason, String step,
            String placeholder, String fmt, boolean onNew, String currency, String tz, Object defaultValue) {

        /** The record's field this one edits. */
        public String recordField() {
            return bind != null ? bind : id;
        }

        /** The default's expression when it is written {@code =...}, else null. */
        public FormExpr defaultExpr() {
            return defaultValue instanceof String s && s.startsWith("=") ? FormExpr.parse(s.substring(1)) : null;
        }

        /** The time zone a datetime field is entered in. */
        public String zone() {
            return tz == null ? "UTC" : tz;
        }
    }

    /** A rule that must hold; {@code severity} error stops the draft, warn is said and kept. */
    public record Rule(FormExpr rule, String message, String severity, List<String> fields) {
        /** Whether the rule refuses the form; a {@code warn} rule only tells. */
        public boolean error() {
            return !"warn".equals(severity);
        }
    }

    /** A value computed as people type: {@code value} (and, with {@code of}, "value of of (n %)"). */
    public record Hint(String label, FormExpr value, FormExpr of, String fmt, String step) {}

    /** What is wrong with a value or a rule, in plain words. */
    public record Issue(String field, String message, String severity) {
        /** Whether the finding refuses the form; a {@code warn} one only tells. */
        public boolean error() {
            return !"warn".equals(severity);
        }
    }

    // ---- reading ------------------------------------------------------------------------------------------------------------------

    /**
     * A written form without what language level 1.10 adds (SPEC 2.18.6, 2.18.7: {@code action}, {@code optimistic}, a field's and a rule's
     * {@code when}), checked apart; on a grid also without {@code key}, {@code edit} and {@code new} (the grid's {@code rowKey} is the key).
     * Anything else is returned as it is.
     */
    public static Object strip110(Object raw, boolean grid) {
        if (!(raw instanceof Map<?, ?> m)) {
            return raw;
        }
        Map<Object, Object> out = new LinkedHashMap<>(m);
        out.remove("action");
        out.remove("optimistic");
        if (grid) {
            out.remove("key");
            out.remove("edit");
            out.remove("new");
        }
        out.remove("bulk");                                               // level 1.13 (SPEC 2.21.6): read by the panel, not the form's grammar
        out.remove("bulkMax");
        out.remove("bulkInput");
        for (String list : List.of("fields", "rules")) {
            if (out.get(list) instanceof List<?> l) {
                List<Object> copy = new ArrayList<>();
                for (Object o : l) {
                    if (o instanceof Map<?, ?> om && (om.containsKey("when") || "fields".equals(list) && strip113(om) != om)) {
                        Map<Object, Object> c = new LinkedHashMap<>("fields".equals(list) ? strip113(om) : om);
                        c.remove("when");
                        copy.add(c);
                    } else {
                        copy.add(o);
                    }
                }
                out.put(list, copy);
            }
        }
        return out;
    }

    /** The field type of level 1.13's line items (SPEC 2.21.7). */
    public static final String ROWS = "rows";

    /**
     * A field without the words of level 1.13 (SPEC 2.21.4, 2.21.7, 2.21.8), for the form's grammar: no {@code check}, {@code upload} or
     * {@code multiple}; a {@code rows} field read as a text field of the same id, label, step and when (its own keys are checked where it is
     * written, and its view is drawn from the text as written). The same map when it has none of them.
     */
    static Map<?, ?> strip113(Map<?, ?> f) {
        boolean rows = ROWS.equals(f.get("type"));
        if (!rows && !f.containsKey("check") && !f.containsKey("upload") && !f.containsKey("multiple")) {
            return f;
        }
        Map<Object, Object> c = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : f.entrySet()) {
            String k = String.valueOf(e.getKey());
            if (List.of("check", "upload", "multiple").contains(k)) {
                continue;
            }
            if (rows && List.of("type", "fields", "min", "max", "key", "rules").contains(k)) {
                continue;
            }
            c.put(e.getKey(), e.getValue());
        }
        if (rows) {
            c.put("type", "text");
        }
        return c;
    }

    /** The first names a rule of language level 1.10 may read beside the fields (SPEC 2.18.6): the screen's. */
    public static final Set<String> SCREEN_NAMES = Ordered.set("args", "state", "app", "ctl");

    /** The panel option back as a Form; empty when absent or unreadable (the Sutra would not have loaded). */
    public static Optional<Form> fromOption(Object raw) {
        return fromOption(raw, false);
    }

    /** As {@link #fromOption(Object)}; {@code standalone} for a form panel's form (level 1.2), which opens as the panel itself. */
    public static Optional<Form> fromOption(Object raw, boolean standalone) {
        Object plain = strip110(raw, false);
        if (!(plain instanceof Map<?, ?>) || !com.ash.drishtiplatform.rachana.el.FormRules.withLists(true, () -> problems(plain, standalone, true, true)).isEmpty()) {   // read at its level when the Sutra was
            return Optional.empty();
        }
        return Optional.of(com.ash.drishtiplatform.rachana.el.FormRules.withLists(true, () -> read((Map<?, ?>) plain)));
    }

    /** What is wrong with a written {@code form:}, in words (empty when it reads). */
    public static List<String> problems(Object raw) {
        return problems(raw, false);
    }

    /**
     * As {@link #problems(Object)}; {@code standalone} for a form panel's form (level 1.2): it opens as the panel itself, so it names no
     * {@code edit} or {@code new} (the panel says so when it does).
     */
    public static List<String> problems(Object raw, boolean standalone) {
        return problems(raw, standalone, false);
    }

    /** As {@link #problems(Object, boolean)} at a language level ({@code level14}: the field types and keys of 1.4, SPEC 2.11.13). */
    public static List<String> problems(Object raw, boolean standalone, boolean level14) {
        return problems(raw, standalone, level14, false);
    }

    /** As above; {@code screen}: a rule may read the screen (language level 1.10, SPEC 2.18.6: {@link #SCREEN_NAMES}, {@code $}, a let). */
    public static List<String> problems(Object raw, boolean standalone, boolean level14, boolean screen) {
        List<String> out = new ArrayList<>();
        if (!(raw instanceof Map<?, ?> m)) {
            out.add("'form' is a mapping: { fields: [...], rules: [...], edit: beside|cells, new: drawer }");
            return out;
        }
        unknown(m, TOP, "form", out);
        Object edit = m.get("edit");
        if (edit != null && !EDIT_MODES.contains(edit.toString())) {
            out.add("'form.edit' is beside (a form beside the table) or cells (edit in the table's cells), not '" + edit + "'");
        }
        Object create = m.get("new");
        if (create != null && !NEW_MODES.contains(create.toString())) {
            out.add("'form.new' is drawer (a guided drawer in steps), not '" + create + "'");
        }
        if (edit == null && create == null && !standalone) {
            out.add("a form says how it opens: edit: beside, edit: cells or new: drawer");
        }
        roles(m.get("roles"), "form.roles", out);
        Set<String> steps = new LinkedHashSet<>();
        if (m.get("steps") != null) {
            if (!(m.get("steps") instanceof List<?> l) || l.isEmpty()) {
                out.add("'form.steps' is a list of { id, label }");
            } else {
                for (Object s : l) {
                    if (!(s instanceof Map<?, ?> sm) || !(sm.get("id") instanceof String id) || !ID.matcher(id).matches()) {
                        out.add("a step is { id: <lower_snake>, label: <text> }");
                    } else if (!steps.add(id)) {
                        out.add("step '" + id + "' is named twice");
                    }
                }
            }
        }
        Map<String, String> types = new LinkedHashMap<>();
        if (!(m.get("fields") instanceof List<?> fl) || fl.isEmpty()) {
            out.add("'form.fields' lists the fields: { id, label, type }");
        } else if (fl.size() > MAX_FIELDS) {
            out.add("a form has at most " + MAX_FIELDS + " fields");
        } else {
            for (Object f : fl) {
                field(f, steps, types, out, level14, standalone);
            }
            for (Object f : fl) {                               // what reads other fields: known once every field is
                if (!(f instanceof Map<?, ?> fm)) {
                    continue;
                }
                String id = String.valueOf(fm.get("id"));
                if (fm.get("currency") instanceof String c && !CURRENCY.matcher(c).matches() && !types.containsKey(c)) {
                    out.add("field " + id + ": currency is a code (USD) or the id of the field holding it, not '" + c + "'");
                }
                if (fm.get("default") instanceof String d && d.startsWith("=")) {
                    expr(d.substring(1), types.keySet(), "field " + id + ": default", out);
                }
            }
        }
        Object key = m.get("key");
        if (key != null && !types.containsKey(key.toString())) {
            out.add("'form.key' names one of the form's fields, not '" + key + "'");
        }
        if (edit != null && key == null) {
            out.add("a form that edits records names the field that identifies one: key: <field id>");
        }
        if (m.get("rules") != null) {
            if (!(m.get("rules") instanceof List<?> rl)) {
                out.add("'form.rules' is a list of { rule, message, severity }");
            } else {
                for (Object r : rl) {
                    rule(r, screen ? withScreen(types.keySet()) : types.keySet(), out);
                }
            }
        }
        if (m.get("save") != null) {
            save(m.get("save"), create != null, out);
            stampBinds(m.get("save"), m.get("fields"), out);
        }
        if (m.get("hints") != null) {
            if (!(m.get("hints") instanceof List<?> hl)) {
                out.add("'form.hints' is a list of { label, value, of, fmt, step }");
            } else {
                for (Object h : hl) {
                    hint(h, screen ? withScreen(types.keySet()) : types.keySet(), steps, out);
                }
            }
        }
        return out;
    }

    /**
     * What is wrong with a rule's or a field's {@code when} of language level 1.10 (SPEC 2.18.6: an expression over the fields and the
     * screen, read as a rule is; in a flow also {@code flow.<name>}), in words; null when it reads.
     */
    public static String whenProblem(String text, Set<String> fields, boolean flow) {
        Set<String> names = withScreen(fields);
        if (flow) {
            names.add("flow");
        }
        List<String> out = new ArrayList<>();
        expr(text, names, "when", out);
        return out.isEmpty() ? null : out.get(0);
    }

    /** The fields' names and the screen's first names: what a rule of 1.10 reads. */
    private static Set<String> withScreen(Set<String> fields) {
        Set<String> out = new LinkedHashSet<>(fields);
        out.addAll(SCREEN_NAMES);
        return out;
    }

    private static void save(Object raw, boolean hasNew, List<String> out) {
        if (!(raw instanceof Map<?, ?> m)) {
            out.add("'form.save' is a mapping: { target: overlay|owned|source, command, create, approval, reason }");
            return;
        }
        unknown(m, SAVE, "form.save", out);
        Object target = m.get("target");
        if (target == null || !Save.TARGETS.contains(target.toString())) {
            out.add("'form.save.target' is overlay (a correction kept beside the source's value), owned (the server is the record's system of record) or source (a connector's writes: command), not '"
                    + target + "'");
        }
        for (String k : List.of("kind", "connector", "command", "create")) {
            if (m.get(k) != null && !NAME.matcher(m.get(k).toString()).matches()) {
                out.add("'form.save." + k + "' is a name in lower case, digits and -, not '" + m.get(k) + "'");
            }
        }
        if ("source".equals(String.valueOf(target)) && m.get("command") == null) {
            out.add("'form.save.command' names the connector's writes: command that amends a record (target: source)");
        }
        if ("source".equals(String.valueOf(target)) && hasNew && m.get("create") == null) {
            out.add("'form.save.create' names the connector's writes: command that creates a record: this form starts new ones (new: drawer)");
        }
        Object approval = m.get("approval");
        if (approval != null && approvals(approval.toString()) < 0) {
            out.add("'form.save.approval' is none, one or two, not '" + approval + "'");
        }
        Object reason = m.get("reason");
        if (reason != null && !List.of("required", "optional").contains(reason.toString())) {
            out.add("'form.save.reason' is required or optional, not '" + reason + "'");
        }
        Object stamp = m.get("stamp");
        if (stamp != null) {
            if (!(stamp instanceof Map<?, ?> sm) || sm.isEmpty()) {
                out.add("'form.save.stamp' is a mapping: { by: <record field>, at: <record field>, status: { field, value } } (who approved, when, the status it gives)");
            } else {
                unknown(sm, STAMP, "form.save.stamp", out);
                for (String k : List.of("by", "at")) {
                    if (sm.get(k) != null && !BIND.matcher(sm.get(k).toString()).matches()) {
                        out.add("'form.save.stamp." + k + "' names the record's field (APPROVED_BY), not '" + sm.get(k) + "'");
                    }
                }
                if (sm.get("by") != null && sm.get("by").equals(sm.get("at"))) {
                    out.add("'form.save.stamp' names two fields: by and at cannot be the same field");
                }
                Object status = sm.get("status");
                if (status != null) {
                    if (!(status instanceof Map<?, ?> st)) {
                        out.add("'form.save.stamp.status' is a mapping: { field: <record field>, value: <the status an approval gives> }");
                    } else {
                        unknown(st, STAMP_STATUS, "form.save.stamp.status", out);
                        Object field = st.get("field");
                        Object value = st.get("value");
                        if (field == null || !BIND.matcher(field.toString()).matches()) {
                            out.add("'form.save.stamp.status.field' names the record's field (STATUS), not '" + field + "'");
                        } else if (field.equals(sm.get("by")) || field.equals(sm.get("at"))) {
                            out.add("'form.save.stamp.status.field' is its own field: not the by or at field");
                        }
                        if (!(value instanceof String text) || text.isBlank()) {
                            out.add("'form.save.stamp.status.value' is the status an approval gives, as text (APPROVED; quote a number or true: '1'), not '"
                                    + value + "'");
                        }
                    }
                }
                if (approval == null || approvals(approval.toString()) <= 0) {
                    out.add("'form.save.stamp' records who approved: it needs approval: one or two (this form's changes need none)");
                }
            }
        }
    }

    /** A form field bound to a stamp field is refused: the host sets those from the approvals, never a person. */
    private static void stampBinds(Object save, Object fields, List<String> out) {
        if (!(save instanceof Map<?, ?> sv) || !(sv.get("stamp") instanceof Map<?, ?> sm) || !(fields instanceof List<?> fl)) {
            return;
        }
        Set<String> stamped = new LinkedHashSet<>();
        for (String k : List.of("by", "at")) {
            if (sm.get(k) != null) {
                stamped.add(sm.get(k).toString());
            }
        }
        if (sm.get("status") instanceof Map<?, ?> st && st.get("field") != null) {
            stamped.add(st.get("field").toString());           // the status an approval gives: never sent by a client
        }
        for (Object f : fl) {
            if (f instanceof Map<?, ?> fm && fm.get("id") != null) {
                String bind = fm.get("bind") != null ? fm.get("bind").toString() : fm.get("id").toString();
                if (stamped.contains(bind)) {
                    out.add("field " + fm.get("id") + ": " + bind + " is set by the server when the change is approved (form.save.stamp): no field may edit it");
                }
            }
        }
    }

    /** {@code none}, {@code one} or {@code two} (also {@code four-eyes} for one) as a number; -1 when it is none of them. */
    static int approvals(String v) {
        return switch (v) {
            case "none", "0" -> 0;
            case "one", "1", "four-eyes" -> 1;
            case "two", "2" -> 2;
            default -> -1;
        };
    }

    private static void field(Object f, Set<String> steps, Map<String, String> types, List<String> out, boolean level14, boolean standalone) {
        if (!(f instanceof Map<?, ?> m) || !(m.get("id") instanceof String id) || !ID.matcher(id).matches()) {
            out.add("a field is { id: <lower_snake>, label, type }: the id is lower case, letters, digits and _");
            return;
        }
        unknown(m, level14 ? FIELD_14 : FIELD, "field " + id, out);
        String type = m.get("type") == null ? "text" : m.get("type").toString();
        if (!types(level14).contains(type)) {
            out.add("field " + id + ": type is one of " + String.join(", ", types(level14)) + ", not '" + type + "'");
        }
        if (level14) {
            fields14(id, type, m, out);
            if (m.get("initial") != null) {                  // SPEC 2.11.21: the starting value of a form panel's field, read from the screen
                if (!standalone) {
                    out.add("field " + id + ": initial is for a form panel's fields (a table's form starts from the row)");
                } else if (!(m.get("initial") instanceof String || m.get("initial") instanceof Number || m.get("initial") instanceof Boolean)) {
                    out.add("field " + id + ": initial is an expression over the screen ($.name, state.x) or a literal");
                }
            }
        }
        if (types.put(id, type) != null) {
            out.add("field '" + id + "' is named twice");
        }
        if (m.get("bind") != null && !BIND.matcher(m.get("bind").toString()).matches()) {
            out.add("field " + id + ": bind names the record's field (COUNTERPARTY), not '" + m.get("bind") + "'");
        }
        for (String b : List.of("required", "readonly", "new")) {
            if (m.containsKey(b) && !(m.get(b) instanceof Boolean)) {
                out.add("field " + id + ": " + b + " is true or false");
            }
        }
        boolean numeric = type.equals("number") || type.equals("money");
        for (String lim : List.of("min", "max")) {
            Object v = m.get(lim);
            if (v == null) {
                continue;
            }
            if (type.equals("checklist")) {
                if (!(v instanceof Long || v instanceof Integer) || ((Number) v).longValue() < 0) {
                    out.add("field " + id + ": " + lim + " is how many choices, a whole number");
                }
            } else if (numeric && !(v instanceof Number)) {
                out.add("field " + id + ": " + lim + " is a number");
            } else if (type.equals("date") && !(v.toString().equals("today") || isDate(v.toString()))) {
                out.add("field " + id + ": " + lim + " is a date (2026-12-31) or today");
            } else if (type.equals("datetime") && !(v.toString().equals("today") || dateTime(v.toString()) != null)) {
                out.add("field " + id + ": " + lim + " is a date and time (2026-12-31T17:00) or today");
            } else if (!numeric && !type.equals("date") && !type.equals("datetime")) {
                out.add("field " + id + ": " + lim + " applies to number, money, date and datetime fields");
            }
        }
        if (type.equals("money") && !(m.get("currency") instanceof String)) {
            out.add("field " + id + ": a money field names its currency: currency: USD, or the field holding it (currency: ccy)");
        } else if (!type.equals("money") && m.get("currency") != null) {
            out.add("field " + id + ": currency applies to money fields");
        }
        if (m.get("tz") != null) {
            if (!type.equals("datetime")) {
                out.add("field " + id + ": tz applies to datetime fields");
            } else if (!zone(m.get("tz").toString())) {
                out.add("field " + id + ": tz is a time zone (Europe/London, America/New_York, UTC), not '" + m.get("tz") + "'");
            }
        }
        Object def = m.get("default");
        if (def != null && !(def instanceof String || def instanceof Number || def instanceof Boolean)) {
            out.add("field " + id + ": default is a value, or =<expression> over the other fields (=notional * 0.01)");
        }
        if (m.get("pattern") != null) {
            try {
                SafeRegex.compile(m.get("pattern").toString(), false, PATTERN_LIMITS);   // the one regex engine (gate finding F3)
            } catch (RachanaException e) {
                out.add("field " + id + ": pattern is not a regular expression (" + e.words() + ")");
            }
        }
        int longest = type.equals("code") ? MAX_CODE : MAX_TEXT;
        if (m.get("max-length") != null && !(m.get("max-length") instanceof Number n && n.intValue() >= 1 && n.intValue() <= longest)) {
            out.add("field " + id + ": max-length is a whole number, 1 to " + longest);
        }
        roles(m.get("editable-by"), "field " + id + ": editable-by", out);
        if (m.get("step") != null && !steps.contains(m.get("step").toString())) {
            out.add("field " + id + ": step names one of form.steps, not '" + m.get("step") + "'");
        }
        Object opts = m.get("options");
        if (type.equals("enum") || type.equals("radio") || type.equals("checklist")) {
            if (!(opts instanceof List<?> l) || l.isEmpty()) {
                out.add("field " + id + ": " + (type.equals("enum") ? "an enum" : "a " + type) + " lists its options: [Pending, Validated] or [{ value, label }]");
            } else {
                for (Object o : l) {
                    if (!(o instanceof String || o instanceof Number || o instanceof Boolean || o instanceof Map<?, ?> om && om.get("value") != null)) {
                        out.add("field " + id + ": an option is a value or { value, label }");
                    }
                }
            }
        } else if (SOURCED.contains(type)) {
            boolean entity = type.equals("entity");
            if (!(opts instanceof Map<?, ?> lm)) {
                out.add(entity ? "field " + id + ": an entity field picks a record of a kind: options: { source: { pack, kind }, label, carry }"
                        : "field " + id + ": a lookup reads its options from a source: options: { source: { kind, where }, value, label, carry }");
            } else {
                unknown(lm, LOOKUP, "field " + id + " options", out);
                if (!(lm.get("source") instanceof Map<?, ?> sm) || !(sm.get("kind") instanceof String)) {
                    out.add("field " + id + ": options.source names a kind: { pack, kind, where }");
                } else {
                    unknown(sm, SOURCE, "field " + id + " options.source", out);
                    if (entity ? sm.get("where") != null && sm.get("search") != null : (sm.get("where") == null) == (sm.get("search") == null)) {
                        out.add("field " + id + ": options.source reads the entities a condition keeps (where) or a search (search): name one");
                    }
                }
                if (entity && lm.get("value") == null) {
                    // the entity's own id is kept
                } else if (!(lm.get("value") instanceof String v) || !BIND.matcher(v).matches()) {
                    out.add("field " + id + ": options.value names the field of each entity that is the value (COUNTERPARTY)");
                }
                if (lm.get("carry") != null && !(lm.get("carry") instanceof List<?>)) {
                    out.add("field " + id + ": options.carry lists the fields the hints read ([LIMIT, USED])");
                }
            }
        } else if (opts != null) {
            out.add("field " + id + ": options apply to " + (level14 ? "enum, radio, checklist" : "enum") + ", lookup and entity fields");
        }
    }

    /** The rules of the field types of level 1.4 (SPEC 2.11.13). */
    private static void fields14(String id, String type, Map<?, ?> m, List<String> out) {
        if (type.equals("password") && m.get("initial") != null) {
            out.add("field " + id + ": a password has no initial value (it is never written into a view)");
        }
        if (type.equals("password") && m.get("default") != null) {
            out.add("field " + id + ": a password has no default (it is never written into a view)");
        }
        if (type.equals("hidden")) {
            for (String k : List.of("required", "readonly", "placeholder", "editable-by")) {
                if (m.containsKey(k)) {
                    out.add("field " + id + ": a hidden field is never shown or entered: it takes no " + k);
                }
            }
        }
        Object accept = m.get("accept");
        if (accept != null) {
            if (!type.equals("file")) {
                out.add("field " + id + ": accept applies to file fields");
            } else if (!(accept instanceof List<?> l) || l.isEmpty() || l.size() > MAX_ACCEPT
                    || l.stream().anyMatch(a -> !(a instanceof String s) || !ACCEPT.matcher(s).matches())) {
                out.add("field " + id + ": accept lists 1 to " + MAX_ACCEPT + " media types (image/png) or endings (.csv)");
            }
        }
        Object language = m.get("language");
        if (language != null) {
            if (!type.equals("code")) {
                out.add("field " + id + ": language applies to code fields");
            } else if (!(language instanceof String s) || !LANGUAGE.matcher(s).matches()) {
                out.add("field " + id + ": language is a lower-case name (yaml, json, sql, python), not '" + language + "'");
            }
        }
    }

    private static void rule(Object r, Set<String> fields, List<String> out) {
        if (!(r instanceof Map<?, ?> m) || !(m.get("rule") instanceof String text) || !(m.get("message") instanceof String)) {
            out.add("a rule is { rule: <expression that must hold>, message: <what to do, in words>, severity: error|warn }");
            return;
        }
        unknown(m, RULE, "rule '" + text + "'", out);
        if (m.get("severity") != null && !List.of("error", "warn").contains(m.get("severity").toString())) {
            out.add("rule '" + text + "': severity is error (stops the draft) or warn (said, kept), not '" + m.get("severity") + "'");
        }
        expr(text, fields, "rule", out);
        if (m.get("fields") instanceof List<?> l) {
            for (Object f : l) {
                if (!fields.contains(String.valueOf(f))) {
                    out.add("rule '" + text + "': fields names the form's fields, not '" + f + "'");
                }
            }
        } else if (m.get("fields") != null) {
            out.add("rule '" + text + "': fields is a list of the fields the message is shown under");
        }
    }

    private static void hint(Object h, Set<String> fields, Set<String> steps, List<String> out) {
        if (!(h instanceof Map<?, ?> m) || !(m.get("label") instanceof String) || !(m.get("value") instanceof String v)) {
            out.add("a hint is { label, value: <expression>, of: <expression>, fmt, step }");
            return;
        }
        unknown(m, HINT, "hint " + m.get("label"), out);
        expr(v, fields, "hint", out);
        if (m.get("of") != null) {
            expr(m.get("of").toString(), fields, "hint", out);
        }
        if (m.get("step") != null && !steps.contains(m.get("step").toString())) {
            out.add("hint " + m.get("label") + ": step names one of form.steps, not '" + m.get("step") + "'");
        }
    }

    private static void expr(String text, Set<String> fields, String what, List<String> out) {
        boolean screen = fields.containsAll(SCREEN_NAMES);                   // a rule of 1.10 (withScreen): it may read the screen
        try {
            for (String n : (screen ? FormExpr.parseScreen(text) : FormExpr.parse(text)).names()) {
                if (!fields.contains(n)) {
                    out.add(what + " '" + text + "' reads '" + n + "', which is not a field of the form");
                }
            }
        } catch (IllegalArgumentException e) {
            out.add(what + " '" + text + "': " + e.getMessage());
        }
    }

    private static void roles(Object raw, String where, List<String> out) {
        if (raw == null) {
            return;
        }
        if (!(raw instanceof List<?> l) || l.stream().anyMatch(r -> !(r instanceof String s) || !ROLE.matcher(s).matches())) {
            out.add("'" + where + "' is a list of role names ([trader, risk-manager])");
        }
    }

    private static void unknown(Map<?, ?> m, Set<String> known, String where, List<String> out) {
        for (Object k : m.keySet()) {
            if (!known.contains(String.valueOf(k))) {
                out.add("'" + k + "' is not a key of " + where + " (it takes " + String.join(", ", new java.util.TreeSet<>(known)) + ")");
            }
        }
    }

    /** A date and time as written (2026-10-24T14:30, seconds optional), or null. */
    static LocalDateTime dateTime(String s) {
        try {
            return s.length() >= 16 && s.charAt(10) == 'T' ? LocalDateTime.parse(s) : null;
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static boolean zone(String z) {
        try {
            ZoneId.of(z);
            return true;
        } catch (java.time.DateTimeException e) {
            return false;
        }
    }

    /** An amount as people type it: 1,000,000, 1.5m, 250k, 2bn (a Number as it is); null when it does not read. */
    public static BigDecimal amount(Object v) {
        if (v instanceof Number) {
            return FormExpr.number(v);
        }
        if (v == null) {
            return null;
        }
        var m = AMOUNT.matcher(v.toString());
        if (!m.matches()) {
            return null;
        }
        BigDecimal x = new BigDecimal(m.group(1).replace(",", ""));
        String u = m.group(2) == null ? "" : m.group(2).toLowerCase(java.util.Locale.ROOT);
        return switch (u) {
            case "k" -> x.scaleByPowerOfTen(3);
            case "m", "mm" -> x.scaleByPowerOfTen(6);
            case "bn", "b" -> x.scaleByPowerOfTen(9);
            default -> x;
        };
    }

    static boolean isDate(String s) {
        try {
            LocalDate.parse(s);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    private static Form read(Map<?, ?> m) {
        List<Step> steps = new ArrayList<>();
        if (m.get("steps") instanceof List<?> l) {
            l.forEach(s -> steps.add(new Step(str(((Map<?, ?>) s).get("id")), str(((Map<?, ?>) s).get("label")))));
        }
        List<Field> fields = new ArrayList<>();
        for (Object o : (List<?>) m.get("fields")) {
            Map<?, ?> f = (Map<?, ?>) o;
            String type = f.get("type") == null ? "text" : f.get("type").toString();
            List<Option> options = new ArrayList<>();
            Lookup lookup = null;
            if (type.equals("enum") || type.equals("radio") || type.equals("checklist")) {
                for (Object op : (List<?>) f.get("options")) {
                    options.add(op instanceof Map<?, ?> om ? new Option(str(om.get("value")), om.get("label") == null ? str(om.get("value")) : str(om.get("label")))
                            : new Option(str(op), str(op)));
                }
            } else if (SOURCED.contains(type)) {
                Map<?, ?> lm = (Map<?, ?>) f.get("options");
                Map<?, ?> sm = (Map<?, ?>) lm.get("source");
                int limit = sm.get("limit") instanceof Number n ? Math.max(1, Math.min(Wiring.Source.MAX_LIMIT, n.intValue())) : Wiring.Source.MAX_LIMIT;
                Wiring.Source src = new Wiring.Source(str(sm.get("pack")), str(sm.get("kind")), null, str(sm.get("where")), str(sm.get("search")), limit, null);
                lookup = new Lookup(src, str(lm.get("value")), lm.get("label") == null ? str(lm.get("value")) : str(lm.get("label")), strs(lm.get("carry")));
            }
            Integer maxLength = f.get("max-length") instanceof Number n ? n.intValue() : null;
            fields.add(new Field(str(f.get("id")), f.get("label") == null ? str(f.get("id")) : str(f.get("label")), type, str(f.get("bind")),
                    Boolean.TRUE.equals(f.get("required")), f.get("min"), f.get("max"), str(f.get("pattern")), maxLength, options, lookup,
                    strs(f.get("editable-by")), Boolean.TRUE.equals(f.get("readonly")), str(f.get("reason")), str(f.get("step")),
                    str(f.get("placeholder")), str(f.get("fmt")), !Boolean.FALSE.equals(f.get("new")), str(f.get("currency")), str(f.get("tz")),
                    f.get("default")));
        }
        List<Rule> rules = new ArrayList<>();
        if (m.get("rules") instanceof List<?> l) {
            for (Object o : l) {
                Map<?, ?> r = (Map<?, ?>) o;
                rules.add(new Rule(FormExpr.parseScreen(str(r.get("rule"))), str(r.get("message")), r.get("severity") == null ? "error" : str(r.get("severity")),
                        strs(r.get("fields"))));
            }
        }
        List<Hint> hints = new ArrayList<>();
        if (m.get("hints") instanceof List<?> l) {
            for (Object o : l) {
                Map<?, ?> h = (Map<?, ?>) o;
                hints.add(new Hint(str(h.get("label")), FormExpr.parse(str(h.get("value"))), h.get("of") == null ? null : FormExpr.parse(str(h.get("of"))),
                        str(h.get("fmt")), str(h.get("step"))));
            }
        }
        Save save = null;
        if (m.get("save") instanceof Map<?, ?> sv) {
            Stamp stamp = null;
            if (sv.get("stamp") instanceof Map<?, ?> sm) {
                Map<?, ?> st = sm.get("status") instanceof Map<?, ?> x ? x : Map.of();
                stamp = new Stamp(str(sm.get("by")), str(sm.get("at")), str(st.get("field")), str(st.get("value")));
            }
            save = new Save(str(sv.get("kind")), str(sv.get("target")), str(sv.get("connector")), str(sv.get("command")), str(sv.get("create")),
                    sv.get("approval") == null ? 0 : Math.max(0, approvals(sv.get("approval").toString())), "required".equals(str(sv.get("reason"))), stamp);
        }
        return new Form(str(m.get("title")), str(m.get("key")), str(m.get("edit")), str(m.get("new")), str(m.get("new-label")), strs(m.get("roles")),
                steps, fields, rules, hints, save);
    }

    private static String str(Object o) {
        return o == null ? null : o.toString();
    }

    private static List<String> strs(Object o) {
        return o instanceof List<?> l ? l.stream().map(String::valueOf).toList() : List.of();
    }

    // ---- checking values ----------------------------------------------------------------------------------------------------------

    /**
     * A new record's values with the defaults filled in where nothing was given: a written value as it is, an expression worked out
     * over the values (and the defaults before it). {@code fill} names the fields that may take a default (the ones the person may enter).
     */
    public Map<String, Object> withDefaults(Map<String, Object> values, Set<String> fill, LocalDate today) {
        Map<String, Object> out = new LinkedHashMap<>(values);
        Map<String, Object> typed = new LinkedHashMap<>();
        for (Field f : fields) {
            Object v = out.get(f.id());
            typed.put(f.id(), v == null || v.toString().isBlank() ? null : typed(f, v));
        }
        for (Field f : fields) {
            Object v = out.get(f.id());
            if (f.defaultValue() == null || !fill.contains(f.id()) || v != null && !v.toString().isBlank()) {
                continue;
            }
            FormExpr e = f.defaultExpr();
            Object d = e == null ? f.defaultValue() : e.eval(typed, today);
            if (d == null || d.toString().isBlank()) {
                continue;
            }
            if (d instanceof BigDecimal b) {
                d = b.setScale(Math.min(Math.max(b.scale(), 0), 6), java.math.RoundingMode.HALF_UP).stripTrailingZeros();
            }
            out.put(f.id(), d);
            typed.put(f.id(), typed(f, d));
        }
        return out;
    }

    /** The field of this id. */
    public Optional<Field> field(String id) {
        return fields.stream().filter(f -> f.id().equals(id)).findFirst();
    }

    /** Whether a person with these roles may edit the field (masks aside): not read-only, and a role it names when it names any. */
    public boolean editableBy(Field f, List<String> held) {
        return !f.readonly() && allowed(f, held);
    }

    /**
     * Whether a person with these roles may give the field a value in a new record (the drawer): a read-only field is one a record
     * keeps once it exists, so a new record may set it when the drawer asks for it ({@code new}, default true).
     */
    public boolean enterableBy(Field f, List<String> held) {
        return f.onNew() && allowed(f, held);
    }

    private boolean allowed(Field f, List<String> held) {
        List<String> who = f.editableBy().isEmpty() ? roles : f.editableBy();
        return who.isEmpty() || held.contains("*") || held.stream().anyMatch(who::contains);
    }

    /**
     * Checks one record's values as the server does (the browser runs the same checks): each value's type, required, min and max,
     * pattern, length and options, then every rule. {@code checked} names the fields whose own checks run (the ones the person may
     * edit); the rules read every value given. Values come as JSON reads them: text, numbers, true or false.
     */
    public List<Issue> check(Map<String, Object> values, Set<String> checked, LocalDate today) {
        List<Issue> out = new ArrayList<>();
        Map<String, Object> typed = new LinkedHashMap<>();
        for (Field f : fields) {
            Object v = values.get(f.id());
            boolean blank = v == null || v.toString().isBlank() || v instanceof List<?> l && l.isEmpty();
            if (!checked.contains(f.id())) {
                typed.put(f.id(), blank ? null : typed(f, v));
                continue;
            }
            if (blank) {
                if (f.required()) {
                    out.add(new Issue(f.id(), f.label() + " is required", "error"));
                }
                continue;
            }
            Object t = typed(f, v);
            typed.put(f.id(), t);
            String why = valueProblem(f, v, t, today);
            if (why != null) {
                out.add(new Issue(f.id(), why, "error"));
            }
        }
        for (Rule r : rules) {
            if (!r.rule().holds(typed, today)) {
                out.add(new Issue(r.fields().isEmpty() ? null : r.fields().get(0), r.message(), r.severity()));
            }
        }
        return out;
    }

    private static Object typed(Field f, Object v) {
        return switch (f.type()) {
            case "number", "money" -> amount(v);
            case "bool" -> v instanceof Boolean b ? b : Boolean.valueOf("true".equalsIgnoreCase(v.toString()));
            case "checklist" -> v instanceof List<?> l ? l.stream().map(String::valueOf).toList() : List.of(v.toString());
            default -> v.toString();
        };
    }

    private String valueProblem(Field f, Object raw, Object t, LocalDate today) {
        String s = raw.toString();
        switch (f.type()) {
            case "number", "money" -> {
                if (!(t instanceof BigDecimal n)) {
                    return f.label() + (f.type().equals("money") ? " is an amount (1,000,000, 1.5m or 250k)" : " is a number");
                }
                BigDecimal min = FormExpr.number(f.min());
                BigDecimal max = FormExpr.number(f.max());
                if (min != null && n.compareTo(min) < 0) {
                    return f.label() + " is at least " + plain(min);
                }
                if (max != null && n.compareTo(max) > 0) {
                    return f.label() + " is at most " + plain(max);
                }
            }
            case "date" -> {
                if (!isDate(s)) {
                    return f.label() + " is a date (2026-12-31)";
                }
                String min = dateLimit(f.min(), today);
                String max = dateLimit(f.max(), today);
                if (min != null && s.compareTo(min) < 0) {
                    return f.label() + " is on or after " + min;
                }
                if (max != null && s.compareTo(max) > 0) {
                    return f.label() + " is on or before " + max;
                }
            }
            case "datetime" -> {
                LocalDateTime at = dateTime(s);
                if (at == null) {
                    return f.label() + " is a date and time (2026-12-31T17:00)";
                }
                String min = dateLimit(f.min(), today);
                String max = dateLimit(f.max(), today);
                if (min != null && at.isBefore(min.length() == 10 ? LocalDate.parse(min).atStartOfDay() : dateTime(min))) {
                    return f.label() + " is on or after " + min.replace('T', ' ') + " " + f.zone();
                }
                if (max != null && at.isAfter(max.length() == 10 ? LocalDate.parse(max).atStartOfDay() : dateTime(max))) {
                    return f.label() + " is on or before " + max.replace('T', ' ') + " " + f.zone();
                }
            }
            case "bool" -> {
                if (!(raw instanceof Boolean) && !s.equalsIgnoreCase("true") && !s.equalsIgnoreCase("false")) {
                    return f.label() + " is yes or no";
                }
            }
            case "checklist" -> {
                List<?> chosen = t instanceof List<?> l ? l : List.of();
                for (Object c : chosen) {
                    if (f.options().stream().noneMatch(o -> o.value().equals(String.valueOf(c)))) {
                        return f.label() + " are some of " + String.join(", ", f.options().stream().map(Option::label).toList());
                    }
                }
                BigDecimal min = FormExpr.number(f.min());
                BigDecimal max = FormExpr.number(f.max());
                if (min != null && chosen.size() < min.intValue()) {
                    return f.label() + ": choose at least " + plain(min);
                }
                if (max != null && chosen.size() > max.intValue()) {
                    return f.label() + ": choose at most " + plain(max);
                }
                return null;
            }
            case "enum", "radio" -> {
                if (f.options().stream().noneMatch(o -> o.value().equals(s))) {
                    return f.label() + " is one of " + String.join(", ", f.options().stream().map(Option::label).toList());
                }
            }
            default -> { }
        }
        int max = f.maxLength() != null ? f.maxLength() : "code".equals(f.type()) ? MAX_CODE : MAX_TEXT;
        if (s.length() > max) {
            return f.label() + " is at most " + max + " characters";
        }
        if (f.pattern() != null && !SafeRegex.compile(f.pattern(), false, PATTERN_LIMITS).matches(s)) {
            return f.label() + " is not in the expected form";
        }
        return null;
    }

    private static String dateLimit(Object v, LocalDate today) {
        if (v == null) {
            return null;
        }
        return v.toString().equals("today") ? (today == null ? null : today.toString()) : v.toString();
    }

    private static String plain(BigDecimal d) {
        return NumberText.group(d.setScale(6, java.math.RoundingMode.HALF_UP).toPlainString()).replaceAll("\\.?0+$", "");
    }
}
