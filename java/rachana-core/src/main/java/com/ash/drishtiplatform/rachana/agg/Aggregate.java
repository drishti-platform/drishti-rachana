/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.agg;

/**
 * An aggregate's state and maths (split step A9, decision N7): four steps, start, add (a columnar batch), merge, finish, and a
 * {@link Kind}. Core's list functions ({@code sum(list)}, {@code percentile(list, p)} …) run these; a host's pivot engine wraps the
 * same classes in its own function contract, so a list and a pivot cell are computed by one implementation. A state crosses threads,
 * nodes and caches, so it is serialisable ({@link #encode}, {@link #decode}) and weighed ({@link #bytes}); the bytes are those the
 * engine wrote before the move, so partial states of old and new nodes merge.
 *
 * <p>A function that a SQL engine can also compute implements the sub-interface {@link SqlAggregate}; one that does not has no SQL form,
 * and a host computes its cells from the rows.
 *
 * @param <S> the state
 */
public interface Aggregate<S> {

    /** The function's name ({@code sum}, {@code avg}, {@code median}). */
    String name();

    /** Whether partial states can be merged, are a sketch, or need every value. */
    Kind kind();

    /** The number of input columns ({@code count()} has none, {@code wavg(x, w)} two). */
    int inputs();

    /** True when the inputs are read as numbers (false: as text, a distinct count of names). */
    default boolean numeric() {
        return true;
    }

    /** An empty state. Pure; no data. */
    S start();

    /** The state with a batch of rows added; may return a new object or the one given. */
    S add(S state, Batch batch);

    /** Two partial states as one: mergeable exactly, associative and commutative; holistic: the union of the values. */
    S merge(S a, S b);

    /** The figure; null when there is nothing to say (no values), with the reason given by {@link #emptyNote}. */
    Double finish(S state);

    /** The figure as shown: {@link #finish}'s number, or text for a function whose answer is text ({@code string_agg}). */
    default Object result(S state) {
        return finish(state);
    }

    /** The unit of the figure when it is not the input's: {@code count}, the empty text for a pure number, null for the input's. */
    default String resultUnit() {
        return null;
    }

    /** Why {@link #finish} is null for a state. */
    default String emptyNote() {
        return "no values in the cell";
    }

    /** The partial state as bytes, for {@link #decode}; the layout is the aggregate's own and holds within one release. */
    byte[] encode(S state);

    /** The state {@link #encode} wrote. */
    S decode(byte[] bytes);

    /** The bytes a state holds (a cache's weigher). */
    long bytes(S state);

    /** True when a total of this function is the plain sum of its parts' figures (sum, count). */
    default boolean plainSum() {
        return false;
    }
}
