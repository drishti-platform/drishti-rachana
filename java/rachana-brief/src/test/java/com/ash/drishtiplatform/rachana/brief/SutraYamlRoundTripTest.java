/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.ash.drishtiplatform.rachana.brief.compose.SutraYaml;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** What the emitter writes the reader reads back to the same values, for hostile scalars too (the only place the Java side writes a whole text). */
class SutraYamlRoundTripTest {

    private static final String[] HOSTILE = {
        "plain", "", " ", " leading", "trailing ", "true", "False", "null", "~", "yes", "no", "on", "off", "y", "n", "123", "1.5", "1e3", "0x1F", "0o7", ".inf", "-.inf", ".nan",
        "2026-12-12", "12:30", "a: b", "a:b", "- a", "-", "? a", "# not a comment", "a # b", "a #b", "&anchor", "*alias", "!tag", "|", ">", "|-", "%dir", "@at", "`tick`",
        "{a}", "[a]", "{", "[", "}", "]", ",", "a, b", "\"quoted\"", "'single'", "it's", "say \"hi\"", "back\\slash", "tab\there", "line\nbreak", "two\n\nlines", "cr\rcarriage",
        "éè unicode", "emoji 😀", "${secret}", "a ${b} c", "---", "...", "= x", "<<", "key: value: more", "name (USD bn)", "GDP / head", "50%", "a;b", " sep",
    };

    @Test
    void everyHostileScalarComesBackEqual() {
        List<Object> list = new ArrayList<>();
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("rachana", "1.7");
        for (int i = 0; i < HOSTILE.length; i++) {
            doc.put("k" + i, HOSTILE[i].replace("${", "$ {"));       // the composer sanitizes ${ before it writes; the emitter is asked for the rest
            list.add(HOSTILE[i].replace("${", "$ {"));
        }
        doc.put("list", list);
        Map<String, Object> inner = new LinkedHashMap<>();
        inner.put("items", List.of(Fields.map("a", HOSTILE[6], "b", List.of(HOSTILE[12], HOSTILE[30]))));
        doc.put("inner", inner);
        doc.put("key: with colon", "v");
        doc.put("true", "k");
        String text = SutraYaml.dump(doc);
        assertEquals(PlainOps.copy(doc), PlainOps.copy(PlainOps.parse(text)), text);
    }

    @Test
    void numbersAndBooleansStayTyped() {
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("n", 12);
        doc.put("b", true);
        doc.put("l", List.of(1, 2));
        doc.put("e", List.of());
        doc.put("m", new LinkedHashMap<>());
        assertEquals(PlainOps.copy(doc), PlainOps.copy(PlainOps.parse(SutraYaml.dump(doc))));
    }
}
