/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.internal;

import com.ash.drishtiplatform.rachana.parse.PNode;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Where the panel list of a Sutra's text lives and the lines of each panel, for the text editors. Stateless. */
public final class SutraLines {

    private static final Pattern VERSION = Pattern.compile("^(version:\\s*)(\\d+)(.*)$");

    private SutraLines() {}

    /** The lines of the panel list: where it starts and ends, each item's lines, and the column of its dashes. */
    public record Blocks(int start, int end, int dash, List<List<String>> items) {}

    /** The panel list of the text; throws when there is none or it is written as one flow list. */
    public static Blocks blocks(List<String> lines, PNode root) {
        PNode panels = root.map().get("panels");
        if (panels == null || panels.list().isEmpty()) {
            throw new IllegalArgumentException("the Sutra has no panels");
        }
        int keyLine = keyLine(lines, "panels");
        if (keyLine < 0 || lines.get(keyLine).substring("panels:".length()).strip().startsWith("[")) {
            throw new IllegalArgumentException("the panels are written as one flow list ([...]): write them one per line to promote a layout");
        }
        List<Integer> starts = new ArrayList<>();
        int dash = -1;
        for (PNode item : panels.list()) {
            int at = item.line() - 1;
            int found = -1;
            for (int l = at; l > keyLine && found < 0; l--) {
                String t = lines.get(l);
                int c = indent(t);
                if (c < t.length() && t.charAt(c) == '-' && (dash < 0 || c == dash)) {
                    found = l;
                    dash = c;
                }
            }
            if (found < 0) {
                throw new IllegalArgumentException("cannot find the start of a panel near line " + item.line());
            }
            starts.add(found);
        }
        int end = starts.get(starts.size() - 1) + 1;
        while (end < lines.size() && !topLevel(lines.get(end))) {
            end++;
        }
        while (end > starts.get(starts.size() - 1) + 1 && (lines.get(end - 1).isBlank() || lines.get(end - 1).startsWith("#"))) {
            end--;                                    // blank lines and comments before the next key stay where they are
        }
        // a comment just above a panel belongs to it
        for (int i = 0; i < starts.size(); i++) {
            int s = starts.get(i);
            int floor = i == 0 ? keyLine : starts.get(i - 1);
            while (s - 1 > floor && isComment(lines.get(s - 1)) && indent(lines.get(s - 1)) >= dash) {
                s--;
            }
            starts.set(i, s);
        }
        List<List<String>> items = new ArrayList<>();
        for (int i = 0; i < starts.size(); i++) {
            int to = i + 1 < starts.size() ? starts.get(i + 1) : end;
            items.add(new ArrayList<>(lines.subList(starts.get(i), to)));
        }
        return new Blocks(starts.get(0), end, dash, items);
    }

    private static int keyLine(List<String> lines, String key) {
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).startsWith(key + ":")) {
                return i;
            }
        }
        return -1;
    }

    private static boolean topLevel(String line) {
        return !line.isEmpty() && !Character.isWhitespace(line.charAt(0)) && line.charAt(0) != '#' && line.charAt(0) != '-';
    }

    private static boolean isComment(String line) {
        return line.strip().startsWith("#");
    }

    /** The number of leading spaces. */
    public static int indent(String line) {
        int i = 0;
        while (i < line.length() && line.charAt(i) == ' ') {
            i++;
        }
        return i;
    }

    /** Raises the version line by one in place and returns the new version. */
    public static int bumpVersion(List<String> out, PNode root) {
        PNode v = root.map().get("version");
        int now = v != null && v.value() instanceof Long l ? l.intValue() : 0;
        for (int i = 0; i < out.size(); i++) {
            Matcher m = VERSION.matcher(out.get(i));
            if (m.matches()) {
                out.set(i, m.group(1) + (now + 1) + m.group(3));
                return now + 1;
            }
        }
        throw new IllegalArgumentException("cannot find the Sutra's version line");
    }
}
