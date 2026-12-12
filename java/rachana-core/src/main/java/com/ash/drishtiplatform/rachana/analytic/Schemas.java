/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.analytic;

import com.ash.drishtiplatform.rachana.model.Ordered;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The JSON Schema fragments of the analytic profile (language 1.6): one for each top-level key, and the properties its panels add. They are
 * what an editor offers and what {@code rachana lint --schema} checks first; the readers check the rest (the model's names are the host's).
 */
final class Schemas {

    private static final String SINCE = " (language 1.6, analytic profile)";

    private Schemas() {}

    private static Map<String, Object> text(String description) {
        return Ordered.map("type", "string", "description", description + SINCE);
    }

    private static Map<String, Object> filters(String what) {
        Map<String, Object> item = Ordered.map("type", "object", "additionalProperties", false, "required", List.of("field", "op"), "properties", Ordered.map(
                "field", Ordered.map("type", "string"), "op", Ordered.map("enum", Analytic.OPS), "values", Ordered.map("type", "array"),
                "n", Ordered.map("type", "integer", "minimum", 1, "maximum", 1000), "by", Ordered.map("type", "string"), "dir", Ordered.map("enum", List.of("asc", "desc"))));
        return Ordered.map("type", "array", "maxItems", Filters.MAX, "items", item, "description", what + SINCE);
    }

    private static Map<String, Object> tier(String what, boolean phone) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("order", Ordered.map("type", "array", "items", Ordered.map("type", "string")));
        p.put("hide", Ordered.map("type", "array", "items", Ordered.map("type", "string")));
        p.put("span", Ordered.map("type", "object", "additionalProperties", Ordered.map("type", "integer", "minimum", 1, "maximum", 12)));
        p.put("wide", Ordered.map("type", "array", "items", Ordered.map("type", "string")));
        if (phone) {
            p.put("default", Ordered.map("type", "string"));
            p.put("summary", Ordered.map("type", "string"));
        }
        return Ordered.map("type", "object", "properties", p, "additionalProperties", false, "description", what + SINCE);
    }

    /** The schema of the top-level key {@code name}. */
    static Map<String, Object> top(String name) {
        return switch (name) {
            case "model" -> text("The semantic model every panel reads: name, name@major or table:<name>");
            case "perspective" -> text("The perspective of the model whose fields and measures the panels may name");
            case "links" -> Ordered.map("type", "array", "items", Ordered.map("type", List.of("array", "object")),
                    "description", "Fields of different models that mean the same thing, so a choice on one reaches the other" + SINCE);
            case "measures" -> Ordered.map("type", "object", "maxProperties", Document.MAX_MEASURES, "description",
                    "Measures this document adds to the model: name: expression, or { expr, format, description }" + SINCE,
                    "additionalProperties", Ordered.map("oneOf", List.of(Ordered.map("type", "string"), Ordered.map("type", "object"))));
            case "theme" -> Ordered.map("type", "object", "description", "Colours of the document: { use } a named theme, or { palette, background }" + SINCE,
                    "properties", Ordered.map("use", Ordered.map("type", "string"), "palette", Ordered.map("type", "array", "items", Ordered.map("type", "string")),
                            "background", Ordered.map("type", "string")), "additionalProperties", false);
            case "dates" -> Ordered.map("type", "object", "properties", Ordered.map("from", Ordered.map("type", "string"), "to", Ordered.map("type", "string")),
                    "additionalProperties", false, "description", "The date window of the document: each end a date or a relative name" + SINCE);
            case "as-of" -> text("per-table, aligned, a date, or a relative name of the business calendar");
            case "selection" -> Ordered.map("enum", Analytic.SELECTIONS, "description", "How a mark chosen on a panel reaches the others" + SINCE);
            case "filters" -> filters("Filters on every panel of the document, in the order of authority: document, page, panel");
            case "bookmarks" -> Ordered.map("type", "array", "maxItems", Document.MAX_BOOKMARKS, "description",
                    "Named states of the controls and filters a reader can return to: { name, page, controls, filters }" + SINCE,
                    "items", Ordered.map("type", "object", "required", List.of("name")));
            case "tablet" -> tier("The tablet display: order, hide, span, wide", false);
            case "tests" -> Ordered.map("type", "array", "maxItems", 500, "items", testItem(), "description",
                    "Expected values, run by check and publish; the host runs them (language 1.6; typed items 1.7: a Sutra below 1.7 takes any mapping)");
            case "board" -> Ordered.map("type", "object", "description", "A board's rotation and alerts; checked by the host" + SINCE);
            case "statement" -> Ordered.map("type", "object", "description", "A printed statement's paper, margins, header and footer; checked by the host" + SINCE);
            case "pages" -> pages();
            default -> Ordered.map();
        };
    }

    /** The item of {@code tests} (language 1.7, SPEC 2.15.12): the report's own words, {@code visual} written {@code panel}. */
    private static Map<String, Object> testItem() {
        Map<String, Object> text = Ordered.map("type", "string", "minLength", 1);
        Map<String, Object> scalar = Ordered.map("type", List.of("string", "number", "boolean"));
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("name", Ordered.map("type", "string", "minLength", 1, "maxLength", 120, "description", "What a result is called (default: the panel id or the measure)"));
        p.put("panel", Ordered.map("type", "string", "minLength", 1, "maxLength", 64, "description", "A panel id of this Sutra: the test reads the figure the panel shows (one of panel and measure)"));
        p.put("measure", Ordered.map("type", "string", "minLength", 1, "maxLength", 200, "description", "A measure of the model, asked with by, filters and date (one of panel and measure)"));
        p.put("by", Ordered.map("oneOf", List.of(text, Ordered.map("type", "array", "minItems", 1, "maxItems", Analytic.MAX_WELL, "items", text)), "description", "The fields a measure test groups by"));
        p.put("filters", Ordered.map("type", "array", "minItems", 1, "maxItems", TestItems.MAX_FILTERS, "description", "Conditions of the question: { field, op, values }", "items", Ordered.map("type", "object",
                "required", List.of("field"), "additionalProperties", false, "properties", Ordered.map("field", text, "op", Ordered.map("enum", testOps()),
                        "values", Ordered.map("oneOf", List.of(scalar, Ordered.map("type", "array", "items", scalar))), "value", scalar))));
        p.put("date", Ordered.map("type", "string", "pattern", "^[0-9]{4}-[0-9]{2}-[0-9]{2}$", "description", "The day the answer is asked for (yyyy-mm-dd)"));
        p.put("row", Ordered.map("type", "object", "minProperties", 1, "additionalProperties", scalar, "description", "Picks one row of the answer: { field: value }"));
        p.put("column", Ordered.map("type", "string", "minLength", 1, "maxLength", 200, "description", "The column holding the figure (default: the first measure)"));
        p.put("expect", Ordered.map("description", "The figure expected: a number, [low, high] or { min, max }", "oneOf", List.of(Ordered.map("type", "number"),
                Ordered.map("type", "array", "minItems", 2, "maxItems", 2, "items", Ordered.map("type", "number")),
                Ordered.map("type", "object", "minProperties", 1, "additionalProperties", false, "properties", Ordered.map("min", Ordered.map("type", "number"), "max", Ordered.map("type", "number"))))));
        p.put("tolerance", Ordered.map("description", "How far the figure may be from expect: an amount, or a percentage ('0.5%')", "oneOf", List.of(Ordered.map("type", "number", "minimum", 0),
                Ordered.map("type", "string", "pattern", "^\\s*[0-9]+(\\.[0-9]+)?\\s*%\\s*$"))));
        p.put("role", Ordered.map("type", "string", "minLength", 1, "maxLength", 120, "description", "The role the test runs as (the host's)"));
        return Ordered.map("type", "object", "required", List.of("expect"), "properties", p, "additionalProperties", false,
                "oneOf", List.of(Ordered.map("required", List.of("panel")), Ordered.map("required", List.of("measure"))));
    }

    private static List<String> testOps() {
        List<String> ops = new java.util.ArrayList<>(Analytic.OPS);
        ops.remove("top");
        return ops;
    }

    private static Map<String, Object> pages() {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("id", Ordered.map("type", "string", "pattern", "^[a-z][a-z0-9-]{0,63}$"));
        p.put("title", Ordered.map("type", "string"));
        p.put("filters", filters("Filters on every panel of the page"));
        p.put("args", Ordered.map("type", List.of("object", "array")));
        p.put("tooltip", Ordered.map("type", "boolean"));
        p.put("drill-target", Ordered.map("type", "array", "items", Ordered.map("type", "string")));
        p.put("layout", Ordered.map("oneOf", List.of(Ordered.map("enum", Analytic.PAGE_LAYOUTS), Ordered.map("type", "object"))));
        p.put("interactions", Ordered.map("type", "object"));
        p.put("phone", tier("The page on a phone", true));
        p.put("tablet", tier("The page on a tablet", false));
        p.put("panels", Ordered.map("type", "array"));
        return Ordered.map("type", "array", "minItems", 1, "maxItems", Analytic.MAX_PAGES, "description",
                "The pages of a report; exclusive with a top-level panels:" + SINCE,
                "items", Ordered.map("type", "object", "required", List.of("id"), "properties", p, "additionalProperties", false));
    }

    /** The properties the profile adds to a panel. */
    static Map<String, Object> panelProperties() {
        Map<String, Object> p = new LinkedHashMap<>();
        Map<String, Object> wells = new LinkedHashMap<>();
        for (String w : Analytic.WELLS) {
            wells.put(w, Ordered.map("oneOf", List.of(Ordered.map("type", "string"), Ordered.map("type", "object"), Ordered.map("type", "array"))));
        }
        p.put("wells", Ordered.map("type", "object", "properties", wells, "additionalProperties", false, "description",
                "The fields and measures the panel shows, by well; lowered to one model query" + SINCE));
        p.put("filters", filters("Filters on this panel"));
        p.put("hierarchy", text("A hierarchy of the model: the panel drills down along it"));
        p.put("drill-to", Ordered.map("type", "object", "properties", Ordered.map("page", Ordered.map("type", "string"), "field", Ordered.map("type", "string")),
                "required", List.of("page"), "additionalProperties", false, "description", "A click opens this page of the Sutra, carrying the field" + SINCE));
        p.put("interacts", Ordered.map("type", "boolean", "description", "false: the panel neither takes nor gives a selection" + SINCE));
        p.put("tooltip", text("The id of a tooltip page shown over the panel's marks"));
        p.put("format", Ordered.map("type", "object", "description", "Display settings of the panel's visual (its family's schema, spec/1/analytic-format)" + SINCE));
        p.put("at", Ordered.map("type", "object", "required", List.of("x", "y", "w", "h"), "additionalProperties", false, "description",
                "The place on the 12-column grid when the page's layout is { grid: placed }" + SINCE, "properties", Ordered.map(
                        "x", Ordered.map("type", "integer", "minimum", 0, "maximum", 11), "y", Ordered.map("type", "integer", "minimum", 0),
                        "w", Ordered.map("type", "integer", "minimum", 1, "maximum", 12), "h", Ordered.map("type", "integer", "minimum", 1))));
        p.put("model", text("A model for this panel in place of the document's"));
        p.put("alt", text("The words a screen reader says for the panel"));
        return p;
    }
}
