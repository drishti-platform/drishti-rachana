/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

/**
 * How much of a document the chart and aggregate panel kinds read, so one very long list cannot make a view slow
 * or a page heavy. A panel that stops short says so ({@code more}, {@code dropped}).
 *
 * @param maxValues numbers a {@code histogram} bins, and rows a {@code pivot} aggregates (default 100,000)
 * @param maxPoints points a {@code scatter} draws, and bars a {@code candlestick} or {@code waterfall} draws (default 5,000;
 *     a candlestick keeps the latest)
 * @param maxNodes nodes a {@code graph} draws (default 300); edges are capped at twice that
 * @param maxEvents events a {@code timeline} lists (default 500, the latest)
 * @param pivotRows row keys a {@code pivot} shows (default 200); the rest are counted in {@code more}
 * @param treeDepth levels a table or ladder with {@code children} descends (default 12); deeper rows are left out
 * @param treeRows rows in all (every level) one such table builds (default 10,000); further ones are left out
 * @param mapEntities entities of a kind a {@code map} panel reads to shade or to know which countries have a page (default 1,000)
 * @param mapCacheSeconds how long those entities are kept for the next map (default 60)
 * @param mapBudgetMillis the time a map gives its entities to arrive (default 5,000); a slower read leaves the map unshaded
 * @param pivotColumns column keys a {@code pivot} shows (default 40); values under further keys are left out of the grid
 *     but still counted in the row totals
 */
public record PanelLimits(Integer maxValues, Integer maxPoints, Integer maxNodes, Integer maxEvents, Integer pivotRows,
        Integer pivotColumns, Integer treeDepth, Integer treeRows, Integer mapEntities, Integer mapCacheSeconds, Integer mapBudgetMillis) {

    /** A bound left null or not above zero takes its default. */
    public PanelLimits {
        maxValues = positive(maxValues, 100_000);
        maxPoints = positive(maxPoints, 5_000);
        maxNodes = positive(maxNodes, 300);
        maxEvents = positive(maxEvents, 500);
        pivotRows = positive(pivotRows, 200);
        pivotColumns = positive(pivotColumns, 40);
        treeDepth = positive(treeDepth, 12);
        treeRows = positive(treeRows, 10_000);
        mapEntities = positive(mapEntities, 1_000);
        mapCacheSeconds = positive(mapCacheSeconds, 60);
        mapBudgetMillis = positive(mapBudgetMillis, 5_000);
    }

    /** The defaults. */
    public static PanelLimits defaults() {
        return new PanelLimits(null, null, null, null, null, null, null, null, null, null, null);
    }

    private static int positive(Integer v, int fallback) {
        return v == null || v <= 0 ? fallback : v;
    }
}
