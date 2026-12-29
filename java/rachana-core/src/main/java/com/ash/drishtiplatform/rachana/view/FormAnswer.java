/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The one answer a server gives to a sent form (contract 1.5, SPEC 2.11.13): a {@code form} panel's {@code submit} or {@code cancel}, an
 * edited row. Core writes the outcome, the problems and the effects ({@code ScreenWire.submit}); the host adds its own words and where it
 * goes next. The host posts the form with its own sign-in and tokens: the answer never carries one.
 *
 * @param outcome {@code sent} (the checks passed and the effects ran), {@code refused} (an error among the problems: nothing ran) or
 *     {@code cancelled}
 * @param problems the failing checks, or none
 * @param effects the effects run, in order ({@code EffectView}, the sent values filled in), or none
 * @param notice the host's words about what it did, or none
 * @param go the page the host opens next, or none
 */
@Include(Include.Rule.NON_NULL)
public record FormAnswer(String outcome, @Include(Include.Rule.NON_EMPTY) List<FormProblem> problems,
        @Include(Include.Rule.NON_EMPTY) List<Map<String, Object>> effects, ViewModel.Notice notice, PanelData.RouteRef go,
        @Include(Include.Rule.NON_NULL) String status) {

    /** An answer that gives no flow status (contract 1.10: a flow's send answers with the status its server keeps). */
    public FormAnswer(String outcome, List<FormProblem> problems, List<Map<String, Object>> effects, ViewModel.Notice notice, PanelData.RouteRef go) {
        this(outcome, problems, effects, notice, go, null);
    }

    /** The same answer with the status the server gives a flow after the send (contract 1.10, SPEC 2.18.5); an open set for a painter. */
    public FormAnswer withStatus(String next) {
        return new FormAnswer(outcome, problems, effects, notice, go, next);
    }

    /**
     * One failing check of a sent form.
     *
     * @param field the field it is about, or none (a rule over several)
     * @param message the words, the form's own
     * @param severity {@code error} (refuses the form) or {@code warn} (said, kept)
     */
    @Include(Include.Rule.NON_NULL)
    public record FormProblem(String field, String message, String severity) {}

    /** The answer Core gives: refused when a problem is an error, else sent ({@code cancel}: cancelled). */
    public static FormAnswer of(String trigger, List<FormProblem> problems, List<Map<String, Object>> effects) {
        boolean refused = problems != null && problems.stream().anyMatch(p -> !"warn".equals(p.severity()));
        String outcome = refused ? "refused" : "cancel".equals(trigger) ? "cancelled" : "sent";
        return new FormAnswer(outcome, problems == null || problems.isEmpty() ? null : List.copyOf(problems),
                effects == null || effects.isEmpty() || refused ? null : List.copyOf(effects), null, null);
    }

    /** The same answer with the host's words and the page it opens next (either may be null). */
    public FormAnswer withHost(ViewModel.Notice words, PanelData.RouteRef next) {
        return new FormAnswer(outcome, problems, effects, words, next, status);
    }

    /** The answer as JSON (canonical, as a view is written). */
    public String json() {
        return ViewJson.write(this);
    }

    static List<FormProblem> problems(List<Map<String, Object>> raw) {
        List<FormProblem> out = new ArrayList<>();
        for (Map<String, Object> m : raw) {
            out.add(new FormProblem(m.get("field") == null ? null : String.valueOf(m.get("field")), String.valueOf(m.get("message")),
                    m.get("severity") == null ? "error" : String.valueOf(m.get("severity"))));
        }
        return out;
    }
}
