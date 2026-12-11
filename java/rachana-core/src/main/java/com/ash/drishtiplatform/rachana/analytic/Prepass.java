/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.analytic;

import com.ash.drishtiplatform.rachana.parse.PNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the compiler does to a Sutra of the analytic profile before Core's readers see it (SPEC 2.14.5, 2.14.6). It rewrites nothing of the
 * text: it builds the tree Core reads, so that what Core already checks (a control's value, an effect's shape) stays Core's:
 *
 * <ul>
 * <li>a control's profile keys ({@code field}, {@code style}, {@code scope}, {@code sync}, {@code field-parameter}, {@code windows}) and the kind
 *     {@code relative-date} are read here and kept apart (in {@link Result#controls}); Core is given the nearest Core control (a
 *     {@code relative-date} is a {@code date-range}, a list control with a {@code field} may leave out {@code options});</li>
 * <li>the effects {@code goto-page: <page>} and {@code apply-bookmark: <name>} become the host effect {@code analytic.goto-page} and
 *     {@code analytic.apply-bookmark} with the name as its argument, which every ViewModel contract already carries; the names are checked
 *     against the pages and the bookmarks by {@link Checks}.</li>
 * </ul>
 */
public final class Prepass {

    private Prepass() {}

    /** A page or a bookmark an effect names, to be checked once the pages and bookmarks are read. */
    public record Ref(String kind, String name, PNode at) {}

    /**
     * What the pass found.
     *
     * @param root the tree Core reads
     * @param controls the profile's reading of each control that has any: id to {@code kind}, {@code field}, {@code style}, {@code scope},
     *     {@code sync}, {@code page}, {@code field-parameter}, {@code windows}, {@code default} (in this order)
     * @param refs the pages and bookmarks the effects name
     */
    public record Result(PNode root, Map<String, Map<String, Object>> controls, List<Ref> refs) {}

    /** The pass over {@code root}. */
    public static Result run(PNode root, Report report) {
        Map<String, Map<String, Object>> controls = new LinkedHashMap<>();
        List<Ref> refs = new ArrayList<>();
        PNode out = root;
        if (root.isMap()) {
            Map<String, PNode> m = new LinkedHashMap<>(root.map());
            PNode c = m.get("controls");
            if (c != null && c.isList()) {
                List<PNode> list = new ArrayList<>();
                for (PNode one : c.list()) {
                    list.add(control(one, controls, report));
                }
                m.put("controls", new PNode(list, c.line(), c.column()));
            }
            out = new PNode(m, root.line(), root.column());
        }
        out = effects(out, refs, report);
        return new Result(out, controls, refs);
    }

    /**
     * For a host that has not loaded the profile, at language level 1.6: every control key, control kind and effect of the profile in
     * {@code root} is {@code RCH-2060}, naming the profile (SPEC 2.1 rule 5).
     */
    public static void refuse(PNode root, Report report) {
        if (!root.isMap()) {
            return;
        }
        PNode c = root.map().get("controls");
        if (c != null && c.isList()) {
            for (PNode one : c.list()) {
                if (!one.isMap()) {
                    continue;
                }
                for (Map.Entry<String, PNode> e : one.map().entrySet()) {
                    if (Analytic.CONTROL_KEYS.contains(e.getKey())) {
                        report.problem("RCH-2060", "'" + e.getKey() + "' on a control " + Analytic.MISSING, e.getValue());
                    }
                }
                PNode kind = one.map().get("kind");
                if (kind != null && Analytic.RELATIVE_DATE.equals(kind.text())) {
                    report.problem("RCH-2060", "the control kind 'relative-date' " + Analytic.MISSING, kind);
                }
            }
        }
        effectWords(root, report);
    }

    private static void effectWords(PNode n, Report report) {
        if (n.isList()) {
            n.list().forEach(i -> effectWords(i, report));
        } else if (n.isMap()) {
            for (Map.Entry<String, PNode> e : n.map().entrySet()) {
                if (Analytic.EFFECTS.contains(e.getKey())) {
                    report.problem("RCH-2060", "the effect '" + e.getKey() + "' " + Analytic.MISSING, e.getValue());
                } else {
                    effectWords(e.getValue(), report);
                }
            }
        }
    }

    // ---- controls ----------------------------------------------------------------------------------------------------

    private static final List<String> KEYS = List.of("field", "style", "scope", "sync", "field-parameter", "windows", "page");

    private static PNode control(PNode n, Map<String, Map<String, Object>> controls, Report report) {
        if (!n.isMap()) {
            return n;
        }
        Map<String, PNode> m = new LinkedHashMap<>(n.map());
        boolean relative = m.get("kind") != null && Analytic.RELATIVE_DATE.equals(m.get("kind").text());
        boolean any = relative || KEYS.stream().anyMatch(m::containsKey);
        if (!any) {
            return n;
        }
        String id = m.get("id") == null ? null : m.get("id").text();
        Map<String, Object> mine = new LinkedHashMap<>();
        boolean ok = true;
        String kind = m.get("kind") == null ? null : m.get("kind").text();
        mine.put("kind", kind);
        PNode field = m.remove("field");
        if (field != null) {
            if (field.text() == null || field.text().isBlank() || field.text().length() > 200) {
                report.problem("RCH-2308", "a control's field is the model field its choice filters (table.column)", field);
                ok = false;
            } else {
                mine.put("field", field.text());
            }
        }
        ok &= word(m.remove("style"), "style", Analytic.STYLES, mine, report);
        ok &= word(m.remove("scope"), "scope", Analytic.SCOPES, mine, report);
        PNode sync = m.remove("sync");
        if (sync != null) {
            if (sync.text() == null || !Analytic.PAGE_ID.matcher(sync.text()).matches()) {
                report.problem("RCH-2308", "a control's sync is the name of a group of controls that keep one choice (lower-case kebab)", sync);
                ok = false;
            } else {
                mine.put("sync", sync.text());
            }
        }
        PNode page = m.remove("page");
        if (page != null) {
            if (page.text() == null || !Analytic.PAGE_ID.matcher(page.text()).matches()) {
                report.problem("RCH-2308", "a control's page is the id of the one page its choice reaches and is shown on (lower-case kebab)", page);
                ok = false;
            } else if ("report".equals(mine.get("scope"))) {
                report.problem("RCH-2308", "a control of scope report reaches every page: it takes no page", page);
                ok = false;
            } else {
                mine.put("page", page.text());                // language 1.7, SPEC 2.14.5; Checks finds the page
            }
        }
        PNode param = m.remove("field-parameter");
        if (param != null) {
            if (param.text() == null || param.text().isBlank()) {
                report.problem("RCH-2308", "a control's field-parameter names the model's parameter the reader's choice sets", param);
                ok = false;
            } else {
                mine.put("field-parameter", param.text());
            }
        }
        PNode windows = m.remove("windows");
        if (windows != null) {
            if (!relative) {
                report.problem("RCH-2308", "windows belongs to a relative-date control", windows);
                ok = false;
            } else if (!windows.isList() || windows.list().isEmpty() || windows.list().size() > 30
                    || windows.list().stream().anyMatch(w -> w.text() == null || !Analytic.WINDOW.matcher(w.text()).matches())) {
                report.problem("RCH-2308", "windows is a list of the windows of the business calendar the control offers (last-7-days, month-to-date)", windows);
                ok = false;
            } else {
                mine.put("windows", windows.plain());
            }
        }
        if (relative) {
            m.put("kind", new PNode("date-range", m.get("kind").line(), m.get("kind").column()));
            PNode def = m.remove("default");
            if (def != null) {
                if (def.text() == null || !Analytic.WINDOW.matcher(def.text()).matches()) {
                    report.problem("RCH-2308", "the default of a relative-date control is one of its windows", def);
                    ok = false;
                } else {
                    mine.put("default", def.text());
                }
            }
        } else if (kind != null && field != null && List.of("dropdown", "multi-select", "toggle", "segmented", "top-n").contains(kind) && !m.containsKey("options")) {
            m.put("options", new PNode(new ArrayList<PNode>(), field.line(), field.column()));          // the values come from the model's field
        }
        if (id != null && ok) {
            controls.put(id, mine);
        }
        return new PNode(m, n.line(), n.column());
    }

    private static boolean word(PNode v, String key, List<String> allowed, Map<String, Object> mine, Report report) {
        if (v == null) {
            return true;
        }
        if (v.text() == null || !allowed.contains(v.text())) {
            report.problem("RCH-2308", "a control's " + key + " is one of " + String.join(", ", allowed), v);
            return false;
        }
        mine.put(key, v.text());
        return true;
    }

    // ---- effects -----------------------------------------------------------------------------------------------------

    private static PNode effects(PNode n, List<Ref> refs, Report report) {
        if (n.isList()) {
            List<PNode> out = new ArrayList<>();
            boolean changed = false;
            for (PNode i : n.list()) {
                PNode r = effects(i, refs, report);
                changed |= r != i;
                out.add(r);
            }
            return changed ? new PNode(out, n.line(), n.column()) : n;
        }
        if (!n.isMap()) {
            return n;
        }
        for (String word : Analytic.EFFECTS) {
            PNode v = n.map().get(word);
            if (v != null && n.map().keySet().stream().allMatch(k -> k.equals(word) || k.equals("when"))) {
                boolean page = "goto-page".equals(word);
                if (v.text() == null || !(page ? Analytic.PAGE_ID : Analytic.LABEL).matcher(v.text()).matches() || v.text().contains("'")) {
                    report.problem("RCH-2309", word + (page ? " names a page of this Sutra (goto-page: sales)" : " names a bookmark of this Sutra (apply-bookmark: Q4 view)"), v);
                    return n;
                }
                refs.add(new Ref(page ? "page" : "bookmark", v.text(), v));
                Map<String, PNode> m = new LinkedHashMap<>();
                m.put("host", new PNode("analytic." + word, v.line(), v.column()));
                Map<String, PNode> with = new LinkedHashMap<>();
                with.put(page ? "page" : "bookmark", new PNode("'" + v.text() + "'", v.line(), v.column()));
                m.put("with", new PNode(with, v.line(), v.column()));
                if (n.map().get("when") != null) {
                    m.put("when", n.map().get("when"));
                }
                return new PNode(m, n.line(), n.column());
            }
        }
        Map<String, PNode> out = new LinkedHashMap<>();
        boolean changed = false;
        for (Map.Entry<String, PNode> e : n.map().entrySet()) {
            PNode r = effects(e.getValue(), refs, report);
            changed |= r != e.getValue();
            out.put(e.getKey(), r);
        }
        return changed ? new PNode(out, n.line(), n.column()) : n;
    }
}
