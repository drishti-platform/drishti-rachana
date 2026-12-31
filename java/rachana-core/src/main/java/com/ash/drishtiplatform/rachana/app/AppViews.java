/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.app;

import com.ash.drishtiplatform.rachana.el.Declarations;
import com.ash.drishtiplatform.rachana.el.ElCompiler;
import com.ash.drishtiplatform.rachana.el.EvalContext;
import com.ash.drishtiplatform.rachana.el.Values;
import com.ash.drishtiplatform.rachana.model.AppKeys;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@code compileApp}'s result (SPEC 2.18.1, contract 1.10): the {@code AppView} the host's shell draws for one reader, texts rendered over the
 * application's state as the host keeps it for that reader, and every page and nav entry the reader may not use already left out. The view
 * is a plain ordered mapping in the order of viewmodel.schema.json's {@code AppView}.
 *
 * <p>Settled where SPEC 2.18.1 is silent (plans: S15-2a decisions 1 to 5): a page's title defaults to its id (the page's own title is not
 * read by {@code compileApp}; the host or {@code checkApp} may put it in); a bare nav entry is a section of its own, without a label; a
 * section left with no entry is dropped; a {@code start} the reader may not use moves to the first page offered; a value of the state that
 * does not fit its type is ignored, so its default stands.
 */
public final class AppViews {

    private AppViews() {}

    /**
     * The {@code AppView} of {@code doc} for a reader holding {@code permissions} (null: every permission), with the application's state as
     * the host keeps it for the reader ({@code state}: id to value). Null when the reader may open nothing of it (no page offered, or a
     * permission of {@code requires} lacking).
     */
    public static Map<String, Object> view(AppDocument doc, Set<String> permissions, Map<String, Object> state, ElCompiler el) {
        return view(doc, permissions, state, el, null);
    }

    /**
     * {@link #view(AppDocument, Set, Map, ElCompiler)} with the host's contracts and notice kinds ({@code contracts}, or null): from level 1.13
     * the view carries {@code notices} (each kind with its title and fields, as the host publishes it) and {@code links} (SPEC 2.21.5,
     * 2.21.10, contract 1.13), and a page other applications may open says {@code entry: true}.
     */
    public static Map<String, Object> view(AppDocument doc, Set<String> permissions, Map<String, Object> state, ElCompiler el, ActionContracts contracts) {
        if (permissions != null && !permissions.containsAll(doc.requires())) {
            return null;
        }
        Map<String, String> types = new LinkedHashMap<>();
        Map<String, Object> values = new LinkedHashMap<>();
        for (AppDocument.State s : doc.state().values()) {
            types.put(AppKeys.STATE_PREFIX + s.id(), s.type());
            Object v = state == null ? null : state.get(s.id());
            Object typed = null;
            if (v != null) {
                try {
                    typed = com.ash.drishtiplatform.rachana.el.StateTypes.of(s.type(), v);
                } catch (IllegalArgumentException e) {
                    typed = null;                                         // a value that does not fit its type: the default stands
                }
            }
            values.put(AppKeys.STATE_PREFIX + s.id(), typed != null ? typed : s.dflt() == null ? null : com.ash.drishtiplatform.rachana.el.StateTypes.of(s.type(), s.dflt()));
        }
        Declarations decls = new Declarations(Map.of(), Map.of(), types).asAppPage();
        EvalContext ctx = EvalContext.of(com.ash.drishtiplatform.rachana.api.Node.of(Map.of()), null).withState(values);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("name", doc.name());
        out.put("version", doc.version());
        out.put("title", doc.title() == null ? doc.name() : render(el, decls, ctx, doc.title()));
        List<Map<String, Object>> pages = new ArrayList<>();
        Map<String, String> titles = new LinkedHashMap<>();
        for (AppDocument.Page p : doc.pages().values()) {
            if (p.requires() != null && permissions != null && !permissions.contains(p.requires())) {
                continue;
            }
            Map<String, Object> page = new LinkedHashMap<>();
            page.put("id", p.id());
            page.put("sutra", p.sutra());
            String title = p.title() == null ? p.id() : render(el, decls, ctx, p.title());
            titles.put(p.id(), title);
            page.put("title", title);
            if (p.args() != null && !p.args().isEmpty()) {
                page.put("args", p.args());
            }
            if (p.requires() != null) {
                page.put("requires", p.requires());
            }
            if (p.icon() != null) {
                page.put("icon", p.icon());
            }
            if (p.entry()) {
                page.put("entry", true);                                  // contract 1.13 (SPEC 2.21.10)
            }
            pages.add(page);
        }
        if (pages.isEmpty()) {
            return null;
        }
        String start = doc.startPage();
        out.put("start", titles.containsKey(start) ? start : pages.get(0).get("id"));
        out.put("pages", pages);
        List<Map<String, Object>> nav = new ArrayList<>();
        if (doc.nav() == null) {
            List<Map<String, Object>> entries = new ArrayList<>();
            titles.forEach((id, t) -> entries.add(entry(id, t, null, null)));
            nav.add(section(null, null, entries));
        } else {
            for (Object o : doc.nav()) {
                if (!(o instanceof Map<?, ?> m)) {
                    continue;
                }
                List<Map<String, Object>> entries = new ArrayList<>();
                if (m.get("entries") instanceof List<?> l) {
                    for (Object e : l) {
                        Map<String, Object> one = navEntry(e, titles, el, decls, ctx);
                        if (one != null) {
                            entries.add(one);
                        }
                    }
                    if (!entries.isEmpty()) {
                        nav.add(section(m.get("label") == null ? null : render(el, decls, ctx, String.valueOf(m.get("label"))),
                                m.get("icon") == null ? null : String.valueOf(m.get("icon")), entries));
                    }
                } else {
                    Map<String, Object> one = navEntry(m, titles, el, decls, ctx);
                    if (one != null) {
                        entries.add(one);
                        nav.add(section(null, null, entries));
                    }
                }
            }
        }
        out.put("nav", nav);
        List<Map<String, Object>> st = new ArrayList<>();
        for (AppDocument.State s : doc.state().values()) {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("id", s.id());
            one.put("type", s.type());
            if (s.dflt() != null) {
                one.put("default", s.dflt());
            }
            one.put("remember", s.remember());
            st.add(one);
        }
        out.put("state", st);
        List<Map<String, Object>> events = new ArrayList<>();
        doc.events().forEach((n, p) -> {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("name", n);
            one.put("payload", new LinkedHashMap<>(p));
            events.add(one);
        });
        out.put("events", events);
        out.put("actions", doc.actions());
        if (!doc.notices().isEmpty()) {                                   // contract 1.13 (SPEC 2.21.5): the kinds, each as the host publishes it
            List<Map<String, Object>> notices = new ArrayList<>();
            for (String kind : doc.notices()) {
                ActionContracts.Notice n = contracts == null ? null : contracts.notices().get(kind);
                if (n != null && n.requires() != null && permissions != null && !permissions.contains(n.requires())) {
                    continue;                                             // a kind the reader may not hear is not offered
                }
                Map<String, Object> one = new LinkedHashMap<>();
                one.put("kind", kind);
                if (n != null && n.title() != null) {
                    one.put("title", n.title());
                }
                if (n != null) {
                    one.put("fields", new LinkedHashMap<>(n.fields()));
                }
                notices.add(one);
            }
            out.put("notices", notices);
        }
        if (!doc.links().isEmpty()) {
            out.put("links", doc.links());                                // contract 1.13 (SPEC 2.21.10)
        }
        return out;
    }

    private static Map<String, Object> navEntry(Object o, Map<String, String> titles, ElCompiler el, Declarations decls, EvalContext ctx) {
        if (!(o instanceof Map<?, ?> m) || !(m.get("page") instanceof String page) || !titles.containsKey(page)) {
            return null;                                                  // a page the reader may not use is not offered
        }
        if (m.get("when") != null && !Boolean.TRUE.equals(eval(el, decls, ctx, String.valueOf(m.get("when"))))) {
            return null;
        }
        Map<String, String> args = null;
        if (m.get("args") instanceof Map<?, ?> a && !a.isEmpty()) {
            args = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : a.entrySet()) {
                Object v = eval(el, decls, ctx, String.valueOf(e.getValue()));
                if (v != null && !Values.masked(v)) {
                    args.put(String.valueOf(e.getKey()), Values.text(v));
                }
            }
        }
        String label = m.get("label") == null ? titles.get(page) : render(el, decls, ctx, String.valueOf(m.get("label")));
        return entry(page, label, m.get("icon") == null ? null : String.valueOf(m.get("icon")), args);
    }

    private static Map<String, Object> entry(String page, String label, String icon, Map<String, String> args) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("page", page);
        e.put("label", label);
        if (icon != null) {
            e.put("icon", icon);
        }
        if (args != null && !args.isEmpty()) {
            e.put("args", args);
        }
        return e;
    }

    private static Map<String, Object> section(String label, String icon, List<Map<String, Object>> entries) {
        Map<String, Object> s = new LinkedHashMap<>();
        if (label != null) {
            s.put("label", label);
        }
        if (icon != null) {
            s.put("icon", icon);
        }
        s.put("entries", entries);
        return s;
    }

    private static String render(ElCompiler el, Declarations decls, EvalContext ctx, String template) {
        try {
            return Declarations.within(decls, () -> el.template(template).render(ctx));
        } catch (RuntimeException e) {
            return template;
        }
    }

    private static Object eval(ElCompiler el, Declarations decls, EvalContext ctx, String expression) {
        try {
            return Values.simplify(Declarations.within(decls, () -> el.compile(expression).eval(ctx)));
        } catch (RuntimeException e) {
            return null;
        }
    }
}
