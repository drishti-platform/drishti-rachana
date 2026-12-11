/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana;

import com.ash.drishtiplatform.rachana.model.Interact;
import com.ash.drishtiplatform.rachana.model.Ordered;
import java.util.List;
import java.util.Map;

/**
 * The parts of the Sutra schema ({@link RachanaSchema}) that language level 1.7 adds (SPEC 2.15): {@code interact} at the top of a Sutra and on a
 * panel, and a data entry's {@code as-of}. Offered only in the schema of a level of 1.7 or later. Stateless.
 */
final class Level17Schema {

    private Level17Schema() {}

    /** The page's {@code interact}: one of the modes (absent: none, as before level 1.7). */
    static Map<String, Object> page() {
        return Ordered.map("enum", Interact.MODES, "description", "Linked brushing of the page (language 1.7, SPEC 2.15): filter, highlight or none; absent is none. "
                + "With filter or highlight every panel joins the one link group unless it says interact: none");
    }

    /** A panel's {@code interact}: {@code none}, or the mapping of what it publishes and how the others take it (and, per target, {@code to}). */
    static Map<String, Object> panel() {
        Map<String, Object> mapping = Ordered.map("type", "object", "additionalProperties", false, "properties", Ordered.map(
                "brush", Ordered.map("enum", Interact.BRUSHES, "description", "pick: a mark or a row; x: a range along the x axis"),
                "by", Ordered.map("description", "The fields of the panel's rows the brush is by", "oneOf", List.of(Ordered.map("type", "string", "minLength", 1),
                        Ordered.map("type", "array", "minItems", 1, "maxItems", Interact.MAX_BY, "items", Ordered.map("type", "string", "minLength", 1)))),
                "group", Ordered.map("type", "string", "pattern", "^" + Interact.GROUP.pattern() + "$", "description", "The link group (default: the page's one group)"),
                "as", Ordered.map("enum", Interact.AS, "description", "What the other panels of the group do with this panel's brush (default: the page's word, else filter)"),
                "to", Ordered.map("type", "object", "minProperties", 1, "additionalProperties", Ordered.map("enum", Interact.MODES),
                        "description", "Per target panel id: what this panel's brush does to that panel: filter, highlight or none")));
        return Ordered.map("description", "How the panel joins the page's linked brushing (language 1.7, SPEC 2.15): none, or { brush, by, group, as, to }",
                "oneOf", List.of(Ordered.map("const", "none"), mapping));
    }

    /** A data entry's {@code as-of}: follow the page clock, stay where written, or a date. */
    static Map<String, Object> asOf() {
        return Ordered.map("type", "string", "anyOf", List.of(Ordered.map("enum", Interact.CLOCKS), Ordered.map("pattern", "^\\d{4}-\\d{2}-\\d{2}$")),
                "description", "The page clock the entry follows (language 1.7, SPEC 2.15): follow (read again at each step of the clock), fixed, or a date it is pinned to");
    }
}
