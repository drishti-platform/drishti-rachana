/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana;

import com.ash.drishtiplatform.rachana.model.ArgEntry;
import com.ash.drishtiplatform.rachana.model.Icons;
import com.ash.drishtiplatform.rachana.model.Ordered;
import com.ash.drishtiplatform.rachana.model.PanelKind;
import java.util.List;
import java.util.Map;

/**
 * The parts of the Sutra schema ({@link RachanaSchema}) that language level 1.4 adds (SPEC 2.11, part A): {@code args}, an {@code icon},
 * route links, {@code row-actions}, a column's {@code sub}, and the options of the kinds {@code group}, {@code prose}, {@code image} and
 * {@code alert}. Offered only in the schema of a level of 1.4 or later. Stateless.
 */
final class Level14Schema {

    private Level14Schema() {}

    static final String LEVEL = "1.4";

    static Map<String, Object> icon() {
        return Ordered.map("type", "string", "anyOf", List.of(Map.of("enum", Icons.NAMES), Map.of("pattern", "\\$\\{")),
                "description", "An icon by name (SPEC 2.11.7), or a template rendered when the panel binds (2.11.17); whatever carries one keeps its words");
    }

    static Map<String, Object> landmark() {
        return Ordered.map("type", "object", "required", List.of("role", "label"), "additionalProperties", false, "description",
                "A named region of the page for assistive technology (SPEC 2.11.22): the role, and the accessible name as a template over the panel's context",
                "properties", Ordered.map("role", Ordered.map("enum", List.of("navigation", "region", "form", "search")),
                        "label", Ordered.map("type", "string", "minLength", 1, "maxLength", 200)));
    }

    static Map<String, Object> submit() {
        Map<String, Object> one = Ordered.map("type", "object", "required", List.of("label"), "additionalProperties", false,
                "properties", Ordered.map("label", Ordered.map("type", "string", "minLength", 1, "maxLength", 60)));
        Map<String, Object> group = Ordered.map("type", "object", "required", List.of("label", "controls"), "additionalProperties", false,
                "properties", Ordered.map("label", Ordered.map("type", "string", "minLength", 1, "maxLength", 60),
                        "controls", Ordered.map("type", "array", "minItems", 1, "items", Map.of("type", "string"))));
        return Ordered.map("description", "The button that applies the controls (SPEC 2.11.22), or a list of buttons, each applying the controls it names: their values then "
                + "apply when it is pressed or Enter is, not live", "oneOf", List.of(one, Ordered.map("type", "array", "minItems", 1, "maxItems", 6, "items", group)));
    }

    static Map<String, Object> link() {
        return Ordered.map("type", "object", "description", "A page of the host by its route, or this page with other arguments (SPEC 2.11.8)",
                "properties", Ordered.map("route", Ordered.map("type", "string", "pattern", "^[a-z][a-z0-9-]*(\\.[a-z][a-z0-9-]*)*$"),
                        "args", Ordered.map("type", "object", "additionalProperties", Map.of("type", List.of("string", "number", "boolean"))),
                        "target", Ordered.map("enum", List.of("same", "new")),
                        "anchor", Ordered.map("type", "string", "pattern", "^#?([A-Za-z0-9_.:-]|\\$\\{[^}]*\\})+$",
                                "description", "The place in that page the address ends at, a template, with or without a leading #; the host writes the fragment")),
                "anyOf", List.of(Map.of("required", List.of("route")), Map.of("required", List.of("args"))), "additionalProperties", false);
    }

    static Map<String, Object> args() {
        Map<String, Object> a = Ordered.map("type", Ordered.map("enum", ArgEntry.TYPES), "default", Map.of(), "required", Map.of("type", "boolean"),
                "options", Ordered.map("type", "array", "items", Map.of("type", "string")), "min", Map.of(), "max", Map.of(),
                "label", Map.of("type", "string"), "missing", Map.of("type", "string"), "doc", Map.of("type", "string"));
        return Ordered.map("type", "object", "maxProperties", ArgEntry.MAX,
                "description", "The page's arguments (SPEC 2.11.1): id: { type, default?, required?, options?, min?, max?, label?, missing? }, read as args.<id>",
                "propertyNames", Map.of("pattern", "^[A-Za-z][A-Za-z0-9_]{0,31}$"),
                "additionalProperties", Ordered.map("type", "object", "properties", a, "required", List.of("type"), "additionalProperties", false));
    }

    /** {@code page:} (SPEC 2.11.2): what a page asks of its host's chrome. */
    static Map<String, Object> page() {
        Map<String, Object> crumb = Ordered.map("type", "object", "required", List.of("label"), "additionalProperties", false, "properties",
                Ordered.map("label", Map.of("type", "string"), "link", link(), "icon", icon(), "when", Map.of("type", "string")));
        Map<String, Object> notice = Ordered.map("type", "object", "required", List.of("id", "text"), "additionalProperties", false, "properties",
                Ordered.map("id", Map.of("type", "string"), "text", Map.of("type", "string"), "tone", Ordered.map("enum", com.ash.drishtiplatform.rachana.model.Page.TONES),
                        "icon", icon(), "when", Map.of("type", "string"), "dismiss", Map.of("type", "boolean")));
        Map<String, Object> tool = new java.util.LinkedHashMap<>(action(false));
        @SuppressWarnings("unchecked")
        Map<String, Object> tp = new java.util.LinkedHashMap<>((Map<String, Object>) tool.get("properties"));
        tp.remove("bulk");
        tp.put("when", Map.of("type", "string"));
        tool.put("properties", tp);
        Map<String, Object> menu = Ordered.map("type", "object", "required", List.of("label", "menu"), "additionalProperties", false, "properties",
                Ordered.map("id", Map.of("type", "string"), "label", Map.of("type", "string"), "icon", icon(), "when", Map.of("type", "string"),
                        "menu", Ordered.map("type", "array", "minItems", 1, "maxItems", com.ash.drishtiplatform.rachana.model.Page.MAX_TOOLS, "items", tool)));
        return Ordered.map("type", "object", "additionalProperties", false,
                "description", "What the page asks of its host's chrome (SPEC 2.11.2): title, breadcrumb, section, notices, head tools, chrome mode",
                "properties", Ordered.map("title", Ordered.map("type", "string", "description", "A template: the page's name in the chrome"),
                        "breadcrumb", Ordered.map("type", "array", "maxItems", com.ash.drishtiplatform.rachana.model.Page.MAX_CRUMBS, "items", crumb),
                        "section", Ordered.map("type", "string", "pattern", "^[a-z][a-z0-9-]*(\\.[a-z][a-z0-9-]*)*$"),
                        "notices", Ordered.map("type", "array", "maxItems", com.ash.drishtiplatform.rachana.model.Page.MAX_NOTICES, "items", notice),
                        "tools", Ordered.map("type", "array", "maxItems", com.ash.drishtiplatform.rachana.model.Page.MAX_TOOLS, "items", Map.of("oneOf", List.of(tool, menu))),
                        "chrome", Ordered.map("enum", com.ash.drishtiplatform.rachana.model.Page.CHROMES)));
    }

    /** {@code overlays:} (SPEC 2.11.5): dialogs and drawers by id. */
    static Map<String, Object> overlays() {
        Map<String, Object> list = Ordered.map("type", "array", "items", Map.of("type", "object"));
        Map<String, Object> o = Ordered.map("type", "object", "required", List.of("kind", "title", "panels"), "additionalProperties", false, "properties",
                Ordered.map("kind", Ordered.map("enum", com.ash.drishtiplatform.rachana.model.Overlay.KINDS), "title", Map.of("type", "string"),
                        "panels", Ordered.map("type", "array", "items", Map.of("$ref", "#/$defs/panel")),
                        "size", Ordered.map("enum", com.ash.drishtiplatform.rachana.model.Overlay.SIZES), "side", Ordered.map("enum", com.ash.drishtiplatform.rachana.model.Overlay.SIDES),
                        "dismiss", Map.of("type", "boolean"),
                        "on", Ordered.map("type", "object", "additionalProperties", false, "properties", Ordered.map("open", list, "close", list))));
        return Ordered.map("type", "object", "maxProperties", com.ash.drishtiplatform.rachana.model.Overlay.MAX,
                "description", "Dialogs and drawers (SPEC 2.11.5): id: { kind, title, panels, size?, side?, dismiss?, on? }, opened and closed by the effects open and close",
                "additionalProperties", o);
    }

    /** An action's properties at level 1.4: those of 2.8 item 6 and an icon; a row action takes when and no bulk. */
    static Map<String, Object> action(boolean row) {
        Map<String, Object> p = new java.util.LinkedHashMap<>(Ordered.map("id", Map.of("type", "string"), "label", Map.of("type", "string"), "icon", icon(), "tone", Map.of("type", "string"),
                "confirm", Map.of("type", List.of("string", "boolean")), "requires", Map.of("type", "string")));
        if (row) {
            p.put("when", Map.of("type", "string"));
        } else {
            p.put("bulk", Map.of("type", "boolean"));
        }
        p.put("do", Ordered.map("type", "array", "items", Map.of("type", "object")));
        return Ordered.map("type", "object", "required", List.of("label", "do"), "additionalProperties", false, "properties", p);
    }

    static Map<String, Object> rowActions() {
        return Ordered.map("type", "array", "maxItems", 6, "items", action(true),
                "description", "Actions on each row (SPEC 2.11.10): read once per row (@), when per row; no bulk, no menu");
    }

    /** The schema of an option a level-1.4 kind restricts, or null for none. */
    static Map<String, Object> option(PanelKind k, String o) {
        return switch (k.id() + "." + o) {
            case "group.layout" -> Ordered.map("enum", List.of("stack", "columns", "grid"));
            case "group.limit" -> Ordered.map("type", "integer", "minimum", 1, "maximum", 200);
            case "group.groupTitle" -> Ordered.map("type", "string", "description", "A template per element");
            case "prose.toc" -> Ordered.map("type", "boolean", "description", "A contents list of the headings");
            case "prose.level" -> Ordered.map("type", "integer", "minimum", 1, "maximum", 4, "description", "The heading level a # is drawn at");
            case "prose.text" -> Ordered.map("type", "string", "description", "Markdown (a template); never HTML");
            case "image.fit" -> Ordered.map("enum", List.of("contain", "cover", "none"));
            case "image.decorative" -> Ordered.map("type", "boolean");
            case "image.link" -> link();
            case "alert.is" -> Ordered.map("enum", List.of("not-found", "denied", "unavailable", "needs-data", "needs-args", "not-yet", "soon", "error", "info"));
            case "alert.links" -> Ordered.map("type", "array", "maxItems", 4, "items", Ordered.map("type", "object", "required", List.of("label", "link"),
                    "properties", Ordered.map("label", Map.of("type", "string"), "link", link()), "additionalProperties", false));
            case "table.row-actions", "ladder.row-actions" -> rowActions();
            case "tabs.tabIcon" -> icon();
            default -> null;
        };
    }
}
