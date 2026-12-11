/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.List;
import java.util.regex.Pattern;

/**
 * The words of linked brushing and the page clock (language level 1.7, SPEC 2.15): the key {@code interact} at the top of a Sutra (or of a page of
 * the analytic profile) and on a panel, and the data entry's {@code as-of}. Names and closed lists only; the reading is in the parser, the
 * writing in the binder.
 */
public final class Interact {

    private Interact() {}

    /** The key, at the document, a page and a panel. */
    public static final String KEY = "interact";

    /** The language level that brings the key and the entry's {@code as-of}. */
    public static final String SINCE = "1.7";

    /** What a page does with a brush on a panel: the others are filtered, or only highlighted; {@code none}: no linking (the default of an absent key). */
    public static final List<String> MODES = List.of("filter", "highlight", "none");

    /** What a panel publishes: {@code pick} (a mark or a row) or {@code x} (a range along the x axis). */
    public static final List<String> BRUSHES = List.of("pick", "x");

    /** The keys of a panel's mapping: {@code to} is the per-pair form (target panel id to {@code filter}, {@code highlight} or {@code none}). */
    public static final List<String> PANEL_KEYS = List.of("brush", "by", "group", "as", "to");

    /** The value of {@code combine} the compiler writes in a resolved mapping when the Sutra says {@code selection: single}: one brush at a time. */
    public static final String SINGLE = "single";

    /** The words of a panel's {@code as}: what the others do with this panel's brush ({@code filter} or {@code highlight}). */
    public static final List<String> AS = List.of("filter", "highlight");

    /** The name of a link group. */
    public static final Pattern GROUP = Pattern.compile("[a-z][a-z0-9-]{0,63}");

    /** The most fields one brush is by. */
    public static final int MAX_BY = 8;

    /** The words of a data entry's {@code as-of}, besides a date ({@code YYYY-MM-DD}): follow the page clock, or stay where written. */
    public static final List<String> CLOCKS = List.of("follow", "fixed");

    /** A date as an entry's {@code as-of} may name it. */
    public static final Pattern DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");

    /** The panel option the parser leaves the clock of the panel's table under; the view's {@code asOf}. */
    public static final String CLOCK = "$asof";

    /** The panel option under which the parser keeps the panel's base entry (the view's {@code entry}, contract 1.7). */
    public static final String ENTRY = "$entry";

    /**
     * Kinds that never join linked brushing by default: they hold or describe other panels, or show no data of their own. A host kind's panel
     * (SPEC 2.14.6) is not here: on a linked page it takes a brush, and gives one only when its own {@code interact} writes {@code by} (SPEC 2.15.6).
     */
    public static final java.util.Set<PanelKind> NOT_LINKED = java.util.EnumSet.of(PanelKind.GROUP, PanelKind.PROSE, PanelKind.IMAGE, PanelKind.ALERT,
            PanelKind.FORM, PanelKind.TABS, PanelKind.LINKS, PanelKind.PROVENANCE);
}
