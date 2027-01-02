/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.app;

import com.ash.drishtiplatform.rachana.SutraProblem;
import com.ash.drishtiplatform.rachana.model.AppKeys;
import com.ash.drishtiplatform.rachana.model.Ordered;
import com.ash.drishtiplatform.rachana.model.SourceLocation;
import com.ash.drishtiplatform.rachana.model.StateEntry;
import com.ash.drishtiplatform.rachana.parse.PNode;
import com.ash.drishtiplatform.rachana.parse.PositionalYamlReader;
import com.ash.drishtiplatform.rachana.parse.ProblemPlaces;
import com.ash.drishtiplatform.rachana.parse.SutraParser;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * An application document (SPEC 2.18.1, language level 1.10): one file {@code <name>.app.yaml} with the header {@code app:}, naming the pages
 * of one working application, the navigation the host draws, the state the pages share, the events they send each other and the action
 * contracts they use. It holds no panel. Read by {@link #read}, which reports every problem of the document alone (its pages are not read:
 * {@link AppCheck} does that); {@link AppViews} gives the {@code AppView} for a reader.
 *
 * @param name the application's name ({@code app:})
 * @param version its version (1 when not written)
 * @param level the level it declares
 * @param title its title template, or null (the name)
 * @param requires the permissions a reader must hold, every one
 * @param pages the pages by id, in written order
 * @param start the page it opens on, or null (the first page written)
 * @param nav the navigation as written (sections and bare entries), or null (every page, in written order)
 * @param state its state by id, in written order
 * @param events its events by name: field to type, in written order
 * @param actions the action contracts its pages may name
 * @param libraries the libraries its pages may name ({@code name@major})
 * @param notices the notice kinds its pages may hear (level 1.13, SPEC 2.21.5), in written order
 * @param links the applications its pages may link to, {@code name@major} (level 1.13, SPEC 2.21.10), in written order
 */
public record AppDocument(String name, int version, String level, String title, List<String> requires, Map<String, Page> pages, String start,
        List<Object> nav, Map<String, State> state, Map<String, Map<String, String>> events, List<String> actions, List<String> libraries,
        List<String> notices, List<String> links) {

    /** An application document of level 1.10 to 1.12: no notice kind, no link. */
    public AppDocument(String name, int version, String level, String title, List<String> requires, Map<String, Page> pages, String start,
            List<Object> nav, Map<String, State> state, Map<String, Map<String, String>> events, List<String> actions, List<String> libraries) {
        this(name, version, level, title, requires, pages, start, nav, state, events, actions, libraries, List.of(), List.of());
    }

    /**
     * One page: its Sutra as {@code name@version}, its title template, fixed arguments, permission and icon, and whether other applications
     * may open it ({@code entry: true}, level 1.13, SPEC 2.21.10).
     */
    public record Page(String id, String sutra, String sutraName, int sutraVersion, String title, Map<String, Object> args, String requires, String icon,
            boolean entry) {

        /** A page of level 1.10 to 1.12: not an entry for other applications. */
        public Page(String id, String sutra, String sutraName, int sutraVersion, String title, Map<String, Object> args, String requires, String icon) {
            this(id, sutra, sutraName, sutraVersion, title, args, requires, icon, false);
        }
    }

    /** The notice kinds an application lists at most (SPEC 2.21.5) and the applications it links to at most (SPEC 2.21.10). */
    public static final int MAX_NOTICES = 16;
    public static final int MAX_LINKS = 8;

    /** One value of the application's state: its type, default (or null) and {@code remember} word ({@code session} unless written). */
    public record State(String id, String type, Object dflt, String remember) {}

    /** The document's keys (SPEC 2.18.1). */
    public static final Set<String> KEYS = Ordered.set("rachana", "app", "version", "title", "doc", "requires", "pages", "start", "nav", "state", "events",
            "actions", "libraries", "notices", "links");

    /** The keys of {@link #KEYS} that level 1.13 brings (SPEC 2.21.5, 2.21.10). */
    public static final Set<String> KEYS_113 = Ordered.set("notices", "links");

    /** The keys of a screen, which an application document never holds ({@code RCH-2140}). */
    public static final List<String> SCREEN_KEYS = List.of("panels", "controls", "data", "strip", "layout", "overlays", "page", "args", "let", "functions",
            "keys", "phone", "refresh", "on");

    /** The keys of a page entry and of a nav entry and section. */
    public static final Set<String> PAGE_KEYS = Ordered.set("sutra", "title", "args", "requires", "icon", "entry");
    public static final Set<String> ENTRY_KEYS = Ordered.set("page", "label", "icon", "args", "when");
    public static final Set<String> SECTION_KEYS = Ordered.set("label", "icon", "entries");
    public static final Set<String> STATE_KEYS = Ordered.set("type", "default", "remember", "doc");

    private static final Pattern PAGE_REF = Pattern.compile("([a-z][a-z0-9-]{1,63})@([1-9][0-9]{0,9})");
    private static final Pattern PAGE_ID = Pattern.compile(com.ash.drishtiplatform.rachana.model.ControlRules.ID_PATTERN);
    private static final Pattern DOTTED = Pattern.compile("[A-Za-z][A-Za-z0-9_-]*(\\.[A-Za-z][A-Za-z0-9_-]*)*");
    private static final Pattern LIBRARY = Pattern.compile("[a-z][a-z0-9-]{0,63}@[1-9][0-9]{0,5}");

    /** A page's trigger for a notice from the server (level 1.13, SPEC 2.21.5): from 1.13 no event is named so. */
    public static final String NOTICE_TRIGGER = "notice";

    /** The default file name of a case's document (CONFORMANCE 5.17). */
    public static final String FILE = "case.app.yaml";

    /** What {@link #read} found: the document (null when it cannot stand at all) and every problem, placed in the text. */
    public record Read(AppDocument doc, List<SutraProblem> problems) {
        /** Whether no problem of severity {@code error} was found; warnings do not count. */
        public boolean ok() {
            return problems.stream().noneMatch(p -> "error".equals(p.severity()));
        }
    }

    /** Whether a file's text is an application document: a mapping with the header key {@code app:} and no {@code sutra:} or {@code fragment:}. */
    public static boolean isApp(String yaml) {
        try {
            PNode root = new PositionalYamlReader().read(yaml);
            return root != null && root.isMap() && root.map().containsKey(AppKeys.KEY) && !root.map().containsKey("fragment") && !root.map().containsKey("sutra");
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Reads and checks an application document alone (SPEC 2.18.1). {@code hostLevel} is the host's language level; {@code el} compiles its
     * templates and expressions, which read only {@code app.state.<id>} ({@code RCH-2101}).
     */
    public static Read read(String yaml, String file, String hostLevel, com.ash.drishtiplatform.rachana.el.ElCompiler el) {
        return read(yaml, file, hostLevel, el, null);
    }

    /**
     * {@link #read(String, String, String, com.ash.drishtiplatform.rachana.el.ElCompiler)} against the host's contracts and notice kinds
     * ({@code contracts}; null: none given, so a notice kind is not checked against what the host publishes, SPEC 2.21.5).
     */
    public static Read read(String yaml, String file, String hostLevel, com.ash.drishtiplatform.rachana.el.ElCompiler el, ActionContracts contracts) {
        Reader r = new Reader(file == null ? FILE : file);
        r.contracts = contracts;
        ProblemPlaces places = ProblemPlaces.of(yaml, r.file);
        PNode root;
        try {
            root = new PositionalYamlReader().read(yaml);
        } catch (RuntimeException e) {
            r.problems.add(new SutraProblem("RCH-2001", "YAML syntax: " + e.getMessage(), new SourceLocation(r.file, 1, 1)));
            return new Read(null, places.place(r.problems));
        }
        AppDocument doc = r.document(root, yaml, hostLevel, el);
        return new Read(doc, places.place(r.problems));
    }

    /** The page id of a Sutra named {@code sutraName} (at {@code version}, when one is given), or null when the application lists none. */
    public String pageOf(String sutraName, int sutraVersion) {
        for (Page p : pages.values()) {
            if (p.sutraName().equals(sutraName) && (sutraVersion <= 0 || p.sutraVersion() == sutraVersion)) {
                return p.id();
            }
        }
        return null;
    }

    /** The application's state as a page's state entries ({@code app.state.<id>}, with {@code remember}). */
    public List<StateEntry> stateEntries() {
        List<StateEntry> out = new ArrayList<>();
        state.values().forEach(s -> out.add(new StateEntry(AppKeys.STATE_PREFIX + s.id(), s.type(), s.dflt(), false, null, false, s.remember())));
        return out;
    }

    /** The page {@code start} names, else the first written. */
    public String startPage() {
        return start != null ? start : pages.isEmpty() ? null : pages.keySet().iterator().next();
    }

    // ---- reading -----------------------------------------------------------------------------------------------------------------------

    private static final class Reader {
        final String file;
        final List<SutraProblem> problems = new ArrayList<>();
        ActionContracts contracts;
        /** Whether the document declares level 1.13 or later (its keys open). */
        boolean at113;

        Reader(String file) {
            this.file = file;
        }

        void problem(String code, String message, PNode at, String path) {
            problems.add(new SutraProblem(code, "error", message, new SourceLocation(file, at == null ? 1 : at.line(), at == null ? 1 : at.column()), path, null));
        }

        AppDocument document(PNode root, String yaml, String hostLevel, com.ash.drishtiplatform.rachana.el.ElCompiler el) {
            if (root == null || !root.isMap()) {
                problem("RCH-2140", "an application document is a mapping with the header app: (SPEC 2.18.1)", root, "");
                return null;
            }
            Map<String, PNode> m = root.map();
            String level = null;
            PNode lang = m.get("rachana");
            if (lang == null) {
                problem("RCH-2009", "missing 'rachana: " + AppKeys.SINCE + "' (the Rachana language level) at the top", root, "");
            } else {
                level = SutraParser.declaredLevelOf(lang, yaml);
                if (level == null || !level.startsWith("1.")) {
                    problem("RCH-2009", "'rachana: " + lang.value() + "' is not a language level this host reads", lang, "/rachana");
                } else if (!AppKeys.at(level)) {
                    problem("RCH-2008", "an application document needs Rachana " + AppKeys.SINCE + "; this one is written for " + level
                            + " (declare rachana: " + AppKeys.SINCE + " or later at its top)", lang, "/rachana");
                } else if (hostLevel != null && com.ash.drishtiplatform.rachana.model.PanelKind.compareLevels(level, hostLevel) > 0) {
                    problem("RCH-2008", "this application is written for Rachana " + level + "; this host runs " + hostLevel + " (raise the host's language level)",
                            lang, "/rachana");
                }
                at113 = level != null && level.startsWith("1.") && com.ash.drishtiplatform.rachana.model.PanelKind.compareLevels(level, com.ash.drishtiplatform.rachana.model.AppKeys113.SINCE) >= 0;
            }
            for (Map.Entry<String, PNode> e : m.entrySet()) {
                String k = e.getKey();
                if ("sutra".equals(k) || "fragment".equals(k)) {
                    problem("RCH-2140", "a file is an application (app:) or a " + ("sutra".equals(k) ? "screen (sutra:)" : "fragment (fragment:)")
                            + ", never both", e.getValue(), "/" + k);
                } else if (SCREEN_KEYS.contains(k)) {
                    problem("RCH-2140", "an application holds no screen: '" + k + "' belongs in a page's Sutra (pages/*.sutra.yaml)", e.getValue(), "/" + k);
                } else if (!KEYS.contains(k)) {
                    problem("RCH-2011", "unknown key '" + k + "' in an application document; it takes " + String.join(", ", at113 ? KEYS : KEYS.stream().filter(x -> !KEYS_113.contains(x)).toList()), e.getValue(), "/" + esc(k));
                } else if (KEYS_113.contains(k) && level != null && !at113) {
                    problem("RCH-2008", "'" + k + "' needs Rachana " + com.ash.drishtiplatform.rachana.model.AppKeys113.SINCE + "; this application is written for "
                            + level + " (declare rachana: " + com.ash.drishtiplatform.rachana.model.AppKeys113.SINCE + " at its top)", e.getValue(), "/" + k);
                }
            }
            String name = null;
            PNode n = m.get(AppKeys.KEY);
            if (n == null || n.text() == null || !AppKeys.NAME.matcher(n.text()).matches()) {
                problem("RCH-2020", "app: is the application's name, lower-case kebab of 2 to 64 characters", n == null ? root : n, n == null ? "" : "/app");
            } else {
                name = n.text();
            }
            int version = 1;
            PNode v = m.get("version");
            if (v != null) {
                if (!(v.value() instanceof Long l) || l < 1 || l > Integer.MAX_VALUE) {
                    problem("RCH-2020", "version must be a positive integer up to " + Integer.MAX_VALUE + ", not '" + v.value() + "'", v, "/version");
                } else {
                    version = l.intValue();
                }
            }
            PNode doc = m.get("doc");
            if (doc != null && !doc.isMap()) {
                problem("RCH-2012", "doc is a mapping ({ summary: ... })", doc, "/doc");
            }
            List<String> requires = names(m.get("requires"), "/requires", AppKeys.MAX_REQUIRES, "requires");
            Map<String, State> state = state(m.get("state"));
            Map<String, String> stateTypes = new LinkedHashMap<>();
            state.values().forEach(s -> stateTypes.put(AppKeys.STATE_PREFIX + s.id(), s.type()));
            com.ash.drishtiplatform.rachana.el.Declarations decls = new com.ash.drishtiplatform.rachana.el.Declarations(Map.of(), Map.of(), stateTypes).asAppPage();
            String title = null;
            PNode t = m.get("title");
            if (t != null) {
                if (t.text() == null) {
                    problem("RCH-2012", "title is a template over the application's state", t, "/title");
                } else {
                    title = t.text();
                    template(el, decls, title, t, "/title");
                }
            }
            Map<String, Page> pages = pages(m.get("pages"), root);
            String start = null;
            PNode s = m.get("start");
            if (s != null) {
                if (s.text() == null || !pages.containsKey(s.text())) {
                    problem("RCH-2140", "start names a page of the application" + (pages.isEmpty() ? "" : " (" + String.join(", ", pages.keySet()) + ")")
                            + ", not '" + s.value() + "'", s, "/start");
                } else {
                    start = s.text();
                }
            }
            List<Object> nav = nav(m.get("nav"), pages, el, decls);
            Map<String, Map<String, String>> events = events(m.get("events"));
            List<String> actions = names(m.get("actions"), "/actions", AppKeys.MAX_ACTIONS, "actions");
            List<String> libraries = new ArrayList<>();
            PNode libs = m.get("libraries");
            if (libs != null) {
                if (!libs.isList()) {
                    problem("RCH-2012", "libraries is a list of name@major", libs, "/libraries");
                } else {
                    for (int i = 0; i < libs.list().size(); i++) {
                        PNode l = libs.list().get(i);
                        if (l.text() == null || !LIBRARY.matcher(l.text()).matches()) {
                            problem("RCH-2020", "a library is written name@major (finance@1)", l, "/libraries/" + i);
                        } else {
                            libraries.add(l.text());
                        }
                    }
                }
            }
            List<String> notices = at113 ? notices(m.get("notices")) : List.of();
            List<String> links = at113 ? links(m.get("links"), name) : List.of();
            if (name == null) {
                return null;
            }
            return new AppDocument(name, version, level, title, requires, Collections.unmodifiableMap(pages), start, nav == null ? null : List.copyOf(nav),
                    Collections.unmodifiableMap(state), Collections.unmodifiableMap(events), actions, libraries, notices, links);
        }

        /** {@code notices:} (SPEC 2.21.5): at most 16 kinds, each one the host publishes (when it gave its contracts), none twice. */
        private List<String> notices(PNode n) {
            List<String> out = new ArrayList<>();
            if (n == null) {
                return out;
            }
            if (!n.isList() || n.list().size() > MAX_NOTICES) {
                problem(com.ash.drishtiplatform.rachana.model.AppKeys113.NOTICE, "notices is a list of at most " + MAX_NOTICES + " notice kinds the host publishes", n, "/notices");
                return out;
            }
            for (int i = 0; i < n.list().size(); i++) {
                PNode x = n.list().get(i);
                String why = null;
                if (x.text() == null || !DOTTED.matcher(x.text()).matches() || !x.text().contains(".")) {
                    why = "a notice kind is a dotted name (loads.failed), not '" + x.value() + "'";
                } else if (out.contains(x.text())) {
                    why = "the notice kind " + x.text() + " is listed twice";
                } else if (contracts != null && !contracts.notices().containsKey(x.text())) {
                    why = "the host publishes no notice kind '" + x.text() + "'" + (contracts.notices().isEmpty() ? " (it publishes none)"
                            : " (it publishes " + String.join(", ", contracts.notices().keySet()) + ")");
                }
                if (why != null) {
                    problem(com.ash.drishtiplatform.rachana.model.AppKeys113.NOTICE, why, x, "/notices/" + i);
                } else {
                    out.add(x.text());
                }
            }
            return out;
        }

        /** {@code links:} (SPEC 2.21.10): at most 8 applications, each {@code name@major}, never itself, none twice. */
        private List<String> links(PNode n, String self) {
            List<String> out = new ArrayList<>();
            if (n == null) {
                return out;
            }
            if (!n.isList() || n.list().size() > MAX_LINKS) {
                problem(com.ash.drishtiplatform.rachana.model.AppKeys113.LINK, "links is a list of at most " + MAX_LINKS + " applications, each name@major", n, "/links");
                return out;
            }
            for (int i = 0; i < n.list().size(); i++) {
                PNode x = n.list().get(i);
                String why = null;
                if (x.text() == null || !LIBRARY.matcher(x.text()).matches()) {
                    why = "a link names an application as name@major (access-review@1), not '" + x.value() + "'";
                } else if (self != null && x.text().substring(0, x.text().indexOf('@')).equals(self)) {
                    why = "an application does not link to itself: its own pages are reached by go: { page }";
                } else if (out.contains(x.text())) {
                    why = "the application " + x.text() + " is linked twice";
                }
                if (why != null) {
                    problem(com.ash.drishtiplatform.rachana.model.AppKeys113.LINK, why, x, "/links/" + i);
                } else {
                    out.add(x.text());
                }
            }
            return out;
        }

        private List<String> names(PNode n, String path, int max, String what) {
            List<String> out = new ArrayList<>();
            if (n == null) {
                return out;
            }
            if (!n.isList()) {
                problem("RCH-2012", what + " is a list of dotted names", n, path);
                return out;
            }
            if (n.list().size() > max) {
                problem("RCH-2012", what + " holds at most " + max + " names; this one holds " + n.list().size(), n, path);
            }
            for (int i = 0; i < n.list().size(); i++) {
                PNode x = n.list().get(i);
                if (x.text() == null || !DOTTED.matcher(x.text()).matches()) {
                    problem("RCH-2020", what + " names a dotted name (limits.read), not '" + x.value() + "'", x, path + "/" + i);
                } else {
                    out.add(x.text());
                }
            }
            return out;
        }

        private Map<String, Page> pages(PNode n, PNode root) {
            Map<String, Page> out = new LinkedHashMap<>();
            if (n == null) {
                problem("RCH-2140", "an application has pages: (1 to " + AppKeys.MAX_PAGES + "), each { sutra: <name>@<version> }", root, "");
                return out;
            }
            if (!n.isMap() || n.map().isEmpty()) {
                problem("RCH-2140", "pages is a mapping of page id to { sutra: <name>@<version> } (1 to " + AppKeys.MAX_PAGES + ")", n, "/pages");
                return out;
            }
            if (n.map().size() > AppKeys.MAX_PAGES) {
                problem("RCH-2140", "an application has at most " + AppKeys.MAX_PAGES + " pages; this one has " + n.map().size(), n, "/pages");
            }
            for (Map.Entry<String, PNode> e : n.map().entrySet()) {
                String id = e.getKey();
                String at = "/pages/" + esc(id);
                PNode p = e.getValue();
                if (!PAGE_ID.matcher(id).matches()) {
                    problem("RCH-2020", "a page id is a name of letters, digits and _, starting with a letter: '" + id + "'", p, at);
                    continue;
                }
                if (!p.isMap()) {
                    problem("RCH-2141", "a page is { sutra: <name>@<version>, title?, args?, requires?, icon? }", p, at);
                    continue;
                }
                boolean bad = false;
                for (Map.Entry<String, PNode> k : p.map().entrySet()) {
                    if (!PAGE_KEYS.contains(k.getKey())) {
                        problem("RCH-2141", "a page takes " + String.join(", ", at113 ? PAGE_KEYS : PAGE_KEYS.stream().filter(x -> !"entry".equals(x)).toList()) + ", not '" + k.getKey() + "'", k.getValue(), at + "/" + esc(k.getKey()));
                        bad = true;
                    }
                }
                PNode s = p.map().get("sutra");
                java.util.regex.Matcher mm = s == null || s.text() == null ? null : PAGE_REF.matcher(s.text());
                if (mm == null || !mm.matches()) {
                    problem("RCH-2141", "a page's sutra is written <name>@<version> (breach-list@1), resolved by the host, never an address", s == null ? p : s,
                            s == null ? at : at + "/sutra");
                    continue;
                }
                String title = null;
                if (p.map().get("title") != null) {
                    title = p.map().get("title").text();
                    if (title == null) {
                        problem("RCH-2141", "a page's title is a template", p.map().get("title"), at + "/title");
                        bad = true;
                    }
                }
                Map<String, Object> args = null;
                PNode a = p.map().get("args");
                if (a != null) {
                    if (!a.isMap()) {
                        problem("RCH-2141", "a page's args are fixed values of the page's own arguments, name to literal", a, at + "/args");
                        bad = true;
                    } else {
                        args = new LinkedHashMap<>();
                        for (Map.Entry<String, PNode> x : a.map().entrySet()) {
                            if (!x.getValue().isScalar()) {
                                problem("RCH-2141", "a page's fixed argument is a literal (text, number, true, false)", x.getValue(), at + "/args/" + esc(x.getKey()));
                                bad = true;
                            } else {
                                args.put(x.getKey(), x.getValue().value());
                            }
                        }
                    }
                }
                String requires = null;
                PNode r = p.map().get("requires");
                if (r != null) {
                    if (r.text() == null || !DOTTED.matcher(r.text()).matches()) {
                        problem("RCH-2141", "a page's requires names one permission (a dotted name)", r, at + "/requires");
                        bad = true;
                    } else {
                        requires = r.text();
                    }
                }
                String icon = p.map().get("icon") == null ? null : p.map().get("icon").text();
                boolean entry = false;
                PNode en = p.map().get("entry");
                if (en != null) {
                    if (!at113) {
                        problem("RCH-2008", "a page's entry needs Rachana " + com.ash.drishtiplatform.rachana.model.AppKeys113.SINCE + " (declare rachana: "
                                + com.ash.drishtiplatform.rachana.model.AppKeys113.SINCE + " at the top)", en, at + "/entry");
                    } else if (!(en.value() instanceof Boolean b)) {
                        problem("RCH-2141", "a page's entry is true (other applications may open it) or false, not '" + en.value() + "'", en, at + "/entry");
                    } else {
                        entry = b;
                    }
                }
                out.put(id, new Page(id, s.text(), mm.group(1), Integer.parseInt(mm.group(2)), title, args, requires, icon, entry));
            }
            return out;
        }

        private List<Object> nav(PNode n, Map<String, Page> pages, com.ash.drishtiplatform.rachana.el.ElCompiler el,
                com.ash.drishtiplatform.rachana.el.Declarations decls) {
            if (n == null) {
                return null;
            }
            if (!n.isList()) {
                problem("RCH-2142", "nav is a list (at most " + AppKeys.MAX_NAV + ") of sections { label, entries } and entries { page }", n, "/nav");
                return null;
            }
            if (n.list().size() > AppKeys.MAX_NAV) {
                problem("RCH-2142", "nav holds at most " + AppKeys.MAX_NAV + " sections or entries; this one holds " + n.list().size(), n, "/nav");
            }
            List<Object> out = new ArrayList<>();
            for (int i = 0; i < n.list().size(); i++) {
                PNode x = n.list().get(i);
                String at = "/nav/" + i;
                if (x.isMap() && x.map().containsKey("entries")) {
                    for (Map.Entry<String, PNode> k : x.map().entrySet()) {
                        if (!SECTION_KEYS.contains(k.getKey())) {
                            problem("RCH-2142", "a nav section takes " + String.join(", ", SECTION_KEYS) + ", not '" + k.getKey() + "'", k.getValue(), at + "/" + esc(k.getKey()));
                        }
                    }
                    PNode label = x.map().get("label");
                    if (label == null || label.text() == null) {
                        problem("RCH-2142", "a nav section has a label (a template)", label == null ? x : label, label == null ? at : at + "/label");
                    } else {
                        template(el, decls, label.text(), label, at + "/label");
                    }
                    PNode entries = x.map().get("entries");
                    if (!entries.isList() || entries.list().isEmpty() || entries.list().size() > AppKeys.MAX_NAV) {
                        problem("RCH-2142", "a nav section's entries are 1 to " + AppKeys.MAX_NAV + " entries { page }", entries, at + "/entries");
                        continue;
                    }
                    for (int j = 0; j < entries.list().size(); j++) {
                        PNode e = entries.list().get(j);
                        if (e.isMap() && e.map().containsKey("entries")) {
                            problem("RCH-2142", "a nav section holds entries, never another section", e, at + "/entries/" + j);
                            continue;
                        }
                        entry(e, at + "/entries/" + j, pages, el, decls);
                    }
                } else {
                    entry(x, at, pages, el, decls);
                }
                out.add(x.plain());
            }
            return out;
        }

        private void entry(PNode e, String at, Map<String, Page> pages, com.ash.drishtiplatform.rachana.el.ElCompiler el,
                com.ash.drishtiplatform.rachana.el.Declarations decls) {
            if (!e.isMap() || e.map().get("page") == null) {
                problem("RCH-2142", "a nav entry is { page, label?, icon?, args?, when? }", e, at);
                return;
            }
            for (Map.Entry<String, PNode> k : e.map().entrySet()) {
                if (!ENTRY_KEYS.contains(k.getKey())) {
                    problem("RCH-2142", "a nav entry takes " + String.join(", ", ENTRY_KEYS) + ", not '" + k.getKey() + "'", k.getValue(), at + "/" + esc(k.getKey()));
                }
            }
            PNode page = e.map().get("page");
            if (page.text() == null || !pages.containsKey(page.text())) {
                problem("RCH-2142", "a nav entry names a page of the application" + (pages.isEmpty() ? "" : " (" + String.join(", ", pages.keySet()) + ")")
                        + ", not '" + page.value() + "'", page, at + "/page");
            }
            if (e.map().get("label") != null) {
                PNode l = e.map().get("label");
                if (l.text() == null) {
                    problem("RCH-2142", "a nav entry's label is a template", l, at + "/label");
                } else {
                    template(el, decls, l.text(), l, at + "/label");
                }
            }
            if (e.map().get("when") != null) {
                PNode w = e.map().get("when");
                if (!w.isScalar()) {
                    problem("RCH-2142", "a nav entry's when is an expression over the application's state", w, at + "/when");
                } else {
                    expression(el, decls, String.valueOf(w.value()), w, at + "/when");
                }
            }
            if (e.map().get("args") != null) {
                PNode a = e.map().get("args");
                if (!a.isMap()) {
                    problem("RCH-2142", "a nav entry's args map the page's arguments to expressions over the application's state", a, at + "/args");
                } else {
                    a.map().forEach((k, v) -> {
                        if (!v.isScalar()) {
                            problem("RCH-2142", "a nav entry's argument is an expression", v, at + "/args/" + esc(k));
                        } else {
                            expression(el, decls, String.valueOf(v.value()), v, at + "/args/" + esc(k));
                        }
                    });
                }
            }
        }

        private Map<String, State> state(PNode n) {
            Map<String, State> out = new LinkedHashMap<>();
            if (n == null) {
                return out;
            }
            if (!n.isMap()) {
                problem("RCH-2012", "state is a mapping of id to { type, default?, remember?, doc? }", n, "/state");
                return out;
            }
            if (n.map().size() > AppKeys.MAX_STATE) {
                problem("RCH-2012", "an application holds at most " + AppKeys.MAX_STATE + " state values; this one holds " + n.map().size(), n, "/state");
            }
            for (Map.Entry<String, PNode> e : n.map().entrySet()) {
                String id = e.getKey();
                String at = "/state/" + esc(id);
                PNode d = e.getValue();
                if (!com.ash.drishtiplatform.rachana.parse.EffectsReader.ID.matcher(id).matches()) {
                    problem("RCH-2020", "state '" + id + "' is a name of letters, digits and _, starting with a letter, at most 32 characters", d, at);
                    continue;
                }
                if (!d.isMap()) {
                    problem("RCH-2012", "state " + id + " is { type, default?, remember? }", d, at);
                    continue;
                }
                boolean bad = false;
                for (Map.Entry<String, PNode> k : d.map().entrySet()) {
                    if (!STATE_KEYS.contains(k.getKey())) {
                        problem("RCH-2011", "unknown key '" + k.getKey() + "' in state " + id + "; it takes " + String.join(", ", STATE_KEYS), k.getValue(), at + "/" + esc(k.getKey()));
                        bad = true;
                    }
                }
                String type = d.map().get("type") == null ? null : d.map().get("type").text();
                if (type == null || !StateEntry.TYPES.contains(type)) {
                    problem("RCH-2023", "state " + id + ": type is one of " + String.join(", ", StateEntry.TYPES), d.map().getOrDefault("type", d),
                            d.map().containsKey("type") ? at + "/type" : at);
                    continue;
                }
                String remember = "session";
                PNode r = d.map().get("remember");
                if (r != null) {
                    if (r.text() == null || !AppKeys.REMEMBER.contains(r.text())) {
                        problem("RCH-2143", "state " + id + ": remember is session (while the sign-in lasts) or user (across sign-ins), not '" + r.value() + "'", r,
                                at + "/remember");
                        bad = true;
                    } else {
                        remember = r.text();
                    }
                }
                Object dflt = null;
                PNode dn = d.map().get("default");
                if (dn != null) {
                    dflt = dn.plain();
                    try {
                        com.ash.drishtiplatform.rachana.el.StateTypes.of(type, dflt);
                    } catch (IllegalArgumentException ex) {
                        problem("RCH-2020", "state " + id + ": the default does not fit the type " + type + ": " + ex.getMessage(), dn, at + "/default");
                        bad = true;
                    }
                }
                if (!bad) {
                    out.put(id, new State(id, type, dflt, remember));
                }
            }
            return out;
        }

        private Map<String, Map<String, String>> events(PNode n) {
            Map<String, Map<String, String>> out = new LinkedHashMap<>();
            if (n == null) {
                return out;
            }
            if (!n.isMap()) {
                problem("RCH-2145", "events is a mapping of event name to its payload (field to type)", n, "/events");
                return out;
            }
            if (n.map().size() > AppKeys.MAX_EVENTS) {
                problem("RCH-2145", "an application declares at most " + AppKeys.MAX_EVENTS + " events; this one declares " + n.map().size(), n, "/events");
            }
            for (Map.Entry<String, PNode> e : n.map().entrySet()) {
                String name = e.getKey();
                String at = "/events/" + esc(name);
                if (!AppKeys.EVENT.matcher(name).matches() || AppKeys.ENTER.equals(name) || at113 && NOTICE_TRIGGER.equals(name)) {
                    problem("RCH-2145", AppKeys.ENTER.equals(name) ? "an event is not named enter: enter is a page's own trigger (the page has opened)"
                            : NOTICE_TRIGGER.equals(name) ? "from level 1.13 an event is not named notice: notice is a page's trigger for a notice from the server"
                            : "an event name is lower-case words joined by - (breach-changed), at most 32 characters, not '" + name + "'", e.getValue(), at);
                    continue;
                }
                PNode p = e.getValue();
                Map<String, String> payload = new LinkedHashMap<>();
                if (p.value() != null && !p.isMap()) {
                    problem("RCH-2145", "an event's payload is a mapping of field to type (" + String.join(", ", AppKeys.PAYLOAD_TYPES) + ")", p, at);
                    continue;
                }
                if (p.map().size() > AppKeys.MAX_PAYLOAD_FIELDS) {
                    problem("RCH-2145", "an event carries at most " + AppKeys.MAX_PAYLOAD_FIELDS + " fields", p, at);
                }
                boolean bad = false;
                for (Map.Entry<String, PNode> f : p.map().entrySet()) {
                    String type = f.getValue().text();
                    if (type == null || !AppKeys.PAYLOAD_TYPES.contains(type)) {
                        problem("RCH-2145", "the field " + f.getKey() + " of the event " + name + " is one of " + String.join(", ", AppKeys.PAYLOAD_TYPES) + ", not '"
                                + f.getValue().value() + "'", f.getValue(), at + "/" + esc(f.getKey()));
                        bad = true;
                    } else {
                        payload.put(f.getKey(), type);
                    }
                }
                if (!bad) {
                    out.put(name, Collections.unmodifiableMap(payload));
                }
            }
            return out;
        }

        private void template(com.ash.drishtiplatform.rachana.el.ElCompiler el, com.ash.drishtiplatform.rachana.el.Declarations decls, String text, PNode at, String path) {
            if (el == null) {
                return;
            }
            try {
                com.ash.drishtiplatform.rachana.el.Declarations.within(decls, () -> el.template(text));
                String bad = readsOutsideApp(com.ash.drishtiplatform.rachana.el.Declarations.within(decls, () -> el.template(text)));
                if (bad != null) {
                    problem("RCH-2101", "an application document's template reads only app.state.<id>: '" + text + "' " + bad, at, path);
                }
            } catch (com.ash.drishtiplatform.rachana.el.ElException e) {
                problem("RCH-2101", "template '" + text + "': " + e.getMessage(), at, path);
            }
        }

        private void expression(com.ash.drishtiplatform.rachana.el.ElCompiler el, com.ash.drishtiplatform.rachana.el.Declarations decls, String text, PNode at, String path) {
            if (el == null) {
                return;
            }
            try {
                com.ash.drishtiplatform.rachana.el.Expr x = com.ash.drishtiplatform.rachana.el.Declarations.within(decls, () -> el.compile(text));
                java.util.Set<String> reads = new java.util.LinkedHashSet<>();
                x.paths(reads::add);
                String bad = outside(reads);
                if (bad != null) {
                    problem("RCH-2101", "an application document's expression reads only app.state.<id>: '" + text + "' " + bad, at, path);
                }
            } catch (com.ash.drishtiplatform.rachana.el.ElException e) {
                problem("RCH-2101", "expression '" + text + "': " + e.getMessage(), at, path);
            }
        }

        private static String readsOutsideApp(com.ash.drishtiplatform.rachana.el.Template t) {
            java.util.Set<String> reads = new java.util.LinkedHashSet<>();
            t.paths(reads::add);
            return outside(reads);
        }

        private static String outside(java.util.Set<String> reads) {
            for (String r : reads) {
                if (!r.startsWith("state." + AppKeys.STATE_PREFIX) && !r.startsWith(AppKeys.STATE_PREFIX) && !r.isEmpty()) {
                    return "reads " + r;
                }
            }
            return null;
        }
    }

    /** A JSON Pointer token. */
    static String esc(String k) {
        return k.replace("~", "~0").replace("/", "~1");
    }
}
