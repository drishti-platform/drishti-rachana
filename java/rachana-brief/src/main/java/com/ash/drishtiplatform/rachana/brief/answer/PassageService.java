/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.answer;

import com.ash.drishtiplatform.rachana.brief.Brief;
import com.ash.drishtiplatform.rachana.brief.Canon;
import com.ash.drishtiplatform.rachana.brief.RmkCodes;
import com.ash.drishtiplatform.rachana.brief.bind.Binder;
import com.ash.drishtiplatform.rachana.brief.bind.Bound;
import com.ash.drishtiplatform.rachana.brief.bind.Guard;
import com.ash.drishtiplatform.rachana.brief.bind.OfferIndex;
import com.ash.drishtiplatform.rachana.brief.bind.Row;
import com.ash.drishtiplatform.rachana.brief.compose.Composer;
import com.ash.drishtiplatform.rachana.brief.compose.Composition;
import com.ash.drishtiplatform.rachana.brief.compose.Op;
import com.ash.drishtiplatform.rachana.brief.compose.Patch;
import com.ash.drishtiplatform.rachana.brief.compose.SutraYaml;
import com.ash.drishtiplatform.rachana.brief.offer.Offer;
import com.ash.drishtiplatform.rachana.brief.offer.OfferVocabulary;
import com.ash.drishtiplatform.rachana.brief.plan.Plan;
import com.ash.drishtiplatform.rachana.brief.read.StrictReader;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The whole strict pipeline behind one call, with no model: read the passage, bind it to the person's Offer, guard, compose, and answer with the ops that
 * patch the text (or the whole text when the document is empty or the person takes the passage). Pure and deterministic: the same request gives the same
 * bytes. The Java side never serializes over an existing text.
 */
public final class PassageService {
    private PassageService() {}

    /** Compose, with the person's answers and confirmations of this request applied. */
    public static Answer compose(Request r) {
        String digest = Canon.sha256(r.text());
        if (r.textDigest() == null && !r.text().isBlank()) {
            return Answer.refused(RmkCodes.TEXT_NOT_SEEN, "The request holds a text but not its digest, so nothing says the pane read this text: send the digest of the text you read.", digest);
        }
        if (r.textDigest() != null && !r.textDigest().equalsIgnoreCase(digest)) {
            return Answer.refused(RmkCodes.STALE_TEXT, "The text changed since the passage was read (it is not the text you asked about): compose again from the text as it is now.", digest);
        }
        Offer offer = r.offer().digest() == null ? r.offer().sealed() : r.offer();
        Brief brief = StrictReader.read(r.passage(), OfferVocabulary.of(offer));
        List<Brief.Finding> findings = new ArrayList<>(brief.findings());
        Set<String> person = new LinkedHashSet<>(r.confirm());
        brief = apply(brief, r.answers(), person, findings, new OfferIndex(offer));
        Bound bound = Binder.bind(brief, offer, person);
        OfferIndex index = new OfferIndex(bound.offer());
        List<Guard.Problem> bad = Guard.check(bound.plan(), bound.report(), index, bound.intentModel());
        if (!bad.isEmpty()) {
            return Answer.refused(bad.get(0).code(), "Refused: " + bad.get(0).message() + ".", digest);
        }
        String name = r.name() != null ? r.name() : slugName(brief);
        Composition c = Composer.compose(bound, new Composer.Options(name, null));
        bad = Guard.checkNames(c.used(), index);
        if (!bad.isEmpty()) {
            return Answer.refused(bad.get(0).code(), "Refused: " + bad.get(0).message() + ".", digest);
        }
        findings.addAll(c.findings());
        List<Op> ops = List.of();
        String text = null;
        List<Answer.Conflict> conflicts = new ArrayList<>();
        if (r.take() || r.text().isBlank()) {
            text = SutraYaml.dump(c.doc());
        } else {
            Set<String> intents = new LinkedHashSet<>();
            brief.intents().forEach(i -> intents.add(i.id()));
            Patch p = Patch.of(r.text(), c, r.takeIds(), intents);
            if (p.refusal() != null) {
                return Answer.refused(RmkCodes.CANNOT_PATCH, p.refusal() + ".", digest);
            }
            ops = p.ops();
            p.conflicts().forEach(x -> conflicts.add(new Answer.Conflict(x.panel(), x.message())));
            findings.addAll(p.findings());
        }
        return new Answer(state(bound, conflicts), null, null, bound.plan(), bound.report(), brief.questions(), ops, text, conflicts, findings, brief.digest(), digest);
    }

    /** The answer of a question: the same call with the answers in the request (named for the host's route). */
    public static Answer answer(Request r) {
        return compose(r);
    }

    private static String state(Bound b, List<Answer.Conflict> conflicts) {
        boolean question = b.report().stream().anyMatch(r -> r.open() && (r.state().equals("question") || r.state().equals("unbound")));
        if (question) {
            return "questions";
        }
        return b.open().isEmpty() && conflicts.isEmpty() ? "ready" : "review";
    }

    /** Puts each valid answer into the brief's open place; an answer outside the question's candidates is dropped with a finding. */
    private static Brief apply(Brief brief, List<Request.Choice> answers, Set<String> person, List<Brief.Finding> findings, OfferIndex index) {
        Brief b = brief;
        List<Brief.Question> left = new ArrayList<>(b.questions());
        for (Request.Choice a : answers) {
            Brief.Question q = left.stream().filter(x -> x.id().equals(a.question())).findFirst().orElse(null);
            if (q == null) {
                findings.add(new Brief.Finding(RmkCodes.QUESTION_UNKNOWN, "answer", a.question(), RmkCodes.ALL.get(RmkCodes.QUESTION_UNKNOWN)));
                continue;
            }
            if (a.choose() == null || a.choose().equalsIgnoreCase("none") || q.slot() == null) {
                continue;                                               // left open
            }
            if (q.candidates().stream().noneMatch(c -> c.id().equals(a.choose())) || !index.has(a.choose())) {
                findings.add(new Brief.Finding(RmkCodes.UNREADABLE_ANSWER, "answer", a.question(), RmkCodes.ALL.get(RmkCodes.UNREADABLE_ANSWER)));
                continue;
            }
            b = Fill.into(b, q, a.choose());
            person.add(Binder.key(q.intent().equals("front") ? "brief" : q.intent(), subject(q)));
            left.remove(q);
        }
        return b.withQuestions(left);
    }

    private static String subject(Brief.Question q) {
        String[] s = q.slot().split(":");
        return switch (s[0]) {
            case "model" -> "model:" + s[1];
            case "control" -> "control:" + q.intent();
            default -> q.slot();
        };
    }

    /**
     * Describe over a whole Sutra text: every panel written as the strict line that composes back to it (or the stated absence). A text that does not read gives one
     * stated absence (RMK-813) without a panel.
     */
    public static List<com.ash.drishtiplatform.rachana.brief.compose.Describe.Line> describe(String text, Offer offer) {
        Map<String, Object> doc;
        try {
            Object plain = new com.ash.drishtiplatform.rachana.parse.PositionalYamlReader().read(text).plain();
            if (!(plain instanceof Map<?, ?>)) {
                throw new IllegalArgumentException("not a mapping");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> m = (Map<String, Object>) plain;
            doc = m;
        } catch (RuntimeException e) {
            return List.of(new com.ash.drishtiplatform.rachana.brief.compose.Describe.Line(null, null, null, null, RmkCodes.CANNOT_PATCH,
                    "the text does not read as a Sutra, so no panel can be described", List.of()));
        }
        return com.ash.drishtiplatform.rachana.brief.compose.Describe.document(doc, offer.digest() == null ? offer.sealed() : offer);
    }

    private static String slugName(Brief brief) {
        String t = brief.pages().isEmpty() || brief.pages().get(0).title() == null ? "dashboard" : brief.pages().get(0).title();
        String s = t.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        s = s.length() > 60 ? s.substring(0, 60).replaceAll("-+$", "") : s;
        return s.length() < 2 || !Character.isLetter(s.charAt(0)) ? "dashboard" : s;
    }
}
