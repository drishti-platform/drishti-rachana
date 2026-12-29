/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.rachana.model.GridKeys;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Contract 1.9 (language level 1.9, SPEC 2.17): the clearer names of seven grid words, and the cut that gives a painter of 1.7 or 1.8 the names of 1.7. */
class Contract19Test {

    private static ViewModel.PanelView panel(PanelData.Grid g) {
        return new ViewModel.PanelView("g", "grid", null, null, null, null, false, null, g,
                null, false, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    private static List<String> components(Class<?> record) {
        return Arrays.stream(record.getRecordComponents()).map(java.lang.reflect.RecordComponent::getName).toList();
    }

    @Test
    void theViewRecordsCarryBothSpellingsOfEachPairOfTheOneList() {
        for (Map.Entry<String, String> e : GridKeys.RENAMED_19.entrySet()) {
            Class<?> owner = GridKeys.COLUMN_KEYS.contains(e.getKey()) ? PanelData.GridColumn.class : PanelData.Grid.class;
            assertThat(components(owner)).as(e.getKey() + " and " + e.getValue()).contains(e.getKey(), e.getValue());
        }
        assertThat(GridKeys.RENAMED_19).hasSize(7);
        assertThat(GridKeys.COLUMN_KEYS_19.size() + GridKeys.PANEL_KEYS_19.size()).isEqualTo(7);
        GridKeys.RENAMED_19.forEach((old, now) -> assertThat(GridKeys.earlier(now)).isEqualTo(old));
    }

    @Test
    void aGridWithTheNamesOf19IsStamped19AndTheCutGivesTheNamesOf17() {
        PanelData.GridColumn col = new PanelData.GridColumn("a", null, null, null, 0, null, null, false, false, "G", null, null, false, false, null, null, "open", true, true);
        PanelData.Grid g = new PanelData.Grid("g", List.of(col), List.of("a"), null, null, true, null, null, false, false, false, null, null, false, null, null,
                true, List.of("rows"), List.of("columns"), "top");
        assertThat(g.uses19()).isTrue();
        ViewModel used = new ViewModel(null, null, null, List.of(), List.of(panel(g)), List.of(), null, null, List.of(), List.of());
        assertThat(used.contract()).isEqualTo("1.9");
        PanelData.Grid cut = (PanelData.Grid) Contract19.forPainter18(List.of(panel(g))).get(0).data();
        PanelData.GridColumn written17 = new PanelData.GridColumn("a", null, null, null, 0, null, null, false, false, "G", "open", null, true, true, null, null);
        PanelData.Grid expected17 = new PanelData.Grid("g", List.of(written17), List.of("a"), null, null, true, null, null, false, true, false, List.of("rows"), List.of("columns"), false, "top", null);
        assertThat(cut).isEqualTo(expected17);
        assertThat(cut.uses19()).isFalse();
        assertThat(new ViewModel(null, null, null, List.of(), List.of(panel(cut)), List.of(), null, null, List.of(), List.of()).contract()).isEqualTo("1.7");
        assertThat(cut.forPainter16().uses17()).isFalse();
    }

    @Test
    void aGridWithoutTheNamesOf19IsLeftAsItIs() {
        PanelData.Grid g = new PanelData.Grid("g", List.of(), null, null, null, true, null, null, true, false, false, null, null, false, null, null);
        assertThat(g.uses19()).isFalse();
        assertThat(Contract19.forPainter18(List.of(panel(g))).get(0).data()).isSameAs(g);
    }
}
