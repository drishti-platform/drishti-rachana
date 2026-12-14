/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.conformance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ash.drishtiplatform.rachana.lib.LibraryLock;
import com.ash.drishtiplatform.rachana.lib.LibrarySet;
import com.ash.drishtiplatform.rachana.parse.Json;
import com.ash.drishtiplatform.rachana.profile.Grammar;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The compiler keeps the libraries it built: a hit answers what a miss answers, a changed file is never met by a stale grammar, the memo is bounded. */
class LibraryMemoTest {

    static final Path ROOT = Path.of("..", "..").toAbsolutePath().normalize();
    static final String ALERT = "libraries/core/examples/alert-banner.sutra.yaml";

    @BeforeEach
    void fresh() {
        Cases.init("core", List.of());
    }

    static Map<String, String> files(String... libs) throws IOException {
        Map<String, String> out = new LinkedHashMap<>();
        for (String lib : libs) {
            Path dir = ROOT.resolve("libraries").resolve(lib);
            try (Stream<Path> s = Files.walk(dir)) {
                for (Path p : s.filter(Files::isRegularFile).sorted().toList()) {
                    out.put("rachana_libs/" + lib + "/" + dir.relativize(p).toString().replace('\\', '/'), Files.readString(p));
                }
            }
        }
        return out;
    }

    static Map<String, String> tampered(Map<String, String> files) {
        Map<String, String> out = new LinkedHashMap<>(files);
        String first = out.keySet().stream().filter(k -> k.startsWith("rachana_libs/core/fragments/")).findFirst().orElseThrow();
        out.put(first, out.get(first) + "x");
        return out;
    }

    static Map<String, Object> request(String sutra, Map<String, String> files) {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("sutra", sutra);
        c.put("file", "board.sutra.yaml");
        c.put("since", Grammar.DEFAULT_LEVEL);
        c.put("files", files);
        return c;
    }

    static String check(String sutra, Map<String, String> files) {
        return Cases.run(Cases::problem, Json.write(request(sutra, files)));
    }

    static String view(String sutra, Map<String, String> files) {
        Map<String, Object> c = request(sutra, files);
        Map<String, Object> given = new LinkedHashMap<>();
        given.put("record", new LinkedHashMap<>());
        given.put("tables", new LinkedHashMap<>());
        c.put("given", given);
        return Cases.run(Cases::sutra, Json.write(c));
    }

    static String read(String path) throws IOException {
        return Files.readString(ROOT.resolve(path));
    }

    static Map<String, Map<String, String>> libs(Map<String, String> files) {
        Map<String, Map<String, String>> libs = new TreeMap<>();
        files.forEach((path, body) -> {
            String rest = path.substring("rachana_libs/".length());
            int slash = rest.indexOf('/');
            libs.computeIfAbsent(rest.substring(0, slash), k -> new TreeMap<>()).put(rest.substring(slash + 1), body);
        });
        return libs;
    }

    @Test
    void theSameLibrariesAreBuiltOnce() throws IOException {
        String sutra = read(ALERT);
        Map<String, String> f = files("core");
        String a = check(sutra, f);
        String b = check(sutra, f);
        assertEquals(a, b);
        assertTrue(a.contains("\"ok\":true"), a);
        assertEquals(1, LibraryMemo.misses());
        assertEquals(1, LibraryMemo.hits());
        view(sutra, f);
        assertEquals(2, LibraryMemo.hits());
    }

    @Test
    void aHitAnswersWhatAMissAnswers() throws IOException {
        List<String[]> cases = new ArrayList<>();
        try (Stream<Path> s = Files.list(ROOT.resolve("libraries/core/examples"))) {
            for (Path p : s.filter(x -> x.toString().endsWith(".sutra.yaml")).sorted().toList()) {
                cases.add(new String[] {"libraries/core/examples/" + p.getFileName(), "core"});
            }
        }
        cases.add(new String[] {"libraries/finance/examples/addon-breakdown-full.sutra.yaml", "core,finance"});
        for (String[] c : cases) {
            String sutra = read(c[0]);
            Map<String, String> f = files(c[1].split(","));
            LibraryMemo.clear();
            String m1 = check(sutra, f);
            String m2 = view(sutra, f);
            assertEquals(m1, check(sutra, f), c[0]);
            assertEquals(m2, view(sutra, f), c[0]);
        }
        assertTrue(LibraryMemo.hits() > 0);
    }

    @Test
    void aChangedFileNeverMeetsAStaleGrammar() throws IOException {
        String sutra = read(ALERT);
        Map<String, String> good = files("core");
        String first = check(sutra, good);
        assertTrue(first.contains("\"ok\":true"), first);
        String bad = check(sutra, tampered(good));
        assertTrue(bad.contains("\"ok\":false") && bad.contains("RCH-2113"), bad);
        assertEquals(2, LibraryMemo.misses());
        long hits = LibraryMemo.hits();
        assertEquals(first, check(sutra, good));
        assertEquals(hits + 1, LibraryMemo.hits());
        LibraryMemo.clear();
        String bad2 = check(sutra, tampered(good));
        assertTrue(bad2.contains("RCH-2113"), bad2);
        assertEquals(first, check(sutra, good));
    }

    @Test
    void aBrokenLibraryIsVerifiedEveryTime() throws IOException {
        String sutra = read(ALERT);
        Map<String, String> bad = tampered(files("core"));
        String a = check(sutra, bad);
        String b = check(sutra, bad);
        assertEquals(a, b);
        assertTrue(a.contains("RCH-2113"), a);
    }

    @Test
    void theKeyIsTheExactContent() throws IOException {
        Map<String, String> f = files("core");
        LibrarySet first = LibraryMemo.of(libs(f), null, null);
        assertSame(first, LibraryMemo.of(libs(new LinkedHashMap<>(f)), null, null));

        Map<String, Map<String, String>> changedText = libs(f);
        Map<String, String> core = changedText.get("core");
        String k = core.keySet().iterator().next();
        core.put(k, core.get(k) + "x");
        assertNotSame(first, LibraryMemo.of(changedText, null, null));

        Map<String, Map<String, String>> added = libs(f);
        added.get("core").put("zz-extra.txt", "x");
        assertNotSame(first, LibraryMemo.of(added, null, null));

        Map<String, Map<String, String>> removed = libs(f);
        removed.get("core").remove(k);
        assertNotSame(first, LibraryMemo.of(removed, null, null));

        Map<String, Map<String, String>> renamed = libs(f);
        renamed.get("core").put(k + ".renamed", renamed.get("core").remove(k));
        assertNotSame(first, LibraryMemo.of(renamed, null, null));

        Map<String, Map<String, String>> other = new TreeMap<>();
        other.put("other", libs(f).get("core"));
        assertNotSame(first, LibraryMemo.of(other, null, null));

        String core1 = libs(f).get("core").get("core.rachana-lib.yaml");
        assertNotNull(core1);
        LibraryLock lock = LibraryLock.of(List.of(new LibraryLock.Entry("core", "1.0.0", "0".repeat(96), "test", null, null)));
        String body = lock.write();
        LibraryLock read = LibraryLock.read(body);
        LibrarySet locked = LibraryMemo.of(libs(f), body, read);
        assertNotSame(first, locked);
        assertNotNull(locked.lock());
        assertSame(locked, LibraryMemo.of(libs(f), body, LibraryLock.read(body)));
        assertNull(LibraryMemo.of(libs(f), null, null).lock());
    }

    @Test
    void theMemoIsBounded() {
        List<Map<String, Map<String, String>>> sets = new ArrayList<>();
        for (int i = 0; i < LibraryMemo.MAX_ENTRIES + 1; i++) {
            Map<String, Map<String, String>> m = new TreeMap<>();
            m.put("x", new TreeMap<>(Map.of("a.txt", "set " + i)));
            sets.add(m);
            LibraryMemo.of(m, null, null);
        }
        assertEquals(LibraryMemo.MAX_ENTRIES, LibraryMemo.size());
        long misses = LibraryMemo.misses();
        LibraryMemo.of(sets.get(0), null, null);
        assertEquals(misses + 1, LibraryMemo.misses());
        long hits = LibraryMemo.hits();
        LibraryMemo.of(sets.get(sets.size() - 1), null, null);
        assertEquals(hits + 1, LibraryMemo.hits());
        int size = LibraryMemo.size();
        Map<String, Map<String, String>> big = new TreeMap<>();
        big.put("big", new TreeMap<>(Map.of("a.txt", "y".repeat(LibraryMemo.MAX_CHARS + 1))));
        assertNotNull(LibraryMemo.of(big, null, null));
        assertEquals(size, LibraryMemo.size());
    }

    @Test
    void manyThreadsShareOneSet() throws Exception {
        int contents = 3;
        int threads = 8;
        LibrarySet[] seen = new LibrarySet[contents];
        CountDownLatch go = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        List<Thread> all = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            Thread th = new Thread(() -> {
                try {
                    go.await();
                    for (int i = 0; i < 50; i++) {
                        int c = i % contents;
                        Map<String, Map<String, String>> m = new TreeMap<>();
                        m.put("x", new TreeMap<>(Map.of("a.txt", "content " + c)));
                        LibrarySet s = LibraryMemo.of(m, null, null);
                        synchronized (seen) {
                            if (seen[c] == null) {
                                seen[c] = s;
                            } else if (seen[c] != s) {
                                failure.compareAndSet(null, new AssertionError("two sets for content " + c));
                            }
                        }
                    }
                } catch (Throwable e) {
                    failure.compareAndSet(null, e);
                }
            });
            all.add(th);
            th.start();
        }
        go.countDown();
        for (Thread th : all) {
            th.join();
        }
        assertNull(failure.get());
        assertEquals(contents, LibraryMemo.size());
    }
}
