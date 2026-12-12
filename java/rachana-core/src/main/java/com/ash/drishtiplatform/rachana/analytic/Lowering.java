/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.analytic;

import com.ash.drishtiplatform.rachana.model.Control;
import com.ash.drishtiplatform.rachana.model.Interact;
import com.ash.drishtiplatform.rachana.model.Ordered;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.Sutra;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The lowering of a Sutra's wells to model queries (SPEC 2.14.7): each panel with {@code wells:} becomes one query template in the data
 * plan's {@code queries}, beside the ordinary panel (which reads the entry {@code $.<panel id>} the host fills). A pure step: it runs nothing,
 * never rewrites the Sutra's text, and gives the same bytes on every run and in every runtime.
 *
 * <p>A query is
 * <pre>
 * { "panel": id, "page": id | null, "entry": id, "rows": "$.id",
 *   "mq": { "mq": 1 | 2, "model", "define"?, "perspective"?, "select": { "fields": [..], "measures": [..] }, "where": [..], "having": [],
 *           "time"?, "sort": [..], "limit"?, "drill"?, "options": { "layer", "explain", "format" } },
 *   "slots": [..], "steps": [..], "classify": [..], "order"? (1.7: "rank" or "none"), "time-rules"? }
 * </pre>
 * {@code mq} is the model query ({@code mq: 1}; {@code 2} when a perspective is named). The filters written at document, page and panel level are
 * in {@code where}, in the order of authority; those a person or a page supplies at run time are {@code slots} the host fills. A filter on a
 * measure is moved to {@code having} by the host's model checker, which knows the name's kind; so is the split of {@code classify}'d wells.
 */
public final class Lowering {

    private Lowering() {}

    /** Kinds, and chart types, whose rows are not a ranking: with no {@code sort} they get no order (SPEC 2.14.7, language 1.7). */
    private static final Set<String> UNRANKED_KINDS = Ordered.set("table", "grid", "pivot", "histogram", "map");
    private static final Set<String> UNRANKED_TYPES = Ordered.set("box", "heatmap", "histogram");

    private static boolean atLeast(Sutra s, String level) {
        return s.level() != null && com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(s.level(), level);
    }

    /** The queries of the Sutra in panel order; empty for a Sutra of Core. */
    public static List<Map<String, Object>> queries(Sutra s) {
        List<Map<String, Object>> out = new ArrayList<>();
        AnalyticPages pages = s.extension(AnalyticPages.KEY) instanceof AnalyticPages p ? p : null;
        for (Panel p : flatten(s.panels())) {
            if (p.options().get("wells") instanceof Map<?, ?> wells) {
                out.add(query(s, pages, p, wells));
            }
        }
        return out;
    }

    /** Every panel, a group's and a tab's included, in the order written. */
    public static List<Panel> flatten(List<Panel> panels) {
        List<Panel> out = new ArrayList<>();
        for (Panel p : panels) {
            out.add(p);
            out.addAll(flatten(p.parts()));
        }
        return out;
    }

    private static Map<String, Object> query(Sutra s, AnalyticPages pages, Panel p, Map<?, ?> wells) {
        AnalyticPages.Page page = pages == null ? null : pages.pageOf(p.id());
        List<Object> fields = new ArrayList<>();
        List<Object> measures = new ArrayList<>();
        List<String> classify = new ArrayList<>();
        List<Object> slots = new ArrayList<>();
        Set<String> seenF = new LinkedHashSet<>();
        Set<String> seenM = new LinkedHashSet<>();
        for (String well : Analytic.WELLS) {
            if (!(wells.get(well) instanceof List<?> entries)) {
                continue;
            }
            boolean field = Analytic.FIELD_WELLS.contains(well);
            boolean split = ("columns".equals(well) && ("table".equals(p.kind().id()) || "grid".equals(p.kind().id())));
            if (split) {
                classify.add(well);
            }
            for (Object e : entries) {
                String name = e instanceof Map<?, ?> m ? "@param." + m.get("param") : String.valueOf(e);
                if (e instanceof Map<?, ?> m) {
                    Map<String, Object> slot = new LinkedHashMap<>();
                    slot.put("slot", name);
                    slot.put("kind", "field-parameter");
                    slot.put("control", String.valueOf(m.get("param")));
                    slots.add(slot);
                }
                if ((field || split) ? seenF.add(name) : seenM.add(name)) {
                    ((field || split) ? fields : measures).add(name);
                }
            }
        }
        List<Object> where = new ArrayList<>();
        List<Object> steps = new ArrayList<>();
        add(where, steps, s.extension("filters"));
        if (page != null) {
            add(where, steps, page.filters());
        }
        add(where, steps, p.options().get("filters"));
        controlSlots(s, page, slots);
        selectionSlots(s, pages, page, p, slots);
        if (page != null) {
            page.drillTarget().forEach(f -> {
                Map<String, Object> slot = new LinkedHashMap<>();
                slot.put("slot", "arg." + f);
                slot.put("kind", "drill-through");
                slot.put("field", f);
                slots.add(slot);
            });
        }
        Map<String, Object> mq = new LinkedHashMap<>();
        boolean perspective = s.extension("perspective") instanceof String;
        mq.put("mq", perspective ? 2 : 1);
        mq.put("model", p.options().get("model") != null ? p.options().get("model") : s.extension("model"));
        if (s.extension("measures") instanceof Map<?, ?> ms && !ms.isEmpty()) {
            Map<String, Object> define = new LinkedHashMap<>();
            ms.forEach((k, v) -> define.put(String.valueOf(k), ((Map<?, ?>) v).get("expr")));
            mq.put("define", define);
        }
        if (perspective) {
            mq.put("perspective", s.extension("perspective"));
        }
        Map<String, Object> select = new LinkedHashMap<>();
        select.put("fields", fields);
        select.put("measures", measures);
        mq.put("select", select);
        mq.put("where", where);
        mq.put("having", new ArrayList<>());
        Map<String, Object> rules = new LinkedHashMap<>();
        Map<String, Object> time = time(s, rules);
        if (!time.isEmpty()) {
            mq.put("time", time);
        }
        mq.put("sort", p.options().get(PanelKeys.QUERY_SORT) instanceof List<?> l ? l : new ArrayList<>());
        if (p.options().get(PanelKeys.QUERY_SORT) instanceof List<?> sorts) {                    // language 1.7: a sort by a field parameter fills its slot as a well's does
            for (Object e : sorts) {
                if (e instanceof Map<?, ?> one && one.get("by") instanceof Map<?, ?> param) {
                    String name = "@param." + param.get("param");
                    if (slots.stream().noneMatch(x -> x instanceof Map<?, ?> sm && name.equals(sm.get("slot")))) {
                        Map<String, Object> slot = new LinkedHashMap<>();
                        slot.put("slot", name);
                        slot.put("kind", "field-parameter");
                        slot.put("control", String.valueOf(param.get("param")));
                        slots.add(slot);
                    }
                }
            }
        }
        if (p.options().get(PanelKeys.QUERY_LIMIT) != null) {
            mq.put("limit", p.options().get(PanelKeys.QUERY_LIMIT));
        }
        if (p.options().get("hierarchy") instanceof String h) {
            Map<String, Object> drill = new LinkedHashMap<>();
            drill.put("hierarchy", h);
            drill.put("path", new ArrayList<>());
            mq.put("drill", drill);
            Map<String, Object> slot = new LinkedHashMap<>();
            slot.put("slot", "drill." + p.id());
            slot.put("kind", "drill-down");
            slot.put("hierarchy", h);
            slots.add(slot);
        }
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("layer", "auto");
        options.put("explain", false);
        options.put("format", "json");
        mq.put("options", options);
        Map<String, Object> q = new LinkedHashMap<>();
        q.put("panel", p.id());
        q.put("page", page == null ? null : page.id());
        q.put("entry", p.id());
        q.put("rows", "$." + p.id());
        q.put("mq", mq);
        q.put("slots", slots);
        q.put("steps", steps);
        q.put("classify", classify);
        if (atLeast(s, Interact.SINCE)) {
            q.put("order", UNRANKED_KINDS.contains(p.kind().id()) || p.kind().id().equals("chart") && UNRANKED_TYPES.contains(String.valueOf(p.options().get("type")))
                    ? "none" : "rank");                      // language 1.7, SPEC 2.14.7: the default order by kind
        }
        if (!rules.isEmpty()) {
            q.put("time-rules", rules);
        }
        return q;
    }

    /** Filters in the order of authority; a {@code top} filter is also a step the host answers first. */
    private static void add(List<Object> where, List<Object> steps, Object filters) {
        if (!(filters instanceof List<?> l)) {
            return;
        }
        for (Object f : l) {
            if ("top".equals(((Map<?, ?>) f).get("op"))) {
                Map<String, Object> step = new LinkedHashMap<>();
                step.put("resolve", "first");
                step.put("where", where.size());
                steps.add(step);
            }
            where.add(f);
        }
    }

    /** The dates and the as-of the Sutra writes as dates are the query's {@code time}; a relative name is the host's to resolve ({@code time-rules}). */
    private static Map<String, Object> time(Sutra s, Map<String, Object> rules) {
        Map<String, Object> time = new LinkedHashMap<>();
        Object asOf = s.extension("as-of");
        if (asOf instanceof String a) {
            if (Analytic.ISO_DATE.matcher(a).matches()) {
                time.put("as-of", a);
            } else {
                rules.put("as-of", a);
            }
        }
        if (s.extension("dates") instanceof Map<?, ?> d) {
            Map<String, Object> window = new LinkedHashMap<>();
            boolean literal = true;
            for (Map.Entry<?, ?> e : d.entrySet()) {
                literal &= Analytic.ISO_DATE.matcher(String.valueOf(e.getValue())).matches();
                window.put(String.valueOf(e.getKey()), e.getValue());
            }
            if (literal && time.isEmpty()) {
                time.put("window", window);
            } else {
                rules.put("dates", window);
            }
        }
        return time;
    }

    private static void controlSlots(Sutra s, AnalyticPages.Page page, List<Object> slots) {
        Map<?, ?> extras = s.extension(Analytic.CONTROLS) instanceof Map<?, ?> m ? m : Map.of();
        for (Control c : s.controls()) {
            if (!(extras.get(c.id()) instanceof Map<?, ?> x) || x.get("field") == null) {
                continue;
            }
            if (x.get("page") instanceof String only && (page == null || !only.equals(page.id()))) {
                continue;                                   // language 1.7: a control of one page reaches only that page's panels
            }
            String kind = String.valueOf(x.get("kind"));
            Map<String, Object> slot = new LinkedHashMap<>();
            slot.put("slot", "ctl." + c.id());
            slot.put("kind", "control");
            slot.put("control", c.id());
            slot.put("field", x.get("field"));
            slot.put("op", switch (kind) {
                case "date-range", "number-range", "slider" -> "between";
                case Analytic.RELATIVE_DATE -> "relative";
                case "search", "text" -> "contains";
                case "multi-select", "dropdown", "cascading", "top-n" -> "in";
                default -> "eq";
            });
            slot.put("scope", x.get("scope") == null ? "page" : x.get("scope"));
            if (x.get("sync") != null) {
                slot.put("sync", x.get("sync"));
            }
            slots.add(slot);
        }
    }

    /** A mark selected on another panel of the page reaches this one: {@link InteractLinks} says whether it does, and how ({@code filter} or {@code highlight}). */
    private static void selectionSlots(Sutra s, AnalyticPages pages, AnalyticPages.Page page, Panel p, List<Object> slots) {
        for (Panel o : flatten(s.panels())) {
            if (o == p || !(o.options().get("wells") instanceof Map<?, ?>)) {
                continue;
            }
            AnalyticPages.Page op = pages == null ? null : pages.pageOf(o.id());
            if (page != op && (page == null || op == null || !page.id().equals(op.id()))) {
                continue;
            }
            String mode = InteractLinks.mode(s, page, o, p);
            if (mode == null) {
                continue;
            }
            Map<String, Object> slot = new LinkedHashMap<>();
            slot.put("slot", "select." + o.id());
            slot.put("kind", "selection");
            slot.put("from", o.id());
            slot.put("mode", mode);
            slots.add(slot);
        }
    }
}
