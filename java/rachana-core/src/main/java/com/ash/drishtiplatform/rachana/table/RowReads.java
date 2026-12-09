/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.table;

import com.ash.drishtiplatform.rachana.el.ElCompiler;
import com.ash.drishtiplatform.rachana.el.ElException;
import com.ash.drishtiplatform.rachana.el.Expr;
import com.ash.drishtiplatform.rachana.model.Column;
import com.ash.drishtiplatform.rachana.model.Effects;
import com.ash.drishtiplatform.rachana.model.Panel;
import java.util.List;
import java.util.Map;

/**
 * The columns a table or ladder panel reads for a row anywhere but a cell's bind: a column's header, tone and second line (templates,
 * language level 1.4), the row condition options ({@code highlight}, {@code children}, {@code crumb}, {@code root}), the words of the
 * panel's options and each row action's {@code when}, words, icon and effects. The data plan asks the host for them too: a column read
 * only here is still a column the cells need. {@link #unknown} is set when a site reads the row in a way a column list cannot name
 * (then every column is read).
 */
final class RowReads {

    private static final List<String> EXPRESSION_OPTIONS = List.of("highlight", "children", "crumb", "root");

    private final ElCompiler el;
    private final List<String> columns;
    private boolean unknown;

    RowReads(ElCompiler el, List<String> columns) {
        this.el = el;
        this.columns = columns;
    }

    /** Adds what {@code p} reads outside its columns' binds; false when some site cannot be named (every column is then read). */
    boolean add(Panel p) {
        for (Column c : p.columns()) {
            template(c.label());
            template(c.tone());
            template(c.sub());
            if (c.route() != null) {                                      // a cell's route link reads the row in its arguments and its anchor
                if (c.route().get("args") instanceof Map<?, ?> args) {
                    args.values().forEach(v -> expr(String.valueOf(v)));
                }
                template(c.route().get("anchor"));
            }
        }
        for (String k : EXPRESSION_OPTIONS) {
            p.option(k).ifPresent(this::expr);
        }
        for (Map.Entry<String, Object> o : p.options().entrySet()) {
            if (o.getValue() instanceof String s && !EXPRESSION_OPTIONS.contains(o.getKey()) && s.contains("${")) {
                template(s);
            }
        }
        for (Map<String, Object> a : Effects.rowActions(p)) {
            template(a.get("label"));
            template(a.get("confirm"));
            template(a.get("icon"));
            template(a.get("tone"));
            template(a.get("requires"));
            if (a.get("when") instanceof String w) {
                expr(w);
            }
            for (Map<String, Object> e : Effects.effectsOf(a)) {
                effect(e);
            }
        }
        return !unknown;
    }

    private void effect(Map<String, Object> e) {
        for (String k : List.of("to", "when")) {
            if (e.get(k) instanceof String x && !("to".equals(k) && Effects.eventPath(x) != null)) {
                expr(x);
            }
        }
        if (e.get("with") instanceof Map<?, ?> w) {
            w.values().stream().filter(x -> Effects.eventPath(x) == null).forEach(x -> expr(String.valueOf(x)));
        }
        template(e.get("text"));
    }

    private void template(Object src) {
        if (!(src instanceof String s) || !s.contains("${")) {
            return;
        }
        try {
            el.template(s).expressions().forEach(this::read);
        } catch (ElException ex) {
            unknown = true;
        }
    }

    private void expr(String src) {
        try {
            read(el.compile(src));
        } catch (ElException ex) {
            unknown = true;
        }
    }

    private void read(Expr x) {
        walk(x, false);
    }

    /** Forms that evaluate every argument over the row; the others (group, sort, map, reduce) bind {@code @} to an element after the first. */
    private static final java.util.Set<String> PLAIN_FORMS = com.ash.drishtiplatform.rachana.model.Ordered.set("is_error", "choose", "switch", "iferror");
    private static final java.util.Set<String> ELEMENT_FORMS = com.ash.drishtiplatform.rachana.model.Ordered.set("group", "sort", "map", "reduce");

    /**
     * Walks {@code x}: a field of the row ({@code @.a}, or a bare {@code a} inside a row) is a column read; in an {@code element} scope
     * ({@code @} bound to an element of a list) the row is not read, but {@code ^} could reach it. Anything else this does not know is
     * {@link #unknown}.
     */
    private void walk(Expr x, boolean element) {
        switch (x) {
            case Expr.Lit l -> { }
            case Expr.Root r -> { }
            case Expr.Ctl c -> { }
            case Expr.State c -> { }
            case Expr.Arg c -> { }
            case Expr.Brand c -> { }
            case Expr.Absent a -> { }
            case Expr.Index i -> { }
            case Expr.Local l -> { }
            case Expr.FnRef f -> { }
            case Expr.Event e -> { }
            case Expr.Field f -> {
                if (f.target() instanceof Expr.Row || f.target() instanceof Expr.RowOrRoot) {
                    if (!element && !columns.contains(f.name())) {
                        columns.add(f.name());
                    }
                } else {
                    walk(f.target(), element);
                }
            }
            case Expr.At a -> { walk(a.target(), element); walk(a.index(), element); }
            case Expr.Slice s -> { walk(s.target(), element); walk(s.start(), element); walk(s.stop(), element); walk(s.step(), element); }
            case Expr.Each e -> walk(e.target(), element);
            case Expr.Pluck p -> walk(p.list(), element);
            case Expr.Filter f -> { walk(f.target(), element); walk(f.predicate(), true); }
            case Expr.Not n -> walk(n.e(), element);
            case Expr.Neg n -> walk(n.e(), element);
            case Expr.Minus n -> walk(n.e(), element);
            case Expr.And a -> { walk(a.l(), element); walk(a.r(), element); }
            case Expr.Or o -> { walk(o.l(), element); walk(o.r(), element); }
            case Expr.Binary b -> { walk(b.l(), element); walk(b.r(), element); }
            case Expr.Op b -> { walk(b.l(), element); walk(b.r(), element); }
            case Expr.Power b -> { walk(b.l(), element); walk(b.r(), element); }
            case Expr.Coalesce c -> { walk(c.l(), element); walk(c.r(), element); }
            case Expr.Ternary t -> { walk(t.cond(), element); walk(t.then(), element); walk(t.otherwise(), element); }
            case Expr.In i -> { walk(i.value(), element); walk(i.list(), element); }
            case Expr.ListLit l -> l.items().forEach(e -> walk(e, element));
            case Expr.Spread s -> walk(s.e(), element);
            case Expr.Pair p -> walk(p.value(), element);
            case Expr.RecordLit r -> r.entries().forEach(e -> walk(e, element));
            case Expr.Call c -> { c.args().forEach(e -> walk(e, element)); c.named().values().forEach(e -> walk(e, element)); }
            case Expr.Let l -> { l.values().forEach(e -> walk(e, element)); walk(l.body(), element); }
            case Expr.Lambda l -> { if (element) { unknown = true; } else { walk(l.body(), false); } }   // @ inside a lambda keeps its outer meaning
            case Expr.LocalCall c -> c.args().forEach(e -> walk(e, element));
            case Expr.UserCall c -> c.args().forEach(e -> walk(e, element));    // the body has a scope of its own
            case Expr.SutraLet l -> { }                              // read over the document, never a row
            case Expr.Form f -> {
                if (PLAIN_FORMS.contains(f.name())) {
                    f.args().forEach(e -> walk(e, element));
                } else if (ELEMENT_FORMS.contains(f.name())) {
                    for (int i = 0; i < f.args().size(); i++) {
                        walk(f.args().get(i), element || i > 0 && !(f.args().get(i) instanceof Expr.Lambda));
                    }
                } else {
                    unknown = true;
                }
            }
            default -> unknown = true;                               // a bare @, ^, $src: the whole row, or what no column list names
        }
    }
}
