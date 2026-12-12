/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RachanaTest {
    @Test
    void works() {
        assertEquals("Drishti Rachana", Rachana.name());
    }

    /** {@code Rachana.at(level)} cuts its formats from the whole table: a name of level 1.7 is known to it (it was unknown, as the level's cut was made of a cut). */
    @Test
    void atALevelKnowsTheFormatNamesOfThatLevel() {
        Rachana r = Rachana.at("1.7", RachanaOptions.DEFAULTS, com.ash.drishtiplatform.rachana.profile.Profile.core());
        assertTrue(r.formats().has("amount"));
        assertDoesNotThrow(() -> r.parser().parse("rachana: 1.7\nsutra: formats-at-level\nversion: 1\npanels:\n  - { id: m, kind: metric, value: $.x, fmt: amount }\n", "case.sutra.yaml", ""));
        assertFalse(Rachana.at("1.2", RachanaOptions.DEFAULTS, com.ash.drishtiplatform.rachana.profile.Profile.core()).formats().has("amount"));
    }
}
