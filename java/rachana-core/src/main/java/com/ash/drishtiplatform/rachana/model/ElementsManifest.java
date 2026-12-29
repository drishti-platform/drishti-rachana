/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * The input files of an Elements release as the {@code elements} profile reads them (SPEC 2.19.1, language level 1.11): the kind manifest
 * ({@code drishti_kinds.json}) and the option schemas at the paths its {@code schemas} and each kind's {@code schema} name. Built once by
 * {@link #load}, which refuses a manifest that cannot stand ({@link IllegalArgumentException}: the host then does not have the profile and
 * says why in its {@code health()}); kinds that are not {@code stable}, and kinds a Sutra could place whose event details are not of the
 * four forms, are left out ({@link #leftOut()}, named in {@code health()}). Immutable.
 */
public final class ElementsManifest {

    /** The profile's name (SPEC 2.19). */
    public static final String PROFILE = "elements";
    /** The level that brings it. */
    public static final String SINCE = "1.11";
    /** The manifest's file name in its folder. */
    public static final String FILE = "drishti_kinds.json";
    /** A kind's name. */
    public static final Pattern KIND = Pattern.compile("el\\.[a-z][a-z0-9-]{0,47}");
    /** The keywords of schema subset 1, and the annotations a reader passes over. */
    public static final Set<String> KEYWORDS = Ordered.set("$ref", "type", "enum", "const", "anyOf", "properties", "required", "additionalProperties",
            "items", "minItems", "maxItems", "minimum", "maximum", "pattern", "title", "description", "default", "examples", "$comment");
    /** The marks of option-schema format 1. */
    public static final Set<String> MARKS = Ordered.set("x-class", "x-code", "x-code-dropped", "x-host", "x-loose", "x-untyped");
    /** The keys a schema file's top may hold. */
    public static final Set<String> TOP = Ordered.set("$schema", "$id", "$comment", "$defs", "title", "description", "x-elements");

    private static final ElementsManifest NONE = new ElementsManifest(null, 1, 1, Map.of(), Map.of(), Map.of(), Map.of());

    private final String elementsVersion;
    private final int manifestVersion;
    private final int schemaSubset;
    private final Map<String, String> schemas;
    private final Map<String, ElementKind> kinds;
    private final Map<String, String> leftOut;
    private final Map<String, Map<String, Object>> docs;

    private ElementsManifest(String elementsVersion, int manifestVersion, int schemaSubset, Map<String, String> schemas, Map<String, ElementKind> kinds,
            Map<String, String> leftOut, Map<String, Map<String, Object>> docs) {
        this.elementsVersion = elementsVersion;
        this.manifestVersion = manifestVersion;
        this.schemaSubset = schemaSubset;
        this.schemas = Ordered.copy(schemas);
        this.kinds = Ordered.copy(kinds);
        this.leftOut = Ordered.copy(leftOut);
        this.docs = Ordered.copy(docs);
    }

    /** The profile with no manifest: it holds no kind (SPEC 2.19.1, CONFORMANCE 5.1). */
    public static ElementsManifest none() {
        return NONE;
    }

    /**
     * The manifest {@code read} serves: {@code read.apply(path)} is the text of the file at {@code path} relative to the manifest's folder
     * ({@link #FILE} first), or null when there is none.
     *
     * @throws IllegalArgumentException a manifest that cannot stand (SPEC 2.19.1 "Loading"), with the words why
     */
    public static ElementsManifest load(Function<String, String> read) {
        String text = read.apply(FILE);
        if (text == null) {
            throw new IllegalArgumentException("no " + FILE + " is served");
        }
        Map<String, Object> m = map(com.ash.drishtiplatform.rachana.parse.Json.read(text), FILE);
        if (!Long.valueOf(1).equals(m.get("manifestVersion"))) {
            throw new IllegalArgumentException("manifestVersion is " + m.get("manifestVersion") + "; this reader reads 1");
        }
        if (!Long.valueOf(1).equals(m.get("schemaSubset"))) {
            throw new IllegalArgumentException("schemaSubset is " + m.get("schemaSubset") + "; this reader reads 1");
        }
        String version = m.get("elementsVersion") instanceof String s ? s : null;
        if (version == null) {
            throw new IllegalArgumentException("the manifest names no elementsVersion");
        }
        Map<String, String> schemas = new LinkedHashMap<>();
        Map<String, Map<String, Object>> docs = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : map(m.get("schemas"), "schemas").entrySet()) {
            String file = e.getKey();
            String body = read.apply(file);
            if (body == null) {
                throw new IllegalArgumentException("the schema file " + file + " is not served");
            }
            String sha = com.ash.drishtiplatform.rachana.lib.Sha256.hex(body.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            if (!sha.equals(e.getValue())) {
                throw new IllegalArgumentException("the schema file " + file + " has SHA-256 " + sha + ", not the head's " + e.getValue());
            }
            Map<String, Object> doc = map(com.ash.drishtiplatform.rachana.parse.Json.read(body), file);
            for (String k : doc.keySet()) {
                if (!TOP.contains(k)) {                       // an x- key the format does not define refuses too (GA A8d)
                    throw new IllegalArgumentException(file + ": '" + k + "' is not a key of a schema file of format 1");
                }
            }
            map(doc.get("$defs"), file + " $defs").forEach((name, def) -> subset(def, file + " #/$defs/" + name, doc));
            schemas.put(file, String.valueOf(e.getValue()));
            docs.put(file, doc);
        }
        if (!(m.get("kinds") instanceof List<?> list)) {
            throw new IllegalArgumentException("the manifest has no kinds list");
        }
        Map<String, ElementKind> kinds = new LinkedHashMap<>();
        Map<String, String> leftOut = new LinkedHashMap<>();
        Set<String> seen = new java.util.LinkedHashSet<>();
        for (Object o : list) {
            Map<String, Object> k = map(o, "a kind");
            String name = k.get("kind") instanceof String s ? s : null;
            if (name == null || !KIND.matcher(name).matches()) {
                throw new IllegalArgumentException("'" + k.get("kind") + "' is not a kind name el.<name>");
            }
            if (!seen.add(name)) {
                throw new IllegalArgumentException("the kind " + name + " is written twice");
            }
            if (!"stable".equals(k.get("stability"))) {
                leftOut.put(name, "its stability is " + k.get("stability") + ", not stable");
                continue;
            }
            ElementKind ek = kind(name, k, schemas, docs, leftOut);
            if (ek != null) {
                kinds.put(name, ek);
            }
        }
        return new ElementsManifest(version, 1, 1, schemas, kinds, leftOut, docs);
    }

    private static ElementKind kind(String name, Map<String, Object> k, Map<String, String> schemas, Map<String, Map<String, Object>> docs,
            Map<String, String> leftOut) {
        String pointer = k.get("schema") instanceof String s ? s : null;
        int hash = pointer == null ? -1 : pointer.indexOf("#/$defs/");
        if (hash < 0 || !schemas.containsKey(pointer.substring(0, hash))) {
            throw new IllegalArgumentException(name + ": its schema pointer '" + pointer + "' does not name a schema file of the head");
        }
        String file = pointer.substring(0, hash);
        Map<String, Object> defs = map(docs.get(file).get("$defs"), file);
        if (!(defs.get(pointer.substring(hash + "#/$defs/".length())) instanceof Map<?, ?> el)) {
            throw new IllegalArgumentException(name + ": its schema pointer '" + pointer + "' does not resolve");
        }
        Map<String, Object> schema = cast(el);
        Map<String, ElementKind.Option> options = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : map(k.get("options"), name + " options").entrySet()) {
            Map<String, Object> o = map(e.getValue(), name + " option " + e.getKey());
            List<String> values = new ArrayList<>();
            if (o.get("values") instanceof List<?> l) {
                l.forEach(v -> values.add(String.valueOf(v)));
            }
            options.put(e.getKey(), new ElementKind.Option(String.valueOf(o.get("class")), String.valueOf(o.get("type")), Boolean.TRUE.equals(o.get("required")),
                    Boolean.TRUE.equals(o.get("host")), Boolean.TRUE.equals(o.get("loose")), Boolean.TRUE.equals(o.get("untyped")), values));
        }
        List<String> events = new ArrayList<>();
        if (k.get("events") instanceof List<?> l) {
            l.forEach(v -> events.add(String.valueOf(v)));
        }
        String use = k.get("use") instanceof String u && !u.isBlank() ? u : null;
        int slots = k.get("slots") instanceof List<?> sl ? sl.size() : 0;
        Map<String, ElementKind.Detail> details = new LinkedHashMap<>();
        Map<String, Object> eventDetail = k.get("eventDetail") instanceof Map<?, ?> ed ? cast(ed) : Map.of();
        if (use == null && slots == 0) {                                   // the order (SPEC 2.19.1): a kind with use or slots is kept whatever its details
            for (String ev : events) {
                ElementKind.Detail d = eventDetail.get(ev) instanceof Map<?, ?> em ? detail(cast(em).get("detail"), defs) : null;
                if (d == null) {
                    leftOut.put(name, "the detail of its event '" + ev + "' is not a closed object, null, a $ref to a closed object or a closed object or null");
                    return null;
                }
                details.put(ev, d);
            }
        }
        Map<String, ElementKind.Bind> bind = new LinkedHashMap<>();
        if (k.get("bind") instanceof Map<?, ?> b) {
            cast(b).forEach((prop, v) -> {
                Map<String, Object> bm = map(v, name + " bind " + prop);
                bind.put(prop, new ElementKind.Bind(String.valueOf(bm.get("event")), String.valueOf(bm.get("detail"))));
            });
        }
        List<ElementKind.DataPlace> data = new ArrayList<>();
        if (k.get("data") instanceof List<?> dl) {
            dl.forEach(d -> {
                Map<String, Object> dm = map(d, name + " data");
                data.add(new ElementKind.DataPlace(String.valueOf(dm.get("path")), String.valueOf(dm.get("shape"))));
            });
        }
        return new ElementKind(name, k.get("label") instanceof String s ? s : name, String.valueOf(k.get("tag")), String.valueOf(k.get("library")),
                String.valueOf(k.get("genui")), use, slots, file, schema, options, events, details, bind, data,
                k.get("alt") instanceof String a ? a : null, Boolean.TRUE.equals(k.get("altRequired")));
    }

    /** One of the four detail forms, or null for another (SPEC 2.19.1). */
    private static ElementKind.Detail detail(Object raw, Map<String, Object> defs) {
        if (!(raw instanceof Map<?, ?> rm)) {
            return null;
        }
        Map<String, Object> d = cast(rm);
        if (d.size() == 1 && "null".equals(d.get("type"))) {
            return new ElementKind.Detail(true, false, Map.of());
        }
        Map<String, Object> closed = closed(d, defs);
        if (closed != null) {
            return new ElementKind.Detail(false, false, closed);
        }
        if (d.get("anyOf") instanceof List<?> any && any.size() == 2) {
            Map<String, Object> obj = null;
            boolean nul = false;
            for (Object a : any) {
                if (a instanceof Map<?, ?> am && cast(am).size() == 1 && "null".equals(cast(am).get("type"))) {
                    nul = true;
                } else if (a instanceof Map<?, ?> am) {
                    obj = closed(cast(am), defs);
                }
            }
            if (nul && obj != null) {
                return new ElementKind.Detail(false, true, obj);
            }
        }
        return null;
    }

    private static Map<String, Object> closed(Map<String, Object> d, Map<String, Object> defs) {
        if (d.get("$ref") instanceof String ref && ref.startsWith("#/$defs/") && defs.get(ref.substring("#/$defs/".length())) instanceof Map<?, ?> target) {
            d = cast(target);
        }
        return "object".equals(d.get("type")) && Boolean.FALSE.equals(d.get("additionalProperties")) && fieldsTyped(d, defs, 0, new HashSet<>()) ? d : null;
    }

    /**
     * Whether every field of a closed object is read with a type all the way down (gate GB): a nested object is closed, a map typed by its
     * {@code additionalProperties} schema, {@code x-loose} or {@code x-code}; an open nested object ({@code {"type": "object"}}) is not.
     * A {@code $ref} already on the walk (a recursive schema, a filter of filters) is the schema being proven: it is not walked again.
     */
    private static boolean fieldsTyped(Map<String, Object> d, Map<String, Object> defs, int depth, Set<String> walking) {
        if (depth > 32) {
            return false;
        }
        if (d.get("properties") instanceof Map<?, ?> props) {
            for (Object v : props.values()) {
                if (!typed(v, defs, depth + 1, walking)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean typed(Object raw, Map<String, Object> defs, int depth, Set<String> walking) {
        if (depth > 32 || !(raw instanceof Map<?, ?> rm)) {
            return depth <= 32;
        }
        Map<String, Object> s = cast(rm);
        if (s.get("$ref") instanceof String ref && ref.startsWith("#/$defs/")) {
            String name = ref.substring("#/$defs/".length());
            Object t = defs.get(name);
            if (!(t instanceof Map<?, ?> tm)) {
                return false;
            }
            if (cast(tm).containsKey("x-loose") || cast(tm).containsKey("x-code") || !walking.add(name)) {
                return true;
            }
            try {
                return typed(t, defs, depth + 1, walking);
            } finally {
                walking.remove(name);
            }
        }
        if (Boolean.TRUE.equals(s.get("x-loose")) || s.containsKey("x-code")) {
            return true;
        }
        if (s.get("anyOf") instanceof List<?> any) {
            for (Object a : any) {
                if (!typed(a, defs, depth + 1, walking)) {
                    return false;
                }
            }
            return true;
        }
        if ("object".equals(s.get("type")) || s.containsKey("properties")) {
            Object ap = s.get("additionalProperties");
            if (Boolean.FALSE.equals(ap)) {
                return fieldsTyped(s, defs, depth + 1, walking);
            }
            return ap instanceof Map<?, ?> && typed(ap, defs, depth + 1, walking) && fieldsTyped(s, defs, depth + 1, walking);
        }
        if (s.get("items") != null) {
            return typed(s.get("items"), defs, depth + 1, walking);
        }
        return true;
    }

    /** Refuses a keyword outside subset 1, an {@code x-} mark the format does not define, and a {@code $ref} out of the file. */
    private static void subset(Object s, String where, Map<String, Object> doc) {
        if (s instanceof List<?> l) {
            l.forEach(x -> subset(x, where, doc));
            return;
        }
        if (!(s instanceof Map<?, ?> raw)) {
            return;
        }
        Map<String, Object> m = cast(raw);
        for (Map.Entry<String, Object> e : m.entrySet()) {
            String k = e.getKey();
            if (k.startsWith("x-") ? !MARKS.contains(k) : !KEYWORDS.contains(k)) {
                throw new IllegalArgumentException(where + ": '" + k + "' is outside schema subset 1");
            }
            switch (k) {
                case "$ref" -> {
                    String ref = String.valueOf(e.getValue());
                    if (!ref.startsWith("#/$defs/") || !(doc.get("$defs") instanceof Map<?, ?> defs) || !defs.containsKey(ref.substring("#/$defs/".length()))) {
                        throw new IllegalArgumentException(where + ": $ref '" + ref + "' does not resolve inside its file");
                    }
                }
                case "properties" -> map(e.getValue(), where).forEach((p, v) -> subset(v, where + "/" + p, doc));
                case "items", "additionalProperties", "anyOf" -> subset(e.getValue(), where, doc);
                default -> { }
            }
        }
    }

    private static Map<String, Object> map(Object o, String what) {
        if (!(o instanceof Map<?, ?> m)) {
            throw new IllegalArgumentException(what + " is not an object");
        }
        return cast(m);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> cast(Map<?, ?> m) {
        return (Map<String, Object>) m;
    }

    /** The kind named {@code name} (a kind a Sutra places, or one that names {@code use} or slots), or null. */
    public ElementKind kind(String name) {
        return name == null ? null : kinds.get(name);
    }

    /** The kinds it holds, by name, in the manifest's order. */
    public Map<String, ElementKind> kinds() {
        return kinds;
    }

    /** The kinds left out when it was built, with why ({@code health()}). */
    public Map<String, String> leftOut() {
        return leftOut;
    }

    /** The schema file {@code file}, read. */
    public Map<String, Object> schemaDoc(String file) {
        return docs.get(file);
    }

    /** The Elements release it comes from, or null for {@link #none()}. */
    public String elementsVersion() {
        return elementsVersion;
    }

    /**
     * The elements pin (SPEC 2.19.1): {@code {elementsVersion, manifestVersion, schemaSubset, schemas}}, {@code schemas} restricted to the
     * files of {@code libraries}' kinds, in the head's order.
     */
    public Map<String, Object> pin(Collection<ElementKind> used) {
        Set<String> files = new java.util.LinkedHashSet<>();
        used.forEach(k -> files.add(k.schemaFile()));
        Map<String, Object> s = new LinkedHashMap<>();
        schemas.forEach((f, h) -> {
            if (files.contains(f)) {
                s.put(f, h);
            }
        });
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("elementsVersion", elementsVersion);
        out.put("manifestVersion", (long) manifestVersion);
        out.put("schemaSubset", (long) schemaSubset);
        out.put("schemas", s);
        return out;
    }

    /** The kinds' names in code-point order (the words of {@code RCH-2021}). */
    public List<String> names() {
        return new ArrayList<>(new TreeMap<>(kinds).keySet());
    }
}
