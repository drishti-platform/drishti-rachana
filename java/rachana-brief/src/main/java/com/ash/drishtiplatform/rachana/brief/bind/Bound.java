/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.bind;

import com.ash.drishtiplatform.rachana.brief.Brief;
import com.ash.drishtiplatform.rachana.brief.offer.Offer;
import com.ash.drishtiplatform.rachana.brief.plan.Plan;
import java.util.List;
import java.util.Map;

/**
 * A brief bound to an Offer: the plan, its report rows, the models of the document and the model of each intent. The composer writes only from this.
 *
 * @param models the model ids the document reads, the first is the document's {@code model:}
 * @param intentModel intent id to its model id (absent: the intent has no name that belongs to a model)
 */
public record Bound(Brief brief, Offer offer, Plan plan, List<Row> report, List<String> models, Map<String, String> intentModel) {

    /** The entry of an intent's subject, or null. */
    public Plan.Entry entry(String intent, String subject) {
        for (Plan.Entry e : plan.entries()) {
            if (e.intent().equals(intent) && e.subject().equals(subject)) {
                return e;
            }
        }
        return null;
    }

    /** The open rows: what the person still has to answer (questions) or confirm (inferred). */
    public List<Row> open() {
        return report.stream().filter(Row::open).toList();
    }
}
