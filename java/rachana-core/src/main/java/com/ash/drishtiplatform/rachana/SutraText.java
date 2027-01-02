/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Editing a flow mapping of a Sutra's text in place, so comments and formatting survive; shared by the text editors
 * ({@link SutraLayoutEditor}, {@link SutraPivotEditor} and the design operations). Stateless.
 */
public final class SutraText {

    private SutraText() {}

    /** A flow mapping item ({@code - { id: x, kind: kv, ... }}), possibly over several lines. */
    public static void flow(List<String> block, int d, Map<String, String> set) {
        StringBuilder sb = new StringBuilder();
        int closeLine = -1;
        int depth = 0;
        char quote = 0;
        for (int l = d; l < block.size() && closeLine < 0; l++) {
            String t = block.get(l);
            for (int c = 0; c < t.length(); c++) {
                char ch = t.charAt(c);
                if (quote != 0) {
                    if (ch == quote) {
                        quote = 0;
                    }
                } else if (ch == '"' || ch == '\'') {
                    quote = ch;
                } else if (ch == '{' || ch == '[') {
                    depth++;
                } else if (ch == '}' || ch == ']') {
                    depth--;
                    if (depth == 0) {
                        closeLine = l;
                        break;
                    }
                }
            }
        }
        if (closeLine < 0) {
            throw new IllegalArgumentException("a panel's flow mapping is not closed");
        }
        for (int l = d; l <= closeLine; l++) {
            sb.append(l > d ? "\n" : "").append(block.get(l));
        }
        String text = sb.toString();
        for (Map.Entry<String, String> e : set.entrySet()) {
            text = flowSet(text, e.getKey(), e.getValue());
        }
        List<String> replaced = List.of(text.split("\n", -1));
        for (int l = closeLine; l >= d; l--) {
            block.remove(l);
        }
        block.addAll(d, replaced);
    }

    /** Sets or removes one depth-1 key of the flow mapping in {@code text}. */
    public static String flowSet(String text, String key, String value) {
        int open = text.indexOf('{');
        List<int[]> entries = new ArrayList<>();                 // [start, end) of each depth-1 entry
        int depth = 0;
        int start = open + 1;
        int close = -1;
        char quote = 0;
        for (int c = open; c < text.length() && close < 0; c++) {
            char ch = text.charAt(c);
            if (quote != 0) {
                if (ch == quote) {
                    quote = 0;
                }
            } else if (ch == '"' || ch == '\'') {
                quote = ch;
            } else if (ch == '{' || ch == '[') {
                depth++;
            } else if (ch == '}' || ch == ']') {
                depth--;
                if (depth == 0) {
                    entries.add(new int[] {start, c});
                    close = c;
                }
            } else if (ch == ',' && depth == 1) {
                entries.add(new int[] {start, c});
                start = c + 1;
            }
        }
        for (int i = 0; i < entries.size(); i++) {
            int[] en = entries.get(i);
            String entry = text.substring(en[0], en[1]);
            int colon = entry.indexOf(':');
            if (colon < 0 || !entry.substring(0, colon).strip().equals(key)) {
                continue;
            }
            if (value == null) {
                int from = i == 0 ? en[0] : entries.get(i - 1)[1];      // from the comma before it
                int to = i == 0 && entries.size() > 1 ? entries.get(1)[0] : en[0] + entry.stripTrailing().length();
                return text.substring(0, from) + text.substring(to);
            }
            int v = en[0] + colon + 1;
            String rest = text.substring(v, en[1]);
            int lead = rest.length() - rest.stripLeading().length();
            int trail = rest.length() - rest.stripTrailing().length();
            return text.substring(0, v + lead) + value + text.substring(en[1] - trail);
        }
        if (value == null) {
            return text;
        }
        int[] last = entries.get(entries.size() - 1);
        String lastText = text.substring(last[0], last[1]);
        int endOfLast = last[0] + lastText.stripTrailing().length();
        return text.substring(0, endOfLast) + ", " + key + ": " + value + text.substring(endOfLast);
    }
}
