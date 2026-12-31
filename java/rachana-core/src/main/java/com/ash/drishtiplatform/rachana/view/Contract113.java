/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import java.util.List;
import java.util.Map;

/**
 * ViewModel contract 1.13 (SPEC 2.21.13): what a view of level 1.13 carries that an older painter cannot draw. A view that uses one of
 * them is stamped {@code 1.13}; a build for a painter of contract 1.12 or below refuses it ({@code RCH-5004}): an action, a file door or a
 * move the reader cannot see is not cut silently. {@code AppView.notices}, {@code links} and {@code AppPage.entry} are the shell's and are
 * cut, not refused.
 */
public final class Contract113 {

    private Contract113() {}

    /** Why the view needs contract 1.13, in words, or null when it uses nothing of it. */
    public static String uses(ViewModel view) {
        if (view.on() != null && view.on().containsKey("notice")) {
            return "it hears notices from the server";
        }
        return walk(ViewJson.tree(view));
    }

    private static String walk(Object x) {
        if (x instanceof Map<?, ?> m) {
            if (m.get("job") instanceof Map<?, ?> j && j.containsKey("scope") && j.containsKey("last")) {
                return "it reads the runs of a job";
            }
            if (m.get("textEvent") instanceof String) {
                return "it renders words over a sent form's values";
            }
            if (m.get("app") instanceof String && m.get("page") instanceof String && ("go".equals(m.get("do")) || !m.containsKey("do"))) {
                return "it opens a page of another application";
            }
            if (m.containsKey("kind") && m.containsKey("id") && (m.get("drag") instanceof Map<?, ?> || m.get("drop") instanceof Map<?, ?>
                    || Boolean.TRUE.equals(m.get("reorder")) || Boolean.TRUE.equals(m.get("reparent"))
                    || m.get("on") instanceof Map<?, ?> o && (o.containsKey("move") || o.containsKey("reorder") || o.containsKey("drop")))) {
                return "it has drag and drop";
            }
            if ("progress".equals(m.get("kind")) && m.get("data") instanceof Map<?, ?> d && d.containsKey("dataset") && d.containsKey("cancel")) {
                return "it has a progress panel";
            }
            if ("host".equals(m.get("do")) && m.get("contract") instanceof Map<?, ?> c && "job".equals(c.get("mode"))) {
                return "it starts a job";
            }
            if (m.get("bulk") instanceof String && m.containsKey("fields") && m.containsKey("rules")) {
                return "it has a form whose edited cells are sent together (form.bulk)";
            }
            if ("host".equals(m.get("do")) && m.get("with") instanceof Map<?, ?> w && w.values().stream().anyMatch(v -> v instanceof Map<?, ?> e && e.containsKey("each"))) {
                return "it sends selected rows as records (each:)";
            }
            if ("rows".equals(m.get("type")) && m.get("rows") instanceof Map<?, ?>) {
                return "it has a rows field";
            }
            if (m.get("check") instanceof Map<?, ?> c && c.containsKey("every") && c.containsKey("action")) {
                return "it has a field checked by the server while it is typed";
            }
            if (m.get("upload") instanceof Map<?, ?> u && u.containsKey("multiple") && u.containsKey("action")) {
                return "it has a file field with an upload";
            }
            for (Object v : m.values()) {
                String why = walk(v);
                if (why != null) {
                    return why;
                }
            }
        } else if (x instanceof List<?> l) {
            for (Object v : l) {
                String why = walk(v);
                if (why != null) {
                    return why;
                }
            }
        }
        return null;
    }
}
