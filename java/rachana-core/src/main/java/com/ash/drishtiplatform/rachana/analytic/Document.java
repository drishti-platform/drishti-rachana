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
 * Reads the document-level keys of the analytic profile other than {@code pages}: {@code model}, {@code links}, {@code perspective},
 * {@code measures}, {@code theme}, {@code dates}, {@code as-of}, {@code selection}, {@code filters}, {@code bookmarks}, {@code tablet},
 * {@code tests}, {@code board} and {@code statement} (SPEC 2.14.1). Each returns the value as plain data (maps in a fixed key order,
 * lists, scalars), or null when it has a problem (reported) or is absent. Stateless.
 */
final class Document {

    static final String CODE = "RCH-2307";
    static final int MAX_MEASURES = 200;
    static final int MAX_BOOKMARKS = 100;

    private Document() {}

    static Object read(String key, PNode n, Report report) {
        return read(key, n, null, report);
    }

    /** As above; {@code level} is the language level the Sutra is read at (null: not known), for the keys that are typed from a later level ({@code tests}, 1.7). */
    static Object read(String key, PNode n, String level, Report report) {
        if (n == null || n.value() == null) {
            return null;
        }
        return switch (key) {
            case "model" -> modelRef(n, "model", report);
            case "perspective" -> name(n, "perspective", report);
            case "links" -> links(n, report);
            case "measures" -> measures(n, report);
            case "theme" -> theme(n, report);
            case "dates" -> dates(n, report);
            case "as-of" -> asOf(n, report);
            case "selection" -> word(n, "selection", Analytic.SELECTIONS, report);
            case "filters" -> Filters.read(n, "the document's filters", report);
            case "bookmarks" -> bookmarks(n, report);
            case "tablet" -> tier(n, "tablet", List.of("order", "hide", "span", "wide"), report);
            case "tests" -> tests(n, level, report);
            case "board", "statement" -> hostBlock(n, key, report);
            default -> null;
        };
    }

    // ---- scalars -----------------------------------------------------------------------------------------------------

    /** A model reference: {@code name}, {@code name@major}, or {@code table:<name>} (a table as a model). */
    static String modelRef(PNode n, String what, Report report) {
        if (n.text() == null || !Analytic.MODEL.matcher(n.text()).matches()) {
            report.problem(CODE, what + " names a model: name, name@major (sales@2) or table:<name>", n);
            return null;
        }
        return n.text();
    }

    static String name(PNode n, String what, Report report) {
        if (n.text() == null || !Analytic.LABEL.matcher(n.text()).matches()) {
            report.problem(CODE, what + " is a name (text, at most 120 characters)", n);
            return null;
        }
        return n.text();
    }

    static String word(PNode n, String what, List<String> allowed, Report report) {
        if (n.text() == null || !allowed.contains(n.text())) {
            report.problem(CODE, what + " is one of " + String.join(", ", allowed) + (n.text() == null ? "" : ", not '" + n.text() + "'"), n);
            return null;
        }
        return n.text();
    }

    // ---- links, measures, theme, dates -------------------------------------------------------------------------------

    /** {@code links}: each a list of two or more fields that mean the same thing ({@code [a.region, b.region]}), or {@code { fields: [...] }}. */
    private static List<List<String>> links(PNode n, Report report) {
        if (!n.isList() || n.list().isEmpty() || n.list().size() > 100) {
            report.problem(CODE, "links is a list of field groups: [[orders.region, targets.region]]", n);
            return null;
        }
        List<List<String>> out = new ArrayList<>();
        boolean ok = true;
        for (PNode g : n.list()) {
            PNode items = g.isMap() ? g.map().get("fields") : g;
            if (g.isMap() && !g.map().keySet().equals(Set.of("fields"))) {
                report.problem(CODE, "a link is a list of fields, or { fields: [...] }", g);
                ok = false;
                continue;
            }
            if (items == null || !items.isList() || items.list().size() < 2 || items.list().stream().anyMatch(i -> i.text() == null || i.text().isBlank())) {
                report.problem(CODE, "a link names two or more fields that mean the same thing", g);
                ok = false;
                continue;
            }
            out.add(items.list().stream().map(PNode::text).toList());
        }
        return ok ? out : null;
    }

    /** {@code measures}: {@code name: expr} or {@code name: { expr, format?, description? }}; the expression is the model checker's to read. */
    private static Map<String, Object> measures(PNode n, Report report) {
        if (!n.isMap() || n.map().isEmpty() || n.map().size() > MAX_MEASURES) {
            report.problem(CODE, "measures maps a name to its expression (at most " + MAX_MEASURES + "): total: \"sum(sales.amount)\"", n);
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        boolean ok = true;
        for (Map.Entry<String, PNode> e : n.map().entrySet()) {
            PNode v = e.getValue();
            if (!Analytic.LABEL.matcher(e.getKey()).matches()) {
                report.problem(CODE, "a measure's name is text of at most 120 characters", v);
                ok = false;
            } else if (v.isMap()) {
                Map<String, Object> one = new LinkedHashMap<>();
                for (Map.Entry<String, PNode> k : v.map().entrySet()) {
                    if (!List.of("expr", "format", "description").contains(k.getKey())) {
                        report.problem("RCH-2011", "unknown key '" + k.getKey() + "' in measure '" + e.getKey() + "'; it takes expr, format, description", k.getValue());
                        ok = false;
                    } else if (k.getValue().text() == null || k.getValue().text().isBlank()) {
                        report.problem(CODE, "'" + k.getKey() + "' of measure '" + e.getKey() + "' is text", k.getValue());
                        ok = false;
                    }
                }
                if (v.map().get("expr") == null) {
                    report.problem("RCH-2010", "measure '" + e.getKey() + "' needs expr: its expression", v);
                    ok = false;
                } else if (ok) {
                    for (String k : List.of("expr", "format", "description")) {
                        if (v.map().get(k) != null) {
                            one.put(k, v.map().get(k).text());
                        }
                    }
                    out.put(e.getKey(), one);
                }
            } else if (v.text() == null || v.text().isBlank()) {
                report.problem(CODE, "measure '" + e.getKey() + "' is its expression (text)", v);
                ok = false;
            } else {
                Map<String, Object> one = new LinkedHashMap<>();
                one.put("expr", v.text());
                out.put(e.getKey(), one);
            }
        }
        return ok ? out : null;
    }

    private static Map<String, Object> theme(PNode n, Report report) {
        if (!n.isMap()) {
            report.problem(CODE, "theme is { use | palette | background }", n);
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        boolean ok = true;
        for (Map.Entry<String, PNode> e : n.map().entrySet()) {
            PNode v = e.getValue();
            switch (e.getKey()) {
                case "use", "background" -> {
                    if (v.text() == null || v.text().isBlank()) {
                        report.problem(CODE, "theme." + e.getKey() + " is text", v);
                        ok = false;
                    }
                }
                case "palette" -> {
                    if (!v.isList() || v.list().isEmpty() || v.list().size() > 24 || v.list().stream().anyMatch(c -> c.text() == null || c.text().isBlank())) {
                        report.problem(CODE, "theme.palette is a list of 1 to 24 colours", v);
                        ok = false;
                    }
                }
                default -> {
                    report.problem("RCH-2011", "unknown key '" + e.getKey() + "' in theme; it takes use, palette, background", v);
                    ok = false;
                }
            }
        }
        if (n.map().containsKey("use") && n.map().containsKey("palette")) {
            report.problem(CODE, "theme is a named theme (use) or a palette, not both", n);
            ok = false;
        }
        if (ok) {
            for (String k : List.of("use", "palette", "background")) {
                if (n.map().get(k) != null) {
                    out.put(k, n.map().get(k).plain());
                }
            }
        }
        return ok ? out : null;
    }

    private static boolean dateText(PNode n) {
        return n.text() != null && (Analytic.ISO_DATE.matcher(n.text()).matches() || Analytic.RELATIVE.matcher(n.text()).matches());
    }

    private static Map<String, Object> dates(PNode n, Report report) {
        if (!n.isMap() || !n.map().keySet().stream().allMatch(k -> k.equals("from") || k.equals("to"))) {
            report.problem(CODE, "dates is { from, to }: each a date (2026-01-31) or a relative name (month-start)", n);
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        boolean ok = true;
        for (String k : List.of("from", "to")) {
            PNode v = n.map().get(k);
            if (v != null && !dateText(v)) {
                report.problem(CODE, "dates." + k + " is a date (2026-01-31) or a relative name (month-start)", v);
                ok = false;
            } else if (v != null) {
                out.put(k, v.text());
            }
        }
        return ok ? out : null;
    }

    private static String asOf(PNode n, Report report) {
        if (!dateText(n)) {
            report.problem(CODE, "as-of is per-table, aligned, a date (2026-01-31) or a relative name (prior-business-day)", n);
            return null;
        }
        return n.text();
    }

    // ---- bookmarks ---------------------------------------------------------------------------------------------------

    /** {@code bookmarks}: a list of {@code { name, page?, controls?: { id: values }, filters? }}; the page is checked against the pages. */
    private static List<Map<String, Object>> bookmarks(PNode n, Report report) {
        if (!n.isList() || n.list().size() > MAX_BOOKMARKS) {
            report.problem(CODE, "bookmarks is a list (at most " + MAX_BOOKMARKS + ") of { name, page, controls, filters }", n);
            return null;
        }
        List<Map<String, Object>> out = new ArrayList<>();
        Set<String> names = new LinkedHashSet<>();
        boolean ok = true;
        for (PNode b : n.list()) {
            if (!b.isMap()) {
                report.problem(CODE, "a bookmark is { name, page, controls, filters }", b);
                ok = false;
                continue;
            }
            Map<String, PNode> m = b.map();
            for (Map.Entry<String, PNode> e : m.entrySet()) {
                if (!List.of("name", "page", "controls", "filters").contains(e.getKey())) {
                    report.problem("RCH-2011", "unknown key '" + e.getKey() + "' in a bookmark; it takes name, page, controls, filters", e.getValue());
                    ok = false;
                }
            }
            PNode nm = m.get("name");
            if (nm == null || nm.text() == null || !Analytic.LABEL.matcher(nm.text()).matches()) {
                report.problem(CODE, "a bookmark has a name (text)", nm == null ? b : nm);
                ok = false;
                continue;
            }
            if (!names.add(nm.text())) {
                report.problem("RCH-2024", "duplicate bookmark '" + nm.text() + "'", nm);
                ok = false;
            }
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("name", nm.text());
            PNode page = m.get("page");
            if (page != null) {
                if (page.text() == null || !Analytic.PAGE_ID.matcher(page.text()).matches()) {
                    report.problem(CODE, "a bookmark's page is the id of a page", page);
                    ok = false;
                } else {
                    one.put("page", page.text());
                }
            }
            PNode controls = m.get("controls");
            if (controls != null) {
                if (!controls.isMap() || controls.map().values().stream().anyMatch(v -> v.isMap())) {
                    report.problem(CODE, "a bookmark's controls map a control's id to its value (a value, or a list of values)", controls);
                    ok = false;
                } else {
                    one.put("controls", controls.plain());
                }
            }
            List<Map<String, Object>> f = Filters.read(m.get("filters"), "the bookmark's filters", report);
            if (m.get("filters") != null && f == null) {
                ok = false;
            } else if (f != null) {
                one.put("filters", f);
            }
            out.add(one);
        }
        return ok ? out : null;
    }

    // ---- phone and tablet tiers ---------------------------------------------------------------------------------------

    /** {@code { order, hide, span, wide }} (the tablet, and a page's phone): ids of panels; {@code span} maps an id to 1..12 columns. */
    static Map<String, Object> tier(PNode n, String what, List<String> allowed, Report report) {
        if (!n.isMap()) {
            report.problem("RCH-2310", what + " is a mapping of " + String.join(", ", allowed), n);
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        boolean ok = true;
        for (Map.Entry<String, PNode> e : n.map().entrySet()) {
            PNode v = e.getValue();
            if (!allowed.contains(e.getKey())) {
                report.problem("RCH-2011", "unknown key '" + e.getKey() + "' in " + what + "; it takes " + String.join(", ", allowed), v);
                ok = false;
            } else if ("span".equals(e.getKey())) {
                if (!v.isMap() || v.map().values().stream().anyMatch(s -> !(s.value() instanceof Long l && l >= 1 && l <= 12))) {
                    report.problem("RCH-2310", what + ".span maps a panel's id to its columns, 1 to 12", v);
                    ok = false;
                } else {
                    out.put("span", v.plain());
                }
            } else if ("default".equals(e.getKey()) || "summary".equals(e.getKey())) {
                if (v.text() == null) {
                    report.problem("RCH-2310", what + "." + e.getKey() + " is text", v);
                    ok = false;
                } else {
                    out.put(e.getKey(), v.text());
                }
            } else if (!v.isList() || v.list().stream().anyMatch(i -> i.text() == null || i.text().isBlank())) {
                report.problem("RCH-2310", what + "." + e.getKey() + " is a list of panel ids", v);
                ok = false;
            } else {
                out.put(e.getKey(), v.plain());
            }
        }
        return ok ? out : null;
    }

    // ---- tests and host blocks ---------------------------------------------------------------------------------------

    private static List<Object> tests(PNode n, String level, Report report) {
        if (!n.isList() || n.list().size() > 500 || n.list().stream().anyMatch(t -> !t.isMap())) {
            report.problem(CODE, "tests is a list (at most 500) of expected values, each a mapping", n);
            return null;
        }
        if (com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(level, TestItems.SINCE) && !TestItems.check(n.list(), report)) {      // language 1.7 types the items (SPEC 2.15.12); 1.6 reads any mapping
            return null;
        }
        return new ArrayList<>(n.list().stream().map(PNode::plain).toList());
    }

    /** {@code board} and {@code statement} are carried as written and checked by the host (SPEC 2.14.1). */
    private static Map<String, Object> hostBlock(PNode n, String key, Report report) {
        if (!n.isMap()) {
            report.problem(CODE, key + " is a mapping, checked by the host", n);
            return null;
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> plain = (Map<String, Object>) n.plain();
        return plain;
    }
}
