/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What ViewModel contract 1.10 adds (language level 1.10, SPEC 2.18): a page of an application ({@code app}, {@code on}), the effects
 * {@code go}, {@code submit}, {@code refresh}, {@code fire}, {@code export} and {@code copy}, a host effect's {@code contract}, a link to a
 * page of the application, the {@code flow} kind, a form's {@code action}, a what-if panel ({@code scenario}) and its dataset. A painter of
 * an older contract is refused such a view ({@code RCH-5004}): every one of them is something the reader acts on, so none is cut.
 */
public final class Contract110 {

    private Contract110() {}

    /** The effect words contract 1.10 adds. */
    static final Set<String> EFFECTS = com.ash.drishtiplatform.rachana.model.Ordered.set("go", "submit", "refresh", "fire", "export", "copy");

    /** The first thing of contract 1.10 the view carries, in words, or null when it carries none. */
    public static String uses(ViewModel view) {
        if (view.app() != null) {
            return "the view is a page of an application";
        }
        if (view.on() != null) {
            return "the view hears events of an application";
        }
        if (view.state() != null && view.state().stream().anyMatch(s -> s != null && s.remember() != null)) {
            return "the view holds an application's state";
        }
        Object tree = ViewJson.tree(view);
        return walk(tree);
    }

    private static String walk(Object x) {
        if (x instanceof Map<?, ?> m) {
            if (m.get("do") instanceof String d && EFFECTS.contains(d)) {
                return "it has the effect '" + d + "'";
            }
            if ("host".equals(m.get("do")) && m.get("contract") != null) {
                return "it has a host effect with a contract";
            }
            if ("flow".equals(m.get("kind")) && m.containsKey("id")) {
                return "it has a flow panel";
            }
            if (Boolean.TRUE.equals(m.get("scenario"))) {
                return "it has a what-if panel";
            }
            if (m.get("whatIf") != null) {
                return "it has a what-if dataset";
            }
            if (m.get("form") instanceof Map<?, ?> f && f.get("action") != null) {
                return "it has a form that sends an action";
            }
            if (m.get("page") instanceof String && com.ash.drishtiplatform.rachana.model.Ordered.set("page", "args", "target", "anchor").containsAll(m.keySet())) {
                return "it links to a page of the application";
            }
            for (Object v : m.values()) {
                String w = walk(v);
                if (w != null) {
                    return w;
                }
            }
        } else if (x instanceof List<?> l) {
            for (Object v : l) {
                String w = walk(v);
                if (w != null) {
                    return w;
                }
            }
        }
        return null;
    }
}
