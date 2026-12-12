/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.bind;

import com.ash.drishtiplatform.rachana.brief.Brief;
import com.ash.drishtiplatform.rachana.brief.RmkCodes;
import com.ash.drishtiplatform.rachana.brief.offer.Offer;
import com.ash.drishtiplatform.rachana.brief.plan.Plan;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The binder (C4 step 2): a Design Brief 2 and an Offer 2 to a Binding Plan 1, by rules and nothing else (no model, no search). A reference is an exact
 * Offer id or a display name (case and surrounding space ignored); a name that two offered things share is a question with its candidates, a name that
 * matches nothing is a question with none. The state rules are {@link Plan.Entry}'s: a choice by name or id from a file is {@code exact}; one made by a
 * rule or by a planner is {@code inferred}, not confirmed, and has an open report row. Pure and deterministic.
 */
public final class Binder {

    private final OfferIndex index;
    private final Brief brief;
    private final boolean planner;
    private final List<Plan.Entry> entries = new ArrayList<>();
    private final List<Row> report = new ArrayList<>();
    private final Map<String, String> intentModel = new LinkedHashMap<>();
    private final List<String> models = new ArrayList<>();

    private final java.util.Set<String> person;

    private Binder(Brief brief, Offer offer, java.util.Set<String> person) {
        this.person = person;
        this.brief = brief;
        this.index = new OfferIndex(offer);
        this.planner = brief.origin() != null && "planner/2".equals(brief.origin().reader());
    }

    public static Bound bind(Brief brief, Offer offer) {
        return bind(brief, offer, java.util.Set.of());
    }

    /**
     * As {@link #bind(Brief, Offer)}, where {@code person} holds the entries the person chose or confirmed, as {@code intent|subject}: those become
     * {@code inferred}, {@code by: person}, {@code confirmed: true} (never {@code exact}: nothing sets an inferred entry to exact) and their rows are closed.
     */
    public static Bound bind(Brief brief, Offer offer, java.util.Set<String> person) {
        Brief sealed = brief.digest() == null ? brief.sealed() : brief;
        Offer o = offer.digest() == null ? offer.sealed() : offer;
        return new Binder(sealed, o, person).run();
    }

    /** The key of an entry in the person's set. */
    public static String key(String intent, String subject) {
        return intent + "|" + subject;
    }

    private Bound run() {
        resolveModels();
        resolveTheme();
        for (Brief.Control c : brief.controls()) {
            Plan.Entry e = ref(c.id(), "control:" + c.id(), c.field(), List.of("field"));
            if (e != null && e.chosen() != null && !models.contains(index.get(e.chosen()).model())) {
                modelMismatch(c.id(), "control:" + c.id());
            }
        }
        for (Brief.Intent i : brief.intents()) {
            intent(i);
        }
        for (Brief.Question q : brief.questions()) {
            entries.add(new Plan.Entry(q.intent(), "question:" + q.id(), "question", null, null, false, "none", q.candidates(), q.code() == null ? RmkCodes.NAME_UNKNOWN : q.code()));
            row(entries.get(entries.size() - 1), q.why() == null ? RmkCodes.ALL.get(q.code()) : q.why() + (q.subject().isEmpty() ? "" : ": " + q.subject()));
        }
        Plan plan = new Plan(Plan.MAJOR, brief.digest(), index.offer().digest(), List.copyOf(entries), null).sealed();
        return new Bound(brief, index.offer(), plan, List.copyOf(report), List.copyOf(models), com.ash.drishtiplatform.rachana.model.Ordered.copy(intentModel));
    }

    // ---- document level ----

    private void resolveModels() {
        List<String> written = brief.models();
        for (int k = 0; k < written.size(); k++) {
            Plan.Entry e = ref("brief", "model:" + k, written.get(k), List.of("model"));
            if (e != null && e.chosen() != null && !models.contains(e.chosen())) {
                models.add(e.chosen());
            }
        }
        if (!models.isEmpty() || !written.isEmpty()) {
            return;                                                     // the passage chose (a question holds the rest)
        }
        List<OfferIndex.Item> all = index.all().stream().filter(i -> i.kind().equals("model")).toList();
        if (all.size() == 1) {
            add(new Plan.Entry("brief", "model", "inferred", all.get(0).id(), "rule", false, "strong", List.of(), "RMK-408"),
                    "the only model you may read is " + all.get(0).name() + "; please confirm");
            models.add(all.get(0).id());
        } else {
            List<Brief.Candidate> c = new ArrayList<>();
            all.stream().limit(3).forEach(m -> c.add(new Brief.Candidate(m.id(), m.name(), "model")));
            add(new Plan.Entry("brief", "model", all.isEmpty() ? "unbound" : "question", null, null, false, "none", c, RmkCodes.NO_MODEL),
                    all.isEmpty() ? "there is no model to read" : "the passage names no model and there are " + all.size() + " to choose from");
        }
    }

    private void resolveTheme() {
        if (brief.theme() != null) {
            ref("brief", "theme", brief.theme(), List.of("theme"));
        }
    }

    // ---- an intent ----

    private void intent(Brief.Intent i) {
        String id = i.id();
        List<OfferIndex.Item> used = new ArrayList<>();
        List<Plan.Entry> mine = new ArrayList<>();
        for (int k = 0; k < i.measures().size(); k++) {
            take(mine, used, ref(id, "measure:" + k, i.measures().get(k), List.of("measure")));
        }
        for (int k = 0; k < i.fields().size(); k++) {
            take(mine, used, ref(id, "field:" + k, i.fields().get(k).ref(), List.of("field")));
        }
        for (int k = 0; k < i.filters().size(); k++) {
            take(mine, used, ref(id, "filter:" + k, i.filters().get(k).field(), List.of("field")));
        }
        if (i.order() != null) {
            take(mine, used, ref(id, "order", i.order().by(), List.of("measure", "field")));
        }
        Offer.FragmentOffer frag = null;
        if (i.fragment() != null) {
            Plan.Entry fe = ref(id, "fragment", i.fragment().ref(), List.of("fragment"));
            if (fe != null && fe.chosen() != null) {
                frag = index.fragment(fe.chosen());
            }
        }
        String model = modelOf(id, used, mine);
        if (frag != null) {
            params(id, frag, i);
        }
        if (i.period() != null) {
            period(id, model);
        }
    }

    private void take(List<Plan.Entry> mine, List<OfferIndex.Item> used, Plan.Entry e) {
        if (e != null && e.chosen() != null) {
            mine.add(e);
            used.add(index.get(e.chosen()));
        }
    }

    /** One intent reads one model, a model of the document: the first named measure's (else the first field's); a name of another model is a question. */
    private String modelOf(String intent, List<OfferIndex.Item> used, List<Plan.Entry> mine) {
        if (used.isEmpty()) {
            return models.size() == 1 ? models.get(0) : null;
        }
        String model = used.stream().filter(u -> u.kind().equals("measure")).map(OfferIndex.Item::model).findFirst().orElse(used.get(0).model());
        if (!models.contains(model)) {
            for (int k = 0; k < mine.size(); k++) {
                if (index.get(mine.get(k).chosen()).model().equals(model)) {
                    replaceWithQuestion(mine.get(k), "the model " + model + " is not one this passage reads");
                }
            }
            return null;
        }
        for (Plan.Entry e : mine) {
            if (!index.get(e.chosen()).model().equals(model)) {
                replaceWithQuestion(e, "the name belongs to another model than the rest of this line (" + model + ")");
            }
        }
        intentModel.put(intent, model);
        return model;
    }

    private void replaceWithQuestion(Plan.Entry e, String why) {
        int at = entries.indexOf(e);
        Plan.Entry q = new Plan.Entry(e.intent(), e.subject(), "question", null, null, false, "none", List.of(), "RMK-404");
        entries.set(at, q);
        report.removeIf(r -> r.intent().equals(e.intent()) && r.subject().equals(e.subject()));
        row(q, why);
    }

    private void modelMismatch(String intent, String subject) {
        for (Plan.Entry e : entries) {
            if (e.intent().equals(intent) && e.subject().equals(subject)) {
                replaceWithQuestion(e, "the field belongs to a model this passage does not read");
                return;
            }
        }
    }

    /** Fragment parameters are filled by position, a rule: measure parameters take the line's measures, field parameters its fields, in the order written. */
    private void params(String intent, Offer.FragmentOffer frag, Brief.Intent i) {
        List<String> measures = i.measures().stream().filter(m -> m != null).toList();
        List<String> fields = i.fields().stream().map(Brief.FieldRef::ref).filter(r -> r != null).toList();
        int m = 0;
        int f = 0;
        for (Offer.Param p : frag.params()) {
            String subject = "param:" + p.path();
            String chosen = null;
            if ("measure".equals(p.type()) && m < measures.size()) {
                chosen = measures.get(m++);
            } else if ("field".equals(p.type()) && f < fields.size()) {
                chosen = fields.get(f++);
            } else if (!"measure".equals(p.type()) && !"field".equals(p.type())) {
                continue;                                               // a literal parameter keeps the fragment's own default
            }
            if (chosen == null) {
                if (p.required()) {
                    add(new Plan.Entry(intent, subject, "question", null, null, false, "none", List.of(), "RMK-403"), "the fragment needs " + p.path() + " and the line has no name for it");
                }
                continue;
            }
            OfferIndex.Item item = index.get(chosen);
            if (item == null) {
                continue;                                               // the ref entry already says why
            }
            add(new Plan.Entry(intent, subject, "inferred", item.id(), "rule", false, "strong", List.of(), "RMK-408"),
                    "the name " + item.name() + " is given to " + p.path() + " by its place in the line; please confirm");
        }
        if (m < measures.size() || f < fields.size()) {
            add(new Plan.Entry(intent, "left-out", "left-out", null, null, false, "none", List.of(), RmkCodes.LEFT_OUT), "the fragment has no place for " + (measures.size() - m + fields.size() - f) + " name(s) of the line");
        }
    }

    /** A relative window needs a date to apply to: the intent's model's one date field is chosen by a rule (please confirm); none or several is a question. */
    private void period(String intent, String model) {
        List<OfferIndex.Item> dates = model == null ? List.of() : index.dateFields(model);
        if (dates.size() == 1) {
            add(new Plan.Entry(intent, "period", "inferred", dates.get(0).id(), "rule", false, "strong", List.of(), "RMK-408"),
                    "the window applies to " + dates.get(0).name() + ", the model's only date, as a control of the page; please confirm");
        } else {
            List<Brief.Candidate> c = new ArrayList<>();
            dates.stream().limit(3).forEach(d -> c.add(new Brief.Candidate(d.id(), d.name(), "field")));
            add(new Plan.Entry(intent, "period", "question", null, null, false, "none", c, dates.isEmpty() ? "RMK-404" : RmkCodes.NAME_TIE),
                    dates.isEmpty() ? "the model has no date to apply the window to" : "the model has several dates: which one does the window apply to");
        }
    }

    // ---- one reference ----

    /** Binds one written reference (an id or a name). Null reference: nothing to bind (a question holds the place). */
    private Plan.Entry ref(String intent, String subject, String written, List<String> kinds) {
        if (written == null) {
            return null;
        }
        OfferIndex.Item byId = index.get(written);
        if (byId != null && kinds.contains(byId.kind())) {
            return chosen(intent, subject, byId, "exact");
        }
        List<OfferIndex.Item> hits = index.byName(written, kinds);
        if (hits.size() == 1) {
            return chosen(intent, subject, hits.get(0), "exact");
        }
        List<Brief.Candidate> c = new ArrayList<>();
        hits.stream().limit(3).forEach(h -> c.add(new Brief.Candidate(h.id(), h.name(), h.kind())));
        Plan.Entry q = new Plan.Entry(intent, subject, "question", null, null, false, "none", c, hits.isEmpty() ? RmkCodes.NOT_IN_CATALOGUE : RmkCodes.NAME_TIE);
        add(q, hits.isEmpty() ? "\"" + written + "\" is not in your catalogue" : "\"" + written + "\" is the name of " + hits.size() + " offered things");
        return q;
    }

    private Plan.Entry chosen(String intent, String subject, OfferIndex.Item item, String how) {
        Plan.Entry e = planner
                ? new Plan.Entry(intent, subject, "inferred", item.id(), "agent", false, "weak", List.of(), "RMK-409")
                : new Plan.Entry(intent, subject, "exact", item.id(), "file", false, "exact", List.of(), null);
        add(e, planner ? "chosen by the assistant: " + item.name() + "; please confirm" : null);
        return entries.get(entries.size() - 1);
    }

    private void add(Plan.Entry e, String message) {
        if (e.chosen() != null && !e.state().equals("question") && person.contains(key(e.intent(), e.subject()))) {
            e = new Plan.Entry(e.intent(), e.subject(), "inferred", e.chosen(), "person", true, "strong", List.of(), e.code() == null ? "RMK-408" : e.code());
            message = "chosen by you";
        }
        entries.add(e);
        row(e, message);
    }

    private void row(Plan.Entry e, String message) {
        if (e.state().equals("exact")) {
            return;
        }
        if (e.confirmed() && message != null && !message.equals("chosen by you")) {
            message = "chosen by you";
        }
        report.add(new Row(report.size() + 1, e.intent(), e.subject(), e.state(), e.code(), message, e.candidates(), !e.confirmed()));
    }
}
