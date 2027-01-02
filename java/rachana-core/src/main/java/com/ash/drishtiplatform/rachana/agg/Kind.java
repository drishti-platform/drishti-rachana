/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.agg;

import com.ash.drishtiplatform.rachana.internal.CoreText;

/** How an aggregate's partial states combine: exactly (mergeable), approximately (a sketch), or not at all (holistic). */
public enum Kind {
    /** Partial states of parts of the data combine into the exact result. */
    MERGEABLE,
    /** Partial states combine into an approximate result. */
    SKETCH,
    /** The result needs every value at once. */
    HOLISTIC;

    /** The lower-case word the catalogue and the documents use. */
    public String word() {
        return CoreText.lower(name());
    }
}
