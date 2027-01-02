/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

import com.ash.drishtiplatform.rachana.internal.CoreText;
import com.ash.drishtiplatform.rachana.api.Node;
import com.ash.drishtiplatform.rachana.view.PanelData;
import com.ash.drishtiplatform.rachana.view.ViewModel.Cell;
import com.ash.drishtiplatform.rachana.view.ViewModel.LinkView;
import com.ash.drishtiplatform.rachana.view.ViewModel.PanelView;
import com.ash.drishtiplatform.rachana.RachanaCode;
import com.ash.drishtiplatform.rachana.el.ElCompiler;
import com.ash.drishtiplatform.rachana.el.EvalContext;
import com.ash.drishtiplatform.rachana.el.Expr;
import com.ash.drishtiplatform.rachana.el.Link;
import com.ash.drishtiplatform.rachana.el.Values;
import com.ash.drishtiplatform.rachana.format.Formats;
import com.ash.drishtiplatform.rachana.format.Tones;
import com.ash.drishtiplatform.rachana.model.Column;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.PanelKind;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Binds one panel of an effective layout to a document, producing formatted, toned {@link PanelView}s.
 * Stateless and thread-safe; a failure in one panel becomes that panel's error, never the view's.
 */
public final class Binder {

    private final ElCompiler el;
    private final Formats formats;
    private final LinkResolver catalog;
    private final BindHooks hooks;
    private final ChartBinder charts;
    private final PivotBinder pivots;
    private final MapBinder maps;
    private final DatasetBinder datasets;
    private final MoreKinds more;
    private final Level14Kinds level14;
    private final PanelLimits limits;

    /** The expression compiler. */
    ElCompiler el() {
        return el;
    }

    /** The limits panels are drawn with. */
    public PanelLimits limits() {
        return limits;
    }

    /** What the host plugged in. */
    public BindHooks hooks() {
        return hooks;
    }

    /** Core alone: no kinds, no profile panels, no pivot engine. */
    public Binder(ElCompiler el, Formats formats) {
        this(el, formats, BindHooks.core(), PivotEngine.NONE);
    }

    /** With a host's hooks and pivot engine. */
    public Binder(ElCompiler el, Formats formats, BindHooks hooks, PivotEngine pivotEngine) {
        this.el = el;
        this.formats = formats;
        this.hooks = hooks == null ? BindHooks.core() : hooks;
        this.catalog = this.hooks.links();
        this.limits = this.hooks.limits();
        this.charts = new ChartBinder(this, formats, catalog, limits, pivotEngine == null ? PivotEngine.NONE : pivotEngine);
        this.pivots = new PivotBinder(el, catalog, this, this.hooks.pivot(), this.hooks.labels());
        this.maps = new MapBinder(el);
        this.datasets = new DatasetBinder(this);
        this.more = new MoreKinds(this, formats);
        this.level14 = new Level14Kinds(this);
    }

    /**
     * A table's or ladder's rows as raw values of its pivot's fields, for Pivot (the pivot screen) (every row up to
     * {@link PivotLimits#maxRecords()}, whatever the table's {@code limit}).
     *
     * @throws IllegalArgumentException when the panel offers no pivot
     */
    public PivotBinder.Records records(Panel p, BindContext c) {
        return pivots.records(p, sourced(p, c));
    }

    /** A panel with {@code load: visible} in a build that does not name it: its place and title, no data (a bind that names it fills it). */
    public PanelView lazy(Panel p, BindContext c) {
        String title;
        try {
            title = p.title() == null ? null : el.template(p.title()).render(c.eval());
        } catch (RuntimeException | StackOverflowError e) {
            if (com.ash.drishtiplatform.rachana.el.ElBudget.is(e)) {
                return overBudget(p, c, (RuntimeException) e);           // the budget fails this panel, never the view (SPEC 4.12 B5)
            }
            title = p.title();
        }
        PanelView v = new PanelView(p.id(), p.kind().id(), title, codeOf(p, c), p.key(), area(p), p.infer(), c.layout().explanations().get(p.id()), null, null,
                false, p.span().orElse(null), p.height().orElse(null)).withLoad("visible");
        return "multi".equals(p.options().get("select")) ? v.withSelect("multi") : v;
    }

    /**
     * A panel whose {@code when} or title went over its counted budget (SPEC 4.12 B5): its place with the budget's error, as any panel
     * whose expressions fail; one panel never takes the view down.
     */
    public PanelView overBudget(Panel p, BindContext c, RuntimeException e) {
        return new PanelView(p.id(), p.kind().id(), p.title(), codeOf(p, c), p.key(), area(p), p.infer(), c.layout().explanations().get(p.id()), null,
                String.valueOf(e.getMessage()), true, p.span().orElse(null), p.height().orElse(null));
    }

    /** One panel bound to its data. A failure stays inside the panel (state {@code error}); the page is not lost. */
    public PanelView bind(Panel p, BindContext c) {
        String title;
        RuntimeException overBudget = null;
        try {
            title = p.title() == null ? null : el.template(p.title()).render(c.eval());
        } catch (RuntimeException | StackOverflowError e) {
            overBudget = com.ash.drishtiplatform.rachana.el.ElBudget.is(e) ? (RuntimeException) e : null;   // the budget fails the panel below (SPEC 4.12 B5)
            title = p.title();   // a title that cannot be rendered from this document shows as written
        }
        String explanation = c.layout().explanations().get(p.id());
        String shown = title;
        BindContext given = c;
        try {
            if (overBudget != null) {
                throw overBudget;                                          // the panel's error, never a title as written
            }
            // the stack guard: a starved host thread binds the panel again on one with the stack the depth bound needs
            return com.ash.drishtiplatform.rachana.internal.Deep.call(() -> panel(p, given, shown, explanation), () -> {
                throw new StackOverflowError();
            });
        } catch (SourceDeniedException e) {
            return new PanelView(p.id(), p.kind().id(), title, codeOf(p, given), p.key(), area(p), p.infer(), explanation, null, null, true,
                    p.span().orElse(null), p.height().orElse(null), "no access to " + e.kind());
        } catch (RuntimeException | StackOverflowError e) {
            // one panel whose data does not fit its Sutra must never take the view down; nor one whose expressions
            // are too deep to evaluate (bounded at load by the expression depth limit, so only if lifted)
            String error = e instanceof StackOverflowError ? RachanaCode.EL_EVAL.code() + " an expression of this panel is nested too "
                    + "deeply to evaluate (the expression depth limit)" : String.valueOf(e.getMessage());
            return new PanelView(p.id(), p.kind().id(), title, codeOf(p, given), p.key(), area(p), p.infer(), explanation, null,
                    error, true, p.span().orElse(null), p.height().orElse(null));
        }
    }

    /** One panel's view: its data bound from the document (the caller turns a failure into the panel's error). */
    private PanelView panel(Panel p, BindContext c, String title, String explanation) {
        c = p.kind() == PanelKind.LINE ? c : sourced(p, c);   // a line names its source in its data itself
        PanelData data = switch (p.kind()) {
            case KV -> kv(p, c);
            case TABLE, LADDER -> table(p, c);
            case TABS -> tabs(p, c);
            case LINE -> line(p, c);
            case AREA -> area(p, c);
            case HBAR -> bars(p, c);
            case LINKS, PROVENANCE -> profilePanel(p, c);
            case STATUS -> status(p, c);
            case MARKDOWN -> new PanelData.Text(el.template(p.option("text").orElse("")).render(c.eval()));
            case GAUGE -> gauge(p, c);
            case SURFACE -> surface(p, c);
            case WATERFALL -> charts.waterfall(p, c);
            case HISTOGRAM -> charts.histogram(p, c);
            case SCATTER -> charts.scatter(p, c);
            case CANDLESTICK -> charts.candlestick(p, c);
            case GRAPH -> charts.graph(p, c);
            case TIMELINE -> charts.timeline(p, c);
            case PIVOT -> charts.pivot(p, c);
            case METRIC -> metric(p, c);
            case MAP -> maps.map(p, c);
            case TREEMAP -> more.treemap(p, c);                           // language 1.2
            case BULLET -> more.bullet(p, c);
            case GRID, TREE, CHART, LIVE, SPANS, SEQUENCE, THREAD, BOARD -> datasets.bind(p, c);          // language 1.1 (1.2: live): the rows go into the view's datasets
            case FORM -> form(p, c);
            case FLOW -> FlowBinder.bind(this, p, c);                                      // language 1.2: a standalone form
            case GROUP -> level14.group(p, c);                             // language 1.4 (SPEC 2.11): nesting, documents, pictures, states
            case PROSE -> level14.prose(p, c);
            case IMAGE -> level14.image(p, c);
            case ALERT -> level14.alert(p, c);
            case HOST -> level14.host(p, c);                               // a module's own kind (SPEC 2.11.14)
            case PROGRESS -> ProgressBinder.bind(this, p, c);              // language 1.13 (SPEC 2.21.2): the runs of a job
        };
        boolean empty = DatasetBinder.reads(p.kind()) ? DatasetBinder.empty(data, c) : com.ash.drishtiplatform.rachana.view.Emptiness.of(data);
        PanelView v = new PanelView(p.id(), p.kind().id(), title, codeOf(p, c), p.key(), area(p), p.infer() || explanation != null,
                explanation, data, null, empty, p.span().orElse(null), p.height().orElse(null));
        v = "multi".equals(p.options().get("select")) ? v.withSelect("multi") : v;                // contract 1.4: several rows may be selected
        v = "visible".equals(p.options().get("load")) ? v.withLoad("visible") : v;                // named by this request: the data is here
        String icon = p.kind() == PanelKind.ALERT ? null : Level14Kinds.icon(p.options().get("icon"), c.eval(), this);
        v = icon != null ? v.withIcon(icon) : v;   // contract 1.5: the header's icon
        if (p.options().get("landmark") instanceof Map<?, ?> lm) {          // contract 1.5, SPEC 2.11.22: a named landmark; the label a template over the panel's context
            Map<String, Object> landmark = new java.util.LinkedHashMap<>();
            landmark.put("role", lm.get("role"));
            landmark.put("label", landmarkLabel(String.valueOf(lm.get("label")), c));
            v = v.withLandmark(landmark);
        }
        if (p.options().get(com.ash.drishtiplatform.rachana.model.Interact.KEY) instanceof Map<?, ?> in) {   // contract 1.7, SPEC 2.15: how the panel joins linked brushing
            Map<String, Object> interact = new java.util.LinkedHashMap<>();
            in.forEach((k, val) -> interact.put(String.valueOf(k), val));
            v = v.withInteract(interact);
        }
        if (p.options().get(com.ash.drishtiplatform.rachana.model.Interact.CLOCK) instanceof String clock) {   // contract 1.7, SPEC 2.15: the page clock its table follows
            v = v.withAsOf(clock);
        }
        if (p.options().get(com.ash.drishtiplatform.rachana.model.Interact.ENTRY) instanceof String entry) {   // contract 1.7: the entry the panel's rows come from (R6)
            v = v.withEntry(entry);
        }
        v = gestures(p, c, v);                                               // contract 1.13, SPEC 2.21.9: drag and drop
        if (v.data() instanceof PanelData.Table t) {                        // contract 1.5, SPEC 2.11.22: the caption and the declared row actions
            boolean declared = p.options().containsKey(com.ash.drishtiplatform.rachana.model.Effects.ROW_ACTIONS) && !t.rowsHaveActions();   // a row with actions shows the header itself
            String caption = p.option("caption").isPresent() ? landmarkLabel(p.option("caption").get(), c) : null;
            v = declared || caption != null ? v.withData(t.withDeclared(caption, declared)) : v;
        }
        return p.options().containsKey(com.ash.drishtiplatform.rachana.model.Effects.ACTIONS) ? v.withActions(actions(p, c.eval())) : v;
    }

    /**
     * The code at the heading's right (SPEC 2.11.22): at level 1.4 a template over the panel's context (a count: {@code "${count($.items)}"}), the
     * words as written when it cannot be rendered; below 1.4, as written.
     */
    private String codeOf(Panel p, BindContext c) {
        if (p.code() == null || !p.code().contains("${") || !is14(p, c)) {
            return p.code();
        }
        try {
            return Values.text(el.template(p.code()).render(c.eval()));
        } catch (RuntimeException e) {
            com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
            return p.code();
        }
    }

    /** A template of the screen (a landmark's label, a table's caption) rendered over the panel's context; the words as written when they cannot be rendered. */
    private String landmarkLabel(String template, BindContext c) {
        try {
            return Values.text(el.template(template).render(c.eval()));
        } catch (RuntimeException e) {
            com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
            return template;
        }
    }

    private static String area(Panel p) {
        return CoreText.lower(p.area().name());
    }

    // ---- values -------------------------------------------------------------------------------

    Object eval(String expr, EvalContext ctx) {
        return el.compile(expr).eval(ctx);
    }

    /** The expression compiled by Rachana (cached): the one parser every caller uses. */
    com.ash.drishtiplatform.rachana.el.Expr compile(String expr) {
        return el.compile(expr);
    }

    /** A formatted, toned cell for {@code value}; links become navigable. */
    public Cell cell(String label, Object value, String fmt, String tone, boolean emphasis, String path) {
        Object v = Values.placed(value);
        if (v instanceof Link l) {
            return new Cell(label, l.display(), null, linkView(l), emphasis, path);
        }
        Cell cell = new Cell(label, formats.format(fmt, v), Tones.resolve(tone, v), null, emphasis, path);
        if (value instanceof Node n && n.isMasked() && n.maskReason() != null) {             // contract 1.3: why
            MaskUse.note();
            return cell.withMasked(new com.ash.drishtiplatform.rachana.view.ViewModel.Masked(n.maskReason()));
        }
        return cell;
    }

    /** One table cell of a row: the value, its text by the column's format and its tone; {@code path} is where it sits in the view. */
    public Cell cell(Column col, EvalContext ctx, String path) {
        Expr e = el.compile(col.bind());
        Object v = e.eval(ctx);
        String tone = col.tone() != null && col.tone().contains("${") ? rendered(col.tone(), ctx) : col.tone();   // only at 1.4 (columns14)
        Cell cell = cell(col.label(), v, col.fmt(), tone, false, path);
        if ((col.link() || namesAnId(col.bind())) && cell.link() == null && !Values.isNull(v)) {
            String id = Values.text(v);
            cell = new Cell(cell.label(), cell.text(), cell.tone(), catalog.kindOf(id).map(k -> linkView(k, id)).orElse(null), false, path);
        }
        if (col.route() != null && cell.text() != null && !cell.text().isEmpty()) {          // level 1.4 (SPEC 2.11.8): the text opens a page of the host
            cell = cell.withRoute(Level14Kinds.route(col.route(), ctx, this));
        }
        return col.sub() == null ? cell : cell.withSub(rendered(col.sub(), ctx));   // level 1.4 (SPEC 2.11.11): the cell's second line
    }

    /** Whether a panel binds with the meaning of level 1.4: a Sutra of 1.4 or later, and not a panel a lower-level fragment brought. */
    static boolean is14(Panel p, BindContext c) {
        return c != null && c.level() != null && com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(c.level(), "1.4")
                && !(p.options().get(com.ash.drishtiplatform.rachana.parse.SutraBlocks.PANEL_LEVEL) instanceof String own
                && !com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(own, "1.4"));
    }

    /**
     * The columns of a panel as they bind (SPEC 2.11.18 item 5): at level 1.4 a label written as a template is rendered in the screen's
     * context and a tone written as a template is kept, rendered per row ({@link #cell(Column, EvalContext, String)}); below 1.4 both are
     * as they were (a label as written, a templated tone no tone).
     */
    List<Column> columns14(List<Column> cols, Panel p, BindContext c) {
        if (cols.stream().noneMatch(x -> x.label() != null && x.label().contains("${") || x.tone() != null && x.tone().contains("${"))) {
            return cols;
        }
        boolean l14 = is14(p, c);
        return cols.stream().map(x -> new Column(l14 && x.label() != null && x.label().contains("${") ? rendered(x.label(), c.eval()) : x.label(), x.bind(),
                x.fmt(), x.tone() != null && x.tone().contains("${") && !l14 ? null : x.tone(), x.total(), x.link(), x.sub(), x.route(), x.bar(), x.heat(), x.icon(), x.gw())).toList();
    }

    /** A label or a tone of a figure or a record at level 1.4 written as a template, rendered in {@code ctx}; otherwise as written. */
    private String text14(String s, EvalContext ctx, Panel p, BindContext c) {
        if (s == null || !s.contains("${")) {
            return s;
        }
        return is14(p, c) ? rendered(s, ctx) : s;
    }

    /**
     * A column bound to an identifier field ({@code @.TRADE_ID}, {@code $.counterpartyId}, {@code @.bookRef}) links its
     * value when the value is an id a pack recognises, without {@code link: true}: an id in a table opens its entity.
     */
    static boolean namesAnId(String bind) {
        if (bind == null || !bind.matches("[@$](\\.[A-Za-z_][A-Za-z0-9_]*|\\[\\d+\\])+")) {
            return false;
        }
        String last = bind.substring(bind.lastIndexOf('.') + 1);
        return last.length() > 3 && (last.endsWith("_ID") || last.endsWith("_REF"))      // UPPER_SNAKE: $.COUNTERPARTY_ID, @.BOOK_REF
                || last.length() > 2 && (last.endsWith("Id") || last.endsWith("Ref") || last.endsWith("_id"));
    }

    /** The view of a link, its kind taken from the catalogue when the link names none; null when no kind is known for the id. */
    public LinkView linkView(Link l) {
        String kind = l.kind() != null ? l.kind() : catalog.kindOf(l.id()).orElse(null);
        return kind == null ? null : linkView(kind, l.id());
    }

    /** The view of a link to an entity of a known kind. */
    public LinkView linkView(String kind, String id) {
        return new LinkView(kind, id, catalog.codeFor(kind));
    }

    /** The first document path an expression reads, used to address live patches. */
    public String pathOf(String expr) {
        String[] first = {null};
        el.compile(expr).paths(p -> {
            if (first[0] == null && !"$".equals(p)) {
                first[0] = p;
            }
        });
        return first[0];
    }

    /**
     * The rows of {@code all} the panel's {@code where} keeps ({@code where: "within(@.payDate, ctl.when)"}, with {@code @} the row):
     * the indexes in {@code all}, or null when the panel has no {@code where}. A row whose condition is masked or fails is left out.
     */
    public int[] originals(Panel p, Node all, EvalContext ctx) {
        if (!(p.options().get(Panel.WHERE) instanceof String where) || where.isBlank()) {
            return null;
        }
        Expr cond = el.compile(where);
        int[] kept = new int[all.size()];
        int n = 0;
        for (int i = 0; i < all.size(); i++) {
            boolean ok;
            try {
                ok = Values.truthy(cond.eval(ctx.withRow(all.get(i), i)));
            } catch (RuntimeException e) {
                com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
                ok = false;
            }
            if (ok) {
                kept[n++] = i;
            }
        }
        return java.util.Arrays.copyOf(kept, n);
    }

    static Node keep(Node all, int[] origin) {
        List<Node> kept = new ArrayList<>(origin.length);
        for (int i : origin) {
            kept.add(all.get(i));
        }
        return Node.list(kept);
    }

    /** {@code rows} with the panel's {@code where} applied (see {@link #originals}). */
    Node where(Panel p, Node rows, EvalContext ctx) {
        int[] origin = originals(p, rows, ctx);
        return origin == null ? rows : keep(rows, origin);
    }

    /** The table's {@code limit}: a number, or an expression ({@code ctl.top} of a top-n control); no limit when it reads as nothing. */
    private int limitOf(Panel p, EvalContext ctx) {
        Object l = p.options().get("limit");
        if (l instanceof Number n) {
            return n.intValue();
        }
        if (l instanceof String s) {
            try {
                double d = Values.number(eval(s, ctx));
                return Double.isNaN(d) || d < 1 ? Integer.MAX_VALUE : (int) Math.min(d, Integer.MAX_VALUE);
            } catch (RuntimeException e) {
                com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
                return Integer.MAX_VALUE;
            }
        }
        return Integer.MAX_VALUE;
    }

    /** The row field a click on the panel's rows sets in a control ({@code on-select}: {@code field}, else the control's id), or null. */
    private static String pickField(Panel p) {
        if (p.options().get(Panel.ON_SELECT) instanceof Map<?, ?> m && m.get("by") instanceof String by) {
            return m.get("field") instanceof String f ? f : by;
        }
        return null;
    }

    /**
     * What a click writes into the screen's state (level 1.2, I1): each {@code set: { state, to }} evaluated with {@code @} the clicked row,
     * as its state's type, in order; the effects stop at the first whose value fails or does not fit its type. Null when the panel writes
     * no state.
     */
    Map<String, Object> sets(List<com.ash.drishtiplatform.rachana.model.Effects.SetState> sets, EvalContext rc) {
        if (sets.isEmpty()) {
            return null;
        }
        Map<String, String> types = com.ash.drishtiplatform.rachana.el.Declarations.inForce().states();
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        for (com.ash.drishtiplatform.rachana.model.Effects.SetState st : sets) {
            String type = types.get(st.state());
            if (type == null) {
                continue;
            }
            try {
                out.put(st.state(), com.ash.drishtiplatform.rachana.el.StateTypes.json(com.ash.drishtiplatform.rachana.el.StateTypes.of(type, el.compile(st.to()).eval(rc))));
            } catch (RuntimeException e) {
                com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
                break;                                                     // effects stop at the first that fails (SUTRA_EXPANSION 3.4)
            }
        }
        return out.isEmpty() ? null : out;
    }

    /**
     * The whole effect list a click on one mark runs (level 1.2, I1), when it holds more than plain state writes: {@code {<trigger>: [ effect,
     * ... ]}}, each effect evaluated for the mark ({@code rc}: {@code @} its row): {@code {do: set, state, value}}, {@code {do: toggle,
     * state}}, {@code {do: clear, state}}, {@code {do: notify, text, tone?}}, {@code {do: host, action, with?}} (the host's: Rachana never
     * runs it). An effect whose {@code when} is not true is left out for this mark; the list stops at a {@code set} whose value fails or
     * does not fit its state's type. Null when the trigger's list is plain state writes (then the mark's {@code set} says it) or empty.
     */
    Map<String, Object> on(Panel p, String trigger, EvalContext rc) {
        if (!com.ash.drishtiplatform.rachana.model.Effects.full(p, trigger)) {
            return null;
        }
        List<Map<String, Object>> out = effects(com.ash.drishtiplatform.rachana.model.Effects.list(p, trigger), rc);
        return out.isEmpty() ? null : Map.of(trigger, out);
    }

    /** Whether the lists being bound run when a form is sent (level 1.13: words that read the event are rendered then). */
    private boolean textAtFire;
    /** A template that reads the event (not a field named event of a row or the document). */
    private static final java.util.regex.Pattern READS_EVENT = java.util.regex.Pattern.compile("(?<![A-Za-z0-9_.$@#^])event(?![A-Za-z0-9_])");

    /** The row's key as text on a table or ladder the compiler marked keyed ({@code $rowKey}, level 1.13), or null. */
    private static String rowKey(Panel p, com.ash.drishtiplatform.rachana.api.Node row) {
        if (!(p.options().get(com.ash.drishtiplatform.rachana.parse.Drag113.ROW_KEY) instanceof String field) || row == null) {
            return null;
        }
        com.ash.drishtiplatform.rachana.api.Node v = row.get(field);
        return v == null || v.isMissing() || v.unwrap() == null ? null : String.valueOf(v.unwrap());
    }

    /** The panel's drag and drop (contract 1.13, SPEC 2.21.9): the keys as compiled, and the gesture lists evaluated over the panel. */
    private PanelView gestures(Panel p, BindContext c, PanelView v) {
        Map<String, Object> on = new java.util.LinkedHashMap<>();
        for (String t : com.ash.drishtiplatform.rachana.parse.Drag113.TRIGGERS) {
            List<Map<String, Object>> list = com.ash.drishtiplatform.rachana.model.Effects.list(p, t);
            if (!list.isEmpty()) {
                on.put(t, effects(list, c.eval()));
            }
        }
        Object drag = p.options().get("drag");
        Object drop = p.options().get("drop");
        if (on.isEmpty() && drag == null && drop == null && p.options().get("reorder") == null && p.options().get("reparent") == null) {
            return v;
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> dragView = drag instanceof Map<?, ?> d ? (Map<String, Object>) d : null;
        @SuppressWarnings("unchecked")
        Map<String, Object> dropView = drop instanceof Map<?, ?> d ? (Map<String, Object>) d : null;
        return v.withGestures(Boolean.TRUE.equals(p.options().get("reorder")) ? Boolean.TRUE : null,
                Boolean.TRUE.equals(p.options().get("reparent")) ? Boolean.TRUE : null, dragView, dropView, on);
    }

    /**
     * The effect lists of control {@code control} of {@code s} (level 1.2, I1: {@code change}) for the view, evaluated over the screen
     * ({@code rc}, no row); a value read from the event ({@code event}: the control's new value) is filled in when it fires. Null when
     * it has none.
     */
    public Map<String, Object> controlOn(com.ash.drishtiplatform.rachana.model.Sutra s, String control, EvalContext rc) {
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        for (String t : com.ash.drishtiplatform.rachana.model.Effects.CONTROL_TRIGGERS) {
            List<Map<String, Object>> list = com.ash.drishtiplatform.rachana.model.Effects.control(s, control, t);
            if (!list.isEmpty()) {
                out.put(t, effects(list, rc));
            }
        }
        return out.isEmpty() ? null : out;
    }

    /**
     * The buttons of a panel's {@code actions:} (level 1.2, I1) for the view: {@code {id, label, tone?, confirm?, requires?, effects}}, the
     * label and question rendered and the effects evaluated over the panel's context (no row); null when it has none.
     */
    public List<Map<String, Object>> actions(Panel p, EvalContext rc) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> a : com.ash.drishtiplatform.rachana.model.Effects.actions(p)) {
            Map<String, Object> v = new java.util.LinkedHashMap<>();
            v.put("id", a.get("id"));
            v.put("label", rendered(String.valueOf(a.get("label")), rc));
            if (Level14Kinds.icon(a.get("icon"), rc, this) != null) {        // contract 1.5
                v.put("icon", Level14Kinds.icon(a.get("icon"), rc, this));
            }
            if (a.get("tone") != null) {
                v.put("tone", a.get("tone"));
            }
            if (a.get("confirm") != null) {
                v.put("confirm", a.get("confirm") instanceof String q ? rendered(q, rc) : a.get("confirm"));
            }
            if (a.get("requires") != null) {
                v.put("requires", a.get("requires"));
            }
            if (Boolean.TRUE.equals(a.get("bulk"))) {                       // contract 1.4: acts on the panel's selection
                v.put("bulk", true);
            }
            v.put("effects", effects(com.ash.drishtiplatform.rachana.model.Effects.effectsOf(a), rc));
            out.add(v);
        }
        return out.isEmpty() ? null : out;
    }

    String rendered(String template, EvalContext rc) {
        try {
            return Values.text(el.template(template).render(rc));
        } catch (RuntimeException ex) {
            com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(ex);   // the budget is never swallowed (SPEC 4.12 B5)
            return template;
        }
    }

    /**
     * One effect list evaluated for a mark ({@code rc}): see {@link #on}. A {@code to:} or {@code with:} value written {@code event.<field>}
     * (submit, cancel) is not evaluated: the effect says where the value comes from ({@code event}, {@code withEvent}), filled in when the
     * trigger fires.
     */
    List<Map<String, Object>> effects(List<Map<String, Object>> list, EvalContext rc) {
        Map<String, String> types = com.ash.drishtiplatform.rachana.el.Declarations.inForce().states();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> e : list) {
            if (e.get("when") instanceof String w) {
                Object ok;
                try {
                    ok = el.compile(w).eval(rc);
                } catch (RuntimeException ex) {
                    com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(ex);   // the budget is never swallowed (SPEC 4.12 B5)
                    ok = false;
                }
                if (!Values.truthy(ok)) {
                    continue;
                }
            }
            Map<String, Object> v = new java.util.LinkedHashMap<>();
            String word = e.get("do") instanceof String d ? d : "set";
            v.put("do", word);
            switch (word) {
                case "set" -> {
                    String type = types.get(String.valueOf(e.get("state")));
                    if (type == null) {
                        continue;
                    }
                    String path = com.ash.drishtiplatform.rachana.model.Effects.eventPath(e.get("to"));
                    if (path != null) {
                        v.put("state", e.get("state"));
                        v.put("event", path);                              // filled in when the trigger fires, in the state's type
                        break;
                    }
                    try {
                        v.put("state", e.get("state"));
                        v.put("value", com.ash.drishtiplatform.rachana.el.StateTypes.json(com.ash.drishtiplatform.rachana.el.StateTypes.of(type, el.compile(String.valueOf(e.get("to"))).eval(rc))));
                    } catch (RuntimeException ex) {
                        com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(ex);   // the budget is never swallowed (SPEC 4.12 B5)
                        return out;                                         // effects stop at the first that fails (SUTRA_EXPANSION 3.4)
                    }
                }
                case "toggle", "clear" -> v.put("state", e.get("state"));
                case "open", "close" -> {                                    // level 1.4 (SPEC 2.11.5): an overlay of the screen
                    if (e.get("overlay") != null) {
                        v.put("overlay", e.get("overlay"));
                    }
                }
                case "notify" -> {
                    Object t;
                    try {
                        t = el.template(String.valueOf(e.get("text"))).render(rc);
                    } catch (RuntimeException ex) {
                        com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(ex);   // the budget is never swallowed (SPEC 4.12 B5)
                        t = e.get("text");
                    }
                    v.put("text", Values.text(t));
                    if (textAtFire && READS_EVENT.matcher(String.valueOf(e.get("text"))).find()) {
                        v.put("textEvent", e.get("text"));                   // level 1.13: the words again as written, rendered over the event when it fires
                    }
                    if (e.get("tone") != null) {
                        v.put("tone", e.get("tone"));
                    }
                }
                case "go" -> {                                               // level 1.10 (SPEC 2.18.3.1): the host opens the page
                    if (e.get("app") != null) {
                        v.put("app", e.get("app"));                         // level 1.13 (SPEC 2.21.10): a page of another application
                    }
                    v.put("page", e.get("page"));
                    if (e.get("args") instanceof Map<?, ?> args) {
                        Map<String, Object> a = new java.util.LinkedHashMap<>();
                        Map<String, Object> ae = new java.util.LinkedHashMap<>();
                        args.forEach((k, x) -> {
                            if (com.ash.drishtiplatform.rachana.model.Effects.eventPath(x) != null) {
                                ae.put(String.valueOf(k), com.ash.drishtiplatform.rachana.model.Effects.eventPath(x));
                                return;
                            }
                            Object r = value(String.valueOf(x), rc);
                            if (r != null && !Values.masked(r)) {                 // a masked or failed argument is left out
                                a.put(String.valueOf(k), Values.text(r));
                            }
                        });
                        if (!a.isEmpty()) {
                            v.put("args", a);
                        }
                        if (!ae.isEmpty()) {
                            v.put("withEvent", ae);                         // filled into args when the trigger fires
                        }
                    }
                    if (e.get("target") != null) {
                        v.put("target", e.get("target"));
                    }
                }
                case "submit" -> v.put("panel", e.get("panel"));
                case "refresh" -> {
                    v.put("scope", e.get("scope"));
                    if (e.get("names") != null) {
                        v.put("names", e.get("names"));
                    }
                }
                case "fire" -> {                                             // level 1.10 (SPEC 2.18.3.4): an event of the application
                    v.put("name", e.get("name"));
                    Map<String, Object> pl = new java.util.LinkedHashMap<>();
                    Map<String, Object> pe = new java.util.LinkedHashMap<>();
                    if (e.get("with") instanceof Map<?, ?> with) {
                        with.forEach((k, x) -> {
                            if (com.ash.drishtiplatform.rachana.model.Effects.eventPath(x) != null) {
                                pe.put(String.valueOf(k), com.ash.drishtiplatform.rachana.model.Effects.eventPath(x));
                                return;
                            }
                            Object r = value(String.valueOf(x), rc);
                            pl.put(String.valueOf(k), r == null || Values.masked(r) ? null : r);
                        });
                    }
                    v.put("payload", pl);
                    if (!pe.isEmpty()) {
                        v.put("withEvent", pe);                         // filled into payload when the trigger fires
                    }
                }
                case "export" -> {
                    v.put("panel", e.get("panel"));
                    v.put("format", e.get("format"));
                    if (e.get("name") instanceof String n) {
                        v.put("fileName", rendered(n, rc));
                    }
                }
                case "copy" -> {
                    v.put("text", rendered(String.valueOf(e.get("text")), rc));
                    if (textAtFire && READS_EVENT.matcher(String.valueOf(e.get("text"))).find()) {
                        v.put("textEvent", e.get("text"));                   // level 1.13: rendered over the event when it fires
                    }
                }
                default -> {
                    v.put("action", e.get("action"));
                    if (e.get("with") instanceof Map<?, ?> with) {
                        Map<String, Object> w = new java.util.LinkedHashMap<>();
                        Map<String, Object> we = new java.util.LinkedHashMap<>();
                        with.forEach((k, x) -> {
                            if (x instanceof Map<?, ?> each) {                      // level 1.13 (SPEC 2.21.6): {each, record}, the record's expressions as written
                                w.put(String.valueOf(k), each);
                                return;
                            }
                            if (com.ash.drishtiplatform.rachana.model.Effects.eventPath(x) != null) {
                                we.put(String.valueOf(k), com.ash.drishtiplatform.rachana.model.Effects.eventPath(x));
                                return;
                            }
                            Object r;
                            try {
                                r = Values.simplify(el.compile(String.valueOf(x)).eval(rc));
                            } catch (RuntimeException ex) {
                                com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(ex);   // the budget is never swallowed (SPEC 4.12 B5)
                                r = null;
                            }
                            w.put(String.valueOf(k), r instanceof com.ash.drishtiplatform.rachana.api.Node n ? (n.isMissing() ? null : n.unwrap()) : r);
                        });
                        if (!w.isEmpty() || we.isEmpty()) {
                            v.put("with", w);
                        }
                        if (!we.isEmpty()) {
                            v.put("withEvent", we);                         // name to the event's field, filled in when it fires
                        }
                    }
                    if (e.get("contract") != null) {                         // level 1.10 (SPEC 2.18.9): the host will ask
                        v.put("contract", e.get("contract"));
                    }
                }
            }
            out.add(v);
        }
        return out;
    }

    /** An expression's value for an effect (level 1.10): plain, or null when it fails. */
    private Object value(String x, EvalContext rc) {
        try {
            Object r = Values.simplify(el.compile(x).eval(rc));
            return r instanceof com.ash.drishtiplatform.rachana.api.Node n ? (n.isMissing() ? null : n.isMasked() ? n : n.unwrap()) : r;
        } catch (RuntimeException ex) {
            com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(ex);   // the budget is never swallowed (SPEC 4.12 B5)
            return null;
        }
    }

    private static String pick(Node row, String field) {
        if (field == null) {
            return null;
        }
        Node v = row.get(field);
        return v.isMasked() || v.asText() == null || v.asText().isEmpty() ? null : v.asText();
    }

    private Node node(Object v) {
        return v instanceof Node n ? n : Node.missing();
    }

    // ---- kinds --------------------------------------------------------------------------------

    private PanelData kv(Panel p, BindContext c) {
        EvalContext ctx = c.eval();
        Optional<String> rows = p.option("rows");
        if (rows.isPresent()) {
            ctx = ctx.withRow(eval(rows.get(), c.eval()), 0);
        }
        List<Cell> fields = new ArrayList<>();
        for (Column col : columns14(p.columns(), p, c)) {
            fields.add(cell(col, ctx, rows.isPresent() ? null : pathOf(col.bind())));
        }
        if (p.columns().isEmpty() && rows.isPresent() && ctx.row() instanceof Node o && o.kind() == Node.Kind.OBJECT) {
            // a record read at bind time (a Sutra Next source, $src) that layout inference could not see: its plain fields, in order
            o.fields().forEach((k, v) -> {
                if (!k.startsWith("_") && v.kind() != Node.Kind.OBJECT && v.kind() != Node.Kind.ARRAY) {
                    fields.add(cell(hooks.labels().apply(k), v, null, null, false, null));
                }
            });
        }
        return new PanelData.Fields(fields, oneMark(p), oneSet(p, c), oneOn(p, c));
    }

    /** A figure's or a record's {@code ev} (level 1.2): "0" on a panel that emits on point-click, the panel itself one mark. */
    private static String oneMark(Panel p) {
        return p.wiring().fires(com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK) ? "0" : null;
    }

    /** What a point-click on a figure or a record writes into the screen's state (level 1.2, I1), in the panel's context; null for none. */
    private Map<String, Object> oneSet(Panel p, BindContext c) {
        return sets(com.ash.drishtiplatform.rachana.model.Effects.sets(p, com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK), c.eval());
    }

    /** The whole point-click effect list of a figure or a record, in the panel's context; null when it is plain state writes. */
    private Map<String, Object> oneOn(Panel p, BindContext c) {
        return on(p, com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK, c.eval());
    }

    private PanelData status(Panel p, BindContext c) {
        List<Cell> fields = new ArrayList<>();
        if (p.options().get("fields") instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> m) {
                    String bind = String.valueOf(m.get("bind"));
                    Object v = eval(bind, c.eval());
                    String tone = (String) m.get("tone");               // level 1.4 (SPEC 2.11.18 item 5): label and tone as templates
                    tone = tone != null && tone.contains("${") ? (is14(p, c) ? rendered(tone, c.eval()) : null) : tone;
                    fields.add(cell(text14(String.valueOf(m.get("label")), c.eval(), p, c), v, (String) m.get("fmt"), tone, false, pathOf(bind)));
                }
            }
        }
        return new PanelData.Fields(fields, oneMark(p), oneSet(p, c), oneOn(p, c));
    }

    private PanelData table(Panel p, BindContext c) {
        Node all = node(eval(p.option("rows").orElseThrow(), c.eval()));
        int[] origin = originals(p, all, c.eval());                        // rows left after the panel's where, as indexes in the data
        Node rows = origin == null ? all : keep(all, origin);
        String rowsPath = pathOf(p.option("rows").get());
        int limit = limitOf(p, c.eval());
        String pickField = pickField(p);
        List<Column> cols = columns14(p.columns(), p, c);
        List<String> headers = cols.stream().map(Column::label).toList();
        List<Boolean> numeric = cols.stream().map(col -> col.fmt() != null && !col.fmt().equals("date") && !col.fmt().equals("text")).toList();
        String highlight = p.option("highlight").orElse(null);
        List<PanelData.Row> out = new ArrayList<>();
        double[] totals = new double[cols.size()];
        boolean[] masked = new boolean[cols.size()];          // a column with a masked value is never added up
        String childrenExpr = p.options().get("children") instanceof String ce ? ce : null;   // a tree
        boolean emits = p.wiring().emits().stream().anyMatch(e -> "row-click".equals(e.on()));
        List<com.ash.drishtiplatform.rachana.model.Effects.SetState> rowSets = com.ash.drishtiplatform.rachana.model.Effects.sets(p, "row-click");
        int[] budget = {limits.treeRows()};
        ColumnLooks looks = childrenExpr == null && ColumnLooks.any(cols) ? new ColumnLooks(this, cols) : null;   // level 1.7: bar, heat and icon of the columns
        List<LevelSpec> levels = levelSpecs(p);
        if (!levels.isEmpty()) {
            return drillTable(p, c, rows, origin, rowsPath, limit, cols, headers, numeric, highlight, levels, budget);
        }
        for (int i = 0; i < rows.size(); i++) {
            EvalContext rc = c.eval().withRow(rows.get(i), origin == null ? i : origin[i]);   // #index counts the data's rows, not the shown ones
            for (int k = 0; k < cols.size() && childrenExpr == null; k++) {
                if (cols.get(k).total() && !masked[k]) {
                    Object x = el.compile(cols.get(k).bind()).eval(rc);
                    masked[k] = Values.masked(x);
                    double v = Values.number(x);
                    totals[k] += Double.isNaN(v) ? 0 : v;
                }
            }
            if (i >= limit) {
                continue;
            }
            String rowPath = rowsPath == null ? null : rowsPath + "[" + (origin == null ? i : origin[i]) + "]";
            if (childrenExpr != null) {
                PanelData.Row tree = treeRow(p, cols, rc, rowPath, childrenExpr, highlight, totals, masked, i < limit, 0, budget);
                if (tree != null) {
                    out.add(tree);
                }
                continue;
            }
            List<Cell> cells = new ArrayList<>(cols.size());
            for (Column col : cols) {
                cells.add(cell(col, rc, null));
            }
            if (looks != null) {
                looks.row(rc);
            }
            boolean hl = highlight != null && Values.truthy(eval(highlight, rc));
            out.add(new PanelData.Row(cells, hl, rowPath, null, pick(rows.get(i), pickField), null, null,
                    emits ? String.valueOf(origin == null ? i : origin[i]) : null,     // a click sends the row's place in the data back
                    sets(rowSets, rc),                                                // level 1.2, I1: what a click writes into state
                    on(p, "row-click", rc)).withActions(level14.rowActions(p, rc))   // ... or its whole effect list; level 1.4: the row's actions
                    .withKey(rowKey(p, rows.get(i))));                                // level 1.13 (SPEC 2.21.9): the row's key, for a keyed table
        }
        if (looks != null) {
            out = looks.apply(out);
        }
        PanelData.Row total = null;
        if (p.options().get("totalFrom") instanceof String from) {                         // level 1.7 (SPEC 2.15.9): the row of totals the server wrote
            total = totalFrom(p, c, from, cols);
        } else if (cols.stream().anyMatch(Column::total)) {
            List<Cell> cells = new ArrayList<>();
            for (int k = 0; k < cols.size(); k++) {
                Column col = cols.get(k);
                Object sum = masked[k] ? Values.mask() : Values.normalise(totals[k]);
                cells.add(col.total() ? cell(null, sum, col.fmt(), col.tone(), false, null) : Cell.of(null, ""));
            }
            String label = p.option("totalLabel").orElse("Total");
            int at = firstBlankBefore(cols);
            cells.set(at, Cell.of(null, label));
            total = new PanelData.Row(cells, false, null);
        }
        String more = null;
        if (rows.size() > limit) {
            more = p.option("moreLabel").map(m -> Values.text(eval(m, c.eval()))).orElse((rows.size() - limit) + " more");
        }
        boolean search = !p.option("search").map(String::trim).filter(v -> v.equalsIgnoreCase("false") || v.equalsIgnoreCase("no")).isPresent();
        return new PanelData.Table(headers, numeric, out, total, more, search, pivots.view(p, c.doc() == null ? null : c.doc().ref()).orElse(null),
                childrenExpr == null ? null : ChartBinder.expandLevels(p), null, null, p.option("empty").orElse(null));
    }

    /**
     * The total row from the one row the server wrote ({@code totalFrom}, level 1.7): each column marked {@code total} shows its own figure of that row
     * in its own format (a masked figure stays masked); the other cells are blank and the label sits in the first blank cell before the first figure.
     * No row (the expression gives none, or not an object): no total row.
     */
    private PanelData.Row totalFrom(Panel p, BindContext c, String from, List<Column> cols) {
        Object r = evalOrNull(from, c);
        if (!(r instanceof Node row) || row.kind() != Node.Kind.OBJECT) {
            return null;
        }
        EvalContext rc = c.eval().withRow(row, 0);
        List<Cell> cells = new ArrayList<>();
        for (Column col : cols) {
            cells.add(col.total() ? cell(null, el.compile(col.bind()).eval(rc), col.fmt(), col.tone(), false, null) : Cell.of(null, ""));
        }
        cells.set(firstBlankBefore(cols), Cell.of(null, p.option("totalLabel").orElse("Total")));
        return new PanelData.Row(cells, false, null);
    }

    /** One level of a drill table ({@code levels:}): the rows a row opens to, its title, its breadcrumb name and its columns. */
    record LevelSpec(String rows, String title, String crumb, List<Column> columns) {}

    private static List<LevelSpec> levelSpecs(Panel p) {
        if (!(p.options().get("levels") instanceof List<?> list)) {
            return List.of();
        }
        List<LevelSpec> out = new ArrayList<>();
        for (Object o : list) {
            if (o instanceof Map<?, ?> m && m.get("rows") instanceof String rows) {
                List<Column> cols = new ArrayList<>();
                if (m.get("columns") instanceof List<?> cl) {
                    for (Object x : cl) {
                        if (x instanceof Map<?, ?> cm && cm.get("bind") instanceof String bind) {
                            cols.add(new Column(cm.get("label") == null ? null : String.valueOf(cm.get("label")), bind,
                                    cm.get("fmt") == null ? null : String.valueOf(cm.get("fmt")), cm.get("tone") == null ? null : String.valueOf(cm.get("tone")),
                                    Boolean.TRUE.equals(cm.get("total")), Boolean.TRUE.equals(cm.get("link"))));
                        }
                    }
                }
                out.add(new LevelSpec(rows, m.get("title") == null ? null : String.valueOf(m.get("title")),
                        m.get("crumb") == null ? null : String.valueOf(m.get("crumb")), List.copyOf(cols)));
            }
        }
        return out;
    }

    private static List<Boolean> numericOf(List<Column> cols) {
        return cols.stream().map(col -> col.fmt() != null && !col.fmt().equals("date") && !col.fmt().equals("text")).toList();
    }

    /**
     * A table whose rows drill into deeper levels ({@code levels:}): every row carries its breadcrumb name, the rows it opens to
     * (bound with that level's columns, {@code @} the row of the level above) and their total row; the first level keeps the
     * table's own where, limit, highlight and total. Bounded like a tree by {@link PanelLimits#treeRows()}.
     */
    private PanelData drillTable(Panel p, BindContext c, Node rows, int[] origin, String rowsPath, int limit, List<Column> cols,
            List<String> headers, List<Boolean> numeric, String highlight, List<LevelSpec> levels, int[] budget) {
        String crumb = p.option("crumb").orElse(null);
        List<PanelData.Row> out = new ArrayList<>();
        List<EvalContext> shown = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            EvalContext rc = c.eval().withRow(rows.get(i), origin == null ? i : origin[i]);
            shown.add(rc);
            if (i >= limit) {
                continue;
            }
            String rowPath = rowsPath == null ? null : rowsPath + "[" + (origin == null ? i : origin[i]) + "]";
            boolean hl = highlight != null && Values.truthy(eval(highlight, rc));
            out.add(drillRow(p, cols, crumb, levels, 0, rc, rowPath, hl, budget));
        }
        PanelData.Row total = totalRow(cols, shown, p.option("totalLabel").orElse("Total"));
        String more = rows.size() > limit
                ? p.option("moreLabel").map(m -> Values.text(eval(m, c.eval()))).orElse((rows.size() - limit) + " more") : null;
        List<PanelData.Level> heads = levels.stream().map(l -> new PanelData.Level(l.title(), l.columns().stream().map(Column::label).toList(),
                numericOf(l.columns()))).toList();
        String root = null;
        if (p.option("root").isPresent()) {
            try {
                root = Values.text(Values.simplify(eval(p.option("root").get(), c.eval())));
            } catch (RuntimeException e) {
                com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
                root = null;                                  // a breadcrumb that cannot be read starts at the panel's title
            }
        }
        boolean search = !p.option("search").map(String::trim).filter(v -> v.equalsIgnoreCase("false") || v.equalsIgnoreCase("no")).isPresent();
        return new PanelData.Table(headers, numeric, out, total, more, search, null, null, heads, root, p.option("empty").orElse(null));
    }

    private PanelData.Row drillRow(Panel p, List<Column> cols, String crumbExpr, List<LevelSpec> levels, int depth, EvalContext rc, String path,
            boolean highlight, int[] budget) {
        List<Cell> cells = new ArrayList<>(cols.size());
        for (Column col : cols) {
            cells.add(cell(col, rc, null));
        }
        String crumb;
        try {
            crumb = Values.text(Values.simplify(eval(crumbExpr == null ? "'#' + (#index + 1)" : crumbExpr, rc)));
        } catch (RuntimeException e) {
            com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
            crumb = "#" + (rc.index() + 1);
        }
        List<PanelData.Row> kids = new ArrayList<>();
        PanelData.Row kidsTotal = null;
        if (depth < levels.size()) {
            LevelSpec level = levels.get(depth);
            Node under = node(eval(level.rows(), rc));
            boolean single = under.kind() == Node.Kind.OBJECT;
            List<EvalContext> contexts = new ArrayList<>();
            for (int j = 0; j < (single ? 1 : under.size()) && budget[0] > 0; j++) {
                Node kid = single ? under : under.get(j);
                if (kid.kind() != Node.Kind.OBJECT) {
                    continue;
                }
                budget[0]--;
                EvalContext kc = rc.withRow(kid, j);
                contexts.add(kc);
                kids.add(drillRow(p, level.columns(), level.crumb(), levels, depth + 1, kc, null, false, budget));
            }
            kidsTotal = totalRow(level.columns(), contexts, "Total");
        }
        return new PanelData.Row(cells, highlight, path, kids, null, crumb, kidsTotal, null,   // level 1.2, I1: @ the row at its level
                sets(com.ash.drishtiplatform.rachana.model.Effects.sets(p, "row-click"), rc), on(p, "row-click", rc)).withActions(level14.rowActions(p, rc));
    }

    /** The total row of {@code total: true} columns over these rows; null when no column is totalled. A masked value is never added up. */
    private PanelData.Row totalRow(List<Column> cols, List<EvalContext> rows, String label) {
        if (cols.stream().noneMatch(Column::total)) {
            return null;
        }
        List<Cell> cells = new ArrayList<>();
        for (Column col : cols) {
            if (!col.total()) {
                cells.add(Cell.of(null, ""));
                continue;
            }
            double sum = 0;
            boolean masked = false;
            for (EvalContext rc : rows) {
                Object x = el.compile(col.bind()).eval(rc);
                if (Values.masked(x)) {
                    masked = true;
                    break;
                }
                double v = Values.number(x);
                sum += Double.isNaN(v) ? 0 : v;
            }
            cells.add(cell(null, masked ? Values.mask() : Values.normalise(sum), col.fmt(), col.tone(), false, null));
        }
        cells.set(firstBlankBefore(cols), Cell.of(null, label));
        return new PanelData.Row(cells, false, null);
    }

    /**
     * One row of a table or ladder with {@code children}, and the rows nested under it (the expression is evaluated for each,
     * with {@code @} the row). A {@code total: true} column adds up the rows that have no children; a masked value is never
     * added up. {@code emit} false walks the row for the totals only (a row beyond the table's {@code limit}).
     *
     * @param budget rows left to build in all (at the front), so a deep or cyclic document stays bounded
     * @return the row, or null when {@code emit} is false
     */
    private PanelData.Row treeRow(Panel p, List<Column> cols, EvalContext rc, String path, String childrenExpr, String highlight, double[] totals,
            boolean[] masked, boolean emit, int depth, int[] budget) {
        List<PanelData.Row> sub = new ArrayList<>();
        Node kids = depth < limits.treeDepth() ? node(eval(childrenExpr, rc)) : Node.missing();
        int walked = 0;
        // children are records: one object is one child; scalars and nulls in a list are not rows
        boolean single = kids.kind() == Node.Kind.OBJECT;
        for (int j = 0; j < (single ? 1 : kids.size()) && budget[0] > 0; j++) {
            Node kid = single ? kids : kids.get(j);
            if (kid.kind() != Node.Kind.OBJECT) {
                continue;
            }
            budget[0]--;
            walked++;
            PanelData.Row child = treeRow(p, cols, rc.withRow(kid, j), null, childrenExpr, highlight, totals, masked, emit, depth + 1, budget);
            if (child != null) {
                sub.add(child);
            }
        }
        if (walked == 0) {                                    // a leaf: the only rows a total adds up
            for (int k = 0; k < cols.size(); k++) {
                if (cols.get(k).total() && !masked[k]) {
                    Object x = el.compile(cols.get(k).bind()).eval(rc);
                    masked[k] = Values.masked(x);
                    double v = Values.number(x);
                    totals[k] += Double.isNaN(v) ? 0 : v;
                }
            }
        }
        if (!emit) {
            return null;
        }
        List<Cell> cells = new ArrayList<>(cols.size());
        for (Column col : cols) {
            cells.add(cell(col, rc, null));
        }
        boolean hl = highlight != null && Values.truthy(eval(highlight, rc));
        return new PanelData.Row(cells, hl, path, sub, null, null, null, null,     // level 1.2, I1: a click on any node writes state, @ the node
                sets(com.ash.drishtiplatform.rachana.model.Effects.sets(p, "row-click"), rc), on(p, "row-click", rc)).withActions(level14.rowActions(p, rc));
    }

    /** Where the total label goes: the column just before the first totalled column, else the first. */
    private static int firstBlankBefore(List<Column> cols) {
        for (int k = 0; k < cols.size(); k++) {
            if (cols.get(k).total()) {
                return Math.max(0, k - 1);
            }
        }
        return 0;
    }

    /** Whether a panel is in the view: no {@code when}, or its {@code when} is true for the document (a failing one hides it). */
    public boolean shown(Panel p, EvalContext c) {
        return p.option(Panel.WHEN).map(w -> {
            try {
                return Values.truthy(eval(w, c));
            } catch (RuntimeException e) {
                com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
                return false;
            }
        }).orElse(true);
    }

    private PanelData tabs(Panel p, BindContext c) {
        Node each = node(eval(p.option("each").orElseThrow(), c.eval()));
        String tabTitle = p.option("tabTitle").orElse("'#' + (#index + 1)");
        List<PanelData.Tab> tabs = new ArrayList<>();
        for (int i = 0; i < each.size(); i++) {
            EvalContext rc = c.eval().withRow(each.get(i), i);
            List<Cell> fields = new ArrayList<>();
            if (p.body() != null) {
                for (Column col : columns14(p.body().columns(), p, c)) {
                    fields.add(cell(col, rc, null));
                }
            }
            List<PanelView> inside = new ArrayList<>(p.parts().size());
            for (Panel part : p.parts()) {
                try {
                    if (shown(part, rc)) {
                        inside.add(bind(part, c.withEval(rc)));   // a panel in a tab reads the tab's element as @
                    }
                } catch (RuntimeException e) {
                    if (!com.ash.drishtiplatform.rachana.el.ElBudget.is(e)) {
                        throw e;
                    }
                    inside.add(overBudget(part, c.withEval(rc), e));   // the part's own `when` went over its budget: that panel, not the tabs
                }
            }
            tabs.add(new PanelData.Tab(Values.text(eval(tabTitle, rc)), fields, inside, Level14Kinds.icon(p.options().get("tabIcon"), rc, this)));   // contract 1.5: a tab's icon
        }
        return new PanelData.Tabs(p.option("layout").orElse("tabs"), tabs);
    }

    /**
     * The context a panel binds against: the view's own, or, when the panel names a linked entity with {@code source},
     * that entity's document (fetched with the view's sources, business date and field masks).
     */
    private BindContext sourced(Panel p, BindContext c) {
        Optional<EntityRef> src = chartSource(p, c.eval());
        if (src.isEmpty()) {
            return c;
        }
        if (c.denied().contains(src.get())) {
            throw new SourceDeniedException(src.get());
        }
        Entity d = c.linked().get(src.get());
        if (d == null && c.pending().contains(src.get())) {
            throw new IllegalStateException("waiting for " + src.get().id());
        }
        // an entity the link names but no source holds (a page per value not built yet, a pack checked before it is deployed): the panel
        // has nothing to show, as a missing branch of the document has; it is not broken
        return new BindContext(c.doc(), c.layout(), el.budgeted(EvalContext.of(d == null ? Node.missing() : d.data(), formats)), c.linked(), c.pending(),
                c.denied(), null, c.host(), c.datasets(), c.level(), c.flows());
    }

    /** The linked entity a panel reads its data from, when it names one with {@code source}. */
    public Optional<EntityRef> chartSource(Panel p, EvalContext ctx) {
        return (p.options().get("source") instanceof String str ? Optional.of(str) : Optional.<String>empty()).map(s -> Values.simplify(eval(s, ctx))).filter(Link.class::isInstance).map(Link.class::cast)
                .map(this::linkView).map(lv -> lv == null ? null : EntityRef.of(lv.kind(), lv.id()));
    }

    private PanelData line(Panel p, BindContext c) {
        EvalContext data = c.eval();
        List<com.ash.drishtiplatform.rachana.model.Effects.SetState> pointSets = com.ash.drishtiplatform.rachana.model.Effects.sets(p, com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK);
        List<Map<String, Object>> marks = new ArrayList<>();
        List<Map<String, Object>> ons = new ArrayList<>();
        boolean full = com.ash.drishtiplatform.rachana.model.Effects.full(p, com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK);
        LinkView source = null;
        Optional<EntityRef> src = chartSource(p, c.eval());
        if (src.isPresent()) {
            if (c.denied().contains(src.get())) {
                throw new SourceDeniedException(src.get());
            }
            Entity d = c.linked().get(src.get());
            if (d == null) {
                throw new IllegalStateException(c.pending().contains(src.get()) ? "waiting for " + src.get().id() : src.get().id() + " not found");
            }
            data = el.budgeted(EvalContext.of(d.data(), formats));
            source = linkView(src.get().kind(), src.get().id());
        }
        List<String> xs = new ArrayList<>();
        List<Double> ys = new ArrayList<>();
        List<String> evs = new ArrayList<>();
        if (p.option("values").isPresent()) {
            // a vector: the y values are a list of numbers (a scenario's rates), the x labels another list (its dates) or the position
            Node values = node(eval(p.option("values").get(), data));
            Optional<String> labelExpr = p.option("labels");
            Node labels = labelExpr.isPresent() ? node(eval(labelExpr.get(), data)) : null;
            for (int i = 0; i < values.size(); i++) {
                ys.add(values.get(i).asDouble());
                xs.add(labels != null && i < labels.size() ? labels.get(i).asText() : String.valueOf(i));
            }
        } else {
            Node all = node(eval(p.option("rows").orElse("points"), data));
            int[] origin = p.wiring().fires(com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK) || !pointSets.isEmpty() || full ? originals(p, all, data) : null;
            Node rows = origin == null ? where(p, all, data) : keep(all, origin);
            String x = p.option("x").orElse("tenor");
            String y = p.option("y").orElse("value");
            for (int i = 0; i < rows.size(); i++) {
                xs.add(rows.get(i).get(x).asText());
                ys.add(rows.get(i).get(y).asDouble());
                if (p.wiring().fires(com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK)) {
                    evs.add(String.valueOf(origin == null ? i : origin[i]));   // level 1.2: each point's row in the data
                }
                if (!pointSets.isEmpty()) {
                    marks.add(sets(pointSets, data.withRow(rows.get(i), origin == null ? i : origin[i])));
                }
                if (full) {
                    ons.add(on(p, com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK, data.withRow(rows.get(i), origin == null ? i : origin[i])));
                }
            }
        }
        List<PanelData.Series> layered = p.options().containsKey("layers") || p.options().containsKey("by")
                ? layers(p, node(eval(p.option("rows").orElse("points"), data)), data, xs, evs, pointSets.isEmpty() ? null : marks) : null;
        if (layered != null) {
            ys.clear();
            layered.get(0).values().forEach(v -> ys.add(v == null ? Double.NaN : v));
        }
        String mark = p.option("mark").map(m -> Values.text(eval(m, c.eval()))).filter(s -> !s.isEmpty()).orElse(null);
        String markText = null;
        if (mark != null && xs.contains(mark)) {
            double v = ys.get(xs.indexOf(mark));
            String unit = p.option("unit").orElse("");
            markText = mark + " point " + formats.format(p.option("fmt").orElse(null), Values.normalise(v))
                    + (unit.isEmpty() || unit.equals("%") ? unit : " " + unit);
        }
        return new PanelData.Chart(xs, layered != null ? layered : List.of(new PanelData.Series(p.title(), ys, "link")), mark, markText, null, null, source,
                p.option("unit").orElse(null), "true".equals(p.option("step").orElse(null)) ? Boolean.TRUE : null, evs.isEmpty() ? null : evs, marks.isEmpty() ? null : marks, ons.isEmpty() ? null : ons);
    }

    /**
     * Level 1.2: the series of a line panel with {@code layers} (wide rows: one series per layer over the same x, each its mark, tone and
     * axis; ev and set per x as a plain line's) or {@code by} (long rows: one series per value of the field in order of appearance, x the
     * values of {@code x} in order of appearance, a series' missing points null, and on a panel that emits on point-click each series' ev
     * beside x). Fills {@code xs} and {@code evs} (the panel's, for layers).
     */
    private List<PanelData.Series> layers(Panel p, Node all, EvalContext data, List<String> xs, List<String> evs, List<Map<String, Object>> marks) {
        xs.clear();
        evs.clear();
        boolean clicks = p.wiring().fires(com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK);
        int[] origin = clicks || marks != null ? originals(p, all, data) : null;
        Node rows = origin == null ? where(p, all, data) : keep(all, origin);
        String x = p.option("x").orElse("tenor");
        List<PanelData.Series> out = new ArrayList<>();
        if (p.options().get("layers") instanceof List<?> list) {
            List<com.ash.drishtiplatform.rachana.model.Effects.SetState> pointSets = com.ash.drishtiplatform.rachana.model.Effects.sets(p, com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK);
            for (int i = 0; i < rows.size(); i++) {
                xs.add(rows.get(i).get(x).asText());
                if (clicks) {
                    evs.add(String.valueOf(origin == null ? i : origin[i]));
                }
                if (marks != null) {
                    marks.add(sets(pointSets, data.withRow(rows.get(i), origin == null ? i : origin[i])));
                }
            }
            for (Object o : list) {
                Map<?, ?> m = (Map<?, ?>) o;
                String field = String.valueOf(m.get("y"));
                List<Double> values = new ArrayList<>();
                for (int i = 0; i < rows.size(); i++) {
                    values.add(number(rows.get(i).get(field)));
                }
                out.add(new PanelData.Series(m.get("label") instanceof String l ? l : field, values, m.get("tone") instanceof String t ? t : null,
                        m.get("mark") instanceof String k && !"line".equals(k) ? k : null, "right".equals(m.get("axis")) ? "right" : null, null));
            }
            return out;
        }
        if (marks != null) {
            throw new IllegalArgumentException("RCH-2057 a line split by a field writes no state on point-click (its points are of several series); emit an event");
        }
        String by = String.valueOf(p.options().get("by"));
        String y = p.option("y").orElse("value");
        java.util.LinkedHashMap<String, Map<String, Integer>> series = new java.util.LinkedHashMap<>();   // series -> x -> row
        for (int i = 0; i < rows.size(); i++) {
            String sx = rows.get(i).get(x).asText();
            if (!xs.contains(sx)) {
                xs.add(sx);
            }
            String name = rows.get(i).get(by).asText();
            if (!series.containsKey(name) && series.size() == com.ash.drishtiplatform.rachana.model.PanelOptions.MAX_SERIES) {
                throw new IllegalArgumentException("RCH-2029 line panel '" + p.id() + "' splits its rows into more than "
                        + com.ash.drishtiplatform.rachana.model.PanelOptions.MAX_SERIES + " series by " + by);
            }
            series.computeIfAbsent(name, k -> new java.util.LinkedHashMap<>()).putIfAbsent(sx, i);
        }
        int k = 0;
        for (var e : series.entrySet()) {
            List<Double> values = new ArrayList<>();
            List<String> ev = clicks ? new ArrayList<>() : null;
            for (String sx : xs) {
                Integer i = e.getValue().get(sx);
                values.add(i == null ? null : number(rows.get(i).get(y)));
                if (ev != null) {
                    ev.add(i == null ? null : String.valueOf(origin == null ? i : origin[i]));
                }
            }
            out.add(new PanelData.Series(e.getKey(), values, k++ == 0 ? "link" : null, null, null, ev));
        }
        return out.isEmpty() ? List.of(new PanelData.Series(p.title(), List.of(), "link")) : out;
    }

    /** A point's value: a finite number, else null (no point). */
    private static Double number(Node v) {
        double d = v.asDouble();
        return Double.isFinite(d) ? d : null;
    }

    private PanelData area(Panel p, BindContext c) {
        Node all = node(eval(p.option("rows").orElseThrow(), c.eval()));
        boolean clicks = p.wiring().fires(com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK);
        List<com.ash.drishtiplatform.rachana.model.Effects.SetState> pointSets = com.ash.drishtiplatform.rachana.model.Effects.sets(p, com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK);
        List<Map<String, Object>> marks = new ArrayList<>();
        List<Map<String, Object>> ons = new ArrayList<>();
        boolean full = com.ash.drishtiplatform.rachana.model.Effects.full(p, com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK);
        int[] origin = clicks || !pointSets.isEmpty() || full ? originals(p, all, c.eval()) : null;
        Node rows = origin == null ? where(p, all, c.eval()) : keep(all, origin);
        String x = p.option("x").orElse("tenor");
        List<String> xs = new ArrayList<>();
        List<String> evs = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            xs.add(rows.get(i).get(x).asText());
            if (clicks) {
                evs.add(String.valueOf(origin == null ? i : origin[i]));   // level 1.2: each point's row in the data
            }
            if (!pointSets.isEmpty()) {
                marks.add(sets(pointSets, c.eval().withRow(rows.get(i), origin == null ? i : origin[i])));
            }
            if (full) {
                ons.add(on(p, com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK, c.eval().withRow(rows.get(i), origin == null ? i : origin[i])));
            }
        }
        List<PanelData.Series> series = new ArrayList<>();
        if (p.options().get("series") instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> m) {
                    String field = String.valueOf(m.get("value"));
                    List<Double> values = new ArrayList<>();
                    for (int i = 0; i < rows.size(); i++) {
                        values.add(rows.get(i).get(field).asDouble());
                    }
                    series.add(new PanelData.Series(String.valueOf(m.get("label")), values, (String) m.get("tone")));
                }
            }
        }
        Double limit = p.option("limit").map(l -> Values.number(eval(l, c.eval()))).filter(d -> !d.isNaN()).orElse(null);
        return new PanelData.Chart(xs, series, null, null, limit, p.option("limitLabel").orElse(null), null, p.option("unit").orElse(null), null,
                evs.isEmpty() ? null : evs, marks.isEmpty() ? null : marks, ons.isEmpty() ? null : ons);
    }

    private PanelData bars(Panel p, BindContext c) {
        Node all = node(eval(p.option("rows").orElseThrow(), c.eval()));
        int[] origin = originals(p, all, c.eval());
        Node rows = origin == null ? all : keep(all, origin);
        boolean emits = p.wiring().emits().stream().anyMatch(e -> "bar-click".equals(e.on()));
        List<com.ash.drishtiplatform.rachana.model.Effects.SetState> barSets = com.ash.drishtiplatform.rachana.model.Effects.sets(p, "bar-click");
        String label = p.option("label").orElse("label");
        String value = p.option("value").orElse("value");
        String fmt = p.option("fmt").orElse(null);
        String tone = p.option("tone").orElse(null);
        List<PanelData.Bar> bars = new ArrayList<>();
        double total = 0;
        for (int i = 0; i < rows.size(); i++) {
            Node r = rows.get(i);
            double v = Values.number(r.get(value));
            if (!Double.isFinite(v)) {
                continue;   // a row without a usable number is not a bar
            }
            total += v;
            bars.add(new PanelData.Bar(r.get(label).asText(), v, formats.format(fmt, Values.normalise(v)),
                    tone == null ? (v < 0 ? "neg" : "pos") : Tones.resolve(tone, v), emits ? String.valueOf(origin == null ? i : origin[i]) : null,
                    barSets.isEmpty() ? null : sets(barSets, c.eval().withRow(r, origin == null ? i : origin[i])),
                    on(p, "bar-click", c.eval().withRow(r, origin == null ? i : origin[i]))));
        }
        String shape = p.option("shape").filter("donut"::equals).orElse(null);
        return new PanelData.Bars(bars, shape, shape == null ? null : formats.format(fmt, Values.normalise(total)));
    }

    /** A panel kind a profile adds ({@code links}, {@code provenance}): its profile's binder, else an error the panel shows. */
    private PanelData profilePanel(Panel p, BindContext c) {
        PanelBinder b = hooks.panels().get(p.kind());
        if (b == null) {
            throw new IllegalStateException("panel kind '" + p.kind().id() + "' needs the profile that adds it");
        }
        return b.bind(p, c, this);
    }

    /**
     * A standalone form (level 1.2): the starting values ({@code initial:} evaluated over the screen's state and controls, then each field's
     * default) and the effect lists of {@code submit} and {@code cancel}, evaluated for the panel (a value read from the submitted form,
     * {@code event}, is filled in when it is sent).
     */
    PanelData form(Panel p, BindContext c) {
        com.ash.drishtiplatform.rachana.model.Form f = p.form().orElseThrow();
        Map<String, Object> values = new java.util.LinkedHashMap<>();
        Map<String, Object> starts = new java.util.LinkedHashMap<>();         // level 1.4 (SPEC 2.11.21): a field's own initial, then the panel's initial over it
        if (p.options().get(com.ash.drishtiplatform.rachana.model.Form.KEY) instanceof Map<?, ?> raw && raw.get("fields") instanceof List<?> fl && c.level() != null
                && com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(c.level(), "1.4")) {   // the Sutra's level, so a fragment of level 1.3 takes it too
            for (Object x : fl) {
                if (x instanceof Map<?, ?> fm && fm.get("initial") != null && fm.get("id") != null && !"password".equals(fm.get("type"))) {
                    starts.put(String.valueOf(fm.get("id")), fm.get("initial"));
                }
            }
        }
        if (p.options().get("initial") instanceof Map<?, ?> initial) {
            initial.forEach((k, x) -> starts.put(String.valueOf(k), x));
        }
        starts.forEach((k, x) -> {
            Object v;
            try {
                v = Values.simplify(el.compile(String.valueOf(x)).eval(c.eval()));
            } catch (RuntimeException ex) {
                com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(ex);   // the budget is never swallowed (SPEC 4.12 B5)
                v = null;
            }
            v = v instanceof Node n ? (n.isMissing() ? null : n.unwrap()) : v;
            if (v != null) {
                values.put(k, v);
            }
        });
        java.util.Set<String> fill = new java.util.LinkedHashSet<>();
        f.fields().forEach(x -> fill.add(x.id()));
        Map<String, Object> start = f.withDefaults(values, fill, c.eval().today() == null ? java.time.LocalDate.now(java.time.ZoneOffset.UTC) : c.eval().today());
        Map<String, Object> ordered = new java.util.LinkedHashMap<>();
        f.fields().forEach(x -> ordered.put(x.id(), "password".equals(x.type()) ? null : start.get(x.id())));   // a secret is never written into a view
        Map<String, Object> on = new java.util.LinkedHashMap<>();
        textAtFire = com.ash.drishtiplatform.rachana.model.AppKeys113.at(c.level());   // level 1.13 (SPEC 2.21.4): words over the event, rendered when it fires
        try {
            for (String t : com.ash.drishtiplatform.rachana.model.Effects.AT_FIRE) {
                Map<String, Object> one = on(p, t, c.eval());
                if (one != null) {
                    on.putAll(one);
                }
            }
        } finally {
            textAtFire = false;
        }
        return new PanelData.FormPanel(ordered, p.option("submitLabel").orElse(null), p.option("cancelLabel").orElse(null), on);
    }

    private PanelData metric(Panel p, BindContext c) {
        String expr = p.option("value").orElseThrow();
        Object v = evalOrNull(expr, c);
        String fmt = p.option("fmt").orElse(null);
        String tone = p.option("tone").orElse(null);                         // level 1.4 (SPEC 2.11.18 item 5): a tone as a template
        tone = tone != null && tone.contains("${") ? (is14(p, c) ? rendered(tone, c.eval()) : null) : tone;
        Cell value = cell(text14(p.option("label").orElse(null), c.eval(), p, c), v, fmt, tone, true, pathOf(expr));
        String icon = p.option("valueIcon").map(x -> iconName(x, c.eval())).orElse(null);                           // level 1.7: an icon beside the figure (Cell.icon of the value)
        if (icon != null) {
            value = value.with17(null, null, icon);
        }
        Cell delta = null;
        Optional<String> dExpr = p.option("delta");
        if (dExpr.isPresent()) {
            Object d = evalOrNull(dExpr.get(), c);
            if (!Values.isNull(d) || Values.masked(d)) {
                String goodWhen = p.option("goodWhen").orElse(null);       // level 1.7 (SPEC 2.15.9): the server turns the sign into ok or bad
                delta = cell(null, d, p.option("deltaFmt").orElse(fmt), goodWhen != null ? goodTone(d, goodWhen) : p.option("deltaTone").orElse("sign"), false, pathOf(dExpr.get()));
            }
        }
        String caption = p.option("caption").map(t -> {
            try {
                return el.template(t).render(c.eval());
            } catch (RuntimeException e) {
                com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
                return t;
            }
        }).orElse(null);
        return new PanelData.Metric(value, delta, p.option("unit").orElse(null), caption, oneMark(p), oneSet(p, c), oneOn(p, c), p.option("spark").map(x -> series(x, c)).orElse(null));
    }

    /** The icon an expression names for the row in scope: a name of {@code icons.yaml}, or none (an unknown name, or an expression the row cannot read). */
    String iconName(String expr, EvalContext rc) {
        try {
            String name = Values.text(Values.simplify(eval(expr, rc)));
            return com.ash.drishtiplatform.rachana.model.Icons.NAMES.contains(name) ? name : null;
        } catch (RuntimeException e) {
            com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
            return null;
        }
    }

    /** The tone word of a change: {@code ok} when it moves the good way, {@code bad} the other, none for no change or a figure that is not a number. */
    private static String goodTone(Object delta, String goodWhen) {
        double d = Values.masked(delta) ? Double.NaN : Values.number(delta);
        if (Double.isNaN(d) || d == 0) {
            return null;
        }
        return (d > 0) == "higher".equals(goodWhen) ? "ok" : "bad";
    }

    /** A metric's {@code spark} (level 1.7): the numbers of the list the expression gives, in order, at most {@code maxPoints}; fewer than two draw no line. */
    private List<Double> series(String expr, BindContext c) {
        Object v = evalOrNull(expr, c);
        if (!(v instanceof Node list) || list.kind() != Node.Kind.ARRAY) {
            return null;
        }
        List<Double> out = new ArrayList<>();
        for (int i = 0; i < list.size() && out.size() < limits.maxPoints(); i++) {
            Node item = list.get(i);
            double d = item.isMasked() ? Double.NaN : Values.number(item);
            if (Double.isFinite(d)) {
                out.add(d);
            }
        }
        return out.size() < 2 ? null : out;
    }

    /** A value a document may lack: it shows as a dash, never as an error. */
    private Object evalOrNull(String expr, BindContext c) {
        try {
            return eval(expr, c.eval());
        } catch (SourceDeniedException e) {
            throw e;
        } catch (RuntimeException e) {
            com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
            return null;
        }
    }

    private PanelData gauge(Panel p, BindContext c) {
        Object value = eval(p.option("value").orElseThrow(), c.eval());
        double v = Values.number(value);
        double max = p.option("max").map(m -> Values.number(eval(m, c.eval()))).filter(Double::isFinite).orElse(1.0);
        Double min = p.option("min").map(m -> Values.number(eval(m, c.eval()))).filter(Double::isFinite).orElse(null);   // level 1.7 (SPEC 2.15.9)
        boolean showValue = "value".equals(p.option("show").orElse("share"));
        String fmt = p.option("fmt").orElse(showValue ? null : "pct0");
        String toneWord = p.option("tone").orElse(null);
        toneWord = toneWord != null && toneWord.contains("${") ? rendered(toneWord, c.eval()) : toneWord;
        if (!Double.isFinite(v)) {
            return new PanelData.Gauge(Double.NaN, max, Values.masked(value) ? Node.MASK : "—", p.option("label").orElse(null), oneMark(p), oneSet(p, c), oneOn(p, c), min,
                    Tones.resolve(toneWord, value));
        }
        double span = max - (min == null ? 0 : min);
        String text = showValue ? formats.format(fmt, Values.normalise(v)) : formats.format(fmt, (v - (min == null ? 0 : min)) / (span == 0 ? 1 : span));
        return new PanelData.Gauge(v, max, text, p.option("label").orElse(null), oneMark(p), oneSet(p, c), oneOn(p, c), min, Tones.resolve(toneWord, v));
    }

    @SuppressWarnings("unchecked")
    private PanelData surface(Panel p, BindContext c) {
        Node rows = where(p, node(eval(p.option("rows").orElseThrow(), c.eval())), c.eval());
        String y = p.option("y").orElseThrow();
        List<Column> cols = p.columns();
        List<String> ys = new ArrayList<>();
        List<List<Double>> z = new ArrayList<>();
        double lo = Double.POSITIVE_INFINITY;
        double hi = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < rows.size(); i++) {
            EvalContext rc = c.eval().withRow(rows.get(i), i);
            Object label = y.startsWith("@") || y.startsWith("$") ? eval(y, rc) : rows.get(i).get(y);
            ys.add(Values.text(Values.simplify(label)));
            List<Double> row = new ArrayList<>(cols.size());
            for (Column col : cols) {
                double v = Values.number(el.compile(col.bind()).eval(rc));
                row.add(Double.isFinite(v) ? v : null);
                if (Double.isFinite(v)) {
                    lo = Math.min(lo, v);
                    hi = Math.max(hi, v);
                }
            }
            z.add(row);
        }
        List<String> xs = cols.stream().map(Column::label).toList();
        List<List<String>> evs = null;
        List<List<Map<String, Object>>> setz = null;
        List<List<Map<String, Object>>> onz = null;
        boolean emits = p.wiring().fires(com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK);
        if (emits || !com.ash.drishtiplatform.rachana.model.Effects.list(p, com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK).isEmpty()) {   // level 1.2: each point a mark, @ {x, y, z}
            evs = new ArrayList<>();
            setz = new ArrayList<>();
            onz = new ArrayList<>();
            for (int i = 0; i < z.size(); i++) {
                List<String> er = new ArrayList<>();
                List<Map<String, Object>> sr = new ArrayList<>();
                List<Map<String, Object>> or = new ArrayList<>();
                for (int k = 0; k < xs.size(); k++) {
                    Double v = z.get(i).get(k);
                    int at = i * xs.size() + k;
                    Object[] m = v == null ? new Object[2] : point(p, surfaceMark(xs.get(k), ys.get(i), v), at, c.eval());
                    er.add(v == null ? null : String.valueOf(at));
                    sr.add((Map<String, Object>) m[0]);
                    or.add((Map<String, Object>) m[1]);
                }
                evs.add(er);
                setz.add(sr);
                onz.add(or);
            }
            if (!emits) {
                evs = null;                                                // ev only on a panel that emits on point-click
            }
            if (setz.stream().allMatch(r -> r.stream().allMatch(java.util.Objects::isNull))) {
                setz = null;
            }
            if (onz.stream().allMatch(r -> r.stream().allMatch(java.util.Objects::isNull))) {
                onz = null;
            }
        }
        return new PanelData.Surface(xs, ys, z, Double.isFinite(lo) ? lo : null,
                Double.isFinite(hi) ? hi : null, p.option("fmt").orElse(null), p.option("unit").orElse(null), p.option("view").orElse("heatmap"),
                evs, setz, onz);
    }

    /** A surface point as a mark's {@code @} (level 1.2): its column's label {@code x}, its row's {@code y} and its value {@code z}. */
    public static Node surfaceMark(String x, String y, Double z) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("x", x);
        m.put("y", y);
        m.put("z", z);
        return Node.of(m);
    }

    /**
     * A pivot cell as a mark's {@code @} (level 1.2): its row's key {@code row} (its {@code path} from the outermost level in a nested
     * pivot), its column's key {@code column} and its figure {@code value}.
     */
    public static Node pivotMark(String row, List<String> path, String column, Double value) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("row", row);
        if (path != null) {
            m.put("path", path);
        }
        m.put("column", column);
        m.put("value", value);
        return Node.of(m);
    }

    /** What a point-click on a mark writes and runs (level 1.2): {set, on}, {@code @} the mark and {@code #index} its place. */
    Object[] point(Panel p, Node mark, int index, EvalContext base) {
        EvalContext rc = base.withRow(mark, index);
        String t = com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK;
        return new Object[] {sets(com.ash.drishtiplatform.rachana.model.Effects.sets(p, t), rc), on(p, t, rc)};
    }

    /** True for panel kinds that consume linked documents while binding. */
    public static boolean needsLinks(PanelKind k) {
        return k == PanelKind.LINE || k == PanelKind.LINKS;
    }
}
