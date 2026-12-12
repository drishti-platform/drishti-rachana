/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief;

import static org.junit.jupiter.api.Assertions.*;

import com.ash.drishtiplatform.rachana.brief.bind.Binder;
import com.ash.drishtiplatform.rachana.brief.bind.Bound;
import com.ash.drishtiplatform.rachana.brief.bind.Guard;
import com.ash.drishtiplatform.rachana.brief.bind.OfferIndex;
import com.ash.drishtiplatform.rachana.brief.bind.Row;
import com.ash.drishtiplatform.rachana.brief.compose.Composer;
import com.ash.drishtiplatform.rachana.brief.compose.Composition;
import com.ash.drishtiplatform.rachana.brief.offer.Offer;
import com.ash.drishtiplatform.rachana.brief.offer.OfferVocabulary;
import com.ash.drishtiplatform.rachana.brief.plan.Plan;
import com.ash.drishtiplatform.rachana.brief.read.StrictReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The two release bars of the pipeline (C4 section 7): bindings outside the Offer: zero; silent inferred bindings: zero. Property tests over every vector passage. */
class ZeroBarsTest {

    private static final Offer OFFER = Fixtures.worldEconomics();

    private static List<String> passages() throws Exception {
        List<String> out = new ArrayList<>();
        try (var s = Files.list(Fixtures.vectors())) {
            for (Path p : s.filter(x -> x.toString().endsWith(".passage.md")).sorted().toList()) {
                out.add(Files.readString(p, StandardCharsets.UTF_8));
            }
        }
        out.add(PassageServiceTest.PASSAGE);
        out.add("---\nmodel: world-economics\n---\n# P\n- card: Average growth, last 3 days\n- fragment finance/trend-with-band: GDP (USD bn) by Year\n- bar: GDP (USD bn) by Region, over month to date\n");
        return out;
    }

    private static Set<String> writtenNames() {
        Set<String> s = new HashSet<>();
        new OfferIndex(OFFER).all().forEach(i -> s.add(i.written()));
        return s;
    }

    /** Every name a composed document writes where a name belongs (wells, filter fields, sort, model, use, with, control fields) is the Offer's. */
    @SuppressWarnings("unchecked")
    private static void assertOnlyOfferNames(Composition c, String why) {
        Set<String> names = writtenNames();
        List<String> written = new ArrayList<>();
        Map<String, Object> doc = c.doc();
        if (doc.get("model") != null) written.add((String) doc.get("model"));
        for (Object ctl : (List<Object>) doc.getOrDefault("controls", List.of())) written.add((String) ((Map<String, Object>) ctl).get("field"));
        for (Object page : (List<Object>) doc.get("pages")) {
            for (Object p : (List<Object>) ((Map<String, Object>) page).get("panels")) {
                Map<String, Object> panel = (Map<String, Object>) p;
                if (panel.get("model") != null) written.add((String) panel.get("model"));
                if (panel.get("use") != null) written.add((String) panel.get("use"));
                if (panel.get("with") instanceof Map<?, ?> w) w.values().forEach(v -> written.add((String) v));
                if (panel.get("wells") instanceof Map<?, ?> w) w.values().forEach(l -> ((List<?>) l).forEach(v -> written.add((String) v)));
                for (Object f : (List<Object>) panel.getOrDefault("filters", List.of())) written.add((String) ((Map<String, Object>) f).get("field"));
                if (panel.get("sort") instanceof Map<?, ?> s) written.add((String) s.get("by"));
            }
        }
        for (String w : written) assertTrue(names.contains(w), why + ": the document writes " + w + ", which the Offer does not have");
        OfferIndex index = new OfferIndex(OFFER);
        c.used().forEach(id -> assertTrue(index.has(id), why + ": used " + id));
    }

    @Test
    void zeroBindingsOutsideTheOfferEvenWhenThePlanIsAlteredAtRandom() throws Exception {
        Random rnd = new Random(20261212);
        OfferIndex index = new OfferIndex(OFFER);
        String[] garbage = {"m:deadbeef00", "c:0000000000", "f:ffffffffff", "x", "", "world.region", "DROP TABLE"};
        int mutated = 0;
        for (String passage : passages()) {
            Bound honest = Binder.bind(StrictReader.read(passage, OfferVocabulary.of(OFFER)), OFFER);
            assertEquals(List.of(), Guard.check(honest.plan(), honest.report(), index, honest.intentModel()), "an honest plan passes the guard");
            assertOnlyOfferNames(Composer.compose(honest, new Composer.Options("t", null)), "honest");
            for (int round = 0; round < 25; round++) {
                List<Plan.Entry> entries = new ArrayList<>();
                boolean outside = false;
                for (Plan.Entry e : honest.plan().entries()) {
                    if (rnd.nextInt(3) == 0 && e.chosen() != null) {
                        String g = garbage[rnd.nextInt(garbage.length)];
                        String by = rnd.nextBoolean() ? "file" : "person";
                        entries.add(by.equals("file") ? new Plan.Entry(e.intent(), e.subject(), "exact", g, "file", false, "exact", List.of(), null)
                                : new Plan.Entry(e.intent(), e.subject(), "inferred", g, "person", true, "strong", List.of(), null));
                        outside |= !index.has(g);
                    } else {
                        entries.add(e);
                    }
                }
                Plan altered = new Plan(1, honest.plan().brief(), honest.plan().offer(), entries, null).sealed();
                Bound b = new Bound(honest.brief(), honest.offer(), altered, honest.report(), honest.models(), honest.intentModel());
                List<Guard.Problem> problems = Guard.check(altered, honest.report(), index, honest.intentModel());
                assertEquals(outside, problems.stream().anyMatch(p -> p.code().equals("RMK-501")), "the guard refuses exactly the altered plans");
                assertOnlyOfferNames(Composer.compose(b, new Composer.Options("t", null)), "altered round " + round);
                mutated++;
            }
        }
        assertTrue(mutated >= 300, "mutations: " + mutated);
    }

    /** An id that IS the Offer's but of the wrong kind for its subject, or of another model, is refused as well (a swap across kinds and models). */
    @Test
    void aSwapAcrossKindsOrModelsIsRefused() throws Exception {
        OfferIndex index = new OfferIndex(OFFER);
        int swaps = 0;
        for (String passage : passages()) {
            Bound b = Binder.bind(StrictReader.read(passage, OfferVocabulary.of(OFFER)), OFFER);
            for (int k = 0; k < b.plan().entries().size(); k++) {
                Plan.Entry e = b.plan().entries().get(k);
                if (e.chosen() == null || e.intent().equals("brief") && e.subject().equals("model")) {
                    continue;
                }
                OfferIndex.Item have = index.get(e.chosen());
                for (OfferIndex.Item other : index.all()) {
                    boolean otherKind = !other.kind().equals(have.kind());
                    boolean otherModel = other.kind().equals(have.kind()) && have.model() != null && other.model() != null && !other.model().equals(have.model());
                    boolean dateless = e.subject().equals("period") && !"date".equals(other.type()) && other.kind().equals("field");
                    boolean orderOrParam = e.subject().equals("order") || e.subject().startsWith("param:");
                    if (!(otherKind || otherModel || dateless) || orderOrParam && !otherKind == false && (other.kind().equals("field") || other.kind().equals("measure"))) {
                        continue;
                    }
                    List<Plan.Entry> entries = new ArrayList<>(b.plan().entries());
                    entries.set(k, new Plan.Entry(e.intent(), e.subject(), "inferred", other.id(), "person", true, "strong", List.of(), null));
                    Plan swapped = new Plan(1, b.plan().brief(), b.plan().offer(), entries, null).sealed();
                    List<Guard.Problem> problems = Guard.check(swapped, b.report(), index, b.intentModel());
                    assertTrue(problems.stream().anyMatch(p -> p.code().equals("RMK-501")), "have " + have + " model " + b.intentModel().get(e.intent()) + " other " + other + " " + e.subject() + " of " + e.intent() + " swapped for " + other.kind() + " " + other.name());
                    swaps++;
                }
            }
        }
        assertTrue(swaps > 200, "swaps: " + swaps);
    }

    @Test
    void aPlanForAnotherOfferIsRefused() {
        Bound b = Binder.bind(StrictReader.read(PassageServiceTest.PASSAGE, OfferVocabulary.of(OFFER)), OFFER);
        Offer other = new Offer(2, OFFER.models(), List.of(), List.of(), null).sealed();
        assertFalse(Guard.check(b.plan(), b.report(), new OfferIndex(other)).isEmpty());
    }

    @Test
    void zeroSilentInferredBindings() throws Exception {
        OfferIndex index = new OfferIndex(OFFER);
        int inferred = 0;
        for (String passage : passages()) {
            Bound b = Binder.bind(StrictReader.read(passage, OfferVocabulary.of(OFFER)), OFFER);
            Set<String> rowKeys = new HashSet<>();
            for (Row r : b.report()) if (r.open()) rowKeys.add(Binder.key(r.intent(), r.subject()));
            for (Plan.Entry e : b.plan().entries()) {
                if (e.state().equals("inferred") && !e.confirmed()) {
                    inferred++;
                    assertTrue(rowKeys.contains(Binder.key(e.intent(), e.subject())), "silent inferred: " + e);
                    assertNotEquals("file", e.by());
                }
                if (e.state().equals("exact")) assertEquals("file", e.by());
                if (e.state().equals("question")) assertTrue(rowKeys.contains(Binder.key(e.intent(), e.subject())), "silent question: " + e);
            }
            // a plan that hides an inferred row is refused by the guard
            List<Row> hidden = b.report().stream().filter(r -> !r.state().equals("inferred")).toList();
            if (hidden.size() != b.report().size()) {
                assertFalse(Guard.check(b.plan(), hidden, index, b.intentModel()).isEmpty(), "the guard refuses a plan with an inferred entry and no row");
            }
            // every composed panel that rests on an unconfirmed inferred entry says so
            Composition c = Composer.compose(b, new Composer.Options("t", null));
            Set<String> inferredIntents = new HashSet<>();
            for (Plan.Entry e : b.plan().entries()) if (e.state().equals("inferred") && !e.confirmed() && !e.intent().equals("brief")) inferredIntents.add(e.intent());
            for (Composition.Panel p : c.panels()) {
                boolean marked = p.inferred();
                boolean rests = inferredIntents.contains(p.id());
                assertEquals(rests, marked, "panel " + p.id() + " rests on an inferred choice exactly when it says so");
            }
        }
        assertTrue(inferred > 3, "the corpus has inferred entries: " + inferred);
    }

    @Test
    void theSameBoundBriefComposesTheSameValuesTwice() throws Exception {
        for (String passage : passages()) {
            Bound b = Binder.bind(StrictReader.read(passage, OfferVocabulary.of(OFFER)), OFFER);
            assertEquals(com.ash.drishtiplatform.rachana.brief.compose.SutraYaml.dump(Composer.compose(b, new Composer.Options("t", null)).doc()),
                    com.ash.drishtiplatform.rachana.brief.compose.SutraYaml.dump(Composer.compose(b, new Composer.Options("t", null)).doc()));
        }
    }
}
