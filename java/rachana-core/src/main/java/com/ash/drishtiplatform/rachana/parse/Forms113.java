/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.app.ActionContracts;
import com.ash.drishtiplatform.rachana.model.AppKeys113;
import com.ash.drishtiplatform.rachana.model.PanelKind;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * What level 1.13 adds to a form's fields (SPEC 2.21.4, 2.21.7, 2.21.8) and to a table's or grid's {@code form:} (2.21.6), read where the
 * text is (each problem at its own node): below 1.13 each such word is {@code RCH-2008}; at 1.13 the field type {@code rows}
 * ({@code RCH-2336}) and a field's {@code check:} ({@code RCH-2337}, {@code RCH-2331}, {@code RCH-2332}). A form with a problem here is
 * left out, so the form's own grammar never reads it twice (one node, one code). {@link #strip} gives the form's grammar the form without
 * these words.
 */
final class Forms113 {

    private Forms113() {}

    /** The field keys of level 1.13 (beside a {@code rows} field's own): {@code check}, {@code upload}, {@code multiple}. */
    static final List<String> FIELD_KEYS = List.of(AppKeys113.CHECK, "upload", "multiple");

    /** False when the form has a problem of level 1.13 (reported). */
    static boolean check(PNode form, PanelKind kind, String level, Function<String, String> levelWords, Forms110.Report report) {
        if (form == null || !form.isMap()) {
            return true;
        }
        int[] bad = {0};
        Forms110.Report r = (code, message, at) -> {
            bad[0]++;
            report.problem(code, message, at);
        };
        boolean at113 = AppKeys113.at(level);
        PNode fields = form.map().get("fields");
        if (!at113) {
            if (form.map().get("bulk") != null) {
                r.problem("RCH-2008", "'form.bulk' needs Rachana " + AppKeys113.SINCE + "; " + levelWords.apply(AppKeys113.SINCE), form.map().get("bulk"));
            }
            for (PNode f : list(fields)) {
                if (!f.isMap()) {
                    continue;
                }
                PNode type = f.map().get("type");
                if (type != null && AppKeys113.ROWS.equals(type.text())) {
                    r.problem("RCH-2008", "the field type rows needs Rachana " + AppKeys113.SINCE + "; " + levelWords.apply(AppKeys113.SINCE), type);
                    continue;
                }
                for (String k : FIELD_KEYS) {
                    if (f.map().get(k) != null) {
                        r.problem("RCH-2008", "a field's " + k + " needs Rachana " + AppKeys113.SINCE + "; " + levelWords.apply(AppKeys113.SINCE), f.map().get(k));
                        break;
                    }
                }
            }
            return bad[0] == 0;
        }
        AppPage page = AppPage.current();
        if (!Bulk113.form(page, kind, form, r)) {
            return false;
        }
        boolean tableForm = kind == PanelKind.TABLE || kind == PanelKind.GRID;
        for (PNode f : list(fields)) {
            if (!f.isMap()) {
                continue;
            }
            String type = f.map().get("type") == null ? "text" : f.map().get("type").text();
            if (!Uploads113.field(page, type, f, r)) {
                continue;
            }
            if (AppKeys113.ROWS.equals(type)) {
                rows(f, tableForm, r);
            }
            PNode check = f.map().get(AppKeys113.CHECK);
            if (check != null) {
                check(page, type, check, passwordIds(fields), r);
            }
        }
        return bad[0] == 0;
    }

    /** A {@code rows} field (SPEC 2.21.7): {@code RCH-2336} for what cannot stand. */
    private static void rows(PNode f, boolean tableForm, Forms110.Report r) {
        String code = AppKeys113.ROWS_CODE;
        if (tableForm) {
            r.problem(code, "a rows field is not offered in a table's or a grid's form: the table is already rows", f);
            return;
        }
        for (Map.Entry<String, PNode> e : f.map().entrySet()) {
            if (List.of("options", "pattern", "max-length", "placeholder", "fmt", "currency", "tz", "default", "initial", "bind", "accept", "language", "upload",
                    "multiple", AppKeys113.CHECK).contains(e.getKey())) {
                r.problem(code, "a rows field takes fields, min, max, key and rules beside the common keys, not '" + e.getKey() + "'", e.getValue());
                return;
            }
        }
        PNode inner = f.map().get("fields");
        if (inner == null || !inner.isList() || inner.list().isEmpty() || inner.list().size() > AppKeys113.ROWS_MAX_FIELDS) {
            r.problem(code, "a rows field lists the fields of each row: 1 to " + AppKeys113.ROWS_MAX_FIELDS + " form fields", inner == null ? f : inner);
            return;
        }
        Set<String> ids = new LinkedHashSet<>();
        for (PNode x : inner.list()) {
            String t = x.isMap() && x.map().get("type") != null ? x.map().get("type").text() : "text";
            if (!x.isMap() || x.map().get("id") == null) {
                r.problem(code, "a row's field is { id, label?, type }", x);
                return;
            }
            if (AppKeys113.ROWS_REFUSED_TYPES.contains(t)) {
                r.problem(code, "a row holds no " + t + " field (no rows, file, password, code or hidden field inside a rows field)", x);
                return;
            }
            for (String k : FIELD_KEYS) {
                if (x.map().get(k) != null) {
                    r.problem(code, "a row's field takes no " + k, x.map().get(k));
                    return;
                }
            }
            ids.add(x.map().get("id").text());
        }
        Integer max = AppKeys113.ROWS_MAX_DEFAULT;
        PNode mx = f.map().get("max");
        if (mx != null) {
            if (!(mx.value() instanceof Long l) || l < 1 || l > AppKeys113.ROWS_MAX) {
                r.problem(code, "a rows field's max is a whole number from 1 to " + AppKeys113.ROWS_MAX + ", not '" + mx.value() + "'", mx);
                return;
            }
            max = (int) (long) l;
        }
        PNode mn = f.map().get("min");
        if (mn != null && (!(mn.value() instanceof Long l) || l < 0 || l > max)) {
            r.problem(code, "a rows field's min is a whole number from 0 to its max (" + max + "), not '" + mn.value() + "'", mn);
            return;
        }
        PNode key = f.map().get("key");
        if (key != null && (key.text() == null || !ids.contains(key.text()))) {
            r.problem(code, "a rows field's key names one of its fields (" + String.join(", ", ids) + "), not '" + key.value() + "'", key);
            return;
        }
        PNode rules = f.map().get("rules");
        if (rules != null) {
            if (!rules.isList()) {
                r.problem(code, "a rows field's rules are a list of { rule, message, severity?, fields? } over one row", rules);
                return;
            }
            for (PNode x : rules.list()) {
                PNode rule = x.isMap() ? x.map().get("rule") : null;
                String why = rule == null || rule.text() == null ? "a row rule is { rule, message }" : com.ash.drishtiplatform.rachana.model.Form.whenProblem(rule.text(), ids, false);
                if (why != null) {
                    r.problem(code, "a row rule reads the fields of its row and the screen: " + why, rule == null ? x : rule);
                    return;
                }
            }
        }
    }

    /** A field's {@code check:} (SPEC 2.21.8). */
    private static void check(AppPage page, String type, PNode check, Set<String> passwords, Forms110.Report r) {
        String code = AppKeys113.CHECK_CODE;
        if (AppKeys113.CHECK_REFUSED_TYPES.contains(type)) {
            r.problem(code, "a " + type + " field takes no check: (a check is for a field the server can answer about while it is typed)", check);
            return;
        }
        if (!check.isMap()) {
            r.problem(code, "check is { action: <compute contract>, with?, every? }", check);
            return;
        }
        for (Map.Entry<String, PNode> e : check.map().entrySet()) {
            if (!AppKeys113.CHECK_KEYS.contains(e.getKey())) {
                r.problem(code, "check takes " + String.join(", ", AppKeys113.CHECK_KEYS) + ", not '" + e.getKey() + "'", e.getValue());
                return;
            }
        }
        PNode action = check.map().get("action");
        if (action == null || action.text() == null || !EffectsReader.ACTION.matcher(action.text()).matches()) {
            r.problem(code, "check names a compute contract in action (a dotted name)", action == null ? check : action);
            return;
        }
        if (page == null || !page.member()) {
            r.problem("RCH-2155", "check: names an action contract: it sits only in a page of an application (app:)", check);
            return;
        }
        if (page.app != null && !page.app.actions().contains(action.text())) {
            r.problem("RCH-2154", "the application does not list the action '" + action.text() + "'", action);
            return;
        }
        ActionContracts.Contract c = page.contracts == null ? null : page.contracts.get(action.text());
        if (c != null && c.upload()) {
            r.problem(AppKeys113.UPLOAD, "'" + action.text() + "' is an upload contract: it is the door of a file field, not a check", action);
            return;
        }
        if (c != null && c.job()) {
            r.problem(AppKeys113.NOT_A_JOB, "'" + action.text() + "' is a job: a check is answered at once by a compute contract", action);
            return;
        }
        if (c != null && (!c.compute() || !"record".equals(c.outputAs()) || c.output() == null || !"boolean".equals(c.output().get("ok"))
                || c.output().keySet().stream().anyMatch(k -> !"ok".equals(k) && !"message".equals(k))
                || c.output().get("message") != null && !"text".equals(c.output().get("message")))) {
            r.problem(code, "'" + action.text() + "' is not a check: a check's contract is a compute contract answering { ok: boolean, message?: text }", action);
            return;
        }
        PNode with = check.map().get("with");
        if (with != null) {
            if (!with.isMap()) {
                r.problem(code, "check's with maps the contract's inputs to expressions over the form's fields and the screen", with);
                return;
            }
            for (Map.Entry<String, PNode> e : with.map().entrySet()) {
                if (c != null && !c.input().containsKey(e.getKey())) {
                    r.problem(code, "'" + action.text() + "' takes " + String.join(", ", c.input().keySet()) + ", not '" + e.getKey() + "'", e.getValue());
                    return;
                }
                if (e.getValue().isScalar() && e.getValue().value() instanceof String t && readsName(t, passwords)) {
                    r.problem(AppKeys113.SECRET, "a check's with may not read a password: a password goes only to a secret input of the contract the form sends",
                            e.getValue());
                    return;
                }
            }
            if (c != null) {
                for (Map.Entry<String, ActionContracts.Input> in : c.input().entrySet()) {
                    if (in.getValue().required() && !with.map().containsKey(in.getKey())) {
                        r.problem(code, "check's with gives every input '" + action.text() + "' requires: " + in.getKey(), with);
                        return;
                    }
                }
            }
        } else if (c != null && c.input().values().stream().filter(ActionContracts.Input::required).count() > 1) {
            r.problem(code, "'" + action.text() + "' requires more than one input: name them in check's with", check);
            return;
        }
        PNode every = check.map().get("every");
        if (every != null && (!(every.value() instanceof Long l) || l < AppKeys113.CHECK_EVERY_MIN || l > AppKeys113.CHECK_EVERY_MAX)) {
            r.problem(code, "check's every is the least milliseconds between two checks, " + AppKeys113.CHECK_EVERY_MIN + " to " + AppKeys113.CHECK_EVERY_MAX
                    + ", not '" + every.value() + "'", every);
        }
    }

    private static Set<String> passwordIds(PNode fields) {
        Set<String> out = new LinkedHashSet<>();
        for (PNode f : list(fields)) {
            if (f.isMap() && f.map().get("id") != null && f.map().get("type") != null && "password".equals(f.map().get("type").text())) {
                out.add(f.map().get("id").text());
            }
        }
        return out;
    }

    /** Whether an expression's text names one of {@code names} as a bare name (a field of the form), outside a quoted text. */
    static boolean readsName(String text, Set<String> names) {
        if (names.isEmpty()) {
            return false;
        }
        StringBuilder outside = new StringBuilder();
        char quote = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                outside.append(' ');
                if (c == quote) {
                    quote = 0;
                }
            } else if (c == '\'' || c == '"') {
                quote = c;
                outside.append(' ');
            } else {
                outside.append(c);
            }
        }
        for (String n : names) {
            if (java.util.regex.Pattern.compile("(?<![A-Za-z0-9_.$@])" + java.util.regex.Pattern.quote(n) + "(?![A-Za-z0-9_(])").matcher(outside).find()) {
                return true;
            }
        }
        return false;
    }

    private static List<PNode> list(PNode n) {
        return n != null && n.isList() ? n.list() : List.of();
    }
}
