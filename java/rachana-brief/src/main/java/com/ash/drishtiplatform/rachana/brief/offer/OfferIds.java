/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.offer;

import com.ash.drishtiplatform.rachana.brief.Canon;

/**
 * Offer ids: a prefix and ten hex characters of the SHA-256 of the name (architecture 2.6), so the same name has the same id in every Offer and
 * answers survive a refreshed Offer. Models are {@code name@major}; `m:` measure, `c:` field ({@code model/field}), `f:` fragment, `h:` theme,
 * `p:` perspective.
 */
public final class OfferIds {
    private OfferIds() {}

    public static String measure(String model, String name) {
        return of("m:", model + "/" + name);
    }

    public static String field(String model, String name) {
        return of("c:", model + "/" + name);
    }

    public static String fragment(String ref) {
        return of("f:", ref);
    }

    public static String theme(String name) {
        return of("h:", name);
    }

    public static String perspective(String model, String name) {
        return of("p:", model + "/" + name);
    }

    private static String of(String prefix, String name) {
        return prefix + Canon.sha256(name).substring(0, 10);
    }
}
