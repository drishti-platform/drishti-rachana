/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.table;

import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.api.Node;
import com.ash.drishtiplatform.rachana.bind.AsOf;
import com.ash.drishtiplatform.rachana.bind.BindHooks;
import com.ash.drishtiplatform.rachana.bind.Entity;
import com.ash.drishtiplatform.rachana.bind.EntityRef;
import com.ash.drishtiplatform.rachana.bind.Masker;
import com.ash.drishtiplatform.rachana.bind.PivotEngine;
import com.ash.drishtiplatform.rachana.bind.TableProvider;
import com.ash.drishtiplatform.rachana.bind.ViewBuilder;
import com.ash.drishtiplatform.rachana.control.BusinessDays;
import com.ash.drishtiplatform.rachana.control.ControlValues;
import com.ash.drishtiplatform.rachana.el.BusinessCalendar;
import com.ash.drishtiplatform.rachana.el.EvalContext;
import com.ash.drishtiplatform.rachana.model.DataEntry;
import com.ash.drishtiplatform.rachana.model.Sutra;
import com.ash.drishtiplatform.rachana.view.Frame;
import com.ash.drishtiplatform.rachana.view.ViewDiff;
import com.ash.drishtiplatform.rachana.view.ViewModel;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One screen kept current from its tables (SPEC 2.4; Data Protocol 8): the Sutra, the host's record, the control values and the rows of
 * each host table it reads, held as {@link KeyedRows}. {@link #view} builds the ViewModel with Core's hooks alone; {@link #patch}
 * applies a keyed patch to a table and answers the ViewModel frames that bring the last view up to date. It is what a runtime that
 * embeds a view runs (the JavaScript bundle's {@code screen*} functions, the conformance {@code patch} kind): one implementation.
 * Not thread-safe; one per open view.
 */
public final class LiveScreen {

    private final Rachana rachana;
    private final Sutra sutra;
    private final LocalDate today;
    private final Object host;
    private final Map<String, Object> ctl = new LinkedHashMap<>();
    private final Map<String, TableSchema> schemas = new LinkedHashMap<>();
    private final Map<String, KeyedRows> tables = new LinkedHashMap<>();
    private final java.util.Set<String> missing = new java.util.LinkedHashSet<>();
    private ViewModel last;
    private long seq;

    /**
     * A screen over one record of a live table.
     * @param host the host's own record (plain values or a node; null: none)
     * @param ctl control values (text; a list for a multi-valued control)
     */
    public LiveScreen(Rachana rachana, Sutra sutra, LocalDate today, Object host, Map<String, ?> ctl) {
        this.rachana = rachana;
        this.sutra = sutra;
        this.today = today == null ? LocalDate.of(2026, 1, 15) : today;
        this.host = host;
        if (ctl != null) {
            this.ctl.putAll(ctl);
        }
    }

    /** The Sutra the screen shows. */
    public Sutra sutra() {
        return sutra;
    }

    private PivotEngine pivots = PivotEngine.NONE;

    /** The host's pivot engine for the screen's pivot panels (default {@link PivotEngine#NONE}: a pivot panel says it has none). */
    private final Map<String, String> args = new LinkedHashMap<>();
    private com.ash.drishtiplatform.rachana.bind.ImageResolver images = com.ash.drishtiplatform.rachana.bind.ImageResolver.NONE;

    /** The page's arguments the request gives (language level 1.4, SPEC 2.11.1): text per argument id (a list's items joined by commas). */
    public LiveScreen args(Map<String, ?> given) {
        args.clear();
        given.forEach((k, v) -> {
            if (v != null) {
                args.put(k, v instanceof List<?> l ? String.join(",", l.stream().map(String::valueOf).toList()) : String.valueOf(v));
            }
        });
        return this;
    }

    /** The host's picture table (language level 1.4, SPEC 2.11.7). */
    public LiveScreen images(com.ash.drishtiplatform.rachana.bind.ImageResolver resolver) {
        this.images = resolver == null ? com.ash.drishtiplatform.rachana.bind.ImageResolver.NONE : resolver;
        return this;
    }

    /** The engine that answers this screen's pivots; returns this screen. */
    public LiveScreen pivots(PivotEngine engine) {
        this.pivots = engine == null ? PivotEngine.NONE : engine;
        return this;
    }

    /**
     * Says the host does not have this table ({@code rdp.table.unknown}, or not among the tables a runner was given): every {@code table}
     * entry that reads it is a failed entry (SPEC 2.4), until the table is handed ({@link #table}).
     */
    public void missing(String name) {
        missing.add(name);
        tables.remove(name);
        schemas.remove(name);
    }

    /** Sets (or replaces) a host table's rows, in their JSON form; the key is the schema's, else the first entry's that reads it. */
    public void table(String name, TableSchema schema, List<Map<String, Object>> rows) {
        missing.remove(name);
        List<String> entryKey = sutra.data().stream().filter(d -> name.equals(d.table())).findFirst().map(DataEntry::key).orElse(List.of());
        TableSchema s = schema == null ? TableSchema.untyped(name, entryKey) : schema;
        int window = s.doc().get("append") instanceof Map<?, ?> a && a.get("window") instanceof Number w ? w.intValue() : 0;
        schemas.put(name, s);
        tables.put(name, new KeyedRows(s.key().isEmpty() ? entryKey : s.key(), rows, window));
    }

    /** The table's rows as held (null when the host has not handed it). */
    public KeyedRows rows(String name) {
        return tables.get(name);
    }

    /** The host tables the screen reads ({@code table} entries), by table name, in the order written. */
    public List<String> tableNames() {
        List<String> out = new ArrayList<>();
        sutra.data().stream().filter(d -> d.form() == DataEntry.Form.TABLE && !out.contains(d.table())).forEach(d -> out.add(d.table()));
        return out;
    }

    private final Map<String, String> state = new LinkedHashMap<>();
    private final Map<String, String> maskReasons = new LinkedHashMap<>();
    private final Map<String, List<ViewModel.Notice>> notices = new LinkedHashMap<>();
    private ViewBuilder.Request.Reading reading;
    private boolean design;
    private String painter;
    private java.util.Set<String> permissions;

    /** The host's mask reasons (contract 1.3): each word with the words people read. */
    public LiveScreen maskReasons(Map<String, String> words) {
        maskReasons.clear();
        maskReasons.putAll(words);
        return this;
    }

    /** The notices on each panel for this reader (contract 1.3), by panel id. */
    public LiveScreen notices(Map<String, List<ViewModel.Notice>> byPanel) {
        notices.clear();
        notices.putAll(byPanel);
        return this;
    }

    /** The point of the data's history the screen reads (contract 1.3): the host's own text for it, and whether it is an earlier one. */
    public LiveScreen reading(String position, boolean historical) {
        reading = new ViewBuilder.Request.Reading(position, historical);
        return this;
    }

    /** The permissions this reader holds (a panel's {@code requires:} names one); never called: the reader holds every permission. */
    public LiveScreen permissions(java.util.Collection<String> held) {
        permissions = new java.util.LinkedHashSet<>(held);
        return this;
    }

    private String chrome;
    private String overlay;
    private String brand;
    private final Map<String, String> reasons = new LinkedHashMap<>();

    /** The chrome mode the host builds the view in (language level 1.4, SPEC 2.11.2); null: the Sutra's. */
    public LiveScreen chrome(String mode) {
        chrome = mode;
        return this;
    }

    /** The overlay the request names (SPEC 2.11.5): its panels are bound with their data; null: none. */
    public LiveScreen overlay(String id) {
        overlay = id;
        return this;
    }

    /** The name the host is branded with (SPEC 2.11.16), read as {@code brand.name}; null: none. */
    public LiveScreen brand(String name) {
        brand = name;
        return this;
    }

    /** The host's words for a permission this reader does not hold (SPEC 2.11.15): an action that requires it is written disabled with them. */
    public LiveScreen reasons(Map<String, String> words) {
        reasons.clear();
        reasons.putAll(words);
        return this;
    }

    /** A design build (the canvas of Rachana Studio): every panel of the view also carries {@code srcLine}, the line of the item that made it. Off by default. */
    public LiveScreen design(boolean on) {
        design = on;
        return this;
    }

    private Map<String, Map<String, Object>> flows;

    /** What the host gives each flow panel at the bind (level 1.10, SPEC 2.18.5), by panel id: {@code {status?, step?, values?}}. */
    public LiveScreen flows(Map<String, Map<String, Object>> next) {
        flows = next;
        return this;
    }

    private Map<String, Object> event;

    /** The event of the application the next view hears (level 1.10, SPEC 2.18.4): {@code {name, payload}}; null: none. */
    public LiveScreen event(Map<String, Object> next) {
        event = next;
        return this;
    }

    /** The contract the painter speaks ({@code "1.2"}); a view that carries notices is then refused. Null: the newest. */
    public LiveScreen painter(String contract) {
        painter = contract;
        return this;
    }

    /**
     * Changes state values (level 1.2, S1), as a bind request carries them: text per state id (a list's items joined by commas; null: the value is no longer carried and its default stands); the next
     * {@link #view} or {@link #patch} reads them.
     */
    public void state(Map<String, ?> next) {
        next.forEach((k, v) -> {
            if (v == null) {
                state.remove(k);                                           // not carried: its default stands (a clear effect)
            } else {
                state.put(k, v instanceof List<?> l ? String.join(",", l.stream().map(String::valueOf).toList()) : String.valueOf(v));
            }
        });
    }

    /** Changes control values (the next {@link #view} or {@link #patch} reads them). */
    public void controls(Map<String, ?> next) {
        ctl.putAll(next);
    }

    /** What to ask of each table (the plan document of {@link DataPlan}). */
    public Map<String, Object> plan(Map<String, TableSchema> known) {
        return DataPlan.plan(sutra, known, rachana.compiler(), context(record(false)), rachana.language());
    }

    /** Builds the ViewModel now (and remembers it as the base of the next frames). */
    public ViewModel view() {
        last = failed(built());
        return last;
    }

    /**
     * The view with every panel that reads a failed entry in the state {@code error} (SPEC 2.4 "A table the host does not have";
     * TRANSLATION 10): a {@code table} entry whose table the host does not have ({@link #missing}) is failed, never a table with no rows.
     * Such a panel has no data, is empty and says {@code RCH-2070 the host has no table '<table>' (data '<entry>')}; the others bind.
     */
    private ViewModel failed(ViewModel v) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (DataEntry e : sutra.data()) {
            if (e.form() == DataEntry.Form.TABLE && missing.contains(e.table())) {
                String error = "RCH-2070 the host has no table '" + e.table() + "' (data '" + e.name() + "')";
                DataPlan.readers(sutra, e.name()).forEach(id -> errors.putIfAbsent(id, error));
            }
        }
        if (errors.isEmpty()) {
            return v;
        }
        List<ViewModel.PanelView> panels = new ArrayList<>();
        for (ViewModel.PanelView p : v.panels()) {
            String error = errors.get(p.id());
            panels.add(error == null ? p : new ViewModel.PanelView(p.id(), p.kind(), p.title(), p.code(), p.key(), p.area(), p.inferred(),
                    p.explanation(), null, error, true, p.span(), p.height()));
        }
        return new ViewModel(v.ref(), v.mnemonic(), v.title(), v.strip(), panels, v.keys(), v.provenance(), v.timings(), v.controls(),
                v.selects(), v.layout(), v.contract(), v.phone(), v.datasets(), v.state(), v.maskReasons(), v.asOf(), v.historical(), v.args(), v.page(), v.overlays(), v.pageState());
    }

    private ViewModel built() {
        var base = rachana.views(BindHooks.core().withImages(images), pivots, TableProvider.NONE,
                BusinessDays.of(today, BusinessCalendar.of("WEEKENDS")), Duration.ofSeconds(2));
        var views = design ? base.withDesign() : base;
        Map<String, String> texts = new LinkedHashMap<>();
        ctl.forEach((k, v) -> texts.put(k, v instanceof List<?> l ? String.join(",", l.stream().map(String::valueOf).toList()) : v == null ? "" : String.valueOf(v)));
        var doc = new Entity(EntityRef.of("record", "case"), record(true));
        Masker viewer = maskReasons.isEmpty() && notices.isEmpty() && permissions == null ? null : new Masker() {
            @Override
            public boolean permits(String permission) {
                return permissions == null || permissions.contains(permission);
            }

            @Override
            public String denied(String permission) {
                return permits(permission) ? null : reasons.getOrDefault(permission, "");
            }

            @Override
            public Map<String, String> maskReasons() {
                return maskReasons;
            }

            @Override
            public List<ViewModel.Notice> notices(String panelId) {
                return notices.getOrDefault(panelId, List.of());
            }
        };
        return views.build(new ViewBuilder.Request(doc, sutra, null, AsOf.of(today), viewer, new ControlValues(texts, java.util.Set.of()), null,
                state.isEmpty() ? null : new com.ash.drishtiplatform.rachana.control.StateValues(state), reading, painter,
                args.isEmpty() ? null : new com.ash.drishtiplatform.rachana.control.ArgValues(args)).withChrome(chrome).withOverlay(overlay).withBrand(brand).withFlows(flows).withEvent(event));
    }

    /**
     * Applies a keyed patch ({@code {reset?, remove?, update?, add?}}) to a table and builds the view again.
     *
     * @return the frames from the last view (empty when no reader sees a change), or null when the screen's shape changed and the
     *     whole ViewModel ({@link #last}) must be sent again
     * @throws IllegalArgumentException for a table the host has not handed
     */
    public List<Frame> patch(String table, Map<String, Object> patch) {
        KeyedRows t = tables.get(table);
        if (t == null) {
            throw new IllegalArgumentException("no table '" + table + "' on this screen");
        }
        ViewModel before = last == null ? view() : last;
        if (!t.apply(patch)) {
            return List.of();
        }
        ViewModel after = view();
        List<Frame> frames = ViewDiff.frame(before, after, seq + 1);
        if (frames != null && !frames.isEmpty()) {
            seq++;
        }
        return frames;
    }

    /** The last ViewModel built (null before the first). */
    public ViewModel last() {
        return last;
    }

    private Node record(boolean withData) {
        if (!withData || sutra.data().isEmpty()) {
            return host instanceof Node n ? n : Node.of(host == null ? new LinkedHashMap<String, Object>() : host);
        }
        Map<String, DataRecord.Rows> read = new LinkedHashMap<>();
        for (DataEntry e : sutra.data()) {
            String name = e.table() != null ? e.table() : e.name();
            if (tables.containsKey(name)) {
                read.put(e.name(), new DataRecord.Rows(schemas.get(name), tables.get(name).rows()));
            }
        }
        return DataRecord.record(sutra, host, read, rachana.compiler(), context(record(false)));
    }

    private EvalContext context(Node root) {
        Map<String, Object> values = new LinkedHashMap<>();
        ctl.forEach((k, v) -> values.put(k, v instanceof List<?> ? Node.of(v) : v));
        return rachana.compiler().budgeted(EvalContext.of(root, rachana.formats())).withToday(today).withControls(values)
                .withState(com.ash.drishtiplatform.rachana.control.ScreenState.resolve(sutra, new com.ash.drishtiplatform.rachana.control.StateValues(state)))
                .withArgs(com.ash.drishtiplatform.rachana.control.ScreenArgs.resolve(sutra, new com.ash.drishtiplatform.rachana.control.ArgValues(args)).values()).withBrand(brand);
    }
}
