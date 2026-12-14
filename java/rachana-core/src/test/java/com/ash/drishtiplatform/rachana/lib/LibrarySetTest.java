/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.lib;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ash.drishtiplatform.rachana.SutraException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** A bundle object a resolver hands again is hashed once; a new bundle object is never served from an old hash. */
class LibrarySetTest {

    static final Path CORE = Path.of("..", "..").toAbsolutePath().normalize().resolve("libraries/core");

    static LibraryBundle core() throws IOException {
        Map<String, byte[]> files = new TreeMap<>();
        try (Stream<Path> s = Files.walk(CORE)) {
            for (Path p : s.filter(Files::isRegularFile).toList()) {
                files.put(CORE.relativize(p).toString().replace('\\', '/'), Files.readAllBytes(p));
            }
        }
        return LibraryBundle.ofBytes("core", files, "folder:" + CORE);
    }

    static LibraryBundle changed(LibraryBundle core) {
        Map<String, byte[]> files = new TreeMap<>(core.files());
        String first = files.keySet().stream().filter(k -> k.startsWith("fragments/")).findFirst().orElseThrow();
        byte[] old = files.get(first);
        byte[] more = new byte[old.length + 1];
        System.arraycopy(old, 0, more, 0, old.length);
        more[old.length] = '\n';
        files.put(first, more);
        return LibraryBundle.ofBytes("core", files, core.source());
    }

    private static boolean has(SutraException e, String code) {
        return e.problems().stream().anyMatch(p -> p.code().equals(code));
    }

    @Test
    void aBundleHandedAgainGivesTheSameLibrary() throws IOException {
        LibraryBundle core = core();
        LibrarySet set = LibrarySet.of(LibraryResolver.of(List.of(core)));
        Library a = set.load("core", 1);
        assertNotNull(a);
        assertSame(a, set.load("core", 1));
        assertEquals(core.sha384(), a.sha384());
    }

    @Test
    void aNewBundleIsNeverServedFromTheOldHash() throws IOException {
        LibraryBundle a = core();
        LibraryBundle b = changed(a);
        List<LibraryBundle> order = new ArrayList<>(List.of(a, b, b, a));
        LibraryResolver handing = new LibraryResolver() {
            @Override
            public Optional<LibraryBundle> resolve(String name, String constraint) {
                return Optional.of(order.remove(0));
            }

            @Override
            public List<LibraryRef> list() {
                return List.of();
            }
        };
        LibrarySet set = LibrarySet.of(handing);
        Library first = set.load("core", 1);
        SutraException e = assertThrows(SutraException.class, () -> set.load("core", 1));
        assertTrue(has(e, "RCH-2113"), e.problems().toString());
        assertThrows(SutraException.class, () -> set.load("core", 1));
        assertSame(first, set.load("core", 1));
    }

    @Test
    void aLockStillRefusesOtherBytes() throws IOException {
        LibraryBundle core = core();
        LibraryLock lock = LibraryLock.of(List.of(new LibraryLock.Entry("core", core.version(), "0".repeat(96), "test", null, null)));
        LibrarySet set = LibrarySet.of(LibraryResolver.of(List.of(core))).locked(lock);
        for (int i = 0; i < 2; i++) {
            SutraException e = assertThrows(SutraException.class, () -> set.load("core", 1));
            assertTrue(has(e, "RCH-2113"), e.problems().toString());
        }
    }
}
