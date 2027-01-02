/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * A module's kind manifest (SPEC 2.11.14, language level 1.4): a panel kind of the host that its own component draws (registered with the
 * painter's {@code registerKind}). Core checks a panel against it and writes the options evaluated; it never binds the kind's data.
 * Read with {@link #of}, which refuses a manifest that cannot stand ({@link IllegalArgumentException}). Immutable.
 *
 * @param kind {@code <module>.<name>}
 * @param label what an author and a reader call it
 * @param options the panel's own keys, in written order
 * @param events the triggers the component fires
 * @param alt the text alternative (a template)
 * @param doc what the kind is for, or null
 */
public record HostKind(String kind, String label, Map<String, Option> options, List<String> events, String alt, String doc) {

    /** A host kind's name: dotted, so it never meets a kind of Core. */
    public static final Pattern NAME = Pattern.compile("[a-z][a-z0-9-]*(\\.[a-z][a-z0-9-]*)+");
    /** An option's or an event's name. */
    public static final Pattern KEY = Pattern.compile("[a-z][A-Za-z0-9-]{0,39}");
    /** The types of an option. */
    public static final List<String> TYPES = List.of("text", "integer", "number", "boolean", "list", "expression", "template");
    /** The keys of a manifest and of one option. */
    public static final java.util.Set<String> KEYS = Ordered.set("kind", "label", "options", "events", "alt", "doc");
    public static final java.util.Set<String> OPTION_KEYS = Ordered.set("type", "required", "values", "min", "max", "doc");
    /** The most options and events. */
    public static final int MAX_OPTIONS = 24;
    public static final int MAX_EVENTS = 8;
    /** The keys every panel takes: an option may not take one of these names. */
    public static final java.util.Set<String> COMMON = Ordered.set("id", "kind", "title", "key", "code", "area", "infer", "columns", "body", "panels",
            "description", "doc", "load", "select", "icon", "span", "height", "requires", "refresh", "order", "section", "collapsible", "form",
            "phone", "when", "where", "source", "emits", "waits", "children", "on", "actions", "row-actions", "alt", "use", "with", "as");

    /** One option of the kind: its type, whether it must be written, the closed list of a text's values, the bounds of a number. */
    public record Option(String type, boolean required, List<String> values, java.math.BigDecimal min, java.math.BigDecimal max, String doc) {
        /** The values copied; none when null. */
        public Option {
            values = values == null ? List.of() : List.copyOf(values);
        }
    }

    /** The options and events copied. */
    public HostKind {
        options = Ordered.copy(options);
        events = List.copyOf(events);
    }

    /** The manifest read from its mapping (YAML or JSON as plain values). */
    public static HostKind of(Map<String, ?> m) {
        for (String k : m.keySet()) {
            if (!KEYS.contains(k)) {
                throw new IllegalArgumentException("a kind manifest takes " + String.join(", ", KEYS) + ", not '" + k + "'");
            }
        }
        String kind = m.get("kind") instanceof String s ? s : null;
        if (kind == null || !NAME.matcher(kind).matches()) {
            throw new IllegalArgumentException("a host kind is named <module>.<name> (bi.report), not '" + m.get("kind") + "'");
        }
        String label = m.get("label") instanceof String s && !s.isBlank() ? s : null;
        if (label == null) {
            throw new IllegalArgumentException("host kind " + kind + " needs a label");
        }
        String alt = m.get("alt") instanceof String s && !s.isBlank() ? s : null;
        if (alt == null) {
            throw new IllegalArgumentException("host kind " + kind + " needs alt: the text alternative shown where its component is not drawn");
        }
        Map<String, Option> options = new LinkedHashMap<>();
        if (m.get("options") != null) {
            if (!(m.get("options") instanceof Map<?, ?> om) || om.size() > MAX_OPTIONS) {
                throw new IllegalArgumentException("host kind " + kind + ": options is a mapping of at most " + MAX_OPTIONS + " names");
            }
            om.forEach((k, v) -> options.put(String.valueOf(k), option(kind, String.valueOf(k), v)));
        }
        List<String> events = new ArrayList<>();
        if (m.get("events") != null) {
            if (!(m.get("events") instanceof List<?> l) || l.size() > MAX_EVENTS) {
                throw new IllegalArgumentException("host kind " + kind + ": events is a list of at most " + MAX_EVENTS + " names");
            }
            for (Object e : l) {
                String n = String.valueOf(e);
                if (!KEY.matcher(n).matches() || events.contains(n) || Effects.TRIGGERS.contains(n)) {
                    throw new IllegalArgumentException("host kind " + kind + ": event '" + n + "' is a new name of letters, digits and -");
                }
                events.add(n);
            }
        }
        return new HostKind(kind, label, options, events, alt, m.get("doc") instanceof String d ? d : null);
    }

    private static Option option(String kind, String name, Object raw) {
        if (!KEY.matcher(name).matches() || COMMON.contains(name)) {
            throw new IllegalArgumentException("host kind " + kind + ": option '" + name + "' is a name of letters, digits and - that no panel key has");
        }
        if (!(raw instanceof Map<?, ?> o)) {
            throw new IllegalArgumentException("host kind " + kind + ": option " + name + " is { type, required?, values?, min?, max?, doc? }");
        }
        for (Object k : o.keySet()) {
            if (!OPTION_KEYS.contains(String.valueOf(k))) {
                throw new IllegalArgumentException("host kind " + kind + ": option " + name + " takes " + String.join(", ", OPTION_KEYS) + ", not '" + k + "'");
            }
        }
        String type = o.get("type") instanceof String t ? t : null;
        if (type == null || !TYPES.contains(type)) {
            throw new IllegalArgumentException("host kind " + kind + ": option " + name + "'s type is one of " + String.join(", ", TYPES));
        }
        List<String> values = new ArrayList<>();
        if (o.get("values") != null) {
            if (!"text".equals(type) || !(o.get("values") instanceof List<?> l) || l.isEmpty()) {
                throw new IllegalArgumentException("host kind " + kind + ": option " + name + "'s values are the closed list of a text option");
            }
            l.forEach(v -> values.add(String.valueOf(v)));
        }
        java.math.BigDecimal min = bound(kind, name, type, o.get("min"));
        java.math.BigDecimal max = bound(kind, name, type, o.get("max"));
        boolean required = Boolean.TRUE.equals(o.get("required"));
        return new Option(type, required, values, min, max, o.get("doc") instanceof String d ? d : null);
    }

    private static java.math.BigDecimal bound(String kind, String name, String type, Object v) {
        if (v == null) {
            return null;
        }
        if (!("integer".equals(type) || "number".equals(type)) || !(v instanceof Number n)) {
            throw new IllegalArgumentException("host kind " + kind + ": option " + name + "'s min and max bound an integer or a number option");
        }
        return new java.math.BigDecimal(n.toString());
    }
}
