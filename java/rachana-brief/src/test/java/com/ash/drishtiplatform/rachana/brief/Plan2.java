/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief;

import static org.junit.jupiter.api.Assertions.*;

import com.ash.drishtiplatform.rachana.brief.answer.Answer;

/** Test helper for confirmed entries. */
final class Plan2 {
    private Plan2() {}

    static void assertConfirmed(Answer a) {
        a.plan().entries().stream().filter(e -> e.state().equals("inferred")).forEach(e -> {
            assertEquals("person", e.by());
            assertTrue(e.confirmed());
        });
        assertTrue(a.report().stream().noneMatch(r -> r.open()));
    }
}
