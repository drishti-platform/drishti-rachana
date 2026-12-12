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
 * The patch of an existing Sutra text that a composition asks for: the ops (applied by the host as one command), the panels the person must decide on
 * (changed on the canvas and by the passage), the findings, or a refusal in words.
 */
public record Patch(List<Op> ops, List<Conflict> conflicts, List<Brief.Finding> findings, String refusal) {

    /** A panel changed on the canvas that the passage also changed. */
    public record Conflict(String panel, String message) {}

    /**
     * @param text the existing text (not empty)
     * @param take panel ids whose passage version replaces the canvas's
     * @param intents every panel id the brief still has
     */
    public static Patch of(String text, Composition c, Set<String> take, Set<String> intents) {
        Differ.Result r = Differ.diff(text, c, take, intents);
        return new Patch(r.ops(), r.conflicts().stream().map(x -> new Conflict(x.panel(), x.message())).toList(), r.findings(), r.refusal());
    }

    /** The fingerprint of a panel's body (without its {@code doc}), as kept in {@code doc.passage.body}: the same for a panel the composer made and one read back from text. */
    public static String bodyHash(Map<String, Object> body) {
        return PanelHash.of(body);
    }
}
