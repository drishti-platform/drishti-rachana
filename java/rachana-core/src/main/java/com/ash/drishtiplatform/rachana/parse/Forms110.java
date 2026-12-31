/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.SutraProblem;
import com.ash.drishtiplatform.rachana.app.ActionContracts;
import com.ash.drishtiplatform.rachana.model.AppKeys;
import com.ash.drishtiplatform.rachana.model.PanelKind;
import com.ash.drishtiplatform.rachana.model.SourceLocation;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * What language level 1.10 adds to a {@code form:} (SPEC 2.18.6, 2.18.7) and to a flow's form: a form's {@code action} and
 * {@code optimistic}, {@code form:} on a {@code grid}, a field's and a rule's {@code when}, rules that read the screen, and the field ids a
 * rule would read ambiguously. Below 1.10 each of these words is {@code RCH-2008}. The form's own grammar ({@link
 * com.ash.drishtiplatform.rachana.model.Form}) then checks the rest, without these words.
 */
final class Forms110 {

    private Forms110() {}

    /** Reports where the problems go: a node and its pointer. */
    interface Report {
        void problem(String code, String message, PNode at);
    }

    /**
     * The 1.10 words of {@code form} (a panel's {@code form:} or a flow's {@code flow:}) checked; false when one has a problem (reported).
     * {@code l110}: the Sutra is of 1.10 or later; {@code levelWords} says which level brings a name.
     */
    static boolean check(PNode form, PanelKind kind, Map<String, PNode> panel, boolean l110, Function<String, String> levelWords, Report report) {
        if (form == null || !form.isMap()) {
            return true;
        }
        int[] bad = {0};
        Report r = (code, message, at) -> {
            bad[0]++;
            report.problem(code, message, at);
        };
        Map<String, PNode> m = form.map();
        boolean flow = kind == PanelKind.FLOW;
        if (!l110) {
            if (kind == PanelKind.GRID) {
                r.problem("RCH-2008", "form: on a grid needs Rachana " + AppKeys.SINCE + "; " + levelWords.apply(AppKeys.SINCE), form);
                return false;
            }
            for (String k : List.of(AppKeys.ACTION, AppKeys.OPTIMISTIC)) {
                if (m.containsKey(k)) {
                    r.problem("RCH-2008", "'form." + k + "' needs Rachana " + AppKeys.SINCE + "; " + levelWords.apply(AppKeys.SINCE), m.get(k));
                }
            }
            eachWhen(m, (where, when) -> r.problem("RCH-2008", "'when' on a " + where + " needs Rachana " + AppKeys.SINCE + "; " + levelWords.apply(AppKeys.SINCE), when));
            return bad[0] == 0;
        }
        AppPage page = AppPage.current();
        PNode action = m.get(AppKeys.ACTION);
        if (action != null) {
            if (kind == PanelKind.FORM) {
                r.problem("RCH-2152", "a form panel sends with its on: submit (a flow with flow.action); form.action is a table's or a grid's form", action);
            } else {
                contract(page, action, flow ? "flow.action" : "form.action", r);
                if (!flow && page != null && page.at113 && page.member()) {
                    Secrets113.action(page, m, null);                         // level 1.13 (SPEC 2.21.3 rule 2): a table's or grid's form.action too
                }
            }
        }
        PNode optimistic = m.get(AppKeys.OPTIMISTIC);
        if (optimistic != null && !flow) {
            if (!(optimistic.value() instanceof Boolean)) {
                r.problem("RCH-2152", "optimistic is true or false", optimistic);
            } else if (action == null) {
                r.problem("RCH-2152", "optimistic says how a change to the form's action is drawn: it needs action", optimistic);
            }
        }
        if (kind == PanelKind.GRID && m.get("key") != null) {
            PNode rowKey = panel.get("rowKey");
            Object rk = rowKey == null ? null : rowKey.isList() && rowKey.list().size() == 1 ? rowKey.list().get(0).value() : rowKey.value();
            if (!String.valueOf(m.get("key").value()).equals(String.valueOf(rk))) {
                r.problem("RCH-2152", "a grid's form.key is its rowKey (" + (rk == null ? "none written" : rk) + "), not '" + m.get("key").value() + "'", m.get("key"));
            }
        }
        Set<String> fieldIds = new java.util.LinkedHashSet<>();
        if (m.get("fields") != null && m.get("fields").isList()) {
            m.get("fields").list().forEach(f -> {
                if (f.isMap() && f.map().get("id") != null && f.map().get("id").isScalar()) {
                    fieldIds.add(f.map().get("id").text());
                }
            });
        }
        if (m.get("fields") != null && m.get("fields").isList()) {
            for (PNode f : m.get("fields").list()) {
                if (!f.isMap()) {
                    continue;
                }
                PNode id = f.map().get("id");
                if (id != null && id.isScalar() && AppKeys.RESERVED_FIELDS.contains(id.text())) {
                    r.problem("RCH-2151", "a field of a form of Rachana " + AppKeys.SINCE + " is not called '" + id.text() + "': a rule reads " + id.text()
                            + " as the screen's (call it " + id.text() + "_value)", id);
                }
                PNode when = f.map().get(AppKeys.WHEN);
                if (when != null) {
                    PNode type = f.map().get("type");
                    if (type != null && "hidden".equals(type.text())) {
                        r.problem("RCH-2151", "a hidden field is never shown: it takes no when", when);
                    } else if (rowRead(when, "a field's when", r)) {
                        compiles(when, fieldIds, flow, r);
                    }
                }
            }
        }
        rules(m.get("rules"), fieldIds, flow, r);
        if (flow && m.get("steps") != null && m.get("steps").isList()) {
            m.get("steps").list().forEach(s -> {
                if (s.isMap()) {
                    rules(s.map().get("rules"), fieldIds, flow, r);
                }
            });
        }
        return bad[0] == 0;
    }

    private static void rules(PNode rules, Set<String> fieldIds, boolean flow, Report r) {
        if (rules == null || !rules.isList()) {
            return;
        }
        for (PNode x : rules.list()) {
            if (x.isMap()) {
                if (x.map().get("rule") != null) {
                    rowRead(x.map().get("rule"), "a rule", r);
                }
                if (x.map().get(AppKeys.WHEN) != null && rowRead(x.map().get(AppKeys.WHEN), "a rule's when", r)) {
                    compiles(x.map().get(AppKeys.WHEN), fieldIds, flow, r);
                }
            }
        }
    }

    /** A rule or a when that reads a row ({@code @}, {@code ^}, {@code #index}): {@code RCH-2151}. True when it reads no row. */
    private static boolean rowRead(PNode n, String what, Report r) {
        String text = n.isScalar() && n.value() != null ? String.valueOf(n.value()) : null;
        if (text == null) {
            r.problem("RCH-2012", what + " is an expression", n);
            return false;
        }
        if (readsRow(text)) {
            r.problem("RCH-2151", what + " reads the form's fields and the screen, never a row (@, ^, #index): '" + text + "'", n);
            return false;
        }
        return true;
    }

    /** A rule's or a field's {@code when} read as a rule is (SPEC 2.18.6): one that does not is {@code RCH-2101}, as every expression. */
    private static void compiles(PNode when, Set<String> fieldIds, boolean flow, Report r) {
        String why = com.ash.drishtiplatform.rachana.model.Form.whenProblem(String.valueOf(when.value()), fieldIds, flow);
        if (why != null) {
            r.problem("RCH-2101", why, when);
        }
    }

    /** Whether an expression's text reads a row: an {@code @}, {@code ^} or {@code #index} outside a quoted text. */
    static boolean readsRow(String text) {
        char quote = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                if (c == quote) {
                    quote = 0;
                }
            } else if (c == '\'' || c == '"') {
                quote = c;
            } else if (c == '@' || c == '^' || c == '#') {
                return true;
            }
        }
        return false;
    }

    /** {@code action} names a write contract the application lists (SPEC 2.18.9). */
    private static void contract(AppPage page, PNode action, String who, Report r) {
        String name = action.isScalar() ? action.text() : null;
        if (name == null || !EffectsReader.ACTION.matcher(name).matches()) {
            r.problem("RCH-2020", who + " names an action contract (a dotted name)", action);
            return;
        }
        if (page != null && page.member() && page.app != null && !page.app.actions().contains(name)) {
            r.problem("RCH-2154", "the application does not list the action '" + name + "'" + (page.app.actions().isEmpty() ? "" : " (it lists "
                    + String.join(", ", page.app.actions()) + ")"), action);
            return;
        }
        ActionContracts.Contract c = page == null || page.contracts == null ? null : page.contracts.get(name);
        if (c != null && c.upload()) {                                   // level 1.13 (SPEC 2.21.4)
            r.problem(com.ash.drishtiplatform.rachana.model.AppKeys113.UPLOAD, who + " names a write contract; '" + name + "' is an upload contract (a file field's door)", action);
            return;
        }
        if (c != null && c.job()) {                                      // level 1.13 (SPEC 2.21.2)
            r.problem(com.ash.drishtiplatform.rachana.model.AppKeys113.NOT_A_JOB, who + " names a write contract; '" + name + "' is a job, started by host:", action);
            return;
        }
        if (c != null && !c.write()) {
            r.problem("RCH-2154", who + " names a write contract; '" + name + "' is a compute contract (a what-if entry's)", action);
        }
    }

    private static void eachWhen(Map<String, PNode> m, java.util.function.BiConsumer<String, PNode> each) {
        if (m.get("fields") != null && m.get("fields").isList()) {
            m.get("fields").list().forEach(f -> {
                if (f.isMap() && f.map().get(AppKeys.WHEN) != null) {
                    each.accept("field", f.map().get(AppKeys.WHEN));
                }
            });
        }
        if (m.get("rules") != null && m.get("rules").isList()) {
            m.get("rules").list().forEach(f -> {
                if (f.isMap() && f.map().get(AppKeys.WHEN) != null) {
                    each.accept("rule", f.map().get(AppKeys.WHEN));
                }
            });
        }
    }

    /** {@code raw} (a written form, plain) without the words of 1.10, for the form's own grammar; a grid's form without its key and opening. */
    @SuppressWarnings("unchecked")
    static Object strip(Object raw, boolean grid) {
        return com.ash.drishtiplatform.rachana.model.Form.strip110(raw, grid);
    }

    static SutraProblem located(String file, String code, String message, PNode at, String path) {
        return new SutraProblem(code, "error", message, new SourceLocation(file, at.line(), at.column()), path, null);
    }
}
