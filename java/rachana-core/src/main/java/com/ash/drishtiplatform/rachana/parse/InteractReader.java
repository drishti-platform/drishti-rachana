/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.model.Column;
import com.ash.drishtiplatform.rachana.model.DataEntry;
import com.ash.drishtiplatform.rachana.model.Interact;
import com.ash.drishtiplatform.rachana.model.Panel;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the keys of linked brushing and the page clock (language level 1.8, SPEC 2.15): {@code interact} at the top of a Sutra, on a page of the
 * analytic profile and on a panel, and a data entry's {@code as-of}. Words only: {@code RCH-2011} an unknown key, {@code RCH-2012} a value that is
 * not one of the words, {@code RCH-2029} a {@code by} that names a field the panel's rows lack. The level check ({@code RCH-2008}) is the caller's.
 */
final class InteractReader {

    /** Where a problem is raised (the builder's own). */
    interface Problems {
        void add(String code, String message, PNode at);
    }

    private static final Pattern ROWS = Pattern.compile("\\$\\.([A-Za-z_][A-Za-z0-9_]*)");
    private static final Pattern FIELD = Pattern.compile("@\\.([A-Za-z_][A-Za-z0-9_]*)");

    private InteractReader() {}

    /** The mode a page-wide {@code interact} says, or null when it is not one of {@link Interact#MODES}. */
    static String page(PNode n, String where, Problems out) {
        if (n.isScalar() && n.value() instanceof String w && Interact.MODES.contains(w)) {
            return w;
        }
        out.add("RCH-2012", n.isMap() ? "interact " + where + " is one word: " + String.join(", ", Interact.MODES)
                + " (a mapping of brush, by, group and as is written on a panel)"
                : "interact " + where + " is " + String.join(", ", Interact.MODES) + ", not '" + n.text() + "'", n);
        return null;
    }

    /**
     * A panel's {@code interact}: {@code none} (the string) or the mapping {@code {brush?, by?, group?, as?}} with the words checked; null (a problem
     * raised) when anything is wrong. {@code known} are the fields the panel's rows have, or null when the Sutra does not say.
     */
    static Object panel(PNode n, String id, Set<String> known, Problems out) {
        if (n.isScalar() && "none".equals(n.value())) {
            return "none";
        }
        if (!n.isMap()) {
            out.add("RCH-2012", "interact on panel '" + id + "' is none, or a mapping of brush (" + String.join(" or ", Interact.BRUSHES) + "), by (the fields), group (a name) and as ("
                    + String.join(" or ", Interact.AS) + "); the words " + String.join(", ", Interact.MODES.subList(0, 2)) + " are written at the top of the page", n);
            return null;
        }
        boolean ok = true;
        Map<String, Object> m = new LinkedHashMap<>();
        for (Map.Entry<String, PNode> e : n.map().entrySet()) {
            String k = e.getKey();
            PNode v = e.getValue();
            if (!Interact.PANEL_KEYS.contains(k)) {
                out.add("RCH-2011", "unknown key '" + k + "' in interact of panel '" + id + "'; it takes " + String.join(", ", Interact.PANEL_KEYS), v);
                ok = false;
                continue;
            }
            switch (k) {
                case "brush" -> {
                    if (v.isScalar() && v.value() instanceof String w && Interact.BRUSHES.contains(w)) {
                        m.put(k, w);
                    } else {
                        out.add("RCH-2012", "brush of panel '" + id + "' is " + String.join(" or ", Interact.BRUSHES) + ", not '" + v.text() + "'", v);
                        ok = false;
                    }
                }
                case "as" -> {
                    if (v.isScalar() && v.value() instanceof String w && Interact.AS.contains(w)) {
                        m.put(k, w);
                    } else {
                        out.add("RCH-2012", "as of panel '" + id + "' is " + String.join(" or ", Interact.AS) + ", not '" + v.text()
                                + "'" + ("none".equals(v.text()) ? " (to leave the panel out of the linking write interact: none)" : ""), v);
                        ok = false;
                    }
                }
                case "group" -> {
                    if (v.isScalar() && v.value() instanceof String w && Interact.GROUP.matcher(w).matches()) {
                        m.put(k, w);
                    } else {
                        out.add("RCH-2012", "group of panel '" + id + "' is a name of lower-case letters, digits and -, starting with a letter, not '" + v.text() + "'", v);
                        ok = false;
                    }
                }
                default -> {
                    List<String> by = by(v);
                    if (by == null || by.isEmpty() || by.size() > Interact.MAX_BY) {
                        out.add("RCH-2012", "by of panel '" + id + "' is a field name, or a list of 1 to " + Interact.MAX_BY + " field names", v);
                        ok = false;
                    } else {
                        List<String> missing = known == null ? List.of() : by.stream().filter(f -> !known.contains(f)).toList();
                        if (!missing.isEmpty()) {
                            out.add("RCH-2029", "by of panel '" + id + "' names '" + missing.get(0) + "', which the panel's rows do not have (they have " + String.join(", ", known) + ")", v);
                            ok = false;
                        } else {
                            m.put(k, by);
                        }
                    }
                }
            }
        }
        return ok ? m : null;
    }

    private static List<String> by(PNode v) {
        if (v.isScalar() && v.value() instanceof String s && !s.isBlank()) {
            return List.of(s);
        }
        if (v.isList() && v.list().stream().allMatch(x -> x.isScalar() && x.value() instanceof String s && !s.isBlank())) {
            List<String> out = new ArrayList<>();
            v.list().forEach(x -> out.add((String) x.value()));
            return out;
        }
        return null;
    }

    /** The data entry named by a panel's {@code rows: $.<name>}, or null. */
    static DataEntry entryOf(Panel rowsOf, List<DataEntry> entries) {
        return entryOf(rowsOf.option("rows").map(String::trim).orElse(""), entries);
    }

    static DataEntry entryOf(String rows, List<DataEntry> entries) {
        Matcher m = ROWS.matcher(rows == null ? "" : rows.trim());
        if (!m.matches()) {
            return null;
        }
        for (DataEntry e : entries) {
            if (e.name().equals(m.group(1))) {
                return e;
            }
        }
        return null;
    }

    /**
     * The fields a panel's rows have, when the Sutra says: the declared {@code fields} of the entry the rows come from, else the keys of its written
     * rows, else the fields the panel's own columns read ({@code @.field}); null when it does not say (rows of a host table, an expression).
     */
    static Set<String> fields(String rows, List<DataEntry> entries, List<Column> columns) {
        DataEntry e = entryOf(rows, entries);
        if (e != null && !e.fields().isEmpty()) {
            return new LinkedHashSet<>(e.fields().keySet());
        }
        if (e != null && e.rows() != null && !e.rows().isEmpty()) {
            Set<String> out = new LinkedHashSet<>();
            for (Object r : e.rows()) {
                if (r instanceof Map<?, ?> row) {
                    row.keySet().forEach(k -> out.add(String.valueOf(k)));
                }
            }
            return out;
        }
        if (e == null && !columns.isEmpty()) {
            Set<String> out = new LinkedHashSet<>();
            for (Column c : columns) {
                Matcher f = c.bind() == null ? null : FIELD.matcher(c.bind().trim());
                if (f == null || !f.matches()) {
                    return null;
                }
                out.add(f.group(1));
            }
            return out;
        }
        return null;
    }
}
