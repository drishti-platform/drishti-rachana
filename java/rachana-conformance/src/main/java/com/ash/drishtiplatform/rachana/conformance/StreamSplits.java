/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.conformance;

import com.ash.drishtiplatform.rachana.parse.Json;
import com.ash.drishtiplatform.rachana.stream.StreamAssembler;
import com.ash.drishtiplatform.rachana.stream.StreamLimits;
import com.ash.drishtiplatform.rachana.stream.StreamStep;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The generated split run (FORMAT 5.16, STREAMING.md 9): a {@code sutra} case cut into frames, the head and then one frame per panel, and streamed
 * in several ways: tool calls without and with a plan, and the document carrier fed whole and in pieces cut at different points (every
 * character, every few, a line at a time). Each way must end {@code done} with the streamed view equal to the view of the case's Sutra compiled
 * whole (the law of STREAMING.md 5), and the document carrier must give the tool calls' ops. The runner sends every {@code sutra} case through it.
 *
 * <p>Answers {@code {split: "equal", ways: n}}; {@code {split: "not-split", why}} for a case that cannot be streamed as it stands (its whole does
 * not compile, it has no panels, a panel has no id or {@code as:}, or it passes a stream limit); {@code {split: "differs", why}} otherwise.
 */
final class StreamSplits {

    private static final Pattern WORD = Pattern.compile("[A-Za-z0-9_][A-Za-z0-9_.:-]{0,63}");
    private static final int[] PIECES = {1, 7, 64};

    private StreamSplits() {}

    static void run(Map<String, Object> c, StringBuilder sb) {
        Map<String, Object> doc = new LinkedHashMap<>();
        String text = Cases.text(c.get("sutra"));
        StreamAssembler.Compiled whole = StreamCases.compiler(c).compile(text);
        Map<String, Object> sutra = StreamAssembler.readFrame(text);
        String why = whole.ok() ? cut(sutra) : "the whole does not compile";
        if (why != null) {
            doc.put("split", "not-split");
            doc.put("why", why);
            sb.append(Json.write(doc));
            return;
        }
        Map<String, Object> head = new LinkedHashMap<>(sutra);
        List<Map<String, Object>> panels = panels(head.remove("panels"));
        List<String> ways = new ArrayList<>();
        String differs = null;
        List<Map<String, Object>> toolOps = new ArrayList<>();

        StreamAssembler tools = StreamCases.open(c);                       // tool calls, no plan
        StreamStep begun = tools.begin(head, null, 0);
        if (!"open".equals(begun.state())) {                                 // a head whose check counts its panels (a layout's tabs, a phone order)
            doc.put("split", "not-split");
            doc.put("why", "the head alone is refused: " + String.join(", ", begun.problems().stream().map(p -> String.valueOf(p.get("code")))
                    .filter(x -> !StreamAssembler.HEAD_REFUSED.equals(x)).distinct().toList()));
            sb.append(Json.write(doc));
            return;
        }
        add(toolOps, begun);
        for (Map<String, Object> p : panels) {
            add(toolOps, tools.panel(p, 0));
        }
        add(toolOps, tools.end(0));
        differs = check("tool calls", tools, whole);
        ways.add("tool calls");

        if (differs == null) {                                              // tool calls with a plan
            StreamAssembler planned = StreamCases.open(c);
            List<Object> plan = new ArrayList<>();
            panels.forEach(p -> {
                if (WORD.matcher(key(p)).matches()) {
                    plan.add(Map.of("id", key(p)));
                }
            });
            planned.begin(head, plan, 0);
            panels.forEach(p -> planned.panel(p, 0));
            planned.end(0);
            differs = check("tool calls with a plan", planned, whole);
            ways.add("tool calls with a plan");
        }

        String docs = documents(head, panels);
        List<String> cuts = new ArrayList<>(List.of("whole", "lines"));
        for (int n : PIECES) {
            cuts.add(String.valueOf(n));
        }
        for (String how : cuts) {
            if (differs != null) {
                break;
            }
            StreamAssembler d = StreamCases.open(c);
            List<Map<String, Object>> ops = new ArrayList<>();
            for (String piece : pieces(docs, how)) {
                add(ops, d.feed(piece, 0));
            }
            add(ops, d.finish(0));
            String way = "documents in pieces of " + how;
            differs = check(way, d, whole);
            if (differs == null && !Json.write(ops).equals(Json.write(toolOps))) {
                differs = way + ": the ops differ from the tool calls'";
            }
            ways.add(way);
        }
        if (differs != null) {
            doc.put("split", "differs");
            doc.put("why", differs);
        } else {
            doc.put("split", "equal");
            doc.put("ways", (long) ways.size());
        }
        sb.append(Json.write(doc));
    }

    /** Why the Sutra cannot be cut into frames as it stands, or null when it can. */
    private static String cut(Map<String, Object> sutra) {
        if (sutra == null) {
            return "not a plain YAML mapping";
        }
        if (!(sutra.get("panels") instanceof List<?> l) || l.isEmpty()) {
            return "no panels";
        }
        StreamLimits lim = StreamLimits.DEFAULTS;
        if (l.size() > lim.maxPanels()) {
            return "more panels than a stream holds";
        }
        Map<String, Object> head = new LinkedHashMap<>(sutra);
        head.remove("panels");
        if (Json.write(head).length() > lim.headChars()) {
            return "the head passes the stream's size";
        }
        int total = Json.write(head).length();
        java.util.Set<String> keys = new java.util.LinkedHashSet<>();
        for (Object o : l) {
            if (!(o instanceof Map<?, ?> m) || key(m) == null) {
                return "a panel has no id (or use:)";
            }
            if (!keys.add(key(m))) {
                return "two frames share a name (a fragment used twice without as:): the second would replace the first";
            }
            int n = Json.write(o).length();
            if (n > lim.panelChars()) {
                return "a panel passes the stream's size";
            }
            total += n;
        }
        return total > lim.totalChars() ? "the Sutra passes the stream's size" : null;
    }

    /** The frame's name as the assembler takes it (STREAMING.md 2): a panel's id; a {@code use:}'s {@code as:}, else its {@code use:}. */
    private static String key(Map<?, ?> p) {
        if (p.containsKey("use")) {
            return p.get("as") instanceof String a ? (WORD.matcher(a).matches() ? a : null) : p.get("use") instanceof String u && !u.isBlank() ? u : null;
        }
        return p.get("id") instanceof String s && p.containsKey("kind") && WORD.matcher(s).matches() ? s : null;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> panels(Object o) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object p : (List<Object>) o) {
            out.add((Map<String, Object>) p);
        }
        return out;
    }

    /** What must hold at the end of one way: done, and the view the painter holds equal to the whole compile and to the stream's own end. */
    private static String check(String way, StreamAssembler a, StreamAssembler.Compiled whole) {
        if (!"done".equals(a.state())) {
            return way + ": the stream ended " + a.state();
        }
        if (!StreamAssembler.sameView(a.streamedView(), a.view())) {
            return way + ": the streamed view is not the assembled Sutra's whole view";
        }
        if (!StreamAssembler.sameView(a.streamedView(), whole.view())) {
            return way + ": the streamed view is not the case's Sutra compiled whole";
        }
        return null;
    }

    private static void add(List<Map<String, Object>> ops, StreamStep s) {
        ops.addAll(s.ops());
    }

    /** The document carrier's text: the head's keys as JSON lines, then each panel as a document of its own. */
    private static String documents(Map<String, Object> head, List<Map<String, Object>> panels) {
        StringBuilder sb = new StringBuilder();
        head.forEach((k, v) -> sb.append(Json.quote(k)).append(": ").append(Json.write(v)).append('\n'));
        for (Map<String, Object> p : panels) {
            sb.append("---\n").append(Json.write(p)).append('\n');
        }
        return sb.toString();
    }

    /** The text cut at different points: whole, a line at a time, or every {@code n} characters. */
    private static List<String> pieces(String text, String how) {
        List<String> out = new ArrayList<>();
        if ("whole".equals(how)) {
            out.add(text);
        } else if ("lines".equals(how)) {
            int from = 0;
            for (int i = 0; i < text.length(); i++) {
                if (text.charAt(i) == '\n') {
                    out.add(text.substring(from, i + 1));
                    from = i + 1;
                }
            }
            if (from < text.length()) {
                out.add(text.substring(from));
            }
        } else {
            int n = Integer.parseInt(how);
            for (int i = 0; i < text.length(); i += n) {
                out.add(text.substring(i, Math.min(text.length(), i + n)));
            }
        }
        return out;
    }
}
