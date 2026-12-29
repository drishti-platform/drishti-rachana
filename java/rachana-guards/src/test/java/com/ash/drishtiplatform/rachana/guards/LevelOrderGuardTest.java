/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.guards;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * GU1 B4: a language level, a {@code since} or a contract is never ordered as text ("1.10" sorts before "1.9" as text; LibraryGates
 * once did so). Java orders levels with {@code PanelKind.compareLevels}, Python and the tools with a tuple of integers, JavaScript with
 * the bundle's own order. The guard reads the Java sources, the JavaScript packages, the Python package, the tools and the eval
 * scripts, and refuses a comparison of a level-named value with a quoted level or with another level-named value, and a
 * {@code compareTo} or {@code localeCompare} on one.
 */
class LevelOrderGuardTest {
    private static final String NAME = "[A-Za-z_$][A-Za-z0-9_$.]*?(?:level|since|contract|language)[A-Za-z0-9_]*";
    private static final List<Pattern> AS_TEXT = List.of(
            Pattern.compile("(?i)\\b" + NAME + "(\\(\\))?\\s*\\.(compareTo|localeCompare|compareToIgnoreCase)\\("),
            Pattern.compile("(?i)\\.(compareTo|localeCompare)\\(\\s*" + NAME + "\\s*[),]"),
            Pattern.compile("[\"']1\\.[0-9]+[\"']\\s*\\.(compareTo|localeCompare)\\("),
            Pattern.compile("\\.(compareTo|localeCompare)\\(\\s*[\"']1\\.[0-9]+[\"']"),
            Pattern.compile("(?i)\\b" + NAME + "\\s*(<=|>=|<|>)\\s*[\"']1\\.[0-9]"),
            Pattern.compile("(?i)[\"']1\\.[0-9]+[\"']\\s*(<=|>=|<|>)\\s*" + NAME + "\\b"),
            Pattern.compile("(?i)\\b" + NAME + "\\s*(<=|>=|<|>)\\s*" + NAME + "\\b(?!\\s*\\()"));

    private static Path repo() {
        String p = System.getProperty("rachana.repo.root");
        if (p == null || p.isBlank()) throw new IllegalStateException("system property rachana.repo.root is not set");
        return Paths.get(p).toAbsolutePath().normalize();
    }

    private static List<Path> under(Path dir, String... suffixes) throws Exception {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> s = Files.walk(dir)) {
            return s.filter(Files::isRegularFile).filter(f -> Arrays.stream(suffixes).anyMatch(x -> f.toString().endsWith(x)))
                    .filter(f -> !f.toString().contains("/target/") && !f.toString().contains("/node_modules/") && !f.toString().contains("/.venv/")
                            && !f.toString().contains("/dist/") && !f.toString().contains("/vendor/") && !f.toString().contains("/__pycache__/")
                            && !f.toString().endsWith(".min.js"))
                    .toList();
        }
    }

    @Test
    void noLevelIsOrderedAsText() throws Exception {
        Path r = repo();
        List<Path> files = new ArrayList<>(under(r.resolve("java"), ".java"));
        try (Stream<Path> pk = Files.list(r.resolve("js/packages"))) {
            for (Path p : pk.toList()) {
                for (String d : List.of("src", "bin", "server", "runners", "test")) files.addAll(under(p.resolve(d), ".js", ".mjs"));
            }
        }
        files.addAll(under(r.resolve("python"), ".py"));
        files.addAll(under(r.resolve("tools"), ".py", ".mjs"));
        files.addAll(under(r.resolve("eval"), ".py"));
        files.removeIf(f -> f.endsWith("LevelOrderGuardTest.java"));
        assertTrue(files.size() > 200, "the guard saw too few files: wrong root " + r);
        List<String> hits = new ArrayList<>();
        for (Path f : files) {
            int n = 0;
            for (String line : Files.readAllLines(f)) {
                n++;
                String code = line.strip();
                if (code.startsWith("//") || code.startsWith("*") || code.startsWith("#") || code.startsWith("/*")) continue;
                for (Pattern p : AS_TEXT) {
                    if (p.matcher(line).find()) {
                        hits.add(r.relativize(f) + ":" + n + ": " + code);
                        break;
                    }
                }
            }
        }
        assertTrue(hits.isEmpty(), "a level, since or contract ordered as text (\"1.10\" < \"1.9\"): use PanelKind.compareLevels in Java, "
                + "a tuple of integers in Python, the bundle's order in JavaScript:\n" + String.join("\n", hits));
    }
}
