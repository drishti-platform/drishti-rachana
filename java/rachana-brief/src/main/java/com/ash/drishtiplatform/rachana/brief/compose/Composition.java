/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.compose;

import com.ash.drishtiplatform.rachana.brief.Brief;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the composer made, as plain values (maps, lists, text, numbers, booleans): the whole document, and each panel with the place it belongs to. The
 * ops and the whole text are both written from these values, so they cannot disagree.
 *
 * @param doc the whole document in key order
 * @param panels the composed panels in reading order
 * @param controls the controls the composer wrote, by id
 * @param used every Offer id the document names (what the guard checks)
 * @param skipped intent ids left out because a name is still open
 */
public record Composition(Map<String, Object> doc, List<Panel> panels, Map<String, Map<String, Object>> controls, Set<String> used, List<String> skipped,
        List<Brief.Finding> findings) {

    /**
     * One composed panel. {@code body} is the panel without its {@code doc}; {@code value} the panel as written (body plus {@code doc}); {@code bodyHash} the
     * SHA-256 of the body's canonical JSON, kept in the panel's {@code doc.passage.body} so a later compose can tell whether the canvas changed it.
     */
    public record Panel(String id, String page, String section, int paragraph, String digest, String bodyHash, boolean inferred, Map<String, Object> body,
            Map<String, Object> value) {}
}
