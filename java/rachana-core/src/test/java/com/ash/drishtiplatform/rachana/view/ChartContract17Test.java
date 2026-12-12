/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.rachana.model.ChartKeys;
import com.ash.drishtiplatform.rachana.model.PanelOptions;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Contract 1.7, a chart's four types and four keys (SPEC 2.15.8): found, stamped, and cut (never refused) for a painter of contract 1.6. */
class ChartContract17Test {

    private static PanelData.Measure m(String f) {
        return new PanelData.Measure(f, null, null, null);
    }

    private static ViewModel.PanelView panel(PanelData.DataChart c) {
        return new ViewModel.PanelView("c", "chart", null, null, null, null, false, null, c,
                null, false, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    private static PanelData.DataChart chart(String type, List<PanelData.Measure> y, List<PanelData.Measure> secondary, String split, String highlight, String tone, String selected) {
        return new PanelData.DataChart("c", type, "x", y, null, null, false, null, null, 0, 0, secondary, split, highlight, tone, selected);
    }

    @Test
    void theSchemaEnumIsTheCoreTypesAndTheFourOfLevel17() {
        List<String> all = new ArrayList<>(PanelOptions.CHART_TYPES);
        all.addAll(ChartKeys.TYPES);
        assertThat(ViewModelSchema.ENUMS.get("DataChart.type")).isEqualTo(all);
    }

    @Test
    void aChartOfTheEarlierTypesWithNoKeyIsNotContract17() {
        assertThat(chart("bar", List.of(m("a")), null, null, null, null, null).uses17()).isFalse();
        assertThat(Contract17.uses(List.of(panel(chart("heatmap", List.of(m("a")), null, null, null, null, null))))).isFalse();
    }

    @Test
    void eachNewTypeAndEachNewKeyIsFound() {
        for (String t : ChartKeys.TYPES) {
            assertThat(Contract17.uses(List.of(panel(chart(t, List.of(m("a")), null, null, null, null, null)))))
                    .as(t).isTrue();
        }
        assertThat(chart("bar", List.of(m("a")), List.of(m("b")), null, null, null, null).uses17()).isTrue();
        assertThat(chart("bar", List.of(m("a")), null, "r", null, null, null).uses17()).isTrue();
        assertThat(chart("bar", List.of(m("a")), null, null, "h", null, null).uses17()).isTrue();
        assertThat(chart("bar", List.of(m("a")), null, null, null, "t", null).uses17()).isTrue();
        assertThat(chart("bar", List.of(m("a")), null, null, null, null, "s").uses17()).isTrue();
    }

    @Test
    void theChartKeyIsToneByAndAToneWordIsNotAChartKey() {
        assertThat(ChartKeys.FIELD_KEYS).contains("toneBy").doesNotContain("tone");
        assertThat(com.ash.drishtiplatform.rachana.model.PanelKind.CHART.optional("1.7")).contains("toneBy").doesNotContain("tone");
    }

    @Test
    void aPainterOf16GetsABarOfTheFirstFigureAndNoKey() {
        PanelData.DataChart combo = chart("combo", List.of(m("a")), List.of(m("b")), "r", "h", "t", "s").forPainter16();
        assertThat(combo.type()).isEqualTo("bar");
        assertThat(combo.y()).containsExactly(m("a"));
        assertThat(combo.uses17()).isFalse();
        PanelData.DataChart funnel = chart("funnel", List.of(m("n")), null, null, null, null, null).forPainter16();
        assertThat(funnel.type()).isEqualTo("bar");
        assertThat(funnel.horizontal()).isTrue();
        PanelData.DataChart box = chart("box", List.of(m("lo"), m("q1"), m("med"), m("q3"), m("hi")), null, null, null, null, null).forPainter16();
        assertThat(box.y()).containsExactly(m("med"));
        PanelData.DataChart pie = chart("pie", List.of(m("a")), null, "r", null, "t", "s").forPainter16();
        assertThat(pie.type()).isEqualTo("pie");
        assertThat(pie.uses17()).isFalse();
        PanelData.DataChart same = chart("bar", List.of(m("a")), null, null, null, null, null);
        assertThat(same.forPainter16()).isSameAs(same);
    }

    @Test
    void thePanelIsCutAtAnyDepthAndTheViewIsStampedOnlyWhenItUsesThem() {
        ViewModel.PanelView p = panel(chart("combo", List.of(m("a")), List.of(m("b")), null, null, null, null));
        ViewModel.PanelView cut = Contract17.forPainter16(List.of(p)).get(0);
        assertThat(((PanelData.DataChart) cut.data()).type()).isEqualTo("bar");
        assertThat(Contract17.uses(List.of(cut))).isFalse();
        ViewModel used = new ViewModel(null, null, null, List.of(), List.of(p), List.of(), null, null, List.of(), List.of());
        ViewModel plain = new ViewModel(null, null, null, List.of(), List.of(cut), List.of(), null, null, List.of(), List.of());
        assertThat(used.contract()).isEqualTo("1.7");
        assertThat(plain.contract()).isNotEqualTo("1.7");
    }
}
