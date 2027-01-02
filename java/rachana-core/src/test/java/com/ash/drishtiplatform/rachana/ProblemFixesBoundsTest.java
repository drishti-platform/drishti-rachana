/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class ProblemFixesBoundsTest {

    @Test
    void anEditEndingPastTheTextIsDropped() {
        ProblemFixes.Fix inside = new ProblemFixes.Fix(0, 1, 3, "x");
        ProblemFixes.Fix atTheEnd = new ProblemFixes.Fix(0, 3, 3, ")");
        ProblemFixes.Fix past = new ProblemFixes.Fix(0, 2, 4, "y");
        assertEquals(List.of(inside, atTheEnd), ProblemFixes.within("abc", List.of(inside, past, atTheEnd)));
    }
}
