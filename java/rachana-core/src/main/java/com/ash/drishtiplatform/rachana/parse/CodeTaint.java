/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.el.TaintText;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Output taint (SPEC 2.20.4, language level 1.12, contract 6.2 rule 4): whatever a code panel produces may feed the page's logic and the
 * server's checked paths, never leave through an address. Read over a page's text: the tainted names (each code panel's {@code state.out},
 * its {@code on:}'s {@code event.<field>}, and transitively the states a {@code set} writes from them and the {@code let}s that read them),
 * then each sink a tainted value reaches ({@code RCH-2188}, at the sink, in document order). {@code checkApp} runs it again with what other
 * pages taint ({@link Seeds}) and reports what only that reaches. Stateless; one {@link #run} per page.
 */
public final class CodeTaint {

    /** What other pages of the application taint (checkApp): application states, heard events' fields ({@code *} all), page arguments. */
    public record Seeds(Set<String> appStates, Map<String, Set<String>> events, Set<String> args) {
        public static final Seeds NONE = new Seeds(Set.of(), Map.of(), Set.of());
    }

    /** A tainted value at a sink: the pointer of the sink, its node and the words. */
    public record Sink(String path, PNode at, String message) {}

    /** What a page taints for the others: the application states it writes, the events it fires (fields), the arguments of its gos by page. */
    public record Result(List<Sink> sinks, Set<String> appStates, Map<String, Set<String>> fires, Map<String, Set<String>> goArgs) {}


    private final Map<String, PNode> root;
    private final Seeds seeds;
    private final Function<String, Object> hostKinds;
    private final Set<String> pageStates = new LinkedHashSet<>();
    private final Set<String> appStateNames;
    private final Set<String> lets = new LinkedHashSet<>();
    private final Set<String> tainted = new LinkedHashSet<>();
    private final Set<String> appOut = new LinkedHashSet<>();
    private final Map<String, Set<String>> fires = new LinkedHashMap<>();
    private final Map<String, Set<String>> goArgs = new LinkedHashMap<>();
    private final List<Sink> sinks = new ArrayList<>();
    private final Set<String> reported = new LinkedHashSet<>();

    private CodeTaint(PNode root, Seeds seeds, Set<String> appStates, Function<String, Object> hostKinds) {
        this.root = root == null ? Map.of() : root.map();
        this.seeds = seeds == null ? Seeds.NONE : seeds;
        this.appStateNames = appStates == null ? Set.of() : appStates;
        this.hostKinds = hostKinds;
    }

    /** Whether a page's text holds a code panel (anywhere): only then, or with seeds, has it anything tainted. */
    public static boolean holdsCode(PNode root) {
        if (root == null) {
            return false;
        }
        if (root.isMap()) {
            PNode k = root.map().get("kind");
            if (k != null && "code".equals(k.value()) && root.map().containsKey("bundle")) {
                return true;
            }
            for (PNode v : root.map().values()) {
                if (holdsCode(v)) {
                    return true;
                }
            }
        } else if (root.isList()) {
            for (PNode v : root.list()) {
                if (holdsCode(v)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * The taint of a page: {@code appStates} the ids of its application's states, {@code hostKinds} the host kind of a kind name (non-null for
     * a 1.4 host kind, whose every option is a sink).
     */
    public static Result run(PNode root, Seeds seeds, Set<String> appStates, Function<String, Object> hostKinds) {
        CodeTaint t = new CodeTaint(root, seeds, appStates, hostKinds);
        t.go();
        return new Result(List.copyOf(t.sinks), t.appOut, t.fires, t.goArgs);
    }

    private void go() {
        if (root.get("state") != null) {
            pageStates.addAll(root.get("state").map().keySet());
        }
        if (root.get("let") != null) {
            lets.addAll(root.get("let").map().keySet());
        }
        seeds.appStates().forEach(s -> tainted.add("app.state." + s));
        seeds.args().forEach(a -> tainted.add("args." + a));
        seedCodePanels(root.get("panels"));
        int size;
        do {
            size = tainted.size() + appOut.size() + count(fires) + count(goArgs);
            propagate(new PNode(root, 1, 1), null);
            if (root.get("let") != null) {
                root.get("let").map().forEach((name, v) -> {
                    if (v.value() instanceof String src && reads(src, false, null)) {
                        tainted.add("let." + name);
                    }
                });
            }
        } while (size != tainted.size() + appOut.size() + count(fires) + count(goArgs));
        root.forEach((k, v) -> sinks(v, "/" + esc(k), k, null));
    }

    /**
     * The page arguments an application's navigation fills from a tainted application state (checkApp): a nav entry's {@code args} are
     * expressions over the application's state, so an entry that reads one of {@code taintedAppStates} carries the taint into its page's
     * argument as a go does. {@code nav} as written (sections and bare entries, plain values); by page id.
     */
    public static Map<String, Set<String>> navArgs(List<Object> nav, Set<String> taintedAppStates) {
        Map<String, Set<String>> out = new LinkedHashMap<>();
        if (nav == null || taintedAppStates == null || taintedAppStates.isEmpty()) {
            return out;
        }
        for (Object x : nav) {
            if (x instanceof Map<?, ?> s && s.get("entries") instanceof List<?> entries) {
                entries.forEach(e -> navEntry(e, taintedAppStates, out));
            } else {
                navEntry(x, taintedAppStates, out);
            }
        }
        return out;
    }

    private static void navEntry(Object e, Set<String> tainted, Map<String, Set<String>> out) {
        if (!(e instanceof Map<?, ?> m) || !(m.get("page") instanceof String page) || !(m.get("args") instanceof Map<?, ?> args)) {
            return;
        }
        args.forEach((a, v) -> {
            if (v == null) {
                return;
            }
            for (String n : TaintText.names(String.valueOf(v), false)) {
                String[] parts = n.split("\\.");
                if (n.startsWith("app.state.") && parts.length >= 3 && tainted.contains(parts[2])) {
                    out.computeIfAbsent(page, k -> new LinkedHashSet<>()).add(String.valueOf(a));
                    return;
                }
            }
        });
    }

    private static int count(Map<String, Set<String>> m) {
        int n = 0;
        for (Set<String> s : m.values()) {
            n += s.size();
        }
        return n;
    }

    /** Each code panel's {@code state.out}: tainted wherever it is read. */
    private void seedCodePanels(PNode list) {
        if (list == null) {
            return;
        }
        for (PNode p : list.list()) {
            if (!p.isMap()) {
                continue;
            }
            if (code(p)) {
                PNode st = p.map().get("state");
                PNode out = st == null ? null : st.map().get("out");
                if (out != null) {
                    out.list().forEach(x -> {
                        if (x.value() instanceof String id) {
                            String name = stateName(id);
                            tainted.add(name);
                            if (name.startsWith("app.state.")) {
                                appOut.add(id);
                            }
                        }
                    });
                }
            }
            seedCodePanels(p.map().get("panels"));
        }
    }

    private static boolean code(PNode p) {
        PNode k = p.map().get("kind");
        return k != null && "code".equals(k.value());
    }

    /** The tainted name of a state a {@code set} or a declaration names by its bare id: the page's, else the application's. */
    private String stateName(String id) {
        if (id.startsWith("app.state.")) {
            return id;
        }
        if (!pageStates.contains(id) && appStateNames.contains(id)) {
            return "app.state." + id;
        }
        return "state." + id;
    }

    /** The event context of an effect list: {@code *} in a code panel's {@code on:}, the heard event's name in a page's {@code on:}. */
    private record Ctx(boolean code, String heard) {}

    private void propagate(PNode n, Ctx ctx) {
        if (n.isList()) {
            n.list().forEach(x -> propagate(x, ctx));
            return;
        }
        if (!n.isMap()) {
            return;
        }
        Map<String, PNode> m = n.map();
        if (m.get("set") != null && m.get("set").isMap()) {
            PNode to = m.get("set").map().get("to");
            PNode state = m.get("set").map().get("state");
            if (state != null && state.value() instanceof String id && to != null && to.value() != null && reads(String.valueOf(to.value()), false, ctx)) {
                String name = stateName(id);
                tainted.add(name);
                if (name.startsWith("app.state.")) {
                    appOut.add(name.substring("app.state.".length()));
                }
            }
        }
        if (m.get("fire") != null && m.get("fire").value() instanceof String event && m.get("with") != null) {
            m.get("with").map().forEach((f, v) -> {
                if (v.value() instanceof String src && reads(src, false, ctx)) {
                    fires.computeIfAbsent(event, k -> new LinkedHashSet<>()).add(f);
                }
            });
        }
        String target = m.get("go") != null && m.get("go").value() instanceof String g ? g
                : m.get("go") == null && m.get("page") != null && m.get("page").value() instanceof String p ? p : null;
        if (target != null && m.get("args") != null && m.get("args").isMap()) {   // a go, and a page link {page, args} (2.18.3.1): one carrier
            m.get("args").map().forEach((a, v) -> {
                if (v.value() != null && reads(String.valueOf(v.value()), false, ctx)) {
                    goArgs.computeIfAbsent(target, k -> new LinkedHashSet<>()).add(a);
                }
            });
        }
        for (Map.Entry<String, PNode> e : m.entrySet()) {
            Ctx inner = ctx;
            if ("on".equals(e.getKey()) && e.getValue().isMap()) {
                if (n.map() == root) {
                    e.getValue().map().forEach((event, list) -> propagate(list, new Ctx(false, event)));
                    continue;
                }
                inner = code(n) ? new Ctx(true, null) : null;
            }
            propagate(e.getValue(), inner);
        }
    }

    /** Whether {@code src} reads a tainted name (in {@code ctx}, an event's tainted fields too). */
    private boolean reads(String src, boolean template, Ctx ctx) {
        return first(TaintText.names(src, template || src.contains("${")), ctx) != null;
    }

    /** The first tainted name of {@code names}, or null. */
    private String first(List<String> names, Ctx ctx) {
        for (String n : names) {
            String[] parts = n.split("\\.");
            String key;
            if (n.startsWith("app.state.") && parts.length >= 3) {
                key = "app.state." + parts[2];
            } else if ((n.startsWith("state.") || n.startsWith("args.")) && parts.length >= 2) {
                key = parts[0] + "." + parts[1];
            } else if (parts[0].equals("event") && ctx != null) {
                if (ctx.code()) {
                    return n;
                }
                Set<String> f = ctx.heard() == null ? null : seeds.events().get(ctx.heard());
                if (f != null && (f.contains("*") || parts.length >= 2 && f.contains(parts[1]))) {
                    return n;
                }
                continue;
            } else if (lets.contains(parts[0])) {
                key = "let." + parts[0];
            } else {
                continue;
            }
            if (tainted.contains(key)) {
                return n;
            }
        }
        return null;
    }

    // ---- the sinks ------------------------------------------------------------------------------------------------------------------

    private void sinks(PNode n, String path, String key, Map<String, PNode> panel) {
        if (n.isList()) {
            for (int i = 0; i < n.list().size(); i++) {
                sinks(n.list().get(i), path + "/" + i, key, panel);
            }
            return;
        }
        if (n.isMap()) {
            Map<String, PNode> m = n.map();
            boolean isPanel = m.get("kind") != null && m.get("id") != null;
            if (isPanel && code(n)) {
                return;                                                // the code panel's own lists: set, refresh and fire only
            }
            Map<String, PNode> here = isPanel ? m : panel;
            if (isPanel) {
                panelSinks(m, path);
            }
            if (m.get("copy") != null) {
                PNode c = m.get("copy");
                PNode text = c.isMap() ? c.map().get("text") : c;
                String at = c.isMap() ? path + "/copy/text" : path + "/copy";
                if (text != null && text.value() instanceof String src && reads(src, true, null)) {
                    sink(at, text, "the text of copy (it leaves the page through the clipboard)", src);
                }
            }
            if (m.get("export") != null && m.get("export").isMap() && m.get("export").map().get("name") != null) {
                PNode name = m.get("export").map().get("name");
                if (name.value() instanceof String src && reads(src, true, null)) {
                    sink(path + "/export/name", name, "the file name of export", src);
                }
            }
            if ("link".equals(key) || m.get("route") != null) {
                PNode args = m.get("args");
                if (m.get("route") != null && args != null && args.isMap()) {
                    args.map().forEach((a, v) -> {
                        if (v.value() instanceof String src && reads(src, false, null)) {
                            sink(path + "/args/" + esc(a), v, "an argument of a route link (an address)", src);
                        }
                    });
                }
            }
            if ("columns".equals(key) && m.get("bind") != null && Boolean.TRUE.equals(m.get("link") == null ? null : m.get("link").value())
                    && m.get("bind").value() instanceof String src && reads(src, false, null)) {
                sink(path + "/bind", m.get("bind"), "a cell with link: true (a link value)", src);
            }
            m.forEach((k, v) -> sinks(v, path + "/" + esc(k), k, here));
            return;
        }
        if (n.value() instanceof String src && src.contains("link")) {
            List<String> inLink = TaintText.linkNames(src, src.contains("${"));
            if (first(inLink, null) != null) {
                sink(path, n, "link() (a link value: its id, kind or label)", src);
            }
        }
    }

    /** The sinks of a panel's own options: a picture's source, the text of prose and markdown, every option of a host kind. */
    private void panelSinks(Map<String, PNode> m, String path) {
        String kind = m.get("kind").value() instanceof String k ? k : "";
        if (("prose".equals(kind) || "markdown".equals(kind)) && m.get("text") != null && m.get("text").value() instanceof String src && reads(src, true, null)) {
            sink(path + "/text", m.get("text"), "the text of a " + kind + " panel (a painter turns its Markdown into links)", src);
        }
        if ("image".equals(kind) && m.get("src") != null && m.get("src").value() instanceof String src && reads(src, false, null)) {
            sink(path + "/src", m.get("src"), "a picture's source", src);
        }
        if (hostKinds != null && hostKinds.apply(kind) instanceof com.ash.drishtiplatform.rachana.model.HostKind hk) {
            hk.options().keySet().forEach(o -> {
                PNode v = m.get(o);
                if (v != null && v.value() instanceof String src && reads(src, false, null)) {
                    sink(path + "/" + esc(o), v, "an option of the host kind '" + kind + "' (the compiler cannot know which of its options is an address)", src);
                }
            });
        }
    }

    private void sink(String path, PNode at, String what, String src) {
        if (reported.add(path)) {
            sinks.add(new Sink(path, at, "'" + src + "' reads a value the page's generated code produced; it may go to set, fire, refresh, a filter, an action's "
                    + "input, go and shown text, never to " + what + " (SPEC 2.20.4)"));
        }
    }

    private static String esc(String k) {
        return k.replace("~", "~0").replace("/", "~1");
    }
}
