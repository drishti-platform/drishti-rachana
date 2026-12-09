/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.tools;

import static org.junit.jupiter.api.Assertions.*;

import com.ash.drishtiplatform.rachana.profile.Grammar;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * The language files are generated from the compiler's own tables: regenerating a released level reproduces the files committed for it
 * byte for byte (compat/levels/1.0), the newest level's are the ones in spec/1, a later level only adds, and every problem code a main
 * source raises is in the table.
 */
class LangFilesTest {

    static Path root() {
        return Paths.get(System.getProperty("rachana.repo.root")).toAbsolutePath().normalize();
    }

    private static String read(Path p) throws IOException {
        return Files.readString(p, StandardCharsets.UTF_8);
    }

    @Test
    void theLevelIsWhatSpecHolds() throws IOException {
        String newest = Grammar.DEFAULT_LEVEL;
        Map<String, String> now = LangFiles.generate(newest);
        for (String f : List.of("rachana.lang.json", "sutra.schema.json")) {
            assertEquals(read(root().resolve("spec/1").resolve(f)), now.get(f), "spec/1/" + f + " is not the generated file of level " + newest);
        }
    }

    @Test
    void everyProblemCodeTheSourcesRaiseIsInTheTable() throws IOException {
        String table = read(root().resolve("spec/1/language-tables.yaml"));
        String exceptions = read(root().resolve("java/rachana-core/src/main/java/com/ash/drishtiplatform/rachana/RachanaCode.java"));
        Pattern code = Pattern.compile("RCH-[0-9]{4}");
        java.util.Set<String> missing = new java.util.TreeSet<>();
        for (String module : List.of("rachana-core", "rachana-data", "rachana-live")) {
            Path src = root().resolve("java").resolve(module).resolve("src/main/java");
            if (!Files.isDirectory(src)) { continue; }
            try (Stream<Path> files = Files.walk(src)) {
                for (Path p : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                    Matcher m = code.matcher(read(p));
                    while (m.find()) {
                        if (!table.contains("code: \"" + m.group() + "\"") && !exceptions.contains("\"" + m.group() + "\"")) { missing.add(m.group()); }
                    }
                }
            }
        }
        assertTrue(missing.isEmpty(), "problem codes raised by the sources but not in spec/1/language-tables.yaml: " + missing);
    }

    /** The pairs of spec/1/icons.yaml (the one table), in file order. */
    private static Map<String, String> iconTable(String text) {
        Map<String, String> m = new java.util.LinkedHashMap<>();
        for (String line : text.split("\n")) {
            if (line.isBlank() || line.stripLeading().startsWith("#")) { continue; }
            int i = line.indexOf(':');
            assertNull(m.put(line.substring(0, i).trim(), line.substring(i + 1).trim()), "duplicate icon name in icons.yaml: " + line);
        }
        return m;
    }

    @Test
    void iconsJavaIsTheTableAndTheTableHasNoDuplicates() throws IOException {
        Map<String, String> table = iconTable(read(root().resolve("spec/1/icons.yaml")));
        List<String> names = new java.util.ArrayList<>(new java.util.TreeSet<>(table.keySet()));
        assertEquals(names, com.ash.drishtiplatform.rachana.model.Icons.NAMES, "Icons.NAMES is not spec/1/icons.yaml: run tools/icons/gen_icons.py");
        for (int i = 0; i < names.size(); i++) {
            assertEquals(table.get(names.get(i)), com.ash.drishtiplatform.rachana.model.Icons.IDS.get(i), names.get(i));
            assertEquals(table.get(names.get(i)), com.ash.drishtiplatform.rachana.model.Icons.id(names.get(i)));
        }
        assertNull(com.ash.drishtiplatform.rachana.model.Icons.id("no-such-icon"));
        for (String old : List.of("activity", "zap", "x-circle", "alert-triangle", "more-vertical")) {
            assertTrue(com.ash.drishtiplatform.rachana.model.Icons.known(old), "the names of the first 89 keep working: " + old);
        }
    }

    /** Elements keeps a verbatim copy of the table (tools/icons/rachana-icons.yaml); with DRISHTI_ELEMENTS set the two must be the same bytes. */
    @Test
    void elementsCopyOfTheTableIsTheSame() throws IOException {
        String elements = System.getenv("DRISHTI_ELEMENTS");
        org.junit.jupiter.api.Assumptions.assumeTrue(elements != null && !elements.isBlank(), "DRISHTI_ELEMENTS is not set");
        assertEquals(read(root().resolve("spec/1/icons.yaml")), read(Paths.get(elements).resolve("tools/icons/rachana-icons.yaml")),
                "Elements' copy of the icon table differs: copy spec/1/icons.yaml to tools/icons/rachana-icons.yaml and rebuild its icon part");
    }
}
