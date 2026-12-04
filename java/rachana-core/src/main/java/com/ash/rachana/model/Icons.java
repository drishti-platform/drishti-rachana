/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.rachana.model;

import java.util.List;
import java.util.Set;

/**
 * The icon names of Core (SPEC 2.11.7, language level 1.4): the closed set a Sutra's {@code icon:} takes, listed under {@code icons} in the
 * generated {@code rachana.lang.json}. A painter draws each name from its own icon set (Drishti Elements' names) and draws no icon for a
 * name it does not have; whatever carries an icon keeps its words. Stateless.
 */
public final class Icons {

    private Icons() {}

    /** The names, sorted. */
    public static final List<String> NAMES = List.of(
            "activity", "alert-circle", "alert-triangle", "archive", "arrow-down", "arrow-left", "arrow-right", "arrow-up", "bell", "book",
            "bookmark", "briefcase", "building", "calendar", "chart-bar", "chart-line", "chart-pie", "check", "check-circle", "chevron-down",
            "chevron-left", "chevron-right", "chevron-up", "clock", "cloud", "code", "copy", "database", "download", "edit", "external-link",
            "eye", "eye-off", "file", "file-text", "filter", "flag", "folder", "globe", "grid", "help-circle", "home", "image", "inbox", "info",
            "key", "layers", "link", "list", "lock", "log-in", "log-out", "mail", "map", "menu", "message", "minus", "more-horizontal",
            "more-vertical", "pause", "pencil", "pin", "play", "plus", "power", "printer", "redo", "refresh", "save", "search", "send", "server",
            "settings", "share", "shield", "star", "stop", "table", "tag", "terminal", "trash", "undo", "unlock", "upload", "user", "users",
            "x", "x-circle", "zap");

    private static final Set<String> SET = Ordered.copySet(NAMES);

    /** Whether {@code name} is one of Core's icons. */
    public static boolean known(String name) {
        return name != null && SET.contains(name);
    }

    /** The name nearest to {@code name} (fewest edits), for a problem's {@code expected}. */
    public static String nearest(String name) {
        String best = NAMES.get(0);
        int bestD = Integer.MAX_VALUE;
        for (String n : NAMES) {
            int d = distance(name == null ? "" : name, n);
            if (d < bestD) {
                bestD = d;
                best = n;
            }
        }
        return best;
    }

    private static int distance(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            }
            int[] t = prev;
            prev = cur;
            cur = t;
        }
        return prev[b.length()];
    }
}
