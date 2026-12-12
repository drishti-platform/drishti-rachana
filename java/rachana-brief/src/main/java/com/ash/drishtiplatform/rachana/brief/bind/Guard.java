/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.bind;

import com.ash.drishtiplatform.rachana.brief.RmkCodes;
import com.ash.drishtiplatform.rachana.brief.plan.Plan;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * The one guard (C4 step 3), run in production as well as in tests: whatever was chosen, by anyone, nothing outside the Offer gets through
 * ({@code RMK-501}), and nothing inferred is silent. {@link #check} looks at a plan, {@link #checkNames} at the ids a composed Sutra is about to name.
 */
public final class Guard {
    private Guard() {}

    /** A refusal: the code and the words. */
    public record Problem(String code, String message) {}

    /** The plan against the Offer and its report: every chosen id and candidate is offered; every inferred, question and unbound entry has an open row. */
    public static List<Problem> check(Plan plan, List<Row> report, OfferIndex index) {
        List<Problem> out = new ArrayList<>();
        if (!java.util.Objects.equals(plan.offer(), index.offer().digest())) {
            out.add(new Problem(RmkCodes.NOT_IN_OFFER, "the plan binds another Offer than the one given: read the passage again"));
        }
        for (Plan.Entry e : plan.entries()) {
            if (e.chosen() != null && !index.has(e.chosen())) {
                out.add(new Problem(RmkCodes.NOT_IN_OFFER, e.subject() + " of " + e.intent() + " names " + e.chosen() + ", which the Offer does not have"));
            }
            e.candidates().forEach(c -> {
                if (!index.has(c.id())) {
                    out.add(new Problem(RmkCodes.NOT_IN_OFFER, "a candidate of " + e.subject() + " of " + e.intent() + " is " + c.id() + ", which the Offer does not have"));
                }
            });
            boolean needsRow = e.state().equals("question") || e.state().equals("unbound") || e.state().equals("inferred") && !e.confirmed();
            if (needsRow && report.stream().noneMatch(r -> r.open() && r.intent().equals(e.intent()) && r.subject().equals(e.subject()))) {
                out.add(new Problem(RmkCodes.NOT_IN_OFFER, e.state() + " " + e.subject() + " of " + e.intent() + " has no open row: nothing inferred is silent"));
            }
        }
        return out;
    }

    /** The ids a Sutra is about to name: each must be the Offer's. */
    public static List<Problem> checkNames(Collection<String> ids, OfferIndex index) {
        List<Problem> out = new ArrayList<>();
        for (String id : ids) {
            if (!index.has(id)) {
                out.add(new Problem(RmkCodes.NOT_IN_OFFER, "the Sutra would name " + id + ", which the Offer does not have"));
            }
        }
        return out;
    }
}
