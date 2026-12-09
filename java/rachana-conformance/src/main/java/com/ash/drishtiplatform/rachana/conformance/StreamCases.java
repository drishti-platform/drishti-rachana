/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.conformance;

import com.ash.drishtiplatform.rachana.stream.StreamAssembler;
import com.ash.drishtiplatform.rachana.stream.StreamCompilers;
import com.ash.drishtiplatform.rachana.stream.StreamLimits;
import com.ash.drishtiplatform.rachana.stream.StreamStep;
import com.ash.drishtiplatform.rachana.parse.Json;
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
        return new StreamAssembler(compiler(c), limits(Cases.obj(c.get("limits"))));
    }

    /** Core's compile over a case's context: the same parse and screen as a {@code sutra} case, so a stream compiles what the cases compile. */
    static StreamAssembler.Compiler compiler(Map<String, Object> c) {
        Map<String, Object> base = new LinkedHashMap<>(c);
        base.remove("frames");
        base.remove("expect");
        base.remove("split");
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
        return compiler;
    }

    /** The limits of a case or a host: each word lowers Rachana's ({@link StreamLimits#DEFAULTS}), never raises it (STREAMING.md 7). */
    private static StreamLimits limits(Map<String, Object> o) {
        StreamLimits d = StreamLimits.DEFAULTS;
        return new StreamLimits(Math.min(num(o, "maxPanels", d.maxPanels()), d.maxPanels()), Math.min(num(o, "headChars", d.headChars()), d.headChars()),
                Math.min(num(o, "panelChars", d.panelChars()), d.panelChars()), Math.min(num(o, "totalChars", d.totalChars()), d.totalChars()),
                Math.min(num(o, "quietMs", d.quietMs()), d.quietMs()), Math.min(num(o, "totalMs", d.totalMs()), d.totalMs()),
                Math.min(num(o, "attempts", d.attempts()), d.attempts()));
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
            case "panel" -> a.panel(Cases.obj(r.get("panel")), host(r), at);
            case "end" -> a.end(host(r), at);
            case "tick" -> a.tick(at);
            case "feed" -> a.feed(Cases.text(r.get("text")), at);
            case "finish" -> a.finish(at);
            default -> throw new IllegalArgumentException("no stream operation '" + op + "'");
        };
        return s.toMap();
    }

    /** The problems a host's own rules found ({@code host} of a panel or end call): a frame with an error among them is refused. */
    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> host(Map<String, Object> r) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object o : Cases.items(r.get("host"))) {
            if (o instanceof Map<?, ?> m) {
                out.add((Map<String, Object>) m);
            }
        }
        return out;
    }

    /**
     * FORMAT 5.16: the document of a {@code stream} case: {@code {steps, assembled, equal, streamed}}; with {@code split: true} the case is a
     * {@code sutra} case cut into frames by the runner's generated split run ({@link StreamSplits}).
     */
    public static void run(Map<String, Object> c, StringBuilder sb) {
        if (Boolean.TRUE.equals(c.get("split"))) {
            StreamSplits.run(c, sb);
            return;
        }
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
            if (frame.containsKey("host")) {
                input.put("host", frame.get("host"));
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
