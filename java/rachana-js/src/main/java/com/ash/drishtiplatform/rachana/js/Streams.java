/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.js;

import com.ash.drishtiplatform.rachana.conformance.Cases;
import com.ash.drishtiplatform.rachana.conformance.StreamCases;
import com.ash.drishtiplatform.rachana.parse.Json;
import com.ash.drishtiplatform.rachana.stream.StreamAssembler;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Open streams of the JavaScript runtime (spec/1/STREAMING.md): each a Core {@link StreamAssembler} under a number, opened over the same context
 * a {@code stream} conformance case gives ({@code given}, {@code files}, {@code limits}), so what a page or a Node host streams is what the cases
 * run. JSON text in and out, as every function of the facade; every meaning (the frames, the checks, the ops, the end) is Core's.
 * <ul>
 *   <li>{@code open}: {@code {given?, files?, limits?, profile?}} → {@code {id}}</li>
 *   <li>{@code begin}: {@code {id, head, plan?, at?}}; {@code plan}: {@code {id, plan, at?}}; {@code panel}: {@code {id, panel, at?}};
 *       ({@code host?}: the problems of a host's own rules, {@code panel} and {@code end}); {@code end}, {@code tick}, {@code finish}: {@code {id, at?}}; {@code feed}: {@code {id, text, at?}} → the step ({@code StreamStep#toMap})</li>
 *   <li>{@code view}: {@code {id}} → {@code {state, assembled, streamed, viewModel}}</li>
 *   <li>{@code close}: {@code {id}} → {@code {}}; {@code count}: {@code {}} → {@code {open}}, the streams not closed yet (a host's leak check)</li>
 * </ul>
 * {@code at} is the time in milliseconds the caller gives; left out, the clock of the runtime.
 */
final class Streams {

    private static final Map<Integer, StreamAssembler> OPEN = new LinkedHashMap<>();
    private static int next = 1;

    private Streams() {
    }

    static String call(String op, String json) {
        try {
            Map<String, Object> r = Cases.obj(Json.read(json));
            return switch (op) {
                case "open" -> {
                    int id = next++;
                    OPEN.put(id, StreamCases.open(r));
                    yield "{\"id\":" + id + "}";
                }
                case "close" -> {
                    OPEN.remove(id(r));
                    yield "{}";
                }
                case "count" -> "{\"open\":" + OPEN.size() + "}";
                case "view" -> {
                    StreamAssembler a = get(r);
                    Map<String, Object> doc = new LinkedHashMap<>();
                    doc.put("state", a.state());
                    doc.put("assembled", a.assembled());
                    doc.put("streamed", a.streamedView());
                    doc.put("viewModel", a.view());
                    yield Json.write(doc);
                }
                default -> {
                    long at = r.get("at") instanceof Number n ? n.longValue() : System.currentTimeMillis();
                    yield Json.write(StreamCases.call(get(r), op, r, at));
                }
            };
        } catch (Throwable t) {
            return "{\"error\":{\"code\":\"runtime\",\"message\":" + Json.quote(t.getClass().getSimpleName() + ": " + t.getMessage()) + "}}";
        }
    }

    private static StreamAssembler get(Map<String, Object> r) {
        StreamAssembler a = OPEN.get(id(r));
        if (a == null) {
            throw new IllegalArgumentException("no open stream " + r.get("id"));
        }
        return a;
    }

    private static int id(Map<String, Object> r) {
        return r.get("id") instanceof Number n ? n.intValue() : -1;
    }
}
