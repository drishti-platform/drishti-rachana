/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana;

import com.ash.drishtiplatform.rachana.model.Ordered;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * The per-request answer schema of a constrained model (Sutra S3): what a decoder may write, built from what the request offers, so that
 * an id, a column or a format outside the offer cannot be produced at all. Plain data in, plain data out (the JavaScript bundle runs the
 * same code and must print the same bytes; the golden {@code conformance/answer-schema.golden.json} is checked on both sides).
 *
 * <p>The answer is {@code {reasoning, panels: [{use, with}]}}. {@code reasoning} comes first and is capped ({@link #REASONING_MAX}
 * characters); each panel is one of the offered fragments ({@code use} is a one-value enum), with only its own parameters. Only the
 * keywords every decoder takes are used: {@code type, properties, required, additionalProperties, enum, items, anyOf, minItems, maxItems,
 * maxLength}; no {@code $ref}, {@code pattern}, {@code format} or {@code const}.
 *
 * <p>The offer: {@code {fragments: [{id, params: {name: {type, required, options}}}], tables: {name: {columns: [names]}}, formats: [names]}}.
 * {@link #fragment(String, Map)} makes a fragment entry from a library's plain fragment file.
 *
 * <p>The two endings without a view ride in {@code reasoning}, so the schema stays one shape: an answer whose reasoning starts with
 * {@link #DECLINED} or {@link #ASK} is a decline or a question back, its words are the rest of the reasoning, and its panels (the one
 * floor panel the prompt card asks for, so that the answer still fits the schema) are never drawn. {@link #read(Object)} is the one
 * reader of an answer: the server and the evaluation (through the bundle) both call it.
 */
public final class AnswerSchema {

    /** The cap of the free {@code reasoning} field, in characters. */
    public static final int REASONING_MAX = 400;
    /** The most panels an answer holds. */
    public static final int PANELS_MAX = 12;
    /** The opening of a reasoning that declines: the rest is said to the person. */
    public static final String DECLINED = "DECLINED:";
    /** The opening of a reasoning that asks the person back: the rest is the question. */
    public static final String ASK = "ASK:";

    private AnswerSchema() {}

    /** The offered fragment of a library's plain fragment file: {@code {id: "lib/name@version", params}}. */
    public static Map<String, Object> fragment(String library, Map<String, Object> file) {
        Map<String, Object> params = new LinkedHashMap<>();
        if (file.get("params") instanceof Map<?, ?> m) {
            for (Map.Entry<?, ?> e : m.entrySet()) {
                Map<String, Object> p = new LinkedHashMap<>();
                if (e.getValue() instanceof Map<?, ?> pm) {
                    p.put("type", String.valueOf(pm.get("type")));
                    p.put("required", Boolean.TRUE.equals(pm.get("required")));
                    if (pm.get("options") instanceof List<?> o) {
                        p.put("options", new ArrayList<>(o.stream().map(String::valueOf).toList()));
                    }
                }
                params.put(String.valueOf(e.getKey()), p);
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", library + "/" + file.get("fragment") + "@" + file.get("version"));
        out.put("params", params);
        if (file.get("slots") instanceof Map<?, ?> sl && !sl.isEmpty()) {
            out.put("slots", Boolean.TRUE);
        }
        return out;
    }

    /** The schema of one offer. */
    public static Map<String, Object> build(Map<String, Object> offer) {
        List<String> columns = new ArrayList<>(new TreeSet<>(columnsOf(offer)));
        List<String> formats = strings(offer.get("formats"));
        List<Object> choices = new ArrayList<>();
        for (Object f : list(offer.get("fragments"))) {
            Map<String, Object> frag = obj(f);
            Map<String, Object> props = new LinkedHashMap<>();
            List<Object> required = new ArrayList<>();
            for (Map.Entry<String, Object> e : obj(frag.get("params")).entrySet()) {
                Map<String, Object> p = obj(e.getValue());
                props.put(e.getKey(), param(String.valueOf(p.get("type")), strings(p.get("options")), columns, formats));
                if (Boolean.TRUE.equals(p.get("required"))) {
                    required.add(e.getKey());
                }
            }
            Map<String, Object> with = new LinkedHashMap<>();
            with.put("type", "object");
            with.put("properties", props);
            if (!required.isEmpty()) {
                with.put("required", required);
            }
            with.put("additionalProperties", Boolean.FALSE);
            Map<String, Object> top = new LinkedHashMap<>();
            top.put("use", Ordered.map("type", "string", "enum", List.of(String.valueOf(frag.get("id")))));
            top.put("with", with);
            if (Boolean.TRUE.equals(frag.get("slots"))) {
                top.put("slots", Ordered.map("type", "object"));   // the panels of each slot: the compiler checks them
            }
            choices.add(Ordered.map(
                "type", "object",
                "properties", top,
                "required", List.of("use", "with"),
                "additionalProperties", Boolean.FALSE));
        }
        Map<String, Object> items = choices.size() == 1 ? obj(choices.get(0)) : Ordered.map("anyOf", choices);
        return Ordered.map(
            "type", "object",
            "properties", Ordered.map(
                "reasoning", Ordered.map("type", "string", "maxLength", REASONING_MAX),
                "panels", Ordered.map("type", "array", "items", items, "minItems", 1, "maxItems", PANELS_MAX)),
            "required", List.of("reasoning", "panels"),
            "additionalProperties", Boolean.FALSE);
    }

    /**
     * What an answer says: {@code {ending, words, panels}}. {@code ending} is {@code "declined"} or {@code "ask"} when the reasoning
     * starts with {@link #DECLINED} or {@link #ASK} ({@code words}: the rest of the reasoning, trimmed; {@code panels} empty: the floor
     * panel is not drawn), else {@code ""} with the answer's panels. Null when the answer is not the schema's object (not an object, or
     * no ending and no non-empty panels list).
     */
    public static Map<String, Object> read(Object answer) {
        if (!(answer instanceof Map<?, ?> a)) {
            return null;
        }
        String reasoning = a.get("reasoning") instanceof String r ? r.strip() : "";
        for (String[] e : new String[][] {{DECLINED, "declined"}, {ASK, "ask"}}) {
            if (reasoning.startsWith(e[0])) {
                return Ordered.map("ending", e[1], "words", reasoning.substring(e[0].length()).strip(), "panels", new ArrayList<Object>());
            }
        }
        if (!(a.get("panels") instanceof List<?> panels) || panels.isEmpty()) {
            return null;
        }
        return Ordered.map("ending", "", "words", "", "panels", new ArrayList<Object>(panels));
    }

    private static Map<String, Object> param(String type, List<String> options, List<String> columns, List<String> formats) {
        if (!options.isEmpty()) {
            return Ordered.map("type", "string", "enum", new ArrayList<Object>(options));
        }
        if ("format".equals(type) && !formats.isEmpty()) {
            return Ordered.map("type", "string", "enum", new ArrayList<Object>(formats));
        }
        if ("columns".equals(type)) {
            Map<String, Object> name = columns.isEmpty() ? Ordered.map("type", "string")
                : Ordered.map("type", "string", "enum", new ArrayList<Object>(columns));
            // an entry is a column name or a mapping of the fragment's own keys ({label, value}: its value is a column name, the keys differ by fragment)
            Map<String, Object> item = Ordered.map("anyOf", List.of(name, Ordered.map("type", "object")));
            return Ordered.map("type", "array", "items", item);
        }
        return Ordered.map("anyOf", List.of(
            Ordered.map("type", "string"), Ordered.map("type", "number"), Ordered.map("type", "boolean"),
            Ordered.map("type", "array", "items", Ordered.map("anyOf", List.of(Ordered.map("type", "string"), Ordered.map("type", "object")))),
            Ordered.map("type", "object")));
    }

    private static List<String> columnsOf(Map<String, Object> offer) {
        List<String> out = new ArrayList<>();
        for (Object t : obj(offer.get("tables")).values()) {
            out.addAll(strings(obj(t).get("columns")));
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> obj(Object o) {
        return o instanceof Map<?, ?> ? (Map<String, Object>) o : new LinkedHashMap<>();
    }

    private static List<?> list(Object o) {
        return o instanceof List<?> l ? l : List.of();
    }

    private static List<String> strings(Object o) {
        List<String> out = new ArrayList<>();
        for (Object x : list(o)) {
            out.add(String.valueOf(x));
        }
        return out;
    }
}
