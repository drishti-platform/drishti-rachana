/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief;

import static org.junit.jupiter.api.Assertions.*;

import com.ash.drishtiplatform.rachana.brief.answer.Answer;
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

    private static final Map<String, String> CASES = new LinkedHashMap<>();

    static {
        CASES.put("add-a-panel", BASE.replace("- table: GDP (USD bn) by Country", "- table: GDP (USD bn) by Country\n- pie: GDP (USD bn) by Income group"));
        CASES.put("edit-a-panel", BASE.replace("top 10", "top 5"));
        CASES.put("delete-a-panel", BASE.replace("- card: Average growth\n", ""));
        CASES.put("add-a-section", BASE + "## More\n- line: GDP (USD bn) by Year\n");
        CASES.put("add-a-page", BASE + "# Second\n- card: Population, over month to date\n- filter: Region\n");
        CASES.put("insert-in-the-middle", BASE.replace("- bar: GDP (USD bn) by Region, top 10", "- column: Average growth by Country\n- bar: GDP (USD bn) by Region, top 10"));
        CASES.put("a-prose-paragraph", BASE.replace("## Where", "Mind the scale.\n## Where"));
    }

    @Test
    void theOpsGiveTheWholeTextAndAreWrittenAsVectors() throws Exception {
        String base = PassageServiceTest.compose(BASE, "").text();
        for (Map.Entry<String, String> c : CASES.entrySet()) {
            Answer a = PassageServiceTest.compose(c.getValue(), base);
            assertNull(a.text(), c.getKey());
            assertFalse(a.ops().isEmpty(), c.getKey());
            String whole = PassageServiceTest.compose(c.getValue(), "").text();
            Map<String, Object> doc = PlainOps.parse(base);
            PlainOps.apply(doc, a.ops());
            assertEquals(PlainOps.copy(PlainOps.parse(whole)), PlainOps.copy(doc), c.getKey());
            List<Object> ops = new ArrayList<>();
            a.ops().forEach(o -> ops.add(o.toMap()));
            Map<String, Object> v = Fields.map("name", c.getKey(), "base", base, "passage", c.getValue(), "ops", ops, "expected", whole);
            String json = Json.write(v) + "\n";
            assertEquals(json, Fixtures.golden(Fixtures.root().resolve("src/test/resources/vectors/ops/" + c.getKey() + ".json"), json), c.getKey());
        }
    }
}
