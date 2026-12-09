/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A host's marks (from its modules' declarations): the figure shows the words in tone uc, a hidden one is left out, the rest is untouched. */
class FigureMarksTest {

    private static Sutra thing(String kind) {
        return new Sutra("thing", 1, null, new Match(kind, null, 10), null,
                List.of(new StripItem("A", "$.A", "compact", null, true, null), new StripItem("C", "$.C", null, null, false, null),
                        new StripItem("D", "$.D", null, null, false, null)),
                List.of(new Panel("t", PanelKind.TABLE, "T", null, null, null, false,
                                List.of(new Column("B", "@.B", "compact", "sign", true, false), new Column("E", "@.E", null, null, false, false)), null,
                                Map.of("rows", "$.ROWS"), null),
                        new Panel("gone", PanelKind.KV, "G", null, null, null, false, List.of(), null, Map.of(), null),
                        new Panel("shown", PanelKind.KV, "S", null, null, null, false, List.of(new Column("X", "$.X", null, null, false, false)), null,
                                Map.of(), null)),
                Map.of(), null);
    }

    @Test
    void aMarkedFigureShowsTheWordsAndAHiddenOneIsLeftOut() {
        FigureMarks m = FigureMarks.of(List.of(
                new FigureMarks.Mark("a", false, List.of(new FigureMarks.Place("thing", List.of("$.A", "@.B"), List.of("shown")))),
                new FigureMarks.Mark("b", true, List.of(new FigureMarks.Place("thing", List.of("$.C"), List.of("gone"))))));
        Sutra shown = m.apply(thing("thing"));
        assertEquals(List.of("A", "D"), shown.strip().stream().map(StripItem::label).toList());
        assertEquals("'Under construction'", shown.strip().get(0).bind());
        assertEquals("uc", shown.strip().get(0).tone());
        assertEquals(List.of("t", "shown"), shown.panels().stream().map(Panel::id).toList());
        assertEquals("'Under construction'", shown.panels().get(0).columns().get(0).bind());
        assertEquals("@.E", shown.panels().get(0).columns().get(1).bind());
        assertEquals("uc", shown.panels().get(1).columns().get(0).tone());
    }

    @Test
    void aSutraOfAnotherKindOrNoMarksIsReturnedAsItIs() {
        FigureMarks m = FigureMarks.of(List.of(new FigureMarks.Mark("a", false, List.of(new FigureMarks.Place("thing", List.of("$.A"), List.of())))));
        Sutra other = thing("other");
        assertSame(other, m.apply(other));
        assertSame(other, FigureMarks.none().apply(other));
        assertEquals(1, m.and(FigureMarks.none()).marks().size());
        assertEquals(2, m.and(m).marks().size());
    }
}
