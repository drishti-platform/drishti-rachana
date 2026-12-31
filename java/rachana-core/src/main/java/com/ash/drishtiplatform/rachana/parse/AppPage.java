/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.SutraProblem;
import com.ash.drishtiplatform.rachana.app.ActionContracts;
import com.ash.drishtiplatform.rachana.app.AppDocument;
import com.ash.drishtiplatform.rachana.model.SourceLocation;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What a Sutra of language level 1.10 is read against (SPEC 2.18.2): the application it is a page of (or none), the action contracts the
 * host gave the compile, and the names the page itself holds (its panels and their kinds, its {@code data:} entries), so that an effect is
 * checked where it is written. While it is read it gathers the sites {@code checkApp} holds against the other pages: every {@code go} and
 * page link, every event fired and every event heard ({@link Sites}, kept under {@link #KEY}).
 */
public final class AppPage {

    /** The compile result's key of the sites ({@link Sites}). */
    public static final String KEY = "$appSites";

    /**
     * One {@code go} or page link: the page it names, the argument names it gives (name to the pointer of its value), the pointer of the
     * page's name and where it is written.
     */
    public record Go(String page, Map<String, String> args, String at, SourceLocation location, String app) {

        /** A go or page link to a page of this page's application. */
        public Go(String page, Map<String, String> args, String at, SourceLocation location) {
            this(page, args, at, location, null);
        }
    }

    /** What {@code checkApp} reads of a page: its gos and page links, the events it fires, the events it hears (name to the pointer of the trigger). */
    public record Sites(List<Go> gos, Set<String> fires, Map<String, String> hears) {}

    private static final ThreadLocal<AppPage> CURRENT = new ThreadLocal<>();

    final AppDocument app;
    /** The name the Sutra's {@code app:} gives, or null (its application may still be unresolved: {@link #app} null). */
    final String declared;
    final ActionContracts contracts;
    final String file;
    final java.util.List<SutraProblem> problems;
    private final java.util.IdentityHashMap<PNode, String> pointers = new java.util.IdentityHashMap<>();
    final Map<String, String> panels = new LinkedHashMap<>();
    final Set<String> sendable = new LinkedHashSet<>();
    final Set<String> data = new LinkedHashSet<>();
    final List<Go> gos = new ArrayList<>();
    final Set<String> fires = new LinkedHashSet<>();
    final Map<String, String> hears = new LinkedHashMap<>();
    /** The panel whose effect lists are being read (a {@code submit} may not name it from its own lists), or null. */
    String panel;
    /** Whether the list being read is a page's {@code on:} (SPEC 2.18.4: only what no gesture needs). */
    boolean pageOn;
    /** Whether the list being read is a typed fragment's (a {@code submit} there is refused). */
    boolean fragment;
    /** Whether the lists being read are a flow panel's ({@code flow.status} and {@code flow.step} are the server's there). */
    boolean inFlow;
    /** The host's own panel kinds (2.11.14): they have no data to export. */
    final Set<String> hostKinds = new LinkedHashSet<>();
    /** The page's own text as written (before any fragment is expanded), or null. */
    PNode source;
    /** Whether the page declares level 1.13 or later (SPEC 2.21): its constructs and rules hold. */
    boolean at113;
    /** The password fields of the form or flow panel whose lists are being read (level 1.13, SPEC 2.21.3), by id; empty elsewhere. */
    Set<String> passwords = Set.of();
    /** The file fields of the panel whose on: is read (level 1.13, SPEC 2.21.4): id to its upload contract. */
    Map<String, String> files = Map.of();
    /** The page's job entries (level 1.13, SPEC 2.21.2), by name. */
    final Map<String, Jobs113.Job> jobs = new LinkedHashMap<>();
    /** The job entries written but refused (reported once): a panel reading one is left out without a second problem. */
    final Set<String> refusedJobs = new LinkedHashSet<>();
    /** The trigger of the list being read ({@code submit}, {@code row-click}, ...), or null. */
    String trigger;

    AppPage(AppDocument app, String declared, ActionContracts contracts, String file, java.util.List<SutraProblem> problems) {
        this.app = app;
        this.declared = declared;
        this.contracts = contracts;
        this.file = file;
        this.problems = problems;
    }

    /** The page being read on this thread (a Sutra of language level 1.10 or later), or null. */
    static AppPage current() {
        return CURRENT.get();
    }

    /** Runs {@code work} with this page as the one being read; the one before it is put back after. */
    <T> T during(java.util.function.Supplier<T> work) {
        AppPage outer = CURRENT.get();
        CURRENT.set(this);
        try {
            return work.get();
        } finally {
            if (outer == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(outer);
            }
        }
    }

    /** Whether the Sutra declares {@code app:} (resolved or not): its application constructs are open. */
    boolean member() {
        return declared != null;
    }

    /** The JSON Pointer of a node of the page's own text, or null (a node of a fragment, or made while reading). */
    String pointer(PNode n) {
        return n == null ? null : pointers.get(n);
    }

    /** Reports a problem at a node, with its pointer when the node is the page's own. */
    void problem(String code, String message, PNode at) {
        problems.add(new SutraProblem(code, "error", message, new SourceLocation(file, at == null ? 1 : at.line(), at == null ? 1 : at.column()), pointer(at), null));
    }

    /** Reports a problem at a pointer the text holds ({@code /on}), placed at the node {@code at}. */
    void problemAt(String code, String message, PNode at, String path) {
        problems.add(new SutraProblem(code, "error", message, new SourceLocation(file, at == null ? 1 : at.line(), at == null ? 1 : at.column()), path, null));
    }

    /** An application state named in a text: {@code app.state.<id>}. */
    private static final java.util.regex.Pattern MENTION = java.util.regex.Pattern.compile("app\\.state\\.([A-Za-z_][A-Za-z0-9_-]*)");

    /** The application states the page names anywhere (SPEC 2.18.2: the ones it reads or writes are listed in its state). */
    final java.util.Set<String> mentioned = new java.util.LinkedHashSet<>();

    private void index(PNode n, String path) {
        if (n == null) {
            return;
        }
        pointers.putIfAbsent(n, path);
        if (n.isScalar() && n.value() instanceof String t && t.contains(com.ash.drishtiplatform.rachana.model.AppKeys.STATE_PREFIX)) {
            java.util.regex.Matcher m = MENTION.matcher(t);
            while (m.find()) {
                mentioned.add(m.group(1));
            }
        }
        if (n.isMap()) {
            n.map().forEach((k, v) -> index(v, path + "/" + k.replace("~", "~0").replace("/", "~1")));
        } else if (n.isList()) {
            for (int i = 0; i < n.list().size(); i++) {
                index(n.list().get(i), path + "/" + i);
            }
        }
    }

    /** The sites gathered. */
    public Sites sites() {
        return new Sites(List.copyOf(gos), java.util.Collections.unmodifiableSet(new java.util.LinkedHashSet<>(fires)),
                java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(hears)));
    }

    /** The application, or null for a Sutra that declares no {@code app:}. */
    public AppDocument app() {
        return app;
    }

    /** The names of the page's panels (and its overlays' and steps'), with their kinds, read from the text before the panels are built. */
    void scan(PNode root) {
        if (root == null || !root.isMap()) {
            return;
        }
        index(root, "");
        Map<String, PNode> m = root.map();
        scanPanels(m.get("panels"), true);
        PNode overlays = m.get("overlays");
        if (overlays != null && overlays.isMap()) {
            overlays.map().values().forEach(o -> {
                if (o.isMap()) {
                    scanPanels(o.map().get("panels"), true);
                }
            });
        }
        PNode d = m.get(com.ash.drishtiplatform.rachana.model.DataEntry.KEY);
        if (d != null && d.isMap()) {
            data.addAll(d.map().keySet());
        }
    }

    private void scanPanels(PNode list, boolean screen) {
        if (list == null || !list.isList()) {
            return;
        }
        for (PNode p : list.list()) {
            if (!p.isMap()) {
                continue;
            }
            String id = p.map().get("id") == null ? null : p.map().get("id").text();
            String kind = p.map().get("kind") == null ? null : p.map().get("kind").text();
            if (id != null) {
                panels.putIfAbsent(id, kind == null ? "" : kind);
                if (screen && ("form".equals(kind) || "flow".equals(kind))) {
                    sendable.add(id);
                }
            }
            scanPanels(p.map().get("panels"), false);
            PNode flow = p.map().get("flow");
            if (flow != null && flow.isMap() && flow.map().get("steps") != null && flow.map().get("steps").isList()) {
                flow.map().get("steps").list().forEach(s -> {
                    if (s.isMap()) {
                        scanPanels(s.map().get("panels"), false);
                    }
                });
            }
        }
    }
}
