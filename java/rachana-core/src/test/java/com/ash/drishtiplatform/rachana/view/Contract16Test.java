/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Contract 1.6, a grid's row model: found at any depth, and cut (never refused) for a painter of contract 1.5. */
class Contract16Test {

    private static ViewModel.PanelView grid(String id, String rowModel) {
        return new ViewModel.PanelView(id, "grid", null, null, null, null, false, null, new PanelData.Grid("d", List.of(), List.of(), List.of(), null, true, null, rowModel),
                null, false, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    @Test
    void aGridWithARowModelIsFoundAndAGridWithoutIsNot() {
        assertThat(Contract16.uses(List.of(grid("a", null)))).isFalse();
        assertThat(Contract16.uses(List.of(grid("a", "client")))).isTrue();
    }

    @Test
    void theOldConstructorMeansNoRowModel() {
        assertThat(new PanelData.Grid("d", List.of(), List.of(), List.of(), null, true, null).rowModel()).isNull();
    }

    @Test
    void aPainterOf15GetsTheGridWithoutIt() {
        List<ViewModel.PanelView> cut = Contract16.forPainter15(List.of(grid("a", "columnar")));
        assertThat(((PanelData.Grid) cut.get(0).data()).rowModel()).isNull();
        assertThat(Contract16.uses(cut)).isFalse();
        List<ViewModel.PanelView> same = List.of(grid("b", null));
        assertThat(Contract16.forPainter15(same)).isSameAs(same);
    }
}
