/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief;

import static org.junit.jupiter.api.Assertions.*;

import com.ash.drishtiplatform.rachana.brief.answer.Answer;
import com.ash.drishtiplatform.rachana.brief.answer.PassageService;
import com.ash.drishtiplatform.rachana.brief.answer.Request;
import com.ash.drishtiplatform.rachana.brief.offer.Offer;
import com.ash.drishtiplatform.rachana.parse.Json;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The ops vectors ({@code vectors/ops/NAME.json}: the text a document had, the passages, the ops the answer gives and the whole text the new passage would
 * give). Studio's Node test applies the ops with Elements' {@code yaml-write} and checks the re-parse equals the whole text's: the names and the paths are the
 * host's, not only this module's. Written with {@code -Drachana.vectors.write=true}.
 */
class OpsVectorTest {

    private static final Offer OFFER = Fixtures.worldEconomics();

    private static final String BASE = """
            ---
            model: world-economics
            ---
            # World
            ## Size
            - card: Average growth
            - bar: GDP (USD bn) by Region, top 10
            ## Where
            - table: GDP (USD bn) by Country
            """;

    private static final String TWO = BASE + "# Second\n- card: GDP (USD bn)\n";

    /** A case: the passage, the text it starts from (null: the composed BASE) and what it must give: PATCH (the ops make the whole text), KEEP (nothing changes) or CONFLICT. */
    private record Case(String passage, String base, String kind) {}

    private static final Map<String, Case> CASES = new LinkedHashMap<>();

    static {
        CASES.put("add-a-panel", new Case(BASE.replace("- table: GDP (USD bn) by Country", "- table: GDP (USD bn) by Country\n- pie: GDP (USD bn) by Income group"), null, "PATCH"));
        CASES.put("edit-a-panel", new Case(BASE.replace("top 10", "top 5"), null, "PATCH"));
        CASES.put("delete-a-panel", new Case(BASE.replace("- card: Average growth\n", ""), null, "PATCH"));
        CASES.put("add-a-section", new Case(BASE + "## More\n- line: GDP (USD bn) by Year\n", null, "PATCH"));
        CASES.put("add-a-page", new Case(BASE + "# Second\n- card: Average growth\n- filter: Region\n", null, "PATCH"));
        CASES.put("insert-in-the-middle", new Case(BASE.replace("- bar: GDP (USD bn) by Region, top 10", "- column: Average growth by Country\n- bar: GDP (USD bn) by Region, top 10"), null, "PATCH"));
        CASES.put("a-prose-paragraph", new Case(BASE.replace("## Where", "Mind the scale.\n## Where"), null, "PATCH"));
        // C4: what happens to the pages and the order of the paragraphs
        CASES.put("a-page-dropped-keeps-its-panels", new Case(BASE, TWO, "KEEP"));
        CASES.put("a-paragraph-moved-to-another-page", new Case(TWO.replace("- card: Average growth\n", "").replace("# Second\n", "# Second\n- card: Average growth\n"), TWO, "PATCH"));
        CASES.put("a-paragraph-moved-after-a-canvas-change", new Case(TWO.replace("- card: Average growth\n", "").replace("# Second\n", "# Second\n- card: Average growth\n"), TWO, "CONFLICT"));
        CASES.put("paragraphs-reordered", new Case(BASE.replace("- card: Average growth\n- bar: GDP (USD bn) by Region, top 10\n", "- bar: GDP (USD bn) by Region, top 10\n- card: Average growth\n"), null, "PATCH"));
    }

    @Test
    void theOpsGiveTheWholeTextAndAreWrittenAsVectors() throws Exception {
        for (Map.Entry<String, Case> c : CASES.entrySet()) {
            Case k = c.getValue();
            String base = PassageServiceTest.compose(k.base() == null ? BASE : k.base(), "").text();
            if (k.kind().equals("CONFLICT")) {
                base = base.replaceFirst("(id: average-growth\\n(?:.*\\n)*?\\s+span: )3", "$14");   // the canvas resized the card
            }
            Answer a = PassageServiceTest.compose(k.passage(), base);
            assertNull(a.text(), c.getKey());
            String whole = PassageServiceTest.compose(k.passage(), "").text();
            Map<String, Object> doc = PlainOps.parse(base);
            PlainOps.apply(doc, a.ops());
            switch (k.kind()) {
                case "PATCH" -> {
                    assertFalse(a.ops().isEmpty(), c.getKey());
                    assertEquals(PlainOps.copy(PlainOps.parse(whole)), PlainOps.copy(doc), c.getKey());
                    assertEquals(List.of(), a.conflicts(), c.getKey());
                }
                case "KEEP" -> {
                    assertEquals(List.of(), a.ops(), c.getKey());
                    assertEquals(List.of(), a.conflicts(), c.getKey());
                    assertEquals(PlainOps.copy(PlainOps.parse(base)), PlainOps.copy(doc), "the dropped page keeps its panels: " + c.getKey());
                }
                default -> {
                    assertEquals(1, a.conflicts().size(), c.getKey() + a.conflicts());
                    assertTrue(a.ops().isEmpty(), "the changed panel stays where it is: " + a.ops());
                    Answer taken = PassageService.compose(new Request(k.passage(), base, Canon.sha256(base), OFFER, null, false, java.util.Set.of(a.conflicts().get(0).panel()), null, null));
                    assertTrue(taken.conflicts().isEmpty(), "take the passage settles it");
                    Map<String, Object> d2 = PlainOps.parse(base);
                    PlainOps.apply(d2, taken.ops());
                    assertEquals(PlainOps.copy(PlainOps.parse(whole)), PlainOps.copy(d2), c.getKey());
                }
            }
            List<Object> ops = new ArrayList<>();
            a.ops().forEach(o -> ops.add(o.toMap()));
            List<Object> conflicts = new ArrayList<>();
            a.conflicts().forEach(x -> conflicts.add(x.toMap()));
            Map<String, Object> v = Fields.map("name", c.getKey(), "base", base, "passage", k.passage(), "ops", ops, "conflicts", conflicts, "expected", k.kind().equals("PATCH") ? whole : base, "whole", whole);
            String json = Json.write(v) + "\n";
            assertEquals(json, Fixtures.golden(Fixtures.root().resolve("src/test/resources/vectors/ops/" + c.getKey() + ".json"), json), c.getKey());
        }
    }
}
