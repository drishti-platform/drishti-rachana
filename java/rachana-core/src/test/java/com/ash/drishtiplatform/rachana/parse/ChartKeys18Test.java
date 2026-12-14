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

/** The 1.8 keys of a map (drill), a box (outliers, count) and a live chart (bucket) (SPEC 2.16.2 to 2.16.4): the level gate, the shapes and the words of each refusal. */
class ChartKeys18Test {

    private static final Rachana CORE = Rachana.core().language("1.8");
    private static final String HEAD = "rachana: %s\nsutra: keys\nversion: 1\ndata:\n  m: { rows: [ { g: a, lo: 1, q1: 2, md: 3, q3: 4, hi: 5, beyond: [9], n: 4, at: \"2026-01-01\", px: 1 } ] }\npanels:\n";

    /** A live chart follows a table entry (option 'last' needs one, RCH-2023). */
    private static final String LIVE_HEAD = "rachana: %s\nsutra: keys\nversion: 1\ndata:\n  m: { table: ticks, key: at, fields: { at: string, px: number } }\npanels:\n";

    private static List<String> problems(String level, String panel) {
        return problems(HEAD, level, panel);
    }

    private static List<String> problems(String head, String level, String panel) {
        try {
            CORE.parser().parse(String.format(head, level) + "  - " + panel + "\n", "t.sutra.yaml", null);
            return List.of();
        } catch (SutraException e) {
            return e.problems().stream().map(p -> p.code() + " " + p.message()).toList();
        }
    }

    private static final String BOX = "{ id: b, kind: chart, type: box, rows: $.m, x: g, y: [ lo, q1, md, q3, hi ], ";

    @Test
    void boxWordsAreReadAtLevel18() {
        assertThat(problems("1.8", BOX + "outliers: beyond, count: n }")).isEmpty();
        assertThat(problems("1.8", BOX + "agg: none }").stream().filter(p -> p.contains("outliers"))).isEmpty();
    }

    @Test
    void boxWordsBelow18AreRch2008() {
        assertThat(problems("1.7", BOX + "outliers: beyond }")).singleElement().asString().startsWith("RCH-2008").contains("needs Rachana 1.8");
        assertThat(problems("1.7", BOX + "count: n }")).singleElement().asString().startsWith("RCH-2008");
    }

    @Test
    void boxWordsBelongToBoxOnlyAndNameAField() {
        assertThat(problems("1.8", "{ id: b, kind: chart, type: bar, rows: $.m, x: g, y: md, outliers: beyond }")).singleElement().asString().startsWith("RCH-2023");
        assertThat(problems("1.8", "{ id: b, kind: chart, type: bar, rows: $.m, x: g, y: md, count: n }")).singleElement().asString().startsWith("RCH-2023");
        assertThat(problems("1.8", BOX + "outliers: \"a b\" }")).singleElement().asString().startsWith("RCH-2029");
        assertThat(problems("1.8", BOX + "count: 3 }")).singleElement().asString().startsWith("RCH-2029");
    }

    private static final String LIVE = "{ id: c, kind: chart, type: line, rows: $.m, x: at, y: px, agg: last, ";

    @Test
    void bucketNeedsLastAndANarrowEnoughDuration() {
        assertThat(problems(LIVE_HEAD, "1.8", LIVE + "last: { choices: [30s, 1m] }, bucket: 5s }")).isEmpty();
        assertThat(problems(LIVE_HEAD, "1.8", LIVE + "last: { choices: [30s, 1m] }, bucket: 30s }")).isEmpty();
        assertThat(problems(LIVE_HEAD, "1.8", LIVE + "bucket: 5s }")).singleElement().asString().startsWith("RCH-2023").contains("needs option 'last'");
        assertThat(problems(LIVE_HEAD, "1.8", LIVE + "last: { choices: [30s, 1m] }, bucket: 1m }")).singleElement().asString().startsWith("RCH-2012").contains("narrowest");
        assertThat(problems(LIVE_HEAD, "1.8", LIVE + "last: { choices: [30s, 1m] }, bucket: soon }")).singleElement().asString().startsWith("RCH-2012");
        assertThat(problems(LIVE_HEAD, "1.8", LIVE + "last: { choices: [30s, 1m] }, bucket: 5 }")).singleElement().asString().startsWith("RCH-2029");
        assertThat(problems(LIVE_HEAD, "1.7", LIVE + "last: { choices: [30s, 1m] }, bucket: 5s }")).singleElement().asString().startsWith("RCH-2008");
    }

    @Test
    void drillIsABooleanOfTheWorldMap() {
        assertThat(problems("1.8", "{ id: m, kind: map, highlight: $.g, drill: true }")).isEmpty();
        assertThat(problems("1.8", "{ id: m, kind: map, highlight: $.g, drill: false }")).isEmpty();
        assertThat(problems("1.7", "{ id: m, kind: map, highlight: $.g, drill: true }")).singleElement().asString().startsWith("RCH-2008");
        assertThat(problems("1.8", "{ id: m, kind: map, highlight: $.g, drill: zoom }")).singleElement().asString().startsWith("RCH-2029").contains("true or false");
        assertThat(problems("1.8", "{ id: m, kind: map, region: $.g, drill: true }")).singleElement().asString().startsWith("RCH-2023");
    }
}
