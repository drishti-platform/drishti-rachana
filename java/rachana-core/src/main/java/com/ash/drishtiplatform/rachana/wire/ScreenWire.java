/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.wire;

import com.ash.drishtiplatform.rachana.internal.CoreText;
import com.ash.drishtiplatform.rachana.bind.AsOf;
import com.ash.drishtiplatform.rachana.api.Node;
import com.ash.drishtiplatform.rachana.bind.Entity;
import com.ash.drishtiplatform.rachana.bind.EntityHit;
import com.ash.drishtiplatform.rachana.bind.EntityRef;
import com.ash.drishtiplatform.rachana.bind.Masker;
import com.ash.drishtiplatform.rachana.RachanaException;
import com.ash.drishtiplatform.rachana.RachanaCode;
import com.ash.drishtiplatform.rachana.bind.BindContext;
import com.ash.drishtiplatform.rachana.bind.Binder;
import com.ash.drishtiplatform.rachana.bind.SourceFailures;
import com.ash.drishtiplatform.rachana.bind.TableProvider;
import com.ash.drishtiplatform.rachana.view.ViewModel;
import com.ash.drishtiplatform.rachana.view.ViewModel.PanelView;
import com.ash.drishtiplatform.rachana.SutraWiring;
import com.ash.drishtiplatform.rachana.el.ElCompiler;
import com.ash.drishtiplatform.rachana.el.EvalContext;
import com.ash.drishtiplatform.rachana.el.Values;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.PanelKind;
import com.ash.drishtiplatform.rachana.model.Sutra;
import com.ash.drishtiplatform.rachana.model.Wiring;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * Binds the wired panels of a Sutra Next screen (RACHANA_REFERENCE.md 6 to 8, 15): per-panel sources over any enabled pack's kinds, events
 * evaluated on the server per click, and child panels filled lazily when their parent fires. Everything is read as the viewer: a source
 * of a kind the viewer may not open is never fetched; its documents are masked before a panel sees them; a payload carries what the
 * viewer saw ({@code seen}, masked fields as {@code •••}) and, kept on the server only, what the server follows ({@code raw}): the
 * source of a child or a listening panel is looked up with the raw payload, so the same person may follow a masked id without ever
 * being sent it, while everything drawn (titles, cells, filters) reads the seen payload. Thread-safe and stateless: the fired
 * events come with each call.
 */
public final class ScreenWire {

    /** The most entities of a kind a {@code where} source reads before keeping those its condition holds for. */
    public static final int WHERE_SCAN = 500;

    /**
     * One fired event: the panel, the event, the payload as the viewer saw it and the payload the server follows (never sent out).
     */
    public record Selection(String panel, String event, Node seen, Node raw) {}

    /**
     * One request's screen: the Sutra, its documents raw and as the viewer sees them, the binding context (seen) and the raw
     * evaluation context, the business date, the viewer's masks and kinds, and the events fired so far.
     */
    public record Screen(Sutra sutra, Map<String, SutraWiring.Node> nodes, BindContext ctx, EvalContext rawEval, AsOf asOf,
            Masker viewer, Map<String, Map<String, Selection>> fired, Map<String, Pair> cache) {

        /** Fills what was left out: no masking, nothing fired, an empty cache. */
        public Screen {
            viewer = viewer == null ? Masker.NONE : viewer;
            fired = fired == null ? Map.of() : fired;
            cache = cache == null ? new ConcurrentHashMap<>() : cache;
        }

        /** The viewer's masks. */
        public UnaryOperator<Node> redact() {
            return viewer::mask;
        }

        /** The kinds the viewer may open. */
        public Predicate<String> mayOpen() {
            return viewer::mayOpen;
        }

        Screen withFired(Map<String, Map<String, Selection>> next) {
            return new Screen(sutra, nodes, ctx, rawEval, asOf, viewer, next, cache);
        }

        boolean fired(String panel, String event) {
            Map<String, Selection> m = fired.get(panel);
            return m != null && (event == null ? !m.isEmpty() : m.containsKey(event));
        }
    }

    /**
     * What a source read: as the viewer sees it and as stored (for following a click), or why the viewer may not have it; {@code from}
     * the document's provenance when it read one entity (its panel's own freshness, RACHANA_REFERENCE.md 9), else null; {@code failed}
     * when the source could not be read (it failed or did not answer in time), so the panel says so instead of drawing its empty text.
     */
    public record Pair(Object seen, Object raw, String denied, Entity.Origin from, ViewModel.PanelCompute failed) {
        /** A read with no origin. */
        public Pair(Object seen, Object raw, String denied) {
            this(seen, raw, denied, null, null);
        }

        /** A read with no note of its origin's entity. */
        public Pair(Object seen, Object raw, String denied, Entity.Origin from) {
            this(seen, raw, denied, from, null);
        }

        /** A source that could not be read: nothing to draw, and why (the panel's failed state, never "no data"). */
        static Pair unread(Wiring.Source src, String what, SourceFailures failures) {
            Map.Entry<String, String> first = failures.asMap().entrySet().iterator().next();
            return new Pair(Node.missing(), Node.missing(), null, null, new ViewModel.PanelCompute("failed", "", first.getKey(),
                    "reading " + src.kind() + (what == null ? "" : " " + what) + " failed: " + first.getValue() + " (reload the page to try again)",
                    null, false, null));
        }
    }

    /**
     * The provenance of a panel with its own source (RACHANA_REFERENCE.md 9): the connector that answered (the one the document names, else the
     * kind's first route), when the document was fetched, and that connector's last update, threshold and whether it is past it.
     */
    public static ViewModel.PanelProvenance provenance(TableProvider router, String kind, Entity.Origin from) {
        String named = from == null ? null : from.source();
        TableProvider.Freshness f = soft(() -> router.freshness(kind, named));
        String source = f != null && f.source() != null ? f.source() : named;
        return new ViewModel.PanelProvenance(source, kind, from == null || from.fetchedAt() == null ? null : from.fetchedAt().toString(),
                f == null || f.lastUpdate() == null ? null : f.lastUpdate().toString(), f == null || f.staleAfter() == null ? null : f.staleAfter().toString(),
                f != null && f.stale());
    }

    /**
     * A group of child panels for the console: whose children ({@code parent}), which group, where and when they show, the panels
     * (empty and {@code hidden} when the parent has no selection the group shows on).
     */
    public record ChildrenView(String parent, int group, String place, String show, boolean hidden, List<PanelView> panels) {}

    /**
     * What a click changed: the event as the viewer saw it, every panel that reads it (or waits on one that does), the children of the
     * clicked panel, and the panels whose own selections the click cleared (their children close).
     */
    public record Result(Selection selection, List<PanelView> panels, List<ChildrenView> children, List<String> cleared) {}

    private final TableProvider router;
    private final Binder binder;
    private final ElCompiler el;
    private final Duration budget;
    private final BiFunction<Entity, AsOf, Entity> augment;
    /** The table layer's reads for {@code source: { table }} (the server sets it once; none: every table source says so). */
    private volatile TableRows tables = TableRows.NONE;

    /** A wire that hands a screen its record as read. */
    public ScreenWire(TableProvider router, Binder binder, ElCompiler el, Duration budget) {
        this(router, binder, el, budget, (d, at) -> d);
    }

    /**
     * As above; {@code augment} adds to a panel's sourced entity what a view of it shows (the view pipeline's augmenters, such as the
     * VaR engine's figures on a position): applied to a source naming one entity by id, never to a search or a list of many.
     */
    public ScreenWire(TableProvider router, Binder binder, ElCompiler el, Duration budget, BiFunction<Entity, AsOf, Entity> augment) {
        this.router = router;
        this.binder = binder;
        this.el = el;
        this.budget = budget;
        this.augment = augment == null ? (d, at) -> d : augment;
    }

    /** The table layer's reads for panels whose source is a virtual table (spec/1/SPEC.md V13). */
    public void tables(TableRows rows) {
        this.tables = rows == null ? TableRows.NONE : rows;
    }

    /** Whether a screen panel goes through this class: it is wired, or reads an event or {@code $src}. */
    public static boolean wired(Panel p) {
        return !p.wiring().isNone() || !SutraWiring.reads(p, null).isEmpty();
    }

    // ---- binding --------------------------------------------------------------------------------------------------------------

    /** One panel of the screen (at any depth) as the viewer may see it, given the events fired; with its {@code refresh:} (RACHANA_REFERENCE.md 9). */
    public PanelView bind(Screen s, Panel p) {
        return formed(s, p, refreshed(p, bound(s, p)));
    }

    /** {@code v} with the panel's {@code form:} for this viewer (RACHANA_REFERENCE.md 10): its rows' values and its lookups read as the viewer. */
    public PanelView formed(Screen s, Panel p, PanelView v) {
        if (p.form().isEmpty() || v == null || v.denied() != null) {
            return v;
        }
        return FormViews.attach(p, v, s.redact(), FormViews.rows(p, el, s.ctx().eval()), src -> {
            Pair got = read(s, src, s.rawEval());
            return got.seen() instanceof Node a && a.kind() == Node.Kind.ARRAY ? List.<Node>copyOf(a.elements()) : List.of();
        }, src -> entities(s, src), when -> shown(s, p, when));
    }

    /**
     * A form field's {@code shown} (level 1.10, SPEC 2.18.6): its {@code when} over the bound values, each field's id naming the value of the
     * record field it binds, the screen's names as at the bind; false when it fails or is masked.
     */
    private Boolean shown(Screen s, Panel p, String when) {
        EvalContext eval = s.ctx().eval();
        Map<String, Object> values = new LinkedHashMap<>();
        for (com.ash.drishtiplatform.rachana.model.Form.Field fd : p.form().get().fields()) {
            Node x = eval.root() == null || fd.recordField() == null ? null : eval.root().get(fd.recordField());
            values.put(fd.id(), x == null || x.isMissing() ? null : x.unwrap());
        }
        try {
            Object v = Values.simplify(el.compile(when).eval(eval.withRow(Node.of(values), 0)));
            return !Values.masked(v) && Values.truthy(v);
        } catch (RuntimeException e) {
            com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
            return false;
        }
    }

    /**
     * The records a form's entity field offers (RACHANA_REFERENCE.md 10): each with its id, as the viewer sees it; of a kind the viewer may
     * open only, the ones a {@code where} keeps or a {@code search} finds (else the kind's first), at most the source's limit.
     */
    private List<Map.Entry<String, Node>> entities(Screen s, Wiring.Source src) {
        if (!s.mayOpen().test(src.kind())) {
            return List.of();
        }
        EvalContext lookup = s.rawEval();
        AsOf at = s.asOf();
        List<EntityRef> refs;
        if (src.search() != null) {
            String text = Values.text(soft(() -> Values.simplify(el.compile(src.search()).eval(lookup))));
            refs = text == null || text.isBlank() ? List.of() : router.search(src.kind(), text, src.limit(), budget, at).stream().map(EntityHit::ref).toList();
        } else {
            refs = router.listAcross(src.kind(), WHERE_SCAN, budget, at, new SourceFailures()).stream().map(EntityHit::ref).toList();
        }
        Map<EntityRef, Entity> docs = refs.isEmpty() ? Map.of() : router.fetchAll(new LinkedHashSet<>(refs), budget, at, new SourceFailures());
        var cond = src.where() == null ? null : el.compile(src.where());
        List<Map.Entry<String, Node>> out = new ArrayList<>();
        for (EntityRef r : refs) {
            Entity d = docs.get(r);
            if (d == null || out.size() >= src.limit()) {
                continue;
            }
            Node visible = s.redact().apply(d.data());
            int i = out.size();
            if (cond == null || Values.truthy(soft(() -> cond.eval(lookup.withRow(visible, i))))) {
                out.add(Map.entry(r.id(), visible));
            }
        }
        return out;
    }

    /** {@code v} refreshing as the Sutra's panel {@code p} says, if it does. */
    public static PanelView refreshed(Panel p, PanelView v) {
        return p.refresh().map(r -> v.withRefresh(new com.ash.drishtiplatform.rachana.view.ViewModel.RefreshView(r.every(), r.userCanPause()))).orElse(v);
    }

    private PanelView bound(Screen s, Panel p) {
        SutraWiring.Node n = s.nodes().get(p.id());
        Optional<Wiring.Ref> missing = missing(s, n);
        if (missing.isPresent()) {
            return waiting(s, n, missing.get());
        }
        Ctx c = context(s, n);
        if (c.denied != null) {
            return new PanelView(p.id(), p.kind().id(), p.title(), p.code(), p.key(), area(p), false, null, null, null, true,
                    p.span().orElse(null), p.height().orElse(null), c.denied, wire(p, n, null));
        }
        if (!binder.shown(p, c.seen.eval())) {                 // when: over an event that fired, not true: it waits again
            return waiting(s, n, null);
        }
        return binder.bind(p, c.seen).withWire(wire(p, n, null)).withProvenance(c.fresh).withCompute(c.compute);
    }

    /** Whether a screen panel is drawn at first paint: one whose {@code when} reads an event is (it waits); else its {@code when}. */
    public boolean shown(Screen s, Panel p) {
        return com.ash.drishtiplatform.rachana.bind.ViewBuilder.permitted(p, s.viewer()) && (p.options().get(Panel.WHEN) instanceof String w && !Wiring.refs(w).isEmpty() || binder.shown(p, s.ctx().eval()));
    }

    /** The groups of children of {@code panelId}, bound; a group that shows on a selection the parent has not made is hidden. */
    public List<ChildrenView> children(Screen s, String panelId) {
        return com.ash.drishtiplatform.rachana.el.Declarations.within(s.sutra().declarations(), () -> childrenDeclared(s, panelId));   // level 1.2: the Sutra's let and functions in force
    }

    private List<ChildrenView> childrenDeclared(Screen s, String panelId) {
        SutraWiring.Node n = node(s, panelId);
        List<ChildrenView> out = new ArrayList<>();
        List<Wiring.Children> groups = n.panel().wiring().children();
        boolean selected = s.fired(panelId, null);
        for (int i = 0; i < groups.size(); i++) {
            Wiring.Children g = groups.get(i);
            boolean shown = "always".equals(g.show()) || selected;
            List<PanelView> panels = new ArrayList<>();
            if (shown && missing(s, n).isEmpty()) {
                for (Panel c : g.panels()) {
                    if (binder.shown(c, context(s, s.nodes().get(c.id())).seen.eval())) {
                        panels.add(bind(s, c));
                    }
                }
            }
            out.add(new ChildrenView(panelId, i, g.place(), g.show(), !shown, panels));
        }
        return out;
    }

    /**
     * A click on row {@code row} (its place in the panel's data) of {@code panelId}, firing {@code event}: the payload evaluated as
     * the viewer, the panels that read it rebound, the clicked panel's children filled, the selections it makes stale cleared.
     *
     * @throws RachanaException {@code RCH-5001} for a panel, event or row the screen does not have, {@code RCH-5002} for a panel the
     *     viewer may not read
     */
    public Result event(Screen s, String panelId, String event, int row) {
        return com.ash.drishtiplatform.rachana.el.Declarations.within(s.sutra().declarations(), () -> eventDeclared(s, panelId, event, row));   // level 1.2: the Sutra's let and functions in force
    }

    private Result eventDeclared(Screen s, String panelId, String event, int row) {
        Selection sel = click(s, panelId, event, row);
        Set<String> down = downstream(s, panelId);
        Map<String, Map<String, Selection>> next = new LinkedHashMap<>();
        s.fired().forEach((k, v) -> {
            if (!down.contains(k)) {
                next.put(k, new LinkedHashMap<>(v));
            }
        });
        next.computeIfAbsent(panelId, k -> new LinkedHashMap<>()).put(event, sel);
        Screen after = s.withFired(next);
        List<PanelView> panels = new ArrayList<>();
        for (String id : down) {
            SutraWiring.Node n = s.nodes().get(id);
            if (n.parent() == null || n.parent().id().equals(panelId)) {
                if (n.parent() == null) {
                    panels.add(bind(after, n.panel()));       // the clicked panel's own children come as its children below
                }
            } else if (!down.contains(n.parent().id())) {
                panels.add(bind(after, n.panel()));           // a child elsewhere on the screen that reads this event
            }
        }
        List<String> cleared = down.stream().filter(s.fired()::containsKey).toList();
        return new Result(sel, panels, children(after, panelId), cleared);
    }

    /**
     * What a sent form did (level 1.2, a {@code form} panel): its problems (each check of the form's fields and rules that fails, and a value
     * for no field of it; an error refuses the form and nothing runs) and the effects run, in order, the submitted values filled in where
     * an effect reads them ({@code event}): the state writes go into the next bind request; {@code notify} and {@code host} are the host's.
     */
    public record Submitted(List<com.ash.drishtiplatform.rachana.model.Form.Issue> problems, List<Map<String, Object>> effects) {
        /** Whether the form was refused (an error among the problems): then no effect ran. */
        public boolean refused() {
            return problems.stream().anyMatch(com.ash.drishtiplatform.rachana.model.Form.Issue::error);
        }

        /**
         * The one answer the server gives to the sent form (contract 1.5, SPEC 2.11.13): {@code sent}, {@code refused} or {@code cancelled}
         * ({@code trigger} {@code cancel}), the problems and the effects run; the host adds its own words and the page it opens next
         * ({@link com.ash.drishtiplatform.rachana.view.FormAnswer#withHost}).
         */
        public com.ash.drishtiplatform.rachana.view.FormAnswer answer(String trigger) {
            List<com.ash.drishtiplatform.rachana.view.FormAnswer.FormProblem> out = new ArrayList<>();
            problems.forEach(i -> out.add(new com.ash.drishtiplatform.rachana.view.FormAnswer.FormProblem(i.field(), i.message(), i.error() ? "error" : "warn")));
            return com.ash.drishtiplatform.rachana.view.FormAnswer.of(trigger, out, effects);
        }
    }

    /**
     * A form panel's {@code submit} or {@code cancel} with the values the viewer entered (field id to value, as JSON reads them): a submit
     * is checked first (the form's fields and rules, as {@code Form.check}); a refused one runs nothing; else the trigger's effects (the
     * panel's {@code on:}, bound as the viewer) run with {@code event} the values.
     *
     * @throws RachanaException {@code RCH-5001} for a panel that is not a form or a trigger other than submit and cancel, {@code RCH-5002}
     *     for a panel the viewer may not read
     */
    public Submitted submit(Screen s, String panelId, String trigger, Map<String, Object> values) {
        return com.ash.drishtiplatform.rachana.el.Declarations.within(s.sutra().declarations(), () -> submitDeclared(s, panelId, trigger, values));
    }

    private Submitted submitDeclared(Screen s, String panelId, String trigger, Map<String, Object> values) {
        Panel p = node(s, panelId).panel();
        if (p.kind() != PanelKind.FORM || p.form().isEmpty()) {
            throw new RachanaException(RachanaCode.BAD_REQUEST, "panel " + panelId + " is not a form");
        }
        if (!com.ash.drishtiplatform.rachana.model.Effects.AT_FIRE.contains(trigger)) {
            throw new RachanaException(RachanaCode.BAD_REQUEST, "a form is sent with submit or cancel, not '" + trigger + "'");
        }
        PanelView v = bind(s, p);
        if (v.denied() != null) {
            throw new RachanaException(RachanaCode.FORBIDDEN, "panel " + panelId + ": " + v.denied());
        }
        Map<String, Object> given = values == null ? Map.of() : values;
        com.ash.drishtiplatform.rachana.model.Form f = p.form().get();
        if (f.fields().stream().anyMatch(x -> "hidden".equals(x.type()))                // level 1.4: a hidden value is the server's, never the sender's
                && v.data() instanceof com.ash.drishtiplatform.rachana.view.PanelData.FormPanel bound) {
            Map<String, Object> kept = new LinkedHashMap<>(given);
            f.fields().stream().filter(x -> "hidden".equals(x.type())).forEach(x -> kept.put(x.id(), bound.values().get(x.id())));
            given = kept;
        }
        List<com.ash.drishtiplatform.rachana.model.Form.Issue> problems = new ArrayList<>();
        if ("submit".equals(trigger)) {
            given.keySet().stream().filter(k -> f.field(k).isEmpty())
                    .forEach(k -> problems.add(new com.ash.drishtiplatform.rachana.model.Form.Issue(k, "the form has no field '" + k + "'", "error")));
            Set<String> all = new LinkedHashSet<>();
            f.fields().forEach(x -> all.add(x.id()));
            problems.addAll(f.check(given, all, s.asOf() == null ? java.time.LocalDate.now(java.time.ZoneOffset.UTC)
                    : s.asOf().dateOr(java.time.LocalDate.now(java.time.ZoneOffset.UTC))));
            if (problems.stream().anyMatch(com.ash.drishtiplatform.rachana.model.Form.Issue::error)) {
                return new Submitted(problems, List.of());
            }
        }
        Object list = v.data() instanceof com.ash.drishtiplatform.rachana.view.PanelData.FormPanel fp && fp.on() != null ? fp.on().get(trigger) : null;
        return new Submitted(problems, com.ash.drishtiplatform.rachana.control.Fire.run(list, new LinkedHashMap<>(), given));
    }

    /**
     * A control's {@code change} (level 1.2, I1) with the value the reader picked: the control's {@code on.change} effects, bound over the
     * screen as the viewer, run in order with {@code event} the new value (state writes go into the next bind request with the value
     * itself; {@code notify} and {@code host} are the host's). Empty when the control has no effects.
     *
     * @throws RachanaException {@code RCH-5001} for a control the Sutra does not have
     */
    public List<Map<String, Object>> change(Screen s, String control, Object value) {
        return com.ash.drishtiplatform.rachana.el.Declarations.within(s.sutra().declarations(), () -> {
            if (s.sutra().control(control).isEmpty()) {
                throw new RachanaException(RachanaCode.BAD_REQUEST, "the screen has no control '" + control + "'");
            }
            Map<String, Object> on = binder.controlOn(s.sutra(), control, s.ctx().eval());
            return com.ash.drishtiplatform.rachana.control.Fire.runEvent(on == null ? null : on.get("change"), new LinkedHashMap<>(), value);
        });
    }

    /** The selection a click makes, evaluated as the viewer (seen) and as stored (raw, for following it). */
    Selection click(Screen s, String panelId, String event, int row) {
        SutraWiring.Node n = node(s, panelId);
        Panel p = n.panel();
        Wiring.Emit emit = p.wiring().emit(event).orElseThrow(() -> new RachanaException(RachanaCode.BAD_REQUEST,
                "panel " + panelId + " emits no event '" + event + "'"));
        if (missing(s, n).isPresent()) {
            throw new RachanaException(RachanaCode.BAD_REQUEST, "panel " + panelId + " is waiting for an event and has no rows to click");
        }
        Ctx c = context(s, n);
        if (c.denied != null) {
            throw new RachanaException(RachanaCode.FORBIDDEN, "panel " + panelId + ": " + c.denied);
        }
        if (com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK.equals(emit.on()) && p.kind() != null
                && com.ash.drishtiplatform.rachana.model.Wiring.ONE_MARK.contains(p.kind().id())) {   // level 1.2: a figure or a record is one mark, no row
            if (row != 0) {
                throw new RachanaException(RachanaCode.BAD_REQUEST, "panel " + panelId + " shows no row " + row);
            }
            Map<String, Object> seen = new LinkedHashMap<>();
            Map<String, Object> raw = new LinkedHashMap<>();
            emit.payload().forEach((field, f) -> {
                Object sv = soft(() -> Values.simplify(el.compile(f.bind()).eval(c.seen.eval())));
                Object rv = soft(() -> Values.simplify(el.compile(f.bind()).eval(c.raw)));
                seen.put(field, sv instanceof Node d && d.isMissing() ? null : sv);
                raw.put(field, rv instanceof Node d && d.isMissing() ? null : rv);
            });
            return new Selection(panelId, event, Node.of(seen), Node.of(raw));
        }
        if (com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK.equals(emit.on()) && p.kind() != null
                && (p.kind() == com.ash.drishtiplatform.rachana.model.PanelKind.PIVOT || p.kind() == com.ash.drishtiplatform.rachana.model.PanelKind.SURFACE)) {
            Node mark = cellMark(binder.bind(p, c.seen).data(), row);     // level 1.2: a cell or a point is the mark, rebound as the viewer sees it
            if (mark == null) {
                throw new RachanaException(RachanaCode.BAD_REQUEST, "panel " + panelId + " shows no mark " + row);
            }
            Map<String, Object> seen = new LinkedHashMap<>();
            emit.payload().forEach((field, f) -> {
                Object sv = soft(() -> Values.simplify(el.compile(f.bind()).eval(c.seen.eval().withRow(mark, row))));
                seen.put(field, sv instanceof Node d && d.isMissing() ? null : sv);
            });
            return new Selection(panelId, event, Node.of(seen), Node.of(new LinkedHashMap<>(seen)));   // followed as seen: a figure, never a stored row
        }
        String rowsExpr = p.option("rows").orElseThrow(() -> new RachanaException(RachanaCode.BAD_REQUEST, "panel " + panelId + " has no rows"));
        Node seenAll = node(el.compile(rowsExpr).eval(c.seen.eval()));
        Node rawAll = node(el.compile(rowsExpr).eval(c.raw));
        int[] kept = binder.originals(p, seenAll, c.seen.eval());
        boolean shown = row >= 0 && row < seenAll.size() && (kept == null || java.util.Arrays.stream(kept).anyMatch(k -> k == row));
        if (!shown) {
            throw new RachanaException(RachanaCode.BAD_REQUEST, "panel " + panelId + " shows no row " + row);
        }
        Node seenRow = seenAll.get(row);
        Node rawRow = rawAll.size() == seenAll.size() ? rawAll.get(row) : null;   // a list shaped by a masked field: follow only what was seen
        Map<String, Object> seen = new LinkedHashMap<>();
        Map<String, Object> raw = new LinkedHashMap<>();
        emit.payload().forEach((field, f) -> {
            Object sv = soft(() -> Values.simplify(el.compile(f.bind()).eval(c.seen.eval().withRow(seenRow, row))));
            Object rv = rawRow == null ? sv : soft(() -> Values.simplify(el.compile(f.bind()).eval(c.raw.withRow(rawRow, row))));
            seen.put(field, sv instanceof Node d && d.isMissing() ? null : sv);
            raw.put(field, rv instanceof Node d && d.isMissing() ? null : rv);
        });
        return new Selection(panelId, event, Node.of(seen), Node.of(raw));
    }

    /** The mark at place {@code at} of a pivot's cells or a surface's points (row by row), as its {@code @}; null when there is none there. */
    static Node cellMark(com.ash.drishtiplatform.rachana.view.PanelData data, int at) {
        if (data instanceof com.ash.drishtiplatform.rachana.view.PanelData.Pivot pv && pv.columns() != null && !pv.columns().isEmpty() && at >= 0) {
            int r = at / pv.columns().size(), k = at % pv.columns().size();
            if (pv.rows() == null || r >= pv.rows().size()) {
                return null;
            }
            com.ash.drishtiplatform.rachana.view.PanelData.PivotRow row = pv.rows().get(r);
            Double v = row.values() != null && k < row.values().size() ? row.values().get(k) : null;
            return v == null ? null : com.ash.drishtiplatform.rachana.bind.Binder.pivotMark(row.label(), row.path(), pv.columns().get(k), v);
        }
        if (data instanceof com.ash.drishtiplatform.rachana.view.PanelData.Surface sf && sf.x() != null && !sf.x().isEmpty() && at >= 0) {
            int j = at / sf.x().size(), i = at % sf.x().size();
            if (sf.z() == null || j >= sf.z().size() || sf.z().get(j).get(i) == null) {
                return null;
            }
            return com.ash.drishtiplatform.rachana.bind.Binder.surfaceMark(sf.x().get(i), sf.y().get(j), sf.z().get(j).get(i));
        }
        return null;
    }

    // ---- contexts and sources -------------------------------------------------------------------------------------------------

    /** A panel's binding context as the viewer sees it, the raw context the server follows clicks with, and why it is refused. */
    private record Ctx(BindContext seen, EvalContext raw, String denied, ViewModel.PanelProvenance fresh, ViewModel.PanelCompute compute) {
        Ctx(BindContext seen, EvalContext raw, String denied) {
            this(seen, raw, denied, null, null);
        }
    }

    /** The field a computed kind's document says its state in (DATA_ARCHITECTURE.md › Reactive connectors, section 12.4). */
    public static final String COMPUTE_FIELD = "COMPUTE";

    /** The state of a computed source's document, or null for a document that is read, not computed. */
    @SuppressWarnings("unchecked")
    public static ViewModel.PanelCompute computeOf(Object doc) {
        if (!(doc instanceof Node d) || !(d.get(COMPUTE_FIELD) instanceof Node c && c.kind() == Node.Kind.OBJECT)) {
            return null;
        }
        Object progress = c.get("progress").unwrap();
        Object stamp = d.get("STAMP").unwrap();
        String message = c.get("message").isNull() ? null : c.get("message").asText();
        return new ViewModel.PanelCompute(c.get("state").asText(), c.get("requestId").asText(), c.get("connector").asText(), message,
                progress instanceof Map<?, ?> p ? (Map<String, Object>) p : null, c.get("hasResult").asBoolean(),
                stamp instanceof Map<?, ?> st ? (Map<String, Object>) st : null);
    }

    private Ctx context(Screen s, SutraWiring.Node n) {
        EvalContext.Scope seenScope = scope(s, n, false);
        EvalContext.Scope rawScope = scope(s, n, true);
        EvalContext seenEval = s.ctx().eval().withScope(seenScope);
        EvalContext rawEval = s.rawEval().withScope(rawScope);
        Wiring.Source src = n.panel().wiring().source() != null ? n.panel().wiring().source() : n.group() == null ? null : n.group().source();
        if (src == null) {
            return new Ctx(s.ctx().withEval(seenEval), rawEval, null);
        }
        Pair got = followsMasked(src, seenEval) ? new Pair(null, null, HIDDEN) : read(s, src, rawEval);
        if (got.denied() != null) {
            return new Ctx(s.ctx().withEval(seenEval), rawEval, got.denied());
        }
        return new Ctx(s.ctx().withEval(seenEval.withScope(seenScope.withSrc(got.seen()))), rawEval.withScope(rawScope.withSrc(got.raw())), null,
                src.isTable() ? null : provenance(router, src.kind(), got.from()), got.failed() != null ? got.failed() : computeOf(got.raw()));   // the panel's own freshness (RACHANA_REFERENCE.md 9) and computed state
    }

    /** What a panel says when its source follows a value masked for the reader (RACHANA_REFERENCE.md 15: a followed masked id shows nothing). */
    public static final String HIDDEN = "hidden for you";
    /** An event read in a source's expression: {@code @<panel>.<event>.<field>} or {@code @parent.<event>.<field>}. */
    private static final java.util.regex.Pattern EVENT_READ = java.util.regex.Pattern.compile("@[A-Za-z][A-Za-z0-9_-]*\\.[A-Za-z][A-Za-z0-9_-]*\\.[A-Za-z_][A-Za-z0-9_]*");

    /**
     * Whether a source reads an event value the reader was shown masked (the decided behaviour, RACHANA_REFERENCE.md 15): such a panel shows
     * nothing and says "hidden for you", whether it would look the value up by id, by a condition or by a search.
     */
    private boolean followsMasked(Wiring.Source src, EvalContext seen) {
        for (String expr : src.expressions()) {
            var m = EVENT_READ.matcher(expr);
            while (m.find()) {
                String read = m.group();
                if (Values.masked(soft(() -> Values.simplify(el.compile(read).eval(seen))))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The events a panel reads: every panel's ({@code @<id>}) and, for a child, its parent's ({@code @parent}). */
    private static EvalContext.Scope scope(Screen s, SutraWiring.Node n, boolean raw) {
        Map<String, Node> events = new LinkedHashMap<>();
        s.fired().forEach((panel, byEvent) -> events.put(panel, payloads(byEvent, raw)));
        Node parent = n.parent() == null ? null : events.get(n.parent().id());
        return new EvalContext.Scope(events, parent, null);
    }

    private static Node payloads(Map<String, Selection> byEvent, boolean raw) {
        Map<String, Node> out = new LinkedHashMap<>();
        byEvent.forEach((e, sel) -> out.put(e, raw ? sel.raw() : sel.seen()));
        return Node.of(out);
    }

    /**
     * What a source names, looked up with the raw events (the same person follows a masked id) and read as the viewer: one entity by
     * id, or the entities of a kind a condition keeps (each read as the viewer sees it, so a hidden field never selects one), or a search.
     */
    private Pair read(Screen s, Wiring.Source src, EvalContext lookup) {
        if (src.isTable()) {
            return readTable(s, src, lookup);
        }
        if (!s.mayOpen().test(src.kind())) {
            return new Pair(null, null, "no access to " + src.kind());
        }
        AsOf asOf = s.asOf();
        if (src.asOf() != null) {
            String d = Values.text(soft(() -> el.compile(src.asOf()).eval(lookup)));
            try {
                asOf = d == null || d.isBlank() ? asOf : AsOf.of(java.time.LocalDate.parse(d.substring(0, Math.min(10, d.length()))));
            } catch (java.time.format.DateTimeParseException e) {
                return new Pair(Node.missing(), Node.missing(), null);
            }
        }
        AsOf at = asOf;
        if (src.id() != null) {
            Object v = soft(() -> Values.simplify(el.compile(src.id()).eval(lookup)));
            if (Values.masked(v)) {
                return new Pair(null, null, "not available to your role");      // the id itself is hidden from this person at its source
            }
            String id = v == null ? "" : Values.text(v);
            if (id == null || id.isBlank()) {
                return new Pair(Node.missing(), Node.missing(), null);
            }
            if (!src.params().isEmpty()) {                          // a computed kind: the question and its parameters in one id
                Map<String, Object> params = new java.util.TreeMap<>();
                for (Map.Entry<String, String> e : src.params().entrySet()) {
                    Object pv = soft(() -> Values.simplify(el.compile(e.getValue()).eval(lookup)));
                    if (Values.masked(pv)) {
                        return new Pair(null, null, "not available to your role");
                    }
                    String t = pv == null ? null : Values.text(pv);
                    if (t != null && !t.isBlank()) {
                        params.put(e.getKey(), pv instanceof Number ? pv : t);
                    }
                }
                id = router.computedId(id, params);
            }
            String asked = id;
            return s.cache().computeIfAbsent(src.kind() + "|" + asked + "|" + at, k -> {
                EntityRef ref = EntityRef.of(src.kind(), asked);
                SourceFailures failures = new SourceFailures();
                Entity fetched = router.fetchAll(Set.of(ref), budget, at, failures).get(ref);
                if (fetched == null && !failures.isEmpty()) {
                    return Pair.unread(src, asked, failures);           // failed or timed out: not the same as "no such entity"
                }
                Entity d = fetched == null ? null : augment.apply(fetched, at);
                return d == null ? new Pair(Node.missing(), Node.missing(), null) : new Pair(s.redact().apply(d.data()), d.data(), null, d.origin());
            });
        }
        List<EntityRef> refs;
        SourceFailures failures = new SourceFailures();
        if (src.search() != null) {
            String text = Values.text(soft(() -> Values.simplify(el.compile(src.search()).eval(lookup))));
            if (text == null || text.isBlank() || Values.masked(text)) {
                return new Pair(Node.list(List.of()), Node.list(List.of()), null);
            }
            refs = router.list(src.kind(), text, src.limit(), budget, at, failures).stream().map(EntityHit::ref).toList();
        } else {
            refs = router.listAcross(src.kind(), WHERE_SCAN, budget, at, failures).stream().map(EntityHit::ref).toList();
        }
        String key = src.kind() + "|" + (src.where() != null ? "w:" + src.where() : "s:" + src.search()) + "|" + at + "|" + lookup.scope().events();
        return s.cache().computeIfAbsent(key, k -> {
            Map<EntityRef, Entity> docs = refs.isEmpty() ? Map.of() : router.fetchAll(new LinkedHashSet<>(refs), budget, at, failures);
            if (docs.isEmpty() && !failures.isEmpty()) {
                return Pair.unread(src, null, failures);             // nothing read because a source failed: not an empty list
            }
            List<Node> seen = new ArrayList<>();
            List<Node> raw = new ArrayList<>();
            var cond = src.where() == null ? null : el.compile(src.where());
            for (EntityRef r : refs) {
                Entity d = docs.get(r);
                if (d == null || seen.size() >= src.limit()) {
                    continue;
                }
                Node visible = s.redact().apply(d.data());
                if (cond != null) {
                    int i = seen.size();
                    if (!Values.truthy(soft(() -> cond.eval(lookup.withRow(visible, i))))) {
                        continue;
                    }
                }
                seen.add(visible);
                raw.add(d.data());
            }
            return new Pair(Node.list(seen), Node.list(raw), null);
        });
    }

    /**
     * A virtual table's rows (spec/1/SPEC.md V13) read for the screen's viewer on the screen's (or the source's {@code as-of}) business
     * date: the table layer applies the source's masks and rules, then the table's; {@code where} keeps rows ({@code @} each row, evaluated
     * with the screen's events), at most {@code limit}. What the viewer sees is also what a click follows: a table row carries no raw values.
     */
    private Pair readTable(Screen s, Wiring.Source src, EvalContext lookup) {
        java.time.LocalDate day = s.asOf().businessDate();
        if (src.asOf() != null) {
            String d = Values.text(soft(() -> el.compile(src.asOf()).eval(lookup)));
            try {
                day = d == null || d.isBlank() ? day : java.time.LocalDate.parse(d.substring(0, Math.min(10, d.length())));
            } catch (java.time.format.DateTimeParseException e) {
                return new Pair(Node.list(List.of()), Node.list(List.of()), null);
            }
        }
        java.time.LocalDate at = day;
        String key = "table|" + src.table() + "|" + src.where() + "|" + src.limit() + "|" + at + "|" + lookup.scope().events();
        return s.cache().computeIfAbsent(key, k -> {
            List<Node> rows;
            try {
                rows = tables.rows(s.viewer(), src.table(), at);
            } catch (TableRows.Refused e) {
                return new Pair(null, null, e.getMessage());
            }
            var cond = src.where() == null ? null : el.compile(src.where());
            List<Node> kept = new ArrayList<>();
            for (Node row : rows) {
                if (kept.size() >= src.limit()) {
                    break;
                }
                if (cond != null) {
                    int i = kept.size();
                    if (!Values.truthy(soft(() -> cond.eval(lookup.withRow(row, i))))) {
                        continue;
                    }
                }
                kept.add(row);
            }
            Node arr = Node.list(kept);
            return new Pair(arr, arr, null);
        });
    }

    // ---- waiting, the graph -----------------------------------------------------------------------------------------------------

    /** The first event a panel reads that has not fired (its parent's, for a child of a parent not selected), if any. */
    private static Optional<Wiring.Ref> missing(Screen s, SutraWiring.Node n) {
        if (n == null) {
            return Optional.empty();
        }
        for (String t : SutraWiring.texts(n.panel(), n.group())) {
            for (Wiring.Ref r : Wiring.refs(t)) {
                String panel = "parent".equals(r.panel()) ? n.parent() == null ? null : n.parent().id() : r.panel();
                if (panel != null && !s.fired(panel, r.event())) {
                    return Optional.of(r);
                }
            }
        }
        return Optional.empty();
    }

    private PanelView waiting(Screen s, SutraWiring.Node n, Wiring.Ref on) {
        Panel p = n.panel();
        String text = p.wiring().waits() != null ? p.wiring().waits() : n.group() != null && n.group().waits() != null ? n.group().waits() : null;
        if (text == null && on == null) {
            text = "Nothing to show for this selection";
        } else if (text == null) {
            SutraWiring.Node from = "parent".equals(on.panel()) ? s.nodes().get(n.parent().id()) : s.nodes().get(on.panel());
            Panel f = from == null ? null : from.panel();
            String what = f != null && f.kind() == PanelKind.HBAR ? "a bar" : "a row";
            text = "Pick " + what + " in " + (f == null ? on.panel() : f.title() != null && !f.title().contains("${") ? f.title() : f.id()) + " to fill this panel";
        }
        String title = p.title() == null ? null : p.title().contains("${") ? p.title().replaceAll("\\$\\{[^}]*}", "").replaceAll("\\s+", " ").trim() : p.title();
        return new PanelView(p.id(), p.kind().id(), title, p.code(), p.key(), area(p), false, null, null, null, true,
                p.span().orElse(null), p.height().orElse(null), null, wire(p, n, text));
    }

    /** Every panel that waits, directly or through others, on {@code panelId}'s events or is its descendant. */
    public static Set<String> downstream(Screen s, String panelId) {
        Map<String, Set<String>> dependents = new LinkedHashMap<>();
        s.nodes().forEach((id, n) -> {
            for (String r : SutraWiring.reads(n.panel(), n.group())) {
                String on = "parent".equals(r) ? n.parent() == null ? null : n.parent().id() : r;
                if (on != null) {
                    dependents.computeIfAbsent(on, k -> new LinkedHashSet<>()).add(id);
                }
            }
            if (n.parent() != null) {
                dependents.computeIfAbsent(n.parent().id(), k -> new LinkedHashSet<>()).add(id);
            }
        });
        Set<String> out = new LinkedHashSet<>();
        ArrayDeque<String> todo = new ArrayDeque<>(List.of(panelId));
        while (!todo.isEmpty()) {
            for (String d : dependents.getOrDefault(todo.pop(), Set.of())) {
                if (!d.equals(panelId) && out.add(d)) {
                    todo.add(d);
                }
            }
        }
        return out;
    }

    private static SutraWiring.Node node(Screen s, String panelId) {
        SutraWiring.Node n = s.nodes().get(panelId);
        if (n == null || s.sutra().panels().stream().anyMatch(p -> p.id().equals(panelId) && !com.ash.drishtiplatform.rachana.bind.ViewBuilder.permitted(p, s.viewer()))) {   // requires: no trace of it
            throw new RachanaException(RachanaCode.BAD_REQUEST, "this screen has no panel '" + panelId + "'");
        }
        return n;
    }

    private static Map<String, String> pair(String k1, String v1, String k2, String v2) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put(k1, v1);
        m.put(k2, v2);
        return java.util.Collections.unmodifiableMap(m);
    }

    /** The wiring the console needs, {@code waits} only while the panel waits. */
    static ViewModel.Wire wire(Panel p, SutraWiring.Node n, String waits) {
        Wiring w = p.wiring();
        // declaration order, never Map.of's (its order changes from run to run): the ViewModel's bytes are the same on every run
        List<Map<String, String>> emits = w.emits().stream().map(e -> pair("name", e.name(), "on", e.on())).toList();
        List<Map<String, String>> kids = w.children().stream().map(g -> pair("place", g.place(), "show", g.show())).toList();
        Wiring.Source src = w.source() != null ? w.source() : n != null && n.group() != null ? n.group().source() : null;
        Map<String, String> source = null;
        if (src != null) {
            source = new LinkedHashMap<>();
            if (src.kind() != null) {
                source.put("kind", src.kind());
            }
            if (src.isTable()) {
                source.put("table", src.table());
            }
            if (src.pack() != null) {
                source.put("pack", src.pack());
            }
        }
        return new ViewModel.Wire(emits, waits, kids, source, n == null || n.parent() == null ? null : n.parent().id());
    }

    private static String area(Panel p) {
        return CoreText.lower(p.area().name());
    }

    private static Node node(Object v) {
        return v instanceof Node n ? n : Node.missing();
    }

    private static <T> T soft(java.util.function.Supplier<T> f) {
        try {
            return f.get();
        } catch (RuntimeException | StackOverflowError e) {
            com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
            return null;
        }
    }
}
