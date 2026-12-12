/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.List;
import java.util.Set;

/**
 * The icon names of Core (SPEC 2.11.7, language level 1.4): the closed set a Sutra's {@code icon:} takes, listed under {@code icons} in the
 * generated {@code rachana.lang.json}, with the Bootstrap Icons id each is drawn as ({@code iconIds}). The set grows by addition only. The names
 * and ids are generated from {@code spec/1/icons.yaml} (the one table; {@code tools/icons/gen_icons.py}). A painter draws each name from its
 * own icon set (Drishti Elements draws the ids) and draws no icon for a name it does not have; whatever carries an icon keeps its words. Stateless.
 */
public final class Icons {

    private Icons() {}

    // BEGIN GENERATED (tools/icons/gen_icons.py from spec/1/icons.yaml; do not edit)
    /** The names, sorted. */
    public static final List<String> NAMES = List.of(
            "activity", "add-circle", "alarm", "alert-circle", "alert-triangle", "api", "approve", "archive", "arrow-down", "arrow-left",
            "arrow-right", "arrow-up", "assay", "attach", "audit", "ban", "bank", "bell", "book", "bookmark", "breach", "briefcase", "bug",
            "building", "business-date", "calculator", "calendar", "chart-bar", "chart-line", "chart-pie", "check", "check-circle", "chevron-down",
            "chevron-left", "chevron-right", "chevron-up", "chromosome", "circle", "climate", "clipboard", "clock", "cloud", "code", "cohort",
            "collapse", "comment", "commodity", "compare", "copy", "counterparty", "currency", "dashboard", "database", "date-range", "device",
            "document", "download", "drag", "edit", "eraser", "expand", "exposure", "external-link", "eye", "eye-off", "feed", "file", "file-text",
            "filter", "flag", "folder", "fullscreen", "fullscreen-exit", "gene", "genome", "globe", "grid", "help-circle", "hierarchy", "history",
            "home", "idea", "image", "inbox", "info", "inspect", "json", "key", "keyboard", "lab", "layers", "limit", "link", "list", "live",
            "location", "lock", "log-in", "log-out", "mail", "map", "menu", "message", "minus", "module", "money", "more-horizontal",
            "more-vertical", "news", "package", "pathway", "pause", "pdf", "pencil", "percent", "person-add", "phenotype", "phone", "pin", "pivot",
            "play", "plugin", "plus", "policy", "portfolio", "position", "power", "price", "printer", "recycle", "redo", "refresh", "report", "risk",
            "sample", "save", "scenario", "search", "send", "sequence", "server", "settings", "share", "shield", "shortcut", "sort",
            "sort-ascending", "sort-descending", "spreadsheet", "star", "stop", "stopwatch", "stress", "table", "tag", "terminal", "theme", "timer",
            "tools", "trade", "trash", "trend-down", "trend-up", "tune", "undo", "unlock", "upload", "user", "users", "variant", "verified", "wand",
            "weather", "x", "x-circle", "zap", "zip");

    /** The Bootstrap Icons id of each name, in the order of {@link #NAMES} (the one table: spec/1/icons.yaml). */
    public static final List<String> IDS = List.of(
            "activity", "plus-circle", "alarm", "exclamation-circle", "exclamation-triangle", "journal-code", "patch-check", "archive", "arrow-down",
            "arrow-left", "arrow-right", "arrow-up", "thermometer", "paperclip", "clipboard-check", "slash-circle", "bank", "bell", "book",
            "bookmark", "x-octagon", "briefcase", "bug", "building", "calendar-check", "calculator", "calendar3", "bar-chart", "graph-up",
            "pie-chart", "check-lg", "check-circle", "chevron-down", "chevron-left", "chevron-right", "chevron-up", "hash", "circle",
            "thermometer-sun", "clipboard", "clock", "cloud", "code-slash", "person-rolodex", "arrows-collapse", "chat-dots", "droplet-half",
            "columns-gap", "files", "person-badge", "currency-exchange", "speedometer", "device-hdd", "calendar-range", "laptop", "journal-text",
            "download", "grip-vertical", "pencil-square", "eraser", "arrows-expand", "bullseye", "box-arrow-up-right", "eye", "eye-slash", "rss",
            "file-earmark", "file-earmark-text", "funnel", "flag", "folder", "fullscreen", "fullscreen-exit", "bezier2", "bar-chart-steps", "globe2",
            "grid", "question-circle", "diagram-2", "clock-history", "house", "lightbulb", "image", "inbox", "info-circle", "binoculars", "braces",
            "key", "keyboard", "eyedropper", "layers", "speedometer2", "link-45deg", "list-ul", "broadcast", "geo-alt", "lock", "box-arrow-in-right",
            "box-arrow-right", "envelope", "map", "list", "chat-left-text", "dash-lg", "puzzle", "cash-stack", "three-dots", "three-dots-vertical",
            "newspaper", "box-seam", "bezier", "pause-fill", "file-earmark-pdf", "pencil", "percent", "person-plus", "person-bounding-box", "phone",
            "pin-angle", "grid-3x3-gap", "play-fill", "plug", "plus-lg", "file-earmark-ruled", "collection", "stack", "power", "currency-dollar",
            "printer", "recycle", "arrow-clockwise", "arrow-repeat", "file-earmark-bar-graph", "shield-exclamation", "droplet", "save", "diagram-3",
            "search", "send", "justify-left", "hdd-stack", "gear", "share", "shield", "command", "arrow-down-up", "sort-up", "sort-down",
            "file-earmark-spreadsheet", "star", "stop-fill", "stopwatch", "thermometer-half", "table", "tag", "terminal", "circle-half",
            "hourglass-split", "wrench", "arrow-left-right", "trash", "graph-down-arrow", "graph-up-arrow", "sliders", "arrow-counterclockwise",
            "unlock", "upload", "person", "people", "node-plus", "shield-check", "magic", "cloud-sun", "x-lg", "x-circle", "lightning",
            "file-earmark-zip");
    // END GENERATED

    private static final Set<String> SET = Ordered.copySet(NAMES);

    /** The Bootstrap Icons id {@code name} is drawn as, or null when it is not one of Core's names. */
    public static String id(String name) {
        int i = name == null ? -1 : NAMES.indexOf(name);
        return i < 0 ? null : IDS.get(i);
    }

    /**
     * Whether an {@code icon} written on a metric panel is an expression (language 1.7, SPEC 2.15.9): not a name of the set, not a template, and with a
     * path, a call or a row reference in it; the figure then shows the icon the expression gives (an unknown name draws none).
     */
    public static boolean isExpression(String written) {
        return written != null && !written.contains("${") && !known(written) && (written.contains("$") || written.contains("@") || written.contains("("));
    }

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
