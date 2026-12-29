/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Contract 1.8 (SPEC 2.16.5): a map's drill, a box's outliers and count, a live chart's bucket: found, stamped, and cut (never refused) for a painter of contract 1.7. */
class Contract18Test {

    private static PanelData.Measure m(String f) {
        return new PanelData.Measure(f, null, null, null);
    }

    private static ViewModel.PanelView panel(String kind, PanelData d) {
        return new ViewModel.PanelView("p", kind, null, null, null, null, false, null, d,
                null, false, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    private static PanelData.DataChart chart(String type, String outliers, String count, long bucketMs) {
        return new PanelData.DataChart("c", type, "x", List.of(m("a")), null, null, false, null, null, 0, 0, null, null, null, null, null, null, false, false, outliers, count, bucketMs);
    }

    private static PanelData.GeoMap map(boolean drill) {
        return new PanelData.GeoMap("world", "AUS", null, null, null, null, null, drill);
    }

    @Test
    void eachWordOfContract18IsFoundAndNothingElseIs() {
        assertThat(chart("box", "o", null, 0).uses18()).isTrue();
        assertThat(chart("box", null, "n", 0).uses18()).isTrue();
        assertThat(chart("line", null, null, 5_000).uses18()).isTrue();
        assertThat(chart("bar", null, null, 0).uses18()).isFalse();
        assertThat(Contract18.uses(List.of(panel("map", map(true))))).isTrue();
        assertThat(Contract18.uses(List.of(panel("map", map(false))))).isFalse();
    }

    @Test
    void aPainterOf17GetsNoRegionShadeItemsOfADrillMap() {
        PanelData.GeoShade shade = new PanelData.GeoShade("GDP", null, List.of(new PanelData.ShadeItem("AUS", 1, "1"), new PanelData.ShadeItem("AU-NSW", 2, "2")), null);
        ViewModel.PanelView drill = panel("map", new PanelData.GeoMap("world", null, null, null, shade, null, null, true));
        PanelData.GeoMap cut = (PanelData.GeoMap) Contract18.forPainter17(List.of(drill)).get(0).data();
        assertThat(cut.drill()).isFalse();
        assertThat(cut.shade().items()).extracting(PanelData.ShadeItem::code).containsExactly("AUS");
    }

    @Test
    void theStampIs18OnlyWhenAWordIsUsedAndAPainterOf17GetsTheViewCut() {
        ViewModel.PanelView drill = panel("map", map(true));
        ViewModel used = new ViewModel(null, null, null, List.of(), List.of(drill), List.of(), null, null, List.of(), List.of());
        assertThat(used.contract()).isEqualTo("1.8");
        ViewModel.PanelView cut = Contract18.forPainter17(List.of(drill)).get(0);
        assertThat(((PanelData.GeoMap) cut.data()).drill()).isFalse();
        ViewModel plain = new ViewModel(null, null, null, List.of(), List.of(cut), List.of(), null, null, List.of(), List.of());
        assertThat(plain.contract()).isNotEqualTo("1.8");
        assertThat(ViewModel.NEWEST).isEqualTo("1.12");
    }

    @Test
    void aChartIsCutToTheRowsItWasGivenAndTheOtherWordsStay() {
        PanelData.DataChart box = new PanelData.DataChart("c", "box", "x", List.of(m("lo"), m("q1"), m("med"), m("q3"), m("hi")), null, null, false, null, null, 0, 0,
                null, null, null, "tone", null, null, true, false, "beyond", "n", 0);
        PanelData.DataChart cut = box.forPainter17();
        assertThat(cut.outliers()).isNull();
        assertThat(cut.count()).isNull();
        assertThat(cut.toneBy()).isEqualTo("tone");
        assertThat(cut.labels()).isTrue();
        assertThat(cut.y()).hasSize(5);
        assertThat(cut.type()).isEqualTo("box");
        assertThat(chart("line", null, null, 5_000).forPainter17().bucketMs()).isZero();
        PanelData.DataChart plain = chart("bar", null, null, 0);
        assertThat(plain.forPainter17()).isSameAs(plain);
    }

    @Test
    void aWordInATabIsFoundAndCutAtAnyDepth() {
        ViewModel.PanelView inner = panel("map", map(true));
        ViewModel.PanelView tabs = panel("tabs", new PanelData.Tabs("tabs", List.of(new PanelData.Tab("t", null, List.of(inner), null))));
        assertThat(Contract18.uses(List.of(tabs))).isTrue();
        assertThat(Contract18.uses(Contract18.forPainter17(List.of(tabs)))).isFalse();
    }

    private static PanelData.DataChart looks(String legend, java.util.Map<String, String> tones) {
        return new PanelData.DataChart("c", "bar", "x", List.of(m("a")), null, null, false, null, null, 0, 0, null, "w", null, null, null, null, false, false, null, null, 0,
                null, null, null, legend, null, null, tones, null);
    }

    @Test
    void theLooksAreWordsOfContract18AndAPainterOf17GetsTheChartWithoutThem() {
        PanelData.DataChart c = looks("top", java.util.Map.of("a", "accent"));
        assertThat(c.uses18()).isTrue();
        assertThat(looks(null, null).uses18()).isFalse();
        PanelData.DataChart cut = c.forPainter17();
        assertThat(cut.uses18()).isFalse();
        assertThat(cut.legend()).isNull();
        assertThat(cut.tones()).isNull();
        assertThat(cut.split()).isEqualTo("w");                    // a split written as a mapping keeps its field for a painter of 1.7
    }
}
