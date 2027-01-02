/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.design.ops;

import com.ash.drishtiplatform.rachana.SutraText;
import com.ash.drishtiplatform.rachana.internal.SutraLines;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;

/**
 * The lines of one panel item ({@code - id: x} with keys below, or {@code - { id: x, ... }}): set or remove a key, and
 * write a new item. Values arrive already written as one-line YAML. Stateless.
 */
final class PanelLines {

    private PanelLines() {}

    private static int dashLine(List<String> block, int dash) {
        int d = 0;
        while (d < block.size() && !(SutraLines.indent(block.get(d)) == dash && block.get(d).length() > dash && block.get(d).charAt(dash) == '-')) {
            d++;
        }
        if (d == block.size()) {
            throw new IllegalArgumentException("cannot find the start of the panel");
        }
        return d;
    }

    static boolean isFlow(List<String> block, int dash) {
        return block.get(dashLine(block, dash)).substring(dash + 1).strip().startsWith("{");
    }

    /** Sets ({@code rendered}) or removes ({@code null}) the key {@code key} of the item. */
    static void set(List<String> block, int dash, String key, String rendered) {
        int d = dashLine(block, dash);
        String first = block.get(d);
        if (isFlow(block, dash)) {
            Map<String, String> m = new LinkedHashMap<>();
            m.put(key, rendered);
            SutraText.flow(block, d, m);
            return;
        }
        int keyIndent = first.substring(dash + 1).isBlank() ? SutraLines.indent(block.get(d + 1))
                : dash + 1 + SutraLines.indent(first.substring(dash + 1));
        String pad = " ".repeat(keyIndent);
        int at = -1;
        for (int l = d; l < block.size() && at < 0; l++) {
            String body = l == d ? pad + first.substring(keyIndent) : block.get(l);
            if (SutraLines.indent(body) == keyIndent && body.startsWith(key + ":", keyIndent)) {
                at = l;
            }
        }
        if (at >= 0) {
            int end = extent(block, at, keyIndent);
            String old = block.get(at);
            String prefix = at == d ? old.substring(0, keyIndent) : pad;
            int hash = old.indexOf(" #");
            String comment = end == at + 1 && hash > 0 && old.indexOf('"') < 0 && old.indexOf('\'') < 0 ? old.substring(hash) : "";
            for (int k = at; k < end; k++) {
                block.remove(at);
            }
            if (rendered != null) {
                block.add(at, prefix + key + ": " + rendered + comment);
            } else if (at == d && d < block.size()) {
                block.set(d, first.substring(0, keyIndent) + block.get(d).substring(keyIndent));
            }
            return;
        }
        if (rendered == null) {
            return;
        }
        int last = block.size() - 1;
        while (last > d && (block.get(last).isBlank() || block.get(last).strip().startsWith("#"))) {
            last--;
        }
        block.add(last + 1, pad + key + ": " + rendered);
    }

    /** One past the last line of the key at {@code at}: its nested lines, and a list written level with the key. */
    static int extent(List<String> lines, int at, int keyIndent) {
        int e = at + 1;
        while (e < lines.size()) {
            String t = lines.get(e);
            if (t.isBlank()) {
                int n = e + 1;
                while (n < lines.size() && lines.get(n).isBlank()) {
                    n++;
                }
                if (n < lines.size() && SutraLines.indent(lines.get(n)) > keyIndent) {
                    e = n;
                    continue;
                }
                break;
            }
            int ind = SutraLines.indent(t);
            if (ind > keyIndent || ind == keyIndent && t.startsWith("-", keyIndent)) {
                e++;
            } else {
                break;
            }
        }
        return e;
    }

    /** A new item for the panel list whose dashes are at column {@code dash}. */
    static List<String> render(Map<String, Object> keys, int dash, boolean flow) {
        String pad = " ".repeat(dash);
        List<String> out = new ArrayList<>();
        if (flow) {
            out.add(pad + "- " + YamlText.flow(keys));
            return out;
        }
        boolean first = true;
        for (Map.Entry<String, Object> e : keys.entrySet()) {
            out.add(pad + (first ? "- " : "  ") + e.getKey() + ": " + YamlText.flow(e.getValue()));
            first = false;
        }
        return out;
    }
}
