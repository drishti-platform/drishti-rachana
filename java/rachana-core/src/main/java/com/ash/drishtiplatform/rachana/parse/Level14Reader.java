/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.SutraProblem;
import com.ash.drishtiplatform.rachana.model.ArgEntry;
import com.ash.drishtiplatform.rachana.model.Icons;
import com.ash.drishtiplatform.rachana.model.Ordered;
import com.ash.drishtiplatform.rachana.model.SourceLocation;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Reads what language level 1.4 adds to a Sutra (SPEC 2.11, part A): {@code args:} (2.11.1), an {@code icon} (2.11.7), a route link
 * (2.11.8), {@code row-actions:} (2.11.10), the checks of a {@code prose} text (2.11.4), an {@code image} (2.11.7) and an {@code alert}
 * (2.11.6). Codes: {@code RCH-2131} an argument's declaration, {@code RCH-2134} prose written with HTML or an address it does not take,
 * {@code RCH-2135} an icon or a picture's source, {@code RCH-2136} a route link, {@code RCH-2137} a row action; and the structural codes
 * of 6.2. One reader per file; not thread-safe.
 */
final class Level14Reader {

    /** A route's name: a dotted name the host's route table knows ({@code admin.users}). */
    /** A link's anchor (SPEC 2.11.8): name characters and {@code ${...}} template parts, after an optional {@code #}. */
    static final Pattern ANCHOR = Pattern.compile("#?(?:[A-Za-z0-9_.:\\-]|\\$\\{[^}]*\\})+");
    static final Pattern ROUTE = Pattern.compile("[a-z][a-z0-9-]*(\\.[a-z][a-z0-9-]*)*");
    /** The keys of a route link. */
    static final Set<String> LINK_KEYS = Ordered.set("route", "args", "target", "anchor");
    /** The most row actions a table has (SPEC 2.11.10). */
    static final int MAX_ROW_ACTIONS = 6;
    /** The words of an alert's {@code is} (SPEC 2.11.6). */
    static final List<String> ALERT_IS = List.of("not-found", "denied", "unavailable", "needs-data", "needs-args", "not-yet", "soon", "error", "info");
    /** The most links an alert holds. */
    static final int MAX_ALERT_LINKS = 4;

    private final String file;
    private final List<SutraProblem> problems;

    Level14Reader(String file, List<SutraProblem> problems) {
        this.file = file;
        this.problems = problems;
    }

    /** The words that say which level brings a name ({@code grammar.levelWords}), or null: a later level's name is then an unknown key. */
    java.util.function.Function<String, String> levelWords;

    // ---- args: --------------------------------------------------------------------------------------------------------------------

    /** The page's arguments (SPEC 2.11.1) in declared order; an id in {@code taken} (a control, state, let or data entry) is {@code RCH-2024}. */
    List<ArgEntry> args(PNode n, Set<String> taken) {
        List<ArgEntry> out = new ArrayList<>();
        if (n == null) {
            return out;
        }
        if (!n.isMap()) {
            problem("RCH-2012", "args is a mapping of id to { type, default?, required?, options?, min?, max?, label?, missing? }", n);
            return out;
        }
        if (n.map().size() > ArgEntry.MAX) {
            problem("RCH-2131", "a page has at most " + ArgEntry.MAX + " arguments; this one declares " + n.map().size(), n);
            return out;
        }
        for (Map.Entry<String, PNode> e : n.map().entrySet()) {
            ArgEntry a = arg(e.getKey(), e.getValue());
            if (a == null) {
                continue;
            }
            if (taken.contains(a.id())) {
                problem("RCH-2024", "argument '" + a.id() + "' has the name of a control, a state value, a let or a data: entry of this Sutra", e.getValue());
                continue;
            }
            out.add(a);
        }
        return out;
    }

    private ArgEntry arg(String id, PNode d) {
        if (!EffectsReader.ID.matcher(id).matches()) {
            problem("RCH-2020", "argument '" + id + "' is a name of letters, digits and _, starting with a letter, at most 32 characters", d);
            return null;
        }
        if (!d.isMap()) {
            problem("RCH-2012", "argument " + id + " is { type, default?, required?, ... }", d);
            return null;
        }
        for (String k : d.map().keySet()) {
            if (!ArgEntry.KEYS.contains(k)) {
                problem("RCH-2011", "unknown key '" + k + "' in argument " + id + "; it takes " + String.join(", ", new java.util.TreeSet<>(ArgEntry.KEYS)),
                        d.map().get(k));
                return null;
            }
        }
        PNode typeNode = d.map().get("type");
        String type = typeNode == null ? null : typeNode.text();
        if (type == null || !ArgEntry.TYPES.contains(type)) {
            problem("RCH-2131", "argument " + id + ": type is one of " + String.join(", ", ArgEntry.TYPES), typeNode == null ? d : typeNode);
            return null;
        }
        boolean required = false;
        PNode req = d.map().get("required");
        if (req != null) {
            if (!(req.value() instanceof Boolean b)) {
                problem("RCH-2131", "argument " + id + ": required is true or false", req);
                return null;
            }
            required = b;
        }
        Object dflt = literal(id, "default", type, d.map().get("default"));
        if (dflt == BAD) {
            return null;
        }
        if (required && d.map().get("default") != null) {
            problem("RCH-2131", "argument " + id + " is required and has a default: a required argument has none (the page cannot be shown without it)",
                    d.map().get("default"));
            return null;
        }
        List<String> options = new ArrayList<>();
        PNode opts = d.map().get("options");
        if (opts != null) {
            if (!"text".equals(type) && !"list".equals(type)) {
                problem("RCH-2131", "argument " + id + ": options are the values of a text or list argument, not of " + ("integer".equals(type) ? "an " : "a ") + type + " one", opts);
                return null;
            }
            if (!opts.isList() || opts.list().isEmpty() || opts.list().stream().anyMatch(o -> !o.isScalar() || o.value() == null || o.text() == null)) {
                problem("RCH-2131", "argument " + id + ": options is a list of text values", opts);
                return null;
            }
            opts.list().forEach(o -> options.add(o.text()));
        }
        Object min = null;
        Object max = null;
        for (String bound : List.of("min", "max")) {
            PNode b = d.map().get(bound);
            if (b == null) {
                continue;
            }
            if (!"integer".equals(type) && !"number".equals(type) && !"date".equals(type)) {
                problem("RCH-2131", "argument " + id + ": " + bound + " bounds an integer, a number or a date, not a " + type, b);
                return null;
            }
            Object v = literal(id, bound, type, b);
            if (v == BAD) {
                return null;
            }
            if ("min".equals(bound)) {
                min = v;
            } else {
                max = v;
            }
        }
        String label = text(d.map().get("label"));
        String missing = text(d.map().get("missing"));
        ArgEntry entry = new ArgEntry(id, type, dflt, required, options, min, max, label, missing);
        if (dflt != null) {
            try {
                com.ash.drishtiplatform.rachana.el.ArgTypes.check(entry, dflt);
            } catch (IllegalArgumentException ex) {
                problem("RCH-2131", "argument " + id + ": the default " + ex.getMessage(), d.map().get("default"));
                return null;
            }
        }
        return entry;
    }

    private static final Object BAD = new Object();

    private Object literal(String id, String key, String type, PNode v) {
        if (v == null) {
            return null;
        }
        if (v.isMap() || v.isList() && !"list".equals(type)) {
            problem("RCH-2131", "argument " + id + ": " + key + " is a literal of the type " + type, v);
            return BAD;
        }
        try {
            Object raw = v.isList() ? v.list().stream().map(PNode::value).toList() : v.value();
            return com.ash.drishtiplatform.rachana.el.ArgTypes.of(type, raw);
        } catch (RuntimeException ex) {
            problem("RCH-2131", "argument " + id + ": " + key + " is not a literal of the type " + type + ": " + ex.getMessage(), v);
            return BAD;
        }
    }

    // ---- icons, route links --------------------------------------------------------------------------------------------------

    /** An icon name (SPEC 2.11.7), or null when it is not one of the set (reported, {@code RCH-2135}). */
    String icon(PNode v) {
        String name = v == null ? null : v.text();
        if (v != null && v.isScalar() && name != null && name.contains("${")) {
            return name;                                                  // SPEC 2.11.17 item 4: a template, rendered and checked when the panel binds
        }
        if (v == null || !v.isScalar() || name == null || !Icons.known(name)) {
            problem("RCH-2135", "icon '" + (name == null ? "" : name) + "' is not one of the icon names (did you mean '" + Icons.nearest(name) + "'?)",
                    v == null ? null : v);
            return null;
        }
        return name;
    }

    /**
     * A route link (SPEC 2.11.8) as {@code {route?, args?, target?}}, each argument's value the expression written; null when it has a
     * problem (reported: {@code RCH-2136} a route that is not a dotted name or a link of the wrong shape).
     */
    Map<String, Object> routeLink(PNode n) {
        if (n == null || !n.isMap()) {
            problem("RCH-2136", "a link is { route: <name>, args?: { <name>: <expression> }, target?: same | new }", n);
            return null;
        }
        AppPage app = AppPage.current();
        for (String k : n.map().keySet()) {
            if ("page".equals(k) && app == null && levelWords != null) {          // a later level's key (SPEC 2.1 rule 4)
                problem("RCH-2008", "a link's page needs Rachana " + com.ash.drishtiplatform.rachana.model.AppKeys.SINCE + "; " + levelWords.apply(com.ash.drishtiplatform.rachana.model.AppKeys.SINCE), n.map().get(k));
                return null;
            }
            if (!LINK_KEYS.contains(k) && !("page".equals(k) && app != null) && !("app".equals(k) && app != null && app.at113)) {   // level 1.13: app (SPEC 2.21.10)
                problem("RCH-2011", "unknown key '" + k + "' in a link; it takes args, route, target", n.map().get(k));
                return null;
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        PNode pageNode = app == null ? null : n.map().get("page");
        if (pageNode == null && app != null && n.map().get("app") != null) {   // level 1.13: app without page (reported)
            Links113.target(app, n.map().get("app"), null, n);
            return null;
        }
        if (pageNode != null) {                                         // level 1.10 (SPEC 2.18.3.1): a page link
            if (n.map().containsKey("route")) {
                app.problem("RCH-2136", "a link names a route or a page of the application, never both", n);
                return null;
            }
            if (!app.member()) {
                app.problem("RCH-2155", "a page link opens a page of an application: this Sutra declares no app: (a page of the host is opened by a route link)", n);
                return null;
            }
            Links113.Target other = n.map().get("app") != null ? Links113.target(app, n.map().get("app"), pageNode, n) : null;   // level 1.13 (SPEC 2.21.10)
            if (n.map().get("app") != null && other == null) {
                return null;
            }
            if (other != null) {
                out.put("app", other.app());
            }
            String target = pageNode.isScalar() ? pageNode.text() : null;
            if (other == null && (target == null || app.app != null && !app.app.pages().containsKey(target))) {
                app.problem("RCH-2144", "a page link names a page of the application" + (app.app == null ? "" : " (it has " + String.join(", ", app.app.pages().keySet()) + ")")
                        + ", not '" + (target == null ? "" : target) + "'", pageNode);
                return null;
            }
            out.put("page", target);
            Map<String, String> at = new LinkedHashMap<>();
            if (n.map().get("args") != null && n.map().get("args").isMap()) {
                n.map().get("args").map().forEach((k, v) -> at.put(k, app.pointer(v)));
            }
            if (other == null) {
                app.gos.add(new AppPage.Go(target, at, app.pointer(pageNode), new SourceLocation(file, pageNode.line(), pageNode.column())));
            }
        }
        PNode route = n.map().get("route");
        if (route != null) {
            if (route.text() == null || !route.isScalar() || !ROUTE.matcher(route.text()).matches()) {
                problem("RCH-2136", "a link's route is a dotted name of the host's routes (admin.users), not '" + (route.text() == null ? "" : route.text()) + "'",
                        route);
                return null;
            }
            out.put("route", route.text());
        }
        PNode args = n.map().get("args");
        if (args != null) {
            if (!args.isMap()) {
                problem("RCH-2136", "a link's args map an argument's name to an expression", args);
                return null;
            }
            Map<String, String> a = new LinkedHashMap<>();
            for (Map.Entry<String, PNode> e : args.map().entrySet()) {
                String x = EffectsReader.expression(e.getValue());
                if (x == null || !EffectsReader.ID.matcher(e.getKey()).matches()) {
                    problem("RCH-2136", "a link's argument '" + e.getKey() + "' is a name with an expression", e.getValue());
                    return null;
                }
                a.put(e.getKey(), x);
            }
            out.put("args", a);
        }
        if (route == null && args == null && pageNode == null) {
            problem("RCH-2136", "a link names a route, or this page's arguments to change (args)", n);
            return null;
        }
        PNode target = n.map().get("target");
        if (target != null) {
            if (!"same".equals(target.text()) && !"new".equals(target.text())) {
                problem("RCH-2029", "a link's target is same or new, not '" + target.text() + "'", target);
                return null;
            }
            out.put("target", target.text());
        }
        PNode anchor = n.map().get("anchor");
        if (anchor != null) {                                          // SPEC 2.11.8: a place in the page, a template, written with or without the #
            if (!anchor.isScalar() || anchor.text() == null || !ANCHOR.matcher(anchor.text()).matches()) {
                problem("RCH-2136", "a link's anchor is a name (letters, digits, - _ . :) or a template, with or without a leading #, not '"
                        + (anchor.text() == null ? "" : anchor.text()) + "'", anchor);
                return null;
            }
            out.put("anchor", anchor.text().startsWith("#") ? anchor.text().substring(1) : anchor.text());
        }
        return out;
    }

    // ---- row-actions: --------------------------------------------------------------------------------------------------------

    /**
     * A table's {@code row-actions:} (SPEC 2.11.10): the actions of 2.8 item 6 read once per row, each with an optional {@code when} and
     * {@code icon}; {@code bulk} and {@code menu} are {@code RCH-2137}. Null when it has a problem (reported).
     */
    List<Map<String, Object>> rowActions(PNode n, String kind) {
        if (!"table".equals(kind) && !"ladder".equals(kind)) {
            problem("RCH-2137", "row-actions are the actions of a table's or a ladder's rows, not of '" + kind + "' panels", n);
            return null;
        }
        if (!n.isList() || n.list().isEmpty()) {
            problem("RCH-2012", "row-actions is a list of actions ({ label: Edit, do: [ { set: { state: picked, to: \"@.id\" } } ] })", n);
            return null;
        }
        if (n.list().size() > MAX_ROW_ACTIONS) {
            problem("RCH-2137", "a row has at most " + MAX_ROW_ACTIONS + " actions; this table gives it " + n.list().size(), n);
            return null;
        }
        int before = problems.size();
        List<PNode> plain = new ArrayList<>();
        List<String> whens = new ArrayList<>();
        List<String> icons = new ArrayList<>();
        for (PNode a : n.list()) {
            if (!a.isMap()) {
                plain.add(a);
                whens.add(null);
                icons.add(null);
                continue;
            }
            Map<String, PNode> rest = new LinkedHashMap<>();
            String when = null;
            String icon = null;
            for (Map.Entry<String, PNode> e : a.map().entrySet()) {
                switch (e.getKey()) {
                    case "bulk", "menu" -> problem("RCH-2137", "a row action acts on its own row: it takes no '" + e.getKey() + "'", e.getValue());
                    case "when" -> {
                        when = EffectsReader.expression(e.getValue());
                        if (when == null) {
                            problem("RCH-2012", "a row action's when is an expression over the row", e.getValue());
                        }
                    }
                    case "icon" -> icon = icon(e.getValue());
                    default -> rest.put(e.getKey(), e.getValue());
                }
            }
            plain.add(new PNode(rest, a.line(), a.column()));
            whens.add(when);
            icons.add(icon);
        }
        if (problems.size() > before) {
            return null;
        }
        List<Map<String, Object>> read = new EffectsReader(file, problems).level14(true).actions(new PNode(plain, n.line(), n.column()));
        if (read == null) {
            return null;
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (int i = 0; i < read.size(); i++) {
            Map<String, Object> m = new LinkedHashMap<>(read.get(i));
            if (icons.get(i) != null) {
                m.put("icon", icons.get(i));
            }
            if (whens.get(i) != null) {
                m.put("when", whens.get(i));
            }
            out.add(m);
        }
        return out;
    }

    /** A panel's {@code actions:} at level 1.4: those of 2.8 item 6, each with an optional {@code icon} (SPEC 2.11.7). */
    List<Map<String, Object>> headerActions(PNode n) {
        if (!n.isList()) {
            return new EffectsReader(file, problems).level14(true).actions(n);
        }
        int before = problems.size();
        List<PNode> plain = new ArrayList<>();
        List<String> icons = new ArrayList<>();
        for (PNode a : n.list()) {
            if (a.isMap() && a.map().containsKey("icon")) {
                Map<String, PNode> rest = new LinkedHashMap<>(a.map());
                icons.add(icon(rest.remove("icon")));
                plain.add(new PNode(rest, a.line(), a.column()));
            } else {
                icons.add(null);
                plain.add(a);
            }
        }
        List<Map<String, Object>> read = new EffectsReader(file, problems).level14(true).actions(new PNode(plain, n.line(), n.column()));
        if (read == null || problems.size() > before) {
            return null;
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (int i = 0; i < read.size(); i++) {
            Map<String, Object> m = new LinkedHashMap<>(read.get(i));
            String icon = icons.get(i);
            if (icon != null) {
                Map<String, Object> ordered = new LinkedHashMap<>();
                m.forEach((k, v) -> {
                    ordered.put(k, v);
                    if ("label".equals(k)) {
                        ordered.put("icon", icon);
                    }
                });
                m = ordered;
            }
            out.add(m);
        }
        return out;
    }

    // ---- prose, image, alert -------------------------------------------------------------------------------------------------

    private static final Pattern HTML = Pattern.compile("<[A-Za-z/!?]|&[A-Za-z]+;|&#[0-9xX]");
    private static final Pattern MD_LINK = Pattern.compile("!?\\[[^\\]]*\\]\\(\\s*<?([^)\\s>]*)");

    /** The text of a {@code prose} panel as written in the Sutra (outside its {@code ${...}} parts): no raw HTML, no address prose does not take. */
    void proseText(PNode text) {
        String written = com.ash.drishtiplatform.rachana.bind.Markdown.outsideParts(text.text() == null ? "" : text.text());
        if (HTML.matcher(written).find()) {
            problem("RCH-2134", "a prose text is Markdown: it holds no HTML (a tag, a comment or an entity); write the words, emphasis and links in Markdown", text);
            return;
        }
        java.util.regex.Matcher m = MD_LINK.matcher(written);
        while (m.find()) {
            String address = m.group(1);
            boolean image = m.group().startsWith("!");
            if (image ? !com.ash.drishtiplatform.rachana.bind.Markdown.handle(address) : !com.ash.drishtiplatform.rachana.bind.Markdown.address(address)) {
                problem(image ? "RCH-2135" : "RCH-2134", image
                        ? "a prose image's source is a handle the host resolves, not an address ('" + address + "')"
                        : "a prose link goes to http:, https:, mailto:, a #heading or a route:<name>, not '" + address + "'", text);
                return;
            }
        }
    }

    /** The checks of an {@code image} panel: {@code src} an expression, never an address; {@code alt} words, or '' with {@code decorative: true}. */
    void image(Map<String, PNode> m) {
        PNode src = m.get("src");
        if (src != null && src.text() != null && com.ash.drishtiplatform.rachana.bind.Markdown.looksLikeAddress(unquoted(src.text()))) {
            problem("RCH-2135", "an image's src is a handle the host resolves (an expression giving one), never an address", src);
        }
        PNode alt = m.get("alt");
        PNode decorative = m.get("decorative");
        if (decorative != null && !(decorative.value() instanceof Boolean)) {
            problem("RCH-2029", "decorative is true or false", decorative);
        }
        if (alt != null && (alt.text() == null || alt.text().isEmpty()) && !(decorative != null && Boolean.TRUE.equals(decorative.value()))) {
            problem("RCH-2135", "an image's alt names what it shows; a picture that says nothing is written alt: '' with decorative: true", alt);
        }
        PNode fit = m.get("fit");
        if (fit != null && !List.of("contain", "cover", "none").contains(fit.text())) {
            problem("RCH-2029", "option 'fit' of 'image' panels must be one of contain, cover, none, not '" + fit.text() + "'", fit);
        }
    }

    /** The checks of an {@code alert} panel: {@code is} one word of the list, at most four links, each a route link. */
    List<Map<String, Object>> alert(Map<String, PNode> m) {
        PNode is = m.get("is");
        if (is != null && !ALERT_IS.contains(is.text())) {
            problem("RCH-2029", "option 'is' of 'alert' panels must be one of " + String.join(", ", ALERT_IS) + ", not '" + is.text() + "'", is);
        }
        PNode links = m.get("links");
        if (links == null) {
            return null;
        }
        if (!links.isList()) {
            problem("RCH-2012", "an alert's links are a list of { label, link }", links);
            return null;
        }
        if (links.list().size() > MAX_ALERT_LINKS) {
            problem("RCH-2012", "an alert holds at most " + MAX_ALERT_LINKS + " links; this one holds " + links.list().size(), links);
            return null;
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (PNode l : links.list()) {
            if (!l.isMap() || l.map().get("label") == null || l.map().get("link") == null || l.map().size() != 2) {
                problem("RCH-2012", "an alert's link is { label, link: { route, args? } }", l);
                return null;
            }
            Map<String, Object> link = routeLink(l.map().get("link"));
            if (link == null) {
                return null;
            }
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("label", l.map().get("label").text());
            one.put("link", link);
            out.add(one);
        }
        return out;
    }

    private static String unquoted(String s) {
        String t = s.trim();
        return t.length() >= 2 && (t.startsWith("'") && t.endsWith("'") || t.startsWith("\"") && t.endsWith("\"")) ? t.substring(1, t.length() - 1) : t;
    }

    private static String text(PNode n) {
        return n == null || n.isMap() || n.isList() ? null : n.text();
    }

    private void problem(String code, String message, PNode at) {
        problems.add(new SutraProblem(code, message, at == null ? new SourceLocation(file, 1, 1) : new SourceLocation(file, at.line(), at.column())));
    }

}
