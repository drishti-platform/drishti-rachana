/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.rachana.model.GridKeys;
import com.ash.drishtiplatform.rachana.model.PanelKind;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The layout words of a grid or live panel (SPEC 2.15.11): found, stamped, and cut (never refused) for a painter of contract 1.6. */
class GridLayout17Test {

    private static ViewModel.PanelView panel(PanelData.Grid g) {
        return new ViewModel.PanelView("g", "grid", null, null, null, null, false, null, g,
                null, false, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    private static PanelData.GridColumn plain() {
        return new PanelData.GridColumn("a", null, null, null, 0, null, null, false, false);
    }

    private static PanelData.Grid grid(PanelData.GridColumn c, boolean rowNumbers, String dir) {
        return new PanelData.Grid("g", List.of(c), null, null, null, true, null, null, rowNumbers, false, false, null, null, false, null, dir);
    }

    @Test
    void aGridWithNoLayoutWordIsNotContract17() {
        assertThat(grid(plain(), false, null).uses17()).isFalse();
        assertThat(Contract17.uses(List.of(panel(grid(plain(), false, null))))).isFalse();
    }

    @Test
    void eachLayoutWordIsFound() {
        assertThat(grid(plain(), true, null).uses17()).isTrue();
        assertThat(grid(plain(), false, "rtl").uses17()).isTrue();
        PanelData.GridColumn moved = new PanelData.GridColumn("a", null, null, null, 0, null, null, false, false, null, null, Boolean.FALSE, false, false, null, null);
        assertThat(moved.uses17()).isTrue();
        assertThat(grid(moved, false, null).uses17()).isTrue();
        assertThat(Contract17.uses(List.of(panel(grid(moved, false, null))))).isTrue();
        assertThat(new PanelData.GridPivot(List.of("a"), List.of("b"), List.of(), null, null, false, "before").uses17()).isTrue();
    }

    @Test
    void aPainterOfContract16GetsNoneOfThemAndNothingIsRefused() {
        PanelData.GridColumn col = new PanelData.GridColumn("a", null, null, null, 0, null, null, false, true, "G", "open", Boolean.FALSE, true, true, "n", "h");
        PanelData.Grid g = new PanelData.Grid("g", List.of(col), null, null, new PanelData.GridPivot(List.of("a"), List.of("b"), List.of(), null, null, false, "after"), true, null, "client",
                true, true, true, List.of("rows"), List.of("columns"), true, "top", "rtl");
        PanelData.Grid cut = g.forPainter16();
        assertThat(cut.uses17()).isFalse();
        assertThat(cut.rowModel()).isEqualTo("client");
        assertThat(cut.columns().get(0)).isEqualTo(plainBar());
        assertThat(cut.pivot().columnTotals()).isNull();
    }

    private static PanelData.GridColumn plainBar() {
        return new PanelData.GridColumn("a", null, null, null, 0, null, null, false, true);
    }

    @Test
    void theClosedListsAreTheGridsOwnWords() {
        assertThat(GridKeys.STATUS_PANELS).containsExactly("rows", "selected", "filtered");
        assertThat(GridKeys.SIDE_PANES).containsExactly("columns", "filters");
        assertThat(GridKeys.sidePanes(Boolean.TRUE)).containsExactly("columns", "filters");
        assertThat(GridKeys.problem("sideBar", List.of("columns", "nope"))).isPresent();
        assertThat(GridKeys.problem("sideBar", Boolean.TRUE)).isEmpty();
        assertThat(GridKeys.problem("grandTotalRow", "middle")).isPresent();
        assertThat(GridKeys.problem("dir", "auto")).isEmpty();
        assertThat(GridKeys.columnProblems(Map.of("movable", true))).isNotEmpty();
        assertThat(GridKeys.columnProblems(Map.of("movable", false, "group", "G"))).isEmpty();
        assertThat(PanelKind.GRID.since("rowNumbers")).isEqualTo("1.7");
        assertThat(PanelKind.LIVE.since("dir")).isEqualTo("1.7");
        assertThat(PanelKind.TABLE.accepts("rowNumbers")).isFalse();
    }
}
