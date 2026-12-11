/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Contract 1.7, a panel's interact and asOf: found at any depth, stamped, and cut (never refused) for a painter of contract 1.6. */
class Contract17Test {

    private static ViewModel.PanelView panel(String id, Map<String, Object> interact, String asOf) {
        return new ViewModel.PanelView(id, "grid", null, null, null, null, false, null, new PanelData.Grid("d", List.of(), List.of(), List.of(), null, true, null),
                null, false, null, null, null, null, null, null, null, null, null, null, null, null, null, null).withInteract(interact).withAsOf(asOf);
    }

    @Test
    void aPanelWithEitherIsFoundAndOneWithoutIsNot() {
        assertThat(Contract17.uses(List.of(panel("a", null, null)))).isFalse();
        assertThat(Contract17.uses(List.of(panel("a", Map.of("as", "filter"), null)))).isTrue();
        assertThat(Contract17.uses(List.of(panel("a", null, "follow")))).isTrue();
    }

    @Test
    void aGroupHoldingOneIsFound() {
        ViewModel.PanelView group = new ViewModel.PanelView("g", "group", null, null, null, null, false, null,
                new PanelData.Group("stack", List.of(new PanelData.GroupItem(null, List.of(panel("a", Map.of("as", "none"), null)))), 0),
                null, false, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
        assertThat(Contract17.uses(List.of(group))).isTrue();
        ViewModel.PanelView cut = Contract17.forPainter16(List.of(group)).get(0);
        assertThat(Contract17.uses(List.of(cut))).isFalse();
    }

    @Test
    void aPainterOf16GetsThePanelWithoutThem() {
        ViewModel.PanelView cut = Contract17.forPainter16(List.of(panel("a", Map.of("as", "filter"), "2026-12-01").withEntry("trades"))).get(0);
        assertThat(cut.interact()).isNull();
        assertThat(cut.asOf()).isNull();
        assertThat(cut.entry()).isNull();
        List<ViewModel.PanelView> same = List.of(panel("b", null, null));
        assertThat(Contract17.forPainter16(same)).isSameAs(same);
    }

    @Test
    void theBaseEntryIsWrittenAndCutWithTheOthers() {
        ViewModel.PanelView p = panel("a", Map.of("as", "filter"), null).withEntry("trades");
        assertThat(p.entry()).isEqualTo("trades");
        assertThat(Contract17.uses(List.of(p))).isTrue();
        assertThat(Contract17.forPainter16(List.of(p)).get(0).entry()).isNull();
    }

    @Test
    void theViewIsStampedOnlyWhenItUsesThem() {
        ViewModel plain = new ViewModel(null, null, null, List.of(), List.of(panel("a", null, null)), List.of(), null, null, List.of(), List.of());
        ViewModel linked = new ViewModel(null, null, null, List.of(), List.of(panel("a", Map.of("as", "filter"), null)), List.of(), null, null, List.of(), List.of());
        assertThat(plain.contract()).isNotEqualTo("1.7");
        assertThat(linked.contract()).isEqualTo("1.7");
        assertThat(linked.withPanels(Contract17.forPainter16(linked.panels())).withStamp(ViewModel.CONTRACT).contract()).isNotEqualTo("1.7");
    }

    private static ViewModel.ControlView control(String id, String page) {
        return new ViewModel.ControlView(id, "dropdown", id, "strip", null, null, List.of(), "", null, false, false, null, null, null, false, List.of(), false, null, page);
    }

    @Test
    void aControlOfOnePageIsStampedAndCutForAPainterOf16() {
        ViewModel.ControlView one = control("a", "overview");
        ViewModel.ControlView all = control("b", null);
        assertThat(Contract17.usesControls(List.of(all))).isFalse();
        assertThat(Contract17.usesControls(List.of(all, one))).isTrue();
        List<ViewModel.ControlView> cut = Contract17.controlsForPainter16(List.of(all, one));
        assertThat(cut).extracting(ViewModel.ControlView::page).containsOnlyNulls();
        assertThat(cut).extracting(ViewModel.ControlView::id).containsExactly("b", "a");
        ViewModel plain = new ViewModel(null, null, null, List.of(), List.of(panel("a", null, null)), List.of(), null, null, List.of(all), List.of());
        ViewModel paged = new ViewModel(null, null, null, List.of(), List.of(panel("a", null, null)), List.of(), null, null, List.of(one), List.of());
        assertThat(plain.contract()).isNotEqualTo("1.7");
        assertThat(paged.contract()).isEqualTo("1.7");
        assertThat(paged.withControls(cut, List.of()).withStamp(ViewModel.CONTRACT).contract()).isNotEqualTo("1.7");
        assertThat(ViewJson.write(paged)).contains("\"page\":\"overview\"");
        assertThat(ViewJson.write(plain)).doesNotContain("\"page\"");
    }
}
