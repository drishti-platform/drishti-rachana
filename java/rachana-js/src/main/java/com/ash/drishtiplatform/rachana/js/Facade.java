/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.js;

import com.ash.drishtiplatform.rachana.conformance.Cases;
import com.ash.drishtiplatform.rachana.parse.Json;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import com.ash.drishtiplatform.rachana.model.Ordered;

/**
 * The minimal facade both bundles export (split step A15): JSON text in, JSON text out, every answer the document the conformance
 * suite records for the same request (FORMAT section 5), so the JavaScript runtime is checked case by case against the JVM. A request
 * is a case's fields without its id ({@code {"expr": "@.a * 2", "given": {"record": {"a": 1}}}}).
 */
final class Facade {

    static final String VERSION = "1.8.0";

    private Facade() {
    }

    /**
     * Builds the instance: {@code profiles} as {@code core,drishti}, {@code formats} a JSON list of format-table texts (YAML), Core's
     * table first, then the first profile's names. The bundle has no file system: the texts are put into the build's in-memory one
     * and read from there by the same code the JVM runs.
     */
    static void init(String profiles, String formats) {
        List<String> files = new ArrayList<>();
        Object list = formats == null || formats.isBlank() ? List.of() : Json.read(formats);
        try {
            Path dir = Path.of("/rachana/formats");
            Files.createDirectories(dir);
            int i = 0;
            for (Object text : (List<?>) list) {
                Path f = dir.resolve(i++ + ".yaml");
                Files.write(f, String.valueOf(text).getBytes(StandardCharsets.UTF_8));
                files.add(f.toString());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Cases.init(profiles == null || profiles.isBlank() ? "core" : profiles, files);
    }

    static String expr(String json) {
        return Cases.run(Cases::expr, json);
    }

    static String exprError(String json) {
        return Cases.run(Cases::exprError, json);
    }

    static String format(String json) {
        return Cases.run(Cases::format, json);
    }

    /** Checked mode over known types (FORMAT 5.4): {@code {type, problems}}. */
    static String checked(String json) {
        return Cases.run(Cases::checked, json);
    }

    /** Whether the grammar reads a text (FORMAT 5.5): {@code {accepted}}. */
    static String grammar(String json) {
        return Cases.run(Cases::grammar, json);
    }

    static String problem(String json) {
        return Cases.run(Cases::problem, json);
    }

    /** The answer schema of an offer ({@code AnswerSchema}): the offer's JSON in, the schema's JSON out. */
    static String answerSchema(String json) {
        try {
            @SuppressWarnings("unchecked")
            java.util.Map<String, Object> offer = (java.util.Map<String, Object>) Json.read(json);
            return Json.write(com.ash.drishtiplatform.rachana.AnswerSchema.build(offer));
        } catch (RuntimeException e) {
            return "{\"error\":" + Json.quote(e.getClass().getSimpleName() + ": " + e.getMessage()) + "}";
        }
    }

    /** What a constrained model's answer says ({@code AnswerSchema.read}): the answer's JSON text in, {@code {ending, words, panels}} out, or {@code {error}}. */
    static String answerRead(String json) {
        java.util.Map<String, Object> r;
        try {
            r = com.ash.drishtiplatform.rachana.AnswerSchema.read(Json.read(json));
        } catch (RuntimeException e) {
            return "{\"error\":\"the answer is not JSON\"}";
        }
        return r == null ? "{\"error\":\"the answer is not the schema's object\"}" : Json.write(r);
    }

    static String library(String json) {
        return Cases.run(Cases::lib, json);
    }

    static String view(String json) {
        return Cases.run(Cases::sutra, json);
    }

    /** A view, then the ViewModel frames of each keyed table patch (FORMAT 5.9): {@code {viewModel, steps: [{frames, viewModel}]}}. */
    static String patch(String json) {
        return Cases.run(Cases::patch, json);
    }

    /** A view, then each fired trigger (FORMAT 5.15): {@code {viewModel, steps: [{state, effects, problems, viewModel}]}}. */
    static String fire(String json) {
        return Cases.run(Cases::fire, json);
    }

    /** An application document (FORMAT 5.17, level 1.10): compileApp, or with {@code check: whole} checkApp: {@code {ok, problems, appView}}. */
    static String app(String json) {
        return Cases.run(Cases::app, json);
    }

    /** A code panel's bundle checked (FORMAT 5.18, level 1.12): {@code {ok, problems, facts}}. */
    static String bundle(String json) {
        return Cases.run(Cases::bundle, json);
    }

    /** What the runtime asks of each table of {@code data:} (FORMAT 5.10): {@code {plan: {tables, problems}}}. */
    static String plan(String json) {
        return Cases.run(Cases::plan, json);
    }

    /** A {@code stream} conformance case (FORMAT 5.16): the runtime bundle answers it through this, as the harness of the tools bundle does. */
    static String streamCase(String json) {
        return Cases.run(com.ash.drishtiplatform.rachana.conformance.StreamCases::run, json);
    }

    /** The tone word nearest to a hex colour (ToneWords): {@code {"tone": "bad", "distance": 53.8}}, or {@code {"error": ...}} when it is not a hex colour. */
    static String toneWord(String hex) {
        try {
            com.ash.drishtiplatform.rachana.format.ToneWords.Match m = com.ash.drishtiplatform.rachana.format.ToneWords.nearest(hex);
            return Json.write(Ordered.map("tone", m.tone(), "distance", m.distance()));
        } catch (IllegalArgumentException e) {
            return Json.write(Ordered.map("error", e.getMessage()));
        }
    }

    /** The language levels this runtime reads and the default of the tools: {@code {"default": "1.2", "levels": ["1.0", ...]}} (Grammar.DEFAULT_LEVEL, the one place). */
    /**
     * {@code check_code} (level 1.12, 2.20.5): {@code {script, declaration, maxBytes?, vocabulary?}} answered by the report of
     * {@link com.ash.drishtiplatform.rachana.code.CheckCode} ({@code {ok, hash, checker, problems, facts}}) with the declaration's hash, or
     * {@code {"error": ...}} when the request cannot be read. The same code the server runs on the JVM.
     */
    @SuppressWarnings("unchecked")
    static String checkCode(String json) {
        java.util.Map<String, Object> req;
        try {
            Object o = Json.read(json);
            req = o instanceof java.util.Map<?, ?> m ? (java.util.Map<String, Object>) m : null;
        } catch (RuntimeException e) {
            req = null;
        }
        if (req == null || !(req.get("script") instanceof String script) || !(req.get("declaration") instanceof java.util.Map<?, ?> d)) {
            return "{\"error\":\"check_code needs {script, declaration}: the bundle's text and its panel's stored declaration\"}";
        }
        int max = req.get("maxBytes") instanceof Number n ? n.intValue() : com.ash.drishtiplatform.rachana.code.CheckCode.DEFAULT_MAX_BYTES;
        String vocabulary = req.get("vocabulary") instanceof String v ? v : null;
        try {
            java.util.Map<String, Object> decl = (java.util.Map<String, Object>) d;
            java.util.Map<String, Object> out = new java.util.LinkedHashMap<>(
                    com.ash.drishtiplatform.rachana.code.CheckCode.check(script, decl, max, vocabulary).toMap());
            out.put("declaration", com.ash.drishtiplatform.rachana.code.CheckCode.declarationHash(decl));
            return Json.write(out);
        } catch (IllegalArgumentException e) {
            return Json.write(Ordered.map("error", String.valueOf(e.getMessage())));
        }
    }

    static String levels() {
        return Json.write(Ordered.map("default", com.ash.drishtiplatform.rachana.profile.Grammar.DEFAULT_LEVEL, "levels", com.ash.drishtiplatform.rachana.profile.Grammar.LEVELS));
    }

    /**
     * A Data Protocol query over rows the page holds (the static-files host, MODES 1): {@code {schema, rows, query, epoch, version}} ->
     * {@code {status, doc}}, the document of PROTOCOL 7 from Core's own {@code RowQuery} (the one evaluator of the filter tree), or the
     * protocol's error document with its status. The static host evaluates nothing itself.
     */
    static String query(String json) {
        return Cases.run((c, sb) -> {
            com.ash.drishtiplatform.rachana.table.TableSchema schema = com.ash.drishtiplatform.rachana.table.TableSchema.of(c.get("schema"));
            java.util.Map<String, Object> doc = Cases.obj(c.get("query"));
            @SuppressWarnings("unchecked")
            java.util.List<java.util.Map<String, Object>> rows = (java.util.List<java.util.Map<String, Object>>) c.get("rows");
            try {
                com.ash.drishtiplatform.rachana.data.RowQuery.validate(schema, doc);
                java.util.Map<String, Object> page = new com.ash.drishtiplatform.rachana.data.RowQuery().page(schema, rows == null ? java.util.List.of() : rows, doc,
                        String.valueOf(c.get("epoch")), Cases.obj(c.get("version")));
                sb.append("{\"status\":200,\"doc\":").append(Json.write(page)).append('}');
            } catch (com.ash.drishtiplatform.rachana.data.ProtocolError e) {
                sb.append("{\"status\":").append(e.status()).append(",\"doc\":").append(Json.write(e.body())).append('}');
            } catch (com.ash.drishtiplatform.rachana.table.FilterTree.Refused e) {
                sb.append("{\"status\":422,\"doc\":").append(Json.write(new com.ash.drishtiplatform.rachana.data.ProtocolError(e.code(), 422, e.getMessage(), e.fields()).body())).append('}');
            }
        }, json);
    }
}
