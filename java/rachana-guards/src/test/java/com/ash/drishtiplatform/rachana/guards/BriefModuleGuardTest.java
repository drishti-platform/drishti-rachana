/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.guards;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import org.junit.jupiter.api.Test;

/**
 * The strict passage pipeline (C4 sections 3 and 4, W8c): the reader is pure code, so it imports no binder, no Offer, no plan, no AI and no HTTP client;
 * later steps (binder, composer) never import a reader's format; and nothing in the reactor but rachana-brief and its tests names the brief packages.
 */
class BriefModuleGuardTest {
    private static final String BRIEF = "com.ash.drishtiplatform.rachana.brief";
    private static final Pattern IMPORT = Pattern.compile("(?m)^import\\s+(static\\s+)?([\\w.]+?)(\\.\\*|;|\\.[A-Z]\\w*)");

    private static List<Path> sources(String pkgDir) throws Exception {
        Path dir = Sources.javaRoot().resolve("rachana-brief/src/main/java/com/ash/drishtiplatform/rachana/brief").resolve(pkgDir);
        assertTrue(Files.isDirectory(dir), "the module is there: " + dir);
        try (var s = Files.walk(dir)) {
            return Sources.nonEmpty(s.filter(p -> p.toString().endsWith(".java")).toList());
        }
    }

    private static Set<String> imports(Path f) throws Exception {
        String code = Files.readString(f);
        Set<String> out = new TreeSet<>();
        Matcher m = IMPORT.matcher(code);
        while (m.find()) out.add(m.group(2) + m.group(3));
        Matcher q = Pattern.compile("(com\\.ash\\.drishtiplatform\\.[\\w.]+|java\\.net\\.http[\\w.]*|java\\.net\\.[A-Z]\\w*)").matcher(code.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\\n]*", ""));
        while (q.find()) out.add(q.group(1));
        return out;
    }

    @Test
    void theReaderIsPureCode() throws Exception {
        List<String> bad = new ArrayList<>();
        for (Path f : sources("read")) {
            for (String i : imports(f)) {
                boolean values = i.startsWith(BRIEF + ".Brief") || i.startsWith(BRIEF + ".Canon") || i.startsWith(BRIEF + ".Closed") || i.startsWith(BRIEF + ".RmkCodes")
                        || i.startsWith(BRIEF + ".read") || i.equals(BRIEF + ".Fields") || i.equals(BRIEF + ".Value");
                if (i.startsWith(BRIEF) && !values) bad.add(f.getFileName() + " imports " + i);
                if (i.startsWith("com.ash.drishtiplatform.") && !i.startsWith(BRIEF)) bad.add(f.getFileName() + " imports " + i + " (the reader needs the brief values only)");
                if (i.contains("drishti-ai") || i.contains(".ai.") || i.startsWith("java.net")) bad.add(f.getFileName() + " imports " + i);
            }
        }
        assertTrue(bad.isEmpty(), "the strict reader must be pure code: " + bad);
    }

    @Test
    void theValuesKnowNoPipelineStep() throws Exception {
        List<String> bad = new ArrayList<>();
        for (String pkg : List.of("offer", "plan")) {
            for (Path f : sources(pkg)) {
                for (String i : imports(f)) {
                    if (i.startsWith("java.net") || i.contains(".ai.")) bad.add(f.getFileName() + " imports " + i);
                    if (i.startsWith(BRIEF + ".read") && !f.getFileName().toString().equals("OfferVocabulary.java")) bad.add(f.getFileName() + " imports the reader: " + i);
                }
            }
        }
        assertTrue(bad.isEmpty(), bad.toString());
    }

    @Test
    void theModuleHasNoAiAndNoHttpAndCoreDoesNotNameIt() throws Exception {
        Path pom = Sources.javaRoot().resolve("rachana-brief/pom.xml");
        String t = Files.readString(pom);
        assertFalse(t.contains("drishti-ai") || t.contains("httpclient") || t.contains("okhttp"), "no AI and no HTTP client in the module's dependencies");
        List<String> hits = new ArrayList<>();
        for (String module : List.of("rachana-api", "rachana-core", "rachana-js", "rachana-data", "rachana-live", "rachana-tools")) {
            Path dir = Sources.javaRoot().resolve(module);
            if (!Files.isDirectory(dir)) continue;
            try (var s = Files.walk(dir)) {
                for (Path f : s.filter(p -> p.toString().endsWith(".java")).filter(p -> !p.toString().contains("/target/")).toList()) {
                    if (Files.readString(f).contains(BRIEF + ".")) hits.add(f.toString());
                }
            }
        }
        assertTrue(hits.isEmpty(), "the brief packages are named outside rachana-brief: " + hits);
    }
}
