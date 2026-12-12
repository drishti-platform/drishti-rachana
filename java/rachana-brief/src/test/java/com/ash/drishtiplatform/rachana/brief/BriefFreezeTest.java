/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The freeze guard (architecture 2.1 rule 5): {@code freeze/names.txt} holds every name of the three contracts (each property by its path, each member of
 * a closed list, each {@code RMK-} code). Removing or renaming one fails; adding one passes, and the snapshot is rewritten with
 * {@code -Drachana.vectors.write=true} in the same commit, so review sees it.
 */
class BriefFreezeTest {

    private static final List<String> SCHEMAS = List.of("brief-2", "plan-1", "offer-2");

    @SuppressWarnings("unchecked")
    private static void walk(String path, Object node, Set<String> out) {
        if (!(node instanceof Map<?, ?> m)) {
            return;
        }
        Map<String, Object> s = (Map<String, Object>) m;
        if (s.get("properties") instanceof Map<?, ?> props) {
            for (Map.Entry<?, ?> e : props.entrySet()) {
                String p = path + "." + e.getKey();
                out.add("name " + p);
                Object sub = e.getValue();
                if (sub instanceof Map<?, ?> sm && sm.get("enum") instanceof List<?> en) {
                    en.forEach(x -> out.add("member " + p + "=" + x));
                }
                walk(p, sub, out);
            }
        }
        if (s.get("items") != null) {
            walk(path + "[]", s.get("items"), out);
        }
        if (s.get("$defs") instanceof Map<?, ?> defs) {
            for (Map.Entry<?, ?> e : defs.entrySet()) {
                walk(path + "#" + e.getKey(), e.getValue(), out);
            }
        }
    }

    static Set<String> current() throws Exception {
        Set<String> out = new LinkedHashSet<>();
        for (String name : SCHEMAS) {
            try (InputStream in = Brief.class.getResourceAsStream("schema/" + name + ".schema.json")) {
                walk(name, Fixtures.readMap(new String(in.readAllBytes(), StandardCharsets.UTF_8)), out);
            }
        }
        for (Map.Entry<String, Object> e : com.ash.drishtiplatform.rachana.brief.Fields.map("want.type", Closed.WANT_TYPE, "shape", Closed.SHAPE, "role", Closed.ROLE, "op", Closed.OP,
                "dir", Closed.DIR, "control-kind", Closed.CONTROL_KIND, "scope", Closed.SCOPE, "period", Closed.PERIOD, "state", Closed.STATE, "by", Closed.BY,
                "confidence", Closed.CONFIDENCE, "name-kind", Closed.NAME_KIND, "value-type", Closed.VALUE_TYPE).entrySet()) {
            ((List<?>) e.getValue()).forEach(v -> out.add("closed " + e.getKey() + "=" + v));
        }
        RmkCodes.ALL.keySet().forEach(c -> out.add("code " + c));
        return out;
    }

    @Test
    void namesOnlyGrow() throws Exception {
        Set<String> now = new java.util.TreeSet<>(current());
        Path file = Fixtures.root().resolve("src/test/resources/freeze/names.txt");
        if (Fixtures.WRITE || !Files.exists(file)) {
            Files.createDirectories(file.getParent());
            Files.writeString(file, String.join("\n", now) + "\n");
        }
        List<String> gone = new ArrayList<>();
        for (String line : Files.readAllLines(file)) {
            if (!line.isBlank() && !now.contains(line)) {
                gone.add(line);
            }
        }
        assertTrue(gone.isEmpty(), "contract names removed or renamed (a new major is the only way): " + gone);
    }

    @Test
    void everyCodeHasItsOneSentenceAndTheRightShape() {
        RmkCodes.ALL.forEach((code, sentence) -> {
            assertTrue(code.matches("RMK-\\d{3}"), code);
            assertFalse(sentence.isBlank(), code);
        });
        assertEquals(new java.util.ArrayList<>(RmkCodes.ALL.keySet()).stream().sorted().toList(), new java.util.ArrayList<>(RmkCodes.ALL.keySet()),
                "the registry is in number order");
    }
}
