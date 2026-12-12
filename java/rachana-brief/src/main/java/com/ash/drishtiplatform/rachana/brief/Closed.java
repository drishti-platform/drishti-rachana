/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief;

import java.util.List;

/**
 * The closed lists of Brief 2 and Plan 1. A closed list never changes within a major (rule 2.1): names only grow in an open list, never here.
 * {@code freeze/names.txt} (test resources) holds a snapshot of every name; BriefFreezeTest fails when one is removed or renamed.
 */
public final class Closed {
    private Closed() {}

    public static final List<String> WANT_TYPE = List.of("analytic", "fragment", "kind", "unknown");
    public static final List<String> SHAPE = List.of("headline", "ranking", "trend", "share", "composition", "distribution", "relation", "comparison",
            "geo", "detail", "matrix");
    public static final List<String> ROLE = List.of("axis", "legend", "split", "rows", "columns", "details", "location", "x", "y", "size");
    /** The operators of {@code QueryRequest.OPS} (C3), plus {@code top}. */
    public static final List<String> OP = List.of("eq", "ne", "in", "not-in", "lt", "le", "gt", "ge", "between", "contains", "starts-with", "has", "any-of",
            "all-of", "is-null", "not-null", "top");
    public static final List<String> DIR = List.of("asc", "desc");
    public static final List<String> CONTROL_KIND = List.of("multi-select", "dropdown", "date-range", "number-range", "relative-date", "top-n", "search");
    public static final List<String> SCOPE = List.of("page", "report");
    public static final List<String> ORIGIN_FORMAT = List.of("passage", "canvas", "sutra");
    public static final List<String> ORIGIN_READER = List.of("strict/2", "planner/2");
    public static final List<String> ARG_TYPE = List.of("string", "number", "date", "boolean");
    /**
     * The relative windows of {@code RelativeDates} (control package), written out: a name, with {@code N} for the counted ones
     * ({@code last-N-days} is "last 5 days" with {@code periodN} 5). RelativeDates and this list are checked against each other by a test.
     */
    public static final List<String> PERIOD = List.of("today", "yesterday", "previous-business-day", "this-week", "this-month", "month-to-date", "last-month",
            "year-to-date", "last-N-days", "last-N-business-days", "next-N-days", "next-N-business-days");
    /** The plan entry states and who chose (Plan 1, unchanged from architecture 2.4). */
    public static final List<String> STATE = List.of("exact", "inferred", "question", "unbound", "left-out");
    public static final List<String> BY = List.of("file", "rule", "agent", "person");
    public static final List<String> CONFIDENCE = List.of("exact", "strong", "weak", "none");
    /** The kinds of an Offer name the strict reader looks up. */
    public static final List<String> NAME_KIND = List.of("model", "measure", "field", "fragment", "theme");
    /** The types a field or a fragment parameter has. */
    public static final List<String> VALUE_TYPE = List.of("string", "number", "date", "boolean", "unknown");

    public static boolean has(List<String> list, String v) {
        return v != null && list.contains(v);
    }
}
