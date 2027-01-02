/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

import com.ash.drishtiplatform.rachana.el.EvalContext;
import java.util.Map;
import java.util.Set;

/**
 * What one view's panels bind against: the entity viewed ({@code doc}, may be null for a view of no entity), its layout, the
 * evaluation context, the linked entities fetched ({@code linked}), those still being fetched ({@code pending}) and those the viewer may
 * not open ({@code denied}), the map panels' lookups, and {@code host}: what the host's own panel binders read (its links, provenance,
 * fingerprint; Core never reads it), and {@code datasets}: where the panels of language 1.1 that read a dataset put theirs (one map per
 * view, shared by every context derived from it; ViewModel contract 1.1), and {@code level}: the language level of the Sutra bound (SPEC 2.1;
 * null for one not read from a text), for the rules a level changes (a timeline's order from 1.4, SPEC 2.11.9).
 */
public record BindContext(
        Entity doc,
        Layout layout,
        EvalContext eval,
        Map<EntityRef, Entity> linked,
        Set<EntityRef> pending,
        Set<EntityRef> denied,
        Map<String, MapSupport.Lookup> maps,
        Object host,
        Map<String, com.ash.drishtiplatform.rachana.view.ViewModel.Dataset> datasets,
        String level,
        Map<String, Map<String, Object>> flows) {

    /** A binding that gives no flow its draft (level 1.10). */
    public BindContext(Entity doc, Layout layout, EvalContext eval, Map<EntityRef, Entity> linked, Set<EntityRef> pending, Set<EntityRef> denied,
            Map<String, MapSupport.Lookup> maps, Object host, Map<String, com.ash.drishtiplatform.rachana.view.ViewModel.Dataset> datasets, String level) {
        this(doc, layout, eval, linked, pending, denied, maps, host, datasets, level, null);
    }

    /** A binding of a Sutra whose level is not known (every rule of the level it was written at holds below 1.4). */
    public BindContext(Entity doc, Layout layout, EvalContext eval, Map<EntityRef, Entity> linked, Set<EntityRef> pending, Set<EntityRef> denied,
            Map<String, MapSupport.Lookup> maps, Object host, Map<String, com.ash.drishtiplatform.rachana.view.ViewModel.Dataset> datasets) {
        this(doc, layout, eval, linked, pending, denied, maps, host, datasets, null);
    }

    /** A binding whose dataset panels gather their datasets in a map of its own. */
    public BindContext(Entity doc, Layout layout, EvalContext eval, Map<EntityRef, Entity> linked, Set<EntityRef> pending, Set<EntityRef> denied,
            Map<String, MapSupport.Lookup> maps, Object host) {
        this(doc, layout, eval, linked, pending, denied, maps, host, null);
    }

    /** Fills what was left out: no datasets, the written layout, no linked rows. */
    public BindContext {
        datasets = datasets == null ? new java.util.LinkedHashMap<>() : datasets;
        layout = layout == null ? Layout.written(null) : layout;
        linked = linked == null ? Map.of() : linked;
        pending = pending == null ? Set.of() : pending;
        denied = denied == null ? Set.of() : denied;
        maps = maps == null ? Map.of() : maps;
        flows = flows == null ? Map.of() : flows;
    }

    /** A context of one entity with nothing linked. */
    /** The same binding of a Sutra of language level {@code next}. */
    public BindContext atLevel(String next) {
        return new BindContext(doc, layout, eval, linked, pending, denied, maps, host, datasets, next, flows);
    }

    /** Whether the Sutra bound is of language level {@code minimum} or later. */
    public boolean atLeast(String minimum) {
        return level != null && com.ash.drishtiplatform.rachana.model.PanelKind.compareLevels(level, minimum) >= 0;
    }

    /** A context over one record with nothing linked. */
    public static BindContext of(Entity doc, Layout layout, EvalContext eval) {
        return new BindContext(doc, layout, eval, null, null, null, null, null);
    }

    /** The same binding read in another evaluation context (a tab's element is {@code @}). */
    public BindContext withEval(EvalContext next) {
        return new BindContext(doc, layout, next, linked, pending, denied, maps, host, datasets, level, flows);
    }
}
