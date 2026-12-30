/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.SutraException;
import com.ash.drishtiplatform.rachana.model.ChartFmt;
import com.ash.drishtiplatform.rachana.profile.Grammar;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A chart figure written { field, fmt } (language level 1.8, SPEC 2.16): the reading, the level gate and the words of the refusals. */
class ChartFmtTest {

    private static final Rachana CORE = Rachana.core().language("1.8");

    private static String sutra(String level, String y) {
        return "rachana: " + level + "\nsutra: fmt\nversion: 1\ndata:\n  m: { rows: [ { month: a, revenue: 1, margin: 0.5 } ] }\npanels:\n"
                + "  - { id: c, kind: chart, rows: $.m, x: month, y: " + y + ", agg: sum, type: bar, fmt: pct2 }\n";
    }

    private static List<String> problems(String level, String y) {
        try {
            CORE.parser().parse(sutra(level, y), "t.sutra.yaml", null);
            return List.of();
        } catch (SutraException e) {
            return e.problems().stream().map(p -> p.code() + " " + p.message()).toList();
        }
    }

    @Test
    void level18FollowsLevel17() {
        assertThat(Grammar.LEVELS).containsSubsequence("1.7", ChartFmt.SINCE);
        assertThat(Grammar.LEVELS.indexOf(ChartFmt.SINCE)).isEqualTo(Grammar.LEVELS.indexOf("1.7") + 1);
        assertThat(Grammar.DEFAULT_LEVEL).isEqualTo(Grammar.LEVELS.get(Grammar.LEVELS.size() - 1));   // the default is the newest level
    }

    @Test
    void anItemIsReadAtLevel18() {
        assertThat(problems("1.8", "[ { field: revenue, fmt: amount0 }, margin ]")).isEmpty();
        assertThat(problems("1.8", "[ { field: revenue } ]")).isEmpty();
    }

    @Test
    void anItemBelowLevel18IsRch2008InWords() {
        assertThat(problems("1.7", "[ { field: revenue, fmt: amount0 } ]")).singleElement().asString()
                .startsWith("RCH-2008").contains("{ field, fmt }").contains("needs Rachana 1.8");
        assertThat(problems("1.7", "[revenue, margin]")).isEmpty();                                   // names alone: as before, at every level
    }

    @Test
    void aWrongItemIsRch2029() {
        for (String y : List.of("[ { field: revenue, colour: red } ]", "[ { fmt: amount0 } ]", "[ { field: revenue, fmt: 3 } ]", "[ { field: \"a b\" } ]")) {
            assertThat(problems("1.8", y)).as(y).singleElement().asString().startsWith("RCH-2029").contains("{ field, fmt }");
        }
    }

    @Test
    void anUnknownFormatIsTheExistingCode() {
        assertThat(problems("1.8", "[ { field: revenue, fmt: nosuchformat } ]")).anyMatch(p -> p.startsWith("RCH-2020") && p.contains("nosuchformat"));
    }

    @Test
    void theFieldsAndTheFormatOfAnItem() {
        List<Object> y = List.of(Map.of("field", "a", "fmt", "pct2"), "b");
        assertThat(ChartFmt.uses(y)).isTrue();
        assertThat(ChartFmt.uses(List.of("a", "b"))).isFalse();
        assertThat(ChartFmt.fields(y)).containsExactly("a", "b");
        assertThat(ChartFmt.fmtOf(y.get(0))).isEqualTo("pct2");
        assertThat(ChartFmt.fmtOf(y.get(1))).isNull();
    }

    private static String comboSutra(String level, String secondary, String type) {
        return "rachana: " + level + "\nsutra: fmt\nversion: 1\ndata:\n  m: { rows: [ { month: a, revenue: 1, margin: 0.5 } ] }\npanels:\n"
                + "  - { id: c, kind: chart, rows: $.m, x: month, y: revenue, secondary: " + secondary + ", agg: sum, type: " + type + ", fmt: amount0 }\n";
    }

    private static List<String> secondaryProblems(String level, String secondary, String type) {
        try {
            CORE.parser().parse(comboSutra(level, secondary, type), "t.sutra.yaml", null);
            return List.of();
        } catch (SutraException e) {
            return e.problems().stream().map(p -> p.code() + " " + p.message()).toList();
        }
    }

    @Test
    void aSecondaryItemIsReadAtLevel18() {
        assertThat(secondaryProblems("1.8", "[ { field: margin, fmt: pct2 }, revenue ]", "combo")).isEmpty();
        assertThat(secondaryProblems("1.8", "margin", "combo")).isEmpty();
    }

    @Test
    void aSecondaryItemBelowLevel18IsRch2008() {
        assertThat(secondaryProblems("1.7", "[ { field: margin, fmt: pct2 } ]", "combo")).first().asString()
                .startsWith("RCH-2008").contains("needs Rachana 1.8");
        assertThat(secondaryProblems("1.7", "[margin]", "combo")).isEmpty();
    }

    @Test
    void aWrongSecondaryItemIsRch2029AndTheBoundIsSix() {
        for (String s : List.of("[ { field: margin, colour: red } ]", "[ { fmt: pct2 } ]", "[ { field: margin, fmt: 3 } ]", "[ a, b, c, d, e, f, { field: g } ]")) {
            assertThat(secondaryProblems("1.8", s, "combo")).as(s).singleElement().asString().startsWith("RCH-2029");
        }
    }

    @Test
    void aSecondaryItemOnAnotherTypeIsRch2023() {
        assertThat(secondaryProblems("1.8", "[ { field: margin, fmt: pct2 } ]", "bar")).anyMatch(p -> p.startsWith("RCH-2023"));
    }
}
