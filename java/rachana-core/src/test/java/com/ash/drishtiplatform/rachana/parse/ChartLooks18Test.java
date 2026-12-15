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

/** The looks of a chart at language 1.8 (SPEC 2.16.5): the level gate, the shapes, the types that take each, and the words of each refusal. */
class ChartLooks18Test {

    private static final Rachana CORE = Rachana.core().language("1.8");
    private static final String HEAD = "rachana: %s\nsutra: keys\nversion: 1\ndata:\n  m: { rows: [ { g: a, v: 1, w: 2, at: \"2026-01-01\" } ] }\n"
            + "  t: { table: ticks, key: at, fields: { at: string, px: number } }\npanels:\n";

    private static List<String> problems(String level, String panel) {
        try {
            CORE.parser().parse(String.format(HEAD, level) + "  - " + panel + "\n", "t.sutra.yaml", null);
            return List.of();
        } catch (SutraException e) {
            return e.problems().stream().map(p -> p.code() + " " + p.message()).toList();
        }
    }

    private static String bar(String more) {
        return "{ id: c, kind: chart, type: bar, rows: $.m, x: g, y: v, " + more + " }";
    }

    @Test
    void everyLookIsReadAtLevel18() {
        assertThat(problems("1.8", bar("labelDensity: 25, labelPosition: inside, legend: top"))).isEmpty();
        assertThat(problems("1.8", bar("valueAxis: { min: 0, max: 10, log: false, gridlines: false, show: true }, categoryAxis: { rotate: 45, show: true }"))).isEmpty();
        assertThat(problems("1.8", bar("by: w, tones: { v: accent, w: neg }"))).isEmpty();
        assertThat(problems("1.8", "{ id: c, kind: chart, type: donut, rows: $.m, x: g, y: v, labelStyle: name-percent, legend: right, tones: { a: ok } }")).isEmpty();
        assertThat(problems("1.8", "{ id: c, kind: chart, type: funnel, rows: $.m, x: g, y: v, labelStyle: percent, tones: { a: warn } }")).isEmpty();
        assertThat(problems("1.8", "{ id: c, kind: chart, type: calendar, rows: $.m, x: at, y: v, tones: { v: accent } }")).isEmpty();
    }

    @Test
    void theLooksBelow18AreRch2008() {
        for (String k : List.of("labelDensity: 25", "labelPosition: inside", "legend: top", "valueAxis: { min: 0 }", "categoryAxis: { rotate: 45 }", "tones: { v: accent }")) {
            assertThat(problems("1.7", bar(k))).as(k).singleElement().asString().startsWith("RCH-2008");
        }
        assertThat(problems("1.7", "{ id: c, kind: chart, type: pie, rows: $.m, x: g, y: v, labelStyle: value }")).singleElement().asString().startsWith("RCH-2008");
    }

    @Test
    void aWrongShapeIsRch2029() {
        assertThat(problems("1.8", bar("labelDensity: 0"))).singleElement().asString().startsWith("RCH-2029");
        assertThat(problems("1.8", bar("labelDensity: 101"))).singleElement().asString().startsWith("RCH-2029");
        assertThat(problems("1.8", bar("labelPosition: above"))).singleElement().asString().startsWith("RCH-2029");
        assertThat(problems("1.8", bar("legend: left"))).singleElement().asString().startsWith("RCH-2029");
        assertThat(problems("1.8", bar("valueAxis: wide"))).singleElement().asString().startsWith("RCH-2029");
        assertThat(problems("1.8", bar("valueAxis: { min: low }"))).singleElement().asString().startsWith("RCH-2029");
        assertThat(problems("1.8", bar("categoryAxis: { rotate: 120 }"))).singleElement().asString().startsWith("RCH-2029");
        assertThat(problems("1.8", bar("tones: { v: \"#ff0000\" }"))).singleElement().asString().startsWith("RCH-2029").contains("tone");
        assertThat(problems("1.8", bar("tones: accent"))).singleElement().asString().startsWith("RCH-2029");
        assertThat(problems("1.8", bar("valueAxis: { floor: 0 }"))).singleElement().asString().startsWith("RCH-2011");
    }

    @Test
    void aLookBelongsToTheTypesThatDrawIt() {
        assertThat(problems("1.8", "{ id: c, kind: chart, type: pie, rows: $.m, x: g, y: v, labelDensity: 10 }")).singleElement().asString().startsWith("RCH-2023");
        assertThat(problems("1.8", "{ id: c, kind: chart, type: pie, rows: $.m, x: g, y: v, valueAxis: { min: 0 } }")).singleElement().asString().startsWith("RCH-2023");
        assertThat(problems("1.8", bar("labelStyle: percent"))).singleElement().asString().startsWith("RCH-2023");
        assertThat(problems("1.8", "{ id: c, kind: chart, type: funnel, rows: $.m, x: g, y: v, legend: top }")).singleElement().asString().startsWith("RCH-2023");
        assertThat(problems("1.8", "{ id: c, kind: chart, type: scatter, rows: $.m, x: v, y: w, tones: { v: ok } }")).singleElement().asString().startsWith("RCH-2023");
    }

    @Test
    void splitIsAFieldOrAMappingOfLevel18() {
        assertThat(problems("1.8", bar("split: w"))).isEmpty();
        assertThat(problems("1.8", bar("split: { field: w, columns: 3, max: 6, sharedAxis: false }"))).isEmpty();
        assertThat(problems("1.7", bar("split: w"))).isEmpty();
        assertThat(problems("1.7", bar("split: { field: w, columns: 3 }"))).singleElement().asString().startsWith("RCH-2008");
        assertThat(problems("1.8", bar("split: { columns: 3 }"))).singleElement().asString().startsWith("RCH-2022");
        assertThat(problems("1.8", bar("split: { field: w, columns: 9 }"))).singleElement().asString().startsWith("RCH-2029");
        assertThat(problems("1.8", bar("split: { field: w, max: 1 }"))).singleElement().asString().startsWith("RCH-2029");
        assertThat(problems("1.8", bar("split: { field: w, wide: 1 }"))).singleElement().asString().startsWith("RCH-2011");
    }

    @Test
    void aChartThatFollowsALiveTableTakesNoLook() {
        String live = "{ id: c, kind: chart, type: line, rows: $.t, x: at, y: px, agg: last, last: { choices: [30s, 1m] }, ";
        assertThat(problems("1.8", live + "}")).isEmpty();
        assertThat(problems("1.8", live + "legend: top }")).singleElement().asString().startsWith("RCH-2023").contains("live");
        assertThat(problems("1.8", live + "labelDensity: 10 }")).singleElement().asString().startsWith("RCH-2023");
    }
}
