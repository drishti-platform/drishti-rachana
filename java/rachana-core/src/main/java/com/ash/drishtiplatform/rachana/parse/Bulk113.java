/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.app.ActionContracts;
import com.ash.drishtiplatform.rachana.model.AppKeys113;
import com.ash.drishtiplatform.rachana.model.PanelKind;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Bulk changes at level 1.13 (SPEC 2.21.6): a table's or grid's {@code form.bulk} (edited cells sent together) and {@code each:} as a
 * {@code records} input's value in a {@code host:}'s {@code with:} (selected rows sent as records). {@code RCH-2335} for what cannot
 * stand, {@code RCH-2331} a job named by {@code bulk}.
 */
final class Bulk113 {

    private Bulk113() {}

    static final String KEY = "bulk";
    static final String EACH = "each";
    /** The view's {@code PanelView.form.bulkMax}: the records input's {@code max}, added to the form as compiled. */
    static final String MAX = "bulkMax";
    /** The view's {@code PanelView.form.bulkInput}: the name of the contract's records input. */
    static final String INPUT = "bulkInput";

    /** The records input of a bulk contract: its name, or null when the contract cannot take a bulk save (the reason in {@code why[0]}). */
    static String recordsInput(ActionContracts.Contract c, String[] why) {
        List<String> records = c.inputsOf("records");
        if (!c.write() || records.size() != 1) {
            why[0] = "a bulk save goes to a write contract with exactly one records input";
            return null;
        }
        for (Map.Entry<String, ActionContracts.Input> e : c.input().entrySet()) {
            if (!e.getKey().equals(records.get(0)) && e.getValue().required()) {
                why[0] = "a bulk contract requires no input beside its records (it requires " + e.getKey() + ")";
                return null;
            }
        }
        ActionContracts.Input in = c.input().get(records.get(0));
        if (in.of() == null || in.of().get("key") == null || in.of().get("values") == null || !"record".equals(in.of().get("values").type())) {
            why[0] = "a bulk save sends records { key, values, version? }: the input's of declares key and values (record)";
            return null;
        }
        if (in.max() != null && in.max() > AppKeys113.RECORDS_CEILING) {
            why[0] = "a records input carries at most " + AppKeys113.RECORDS_CEILING + " records";
            return null;
        }
        return records.get(0);
    }

    /** A form's {@code bulk} at 1.13 (SPEC 2.21.6 (a)); {@code form} the form's mapping. False when it cannot stand (reported). */
    static boolean form(AppPage page, PanelKind kind, PNode form, Forms110.Report r) {
        Map<String, PNode> m = form.map();
        PNode bulk = m.get(KEY);
        if (m.get(MAX) != null) {
            r.problem("RCH-2058", "a form has no key '" + MAX + "' (the compiler gives the view the records input's max)", m.get(MAX));
            return false;
        }
        if (bulk == null) {
            return true;
        }
        String code = AppKeys113.BULK;
        if (kind != PanelKind.TABLE && kind != PanelKind.GRID) {
            r.problem(code, "form.bulk sends a table's or a grid's edited cells: a " + (kind == null ? "panel" : kind.id()) + " has none", bulk);
            return false;
        }
        if (m.get("edit") == null || !"cells".equals(m.get("edit").text())) {
            r.problem(code, "form.bulk gathers edited cells: the form says edit: cells", bulk);
            return false;
        }
        if (bulk.text() == null || !EffectsReader.ACTION.matcher(bulk.text()).matches()) {
            r.problem(code, "form.bulk names a write contract (a dotted name)", bulk);
            return false;
        }
        if (page == null || !page.member()) {
            r.problem("RCH-2155", "form.bulk names an action contract: it sits only in a page of an application (app:)", bulk);
            return false;
        }
        if (page.app != null && !page.app.actions().contains(bulk.text())) {
            r.problem("RCH-2154", "the application does not list the action '" + bulk.text() + "'", bulk);
            return false;
        }
        ActionContracts.Contract c = page.contracts == null ? null : page.contracts.get(bulk.text());
        if (c != null && c.job()) {
            r.problem(AppKeys113.NOT_A_JOB, "'" + bulk.text() + "' is a job: a bulk save goes to a write contract", bulk);
            return false;
        }
        String[] why = {null};
        if (c != null && recordsInput(c, why) == null) {
            r.problem(code, why[0] + "; '" + bulk.text() + "' is not one", bulk);
            return false;
        }
        if (m.get("new") != null && m.get(com.ash.drishtiplatform.rachana.model.AppKeys.ACTION) == null) {
            r.problem(code, "new: sends a new record through form.action: a form with only bulk offers no New", m.get("new"));
            return false;
        }
        return true;
    }

    /** The compiled form with {@code bulkMax} (the contract's records input's max) when it has a {@code bulk}. */
    @SuppressWarnings("unchecked")
    static Object withMax(Object written, AppPage page) {
        if (page == null || page.contracts == null || !(written instanceof Map<?, ?> form) || !(form.get(KEY) instanceof String b)
                || !(page.contracts.get(b) instanceof ActionContracts.Contract c)) {
            return written;
        }
        String in = recordsInput(c, new String[1]);
        if (in == null) {
            return written;
        }
        Map<String, Object> copy = new LinkedHashMap<>((Map<String, Object>) form);
        if (c.input().get(in).max() != null) {
            copy.put(MAX, c.input().get(in).max().intValue());
        }
        copy.put(INPUT, in);
        return copy;
    }

    /** An {@code each:} value as the view carries it: {@code {each, record}} as written, and {@code max}: the input's, never above 500 (500 when unknown). */
    @SuppressWarnings("unchecked")
    static Object eachView(AppPage page, String action, String input, Object written) {
        ActionContracts.Contract c = page == null || page.contracts == null ? null : page.contracts.get(action);
        ActionContracts.Input in = c == null ? null : c.input().get(input);
        if (!(written instanceof Map<?, ?> m)) {
            return written;
        }
        Map<String, Object> out = new LinkedHashMap<>((Map<String, Object>) m);
        out.put("max", in == null || in.max() == null ? AppKeys113.RECORDS_CEILING : (int) Math.min(in.max(), AppKeys113.RECORDS_CEILING));   // always a cap
        return out;
    }

    /** The panels of the page that allow several rows selected ({@code select: multi}). */
    static Set<String> multi(AppPage page) {
        Set<String> out = new LinkedHashSet<>();
        PNode panels = page.source != null && page.source.isMap() ? page.source.map().get("panels") : null;
        if (panels != null && panels.isList()) {
            for (PNode p : panels.list()) {
                if (p.isMap() && p.map().get("id") != null && p.map().get("select") != null && "multi".equals(p.map().get("select").text())) {
                    out.add(p.map().get("id").text());
                }
            }
        }
        return out;
    }

    /** The effects inside the page's actions that say {@code bulk: true} (1.3), by identity. */
    static Set<PNode> inBulkTrue(AppPage page) {
        Set<PNode> out = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        collect(page.source, out);
        return out;
    }

    private static void collect(PNode n, Set<PNode> out) {
        if (n == null) {
            return;
        }
        if (n.isMap()) {
            if (n.map().get("bulk") != null && Boolean.TRUE.equals(n.map().get("bulk").value()) && n.map().get("do") != null && n.map().get("do").isList()) {
                out.addAll(n.map().get("do").list());
            }
            n.map().values().forEach(v -> collect(v, out));
        } else if (n.isList()) {
            n.list().forEach(v -> collect(v, out));
        }
    }

    /** {@code host:} at 1.13 (SPEC 2.21.6 (b)): each {@code each:} value stands. False when not (reported). */
    static boolean host(AppPage page, PNode x) {
        PNode with = x.map().get("with");
        if (with == null || !with.isMap()) {
            return true;
        }
        PNode name = x.map().get("host");
        ActionContracts.Contract c = page.contracts == null || name == null ? null : page.contracts.get(name.text());
        String code = AppKeys113.BULK;
        for (Map.Entry<String, PNode> e : with.map().entrySet()) {
            PNode v = e.getValue();
            if (!v.isMap() || v.map().get(EACH) == null) {
                continue;
            }
            ActionContracts.Input in = c == null ? null : c.input().get(e.getKey());
            if (c != null && (in == null || !"records".equals(in.type()))) {
                page.problem(code, "each: is the value of a records input; " + e.getKey() + " is " + (in == null ? "not an input of " + name.text() : "a " + in.type() + " input"), v);
                return false;
            }
            if (in != null && (in.max() == null || in.max() > AppKeys113.RECORDS_CEILING)) {
                page.problem(code, "each: sends at most " + AppKeys113.RECORDS_CEILING + " records: the records input " + e.getKey() + " says its max (at most "
                        + AppKeys113.RECORDS_CEILING + ")" + (in.max() == null ? "; it says none" : "; it says " + in.max().intValue()), v);
                return false;
            }
            if (page.trigger != null) {
                page.problem(code, "each: sends the selected rows of a panel when the reader presses an action: it stands in an action's do, not in the "
                        + page.trigger + " list", v);
                return false;
            }
            if (inBulkTrue(page).contains(x)) {
                page.problem(code, "an action with bulk: true sends the selected keys to a host action: it does not also send records with each:", v);
                return false;
            }
            for (String k : v.map().keySet()) {
                if (!EACH.equals(k) && !"record".equals(k)) {
                    page.problem(code, "each: takes each and record, not '" + k + "'", v.map().get(k));
                    return false;
                }
            }
            PNode each = v.map().get(EACH);
            if (each.text() == null || !multi(page).contains(each.text())) {
                page.problem(code, "each names a panel of the page with select: multi" + (multi(page).isEmpty() ? " (the page has none)" : " (" + String.join(", ", multi(page)) + ")"), each);
                return false;
            }
            PNode record = v.map().get("record");
            if (record == null || !record.isMap() || record.map().isEmpty()) {
                page.problem(code, "each: gives record, each field of the input's of to an expression over the selected row (@)", record == null ? v : record);
                return false;
            }
            if (in != null && in.of() != null) {
                for (Map.Entry<String, PNode> f : record.map().entrySet()) {
                    if (!in.of().containsKey(f.getKey())) {
                        page.problem(code, "the records of " + e.getKey() + " carry " + String.join(", ", in.of().keySet()) + ", not '" + f.getKey() + "'", f.getValue());
                        return false;
                    }
                }
                List<String> missing = new ArrayList<>();
                in.of().forEach((k, i) -> {
                    if (i.required() && !record.map().containsKey(k)) {
                        missing.add(k);
                    }
                });
                if (!missing.isEmpty()) {
                    page.problem(code, "each record gives every field the input requires: " + String.join(", ", missing), record);
                    return false;
                }
            }
        }
        return true;
    }
}
