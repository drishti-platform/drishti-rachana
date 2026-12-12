/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.rachana.view.ViewModel.Cell;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Contract 1.7, the report words (SPEC 2.15.9): found, stamped, and cut (never refused) for a painter of contract 1.6. */
class ReportContract17Test {

    private static ViewModel.PanelView panel(PanelData d) {
        return new ViewModel.PanelView("p", "x", null, null, null, null, false, null, d,
                null, false, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    private static PanelData.Table table(Cell c) {
        return new PanelData.Table(List.of("A"), List.of(true), List.of(new PanelData.Row(List.of(c), false, null)), null, null, true, null, null, null, null, null);
    }

    @Test
    void aPlainCellMetricAndGaugeAreNotContract17() {
        assertThat(Contract17.uses(List.of(panel(table(Cell.of("A", "1")))))).isFalse();
        assertThat(Contract17.uses(List.of(panel(new PanelData.Metric(Cell.of(null, "1"), null, null, null))))).isFalse();
        assertThat(Contract17.uses(List.of(panel(new PanelData.Gauge(1, 2, "50%", null))))).isFalse();
    }

    @Test
    void eachWordIsFound() {
        Cell plain = Cell.of("A", "1");
        assertThat(Contract17.uses(List.of(panel(table(plain.with17(0.5, null, null)))))).isTrue();
        assertThat(Contract17.uses(List.of(panel(table(plain.with17(null, 0.0, null)))))).isTrue();
        assertThat(Contract17.uses(List.of(panel(table(plain.with17(null, null, "trend-up")))))).isTrue();
        assertThat(Contract17.uses(List.of(panel(new PanelData.Metric(plain, null, null, null, null, null, null, List.of(1.0, 2.0)))))).isTrue();
        assertThat(Contract17.uses(List.of(panel(new PanelData.Gauge(1, 2, "50%", null, null, null, null, 0.0, null))))).isTrue();
        assertThat(Contract17.uses(List.of(panel(new PanelData.Gauge(1, 2, "50%", null, null, null, null, null, "warn"))))).isTrue();
    }

    @Test
    void aPainterOf16GetsTheSameFiguresWithoutTheWords() {
        Cell c = Cell.of("A", "1").with17(0.5, 0.25, "trend-up");
        ViewModel.PanelView t = Contract17.forPainter16(List.of(panel(table(c)))).get(0);
        Cell cut = ((PanelData.Table) t.data()).rows().get(0).cells().get(0);
        assertThat(cut.uses17()).isFalse();
        assertThat(cut.text()).isEqualTo("1");
        PanelData.Metric m = (PanelData.Metric) Contract17.forPainter16(List.of(panel(new PanelData.Metric(c, null, null, null, null, null, null, List.of(1.0, 2.0))))).get(0).data();
        assertThat(m.spark()).isNull();
        PanelData.Gauge g = (PanelData.Gauge) Contract17.forPainter16(List.of(panel(new PanelData.Gauge(1, 2, "50%", null, null, null, null, 0.0, "warn")))).get(0).data();
        assertThat(g.uses17()).isFalse();
        assertThat(g.text()).isEqualTo("50%");
        assertThat(Contract17.uses(List.of(t))).isFalse();
    }
}
