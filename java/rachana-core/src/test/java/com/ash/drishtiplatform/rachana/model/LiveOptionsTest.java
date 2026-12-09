/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.rachana.SutraException;
import com.ash.drishtiplatform.rachana.SutraProblem;
import com.ash.drishtiplatform.rachana.TestGrammar;
import com.ash.drishtiplatform.rachana.parse.SutraParser;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The {@code live} mapping of a data entry (language level 1.5, SPEC 2.13.1). */
class LiveOptionsTest {

    private static final String HEAD = "sutra: demo\nversion: 1\nmatch: { kind: demo }\n";

    private static DataEntry entry(String level, String live) {
        SutraParser p = new SutraParser(TestGrammar.entities().atLevel("1.5"));
        Sutra s = p.parse("rachana: " + level + "\n" + HEAD + "data:\n  q: { table: quotes, key: id, live: " + live + " }\n", "d.sutra.yaml", "x");
        return ((List<?>) s.extension(DataEntry.KEY)).stream().map(DataEntry.class::cast).findFirst().orElseThrow();
    }

    private static List<String> codes(String level, String live) {
        SutraParser p = new SutraParser(TestGrammar.entities().atLevel("1.5"));
        try {
            p.parse("rachana: " + level + "\n" + HEAD + "data:\n  q: { table: quotes, key: id, live: " + live + " }\n", "d.sutra.yaml", "x");
            return List.of();
        } catch (SutraException e) {
            return e.problems().stream().map(SutraProblem::code).toList();
        }
    }

    @Test
    void durationsAreAWholeNumberAndAUnit() {
        assertThat(LiveOptions.millis("500ms")).isEqualTo(500);
        assertThat(LiveOptions.millis("30s")).isEqualTo(30_000);
        assertThat(LiveOptions.millis("5m")).isEqualTo(300_000);
        assertThat(LiveOptions.millis("1h")).isEqualTo(3_600_000);
        assertThat(LiveOptions.millis("0s")).isEqualTo(-1);
        assertThat(LiveOptions.millis("1.5s")).isEqualTo(-1);
        assertThat(LiveOptions.millis("soon")).isEqualTo(-1);
        assertThat(LiveOptions.millis(null)).isEqualTo(-1);
    }

    @Test
    void theMappingIsReadKeyByKey() {
        DataEntry e = entry("1.5", "{ every: 500ms, flash: changes, tail: 200, stale-after: 30s }");
        assertThat(e.live()).isTrue();
        assertThat(e.liveOptions()).isEqualTo(new LiveOptions(500L, "changes", 200, 30_000L));
    }

    @Test
    void aKeyLeftOutStaysNull() {
        assertThat(entry("1.5", "{ flash: none }").liveOptions()).isEqualTo(new LiveOptions(null, "none", null, null));
        assertThat(entry("1.5", "{}").liveOptions().any()).isFalse();
    }

    @Test
    void trueIsLiveWithNoOptions() {
        DataEntry e = entry("1.5", "true");
        assertThat(e.live()).isTrue();
        assertThat(e.liveOptions()).isNull();
    }

    @Test
    void aMappingBelowLevel15IsRefused() {
        assertThat(codes("1.4", "{ every: 1s }")).contains("RCH-2008");
        assertThat(codes("1.4", "true")).isEmpty();
    }

    @Test
    void badKeysAndValuesAreRefusedInWords() {
        assertThat(codes("1.5", "{ rate: 1s }")).contains("RCH-2011");
        assertThat(codes("1.5", "{ every: 0s }")).contains("RCH-2012");
        assertThat(codes("1.5", "{ stale-after: soon }")).contains("RCH-2012");
        assertThat(codes("1.5", "{ flash: always }")).contains("RCH-2012");
        assertThat(codes("1.5", "{ tail: 0 }")).contains("RCH-2012");
        assertThat(codes("1.5", "fast")).contains("RCH-2012");
    }

    @Test
    void aMappingNeedsAKeyAsLiveTrueDoes() {
        SutraParser p = new SutraParser(TestGrammar.entities().atLevel("1.5"));
        assertThatThrownBy(() -> p.parse("rachana: 1.5\n" + HEAD + "data:\n  q: { table: quotes, live: { every: 1s } }\n", "d.sutra.yaml", "x"))
                .satisfies(e -> assertThat(((SutraException) e).problems()).extracting(SutraProblem::code).contains("RCH-2072"));
    }
}
