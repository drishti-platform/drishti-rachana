/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.List;
import java.util.Map;

/**
 * What a page asks of its host's chrome (SPEC 2.11.2, language level 1.4): its title, breadcrumb, current section, notices, head tools
 * and chrome mode. A Sutra only asks; the host's shell draws the chrome and the request decides the mode.
 *
 * @param title a template: the page's name in the chrome and the browser, or null (the Sutra's title)
 * @param breadcrumb the trail, outermost first (empty: none)
 * @param section the dotted name of the host's navigation entry that is current, or null
 * @param notices the banners above the body (empty: none)
 * @param tools the head tools: each an action as a panel keeps it ({@code {id, label, icon?, tone?, confirm?, requires?, when?, do}}) or a
 *     menu ({@code {id, label, icon?, when?, menu: [actions]}})
 * @param chrome the chrome mode asked for: {@code full}, {@code bare}, {@code embed} or {@code print}
 */
public record Page(String title, List<Crumb> breadcrumb, String section, List<Notice> notices, List<Map<String, Object>> tools, String chrome) {

    /** The chrome modes (SPEC 2.11.2), the default first. */
    public static final List<String> CHROMES = List.of("full", "bare", "embed", "print");
    /** The keys of {@code page:}. */
    public static final java.util.Set<String> KEYS = Ordered.set("title", "breadcrumb", "section", "notices", "tools", "chrome");
    /** The tones of a notice. */
    public static final List<String> TONES = List.of("muted", "ok", "warn", "bad", "accent");
    /** The most breadcrumb entries, notices and head tools. */
    public static final int MAX_CRUMBS = 8;
    public static final int MAX_NOTICES = 8;
    public static final int MAX_TOOLS = 12;

    /** The lists copied; empty when null. */
    public Page {
        breadcrumb = breadcrumb == null ? List.of() : List.copyOf(breadcrumb);
        notices = notices == null ? List.of() : List.copyOf(notices);
        tools = tools == null ? List.of() : List.copyOf(tools);
        chrome = chrome == null ? "full" : chrome;
    }

    /**
     * An entry of the trail.
     *
     * @param label a template
     * @param link a route link as read ({@code {route?, args?, target?}}), or null (the page itself)
     * @param icon an icon's name, or null
     * @param when an expression: the entry is left out where it is not true; or null
     */
    public record Crumb(String label, Map<String, Object> link, String icon, String when) {}

    /**
     * A banner above the body.
     *
     * @param id a stable word; a painter announces a notice once per id
     * @param text a template
     * @param tone one of {@link #TONES}, or null ({@code muted})
     * @param icon an icon's name, or null
     * @param when an expression: the notice is left out where it is not true; or null
     * @param dismiss the reader may close it
     */
    public record Notice(String id, String text, String tone, String icon, String when, boolean dismiss) {}
}
