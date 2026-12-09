/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana;

import com.ash.drishtiplatform.rachana.model.LiveOptions;
import com.ash.drishtiplatform.rachana.model.Ordered;
import java.util.List;
import java.util.Map;

/**
 * The parts of the Sutra schema ({@link RachanaSchema}) that language level 1.5 adds (SPEC 2.13, LEVEL-1.5.md): the {@code live} mapping of a
 * data entry. Offered only in the schema of a level of 1.5 or later. Stateless.
 */
final class Level15Schema {

    private Level15Schema() {}

    static final String LEVEL = "1.5";

    /** A data entry's {@code live}: {@code true}, {@code false}, or the mapping of how the live entry is shown (SPEC 2.13.1). */
    static Map<String, Object> live() {
        Map<String, Object> p = Ordered.map(
                LiveOptions.EVERY, Ordered.map("type", "string", "pattern", LiveOptions.DURATION_PATTERN,
                        "description", "The least time between paints of the entry's changes, such as 500ms (language 1.5; default: one animation frame)"),
                LiveOptions.FLASH, Ordered.map("enum", LiveOptions.FLASHES,
                        "description", "changes: a changed cell flashes once; none (language 1.5; default none)"),
                LiveOptions.TAIL, Ordered.map("type", "integer", "minimum", 1, "maximum", LiveOptions.MAX_TAIL,
                        "description", "For an appending table: the rows kept (language 1.5; default: the table's append window)"),
                LiveOptions.STALE_AFTER, Ordered.map("type", "string", "pattern", LiveOptions.DURATION_PATTERN,
                        "description", "After this long with no message and no heartbeat, the panels that read the entry say stale (language 1.5; default: the host's)"));
        return Ordered.map("description", "true: the entry follows the table's change stream (needs a key); a mapping (language 1.5) also says how it is shown",
                "oneOf", List.of(Map.of("type", "boolean"), Ordered.map("type", "object", "properties", p, "additionalProperties", false)));
    }
}
