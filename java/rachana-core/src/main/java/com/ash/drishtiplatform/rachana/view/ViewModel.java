/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import java.util.List;
import java.util.Map;

/**
 * A bound view: everything the console renders, and nothing it must compute. Immutable, serialised as
 * JSON. Every value is pre-formatted text plus a tone, so all clients render numbers identically.
 *
 * @param ref the entity
 * @param mnemonic the command mnemonic for the kind ({@code TRD})
 * @param title the title line
 * @param strip header key figures
 * @param panels panels in layout order; {@link PanelView#area()} says which column
 * @param keys function keys
 * @param submit the buttons that apply the controls ({@code [{label, controls?}]}, contract 1.5; controls absent: every control): the painter then applies the values of a button's controls on it and on Enter in one of them, never live; left out when there are none
 * @param provenance how the view was built
 * @param timings stage timings in milliseconds (fetch, layout, bind, links, total)
 * @param controls the Sutra's controls with their options and current values (empty when it declares none)
 * @param selects the panels whose rows or bars set a control when clicked
 * @param layout the Sutra's {@code layout:} (RACHANA_REFERENCE.md 13: areas, columns, split, tabs, sections, sticky, arrange, phone) with each
 *     top-level panel's place ({@code place: {id: {area, order, section, collapsible}}}), or null: the panels flow
 * @param phone what the Sutra says about the phone (docs/WRITING_SUTRAS.md section 5): {@code panels: {id: {tier, from, rows, columns, sort,
 *     series, figures, tab}}}, {@code order}, {@code default} and the {@code summary} line read against the document; null when it says
 *     nothing (the console then uses each panel kind's default tier)
 * @param contract the ViewModel contract this view speaks, {@code major.minor} ({@link #CONTRACT}; SPEC.md (ViewModel contract) section 8): a client
 *     refuses a major it does not know (the renderer's unknown-contract error) and ignores what a newer minor adds. It is the smallest
 *     minor that describes this document (SUTRA_EXPANSION 6.3 rule 2): {@code 1.1} only when the view has datasets or a panel of a
 *     contract-1.1 kind ({@link #KINDS_1_1}) or a map with points, else {@code 1.0}; a stamp given lower than that is raised
 * @param datasets rows by name that panels of the kinds {@code grid}, {@code tree} and {@code chart} read (contract 1.1); left out
 *     when there are none
 * @param state the screen's state values (contract 1.2, SUTRA_EXPANSION S1): each with its value now, whether the host keeps it in the
 *     address, and the parts that read it; left out when the Sutra holds none. A painter keeps the values, writes them as a row's or a
 *     bar's {@code set} says when it is clicked, and sends them back with the next bind ({@code state.<id>=...}); an older painter
 *     ignores it
 */
@Include(Include.Rule.NON_NULL)
public record ViewModel(
        Ref ref,
        String mnemonic,
        TitleView title,
        List<Cell> strip,
        List<PanelView> panels,
        List<KeyView> keys,
        Provenance provenance,
        Map<String, Double> timings,
        @Include(Include.Rule.NON_EMPTY) List<ControlView> controls,
        @Include(Include.Rule.NON_EMPTY) List<SelectView> selects,
        Map<String, Object> layout,
        String contract,
        @Include(Include.Rule.NON_EMPTY) Map<String, Object> phone,
        @Include(Include.Rule.NON_EMPTY) Map<String, Dataset> datasets,
        @Include(Include.Rule.NON_EMPTY) List<StateView> state,
        @Include(Include.Rule.NON_EMPTY) Map<String, String> maskReasons,
        AsOf asOf,
        @Include(Include.Rule.NON_DEFAULT) boolean historical,
        @Include(Include.Rule.NON_EMPTY) List<ArgView> args,
        PageView page,
        @Include(Include.Rule.NON_EMPTY) List<OverlayView> overlays,
        PanelData.Alert pageState,
        @Include(Include.Rule.NON_EMPTY) List<Map<String, Object>> submit,
        @Include(Include.Rule.NON_EMPTY) Map<String, Object> app,
        @Include(Include.Rule.NON_EMPTY) Map<String, Object> on,
        @Include(Include.Rule.NON_EMPTY) Map<String, Object> elements) {

    /** A view of contract 1.10: no element panel (language level 1.11, SPEC 2.19.9 adds elements, the elements pin). */
    public ViewModel(Ref ref, String mnemonic, TitleView title, List<Cell> strip, List<PanelView> panels, List<KeyView> keys,
            Provenance provenance, Map<String, Double> timings, List<ControlView> controls, List<SelectView> selects, Map<String, Object> layout,
            String contract, Map<String, Object> phone, Map<String, Dataset> datasets, List<StateView> state, Map<String, String> maskReasons,
            AsOf asOf, boolean historical, List<ArgView> args, PageView page, List<OverlayView> overlays, PanelData.Alert pageState,
            List<Map<String, Object>> submit, Map<String, Object> app, Map<String, Object> on) {
        this(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, contract, phone, datasets, state, maskReasons,
                asOf, historical, args, page, overlays, pageState, submit, app, on, null);
    }

    /** The same view with the elements pin of its element panels (contract 1.11, SPEC 2.19.1, 2.19.9); null or empty for none. */
    public ViewModel withElements(Map<String, Object> next) {
        return new ViewModel(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, contract, phone, datasets, state, maskReasons, asOf, historical, args, page, overlays, pageState, submit, app, on, next);
    }

    /** A view of contract 1.9: not a page of an application (language level 1.10, SPEC 2.18.2 adds app and on). */
    public ViewModel(Ref ref, String mnemonic, TitleView title, List<Cell> strip, List<PanelView> panels, List<KeyView> keys,
            Provenance provenance, Map<String, Double> timings, List<ControlView> controls, List<SelectView> selects, Map<String, Object> layout,
            String contract, Map<String, Object> phone, Map<String, Dataset> datasets, List<StateView> state, Map<String, String> maskReasons,
            AsOf asOf, boolean historical, List<ArgView> args, PageView page, List<OverlayView> overlays, PanelData.Alert pageState,
            List<Map<String, Object>> submit) {
        this(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, contract, phone, datasets, state, maskReasons,
                asOf, historical, args, page, overlays, pageState, submit, null, null);
    }

    /** A view of contract 1.5 without a submit button for its controls (language level 1.4, SPEC 2.11.22 adds it). */
    public ViewModel(Ref ref, String mnemonic, TitleView title, List<Cell> strip, List<PanelView> panels, List<KeyView> keys,
            Provenance provenance, Map<String, Double> timings, List<ControlView> controls, List<SelectView> selects, Map<String, Object> layout,
            String contract, Map<String, Object> phone, Map<String, Dataset> datasets, List<StateView> state, Map<String, String> maskReasons,
            AsOf asOf, boolean historical, List<ArgView> args, PageView page, List<OverlayView> overlays, PanelData.Alert pageState) {
        this(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, contract, phone, datasets, state, maskReasons,
                asOf, historical, args, page, overlays, pageState, null);
    }

    /** A view of contract 1.5, part A: no page block, no overlays. */
    public ViewModel(Ref ref, String mnemonic, TitleView title, List<Cell> strip, List<PanelView> panels, List<KeyView> keys,
            Provenance provenance, Map<String, Double> timings, List<ControlView> controls, List<SelectView> selects, Map<String, Object> layout,
            String contract, Map<String, Object> phone, Map<String, Dataset> datasets, List<StateView> state, Map<String, String> maskReasons,
            AsOf asOf, boolean historical, List<ArgView> args, PanelData.Alert pageState) {
        this(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, contract, phone, datasets, state, maskReasons,
                asOf, historical, args, null, null, pageState);
    }

    /** A view of contract 1.4: no page arguments, no whole-page state. */
    public ViewModel(Ref ref, String mnemonic, TitleView title, List<Cell> strip, List<PanelView> panels, List<KeyView> keys,
            Provenance provenance, Map<String, Double> timings, List<ControlView> controls, List<SelectView> selects, Map<String, Object> layout,
            String contract, Map<String, Object> phone, Map<String, Dataset> datasets, List<StateView> state, Map<String, String> maskReasons,
            AsOf asOf, boolean historical) {
        this(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, contract, phone, datasets, state, maskReasons,
                asOf, historical, null, null, null, null);
    }

    /** A view of contract 1.2: no mask reasons, no point in history. */
    public ViewModel(Ref ref, String mnemonic, TitleView title, List<Cell> strip, List<PanelView> panels, List<KeyView> keys,
            Provenance provenance, Map<String, Double> timings, List<ControlView> controls, List<SelectView> selects, Map<String, Object> layout,
            String contract, Map<String, Object> phone, Map<String, Dataset> datasets, List<StateView> state) {
        this(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, contract, phone, datasets, state, null, null, false,
                null, null, null, null);
    }

    /** The contract a ViewModel that uses nothing newer speaks (SPEC.md (ViewModel contract) section 8): the minor moves for additions, the major for a break. */
    public static final String CONTRACT = "1.0";

    /** The newest contract minor this library writes. */
    public static final String NEWEST = "1.13";

    /** The panel kinds contract 1.1 adds: panels that read a dataset. */
    public static final List<String> KINDS_1_1 = List.of("grid", "tree", "chart");

    /** The panel kinds contract 1.4 adds. */
    public static final List<String> KINDS_1_4 = List.of("spans", "sequence", "thread", "board");

    /** The panel kinds contract 1.5 adds (language level 1.4, SPEC 2.11). */
    public static final List<String> KINDS_1_5 = List.of("group", "prose", "image", "alert", "host");

    /** The panel kinds contract 1.2 adds. */
    public static final List<String> KINDS_1_2 = List.of("live", "treemap", "bullet");

    /** A view with its datasets and no state. */
    public ViewModel(Ref ref, String mnemonic, TitleView title, List<Cell> strip, List<PanelView> panels, List<KeyView> keys,
            Provenance provenance, Map<String, Double> timings, List<ControlView> controls, List<SelectView> selects, Map<String, Object> layout,
            String contract, Map<String, Object> phone, Map<String, Dataset> datasets) {
        this(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, contract, phone, datasets, null);
    }

    /** A view with its contract and phone settings, and no datasets. */
    public ViewModel(Ref ref, String mnemonic, TitleView title, List<Cell> strip, List<PanelView> panels, List<KeyView> keys,
            Provenance provenance, Map<String, Double> timings, List<ControlView> controls, List<SelectView> selects, Map<String, Object> layout,
            String contract, Map<String, Object> phone) {
        this(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, contract, phone, null);
    }

    /** A view with its contract and no phone settings. */
    public ViewModel(Ref ref, String mnemonic, TitleView title, List<Cell> strip, List<PanelView> panels, List<KeyView> keys,
            Provenance provenance, Map<String, Double> timings, List<ControlView> controls, List<SelectView> selects, Map<String, Object> layout,
            String contract) {
        this(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, contract, null);
    }

    /** A view with its layout, stamped with this server's {@link #CONTRACT}. */
    public ViewModel(Ref ref, String mnemonic, TitleView title, List<Cell> strip, List<PanelView> panels, List<KeyView> keys,
            Provenance provenance, Map<String, Double> timings, List<ControlView> controls, List<SelectView> selects, Map<String, Object> layout) {
        this(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, CONTRACT);
    }

    /** A view whose panels flow (no {@code layout:}). */
    public ViewModel(Ref ref, String mnemonic, TitleView title, List<Cell> strip, List<PanelView> panels, List<KeyView> keys,
            Provenance provenance, Map<String, Double> timings, List<ControlView> controls, List<SelectView> selects) {
        this(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, null);
    }

    /** Copies the lists; an empty set of datasets is left out of the JSON. */
    public ViewModel {
        controls = controls == null ? List.of() : List.copyOf(controls);
        selects = selects == null ? List.of() : List.copyOf(selects);
        datasets = datasets == null || datasets.isEmpty() ? null : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(datasets));
        state = state == null || state.isEmpty() ? null : List.copyOf(state);
        maskReasons = maskReasons == null || maskReasons.isEmpty() ? null : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(maskReasons));
        contract = stamp(contract == null || contract.isBlank() ? CONTRACT : contract, panels, datasets, state);
        if (maskReasons != null || asOf != null || historical || hasNotices(panels)) {   // contract 1.3: mask reasons, the point read, notices
            contract = raised(contract, 3);
        }
        if (uses14(panels) || datasets != null && datasets.values().stream().anyMatch(d -> d != null && d.rdp() != null)) {                                                // contract 1.4: the flow kinds
            contract = raised(contract, 4);
        }
        args = args == null || args.isEmpty() ? null : List.copyOf(args);
        overlays = overlays == null || overlays.isEmpty() ? null : List.copyOf(overlays);
        if (args != null || page != null || overlays != null || pageState != null || submit != null || Contract15.uses(panels)) {     // contract 1.5: what language level 1.4 adds
            contract = raised(contract, 5);
        }
        if (controls.stream().anyMatch(c -> c != null && "text".equals(c.kind()))) {   // contract 1.5: the control kind text (language level 1.4, SPEC 2.11.21)
            contract = raised(contract, 5);
        }
        if (datasets != null && datasets.values().stream().anyMatch(d -> d != null && (d.feed() != null || d.live() != null && d.live().uses16()))) {
            contract = raised(contract, 6);                                  // contract 1.6: a live table's paint rate, tail, flash and the feed's state (language 1.5)
        }
        if (Contract16.uses(panels) || Contract16.usesOverlays(overlays)) {
            contract = raised(contract, 6);                                  // contract 1.6: a grid's row model (language 1.5, SPEC 2.13.3)
        }
        if (Contract17.uses(panels) || Contract17.usesOverlays(overlays)) {
            contract = raised(contract, 7);                                  // contract 1.7: a panel's interact and asOf (language level 1.7, SPEC 2.15)
        }
        if (Contract19.uses(panels) || Contract19.usesOverlays(overlays)) {
            contract = raised(contract, 9);                                  // contract 1.9: the clearer names of seven grid words (language level 1.9, SPEC 2.17)
        }
        if (Contract18.uses(panels) || Contract18.usesOverlays(overlays)) {
            contract = raised(contract, 8);                                  // contract 1.8: a map's drill, a box's outliers and count, a live chart's bucket (language level 1.8, SPEC 2.16)
        }
        if (controls.stream().anyMatch(c -> c != null && c.page() != null)) {
            contract = raised(contract, 7);                                  // contract 1.7: a control of one page (language level 1.7, SPEC 2.14.5)
        }
        app = app == null || app.isEmpty() ? null : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(app));
        on = on == null || on.isEmpty() ? null : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(on));
        if (app != null || on != null || state != null && state.stream().anyMatch(x -> x != null && x.remember() != null)) {
            contract = raised(contract, 10);                                 // contract 1.10: a page of an application (language level 1.10, SPEC 2.18)
        }
        if (controls.stream().anyMatch(c -> c != null && c.on() != null)) {   // a control's effect list is contract 1.2
            contract = raised(contract, 2);
        }
        elements = elements == null || elements.isEmpty() ? null : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(elements));
        contract = raised(contract, Contract111.needs(panels, overlays, elements));   // contracts 1.11 and 1.12: element and code panels (SPEC 2.19.9, 2.20.7)
    }

    /** The stamp: the one given, raised to {@code 1.1} when the document uses what contract 1.1 adds (the smallest minor that describes it). */
    static String stamp(String given, List<PanelView> panels, Map<String, Dataset> datasets) {
        return stamp(given, panels, datasets, null);
    }

    /**
     * The stamp: the one given, raised to the smallest minor that describes the document: {@code 1.2} when it has state, else {@code 1.1}
     * when it uses what contract 1.1 adds.
     */
    static String stamp(String given, List<PanelView> panels, Map<String, Dataset> datasets, List<StateView> state) {
        int needed = state != null && !state.isEmpty() || uses12(panels) ? 2 : datasets != null && !datasets.isEmpty() || uses11(panels) ? 1 : 0;
        return raised(given, needed);
    }

    /** Whether a panel is of a kind contract 1.4 adds (or holds one in a tab). */
    private static boolean uses14(List<PanelView> panels) {
        for (PanelView p : panels == null ? List.<PanelView>of() : panels) {
            if (p != null && (KINDS_1_4.contains(p.kind()) || p.load() != null || p.select() != null
                    || p.actions() != null && p.actions().stream().anyMatch(a -> Boolean.TRUE.equals(a.get("bulk"))) || p.data() instanceof PanelData.Tabs t && t.tabs() != null
                    && t.tabs().stream().anyMatch(tab -> tab != null && uses14(tab.panels())))) {
                return true;
            }
        }
        return false;
    }

    /** Whether a panel, or a panel of a tab, carries notices (contract 1.3). */
    private static boolean hasNotices(List<PanelView> panels) {
        for (PanelView p : panels == null ? List.<PanelView>of() : panels) {
            if (p != null && (p.notices() != null || p.data() instanceof PanelData.Tabs t && t.tabs() != null
                    && t.tabs().stream().anyMatch(tab -> tab != null && hasNotices(tab.panels())))) {
                return true;
            }
        }
        return false;
    }

    /** {@code given} raised to minor {@code needed} of major 1 when it is lower. */
    private static String raised(String given, int needed) {
        if (needed == 0 || !given.startsWith("1.")) {
            return given;
        }
        int minor;
        try {
            minor = Integer.parseInt(given.substring(2));
        } catch (NumberFormatException e) {
            return given;
        }
        return minor >= needed ? given : "1." + needed;
    }

    /** Whether a panel's marks carry what contract 1.2 adds: an {@code ev} beyond rows and bars (I1 point-click). */
    private static boolean uses12(List<PanelView> panels) {
        for (PanelView p : panels == null ? List.<PanelView>of() : panels) {
            Object d = p == null ? null : p.data();
            if (d == null) {
                continue;
            }
            if (d instanceof PanelData.Tabs t && t.tabs() != null && t.tabs().stream().anyMatch(tab -> tab != null && uses12(tab.panels()))) {
                return true;
            }
            if (KINDS_1_2.contains(p.kind()) || d instanceof PanelData.Grid g && g.columns().stream().anyMatch(PanelData.GridColumn::bar)) {
                return true;
            }
            boolean ev = switch (d) {
                case PanelData.Metric m -> m.ev() != null;
                case PanelData.Gauge g -> g.ev() != null;
                case PanelData.Fields f -> f.ev() != null;
                case PanelData.Chart c -> c.ev() != null && !c.ev().isEmpty() || c.series() != null && c.series().stream()
                        .anyMatch(x -> x != null && (x.mark() != null || x.axis() != null || x.ev() != null && !x.ev().isEmpty()));
                case PanelData.Waterfall w -> w.steps().stream().anyMatch(s -> s.ev() != null);
                case PanelData.Scatter s -> s.points().stream().anyMatch(x -> x.ev() != null);
                case PanelData.Candles c -> c.candles().stream().anyMatch(x -> x.ev() != null);
                case PanelData.Timeline t -> t.events().stream().anyMatch(x -> x.ev() != null);
                case PanelData.Pivot pv -> pv.rows() != null && pv.rows().stream().anyMatch(r -> r != null && r.cells() != null
                        && r.cells().stream().anyMatch(x -> x != null && (x.ev() != null || x.set() != null || x.on() != null)));
                case PanelData.Surface sf -> sf.ev() != null || sf.set() != null || sf.on() != null;
                default -> false;
            };
            if (ev) {
                return true;
            }
        }
        return false;
    }

    private static boolean uses11(List<PanelView> panels) {
        if (panels == null) {
            return false;
        }
        for (PanelView p : panels) {
            if (p == null) {
                continue;
            }
            if (KINDS_1_1.contains(p.kind()) || p.data() instanceof PanelData.GeoMap g && g.points() != null && !g.points().isEmpty()) {
                return true;
            }
            if (p.data() instanceof PanelData.Tabs t && t.tabs() != null) {
                for (PanelData.Tab tab : t.tabs()) {
                    if (tab != null && uses11(tab.panels())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** A view without controls. */
    public ViewModel(Ref ref, String mnemonic, TitleView title, List<Cell> strip, List<PanelView> panels, List<KeyView> keys,
            Provenance provenance, Map<String, Double> timings) {
        this(ref, mnemonic, title, strip, panels, keys, provenance, timings, List.of(), List.of(), null);
    }

    /** The same view with another provenance. */
    public ViewModel withProvenance(Provenance p) {
        return new ViewModel(ref, mnemonic, title, strip, panels, keys, p, timings, controls, selects, layout, contract, phone, datasets, state, maskReasons, asOf, historical, args, page, overlays, pageState, submit, app, on, elements);
    }

    /** The same view with its controls and selects. */
    public ViewModel withControls(List<ControlView> controls, List<SelectView> selects) {
        return new ViewModel(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, contract, phone, datasets, state, maskReasons, asOf, historical, args, page, overlays, pageState, submit, app, on, elements);
    }

    /** The same view with its screen layout (RACHANA_REFERENCE.md 13). */
    public ViewModel withLayout(Map<String, Object> layout) {
        return new ViewModel(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, contract, phone, datasets, state, maskReasons, asOf, historical, args, page, overlays, pageState, submit, app, on, elements);
    }

    /** The same view with its datasets (contract 1.1), or none (null or empty); the stamp follows. */
    public ViewModel withDatasets(Map<String, Dataset> datasets) {
        return new ViewModel(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, contract, phone, datasets, state, maskReasons, asOf, historical, args, page, overlays, pageState, submit, app, on, elements);
    }

    /** The same view with what its Sutra says about the phone (docs/WRITING_SUTRAS.md section 5), or none (null). */
    public ViewModel withPhone(Map<String, Object> phone) {
        return new ViewModel(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, contract, phone, datasets, state, maskReasons, asOf, historical, args, page, overlays, pageState, submit, app, on, elements);
    }

    /** The same view with the host's mask reasons (contract 1.3): each word with the words people read; none (null or empty) leaves them out. */
    public ViewModel withMaskReasons(Map<String, String> next) {
        return new ViewModel(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, contract, phone, datasets, state, next, asOf, historical, args, page, overlays, pageState, submit, app, on, elements);
    }

    /** The same view reading the point {@code at} of the data's history, {@code historical} when it is an earlier one (contract 1.3); null reads now. */
    public ViewModel withReading(AsOf at, boolean historical) {
        return new ViewModel(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, contract, phone, datasets, state, maskReasons, at, historical, args, page, overlays, pageState, submit, app, on, elements);
    }

    /** The same view with other panels (the stamp follows). */
    public ViewModel withPanels(List<PanelView> next) {
        return new ViewModel(ref, mnemonic, title, strip, next, keys, provenance, timings, controls, selects, layout, contract, phone, datasets, state, maskReasons, asOf, historical, args, page, overlays, pageState, submit, app, on, elements);
    }

    /** The same view with the contract stamp raised to {@code stamp} when that is newer (a document that carries a contract-1.3 cell or value). */
    public ViewModel withStamp(String stamp) {
        return new ViewModel(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, stamp, phone, datasets, state, maskReasons, asOf, historical, args, page, overlays, pageState, submit, app, on, elements);
    }

    /** The same view with the page's arguments (contract 1.5, SPEC 2.11.1), or none (null or empty); the stamp follows. */
    public ViewModel withArgs(List<ArgView> next) {
        return new ViewModel(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, contract, phone, datasets, state, maskReasons, asOf, historical, next, page, overlays, pageState, submit, app, on, elements);
    }

    /** The same view standing for a whole-page state (contract 1.5, SPEC 2.11.6): its panels are then none; null: the body is shown. */
    public ViewModel withPageState(PanelData.Alert next) {
        return new ViewModel(ref, mnemonic, title, strip, next == null ? panels : List.of(), keys, provenance, timings, controls, selects, layout, contract, phone,
                datasets, state, maskReasons, asOf, historical, args, page, overlays, next);
    }

    /** The same view with what the page asks of the host's chrome (contract 1.5, SPEC 2.11.2), or none (null); the stamp follows. */
    public ViewModel withPage(PageView next) {
        return new ViewModel(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, contract, phone, datasets, state, maskReasons, asOf, historical, args, next, overlays, pageState, submit, app, on, elements);
    }

    /** The same view with the submit buttons of its controls ({@code [{label, controls?}]}, contract 1.5, SPEC 2.11.22), or none (null or empty). */
    public ViewModel withSubmit(List<Map<String, Object>> next) {
        return new ViewModel(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, contract, phone, datasets, state, maskReasons, asOf, historical, args, page, overlays, pageState, next);
    }

    /** The same view with its dialogs and drawers (contract 1.5, SPEC 2.11.5), or none (null or empty); the stamp follows. */
    public ViewModel withOverlays(List<OverlayView> next) {
        return new ViewModel(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, contract, phone, datasets, state, maskReasons, asOf, historical, args, page, next, pageState, submit, app, on, elements);
    }

    /**
     * What a page asks of its host's chrome (contract 1.5, SPEC 2.11.2), every text rendered: read by the host's shell, ignored by a painter
     * without one. It never carries a menu, a brand, a user or a role.
     *
     * @param title the page's name in the chrome and the browser
     * @param breadcrumb the trail, outermost first, or none
     * @param section the host's navigation entry that is current, or none
     * @param notices the banners above the body, or none
     * @param tools the head tools ({@code ActionView}, a menu with {@code menu}), or none
     * @param chrome the chrome mode the view was built in: {@code full}, {@code bare}, {@code embed} or {@code print}
     */
    @Include(Include.Rule.NON_NULL)
    public record PageView(String title, @Include(Include.Rule.NON_EMPTY) List<Crumb> breadcrumb, String section,
            @Include(Include.Rule.NON_EMPTY) List<Notice> notices, @Include(Include.Rule.NON_EMPTY) List<Map<String, Object>> tools, String chrome) {}

    /** An entry of a page's trail: its words, the page it opens ({@code RouteRef}; none: the page itself) and its icon. */
    @Include(Include.Rule.NON_NULL)
    public record Crumb(String label, PanelData.RouteRef link, String icon) {}

    /**
     * A dialog or a drawer (contract 1.5, SPEC 2.11.5). Its panels come without data until a bind request names the overlay
     * ({@code overlay=<id>}); whether it is open is the painter's fact, never the view's.
     *
     * @param id its id, named by the effects {@code open} and {@code close}
     * @param kind {@code dialog} or {@code drawer}
     * @param title its title, rendered
     * @param size {@code s}, {@code m} or {@code l}
     * @param side a drawer's side, {@code right} or {@code left}; none for a dialog
     * @param dismiss Escape and a click outside close it
     * @param panels its panels
     * @param on {@code open} and {@code close} to {@code [EffectView]}, or none
     */
    @Include(Include.Rule.NON_NULL)
    public record OverlayView(String id, String kind, String title, @Include(Include.Rule.NON_NULL) String size, @Include(Include.Rule.NON_NULL) String side,
            boolean dismiss, List<PanelView> panels, @Include(Include.Rule.NON_EMPTY) Map<String, Object> on) {}

    /**
     * A page argument (contract 1.5, SPEC 2.11.1): its id, its value in the argument's type (null when empty: always written), whether the
     * request's value was taken, and the parts that read it (as {@link StateView#reads}).
     */
    public record ArgView(String id, @Include(Include.Rule.ALWAYS) Object value, boolean given, List<String> reads) {}

    /** The same view as a page of an application (contract 1.10, SPEC 2.18.2): its {@code {name, version, page}} and its page {@code on}. */
    public ViewModel withApp(Map<String, Object> app, Map<String, Object> on) {
        return new ViewModel(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, contract, phone, datasets, state, maskReasons, asOf, historical, args, page, overlays, pageState, submit, app, on, elements);
    }

    /** The same view with its state values (contract 1.2), or none (null or empty); the stamp follows. */
    public ViewModel withState(List<StateView> state) {
        return new ViewModel(ref, mnemonic, title, strip, panels, keys, provenance, timings, controls, selects, layout, contract, phone, datasets, state, maskReasons, asOf, historical, args, page, overlays, pageState, submit, app, on, elements);
    }

    /**
     * A state value of the screen (contract 1.2, SUTRA_EXPANSION S1).
     *
     * @param id the state's id ({@code state.<id>}; a fragment use's private state {@code <as>.<name>})
     * @param value its value now: text, a number, a boolean, an ISO date text, a list of text, or null when empty
     * @param url whether the host keeps it in the address (the view-state document, S4)
     * @param reads ids of the panels (and {@code strip} or {@code title}) whose expressions read it (only those are rebuilt when it changes)
     */
    public record StateView(String id, @Include(Include.Rule.ALWAYS) Object value, boolean url, List<String> reads,
            @Include(Include.Rule.NON_NULL) String remember) {

        /** A state of the screen (not one of an application's, which a host remembers: contract 1.10). */
        public StateView(String id, Object value, boolean url, List<String> reads) {
            this(id, value, url, reads, null);
        }
    }

    /** One option of a control: the value that is set and the text shown. */
    public record Opt(String value, String label) {}

    /**
     * A control as the reader sees it: what it is, the options they may pick (never a masked value), its value now and the panels
     * that read it (only those are rebuilt when it changes).
     *
     * @param id the control's id ({@code ctl.<id>})
     * @param kind {@code dropdown}, {@code multi-select}, {@code cascading}, {@code toggle}, {@code segmented}, {@code date},
     *     {@code date-range}, {@code number-range}, {@code slider}, {@code top-n}, {@code search} or {@code text} (contract 1.5)
     * @param label the text beside it
     * @param placement {@code strip}, {@code header} or {@code side}
     * @param panel the panel whose header holds it, for {@code header}
     * @param parent the control a cascading one depends on
     * @param options the choices (a date-range's are its presets, resolved on the calendar)
     * @param value the current value (a range is {@code from..to}; empty when none)
     * @param values the current choices of a multi-select
     * @param required whether it cannot be cleared
     * @param remember whether the reader's last choice is kept
     * @param min a number range's lower bound (from the data or fixed), or null
     * @param max its upper bound
     * @param step a slider's step, or null
     * @param range a slider with two handles (its value is {@code from..to})
     * @param reads ids of the panels (and {@code strip} or {@code title}) whose expressions read it
     * @param truncated whether the options were cut at the limit
     * @param page the one page the control belongs to (contract 1.7, language level 1.7, SPEC 2.14.5): it reaches that page's panels only and is shown on
     *     that page only; null for a control of every page (cut for a painter of contract 1.6)
     * @param on its effect lists (contract 1.2, I1): {@code change} to the effects a painter runs when the reader picks a new value
     *     (EffectView entries, VIEWMODEL contract 1.2, evaluated over the screen; a value read from the event says so, {@code event}: the new value); null
     *     when it has none
     */
    @Include(Include.Rule.NON_EMPTY)
    public record ControlView(String id, String kind, String label, String placement, String panel, String parent, List<Opt> options,
            String value, List<String> values, boolean required, boolean remember, String min, String max, String step, boolean range,
            List<String> reads, boolean truncated, Map<String, Object> on, String page) {

        /** A control of contract 1.6 and below: no page. */
        public ControlView(String id, String kind, String label, String placement, String panel, String parent, List<Opt> options,
                String value, List<String> values, boolean required, boolean remember, String min, String max, String step, boolean range,
                List<String> reads, boolean truncated, Map<String, Object> on) {
            this(id, kind, label, placement, panel, parent, options, value, values, required, remember, min, max, step, range, reads, truncated, on, null);
        }

        /** A control without effects. */
        public ControlView(String id, String kind, String label, String placement, String panel, String parent, List<Opt> options,
                String value, List<String> values, boolean required, boolean remember, String min, String max, String step, boolean range,
                List<String> reads, boolean truncated) {
            this(id, kind, label, placement, panel, parent, options, value, values, required, remember, min, max, step, range, reads, truncated, null);
        }

        /** The same control with its effect lists (contract 1.2), or none (null or empty). */
        public ControlView withOn(Map<String, Object> next) {
            return new ControlView(id, kind, label, placement, panel, parent, options, value, values, required, remember, min, max, step, range, reads,
                    truncated, next == null || next.isEmpty() ? null : next, page);
        }

        /** The same control on one page (contract 1.7), or on every page (null). */
        public ControlView withPage(String next) {
            return new ControlView(id, kind, label, placement, panel, parent, options, value, values, required, remember, min, max, step, range, reads,
                    truncated, on, next);
        }
    }

    /**
     * A panel whose click sets a control: a table row sets {@code by} to the value of its {@code field}; a bar sets it to its label.
     *
     * @param panel the panel clicked
     * @param by the control set
     * @param filter the panels the author says it filters (those that read the control are rebuilt)
     */
    public record SelectView(String panel, String by, List<String> filter) {}

    /** An entity address as sent to clients. */
    public record Ref(String kind, String id) {}

    /**
     * A navigable link.
     *
     * @param kind target kind
     * @param id target id
     * @param mnemonic command mnemonic for the target kind, when one exists
     */
    public record LinkView(String kind, String id, String mnemonic) {}

    /**
     * One formatted value.
     *
     * @param label label (strip, kv) or null (table cell)
     * @param text formatted text
     * @param tone theme tone ({@code pos}, {@code neg}, ...) or null
     * @param link when the value opens another entity
     * @param emphasis draw highlighted
     * @param path document path the value came from, for live patches
     * @param ev a pivot cell's place among the panel's marks (row by row) on a panel that emits on point-click (contract 1.2), or none
     * @param set what a point-click on it writes into the state (contract 1.2), or none
     * @param on its whole effect list when it holds more than state writes (contract 1.2), or none
     * @param masked the reader may not see the value, and the host says why (contract 1.3): {@code text} holds the plain mask; none when
     *     the value is not masked or the host gave no reason
     * @param sub a second, quieter line under the text (contract 1.5, SPEC 2.11.11), or none
     * @param route the page of the host the text opens (contract 1.5, SPEC 2.11.8, a column's route link), or none
     * @param bar a data bar in the cell, 0 to 1: the share of the column's largest absolute figure over the rows sent (contract 1.7, SPEC 2.15.9), or none
     * @param level where the figure lies between the column's smallest and largest over the rows sent, 0 to 1: the cell's colour scale (contract 1.7), or none
     * @param icon the name of an icon of {@code icons.yaml} the cell shows (contract 1.7), or none
     */
    @Include(Include.Rule.NON_DEFAULT)
    public record Cell(String label, String text, String tone, LinkView link, boolean emphasis, String path, String ev, Map<String, Object> set,
            Map<String, Object> on, Masked masked, String sub, PanelData.RouteRef route, @Include(Include.Rule.NON_NULL) Double bar,
            @Include(Include.Rule.NON_NULL) Double level, String icon) {

        /** A cell of contract 1.6: no bar, no colour scale, no icon. */
        public Cell(String label, String text, String tone, LinkView link, boolean emphasis, String path, String ev, Map<String, Object> set,
                Map<String, Object> on, Masked masked, String sub, PanelData.RouteRef route) {
            this(label, text, tone, link, emphasis, path, ev, set, on, masked, sub, route, null, null, null);
        }

        /** Whether it uses a word of contract 1.7: a bar, a colour scale or an icon. */
        public boolean uses17() {
            return bar != null || level != null || icon != null;
        }

        /** This cell with its 1.7 words (null: none). */
        public Cell with17(Double nextBar, Double nextLevel, String nextIcon) {
            return new Cell(label, text, tone, link, emphasis, path, ev, set, on, masked, sub, route, nextBar, nextLevel, nextIcon);
        }

        /** A cell of contract 1.5 before route links in cells: no route. */
        public Cell(String label, String text, String tone, LinkView link, boolean emphasis, String path, String ev, Map<String, Object> set,
                Map<String, Object> on, Masked masked, String sub) {
            this(label, text, tone, link, emphasis, path, ev, set, on, masked, sub, null);
        }

        /** This cell opening a page of the host (contract 1.5, SPEC 2.11.8), or none (null). */
        public Cell withRoute(PanelData.RouteRef next) {
            return new Cell(label, text, tone, link, emphasis, path, ev, set, on, masked, sub, next, bar, level, icon);
        }

        /** A cell of contract 1.4: no second line. */
        public Cell(String label, String text, String tone, LinkView link, boolean emphasis, String path, String ev, Map<String, Object> set,
                Map<String, Object> on, Masked masked) {
            this(label, text, tone, link, emphasis, path, ev, set, on, masked, null);
        }

        /** This cell with a second line under its text (contract 1.5, SPEC 2.11.11), or none (null or empty). */
        public Cell withSub(String next) {
            return new Cell(label, text, tone, link, emphasis, path, ev, set, on, masked, next == null || next.isEmpty() ? null : next, route, bar, level, icon);
        }

        /** A cell of contract 1.2: no reason for a mask. */
        public Cell(String label, String text, String tone, LinkView link, boolean emphasis, String path, String ev, Map<String, Object> set,
                Map<String, Object> on) {
            this(label, text, tone, link, emphasis, path, ev, set, on, null);
        }

        /** A cell with no bar, level, icon or history. */
        public Cell(String label, String text, String tone, LinkView link, boolean emphasis, String path) {
            this(label, text, tone, link, emphasis, path, null, null, null, null);
        }

        /** A plain text cell. */
        public static Cell of(String label, String text) {
            return new Cell(label, text, null, null, false, null);
        }

        /** This cell as a mark (contract 1.2): its place, and what a click on it writes or runs. */
        public Cell withMark(String ev, Map<String, Object> set, Map<String, Object> on) {
            return new Cell(label, text, tone, link, emphasis, path, ev, set, on, masked, sub, route, bar, level, icon);
        }

        /** This cell as a masked value with the host's reason (contract 1.3); the text stays the plain mask. */
        public Cell withMasked(Masked next) {
            return new Cell(label, text, tone, link, emphasis, path, ev, set, on, next, sub, route, bar, level, icon);
        }
    }

    /**
     * A value the reader may not see (contract 1.3, Data Protocol 3.2): the mask tag of a dataset's value and of {@code Cell.masked}.
     *
     * @param $masked always true
     * @param reason the host's reason word, one of the view's {@code maskReasons}; none when it gave none
     */
    @Include(Include.Rule.NON_NULL)
    public record Masked(boolean $masked, String reason) {

        /** A masked value and why it is masked. */
        public Masked(String reason) {
            this(true, reason);
        }
    }

    /**
     * A fact about the reader's scope that a panel's data is subject to (contract 1.3, Data Protocol 11): derived from the reader's rights
     * and the request, never from rows.
     *
     * @param id a stable word the host chooses; a painter announces a notice once per id
     * @param text the words people read
     * @param tone {@code muted} (the default), {@code ok}, {@code warn} or {@code bad}, or none
     */
    @Include(Include.Rule.NON_NULL)
    public record Notice(String id, String text, String tone, String icon, @Include(Include.Rule.NON_DEFAULT) boolean dismiss) {

        /** A notice of contract 1.3: no icon, not dismissed by the reader. */
        public Notice(String id, String text, String tone) {
            this(id, text, tone, null, false);
        }
    }

    /**
     * The point of the data's history a view reads (contract 1.3, Data Protocol 6.4), as the host resolved it.
     *
     * @param date a business date, {@code yyyy-mm-dd}, or none
     * @param instant an ISO 8601 instant with {@code Z} or an offset, or none
     * @param position the host's own text for the point, opaque to the painter, or none
     */
    @Include(Include.Rule.NON_NULL)
    public record AsOf(String date, String instant, String position) {}

    /**
     * The page's heading.
     * @param pill pill text
     * @param id the identifier
     * @param with counterparty text and link, or null
     */
    public record TitleView(String pill, String id, Cell with) {}

    /**
     * One function key of the page.
     * @param key {@code F2}
     * @param label what it does ({@code Legs}, {@code Netting set}, {@code Raw JSON})
     * @param action {@code panel}, {@code link}, {@code raw} or {@code impact}
     * @param panel target panel id for {@code panel}
     * @param link target for {@code link}
     */
    @Include(Include.Rule.NON_NULL)
    public record KeyView(String key, String label, String action, String panel, LinkView link) {}

    /**
     * @param layout {@code Sutra irs-vanilla v3 + inference}
     * @param fingerprint short shape fingerprint
     * @param source source system
     * @param generation source generation
     * @param fetchedAt ISO instant
     * @param live whether the source pushes updates
     */
    /** @param businessDate the business date the data is for, or {@code null} when the source is not dated */
    /**
     * Where a view came from. {@code updatedAt}: when its source last received new data (null when it cannot tell);
     * {@code staleAfter}: the source's threshold (ISO-8601 duration) or null; {@code stale}: older than that.
     */
    /** {@code sutra}: the name of the Sutra that laid the view out, or null (inference alone); personal layouts are kept by it. */
    /**
     * {@code masked}: how many values in the view the caller's field masks replaced ({@code •••}), 0 when nothing is masked for them;
     * {@code maskedPanels}: the ids of the panels that hold some, so an embedding page can say "some values are hidden".
     */
    public record Provenance(String layout, String fingerprint, String source, long generation, String fetchedAt, boolean live,
            String businessDate, String updatedAt, String staleAfter, boolean stale, String sutra, int masked, List<String> maskedPanels,
            @Include(Include.Rule.NON_DEFAULT) boolean partial, @Include(Include.Rule.NON_EMPTY) List<String> missing) {

        /** The lists copied; empty when null. */
        public Provenance {
            maskedPanels = maskedPanels == null ? List.of() : List.copyOf(maskedPanels);
            missing = missing == null ? List.of() : List.copyOf(missing);
        }

        /** Provenance with no masked panels. */
        public Provenance(String layout, String fingerprint, String source, long generation, String fetchedAt, boolean live,
                String businessDate, String updatedAt, String staleAfter, boolean stale, String sutra, int masked, List<String> maskedPanels) {
            this(layout, fingerprint, source, generation, fetchedAt, live, businessDate, updatedAt, staleAfter, stale, sutra, masked, maskedPanels,
                    false, List.of());
        }

        /** Provenance of a live view with nothing masked and no business date of its own. */
        public Provenance(String layout, String fingerprint, String source, long generation, String fetchedAt, boolean live,
                String businessDate, String updatedAt, String staleAfter, boolean stale, String sutra) {
            this(layout, fingerprint, source, generation, fetchedAt, live, businessDate, updatedAt, staleAfter, stale, sutra, 0, List.of());
        }

        /**
         * The same provenance marked partial: the document says some of what makes it did not answer (a grouped page gathered across
         * a cluster with a node down: {@code partial: true} and {@code missing}, one line per node), so the page says so.
         */
        public Provenance withPartial(List<String> what) {
            return new Provenance(layout, fingerprint, source, generation, fetchedAt, live, businessDate, updatedAt, staleAfter, stale, sutra, masked,
                    maskedPanels, true, what);
        }

        /** Provenance with no update time and not stale. */
        public Provenance(String layout, String fingerprint, String source, long generation, String fetchedAt, boolean live, String businessDate) {
            this(layout, fingerprint, source, generation, fetchedAt, live, businessDate, null, null, false, null);
        }

        /** The same provenance with the mask counts of a built view. */
        public Provenance withMasked(int count, List<String> panels) {
            return new Provenance(layout, fingerprint, source, generation, fetchedAt, live, businessDate, updatedAt, staleAfter, stale, sutra, count, panels,
                    partial, missing);
        }
    }

    /**
     * @param id panel id
     * @param kind panel kind
     * @param title resolved title
     * @param code header tag
     * @param key function key
     * @param area {@code main} or {@code right}
     * @param inferred whether inference built or completed it
     * @param explanation why inference chose it
     * @param data kind-specific content
     * @param error set when binding this panel failed; the rest of the view is unaffected
     */
    /**
     * What the console needs of a panel's Sutra Next wiring (RACHANA_REFERENCE.md 7, 8): the events a click fires, the words shown while it waits on
     * an event (set only while it waits), its groups of children (where and when they show) and the source it reads.
     *
     * @param emits the events, each {@code name} and {@code on}
     * @param waits set while the panel waits on an event not fired: what it says instead of data
     * @param children per group of child panels: {@code place} and {@code show}
     * @param source the kind (and pack) of the source it reads, or null
     * @param parent the parent panel's id for a child panel, or null
     */
    @Include(Include.Rule.NON_EMPTY)
    public record Wire(List<Map<String, String>> emits, String waits, List<Map<String, String>> children, Map<String, String> source, String parent) {}

    /**
     * How often the console fetches a panel again ({@code refresh:} in the Sutra, RACHANA_REFERENCE.md 9).
     *
     * @param every seconds between fetches: the fastest the reader may choose
     * @param userCanPause whether the reader may pause it
     */
    public record RefreshView(int every, boolean userCanPause) {}

    /**
     * How fresh a panel with its own {@code source:} is (RACHANA_REFERENCE.md 9), apart from the page's: the connector that answered it and
     * the kind it read, when it was fetched, when that connector last received new data, its threshold and whether it is past it. The
     * console says "updated N s ago", "stale" and "X isn't answering" for that panel from these, falling back to the page's provenance.
     *
     * @param source the connector that answered (or the source the document names), or null
     * @param kind the kind the panel's source reads
     * @param fetchedAt when the source's document was fetched (ISO-8601), or null when it cannot tell (a list of entities)
     * @param updatedAt when the connector last received new data, or null
     * @param staleAfter the connector's threshold (ISO-8601 duration), or null
     * @param stale older than {@code staleAfter}
     */
    @Include(Include.Rule.NON_NULL)
    public record PanelProvenance(String source, String kind, String fetchedAt, String updatedAt, String staleAfter, boolean stale) {}

    /**
     * The state of a panel whose source is a computed kind (DATA_ARCHITECTURE.md › Reactive connectors, section 12.4): never a blank panel. The console draws
     * the result when there is one (dimmed while {@code computing}, amber when {@code stale}), the progress, and the message in words
     * ({@code failed}, {@code refused}); it listens to {@code requestId} on the live channel for progress and for the result when it lands.
     *
     * @param state {@code ready}, {@code computing}, {@code stale}, {@code failed} or {@code refused}
     * @param requestId the correlation id of this panel's read (its events go to this viewer only)
     * @param connector the reactive connector that computes it
     * @param message why it failed or was refused, or what it waits for; null when ready
     * @param progress the latest progress ({@code done}, {@code of}, a partial estimate), or null
     * @param hasResult whether a result (current or last good) is shown
     * @param stamp the result's stamp (pin, computedAt, engine, inputs), or null
     */
    @Include(Include.Rule.NON_NULL)
    public record PanelCompute(String state, String requestId, String connector, String message, Map<String, Object> progress, boolean hasResult,
            Map<String, Object> stamp) {}

    /**
     * One panel of a view: its heading, place, data and state.
     *
     * @param empty nothing to show (the document lacks what the panel asks for); the console says "No data available"
     * @param span the Sutra's width for the panel in columns of a 12-column grid, or null (the whole column)
     * @param height the Sutra's height for the panel in grid rows, or null (as tall as its content)
     */
    @Include(Include.Rule.NON_NULL)
    public record PanelView(
            String id, String kind, String title, String code, String key, String area, boolean inferred,
            String explanation, PanelData data, String error, boolean empty, Integer span, Integer height, String denied, Wire wire, RefreshView refresh,
            Map<String, Object> form, PanelProvenance provenance, PanelCompute compute, List<Map<String, Object>> actions,
            @Include(Include.Rule.NON_EMPTY) List<Notice> notices, String load, String select, String icon,
            @Include(Include.Rule.NON_EMPTY) Map<String, Object> landmark,
            @Include(Include.Rule.NON_EMPTY) Map<String, Object> interact, String asOf, String entry, Integer srcLine,
            @Include(Include.Rule.NON_NULL) Boolean scenario, @Include(Include.Rule.NON_NULL) Boolean reorder, @Include(Include.Rule.NON_NULL) Boolean reparent,
            @Include(Include.Rule.NON_NULL) Map<String, Object> drag, @Include(Include.Rule.NON_NULL) Map<String, Object> drop,
            @Include(Include.Rule.NON_EMPTY) Map<String, Object> on) {

        /** A panel without drag and drop (contract 1.13, SPEC 2.21.9: {@code reorder}, {@code reparent}, {@code drag}, {@code drop} and the gesture lists {@code on}). */
        public PanelView(String id, String kind, String title, String code, String key, String area, boolean inferred,
                String explanation, PanelData data, String error, boolean empty, Integer span, Integer height, String denied, Wire wire, RefreshView refresh,
                Map<String, Object> form, PanelProvenance provenance, PanelCompute compute, List<Map<String, Object>> actions,
                List<Notice> notices, String load, String select, String icon, Map<String, Object> landmark, Map<String, Object> interact, String asOf, String entry,
                Integer srcLine, Boolean scenario) {
            this(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, actions, notices, load, select, icon, landmark, interact, asOf, entry, srcLine, scenario, null, null, null, null, null);
        }

        /** The same panel with its drag and drop (contract 1.13): {@code reorder}, {@code reparent} (true or null), {@code drag {as}}, {@code drop {accepts}}, the gesture lists. */
        public PanelView withGestures(Boolean nextReorder, Boolean nextReparent, Map<String, Object> nextDrag, Map<String, Object> nextDrop, Map<String, Object> nextOn) {
            return new PanelView(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, actions, notices, load, select, icon, landmark, interact, asOf, entry, srcLine, scenario, nextReorder, nextReparent, nextDrag, nextDrop, nextOn);
        }

        /** A panel that reads no what-if entry (contract 1.10, SPEC 2.18.8: a scenario panel says so). */
        public PanelView(String id, String kind, String title, String code, String key, String area, boolean inferred,
                String explanation, PanelData data, String error, boolean empty, Integer span, Integer height, String denied, Wire wire, RefreshView refresh,
                Map<String, Object> form, PanelProvenance provenance, PanelCompute compute, List<Map<String, Object>> actions,
                List<Notice> notices, String load, String select, String icon, Map<String, Object> landmark, Map<String, Object> interact, String asOf, String entry,
                Integer srcLine) {
            this(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, actions, notices, load, select, icon, landmark, interact, asOf, entry, srcLine, null);
        }

        /** The same panel marked a scenario panel (contract 1.10: it reads a what-if entry), or not (null). */
        public PanelView withScenario(Boolean next) {
            return new PanelView(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, actions, notices, load, select, icon, landmark, interact, asOf, entry, srcLine, next, reorder, reparent, drag, drop, on);
        }

        /** A panel without its design-time {@code srcLine}: the line, in the posted text, of the item that made it (only a design build says it). */
        public PanelView(String id, String kind, String title, String code, String key, String area, boolean inferred,
                String explanation, PanelData data, String error, boolean empty, Integer span, Integer height, String denied, Wire wire, RefreshView refresh,
                Map<String, Object> form, PanelProvenance provenance, PanelCompute compute, List<Map<String, Object>> actions,
                List<Notice> notices, String load, String select, String icon, Map<String, Object> landmark, Map<String, Object> interact, String asOf, String entry) {
            this(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, actions, notices, load, select, icon, landmark, interact, asOf, entry, null);
        }

        /** The same panel with its source line (design builds), or none (null). */
        public PanelView withSrcLine(Integer next) {
            return new PanelView(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, actions, notices, load, select, icon, landmark, interact, asOf, entry, next, scenario, reorder, reparent, drag, drop, on);
        }


        /**
         * A panel without {@code interact} and {@code asOf} (contract 1.7, language level 1.7, SPEC 2.15: how the panel joins the page's linked
         * brushing, and the page clock its table follows).
         */
        public PanelView(String id, String kind, String title, String code, String key, String area, boolean inferred,
                String explanation, PanelData data, String error, boolean empty, Integer span, Integer height, String denied, Wire wire, RefreshView refresh,
                Map<String, Object> form, PanelProvenance provenance, PanelCompute compute, List<Map<String, Object>> actions,
                List<Notice> notices, String load, String select, String icon, Map<String, Object> landmark) {
            this(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, actions, notices, load, select, icon, landmark, null, null, null);
        }

        /** A panel without its base {@code entry} (contract 1.7). */
        public PanelView(String id, String kind, String title, String code, String key, String area, boolean inferred,
                String explanation, PanelData data, String error, boolean empty, Integer span, Integer height, String denied, Wire wire, RefreshView refresh,
                Map<String, Object> form, PanelProvenance provenance, PanelCompute compute, List<Map<String, Object>> actions,
                List<Notice> notices, String load, String select, String icon, Map<String, Object> landmark, Map<String, Object> interact, String asOf) {
            this(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, actions, notices, load, select, icon, landmark, interact, asOf, null);
        }

        /** The same panel with the name of the {@code data:} entry its rows come from (contract 1.7), or none (null). */
        public PanelView withEntry(String next) {
            return new PanelView(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, actions, notices, load, select, icon, landmark, interact, asOf, next, srcLine, scenario, reorder, reparent, drag, drop, on);
        }

        /** The same panel with how it joins the page's linked brushing ({@code interact}, contract 1.7), or not (null). */
        public PanelView withInteract(Map<String, Object> next) {
            return new PanelView(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, actions, notices, load, select, icon, landmark, next, asOf, entry, srcLine, scenario, reorder, reparent, drag, drop, on);
        }

        /** The same panel with the page clock its table follows ({@code follow}, {@code fixed} or a date, contract 1.7), or none (null). */
        public PanelView withAsOf(String next) {
            return new PanelView(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, actions, notices, load, select, icon, landmark, interact, next, entry, srcLine, scenario, reorder, reparent, drag, drop, on);
        }

        /** A panel that is not a named landmark (language level 1.4, SPEC 2.11.22 adds it). */
        public PanelView(String id, String kind, String title, String code, String key, String area, boolean inferred,
                String explanation, PanelData data, String error, boolean empty, Integer span, Integer height, String denied, Wire wire, RefreshView refresh,
                Map<String, Object> form, PanelProvenance provenance, PanelCompute compute, List<Map<String, Object>> actions,
                List<Notice> notices, String load, String select, String icon) {
            this(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, actions, notices, load, select, icon, null);
        }

        /** The same panel as a named landmark ({@code {role, label}}, contract 1.5, SPEC 2.11.22), or none (null). */
        public PanelView withLandmark(Map<String, Object> next) {
            return new PanelView(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, actions, notices, load, select, icon, next, interact, asOf, entry, srcLine, scenario, reorder, reparent, drag, drop, on);
        }

        /** A panel without an {@code icon} (contract 1.5 adds it). */
        public PanelView(String id, String kind, String title, String code, String key, String area, boolean inferred,
                String explanation, PanelData data, String error, boolean empty, Integer span, Integer height, String denied, Wire wire, RefreshView refresh,
                Map<String, Object> form, PanelProvenance provenance, PanelCompute compute, List<Map<String, Object>> actions, List<Notice> notices,
                String load, String select) {
            this(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, actions, notices, load, select, null);
        }

        /** The same panel with the icon of its header (contract 1.5, SPEC 2.11.7), or none (null). */
        public PanelView withIcon(String next) {
            return new PanelView(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, actions, notices, load, select, next, landmark, interact, asOf, entry, srcLine, scenario, reorder, reparent, drag, drop, on);
        }

        /** The same panel under another id (an inner panel of a group bound once per element, SPEC 2.11.3: {@code <id>/<n>}). */
        public PanelView withId(String next) {
            return new PanelView(next, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, actions, notices, load, select, icon, landmark, interact, asOf, entry, srcLine, scenario, reorder, reparent, drag, drop, on);
        }

        /** A panel without {@code load} and {@code select} (contract 1.4 adds them). */
        public PanelView(String id, String kind, String title, String code, String key, String area, boolean inferred,
                String explanation, PanelData data, String error, boolean empty, Integer span, Integer height, String denied, Wire wire, RefreshView refresh,
                Map<String, Object> form, PanelProvenance provenance, PanelCompute compute, List<Map<String, Object>> actions, List<Notice> notices) {
            this(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, actions, notices, null, null);
        }

        /** A panel without notices (contract 1.3 adds them). */
        public PanelView(String id, String kind, String title, String code, String key, String area, boolean inferred,
                String explanation, PanelData data, String error, boolean empty, Integer span, Integer height, String denied, Wire wire, RefreshView refresh,
                Map<String, Object> form, PanelProvenance provenance, PanelCompute compute, List<Map<String, Object>> actions) {
            this(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, actions, null);
        }

        /** An empty list of notices is left out of the JSON. */
        public PanelView {
            notices = notices == null || notices.isEmpty() ? null : List.copyOf(notices);
        }

        /** The same panel that reads its data when it is first on screen ({@code load: "visible"}, contract 1.4), or as the Sutra says (null). */
        public PanelView withLoad(String next) {
            return new PanelView(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, actions, notices, next, select, icon, landmark, interact, asOf, entry, srcLine, scenario, reorder, reparent, drag, drop, on);
        }

        /** The same panel that lets the reader select several rows ({@code select: "multi"}, contract 1.4), or one (null). */
        public PanelView withSelect(String next) {
            return new PanelView(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, actions, notices, load, next, icon, landmark, interact, asOf, entry, srcLine, scenario, reorder, reparent, drag, drop, on);
        }

        /** The same panel with the notices on it (contract 1.3, PROTOCOL 11), or none (null). */
        public PanelView withNotices(List<Notice> next) {
            return new PanelView(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, actions, next, load, select, icon, landmark, interact, asOf, entry, srcLine, scenario, reorder, reparent, drag, drop, on);
        }


        /**
         * A panel without buttons ({@code actions}, contract 1.2: the buttons of its header, each {@code {id, label, tone?, confirm?,
         * requires?, effects}}, its effects evaluated over the panel's context).
         */
        public PanelView(String id, String kind, String title, String code, String key, String area, boolean inferred,
                String explanation, PanelData data, String error, boolean empty, Integer span, Integer height, String denied, Wire wire, RefreshView refresh,
                Map<String, Object> form, PanelProvenance provenance, PanelCompute compute) {
            this(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, null);
        }

        /** The same panel with the buttons of its header (contract 1.2), or none (null). */
        public PanelView withActions(List<Map<String, Object>> next) {
            return new PanelView(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, compute, next, notices, load, select, icon, landmark, interact, asOf, entry, srcLine, scenario, reorder, reparent, drag, drop, on);
        }

        /** A panel whose source is not computed. */
        public PanelView(String id, String kind, String title, String code, String key, String area, boolean inferred,
                String explanation, PanelData data, String error, boolean empty, Integer span, Integer height, String denied, Wire wire, RefreshView refresh,
                Map<String, Object> form, PanelProvenance provenance) {
            this(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, null);
        }

        /** The same panel with the state of its computed source (DATA_ARCHITECTURE.md › Reactive connectors, section 12.4), or none (null). */
        public PanelView withCompute(PanelCompute next) {
            return new PanelView(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, provenance, next, actions, notices, load, select, icon, landmark, interact, asOf, entry, srcLine, scenario, reorder, reparent, drag, drop, on);
        }

        /** A panel without a provenance of its own (it reads the page's record). */
        public PanelView(String id, String kind, String title, String code, String key, String area, boolean inferred,
                String explanation, PanelData data, String error, boolean empty, Integer span, Integer height, String denied, Wire wire, RefreshView refresh,
                Map<String, Object> form) {
            this(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, null);
        }

        /** The same panel with the provenance of its own {@code source:} (RACHANA_REFERENCE.md 9), or none (null). */
        public PanelView withProvenance(PanelProvenance next) {
            return new PanelView(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, form, next, compute, actions, notices, load, select, icon, landmark, interact, asOf, entry, srcLine, scenario, reorder, reparent, drag, drop, on);
        }

        /** A panel without a form (RACHANA_REFERENCE.md 10). */
        public PanelView(String id, String kind, String title, String code, String key, String area, boolean inferred,
                String explanation, PanelData data, String error, boolean empty, Integer span, Integer height, String denied, Wire wire, RefreshView refresh) {
            this(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, null);
        }

        /**
         * The same panel with its form for the console ({@code form:}, RACHANA_REFERENCE.md 10): the fields as this viewer may edit them,
         * the rules, the hints, the lookups' choices and, for a table, each row's values; null for none.
         */
        public PanelView withForm(Map<String, Object> next) {
            return new PanelView(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, refresh, next, provenance, compute, actions, notices, load, select, icon, landmark, interact, asOf, entry, srcLine, scenario, reorder, reparent, drag, drop, on);
        }

        /** A panel that does not refresh on its own. */
        public PanelView(String id, String kind, String title, String code, String key, String area, boolean inferred,
                String explanation, PanelData data, String error, boolean empty, Integer span, Integer height, String denied, Wire wire) {
            this(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, null);
        }

        /** The same panel refreshing as the Sutra says ({@code refresh:}, RACHANA_REFERENCE.md 9), or not at all (null). */
        public PanelView withRefresh(RefreshView next) {
            return new PanelView(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, wire, next, form, provenance, compute, actions, notices, load, select, icon, landmark, interact, asOf, entry, srcLine, scenario, reorder, reparent, drag, drop, on);
        }

        /** The same panel showing {@code next} (a mask, a filter), everything else kept. */
        public PanelView withData(PanelData next) {
            return new PanelView(id, kind, title, code, key, area, inferred, explanation, next, error, empty, span, height, denied, wire, refresh, form, provenance, compute, actions, notices, load, select, icon, landmark, interact, asOf, entry, srcLine, scenario, reorder, reparent, drag, drop, on);
        }

        /** A panel without Sutra Next wiring. */
        public PanelView(String id, String kind, String title, String code, String key, String area, boolean inferred,
                String explanation, PanelData data, String error, boolean empty, Integer span, Integer height, String denied) {
            this(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, null);
        }

        /** The same panel with its wiring for the console. */
        public PanelView withWire(Wire next) {
            return new PanelView(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, denied, next, refresh, form, provenance, compute, actions, notices, load, select, icon, landmark, interact, asOf, entry, srcLine, scenario, reorder, reparent, drag, drop, on);
        }

        /** {@code denied} is set when the panel's {@code source} is an entity the caller may not open (no data, no error). */
        public PanelView(String id, String kind, String title, String code, String key, String area, boolean inferred,
                String explanation, PanelData data, String error, boolean empty, Integer span, Integer height) {
            this(id, kind, title, code, key, area, inferred, explanation, data, error, empty, span, height, null);
        }

        /** A panel view with the default size and no extras. */
        public PanelView(String id, String kind, String title, String code, String key, String area, boolean inferred,
                String explanation, PanelData data, String error, boolean empty) {
            this(id, kind, title, code, key, area, inferred, explanation, data, error, empty, null, null);
        }
    }

    /**
     * Rows by name (contract 1.1): what panels of the kinds {@code grid}, {@code tree} and {@code chart} read, so that two panels can read
     * one dataset and a {@code rows} patch reaches both. Unlike the rest of the document its values are raw (numbers, text, booleans,
     * null; a value the reader may not see is {@code {"$masked": true}}, as in the Data Protocol): the painter formats them with each
     * field's {@code fmt}. Exactly one source: {@code values} (rows in the order of {@code fields}) or {@code rows} (objects) written in
     * the document, {@code name} (rows the page hands the painter), {@code arrow}, {@code pages} or {@code server} (read from an address
     * the host allows).
     *
     * @param key the fields that identify a row (needed by {@code rows} patches, selection and links), or none
     * @param fields the fields in order: name, type, label and format
     * @param values the rows as lists in the order of {@code fields}
     * @param rows the rows as objects
     * @param more how many rows the producer left out (the dataset's limit), or 0
     * @param name a dataset the page hands the painter by this name
     * @param arrow an Arrow IPC stream or file
     * @param pages REST pages read as the reader scrolls
     * @param server a server-side row model (sort, filter, group and pivot answered by the server)
     * @param live a live table of the Data Protocol read a window at a time and followed by key (contract 1.2, panel kind {@code live})
     * @param feed the state of the feed behind a live table as it was when the view was built (contract 1.6): the host sets it, the
     *     painter shows it until the stream's own {@code status} messages (PROTOCOL 8.7) say otherwise
     */
    @Include(Include.Rule.NON_DEFAULT)
    public record Dataset(List<String> key, List<DataField> fields, List<List<Object>> values, List<Map<String, Object>> rows, int more,
            String name, ArrowRef arrow, PagesRef pages, ServerRef server, LiveRef live, RdpRef rdp, FeedState feed,
            @Include(Include.Rule.NON_NULL) Map<String, Object> whatIf, @Include(Include.Rule.NON_NULL) Boolean preview,
            @Include(Include.Rule.NON_NULL) Map<String, Object> job) {

        /** A dataset of contract 1.12 and before (not the runs of a job, contract 1.13). */
        public Dataset(List<String> key, List<DataField> fields, List<List<Object>> values, List<Map<String, Object>> rows, int more,
                String name, ArrowRef arrow, PagesRef pages, ServerRef server, LiveRef live, RdpRef rdp, FeedState feed, Map<String, Object> whatIf, Boolean preview) {
            this(key, fields, values, rows, more, name, arrow, pages, server, live, rdp, feed, whatIf, preview, null);
        }

        /** The same dataset as the runs of a job entry (contract 1.13, SPEC 2.21.2): {@code {action, scope, last}}. */
        public Dataset withJob(Map<String, Object> next) {
            return new Dataset(key, fields, values, rows, more, name, arrow, pages, server, live, rdp, feed, whatIf, preview, next);
        }

        /** A dataset of contract 1.9 and before (not the answer of a what-if entry, contract 1.10). */
        public Dataset(List<String> key, List<DataField> fields, List<List<Object>> values, List<Map<String, Object>> rows, int more,
                String name, ArrowRef arrow, PagesRef pages, ServerRef server, LiveRef live, RdpRef rdp, FeedState feed) {
            this(key, fields, values, rows, more, name, arrow, pages, server, live, rdp, feed, null, null);
        }

        /**
         * The same dataset as the answer of a what-if entry (contract 1.10, SPEC 2.18.8): {@code {action, inputs, every, preview?}}, the
         * inputs evaluated for the bind.
         */
        public Dataset withWhatIf(Map<String, Object> next) {
            return new Dataset(key, fields, values, rows, more, name, arrow, pages, server, live, rdp, feed, next, preview, job);
        }

        /** A dataset of contract 1.5 and before (no feed state, contract 1.6). */
        public Dataset(List<String> key, List<DataField> fields, List<List<Object>> values, List<Map<String, Object>> rows, int more,
                String name, ArrowRef arrow, PagesRef pages, ServerRef server, LiveRef live, RdpRef rdp) {
            this(key, fields, values, rows, more, name, arrow, pages, server, live, rdp, null);
        }

        /** A dataset of contract 1.3 and before (no Data Protocol source, contract 1.4). */
        public Dataset(List<String> key, List<DataField> fields, List<List<Object>> values, List<Map<String, Object>> rows, int more,
                String name, ArrowRef arrow, PagesRef pages, ServerRef server, LiveRef live) {
            this(key, fields, values, rows, more, name, arrow, pages, server, live, null);
        }

        /** A dataset of contract 1.1 (no live table). */
        public Dataset(List<String> key, List<DataField> fields, List<List<Object>> values, List<Map<String, Object>> rows, int more,
                String name, ArrowRef arrow, PagesRef pages, ServerRef server) {
            this(key, fields, values, rows, more, name, arrow, pages, server, null);
        }

        /** Inline rows in the order of their fields. */
        public static Dataset of(List<String> key, List<DataField> fields, List<List<Object>> values, int more) {
            return new Dataset(key, fields, values, null, more, null, null, null, null);
        }
    }

    /**
     * One field of a dataset.
     *
     * @param name the field's name (a row's property; the column of {@code values})
     * @param type {@code string}, {@code number}, {@code boolean}, {@code date} or {@code datetime}
     * @param label the words a heading shows, or none (the name)
     * @param fmt the format its values print with (a format name: {@code amount0}, {@code pct2}, {@code date}), or none
     */
    @Include(Include.Rule.NON_DEFAULT)
    public record DataField(String name, String type, String label, String fmt) {}

    /**
     * An Arrow IPC stream or file: read from {@code url}, or carried in the document as {@code base64}.
     *
     * @param url its address
     * @param base64 its bytes
     */
    @Include(Include.Rule.NON_DEFAULT)
    public record ArrowRef(String url, String base64) {}

    /**
     * REST pages ({@code GET <url>?limit=&offset=}, or {@code &cursor=}), answered {@code {rows, total?, next?}}.
     *
     * @param url the address
     * @param size rows per page (0: the painter's)
     * @param mode {@code offset} or {@code cursor}
     * @param total the rows in all, when known
     * @param sort {@code server}: sorting travels to the server; else the pages read are sorted
     * @param filter {@code server}: filters travel to the server; else the pages read are filtered
     */
    @Include(Include.Rule.NON_DEFAULT)
    public record PagesRef(String url, int size, String mode, long total, String sort, String filter) {}

    /**
     * A server-side row model: the painter POSTs {@code {startRow, endRow, sortModel, filterModel, rowGroupCols, groupKeys, valueCols}}
     * and the server answers {@code {rows, rowCount}} (CONTRACTS of Drishti Elements).
     *
     * @param url the address
     */
    @Include(Include.Rule.NON_DEFAULT)
    public record ServerRef(String url) {}

    /**
     * Contract 1.4: a dataset the painter reads from a Data Protocol host itself ({@code rdpSource}): the table, an optional query document
     * (PROTOCOL 6) and the base address of the host's resource when it is not the page's. The view carries no rows for it.
     */
    @Include(Include.Rule.NON_NULL)
    public record RdpRef(String table, Map<String, Object> query, String base) {}

    /**
     * A live table of the Data Protocol (contract 1.2, PROTOCOL 16): the painter reads the first {@code window} rows of the query (the
     * panel's order, this filter) through the data client the page hands it, subscribes with those keys as its window ({@code top}: new rows
     * of a newest-first order inserted on top) and applies the patches; a gap reads the page again.
     *
     * @param table the host's table
     * @param window the rows read and followed at a time
     * @param top whether new rows are inserted on top
     * @param filter the rows' condition as a filter tree (PROTOCOL 7), or none
     * @param edit how the painter offers the table's guarded edit path: {@code cells} or {@code beside}; null: read only (the panel's
     *     {@code edit}, language 1.2). The columns offered are those the table's schema lists under {@code write} for the reader
     * @param everyMs the least time between paints of this entry's changes, in milliseconds (the entry's {@code live.every}, language 1.5;
     *     contract 1.6); null: one animation frame
     * @param tail for an appending table, the rows kept (the entry's {@code live.tail}; contract 1.6); null: the table's {@code append.window}
     * @param flash {@code changes}: a changed cell flashes once, respecting reduced motion (the entry's {@code live.flash}; contract 1.6);
     *     null: no flash
     */
    @Include(Include.Rule.NON_DEFAULT)
    public record LiveRef(String table, int window, boolean top, Map<String, Object> filter, String edit, Long everyMs, Integer tail, String flash) {

        /** A live table of contract 1.5 and before (no paint rate, tail or flash). */
        public LiveRef(String table, int window, boolean top, Map<String, Object> filter, String edit) {
            this(table, window, top, filter, edit, null, null, null);
        }

        /** A read-only live table. */
        public LiveRef(String table, int window, boolean top, Map<String, Object> filter) {
            this(table, window, top, filter, null);
        }

        /** Whether this reference carries what contract 1.6 adds. */
        public boolean uses16() {
            return everyMs != null || tail != null || flash != null;
        }

        /** This reference as a painter of contract 1.5 gets it: without what contract 1.6 adds. */
        public LiveRef forPainter15() {
            return uses16() ? new LiveRef(table, window, top, filter, edit) : this;
        }
    }

    /**
     * The state of the feed behind a live table, as first painted (contract 1.6, PROTOCOL 8.7). Nothing here names a source, a tool or a cursor.
     *
     * @param state {@code live}, {@code waiting}, {@code stale} or {@code off}
     * @param since when the state began (an ISO-8601 instant), or null
     * @param reason the words that say why (for {@code waiting}, {@code stale} and {@code off}), or null
     */
    @Include(Include.Rule.NON_DEFAULT)
    public record FeedState(String state, String since, String reason) {

        /** The words {@code state} takes. */
        public static final List<String> STATES = List.of("live", "waiting", "stale", "off");
    }
}
