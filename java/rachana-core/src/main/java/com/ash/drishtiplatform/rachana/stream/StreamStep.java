/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.stream;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The answer to one call of a {@link StreamAssembler}: what the painter is sent and what the agent is told.
 *
 * @param accepted whether the frame was taken (a head frozen, a panel drawn or held); false for a refused frame and a stopped stream
 * @param state {@code new}, {@code open}, {@code done} (the stream ended well) or {@code failed} (it ended with an {@code error})
 * @param ops the ops for the painter, in order: {@code paint} (a host action: paint this ViewModel), then the stream ops
 *     {@code skeleton}, {@code panel-add}, {@code panel-replace}, {@code error} and {@code done} (drishti-views-spec STREAM_OPS)
 * @param problems what is wrong, for the agent: {@code {code, severity, message, place?, path?, line?}}; {@code RCH-50nn} are the stream's own
 * @param held the panels taken but not yet drawn, each waiting for a panel that has not arrived
 * @param matched at the end only: whether what was streamed already equalled the whole compile (no panel had to be sent again); else null
 * @param replaced at the end only: the panels the final compile sent again
 * @param assembled at the end only: the assembled Sutra, the ephemeral Sutra a person can save; else null
 * @param viewModel at the end only: the whole compile's ViewModel (equal to the streamed view); else null
 */
public record StreamStep(boolean accepted, String state, List<Map<String, Object>> ops, List<Map<String, Object>> problems, List<String> held,
        Boolean matched, List<String> replaced, String assembled, Map<String, Object> viewModel) {

    /** A mutable mapping of {@code keysAndValues} in the order given. */
    static Map<String, Object> obj(Object... keysAndValues) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        for (int i = 0; i + 1 < keysAndValues.length; i += 2) {
            m.put(String.valueOf(keysAndValues[i]), keysAndValues[i + 1]);
        }
        return m;
    }

    /** The lists copied; empty when null. */
    public StreamStep {
        ops = List.copyOf(ops);
        problems = List.copyOf(problems);
        held = held == null ? List.of() : List.copyOf(held);
        replaced = replaced == null ? List.of() : List.copyOf(replaced);
    }

    /** The step as a JSON-shaped map: {@code accepted}, {@code state}, {@code ops}, {@code problems}, and the others when they have something to say. */
    public Map<String, Object> toMap() {
        Map<String, Object> m = obj("accepted", accepted, "state", state, "ops", ops, "problems", problems);
        if (!held.isEmpty()) {
            m.put("held", held);
        }
        if (matched != null) {
            m.put("matched", matched);
            m.put("replaced", replaced);
        }
        if (assembled != null) {
            m.put("assembled", assembled);
        }
        if (viewModel != null) {
            m.put("viewModel", viewModel);
        }
        return m;
    }

    /** Several steps as one (a document stream carries many frames at once): the ops and problems in order, the last state. */
    static StreamStep merge(List<StreamStep> steps) {
        List<Map<String, Object>> ops = new ArrayList<>();
        List<Map<String, Object>> problems = new ArrayList<>();
        List<String> held = new ArrayList<>();
        boolean accepted = !steps.isEmpty();
        StreamStep last = null;
        for (StreamStep s : steps) {
            ops.addAll(s.ops);
            problems.addAll(s.problems);
            accepted &= s.accepted;
            last = s;
            held = new ArrayList<>(s.held);
        }
        return last == null ? new StreamStep(false, "new", ops, problems, held, null, null, null, null)
                : new StreamStep(accepted, last.state, ops, problems, held, last.matched, last.replaced, last.assembled, last.viewModel);
    }
}
