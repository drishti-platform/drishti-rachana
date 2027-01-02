/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

import java.time.Instant;
import java.time.LocalDate;

/** The point in time a view reads: a business date, a known-at instant, or live (the latest). */
public record AsOf(LocalDate businessDate, Instant knownAt, boolean live) {

    public static final AsOf LATEST = new AsOf(null, null, true);

    /** A past reading: the business date and the time the data was known, either may be null. */
    public AsOf(LocalDate businessDate, Instant knownAt) {
        this(businessDate, knownAt, false);
    }

    /** The business date as known now. */
    public static AsOf of(LocalDate businessDate) {
        return new AsOf(businessDate, null, false);
    }

    /** Whether this is the live view: not a past date or a past knowledge time. */
    public boolean isLatest() {
        return live && knownAt == null;
    }

    /** The business date asked for, else {@code current}. */
    public LocalDate dateOr(LocalDate current) {
        return businessDate != null ? businessDate : current;
    }

    @Override
    public String toString() {
        return (live ? "live" : "") + (businessDate == null ? "" : (live ? " " : "") + businessDate) + (knownAt == null ? "" : "@" + knownAt);
    }
}
