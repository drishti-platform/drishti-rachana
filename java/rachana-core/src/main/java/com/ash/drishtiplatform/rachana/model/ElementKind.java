/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.List;
import java.util.Map;

/**
 * One Elements kind as the {@code elements} profile reads it (SPEC 2.19.1, language level 1.11): an entry of an Elements release's kind
 * manifest ({@code drishti_kinds.json}) with its option schema resolved. Read by {@link ElementsManifest#load}; immutable.
 *
 * @param kind {@code el.<name>}
 * @param label what an author and a reader call it
 * @param tag the custom element
 * @param library the library the painter loads
 * @param genui {@code offered} or {@code not-offered} (the generated path only)
 * @param use the Core construct to write instead, or null
 * @param slots how many slots it lists (a container: no Sutra places it at this level)
 * @param schemaFile the schema file its {@code schema} pointer names (a key of the head's {@code schemas})
 * @param schema the element's schema ({@code $defs/<tag>} of that file)
 * @param options the options by name, in written order
 * @param events the events, in written order
 * @param details the detail of each event, by event
 * @param bind the two-way binds by property
 * @param data the data places, in written order
 * @param alt the default text alternative
 * @param altRequired whether a panel must write its own {@code alt}
 */
public record ElementKind(String kind, String label, String tag, String library, String genui, String use, int slots, String schemaFile,
        Map<String, Object> schema, Map<String, Option> options, List<String> events, Map<String, Detail> details, Map<String, Bind> bind,
        List<DataPlace> data, String alt, boolean altRequired) {

    /** One option: its class ({@code value}, {@code expression}, {@code data}, {@code code-only}) and its marks. */
    public record Option(String cls, String type, boolean required, boolean host, boolean loose, boolean untyped, List<String> values) {
        /** The values copied; none when null. */
        public Option {
            values = values == null ? List.of() : List.copyOf(values);
        }
    }

    /**
     * An event's detail (SPEC 2.19.1): {@code none} for {@code {"type": "null"}}; otherwise the closed object it names (a {@code $ref}
     * resolved), {@code nullable} when it is {@code anyOf} of that object and {@code null}.
     */
    public record Detail(boolean none, boolean nullable, Map<String, Object> object) {}

    /** A two-way bind: the event that writes it back and the detail field it reads ({@code .} for the whole detail). */
    public record Bind(String event, String detail) {}

    /** A data place: its path (dots included, as the manifest writes it) and its shape ({@code rows}, {@code record} or a type name). */
    public record DataPlace(String path, String shape) {}

    /** The maps and lists are copied. */
    public ElementKind {
        options = Ordered.copy(options);
        events = List.copyOf(events);
        details = Ordered.copy(details);
        bind = Ordered.copy(bind);
        data = List.copyOf(data);
    }

    /** Whether no Sutra places it (SPEC 2.19.8): it names {@code use} or lists slots. */
    public boolean unplaced() {
        return use != null || slots > 0;
    }

    /** The data place at {@code path}, or null. */
    public DataPlace place(String path) {
        for (DataPlace d : data) {
            if (d.path().equals(path)) {
                return d;
            }
        }
        return null;
    }
}
