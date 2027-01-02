/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.List;
import java.util.Map;

/**
 * A dialog or a drawer of a page (SPEC 2.11.5, language level 1.4): opened and closed by the effects {@code open} and {@code close}; its
 * panels are bound when a request names it.
 *
 * @param id unique among the Sutra's panels and overlays
 * @param kind {@code dialog} or {@code drawer}
 * @param title a template
 * @param size {@code s}, {@code m} or {@code l}
 * @param side a drawer's side ({@code right} or {@code left}); null for a dialog
 * @param dismiss Escape and a click outside close it
 * @param panels its panels, in order
 * @param on its effect lists by trigger ({@code open}, {@code close}), as a panel keeps them
 */
public record Overlay(String id, String kind, String title, String size, String side, boolean dismiss, List<Panel> panels,
        Map<String, List<Map<String, Object>>> on) {

    /** The kinds of an overlay. */
    public static final List<String> KINDS = List.of("dialog", "drawer");
    /** Its sizes, the default in the middle. */
    public static final List<String> SIZES = List.of("s", "m", "l");
    /** A drawer's sides, the default first. */
    public static final List<String> SIDES = List.of("right", "left");
    /** The keys of one overlay. */
    public static final java.util.Set<String> KEYS = Ordered.set("kind", "title", "panels", "size", "side", "dismiss", "on");
    /** Its triggers. */
    public static final List<String> TRIGGERS = List.of("open", "close");
    /** The most overlays a Sutra holds. */
    public static final int MAX = 12;
    /** The most overlays open at once (the second over the first). */
    public static final int MAX_OPEN = 2;

    /** The lists and maps copied; empty when null. */
    public Overlay {
        panels = panels == null ? List.of() : List.copyOf(panels);
        on = on == null ? Map.of() : Ordered.copy(on);
    }
}
