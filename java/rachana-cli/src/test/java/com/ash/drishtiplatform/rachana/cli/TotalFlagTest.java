/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.ash.drishtiplatform.rachana.ProblemFixes;
import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.SutraException;
import com.ash.drishtiplatform.rachana.SutraExpressions;
import com.ash.drishtiplatform.rachana.SutraProblem;
import com.ash.drishtiplatform.rachana.parse.SutraBlocks;
import com.ash.drishtiplatform.rachana.profile.Grammar;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** A column's total that is neither true nor false warns (RCH-2051) from level 1.13, with a fix where the word is plain. */
class TotalFlagTest {

    static Stream<String> levels() {
        return Grammar.LEVELS.stream();
    }

    private static String sutra(String level, String total) {
        return """
                rachana: %s
                sutra: total-flag
                version: 1
                data:
                  one: { record: { n: 1 } }
                title: { id: "'T'" }
                panels:
                  - { id: a, kind: table, rows: $.one, columns: [{ label: N, bind: "@.n", total: %s }] }
                """.formatted(level, total);
    }

    private static List<SutraProblem> compile(Rachana rachana, String text) {
        try {
            var read = rachana.parser().parse(text, "a.sutra.yaml", "demo");
            var found = new java.util.ArrayList<>(new SutraExpressions(rachana.compiler()).check(read));
            found.addAll(read.advisories());
            return found;
        } catch (SutraException e) {
            return e.problems();
        }
    }

    private static List<String> codes(Rachana rachana, String text) {
        return compile(rachana, text).stream().map(SutraProblem::code).toList();
    }

    @ParameterizedTest
    @MethodSource("levels")
    void aTotalThatIsNotTrueOrFalseWarnsAndThePlainWordsAreFixed(String level) {
        Rachana rachana = Rachana.core().language(level);
        if (!SutraBlocks.atLeast(level, "1.13")) {
            assertEquals(false, codes(rachana, sutra(level, "sum")).contains("RCH-2051"));       // a released level answers as it did
            return;
        }
        for (String[] written : new String[][] {{"sum", "true"}, {"\"yes\"", "true"}, {"'false'", "false"}, {"none", "false"}}) {
            String source = sutra(level, written[0]);
            List<SutraProblem> problems = compile(rachana, source);
            assertEquals(List.of("RCH-2051"), problems.stream().map(SutraProblem::code).toList(), written[0]);
            assertEquals(false, problems.get(0).error());
            List<ProblemFixes.Fix> fixes = rachana.fixes(source, "a.sutra.yaml", "demo", problems);
            assertEquals(sutra(level, written[1]), ProblemFixes.apply(source, fixes), written[0]);
        }
    }

    @Test
    void anythingElseWarnsWithNoFixAndTrueFalseAndNothingSayNothing() {
        Rachana rachana = Rachana.core().language(Grammar.DEFAULT_LEVEL);
        for (String written : List.of("1", "[a]", "maybe")) {
            String source = sutra(Grammar.DEFAULT_LEVEL, written);
            assertEquals(List.of("RCH-2051"), codes(rachana, source), written);
            assertEquals(List.of(), rachana.fixes(source, "a.sutra.yaml", "demo", compile(rachana, source)), written);
        }
        for (String written : List.of("true", "false", "null")) {
            assertEquals(List.of(), codes(rachana, sutra(Grammar.DEFAULT_LEVEL, written)), written);
        }
    }

    @Test
    void aColumnOfADrillLevelIsCheckedToo() {
        String source = sutra(Grammar.DEFAULT_LEVEL, "true").replace("rows: $.one,",
                "rows: $.one, levels: [{ rows: \"@.more\", columns: [{ bind: \"@.m\", total: sum }] }],");
        assertEquals(List.of("RCH-2051"), codes(Rachana.core().language(Grammar.DEFAULT_LEVEL), source));
    }
}
