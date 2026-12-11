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
 * Reads a panel's {@code wells:} (SPEC 2.14.3): a mapping from a well ({@link Analytic#WELLS}) to the model's names it holds, each a field
 * ({@code table.column}) or a measure by its name, or {@code { param: <id> }} for a field parameter the reader chooses. A well is written as
 * one name or a list. The kinds take the wells of {@link Analytic#KIND_WELLS}. Stateless.
 */
final class Wells {

    static final String CODE = "RCH-2303";

    private Wells() {}

    /**
     * The wells in the canonical form (well to a list of entries, a name or {@code { param }}), in the order the wells are listed in
     * {@link Analytic#WELLS}, or null when there is a problem (reported).
     *
     * @param kind the panel's kind word; {@code type} the chart's type word, or null
     */
    static Map<String, List<Object>> read(PNode n, String kind, String type, String id, Report report) {
        List<String> allowed = "host".equals(kind) ? Analytic.WELLS : Analytic.KIND_WELLS.get(kind);   // a host kind's wells are the host's to check (SPEC 2.14.6)
        if (allowed == null) {
            report.problem(CODE, "panel '" + id + "': a " + kind + " panel takes no wells (wells go on " + String.join(", ", Analytic.KIND_WELLS.keySet()) + ")", n);
            return null;
        }
        if (!n.isMap() || n.map().isEmpty()) {
            report.problem(CODE, "panel '" + id + "': wells is a mapping of well to field or measure names: { axis: [sales.region], values: [Revenue] }", n);
            return null;
        }
        boolean ok = true;
        Map<String, List<Object>> byWell = new LinkedHashMap<>();
        for (Map.Entry<String, PNode> e : n.map().entrySet()) {
            String well = e.getKey();
            if (!Analytic.WELLS.contains(well)) {
                report.problem(CODE, "panel '" + id + "': '" + well + "' is not a well; the wells are " + String.join(", ", Analytic.WELLS), e.getValue());
                ok = false;
            } else if (!allowed.contains(well) || "secondary".equals(well) && !"combo".equals(type)) {
                report.problem(CODE, "panel '" + id + "': " + ("secondary".equals(well) && allowed.contains(well)
                        ? "the secondary well belongs to a chart of type combo (the second axis)"
                        : "a " + kind + " panel takes the wells " + String.join(", ", allowed.stream().filter(w -> !w.equals("secondary") || "combo".equals(type)).toList())
                        + ", not '" + well + "'"), e.getValue());
                ok = false;
            } else {
                List<Object> entries = entries(e.getValue(), well, id, report);
                if (entries == null) {
                    ok = false;
                } else if (entries.size() > limit(kind, well, type)) {
                    report.problem(CODE, "panel '" + id + "': the " + well + " well of a " + kind + " panel holds at most " + limit(kind, well, type) + " names", e.getValue());
                    ok = false;
                } else if (!entries.isEmpty()) {
                    byWell.put(well, entries);
                }
            }
        }
        if (ok && byWell.isEmpty()) {
            report.problem(CODE, "panel '" + id + "': wells names nothing to show", n);
            return null;
        }
        if (!ok) {
            return null;
        }
        Map<String, List<Object>> ordered = new LinkedHashMap<>();       // in the order the wells are listed, not the order written
        for (String w : Analytic.WELLS) {
            if (byWell.containsKey(w)) {
                ordered.put(w, byWell.get(w));
            }
        }
        return ordered;
    }

    private static int limit(String kind, String well, String type) {
        if ("axis".equals(well) && "tree".equals(kind)) {
            return 5;                                  // a sunburst or icicle: up to five levels
        }
        if ("axis".equals(well) && "treemap".equals(kind)) {
            return 2;
        }
        return Analytic.MAX_WELL;
    }

    private static List<Object> entries(PNode v, String well, String id, Report report) {
        List<PNode> items = v.isList() ? v.list() : List.of(v);
        List<Object> out = new ArrayList<>();
        boolean ok = true;
        for (PNode i : items) {
            if (i.isMap()) {
                if (i.map().size() == 1 && i.map().get("param") != null && i.map().get("param").text() != null && !i.map().get("param").text().isBlank()) {
                    Map<String, Object> p = new LinkedHashMap<>();
                    p.put("param", i.map().get("param").text());
                    out.add(p);
                } else {
                    report.problem(CODE, "panel '" + id + "': a name in the " + well + " well is text, or { param: <field parameter> }", i);
                    ok = false;
                }
            } else if (i.text() == null || i.text().isBlank() || i.text().length() > 200) {
                report.problem(CODE, "panel '" + id + "': a name in the " + well + " well is the text of a field (table.column) or a measure", i);
                ok = false;
            } else {
                out.add(i.text());
            }
        }
        return ok ? out : null;
    }
}
