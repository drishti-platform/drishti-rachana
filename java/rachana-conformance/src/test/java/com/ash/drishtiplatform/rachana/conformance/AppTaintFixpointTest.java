/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.conformance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ash.drishtiplatform.rachana.parse.Json;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * checkApp's cross-page output taint (SPEC 2.20.4) runs to a true fixpoint: a tainted page argument handed backwards along a chain of the
 * 40 pages an application may hold reaches the sink on the first page, however many rounds that takes (one page a round, written last
 * to first). Synthetic data only.
 */
class AppTaintFixpointTest {

    static final int PAGES = 40;

    static final String CODE_PANEL = """
              - id: cp
                kind: code
                bundle: "sha256:d6d58c7f48b55d1d34378daf53de9f82064fcd76d46f2c72c22495e3fe230d60"
                why: "Drag points of a curve with the pointer; no element and no Core kind offers it"
                alt: "Curve editor: the points of the curve are in the table below"
                state: { out: [ bump ] }
                emits: { point-moved: { tenor: text, value: number } }
                on:
                  point-moved: [ { set: { state: picked, to: "event.tenor" } } ]
            """;

    @BeforeEach
    void fresh() {
        Cases.init("core,drishti", List.of());   // as the suite runs: the host profile takes match
    }

    static String id(int i) {
        return String.format("p%02d", i);
    }

    /** Page i: page 40 holds the code panel; each page above the first hands its tainted value to the page before it; page 1 has the sink. */
    static String page(int i) {
        StringBuilder s = new StringBuilder("rachana: 1.12\nsutra: " + id(i) + "\nversion: 1\nmatch: { kind: record }\napp: chain\ntitle: { id: \"'" + id(i) + "'\" }\n");
        if (i == PAGES) {
            s.append("state:\n  picked: { type: text }\n  bump: { type: number }\n");
        } else {
            s.append("args:\n  tenor: { type: text }\n");
        }
        s.append("data:\n  lit: { rows: [ { a: 1 } ] }\npanels:\n");
        if (i == PAGES) {
            s.append(CODE_PANEL);
        }
        if (i == 1) {
            s.append("  - { id: t, kind: table, rows: \"$.lit\", columns: [ { label: A, bind: \"@.a\", link: { route: help.page, args: { q: \"args.tenor\" } } } ] }\n");
        } else {
            String from = i == PAGES ? "state.picked" : "args.tenor";
            s.append("  - { id: m, kind: markdown, text: \"Back\", actions: [ { label: Back, do: [ { go: " + id(i - 1) + ", args: { tenor: \"" + from + "\" } } ] } ] }\n");
        }
        return s.toString();
    }

    static String app() {
        StringBuilder s = new StringBuilder("rachana: 1.12\napp: chain\nversion: 1\ntitle: Chain\ndoc: { summary: \"Forty pages in a chain.\" }\nstart: " + id(1) + "\npages:\n");
        for (int i = 1; i <= PAGES; i++) {
            s.append("  ").append(id(i)).append(": { sutra: ").append(id(i)).append("@1, title: P").append(i).append(" }\n");
        }
        return s.toString();
    }

    @Test
    void aTaintHandedAlongFortyPagesReachesTheFirstPagesSink() {
        Map<String, Object> files = new LinkedHashMap<>();
        for (int i = 1; i <= PAGES; i++) {
            files.put(id(i) + ".v1.sutra.yaml", page(i));
        }
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("kind", "app");
        c.put("profile", List.of("core", "code"));
        c.put("check", "whole");
        c.put("given", Map.of("today", "2026-01-15"));
        c.put("files", files);
        c.put("app", app());
        String got = Cases.run(Cases::app, Json.write(c));
        Map<?, ?> out = (Map<?, ?>) Json.read(got);
        List<?> problems = (List<?>) out.get("problems");
        List<?> taint = problems.stream().filter(p -> "RCH-2188".equals(((Map<?, ?>) p).get("code"))).toList();
        assertEquals(1, taint.size(), got);
        Map<?, ?> p = (Map<?, ?>) taint.get(0);
        assertEquals("p01.v1.sutra.yaml", p.get("file"), got);
        assertEquals("/panels/0/columns/0/link/args/q", p.get("path"), got);
        assertTrue(problems.stream().allMatch(x -> "RCH-2188".equals(((Map<?, ?>) x).get("code")) || !"error".equals(((Map<?, ?>) x).get("severity"))), got);
    }
}
