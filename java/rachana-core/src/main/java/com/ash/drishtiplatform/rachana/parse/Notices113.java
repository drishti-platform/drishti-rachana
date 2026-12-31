/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.app.ActionContracts;
import com.ash.drishtiplatform.rachana.model.AppKeys;
import com.ash.drishtiplatform.rachana.model.AppKeys113;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A page's {@code on: notice} at level 1.13 (SPEC 2.21.5): a list (at most 16) of entries {@code {kind, when?, do}}, each kind one the
 * application lists, {@code event.<field>} its kind's declared fields with {@code title} and {@code at}, the effects those of a page's
 * {@code on:} ({@code RCH-2157} for the rest). {@code RCH-2334} for an entry that cannot stand.
 */
final class Notices113 {

    private Notices113() {}

    /** The trigger. */
    static final String TRIGGER = "notice";
    /** The most entries a page's {@code on: notice} holds. */
    static final int MAX = 16;
    /** The keys of an entry. */
    static final List<String> KEYS = List.of("kind", "when", "do");

    /** The compiled entries ({@code {kind, when?, do}}), or null when one cannot stand (reported). */
    static List<Map<String, Object>> read(AppPage page, EffectsReader reader, PNode list) {
        String code = AppKeys113.NOTICE;
        if (!list.isList() || list.list().size() > MAX) {
            page.problem(code, "on.notice is a list of at most " + MAX + " entries { kind, when?, do }", list);
            return null;
        }
        List<Map<String, Object>> out = new ArrayList<>();
        boolean ok = true;
        for (PNode x : list.list()) {
            if (!x.isMap()) {
                page.problem(code, "an entry of on.notice is { kind, when?, do }", x);
                ok = false;
                continue;
            }
            String unknown = x.map().keySet().stream().filter(k -> !KEYS.contains(k)).findFirst().orElse(null);
            if (unknown != null) {
                page.problem(code, "an entry of on.notice takes kind, when and do, not '" + unknown + "'", x.map().get(unknown));
                ok = false;
                continue;
            }
            PNode kind = x.map().get("kind");
            if (kind == null || kind.text() == null || page.app == null || !page.app.notices().contains(kind.text())) {
                page.problem(code, "an entry's kind is one the application lists in notices"
                        + (page.app == null || page.app.notices().isEmpty() ? " (it lists none)" : " (" + String.join(", ", page.app.notices()) + ")"), kind == null ? x : kind);
                ok = false;
                continue;
            }
            PNode does = x.map().get("do");
            if (does == null || !does.isList()) {
                page.problem(code, "an entry of on.notice says what it does: do: [ effects ]", does == null ? x : does);
                ok = false;
                continue;
            }
            Map<String, String> fields = new LinkedHashMap<>();
            ActionContracts.Notice n = page.contracts == null ? null : page.contracts.notices().get(kind.text());
            if (n != null && n.fields() != null) {
                fields.putAll(n.fields());
            }
            fields.put("title", "text");
            fields.put("at", "datetime");
            boolean checkFields = n != null;
            PNode when = x.map().get("when");
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("kind", kind.text());
            if (when != null) {
                if (checkFields && !AppEffects.eventFields(page, TRIGGER, fields, when, code)) {
                    ok = false;
                    continue;
                }
                String w = EffectsReader.expression(when);
                if (w == null) {
                    page.problem("RCH-2012", "when is an expression", when);
                    ok = false;
                    continue;
                }
                entry.put("when", w);
            }
            List<Map<String, Object>> effects = new ArrayList<>();
            for (PNode e : does.list()) {
                if (checkFields && !AppEffects.eventFields(page, TRIGGER, fields, e, code)) {
                    ok = false;
                    continue;
                }
                String word = e.isMap() ? e.map().keySet().stream().filter(k -> !"when".equals(k) && !com.ash.drishtiplatform.rachana.model.Effects.EXTRAS_110.contains(k))
                        .findFirst().orElse(null) : null;
                if (word != null && !AppKeys.PAGE_ON_EFFECTS.contains(word) && (AppKeys.EFFECTS.contains(word) || "host".equals(word))) {
                    page.problem("RCH-2157", "a notice does not act for the reader and does not move them: its list takes "
                            + String.join(", ", AppKeys.PAGE_ON_EFFECTS) + ", not '" + word + "'", e);
                    ok = false;
                    continue;
                }
                Object one = reader.effect(e, false, true);
                if (one instanceof Map<?, ?>) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> m = (Map<String, Object>) one;
                    effects.add(m);
                } else {
                    ok = false;
                }
            }
            entry.put("do", effects);
            out.add(entry);
        }
        return ok ? out : null;
    }
}
