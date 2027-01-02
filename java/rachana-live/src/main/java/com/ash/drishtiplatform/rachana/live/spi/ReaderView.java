/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.live.spi;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import com.ash.drishtiplatform.rachana.model.Ordered;

/**
 * What one reader may see of one table (LIVE_TABLES 5), made by the host's {@link Authoriser} for each request and never kept beyond it
 * and the reader's own subscription.
 *
 * @param audience everything that decides what the reader sees, as text: two readers with equal audiences share an index; no one else reads it
 * @param rowFilter a filter tree and-ed with every query and subscription and pushed to the source, or null for every row
 * @param maskedColumns columns sent as {@code {"$masked": true}}; filter, sort and group run on the masked row
 * @param rowTest an in-process row rule (on the stored row) for a rule that is code, or null; not pushed down
 * @param redact an in-process redactor (on the row after the masks), or null
 * @param editableColumns the columns this reader may edit (empty: read-only)
 * @param readOnlyReason why the reader may not edit, in words, or null
 * @param maskReasons the reason word of each masked column ({@code column -> word}, PROTOCOL 3.2): a masked value of that column is
 *     sent as {@code {"$masked": true, "reason": word}}. A word the host has not registered ({@code LiveTables.maskReasons}) is not sent:
 *     the plain mask is
 * @param notices facts about this reader's scope that every rows and query answer carries ({@code [{id, text, tone?}]}, PROTOCOL 11),
 *     derived from the reader's rights, never from rows
 */
public record ReaderView(String audience, Object rowFilter, Set<String> maskedColumns, Predicate<Map<String, Object>> rowTest,
        UnaryOperator<Map<String, Object>> redact, Set<String> editableColumns, String readOnlyReason, Map<String, String> maskReasons,
        List<Map<String, Object>> notices) {

    /** Fills what was left out: no audience, no masked and no editable columns. */
    public ReaderView {
        audience = audience == null ? "" : audience;
        maskedColumns = maskedColumns == null ? Set.of() : Ordered.copySet(maskedColumns);
        editableColumns = editableColumns == null ? Set.of() : Ordered.copySet(editableColumns);
        maskReasons = maskReasons == null ? Map.of() : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(maskReasons));
        notices = notices == null ? List.of() : List.copyOf(notices);
    }

    /** A view without reasons or notices. */
    public ReaderView(String audience, Object rowFilter, Set<String> maskedColumns, Predicate<Map<String, Object>> rowTest,
            UnaryOperator<Map<String, Object>> redact, Set<String> editableColumns, String readOnlyReason) {
        this(audience, rowFilter, maskedColumns, rowTest, redact, editableColumns, readOnlyReason, null, null);
    }

    /** A reader who sees every row as stored and may edit nothing. */
    public static ReaderView all() {
        return new ReaderView("", null, Set.of(), null, null, Set.of(), "no rights were given");
    }

    /** True when the reader sees every row and every value as stored. */
    public boolean unrestricted() {
        return rowFilter == null && rowTest == null && redact == null && maskedColumns.isEmpty();
    }
}
