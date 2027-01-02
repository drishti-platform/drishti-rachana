/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.compat;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * CG1, frozen cases. {@code conformance/1/FROZEN.sha384} lists the hash of every case file as of the last released language minor
 * ({@code tools/regime/freeze.py} writes it when a release creates a level). Its header says {@code # state: pre-release} (the
 * format is checked and every listed file must exist) or {@code # state: released <tag>} (every listed file must hash as listed: a
 * case is added, never edited, never removed). Every case file of a released level is listed; a later release adds its lines at the
 * end ({@code freeze.py --append <tag>}, the tag as a third column). A file with a case of {@code since} above the newest tag's level
 * is not yet due (before a release state, every file is due).
 */
class FrozenCasesTest {
    static final Pattern LINE = Pattern.compile("([0-9a-f]{96})  (\\S+)(?:  v1\\.(\\d+)\\.\\d+)?");

    static Path cases() { return Corpus.repoRoot().resolve("conformance/1"); }

    /** {@code appended}: the highest language level of the tags on the appended lines (0: none). */
    record Frozen(String state, Map<String, String> hashes, int appended) { }

    static Frozen read(List<String> lines) {
        String state = null;
        Map<String, String> h = new TreeMap<>();
        int appended = 0;
        for (String l : lines) {
            if (l.startsWith("# state:")) state = l.substring(8).trim();
            if (l.isBlank() || l.startsWith("#")) continue;
            Matcher m = LINE.matcher(l);
            if (!m.matches()) throw new AssertionError("FROZEN.sha384: not '<sha384>  <path>': " + l);
            if (h.put(m.group(2), m.group(1)) != null) throw new AssertionError("FROZEN.sha384: listed twice: " + m.group(2));
            if (m.group(3) != null) appended = Math.max(appended, Integer.parseInt(m.group(3)));
        }
        if (state == null) throw new AssertionError("FROZEN.sha384: no '# state:' header");
        return new Frozen(state, h, appended);
    }

    /** The differences from the listed hashes: edited or removed files. */
    static List<String> differences(Frozen f, Path root) throws Exception {
        List<String> d = new ArrayList<>();
        for (var e : f.hashes().entrySet()) {
            Path p = root.resolve(e.getKey());
            if (!Files.isRegularFile(p)) d.add("removed: " + e.getKey());
            else if (!Corpus.sha384(Files.readAllBytes(p)).equals(e.getValue())) d.add("edited: " + e.getKey());
        }
        return d;
    }

    @Test
    void theFrozenFileIsWellFormedAndListsOnlyCaseFiles() throws Exception {
        Frozen f = read(Files.readAllLines(cases().resolve("FROZEN.sha384")));
        assertTrue(f.state().equals("pre-release") || f.state().startsWith("released "), "state: " + f.state());
        if (f.state().equals("pre-release")) {
            for (String p : f.hashes().keySet()) assertTrue(Files.isRegularFile(cases().resolve(p)), "listed but absent: " + p);
        }
        for (String p : f.hashes().keySet()) assertTrue(p.endsWith(".yaml") && !p.startsWith("/"), "not a case file path: " + p);
    }

    @Test
    void aReleasedLevelsCaseFilesAreUnchanged() throws Exception {
        Frozen f = read(Files.readAllLines(cases().resolve("FROZEN.sha384")));
        if (f.state().equals("pre-release")) return;   // nothing is released before v0.9.0
        assertEquals(List.of(), differences(f, cases()), "a case is added, never edited (CG1)");
    }

    @Test
    void theCheckSeesAnEditAndARemoval() throws Exception {
        Path d = Files.createTempDirectory("rachana-frozen-");
        try {
            Files.writeString(d.resolve("a.yaml"), "one");
            Files.writeString(d.resolve("b.yaml"), "two");
            Frozen f = new Frozen("released v0", new TreeMap<>(Map.of("a.yaml", Corpus.sha384("one".getBytes()), "b.yaml", Corpus.sha384("two".getBytes()))), 0);
            assertEquals(List.of(), differences(f, d));
            Files.writeString(d.resolve("a.yaml"), "edited");
            Files.delete(d.resolve("b.yaml"));
            assertEquals(List.of("edited: a.yaml", "removed: b.yaml"), differences(f, d));
        } finally {
            ReferenceBridgeRuntime.deleteTree(d);
        }
    }

    private static final Pattern SINCE = Pattern.compile("\\bsince: *[\"']?1\\.(\\d+)");

    /** The case files that should be listed and are not: all of them, less those above a released tag's language level. */
    static List<String> unlisted(Frozen f, Path root) throws Exception {
        Matcher tag = Pattern.compile("released v1\\.(\\d+)\\..*").matcher(f.state());
        int released = tag.matches() ? Math.max(Integer.parseInt(tag.group(1)), f.appended()) : Integer.MAX_VALUE;
        List<String> missing = new ArrayList<>();
        try (Stream<Path> s = Files.walk(root)) {
            for (Path p : s.filter(x -> x.toString().endsWith(".yaml")).sorted().toList()) {
                String rel = root.relativize(p).toString().replace('\\', '/');
                if (rel.startsWith("schema/") || f.hashes().containsKey(rel)) continue;
                if (SINCE.matcher(Files.readString(p)).results().noneMatch(m -> Integer.parseInt(m.group(1)) > released)) missing.add(rel);
            }
        }
        return missing;
    }

    @Test
    void everyCaseFileOfAReleasedLevelIsListed() throws Exception {
        List<String> missing = unlisted(read(Files.readAllLines(cases().resolve("FROZEN.sha384"))), cases());
        assertTrue(missing.isEmpty(), () -> missing.size() + " case files are not in FROZEN.sha384 (tools/regime/freeze.py writes it; --append <tag> on a released file): " + missing);
    }

    @Test
    void theListingCheckSeesAMissingFileAndWaitsForALaterLevel() throws Exception {
        Path d = Files.createTempDirectory("rachana-unlisted-");
        try {
            Files.writeString(d.resolve("old.yaml"), "- since: \"1.2\"\n");
            Files.writeString(d.resolve("new.yaml"), "- since: \"1.2\"\n- since: \"1.14\"\n");
            assertEquals(List.of("old.yaml"), unlisted(new Frozen("released v1.13.0", new TreeMap<>(), 0), d));
            assertEquals(List.of("new.yaml", "old.yaml"), unlisted(new Frozen("released v1.13.0", new TreeMap<>(), 14), d));   // 1.14 appended
            assertEquals(List.of("new.yaml", "old.yaml"), unlisted(new Frozen("pre-release", new TreeMap<>(), 0), d));
        } finally {
            ReferenceBridgeRuntime.deleteTree(d);
        }
    }
}
