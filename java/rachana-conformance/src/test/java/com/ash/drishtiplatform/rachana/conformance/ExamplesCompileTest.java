/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.conformance;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Every example Sutra under the repository's examples folders compiles with the libraries it names. */
class ExamplesCompileTest {

    static final Path ROOT = LibraryMemoTest.ROOT;
    static final Pattern LIBS = Pattern.compile("(?m)^libraries:\\s*\\[([^\\]]*)\\]");

    @BeforeEach
    void fresh() {
        Cases.init("core", List.of());
    }

    static List<Path> examples() throws IOException {
        List<Path> out = new ArrayList<>();
        try (Stream<Path> s = Files.walk(ROOT.resolve("libraries"))) {
            s.filter(p -> p.getParent().getFileName().toString().equals("examples") && p.toString().endsWith(".sutra.yaml")).forEach(out::add);
        }
        try (Stream<Path> s = Files.walk(ROOT.resolve("examples"))) {
            s.filter(p -> p.toString().endsWith(".sutra.yaml")).forEach(out::add);
        }
        out.sort(null);
        return out;
    }

    @Test
    void everyExampleCompiles() throws IOException {
        List<Path> all = examples();
        assertTrue(all.size() > 300, "examples found: " + all.size());
        List<String> failed = new ArrayList<>();
        for (Path p : all) {
            String sutra = Files.readString(p);
            List<String> libs = new ArrayList<>();
            Matcher m = LIBS.matcher(sutra);
            if (m.find()) {
                for (String l : m.group(1).split(",")) {
                    libs.add(l.trim().replaceAll("@.*", ""));
                }
            }
            Map<String, String> files = LibraryMemoTest.files(libs.toArray(new String[0]));
            Map<String, Object> req = LibraryMemoTest.request(sutra, files);
            req.put("file", p.getFileName().toString());
            req.put("profile", List.of("analytic"));
            String got = Cases.run(Cases::problem, com.ash.drishtiplatform.rachana.parse.Json.write(req));
            if (!got.contains("\"ok\":true")) {
                failed.add(ROOT.relativize(p) + " -> " + got);
            }
        }
        assertTrue(failed.isEmpty(), failed.size() + " example(s) do not compile:\n" + String.join("\n", failed));
        assertFalse(all.isEmpty());
    }
}
