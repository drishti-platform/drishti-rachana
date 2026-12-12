/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

import com.ash.drishtiplatform.rachana.el.EvalContext;
import com.ash.drishtiplatform.rachana.el.Values;
import com.ash.drishtiplatform.rachana.model.Overlay;
import com.ash.drishtiplatform.rachana.model.Page;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.Sutra;
import com.ash.drishtiplatform.rachana.view.PanelData;
import com.ash.drishtiplatform.rachana.view.ViewModel;
import com.ash.drishtiplatform.rachana.view.ViewModel.PanelView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Binds what language level 1.4 adds to a page beside its panels (SPEC 2.11, part B): what it asks of its host's chrome ({@code page},
 * 2.11.2), its dialogs and drawers ({@code overlays}, 2.11.5), and the host's answer to each action's {@code requires} (2.11.15). Stateless
 * and thread-safe.
 */
final class PageBinder {

    private final Binder binder;

    PageBinder(Binder binder) {
        this.binder = binder;
    }

    /** The chrome mode a view is built in: the request's when it names one of the modes, else the Sutra's, else {@code full}. */
    static String chrome(Sutra s, String asked) {
        if (asked != null && Page.CHROMES.contains(asked)) {
            return asked;
        }
        return s.page() == null ? "full" : s.page().chrome();
    }

    /**
     * What the page asks of its chrome, every text rendered over the screen: the title (the Sutra's when it names none), and in the
     * {@code full} mode the breadcrumb, the section and the head tools; the notices whose {@code when} holds. Null when the Sutra writes no
     * {@code page:} and the request names no mode.
     */
    ViewModel.PageView page(Sutra s, String askedChrome, EvalContext eval, ViewModel.TitleView title) {
        Page p = s.page();
        String chrome = chrome(s, askedChrome);
        if (p == null && (askedChrome == null || !Page.CHROMES.contains(askedChrome))) {
            return null;
        }
        String text = p != null && p.title() != null ? rendered(p.title(), eval)
                : title != null && title.id() != null ? title.id() : title != null && title.pill() != null ? title.pill() : s.name();
        if (p == null) {
            return new ViewModel.PageView(text, null, null, null, null, chrome);
        }
        boolean full = "full".equals(chrome);
        List<ViewModel.Crumb> crumbs = new ArrayList<>();
        if (full) {
            for (Page.Crumb c : p.breadcrumb()) {
                if (holds(c.when(), eval)) {
                    crumbs.add(new ViewModel.Crumb(rendered(c.label(), eval), c.link() == null ? null : Level14Kinds.route(c.link(), eval, binder), Level14Kinds.icon(c.icon(), eval, binder)));
                }
            }
        }
        List<ViewModel.Notice> notices = new ArrayList<>();
        for (Page.Notice n : p.notices()) {
            if (holds(n.when(), eval)) {
                notices.add(new ViewModel.Notice(n.id(), rendered(n.text(), eval), n.tone(), Level14Kinds.icon(n.icon(), eval, binder), n.dismiss()));
            }
        }
        List<Map<String, Object>> tools = new ArrayList<>();
        if (full) {
            for (Map<String, Object> t : p.tools()) {
                if (!holds((String) t.get("when"), eval)) {
                    continue;
                }
                if (t.get("menu") instanceof List<?> menu) {
                    Map<String, Object> v = new LinkedHashMap<>();
                    v.put("id", t.get("id"));
                    v.put("label", rendered(String.valueOf(t.get("label")), eval));
                    if (Level14Kinds.icon(t.get("icon"), eval, binder) != null) {
                        v.put("icon", Level14Kinds.icon(t.get("icon"), eval, binder));
                    }
                    List<Map<String, Object>> entries = new ArrayList<>();
                    for (Object a : menu) {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> am = (Map<String, Object>) a;
                        if (holds((String) am.get("when"), eval)) {
                            entries.add(action(am, eval));
                        }
                    }
                    if (!entries.isEmpty()) {
                        v.put("menu", entries);
                        v.put("effects", List.of());
                        tools.add(v);
                    }
                } else {
                    tools.add(action(t, eval));
                }
            }
        }
        return new ViewModel.PageView(text, crumbs, full ? p.section() : null, notices, tools, chrome);
    }

    /** One action as the view carries it ({@code ActionView}): its words rendered, its effects evaluated over the screen. */
    private Map<String, Object> action(Map<String, Object> a, EvalContext eval) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("id", a.get("id"));
        v.put("label", rendered(String.valueOf(a.get("label")), eval));
        if (Level14Kinds.icon(a.get("icon"), eval, binder) != null) {
            v.put("icon", Level14Kinds.icon(a.get("icon"), eval, binder));
        }
        if (a.get("tone") != null) {
            v.put("tone", a.get("tone"));
        }
        if (a.get("confirm") != null) {
            v.put("confirm", a.get("confirm") instanceof String q ? rendered(q, eval) : a.get("confirm"));
        }
        if (a.get("requires") != null) {
            v.put("requires", a.get("requires"));
        }
        v.put("effects", binder.effects(com.ash.drishtiplatform.rachana.model.Effects.effectsOf(a), eval));
        return v;
    }

    /**
     * The overlays as the view carries them: titles rendered, open and close lists evaluated; the panels of the overlay the request names
     * bound ({@code bound}), every other's written without data. A panel the reader may not see, or whose {@code when} is not true, is left
     * out.
     */
    List<ViewModel.OverlayView> overlays(Sutra s, String named, BindContext ctx, Masker viewer, Function<Panel, PanelView> bound) {
        List<ViewModel.OverlayView> out = new ArrayList<>();
        EvalContext eval = ctx.eval();
        for (Overlay o : s.overlays()) {
            List<PanelView> panels = new ArrayList<>();
            for (Panel p : o.panels()) {
                try {
                    if (!ViewBuilder.permitted(p, viewer) || !binder.shown(p, eval)) {
                        continue;
                    }
                } catch (RuntimeException e) {
                    if (!com.ash.drishtiplatform.rachana.el.ElBudget.is(e)) {
                        throw e;
                    }
                    panels.add(binder.overBudget(p, ctx, e));          // its `when` went over the budget: that panel, not the page (SPEC 4.12 B5)
                    continue;
                }
                panels.add(o.id().equals(named) ? bound.apply(p) : binder.lazy(p, ctx).withLoad(null).withSelect(null));
            }
            Map<String, Object> on = new LinkedHashMap<>();
            o.on().forEach((t, list) -> on.put(t, binder.effects(list, eval)));
            out.add(new ViewModel.OverlayView(o.id(), o.kind(), rendered(o.title(), eval), o.size(), o.side(), o.dismiss(), panels, on.isEmpty() ? null : on));
        }
        return out;
    }

    // ---- requires, answered by the host (SPEC 2.11.15) ----------------------------------------------------------------------------

    /** The panels with every action's {@code requires} answered by the host (nested panels, rows and tabs too). */
    static List<PanelView> answer(List<PanelView> panels, Masker viewer) {
        if (panels == null) {
            return null;
        }
        List<PanelView> out = new ArrayList<>(panels.size());
        for (PanelView p : panels) {
            out.add(p == null ? null : answer(p, viewer));
        }
        return out;
    }

    private static PanelView answer(PanelView p, Masker viewer) {
        PanelView v = p.actions() == null ? p : p.withActions(nullIfEmpty(actions(p.actions(), viewer)));
        PanelData d = v.data();
        if (d instanceof PanelData.Table t && t.rows() != null) {
            PanelData.Table answered = t.withRows(rows(t.rows(), viewer));
            return v.withData(t.rowsHaveActions() && !answered.rowsHaveActions() ? answered.withDeclared(answered.caption(), true) : answered);   // the viewer may see none: the header stays
        }
        if (d instanceof PanelData.Tabs t && t.tabs() != null) {
            List<PanelData.Tab> tabs = new ArrayList<>();
            for (PanelData.Tab tab : t.tabs()) {
                tabs.add(tab == null ? null : new PanelData.Tab(tab.title(), tab.fields(), answer(tab.panels(), viewer), tab.icon()));
            }
            return v.withData(new PanelData.Tabs(t.layout(), tabs));
        }
        if (d instanceof PanelData.Group g && g.groups() != null) {
            List<PanelData.GroupItem> items = new ArrayList<>();
            for (PanelData.GroupItem i : g.groups()) {
                items.add(i == null ? null : new PanelData.GroupItem(i.title(), answer(i.panels(), viewer)));
            }
            return v.withData(new PanelData.Group(g.layout(), items, g.more()));
        }
        return v;
    }

    private static List<PanelData.Row> rows(List<PanelData.Row> rows, Masker viewer) {
        List<PanelData.Row> out = new ArrayList<>(rows.size());
        for (PanelData.Row r : rows) {
            if (r == null) {
                out.add(null);
                continue;
            }
            PanelData.Row next = r.actions() == null ? r : r.withActions(actions(r.actions(), viewer));
            if (r.children() != null) {
                next = new PanelData.Row(next.cells(), next.highlight(), next.path(), rows(r.children(), viewer), next.pick(), next.crumb(), next.kidsTotal(),
                        next.ev(), next.set(), next.on(), next.actions());
            }
            out.add(next);
        }
        return out;
    }

    /**
     * The actions with their {@code requires} answered (SPEC 2.11.15): kept as they are when the reader holds the permission, written
     * disabled with the host's words when the host gives words, left out when it gives none. A menu keeps the entries left; a menu with none
     * is left out.
     */
    static List<Map<String, Object>> actions(List<Map<String, Object>> actions, Masker viewer) {
        List<Map<String, Object>> out = new ArrayList<>(actions.size());
        for (Map<String, Object> a : actions) {
            if (a == null) {
                continue;
            }
            if (a.get("menu") instanceof List<?> menu) {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> entries = actions((List<Map<String, Object>>) menu, viewer);
                if (entries.isEmpty()) {
                    continue;
                }
                Map<String, Object> m = new LinkedHashMap<>(a);
                m.put("menu", entries);
                out.add(m);
                continue;
            }
            if (!(a.get("requires") instanceof String need)) {
                out.add(a);
                continue;
            }
            String why = viewer.denied(need);
            if (why == null) {
                out.add(a);
            } else if (!why.isBlank()) {
                Map<String, Object> m = new LinkedHashMap<>();
                a.forEach((k, v) -> {
                    if ("effects".equals(k)) {
                        m.put("disabled", why);
                        m.put("effects", List.of());
                    } else {
                        m.put(k, v);
                    }
                });
                out.add(m);
            }
        }
        return out;
    }

    private static <T> List<T> nullIfEmpty(List<T> l) {
        return l == null || l.isEmpty() ? null : l;
    }

    private boolean holds(String when, EvalContext eval) {
        if (when == null) {
            return true;
        }
        try {
            return Values.truthy(binder.eval(when, eval));
        } catch (RuntimeException e) {
            com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
            return false;
        }
    }

    private String rendered(String template, EvalContext rc) {
        try {
            return Values.text(binder.el().template(template).render(rc));
        } catch (RuntimeException ex) {
            com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(ex);   // the budget is never swallowed (SPEC 4.12 B5)
            return template;
        }
    }
}
