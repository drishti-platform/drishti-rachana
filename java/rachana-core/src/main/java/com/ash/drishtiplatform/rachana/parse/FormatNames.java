/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.SutraProblem;
import com.ash.drishtiplatform.rachana.el.check.Checker;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.SourceLocation;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The format names a Sutra writes (SPEC 2.11.18 item 6): every {@code fmt:} of a panel, a column, a field or an entry, after the
 * fragments are expanded, is a format the host knows (Core's, a profile's, a pack's). At level 1.4 an unknown name is {@code RCH-2020}
 * with the nearest known name as a hint; below 1.4 it is an advisory (a warning), and the painter writes the plain value as before.
 * A value written as a template ({@code ${...}}) is not a name and is not checked, nor a {@code live} panel's columns (the live grid
 * formats them; a declared live table's formats are checked with its spec). Stateless.
 */
final class FormatNames {

    /** The format names a host knows, and whether one is known. */
    record Known(Predicate<String> has, Supplier<Collection<String>> names, java.util.function.Function<String, Known> atLevel) {

        Known(Predicate<String> has, Supplier<Collection<String>> names) {
            this(has, names, null);
        }

        /** The names a Sutra of this language level may write (a later level's bundled names are unknown below it), or these when the host's names have no levels. */
        Known at(String level) {
            return atLevel == null ? this : atLevel.apply(level);
        }
    }

    private FormatNames() {}

    /** The problems of one panel's format names, placed at its node. */
    static void check(Panel panel, PNode at, String file, Known known, boolean error, List<SutraProblem> out) {
        if (known == null || panel == null || panel.kind() == com.ash.drishtiplatform.rachana.model.PanelKind.LIVE) {   // a live table's formats: its spec's (LiveTableSpec)
            return;
        }
        walk(panel, at, file, known, error, out, new java.util.LinkedHashSet<>());
    }

    private static void name(String name, PNode at, String file, Known known, boolean error, List<SutraProblem> out, java.util.Set<String> said) {
        if (name != null && !name.contains("{") && !name.isBlank() && !known.has().test(name) && said.add(name)) {
            String msg = "unknown format '" + name + "'" + hint(name, known) + (error ? "" : " (the value is written plain)");
            SutraProblem p = new SutraProblem("RCH-2020", msg, new SourceLocation(file, at == null ? 1 : at.line(), at == null ? 1 : at.column()));
            out.add(error ? p : p.warning());
        }
    }

    private static void walk(Object v, PNode at, String file, Known known, boolean error, List<SutraProblem> out,
            java.util.Set<String> said) {
        if (v instanceof Map<?, ?> m) {
            m.forEach((k, x) -> {
                if ("fmt".equals(k) && x instanceof String n) {
                    name(n, at, file, known, error, out, said);
                } else {
                    walk(x, at, file, known, error, out, said);
                }
            });
        } else if (v instanceof Collection<?> c) {
            c.forEach(x -> walk(x, at, file, known, error, out, said));
        } else if (v instanceof Panel p) {
            walk(p.columns(), at, file, known, error, out, said);
            walk(p.options(), at, file, known, error, out, said);
            walk(p.body(), at, file, known, error, out, said);
            walk(p.parts(), at, file, known, error, out, said);
        } else if (v instanceof com.ash.drishtiplatform.rachana.model.Column c) {
            name(c.fmt(), at, file, known, error, out, said);
        } else if (v instanceof com.ash.drishtiplatform.rachana.model.StripItem c) {
            name(c.fmt(), at, file, known, error, out, said);
        }
    }

    private static String hint(String name, Known known) {
        String best = null;
        int bestD = Integer.MAX_VALUE;
        for (String n : known.names().get()) {
            int d = Checker.distance(n, name);
            if (d < bestD || d == bestD && best != null && n.compareTo(best) < 0) {
                best = n;
                bestD = d;
            }
        }
        return best != null && bestD <= Math.max(2, name.length() / 2) ? " (did you mean '" + best + "'?)" : "";
    }
}
