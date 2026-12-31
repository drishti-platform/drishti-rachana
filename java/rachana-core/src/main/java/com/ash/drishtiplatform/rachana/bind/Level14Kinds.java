/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

import com.ash.drishtiplatform.rachana.api.Node;
import com.ash.drishtiplatform.rachana.el.EvalContext;
import com.ash.drishtiplatform.rachana.el.Values;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.PanelKind;
import com.ash.drishtiplatform.rachana.view.PanelData;
import com.ash.drishtiplatform.rachana.view.ViewModel.PanelView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Binds what language level 1.4 adds to panels (SPEC 2.11, part A; ViewModel contract 1.5): {@code group} with {@code each} (2.11.3),
 * {@code prose} (2.11.4), {@code image} (2.11.7), {@code alert} (2.11.6), route links (2.11.8) and a table's {@code row-actions}
 * (2.11.10). Stateless and thread-safe.
 */
final class Level14Kinds {

    /** The elements a group keeps unless its {@code limit} says otherwise. */
    static final int GROUP_LIMIT = 50;
    /** The most panels the groups of a view make (SPEC 2.11.3): past it the outermost group is in the state {@code error}. */
    static final int MAX_GROUP_PANELS = 500;
    /** The option a group's inner panel carries its place under ({@code /2}, {@code /2/0}); never written by an author: not a name. */
    static final String SUFFIX = "$suffix";

    private final Binder binder;

    Level14Kinds(Binder binder) {
        this.binder = binder;
    }

    // ---- group --------------------------------------------------------------------------------------------------------------------

    PanelData group(Panel p, BindContext c) {
        String suffix = p.options().get(SUFFIX) instanceof String s ? s : "";
        String layout = p.option("layout").orElse("stack");
        String titleTemplate = p.option("groupTitle").orElse(null);
        List<PanelData.GroupItem> items = new ArrayList<>();
        int more = 0;
        if (!(p.options().get("each") instanceof String each)) {
            items.add(new PanelData.GroupItem(titleTemplate == null ? null : rendered(titleTemplate, c.eval()), inner(p, c, c.eval(), suffix)));
        } else {
            Object listed = binder.eval(each, c.eval());
            Node all = listed instanceof Node n ? n : Node.missing();
            int[] origin = binder.originals(p, all, c.eval());
            int kept = origin == null ? all.size() : origin.length;
            int limit = p.options().get("limit") instanceof Number n ? n.intValue() : GROUP_LIMIT;
            for (int i = 0; i < Math.min(kept, limit); i++) {
                int at = origin == null ? i : origin[i];
                EvalContext rc = c.eval().withRow(all.get(at), at);
                items.add(new PanelData.GroupItem(titleTemplate == null ? null : rendered(titleTemplate, rc), inner(p, c, rc, suffix + "/" + at)));
            }
            more = Math.max(0, kept - limit);
        }
        if (suffix.isEmpty() && count(items) > MAX_GROUP_PANELS) {
            throw new IllegalStateException("the group makes more than " + MAX_GROUP_PANELS + " panels; narrow it with where or limit");
        }
        return new PanelData.Group(layout, items, more);
    }

    /** The group's panels bound for one item: {@code rc} the element (or the screen), each id with the item's place. */
    private List<PanelView> inner(Panel group, BindContext c, EvalContext rc, String suffix) {
        List<PanelView> out = new ArrayList<>(group.parts().size());
        for (Panel part : group.parts()) {
            try {
                if (binder.shown(part, rc)) {
                    out.add(binder.bind(suffix.isEmpty() ? part : renamed(part, suffix), c.withEval(rc)));
                }
            } catch (RuntimeException e) {
                if (!com.ash.drishtiplatform.rachana.el.ElBudget.is(e)) {
                    throw e;
                }
                out.add(binder.overBudget(part, c.withEval(rc), e));   // the part's own `when` went over its budget: that panel, not the group
            }
        }
        return out;
    }

    /** An inner panel under the id {@code <id><suffix>}, its dataset too, so every panel and dataset of a view has one id. */
    private static Panel renamed(Panel p, String suffix) {
        Map<String, Object> o = new LinkedHashMap<>(p.options());
        o.put(SUFFIX, suffix);
        if (o.get("dataset") instanceof String d) {
            o.put("dataset", d + suffix);
        }
        return new Panel(p.id() + suffix, p.kind(), p.title(), p.key(), p.code(), p.area(), p.infer(), p.columns(), p.body(), o, p.location(), p.parts(),
                p.wiring(), p.srcLine());
    }

    private static int count(List<PanelData.GroupItem> items) {
        int n = 0;
        for (PanelData.GroupItem i : items) {
            for (PanelView v : i.panels()) {
                n++;
                if (v.data() instanceof PanelData.Group g) {
                    n += count(g.groups());
                }
            }
        }
        return n;
    }

    // ---- prose, image, alert ------------------------------------------------------------------------------------------------------

    PanelData prose(Panel p, BindContext c) {
        String text = binder.el().template(p.option("text").orElse("")).render(c.eval());
        boolean toc = Boolean.TRUE.equals(p.options().get("toc"));
        int level = p.options().get("level") instanceof Number n ? n.intValue() : 2;
        ImageResolver images = binder.hooks().images();
        return Markdown.parse(text, toc, level, handle -> images.resolve(handle, c.host()));
    }

    PanelData image(Panel p, BindContext c) {
        Object src = Values.simplify(binder.eval(p.option("src").orElseThrow(), c.eval()));
        String handle = src == null || Values.isNull(src) || Values.masked(src) ? null : Values.text(src);
        PanelData.ImageView picture = handle == null || !Markdown.handle(handle) ? null : binder.hooks().images().resolve(handle, c.host());
        boolean decorative = Boolean.TRUE.equals(p.options().get("decorative"));
        String alt = decorative ? "" : rendered(p.option("alt").orElse(""), c.eval());
        String caption = p.option("caption").map(t -> rendered(t, c.eval())).orElse(null);
        PanelData.RouteRef link = p.options().get("link") instanceof Map<?, ?> m ? route(m, c.eval()) : null;
        return new PanelData.Image(picture, alt, caption == null || caption.isEmpty() ? null : caption, p.option("fit").orElse("contain"), link);
    }

    /** The tone the compiler gives an alert's word (SPEC 2.11.6): no painter chooses one. */
    static String tone(String is) {
        return switch (is) {
            case "denied", "error" -> "bad";
            case "not-found", "unavailable", "needs-args" -> "warn";
            case "needs-data", "info" -> "accent";
            default -> "muted";
        };
    }

    PanelData alert(Panel p, BindContext c) {
        String is = p.option("is").orElse("info");
        List<PanelData.AlertLink> links = new ArrayList<>();
        if (p.options().get("links") instanceof List<?> l) {
            for (Object o : l) {
                if (o instanceof Map<?, ?> m && m.get("link") instanceof Map<?, ?> link) {
                    links.add(new PanelData.AlertLink(rendered(String.valueOf(m.get("label")), c.eval()), route(link, c.eval())));
                }
            }
        }
        return new PanelData.Alert(is, tone(is), p.option("heading").map(t -> rendered(t, c.eval())).orElse(null), rendered(p.option("text").orElse(""), c.eval()),
                p.option("code").orElse(null), p.option("hint").map(t -> rendered(t, c.eval())).orElse(null), icon(p.options().get("icon"), c.eval(), binder), links);
    }

    /** A route link (SPEC 2.11.8) as the view carries it: its arguments evaluated to text over {@code ctx}; an argument that fails is left out. */
    static PanelData.RouteRef route(Map<?, ?> link, EvalContext ctx, Binder binder) {
        Map<String, String> args = new LinkedHashMap<>();
        if (link.get("args") instanceof Map<?, ?> a) {
            a.forEach((k, v) -> {
                try {
                    Object x = Values.simplify(binder.eval(String.valueOf(v), ctx));
                    if (!Values.masked(x)) {
                        args.put(String.valueOf(k), x == null || Values.isNull(x) ? "" : Values.text(x));
                    }
                } catch (RuntimeException e) {
                    com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
                    // an argument that cannot be read here is not sent: the host builds the address without it
                }
            });
        }
        String anchor = null;
        if (link.get("anchor") instanceof String a) {                  // a template (SPEC 2.11.8): rendered over the same context; the host writes the '#'
            try {
                String at = Values.text(binder.el().template(a).render(ctx));
                anchor = at.startsWith("#") ? at.substring(1) : at;
            } catch (RuntimeException e) {
                com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
                // an anchor that cannot be read here is left out, as an argument is
            }
            anchor = anchor == null || anchor.isEmpty() ? null : anchor;
        }
        return new PanelData.RouteRef(link.get("route") instanceof String r ? r : null, args, link.get("target") instanceof String t ? t : null, anchor,
                link.get("page") instanceof String pg ? pg : null, link.get("app") instanceof String ap ? ap : null);
    }

    private PanelData.RouteRef route(Map<?, ?> link, EvalContext ctx) {
        return route(link, ctx, binder);
    }

    // ---- row actions --------------------------------------------------------------------------------------------------------------

    /**
     * The actions a row keeps (SPEC 2.11.10): each whose {@code when} is true for the row, as an {@code ActionView} with its words rendered and
     * its effects evaluated for the row; null when the panel has none or the row keeps none.
     */
    List<Map<String, Object>> rowActions(Panel p, EvalContext rc) {
        List<Map<String, Object>> declared = com.ash.drishtiplatform.rachana.model.Effects.rowActions(p);
        if (declared.isEmpty()) {
            return null;
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> a : declared) {
            if (a.get("when") instanceof String w) {
                boolean ok;
                try {
                    ok = Values.truthy(binder.eval(w, rc));
                } catch (RuntimeException e) {
                    com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
                    ok = false;
                }
                if (!ok) {
                    continue;
                }
            }
            Map<String, Object> v = new LinkedHashMap<>();
            v.put("id", a.get("id"));
            v.put("label", rendered(String.valueOf(a.get("label")), rc));
            if (icon(a.get("icon"), rc, binder) != null) {
                v.put("icon", icon(a.get("icon"), rc, binder));
            }
            if (a.get("tone") != null) {
                v.put("tone", a.get("tone"));
            }
            if (a.get("confirm") != null) {
                v.put("confirm", a.get("confirm") instanceof String q ? rendered(q, rc) : a.get("confirm"));
            }
            if (a.get("requires") != null) {
                v.put("requires", a.get("requires"));
            }
            v.put("effects", binder.effects(com.ash.drishtiplatform.rachana.model.Effects.effectsOf(a), rc));
            out.add(v);
        }
        return out.isEmpty() ? null : out;
    }

    // ---- host kinds -----------------------------------------------------------------------------------------------------------------

    /**
     * A panel of a host kind (SPEC 2.11.14): its manifest's options as written, an expression evaluated over the screen (null when it fails
     * or is masked), a template rendered; its text alternative rendered; its events' effect lists evaluated, the event's values filled in
     * when it fires.
     */
    PanelData host(Panel p, BindContext c) {
        if (p.options().get(com.ash.drishtiplatform.rachana.model.ElementPanel.KIND) != null || p.options().get(com.ash.drishtiplatform.rachana.model.ElementPanel.CODE_KEY) != null) {
            return genui(p, c);                                         // levels 1.11 and 1.12 (SPEC 2.19.9, 2.20.7)
        }
        com.ash.drishtiplatform.rachana.model.HostKind kind = (com.ash.drishtiplatform.rachana.model.HostKind) p.options().get(com.ash.drishtiplatform.rachana.model.Effects.HOST_KIND);
        Map<String, Object> options = new LinkedHashMap<>();
        if (p.options().get(com.ash.drishtiplatform.rachana.model.Effects.HOST_OPTIONS) instanceof Map<?, ?> written) {
            written.forEach((k, v) -> {
                String type = kind.options().get(String.valueOf(k)).type();
                Object out;
                if ("expression".equals(type)) {
                    Object x;
                    try {
                        x = Values.simplify(binder.eval(String.valueOf(v), c.eval()));
                    } catch (RuntimeException e) {
                        com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
                        x = null;
                    }
                    out = x == null || Values.isNull(x) || Values.masked(x) ? null : x instanceof Node n ? (n.isMissing() ? null : n.unwrap()) : x;
                } else if ("template".equals(type)) {
                    out = rendered(String.valueOf(v), c.eval());
                } else {
                    out = v;
                }
                options.put(String.valueOf(k), out);
            });
        }
        Map<String, Object> on = new LinkedHashMap<>();
        if (p.options().get(com.ash.drishtiplatform.rachana.model.Effects.HOST_ON) instanceof Map<?, ?> lists) {
            lists.forEach((t, l) -> {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> list = (List<Map<String, Object>>) l;
                on.put(String.valueOf(t), binder.effects(list, c.eval()));
            });
        }
        return new PanelData.HostPanel(kind.kind(), options, rendered(p.option("alt").orElse(kind.alt()), c.eval()), on.isEmpty() ? null : on);
    }

    /**
     * An element panel (contract 1.11) or a code panel (contract 1.12) as the view carries it: {@code HostPanel} with the element's options
     * in written order (a literal as written, an expression evaluated, null when it fails), the bound properties after them (their states'
     * values), its tag, library, data places and binds; a code panel's {@code options} empty and its {@code why}.
     */
    private PanelData genui(Panel p, BindContext c) {
        Map<String, Object> on = new LinkedHashMap<>();
        if (p.options().get(com.ash.drishtiplatform.rachana.model.Effects.HOST_ON) instanceof Map<?, ?> lists) {
            lists.forEach((t, l) -> {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> list = (List<Map<String, Object>>) l;
                on.put(String.valueOf(t), binder.effects(list, c.eval()));
            });
        }
        String alt = p.option("alt").map(String::valueOf).orElse(null);
        if (p.options().get(com.ash.drishtiplatform.rachana.model.ElementPanel.CODE_KEY) != null) {
            return new PanelData.HostPanel(com.ash.drishtiplatform.rachana.model.ElementPanel.CODE, new LinkedHashMap<>(), alt, on.isEmpty() ? null : on, null, null,
                    null, null, (String) p.options().get(com.ash.drishtiplatform.rachana.model.ElementPanel.WHY));
        }
        com.ash.drishtiplatform.rachana.model.ElementKind kind = (com.ash.drishtiplatform.rachana.model.ElementKind) p.options().get(com.ash.drishtiplatform.rachana.model.ElementPanel.KIND);
        Map<String, Object> options = new LinkedHashMap<>();
        if (p.options().get(com.ash.drishtiplatform.rachana.model.ElementPanel.OPTIONS) instanceof Map<?, ?> written) {
            written.forEach((k, v) -> options.put(String.valueOf(k), v instanceof com.ash.drishtiplatform.rachana.model.ElementPanel.Expression x ? evaluated(x.source(), c) : v));
        }
        List<PanelData.ElementBind> binds = new ArrayList<>();
        if (p.options().get(com.ash.drishtiplatform.rachana.model.ElementPanel.BIND) instanceof List<?> l) {
            for (Object o : l) {
                Map<?, ?> b = (Map<?, ?>) o;
                String state = String.valueOf(b.get("state"));
                options.put(String.valueOf(b.get("prop")), evaluated(state, c));
                binds.add(new PanelData.ElementBind(String.valueOf(b.get("prop")), String.valueOf(b.get("event")), String.valueOf(b.get("detail")), state));
            }
        }
        List<PanelData.ElementData> data = new ArrayList<>();
        if (p.options().get(com.ash.drishtiplatform.rachana.model.ElementPanel.DATA) instanceof List<?> l) {
            for (Object o : l) {
                Map<?, ?> d = (Map<?, ?>) o;
                @SuppressWarnings("unchecked")
                Map<String, String> parts = d.get("parts") instanceof Map<?, ?> pm ? (Map<String, String>) pm : null;
                data.add(new PanelData.ElementData(String.valueOf(d.get("path")), String.valueOf(d.get("shape")), d.get("dataset") == null ? null : String.valueOf(d.get("dataset")),
                        parts));
            }
        }
        return new PanelData.HostPanel(kind.kind(), options, alt == null ? null : rendered(alt, c.eval()), on.isEmpty() ? null : on, kind.tag(), kind.library(),
                data.isEmpty() ? null : data, binds.isEmpty() ? null : binds, null);
    }

    /** An expression's value over the screen: null when it fails, is masked or is missing. */
    private Object evaluated(String source, BindContext c) {
        Object x;
        try {
            x = Values.simplify(binder.eval(source, c.eval()));
        } catch (RuntimeException e) {
            com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
            return null;
        }
        return x == null || Values.isNull(x) || Values.masked(x) ? null : x instanceof Node n ? (n.isMissing() ? null : n.unwrap()) : x;
    }

    /**
     * An icon as the view carries it (SPEC 2.11.7, 2.11.17 item 4): a name as written, or a template rendered over {@code rc} and kept only
     * when the words are one of the icon names; null for none.
     */
    static String icon(Object written, EvalContext rc, Binder binder) {
        if (!(written instanceof String s)) {
            return null;
        }
        if (!s.contains("${")) {
            return s;
        }
        try {
            String r = Values.text(binder.el().template(s).render(rc));
            return com.ash.drishtiplatform.rachana.model.Icons.known(r) ? r : null;
        } catch (RuntimeException e) {
            com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
            return null;
        }
    }

    /** Whether a panel of this kind is bound here. */
    static boolean binds(PanelKind k) {
        return k == PanelKind.GROUP || k == PanelKind.PROSE || k == PanelKind.IMAGE || k == PanelKind.ALERT;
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
