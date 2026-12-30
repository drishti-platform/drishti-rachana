/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana;

import com.ash.drishtiplatform.rachana.model.ElementPanel;
import com.ash.drishtiplatform.rachana.model.ElementsManifest;
import com.ash.drishtiplatform.rachana.model.Ordered;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What language levels 1.11 and 1.12 add to a Sutra's structure (SPEC 2.19.11, 2.20.10), written into the schema {@link RachanaSchema}
 * builds after {@link Level110Schema}: a panel's {@code kind} may be an Elements kind ({@code el.<name>}, the {@code elements} profile) or
 * {@code code} (the {@code code} profile), and such a panel is held to its own keys ({@code $defs.elementPanel}, {@code $defs.codePanel}).
 * The option values of {@code props} are checked against the Elements option schemas, not here; every other check is the compiler's.
 */
final class Level111Schema {

    private Level111Schema() {}

    private static final String STATE_NAME = "^[a-z][a-zA-Z0-9_-]{0,39}$";
    private static final String CODE_NAME = "^[a-z][a-z0-9-]{0,39}$";

    /** {@code schema} with the 1.11 additions, and the 1.12 ones when {@code code} is true; the parts are already mutable (Level110Schema). */
    @SuppressWarnings("unchecked")
    static void apply(Map<String, Object> schema, boolean code) {
        if (!(schema.get("$defs") instanceof Map<?, ?> d) || !(((Map<String, Object>) d).get("panel") instanceof Map<?, ?> p)) {
            return;
        }
        Map<String, Object> defs = (Map<String, Object>) d;
        Map<String, Object> panel = (Map<String, Object>) p;
        defs.put("elementKind", Ordered.map("type", "string", "pattern", "^" + ElementsManifest.KIND.pattern() + "$",
                "description", "an Elements kind of the loaded manifest (level 1.11, SPEC 2.19.1)"));
        defs.put("entryId", Ordered.map("type", "string", "pattern", "^[A-Za-z_][A-Za-z0-9_-]{0,63}$",
                "description", "the id of an entry of the Sutra's data:, written bare (no $.)"));
        defs.put("elementPanel", elementPanel());
        List<Object> kinds = new ArrayList<>();
        if (panel.get("properties") instanceof Map<?, ?> pp && ((Map<String, Object>) pp).get("kind") instanceof Map<?, ?> k) {
            kinds.add(new LinkedHashMap<>((Map<String, Object>) k));
            kinds.add(Map.of("$ref", "#/$defs/elementKind"));
            List<Object> branches = panel.get("allOf") instanceof List<?> l ? new ArrayList<>(l) : new ArrayList<>();
            branches.add(Ordered.map("if", Ordered.map("properties", Ordered.map("kind", Map.of("$ref", "#/$defs/elementKind")), "required", List.of("kind")),
                    "then", Map.of("$ref", "#/$defs/elementPanel")));
            if (code) {
                Map<String, Object> cp = codePanel();
                defs.put("codePanel", cp);
                Map<String, Object> was = widen((Map<String, Object>) pp, (Map<String, Object>) cp.get("properties"));
                if (!was.isEmpty()) {                                       // every other kind is held to the shared form, as before
                    branches.add(Ordered.map("if", Ordered.map("properties", Ordered.map("kind", Map.of("not", Map.of("const", ElementPanel.CODE))),
                            "required", List.of("kind")), "then", Ordered.map("properties", was)));
                }
                kinds.add(Map.of("const", ElementPanel.CODE));
                branches.add(Ordered.map("if", Ordered.map("properties", Ordered.map("kind", Map.of("const", ElementPanel.CODE)), "required", List.of("kind")),
                        "then", Map.of("$ref", "#/$defs/codePanel")));
            }
            ((Map<String, Object>) pp).put("kind", Ordered.map("anyOf", kinds));
            panel.put("allOf", branches);
        }
    }

    /**
     * A key a code panel writes in its own form ({@code actions} as action names, {@code emits} as a map) where a Core panel writes another: the
     * shared panel properties take either form, {@code $defs.codePanel} holds a code panel to its own and a branch holds every other kind to
     * the shared form; answers the shared forms it widened.
     */
    private static Map<String, Object> widen(Map<String, Object> shared, Map<String, Object> own) {
        Map<String, Object> before = new LinkedHashMap<>();
        for (String key : List.of("actions", "emits", "on", "state", "reads")) {
            if (shared.get(key) instanceof Map<?, ?> was && own.get(key) instanceof Map<?, ?> mine && !was.equals(mine)) {
                before.put(key, was);
                shared.put(key, Ordered.map("anyOf", List.of(was, mine)));
            }
        }
        return before;
    }

    /** The frame keys both profiles' panels take, as the transitional schema files wrote them. */
    private static void frame(Map<String, Object> props, boolean element) {
        props.put("title", Map.of());
        props.put("description", Map.of("type", "string"));
        if (element) {
            props.put("key", Map.of("type", "string"));
            props.put("code", Map.of("type", "string"));
            props.put("icon", Map.of("type", "string"));
        }
        props.put("area", Map.of("type", "string"));
        props.put("order", Ordered.map("type", "integer", "minimum", 0, "maximum", 999));
        props.put("section", Map.of("type", "string"));
        props.put("span", Ordered.map("type", "integer", "minimum", 1, "maximum", 12));
        props.put("height", Ordered.map("type", "integer", "minimum", 1, "maximum", 24));
        props.put("collapsible", Map.of("type", "boolean"));
        if (element) {
            props.put("phone", Map.of());
        }
        props.put("when", Map.of("type", "string"));
        props.put("requires", Map.of("type", "string"));
        if (element) {
            props.put("actions", Map.of("type", "array"));
        }
    }

    private static Map<String, Object> elementPanel() {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("id", Map.of("type", "string"));
        props.put("kind", Map.of("$ref", "#/$defs/elementKind"));
        props.put("props", Ordered.map("type", "object", "description", "option name to value: a literal, or for an expression option a Rachana-EL expression (2.19.3)"));
        props.put("data", Ordered.map("type", "object", "description",
                "data path of the manifest to the id of a data: entry, or for a type shape a mapping of its lists to entry ids (2.19.4)",
                "additionalProperties", Ordered.map("anyOf", List.of(Map.of("$ref", "#/$defs/entryId"),
                        Ordered.map("type", "object", "minProperties", 1, "additionalProperties", Map.of("$ref", "#/$defs/entryId"))))));
        props.put("bind", Ordered.map("type", "object", "description", "bind name of the manifest to a state (2.19.5)",
                "additionalProperties", Ordered.map("type", "string", "pattern", "^(app\\.)?state\\.[A-Za-z][A-Za-z0-9_]{0,31}$")));
        props.put("on", Ordered.map("type", "object", "description", "event of the manifest to an effect list (2.19.6)",
                "propertyNames", Map.of("pattern", "^[a-z][a-z0-9-]{0,47}$"),
                "additionalProperties", Ordered.map("type", "array", "maxItems", 32, "items", Ordered.map("type", "object", "minProperties", 1))));
        props.put("alt", Ordered.map("type", "string", "minLength", 1, "maxLength", 300, "description", "a template (2.19.7)"));
        frame(props, true);
        return Ordered.map("type", "object", "description", "a panel whose kind is an Elements kind (level 1.11, SPEC 2.19.2)",
                "required", List.of("id", "kind"), "properties", props, "additionalProperties", false);
    }

    private static Map<String, Object> codePanel() {
        Map<String, Object> names = Map.of("pattern", CODE_NAME);
        Map<String, Object> state = Ordered.map("type", "string", "pattern", STATE_NAME);
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("id", Ordered.map("type", "string", "pattern", CODE_NAME));
        props.put("kind", Map.of("const", ElementPanel.CODE));
        props.put("bundle", Ordered.map("type", "string", "pattern", "^sha256:[0-9a-f]{64}$"));
        props.put("why", Ordered.map("type", "string", "minLength", 10, "maxLength", 300));
        props.put("alt", Ordered.map("type", "string", "minLength", 3, "maxLength", 300));
        props.put("reads", Ordered.map("type", "object", "maxProperties", 8, "propertyNames", names, "additionalProperties", state));
        props.put("state", Ordered.map("type", "object", "properties", Ordered.map(
                "in", Ordered.map("type", "array", "maxItems", 16, "uniqueItems", true, "items", state),
                "out", Ordered.map("type", "array", "maxItems", 8, "uniqueItems", true, "items", state)), "additionalProperties", false));
        props.put("emits", Ordered.map("type", "object", "maxProperties", 8, "propertyNames", names, "additionalProperties",
                Ordered.map("type", "object", "maxProperties", 12, "propertyNames", names, "additionalProperties",
                        Map.of("enum", List.of("text", "number", "boolean", "date")))));
        props.put("actions", Ordered.map("type", "array", "maxItems", 4, "uniqueItems", true, "items",
                Ordered.map("type", "string", "pattern", "^[a-z][a-z0-9-]*(\\.[a-z][a-z0-9-]*){1,5}$", "maxLength", 80)));
        props.put("on", Ordered.map("type", "object", "propertyNames", names, "additionalProperties", Ordered.map("type", "array", "maxItems", 8, "items",
                Ordered.map("type", "object", "minProperties", 1, "maxProperties", 2,
                        "anyOf", List.of(Map.of("required", List.of("set")), Map.of("required", List.of("refresh")), Map.of("required", List.of("fire"))),
                        "propertyNames", Map.of("enum", List.of("set", "refresh", "fire", "when", "with"))))));
        frame(props, false);
        return Ordered.map("type", "object", "description", "a panel kind: code (level 1.12, SPEC 2.20.1)",
                "required", List.of("id", "kind", "bundle", "why", "alt"), "properties", props, "additionalProperties", false);
    }
}
