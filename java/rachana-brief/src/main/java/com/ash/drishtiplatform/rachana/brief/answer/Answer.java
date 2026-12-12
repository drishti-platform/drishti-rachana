/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.answer;

import static com.ash.drishtiplatform.rachana.brief.Fields.map;
import static com.ash.drishtiplatform.rachana.brief.Fields.maps;

import com.ash.drishtiplatform.rachana.brief.Brief;
import com.ash.drishtiplatform.rachana.brief.Value;
import com.ash.drishtiplatform.rachana.brief.bind.Row;
import com.ash.drishtiplatform.rachana.brief.compose.Op;
import com.ash.drishtiplatform.rachana.brief.plan.Plan;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The answer of compose and of answer: {@code state}, the plan, the report rows, the questions still open, and either {@code ops} (an existing text is patched)
 * or {@code text} (an empty document, or "take the passage"). {@code state}: {@code ready} (nothing open), {@code review} (composed; choices to confirm),
 * {@code questions} (composed without the lines that have an open name), {@code refused} (nothing composed; {@code message} says why in words).
 * {@code textDigest} is the digest of the text the answer was made for: the host applies the ops only to a text that still has it.
 */
public record Answer(String state, String message, String code, Plan plan, List<Row> report, List<Brief.Question> questions, List<Op> ops, String text,
        List<Conflict> conflicts, List<Brief.Finding> findings, String briefDigest, String textDigest) implements Value {

    /** A panel changed on the canvas that the passage also changed: kept unless the person takes the passage's. */
    public record Conflict(String panel, String message) implements Value {
        @Override
        public Map<String, Object> toMap() {
            return map("panel", panel, "message", message, "choices", List.of("keep mine", "take the passage"));
        }
    }

    public static Answer refused(String code, String message, String textDigest) {
        return new Answer("refused", message, code, null, List.of(), List.of(), List.of(), null, List.of(), List.of(), null, textDigest);
    }

    @Override
    public Map<String, Object> toMap() {
        List<Object> o = new ArrayList<>();
        ops.forEach(op -> o.add(op.toMap()));
        return map("state", state, "message", message, "code", code, "plan", plan == null ? null : plan.toMap(), "report", maps(report), "questions", maps(questions),
                "ops", text == null ? o : null, "text", text, "conflicts", maps(conflicts), "findings", maps(findings), "brief", briefDigest, "textDigest", textDigest);
    }
}
