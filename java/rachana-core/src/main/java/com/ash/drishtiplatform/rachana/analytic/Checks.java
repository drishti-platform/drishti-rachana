/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.analytic;

import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.parse.PNode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The checks of the analytic profile that need the whole Sutra read: every page, panel, bookmark and control a name refers to exists
 * ({@code RCH-2304}), a panel with {@code wells} has a model ({@code RCH-2303}), {@code at:} is used on a placed page ({@code RCH-2305}),
 * and the tiers and interactions name the panels of their page ({@code RCH-2310}, {@code RCH-2311}). One call per Sutra; stateless.
 */
public final class Checks {

    private Checks() {}

    /**
     * Checks one Sutra.
     *
     * @param ext the profile's values by key ({@code pages} as {@link AnalyticPages}, the others as read)
     * @param panels every panel of the Sutra, in order (a tab's and a group's panels included)
     * @param controls the profile's reading of the controls, by id ({@link Prepass.Result#controls})
     * @param refs the pages and bookmarks effects name
     * @param root the Sutra's root node, where a problem with no node of its own is placed
     * @param controlIds the ids of every control of the Sutra
     */
    public static void run(Map<String, Object> ext, List<Panel> panels, Map<String, Map<String, Object>> controls, List<Prepass.Ref> refs,
            Set<String> controlIds, PNode root, Report report) {
        AnalyticPages pages = ext.get(AnalyticPages.KEY) instanceof AnalyticPages p ? p : null;
        Set<String> pageIds = new LinkedHashSet<>();
        Set<String> tooltips = new LinkedHashSet<>();
        if (pages != null) {
            pages.pages().forEach(p -> {
                pageIds.add(p.id());
                if (p.tooltip()) {
                    tooltips.add(p.id());
                }
            });
        }
        Set<String> panelIds = new LinkedHashSet<>();
        panels.forEach(p -> panelIds.add(p.id()));
        Set<String> bookmarks = new LinkedHashSet<>();
        if (ext.get("bookmarks") instanceof List<?> l) {
            for (Object b : l) {
                bookmarks.add(String.valueOf(((Map<?, ?>) b).get("name")));
                Object page = ((Map<?, ?>) b).get("page");
                if (page != null && !pageIds.contains(page.toString())) {
                    report.problem("RCH-2304", "bookmark '" + ((Map<?, ?>) b).get("name") + "' names the page '" + page + "', which this Sutra does not have", root);
                }
                if (((Map<?, ?>) b).get("controls") instanceof Map<?, ?> cs) {
                    cs.keySet().stream().filter(c -> !controlIds.contains(String.valueOf(c))).forEach(c ->
                            report.problem("RCH-2304", "bookmark '" + ((Map<?, ?>) b).get("name") + "' sets the control '" + c + "', which this Sutra does not have", root));
                }
            }
        }
        for (Prepass.Ref r : refs) {
            boolean page = "page".equals(r.kind());
            if (!(page ? pageIds : bookmarks).contains(r.name())) {
                report.problem("RCH-2304", (page ? "goto-page names the page '" : "apply-bookmark names the bookmark '") + r.name() + "', which this Sutra does not have", r.at());
            }
        }
        controls.forEach((id, c) -> {
            if (c.get("page") instanceof String pg && !pageIds.contains(pg)) {
                report.problem("RCH-2304", "control '" + id + "' reaches the page '" + pg + "', which this Sutra does not have", root);
            }
        });
        boolean model = ext.get("model") != null;
        for (Panel p : panels) {
            PNode at = new PNode(null, p.location().line(), p.location().column());
            Map<String, Object> o = p.options();
            if (o.containsKey("wells") && !model && o.get("model") == null) {
                report.problem("RCH-2303", "panel '" + p.id() + "' has wells and no model: write model: at the top of the Sutra, or on the panel", at);
            }
            if (o.containsKey("hierarchy") && !o.containsKey("wells")) {
                report.problem("RCH-2303", "panel '" + p.id() + "' drills along a hierarchy and has no wells to drill: write wells", at);
            }
            if (o.containsKey("at") && p.kind() != com.ash.drishtiplatform.rachana.model.PanelKind.THREAD) {     // a thread names its time column at: no grid cell
                AnalyticPages.Page pg = pages == null ? null : pages.pageOf(p.id());
                if (pg == null || !pg.placed()) {
                    report.problem("RCH-2305", "panel '" + p.id() + "' has at:, which needs a page whose layout is { grid: placed }", at);
                }
            }
            if (o.get("drill-to") instanceof Map<?, ?> d && !pageIds.contains(String.valueOf(d.get("page")))) {
                report.problem("RCH-2304", "panel '" + p.id() + "' drills to the page '" + d.get("page") + "', which this Sutra does not have", at);
            }
            if (o.get("tooltip") instanceof String t && !tooltips.contains(t)) {
                report.problem("RCH-2304", "panel '" + p.id() + "' shows the tooltip page '" + t + "'"
                        + (pageIds.contains(t) ? ", which is not a tooltip page (write tooltip: true on it)" : ", which this Sutra does not have"), at);
            }
            if (o.get(PanelKeys.QUERY_SORT) instanceof List<?> sorts) {                    // language 1.7: sort by a field parameter
                for (Object e : sorts) {
                    if (e instanceof Map<?, ?> one && one.get("by") instanceof Map<?, ?> param) {
                        String id = String.valueOf(param.get("param"));
                        if (!controlIds.contains(id)) {
                            report.problem("RCH-2304", "panel '" + p.id() + "' sorts by the field parameter '" + id + "', which this Sutra does not have as a control", at);
                        } else if (controls.get(id) == null || !controls.get(id).containsKey("field-parameter")) {
                            report.problem("RCH-2308", "panel '" + p.id() + "' sorts by the control '" + id + "', which is not a field parameter (field-parameter: names the model's parameter)", at);
                        }
                    }
                }
            }
            if (o.get("wells") instanceof Map<?, ?> w) {
                for (Object entries : w.values()) {
                    for (Object e : (List<?>) entries) {
                        if (e instanceof Map<?, ?> param && !(controls.get(String.valueOf(param.get("param"))) != null
                                && controls.get(String.valueOf(param.get("param"))).containsKey("field-parameter"))) {
                            report.problem("RCH-2304", "panel '" + p.id() + "' reads the field parameter '" + param.get("param")
                                    + "': a control of that id with field-parameter: names the model's parameter", at);
                        }
                    }
                }
            }
        }
        if (pages != null) {
            for (AnalyticPages.Page pg : pages.pages()) {
                pageChecks(pg, root, report);
            }
        }
        if (ext.get("tablet") instanceof Map<?, ?> t) {
            tierIds("tablet", t, panelIds, root, report);
        }
        if (ext.get("tests") instanceof List<?> && ext.get(com.ash.drishtiplatform.rachana.model.Sutra.LEVEL) instanceof String level          // language 1.7: a test names a panel of this Sutra
                && com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(level, TestItems.SINCE)) {
            for (PNode named : TestItems.panelNodes(root == null ? null : root.map().get("tests"))) {
                if (!panelIds.contains(named.text())) {
                    report.problem("RCH-2304", "a test names the panel '" + named.text() + "', which this Sutra does not have", named);
                }
            }
        }
    }

    private static void pageChecks(AnalyticPages.Page pg, PNode root, Report report) {
        pg.interactions().forEach((src, row) -> {
            if (!pg.panels().contains(src)) {
                report.problem("RCH-2311", "page '" + pg.id() + "' interactions name the panel '" + src + "', which is not on the page", pageNode(pg, root));
            }
            row.keySet().stream().filter(t -> !pg.panels().contains(t)).forEach(t ->
                    report.problem("RCH-2311", "page '" + pg.id() + "' interactions name the panel '" + t + "', which is not on the page", pageNode(pg, root)));
        });
        if (pg.phone() != null) {
            tierIds("page '" + pg.id() + "' phone", pg.phone(), new LinkedHashSet<>(pg.panels()), pageNode(pg, root), report);
        }
        if (pg.tablet() != null) {
            tierIds("page '" + pg.id() + "' tablet", pg.tablet(), new LinkedHashSet<>(pg.panels()), pageNode(pg, root), report);
        }
    }

    private static PNode pageNode(AnalyticPages.Page pg, PNode root) {
        return pg.nodes().isEmpty() ? root : pg.nodes().get(0);
    }

    private static void tierIds(String what, Map<?, ?> tier, Set<String> ids, PNode at, Report report) {
        List<String> named = new ArrayList<>();
        for (String k : List.of("order", "hide", "wide")) {
            if (tier.get(k) instanceof List<?> l) {
                l.forEach(i -> named.add(String.valueOf(i)));
            }
        }
        if (tier.get("span") instanceof Map<?, ?> s) {
            s.keySet().forEach(i -> named.add(String.valueOf(i)));
        }
        named.stream().filter(i -> !ids.contains(i)).forEach(i ->
                report.problem("RCH-2310", what + " names the panel '" + i + "', which is not " + (what.startsWith("page") ? "on the page" : "in this Sutra"), at));
    }
}
