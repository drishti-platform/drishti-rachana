/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The options of the four flow kinds of language 1.3 ({@code spans}, {@code sequence}, {@code thread}, {@code board}; SPEC 2.3 "Since 1.3"):
 * which are field names, which are shaped values (a list of figures, a word map, a second dataset), and the words they take. The names
 * of the fields themselves are checked against the rows at bind (RCH-2029). Static, stateless.
 */
public final class FlowOptions {

    private static final Pattern FIELD = Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,63}");
    private static final Pattern WORD = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final Set<String> FIELDS = Ordered.set("rowKey", "start", "end", "parent", "label", "status", "category", "after", "from", "to", "at",
            "critical", "author", "message", "thread", "role", "state", "labels", "column", "card", "lane", "measure");
    private static final Set<String> TONES = Ordered.set("pos", "neg", "link", "accent", "ok", "warn", "bad", "muted", "inactive");
    private static final Set<String> LINES = Ordered.set("solid", "dashed", "dotted");
    private static final Set<String> ENDS = Ordered.set("arrow", "bar", "none");

    private FlowOptions() {}

    /** Whether the kind is one of the four over flows of events: spans, sequence, thread and board. */
    public static boolean is(PanelKind kind) {
        return kind == PanelKind.SPANS || kind == PanelKind.SEQUENCE || kind == PanelKind.THREAD || kind == PanelKind.BOARD;
    }

    /** Why {@code value} is not valid for {@code option} of a flow kind; empty when it is (or when the option is not one of these). */
    static Optional<String> problem(String what, String option, Object value) {
        if (FIELDS.contains(option)) {
            return value instanceof String s && FIELD.matcher(s).matches() ? Optional.empty()
                    : Optional.of(what + " is a field name of the rows (such as status), not '" + value + "'");
        }
        switch (option) {
            case "chips":
                return value instanceof String s && FIELD.matcher(s).matches() || value instanceof List<?> l && !l.isEmpty() && l.stream().allMatch(
                        x -> x instanceof String t && FIELD.matcher(t).matches()) ? Optional.empty()
                        : Optional.of(what + " is a field name or a list of field names, not '" + value + "'");
            case "fmt":
                return value instanceof String ? Optional.empty() : Optional.of(what + " is a format name, not '" + value + "'");
            case "measures":
                return measures(what, value);
            case "tones":
                return words(what, value, "a tone", TONES);
            case "statuses":
                return styles(what, value, true);
            case "states":
                return styles(what, value, false);
            case "stages":
                return stages(what, value);
            case "participants":
                return second(what, value, Ordered.set("rows", "id", "label", "group"), List.of("rows", "id", "label"));
            case "counts":
                return second(what, value, Ordered.set("rows", "column", "count", "lane"), List.of("rows", "column", "count"));
            default:
                return Optional.empty();
        }
    }

    private static Optional<String> measures(String what, Object value) {
        if (!(value instanceof List<?> l) || l.isEmpty() || l.size() > 8) {
            return Optional.of(what + " is a list of 1 to 8 { field, label?, fmt?, additive? }, not '" + value + "'");
        }
        for (Object o : l) {
            if (!(o instanceof Map<?, ?> m) || !(m.get("field") instanceof String f) || !FIELD.matcher(f).matches()
                    || !Ordered.set("field", "label", "fmt", "additive").containsAll(m.keySet())
                    || m.get("additive") != null && !(m.get("additive") instanceof Boolean)) {
                return Optional.of(what + " takes items { field, label?, fmt?, additive? } with a field name, not '" + o + "'");
            }
        }
        return Optional.empty();
    }

    private static Optional<String> words(String what, Object value, String of, Set<String> allowed) {
        if (!(value instanceof Map<?, ?> m) || m.isEmpty()) {
            return Optional.of(what + " is a mapping from a word to " + of + ", not '" + value + "'");
        }
        for (Map.Entry<?, ?> e : m.entrySet()) {
            if (!(e.getKey() instanceof String k) || !WORD.matcher(k).matches()) {
                return Optional.of(what + " has the key '" + e.getKey() + "', which is not a word (letters, digits, _ and -)");
            }
            if (!(e.getValue() instanceof String t) || !allowed.contains(t)) {
                return Optional.of(what + " gives '" + k + "' the tone '" + e.getValue() + "'; a tone is one of " + String.join(", ", allowed));
            }
        }
        return Optional.empty();
    }

    private static Optional<String> styles(String what, Object value, boolean sequence) {
        if (!(value instanceof Map<?, ?> m) || m.isEmpty()) {
            return Optional.of(what + " is a mapping from a word to { label, tone" + (sequence ? ", line, end" : "") + " }, not '" + value + "'");
        }
        Set<String> keys = sequence ? Ordered.set("label", "tone", "line", "end") : Ordered.set("label", "tone");
        for (Map.Entry<?, ?> e : m.entrySet()) {
            if (!(e.getKey() instanceof String k) || !WORD.matcher(k).matches()) {
                return Optional.of(what + " has the key '" + e.getKey() + "', which is not a word (letters, digits, _ and -)");
            }
            if (!(e.getValue() instanceof Map<?, ?> s) || !keys.containsAll(s.keySet()) || !(s.get("label") instanceof String)) {
                return Optional.of(what + " gives '" + k + "' { label, tone" + (sequence ? ", line, end" : "") + " } with a label, not '" + e.getValue() + "'");
            }
            if (s.get("tone") != null && !TONES.contains(s.get("tone"))) {
                return Optional.of(what + " gives '" + k + "' the tone '" + s.get("tone") + "'; a tone is one of " + String.join(", ", TONES));
            }
            if (s.get("line") != null && !LINES.contains(s.get("line")) || s.get("end") != null && !ENDS.contains(s.get("end"))) {
                return Optional.of(what + " gives '" + k + "' a line of solid, dashed or dotted and an end of arrow, bar or none");
            }
        }
        return Optional.empty();
    }

    private static Optional<String> stages(String what, Object value) {
        if (!(value instanceof List<?> l) || l.isEmpty() || l.size() > 40) {
            return Optional.of(what + " is a list of 1 to 40 { value, label }, in the order the columns are drawn, not '" + value + "'");
        }
        for (Object o : l) {
            if (!(o instanceof Map<?, ?> m) || m.get("value") == null || m.get("value") instanceof Map<?, ?> || m.get("value") instanceof List<?>
                    || !Ordered.set("value", "label").containsAll(m.keySet())) {
                return Optional.of(what + " takes items { value, label }, not '" + o + "'");
            }
        }
        return Optional.empty();
    }

    private static Optional<String> second(String what, Object value, Set<String> keys, List<String> required) {
        if (!(value instanceof Map<?, ?> m) || !keys.containsAll(m.keySet()) || !m.keySet().containsAll(required)) {
            return Optional.of(what + " is { " + String.join(", ", required) + " } (and " + String.join(", ", keys.stream().filter(k -> !required.contains(k)).sorted().toList())
                    + " if you like): rows names an entry of data: ($.entry), the others field names of its rows, not '" + value + "'");
        }
        for (Map.Entry<?, ?> e : m.entrySet()) {
            boolean ok = "rows".equals(e.getKey()) ? e.getValue() instanceof String : e.getValue() instanceof String s && FIELD.matcher(s).matches();
            if (!ok) {
                return Optional.of(what + " has '" + e.getKey() + "': " + ("rows".equals(e.getKey()) ? "an expression written as text" : "a field name") + ", not '"
                        + e.getValue() + "'");
            }
        }
        return Optional.empty();
    }

    /** The JSON Schema of a flow kind's option, or null when the option is a plain word, a number or an expression (the schema generator). */
    public static java.util.Map<String, Object> schema(String option) {
        if (FIELDS.contains(option)) {
            return Ordered.map("type", "string", "pattern", "^" + FIELD.pattern() + "$", "description", "A field name of the rows");
        }
        java.util.Map<String, Object> word = Ordered.map("type", "string", "pattern", "^" + WORD.pattern() + "$");
        java.util.Map<String, Object> label = Ordered.map("type", "string");
        switch (option) {
            case "chips":
                return Ordered.map("oneOf", List.of(Ordered.map("type", "string", "pattern", "^" + FIELD.pattern() + "$"),
                        Ordered.map("type", "array", "minItems", 1, "items", Ordered.map("type", "string", "pattern", "^" + FIELD.pattern() + "$"))));
            case "measures":
                return Ordered.map("type", "array", "minItems", 1, "maxItems", 8, "items", Ordered.map("type", "object", "required", List.of("field"),
                        "additionalProperties", false, "properties", Ordered.map("field", Ordered.map("type", "string", "pattern", "^" + FIELD.pattern() + "$"),
                                "label", label, "fmt", label, "additive", Ordered.map("type", "boolean"))));
            case "tones":
                return Ordered.map("type", "object", "propertyNames", word, "additionalProperties", Ordered.map("enum", List.copyOf(TONES)));
            case "statuses":
            case "states": {
                boolean sequence = option.equals("statuses");
                java.util.Map<String, Object> props = new java.util.LinkedHashMap<>(Ordered.map("label", label, "tone", Ordered.map("enum", List.copyOf(TONES))));
                if (sequence) {
                    props.put("line", Ordered.map("enum", List.copyOf(LINES)));
                    props.put("end", Ordered.map("enum", List.copyOf(ENDS)));
                }
                return Ordered.map("type", "object", "propertyNames", word, "additionalProperties", Ordered.map("type", "object", "required", List.of("label"),
                        "additionalProperties", false, "properties", props));
            }
            case "stages":
                return Ordered.map("type", "array", "minItems", 1, "maxItems", 40, "items", Ordered.map("type", "object", "required", List.of("value"),
                        "additionalProperties", false, "properties", Ordered.map("value", Ordered.map("type", List.of("string", "number", "boolean")), "label", label)));
            case "participants":
                return second(List.of("rows", "id", "label"), List.of("rows", "id", "label", "group"));
            case "counts":
                return second(List.of("rows", "column", "count"), List.of("rows", "column", "count", "lane"));
            default:
                return null;
        }
    }

    private static java.util.Map<String, Object> second(List<String> required, List<String> all) {
        java.util.Map<String, Object> props = new java.util.LinkedHashMap<>();
        all.forEach(k -> props.put(k, Ordered.map("type", "string")));
        return Ordered.map("type", "object", "required", required, "additionalProperties", false, "properties", props);
    }
}
