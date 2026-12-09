/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.SutraProblem;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.PanelKind;
import com.ash.drishtiplatform.rachana.model.SourceLocation;
import com.ash.drishtiplatform.rachana.model.Wiring;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import com.ash.drishtiplatform.rachana.model.Ordered;
import java.util.LinkedHashSet;

/**
 * Reads a panel's Sutra Next wiring (RACHANA_REFERENCE.md 6 to 8): {@code source:} written as a mapping, {@code emits:}, {@code waits:} and
 * {@code children:} written as a list of groups. The older forms stay the kind's options: {@code source: "link(...)"} (an expression,
 * the panel reads that linked entity as {@code $}) and a tree table's {@code children: "@.kids"}.
 *
 * <p>Codes: {@code RCH-2057} a source or an event that cannot be read, {@code RCH-2056} a group of children that cannot be read,
 * {@code RCH-2010}/{@code 2011}/{@code 2012} a missing, unknown or mistyped key. Not thread-safe (one per builder).
 */
final class WiringReader {

    static final String EVENTS = "RCH-2057";
    static final String CHILDREN = "RCH-2056";
    private static final Pattern NAME = Pattern.compile("[a-z][a-z0-9-]{0,63}");
    private static final Set<String> SOURCE_KEYS = Ordered.set("pack", "kind", "id", "where", "search", "limit", "as-of", "model", "params", "table");
    /** A virtual table's name: {@code <domain>.<name>} (bi/TABLES_AND_MODELS.md section 2), with an optional major ({@code @1}). */
    private static final Pattern TABLE = Pattern.compile("[a-z][a-z0-9_]{0,62}\\.[a-z][a-z0-9_]{0,62}(@\\^?[0-9]+)?");
    private static final Pattern PARAM = Pattern.compile("[A-Za-z][A-Za-z0-9_-]{0,63}");
    private static final Set<String> EMIT_KEYS = Ordered.set("name", "on", "payload");
    private static final Set<String> GROUP_KEYS = Ordered.set("place", "show", "source", "waits", "panels");

    private final String file;
    private final List<SutraProblem> problems;
    private final Function<PNode, List<PNode>> panelList;
    private final Function<PNode, Panel> panel;
    private final com.ash.drishtiplatform.rachana.profile.Grammar grammar;

    /**
     * @param panelList a {@code panels:} node as its items, every {@code use:} expanded
     * @param panel one child panel as a panel (null when it cannot be read)
     */
    WiringReader(String file, List<SutraProblem> problems, Function<PNode, List<PNode>> panelList, Function<PNode, Panel> panel,
            com.ash.drishtiplatform.rachana.profile.Grammar grammar) {
        this.grammar = grammar;
        this.file = file;
        this.problems = problems;
        this.panelList = panelList;
        this.panel = panel;
    }

    /** Whether {@code key} with this value is wiring rather than an option of the kind. */
    static boolean isWiring(String key, PNode value) {
        return switch (key) {
            case "emits", "waits" -> true;
            case "source" -> value != null && value.isMap();
            case "children" -> value != null && value.isList();
            default -> false;
        };
    }

    Wiring read(Map<String, PNode> m, PanelKind kind) {
        Wiring.Source source = m.get("source") != null && m.get("source").isMap() ? source(m.get("source")) : null;
        List<Wiring.Emit> emits = m.containsKey("emits") ? emits(m.get("emits"), kind) : List.of();
        String waits = null;
        PNode w = m.get("waits");
        if (w != null) {
            if (!(w.value() instanceof String s) || s.isBlank()) {
                problem(EVENTS, "'waits' is the text a panel shows until the event it reads fires, such as \"Pick a trade\"", w);
            } else {
                waits = s;
            }
        }
        List<Wiring.Children> children = m.get("children") != null && m.get("children").isList() ? groups(m.get("children"), kind) : List.of();
        return source == null && emits.isEmpty() && waits == null && children.isEmpty() ? Wiring.NONE
                : new Wiring(source, emits, waits, children);
    }

    /**
     * A virtual table as a panel's source (spec/1/SPEC.md V13): {@code source: { table: trading.trade_legs, where: "...", limit, as-of }};
     * the rows are {@code $src}, read as the viewer may read the table. A table takes no kind, pack, id, search or parameters.
     */
    private Wiring.Source tableSource(PNode n, Map<String, PNode> m) {
        String table = text(m.get("table"));
        if (table == null || !TABLE.matcher(table).matches()) {
            problem("RCH-2012", "'table' in a source is a virtual table's name, <domain>.<name> (trading.trade_legs)", m.get("table"));
            return null;
        }
        for (String k : List.of("kind", "pack", "id", "search", "params", "model")) {
            if (m.containsKey(k)) {
                problem(EVENTS, "a source names a table or a kind, not both: '" + k + "' does not go with table (keep where, limit, as-of)", m.get(k));
                return null;
            }
        }
        int limit = Wiring.Source.DEFAULT_LIMIT;
        PNode l = m.get("limit");
        if (l != null) {
            if (!(l.value() instanceof Long v) || v < 1 || v > Wiring.Source.MAX_LIMIT) {
                problem(EVENTS, "'limit' in a source is a whole number from 1 to " + Wiring.Source.MAX_LIMIT, l);
            } else {
                limit = v.intValue();
            }
        }
        return Wiring.Source.ofTable(table, expr(m.get("where")), limit, expr(m.get("as-of")));
    }

    Wiring.Source source(PNode n) {
        Map<String, PNode> m = n.map();
        m.forEach((k, v) -> {
            if (!SOURCE_KEYS.contains(k)) {
                problem("RCH-2011", "unknown key '" + k + "' in source; a source takes pack, kind, id, where, search, limit, as-of, params, or table", v);
            }
        });
        if (m.containsKey("model")) {
            problem(EVENTS, "a source over a BI model is not built yet (RACHANA_REFERENCE.md 6): name a kind with id, where or search", m.get("model"));
            return null;
        }
        if (m.containsKey("table")) {
            return tableSource(n, m);
        }
        if (!grammar.sourceForm("kind")) {                                   // the kind form is a profile's (split step A7)
            problem("RCH-2010", "a source names the table it reads: table: <domain>.<name> (a kind's source comes with a profile that brings it)", n);
            return null;
        }
        String kind = text(m.get("kind"));
        if (kind == null || !NAME.matcher(kind).matches()) {
            problem("RCH-2010", "a source names the entity kind it reads: kind: <kind>", n);
            return null;
        }
        String pack = text(m.get("pack"));
        if (m.containsKey("pack") && (pack == null || !NAME.matcher(pack).matches())) {
            problem("RCH-2012", "'pack' in a source is a pack name (lower-case kebab)", m.get("pack"));
        }
        String id = expr(m.get("id"));
        String where = expr(m.get("where"));
        String search = expr(m.get("search"));
        int ways = (id != null ? 1 : 0) + (where != null ? 1 : 0) + (search != null ? 1 : 0);
        if (ways != 1) {
            problem(EVENTS, "a source of " + kind + " reads one entity (id), the entities a condition keeps (where) or a search (search): "
                    + (ways == 0 ? "it names none" : "name only one"), n);
            return null;
        }
        int limit = Wiring.Source.DEFAULT_LIMIT;
        PNode l = m.get("limit");
        if (l != null) {
            if (id != null || !(l.value() instanceof Long v) || v < 1 || v > Wiring.Source.MAX_LIMIT) {
                problem(EVENTS, id != null ? "'limit' applies to a where or search source, not one read by id"
                        : "'limit' in a source is a whole number from 1 to " + Wiring.Source.MAX_LIMIT, l);
            } else {
                limit = v.intValue();
            }
        }
        return new Wiring.Source(pack, kind, id, where, search, limit, expr(m.get("as-of")), params(kind, m.get("params"), id != null));
    }

    /**
     * A computed kind's parameters (DATA_ARCHITECTURE.md › Reactive connectors, section 6.1): a mapping of names to expressions ({@code confidence:
     * ctl.confidence}, {@code horizon: 1}); a number or a switch is its own literal. Only with {@code id}: a computation answers one question.
     */
    private Map<String, String> params(String kind, PNode n, boolean single) {
        if (n == null || n.value() == null) {
            return Map.of();
        }
        if (!n.isMap()) {
            problem("RCH-2012", "'params' in a source is a mapping of parameter names to expressions ({ confidence: ctl.confidence })", n);
            return Map.of();
        }
        if (!single) {
            problem(EVENTS, "'params' goes with a source read by id: a computed kind answers one question (" + kind + ")", n);
            return Map.of();
        }
        Map<String, String> out = new java.util.TreeMap<>();
        n.map().forEach((k, v) -> {
            if (!PARAM.matcher(k).matches()) {
                problem("RCH-2012", "'" + k + "' is not a parameter name (letters, digits, '_' and '-', starting with a letter)", v);
            } else if (v == null || v.value() == null || !v.isScalar()) {
                problem("RCH-2012", "parameter " + k + " is an expression written as text, a number or true/false", v == null ? n : v);
            } else {
                out.put(k, v.text());
            }
        });
        if (out.size() > Wiring.Source.MAX_PARAMS) {
            problem("RCH-2012", "a source takes at most " + Wiring.Source.MAX_PARAMS + " parameters", n);
        }
        return out;
    }

    private List<Wiring.Emit> emits(PNode n, PanelKind kind) {
        if (!n.isList()) {
            problem(EVENTS, "'emits' is a list of events: { name, on, payload }", n);
            return List.of();
        }
        List<Wiring.Emit> out = new ArrayList<>();
        Set<String> names = new LinkedHashSet<>();
        for (PNode e : n.list()) {
            if (!e.isMap()) {
                problem(EVENTS, "an event is a mapping: { name, on, payload }", e);
                continue;
            }
            Map<String, PNode> m = e.map();
            m.forEach((k, v) -> {
                if (!EMIT_KEYS.contains(k)) {
                    problem("RCH-2011", "unknown key '" + k + "' in an event; an event takes name, on, payload", v);
                }
            });
            String name = text(m.get("name"));
            if (name == null || !NAME.matcher(name).matches()) {
                problem(EVENTS, "an event needs a name, lower-case kebab (select, open, drill, filter, change)", e);
                continue;
            }
            if (!names.add(name)) {
                problem(EVENTS, "the panel emits '" + name + "' twice", e);
            }
            String on = text(m.get("on"));
            boolean sent = com.ash.drishtiplatform.rachana.model.Effects.AT_FIRE.contains(on) && SutraBlocks.atLeast(grammar.level(), "1.2");   // a form sent
            if (sent && kind != PanelKind.FORM) {
                problem(EVENTS, "event " + name + ": a " + (kind == null ? "?" : kind.id()) + " panel cannot fire on " + on + " (submit, cancel: form)", m.get("on"));
                continue;
            }
            boolean point = sent || Wiring.POINT_CLICK.equals(on) && SutraBlocks.atLeast(grammar.level(), Wiring.POINT_SINCE);
            if (point && !sent && (kind == null || !Wiring.POINT_KINDS.contains(kind.id()))) {
                problem(EVENTS, "event " + name + ": a " + (kind == null ? "?" : kind.id()) + " panel cannot fire on point-click (point-click: "
                        + String.join(", ", new java.util.TreeSet<>(Wiring.POINT_KINDS)) + "; row-click: table, ladder; bar-click: hbar)", m.get("on"));
                continue;
            }
            if (!point && (on == null || !Wiring.TRIGGERS.contains(on))) {
                boolean points = SutraBlocks.atLeast(grammar.level(), Wiring.POINT_SINCE);     // level 1.2 fires point-click: it is not "later"
                java.util.Set<String> fired = new java.util.TreeSet<>(Wiring.TRIGGERS);
                if (points) {
                    fired.add(Wiring.POINT_CLICK);
                }
                problem(EVENTS, "event " + name + ": 'on' is what fires it, one of " + String.join(", ", fired)
                        + (on == null ? "" : ", not '" + on + "' (" + (points ? "" : "point-click, ") + "select, submit, load and tick come in later phases)"),
                        m.get("on") == null ? e : m.get("on"));
                continue;
            }
            boolean rows = kind == PanelKind.TABLE || kind == PanelKind.LADDER;
            if (!point && ("row-click".equals(on) && !rows || "bar-click".equals(on) && kind != PanelKind.HBAR)) {
                problem(EVENTS, "event " + name + ": a " + (kind == null ? "?" : kind.id()) + " panel cannot fire on " + on
                        + " (row-click: table, ladder; bar-click: hbar)", m.get("on"));
                continue;
            }
            Map<String, Wiring.Field> payload = new LinkedHashMap<>();
            PNode p = m.get("payload");
            if (p != null && !p.isMap()) {
                problem(EVENTS, "event " + name + ": the payload is a mapping of field to expression, such as { trade: \"@.TRADE_ID\" }", p);
            } else if (p != null) {
                p.map().forEach((field, v) -> {
                    Wiring.Field f = field(name, field, v);
                    if (f != null) {
                        payload.put(field, f);
                    }
                });
            }
            out.add(new Wiring.Emit(name, on, payload));
        }
        return out;
    }

    private Wiring.Field field(String event, String field, PNode v) {
        if (!field.matches("[A-Za-z_][A-Za-z0-9_]*")) {
            problem(EVENTS, "event " + event + ": payload field '" + field + "' must be a name (letters, digits, _), read as @<panel>." + event + "." + field, v);
            return null;
        }
        if (v.value() instanceof String s) {
            return new Wiring.Field(s, "any");
        }
        if (v.isMap() && v.map().get("bind") != null && v.map().get("bind").value() instanceof String b) {
            String type = text(v.map().get("type"));
            if (type != null && !Wiring.TYPES.contains(type)) {
                problem(EVENTS, "event " + event + ": payload field " + field + " has type '" + type + "'; types are " + String.join(", ", Wiring.TYPES), v);
                return null;
            }
            return new Wiring.Field(b, type == null ? "any" : type);
        }
        problem(EVENTS, "event " + event + ": payload field " + field + " is an expression (\"@.TRADE_ID\") or { bind, type }", v);
        return null;
    }

    private List<Wiring.Children> groups(PNode n, PanelKind kind) {
        List<Wiring.Children> out = new ArrayList<>();
        for (PNode g : n.list()) {
            if (!g.isMap()) {
                problem(CHILDREN, "a group of children is a mapping: { place, show, source, waits, panels }", g);
                continue;
            }
            Map<String, PNode> m = g.map();
            m.forEach((k, v) -> {
                if (!GROUP_KEYS.contains(k)) {
                    problem("RCH-2011", "unknown key '" + k + "' in children; a group takes place, show, source, waits, panels", v);
                }
            });
            String place = text(m.get("place"));
            place = place == null ? "detail-below" : place;
            if (!Wiring.PLACES.contains(place)) {
                problem(CHILDREN, "'place' of children is one of " + String.join(", ", Wiring.PLACES) + ", not '" + place + "'", m.get("place"));
                continue;
            }
            if ("expand-row".equals(place) && kind != PanelKind.TABLE && kind != PanelKind.LADDER) {
                problem(CHILDREN, "children placed expand-row open under a row: only a table or ladder has rows", m.get("place"));
                continue;
            }
            String show = text(m.get("show"));
            show = show == null ? "on-select" : show;
            if (!Wiring.SHOWS.contains(show)) {
                problem(CHILDREN, "'show' of children is one of " + String.join(", ", Wiring.SHOWS) + ", not '" + show + "'", m.get("show"));
                continue;
            }
            Wiring.Source source = m.get("source") == null ? null : m.get("source").isMap() ? source(m.get("source")) : null;
            if (m.get("source") != null && !m.get("source").isMap()) {
                problem(CHILDREN, "the source of children is a mapping: { kind, id }", m.get("source"));
            }
            String waits = text(m.get("waits"));
            List<Panel> panels = new ArrayList<>();
            PNode list = m.get("panels");
            if (list == null || !list.isList() || list.list().isEmpty()) {
                problem(CHILDREN, "a group of children needs panels: a list of panels", list == null ? g : list);
                continue;
            }
            for (PNode c : panelList.apply(list)) {
                Panel p = panel.apply(c);
                if (p != null) {
                    panels.add(p);
                }
            }
            out.add(new Wiring.Children(place, show, source, waits, panels));
        }
        return out;
    }

    private static String text(PNode n) {
        return n == null || n.value() == null ? null : n.text();
    }

    private String expr(PNode n) {
        if (n == null || n.value() == null) {
            return null;
        }
        if (!n.isScalar()) {
            problem("RCH-2012", "a source's id, where, search and as-of are expressions written as text", n);
            return null;
        }
        return n.text();
    }

    private void problem(String code, String message, PNode at) {
        problems.add(new SutraProblem(code, message, new SourceLocation(file, at.line(), at.column())));
    }

    /** For {@link KeyTables}. */
    static Set<String> sourceKeys() {
        return SOURCE_KEYS;
    }

    /** For {@link KeyTables}. */
    static Set<String> emitKeys() {
        return EMIT_KEYS;
    }

    /** For {@link KeyTables}. */
    static Set<String> groupKeys() {
        return GROUP_KEYS;
    }
}
