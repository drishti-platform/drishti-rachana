/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.agg;

import java.util.List;

/**
 * An {@link Aggregate} that a SQL engine can also compute: it says how the engine makes its state ({@link #sqlState}, {@link #fromSql}),
 * so the host's tabular provider computes the states of every cell in one query, and they are merged and finished as {@link #add}'s
 * would be. A holistic function's SQL form is its final figure for that grouping set. A function that does not implement this interface
 * has no SQL form; callers check {@code instanceof SqlAggregate}.
 *
 * @param <S> the state
 */
public interface SqlAggregate<S> extends Aggregate<S> {

    /** The SQL aggregate expressions whose values make the state ({@code inputs}: the quoted input expressions); empty when none. */
    List<String> sqlState(List<String> inputs);

    /** The state from the values of {@link #sqlState}'s expressions, in order. */
    S fromSql(Object[] parts);

    /** True when the state made by {@link #fromSql} may be merged with another (false for a holistic function's final figure). */
    default boolean sqlStateMergeable() {
        return kind() != Kind.HOLISTIC;
    }
}
