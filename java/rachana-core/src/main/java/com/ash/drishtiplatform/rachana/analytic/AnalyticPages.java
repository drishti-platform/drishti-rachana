/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.analytic;

import com.ash.drishtiplatform.rachana.parse.PNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The top-level {@code pages:} of a Sutra of the analytic profile (SPEC 2.14.2): up to {@link Analytic#MAX_PAGES} pages, each with its own
 * panels, filters and arguments, exclusive with a top-level {@code panels:}. The panels of every page are panels of the Sutra (their ids
 * are unique across it); {@link Page#panels()} lists the ids each page holds, in the order written.
 *
 * @param pages the pages in the order written
 */
public record AnalyticPages(List<Page> pages) {

    /** The key. */
    public static final String KEY = "pages";

    static final String CODE = "RCH-2301";

    /**
     * One page.
     *
     * @param id its id (lower-case kebab)
     * @param title a template for its title, or null
     * @param filters the page's filters ({@code Filters}), possibly empty
     * @param args the page's arguments as written (a mapping or a list), or null
     * @param tooltip true: the page is a tooltip (left out of the tabs; opened over a panel)
     * @param drillTarget the fields a drill-through into this page carries; empty: the page is no target
     * @param layout {@code grid}, {@code board} or {@code statement}, or a mapping that also says {@code grid: placed}
     * @param interactions the page's matrix: source panel id to target panel id to {@code filter}, {@code highlight} or {@code none}
     * @param phone the page's phone tier ({@code order}, {@code hide}, {@code span}, {@code wide}, ...), or null
     * @param tablet the page's tablet tier, or null
     * @param panels the ids of the panels written on the page (a panel brought by a {@code use:} names its id when expanded)
     * @param nodes the page's panel items as written, for the grammar to read (not part of a compile result)
     * @param interact the page's linked brushing, {@code filter}, {@code highlight} or {@code none} (language level 1.7, SPEC 2.15), or null: the document's
     */
    public record Page(String id, String title, List<Map<String, Object>> filters, Object args, boolean tooltip, List<String> drillTarget, Object layout,
            Map<String, Map<String, String>> interactions, Map<String, Object> phone, Map<String, Object> tablet, List<String> panels, List<PNode> nodes, String interact) {

        /** A page without its own {@code interact} (language level 1.7 adds it). */
        public Page(String id, String title, List<Map<String, Object>> filters, Object args, boolean tooltip, List<String> drillTarget, Object layout,
                Map<String, Map<String, String>> interactions, Map<String, Object> phone, Map<String, Object> tablet, List<String> panels, List<PNode> nodes) {
            this(id, title, filters, args, tooltip, drillTarget, layout, interactions, phone, tablet, panels, nodes, null);
        }

        /** Whether the layout asks for panels placed by {@code at:}. */
        public boolean placed() {
            return layout instanceof Map<?, ?> m && "placed".equals(m.get("grid"));
        }
    }

    /** The page {@code id}, or null. */
    public Page page(String id) {
        return pages.stream().filter(p -> p.id().equals(id)).findFirst().orElse(null);
    }

    /** The page that holds the panel {@code id}, or null. */
    public Page pageOf(String panelId) {
        return pages.stream().filter(p -> p.panels().contains(panelId)).findFirst().orElse(null);
    }

    /** Every page's panel items, in order (what the Sutra's panels grow by). */
    public List<PNode> nodes() {
        List<PNode> out = new ArrayList<>();
        pages.forEach(p -> out.addAll(p.nodes()));
        return out;
    }

    static AnalyticPages read(PNode n, PNode root, Report report) {
        if (n == null || n.value() == null) {
            return null;
        }
        if (root.isMap() && root.map().containsKey("panels")) {
            report.problem("RCH-2300", "a Sutra with pages: holds its panels in the pages: write panels: inside each page and remove the top-level panels:", n);
            return null;
        }
        if (!n.isList() || n.list().isEmpty() || n.list().size() > Analytic.MAX_PAGES) {
            report.problem(CODE, "pages is a list of 1 to " + Analytic.MAX_PAGES + " pages, each { id, title, filters, layout, panels }", n);
            return null;
        }
        List<Page> out = new ArrayList<>();
        Set<String> ids = new LinkedHashSet<>();
        boolean ok = true;
        for (PNode p : n.list()) {
            Page page = page(p, report);
            if (page == null) {
                ok = false;
            } else if (!ids.add(page.id())) {
                report.problem(CODE, "duplicate page id '" + page.id() + "'", p.map().get("id"));
                ok = false;
            } else {
                out.add(page);
            }
        }
        return ok ? new AnalyticPages(List.copyOf(out)) : null;
    }

    private static final List<String> KEYS = List.of("id", "title", "filters", "args", "tooltip", "drill-target", "layout", "interactions", "phone", "tablet",
            "panels", com.ash.drishtiplatform.rachana.model.Interact.KEY);

    private static Page page(PNode p, Report report) {
        if (!p.isMap()) {
            report.problem(CODE, "a page is { id, title, filters, layout, panels }", p);
            return null;
        }
        Map<String, PNode> m = p.map();
        boolean ok = true;
        for (Map.Entry<String, PNode> e : m.entrySet()) {
            if (!KEYS.contains(e.getKey())) {
                report.problem("RCH-2011", "unknown key '" + e.getKey() + "' in a page; it takes " + String.join(", ", KEYS), e.getValue());
                ok = false;
            }
        }
        PNode id = m.get("id");
        if (id == null || id.text() == null || !Analytic.PAGE_ID.matcher(id.text()).matches()) {
            report.problem(CODE, "a page needs an id: lower-case kebab, 1 to 64 characters", id == null ? p : id);
            return null;
        }
        String title = null;
        if (m.get("title") != null) {
            title = m.get("title").text();
            if (title == null) {
                report.problem(CODE, "a page's title is text (a template)", m.get("title"));
                ok = false;
            }
        }
        List<Map<String, Object>> filters = Filters.read(m.get("filters"), "page '" + id.text() + "' filters", report);
        ok &= m.get("filters") == null || filters != null;
        boolean tooltip = false;
        if (m.get("tooltip") != null) {
            if (m.get("tooltip").value() instanceof Boolean b) {
                tooltip = b;
            } else {
                report.problem(CODE, "tooltip is true or false", m.get("tooltip"));
                ok = false;
            }
        }
        List<String> drill = new ArrayList<>();
        if (m.get("drill-target") != null) {
            PNode d = m.get("drill-target");
            if (!d.isList() || d.list().stream().anyMatch(f -> f.text() == null || f.text().isBlank())) {
                report.problem(CODE, "drill-target is a list of the fields a drill-through carries into this page", d);
                ok = false;
            } else {
                d.list().forEach(f -> drill.add(f.text()));
            }
        }
        if (tooltip && !drill.isEmpty()) {
            report.problem(CODE, "a tooltip page is opened over a panel: it is not also a drill-through target", p);
            ok = false;
        }
        PNode args = m.get("args");
        if (args != null && !(args.isMap() || args.isList())) {
            report.problem(CODE, "args is a list or a mapping of the page's arguments", args);
            ok = false;
        }
        Object layout = layout(m.get("layout"), report);
        ok &= m.get("layout") == null || layout != null;
        Map<String, Map<String, String>> interactions = interactions(m.get("interactions"), report);
        ok &= m.get("interactions") == null || interactions != null;
        Map<String, Object> phone = m.get("phone") == null ? null : Document.tier(m.get("phone"), "phone", List.of("order", "default", "summary", "hide", "span", "wide"), report);
        Map<String, Object> tablet = m.get("tablet") == null ? null : Document.tier(m.get("tablet"), "tablet", List.of("order", "hide", "span", "wide"), report);
        ok &= (m.get("phone") == null || phone != null) && (m.get("tablet") == null || tablet != null);
        String interact = null;
        if (m.get(com.ash.drishtiplatform.rachana.model.Interact.KEY) != null) {              // language 1.7, SPEC 2.15 (the level is checked by the builder)
            PNode word = m.get(com.ash.drishtiplatform.rachana.model.Interact.KEY);
            if (word.text() != null && com.ash.drishtiplatform.rachana.model.Interact.MODES.contains(word.text())) {
                interact = word.text();
            } else {
                report.problem(CODE, "a page's interact is one of " + String.join(", ", com.ash.drishtiplatform.rachana.model.Interact.MODES)
                        + (word.text() == null ? "" : ", not '" + word.text() + "'"), word);
                ok = false;
            }
        }
        PNode panels = m.get("panels");
        List<PNode> nodes = new ArrayList<>();
        List<String> panelIds = new ArrayList<>();
        if (panels != null) {
            if (!panels.isList()) {
                report.problem(CODE, "panels is a list of panels", panels);
                ok = false;
            } else {
                for (PNode x : panels.list()) {
                    nodes.add(x);
                    if (x.isMap() && x.map().get("id") != null && x.map().get("id").text() != null) {
                        panelIds.add(x.map().get("id").text());
                    }
                }
            }
        }
        return ok ? new Page(id.text(), title, filters == null ? List.of() : filters, args == null ? null : args.plain(), tooltip, List.copyOf(drill), layout,
                interactions == null ? Map.of() : interactions, phone, tablet, List.copyOf(panelIds), List.copyOf(nodes), interact) : null;
    }

    private static Object layout(PNode n, Report report) {
        if (n == null || n.value() == null) {
            return null;
        }
        if (n.isScalar()) {
            return Document.word(n, "a page's layout", Analytic.PAGE_LAYOUTS, report);
        }
        if (!n.isMap()) {
            report.problem(CODE, "a page's layout is grid, board, statement, or a mapping such as { grid: placed }", n);
            return null;
        }
        PNode grid = n.map().get("grid");
        if (grid != null && !(grid.text() != null && List.of("placed", "flow").contains(grid.text()))) {
            report.problem(CODE, "layout.grid is placed (panels carry at: { x, y, w, h }) or flow", grid);
            return null;
        }
        return n.plain();
    }

    private static Map<String, Map<String, String>> interactions(PNode n, Report report) {
        if (n == null || n.value() == null) {
            return null;
        }
        if (!n.isMap() || n.map().values().stream().anyMatch(v -> !v.isMap())) {
            report.problem("RCH-2311", "interactions maps a source panel to { target: filter | highlight | none }", n);
            return null;
        }
        Map<String, Map<String, String>> out = new LinkedHashMap<>();
        boolean ok = true;
        for (Map.Entry<String, PNode> src : n.map().entrySet()) {
            Map<String, String> row = new LinkedHashMap<>();
            for (Map.Entry<String, PNode> t : src.getValue().map().entrySet()) {
                if (t.getValue().text() == null || !Analytic.INTERACTIONS.contains(t.getValue().text())) {
                    report.problem("RCH-2311", "an interaction is one of " + String.join(", ", Analytic.INTERACTIONS), t.getValue());
                    ok = false;
                } else {
                    row.put(t.getKey(), t.getValue().text());
                }
            }
            out.put(src.getKey(), row);
        }
        return ok ? out : null;
    }
}
