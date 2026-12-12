/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.compose;

import com.ash.drishtiplatform.rachana.brief.Canon;
import com.ash.drishtiplatform.rachana.parse.Json;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The fingerprint of a panel's body (the panel without its {@code doc}): SHA-256 of its canonical JSON, numbers normalised, so the same panel hashes alike
 * whether the composer made it or a YAML text was read back. A panel whose hash differs from the one in its {@code doc.passage.body} was changed on the canvas.
 */
final class PanelHash {
    private PanelHash() {}

    static String of(Map<String, Object> body) {
        Map<String, Object> copy = new TreeMap<>(body);
        copy.remove("doc");
        StringBuilder sb = new StringBuilder();
        write(copy, sb);
        return Canon.sha256(sb.toString());
    }

    private static void write(Object v, StringBuilder sb) {
        if (v instanceof Map<?, ?> m) {
            sb.append('{');
            boolean first = true;
            for (Object k : new java.util.TreeSet<>(m.keySet().stream().map(String::valueOf).toList())) {
                sb.append(first ? "" : ",");
                first = false;
                Json.quote((String) k, sb);
                sb.append(':');
                write(m.get(k), sb);
            }
            sb.append('}');
        } else if (v instanceof List<?> l) {
            sb.append('[');
            for (int i = 0; i < l.size(); i++) {
                sb.append(i == 0 ? "" : ",");
                write(l.get(i), sb);
            }
            sb.append(']');
        } else if (v instanceof Number n) {
            BigDecimal d = new BigDecimal(n.toString());
            sb.append(d.signum() == 0 ? "0" : d.stripTrailingZeros().toPlainString());
        } else if (v instanceof String s) {
            Json.quote(s, sb);
        } else {
            sb.append(v);
        }
    }
}
