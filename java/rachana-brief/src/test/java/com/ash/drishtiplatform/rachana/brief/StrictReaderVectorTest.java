/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief;

import static org.junit.jupiter.api.Assertions.*;

import com.ash.drishtiplatform.rachana.brief.offer.Offer;
import com.ash.drishtiplatform.rachana.brief.offer.OfferVocabulary;
import com.ash.drishtiplatform.rachana.brief.read.StrictReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * The conformance vectors of the strict reader: {@code vectors/strict/offer.json} (the Offer), and for each {@code NAME.passage.md} the
 * {@code NAME.brief.json} it must read to, byte for byte. A second implementation passes the same files. Goldens are written with
 * {@code -Drachana.vectors.write=true}, never by hand.
 */
class StrictReaderVectorTest {

    private static Offer offer() throws Exception {
        Path file = Fixtures.vectors().resolve("offer.json");
        String text = Fixtures.golden(file, Canon.json(Fixtures.worldEconomics()) + "\n");
        return Offer.fromMap(Fixtures.readMap(text));
    }

    private static List<Path> passages() throws Exception {
        try (Stream<Path> s = Files.list(Fixtures.vectors())) {
            return s.filter(p -> p.getFileName().toString().endsWith(".passage.md")).sorted().toList();
        }
    }

    @Test
    void everyPassageReadsToItsGoldenBytes() throws Exception {
        Offer offer = offer();
        List<Path> all = passages();
        assertTrue(all.size() >= 8, "the vectors are there: " + all.size());
        for (Path p : all) {
            String name = p.getFileName().toString().replace(".passage.md", "");
            String passage = Files.readString(p, StandardCharsets.UTF_8);
            Brief brief = StrictReader.read(passage, OfferVocabulary.of(offer));
            String actual = Canon.json(brief) + "\n";
            String golden = Fixtures.golden(p.resolveSibling(name + ".brief.json"), actual);
            assertEquals(golden, actual, name);
            assertEquals(actual, Canon.json(StrictReader.read(passage, OfferVocabulary.of(offer))) + "\n", name + ": same bytes twice");
            assertEquals(brief.digest(), Canon.digest(Fixtures.readMap(golden)), name + ": the digest is of the text without it");
            var errors = ContractsTest.schema("brief-2.schema.json").validate(Fixtures.readMap(golden));
            assertTrue(errors.isEmpty(), name + ": " + errors);
            checkInvariants(name, passage, brief, offer);
        }
    }

    /** Whatever the passage says: every id is the Offer's or a question holds the words; values are the passage's; ids are unique; nothing silent. */
    private static void checkInvariants(String name, String passage, Brief brief, Offer offer) {
        Set<String> ids = offer.ids();
        String squashed = passage.replaceAll("\\s+", " ");
        Set<String> intentIds = new HashSet<>();
        for (Brief.Intent i : brief.intents()) {
            assertTrue(intentIds.add(i.id()), name + ": duplicate intent id " + i.id());
            i.measures().forEach(m -> assertTrue(m == null || ids.contains(m), name + ": " + m + " not in the Offer"));
            i.fields().forEach(f -> assertTrue(f.ref() == null || ids.contains(f.ref()), name + ": " + f.ref()));
            i.filters().forEach(f -> {
                assertTrue(f.field() == null || ids.contains(f.field()), name + ": " + f.field());
                f.values().forEach(v -> assertTrue(squashed.contains(v), name + ": value " + v + " is not in the passage"));
            });
            if (i.fragment() != null && i.fragment().ref() != null) {
                assertTrue(ids.contains(i.fragment().ref()), name + ": " + i.fragment().ref());
            }
            if (i.order() != null) {
                assertTrue(i.order().by() == null || ids.contains(i.order().by()), name + ": " + i.order().by());
            }
            assertTrue(i.source() != null && i.source().paragraph() > 0, name + ": every intent names its paragraph");
        }
        brief.models().forEach(m -> assertTrue(m == null || ids.contains(m), name + ": " + m));
        brief.controls().forEach(c -> assertTrue(c.field() == null || ids.contains(c.field()), name + ": " + c.field()));
        brief.questions().forEach(q -> {
            assertTrue(q.candidates().size() <= 3, name);
            assertNotNull(q.code(), name + ": every question carries its code");
            assertTrue(RmkCodes.ALL.containsKey(q.code()), name);
            if (q.slot() != null) {
                Brief.Intent in = brief.intents().stream().filter(x -> x.id().equals(q.intent())).findFirst().orElse(null);
                if (in != null) {
                    String[] sl = q.slot().split(":");
                    int k = sl.length > 1 ? Integer.parseInt(sl[1]) : 0;
                    switch (sl[0]) {
                        case "measure" -> assertNull(in.measures().get(k), name + ": " + q.id());
                        case "field" -> assertNull(in.fields().get(k).ref(), name + ": " + q.id());
                        case "filter" -> assertNull(in.filters().get(k).field(), name + ": " + q.id());
                        case "order" -> assertNull(in.order().by(), name + ": " + q.id());
                        case "fragment" -> assertNull(in.fragment().ref(), name + ": " + q.id());
                        default -> fail(name + ": slot " + q.slot());
                    }
                }
            }
            assertTrue(intentIds.contains(q.intent()) || q.intent().equals("front") || q.intent().startsWith("control-"), name + ": question of " + q.intent());
            q.candidates().forEach(c -> assertTrue(ids.contains(c.id()), name + ": candidate " + c.id()));
        });
        brief.findings().forEach(f -> assertTrue(com.ash.drishtiplatform.rachana.brief.RmkCodes.ALL.containsKey(f.code()), name + ": " + f.code()));
    }

    @Test
    void aTieOrAnUnknownNameIsAQuestionNeverAGuess() throws Exception {
        Offer offer = offer();
        Brief b = StrictReader.read("# P\n- card: Population\n- card: Banana\n- bar: GDP (USD bn) by Region, top 5\n", OfferVocabulary.of(offer));
        assertEquals(2, b.questions().size());
        assertEquals("RMK-804", b.findings().get(0).code());
        assertEquals(2, b.questions().get(0).candidates().size(), "both models offer Population: two candidates, none chosen");
        assertEquals(java.util.Arrays.asList((String) null), b.intents().get(0).measures(), "the place stays open: a question holds it");
        assertEquals("measure:0", b.questions().get(0).slot());
        assertEquals("RMK-805", b.findings().get(1).code());
        assertEquals(List.of(), b.questions().get(1).candidates(), "no fuzzy search in the strict form");
        assertEquals(5, b.intents().get(2).top());
        assertEquals("ranking", b.intents().get(2).want().shape());
    }

    @Test
    void theLongestOfferedNameWinsEvenWithByInsideIt() throws Exception {
        Brief b = StrictReader.read("- bar: Loans by sector and size by Region\n", OfferVocabulary.of(offer()));
        Brief.Intent i = b.intents().get(0);
        assertEquals(1, i.measures().size());
        assertEquals(1, i.fields().size());
        assertTrue(b.questions().isEmpty(), b.questions().toString());
    }

    @Test
    void idsStayWhenAnotherParagraphChanges() throws Exception {
        var v = OfferVocabulary.of(offer());
        String a = "# P\n- bar: GDP (USD bn) by Region\n- card: Average growth\n- table: GDP (USD bn) by Country\n";
        String b = "# P\n- bar: GDP (USD bn) by Region\nA new sentence between.\n- card: Average growth\n- table: GDP (USD bn) by Country, top 5\n";
        List<String> ia = StrictReader.read(a, v).intents().stream().map(Brief.Intent::id).toList();
        List<String> ib = StrictReader.read(b, v).intents().stream().map(Brief.Intent::id).filter(id -> !id.startsWith("a-new")).toList();
        assertEquals(ia, ib);
        assertNotEquals(StrictReader.read(a, v).digest(), StrictReader.read(b, v).digest());
    }
}
