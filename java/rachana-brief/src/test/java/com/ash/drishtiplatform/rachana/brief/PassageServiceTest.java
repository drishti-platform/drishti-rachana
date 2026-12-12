/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief;

import static org.junit.jupiter.api.Assertions.*;

import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.RachanaOptions;
import com.ash.drishtiplatform.rachana.SutraException;
import com.ash.drishtiplatform.rachana.analytic.AnalyticProfile;
import com.ash.drishtiplatform.rachana.brief.answer.Answer;
import com.ash.drishtiplatform.rachana.brief.answer.PassageService;
import com.ash.drishtiplatform.rachana.brief.answer.Request;
import com.ash.drishtiplatform.rachana.brief.offer.Offer;
import com.ash.drishtiplatform.rachana.profile.Profile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The strict pipeline end to end: passage to ops or text, against the compiler, with the Offer of the person. */
class PassageServiceTest {

    static final Offer OFFER = Fixtures.worldEconomics();

    static final String PASSAGE = """
            ---
            model: world-economics
            title: World economy
            ---
            # World economy
            ## Size and growth
            - card: Average growth
            - bar: GDP (USD bn) by Region, top 10
            - line: GDP (USD bn) by Year split by Region as "GDP over time"
            ## Where
            - table: GDP (USD bn) and Average growth by Country and Income group, where Region is Asia
            Some words.
            - filter: Income group
            """;

    static Answer compose(String passage, String text) {
        return PassageService.compose(Request.of(passage, text, OFFER));
    }

    static String sha(String t) {
        return Canon.sha256(t);
    }

    static List<String> problems(String yaml) {
        try {
            Rachana.at("1.7", RachanaOptions.DEFAULTS, Profile.core(), AnalyticProfile.profile()).parser().parse(yaml, "t.sutra.yaml", null);
            return List.of();
        } catch (SutraException e) {
            return e.problems().stream().filter(p -> p.error()).map(p -> p.code() + " " + p.message() + " " + p.path()).toList();
        }
    }

    @Test
    void anEmptyDocumentGetsTheWholeTextAndItCompiles() {
        Answer a = compose(PASSAGE, "");
        assertNotNull(a.text(), a.message());
        assertTrue(a.ops().isEmpty());
        assertEquals(List.of(), problems(a.text()), a.text());
        assertTrue(a.text().endsWith("\n") && !a.text().contains("\r"));
        assertTrue(a.text().contains("wells:"), a.text());
        assertEquals("ready", a.state(), "the passage names its model: nothing is inferred");
        assertTrue(a.report().stream().noneMatch(r -> r.open()), a.report().toString());
    }

    @Test
    void theSameRequestGivesTheSameBytes() {
        assertEquals(Canon.json(compose(PASSAGE, "")), Canon.json(compose(PASSAGE, "")));
        Answer a = compose(PASSAGE, "");
        assertEquals(a.text(), compose(PASSAGE, "").text());
    }

    @Test
    void aTextThatHasTheSameAnswerNeedsNoOps() {
        Answer first = compose(PASSAGE, "");
        Answer again = compose(PASSAGE, first.text());
        assertNull(again.text());
        assertEquals(List.of(), again.ops(), "same passage over its own text: nothing to do");
        assertEquals(List.of(), again.conflicts());
    }

    @Test
    void anAddedLineIsOneInsertAndOpsGiveWhatTheWholeTextWould() {
        String text = compose(PASSAGE, "").text();
        String more = PASSAGE.replace("Some words.", "Some words.\n- pie: GDP (USD bn) by Income group");
        Answer a = compose(more, text);
        assertEquals(1, a.ops().size(), a.ops().toString());
        assertEquals("insertItem", a.ops().get(0).op());
        Map<String, Object> doc = PlainOps.parse(text);
        PlainOps.apply(doc, a.ops());
        assertEquals(PlainOps.copy(PlainOps.parse(compose(more, "").text())), PlainOps.copy(doc));
    }

    @Test
    void anEditedParagraphReplacesOnlyItsPanel() {
        String text = compose(PASSAGE, "").text();
        String edited = PASSAGE.replace("top 10", "top 5");
        Answer a = compose(edited, text);
        assertEquals(List.of("removeItem", "insertItem"), a.ops().stream().map(o -> o.op()).toList(), a.ops().toString());
        Map<String, Object> doc = PlainOps.parse(text);
        PlainOps.apply(doc, a.ops());
        assertEquals(PlainOps.copy(PlainOps.parse(compose(edited, "").text())), PlainOps.copy(doc));
    }

    @Test
    void aDeletedParagraphRemovesItsPanel() {
        String text = compose(PASSAGE, "").text();
        String less = PASSAGE.replace("- card: Average growth\n", "");
        Answer a = compose(less, text);
        assertEquals(List.of("removeItem"), a.ops().stream().map(o -> o.op()).toList());
        Map<String, Object> doc = PlainOps.parse(text);
        PlainOps.apply(doc, a.ops());
        assertEquals(PlainOps.copy(PlainOps.parse(compose(less, "").text())), PlainOps.copy(doc));
    }

    @Test
    void aPanelChangedOnTheCanvasIsKeptUntilThePersonTakesThePassage() {
        String text = compose(PASSAGE, "").text();
        String mine = text.replace("span: 6", "span: 4");                 // someone resized the panels on the canvas
        assertNotEquals(text, mine);
        Answer same = compose(PASSAGE, mine);
        assertEquals(List.of(), same.ops(), "the passage did not change: the canvas stands");
        assertEquals(List.of(), same.conflicts());
        String edited = PASSAGE.replace("top 10", "top 5");
        Answer clash = compose(edited, mine);
        assertEquals(1, clash.conflicts().size(), clash.conflicts().toString());
        assertEquals("keep mine", ((List<?>) clash.conflicts().get(0).toMap().get("choices")).get(0));
        assertTrue(clash.ops().stream().noneMatch(o -> o.op().equals("removeItem")), "kept: nothing removed");
        Answer taken = PassageService.compose(new Request(edited, mine, sha(mine), OFFER, null, false, Set.of(clash.conflicts().get(0).panel()), null, null));
        assertEquals(List.of("removeItem", "insertItem"), taken.ops().stream().map(o -> o.op()).toList());
        assertTrue(taken.conflicts().isEmpty());
    }

    @Test
    void takeThePassageWritesTheWholeTextOverAnExistingOne() {
        String text = compose(PASSAGE, "").text();
        Answer a = PassageService.compose(new Request(PASSAGE, text + "# my comment\n", sha(text + "# my comment\n"), OFFER, null, true, null, null, null));
        assertEquals(text, a.text());
        assertTrue(a.ops().isEmpty());
    }

    @Test
    void aStaleTextDigestIsRefusedInWords() {
        String text = compose(PASSAGE, "").text();
        Answer a = PassageService.compose(new Request(PASSAGE, text + "\n", sha(text), OFFER, null, false, null, null, null));
        assertEquals("refused", a.state());
        assertEquals("RMK-808", a.code());
        assertTrue(a.message().contains("changed"), a.message());
        assertNull(a.text());
        assertTrue(a.ops().isEmpty());
        Answer fine = PassageService.compose(new Request(PASSAGE, text, sha(text), OFFER, null, false, null, null, null));
        assertNotEquals("refused", fine.state());
    }

    /** A name in two models is a tie only when the passage names both models, or none; with one model named it is that model's. */
    @Test
    void aNameInTwoModelsIsScopedToTheNamedModel() {
        String body = "# P\n- card: Population\n";
        Answer world = compose("---\nmodel: world-economics\n---\n" + body, "");
        assertEquals("ready", world.state(), world.message() + world.questions());
        assertTrue(world.questions().isEmpty());
        assertTrue(world.text().contains("Population") && !world.text().contains("model: region"), world.text());
        Answer region = compose("---\nmodel: region-economics\n---\n" + body, "");
        assertEquals("ready", region.state());
        assertNotEquals(world.text(), region.text());
        Answer both = compose("---\nmodels: world-economics, region-economics\n---\n" + body, "");
        assertEquals("questions", both.state());
        assertEquals(2, both.questions().get(0).candidates().size());
        Answer none = compose(body, "");
        assertEquals("questions", none.state());
    }

    @Test
    void aTextWithoutItsDigestIsRefused() {
        String text = compose(PASSAGE, "").text();
        Answer a = PassageService.compose(new Request(PASSAGE, text, null, OFFER, null, false, null, null, null));
        assertEquals("refused", a.state());
        assertEquals("RMK-814", a.code());
        assertNull(a.text());
        Answer take = PassageService.compose(new Request(PASSAGE, text, null, OFFER, null, true, null, null, null));
        assertEquals("RMK-814", take.code(), "taking the passage overwrites a text nobody says was read");
        assertNotEquals("refused", PassageService.compose(new Request(PASSAGE, "  \n", null, OFFER, null, false, null, null, null)).state());
    }

    @Test
    void aPatchRefusalHasItsOwnCode() {
        assertEquals("RMK-813", compose(PASSAGE, "rachana: 1.5\nsutra: x\nversion: 1\npanels: []\n").code());
        assertEquals("RMK-813", compose(PASSAGE, "rachana: 1.7\nsutra: x\nversion: 1\npanels:\n  - { id: a, kind: markdown, text: hi }\n").code());
        assertEquals("RMK-813", compose(PASSAGE, "rachana: 1.7\n  bad: [\n").code());
        String other = compose(PASSAGE, "").text().replace("world-economics@1", "region-economics@1");
        assertEquals("RMK-813", compose(PASSAGE, other).code());
    }

    @Test
    void textsThatCannotTakeAPatchAreRefusedInWords() {
        String old = "rachana: 1.5\nsutra: x\nversion: 1\npanels: []\n";
        Answer a = compose(PASSAGE, old);
        assertEquals("refused", a.state());
        assertTrue(a.message().contains("1.5"), a.message());
        Answer flat = compose(PASSAGE, "rachana: 1.7\nsutra: x\nversion: 1\npanels:\n  - { id: a, kind: markdown, text: hi }\n");
        assertEquals("refused", flat.state());
        assertTrue(flat.message().contains("panels"), flat.message());
        Answer broken = compose(PASSAGE, "rachana: 1.7\n  bad: [\n");
        assertEquals("refused", broken.state());
        assertTrue(broken.message().contains("does not read"), broken.message());
    }

    @Test
    void aQuestionIsAnsweredWithACandidateAndOnlyACandidate() {
        String passage = "---\nmodels: world-economics, region-economics\n---\n# P\n- card: Population\n- card: Average growth\n";
        Answer a = PassageService.compose(new Request(passage, "", null, OFFER, "pop", false, null, null, Set.of("brief|model")));
        assertEquals("questions", a.state());
        assertEquals(1, a.questions().size());
        assertTrue(a.text().contains("Average growth") && !a.text().contains("Population"), a.text());
        String q = a.questions().get(0).id();
        String pick = a.questions().get(0).candidates().get(0).id();
        Answer b = PassageService.answer(new Request(passage, "", null, OFFER, "pop", false, null, List.of(new Request.Choice(q, pick)), Set.of("brief|model")));
        assertEquals("ready", b.state(), b.report().toString());
        assertTrue(b.text().contains("Population"), b.text());
        assertTrue(b.questions().isEmpty());
        Answer bad = PassageService.answer(new Request(passage, "", null, OFFER, "pop", false, null, List.of(new Request.Choice(q, "m:ffffffffff")), Set.of("brief|model")));
        assertEquals("questions", bad.state());
        assertTrue(bad.findings().stream().anyMatch(f -> f.code().equals("RMK-811")));
        Answer none = PassageService.answer(new Request(passage, "", null, OFFER, "pop", false, null, List.of(new Request.Choice(q, "none")), Set.of("brief|model")));
        assertEquals("questions", none.state());
        Answer wrong = PassageService.answer(new Request(passage, "", null, OFFER, "pop", false, null, List.of(new Request.Choice("nope.1", pick)), Set.of("brief|model")));
        assertTrue(wrong.findings().stream().anyMatch(f -> f.code().equals("RMK-809")));
    }

    @Test
    void whatIsInferredIsShownAndConfirmingClosesTheRow() {
        String p = "---\nmodel: world-economics\n---\n# P\n- card: Average growth, last 3 days\n";
        Answer a = compose(p, "");
        assertEquals("review", a.state());
        assertTrue(a.text().contains("inferred: true"), a.text());
        assertTrue(a.text().contains("relative-date"), a.text());
        Answer b = PassageService.compose(new Request(p, "", null, OFFER, null, false, null, null, Set.of("average-growth|period")));
        assertEquals("ready", b.state(), b.report().toString());
        assertFalse(b.text().contains("inferred: true"));
        Plan2.assertConfirmed(b);
    }

    /** The files of the vectors compose into a text the compiler reads, for every passage. */
    @Test
    void everyVectorPassageComposesIntoACleanSutra() throws Exception {
        try (var s = Files.list(Fixtures.vectors())) {
            for (Path p : s.filter(x -> x.toString().endsWith(".passage.md")).sorted().toList()) {
                Answer a = compose(Files.readString(p, StandardCharsets.UTF_8), "");
                assertNotEquals("refused", a.state(), p + ": " + a.message());
                assertNotNull(a.text(), p.toString());
                if (a.text().contains("libraries:")) {
                    continue;                                           // a fragment's library is the host's: it is not loaded here
                }
                assertEquals(List.of(), problems(a.text()), p + "\n" + a.text());
            }
        }
    }
}
