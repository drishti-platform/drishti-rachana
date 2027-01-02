/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.stream;

import com.ash.drishtiplatform.rachana.parse.Json;
import com.ash.drishtiplatform.rachana.parse.PNode;
import com.ash.drishtiplatform.rachana.parse.PositionalYamlReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Framed streaming (spec/1/STREAMING.md): takes the frames of a screen that is written while it is drawn and answers with the ops of the
 * painter's stream. A stream is a head (a Sutra without {@code panels:}), an optional plan, and one document per panel; nothing is ever read
 * half written, so every state the reader sees is the view of a complete, checked Sutra: the head plus the panels that have arrived.
 *
 * <p>Two carriers bring the same frames: {@link #begin}, {@link #panel} and {@link #end} for tool calls ({@code begin_ui}, {@code add_panel},
 * {@code end_ui}), and {@link #feed} and {@link #finish} for {@code ---} separated YAML documents. The head is frozen once its frame
 * passes the ordinary check. At the end the assembled Sutra is compiled whole and the streamed view is made equal to it ({@link #end}).
 *
 * <p>The assembler holds no clock and no thread: every call is given the time ({@code nowMs}), and a host calls {@link #tick} while it waits.
 * It compiles through the {@link Compiler} it is given (Core's, {@link StreamCompilers#of}, or a host's that adds its own rules, such as the
 * generated-Sutra rules of the GenUI kit), so what it accepts is exactly what that compile accepts. One assembler is one stream, used by one
 * caller at a time (not thread-safe); the {@code add_panel} of a stream never overlaps itself because the model sends one call at a time.
 */
public final class StreamAssembler {

    /** The head frame was refused by the ordinary check (or does not end the way a head must): the stream ends. */
    public static final String HEAD_REFUSED = "RCH-5040";
    /** A frame out of order: a panel before the head, anything after the end, a second head or a plan that is not right after the head. */
    public static final String OUT_OF_ORDER = "RCH-5041";
    /** A limit passed: panels, characters, or the times a panel is sent again. */
    public static final String LIMIT = "RCH-5042";
    /** Quiet for too long, or the whole stream took too long (or the agent is gone). */
    public static final String TIMEOUT = "RCH-5043";
    /** A panel held to the end: it names a panel that never arrived. */
    public static final String HELD = "RCH-5044";
    /** A frame that is none of the four shapes (head, plan, panel, end), or is not YAML that reads. */
    public static final String NOT_A_FRAME = "RCH-5045";
    /** The end: the assembled Sutra did not compile whole (error), or compiled whole to a view that differs from the streamed one (warning). */
    public static final String END_MISMATCH = "RCH-5046";

    /** What compiles a whole Sutra text: its problems (empty when it is accepted) and its ViewModel as JSON-shaped maps. */
    @FunctionalInterface
    public interface Compiler {
        /** Compiles a whole Sutra's text, returning its problems. */
        Compiled compile(String sutraText);
    }

    /**
     * A compile result.
     *
     * @param problems the problems, each {@code {code, severity, message, path?, line?}}; no error problem: accepted
     * @param view the ViewModel (JSON-shaped), present when accepted
     */
    public record Compiled(List<Map<String, Object>> problems, Map<String, Object> view) {
        /** No problems when null. */
        public Compiled {
            problems = problems == null ? List.of() : List.copyOf(problems);
        }

        /** Whether the Sutra was accepted: a view and no error. */
        public boolean ok() {
            return view != null && problems.stream().noneMatch(p -> !"warning".equals(p.get("severity")) && !"info".equals(p.get("severity")));
        }
    }

    /** One panel frame, kept as it arrived. */
    private static final class Slot {
        final String key;
        Map<String, Object> panel;
        int chars;
        boolean held;
        String waiting;
        List<String> ids = new ArrayList<>();
        final Map<String, String> sent = new LinkedHashMap<>();       // panel id -> the JSON the painter was given
        final Map<String, Map<String, Object>> sentPanels = new LinkedHashMap<>();

        Slot(String key) {
            this.key = key;
        }
    }

    private static final Pattern WAITS = Pattern.compile("(?:no panel of this screen|not a panel of this screen)");
    private static final Pattern NAMED = Pattern.compile("@([A-Za-z0-9_-]+)");
    private static final Pattern WORD = Pattern.compile("[A-Za-z0-9_][A-Za-z0-9_.:-]{0,63}");
    private static final Pattern KEY = Pattern.compile("[A-Za-z_][A-Za-z0-9_-]*");
    private static final Map<String, Object> HEIGHTS = StreamStep.obj("metric", 110, "kv", 180, "status", 160, "gauge", 200, "bullet", 90, "table", 360,
            "ladder", 360, "grid", 420, "live", 420, "tree", 360, "chart", 320, "line", 300, "area", 300, "hbar", 280, "histogram", 300, "scatter", 320,
            "map", 400, "pivot", 400, "prose", 160, "alert", 80, "group", 240, "tabs", 320, "markdown", 160, "links", 100);
    private static final int DEFAULT_HEIGHT = 240;

    private final Compiler compiler;
    private final StreamLimits limits;
    private String state = "new";
    private Map<String, Object> head;
    private int headChars;
    private long started;
    private long lastAt;
    private final Map<String, Slot> slots = new LinkedHashMap<>();
    private final Map<String, Integer> refusals = new LinkedHashMap<>();
    private final Set<String> givenUp = new LinkedHashSet<>();
    private final Set<String> planned = new LinkedHashSet<>();
    private boolean planSeen;
    private Map<String, Object> painted;            // the ViewModel last given to paint: its members other than panels and datasets are the painter's
    private final Map<String, String> sentDatasets = new LinkedHashMap<>();
    private final Map<String, Map<String, Object>> sentDatasetMaps = new LinkedHashMap<>();
    private Map<String, Object> finalView;
    private String assembled;
    private final StringBuilder buffer = new StringBuilder();
    private final List<String> docLines = new ArrayList<>();
    private int fed;
    private boolean afterEndSaid;

    /** An assembler with Rachana's limits ({@link StreamLimits#DEFAULTS}). */
    public StreamAssembler(Compiler compiler) {
        this(compiler, StreamLimits.DEFAULTS);
    }

    /** An assembler with these limits (a host may lower Rachana's, never pass the painter's). */
    public StreamAssembler(Compiler compiler, StreamLimits limits) {
        this.compiler = java.util.Objects.requireNonNull(compiler, "a compiler");
        this.limits = java.util.Objects.requireNonNull(limits, "limits");
    }

    /** The state: {@code new}, {@code open}, {@code done} or {@code failed}. */
    public String state() {
        return state;
    }

    /** The limits in force. */
    public StreamLimits limits() {
        return limits;
    }

    /** The assembled Sutra as it stands now: the head, then the panels drawn so far in their order. */
    public String assembled() {
        return head == null ? "" : assemble(accepted(null, null));
    }

    // ---- the tool-call carrier -----------------------------------------------------------------------------------------------------

    /**
     * {@code begin_ui}: the head of the stream, and its plan when it has one. The head is a Sutra without {@code panels:} (a mapping, as the
     * model sent it); {@code plan} is a list of {@code {id, title?, kind?}} or null. The head is checked as an ordinary Sutra; once it passes it is
     * frozen and the answer carries {@code paint} (the head's ViewModel) and, with a plan, {@code skeleton}.
     */
    public StreamStep begin(Map<String, Object> headFrame, List<?> plan, long nowMs) {
        return begin(headFrame, plan, nowMs, -1);
    }

    private StreamStep begin(Map<String, Object> frame, List<?> plan, long now, int chars) {
        if (!"new".equals(state)) {
            return outOfOrder("open".equals(state) ? "a second head: a stream has one head, at its start" : "a head after the end of the stream", now);
        }
        state = "open";
        started = now;
        lastAt = now;
        Map<String, Object> h = new LinkedHashMap<>(frame == null ? Map.of() : frame);
        if (h.containsKey("panels")) {
            return failed(NOT_A_FRAME, "The head has no panels: they come as panel frames.", List.of(problem(NOT_A_FRAME,
                    "the head frame has panels: write the head without panels: and send each panel as a frame of its own", null)));
        }
        int size = chars >= 0 ? chars : Json.write(h).length();
        if (size > limits.headChars()) {
            return failed(LIMIT, "The screen was too large to start.", List.of(problem(LIMIT, "the head is " + size + " characters, over the limit of "
                    + limits.headChars() + "; keep the head to data, controls and the title, and send the panels as frames", null)));
        }
        head = h;
        headChars = size;
        Compiled c = compiler.compile(assemble(List.of()));
        if (!c.ok()) {
            return failed(HEAD_REFUSED, "The screen could not be started.", prefixed(HEAD_REFUSED, "the head is refused by the check: fix it and begin again", c.problems()));
        }
        painted = c.view();
        List<Map<String, Object>> ops = new ArrayList<>();
        ops.add(StreamStep.obj("op", "paint", "viewModel", withoutPanels(c.view())));
        List<Map<String, Object>> problems = new ArrayList<>(warnings(c.problems()));
        if (plan != null) {
            StreamStep p = planOps(plan);
            ops.addAll(p.ops());
            problems.addAll(p.problems());
            return new StreamStep(p.accepted(), state, ops, problems, null, null, null, null, null);      // the plan's own answer: a refused plan is not taken
        }
        return new StreamStep(true, state, ops, problems, null, null, null, null, null);
    }

    /**
     * The plan: the panels that are coming, in order ({@code [{id, title?, kind?}]}), right after the head and at most once. No sizes: each place
     * gets the default height of its kind. Answers {@code skeleton}.
     */
    public StreamStep plan(List<?> plan, long nowMs) {
        StreamStep t = expired(nowMs);
        if (t != null) {
            return t;
        }
        if (!"open".equals(state)) {
            return outOfOrder("a plan before the head or after the end", nowMs);
        }
        if (planSeen || !slots.isEmpty()) {
            return outOfOrder("a plan is one frame, right after the head, before any panel", nowMs);
        }
        lastAt = nowMs;
        return planOps(plan);
    }

    private StreamStep planOps(List<?> plan) {
        List<Map<String, Object>> places = new ArrayList<>();
        Set<String> ids = new LinkedHashSet<>();
        if (plan.size() > limits.maxPanels()) {
            return failed(LIMIT, "The screen had too many panels.", List.of(problem(LIMIT, "the plan has " + plan.size() + " places, over the limit of " + limits.maxPanels(), null)));
        }
        for (Object o : plan) {
            if (!(o instanceof Map<?, ?> m) || !(m.get("id") instanceof String id) || !WORD.matcher(id).matches() || !ids.add(id)) {
                return refusedPlan("a place of the plan is { id, title?, kind? } with an id of letters, digits and _ . : - that no other place has");
            }
            for (Object k : m.keySet()) {
                if (!"id".equals(k) && !"title".equals(k) && !"kind".equals(k)) {
                    return refusedPlan("the plan names panels and carries no sizes: a place is { id, title?, kind? }, not '" + k + "'");
                }
            }
            if (m.get("title") != null && !(m.get("title") instanceof String) || m.get("kind") != null && !(m.get("kind") instanceof String)) {
                return refusedPlan("the title and kind of a place are text");
            }
            Map<String, Object> place = StreamStep.obj("id", id);
            if (m.get("title") instanceof String t && !t.isEmpty()) {
                place.put("title", cut(t, StreamLimits.PAINTER_TITLE));
            }
            place.put("height", Math.min(StreamLimits.PAINTER_HEIGHT, (Integer) HEIGHTS.getOrDefault(m.get("kind"), DEFAULT_HEIGHT)));
            places.add(place);
        }
        planSeen = true;
        if (places.isEmpty()) {
            return new StreamStep(true, state, List.of(), List.of(), null, null, null, null, null);
        }
        planned.addAll(ids);
        return new StreamStep(true, state, List.of(StreamStep.obj("op", "skeleton", "panels", places)), List.of(), null, null, null, null, null);
    }

    private StreamStep refusedPlan(String why) {
        return new StreamStep(false, state, List.of(), List.of(problem(NOT_A_FRAME, why, null)), null, null, null, null, null);
    }

    /**
     * {@code add_panel}: one panel, a mapping as it would stand under {@code panels:}. It is checked against the frozen head and the panels
     * already drawn; accepted, it is drawn ({@code panel-add}, or {@code panel-replace} for an id already drawn); refused, the answer says why so
     * that the agent sends it again (up to the limit of attempts). A panel that names a panel not yet sent is held until that one arrives.
     */
    public StreamStep panel(Map<String, Object> frame, long nowMs) {
        return panel(frame, nowMs, -1, List.of());
    }

    /**
     * {@code add_panel} with the problems a host's own rules found in the Sutra this frame would make (the head, the panels drawn and this one):
     * a frame with an error among them is refused before it is compiled, as a refusal of the check is (counted in the attempts, nothing drawn).
     * For a host whose rules cannot run inside the {@link Compiler} it gives (the GenUI kit's, run beside the bundle).
     */
    public StreamStep panel(Map<String, Object> frame, List<Map<String, Object>> hostProblems, long nowMs) {
        return panel(frame, nowMs, -1, hostProblems == null ? List.of() : hostProblems);
    }

    private StreamStep panel(Map<String, Object> frame, long now, int chars, List<Map<String, Object>> host) {
        StreamStep t = expired(now);
        if (t != null) {
            return t;
        }
        if (!"open".equals(state)) {
            return outOfOrder("new".equals(state) ? "a panel before the head" : "a panel after the end of the stream", now);
        }
        lastAt = now;
        String key = keyOf(frame);
        if (key == null) {
            return new StreamStep(false, state, List.of(), List.of(problem(NOT_A_FRAME, "a panel frame is a mapping with an id and a kind (or a use:, with as: when it has one), as it would "
                    + "stand under panels:", null)), held(), null, null, null, null);
        }
        if (givenUp.contains(key)) {
            return new StreamStep(false, state, List.of(), List.of(problem(LIMIT, "panel '" + key + "' was refused " + limits.attempts() + " times and is not taken again", key)),
                    held(), null, null, null, null);
        }
        int size = chars >= 0 ? chars : Json.write(frame).length();
        if (size > limits.panelChars()) {
            return refuse(key, List.of(problem(LIMIT, "panel '" + key + "' is " + size + " characters, over the limit of " + limits.panelChars() + ": make it smaller or "
                    + "split it", key)));
        }
        if (!slots.containsKey(key) && slots.size() >= limits.maxPanels()) {
            return failed(LIMIT, "The screen had too many panels.", List.of(problem(LIMIT, "a stream holds at most " + limits.maxPanels() + " panels", key)));
        }
        int total = headChars + size;
        for (Slot s : slots.values()) {
            total += s.key.equals(key) ? 0 : s.chars;
        }
        if (total > limits.totalChars()) {
            return failed(LIMIT, "The screen was too large.", List.of(problem(LIMIT, "the Sutra would pass " + limits.totalChars() + " characters", key)));
        }
        if (!errors(host).isEmpty()) {
            return refuse(key, placed(host, key));
        }
        Slot old = slots.get(key);
        List<Map<String, Object>> trial = accepted(key, frame);
        Compiled c = compiler.compile(assemble(trial));
        if (!c.ok()) {
            if (waiting(c.problems()) && (old == null || old.held)) {
                Slot s = old == null ? new Slot(key) : old;
                s.panel = frame;
                s.chars = size;
                s.held = true;
                s.waiting = waitingFor(c.problems());
                slots.put(key, s);
                return new StreamStep(true, state, List.of(), List.of(), held(), null, null, null, null);
            }
            return refuse(key, placed(c.problems(), key));
        }
        Slot probe = old == null ? new Slot(key) : old;
        List<String> ids = idsOf(probe, c.view());
        if (old != null && !old.held && !old.sent.isEmpty() && !ids.equals(old.ids)) {
            return refuse(key, List.of(problem(NOT_A_FRAME, "frame '" + key + "' drew panels " + old.ids + " and now brings " + ids + "; no op takes a panel away, so a "
                    + "frame sent again brings the same panels: send the new ones under a new as:", key)));
        }
        if (drawn(probe) + ids.size() > limits.maxPanels()) {
            return failed(LIMIT, "The screen had too many panels.", List.of(problem(LIMIT, "the screen would draw " + (drawn(probe) + ids.size()) + " panels, over the limit of "
                    + limits.maxPanels(), key)));
        }
        int read = datasetNames(ids, c.view()).size();
        if (read > StreamLimits.PAINTER_DATASETS) {
            return refuse(key, List.of(problem(LIMIT, "panel '" + key + "' reads " + read + " datasets; the painter takes at most " + StreamLimits.PAINTER_DATASETS
                    + " with one panel: read fewer data entries", key)));
        }
        refusals.remove(key);
        Slot s = old == null ? new Slot(key) : old;
        s.panel = frame;
        s.chars = size;
        s.held = false;
        s.waiting = null;
        slots.put(key, s);
        List<Map<String, Object>> ops = new ArrayList<>();
        claim(s, c.view());
        panelOps(s, c.view(), ops);
        List<Map<String, Object>> problems = new ArrayList<>(placed(warnings(c.problems()), key));
        retryHeld(ops, problems);
        return new StreamStep(true, state, ops, problems, held(), null, null, null, null);
    }

    /** A held panel is tried again each time a panel is taken, in the order the held panels arrived, until none more can be drawn. */
    private void retryHeld(List<Map<String, Object>> ops, List<Map<String, Object>> problems) {
        boolean progress = true;
        while (progress) {
            progress = false;
            for (Slot s : new ArrayList<>(slots.values())) {
                if (!s.held) {
                    continue;
                }
                Compiled c = compiler.compile(assemble(accepted(null, null, s)));
                if (c.ok() && drawn(s) + idsOf(s, c.view()).size() > limits.maxPanels()) {
                    slots.remove(s.key);
                    ops.add(error("Panel '" + s.key + "' could not be drawn.", s.key));
                    problems.add(problem(LIMIT, "panel '" + s.key + "' would pass the limit of " + limits.maxPanels() + " panels", s.key));
                    progress = true;
                } else if (c.ok()) {
                    s.held = false;
                    s.waiting = null;
                    claim(s, c.view());
                    panelOps(s, c.view(), ops);
                    progress = true;
                } else if (!waiting(c.problems())) {
                    slots.remove(s.key);
                    ops.add(error("Panel '" + s.key + "' could not be drawn.", s.key));
                    problems.addAll(placed(c.problems(), s.key));
                    progress = true;
                }
            }
        }
    }

    /**
     * {@code end_ui}: the end. A panel still held is told so ({@code RCH-5044}); the assembled Sutra is compiled whole; a panel whose view in the
     * whole differs from the one drawn is sent again ({@code panel-replace}), and the head's other members are painted again when they differ. The
     * law: after {@code done}, the streamed view ({@link #streamedView}) equals the whole compile's ({@code viewModel} of the answer).
     */
    public StreamStep end(long nowMs) {
        return end(List.of(), nowMs);
    }

    /**
     * {@code end_ui} with the problems a host's own rules found in the assembled Sutra ({@link #assembled}, as it stands before the end): with an
     * error among them the stream ends as a Sutra that does not compile whole does ({@code RCH-5046}, then {@code error} and {@code done}).
     */
    public StreamStep end(List<Map<String, Object>> hostProblems, long nowMs) {
        StreamStep t = expired(nowMs);
        if (t != null) {
            return t;
        }
        if (!"open".equals(state)) {
            return outOfOrder("new".equals(state) ? "the end before the head" : "an end after the end of the stream", nowMs);
        }
        lastAt = nowMs;
        return finishUp(hostProblems == null ? List.of() : hostProblems);
    }

    private StreamStep finishUp(List<Map<String, Object>> host) {
        List<Map<String, Object>> ops = new ArrayList<>();
        List<Map<String, Object>> problems = new ArrayList<>();
        if (!errors(host).isEmpty()) {
            slots.values().removeIf(s -> s.held);
            ops.add(error("The screen could not be put together.", null));
            ops.add(StreamStep.obj("op", "done"));
            problems.addAll(prefixed(END_MISMATCH, "the assembled Sutra is refused by the host's own rules: mend the panels named and send them again in a new stream", host));
            state = "failed";
            return new StreamStep(false, state, ops, problems, null, false, List.of(), assemble(accepted(null, null)), null);
        }
        for (Slot s : new ArrayList<>(slots.values())) {
            if (s.held) {
                slots.remove(s.key);
                ops.add(error("Panel '" + s.key + "' could not be drawn.", s.key));
                problems.add(problem(HELD, "panel '" + s.key + "' waited for a panel that never arrived (" + s.waiting + ")", s.key));
            }
        }
        Compiled whole = compiler.compile(assemble(accepted(null, null)));
        if (!whole.ok()) {
            ops.add(error("The screen could not be put together.", null));
            ops.add(StreamStep.obj("op", "done"));
            problems.addAll(prefixed(END_MISMATCH, "the assembled Sutra does not compile whole: mend the panels named and send them again in a new stream", whole.problems()));
            state = "failed";
            return new StreamStep(false, state, ops, problems, null, false, List.of(), assemble(accepted(null, null)), null);
        }
        List<String> replaced = new ArrayList<>();
        Map<String, Map<String, Object>> byId = panelsById(whole.view());
        for (Slot s : slots.values()) {
            replaced.addAll(panelOps(s, whole.view(), ops));
        }
        boolean headSame = Json.write(canon(withoutContract(withoutPanels(painted)))).equals(Json.write(canon(withoutContract(withoutPanels(whole.view())))));
        if (!headSame) {
            ops.add(StreamStep.obj("op", "paint", "viewModel", withoutPanels(whole.view())));
            painted = whole.view();
        }
        ops.add(StreamStep.obj("op", "done"));
        boolean matched = replaced.isEmpty() && headSame && sameView(streamedView(), whole.view());
        if (!matched) {
            List<String> kept = keptDatasets(whole.view());
            boolean equal = sameView(streamedView(), whole.view());
            problems.add(StreamStep.obj("code", END_MISMATCH, "severity", "warning", "message", "the assembled Sutra compiled whole differs from the view streamed"
                    + (replaced.isEmpty() ? "" : " in " + String.join(", ", replaced)) + (headSame ? "" : (replaced.isEmpty() ? "" : " and") + " in the screen's own members")
                    + (kept.isEmpty() ? "" : " in datasets " + String.join(", ", kept)) + (equal ? ": what differed was sent again, and the streamed view now equals the whole"
                    : ": the painter keeps the rows of a dataset it was given first, so the streamed view is not the whole: paint the whole view again")));
        }
        state = "done";
        finalView = whole.view();
        assembled = assemble(accepted(null, null));
        return new StreamStep(true, state, ops, problems, null, matched, replaced, assembled, finalView);
    }

    /**
     * Time passing: ends the stream when nothing arrived for the quiet time or the whole stream took longer than its limit (an {@code error},
     * then {@code done}); otherwise an empty step. A host calls it while it waits for the agent.
     */
    public StreamStep tick(long nowMs) {
        StreamStep t = expired(nowMs);
        return t != null ? t : new StreamStep(!"failed".equals(state) && !"done".equals(state), state, List.of(), List.of(), held(), null, null, null, null);
    }

    private StreamStep expired(long now) {
        if (!"open".equals(state)) {
            return null;
        }
        String why = now - started > limits.totalMs() ? "the stream took longer than " + seconds(limits.totalMs()) : now - lastAt > limits.quietMs()
                ? "nothing arrived for " + seconds(limits.quietMs()) : null;
        return why == null ? null : failed(TIMEOUT, "The screen stopped arriving.", List.of(problem(TIMEOUT, why + "; the stream is ended: what was drawn stays", null)));
    }

    private static String seconds(long ms) {
        return ms % 60_000 == 0 ? ms / 60_000 + " min" : ms / 1000 + " s";
    }

    // ---- the document carrier --------------------------------------------------------------------------------------------------------

    /**
     * The document carrier: a piece of the text of a stream of YAML documents separated by a line that is exactly {@code ---} (a line {@code ...}
     * ends the stream). A document is taken when the line after it arrives, so a half-written document is never read. The first document is the
     * head (it has {@code sutra:}), a document that has only {@code plan:} is the plan, one that has {@code kind:} (or {@code use:}) is a panel.
     * The answer carries every frame the piece completed.
     */
    public StreamStep feed(String chunk, long nowMs) {
        if (isOver()) {
            return afterEnd(chunk, nowMs);
        }
        List<StreamStep> steps = new ArrayList<>();
        fed += chunk.length();
        if (fed > limits.totalChars() * 2) {
            steps.add(failed(LIMIT, "The screen was too large.", List.of(problem(LIMIT, "the text passed " + limits.totalChars() * 2 + " characters", null))));
            return StreamStep.merge(steps);
        }
        buffer.append(chunk);
        int nl;
        while (!isOver() && (nl = buffer.indexOf("\n")) >= 0) {
            String line = buffer.substring(0, nl);
            buffer.delete(0, nl + 1);
            if (line.endsWith("\r")) {
                line = line.substring(0, line.length() - 1);
            }
            line(line, nowMs, steps);
        }
        if (isOver() && buffer.length() > 0) {                      // the rest of the piece came after the end
            String rest = buffer.toString();
            buffer.setLength(0);
            StreamStep after = afterEnd(rest, nowMs);
            if (!after.problems().isEmpty()) {
                steps.add(after);
            }
        }
        return steps.isEmpty() ? tickStep(nowMs) : StreamStep.merge(steps);
    }

    /** The end of the text of the document carrier: the last document is taken, then the stream ends ({@link #end}). */
    public StreamStep finish(long nowMs) {
        if (isOver()) {
            String rest = buffer.toString();
            buffer.setLength(0);
            return afterEnd(rest, nowMs);
        }
        List<StreamStep> steps = new ArrayList<>();
        if (buffer.length() > 0 && !isOver()) {
            String rest = buffer.toString();
            buffer.setLength(0);
            line(rest.endsWith("\r") ? rest.substring(0, rest.length() - 1) : rest, nowMs, steps);
        }
        if (!isOver()) {
            flush(nowMs, steps);
        }
        if (!isOver()) {
            steps.add(end(nowMs));
        }
        return steps.isEmpty() ? tickStep(nowMs) : StreamStep.merge(steps);
    }

    /** Text that arrives after the end: {@code RCH-5041} the first time it is more than blank lines and comments, then a quiet refusal; the state stays. */
    private StreamStep afterEnd(String text, long now) {
        if (blank(text)) {
            return tickStep(now);
        }
        if (afterEndSaid) {
            return new StreamStep(false, state, List.of(), List.of(), held(), null, null, null, null);
        }
        afterEndSaid = true;
        return outOfOrder("text after the end of the stream is not read", now);
    }

    private static boolean blank(String text) {
        for (String l : text.split("\n", -1)) {
            String t = l.trim();
            if (!t.isEmpty() && !t.startsWith("#")) {
                return false;
            }
        }
        return true;
    }

    private StreamStep tickStep(long now) {
        return tick(now);
    }

    private boolean isOver() {
        return "done".equals(state) || "failed".equals(state);
    }

    private void line(String line, long now, List<StreamStep> steps) {
        if (isOver()) {
            return;
        }
        String bare = trimEnd(line);
        if (bare.equals("---")) {
            flush(now, steps);
        } else if (bare.equals("...")) {
            flush(now, steps);
            if (!isOver()) {
                steps.add(end(now));
            }
        } else {
            docLines.add(line);
        }
    }

    private void flush(long now, List<StreamStep> steps) {
        String text = String.join("\n", docLines);
        docLines.clear();
        if (!blank(text)) {
            steps.add(frameText(text, now));
        }
    }

    private static String trimEnd(String s) {
        int n = s.length();
        while (n > 0 && s.charAt(n - 1) <= ' ') {
            n--;
        }
        return s.substring(0, n);
    }

    private StreamStep frameText(String text, long now) {
        StreamStep t = expired(now);
        if (t != null) {
            return t;
        }
        Map<String, Object> frame;
        try {
            List<PositionalYamlReader.Issue> issues = new ArrayList<>();
            PNode root = new PositionalYamlReader().read(text, issues);
            if (!issues.isEmpty() || !root.isMap()) {
                return notAFrame(issues.isEmpty() ? "a frame is a YAML mapping" : "the frame is not plain YAML: " + issues.get(0).message() + " (line " + issues.get(0).line() + ")", now);
            }
            frame = asMap(root, text);
        } catch (RuntimeException e) {
            return notAFrame("the frame is not YAML that reads: " + cut(String.valueOf(e.getMessage()), 200), now);
        }
        if (frame.containsKey("sutra") || frame.containsKey("rachana")) {
            return begin(frame, null, now, text.length());
        }
        if (frame.size() == 1 && frame.get("plan") instanceof List<?> plan) {
            return plan(plan, now);
        }
        if (frame.containsKey("kind") || frame.containsKey("use")) {
            return panel(frame, now, text.length(), List.of());
        }
        return notAFrame("the frame is none of the four shapes: a head has sutra:, a plan has only plan:, a panel has kind: (or use:)", now);
    }

    private StreamStep notAFrame(String why, long now) {
        if ("open".equals(state)) {
            lastAt = now;
        }
        return new StreamStep(false, state, List.of(), List.of(problem(NOT_A_FRAME, why, null)), held(), null, null, null, null);
    }

    /**
     * A frame as this assembler reads one: the YAML mapping of {@code text}, with the language level kept as text as written; null when the text
     * is not a plain YAML mapping. For a host that cuts a whole Sutra into frames (the generated split run of the conformance suite).
     */
    public static Map<String, Object> readFrame(String text) {
        try {
            List<PositionalYamlReader.Issue> issues = new ArrayList<>();
            PNode root = new PositionalYamlReader().read(text, issues);
            return issues.isEmpty() && root.isMap() ? asMap(root, text) : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The mapping of a parsed frame; the language level stays text as written ({@code 1.10} is not {@code 1.1}). */
    private static Map<String, Object> asMap(PNode root, String text) {
        Map<String, Object> out = new LinkedHashMap<>();
        String[] lines = text.split("\n", -1);
        root.map().forEach((k, v) -> {
            Object value = v.plain();
            if ("rachana".equals(k) && v.value() instanceof Double && v.line() >= 1 && v.line() <= lines.length) {
                String line = lines[v.line() - 1];
                int i = Math.max(0, v.column() - 1);
                int j = i;
                while (j < line.length() && " \t\r,}]#".indexOf(line.charAt(j)) < 0) {
                    j++;
                }
                value = line.substring(i, j);
            }
            out.put(k, value);
        });
        return out;
    }

    // ---- the streamed view and the whole ---------------------------------------------------------------------------------------------

    /**
     * The view the painter holds now: the head's ViewModel (as last painted) with the panels drawn, in the places they were drawn, and the datasets
     * they brought. After {@code done} it equals the {@code viewModel} of the end ({@link #sameView}).
     */
    public Map<String, Object> streamedView() {
        if (painted == null) {
            return Map.of();
        }
        Map<String, Object> view = new LinkedHashMap<>(withoutPanels(painted));
        List<Object> panels = new ArrayList<>();
        for (Slot s : slots.values()) {
            if (!s.held) {
                s.sentPanels.values().forEach(panels::add);
            }
        }
        view.put("panels", panels);
        if (!sentDatasetMaps.isEmpty()) {
            view.put("datasets", new LinkedHashMap<>(sentDatasetMaps));
        }
        return view;
    }

    /** The ViewModel of the whole compile at the end (null before it). */
    public Map<String, Object> view() {
        return finalView;
    }

    /**
     * Whether two ViewModels are the same document (by their JSON): the end-of-stream equality check. Only the stamp ({@code contract}) is left
     * out, because a head without panels speaks the smallest contract the head needs.
     */
    public static boolean sameView(Map<String, Object> streamed, Map<String, Object> whole) {
        return streamed != null && whole != null && Json.write(canon(withoutContract(streamed))).equals(Json.write(canon(withoutContract(whole))));
    }

    private static Map<String, Object> withoutContract(Map<String, Object> v) {
        Map<String, Object> m = new LinkedHashMap<>(v);
        m.remove("contract");
        return m;
    }

    /** A copy with every mapping's keys in order: two documents are the same when their canonical texts are. */
    private static Object canon(Object o) {
        if (o instanceof Map<?, ?> m) {
            Map<String, Object> out = new java.util.TreeMap<>();
            m.forEach((k, v) -> out.put(String.valueOf(k), canon(v)));
            return out;
        }
        if (o instanceof List<?> l) {
            List<Object> out = new ArrayList<>();
            l.forEach(x -> out.add(canon(x)));
            return out;
        }
        return o;
    }

    private static Map<String, Object> withoutPanels(Map<String, Object> view) {
        Map<String, Object> m = new LinkedHashMap<>(view);
        m.remove("panels");
        m.remove("datasets");
        m.put("panels", List.of());
        return m;
    }

    // ---- ops -------------------------------------------------------------------------------------------------------------------------

    /** The ids of the panels the frame {@code s} stands for in {@code view}: the ids no other drawn frame has. */
    private void claim(Slot s, Map<String, Object> view) {
        s.ids = idsOf(s, view);
    }

    /** The panels drawn by the frames other than {@code s}: what the painter counts. */
    private int drawn(Slot s) {
        int n = 0;
        for (Slot o : slots.values()) {
            n += o != s && !o.held ? o.ids.size() : 0;
        }
        return n;
    }

    /** The dataset names the panels {@code ids} of {@code view} read, whether given before or not. */
    private static Set<String> datasetNames(List<String> ids, Map<String, Object> view) {
        Set<String> names = new LinkedHashSet<>();
        Map<String, Map<String, Object>> byId = panelsById(view);
        Map<?, ?> all = view.get("datasets") instanceof Map<?, ?> m ? m : Map.of();
        for (String id : ids) {
            if (byId.get(id) != null) {
                if (all.containsKey(id)) {
                    names.add(id);
                }
                names(byId.get(id), names);
            }
        }
        names.retainAll(all.keySet());
        return names;
    }

    /** The datasets the whole view has differently from the ones the painter was given (it keeps the first rows of a name). */
    private List<String> keptDatasets(Map<String, Object> whole) {
        List<String> out = new ArrayList<>();
        if (whole.get("datasets") instanceof Map<?, ?> all) {
            sentDatasets.forEach((n, json) -> {
                if (all.get(n) != null && !Json.write(all.get(n)).equals(json)) {
                    out.add(n);
                }
            });
        }
        return out;
    }

    private static List<Map<String, Object>> errors(List<Map<String, Object>> problems) {
        return problems.stream().filter(p -> !"warning".equals(p.get("severity")) && !"info".equals(p.get("severity"))).toList();
    }

    private List<String> idsOf(Slot s, Map<String, Object> view) {
        Set<String> others = new LinkedHashSet<>();
        for (Slot o : slots.values()) {
            if (o != s && !o.held) {
                others.addAll(o.ids);
            }
        }
        List<String> ids = new ArrayList<>();
        for (String id : panelsById(view).keySet()) {
            if (!others.contains(id)) {
                ids.add(id);
            }
        }
        if (ids.isEmpty()) {
            ids.add(s.key);
        }
        return ids;
    }

    /**
     * Adds the ops that draw the panels of {@code s} from {@code view}: {@code panel-add} for a panel not yet drawn, {@code panel-replace} for one
     * that is and whose view changed (nothing for one that did not). Returns the ids of the panels it sent again, those drawn before.
     */
    private List<String> panelOps(Slot s, Map<String, Object> view, List<Map<String, Object>> ops) {
        Map<String, Map<String, Object>> byId = panelsById(view);
        List<String> again = new ArrayList<>();
        for (String id : s.ids) {
            Map<String, Object> p = byId.get(id);
            if (p == null) {
                continue;
            }
            String json = Json.write(p);
            String before = s.sent.get(id);
            Map<String, Object> ds = datasetsOf(p, view);
            if (json.equals(before) && ds.isEmpty()) {
                continue;
            }
            Map<String, Object> op = StreamStep.obj("op", before == null ? "panel-add" : "panel-replace", "panel", p);
            if (!ds.isEmpty()) {
                op.put("datasets", ds);
            }
            ops.add(op);
            s.sent.put(id, json);
            s.sentPanels.put(id, p);
            if (before != null) {
                again.add(id);
            }
        }
        return again;
    }

    /**
     * The datasets a panel reads that the painter has not been given. A name is given once: the painter keeps the rows of a name it has
     * (drishti-views-spec), so a dataset the whole compile has differently is not sent again but said at the end ({@code RCH-5046}).
     */
    private Map<String, Object> datasetsOf(Map<String, Object> panel, Map<String, Object> view) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (!(view.get("datasets") instanceof Map<?, ?> all)) {
            return out;
        }
        Set<String> names = new LinkedHashSet<>();
        if (panel.get("id") instanceof String id) {                 // Core names a panel's dataset after the panel when it names none (a failed panel keeps it)
            names.add(id);
        }
        names(panel, names);
        for (String n : names) {
            if (all.get(n) instanceof Map<?, ?> d) {
                @SuppressWarnings("unchecked")
                Map<String, Object> ds = (Map<String, Object>) d;
                String json = Json.write(ds);
                if (!sentDatasets.containsKey(n)) {
                    sentDatasets.put(n, json);
                    sentDatasetMaps.put(n, ds);
                    out.put(n, ds);
                }
            }
        }
        return out;
    }

    private static void names(Object o, Set<String> out) {
        if (o instanceof Map<?, ?> m) {
            for (Map.Entry<?, ?> e : m.entrySet()) {
                if ("dataset".equals(e.getKey()) && e.getValue() instanceof String n) {
                    out.add(n);
                } else {
                    names(e.getValue(), out);
                }
            }
        } else if (o instanceof List<?> l) {
            l.forEach(x -> names(x, out));
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Map<String, Object>> panelsById(Map<String, Object> view) {
        Map<String, Map<String, Object>> out = new LinkedHashMap<>();
        if (view.get("panels") instanceof List<?> l) {
            for (Object o : l) {
                if (o instanceof Map<?, ?> m && m.get("id") instanceof String id) {
                    out.put(id, (Map<String, Object>) m);
                }
            }
        }
        return out;
    }

    private static Map<String, Object> error(String message, String place) {
        Map<String, Object> op = StreamStep.obj("op", "error", "message", cut(message, StreamLimits.PAINTER_MESSAGE));
        if (place != null) {
            op.put("place", place);
        }
        return op;
    }

    // ---- problems --------------------------------------------------------------------------------------------------------------------

    private static Map<String, Object> problem(String code, String message, String place) {
        Map<String, Object> p = StreamStep.obj("code", code, "severity", "error", "message", message);
        if (place != null) {
            p.put("place", place);
        }
        return p;
    }

    /** The stream's own problem first (so the agent reads what to do), then the check's problems as they are. */
    private static List<Map<String, Object>> prefixed(String code, String message, List<Map<String, Object>> problems) {
        List<Map<String, Object>> out = new ArrayList<>();
        out.add(problem(code, message, null));
        out.addAll(problems);
        return out;
    }

    private static List<Map<String, Object>> placed(List<Map<String, Object>> problems, String place) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> p : problems) {
            Map<String, Object> q = new LinkedHashMap<>(p);
            q.putIfAbsent("place", place);
            out.add(q);
        }
        return out;
    }

    private static List<Map<String, Object>> warnings(List<Map<String, Object>> problems) {
        return problems.stream().filter(p -> "warning".equals(p.get("severity")) || "info".equals(p.get("severity"))).toList();
    }

    /** Whether every problem says only that a panel the Sutra names is not (yet) a panel of the screen. */
    private static boolean waiting(List<Map<String, Object>> problems) {
        boolean any = false;
        for (Map<String, Object> p : problems) {
            if ("warning".equals(p.get("severity")) || "info".equals(p.get("severity"))) {
                continue;
            }
            if (!WAITS.matcher(String.valueOf(p.get("message"))).find()) {
                return false;
            }
            any = true;
        }
        return any;
    }

    private static String waitingFor(List<Map<String, Object>> problems) {
        Set<String> names = new LinkedHashSet<>();
        for (Map<String, Object> p : problems) {
            Matcher m = NAMED.matcher(String.valueOf(p.get("message")));
            if (m.find()) {
                names.add("'" + m.group(1) + "'");
            }
        }
        return names.isEmpty() ? "a panel named in it" : "panel " + String.join(", ", names);
    }

    private StreamStep refuse(String key, List<Map<String, Object>> problems) {
        int n = refusals.merge(key, 1, Integer::sum);
        List<Map<String, Object>> ops = new ArrayList<>();
        List<Map<String, Object>> out = new ArrayList<>(problems);
        if (n >= limits.attempts()) {
            givenUp.add(key);
            if (!slots.containsKey(key) || slots.get(key).held) {
                ops.add(error("Panel '" + key + "' could not be drawn.", key));
            }
            out.add(problem(LIMIT, "panel '" + key + "' was refused " + n + " times: it is not taken again", key));
        }
        return new StreamStep(false, state, ops, out, held(), null, null, null, null);
    }

    private StreamStep outOfOrder(String what, long now) {
        return new StreamStep(false, state, List.of(), List.of(problem(OUT_OF_ORDER, "a frame out of order: " + what, null)), held(), null, null, null, null);
    }

    /** Ends the stream with an {@code error} and {@code done}: what was drawn stays, the rest is said. */
    private StreamStep failed(String code, String reader, List<Map<String, Object>> problems) {
        state = "failed";
        return new StreamStep(false, state, List.of(error(reader, null), StreamStep.obj("op", "done")), problems, null, null, null, null, null);
    }

    private List<String> held() {
        List<String> out = new ArrayList<>();
        slots.values().forEach(s -> {
            if (s.held) {
                out.add(s.key);
            }
        });
        return out;
    }

    // ---- assembling ------------------------------------------------------------------------------------------------------------------

    /** The panels drawn so far in their order; {@code key} given: that frame replaced in place (or appended); {@code extra}: a held frame tried too. */
    private List<Map<String, Object>> accepted(String key, Map<String, Object> frame, Slot... extra) {
        List<Map<String, Object>> out = new ArrayList<>();
        boolean placed = key == null;
        for (Slot s : slots.values()) {
            if (s.key.equals(key)) {
                out.add(frame);
                placed = true;
            } else if (!s.held || extra.length > 0 && extra[0] == s) {
                out.add(s.panel);
            }
        }
        if (!placed) {
            out.add(frame);
        }
        return out;
    }

    /** The Sutra text: the head's keys as written, then {@code panels:} with one flow mapping per panel; every value is JSON, which YAML reads. */
    private String assemble(List<Map<String, Object>> panels) {
        StringBuilder sb = new StringBuilder();
        head.forEach((k, v) -> sb.append(KEY.matcher(k).matches() ? k : Json.quote(k)).append(": ").append(Json.write(v)).append('\n'));
        if (panels.isEmpty()) {
            return sb.append("panels: []\n").toString();
        }
        sb.append("panels:\n");
        panels.forEach(p -> sb.append("  - ").append(Json.write(p)).append('\n'));
        return sb.toString();
    }

    /**
     * The name of a panel frame: its {@code id}; for a {@code use:}, its {@code as:}, else the reference it uses (a fragment used once needs no
     * {@code as:}, which would rename its panels; one used twice has one, as the check asks). Null when the frame is not a panel.
     */
    private static String keyOf(Map<String, Object> frame) {
        if (frame == null) {
            return null;
        }
        if (frame.containsKey("use")) {
            Object as = frame.get("as");
            if (as != null) {
                return as instanceof String s && WORD.matcher(s).matches() ? s : null;
            }
            return frame.get("use") instanceof String u && !u.isBlank() && u.length() <= 200 ? u : null;
        }
        return frame.get("id") instanceof String s && frame.containsKey("kind") && WORD.matcher(s).matches() ? s : null;
    }

    private static String cut(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
