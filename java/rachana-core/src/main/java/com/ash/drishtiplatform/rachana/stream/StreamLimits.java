/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.stream;

/**
 * What one stream may do (spec/1/STREAMING.md, Limits). A host may lower any of them, never raise them past the painter's
 * ({@link #PAINTER_PANELS}), so a stream Rachana accepts is never refused by the painter.
 *
 * @param maxPanels panels drawn (each panel a {@code use:} frame brings counts) and places of a plan, per stream
 * @param headChars characters of the head frame, as written
 * @param panelChars characters of one panel frame, as written
 * @param totalChars characters of the whole assembled Sutra
 * @param quietMs milliseconds without a frame before the stream is ended
 * @param totalMs milliseconds the whole stream may take
 * @param attempts how many times a refused panel is sent again before the stream stops accepting it
 */
public record StreamLimits(int maxPanels, int headChars, int panelChars, int totalChars, long quietMs, long totalMs, int attempts) {

    /** Panels the Elements painter accepts in one stream (drishti-views-spec STREAM_LIMITS.maxPanels). */
    public static final int PAINTER_PANELS = 200;
    /** The characters of an error message the painter accepts. */
    public static final int PAINTER_MESSAGE = 500;
    /** The characters of a place's title the painter accepts. */
    public static final int PAINTER_TITLE = 200;
    /** The height of a place the painter accepts, in pixels. */
    public static final int PAINTER_HEIGHT = 4000;
    /** The datasets one {@code panel-add} or {@code panel-replace} may bring (drishti-views-spec STREAM_LIMITS.maxDatasets): a panel that reads more is refused. */
    public static final int PAINTER_DATASETS = 20;

    /** Rachana's limits: 60 panels, 32,768 / 16,384 / 65,536 characters, 30 s quiet, 5 min, 3 attempts. */
    public static final StreamLimits DEFAULTS = new StreamLimits(60, 32_768, 16_384, 65_536, 30_000L, 300_000L, 3);

    /** Every limit is positive and no more than the painter takes. */
    public StreamLimits {
        if (maxPanels < 1 || maxPanels > PAINTER_PANELS) {
            throw new IllegalArgumentException("maxPanels is from 1 to " + PAINTER_PANELS + " (the painter's limit)");
        }
        if (headChars < 1 || panelChars < 1 || totalChars < 1 || quietMs < 1 || totalMs < 1 || attempts < 1) {
            throw new IllegalArgumentException("every limit is above 0");
        }
    }

    /** These limits lowered by a host's: each is the smaller of the two. */
    public StreamLimits lowered(StreamLimits host) {
        return new StreamLimits(Math.min(maxPanels, host.maxPanels), Math.min(headChars, host.headChars), Math.min(panelChars, host.panelChars),
                Math.min(totalChars, host.totalChars), Math.min(quietMs, host.quietMs), Math.min(totalMs, host.totalMs), Math.min(attempts, host.attempts));
    }
}
