/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.compat;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * CG3, the customer corpus (SUTRA_EXPANSION 6.5, 6.6). Per corpus under compat/customers/: it is exactly as exported (manifest); every
 * Sutra and block it lists is present; every Sutra compiles, with the corpus's blocks, to the recorded problem list, canonical model
 * text and plan, byte for byte, on Core's compiler with the conformance suite's Drishti profile ({@link CoreRuntime}; the reference
 * bridge only when asked for); every recorded bind ({@code binds/}: the
 * reference binder's ViewModel of each Sutra over a synthetic record, gate finding F13) replays through a RecordedHost into Core's binder
 * to the same bytes, or is listed with its reason in tools/split/known-differences.txt. No re-record flag exists here: a corpus arrives only from a release
 * of the customer.
 */
class CustomerCorpusTest {

    @Test
    void thereIsAtLeastOneCorpus() throws Exception {
        assertFalse(Corpus.all().isEmpty(), "compat/customers/ holds no corpus");
    }

    @Test
    void everyCorpusIsExactlyAsExported() throws Exception {
        for (Corpus c : Corpus.all()) assertEquals(List.of(), c.manifestDifferences(), c.name() + " differs from its manifest");
    }

    @Test
    void everyListedFileIsPresentWithItsCompiledDocument() throws Exception {
        for (Corpus c : Corpus.all()) {
            Map<String, Object> groups = Json.object(Json.parse(Files.readString(c.dir().resolve("groups.json"))));
            int sutras = 0;
            for (Object g : Json.array(groups.get("groups"))) {
                Map<String, Object> m = Json.object(g);
                for (Object f : Json.array(m.get("sutras"))) {
                    sutras++;
                    assertTrue(Files.isRegularFile(c.dir().resolve("sutras").resolve((String) f)), c.name() + " lacks " + f);
                    assertTrue(Files.isRegularFile(c.dir().resolve("compiled").resolve(f + ".json")), c.name() + " has no compiled document for " + f);
                }
                for (Object f : Json.array(m.get("blocks"))) assertTrue(Files.isRegularFile(c.dir().resolve("blocks").resolve((String) f)), c.name() + " lacks " + f);
            }
            Map<String, Object> v = Json.object(Json.parse(Files.readString(c.dir().resolve("VERSION.json"))));
            assertEquals(((java.math.BigDecimal) v.get("sutras")).intValue(), sutras, c.name() + " VERSION.json count");
        }
    }

    @Test
    void theShippedSutrasCompileToTheRecordedDocuments() throws Exception {
        CorpusRuntime rt = CorpusRuntime.choose(Map.of("rachana.compat.runtime", System.getProperty("rachana.compat.runtime", "core"),
                "rachana.reference.classpath", System.getProperty("rachana.reference.classpath", "")));   // never skipped: no runtime fails
        for (Corpus c : Corpus.all()) {
            Path out = Files.createTempDirectory("rachana-compat-out-");
            try {
                rt.compileAll(c, out);
                List<String> diffs = new ArrayList<>();
                int compared = 0;
                Path recorded = c.dir().resolve("compiled");
                try (Stream<Path> s = Files.walk(recorded)) {
                    for (Path f : s.filter(Files::isRegularFile).toList()) {
                        Path rel = recorded.relativize(f);
                        Path got = out.resolve("compiled").resolve(rel.toString());
                        if (rel.toString().endsWith(".json")) compared++;
                        if (!Files.exists(got)) diffs.add("not produced: " + rel);
                        else if (!Arrays.equals(Files.readAllBytes(f), Files.readAllBytes(got))) diffs.add("differs: " + rel + (diffs.isEmpty()
                                ? "\n--- recorded\n" + Files.readString(f) + "--- " + rt.name() + "\n" + Files.readString(got) : ""));
                    }
                }
                try (Stream<Path> s = Files.walk(out.resolve("compiled"))) {
                    for (Path f : s.filter(Files::isRegularFile).toList())
                        if (!Files.exists(recorded.resolve(out.resolve("compiled").relativize(f).toString()))) diffs.add("not recorded: " + f.getFileName());
                }
                assertEquals(List.of(), diffs, c.name() + " via " + rt.name() + ": " + diffs.size() + " differences");
                Map<String, Object> v = Json.object(Json.parse(Files.readString(c.dir().resolve("VERSION.json"))));
                assertEquals(((java.math.BigDecimal) v.get("sutras")).intValue(), compared, c.name() + ": every Sutra compared, byte for byte");
            } finally {
                ReferenceBridgeRuntime.deleteTree(out);
            }
        }
    }

    @Test
    void theDrishtiProfileCaseFilesAreInTheCorpus() throws Exception {
        for (Corpus c : Corpus.all()) {
            for (String kind : List.of("cases", "problems")) {
                Path d = c.dir().resolve(kind);
                assertTrue(Files.isDirectory(d), c.name() + " has no " + kind + "/");
                try (Stream<Path> s = Files.walk(d)) {
                    for (Path f : s.filter(Files::isRegularFile).toList()) {
                        String head = String.join("\n", Files.readAllLines(f).stream().limit(12).toList());
                        assertTrue(head.matches("(?s).*\\nprofile:.*drishti.*"), f + " is not a Drishti-profile case file");
                    }
                }
            }
        }
    }
}
