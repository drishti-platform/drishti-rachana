/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.SutraException;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The shape refusals of a table entry's steps (language level 1.8, SPEC 2.16.6): each code at its place, every problem of one Sutra at once. */
class StepsReaderTest {

    private static final Rachana R = Rachana.core().language("1.8");

    private static List<String> codes(String data) {
        try {
            R.parser().parse("rachana: 1.8\nsutra: steps-x\nversion: 1\ndata:\n" + data + "panels:\n  - { id: n, kind: metric, label: N, value: \"1\" }\n", "s.sutra.yaml", null);
            return List.of();
        } catch (SutraException e) {
            return e.problems().stream().map(p -> p.code() + " " + p.message() + " @" + p.location().line()).toList();
        }
    }

    private static String entry(String steps) {
        return "  r: { table: trades, steps: [" + steps + "] }\n";
    }

    @Test
    void aWhereFirstAndALimitLastAreTheEntrysOwn() {
        assertThat(codes(entry("{ where: \"@.a > 1\" }, { limit: 3 }"))).hasSize(2).allMatch(c -> c.startsWith("RCH-2023"));
        assertThat(codes(entry("{ limit: 3 }, { where: \"@.a > 1\" }"))).isEmpty();
    }

    @Test
    void stepsOnAnotherFormOnALiveEntryOrInTheBrowserAreRch2023() {
        assertThat(codes("  r: { rows: [ { a: 1 } ], steps: [ { limit: 3 } ] }\n")).anyMatch(c -> c.startsWith("RCH-2023") && c.contains("needs a table entry"));
        assertThat(codes("  r: { table: t, key: [id], live: true, steps: [ { limit: 3 } ] }\n")).anyMatch(c -> c.startsWith("RCH-2023") && c.contains("live"));
        assertThat(codes("  r: { table: t, mode: client, steps: [ { limit: 3 } ] }\n")).anyMatch(c -> c.startsWith("RCH-2023") && c.contains("mode: client"));
    }

    @Test
    void aWrongShapeIsRch2029WithAHintForAMisspeltStep() {
        assertThat(codes(entry("{ add: { a: \"@.x\" }, limit: 2 }"))).singleElement().asString().startsWith("RCH-2029").contains("exactly one key");
        assertThat(codes(entry("{ fliter: \"@.x > 1\" }"))).singleElement().asString().startsWith("RCH-2029").contains("did you mean 'where'");
        StringBuilder many = new StringBuilder();
        for (int i = 0; i < 33; i++) {
            many.append(i == 0 ? "" : ",").append("{ limit: ").append(i + 1).append(" }");
        }
        assertThat(codes(entry(many.toString()))).anyMatch(c -> c.startsWith("RCH-2029") && c.contains("33 steps"));
        assertThat(codes(entry("{ group: { by: [a], values: [ { name: p, agg: percentile, field: x } ] } }"))).singleElement().asString().startsWith("RCH-2029").contains("percentile needs p");
        assertThat(codes(entry("{ add: { m: { moving: avg, field: x, window: 0 } } }"))).singleElement().asString().startsWith("RCH-2029").contains("window");
        assertThat(codes(entry("{ sort: [ \"pnl up\" ] }"))).singleElement().asString().startsWith("RCH-2029");
        assertThat(codes(entry("{ group: { by: [a], values: [ { name: s, agg: sum } ] } }"))).singleElement().asString().startsWith("RCH-2029").contains("needs a field");
    }

    @Test
    void everyProblemOfOneSutraIsReportedAtOnce() {
        List<String> all = codes("  a: { rows: [ { x: 1 } ], steps: [ { limit: 3 } ] }\n  b: { table: t, steps: [ { nope: 1 }, { limit: 0 } ] }\n");
        assertThat(all.stream().map(c -> c.substring(0, 8)).toList()).contains("RCH-2023", "RCH-2029");
        assertThat(all.size()).isGreaterThanOrEqualTo(3);
    }
}
