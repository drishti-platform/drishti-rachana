/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.app;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Where a host finds an application document by name (SPEC 2.18.1, 2.18.2): memory, a folder, a library or a pack, never the network. A page's
 * {@code app:} is resolved here when it compiles; an application the host does not have is {@code RCH-2155}.
 */
@FunctionalInterface
public interface AppResolver {

    /** The application named {@code name}, or null when the host does not have it. */
    AppDocument app(String name);

    /** A resolver that has no application. */
    static AppResolver none() {
        return name -> null;
    }

    /** A resolver over these documents, by name (the first of a name wins). */
    static AppResolver of(List<AppDocument> apps) {
        Map<String, AppDocument> m = new LinkedHashMap<>();
        apps.forEach(a -> m.putIfAbsent(a.name(), a));
        return m::get;
    }

    /** This resolver with {@code doc} in front (checkApp: the pages compile against the document being checked). */
    default AppResolver with(AppDocument doc) {
        return name -> doc != null && doc.name().equals(name) ? doc : app(name);
    }
}
