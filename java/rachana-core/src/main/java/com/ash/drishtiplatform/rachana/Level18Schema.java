/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana;

import com.ash.drishtiplatform.rachana.model.Ordered;
import java.util.List;
import java.util.Map;

/**
 * The schema pieces of language level 1.8 that take more than a line: the {@code steps} of a table entry (SPEC 2.16.6). The shape rules are all here, so a step the schema
 * accepts is read; what it cannot say (a {@code where} as the first step, a {@code limit} as the last, the kind of entry) the compiler refuses, with its code.
 */
final class Level18Schema {

    private static final String FIELD = "^[A-Za-z_][A-Za-z0-9_]{0,63}$";
    private static final String TABLE = "^[A-Za-z0-9_-]+(\\.[A-Za-z0-9_-]+)*$";

    private Level18Schema() {
    }

    private static Map<String, Object> field() {
        return Ordered.map("type", "string", "pattern", FIELD);
    }

    private static Map<String, Object> fields(int min) {
        return Ordered.map("type", "array", "minItems", min, "maxItems", 64, "items", field());
    }

    private static Map<String, Object> table() {
        return Ordered.map("type", "string", "maxLength", 128, "pattern", TABLE);
    }

    private static Map<String, Object> one(String key, Map<String, Object> value) {
        return Ordered.map("type", "object", "required", List.of(key), "additionalProperties", false, "properties", Ordered.map(key, value));
    }

    private static Map<String, Object> window() {
        Map<String, Object> n = Ordered.map("type", "integer", "minimum", 1, "maximum", 100000);
        return Ordered.map("oneOf", List.of(
                Ordered.map("type", "object", "required", List.of("moving", "field", "window"), "additionalProperties", false, "properties",
                        Ordered.map("moving", Ordered.map("enum", List.of("sum", "avg", "min", "max", "stddev")), "field", field(), "window", n)),
                Ordered.map("type", "object", "required", List.of("running", "field"), "additionalProperties", false, "properties",
                        Ordered.map("running", Ordered.map("const", "sum"), "field", field())),
                Ordered.map("type", "object", "required", List.of("lag", "field"), "additionalProperties", false, "properties",
                        Ordered.map("lag", n, "field", field()))));
    }

    private static Map<String, Object> groupValue() {
        Map<String, Object> name = field();
        return Ordered.map("oneOf", List.of(
                Ordered.map("type", "object", "required", List.of("name", "agg"), "additionalProperties", false, "properties",
                        Ordered.map("name", name, "agg", Ordered.map("const", "count"), "field", field())),
                Ordered.map("type", "object", "required", List.of("name", "agg", "field"), "additionalProperties", false, "properties",
                        Ordered.map("name", name, "agg", Ordered.map("enum", List.of("sum", "min", "max", "avg", "distinct", "median")), "field", field())),
                Ordered.map("type", "object", "required", List.of("name", "agg", "field", "p"), "additionalProperties", false, "properties",
                        Ordered.map("name", name, "agg", Ordered.map("const", "percentile"), "field", field(),
                                "p", Ordered.map("type", "number", "exclusiveMinimum", 0, "exclusiveMaximum", 1)))));
    }

    /** A data entry's {@code steps}: 1 to 32 steps, each a mapping with one of the eleven step keys. */
    static Map<String, Object> steps() {
        Map<String, Object> pivotAgg = Ordered.map("enum", List.of("sum", "avg", "min", "max", "first", "last", "count"));
        List<Object> step = List.of(
                one("where", Ordered.map("type", "string", "minLength", 1)),
                one("add", Ordered.map("type", "object", "minProperties", 1, "propertyNames", Ordered.map("pattern", FIELD), "additionalProperties",
                        Ordered.map("oneOf", List.of(Ordered.map("type", "string", "minLength", 1), window())))),
                one("columns", fields(1)),
                one("group", Ordered.map("type", "object", "required", List.of("values"), "additionalProperties", false, "properties",
                        Ordered.map("by", fields(0), "values", Ordered.map("type", "array", "minItems", 1, "maxItems", 64, "items", groupValue())))),
                one("join", Ordered.map("type", "object", "required", List.of("table", "on"), "additionalProperties", false, "properties",
                        Ordered.map("table", table(), "on", fields(1), "how", Ordered.map("enum", List.of("inner", "left"))))),
                one("latest", Ordered.map("type", "object", "required", List.of("table", "on"), "additionalProperties", false, "properties",
                        Ordered.map("table", table(), "on", field(), "by", fields(0), "tolerance", Ordered.map("type", "number", "minimum", 0)))),
                one("sort", Ordered.map("type", "array", "minItems", 1, "maxItems", 16, "items",
                        Ordered.map("type", "string", "pattern", "^[A-Za-z_][A-Za-z0-9_]{0,63}( (asc|desc))?$"))),
                one("limit", Ordered.map("type", "integer", "minimum", 1)),
                one("append", Ordered.map("type", "array", "minItems", 1, "maxItems", 8, "items", table())),
                one("pivot", Ordered.map("type", "object", "required", List.of("rows", "columns", "values", "agg"), "additionalProperties", false, "properties",
                        Ordered.map("rows", fields(1), "columns", field(), "values", field(), "agg", pivotAgg))),
                one("unpivot", Ordered.map("type", "object", "required", List.of("keep", "columns", "name", "value"), "additionalProperties", false, "properties",
                        Ordered.map("keep", fields(0), "columns", fields(1), "name", field(), "value", field()))));
        return Ordered.map("type", "array", "minItems", 1, "maxItems", 32, "items", Ordered.map("oneOf", step),
                "description", "Table steps the host runs over the entry's rows, in order (language 1.8, SPEC 2.16.6): where, add, columns, group, join, latest, sort, limit, append, pivot, unpivot; each step is a mapping with one key");
    }
}
