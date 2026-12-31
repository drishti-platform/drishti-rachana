/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.app.ActionContracts;
import com.ash.drishtiplatform.rachana.model.AppKeys113;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Jobs at level 1.13 (SPEC 2.21.2): a data entry whose source is {@code job:} and the panel kind {@code progress} that draws its runs.
 * {@code RCH-2330} for what cannot stand, {@code RCH-2331} a {@code job:} that names no job, {@code RCH-2073} a second source.
 */
final class Jobs113 {

    private Jobs113() {}

    /** What a page's job entry reads: the contract, {@code mine} or {@code all}, the most recent runs. */
    record Job(String action, String scope, int last) {

        /** The view's {@code Dataset.job} (contract 1.13). */
        Map<String, Object> view() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("action", action);
            m.put("scope", scope);
            m.put("last", last);
            return m;
        }
    }

    private static final Pattern ENTRY = Pattern.compile("^\\s*\\$\\.([A-Za-z_][A-Za-z0-9_]*)\\s*$");

    /** The job entry {@code name} written {@code n} (null when it has a problem, reported at its node). */
    static Job entry(AppPage page, String name, PNode n) {
        Map<String, PNode> m = n.map();
        for (String k : List.of("table", "url", "rows", "record", com.ash.drishtiplatform.rachana.model.AppKeys.WHAT_IF)) {
            if (m.containsKey(k)) {
                page.problem("RCH-2073", "data '" + name + "' is a job entry: it takes no other source (" + k + ")", n);
                return null;
            }
        }
        for (Map.Entry<String, PNode> e : m.entrySet()) {
            if (!AppKeys113.JOB_KEYS.contains(e.getKey())) {
                page.problem(AppKeys113.JOB, "a job entry takes " + String.join(", ", AppKeys113.JOB_KEYS) + ", not '" + e.getKey() + "'"
                        + ("live".equals(e.getKey()) || "refresh".equals(e.getKey()) ? " (its runs are live by nature)" : ""), e.getValue());
                return null;
            }
        }
        PNode j = m.get(AppKeys113.JOB_KEY);
        String action = j.isScalar() ? j.text() : null;
        if (action == null || !EffectsReader.ACTION.matcher(action).matches()) {
            page.problem(AppKeys113.JOB, "job names a job contract (a dotted name)", j);
            return null;
        }
        if (page.app != null && !page.app.actions().contains(action)) {
            page.problem("RCH-2154", "the application does not list the action '" + action + "'", j);
            return null;
        }
        ActionContracts.Contract c = page.contracts == null ? null : page.contracts.get(action);
        if (c != null && !c.job()) {
            page.problem(AppKeys113.NOT_A_JOB, "'" + action + "' is a " + c.mode() + " contract: a job entry reads the runs of a job", j);
            return null;
        }
        String scope = "mine";
        PNode s = m.get("scope");
        if (s != null) {
            if (s.text() == null || !AppKeys113.JOB_SCOPES.contains(s.text())) {
                page.problem(AppKeys113.JOB, "scope is mine or all, not '" + s.value() + "'", s);
                return null;
            }
            scope = s.text();
            if ("all".equals(scope) && c != null && c.more().watch() == null) {
                page.problem(AppKeys113.JOB, "scope: all reads every person's runs: '" + action + "' declares no watch permission", s);
                return null;
            }
        }
        int last = 1;
        PNode l = m.get("last");
        if (l != null) {
            if (!(l.value() instanceof Long v) || v < 1 || v > AppKeys113.JOB_LAST_MAX) {
                page.problem(AppKeys113.JOB, "last is the most recent runs read, a whole number from 1 to " + AppKeys113.JOB_LAST_MAX + ", not '" + l.value() + "'", l);
                return null;
            }
            last = (int) (long) v;
        }
        return new Job(action, scope, last);
    }

    /** A {@code progress} panel {@code m} (SPEC 2.21.2), before its options and lists are read: false when it cannot stand (reported). */
    static boolean panel(AppPage page, Map<String, PNode> m, Map<String, Job> jobs) {
        String code = AppKeys113.JOB;
        PNode rows = m.get("rows");
        Matcher mm = rows != null && rows.isScalar() && rows.value() instanceof String t ? ENTRY.matcher(t) : null;
        Job job = mm != null && mm.matches() ? jobs.get(mm.group(1)) : null;
        if (job == null && mm != null && mm.matches() && page.refusedJobs.contains(mm.group(1))) {
            return false;                                                // its entry has its problem already: one node, one code
        }
        if (rows != null && job == null) {
            page.problem(code, "a progress panel's rows name a job: entry of the page, written $.<entry>" + (jobs.isEmpty() ? " (the page has none)"
                    : " (" + String.join(", ", jobs.keySet().stream().map(k -> "$." + k).toList()) + ")"), rows);
            return false;
        }
        PNode steps = m.get("steps");
        if (steps != null && (!steps.isList() || steps.list().isEmpty() || steps.list().size() > AppKeys113.PROGRESS_MAX_STEPS
                || steps.list().stream().anyMatch(x -> !x.isScalar() || !(x.value() instanceof String)))) {
            page.problem(code, "steps are the words of steps 1 to n: a list of 1 to " + AppKeys113.PROGRESS_MAX_STEPS + " texts", steps);
            return false;
        }
        PNode cancel = m.get("cancel");
        if (cancel != null && !(cancel.value() instanceof Boolean)) {
            page.problem(code, "cancel is true or false", cancel);
            return false;
        }
        PNode on = m.get(com.ash.drishtiplatform.rachana.model.Effects.KEY);
        if (on != null && on.isMap()) {
            for (Map.Entry<String, PNode> e : on.map().entrySet()) {
                if (!AppKeys113.PROGRESS_TRIGGERS.contains(e.getKey())) {
                    page.problem(code, "a progress panel fires " + String.join(", ", AppKeys113.PROGRESS_TRIGGERS) + ", not '" + e.getKey() + "'", e.getValue());
                    return false;
                }
                if (!e.getValue().isList()) {
                    continue;
                }
                for (PNode x : e.getValue().list()) {
                    String word = x.isMap() ? x.map().keySet().stream().filter(k -> !"when".equals(k) && !"tone".equals(k) && !"with".equals(k)).findFirst().orElse(null) : null;
                    if (word == null || !AppKeys113.PROGRESS_EFFECTS.contains(word)) {
                        page.problem(code, "a run ends without the reader's gesture: its list takes " + String.join(", ", AppKeys113.PROGRESS_EFFECTS)
                                + (word == null ? "" : ", not " + word), x);
                        return false;
                    }
                    if ("go".equals(word) && job != null && "all".equals(job.scope())) {
                        page.problem(code, "another person's run never moves the reader: go is only for a scope: mine entry", x);
                        return false;
                    }
                }
            }
        }
        return true;
    }
}
