/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.conformance;

import com.ash.drishtiplatform.rachana.lib.LibraryBundle;
import com.ash.drishtiplatform.rachana.lib.LibraryLock;
import com.ash.drishtiplatform.rachana.lib.LibraryResolver;
import com.ash.drishtiplatform.rachana.lib.LibrarySet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The libraries the compiler built, kept for the life of the process: the {@link LibrarySet} of the last {@link #MAX_ENTRIES} distinct
 * sets of library files, so a request that sends the same files does not verify and read them again. The key is the exact content (every
 * path and text of every {@code rachana_libs/<library>/} file, and the text of {@code rachana.lock}), compared by equality, so a changed,
 * added, removed or renamed file is always a miss. A set of more than {@link #MAX_CHARS} characters is built and answered, and not kept;
 * no answer and no failure is ever kept.
 */
final class LibraryMemo {

    static final int MAX_ENTRIES = 8;
    static final int MAX_CHARS = 4_000_000;
    private static final Object LOCK = new Object();
    private static final List<Entry> ENTRIES = new ArrayList<>();          // most recently used first
    private static long hits;
    private static long misses;

    private record Entry(Map<String, Map<String, String>> libs, String lockBody, LibrarySet set) { }

    private LibraryMemo() {
    }

    /** The libraries of exactly these files and this lock: kept from an earlier request when every path and text is equal, else built as before. */
    static LibrarySet of(Map<String, Map<String, String>> libs, String lockBody, LibraryLock lock) {
        synchronized (LOCK) {
            for (int i = 0; i < ENTRIES.size(); i++) {
                Entry e = ENTRIES.get(i);
                if (Objects.equals(e.lockBody(), lockBody) && e.libs().equals(libs)) {
                    if (i > 0) {
                        ENTRIES.remove(i);
                        ENTRIES.add(0, e);
                    }
                    hits++;
                    return e.set();
                }
            }
            misses++;
            List<LibraryBundle> bundles = new ArrayList<>();
            libs.forEach((n, fs) -> bundles.add(LibraryBundle.ofText(n, fs, "folder:rachana_libs/" + n)));
            LibrarySet set = LibrarySet.of(LibraryResolver.of(bundles));
            if (lock != null) {
                set = set.locked(lock);
            }
            if (chars(libs) <= MAX_CHARS) {
                ENTRIES.add(0, new Entry(libs, lockBody, set));
                while (ENTRIES.size() > MAX_ENTRIES) {
                    ENTRIES.remove(ENTRIES.size() - 1);
                }
            }
            return set;
        }
    }

    private static long chars(Map<String, Map<String, String>> libs) {
        long n = 0;
        for (Map<String, String> files : libs.values()) {
            for (Map.Entry<String, String> f : files.entrySet()) {
                n += f.getKey().length() + f.getValue().length();
            }
        }
        return n;
    }

    static void clear() {
        synchronized (LOCK) {
            ENTRIES.clear();
            hits = 0;
            misses = 0;
        }
    }

    static long hits() {
        synchronized (LOCK) {
            return hits;
        }
    }

    static long misses() {
        synchronized (LOCK) {
            return misses;
        }
    }

    static int size() {
        synchronized (LOCK) {
            return ENTRIES.size();
        }
    }
}
