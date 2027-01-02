/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.analytic;

import com.ash.drishtiplatform.rachana.model.PanelKind;
import com.ash.drishtiplatform.rachana.parse.PNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the panel keys of the analytic profile (SPEC 2.14.3): {@code wells}, {@code filters}, {@code hierarchy}, {@code drill-to},
 * {@code interacts}, {@code tooltip}, {@code format}, {@code at}, {@code model}, {@code alt}, and, on a panel with {@code wells}, {@code sort}
 * and {@code limit} in their model-query meaning. What a key reads is kept in the panel's options under its own name. Stateless.
 */
public final class PanelKeys {

    static final String CODE = "RCH-2312";

    /** Where a panel with wells keeps its {@code sort} and {@code limit}: apart from the options Core's panels read under those names. */
    public static final String QUERY_SORT = "wells-sort";
    /** The key under which a wells query states its row limit. */
    public static final String QUERY_LIMIT = "wells-limit";

    private PanelKeys() {}

    /**
     * Whether {@code key} of a panel of {@code kind} is one this reader owns: a key of {@link Analytic#PANEL_KEYS} the kind does not already
     * take, or {@code sort} and {@code limit} on a panel that writes {@code wells}.
     */
    public static boolean owns(String key, PanelKind kind, boolean hasWells) {
        if (Analytic.QUERY_KEYS.contains(key)) {
            return hasWells;
        }
        return Analytic.PANEL_KEYS.contains(key) && !kind.accepts(key);
    }

    /**
     * Reads one key into {@code options}.
     *
     * @param m the panel's own mapping (for {@code type}, {@code rows})
     * @param nested true for a panel inside a tab
     */
    public static void read(String key, PNode val, PanelKind kind, String id, boolean nested, Map<String, PNode> m, Map<String, Object> options, Report report) {
        if (nested) {
            report.problem("RCH-2023", "a panel inside a tab cannot have '" + key + "' of its own; put it on the tabs panel", val);
            return;
        }
        switch (key) {
            case "wells" -> {
                PNode type = m.get("type");
                if (m.containsKey("rows")) {
                    report.problem(Wells.CODE, "panel '" + id + "' writes wells and rows: wells read the model, rows read an entry of data:; write one", m.get("rows"));
                    return;
                }
                Map<String, List<Object>> wells = Wells.read(val, kind.id(), type == null ? null : type.text(), id, report);
                if (wells != null) {
                    options.put("wells", wells);
                }
            }
            case "filters" -> {
                List<Map<String, Object>> f = Filters.read(val, "panel '" + id + "' filters", report);
                if (f != null) {
                    options.put("filters", f);
                }
            }
            case "hierarchy" -> put(options, key, Document.name(val, "hierarchy", report));
            case "model" -> put(options, key, Document.modelRef(val, "model", report));
            case "tooltip" -> {
                if (val.text() == null || !Analytic.PAGE_ID.matcher(val.text()).matches()) {
                    report.problem(CODE, "tooltip is the id of a tooltip page of this Sutra", val);
                } else {
                    options.put(key, val.text());
                }
            }
            case "interacts" -> {
                if (val.value() instanceof Boolean b) {
                    options.put(key, b);
                } else {
                    report.problem(CODE, "interacts is true or false", val);
                }
            }
            case "alt" -> {
                if (val.text() == null || val.text().isBlank() || val.text().length() > 500) {
                    report.problem(CODE, "alt is the words a screen reader says (text, at most 500 characters)", val);
                } else {
                    options.put(key, val.text());
                }
            }
            case "drill-to" -> drillTo(val, options, report);
            case "format" -> {
                if (!val.isMap()) {
                    report.problem("RCH-2306", "format is a mapping of display settings (the family's keys: spec/1/analytic-format)", val);
                } else {
                    options.put(key, val.plain());
                }
            }
            case "at" -> at(val, options, report);
            case "sort" -> sort(val, options, report);
            case "limit" -> {
                if (val.value() instanceof Long l && l >= 1 && l <= 100_000) {
                    options.put(QUERY_LIMIT, l);
                } else {
                    report.problem(CODE, "with wells, limit is the most rows the query asks for: a whole number from 1 to 100000", val);
                }
            }
            default -> report.problem("RCH-2011", "unknown key '" + key + "'", val);
        }
    }

    private static void put(Map<String, Object> options, String key, String value) {
        if (value != null) {
            options.put(key, value);
        }
    }

    private static void drillTo(PNode val, Map<String, Object> options, Report report) {
        if (!val.isMap() || !val.map().keySet().stream().allMatch(k -> k.equals("page") || k.equals("field")) || val.map().get("page") == null
                || val.map().get("page").text() == null || !Analytic.PAGE_ID.matcher(val.map().get("page").text()).matches()
                || val.map().get("field") != null && (val.map().get("field").text() == null || val.map().get("field").text().isBlank())) {
            report.problem(CODE, "drill-to is { page: <page id>, field: <the field whose value the page receives> }", val);
            return;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("page", val.map().get("page").text());
        if (val.map().get("field") != null) {
            out.put("field", val.map().get("field").text());
        }
        options.put("drill-to", out);
    }

    private static void at(PNode val, Map<String, Object> options, Report report) {
        Map<String, Object> out = new LinkedHashMap<>();
        boolean ok = val.isMap();
        if (ok) {
            for (String k : List.of("x", "y", "w", "h")) {
                PNode v = val.map().get(k);
                if (!(v != null && v.value() instanceof Long l && l >= ("w".equals(k) || "h".equals(k) ? 1 : 0) && l <= ("x".equals(k) ? 11 : "w".equals(k) ? 12 : 10_000))) {
                    ok = false;
                } else {
                    out.put(k, ((Long) v.value()).intValue());
                }
            }
            ok = ok && val.map().size() == 4 && (Integer) out.get("x") + (Integer) out.get("w") <= 12;
        }
        if (!ok) {
            report.problem("RCH-2305", "at is { x: 0-11, y: 0 or more, w: 1-12, h: 1 or more } on the 12-column grid, with x + w at most 12", val);
        } else {
            options.put("at", out);
        }
    }

    private static void sort(PNode val, Map<String, Object> options, Report report) {
        List<PNode> items = val.isList() ? val.list() : List.of(val);
        List<Object> out = new ArrayList<>();
        for (PNode i : items) {
            Map<String, Object> one = new LinkedHashMap<>();
            PNode by = i.isMap() ? i.map().get("by") : null;
            boolean param = by != null && by.isMap() && by.map().size() == 1 && by.map().get("param") != null && by.map().get("param").text() != null
                    && !by.map().get("param").text().isBlank();                       // language 1.7: { param: <field-parameter control id> }, the well's own form
            if (i.isMap() && by != null && (by.text() != null && !by.text().isBlank() || param)
                    && i.map().keySet().stream().allMatch(k -> k.equals("by") || k.equals("desc"))
                    && (i.map().get("desc") == null || i.map().get("desc").value() instanceof Boolean)) {
                if (param) {
                    Map<String, Object> ref = new LinkedHashMap<>();
                    ref.put("param", by.map().get("param").text());
                    one.put("by", ref);
                } else {
                    one.put("by", by.text());
                }
                one.put("desc", i.map().get("desc") != null && Boolean.TRUE.equals(i.map().get("desc").value()));
            } else if (!i.isMap() && i.text() != null && !i.text().isBlank()) {
                one.put("by", i.text());
                one.put("desc", false);
            } else {
                report.problem(CODE, "with wells, sort is a field or measure, or { by, desc } (by a field or measure, or { param: <field parameter> }), or a list of them", i);
                return;
            }
            out.add(one);
        }
        options.put(QUERY_SORT, out);
    }
}
