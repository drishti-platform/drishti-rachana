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
import java.util.Map;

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
        return check(plan, report, index, Map.of());
    }

    /** As above, and a chosen item must be of the kind its subject takes (a period is a date field) and, for a field or measure, of the model of its intent. */
    public static List<Problem> check(Plan plan, List<Row> report, OfferIndex index, Map<String, String> intentModel) {
        List<Problem> out = new ArrayList<>();
        if (!java.util.Objects.equals(plan.offer(), index.offer().digest())) {
            out.add(new Problem(RmkCodes.NOT_IN_OFFER, "the plan binds another Offer than the one given: read the passage again"));
        }
        java.util.Set<String> docModels = new java.util.LinkedHashSet<>();
        plan.entries().forEach(e -> {
            OfferIndex.Item m = index.get(e.chosen());
            if (m != null && m.kind().equals("model")) {
                docModels.add(m.id());
            }
        });
        Map<String, String> firstModel = new java.util.LinkedHashMap<>();
        for (Plan.Entry e : plan.entries()) {
            OfferIndex.Item it = index.get(e.chosen());
            if (it != null && it.model() != null && (it.kind().equals("field") || it.kind().equals("measure"))) {
                firstModel.putIfAbsent(e.intent(), it.model());     // the line's own model when the binder gave none: the first one it names
            }
        }
        for (Plan.Entry e : plan.entries()) {
            if (e.chosen() != null && !index.has(e.chosen())) {
                out.add(new Problem(RmkCodes.NOT_IN_OFFER, e.subject() + " of " + e.intent() + " names " + e.chosen() + ", which the Offer does not have"));
            }
            OfferIndex.Item item = index.get(e.chosen());
            if (item != null) {
                String wrong = wrongFor(e.subject(), item, intentModel.getOrDefault(e.intent(), firstModel.get(e.intent())));
                if (wrong != null) {
                    out.add(new Problem(RmkCodes.NOT_IN_OFFER, e.subject() + " of " + e.intent() + " is " + item.name() + ", " + wrong));
                } else if (item.model() != null && !docModels.isEmpty() && !docModels.contains(item.model())) {
                    out.add(new Problem(RmkCodes.NOT_IN_OFFER, e.subject() + " of " + e.intent() + " is " + item.name() + ", which belongs to a model the passage does not read"));
                }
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

    /** Why an item cannot be the choice of a subject (null: it can). */
    private static String wrongFor(String subject, OfferIndex.Item item, String model) {
        String kind = item.kind();
        boolean ok;
        if (subject.equals("model") || subject.startsWith("model:")) {
            ok = kind.equals("model");
        } else if (subject.equals("theme")) {
            ok = kind.equals("theme");
        } else if (subject.equals("fragment")) {
            ok = kind.equals("fragment");
        } else if (subject.equals("period")) {
            ok = kind.equals("field") && "date".equals(item.type());
        } else if (subject.startsWith("measure:")) {
            ok = kind.equals("measure");
        } else if (subject.startsWith("field:") || subject.startsWith("filter:") || subject.startsWith("control:")) {
            ok = kind.equals("field");
        } else if (subject.equals("order") || subject.startsWith("param:")) {
            ok = kind.equals("field") || kind.equals("measure");
        } else {
            ok = true;
        }
        if (!ok) {
            return "which is a " + kind + (subject.equals("period") ? " that is not a date field" : "") + " and cannot be that";
        }
        if (model != null && item.model() != null && !item.model().equals(model)) {
            return "which belongs to another model than the one of the line";
        }
        return null;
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
