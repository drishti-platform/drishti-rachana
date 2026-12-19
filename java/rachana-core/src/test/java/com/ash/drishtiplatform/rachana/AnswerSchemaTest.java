/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ash.drishtiplatform.rachana.model.Ordered;
import com.ash.drishtiplatform.rachana.parse.Json;
import com.ash.drishtiplatform.rachana.parse.PositionalYamlReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** The answer schema (Sutra S3 c): each library's schema validates its own examples; an id outside the offer is refused; the golden is the JS bundle's too. */
class AnswerSchemaTest {

    private static final Set<String> SUBSET = Set.of("type", "properties", "required", "additionalProperties", "enum", "items", "anyOf", "minItems", "maxItems", "maxLength");

    private static Path root() {
        return Paths.get(System.getProperty("rachana.repo.root", "../..")).toAbsolutePath().normalize();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> yaml(Path f) throws Exception {
        return (Map<String, Object>) new PositionalYamlReader().read(Files.readString(f, StandardCharsets.UTF_8)).plain();
    }

    /** The offer of one library: every fragment, no tables (an example's columns are free text of its own). */
    private static Map<String, Object> offerOf(Path lib) throws Exception {
        List<Object> frags = new ArrayList<>();
        try (Stream<Path> files = Files.list(lib.resolve("fragments"))) {
            for (Path f : files.filter(p -> p.toString().endsWith(".fragment.yaml")).sorted().toList()) {
                frags.add(AnswerSchema.fragment(lib.getFileName().toString(), yaml(f)));
            }
        }
        return Ordered.map("fragments", frags, "tables", Map.of(), "formats", List.of());
    }

    @Test
    void anAnswerIsReadAsADeclineAQuestionBackOrPanels() {
        Map<String, Object> declined = AnswerSchema.read(Json.read(
            "{\"reasoning\":\"  DECLINED: I can't show that: no limits table. \",\"panels\":[{\"use\":\"core/data-table@1\",\"with\":{}}]}"));
        assertEquals("declined", declined.get("ending"));
        assertEquals("I can't show that: no limits table.", declined.get("words"));
        assertEquals(List.of(), declined.get("panels"), "the floor panel of an ending is never drawn");
        Map<String, Object> ask = AnswerSchema.read(Json.read("{\"reasoning\":\"ASK: Do you mean A or B?\",\"panels\":[]}"));
        assertEquals("ask", ask.get("ending"));
        assertEquals("Do you mean A or B?", ask.get("words"));
        Map<String, Object> view = AnswerSchema.read(Json.read("{\"reasoning\":\"a table; it was DECLINED: once\",\"panels\":[{\"use\":\"core/x@1\",\"with\":{\"a\":1}}]}"));
        assertEquals("", view.get("ending"), "only the opening words end an answer");
        assertEquals(1, ((List<?>) view.get("panels")).size());
        assertEquals(null, AnswerSchema.read(Json.read("{\"reasoning\":\"x\",\"panels\":[]}")));
        assertEquals(null, AnswerSchema.read(Json.read("[1]")));
        assertEquals(null, AnswerSchema.read(null));
        assertEquals(null, AnswerSchema.read(Json.read("{\"reasoning\":\"declined: lower case is not an ending\",\"panels\":[]}")));
    }

    @Test
    void everyLibrarysSchemaValidatesItsOwnExamples() throws Exception {
        int n = 0;
        try (Stream<Path> libs = Files.list(root().resolve("libraries"))) {
            for (Path lib : libs.filter(p -> Files.isDirectory(p.resolve("fragments"))).sorted().toList()) {
                Map<String, Object> schema = AnswerSchema.build(offerOf(lib));
                checkSubset(schema);
                try (Stream<Path> files = Files.list(lib.resolve("fragments"))) {
                    for (Path f : files.filter(p -> p.toString().endsWith(".fragment.yaml")).sorted().toList()) {
                        Object ex = ((Map<?, ?>) yaml(f).get("doc")).get("example");
                        if (!(ex instanceof Map<?, ?>)) {
                            continue;
                        }
                        Object answer = Ordered.map("reasoning", "r", "panels", List.of(ex));
                        List<String> why = new ArrayList<>();
                        validate(schema, answer, "$", why);
                        assertEquals(List.of(), why, f.toString());
                        n++;
                    }
                }
            }
        }
        assertTrue(n >= 80, "examples checked: " + n);
    }

    @Test
    void anIdColumnOrFormatOutsideTheOfferIsRefused() {
        Map<String, Object> offer = Ordered.map(
            "fragments", List.of(
                Ordered.map("id", "core/a@1", "params", Ordered.map("cols", Ordered.map("type", "columns", "required", true))),
                Ordered.map("id", "core/b@1", "params", Ordered.map("fmt", Ordered.map("type", "format", "required", true)))),
            "tables", Ordered.map("t", Ordered.map("columns", List.of("X", "Y"))),
            "formats", List.of("money"));
        Map<String, Object> schema = AnswerSchema.build(offer);
        assertTrue(ok(schema, Ordered.map("use", "core/a@1", "with", Ordered.map("cols", List.of("X", "Y")))));
        assertTrue(ok(schema, Ordered.map("use", "core/b@1", "with", Ordered.map("fmt", "money"))));
        assertFalse(ok(schema, Ordered.map("use", "core/zzz@1", "with", Ordered.map())), "id outside the offer");
        assertFalse(ok(schema, Ordered.map("use", "core/a@1", "with", Ordered.map("cols", List.of("Z")))), "column outside the offer");
        assertFalse(ok(schema, Ordered.map("use", "core/b@1", "with", Ordered.map("fmt", "percent"))), "format outside the offer");
        assertFalse(ok(schema, Ordered.map("use", "core/a@1", "with", Ordered.map())), "required parameter missing");
        List<String> why = new ArrayList<>();
        validate(schema, Ordered.map("reasoning", "x".repeat(AnswerSchema.REASONING_MAX + 1), "panels", List.of(
            Ordered.map("use", "core/b@1", "with", Ordered.map("fmt", "money")))), "$", why);
        assertFalse(why.isEmpty(), "reasoning is capped");
        assertEquals(List.of("reasoning", "panels"), List.copyOf(((Map<?, ?>) schema.get("properties")).keySet()), "reasoning comes first");
    }

    /** The golden both runtimes print (conformance/answer-schema.golden.json, offer in answer-schema.offer.json). */
    @Test
    void theGoldenIsTheSchemaOfItsOffer() throws Exception {
        String offer = Files.readString(root().resolve("conformance/answer-schema.offer.json"), StandardCharsets.UTF_8).strip();
        String golden = Files.readString(root().resolve("conformance/answer-schema.golden.json"), StandardCharsets.UTF_8).strip();
        @SuppressWarnings("unchecked")
        Map<String, Object> o = (Map<String, Object>) Json.read(offer);
        assertEquals(golden, Json.write(AnswerSchema.build(o)));
    }

    private static boolean ok(Map<String, Object> schema, Object panel) {
        List<String> why = new ArrayList<>();
        validate(schema, Ordered.map("reasoning", "r", "panels", List.of(panel)), "$", why);
        return why.isEmpty();
    }

    private static void checkSubset(Object schema) {
        if (schema instanceof Map<?, ?> m) {
            if (m.containsKey("properties")) {
                for (Object v : ((Map<?, ?>) m.get("properties")).values()) {
                    checkSubset(v);
                }
            }
            for (Map.Entry<?, ?> e : m.entrySet()) {
                if (!"properties".equals(e.getKey())) {
                    assertTrue(SUBSET.contains(e.getKey()), "keyword outside the decoder subset: " + e.getKey());
                    checkSubset(e.getValue());
                }
            }
        } else if (schema instanceof List<?> l) {
            l.forEach(AnswerSchemaTest::checkSubset);
        }
    }

    /** A validator of exactly the subset {@link #SUBSET}. */
    @SuppressWarnings("unchecked")
    private static void validate(Map<String, Object> s, Object v, String at, List<String> why) {
        if (s.containsKey("anyOf")) {
            for (Object alt : (List<Object>) s.get("anyOf")) {
                List<String> w = new ArrayList<>();
                validate((Map<String, Object>) alt, v, at, w);
                if (w.isEmpty()) {
                    return;
                }
            }
            why.add(at + ": no anyOf branch");
            return;
        }
        String t = (String) s.get("type");
        boolean typeOk = switch (t) {
            case "object" -> v instanceof Map;
            case "array" -> v instanceof List;
            case "string" -> v instanceof String;
            case "number" -> v instanceof Number;
            case "boolean" -> v instanceof Boolean;
            default -> false;
        };
        if (!typeOk) {
            why.add(at + ": not a " + t);
            return;
        }
        if (s.containsKey("enum") && !((List<Object>) s.get("enum")).contains(v)) {
            why.add(at + ": " + v + " not in enum");
        }
        if (v instanceof String str && s.get("maxLength") instanceof Number max && str.length() > max.intValue()) {
            why.add(at + ": longer than " + max);
        }
        if (v instanceof List<?> l) {
            if (s.get("minItems") instanceof Number n && l.size() < n.intValue() || s.get("maxItems") instanceof Number x && l.size() > x.intValue()) {
                why.add(at + ": item count");
            }
            if (s.get("items") instanceof Map<?, ?> it) {
                for (int i = 0; i < l.size(); i++) {
                    validate((Map<String, Object>) it, l.get(i), at + "[" + i + "]", why);
                }
            }
        }
        if (v instanceof Map<?, ?> m) {
            Map<String, Object> props = (Map<String, Object>) s.getOrDefault("properties", Map.of());
            for (Object r : (List<Object>) s.getOrDefault("required", List.of())) {
                if (!m.containsKey(r)) {
                    why.add(at + ": missing " + r);
                }
            }
            for (Map.Entry<?, ?> e : m.entrySet()) {
                Object sub = props.get(String.valueOf(e.getKey()));
                if (sub == null) {
                    if (Boolean.FALSE.equals(s.get("additionalProperties"))) {
                        why.add(at + ": unknown " + e.getKey());
                    }
                } else {
                    validate((Map<String, Object>) sub, e.getValue(), at + "." + e.getKey(), why);
                }
            }
        }
    }
}
