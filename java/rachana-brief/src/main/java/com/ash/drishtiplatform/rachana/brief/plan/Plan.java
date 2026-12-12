/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief.plan;

import static com.ash.drishtiplatform.rachana.brief.Fields.*;

import com.ash.drishtiplatform.rachana.brief.Brief;
import com.ash.drishtiplatform.rachana.brief.Canon;
import com.ash.drishtiplatform.rachana.brief.Closed;
import com.ash.drishtiplatform.rachana.brief.Value;
import java.util.List;
import java.util.Map;

/**
 * Binding Plan 1 (architecture 2.4, reused unchanged by C4): one entry per thing to resolve, binding a brief (by digest) to an Offer (by digest).
 * The state rules live in {@link Entry}'s one constructor, so no entry that breaks them can exist.
 */
public record Plan(int plan, String brief, String offer, List<Entry> entries, String digest) implements Value {

    public static final int MAJOR = 1;

    public Plan sealed() {
        return new Plan(plan, brief, offer, entries, Canon.digest(toMap()));
    }

    @Override
    public Map<String, Object> toMap() {
        return map("plan", plan, "brief", brief, "offer", offer, "entries", maps(entries), "digest", digest);
    }

    public static Plan fromMap(Map<String, Object> m) {
        Integer v = integer(m, "plan");
        if (v == null || v != MAJOR) {
            throw new IllegalArgumentException("not a Binding Plan 1");
        }
        return new Plan(v, str(m, "brief"), str(m, "offer"), objects(m, "entries").stream().map(Entry::fromMap).toList(), str(m, "digest"));
    }

    /**
     * One thing resolved. Rules, enforced here: {@code exact} only by {@code file} (the written name equals an offered name); a choice by {@code rule} or
     * {@code agent} is {@code inferred} and not confirmed; the person's choice is {@code by: person}, {@code inferred}, {@code confirmed: true} (nothing sets an
     * inferred entry to exact); question, unbound and left-out have no choice; at most three candidates.
     */
    public record Entry(String intent, String subject, String state, String chosen, String by, boolean confirmed, String confidence,
            List<Brief.Candidate> candidates, String code) implements Value {

        public Entry {
            if (!Closed.has(Closed.STATE, state)) {
                throw new IllegalArgumentException("state is not one of " + Closed.STATE + ": " + state);
            }
            if (by != null && !Closed.has(Closed.BY, by)) {
                throw new IllegalArgumentException("by is not one of " + Closed.BY + ": " + by);
            }
            if (!Closed.has(Closed.CONFIDENCE, confidence)) {
                throw new IllegalArgumentException("confidence is not one of " + Closed.CONFIDENCE + ": " + confidence);
            }
            candidates = List.copyOf(candidates);
            if (candidates.size() > 3) {
                throw new IllegalArgumentException("an entry has at most three candidates");
            }
            switch (state) {
                case "exact" -> {
                    if (!"file".equals(by) || chosen == null || confirmed) {
                        throw new IllegalArgumentException("exact needs a chosen id, by file, not confirmed");
                    }
                }
                case "inferred" -> {
                    if (chosen == null || by == null || "file".equals(by)) {
                        throw new IllegalArgumentException("inferred needs a chosen id and a chooser other than file");
                    }
                    if (confirmed != "person".equals(by)) {
                        throw new IllegalArgumentException("only the person's choice is confirmed, and it always is");
                    }
                }
                default -> {
                    if (chosen != null || confirmed) {
                        throw new IllegalArgumentException(state + " has no choice and cannot be confirmed");
                    }
                }
            }
        }

        @Override
        public Map<String, Object> toMap() {
            return map("intent", intent, "subject", subject, "state", state, "chosen", chosen, "by", by, "confirmed", confirmed, "confidence", confidence,
                    "candidates", maps(candidates), "code", code);
        }

        static Entry fromMap(Map<String, Object> m) {
            return new Entry(str(m, "intent"), str(m, "subject"), str(m, "state"), str(m, "chosen"), str(m, "by"), bool(m, "confirmed"),
                    str(m, "confidence"), objects(m, "candidates").stream().map(c -> new Brief.Candidate(str(c, "id"), str(c, "name"), str(c, "evidence"))).toList(),
                    str(m, "code"));
        }
    }
}
