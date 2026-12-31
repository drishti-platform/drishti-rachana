/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana;

import com.ash.drishtiplatform.rachana.model.AppKeys113;
import com.ash.drishtiplatform.rachana.model.Ordered;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What language level 1.13 adds to a Sutra's structure (SPEC 2.21), written into the schema {@link RachanaSchema} builds after the
 * additions of 1.10 to 1.12: a form field's {@code rows} type with its own {@code fields}, {@code key} and {@code rules}, a field's
 * {@code check}, a file field's {@code upload} and {@code multiple}, and a data entry's {@code job:} (the panel kind
 * {@code progress} comes from the grammar's own table). The compiler checks the rest (which types take which key, the contract named).
 */
final class Level113Schema {

    private Level113Schema() {}

    private static final String CONTRACT = "^[a-z][a-z0-9-]*(\\.[a-z][a-z0-9-]*)+$";
    private static final String NAME = "^[A-Za-z][A-Za-z0-9_]{0,31}$";

    /** {@code schema} (already mutable: {@link Level110Schema} made it so) with the 1.13 additions. */
    @SuppressWarnings("unchecked")
    static void apply(Map<String, Object> schema) {
        if (schema.get("$defs") instanceof Map<?, ?> defs && ((Map<String, Object>) defs).get("panel") instanceof Map<?, ?> panel
                && ((Map<String, Object>) panel).get("properties") instanceof Map<?, ?> pp && ((Map<String, Object>) pp).get("on") instanceof Map<?, ?> on
                && ((Map<String, Object>) on).get("properties") instanceof Map<?, ?> op) {
            for (String t : AppKeys113.PROGRESS_TRIGGERS) {                  // a progress panel's triggers (SPEC 2.21.2)
                ((Map<String, Object>) op).putIfAbsent(t, Ordered.map("type", "array", "items", Map.of("type", "object"),
                        "description", "Effects run in order when a run of the job entry ends " + t + " (a progress panel, level 1.13)"));
            }
        }
        if (schema.get("properties") instanceof Map<?, ?> top && ((Map<String, Object>) top).get("on") instanceof Map<?, ?> pageOn
                && pageOn.get("additionalProperties") instanceof Map<?, ?> effects) {      // a page's on.notice (SPEC 2.21.5)
            Map<String, Object> po = new LinkedHashMap<>((Map<String, Object>) pageOn);
            Map<String, Object> props = po.get("properties") instanceof Map<?, ?> pp ? new LinkedHashMap<>((Map<String, Object>) pp) : new LinkedHashMap<>();
            props.put("notice", Ordered.map("anyOf", List.of(Ordered.map("type", "array", "maxItems", 16, "items", Ordered.map("type", "object", "required", List.of("kind", "do"),
                    "additionalProperties", false, "properties", Ordered.map("kind", Ordered.map("type", "string", "pattern", CONTRACT),
                            "when", Ordered.map("type", "string", "description", "an expression over the notice (event.<field>, event.title, event.at)"),
                            "do", copy(effects)))), copy(effects)),
                    "description", "The page's entries for notices from the server, by kind (level 1.13); below 1.13 an application event of that name, a list of effects"));
            po.put("properties", props);
            Map<String, Object> t = new LinkedHashMap<>((Map<String, Object>) top);
            t.put("on", po);
            schema.put("properties", t);
        }
        walk(schema);
        for (Map.Entry<String, Object> e : new ArrayList<>(schema.entrySet())) {
            Object next = effects(e.getValue(), e.getKey());
            if (next != e.getValue()) {
                schema.put(e.getKey(), next);
            }
        }
    }

    /** An application's name, as a link names it. */
    private static final String APP = "^[a-z][a-z0-9-]{1,63}$";
    /** A page id, as a link names it. */
    private static final String PAGE = "^[A-Za-z][A-Za-z0-9_]{0,31}$";

    /** The lists whose items are effects: the triggers of every level and an action's {@code do}. */
    private static final java.util.Set<String> EFFECT_LISTS = Ordered.set("row-click", "row-dblclick", "bar-click", "point-click", "cell-click", "change",
            "open", "close", "submit", "cancel", "done", "failed", "cancelled", "move", "reorder", "do");

    /**
     * What level 1.13 says of one effect, written over every effect list whose items are untyped objects: {@code go} is a page id or
     * {@code {app, page}} (SPEC 2.21.10), and a {@code with:} value that is a mapping is {@code {each, record}} (SPEC 2.21.6).
     */
    private static Map<String, Object> effect() {
        Map<String, Object> goApp = Ordered.map("type", "object", "required", List.of("app", "page"), "additionalProperties", false,
                "properties", Ordered.map("app", Ordered.map("type", "string", "pattern", APP), "page", Ordered.map("type", "string", "pattern", PAGE)),
                "description", "A page of another application the application links to (level 1.13)");
        Map<String, Object> each = Ordered.map("type", "object", "required", List.of("each", "record"), "additionalProperties", false,
                "properties", Ordered.map("each", Ordered.map("type", "string", "description", "a panel of the page with select: multi"),
                        "record", Ordered.map("type", "object", "minProperties", 1, "propertyNames", Ordered.map("type", "string", "pattern", NAME),
                                "additionalProperties", Ordered.map("type", "string", "description", "an expression over the selected row (@)"))),
                "description", "The selected rows of a panel sent as records (level 1.13)");
        return Ordered.map("type", "object", "properties", Ordered.map(
                "go", Ordered.map("anyOf", List.of(Ordered.map("type", "string"), goApp)),
                "with", Ordered.map("type", "object", "additionalProperties", Ordered.map("anyOf", List.of(Ordered.map("not", Ordered.map("type", "object")), each)))));
    }

    /** {@code node} with every untyped effect list typed (the same object when nothing under it changes; a copy where something does). */
    @SuppressWarnings("unchecked")
    private static Object effects(Object node, String key) {
        if (node instanceof Map<?, ?> m) {
            Map<String, Object> map = (Map<String, Object>) m;
            if (key != null && EFFECT_LISTS.contains(key) && "array".equals(map.get("type")) && map.get("items") instanceof Map<?, ?> items
                    && items.size() == 1 && "object".equals(items.get("type"))) {
                Map<String, Object> out = new LinkedHashMap<>(map);
                out.put("items", effect());
                return out;
            }
            Map<String, Object> out = null;
            for (Map.Entry<String, Object> e : map.entrySet()) {
                Object next = effects(e.getValue(), e.getKey());
                if (next != e.getValue()) {
                    out = out == null ? new LinkedHashMap<>(map) : out;
                    out.put(e.getKey(), next);
                }
            }
            return out == null ? map : out;
        }
        if (node instanceof List<?> l) {
            List<Object> out = null;
            for (int i = 0; i < l.size(); i++) {
                Object next = effects(l.get(i), null);
                if (next != l.get(i)) {
                    out = out == null ? new ArrayList<>(l) : out;
                    out.set(i, next);
                }
            }
            return out == null ? l : out;
        }
        return node;
    }

    @SuppressWarnings("unchecked")
    private static void walk(Object node) {
        if (node instanceof Map<?, ?> m) {
            Map<String, Object> map = (Map<String, Object>) m;
            if (map.get("properties") instanceof Map<?, ?> p && p.containsKey("fields") && p.containsKey("rules") && p.containsKey("hints")
                    && p.get("fields") instanceof Map<?, ?> fl && fl.get("items") instanceof Map<?, ?> items
                    && ((Map<String, Object>) items).get("properties") instanceof Map<?, ?> fp && !fp.containsKey(AppKeys113.CHECK)) {   // a form's field
                field((Map<String, Object>) fp, (Map<String, Object>) items, ((Map<String, Object>) p).get("rules"));
                ((Map<String, Object>) p).putIfAbsent("bulk", Ordered.map("type", "string", "pattern", CONTRACT,
                        "description", "A table's or grid's edited cells sent together to this write contract (edit: cells, level 1.13, SPEC 2.21.6)"));
            }
            if (map.get("properties") instanceof Map<?, ?> p && p.get("on") instanceof Map<?, ?> on && on.get("properties") instanceof Map<?, ?> op
                    && op.containsKey("row-click")) {                            // a panel's on: the triggers of a progress panel (SPEC 2.21.2)
                for (String t : AppKeys113.PROGRESS_TRIGGERS) {
                    ((Map<String, Object>) op).putIfAbsent(t, Ordered.map("type", "array", "items", Map.of("type", "object"),
                            "description", "Effects run in order when a run of the job entry ends " + t + " (a progress panel, level 1.13)"));
                }
                drag((Map<String, Object>) p, (Map<String, Object>) op);
            }
            if (map.get("properties") instanceof Map<?, ?> p && p.containsKey("table") && p.containsKey("url") && p.containsKey("record")
                    && p.containsKey(com.ash.drishtiplatform.rachana.model.AppKeys.WHAT_IF) && !p.containsKey(AppKeys113.JOB_KEY)) {   // a data entry (SPEC 2.21.2)
                Map<String, Object> props = (Map<String, Object>) p;
                props.put(AppKeys113.JOB_KEY, Ordered.map("type", "string", "pattern", CONTRACT, "description", "A job contract of the application: the entry is its runs (level 1.13)"));
                props.put("scope", Ordered.map("enum", AppKeys113.JOB_SCOPES, "description", "job: the reader's own runs (mine, the default) or every person's (all)"));
                props.put("last", Ordered.map("type", "integer", "minimum", 1, "maximum", AppKeys113.JOB_LAST_MAX, "description", "job: the most recent runs read (default 1)"));
                if (map.get("oneOf") instanceof List<?> one) {
                    List<Object> more = new ArrayList<>();
                    for (Object alt : one) {                                     // another source never sits beside job:
                        Map<String, Object> a = new LinkedHashMap<>((Map<String, Object>) alt);
                        a.put("not", Ordered.map("required", List.of(AppKeys113.JOB_KEY)));
                        more.add(a);
                    }
                    more.add(Ordered.map("required", List.of(AppKeys113.JOB_KEY), "propertyNames",
                            Ordered.map("enum", List.of(AppKeys113.JOB_KEY, "scope", "last", "doc"))));   // a job entry takes no other key
                    map.put("oneOf", more);
                }
            }
            if (map.get("properties") instanceof Map<?, ?> p && p.containsKey("route") && p.containsKey("anchor") && p.containsKey("page") && !p.containsKey("app")) {
                ((Map<String, Object>) p).put("app", Ordered.map("type", "string", "pattern", APP, "description",
                        "beside page: an application the application links to (level 1.13, SPEC 2.21.10)"));   // a page link of another application
            }
            new ArrayList<>(map.values()).forEach(Level113Schema::walk);
        } else if (node instanceof List<?> l) {
            new ArrayList<>(l).forEach(Level113Schema::walk);
        }
    }

    /** A panel's drag and drop (SPEC 2.21.9): {@code reorder}, {@code reparent}, {@code drag}, and the triggers {@code move}, {@code reorder}, {@code drop}. */
    private static void drag(Map<String, Object> panel, Map<String, Object> on) {
        String type = "^[a-z][a-z0-9-]{0,31}$";
        panel.putIfAbsent("reorder", Ordered.map("type", "boolean", "description", "The reader may drag the rows into another order: the panel fires reorder (table, grid, ladder; level 1.13)"));
        panel.putIfAbsent("reparent", Ordered.map("type", "boolean", "description", "The reader may drag a node under another parent: the tree fires move (a tree with parent; level 1.13)"));
        panel.putIfAbsent("drag", Ordered.map("type", "object", "required", List.of("as"), "additionalProperties", false,
                "properties", Map.of("as", Ordered.map("type", "string", "pattern", type)),
                "description", "The rows may be dragged as things of this type, carrying their key (level 1.13)"));
        for (String t : List.of("move", "reorder")) {
            on.putIfAbsent(t, Ordered.map("type", "array", "items", Map.of("type", "object"),
                    "description", "Effects run in order when the reader " + ("move".equals(t) ? "moves a card or a node" : "drops a row in another place") + " (level 1.13)"));
        }
        on.putIfAbsent("drop", Ordered.map("type", "object", "required", List.of("accepts", "do"), "additionalProperties", false,
                "properties", Ordered.map("accepts", Ordered.map("type", "array", "minItems", 1, "maxItems", 8, "items", Ordered.map("type", "string", "pattern", type)),
                        "do", Ordered.map("type", "array", "items", Map.of("type", "object"))),
                "description", "What the panel accepts dropped on it, and the effects a drop runs (level 1.13)"));
    }

    @SuppressWarnings("unchecked")
    private static void field(Map<String, Object> fp, Map<String, Object> items, Object rules) {
        Map<String, Object> inner = (Map<String, Object>) copy(items);   // a row's field: the grammar of a field, before 1.13's keys
        if (fp.get("type") instanceof Map<?, ?> t && t.get("enum") instanceof List<?> types && !types.contains(AppKeys113.ROWS)) {
            List<Object> more = new ArrayList<>(types);
            more.add(AppKeys113.ROWS);
            ((Map<String, Object>) t).put("enum", more);
        }
        fp.put(AppKeys113.CHECK, Ordered.map("type", "object", "required", List.of("action"), "additionalProperties", false,
                "description", "Asked of the server while the field is typed (level 1.13, SPEC 2.21.8)",
                "properties", Ordered.map("action", Ordered.map("type", "string", "pattern", CONTRACT, "description", "A check contract of the application"),
                        "with", Ordered.map("type", "object", "propertyNames", Ordered.map("type", "string", "pattern", NAME),
                                "additionalProperties", Ordered.map("type", "string"), "description", "The contract's inputs: name to an expression over the fields"),
                        "every", Ordered.map("type", "integer", "minimum", AppKeys113.CHECK_EVERY_MIN, "maximum", AppKeys113.CHECK_EVERY_MAX,
                                "description", "Milliseconds after the last keystroke before the painter asks (default " + AppKeys113.CHECK_EVERY_DEFAULT + ")"))));
        fp.put("upload", Ordered.map("type", "string", "pattern", CONTRACT, "description", "file: the upload contract its files go through (level 1.13, SPEC 2.21.4)"));
        fp.put("multiple", Ordered.map("type", "integer", "minimum", 1, "maximum", 64, "description", "file: the most files the field holds (default 1; at most the contract's max-files)"));
        fp.put("fields", Ordered.map("type", "array", "minItems", 1, "maxItems", AppKeys113.ROWS_MAX_FIELDS, "items", inner,
                "description", "rows: the fields of each row (level 1.13, SPEC 2.21.7)"));
        fp.put("key", Ordered.map("type", "string", "pattern", NAME, "description", "rows: the row field that tells rows apart"));
        List<Object> all = items.get("allOf") instanceof List<?> l ? new ArrayList<>(l) : new ArrayList<>();
        Map<String, Object> rowTypes = Ordered.map("items", Ordered.map("properties", Ordered.map("type",
                Ordered.map("not", Ordered.map("enum", List.of(AppKeys113.ROWS, "file", "password", "code", "hidden"))))));
        Map<String, Object> then = Ordered.map("required", List.of("fields"), "properties", Ordered.map(
                "min", Ordered.map("type", "integer", "minimum", 0, "maximum", AppKeys113.ROWS_MAX),
                "max", Ordered.map("type", "integer", "minimum", 1, "maximum", AppKeys113.ROWS_MAX),
                "fields", rowTypes));
        all.add(Ordered.map("if", Ordered.map("properties", Ordered.map("type", Ordered.map("const", AppKeys113.ROWS)), "required", List.of("type")),
                "then", then));
        items.put("allOf", all);
        if (rules != null) {
            fp.put("rules", copy(rules));
        }
    }

    private static Object copy(Object v) {
        if (v instanceof Map<?, ?> m) {
            Map<String, Object> out = new LinkedHashMap<>();
            m.forEach((k, x) -> out.put(String.valueOf(k), copy(x)));
            return out;
        }
        if (v instanceof List<?> l) {
            List<Object> out = new ArrayList<>();
            l.forEach(x -> out.add(copy(x)));
            return out;
        }
        return v;
    }
}
