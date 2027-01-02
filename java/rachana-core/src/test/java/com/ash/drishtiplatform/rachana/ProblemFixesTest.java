/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.ash.drishtiplatform.rachana.profile.Grammar;
import java.util.List;
import org.junit.jupiter.api.Test;

/** A fix is given only when every proposal of a problem was tried: more proposals than are tried means none is certain. */
class ProblemFixesTest {

    private static final String SOURCE = "kind: abcd\n";

    private static List<ProblemFixes.Fix> fixes(String names) {
        SutraProblem p = new SutraProblem("RCH-2021", null, "unknown panel kind 'abcd'; expected one of " + names, null,
                "/panels/0/kind", new SutraProblem.Range(1, 7, 6, 1, 11, 10));
        // only abcde compiles: one proposal passes, whatever else was proposed
        return ProblemFixes.of(SOURCE, List.of(p), Grammar.core(), List.of(),
                text -> text.contains("abcde") ? List.of() : List.of(p));
    }

    @Test
    void oneProposalThatPassesAmongThoseTriedIsGiven() {
        assertEquals("abcde", fixes("abcde, abcdf").get(0).text());
    }

    @Test
    void moreProposalsThanAreTriedGiveNoFix() {
        assertEquals(List.of(), fixes("abcde, abcdf, abcdg, abcdh, abcdi, abcdj, abcdk"));
    }
}
