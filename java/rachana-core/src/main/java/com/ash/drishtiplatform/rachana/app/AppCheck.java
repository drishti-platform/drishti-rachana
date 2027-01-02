/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.app;

import com.ash.drishtiplatform.rachana.SutraException;
import com.ash.drishtiplatform.rachana.SutraProblem;
import com.ash.drishtiplatform.rachana.model.AppKeys;
import com.ash.drishtiplatform.rachana.model.SourceLocation;
import com.ash.drishtiplatform.rachana.model.Sutra;
import com.ash.drishtiplatform.rachana.parse.AppPage;
import com.ash.drishtiplatform.rachana.parse.PNode;
import com.ash.drishtiplatform.rachana.parse.PositionalYamlReader;
import com.ash.drishtiplatform.rachana.parse.ProblemPlaces;
import com.ash.drishtiplatform.rachana.parse.SutraParser;
import com.ash.drishtiplatform.rachana.profile.Grammar;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;

/**
 * {@code checkApp} (SPEC 2.18.1, language level 1.10): an application document and every page it names, each page compiled as a page of
 * this application (whatever application its {@code app:} names: membership is then checked here, once, {@code RCH-2141}). Beyond each
 * file's own problems it holds the whole: every page resolves and belongs, each page's fixed arguments are the page's own, every {@code go}
 * and page link reaches its page with the arguments it declares and every one it requires, and an event heard and never fired is the warning
 * {@code RCH-2156}. The answer is the document's problems, then each page's, in the order of {@code pages:}; each names its file.
 */
public final class AppCheck {

    private AppCheck() {}

    /** Compiles one page's text with a grammar (a SutraException carries its problems). */
    @FunctionalInterface
    public interface Compile {
        /** Parses one Sutra of the application with this grammar; {@code file} names it in problems. Throws {@code SutraException} when it does not parse. */
        Sutra compile(Grammar grammar, String text, String file);
    }

    /** One page as the whole check reads it: its file, its declared arguments and what its compile gathered. */
    private record Read(String id, String file, String text, Map<String, Map<String, Object>> args, AppPage.Sites sites, List<SutraProblem> problems, PNode root) {}

    /**
     * The problems of {@code appText} ({@code file}) and its pages; {@code pages} maps a file name ({@code <name>.v<N>.sutra.yaml}) to its
     * text, {@code compile} compiles one, {@code expressions} checks a compiled page's expressions.
     */
    public static List<SutraProblem> check(String appText, String file, Grammar grammar, Map<String, String> pages, com.ash.drishtiplatform.rachana.el.ElCompiler el,
            Compile compile, BiFunction<Grammar, Sutra, List<SutraProblem>> expressions) {
        AppDocument.Read read = AppDocument.read(appText, file, grammar.level(), el, grammar.actions());
        List<SutraProblem> out = new ArrayList<>(read.problems());
        AppDocument doc = read.doc();
        if (doc == null || !read.ok()) {
            return out;
        }
        ProblemPlaces appPlaces = ProblemPlaces.of(appText, file);
        Grammar g = grammar.withApps(name -> doc);
        List<Read> reads = new ArrayList<>();
        for (AppDocument.Page p : doc.pages().values()) {
            String pageFile = p.sutraName() + ".v" + p.sutraVersion() + ".sutra.yaml";
            String text = pages.get(pageFile);
            String at = "/pages/" + AppDocument.esc(p.id());
            if (text == null) {
                out.add(appPlaces.place(problem("RCH-2141", "page '" + p.id() + "': the Sutra " + p.sutra() + " does not resolve (this host has no " + pageFile + ")",
                        file, at + "/sutra")));
                continue;
            }
            PNode root;
            try {
                root = new PositionalYamlReader().read(text);
            } catch (RuntimeException e) {
                root = null;
            }
            Map<String, PNode> top = root != null && root.isMap() ? root.map() : Map.of();
            String declared = top.get(AppKeys.KEY) == null ? null : top.get(AppKeys.KEY).text();
            if (declared != null && !declared.equals(doc.name())) {
                out.add(appPlaces.place(problem("RCH-2141", "page '" + p.id() + "': the Sutra " + p.sutra() + " is a page of the application '" + declared
                        + "', not of '" + doc.name() + "' (membership is written twice: its app: names this application)", file, at + "/sutra")));
            } else if (declared == null && root != null) {
                out.add(appPlaces.place(problem("RCH-2141", "page '" + p.id() + "': the Sutra " + p.sutra() + " declares no app: (a page names its application: app: "
                        + doc.name() + ")", file, at + "/sutra")));
            } else if (top.get("rachana") != null && doc.level() != null && !doc.level().equals(SutraParser.declaredLevelOf(top.get("rachana"), text))) {
                out.add(appPlaces.place(problem("RCH-2141", "page '" + p.id() + "': the Sutra " + p.sutra() + " is written for Rachana "
                        + SutraParser.declaredLevelOf(top.get("rachana"), text) + "; the application is " + doc.level(), file, at + "/sutra")));
            }
            Map<String, Map<String, Object>> args = new LinkedHashMap<>();
            if (top.get("args") != null && top.get("args").isMap()) {
                top.get("args").map().forEach((k, v) -> args.put(k, v.isMap() && v.plain() instanceof Map<?, ?> m ? cast(m) : Map.of()));
            }
            if (p.args() != null) {
                for (Map.Entry<String, Object> e : p.args().entrySet()) {
                    Map<String, Object> decl = args.get(e.getKey());
                    String why = decl == null ? "is not an argument the page declares" + (args.isEmpty() ? " (it declares none)" : " (it declares " + String.join(", ", args.keySet()) + ")")
                            : fits(String.valueOf(decl.get("type")), e.getValue());
                    if (why != null) {
                        out.add(appPlaces.place(problem("RCH-2141", "page '" + p.id() + "': the fixed argument " + e.getKey() + " " + why, file, at + "/args/" + AppDocument.esc(e.getKey()))));
                    }
                }
            }
            List<SutraProblem> own = new ArrayList<>();
            AppPage.Sites sites = null;
            try {
                Sutra s = compile.compile(g, text, pageFile);
                own.addAll(expressions.apply(g, s));
                own.addAll(s.advisories());
                if (s.extension(AppPage.KEY) instanceof AppPage.Sites x) {
                    sites = x;
                }
            } catch (SutraException e) {
                own.addAll(e.problems());
            }
            reads.add(new Read(p.id(), pageFile, text, args, sites, own, root));
        }
        Set<String> fired = new LinkedHashSet<>();
        reads.forEach(r -> {
            if (r.sites() != null) {
                fired.addAll(r.sites().fires());
            }
        });
        Map<String, Read> byId = new LinkedHashMap<>();
        reads.forEach(r -> byId.put(r.id(), r));
        Map<String, List<SutraProblem>> taint = taint(reads, doc, grammar);   // level 1.12 (SPEC 2.20.4): a sink reached through another page
        for (Read r : reads) {
            List<SutraProblem> found = new ArrayList<>(r.problems());
            ProblemPlaces places = ProblemPlaces.of(r.text(), r.file());
            if (r.sites() != null) {
                for (AppPage.Go go : r.sites().gos()) {
                    if (go.app() != null) {                                       // level 1.13 (SPEC 2.21.10): a page of another application
                        found.addAll(Links113Check.check(go, grammar.apps(), pages, places, r.file()));
                        continue;
                    }
                    Read target = byId.get(go.page());
                    if (target == null) {
                        continue;                                             // a page that does not resolve: said at the document
                    }
                    for (Map.Entry<String, String> a : go.args().entrySet()) {
                        if (!target.args().containsKey(a.getKey())) {
                            found.add(places.place(problem("RCH-2144", "the page '" + go.page() + "' declares " + (target.args().isEmpty() ? "no argument"
                                    : "the arguments " + String.join(", ", target.args().keySet())) + ", not '" + a.getKey() + "'", r.file(), a.getValue())));
                        }
                    }
                    Map<String, Object> fixed = doc.pages().get(go.page()).args() == null ? Map.of() : doc.pages().get(go.page()).args();
                    List<String> missing = new ArrayList<>();
                    target.args().forEach((k, d) -> {
                        if (Boolean.TRUE.equals(d.get("required")) && d.get("default") == null && !go.args().containsKey(k) && !fixed.containsKey(k)) {
                            missing.add(k);
                        }
                    });
                    if (!missing.isEmpty()) {
                        found.add(places.place(problem("RCH-2144", "the page '" + go.page() + "' requires the argument" + (missing.size() > 1 ? "s " : " ")
                                + String.join(", ", missing) + ": give " + (missing.size() > 1 ? "them" : "it") + " in args", r.file(), go.at())));
                    }
                }
                r.sites().hears().forEach((event, pointer) -> {
                    if (!AppKeys.ENTER.equals(event) && !fired.contains(event)) {
                        found.add(places.place(problem("RCH-2156", "the event '" + event + "' is heard by this page and fired by no page of the application", r.file(), pointer))
                                .warning());
                    }
                });
            }
            taint.getOrDefault(r.id(), List.of()).forEach(t -> found.add(places.place(t)));
            out.addAll(found);
        }
        return out;
    }

    /**
     * Output taint across the pages (SPEC 2.20.4, language level 1.12): what other pages taint (application states written from a tainted
     * value, a fire payload's tainted fields, a go's tainted arguments) carried into every page until nothing more is tainted; each sink
     * reached only that way is {@code RCH-2188} once, in the file of the sink (a page's own sinks are its compile's). By page id; empty
     * when no page holds a code panel.
     */
    private static Map<String, List<SutraProblem>> taint(List<Read> reads, AppDocument doc, Grammar grammar) {
        Map<String, List<SutraProblem>> out = new LinkedHashMap<>();
        if (reads.stream().noneMatch(r -> com.ash.drishtiplatform.rachana.parse.CodeTaint.holdsCode(r.root()))) {
            return out;
        }
        Set<String> appStates = doc.state() == null ? Set.of() : doc.state().keySet();
        Set<String> app = new LinkedHashSet<>();
        Map<String, Set<String>> events = new LinkedHashMap<>();
        Map<String, Set<String>> args = new LinkedHashMap<>();
        Map<String, com.ash.drishtiplatform.rachana.parse.CodeTaint.Result> results = new LinkedHashMap<>();
        // A true fixpoint: every round that does not end it adds at least one fact (an application state, an event field, a page argument),
        // and the facts are names written in the documents, so it ends within (pages x facts) rounds; the bound only guards that argument.
        long bound = (long) Math.max(1, reads.size()) * (facts(reads, doc) + 1) + 1;
        int size = -1;
        for (long round = 0; size != app.size() + count(events) + count(args); round++) {
            if (round > bound) {
                throw new IllegalStateException("checkApp: the cross-page taint did not settle within " + bound + " rounds");
            }
            size = app.size() + count(events) + count(args);
            com.ash.drishtiplatform.rachana.parse.CodeTaint.navArgs(doc.nav(), app)
                    .forEach((pg, a) -> args.computeIfAbsent(pg, k -> new LinkedHashSet<>()).addAll(a));
            for (Read r : reads) {
                if (r.root() == null) {
                    continue;
                }
                var seeds = new com.ash.drishtiplatform.rachana.parse.CodeTaint.Seeds(com.ash.drishtiplatform.rachana.model.Ordered.copySet(app), copy(events), com.ash.drishtiplatform.rachana.model.Ordered.copySet(args.getOrDefault(r.id(), Set.of())));
                var res = com.ash.drishtiplatform.rachana.parse.CodeTaint.run(r.root(), seeds, appStates, grammar::hostKind);
                results.put(r.id(), res);
                app.addAll(res.appStates());
                res.fires().forEach((e, f) -> events.computeIfAbsent(e, k -> new LinkedHashSet<>()).addAll(f));
                res.goArgs().forEach((pg, a) -> args.computeIfAbsent(pg, k -> new LinkedHashSet<>()).addAll(a));
            }
        }
        for (Read r : reads) {
            var res = results.get(r.id());
            if (res == null || res.sinks().isEmpty()) {
                continue;
            }
            Set<String> own = new LinkedHashSet<>();
            if (com.ash.drishtiplatform.rachana.parse.CodeTaint.holdsCode(r.root())) {
                com.ash.drishtiplatform.rachana.parse.CodeTaint.run(r.root(), com.ash.drishtiplatform.rachana.parse.CodeTaint.Seeds.NONE, appStates, grammar::hostKind)
                        .sinks().forEach(x -> own.add(x.path()));
            }
            List<SutraProblem> list = new ArrayList<>();
            for (var sink : res.sinks()) {
                if (!own.contains(sink.path())) {
                    list.add(new SutraProblem("RCH-2188", "error", sink.message() + " (through another page of the application)",
                            new SourceLocation(r.file(), sink.at().line(), sink.at().column()), sink.path(), null));
                }
            }
            out.put(r.id(), list);
        }
        return out;
    }

    /** An upper bound on the facts the cross-page taint can name: every key and scalar of the pages' texts and of the navigation. */
    private static long facts(List<Read> reads, AppDocument doc) {
        long n = 0;
        for (Read r : reads) {
            n += nodes(r.root());
        }
        return n + plainNodes(doc.nav());
    }

    private static long nodes(com.ash.drishtiplatform.rachana.parse.PNode n) {
        if (n == null) {
            return 0;
        }
        long c = 1;
        if (n.isMap()) {
            for (var v : n.map().values()) {
                c += 1 + nodes(v);
            }
        } else if (n.isList()) {
            for (var v : n.list()) {
                c += nodes(v);
            }
        }
        return c;
    }

    private static long plainNodes(Object o) {
        long c = 1;
        if (o instanceof Map<?, ?> m) {
            for (Object v : m.values()) {
                c += 1 + plainNodes(v);
            }
        } else if (o instanceof List<?> l) {
            for (Object v : l) {
                c += plainNodes(v);
            }
        }
        return c;
    }

    private static int count(Map<String, Set<String>> m) {
        int n = 0;
        for (Set<String> x : m.values()) {
            n += x.size();
        }
        return n;
    }

    private static Map<String, Set<String>> copy(Map<String, Set<String>> m) {
        Map<String, Set<String>> out = new LinkedHashMap<>();
        m.forEach((k, v) -> out.put(k, com.ash.drishtiplatform.rachana.model.Ordered.copySet(v)));
        return out;
    }

    private static SutraProblem problem(String code, String message, String file, String path) {
        return new SutraProblem(code, "error", message, new SourceLocation(file, 1, 1), path, null);
    }

    /** Why a fixed value does not fit an argument's type (null when it fits). */
    private static String fits(String type, Object v) {
        return switch (type) {
            case "number", "integer" -> v instanceof Number ? null : "is a " + type + ", not '" + v + "'";
            case "boolean" -> v instanceof Boolean ? null : "is true or false, not '" + v + "'";
            default -> null;
        };
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> cast(Map<?, ?> m) {
        return (Map<String, Object>) m;
    }
}
