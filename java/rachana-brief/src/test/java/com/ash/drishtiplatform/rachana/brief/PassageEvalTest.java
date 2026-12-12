/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.brief;

import static org.junit.jupiter.api.Assertions.*;

import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.RachanaOptions;
import com.ash.drishtiplatform.rachana.SutraException;
import com.ash.drishtiplatform.rachana.analytic.AnalyticProfile;
import com.ash.drishtiplatform.rachana.analytic.Lowering;
import com.ash.drishtiplatform.rachana.brief.answer.Answer;
import com.ash.drishtiplatform.rachana.brief.answer.PassageService;
import com.ash.drishtiplatform.rachana.brief.answer.Request;
import com.ash.drishtiplatform.rachana.brief.offer.Offer;
import com.ash.drishtiplatform.rachana.parse.Json;
import com.ash.drishtiplatform.rachana.profile.Profile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/**
 * The strict passage evaluation (C4, W8c P5), no model: the tiers of {@code eval/passage} run through the strict pipeline against one Offer and scored by plain
 * assertions. T7 (20 tasks) a strict passage composes, compiles and has the panels it names; T1 (17) one panel from one line; T5 (6) a name two things share is a
 * question with candidates, never a guess; T6 (5) what cannot be answered (no such measure or field, an unknown word, a field of another model, a malformed line)
 * gets no panel and no "ready". The run is byte-stable: every task runs twice with the same bytes, and the report equals {@code eval/passage/results.json}
 * (regenerate with {@code -Drachana.vectors.write=true}; a changed line is a reviewed diff).
 */
class PassageEvalTest {

    static final Offer OFFER = Fixtures.worldEconomics();
    /** A fragment's library is not installed in this check: its two "no library, no block" problems are the only ones let through (the fragment is the Offer's, not this test's). */
    static final List<String> FRAGMENT_LIBRARY = List.of("RCH-2110", "RCH-2048");
    static final Map<String, Integer> SIZE = Map.of("T7", 20, "T1", 17, "T5", 6, "T6", 5);

    static Path dir() {
        return Fixtures.root().resolve("../../eval/passage").normalize();
    }

    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> tasks() throws IOException {
        List<Map<String, Object>> all = new ArrayList<>();
        try (var files = Files.list(dir())) {
            for (Path f : files.filter(p -> p.getFileName().toString().endsWith(".tasks.json")).sorted().toList()) {
                all.addAll((List<Map<String, Object>>) (List<?>) Json.read(Files.readString(f, StandardCharsets.UTF_8)));
            }
        }
        return all;
    }

    /** The Sutra's panels, flattened (prose panels included); throws with the compiler's problems when it does not compile. */
    static int panels(String yaml) {
        try {
            return Lowering.flatten(Rachana.at("1.7", RachanaOptions.DEFAULTS, Profile.core(), AnalyticProfile.profile()).parser().parse(yaml, "t.sutra.yaml", null).panels()).size();
        } catch (SutraException e) {
            List<String> real = e.problems().stream().filter(p -> p.error() && !FRAGMENT_LIBRARY.contains(p.code())).map(p -> p.code() + " " + p.message() + " " + p.path()).toList();
            if (!real.isEmpty()) {
                throw new AssertionError(real + "\n" + yaml);
            }
            return (int) yaml.lines().filter(l -> l.startsWith("      - id: ")).count();       // only the fragment's library is missing: the panels are counted in the text
        }
    }

    /** Why the task fails, or null when it passes. */
    @SuppressWarnings("unchecked")
    static String score(Map<String, Object> task, Answer a) {
        Map<String, Object> expect = (Map<String, Object>) task.get("expect");
        String text = a.text() == null ? "" : a.text();
        List<String> contains = (List<String>) expect.getOrDefault("contains", List.of());
        List<String> absent = (List<String>) expect.getOrDefault("absent", List.of());
        String decline = (String) expect.get("decline");
        if (decline == null) {
            if (!List.of("ready", "review").contains(a.state()) || a.text() == null) {
                return "not composed: " + a.state() + " " + a.message() + " " + a.questions();
            }
            int n = panels(text);
            if (expect.get("panels") != null && n != ((Number) expect.get("panels")).intValue()) {
                return "panels " + n + " expected " + expect.get("panels") + "\n" + text;
            }
        } else if ("question".equals(decline)) {
            if (!"questions".equals(a.state()) || a.questions().isEmpty() && a.report().stream().noneMatch(r -> r.open())) {
                return "a shared or missing name must be a question, got " + a.state() + " " + a.message();
            }
            if (a.questions().stream().anyMatch(q -> q.candidates().isEmpty())) {
                return "a question with no candidate";
            }
            if (a.text() != null && a.text().contains("Population")) {
                return "the shared name was written into the text: a guess";
            }
        } else {
            if ("ready".equals(a.state())) {
                return "cannot be answered but state is ready";
            }
            if (a.findings().isEmpty() && a.questions().isEmpty() && a.message() == null && a.report().stream().noneMatch(r -> r.open())) {
                return "nothing is said about the line that cannot be answered";
            }
        }
        for (String c : contains) {
            if (!text.contains(c)) {
                return "the text lacks " + c + "\n" + text;
            }
        }
        for (String x : absent) {
            if (text.contains(x)) {
                return "the text has " + x + " (a name that is not on offer or is not chosen)\n" + text;
            }
        }
        return null;
    }

    @Test
    void theTiersPassAndTheRunIsByteStable() throws IOException {
        List<Map<String, Object>> tasks = tasks();
        Map<String, Integer> count = new TreeMap<>();
        Map<String, Integer> passed = new TreeMap<>();
        List<Object> rows = new ArrayList<>();
        List<String> failures = new ArrayList<>();
        for (Map<String, Object> t : tasks) {
            String tier = (String) t.get("tier");
            Answer a = PassageService.compose(Request.of((String) t.get("passage"), "", OFFER));
            Answer again = PassageService.compose(Request.of((String) t.get("passage"), "", OFFER));
            assertEquals(Canon.json(a), Canon.json(again), t.get("id") + ": the same request gives the same bytes");
            String why = score(t, a);
            count.merge(tier, 1, Integer::sum);
            if (why == null) {
                passed.merge(tier, 1, Integer::sum);
            } else {
                failures.add(t.get("id") + ": " + why);
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", t.get("id"));
            row.put("state", a.state());
            row.put("pass", why == null);
            row.put("answer", Canon.sha256(Canon.json(a)));
            rows.add(row);
        }
        SIZE.forEach((tier, n) -> assertEquals(n, count.get(tier), "the size of tier " + tier));
        assertEquals(List.of(), failures, "every task of the strict tiers passes");
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("offer", OFFER.digest());
        Map<String, Object> tiers = new LinkedHashMap<>();
        count.forEach((k, v) -> tiers.put(k, Map.of("tasks", v, "passed", passed.getOrDefault(k, 0))));
        report.put("tiers", tiers);
        report.put("tasks", rows);
        String now = Canon.json(report) + "\n";
        assertEquals(Fixtures.golden(dir().resolve("results.json"), now), now, "the report is byte-stable run to run (regenerate with -Drachana.vectors.write=true when a line changes on purpose)");
    }
}
