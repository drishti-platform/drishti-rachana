/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.code;

import com.ash.drishtiplatform.rachana.parse.Json;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The closed render-tree vocabulary (L3 contract 1.0, {@code render-vocabulary-1.json}), read from the file itself: the check holds no
 * second list. Elements by exact case with their own attributes, the global attributes of each namespace, classes, style properties
 * and events. Immutable.
 */
final class RenderVocabulary {

    /** The class-path copy, built from {@code spec/1/l3-contract/render-vocabulary-1.json} (no second copy in the sources). */
    static final String RESOURCE = "/rachana/code/render-vocabulary-1.json";

    /**
     * The SHA-256 (lower-case hex) of {@code render-vocabulary-1.json} as released with L3 contract 1.0 (its {@code _comment} of gate GB
     * included). Every copy (the Drishti server's, the Elements sandbox manifest's) carries these bytes; a test fails when the file
     * changes without this line, and every change to an entry is a security change (contract section 11).
     */
    static final String SHA256 = "7bb7da52743f97de357865c88ae663f42fb370e771289e5294488db9f030810d";

    final String version;
    final Map<String, Set<String>> html;
    final Map<String, Set<String>> svg;
    final Set<String> htmlGlobal;
    final Set<String> svgGlobal;
    final Set<String> anyAttribute;
    final Set<String> classes;
    final Set<String> style;
    final Set<String> events;
    final Set<String> neverElements;

    private RenderVocabulary(Map<?, ?> v) {
        version = String.valueOf(v.get("vocabulary"));
        html = elements(v.get("html"));
        svg = elements(v.get("svg"));
        htmlGlobal = names(v.get("htmlGlobal"));
        svgGlobal = names(v.get("svgGlobal"));
        classes = names(v.get("classes"));
        style = v.get("style") instanceof Map<?, ?> m ? keys(m) : Set.of();
        events = names(v.get("events"));
        neverElements = v.get("never") instanceof Map<?, ?> n ? names(n.get("elements")) : Set.of();
        Set<String> any = new LinkedHashSet<>(htmlGlobal);
        any.addAll(svgGlobal);
        html.values().forEach(any::addAll);
        svg.values().forEach(any::addAll);
        anyAttribute = Collections.unmodifiableSet(any);
        if (html.isEmpty() || svg.isEmpty() || events.isEmpty()) {
            throw new IllegalArgumentException("not the render vocabulary: html, svg and events are required");
        }
    }

    /** Reads the vocabulary from its JSON text. @throws IllegalArgumentException when it is not the vocabulary */
    static RenderVocabulary of(String json) {
        Object v = Json.read(json);
        if (!(v instanceof Map<?, ?> m)) {
            throw new IllegalArgumentException("not the render vocabulary: not a JSON object");
        }
        return new RenderVocabulary(m);
    }

    /** The class-path copy. */
    static RenderVocabulary bundled() {
        return Bundled.VOCABULARY;
    }

    boolean element(String tag) {
        return html.containsKey(tag) || svg.containsKey(tag);
    }

    /** Whether {@code name} is an attribute of {@code tag} (its own or its namespace's globals). */
    boolean attribute(String tag, String name) {
        if (html.containsKey(tag)) {
            return html.get(tag).contains(name) || htmlGlobal.contains(name);
        }
        if (svg.containsKey(tag)) {
            return svg.get(tag).contains(name) || svgGlobal.contains(name);
        }
        return anyAttribute.contains(name);
    }

    private static Map<String, Set<String>> elements(Object o) {
        Map<String, Set<String>> out = new LinkedHashMap<>();
        if (o instanceof Map<?, ?> m) {
            m.forEach((k, v) -> out.put(String.valueOf(k), names(v)));
        }
        return Collections.unmodifiableMap(out);
    }

    private static Set<String> names(Object o) {
        Set<String> out = new LinkedHashSet<>();
        if (o instanceof List<?> l) {
            l.forEach(x -> out.add(String.valueOf(x)));
        }
        return Collections.unmodifiableSet(out);
    }

    private static Set<String> keys(Map<?, ?> m) {
        Set<String> out = new LinkedHashSet<>();
        m.keySet().forEach(k -> out.add(String.valueOf(k)));
        return Collections.unmodifiableSet(out);
    }

    /** Read once, on first use. */
    private static final class Bundled {
        static final RenderVocabulary VOCABULARY = load();

        private static RenderVocabulary load() {
            try (InputStream in = RenderVocabulary.class.getResourceAsStream(RESOURCE)) {
                if (in == null) {
                    throw new IllegalStateException("the render vocabulary is not on the class path: " + RESOURCE);
                }
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
                return of(new String(out.toByteArray(), StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }
}
