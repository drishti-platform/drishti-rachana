/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief;

import static org.junit.jupiter.api.Assertions.*;

import com.ash.drishtiplatform.rachana.brief.compose.Describe;
import com.ash.drishtiplatform.rachana.brief.offer.Offer;
import com.ash.drishtiplatform.rachana.parse.Json;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Describe is the inverse of compose: the line it writes composes back to the same panel (the conformance pair of C4 section 3). */
class DescribeTest {

    private static final Offer OFFER = Fixtures.worldEconomics();

    @SuppressWarnings("unchecked")
    private static List<Describe.Line> describe(String text) {
        return Describe.document(PlainOps.parse(text), OFFER);
    }

    /** Every panel the composer makes from every vector passage is described, and the description composes back to it: compose, describe, compose gives the same bytes. */
    @Test
    void composeDescribeComposeGivesTheSameBytes() throws Exception {
        int described = 0;
        int stated = 0;
        List<Path> files = new ArrayList<>();
        try (var s = Files.list(Fixtures.vectors())) {
            s.filter(x -> x.toString().endsWith(".passage.md")).sorted().forEach(files::add);
        }
        List<String> passages = new ArrayList<>();
        for (Path p : files) {
            passages.add(Files.readString(p, StandardCharsets.UTF_8));
        }
        passages.add(PassageServiceTest.PASSAGE);
        passages.add("---\nmodel: world-economics\n---\n# P\n- bar: GDP (USD bn) by Country, bottom 3\n- column: GDP (USD bn) by Region, sorted by Average growth asc\n"
                + "- table: GDP (USD bn) by Country, where Region in Asia, Europe and Income group is not High, top 5, sorted by Average growth desc\n"
                + "- scatter: GDP (USD bn) and Average growth by Country\n- gauge: Average growth\n- area: GDP (USD bn) by Year, where Year >= 2000 and Year <= 2020\n");
        for (String passage : passages) {
            var first = PassageServiceTest.compose(passage, "");
            if (first.text() == null) {
                continue;
            }
            String docModel = String.valueOf(PlainOps.parse(first.text()).get("model")).replaceAll("@.*$", "");
            for (Describe.Line l : describe(first.text())) {
                if (!l.ok()) {
                    assertEquals("RMK-812", l.code());
                    assertNotNull(l.reason());
                    stated++;
                    continue;
                }
                described++;
                assertTrue(l.ignored().isEmpty() || !l.ignored().contains("span"), "a composer-made panel keeps its default size: " + l);
                // the passage made only of the described lines composes to the same panels: with the document's model, or both when the line is of the other one
                String other = docModel.equals("world-economics") ? "region-economics" : "world-economics";
                var again = PassageServiceTest.compose("---\nmodel: " + docModel + "\n---\n# P\n" + l.paragraph() + "\n", "");
                if (again.text() == null || describe(again.text()).stream().noneMatch(x -> l.line().equals(x.line()))) {
                    again = PassageServiceTest.compose("---\nmodels: " + docModel + ", " + other + "\n---\n# P\n" + l.paragraph() + "\n", "");
                }
                assertNotNull(again.text(), l.toString());
                assertEquals(1, describe(again.text()).stream().filter(x -> x.line() != null && x.line().equals(l.line())).count(), l.line());
                assertEquals(l.digest(), digestOf(again.text()), "the paragraph digest is the one a compose records: " + l.line());
            }
        }
        assertTrue(described > 20, "described: " + described);
        assertTrue(described > stated * 2, "stated absences are the exception: " + stated);
    }

    @SuppressWarnings("unchecked")
    private static String digestOf(String text) {
        Map<String, Object> doc = PlainOps.parse(text);
        Map<String, Object> panel = (Map<String, Object>) ((List<Object>) ((Map<String, Object>) ((List<Object>) doc.get("pages")).get(0)).get("panels")).get(0);
        return (String) ((Map<String, Object>) ((Map<String, Object>) panel.get("doc")).get("passage")).get("digest");
    }

    @Test
    void theLinesAreTheFixedTemplates() {
        String text = PassageServiceTest.compose(PassageServiceTest.PASSAGE, "").text();
        List<String> lines = describe(text).stream().map(Describe.Line::line).toList();
        assertTrue(lines.contains("card: Average growth"), lines.toString());
        assertTrue(lines.contains("bar: GDP (USD bn) by Region, top 10"), lines.toString());
        assertTrue(lines.contains("line: GDP (USD bn) by Year split by Region as \"GDP over time\""), lines.toString());
        assertTrue(lines.stream().anyMatch(l -> l != null && l.startsWith("table: GDP (USD bn) and Average growth by Country and Income group, where Region is Asia")), lines.toString());
        assertTrue(lines.contains("Some words."), lines.toString());
    }

    @SuppressWarnings("unchecked")
    @Test
    void aSizeChangedOnTheCanvasIsStillDescribedAndSaidToBeTheCanvas() {
        Map<String, Object> doc = PlainOps.parse(PassageServiceTest.compose(PassageServiceTest.PASSAGE, "").text());
        Map<String, Object> panel = (Map<String, Object>) ((List<Object>) ((Map<String, Object>) ((List<Object>) doc.get("pages")).get(0)).get("panels")).get(1);
        panel.put("span", 4);
        Describe.Line l = Describe.panel(panel, "world-economics@1", OFFER);
        assertTrue(l.ok(), l.toString());
        assertEquals(List.of("span"), l.ignored());
    }

    @SuppressWarnings("unchecked")
    @Test
    void whatTheLineCannotSayIsAStatedAbsenceNeverAGuess() {
        Map<String, Object> doc = PlainOps.parse(PassageServiceTest.compose(PassageServiceTest.PASSAGE, "").text());
        Map<String, Object> base = (Map<String, Object>) ((List<Object>) ((Map<String, Object>) ((List<Object>) doc.get("pages")).get(0)).get("panels")).get(1);
        // a key the grammar does not have
        Map<String, Object> styled = new LinkedHashMap<>(base);
        styled.put("colors", List.of("red"));
        Describe.Line a = Describe.panel(styled, "world-economics@1", OFFER);
        assertFalse(a.ok());
        assertEquals("RMK-812", a.code());
        assertTrue(a.reason().contains("colors"), a.reason());
        // a name the Offer no longer has
        Map<String, Object> gone = (Map<String, Object>) Json.read(Json.write(base));
        ((List<Object>) ((Map<String, Object>) gone.get("wells")).get("axis")).set(0, "world.retired_field");
        Describe.Line b = Describe.panel(gone, "world-economics@1", OFFER);
        assertFalse(b.ok());
        assertTrue(b.reason().contains("world.retired_field") && b.reason().contains("not in your Offer"), b.reason());
        // a kind the grammar has no word for
        Map<String, Object> other = new LinkedHashMap<>(base);
        other.put("kind", "sparkline");
        assertFalse(Describe.panel(other, "world-economics@1", OFFER).ok());
        // a title with a quote cannot be written
        Map<String, Object> quoted = new LinkedHashMap<>(base);
        quoted.put("title", "the \"big\" one");
        assertFalse(Describe.panel(quoted, "world-economics@1", OFFER).ok());
    }

    @Test
    void theServiceDescribesATextAndStatesAnUnreadableOne() {
        String text = PassageServiceTest.compose(PassageServiceTest.PASSAGE, "").text();
        var lines = com.ash.drishtiplatform.rachana.brief.answer.PassageService.describe(text, OFFER);
        assertTrue(lines.size() >= 5 && lines.stream().allMatch(Describe.Line::ok), lines.toString());
        var bad = com.ash.drishtiplatform.rachana.brief.answer.PassageService.describe("rachana: 1.7\n  bad: [\n", OFFER);
        assertEquals(1, bad.size());
        assertEquals("RMK-813", bad.get(0).code());
    }
}
