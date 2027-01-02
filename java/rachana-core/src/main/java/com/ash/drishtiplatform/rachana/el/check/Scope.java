/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.el.check;

import com.ash.drishtiplatform.rachana.internal.CoreText;
import java.util.Locale;

/**
 * Where an expression is written decides what it may name (spec/1/SPEC.md §28 2.2; moved from DEL, SPEC.md §28 section 3.3.1).
 *
 * <ul>
 *   <li>{@link #ROW}: a table's column {@code expr}, its {@code filter}, {@code keep:}; a dataset's derive and calculated columns, MQ and
 *       DSQL row filters: the source ({@code $}, {@code @}, {@code ^}) or the columns of one table, {@code related()} one hop,
 *       {@code param.x}; one value per row; no aggregate.</li>
 *   <li>{@link #RULE}: a row rule (a table's {@code rules[].where}, a model's {@code security.rows}): the columns and {@code user.x};
 *       a condition per row; never removable by any function.</li>
 *   <li>{@link #AGGREGATE}: measures, MQ {@code define}, {@code having}, report local measures: {@code alias.COLUMN} inside an
 *       aggregate, {@code measure('name')}, {@code param.x}; one value per group.</li>
 *   <li>{@link #CONTEXT}: the first argument of {@code calc}, {@code share_of}, {@code parent_of}, {@code as_of}: as aggregate, in an
 *       edited filter context.</li>
 * </ul>
 */
public enum Scope {
    /** An expression over one row. */
    ROW,
    /** A rule that judges a value or a row. */
    RULE,
    /** An expression that reduces many rows to one value. */
    AGGREGATE,
    /** An expression over the page's context, outside any row. */
    CONTEXT;

    /** The lower-case name used in the catalogue. */
    public String word() {
        return CoreText.lower(name());
    }

    /** The scope a word names ({@code row}, {@code rule}, {@code aggregate}, {@code measure} for aggregate, {@code context}); null when none. */
    public static Scope of(String word) {
        if (word == null) {
            return null;
        }
        return switch (CoreText.lower(word)) {
            case "row", "derive", "column", "filter", "where" -> ROW;
            case "rule", "security" -> RULE;
            case "aggregate", "measure", "having", "define" -> AGGREGATE;
            case "context" -> CONTEXT;
            default -> null;
        };
    }
}
