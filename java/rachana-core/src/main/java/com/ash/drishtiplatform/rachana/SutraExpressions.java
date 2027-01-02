/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana;

import com.ash.drishtiplatform.rachana.el.ElCompiler;
import com.ash.drishtiplatform.rachana.el.ElException;
import com.ash.drishtiplatform.rachana.model.Column;
import com.ash.drishtiplatform.rachana.model.Control;
import com.ash.drishtiplatform.rachana.model.ControlRules;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.PanelKind;
import com.ash.drishtiplatform.rachana.model.SourceLocation;
import com.ash.drishtiplatform.rachana.model.Sutra;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.ash.drishtiplatform.rachana.model.Ordered;
import java.util.LinkedHashSet;

/**
 * Knows which Sutra values are Rachana-EL and compiles them all at load time, so a typo in an expression
 * is reported against the file (with {@code RCH-2101}) instead of surfacing as a broken view.
 */
public final class SutraExpressions {

    /** Per panel kind, the options that hold expressions (the rest are field names or literals). */
    static final Map<PanelKind, Set<String>> EL_OPTIONS = Ordered.map(PanelKind.KV, Set.of("rows"), PanelKind.TABLE, Ordered.set("rows", "where", "limit", "moreLabel", "highlight", "children", "crumb", "root", "totalFrom"), PanelKind.TABS, Ordered.set("each", "tabTitle"), PanelKind.LINE, Ordered.set("rows", "where", "source", "mark"), PanelKind.AREA, Ordered.set("where", "rows", "limit"), PanelKind.HBAR, Ordered.set("where", "rows"), PanelKind.LADDER, Ordered.set("rows", "where", "highlight", "children", "crumb", "root"), PanelKind.GAUGE, Ordered.set("value", "max", "min"), PanelKind.LINKS, Set.of(), PanelKind.STATUS, Set.of(), PanelKind.PROVENANCE, Set.of(), PanelKind.MARKDOWN, Set.of(), PanelKind.SURFACE, Ordered.set("where", "rows"), PanelKind.WATERFALL, Ordered.set("where", "rows"), PanelKind.HISTOGRAM, Ordered.set("where", "rows"), PanelKind.SCATTER, Ordered.set("where", "rows"), PanelKind.CANDLESTICK, Ordered.set("where", "rows"), PanelKind.GRAPH, Ordered.set("nodes", "edges"), PanelKind.TIMELINE, Ordered.set("where", "rows"), PanelKind.PIVOT, Ordered.set("where", "rows", "across", "value", "totalsFrom"), PanelKind.METRIC, Ordered.set("value", "delta", "spark", "valueIcon"), PanelKind.MAP, Ordered.set("highlight", "region"), PanelKind.GRID, Ordered.set("rows", "where"), PanelKind.TREE, Ordered.set("rows", "where"), PanelKind.CHART, Ordered.set("rows", "where"),
            PanelKind.SPANS, Ordered.set("rows", "where"), PanelKind.SEQUENCE, Ordered.set("rows", "where"), PanelKind.THREAD, Ordered.set("rows", "where"),
            PanelKind.BOARD, Ordered.set("rows", "where"), PanelKind.GROUP, Ordered.set("each", "where"), PanelKind.IMAGE, Set.of("src"));

    /** The expression options of a panel kind: its own, and {@code source} for every kind that reads data. */
    static Set<String> expressionOptions(PanelKind kind) {
        Set<String> own = new LinkedHashSet<>(EL_OPTIONS.getOrDefault(kind, Set.of()));
        own.add(com.ash.drishtiplatform.rachana.model.Panel.WHEN);                        // every kind may be shown only when ...
        if (!kind.readsData() || own.contains("source")) {
            return own;
        }
        Set<String> all = new LinkedHashSet<>(own);
        all.add("source");
        return all;
    }

    /**
     * The options of panel kind {@code kind} (its written word) whose values are expressions: its own, {@code when}, and {@code source}
     * for a kind that reads data; empty for a word that is no panel kind.
     */
    public static Set<String> expressionOptions(String kind) {
        return PanelKind.parse(kind).map(SutraExpressions::expressionOptions).orElse(Set.of());
    }

    /** The message without its leading RCH-nnnn: the problem carries the code itself. */
    /** The problem's words with the source in front, once (a compiler at level 1.1 has put it there already). */
    private static String whole(String what, String src, ElException e) {
        String words = withoutCode(e.getMessage());
        return words.startsWith(what + " '" + src + "': ") ? words : what + " '" + src + "': " + words;
    }

    private static String withoutCode(String message) {
        return message == null ? "" : message.replaceFirst("^RCH-\\d+\\s*:?\\s*", "");
    }

    /** The problems of one check, and the control ids the Sutra declares (for {@code ctl.<id>} references). */
    private static final class Run {
        private final List<SutraProblem> problems = new ArrayList<>();
        private final Set<String> declared;
        /** Whether the Sutra is of language level 1.4 or later (a panel's code is then a template). */
        boolean l14;

        Run(Set<String> declared) {
            this.declared = declared;
        }

        void add(SutraProblem p) {
            problems.add(p);
        }

        void references(String src, SourceLocation at) {
            for (String id : ControlRules.references(src)) {
                if (!declared.contains(id)) {
                    problems.add(new SutraProblem("RCH-2036", "'ctl." + id + "' reads a control the Sutra does not declare"
                            + (declared.isEmpty() ? " (it has no controls:)" : " (it has " + String.join(", ", new java.util.TreeSet<>(declared)) + ")"), at));
                }
            }
        }
    }

    private final ElCompiler compiler;

    /** Checks a parsed Sutra's expressions with this compiler, so with its functions, language level and limits. */
    public SutraExpressions(ElCompiler compiler) {
        this.compiler = compiler;
    }

    /** Compiles every expression in {@code s}; returns the problems (empty when all compile). */
    public List<SutraProblem> check(Sutra s) {
        return com.ash.drishtiplatform.rachana.parse.ProblemPlaces.place(s, com.ash.drishtiplatform.rachana.el.Declarations.within(s.declarations(), () -> checked(s)));
    }

    private List<SutraProblem> checked(Sutra s) {
        Run out = new Run(s.controls().stream().map(Control::id).collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new)));
        out.l14 = com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(s.level(), "1.4");
        s.controls().forEach(c -> {
            expr(c.from(), c.location(), out);
            expr(c.min(), c.location(), out);
            expr(c.max(), c.location(), out);
            if (com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(s.level(), "1.4")) {   // level 1.4 (SPEC 2.11.21): the starting value and the label as a template
                expr(c.initial(), c.location(), out);
                template(c.label(), c.location(), out);
            }
            com.ash.drishtiplatform.rachana.model.Effects.controls(s).getOrDefault(c.id(), Map.of()).values()
                    .forEach(list -> effects(list, c.location(), out));     // level 1.2, I1: a control's change
        });
        if (s.submit() != null) {
            s.submit().forEach(b -> template(String.valueOf(b.get("label")), s.location(), out));   // level 1.4 (SPEC 2.11.22): the submit buttons' words
        }
        if (s.match() != null) {
            expr(s.match().where(), s.location(), out);
        }
        if (s.title() != null) {
            expr(s.title().id(), s.location(), out);
            expr(s.title().with(), s.location(), out);
        }
        s.strip().forEach(i -> expr(i.bind(), i.location(), out));
        s.panels().forEach(p -> panel(p, out));
        s.keys().values().forEach(a -> {
            if (a.startsWith("link(")) {
                expr(a, s.location(), out);
            }
        });
        if (com.ash.drishtiplatform.rachana.model.AppKeys.at(s.level())) {
            level110(s, out);                                                       // SPEC 2.18: every expression of level 1.10, through this one check
        }
        SutraWiring.check(s).forEach(out::add);         // events, sources, children: RACHANA_REFERENCE.md 14
        com.ash.drishtiplatform.rachana.el.Declarations d = s.declarations();   // level 1.2: every let value and function body, used or not (X41, S2)
        d.lets().keySet().forEach(l -> expr(l, s.location(), out));
        d.functions().values().forEach(f -> expr(f.name() + "(" + String.join(", ", java.util.Collections.nCopies(f.params().size(), "null")) + ")",
                s.location(), out));
        return out.problems;
    }

    /**
     * The expressions level 1.10 adds outside a panel (SPEC 2.18): a page's {@code on:} lists, a what-if entry's {@code inputs} and
     * {@code preview}, and the effect lists of the page's head tools (where {@code go}, {@code export} and {@code copy} may stand). Each is
     * reported at its own pointer ({@code /on/<trigger>}, {@code /data/<entry>}, {@code /page/tools/<i>}).
     */
    private void level110(Sutra s, Run out) {
        if (s.extension(com.ash.drishtiplatform.rachana.model.AppKeys.COMPILED_ON) instanceof Map<?, ?> on) {
            on.forEach((trigger, list) -> {
                if ("notice".equals(trigger) && com.ash.drishtiplatform.rachana.model.AppKeys113.at(s.level())) {                                // level 1.13 (SPEC 2.21.5): entries {kind, when?, do}
                    for (Map<String, Object> entry : maps(list)) {
                        if (entry.get("when") instanceof String w) {
                            expr(w, s.location(), "/on/notice", out);
                        }
                        effects(maps(entry.get("do")), s.location(), "/on/notice", out);
                    }
                } else {
                    effects(maps(list), s.location(), "/on/" + pointer(String.valueOf(trigger)), out);
                }
            });
        }
        if (s.extension(com.ash.drishtiplatform.rachana.model.AppKeys.COMPILED_WHAT_IF) instanceof Map<?, ?> whatIfs) {
            whatIfs.forEach((name, w) -> {
                if (w instanceof com.ash.drishtiplatform.rachana.parse.WhatIfReader.WhatIf entry) {
                    String at = "/data/" + pointer(String.valueOf(name));
                    entry.inputs().forEach((k, x) -> expr(x, s.location(), at + "/inputs/" + pointer(k), out));
                    if (entry.preview() != null) {
                        entry.preview().forEach((k, x) -> expr(x, s.location(), at + "/preview/" + pointer(k), out));
                    }
                }
            });
        }
        if (s.page() != null) {
            List<Map<String, Object>> tools = s.page().tools();
            for (int i = 0; i < tools.size(); i++) {
                Map<String, Object> t = tools.get(i);
                String at = "/page/tools/" + i;
                effects(com.ash.drishtiplatform.rachana.model.Effects.effectsOf(t), s.location(), at, out);
                if (t.get("menu") instanceof List<?> menu) {
                    for (int j = 0; j < menu.size(); j++) {
                        if (menu.get(j) instanceof Map<?, ?> entry) {
                            effects(com.ash.drishtiplatform.rachana.model.Effects.effectsOf(cast(entry)), s.location(), at + "/menu/" + j, out);
                        }
                    }
                }
            }
        }
    }

    /**
     * A flow panel's expressions (SPEC 2.18.5): {@code flow.key}, each step's {@code label}, {@code when}, panels and {@code next} and
     * {@code back} lists, and the flow's {@code step} list (its {@code submit} and {@code cancel} lists are walked with every panel's).
     */
    private void flow(Panel p, Run out) {
        if (!(p.options().get(com.ash.drishtiplatform.rachana.parse.FlowReader.OPTION) instanceof com.ash.drishtiplatform.rachana.parse.FlowReader.Flow f)) {
            return;
        }
        expr(f.key(), p.location(), out);
        if (f.form().get("steps") instanceof List<?> steps) {
            steps.forEach(st -> {
                if (st instanceof Map<?, ?> m && m.get("label") instanceof String label) {
                    template(label, p.location(), out);
                }
            });
        }
        f.steps().values().forEach(st -> {
            expr(st.when(), p.location(), out);
            st.panels().forEach(c -> panel(c, out));
            if (st.next() != null) {
                effects(st.next(), p.location(), out);
            }
            if (st.back() != null) {
                effects(st.back(), p.location(), out);
            }
        });
        effects(com.ash.drishtiplatform.rachana.model.Effects.list(p, "step"), p.location(), out);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> cast(Map<?, ?> m) {
        return (Map<String, Object>) m;
    }

    private static List<Map<String, Object>> maps(Object list) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (list instanceof List<?> l) {
            l.forEach(o -> {
                if (o instanceof Map<?, ?> m) {
                    out.add(cast(m));
                }
            });
        }
        return out;
    }

    private static String pointer(String key) {
        return key.replace("~", "~0").replace("/", "~1");
    }

    private void panel(Panel p, Run out) {
        template(p.title(), p.location(), out);
        for (Column c : p.columns()) {
            expr(c.bind(), p.location(), out);
            expr(c.icon(), p.location(), out);                           // level 1.7: the icon's name, read per row
            template(c.sub(), p.location(), out);                        // level 1.4: a cell's second line
            if (c.route() != null) {
                linkArgs(c.route(), p.location(), out);                  // level 1.4: a cell's route link, read with @ the row
            }
        }
        for (String opt : expressionOptions(p.kind())) {
            Object v = p.options().get(opt);
            if (v instanceof String str) {
                expr(str, p.location(), out);
            }
        }
        if (p.options().get("fields") instanceof List<?> fields) {
            for (Object f : fields) {
                if (f instanceof Map<?, ?> m && m.get("bind") != null) {
                    expr(m.get("bind").toString(), p.location(), out);
                }
            }
        }
        if (p.options().get("levels") instanceof List<?> levels) {        // a drill table: each level's rows, crumb and column binds
            for (Object l : levels) {
                if (l instanceof Map<?, ?> m) {
                    for (String k : List.of("rows", "crumb")) {
                        if (m.get(k) instanceof String s) {
                            expr(s, p.location(), out);
                        }
                    }
                    if (m.get("columns") instanceof List<?> cols) {
                        cols.forEach(c -> {
                            if (c instanceof Map<?, ?> cm && cm.get("bind") instanceof String b) {
                                expr(b, p.location(), out);
                            }
                        });
                    }
                }
            }
        }
        if (p.kind() == PanelKind.PIVOT && "none".equals(p.options().get("agg"))) {
            matrixFigures(p, out);                                          // language 1.7, SPEC 2.15.10: a figure of agg none is read, never aggregated
        }
        // an interactive pivot's fields: the expressions it reads per row
        p.pivot().ifPresent(spec -> spec.fields().forEach(f -> expr(f.bind(), p.location(), out)));
        if (p.kind() == PanelKind.HISTOGRAM && p.options().get("markers") instanceof List<?> markers) {
            for (Object mk : markers) {
                if (mk instanceof Map<?, ?> m && m.get("value") != null) {
                    expr(m.get("value").toString(), p.location(), out);
                }
            }
        }
        if (p.kind() == PanelKind.MAP && p.options().get("shade") instanceof Map<?, ?> sh) {
            for (String key : List.of("field", "by")) {
                if (sh.get(key) != null) {
                    expr(sh.get(key).toString(), p.location(), out);
                }
            }
        }
        if (p.kind() == PanelKind.MARKDOWN || p.kind() == PanelKind.PROSE) {
            p.option("text").ifPresent(t -> template(t, p.location(), out));
        }
        level14(p, out);
        if (p.options().get(com.ash.drishtiplatform.rachana.model.ElementPanel.OPTIONS) instanceof Map<?, ?> written
                && p.options().get(com.ash.drishtiplatform.rachana.model.ElementPanel.KIND) != null) {   // level 1.11 (SPEC 2.19.3): an element's expression options
            Map<?, ?> at = p.options().get(com.ash.drishtiplatform.rachana.model.ElementPanel.AT) instanceof Map<?, ?> a ? a : Map.of();
            written.forEach((k, v) -> {
                if (v instanceof com.ash.drishtiplatform.rachana.model.ElementPanel.Expression x) {
                    expr(x.source(), p.location(), at.get(k) == null ? null : String.valueOf(at.get(k)), out);
                }
            });
            p.option("alt").ifPresent(t -> template(String.valueOf(t), p.location(), out));
        }
        for (Map<String, Object> a : com.ash.drishtiplatform.rachana.model.Effects.actions(p)) {   // level 1.2, I1: an action's label and question
            template(String.valueOf(a.get("label")), p.location(), out);
            if (a.get("confirm") instanceof String q) {
                template(q, p.location(), out);
            }
        }
        effects(com.ash.drishtiplatform.rachana.model.Effects.every(p), p.location(), out);   // level 1.2, I1: each effect's expressions, @ the clicked row
        if (p.body() != null) {
            panel(p.body(), out);
        }
        p.parts().forEach(part -> panel(part, out));
        wiring(p.wiring(), p.location(), out);
        if (p.kind() == PanelKind.FLOW) {
            flow(p, out);                                                   // level 1.10: a flow's own expressions
        }
    }

    /** With {@code agg: none} the figures are the server's own: a figure written as an aggregate call ({@code sum(@.x)}) would read its input only, so it is {@code RCH-2023}. */
    private void matrixFigures(Panel p, Run out) {
        List<String> figures = new java.util.ArrayList<>();
        if (p.options().get("value") instanceof String v) {
            figures.add(v);
        }
        if (p.options().get("values") instanceof List<?> items) {
            for (Object i : items) {
                if (i instanceof Map<?, ?> m && m.get("field") instanceof String f) {
                    figures.add(f);
                }
            }
        }
        for (String f : figures) {
            if (f.indexOf('(') <= 0) {
                continue;
            }
            try {
                if (com.ash.drishtiplatform.rachana.el.Functions.aggregateCall(compiler.compile(f)).isPresent()) {
                    out.add(new SutraProblem("RCH-2023", "panel '" + p.id() + "': the figure '" + f + "' is an aggregate call, and with 'agg: none' the server already worked the figure out: write the field or an expression of the row", p.location()));
                }
            } catch (ElException e) {
                // reported as RCH-2101 where the figure is read
            }
        }
    }

    /** The words and expressions level 1.4 adds (SPEC 2.11): a group's title, an image's and an alert's words, links, row actions. */
    private void level14(Panel p, Run out) {
        List<String> templates = switch (p.kind()) {
            case GROUP -> List.of("groupTitle");
            case IMAGE -> List.of("alt", "caption");
            case ALERT -> List.of("heading", "text", "hint");
            default -> List.of();
        };
        for (String k : templates) {
            p.option(k).ifPresent(t -> template(t, p.location(), out));
        }
        if (out.l14 && p.kind() != PanelKind.ALERT) {
            template(p.code(), p.location(), out);                                      // SPEC 2.11.22: the code at the heading's right
        }
        if ((p.kind() == PanelKind.TABLE || p.kind() == PanelKind.LADDER)) {
            p.option("caption").ifPresent(t -> template(t, p.location(), out));         // SPEC 2.11.22: the table's own caption
        }
        if (p.options().get("landmark") instanceof Map<?, ?> lm && lm.get("label") instanceof String t) {
            template(t, p.location(), out);                                             // SPEC 2.11.22: the landmark's name
        }
        if (p.options().get("link") instanceof Map<?, ?> link) {
            linkArgs(link, p.location(), out);
        }
        if (p.kind() == PanelKind.ALERT && p.options().get("links") instanceof List<?> links) {
            for (Object l : links) {
                if (l instanceof Map<?, ?> m) {
                    template(String.valueOf(m.get("label")), p.location(), out);
                    if (m.get("link") instanceof Map<?, ?> link) {
                        linkArgs(link, p.location(), out);
                    }
                }
            }
        }
        for (Map<String, Object> a : com.ash.drishtiplatform.rachana.model.Effects.rowActions(p)) {
            template(String.valueOf(a.get("label")), p.location(), out);
            if (a.get("confirm") instanceof String q) {
                template(q, p.location(), out);
            }
            if (a.get("when") instanceof String w) {
                expr(w, p.location(), out);
            }
        }
    }

    private void linkArgs(Map<?, ?> link, SourceLocation at, Run out) {
        if (link.get("args") instanceof Map<?, ?> args) {
            args.values().forEach(v -> expr(String.valueOf(v), at, out));
        }
        if (link.get("anchor") instanceof String a) {
            template(a, at, out);                                    // a template (SPEC 2.11.8)
        }
    }

    /** Each effect's expressions and templates; a value read from the event ({@code event}, {@code event.<field>}) is filled in when it fires. */
    private void effects(List<Map<String, Object>> list, SourceLocation at, Run out) {
        effects(list, at, null, out);
    }

    /**
     * As {@link #effects(List, SourceLocation, Run)}, reported at {@code path} when it is given. Level 1.10 (SPEC 2.18.3): {@code go}'s
     * {@code args}, {@code export}'s {@code name} and {@code copy}'s text are read as every effect's values are.
     */
    private void effects(List<Map<String, Object>> list, SourceLocation at, String path, Run out) {
        for (Map<String, Object> e : list) {
            for (String k : List.of("to", "when")) {
                if (e.get(k) instanceof String x && !("to".equals(k) && com.ash.drishtiplatform.rachana.model.Effects.eventPath(x) != null)) {
                    expr(x, at, path, out);
                }
            }
            for (String k : List.of("with", "args")) {
                if (e.get(k) instanceof Map<?, ?> w) {
                    for (Object x : w.values()) {
                        if (x instanceof Map<?, ?> each && each.get("record") instanceof Map<?, ?> record) {   // level 1.13 (SPEC 2.21.6): each record's expressions
                            record.values().forEach(r -> expr(String.valueOf(r), at, path, out));
                        } else if (com.ash.drishtiplatform.rachana.model.Effects.eventPath(x) == null) {
                            expr(String.valueOf(x), at, path, out);
                        }
                    }
                }
            }
            if (("notify".equals(e.get("do")) || "copy".equals(e.get("do"))) && e.get("text") instanceof String t) {
                template(t, at, path, out);
            }
            if ("export".equals(e.get("do")) && e.get("name") instanceof String n) {
                template(n, at, path, out);
            }
        }
    }

    /** A panel's source and payload expressions, and its children's panels (RACHANA_REFERENCE.md 6 to 8). */
    private void wiring(com.ash.drishtiplatform.rachana.model.Wiring w, SourceLocation at, Run out) {
        if (w.source() != null) {
            w.source().expressions().forEach(e -> expr(e, at, out));
        }
        w.emits().forEach(e -> e.payload().values().stream()             // a form's sent values (event): filled in when it is sent
                .filter(f -> !com.ash.drishtiplatform.rachana.model.Effects.AT_FIRE.contains(e.on()) || com.ash.drishtiplatform.rachana.model.Effects.eventPath(f.bind()) == null)
                .forEach(f -> expr(f.bind(), at, out)));
        if (w.waits() != null) {
            template(w.waits(), at, out);
        }
        for (var g : w.children()) {
            if (g.source() != null) {
                g.source().expressions().forEach(e -> expr(e, at, out));
            }
            g.panels().forEach(c -> panel(c, out));
        }
    }

    private void expr(String src, SourceLocation at, Run out) {
        expr(src, at, null, out);
    }

    private void template(String src, SourceLocation at, Run out) {
        template(src, at, null, out);
    }

    /** The one expression check ({@code RCH-2101}); {@code path}, when given, is the pointer the problem is reported at. */
    private void expr(String src, SourceLocation at, String path, Run out) {
        if (src == null) {
            return;
        }
        out.references(src, at);
        try {
            compiler.compile(src);
        } catch (ElException e) {
            out.add(problem(whole("expression", src, e), at, path));
        }
    }

    private void template(String src, SourceLocation at, String path, Run out) {
        if (src == null) {
            return;
        }
        out.references(src, at);
        try {
            compiler.template(src);
        } catch (ElException e) {
            out.add(problem(whole("template", src, e), at, path));
        }
    }

    private static SutraProblem problem(String message, SourceLocation at, String path) {
        return path == null ? new SutraProblem("RCH-2101", message, at) : new SutraProblem("RCH-2101", "error", message, at, path, null);
    }
}
