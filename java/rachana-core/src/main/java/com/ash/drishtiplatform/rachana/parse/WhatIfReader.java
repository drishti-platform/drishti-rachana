/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.app.ActionContracts;
import com.ash.drishtiplatform.rachana.model.AppKeys;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * A what-if entry of {@code data:} (SPEC 2.18.8, language level 1.10): {@code what-if} names a compute contract, {@code inputs} its inputs as
 * expressions over the screen, {@code as}, {@code preview} (an estimate the painter draws over the last answer's row and the new inputs) and
 * {@code every}. Codes: {@code RCH-2153} an entry that cannot stand, {@code RCH-2154} a contract the application does not list,
 * {@code RCH-2073} a second source or {@code live}.
 */
public final class WhatIfReader {

    private WhatIfReader() {}

    /** What a page's what-if entry is: the contract, its inputs (name to expression), {@code as}, {@code every} and the preview's expressions. */
    public record WhatIf(String action, Map<String, String> inputs, String as, int every, Map<String, String> preview) {}

    private static final Pattern OUTSIDE = Pattern.compile("(^|[^A-Za-z0-9_.@])(ctl|state|args|app)\\.|\\$");

    /** The entry {@code name} read (null when it has a problem, reported at its node through {@code page}). */
    static WhatIf read(AppPage page, String name, PNode n) {
        Map<String, PNode> m = n.map();
        int before = page.problems.size();
        for (String k : List.of("table", "url", "rows", "record", "live")) {
            if (m.containsKey(k)) {
                page.problem("RCH-2073", "live".equals(k) ? "a what-if entry is computed for the reader when an input changes: it is never live (data '" + name + "')"
                        : "data '" + name + "' is a what-if entry: it takes no other source (" + k + ")", n);
                return null;
            }
        }
        for (Map.Entry<String, PNode> e : m.entrySet()) {
            if (!AppKeys.WHAT_IF_KEYS.contains(e.getKey())) {
                page.problem("RCH-2011", "unknown key '" + e.getKey() + "' in the what-if entry '" + name + "'; it takes " + String.join(", ", AppKeys.WHAT_IF_KEYS), e.getValue());
            }
        }
        PNode w = m.get(AppKeys.WHAT_IF);
        String action = w.isScalar() ? w.text() : null;
        if (action == null || !EffectsReader.ACTION.matcher(action).matches()) {
            page.problem("RCH-2153", "what-if names a compute contract (a dotted name)", w);
            return null;
        }
        if (page.member() && page.app != null && !page.app.actions().contains(action)) {
            page.problem("RCH-2154", "the application does not list the action '" + action + "'" + (page.app.actions().isEmpty() ? "" : " (it lists "
                    + String.join(", ", page.app.actions()) + ")"), w);
            return null;
        }
        ActionContracts.Contract c = page.contracts == null ? null : page.contracts.get(action);
        if (c != null && c.upload()) {                                   // level 1.13 (SPEC 2.21.4)
            page.problem(com.ash.drishtiplatform.rachana.model.AppKeys113.UPLOAD, "what-if names a compute contract; '" + action + "' is an upload contract (a file field's door)", w);
            return null;
        }
        if (c != null && c.job()) {                                      // level 1.13 (SPEC 2.21.2)
            page.problem(com.ash.drishtiplatform.rachana.model.AppKeys113.NOT_A_JOB, "what-if names a compute contract; '" + action + "' is a job, started by host:", w);
            return null;
        }
        if (c == null || !c.compute()) {
            page.problem("RCH-2153", c == null ? "what-if names a compute contract the host offers; it has none called '" + action + "'"
                    : "what-if names a compute contract; '" + action + "' is a write contract (named by host:, form.action or flow.action)", w);
            return null;
        }
        PNode in = m.get("inputs");
        if (in == null || !in.isMap()) {
            page.problem("RCH-2153", "a what-if entry gives its inputs: { <input>: <expression over the screen> }", in == null ? n : in);
            return null;
        }
        if (!AppEffects.inputs(page, c, in, "RCH-2153", "what-if " + action)) {
            return null;
        }
        Map<String, String> inputs = new LinkedHashMap<>();
        for (Map.Entry<String, PNode> e : in.map().entrySet()) {
            String x = EffectsReader.expression(e.getValue());
            if (x == null || Forms110.readsRow(x)) {
                page.problem("RCH-2153", "the input " + e.getKey() + " is an expression over the screen (no row)", e.getValue());
                return null;
            }
            inputs.put(e.getKey(), x);
        }
        String as = "rows";
        PNode a = m.get("as");
        if (a != null) {
            if (!a.isScalar() || !List.of("rows", "record").contains(a.text())) {
                page.problem("RCH-2153", "as is rows or record", a);
                return null;
            }
            as = a.text();
        }
        int every = AppKeys.EVERY_DEFAULT;
        PNode ev = m.get("every");
        if (ev != null) {
            if (!(ev.value() instanceof Long l) || l < AppKeys.EVERY_MIN || l > AppKeys.EVERY_MAX) {
                page.problem("RCH-2153", "every is the least time between two computations, " + AppKeys.EVERY_MIN + " to " + AppKeys.EVERY_MAX + " milliseconds, not '" + ev.value() + "'", ev);
                return null;
            }
            every = l.intValue();
        }
        Map<String, String> preview = null;
        PNode p = m.get("preview");
        if (p != null) {
            if (!p.isMap()) {
                page.problem("RCH-2153", "preview maps a column of the answer to an expression over the last answer's row (@) and the new inputs (input.<name>)", p);
                return null;
            }
            java.util.Set<String> columns = new java.util.LinkedHashSet<>();
            if (c.output() != null) {
                columns.addAll(c.output().keySet());
            }
            if (m.get("fields") != null && m.get("fields").isMap()) {
                columns.addAll(m.get("fields").map().keySet());
            }
            preview = new LinkedHashMap<>();
            for (Map.Entry<String, PNode> e : p.map().entrySet()) {
                String x = EffectsReader.expression(e.getValue());
                if (!columns.isEmpty() && !columns.contains(e.getKey())) {
                    page.problem("RCH-2153", "the preview's column " + e.getKey() + " is not one the answer has (" + String.join(", ", columns) + ")", e.getValue());
                    return null;
                }
                if (x == null || OUTSIDE.matcher(unquoted(x)).find()) {
                    page.problem("RCH-2153", "a preview reads the last answer's row (@) and the new inputs (input.<name>) only: '" + x + "'", e.getValue());
                    return null;
                }
                preview.put(e.getKey(), x);
            }
        }
        return page.problems.size() > before ? null : new WhatIf(action, inputs, as, every, preview);
    }

    private static String unquoted(String x) {
        return x.replaceAll("'[^']*'|\"[^\"]*\"", "''");
    }
}
