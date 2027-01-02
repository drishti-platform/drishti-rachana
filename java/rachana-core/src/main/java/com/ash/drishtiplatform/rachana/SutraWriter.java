/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana;

import com.ash.drishtiplatform.rachana.model.Column;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.StripItem;
import com.ash.drishtiplatform.rachana.model.Sutra;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Writes a {@link Sutra} back to Rachana YAML. Sutra Studio uses it to turn an inferred layout into a
 * starting Sutra ("start from inference"), so a person edits a working layout instead of a blank page.
 * The output parses back to an equal model.
 */
public final class SutraWriter {

    /** The Sutra written as YAML under this name and version, with a comment saying it was started from inference. */
    public String write(Sutra s, String name, int version) {
        return write(s, name, version, s.match() == null ? "Started from inference. Edit freely."
                : "Started from inference for " + s.match().kind() + ". Edit freely.");
    }

    /** As {@link #write(Sutra, String, int)} with the given description (a one-line, plain sentence). */
    public String write(Sutra s, String name, int version, String description) {
        StringBuilder y = new StringBuilder();
        y.append("rachana: ").append(s.level() == null || com.ash.drishtiplatform.rachana.profile.Grammar.MAJOR_ONLY.equals(s.level()) ? String.valueOf(com.ash.drishtiplatform.rachana.parse.SutraParser.LANGUAGE)
                : s.level()).append('\n');                          // SPEC 2.1: the level it declares; 1.0 is written rachana: 1
        y.append("sutra: ").append(name).append('\n');
        y.append("version: ").append(version).append('\n');
        y.append("description: ").append(description.matches("[A-Za-z0-9 .,()/-]*") ? description : q(description)).append('\n');
        if (s.match() != null) {                                 // the entity additions' key (split step A7)
            y.append("match: { kind: ").append(s.match().kind());
            if (s.match().where() != null) {
                y.append(", where: ").append(q(s.match().where()));
            }
            y.append(", priority: ").append(Math.max(1, s.match().priority())).append(" }\n");
        }
        if (s.title() != null) {
            y.append("title: { ");
            if (s.title().pill() != null) {
                y.append("pill: ").append(q(s.title().pill())).append(", ");
            }
            y.append("id: ").append(q(s.title().id()));
            if (s.title().with() != null) {
                y.append(", with: ").append(q(s.title().with()));
            }
            y.append(" }\n");
        }
        if (!s.strip().isEmpty()) {
            y.append("strip:\n");
            for (StripItem i : s.strip()) {
                y.append("  - { label: ").append(q(i.label())).append(", bind: ").append(q(i.bind()));
                opt(y, "fmt", i.fmt());
                opt(y, "tone", i.tone());
                if (i.emphasis()) {
                    y.append(", emphasis: true");
                }
                y.append(" }\n");
            }
        }
        y.append("panels:\n");
        for (Panel p : s.panels()) {
            panel(y, p, "  - ", "    ");
        }
        if (!s.keys().isEmpty()) {
            y.append("keys: {");
            boolean first = true;
            for (Map.Entry<String, String> e : new java.util.TreeMap<>(s.keys()).entrySet()) {
                y.append(first ? " " : ", ").append(e.getKey()).append(": ").append(q(e.getValue()));
                first = false;
            }
            y.append(" }\n");
        }
        return y.toString();
    }

    private void panel(StringBuilder y, Panel p, String first, String ind) {
        y.append(first).append("id: ").append(p.id()).append('\n');
        y.append(ind).append("kind: ").append(p.kind().id()).append('\n');
        if (p.title() != null) {
            y.append(ind).append("title: ").append(q(p.title())).append('\n');
        }
        line(y, ind, "key", p.key());
        line(y, ind, "code", p.code());
        if (p.area() != null && !"MAIN".equals(p.area().name())) {
            y.append(ind).append("area: ").append(p.area().name().toLowerCase(Locale.ROOT)).append('\n');
        }
        for (Map.Entry<String, Object> e : p.options().entrySet()) {
            y.append(ind).append(e.getKey()).append(": ").append(value(e.getValue())).append('\n');
        }
        if (!p.columns().isEmpty()) {
            y.append(ind).append("columns:\n");
            for (Column c : p.columns()) {
                y.append(ind).append("  - { label: ").append(q(c.label())).append(", bind: ").append(q(c.bind()));
                opt(y, "fmt", c.fmt());
                opt(y, "tone", c.tone());
                if (c.total()) {
                    y.append(", total: true");
                }
                if (c.link()) {
                    y.append(", link: true");
                } else if (c.route() != null) {
                    y.append(", link: ").append(value(c.route()));          // level 1.4: a route link in the cell (SPEC 2.11.8)
                }
                opt(y, "sub", c.sub());                                    // level 1.4: the cell's second line
                if (c.bar()) {
                    y.append(", bar: true");                                 // level 1.7: a data bar in the cell
                }
                if (c.heat()) {
                    y.append(", heat: true");                                // level 1.7: a colour scale
                }
                opt(y, "icon", c.icon());                                  // level 1.7: the icon's name, read per row
                y.append(" }\n");
            }
        }
        if (p.body() != null) {
            y.append(ind).append("body:\n");
            Panel b = p.body();
            y.append(ind).append("  kind: ").append(b.kind().id()).append('\n');
            if (!b.columns().isEmpty()) {
                y.append(ind).append("  columns:\n");
                for (Column c : b.columns()) {
                    y.append(ind).append("    - { label: ").append(q(c.label())).append(", bind: ").append(q(c.bind()));
                    opt(y, "fmt", c.fmt());
                    y.append(" }\n");
                }
            }
        }
        if (!p.parts().isEmpty()) {
            y.append(ind).append("panels:\n");
            for (Panel part : p.parts()) {
                panel(y, part, ind + "  - ", ind + "    ");
            }
        }
    }

    private static String value(Object v) {
        if (v instanceof List<?> l) {
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < l.size(); i++) {
                sb.append(i == 0 ? "" : ", ").append(value(l.get(i)));
            }
            return sb.append(']').toString();
        }
        if (v instanceof Map<?, ?> m) {
            StringBuilder sb = new StringBuilder("{");
            boolean first = true;
            for (Map.Entry<?, ?> e : m.entrySet()) {
                sb.append(first ? " " : ", ").append(e.getKey()).append(": ").append(value(e.getValue()));
                first = false;
            }
            return sb.append(" }").toString();
        }
        return v instanceof Number || v instanceof Boolean ? v.toString() : q(String.valueOf(v));
    }

    private static void line(StringBuilder y, String ind, String k, String v) {
        if (v != null) {
            y.append(ind).append(k).append(": ").append(q(v)).append('\n');
        }
    }

    private static void opt(StringBuilder y, String k, String v) {
        if (v != null) {
            y.append(", ").append(k).append(": ").append(q(v));
        }
    }

    /** Double-quoted YAML scalar, escaped. */
    static String q(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
