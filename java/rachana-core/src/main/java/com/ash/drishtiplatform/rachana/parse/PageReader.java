/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.SutraProblem;
import com.ash.drishtiplatform.rachana.model.Overlay;
import com.ash.drishtiplatform.rachana.model.Page;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.SourceLocation;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Reads what language level 1.4 adds to a Sutra's top (SPEC 2.11, part B): {@code page:} (2.11.2) and {@code overlays:} (2.11.5), and
 * checks that every {@code open} and {@code close} names an overlay the Sutra holds ({@code RCH-2132}). One reader per file; not
 * thread-safe.
 */
final class PageReader {

    /** A navigation section: a dotted name of the host's ({@code admin.users}). */
    static final Pattern SECTION = Level14Reader.ROUTE;

    private final String file;
    private final List<SutraProblem> problems;
    private final Level14Reader l14;

    PageReader(String file, List<SutraProblem> problems, Level14Reader l14) {
        this.file = file;
        this.problems = problems;
        this.l14 = l14;
    }

    // ---- page: --------------------------------------------------------------------------------------------------------------------

    /** The {@code page:} block, or null when it has a problem (reported) or is absent. */
    Page page(PNode n) {
        if (n == null) {
            return null;
        }
        if (!n.isMap()) {
            problem("RCH-2012", "page is a mapping: { title?, breadcrumb?, section?, notices?, tools?, chrome? }", n);
            return null;
        }
        int before = problems.size();
        Map<String, PNode> m = n.map();
        for (Map.Entry<String, PNode> e : m.entrySet()) {
            if (!Page.KEYS.contains(e.getKey())) {
                problem("RCH-2011", "unknown key '" + e.getKey() + "' in page; it takes " + String.join(", ", Page.KEYS), e.getValue());
            }
        }
        String title = template(m.get("title"), "page.title");
        List<Page.Crumb> crumbs = crumbs(m.get("breadcrumb"));
        String section = null;
        PNode sec = m.get("section");
        if (sec != null) {
            if (!sec.isScalar() || sec.text() == null || !SECTION.matcher(sec.text()).matches()) {
                problem("RCH-2020", "page.section is a dotted name of the host's navigation (admin.users), not '" + (sec.text() == null ? "" : sec.text()) + "'", sec);
            } else {
                section = sec.text();
            }
        }
        List<Page.Notice> notices = notices(m.get("notices"));
        List<Map<String, Object>> tools = tools(m.get("tools"));
        String chrome = "full";
        PNode ch = m.get("chrome");
        if (ch != null) {
            if (!Page.CHROMES.contains(ch.text())) {
                problem("RCH-2029", "page.chrome is one of " + String.join(", ", Page.CHROMES) + ", not '" + ch.text() + "'", ch);
            } else {
                chrome = ch.text();
            }
        }
        return problems.size() > before ? null : new Page(title, crumbs, section, notices, tools, chrome);
    }

    private List<Page.Crumb> crumbs(PNode n) {
        List<Page.Crumb> out = new ArrayList<>();
        if (n == null) {
            return out;
        }
        if (!n.isList()) {
            problem("RCH-2012", "page.breadcrumb is a list of { label, link?, icon?, when? }", n);
            return out;
        }
        if (n.list().size() > Page.MAX_CRUMBS) {
            problem("RCH-2012", "a breadcrumb holds at most " + Page.MAX_CRUMBS + " entries; this one holds " + n.list().size(), n);
            return out;
        }
        for (PNode c : n.list()) {
            if (!c.isMap()) {
                problem("RCH-2012", "a breadcrumb entry is { label, link?, icon?, when? }", c);
                continue;
            }
            unknown(c.map(), com.ash.drishtiplatform.rachana.model.Ordered.set("label", "link", "icon", "when"), "a breadcrumb entry", "icon, label, link, when");
            String label = template(c.map().get("label"), "a breadcrumb entry's label");
            if (label == null) {
                problem("RCH-2022", "a breadcrumb entry needs a label", c);
                continue;
            }
            Map<String, Object> link = c.map().get("link") == null ? null : l14.routeLink(c.map().get("link"));
            String icon = c.map().get("icon") == null ? null : l14.icon(c.map().get("icon"));
            out.add(new Page.Crumb(label, link, icon, when(c.map().get("when"))));
        }
        return out;
    }

    private List<Page.Notice> notices(PNode n) {
        List<Page.Notice> out = new ArrayList<>();
        if (n == null) {
            return out;
        }
        if (!n.isList()) {
            problem("RCH-2012", "page.notices is a list of { id, text, tone?, icon?, when?, dismiss? }", n);
            return out;
        }
        if (n.list().size() > Page.MAX_NOTICES) {
            problem("RCH-2012", "a page holds at most " + Page.MAX_NOTICES + " notices; this one holds " + n.list().size(), n);
            return out;
        }
        Set<String> ids = new LinkedHashSet<>();
        for (PNode x : n.list()) {
            if (!x.isMap()) {
                problem("RCH-2012", "a notice is { id, text, tone?, icon?, when?, dismiss? }", x);
                continue;
            }
            Map<String, PNode> m = x.map();
            unknown(m, com.ash.drishtiplatform.rachana.model.Ordered.set("id", "text", "tone", "icon", "when", "dismiss"), "a notice", "dismiss, icon, id, text, tone, when");
            PNode id = m.get("id");
            String text = template(m.get("text"), "a notice's text");
            if (id == null || id.text() == null || text == null) {
                problem("RCH-2022", "a notice needs an id and a text", x);
                continue;
            }
            if (!EffectsReader.OVERLAY.matcher(id.text()).matches()) {
                problem("RCH-2020", "a notice's id is a name of letters, digits, _ and -", id);
                continue;
            }
            if (!ids.add(id.text())) {
                problem("RCH-2024", "two notices of this page are called '" + id.text() + "'", id);
                continue;
            }
            String tone = null;
            PNode t = m.get("tone");
            if (t != null) {
                if (!Page.TONES.contains(t.text())) {
                    problem("RCH-2029", "a notice's tone is one of " + String.join(", ", Page.TONES) + ", not '" + t.text() + "'", t);
                    continue;
                }
                tone = t.text();
            }
            boolean dismiss = false;
            PNode d = m.get("dismiss");
            if (d != null) {
                if (!(d.value() instanceof Boolean b)) {
                    problem("RCH-2012", "a notice's dismiss is true or false", d);
                    continue;
                }
                dismiss = b;
            }
            String icon = m.get("icon") == null ? null : l14.icon(m.get("icon"));
            out.add(new Page.Notice(id.text(), text, tone, icon, when(m.get("when")), dismiss));
        }
        return out;
    }

    /** The head tools: each an action (2.8 item 6, an icon and a when added) or a menu of actions; ids unique, default the place. */
    private List<Map<String, Object>> tools(PNode n) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (n == null) {
            return out;
        }
        if (!n.isList()) {
            problem("RCH-2012", "page.tools is a list of actions ({ label, do: [ effects ] }) and menus ({ label, menu: [ actions ] })", n);
            return out;
        }
        if (n.list().size() > Page.MAX_TOOLS) {
            problem("RCH-2012", "a page has at most " + Page.MAX_TOOLS + " head tools; this one has " + n.list().size(), n);
            return out;
        }
        Set<String> ids = new LinkedHashSet<>();
        for (int i = 0; i < n.list().size(); i++) {
            PNode t = n.list().get(i);
            Map<String, Object> one = t.isMap() && t.map().containsKey("menu") ? menu(t, i) : action(t, i, "a head tool");
            if (one == null) {
                continue;
            }
            if (!ids.add(String.valueOf(one.get("id")))) {
                problem("RCH-2024", "two head tools of this page are called '" + one.get("id") + "'", t);
                continue;
            }
            out.add(one);
        }
        return out;
    }

    private Map<String, Object> menu(PNode t, int place) {
        Map<String, PNode> m = t.map();
        unknown(m, com.ash.drishtiplatform.rachana.model.Ordered.set("id", "label", "icon", "when", "menu"), "a menu", "icon, id, label, menu, when");
        String label = template(m.get("label"), "a menu's label");
        if (label == null) {
            problem("RCH-2012", "a menu needs a label", t);
            return null;
        }
        PNode items = m.get("menu");
        if (!items.isList() || items.list().isEmpty() || items.list().size() > Page.MAX_TOOLS) {
            problem("RCH-2012", "a menu is a list of 1 to " + Page.MAX_TOOLS + " actions", items);
            return null;
        }
        List<Map<String, Object>> entries = new ArrayList<>();
        Set<String> ids = new LinkedHashSet<>();
        for (int i = 0; i < items.list().size(); i++) {
            PNode a = items.list().get(i);
            if (a.isMap() && a.map().containsKey("menu")) {
                problem("RCH-2012", "a menu holds actions, not a menu", a.map().get("menu"));
                return null;
            }
            Map<String, Object> one = action(a, i, "a menu's action");
            if (one == null) {
                return null;
            }
            if (!ids.add(String.valueOf(one.get("id")))) {
                problem("RCH-2024", "two actions of this menu are called '" + one.get("id") + "'", a);
                return null;
            }
            entries.add(one);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        PNode id = m.get("id");
        if (id != null && (id.text() == null || !EffectsReader.ACTION.matcher(id.text()).matches())) {
            problem("RCH-2020", "a menu's id is a name of letters, digits, _ and -", id);
            return null;
        }
        out.put("id", id == null ? String.valueOf(place) : id.text());
        out.put("label", label);
        if (m.get("icon") != null) {
            String icon = l14.icon(m.get("icon"));
            if (icon == null) {
                return null;
            }
            out.put("icon", icon);
        }
        String when = when(m.get("when"));
        if (when != null) {
            out.put("when", when);
        }
        out.put("menu", entries);
        return out;
    }

    /** One action of a head tool or a menu: 2.8 item 6 with an icon and a when, no bulk; its id the place when it names none. */
    private Map<String, Object> action(PNode a, int place, String what) {
        if (!a.isMap()) {
            problem("RCH-2012", what + " is { label, do: [ effects ] }", a);
            return null;
        }
        Map<String, PNode> rest = new LinkedHashMap<>(a.map());
        PNode whenNode = rest.remove("when");
        if (rest.containsKey("bulk")) {
            problem("RCH-2012", what + " acts on the page: it takes no bulk (a selection is a table's)", rest.get("bulk"));
            return null;
        }
        boolean named = rest.containsKey("id");
        int before = problems.size();
        List<Map<String, Object>> read = l14.headerActions(new PNode(List.of(new PNode(rest, a.line(), a.column())), a.line(), a.column()));
        if (read == null || read.isEmpty() || problems.size() > before) {
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<>(read.get(0));
        if (!named) {
            out.put("id", String.valueOf(place));
        }
        String when = when(whenNode);
        if (whenNode != null && when == null) {
            return null;
        }
        if (when != null) {
            out.put("when", when);
        }
        return out;
    }

    // ---- overlays: ----------------------------------------------------------------------------------------------------------------

    /**
     * The {@code overlays:} mapping (SPEC 2.11.5) in declared order; {@code panels} reads an overlay's panels (fragments expanded, each a
     * panel of the screen), {@code taken} the ids of the screen's panels (an overlay's id and its panels' ids are unique among them, and
     * are added).
     */
    List<Overlay> overlays(PNode n, Function<PNode, List<Panel>> panels, Set<String> taken, java.util.function.BiFunction<String, PNode, Map<String, List<Map<String, Object>>>> on) {
        List<Overlay> out = new ArrayList<>();
        if (n == null) {
            return out;
        }
        if (!n.isMap()) {
            problem("RCH-2012", "overlays is a mapping of id to { kind, title, panels, size?, side?, dismiss?, on? }", n);
            return out;
        }
        if (n.map().size() > Overlay.MAX) {
            problem("RCH-2012", "a Sutra holds at most " + Overlay.MAX + " overlays; this one holds " + n.map().size(), n);
            return out;
        }
        for (Map.Entry<String, PNode> e : n.map().entrySet()) {
            String id = e.getKey();
            PNode d = e.getValue();
            if (!EffectsReader.OVERLAY.matcher(id).matches()) {
                problem("RCH-2020", "overlay '" + id + "' is a name of letters, digits, _ and -", d);
                continue;
            }
            if (!taken.add(id)) {
                problem("RCH-2024", "overlay '" + id + "' has the id of a panel or another overlay", d);
                continue;
            }
            if (!d.isMap()) {
                problem("RCH-2012", "overlay " + id + " is { kind, title, panels, size?, side?, dismiss?, on? }", d);
                continue;
            }
            Map<String, PNode> m = d.map();
            int before = problems.size();
            unknown(m, Overlay.KEYS, "overlay " + id, String.join(", ", new java.util.TreeSet<>(Overlay.KEYS)));
            String kind = word(m.get("kind"), Overlay.KINDS, "an overlay's kind", "dialog");
            if (m.get("kind") == null) {
                problem("RCH-2022", "overlay " + id + " needs a kind: dialog or drawer", d);
            }
            String title = template(m.get("title"), "an overlay's title");
            if (title == null) {
                problem("RCH-2022", "overlay " + id + " needs a title", d);
            }
            if (m.get("panels") == null) {
                problem("RCH-2022", "overlay " + id + " needs panels", d);
            }
            String size = word(m.get("size"), Overlay.SIZES, "an overlay's size", "m");
            String side = null;
            if (m.get("side") != null) {
                if (!"drawer".equals(kind)) {
                    problem("RCH-2029", "side places a drawer; a dialog has none", m.get("side"));
                } else {
                    side = word(m.get("side"), Overlay.SIDES, "a drawer's side", "right");
                }
            } else if ("drawer".equals(kind)) {
                side = "right";
            }
            boolean dismiss = true;
            if (m.get("dismiss") != null) {
                if (!(m.get("dismiss").value() instanceof Boolean b)) {
                    problem("RCH-2012", "an overlay's dismiss is true or false", m.get("dismiss"));
                } else {
                    dismiss = b;
                }
            }
            Map<String, List<Map<String, Object>>> lists = m.get("on") == null ? Map.of() : on.apply(id, m.get("on"));
            if (problems.size() > before || m.get("panels") == null) {
                continue;
            }
            List<Panel> inner = panels.apply(m.get("panels"));
            for (Panel p : inner) {
                if (!taken.add(p.id())) {
                    problems.add(new SutraProblem("RCH-2024", "duplicate panel id '" + p.id() + "': an overlay's panel id is unique on the whole screen",
                            p.location()));
                }
            }
            out.add(new Overlay(id, kind, title, size, side, dismiss, inner, lists));
        }
        return out;
    }

    /**
     * Every {@code open} and {@code close} effect under {@code roots} names an overlay of {@code overlays} ({@code RCH-2132}); an overlay's
     * own {@code open} list does not open itself.
     */
    void checkOpens(List<PNode> roots, Set<String> overlays, PNode overlaysNode) {
        for (PNode r : roots) {
            walk(r, overlays, null);
        }
        if (overlaysNode != null && overlaysNode.isMap()) {
            overlaysNode.map().forEach((id, d) -> {
                if (d.isMap() && d.map().get("on") != null && d.map().get("on").isMap()) {
                    d.map().get("on").map().forEach((trigger, list) -> walk(list, overlays, "open".equals(trigger) ? id : null));
                }
                if (d.isMap() && d.map().get("panels") != null) {
                    walk(d.map().get("panels"), overlays, null);
                }
            });
        }
    }

    private void walk(PNode n, Set<String> overlays, String self) {
        if (n == null) {
            return;
        }
        if (n.isList()) {
            for (PNode x : n.list()) {
                if (x.isMap()) {
                    for (String word : List.of("open", "close")) {
                        PNode v = x.map().get(word);
                        boolean effect = x.map().keySet().stream().allMatch(k -> k.equals(word) || "when".equals(k));   // { open: x, when? }
                        if (effect && v != null && v.isScalar() && v.text() != null && !(v.value() instanceof Boolean)) {
                            if (!overlays.contains(v.text())) {
                                problem("RCH-2132", word + " names overlay '" + v.text() + "', which this Sutra does not hold; it holds "
                                        + (overlays.isEmpty() ? "none" : String.join(", ", overlays)), v);
                            } else if ("open".equals(word) && v.text().equals(self)) {
                                problem("RCH-2132", "overlay '" + self + "' opens itself when it opens", v);
                            }
                        }
                    }
                }
                walk(x, overlays, self);
            }
        } else if (n.isMap()) {
            n.map().values().forEach(v -> walk(v, overlays, null));
        }
    }

    // ---- helpers --------------------------------------------------------------------------------------------------------------------

    private String word(PNode v, List<String> words, String what, String dflt) {
        if (v == null) {
            return dflt;
        }
        if (!words.contains(v.text())) {
            problem("RCH-2029", what + " is one of " + String.join(", ", words) + ", not '" + v.text() + "'", v);
            return dflt;
        }
        return v.text();
    }

    private String template(PNode v, String what) {
        if (v == null) {
            return null;
        }
        if (!v.isScalar() || v.text() == null) {
            problem("RCH-2012", what + " is a template (words with ${...} parts)", v);
            return null;
        }
        return v.text();
    }

    private String when(PNode v) {
        if (v == null) {
            return null;
        }
        String x = EffectsReader.expression(v);
        if (x == null) {
            problem("RCH-2012", "when is an expression (the entry is shown only where it is true)", v);
        }
        return x;
    }

    private void unknown(Map<String, PNode> m, Set<String> known, String where, String takes) {
        for (Map.Entry<String, PNode> e : m.entrySet()) {
            if (!known.contains(e.getKey())) {
                problem("RCH-2011", "unknown key '" + e.getKey() + "' in " + where + "; it takes " + takes, e.getValue());
            }
        }
    }

    private void problem(String code, String message, PNode at) {
        problems.add(new SutraProblem(code, message, at == null ? new SourceLocation(file, 1, 1) : new SourceLocation(file, at.line(), at.column())));
    }
}
