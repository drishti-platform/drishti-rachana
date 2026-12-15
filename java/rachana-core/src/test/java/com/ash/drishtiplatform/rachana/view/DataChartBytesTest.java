/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * A chart that writes none of the looks of contract 1.8 (SPEC 2.16.5) serialises exactly as before them: the eight new components are null, and a null is left out, so an
 * old ViewModel stays byte-identical (the conformance suite checks every 1.7 case the same way, from the files).
 */
class DataChartBytesTest {

    private static PanelData.Measure m(String f) {
        return new PanelData.Measure(f, "sum", null, null);
    }

    @Test
    void aChartOfContract17WritesNoneOfTheLooks() {
        PanelData.DataChart c = new PanelData.DataChart("c", "bar", "g", List.of(m("v")), "w", null, true, "X", "Y", 0, 10, null, "s", "h", "t", "sel", null, true, false);
        assertThat(String.valueOf(ViewJson.tree(c))).isEqualTo("{dataset=c, type=bar, x=g, y=[{field=v, agg=sum}], by=w, horizontal=true, xLabel=X, yLabel=Y, limit=10, split=s, "
                + "highlight=h, toneBy=t, selected=sel, labels=true}");
    }

    @Test
    void theLooksOfContract18AreWrittenOnlyWhenGiven() {
        PanelData.DataChart c = new PanelData.DataChart("c", "bar", "g", List.of(m("v")), null, null, false, null, null, 0, 0, null, "s", null, null, null, null, false, false, null, null, 0,
                25, "inside", null, "top", Map.of("min", 0L), Map.of("rotate", 45), Map.of("v", "accent"), Map.of("columns", 3));
        assertThat(String.valueOf(ViewJson.tree(c))).contains("labelDensity=25", "labelPosition=inside", "legend=top", "valueAxis={min=0}", "categoryAxis={rotate=45}", "tones={v=accent}",
                "multiples={columns=3}").doesNotContain("labelStyle");
        assertThat(String.valueOf(ViewJson.tree(c.forPainter17()))).doesNotContain("labelDensity", "valueAxis", "tones", "multiples");
    }
}
