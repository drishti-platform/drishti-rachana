/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.SutraProblem;
import com.ash.drishtiplatform.rachana.app.AppDocument;
import com.ash.drishtiplatform.rachana.model.AppKeys;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The top of a Sutra of language level 1.10 (SPEC 2.18.2, 2.18.4): its {@code app:} resolved through the host's {@code AppResolver},
 * and its page {@code on:}. The compile result keeps {@link #REF} ({@code {name, version, page}}) and {@link #ON} (trigger to effects).
 */
final class AppPages {

    /** The compile result's key of the page's application ({@code AppRef}: name, version, page). */
    static final String REF = AppKeys.COMPILED_REF;

    /** The compile result's key of the page's {@code on:} (trigger to its effects). */
    static final String ON = AppKeys.COMPILED_ON;

    private AppPages() {}

    /** The page about to be read from {@code source}, against the application its {@code app:} names (null when the host has none). */
    static AppPage open(PNode source, com.ash.drishtiplatform.rachana.profile.Grammar grammar, String file, List<SutraProblem> problems) {
        PNode a = source.map().get(AppKeys.KEY);
        String declared = a != null && a.isScalar() && a.text() != null && AppKeys.NAME.matcher(a.text()).matches() ? a.text() : null;
        AppDocument app = declared == null ? null : grammar.apps().app(declared);
        AppPage page = new AppPage(app, declared, grammar.actions(), file, problems);
        page.at113 = com.ash.drishtiplatform.rachana.model.AppKeys113.at(grammar.level());
        page.source = source;
        page.scan(source);
        page.panels.forEach((id, kind) -> {
            if (grammar.hostKind(kind) != null) {
                page.hostKinds.add(kind);
            }
        });
        return page;
    }

    /** The {@code app:} and the {@code on:} of the page, checked and kept in {@code extensions}. */
    static void top(AppPage page, Map<String, PNode> m, PNode root, Map<String, Object> extensions, EffectsReader reader) {
        PNode a = m.get(AppKeys.KEY);
        if (a != null) {
            if (page.declared == null) {
                page.problemAt("RCH-2020", "app: names the application this page belongs to: lower-case kebab of 2 to 64 characters", a, "/app");
            } else if (page.app == null) {
                page.problemAt("RCH-2155", "this page belongs to the application '" + page.declared + "', which this host does not have", a, "/app");
            } else {
                Map<String, Object> ref = new LinkedHashMap<>();
                ref.put("name", page.app.name());
                ref.put("version", page.app.version());
                String name = m.get("sutra") == null ? null : m.get("sutra").text();
                int version = m.get("version") != null && m.get("version").value() instanceof Long l ? l.intValue() : 0;
                String id = name == null ? null : page.app.pageOf(name, version);
                if (id == null && name != null) {
                    id = page.app.pageOf(name, 0);
                }
                if (id != null) {
                    ref.put("page", id);
                }
                extensions.put(REF, ref);
            }
        }
        PNode on = m.get(AppKeys.ON);
        if (on != null) {
            if (!page.member()) {
                page.problemAt("RCH-2155", "on: at the top of a Sutra is a page of an application's: this Sutra declares no app: (an effect list of a panel, a control "
                        + "or an action is started by the reader)", on, "/on");
            } else if (page.app != null) {
                Map<String, List<Map<String, Object>>> lists = reader.pageOn(on);
                if (lists != null && !lists.isEmpty()) {
                    extensions.put(ON, lists);
                }
            }
        }
    }
}
