/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

import com.ash.drishtiplatform.rachana.SutraWiring;
import com.ash.drishtiplatform.rachana.api.Node;
import com.ash.drishtiplatform.rachana.control.BusinessDays;
import com.ash.drishtiplatform.rachana.control.ControlResolver;
import com.ash.drishtiplatform.rachana.control.ControlValues;
import com.ash.drishtiplatform.rachana.control.ScreenState;
import com.ash.drishtiplatform.rachana.control.StateValues;
import com.ash.drishtiplatform.rachana.el.ElCompiler;
import com.ash.drishtiplatform.rachana.el.EvalContext;
import com.ash.drishtiplatform.rachana.el.Link;
import com.ash.drishtiplatform.rachana.el.Values;
import com.ash.drishtiplatform.rachana.format.Formats;
import com.ash.drishtiplatform.rachana.internal.CoreText;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.StripItem;
import com.ash.drishtiplatform.rachana.model.Sutra;
import com.ash.drishtiplatform.rachana.view.MaskCount;
import com.ash.drishtiplatform.rachana.view.PhoneView;
import com.ash.drishtiplatform.rachana.view.ScreenGrid;
import com.ash.drishtiplatform.rachana.view.ViewModel;
import com.ash.drishtiplatform.rachana.view.ViewModel.Cell;
import com.ash.drishtiplatform.rachana.view.ViewModel.KeyView;
import com.ash.drishtiplatform.rachana.view.ViewModel.PanelView;
import com.ash.drishtiplatform.rachana.wire.ScreenWire;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Core's view pipeline (split step A14): one Sutra over one entity's data into a {@link ViewModel}, in the steps a host's pipeline
 * takes: the controls resolved, the evaluation context with the controls and the date, the entities the panels name with
 * {@code source} fetched through the {@link TableProvider} (a kind the viewer may not open never is), the map panels' lookups, each
 * panel shown by its {@code when} bound (wired panels through {@link ScreenWire}), the strip, the title, the keys, the controls and
 * selects, the screen grid and the phone. What only a host knows is left out: the reference, mnemonic, provenance and timings are
 * null (a host's pipeline sets them), linked entities other than panel sources are a host's (its profile's {@code links}). Stateless
 * and thread-safe; panels are bound in order on the calling thread.
 */
public final class ViewBuilder {

    /**
     * One view to build: the entity, its Sutra and layout, the point in time, the viewer, the control values, the host's object, and
     * the state values the host kept for this reader (level 1.2, SUTRA_EXPANSION S1; decision S1-OPEN a).
     */
    public record Request(Entity doc, Sutra sutra, Layout layout, AsOf asOf, Masker viewer, ControlValues values, Object host, StateValues state,
            Reading reading, String painter, com.ash.drishtiplatform.rachana.control.ArgValues args, String chrome, String overlay, String brand, Linked linked,
            Map<String, Map<String, Object>> flows, Map<String, Object> event) {

        /** A request that hears no event of an application (level 1.10). */
        public Request(Entity doc, Sutra sutra, Layout layout, AsOf asOf, Masker viewer, ControlValues values, Object host, StateValues state,
                Reading reading, String painter, com.ash.drishtiplatform.rachana.control.ArgValues args, String chrome, String overlay, String brand, Linked linked,
                Map<String, Map<String, Object>> flows) {
            this(doc, sutra, layout, asOf, viewer, values, host, state, reading, painter, args, chrome, overlay, brand, linked, flows, null);
        }

        /** A request that gives no flow its draft (level 1.10, SPEC 2.18.5: each flow at draft, its first shown step, no values). */
        public Request(Entity doc, Sutra sutra, Layout layout, AsOf asOf, Masker viewer, ControlValues values, Object host, StateValues state,
                Reading reading, String painter, com.ash.drishtiplatform.rachana.control.ArgValues args, String chrome, String overlay, String brand, Linked linked) {
            this(doc, sutra, layout, asOf, viewer, values, host, state, reading, painter, args, chrome, overlay, brand, linked, null);
        }

        /**
         * The same request with what the host gives each flow panel (level 1.10, SPEC 2.18.5), by panel id: {@code {status?, step?, values?}},
         * the draft and the status its server keeps.
         */
        public Request withFlows(Map<String, Map<String, Object>> next) {
            return new Request(doc, sutra, layout, asOf, viewer, values, host, state, reading, painter, args, chrome, overlay, brand, linked, next, event);
        }

        /**
         * The same request hearing an event of the application (level 1.10, SPEC 2.18.4): {@code {name, payload}}; the page's {@code on} list
         * for it is evaluated with {@code event.<field>} reading the payload. Null: none (the lists are evaluated with an empty event).
         */
        public Request withEvent(Map<String, Object> next) {
            return new Request(doc, sutra, layout, asOf, viewer, values, host, state, reading, painter, args, chrome, overlay, brand, linked, flows, next);
        }

        /** A request with no entities the host fetched (Core fetches the panels' sources itself). */
        public Request(Entity doc, Sutra sutra, Layout layout, AsOf asOf, Masker viewer, ControlValues values, Object host, StateValues state,
                Reading reading, String painter, com.ash.drishtiplatform.rachana.control.ArgValues args, String chrome, String overlay, String brand) {
            this(doc, sutra, layout, asOf, viewer, values, host, state, reading, painter, args, chrome, overlay, brand, null);
        }

        /**
         * The entities a host already resolved for this view (i9d host seam 2): its linked entities as stored (Core masks them for the
         * viewer as it masks its own), the ones still on their way ({@code pending}: the binder says so) and the ones the viewer may not
         * open ({@code refused}: never fetched, the panel says "no access"). Core fetches no source the host resolved and merges the rest
         * of the panels' sources with these; the host's come first.
         *
         * @param entities the fetched entities by reference, in the host's order
         * @param pending the references not answered within the host's budget
         * @param refused the references the viewer may not open
         */
        public record Linked(Map<EntityRef, Entity> entities, Set<EntityRef> pending, Set<EntityRef> refused) {

            /** The linked records of a view: those read, those still to be fetched and those refused; null means none. */
            public Linked {
                entities = entities == null ? Map.of() : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(entities));
                pending = pending == null ? Set.of() : java.util.Collections.unmodifiableSet(new LinkedHashSet<>(pending));
                refused = refused == null ? Set.of() : java.util.Collections.unmodifiableSet(new LinkedHashSet<>(refused));
            }

            /** Whether the host resolved {@code ref} (fetched, pending or refused). */
            public boolean holds(EntityRef ref) {
                return entities.containsKey(ref) || pending.contains(ref) || refused.contains(ref);
            }
        }

        /** The same request carrying the entities the host already resolved (see {@link Linked}); null: none. */
        public Request withLinked(Map<EntityRef, Entity> entities, Set<EntityRef> pending, Set<EntityRef> refused) {
            return new Request(doc, sutra, layout, asOf, viewer, values, host, state, reading, painter, args, chrome, overlay, brand,
                    new Linked(entities, pending, refused), flows, event);
        }

        /** A request of language level 1.4, part A: the chrome the Sutra asks for, no overlay named, no brand. */
        public Request(Entity doc, Sutra sutra, Layout layout, AsOf asOf, Masker viewer, ControlValues values, Object host, StateValues state,
                Reading reading, String painter, com.ash.drishtiplatform.rachana.control.ArgValues args) {
            this(doc, sutra, layout, asOf, viewer, values, host, state, reading, painter, args, null, null, null);
        }

        /**
         * The same request built in a chrome mode the host decides (SPEC 2.11.2: {@code embed}, {@code print}; {@code full} or {@code bare}),
         * whatever the Sutra asks; null: the Sutra's.
         */
        public Request withChrome(String next) {
            return new Request(doc, sutra, layout, asOf, viewer, values, host, state, reading, painter, args, next, overlay, brand, linked, flows, event);
        }

        /** The same request naming an overlay (SPEC 2.11.5, {@code overlay=<id>}): its panels are bound with their data. */
        public Request withOverlay(String next) {
            return new Request(doc, sutra, layout, asOf, viewer, values, host, state, reading, painter, args, chrome, next, brand, linked, flows, event);
        }

        /** The same request with the name the host is branded with (SPEC 2.11.16), read as {@code brand.name}. */
        public Request withBrand(String next) {
            return new Request(doc, sutra, layout, asOf, viewer, values, host, state, reading, painter, args, chrome, overlay, next, linked, flows, event);
        }

        /** A request that gives no page arguments (language level 1.4 adds them, SPEC 2.11.1). */
        public Request(Entity doc, Sutra sutra, Layout layout, AsOf asOf, Masker viewer, ControlValues values, Object host, StateValues state,
                Reading reading, String painter) {
            this(doc, sutra, layout, asOf, viewer, values, host, state, reading, painter, null);
        }

        /** The same request giving the page's arguments (SPEC 2.11.1: {@code args.<id>=<text>}). */
        public Request withArgs(com.ash.drishtiplatform.rachana.control.ArgValues next) {
            return new Request(doc, sutra, layout, asOf, viewer, values, host, state, reading, painter, next, chrome, overlay, brand, linked, flows, event);
        }

        /**
         * Which point of the data's history the view reads, when the host reads an earlier one (contract 1.3, Data Protocol 6.4): the
         * host's own text for the point ({@code version.at}), and whether it is an earlier one. The date and the instant are the request's
         * {@link AsOf}; a host that reads now passes none.
         *
         * @param position the host's own text for the point, opaque to the painter, or null
         * @param historical the view reads an earlier point: a painter offers no action, form submit, write or live subscription
         */
        public record Reading(String position, boolean historical) {}

        /** Left null: the written layout, the latest data and no masking. */
        public Request {
            layout = layout == null ? Layout.written(sutra == null ? null : sutra.name()) : layout;
            asOf = asOf == null ? AsOf.LATEST : asOf;
            viewer = viewer == null ? Masker.NONE : viewer;
            values = values == null ? ControlValues.NONE : values;
            state = state == null ? StateValues.NONE : state;
            args = args == null ? com.ash.drishtiplatform.rachana.control.ArgValues.NONE : args;
        }

        /** A request that reads now, for the newest painter. */
        public Request(Entity doc, Sutra sutra, Layout layout, AsOf asOf, Masker viewer, ControlValues values, Object host, StateValues state) {
            this(doc, sutra, layout, asOf, viewer, values, host, state, null, null);
        }

        /** A request with no state values (every state at its default). */
        public Request(Entity doc, Sutra sutra, Layout layout, AsOf asOf, Masker viewer, ControlValues values, Object host) {
            this(doc, sutra, layout, asOf, viewer, values, host, null);
        }

        /** A request for the latest data with the Sutra's written layout and no masking. */
        public static Request of(Entity doc, Sutra sutra) {
            return new Request(doc, sutra, null, null, null, null, null);
        }

        /** This request with other control values. */
        public Request withValues(ControlValues next) {
            return new Request(doc, sutra, layout, asOf, viewer, next, host, state, reading, painter, args, chrome, overlay, brand, linked, flows, event);
        }

        /** The same request with the state values the host kept for this reader. */
        public Request withState(StateValues next) {
            return new Request(doc, sutra, layout, asOf, viewer, values, host, next, reading, painter, args, chrome, overlay, brand, linked, flows, event);
        }

        /** This request as of another date or knowledge time. */
        public Request withAsOf(AsOf next) {
            return new Request(doc, sutra, layout, next, viewer, values, host, state, reading, painter, args, chrome, overlay, brand, linked, flows, event);
        }

        /**
         * The same request reading an earlier point of the data's history (contract 1.3): the view carries {@code asOf} (this request's
         * date and instant, and the position) and {@code historical}.
         */
        public Request withReading(Reading next) {
            return new Request(doc, sutra, layout, asOf, viewer, values, host, state, next, painter, args, chrome, overlay, brand, linked, flows, event);
        }

        /**
         * The same request for a painter that speaks contract {@code minor} ({@code "1.2"}; null: the newest this library writes). A view
         * that would carry what a newer contract adds and cannot be drawn without it (notices) is refused, never cut ({@code RCH-5004}).
         */
        public Request forPainter(String contract) {
            return new Request(doc, sutra, layout, asOf, viewer, values, host, state, reading, contract, args, chrome, overlay, brand, linked, flows, event);
        }
    }

    private final ElCompiler el;
    private final Formats formats;
    private final Binder binder;
    private final TableProvider tables;
    private final BusinessDays dates;
    private final Duration budget;
    private final ControlResolver controls;
    private final MapSupport maps;
    private final ScreenWire wire;
    private final BindRunner binds;
    private final boolean design;

    /** A builder without a clock for live figures; {@code budget} bounds the time one view may spend reading tables. */
    public ViewBuilder(ElCompiler el, Formats formats, Binder binder, TableProvider tables, BusinessDays dates, Duration budget) {
        this(el, formats, binder, tables, dates, budget, null);
    }

    /**
     * As above, wired panels bound through the host's {@code wire} (i9d host seam 1): a {@link ScreenWire} the host made over the same
     * binder and tables, with its augment hook (what the host adds to a panel's sourced entity, such as an engine's figures) and its
     * {@link com.ash.drishtiplatform.rachana.wire.TableRows} (rows the host reads for a {@code source: { table }}). {@code budget} bounds the controls'
     * reads and the panels' source fetches; the wire keeps its own. Null {@code wire}: Core's own, as the constructor above.
     */
    public ViewBuilder(ElCompiler el, Formats formats, Binder binder, TableProvider tables, BusinessDays dates, Duration budget, ScreenWire wire) {
        this.el = el;
        this.formats = formats;
        this.binder = binder;
        this.tables = tables == null ? TableProvider.NONE : tables;
        this.dates = dates;
        this.budget = budget == null ? Duration.ofSeconds(2) : budget;
        this.controls = new ControlResolver(el, dates, this.tables, this.budget);
        this.maps = new MapSupport(this.tables, el, formats, binder.limits());
        this.wire = wire != null ? wire : new ScreenWire(this.tables, binder, el, this.budget);
        this.binds = BindRunner.SERIAL;
        this.design = false;
    }

    private ViewBuilder(ViewBuilder from, BindRunner binds, boolean design) {
        this.el = from.el;
        this.formats = from.formats;
        this.binder = from.binder;
        this.tables = from.tables;
        this.dates = from.dates;
        this.budget = from.budget;
        this.controls = from.controls;
        this.maps = from.maps;
        this.wire = from.wire;
        this.binds = binds == null ? BindRunner.SERIAL : binds;
        this.design = design;
    }

    /**
     * This pipeline binding a view's panels with {@code runner} (i9d host seam 3), such as {@link BindRunner#on(java.util.concurrent.Executor)}
     * over the host's pool; the view is the same as a serial build's, panels in the Sutra's order. Null or {@link BindRunner#SERIAL}: in
     * order on the calling thread (the default). Lazy panels and overlays are bound on the calling thread either way.
     */
    public ViewBuilder withBinds(BindRunner runner) {
        return new ViewBuilder(this, runner, design);
    }

    /**
     * This pipeline as a design tool builds a view (the canvas of Rachana Studio): every panel of the view also says {@code srcLine}, the line of the item of the Sutra's text that made it
     * (the {@code use:} item for a fragment's panel). Off by default: a published view carries no such key, so its bytes do not change.
     */
    public ViewBuilder withDesign() {
        return new ViewBuilder(this, binds, true);
    }

    /** The panels with the source line of the item that made each ({@link #withDesign}); a panel whose line is unknown keeps none. */
    private static List<PanelView> sourced(Sutra s, List<PanelView> panels) {
        Map<String, Integer> lines = new java.util.LinkedHashMap<>();
        for (Panel p : s.panels()) {
            if (p.srcLine() > 0) {
                lines.put(p.id(), p.srcLine());
            }
        }
        List<PanelView> out = new ArrayList<>(panels.size());
        for (PanelView v : panels) {
            Integer at = lines.get(v.id());
            out.add(at == null ? v : v.withSrcLine(at));
        }
        return out;
    }

    /** The binder this pipeline binds with. */
    public Binder binder() {
        return binder;
    }

    /** The event wiring this pipeline binds wired panels with (events and children of a built view go through it). */
    public ScreenWire wire() {
        return wire;
    }

    /** The view of a record under a Sutra. A panel that fails says so in itself; the rest of the page is built. */
    public ViewModel build(Request r) {
        return com.ash.drishtiplatform.rachana.el.Declarations.within(r.sutra().declarations(), () -> built(r));   // level 1.2: its let and functions
    }

    /**
     * The screen a request binds (its Sutra, documents raw and as the viewer sees them, contexts, business date and viewer; no event fired
     * yet), as {@link #build} binds it: what {@link ScreenWire}'s events, children, form sends and control changes take.
     */
    public ScreenWire.Screen screen(Request r) {
        return com.ash.drishtiplatform.rachana.el.Declarations.within(r.sutra().declarations(), () -> prepared(r).screen());
    }

    /** One request made ready to bind: the state, the controls, the evaluation context, the binding context and the screen. */
    private record Prepared(Map<String, Object> state, ControlResolver.Resolved resolved, EvalContext eval, BindContext ctx, ScreenWire.Screen screen,
            com.ash.drishtiplatform.rachana.control.ScreenArgs.Resolved args) {}

    private Prepared prepared(Request r) {
        Sutra s = r.sutra();
        Masker viewer = r.viewer();
        Node raw = r.doc() == null ? Node.missing() : r.doc().data();
        Node seenData = viewer.mask(raw);
        Entity seen = r.doc() == null ? null : seenData == raw ? r.doc()
                : new Entity(r.doc().ref(), seenData, r.doc().deleted(), r.doc().origin(), r.doc().host());
        AsOf at = r.asOf().businessDate() == null ? AsOf.of(dates.today(r.asOf())) : r.asOf();
        Map<String, Object> state = ScreenState.resolve(s, r.state());   // level 1.2, S1: each state at the request's value or its default
        var args = com.ash.drishtiplatform.rachana.control.ScreenArgs.resolve(s, r.args());   // level 1.4 (SPEC 2.11.1): the page's arguments
        ControlResolver.Resolved resolved = controls.resolve(s, el.budgeted(EvalContext.of(seenData, formats).withState(state).withArgs(args.values()).withBrand(r.brand())), r.values(),
                r.asOf(), viewer::mayOpen);
        LocalDate today = r.asOf().businessDate() != null ? r.asOf().businessDate() : dates.today(r.asOf());
        EvalContext eval = resolved.apply(el.budgeted(EvalContext.of(seenData, formats).withState(state).withArgs(args.values()).withBrand(r.brand()))).withToday(today);
        Request.Linked given = r.linked();                               // i9d host seam 2: what the host already resolved
        Set<EntityRef> wanted = new LinkedHashSet<>();
        Set<EntityRef> denied = new LinkedHashSet<>();
        for (Panel p : s.panels()) {
            if (p.kind().readsData() && r.values().builds(p.id())) {
                binder.chartSource(p, eval).ifPresent(src -> {
                    if (given != null && given.holds(src)) {
                        return;                                         // the host's answer stands: never fetched twice
                    }
                    if (viewer.mayOpen(src.kind())) {
                        wanted.add(src);
                    } else {
                        denied.add(src);
                    }
                });
            }
        }
        if (given != null) {
            denied.addAll(given.refused());
        }
        denied.removeAll(wanted);
        Map<EntityRef, Entity> linked = wanted.isEmpty() ? Map.of() : tables.fetchAll(wanted, budget, at, new SourceFailures());
        if (given != null && !given.entities().isEmpty()) {
            Map<EntityRef, Entity> merged = new LinkedHashMap<>(given.entities());
            merged.putAll(linked);
            linked = merged;
        }
        if (!linked.isEmpty()) {
            Map<EntityRef, Entity> masked = new LinkedHashMap<>();
            linked.forEach((ref, d) -> {
                Node m = viewer.mask(d.data());
                masked.put(ref, m == d.data() ? d : new Entity(d.ref(), m, d.deleted(), d.origin(), d.host()));
            });
            linked = masked;
        }
        Map<String, MapSupport.Lookup> lookups = maps.resolve(s.panels(), r.values()::builds, at, viewer);
        BindContext ctx = new BindContext(seen, r.layout(), eval, linked, given == null ? Set.of() : given.pending(), denied, lookups, r.host(), null,
                s.level(), r.flows());
        ScreenWire.Screen screen = new ScreenWire.Screen(s, SutraWiring.nodes(s), ctx, eval.withRoot(raw), at, viewer, Map.of(), null);
        return new Prepared(state, resolved, eval, ctx, screen, args);
    }

    private ViewModel built(Request r) {
        boolean[] outer = MaskUse.begin();                 // contract 1.3: a mask written with its reason raises the stamp
        boolean reasoned = false;
        try {
            ViewModel v = builtView(r);
            reasoned = MaskUse.end(outer);
            outer = null;
            return reasoned ? v.withStamp("1.3") : v;
        } finally {
            if (outer != null) {
                MaskUse.end(outer);
            }
        }
    }

    private ViewModel builtView(Request r) {
        Sutra s = r.sutra();
        Prepared pr = prepared(r);
        Map<String, Object> state = pr.state();
        ControlResolver.Resolved resolved = pr.resolved();
        EvalContext eval = pr.eval();
        BindContext ctx = pr.ctx();
        ScreenWire.Screen screen = pr.screen();
        List<com.ash.drishtiplatform.rachana.model.ArgEntry> missing = pr.args().missing(s);
        if (!missing.isEmpty()) {                                       // level 1.4 (SPEC 2.11.1): the page is not built without them
            return withContract13(needsArgs(s, pr, missing, r), r);
        }
        List<PanelView> panels = binds == BindRunner.SERIAL ? new ArrayList<>() : null;
        List<PanelView> slots = new ArrayList<>();                     // a host's runner: each panel's place, the binds filled in after
        List<Integer> at = new ArrayList<>();
        List<Supplier<PanelView>> work = new ArrayList<>();
        for (Panel p : s.panels()) {
            boolean wired = ScreenWire.wired(p);
            boolean in;
            try {
                in = r.values().builds(p.id()) && permitted(p, r.viewer()) && (wired ? wire.shown(screen, p) : binder.shown(p, eval));
            } catch (RuntimeException e) {
                if (!com.ash.drishtiplatform.rachana.el.ElBudget.is(e)) {
                    throw e;
                }
                (panels != null ? panels : slots).add(binder.overBudget(p, ctx, e));   // its `when` went over the budget: that panel, not the view (SPEC 4.12 B5)
                continue;
            }
            if (in) {
                if ("visible".equals(p.options().get("load")) && !r.values().named(p.id())) {     // contract 1.4: read when first on screen
                    (panels != null ? panels : slots).add(binder.lazy(p, ctx));
                    continue;
                }
                if (panels != null) {
                    panels.add(wired ? wire.bind(screen, p) : wire.formed(screen, p, ScreenWire.refreshed(p, binder.bind(p, ctx))));
                } else {
                    at.add(slots.size());
                    slots.add(null);
                    work.add(wired ? () -> wire.bind(screen, p) : () -> wire.formed(screen, p, ScreenWire.refreshed(p, binder.bind(p, ctx))));
                }
            }
        }
        if (panels == null) {
            panels = runBinds(s, work, slots, at);
        }
        if (design) {
            panels = sourced(s, panels);
        }
        List<Cell> strip = new ArrayList<>();
        for (StripItem i : s.strip()) {
            Object v;
            try {
                v = el.compile(i.bind()).eval(eval);
            } catch (RuntimeException | StackOverflowError e) {
                com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
                v = null;
            }
            strip.add(binder.cell(i.label(), v, i.fmt(), i.tone(), i.emphasis(), binder.pathOf(i.bind())));
        }
        ViewModel.TitleView title = title(s, eval, r.doc() == null ? null : r.doc().ref());
        ViewModel view = new ViewModel(null, null, title, strip, panels, keys(s, panels, eval), null, null)
                .withControls(controlViews(s, resolved.views(), eval), selects(s))
                .withLayout(ScreenGrid.of(s))
                .withPhone(PhoneView.of(s, s.phone() == null || s.phone().summary() == null ? null
                        : soft(() -> el.template(s.phone().summary()).render(eval))))
                .withDatasets(ctx.datasets())                  // contract 1.1: only when a dataset panel was bound (the stamp follows)
                .withState(ScreenState.views(s, state))        // contract 1.2: only when the Sutra holds state (the stamp follows)
                .withArgs(com.ash.drishtiplatform.rachana.control.ScreenArgs.views(s, pr.args()));   // contract 1.5: only when the Sutra declares args
        if (s.submit() != null && !s.controls().isEmpty()) {                       // level 1.4 (SPEC 2.11.22): the buttons that apply the controls
            List<Map<String, Object>> buttons = new ArrayList<>();
            for (Map<String, Object> b : s.submit()) {
                Map<String, Object> one = new LinkedHashMap<>();
                String words = String.valueOf(b.get("label"));
                try {
                    words = Values.text(el.template(words).render(eval));
                } catch (RuntimeException e) {
                    com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
                    // the words as written
                }
                one.put("label", words);
                if (b.get("controls") != null) {
                    one.put("controls", b.get("controls"));
                }
                buttons.add(one);
            }
            view = view.withSubmit(buttons);
        }
        if (com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(s.level(), "1.4")) {          // level 1.4, part B: page, overlays, requires answered
            PageBinder pages = new PageBinder(binder);
            String chrome = PageBinder.chrome(s, r.chrome());
            view = view.withPage(pages.page(s, r.chrome(), eval, title));
            if (!"print".equals(chrome) && (r.reading() == null || !r.reading().historical())) {
                view = view.withOverlays(answerOverlays(pages.overlays(s, r.overlay(), ctx, r.viewer(), p -> ScreenWire.wired(p) ? wire.bind(screen, p)
                        : wire.formed(screen, p, ScreenWire.refreshed(p, binder.bind(p, ctx)))), r.viewer()));
            }
            view = view.withPanels(PageBinder.answer(view.panels(), r.viewer()));
            if (view.page() != null && view.page().tools() != null) {
                var pg = view.page();
                view = view.withPage(new ViewModel.PageView(pg.title(), pg.breadcrumb(), pg.section(), pg.notices(), PageBinder.actions(pg.tools(), r.viewer()),
                        pg.chrome()));
            }
        }
        if (com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(s.level(), com.ash.drishtiplatform.rachana.model.AppKeys.SINCE)) {   // level 1.10, SPEC 2.18.2
            view = appPage(s, view, eval, r.event());
        }
        if (s.extension(com.ash.drishtiplatform.rachana.model.AppKeys113.COMPILED_JOBS) instanceof Map<?, ?> jobs && view.datasets() != null) {   // contract 1.13: Dataset.job
            Map<String, ViewModel.Dataset> marked = new LinkedHashMap<>(view.datasets());
            jobs.forEach((k, j) -> {
                if (marked.get(String.valueOf(k)) instanceof ViewModel.Dataset d) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> job = (Map<String, Object>) j;
                    marked.put(String.valueOf(k), d.withJob(job));
                }
            });
            view = view.withDatasets(marked);
        }
        if (com.ash.drishtiplatform.rachana.model.AppKeys113.at(s.level()) && com.ash.drishtiplatform.rachana.view.Contract113.uses(view) != null) {
            view = view.withStamp(com.ash.drishtiplatform.rachana.model.AppKeys113.SINCE);   // contract 1.13 (SPEC 2.21.13)
        }
        return withContract13(view, r);
    }

    /** A page of an application (level 1.10): its {@code app} and its page {@code on} evaluated over the screen; the stamp 1.10 when it uses what 1.10 adds. */
    @SuppressWarnings("unchecked")
    private ViewModel appPage(Sutra s, ViewModel view, EvalContext eval, Map<String, Object> event) {
        Map<String, Object> app = s.extension(com.ash.drishtiplatform.rachana.model.AppKeys.COMPILED_REF) instanceof Map<?, ?> m ? (Map<String, Object>) m : null;
        Map<String, Object> on = null;
        if (s.extension(com.ash.drishtiplatform.rachana.model.AppKeys.COMPILED_ON) instanceof Map<?, ?> lists) {
            on = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : lists.entrySet()) {
                String trigger = String.valueOf(e.getKey());
                Object payload = event != null && trigger.equals(event.get("name")) ? event.get("payload") : null;
                if ("notice".equals(trigger) && com.ash.drishtiplatform.rachana.model.AppKeys113.at(s.level())) {                                   // level 1.13 (SPEC 2.21.5): the entries, for one notice only its kind's that hold
                    on.put(trigger, NoticeBinder.bind(binder, el, (List<Map<String, Object>>) e.getValue(), eval, payload == null ? null : event));
                    continue;
                }
                on.put(trigger, binder.effects((List<Map<String, Object>>) e.getValue(), FlowBinder.withEntry(eval, "event", payload == null ? Map.of() : payload)));
            }
        }
        if (app != null || on != null) {
            view = view.withApp(app, on);
        }
        if (s.extension(com.ash.drishtiplatform.rachana.model.AppKeys.COMPILED_WHAT_IF) instanceof Map<?, ?> whatIfs && !whatIfs.isEmpty()) {   // SPEC 2.18.8: scenario panels
            java.util.Set<String> names = new java.util.LinkedHashSet<>();
            whatIfs.keySet().forEach(k -> names.add(String.valueOf(k)));
            Map<String, com.ash.drishtiplatform.rachana.model.Panel> byId = new LinkedHashMap<>();
            s.panels().forEach(p -> byId.put(p.id(), p));
            view = view.withPanels(view.panels().stream().map(pv -> byId.get(pv.id()) != null && Scenarios.reads(byId.get(pv.id()).options(), names) ? pv.withScenario(true) : pv)
                    .toList());
            if (view.datasets() != null) {                                 // Dataset.whatIf: the entry's action, its inputs evaluated, its every and preview
                Map<String, ViewModel.Dataset> marked = new LinkedHashMap<>(view.datasets());
                for (com.ash.drishtiplatform.rachana.model.Panel p : s.panels()) {
                    String n = Scenarios.which(p.options(), names);
                    String key = p.options().get("dataset") instanceof String d ? d : p.id();
                    if (n != null && marked.get(key) != null && whatIfs.get(n) instanceof com.ash.drishtiplatform.rachana.parse.WhatIfReader.WhatIf w) {
                        Map<String, Object> wi = new LinkedHashMap<>();
                        wi.put("action", w.action());
                        Map<String, Object> inputs = new LinkedHashMap<>();
                        w.inputs().forEach((k, x) -> inputs.put(k, soft(() -> Values.simplify(el.compile(x).eval(eval)) instanceof com.ash.drishtiplatform.rachana.api.Node nd
                                ? (nd.isMissing() ? null : nd.unwrap()) : Values.simplify(el.compile(x).eval(eval)))));
                        wi.put("inputs", inputs);
                        wi.put("every", w.every());
                        if (w.preview() != null && !w.preview().isEmpty()) {
                            wi.put("preview", w.preview());
                        }
                        marked.put(key, marked.get(key).withWhatIf(wi));
                    }
                }
                view = view.withDatasets(marked);
            }
        }
        if (s.extension(com.ash.drishtiplatform.rachana.model.ElementPanel.PIN) instanceof Map<?, ?> pin) {   // contract 1.11 (SPEC 2.19.9): the elements pin
            @SuppressWarnings("unchecked")
            Map<String, Object> p = (Map<String, Object>) pin;
            view = view.withElements(p);
        }
        return com.ash.drishtiplatform.rachana.view.Contract110.uses(view) == null ? view : view.withStamp("1.10");
    }

    /**
     * The binds of {@code work} through the host's runner, each carrying what a bind reads from the building thread (the Sutra's
     * declarations, in a scope of its own; the mask notes, handed back to this thread), placed into {@code slots} at {@code at}.
     */
    private List<PanelView> runBinds(Sutra s, List<Supplier<PanelView>> work, List<PanelView> slots, List<Integer> at) {
        if (work.isEmpty()) {
            return slots;
        }
        List<boolean[]> notes = new ArrayList<>(work.size());
        List<Supplier<PanelView>> carried = new ArrayList<>(work.size());
        for (Supplier<PanelView> w : work) {
            boolean[] noted = new boolean[1];
            notes.add(noted);
            carried.add(() -> com.ash.drishtiplatform.rachana.el.Declarations.within(s.declarations(), () -> {
                boolean[] outer = MaskUse.begin();
                try {
                    return w.get();
                } finally {
                    noted[0] = MaskUse.end(outer);
                }
            }));
        }
        List<PanelView> done = binds.run(carried);
        if (done == null || done.size() != work.size()) {
            throw new IllegalStateException("the bind runner answered " + (done == null ? "nothing" : done.size() + " panels") + " for " + work.size()
                    + " binds");
        }
        for (int i = 0; i < done.size(); i++) {
            slots.set(at.get(i), done.get(i));
            if (notes.get(i)[0]) {
                MaskUse.note();
            }
        }
        return slots;
    }

    /**
     * The view of a page whose required arguments are not given (SPEC 2.11.1, 2.11.6): its title, no strip and no panels, its arguments,
     * and the whole-page state {@code needs-args} with each missing argument's words ({@code missing}, else "{@code <label>} is needed to show
     * this page"), one per line.
     */
    private ViewModel needsArgs(Sutra s, Prepared pr, List<com.ash.drishtiplatform.rachana.model.ArgEntry> missing, Request r) {
        List<String> lines = new ArrayList<>();
        for (com.ash.drishtiplatform.rachana.model.ArgEntry e : missing) {
            String words = e.missing() == null ? null : soft(() -> Values.text(el.template(e.missing()).render(pr.eval())));
            lines.add(words == null || words.isBlank() ? e.name() + " is needed to show this page" : words);
        }
        var state = new com.ash.drishtiplatform.rachana.view.PanelData.Alert("needs-args", Level14Kinds.tone("needs-args"), null, String.join("\n", lines), null, null, null,
                null);
        ViewModel.TitleView title = title(s, pr.eval(), r.doc() == null ? null : r.doc().ref());
        return new ViewModel(null, null, title, List.of(), List.of(), List.of(), null, null)
                .withState(ScreenState.views(s, pr.state()))
                .withArgs(com.ash.drishtiplatform.rachana.control.ScreenArgs.views(s, pr.args()))
                .withPage(new PageBinder(binder).page(s, r.chrome(), pr.eval(), title))
                .withPageState(state);
    }

    private static List<ViewModel.OverlayView> answerOverlays(List<ViewModel.OverlayView> overlays, Masker viewer) {
        List<ViewModel.OverlayView> out = new ArrayList<>(overlays.size());
        for (ViewModel.OverlayView o : overlays) {
            out.add(new ViewModel.OverlayView(o.id(), o.kind(), o.title(), o.size(), o.side(), o.dismiss(), PageBinder.answer(o.panels(), viewer), o.on()));
        }
        return out;
    }

    /** Whether the viewer holds the permission the panel's {@code requires:} names (a panel without one is for everybody). */
    public static boolean permitted(Panel p, Masker viewer) {
        return !(p.options().get(Panel.REQUIRES) instanceof String need) || viewer.permits(need);
    }

    /**
     * What contract 1.3 adds to a view, from the host: the viewer's mask reasons, the notices of each panel, and the point of history the
     * request reads. A painter below 1.3 gets none of the three that it cannot ignore: notices tell the reader something about what they see,
     * so a view that would carry them is refused ({@code RCH-5004}); reasons and the point read degrade to the plain mask and are left out.
     */
    private ViewModel withContract13(ViewModel view, Request r) {
        if (r.painter() != null && minor(r.painter()) < 13 && view.contract() != null && minor(view.contract()) >= 13) {   // contract 1.13: refused, never cut
            String why = com.ash.drishtiplatform.rachana.view.Contract113.uses(view);
            if (why != null) {
                throw new com.ash.drishtiplatform.rachana.RachanaException(com.ash.drishtiplatform.rachana.RachanaCode.PAINTER_TOO_OLD, why + " (ViewModel contract 1.13), and the painter "
                        + "speaks contract " + r.painter() + ": the view is not cut but refused; build it for a painter of contract 1.13 or later");
            }
        }
        if (r.painter() != null && minor(r.painter()) < 12 && com.ash.drishtiplatform.rachana.view.Contract111.uses(view) != null) {   // contracts 1.11, 1.12: cut, never refused
            view = com.ash.drishtiplatform.rachana.view.Contract111.forPainter(view, minor(r.painter()));
            view = view.withStamp(com.ash.drishtiplatform.rachana.view.Contract110.uses(view) != null ? "1.10" : ViewModel.CONTRACT);
        }
        if (r.painter() != null && minor(r.painter()) < 10 && view.contract() != null && minor(view.contract()) >= 10) {   // contract 1.10: what the reader acts on is refused, never cut
            String why = com.ash.drishtiplatform.rachana.view.Contract110.uses(view);
            if (why != null) {
                throw new com.ash.drishtiplatform.rachana.RachanaException(com.ash.drishtiplatform.rachana.RachanaCode.PAINTER_TOO_OLD, why + " (ViewModel contract 1.10), and the painter "
                        + "speaks contract " + r.painter() + ": the view is not cut but refused; build it for a painter of contract 1.10 or later");
            }
        }
        if (r.painter() != null && minor(r.painter()) < 9 && (com.ash.drishtiplatform.rachana.view.Contract19.uses(view.panels()) || com.ash.drishtiplatform.rachana.view.Contract19.usesOverlays(view.overlays()))) {
            view = view.withPanels(com.ash.drishtiplatform.rachana.view.Contract19.forPainter18(view.panels()))      // contract 1.9: the names of 1.9 go back to those of 1.7; never refused
                    .withOverlays(com.ash.drishtiplatform.rachana.view.Contract19.overlaysForPainter18(view.overlays())).withStamp(ViewModel.CONTRACT);
        }
        if (r.painter() != null && minor(r.painter()) < 8 && (com.ash.drishtiplatform.rachana.view.Contract18.uses(view.panels()) || com.ash.drishtiplatform.rachana.view.Contract18.usesOverlays(view.overlays()))) {
            view = view.withPanels(com.ash.drishtiplatform.rachana.view.Contract18.forPainter17(view.panels()))      // contract 1.8: drill, outliers, count and bucket only show; they are cut, never refused
                    .withOverlays(com.ash.drishtiplatform.rachana.view.Contract18.overlaysForPainter17(view.overlays())).withStamp(ViewModel.CONTRACT);
        }
        if (r.painter() != null && minor(r.painter()) < 7 && (com.ash.drishtiplatform.rachana.view.Contract17.uses(view.panels()) || com.ash.drishtiplatform.rachana.view.Contract17.usesOverlays(view.overlays())
                || com.ash.drishtiplatform.rachana.view.Contract17.usesControls(view.controls()))) {
            view = view.withControls(com.ash.drishtiplatform.rachana.view.Contract17.controlsForPainter16(view.controls()), view.selects())
                    .withPanels(com.ash.drishtiplatform.rachana.view.Contract17.forPainter16(view.panels()))      // contract 1.7: interact and asOf only show; they are cut, never refused
                    .withOverlays(com.ash.drishtiplatform.rachana.view.Contract17.overlaysForPainter16(view.overlays())).withStamp(ViewModel.CONTRACT);
        }
        if (r.painter() != null && minor(r.painter()) < 6 && (com.ash.drishtiplatform.rachana.view.Contract16.uses(view.panels()) || com.ash.drishtiplatform.rachana.view.Contract16.usesOverlays(view.overlays()))) {
            view = view.withPanels(com.ash.drishtiplatform.rachana.view.Contract16.forPainter15(view.panels()))      // contract 1.6: a grid's row model only shows; it is cut, never refused
                    .withOverlays(com.ash.drishtiplatform.rachana.view.Contract16.overlaysForPainter15(view.overlays())).withStamp(ViewModel.CONTRACT);
        }
        if (r.painter() != null && minor(r.painter()) < 6 && view.datasets() != null) {   // contract 1.6: a live table's paint rate, tail, flash and feed state only show; they are cut, never refused
            java.util.Map<String, ViewModel.Dataset> cut = new java.util.LinkedHashMap<>();
            view.datasets().forEach((k, d) -> cut.put(k, d == null || d.feed() == null && (d.live() == null || !d.live().uses16()) ? d
                    : new ViewModel.Dataset(d.key(), d.fields(), d.values(), d.rows(), d.more(), d.name(), d.arrow(), d.pages(), d.server(),
                            d.live() == null ? null : d.live().forPainter15(), d.rdp())));
            view = view.withDatasets(cut).withStamp(ViewModel.CONTRACT);
        }
        if (r.painter() != null && minor(r.painter()) < 5) {                  // contract 1.5: refused what the reader must see, cut the rest
            String refused = view.pageState() != null ? "the view stands for a whole-page state"
                    : view.overlays() != null ? "the view has overlays" : com.ash.drishtiplatform.rachana.view.Contract15.refusal(view.panels());
            if (refused != null) {
                throw new com.ash.drishtiplatform.rachana.RachanaException(com.ash.drishtiplatform.rachana.RachanaCode.PAINTER_TOO_OLD, refused + " (ViewModel contract 1.5), and the painter "
                        + "speaks contract " + r.painter() + ": the view is not cut but refused; build it for a painter of contract 1.5 or later");
            }
            if (view.args() != null || view.page() != null || view.submit() != null || com.ash.drishtiplatform.rachana.view.Contract15.uses(view.panels())) {
                view = view.withArgs(null).withPage(null).withSubmit(null).withPanels(com.ash.drishtiplatform.rachana.view.Contract15.forPainter14(view.panels())).withStamp(ViewModel.CONTRACT);   // the stamp of what is left
            }
        }
        boolean oldPainter = r.painter() != null && minor(r.painter()) < 3;
        if (r.painter() != null && minor(r.painter()) < 4) {                  // contract 1.4: a kind an older painter cannot draw is refused, never cut
            for (PanelView p : view.panels()) {
                if (p.actions() != null && p.actions().stream().anyMatch(x -> Boolean.TRUE.equals(x.get("bulk")))) {
                    throw new com.ash.drishtiplatform.rachana.RachanaException(com.ash.drishtiplatform.rachana.RachanaCode.PAINTER_TOO_OLD, "panel '" + p.id() + "' has a bulk action "
                            + "(ViewModel contract 1.4), and the painter speaks contract " + r.painter() + ": the view is not cut but refused; "
                            + "build it for a painter of contract 1.4 or later");
                }
                if (ViewModel.KINDS_1_4.contains(p.kind())) {
                    throw new com.ash.drishtiplatform.rachana.RachanaException(com.ash.drishtiplatform.rachana.RachanaCode.PAINTER_TOO_OLD, "panel '" + p.id() + "' is a '" + p.kind()
                            + "' panel (ViewModel contract 1.4), and the painter speaks contract " + r.painter() + ": the view is not cut but refused; "
                            + "build it for a painter of contract 1.4 or later");
                }
            }
        }
        List<PanelView> panels = new ArrayList<>(view.panels().size());
        boolean noticed = false;
        if (r.painter() != null && minor(r.painter()) < 4) {                  // a lazy panel painted eagerly is safe, a single selection too
            view = view.withPanels(view.panels().stream().map(x -> x.load() == null && x.select() == null ? x : x.withLoad(null).withSelect(null)).toList());
        }
        for (PanelView p : view.panels()) {
            List<ViewModel.Notice> notices = r.viewer().notices(p.id());
            if (notices == null || notices.isEmpty()) {
                panels.add(p);
                continue;
            }
            if (oldPainter) {
                throw new com.ash.drishtiplatform.rachana.RachanaException(com.ash.drishtiplatform.rachana.RachanaCode.PAINTER_TOO_OLD, "panel '" + p.id() + "' carries notices (ViewModel contract 1.3), "
                        + "and the painter speaks contract " + r.painter() + ": a notice tells the reader something about what they see, so the view is not cut but refused; "
                        + "build it for a painter of contract 1.3 or later");
            }
            panels.add(p.withNotices(notices));
            noticed = true;
        }
        ViewModel out = noticed ? view.withPanels(panels) : view;
        Map<String, String> reasons = oldPainter ? Map.of() : r.viewer().maskReasons();
        if (reasons != null && !reasons.isEmpty()) {
            out = out.withMaskReasons(reasons);
        }
        if (r.reading() != null && !oldPainter) {
            AsOf at = r.asOf();
            String date = at.live() || at.businessDate() == null ? null : at.businessDate().toString();
            String instant = at.knownAt() == null ? null : at.knownAt().toString();
            out = out.withReading(new ViewModel.AsOf(date, instant, r.reading().position()), r.reading().historical());
        }
        return out;
    }

    /** The minor of a contract text ({@code 1.2}); 0 when it is not one. */
    private static int minor(String contract) {
        int dot = contract.indexOf('.');
        try {
            return Integer.parseInt(contract.substring(dot + 1));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** How many values the viewer's masks replaced in a built view, and in which panels (zero when nothing was masked). */
    public static MaskCount.Result masked(ViewModel v) {
        return MaskCount.of(v.title(), v.strip(), v.panels());
    }

    /** The controls' views, each with its effect lists (level 1.2, I1: {@code change}) evaluated over the screen. */
    private List<ViewModel.ControlView> controlViews(Sutra s, List<ViewModel.ControlView> views, EvalContext eval) {
        if (com.ash.drishtiplatform.rachana.model.Effects.controls(s).isEmpty()) {
            return views;
        }
        return views.stream().map(v -> v.withOn(binder.controlOn(s, v.id(), eval))).toList();
    }

    /** The panels of {@code s} whose rows or bars set a control when clicked. */
    static List<ViewModel.SelectView> selects(Sutra s) {
        List<ViewModel.SelectView> out = new ArrayList<>();
        for (Panel p : s.panels()) {
            if (p.options().get(Panel.ON_SELECT) instanceof Map<?, ?> m && m.get("by") instanceof String by) {
                List<String> filter = m.get("filter") instanceof List<?> l ? l.stream().map(String::valueOf).toList() : List.of();
                out.add(new ViewModel.SelectView(p.id(), by, filter));
            }
        }
        return out;
    }

    private ViewModel.TitleView title(Sutra s, EvalContext eval, EntityRef ref) {
        var t = s.title();
        String id = t == null || t.id() == null ? null : soft(() -> Values.text(el.compile(t.id()).eval(eval)));
        Cell with = null;
        if (t != null && t.with() != null) {
            Object w = soft(() -> Values.simplify(el.compile(t.with()).eval(eval)));
            with = w == null ? null : binder.cell(null, w, null, null, false, null);
        }
        String pill = t == null || t.pill() == null ? null : soft(() -> el.template(t.pill()).render(eval));
        return new ViewModel.TitleView(pill, id == null || id.isBlank() ? (ref == null ? null : ref.id()) : id, with);
    }

    private List<KeyView> keys(Sutra s, List<PanelView> panels, EvalContext eval) {
        List<KeyView> keys = new ArrayList<>();
        for (PanelView p : panels) {
            if (p.key() != null) {
                keys.add(new KeyView(p.key(), shortTitle(p.title()), "panel", p.id(), null));
            }
        }
        s.keys().forEach((key, action) -> {
            switch (action) {
                case "raw" -> keys.add(new KeyView(key, "Raw JSON", "raw", null, null));
                case "impact" -> keys.add(new KeyView(key, "Impact", "impact", null, null));
                default -> {
                    if (action.startsWith("link(")) {
                        Object v = Values.simplify(el.compile(action).eval(eval));
                        if (v instanceof Link l) {
                            var lv = binder.linkView(l);
                            if (lv != null) {
                                keys.add(new KeyView(key, kindWords(lv.kind()), "link", null, lv));
                            }
                        }
                    } else {
                        keys.add(new KeyView(key, action, "panel", action, null));
                    }
                }
            }
        });
        keys.sort(Comparator.comparingInt(k -> Integer.parseInt(k.key().substring(1))));
        return keys;
    }

    private static String shortTitle(String t) {
        if (t == null) {
            return "";
        }
        String s = t;
        for (String cut : new String[] {" · ", " ("}) {
            int i = s.indexOf(cut);
            if (i > 0) {
                s = s.substring(0, i);
            }
        }
        String[] words = s.split(" ");
        return words.length > 2 ? words[0] + " " + words[1] : s;
    }

    private static String kindWords(String kind) {
        String s = kind.replace('-', ' ');
        return (char) CoreText.upper(s.charAt(0)) + s.substring(1);
    }

    private static <T> T soft(Supplier<T> f) {
        try {
            return f.get();
        } catch (RuntimeException | StackOverflowError e) {
            com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
            return null;
        }
    }
}
