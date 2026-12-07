/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.rachana.conformance;

import com.ash.rachana.stream.StreamAssembler;
import com.ash.rachana.stream.StreamCompilers;
import com.ash.rachana.stream.StreamLimits;
import com.ash.rachana.stream.StreamStep;
import com.ash.rachana.parse.Json;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * FORMAT 5.16 {@code stream}: the framed streaming of spec/1/STREAMING.md run as a case, and the one place that opens an assembler over the
 * case's context, so that the JavaScript and Python runtimes ({@code rachana.stream}) open exactly what the cases run. A case gives
 * {@code given} (as for {@code sutra}: today, tables, controls...), {@code limits} (each of {@link StreamLimits}' words, lowering the defaults) and
 * {@code frames}: one call each, with {@code at} (the time in milliseconds, kept from the frame before when left out) and one of {@code begin}
 * ({@code {head, plan?}}), {@code plan}, {@code panel}, {@code end}, {@code tick}, {@code feed} (text), {@code finish}.
 */
public final class StreamCases {

    private StreamCases() {}

    /** The assembler of a case's context ({@code given}, {@code profile}, {@code file}, {@code files}, {@code limits}). */
    public static StreamAssembler open(Map<String, Object> c) {
        Map<String, Object> base = new LinkedHashMap<>(c);
        base.remove("frames");
        base.remove("expect");
        var rachana = Cases.at(base);
        String[] last = new String[1];                                   // the text being compiled: the screen is built from the same text
        StreamAssembler.Compiler compiler = StreamCompilers.of(rachana, text -> {
            Map<String, Object> one = new LinkedHashMap<>(base);
            one.put("sutra", text);
            last[0] = text;
            return Cases.parse(one);
        }, sutra -> {
            Map<String, Object> one = new LinkedHashMap<>(base);
            one.put("sutra", last[0]);
            return Cases.screen(one);
        });
        return new StreamAssembler(compiler, limits(Cases.obj(c.get("limits"))));
    }

    private static StreamLimits limits(Map<String, Object> o) {
        StreamLimits d = StreamLimits.DEFAULTS;
        return new StreamLimits(num(o, "maxPanels", d.maxPanels()), num(o, "headChars", d.headChars()), num(o, "panelChars", d.panelChars()),
                num(o, "totalChars", d.totalChars()), num(o, "quietMs", d.quietMs()), num(o, "totalMs", d.totalMs()), num(o, "attempts", d.attempts()));
    }

    private static int num(Map<String, Object> o, String k, int fallback) {
        return o.get(k) instanceof Number n ? n.intValue() : fallback;
    }

    private static long num(Map<String, Object> o, String k, long fallback) {
        return o.get(k) instanceof Number n ? n.longValue() : fallback;
    }

    /**
     * One call of an open assembler: {@code op} is {@code begin}, {@code plan}, {@code panel}, {@code end}, {@code tick}, {@code feed} or
     * {@code finish}; {@code r} carries its input and {@code at}. Answers the step as a map ({@link StreamStep#toMap()}).
     */
    public static Map<String, Object> call(StreamAssembler a, String op, Map<String, Object> r, long at) {
        StreamStep s = switch (op) {
            case "begin" -> a.begin(Cases.obj(r.get("head")), r.get("plan") instanceof List<?> l ? l : null, at);
            case "plan" -> a.plan(Cases.items(r.get("plan")), at);
            case "panel" -> a.panel(Cases.obj(r.get("panel")), at);
            case "end" -> a.end(at);
            case "tick" -> a.tick(at);
            case "feed" -> a.feed(Cases.text(r.get("text")), at);
            case "finish" -> a.finish(at);
            default -> throw new IllegalArgumentException("no stream operation '" + op + "'");
        };
        return s.toMap();
    }

    /** FORMAT 5.16: the document of a {@code stream} case: {@code {steps, assembled, equal, streamed}}. */
    public static void run(Map<String, Object> c, StringBuilder sb) {
        StreamAssembler a = open(c);
        List<Object> steps = new ArrayList<>();
        long at = 0;
        for (Object f : Cases.items(c.get("frames"))) {
            Map<String, Object> frame = Cases.obj(f);
            if (frame.get("at") instanceof Number n) {
                at = n.longValue();
            }
            String op = null;
            Map<String, Object> input = new LinkedHashMap<>();
            for (String k : List.of("begin", "plan", "panel", "end", "tick", "feed", "finish")) {
                if (frame.containsKey(k)) {
                    op = k;
                    Object v = frame.get(k);
                    if ("begin".equals(k)) {
                        input.putAll(Cases.obj(v));
                    } else if ("feed".equals(k)) {
                        input.put("text", v);
                    } else {
                        input.put(k, v);
                    }
                }
            }
            if (op == null) {
                throw new IllegalArgumentException("a frame of a stream case has one of begin, plan, panel, end, tick, feed, finish");
            }
            steps.add(call(a, op, input, at));
        }
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("steps", steps);
        doc.put("state", a.state());
        doc.put("assembled", a.assembled());
        doc.put("equal", "done".equals(a.state()) ? StreamAssembler.sameView(a.streamedView(), a.view()) : null);
        doc.put("streamed", a.streamedView());
        sb.append(Json.write(doc));
    }
}
