/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana;

import com.ash.drishtiplatform.rachana.model.AppKeys;
import com.ash.drishtiplatform.rachana.model.Ordered;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What language level 1.10 adds to a Sutra's structure (SPEC 2.18), written into the schema {@link RachanaSchema} builds: a page's
 * {@code app:} and {@code on:}, a route link's {@code page}, a form's {@code action} and {@code optimistic} and a field's and a rule's
 * {@code when}, the {@code flow:} of a flow panel and a what-if data entry. The effects stay mappings (every effect list's items are objects;
 * the compiler checks each word).
 */
final class Level110Schema {

    private Level110Schema() {}

    private static final String NAME = "^[a-z][a-z0-9-]{0,31}$";

    /** {@code schema} with the 1.10 additions. */
    @SuppressWarnings("unchecked")
    static void apply(Map<String, Object> schema) {
        new ArrayList<>(schema.keySet()).forEach(k -> schema.put(k, mutable(schema.get(k))));   // the parts are built immutable
        Map<String, Object> props = (Map<String, Object>) schema.get("properties");
        props.put(AppKeys.KEY, Ordered.map("type", "string", "pattern", "^[a-z][a-z0-9-]{1,63}$", "description",
                "The application this page belongs to (level 1.10, SPEC 2.18.2)"));
        List<String> pageWords = new ArrayList<>(AppKeys.PAGE_ON_EFFECTS);      // one home: the effects a page's on: takes, then when and their extras
        pageWords.add(AppKeys.WHEN);
        AppKeys.PAGE_ON_EFFECTS.forEach(w -> com.ash.drishtiplatform.rachana.model.Effects.EXTRAS_OF_110.getOrDefault(w, java.util.Set.of()).forEach(x -> {
            if (!pageWords.contains(x)) {
                pageWords.add(x);
            }
        }));
        Map<String, Object> pageEffect = Ordered.map("type", "object", "minProperties", 1, "propertyNames", Ordered.map("enum", List.copyOf(pageWords)));
        props.put(AppKeys.ON, Ordered.map("type", "object", "description",
                "A page's on: (level 1.10, SPEC 2.18.4): enter and the application's events to effects; only the effects no gesture needs",
                "propertyNames", Ordered.map("pattern", NAME), "additionalProperties", Ordered.map("type", "array", "items", pageEffect)));
        if (schema.get("$defs") instanceof Map<?, ?> defs && ((Map<String, Object>) defs).get("panel") instanceof Map<?, ?> panel
                && ((Map<String, Object>) panel).get("properties") instanceof Map<?, ?> pp && ((Map<String, Object>) pp).get("on") instanceof Map<?, ?> on
                && ((Map<String, Object>) on).get("properties") instanceof Map<?, ?> op) {
            for (String t : AppKeys.FLOW_TRIGGERS) {                         // a flow's triggers: submit, cancel and step (SPEC 2.18.5)
                ((Map<String, Object>) op).putIfAbsent(t, Ordered.map("type", "array", "items", Map.of("type", "object"),
                        "description", "Effects run in order when the panel fires " + t));
            }
        }
        walk(schema);
    }

    /** A deep copy of a schema part, every mapping and list mutable, in its order. */
    private static Object mutable(Object v) {
        if (v instanceof Map<?, ?> m) {
            Map<String, Object> out = new LinkedHashMap<>();
            m.forEach((k, x) -> out.put(String.valueOf(k), mutable(x)));
            return out;
        }
        if (v instanceof List<?> l) {
            List<Object> out = new ArrayList<>();
            l.forEach(x -> out.add(mutable(x)));
            return out;
        }
        return v;
    }

    @SuppressWarnings("unchecked")
    private static void walk(Object node) {
        if (node instanceof Map<?, ?> m) {
            Map<String, Object> map = (Map<String, Object>) m;
            if (map.get("properties") instanceof Map<?, ?> p) {
                Map<String, Object> props = (Map<String, Object>) p;
                if (props.containsKey("route") && props.containsKey("anchor") && !props.containsKey("page")) {      // a route link (SPEC 2.18.3.1)
                    props.put("page", Ordered.map("type", "string", "description", "A page of the application, in place of route (level 1.10)"));
                }
                if (props.containsKey("fields") && props.containsKey("rules") && props.containsKey("hints") && !props.containsKey(AppKeys.ACTION)) {   // a form (SPEC 2.18.7)
                    props.put(AppKeys.ACTION, Ordered.map("type", "string", "description", "The write contract that receives each edited or new record (level 1.10)"));
                    props.put(AppKeys.OPTIMISTIC, Ordered.map("type", "boolean", "description", "Show the typed value at once, marked pending (level 1.10)"));
                    when(props.get("fields"));
                    when(props.get("rules"));
                }
                if (props.containsKey("table") && props.containsKey("url") && props.containsKey("record") && !props.containsKey(AppKeys.WHAT_IF)) {   // a data entry (SPEC 2.18.8)
                    props.put(AppKeys.WHAT_IF, Ordered.map("type", "string", "description", "A compute contract of the application: the entry is its answer (level 1.10)"));
                    props.put("inputs", Ordered.map("type", "object", "additionalProperties", Ordered.map("type", List.of("string", "number", "boolean")),
                            "description", "The contract's inputs: name to an expression or a literal (level 1.10)"));
                    props.put("every", Ordered.map("type", "integer", "minimum", AppKeys.EVERY_MIN, "maximum", AppKeys.EVERY_MAX,
                            "description", "Milliseconds the painter waits after the last input change before it asks again (level 1.10)"));
                    props.put("preview", Ordered.map("type", "object", "additionalProperties", Ordered.map("type", "string"),
                            "description", "Answer column to an expression the painter draws while the answer is on its way (level 1.10)"));
                    if (map.get("oneOf") instanceof List<?> one) {
                        List<Object> more = new ArrayList<>(one);
                        more.add(Map.of("required", List.of(AppKeys.WHAT_IF)));
                        map.put("oneOf", more);
                    }
                }
            }
            if (map.get("if") instanceof Map<?, ?> cond && isFlowKind(cond) && map.get("then") instanceof Map<?, ?> then
                    && ((Map<String, Object>) then).get("properties") instanceof Map<?, ?> tp) {
                ((Map<String, Object>) tp).put("flow", flow());
                if (((Map<String, Object>) tp).get("on") instanceof Map<?, ?> on && ((Map<String, Object>) on).get("properties") instanceof Map<?, ?> op) {
                    for (String t : AppKeys.FLOW_TRIGGERS) {                 // a flow's triggers: submit, cancel and step (SPEC 2.18.5)
                        ((Map<String, Object>) op).putIfAbsent(t, Ordered.map("type", "array", "items", Map.of("type", "object"),
                                "description", "Effects run in order when the flow fires " + t));
                    }
                }
            }
            new ArrayList<>(map.values()).forEach(Level110Schema::walk);
        } else if (node instanceof List<?> l) {
            new ArrayList<>(l).forEach(Level110Schema::walk);
        }
    }

    @SuppressWarnings("unchecked")
    private static void when(Object list) {
        if (list instanceof Map<?, ?> l && l.get("items") instanceof Map<?, ?> items && ((Map<String, Object>) items).get("properties") instanceof Map<?, ?> p) {
            ((Map<String, Object>) p).putIfAbsent(AppKeys.WHEN, Ordered.map("type", "string", "description", "Shown, or checked, only while this holds (level 1.10)"));
        }
    }

    private static boolean isFlowKind(Map<?, ?> cond) {
        return cond.get("properties") instanceof Map<?, ?> p && p.get("kind") instanceof Map<?, ?> k && "flow".equals(k.get("const"));
    }

    /** A flow panel's {@code flow:} (SPEC 2.18.5): the form's grammar in steps, plus its own words. */
    private static Map<String, Object> flow() {
        Map<String, Object> step = new LinkedHashMap<>();
        step.put("id", Ordered.map("type", "string"));
        step.put("label", Ordered.map("type", "string"));
        step.put(AppKeys.WHEN, Ordered.map("type", "string"));
        step.put("panels", Ordered.map("type", "array", "items", Map.of("$ref", "#/$defs/panel")));
        step.put("rules", Ordered.map("type", "array", "items", Map.of("type", "object")));
        step.put("next", Ordered.map("type", "array", "items", Map.of("type", "object")));
        step.put("back", Ordered.map("type", "array", "items", Map.of("type", "object")));
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("action", Ordered.map("type", "string"));
        p.put("key", Ordered.map("type", "string"));
        p.put("readonly-when", Ordered.map("type", "array", "items", Ordered.map("enum", AppKeys.STATUSES)));
        p.put("cancel", Ordered.map("enum", AppKeys.CANCEL));
        p.put("steps", Ordered.map("type", "array", "minItems", AppKeys.MIN_STEPS, "maxItems", AppKeys.MAX_STEPS, "items",
                Ordered.map("type", "object", "required", List.of("id", "label"), "additionalProperties", false, "properties", step)));
        p.put("fields", Ordered.map("type", "array", "items", Map.of("type", "object")));
        p.put("rules", Ordered.map("type", "array", "items", Map.of("type", "object")));
        p.put("hints", Ordered.map("type", "array", "items", Map.of("type", "object")));
        return Ordered.map("type", "object", "required", List.of("steps", "fields"), "additionalProperties", false, "properties", p,
                "description", "A flow panel's flow: (level 1.10, SPEC 2.18.5): the form's grammar, fields flat and each naming its step");
    }
}
