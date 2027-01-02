/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.SutraProblem;
import com.ash.drishtiplatform.rachana.model.Area;
import com.ash.drishtiplatform.rachana.model.ChartFmt;
import com.ash.drishtiplatform.rachana.model.ChartKeys;
import com.ash.drishtiplatform.rachana.model.GridKeys;
import com.ash.drishtiplatform.rachana.model.GridWords;
import com.ash.drishtiplatform.rachana.model.ChartLast;
import com.ash.drishtiplatform.rachana.model.ChartLooks;
import com.ash.drishtiplatform.rachana.model.GridPivots;
import com.ash.drishtiplatform.rachana.model.Column;
import com.ash.drishtiplatform.rachana.model.Keys17;
import com.ash.drishtiplatform.rachana.model.MatrixKeys;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.PanelKind;
import com.ash.drishtiplatform.rachana.model.PanelOptions;
import com.ash.drishtiplatform.rachana.model.PivotSpec;
import com.ash.drishtiplatform.rachana.model.ScreenPhone;
import com.ash.drishtiplatform.rachana.model.SourceLocation;
import com.ash.drishtiplatform.rachana.model.StripItem;
import com.ash.drishtiplatform.rachana.model.Sutra;
import com.ash.drishtiplatform.rachana.model.Title;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.ash.drishtiplatform.rachana.model.Ordered;
import java.util.LinkedHashSet;

/**
 * Turns a {@link PNode} tree into a {@link Sutra}, collecting every problem with its line and column.
 * One builder per file; not thread-safe.
 *
 * <p>Codes: 2001 YAML syntax, 2010 missing key, 2011 unknown key, 2012 wrong type, 2020 bad name or
 * version, 2021 unknown panel kind, 2022 missing kind option, 2023 option not valid for kind, 2024
 * duplicate panel id, 2025 duplicate or invalid function key, 2026 strip too long, 2027 bad area, 2029 an option
 * value the kind does not allow ({@link PanelOptions}), 2030 a bad layout size ({@code span} or {@code height}).
 */
final class SutraBuilder {

    private static final Pattern NAME = Pattern.compile("[a-z][a-z0-9-]{1,63}");
    private static final Pattern FKEY = Pattern.compile("F([1-9]|1[0-2])");
    private static final int LANGUAGE = SutraParser.LANGUAGE;
    private static final Set<String> PANEL = Ordered.set("id", "kind", "title", "key", "code", "area", "infer", "columns", "body", "panels", "description", "doc", "load", "select", "icon", "landmark", com.ash.drishtiplatform.rachana.model.Interact.KEY,
            Panel.SPAN, Panel.HEIGHT, Panel.REQUIRES, com.ash.drishtiplatform.rachana.model.Refresh.KEY, Panel.ORDER, Panel.SECTION, Panel.COLLAPSIBLE, com.ash.drishtiplatform.rachana.model.Form.KEY,
            ScreenPhone.KEY);
    private static final Set<String> STRIP = Ordered.set("label", "bind", "fmt", "tone", "emphasis");
    private static final Set<String> COLUMN = Ordered.set("label", "bind", "fmt", "tone", "total", "link", "sub");

    private final String file;
    /** Where the text it builds from places a problem (SPEC 6.1); null when it was not read from a text. */
    ProblemPlaces places;
    private final com.ash.drishtiplatform.rachana.profile.Grammar grammar;
    private final List<SutraProblem> problems = new ArrayList<>();
    /** The format names the host knows (SPEC 2.11.18 item 6); null: not checked. */
    FormatNames.Known formats;
    private final List<SutraProblem> formatAdvisories = new ArrayList<>();
    private final List<SutraProblem> spellingAdvisories = new ArrayList<>();   // level 1.9: the earlier spellings (RCH-2049)
    private final List<SutraProblem> flagAdvisories = new ArrayList<>();       // a column flag that is neither true nor false (RCH-2051)
    /** The level its {@code rachana:} key declares ({@link SutraParser#declaredLevel}), or null for none or another form. */
    String declared;
    private FragmentResolver fragments;
    private SutraBlocks.Calls calls = new SutraBlocks.Calls(null);

    SutraBuilder(String file, com.ash.drishtiplatform.rachana.profile.Grammar grammar) {
        this.file = file;
        this.grammar = grammar;
    }

    List<SutraProblem> problems() {
        return problems;
    }

    /** Whether the Sutra is read with the {@code analytic} profile (language level 1.6, SPEC 2.14): the host brings it and the Sutra declares 1.6. */
    private boolean analyticOn() {
        return grammar.hasProfile(com.ash.drishtiplatform.rachana.analytic.Analytic.NAME)
                && SutraBlocks.atLeast(grammar.level(), com.ash.drishtiplatform.rachana.analytic.Analytic.SINCE);
    }

    /** The words of a refusal of an analytic name: {@code RCH-2008} below 1.6 in a host that has the profile, {@code RCH-2060} (naming it) at 1.6 in one that has not; null otherwise. */
    private String analyticRefusal(String what) {
        boolean has = grammar.hasProfile(com.ash.drishtiplatform.rachana.analytic.Analytic.NAME);
        boolean level = SutraBlocks.atLeast(grammar.level(), com.ash.drishtiplatform.rachana.analytic.Analytic.SINCE);
        if (has && !level) {
            return "RCH-2008|" + what + " needs Rachana " + com.ash.drishtiplatform.rachana.analytic.Analytic.SINCE + "; "
                    + grammar.levelWords(com.ash.drishtiplatform.rachana.analytic.Analytic.SINCE);
        }
        if (!has && level) {
            return "RCH-2060|" + what + " belongs to the profile 'analytic' (a Sutra that reads a semantic model); this host has not loaded it";
        }
        return null;
    }

    private void refuse(String refusal, PNode at) {
        problem(refusal.substring(0, refusal.indexOf('|')), refusal.substring(refusal.indexOf('|') + 1), at);
    }

    /** The compile result's key of the what-if entries (language level 1.10, SPEC 2.18.8): name to {@link WhatIfReader.WhatIf}. */
    static final String WHAT_IF = com.ash.drishtiplatform.rachana.model.AppKeys.COMPILED_WHAT_IF;

    /** The page being read when the Sutra is of language level 1.10 or later (SPEC 2.18.2), else null. */
    private AppPage appPage;

    Sutra build(PNode source, String domain) {
        if (!source.isMap() || !com.ash.drishtiplatform.rachana.model.AppKeys.at(grammar.level())) {
            return buildAt(source, domain);
        }
        appPage = AppPages.open(source, grammar, file, problems);
        return appPage.during(() -> buildAt(source, domain));
    }

    /** The text's root and the pointers of its nodes, built on the first problem that names its node's pointer (level 1.10 words). */
    private PNode pointerRoot;
    private java.util.IdentityHashMap<PNode, String> pointerIndex;

    /** The JSON Pointer of a node of this Sutra's own text, or null. */
    private String pointer(PNode n) {
        if (appPage != null) {
            return appPage.pointer(n);
        }
        if (pointerIndex == null) {
            pointerIndex = new java.util.IdentityHashMap<>();
            index(pointerRoot, "");
        }
        return pointerIndex.get(n);
    }

    private void index(PNode n, String path) {
        if (n == null) {
            return;
        }
        pointerIndex.putIfAbsent(n, path);
        if (n.isMap()) {
            n.map().forEach((k, v) -> index(v, path + "/" + k.replace("~", "~0").replace("/", "~1")));
        } else if (n.isList()) {
            for (int i = 0; i < n.list().size(); i++) {
                index(n.list().get(i), path + "/" + i);
            }
        }
    }

    /** A problem at a node with the node's pointer (a block mapping's own place, not its first key's). */
    private void problemAtNode(String code, String message, PNode at) {
        problems.add(new SutraProblem(code, "error", message, new SourceLocation(file, at.line(), at.column()), pointer(at), null));
    }

    private Sutra buildAt(PNode source, String domain) {
        pointerRoot = source;
        if (!source.isMap()) {
            problem("RCH-2012", "a Sutra must be a mapping", source);
            return null;
        }
        if (analyticOn() && !SutraBlocks.atLeast(grammar.level(), com.ash.drishtiplatform.rachana.model.Interact.SINCE) && source.map().get("controls") != null
                && source.map().get("controls").isList()) {
            for (PNode c : source.map().get("controls").list()) {      // SPEC 2.14.5: page on a control is level 1.7
                if (c.isMap() && c.map().get("page") != null) {
                    problem("RCH-2008", "'page' on a control needs Rachana " + com.ash.drishtiplatform.rachana.model.Interact.SINCE + "; "
                            + grammar.levelWords(com.ash.drishtiplatform.rachana.model.Interact.SINCE), c.map().get("page"));
                }
            }
        }
        final com.ash.drishtiplatform.rachana.analytic.Prepass.Result pre = analyticOn()
                ? com.ash.drishtiplatform.rachana.analytic.Prepass.run(source, this::problem) : null;      // SPEC 2.14.5: controls and effects of the profile
        final PNode root = pre == null ? source : pre.root();
        sutraRoot = root;
        if (pre == null && !grammar.hasProfile(com.ash.drishtiplatform.rachana.analytic.Analytic.NAME)
                && SutraBlocks.atLeast(grammar.level(), com.ash.drishtiplatform.rachana.analytic.Analytic.SINCE)) {
            com.ash.drishtiplatform.rachana.analytic.Prepass.refuse(source, this::problem);      // RCH-2060: the profile is not loaded
        }
        Map<String, PNode> m = root.map();
        m.forEach((k, v) -> {
            if (!grammar.hasKey(k) && com.ash.drishtiplatform.rachana.profile.Grammar.keySince(k) != null && (k.equals(com.ash.drishtiplatform.rachana.model.AppKeys.KEY)
                    || k.equals(com.ash.drishtiplatform.rachana.model.AppKeys.ON))) {        // level 1.10's keys: placed at the key's pointer
                problemAtNode("RCH-2008", "'" + k + "' needs Rachana " + com.ash.drishtiplatform.rachana.profile.Grammar.keySince(k) + "; "
                        + grammar.levelWords(com.ash.drishtiplatform.rachana.profile.Grammar.keySince(k)), v);
            } else if (!grammar.hasKey(k) && com.ash.drishtiplatform.rachana.profile.Grammar.keySince(k) != null) {    // a later level's key, used below it
                problem("RCH-2008", "'" + k + "' needs Rachana " + com.ash.drishtiplatform.rachana.profile.Grammar.keySince(k) + "; "
                        + grammar.levelWords(com.ash.drishtiplatform.rachana.profile.Grammar.keySince(k)), v);
            } else if (!grammar.hasKey(k) && com.ash.drishtiplatform.rachana.analytic.Analytic.TOP_KEYS.contains(k) && analyticRefusal("'" + k + "'") != null) {
                refuse(analyticRefusal("'" + k + "'"), v);       // a name of the analytic profile in a host that has none
            } else if (!grammar.hasKey(k) && (k.equals("match") || k.equals("domain")) && SutraBlocks.atLeast(grammar.level(), "1.1")) {
                problem("RCH-2060", "'" + k + "' belongs to the profile of a data platform; a Core screen reads its data from 'data:'", v);   // SPEC 2.2
            } else if (!grammar.hasKey(k)) {
                problem("RCH-2011", "unknown key '" + k + "' in top level", v);
            }
        });
        if (m.get(com.ash.drishtiplatform.rachana.analytic.AnalyticPages.KEY) != null && m.get(com.ash.drishtiplatform.rachana.analytic.AnalyticPages.KEY).isList()
                && !SutraBlocks.atLeast(grammar.level(), com.ash.drishtiplatform.rachana.model.Interact.SINCE)) {
            for (PNode page : m.get(com.ash.drishtiplatform.rachana.analytic.AnalyticPages.KEY).list()) {      // SPEC 2.15: interact on a page is level 1.7 too
                if (page.isMap() && page.map().get(com.ash.drishtiplatform.rachana.model.Interact.KEY) != null) {
                    problem("RCH-2008", "'interact' on a page needs Rachana " + com.ash.drishtiplatform.rachana.model.Interact.SINCE + "; "
                            + grammar.levelWords(com.ash.drishtiplatform.rachana.model.Interact.SINCE), page.map().get(com.ash.drishtiplatform.rachana.model.Interact.KEY));
                }
            }
        }
        if (m.get(com.ash.drishtiplatform.rachana.analytic.AnalyticPages.KEY) != null && m.get(com.ash.drishtiplatform.rachana.analytic.AnalyticPages.KEY).isList()
                && SutraBlocks.atLeast(grammar.level(), com.ash.drishtiplatform.rachana.model.Interact.SINCE)) {
            for (PNode page : m.get(com.ash.drishtiplatform.rachana.analytic.AnalyticPages.KEY).list()) {      // SPEC 2.15: one way: the per-pair form is interact.to of the source panel
                if (page.isMap() && page.map().get("interactions") != null) {
                    problem("RCH-2311", "'interactions' of a page is replaced from Rachana " + com.ash.drishtiplatform.rachana.model.Interact.SINCE
                            + " by 'interact' on the source panel: write interact: { to: { <target panel>: filter | highlight | none } } on each source panel "
                            + "(and interact: filter at the top of the page to link its panels)", page.map().get("interactions"));
                }
            }
        }
        List<com.ash.drishtiplatform.rachana.model.UsedLibrary> used = new ArrayList<>();
        Map<String, com.ash.drishtiplatform.rachana.el.Declarations.Function> libraryFunctions = new LinkedHashMap<>();
        fragments = SutraBlocks.atLeast(grammar.level(), TypedFragment.SINCE)     // level 1.2: libraries: and library uses (DESIGN.md (libraries) 7)
                ? grammar.libraries().fragments(grammar.fragments(), root, file, problems,
                        l -> {
                            used.add(new com.ash.drishtiplatform.rachana.model.UsedLibrary(l.name(), l.version(), l.sha384()));
                            libraryFunctions.putAll(l.functions());                 // X42: called <library>.<function>(...)
                        }) : grammar.fragments();
        PNode lang = m.get("rachana");
        if (lang == null) {
            problem("RCH-2009", "missing 'rachana: " + LANGUAGE + "' (the Rachana language version) at the top", root);
        } else if (declared != null && com.ash.drishtiplatform.rachana.profile.Grammar.LEVELS.contains(declared)) {
            if (!SutraBlocks.atLeast(grammar.level(), declared)) {           // SPEC 2.1: a Sutra of a later level than its host's
                problem("RCH-2008", "this Sutra is written for Rachana " + declared + "; this host runs " + grammar.level()
                        + " (raise the host's language level)", lang);
            }
        } else if (declared != null && Integer.parseInt(declared.substring(declared.indexOf('.') + 1)) < Integer.parseInt(
                com.ash.drishtiplatform.rachana.profile.Grammar.LEVEL.substring(2))) {         // a retired level (1.0, 1.1): Rachana 1.0 reads 1.2 only
            problem("RCH-2009", "'rachana: " + declared + "' is a retired language level: use rachana 0.12 upgrade to move this Sutra to "
                    + com.ash.drishtiplatform.rachana.profile.Grammar.LEVEL + " (rachana: 1 is " + com.ash.drishtiplatform.rachana.profile.Grammar.LEVEL + ")", lang);
        } else if (declared != null) {                                       // a minor this runtime does not know
            problem("RCH-2009", "'rachana: " + declared + "' is a language level this host does not read; the newest it reads is "
                    + grammar.level() + " (rachana: 1 is " + com.ash.drishtiplatform.rachana.profile.Grammar.LEVEL + ")", lang);
        } else if (!(lang.value() instanceof Long l) || l != LANGUAGE) {
            problem("RCH-2009", "'rachana: " + lang.value() + "' is not a language version this server reads (it reads " + LANGUAGE + ")", lang);
        }
        for (String doc : new String[] {"description", "notes"}) {
            PNode d = m.get(doc);
            if (d != null && !(d.value() instanceof String)) {
                problem("RCH-2012", "'" + doc + "' is plain text", d);
            }
        }
        Object screenRefresh = refresh(m.get("refresh"));   // RACHANA_REFERENCE.md 9: on every top-level panel without its own
        String name = requiredText(m, "sutra", root);
        if (name != null && !NAME.matcher(name).matches()) {
            problem("RCH-2020", "name '" + name + "' must be lower-case kebab, 2-64 characters", m.get("sutra"));
        }
        int version = 0;
        PNode v = m.get("version");
        if (v == null) {
            problem("RCH-2010", "missing 'version'", root);
        } else if (!(v.value() instanceof Long l) || l < 1 || l > Integer.MAX_VALUE) {
            problem("RCH-2020", "version must be a positive integer up to " + Integer.MAX_VALUE + ", not '" + v.value() + "'", v);
        } else {
            version = l.intValue();
        }
        Map<String, Object> extensions = new LinkedHashMap<>();             // the profiles' keys (split step A7)
        com.ash.drishtiplatform.rachana.profile.SutraKey.Context keyContext = keyContext(domain, root);
        grammar.keys().forEach((keyName, key) -> {
            if (key.since() != null && !SutraBlocks.atLeast(grammar.level(), key.since())) {          // a key of a later level, written below it
                if (m.get(keyName) != null) {
                    problem("RCH-2008", "'" + keyName + "' needs Rachana " + key.since() + "; " + grammar.levelWords(key.since()), m.get(keyName));
                }
                return;
            }
            Object value = key.read(m.get(keyName), keyContext);
            if (value != null) {
                extensions.put(keyName, value);
            }
        });
        if (pre != null && !pre.controls().isEmpty()) {
            extensions.put(com.ash.drishtiplatform.rachana.analytic.Analytic.CONTROLS, pre.controls());
        }
        if (m.containsKey(com.ash.drishtiplatform.rachana.model.DataEntry.KEY) && grammar.hasKey(com.ash.drishtiplatform.rachana.model.DataEntry.KEY)) {   // level 1.1 (D10)
            DataReader dataReader = new DataReader(file, problems, grammar);
            extensions.put(com.ash.drishtiplatform.rachana.model.DataEntry.KEY, dataReader.read(m.get(com.ash.drishtiplatform.rachana.model.DataEntry.KEY)));
            if (!dataReader.whatIfs.isEmpty()) {                               // level 1.10 (SPEC 2.18.8)
                extensions.put(WHAT_IF, java.util.Collections.unmodifiableMap(dataReader.whatIfs));
            }
            if (appPage != null && !appPage.jobs.isEmpty()) {                  // level 1.13 (SPEC 2.21.2): Dataset.job of each job entry
                Map<String, Object> jobs = new LinkedHashMap<>();
                appPage.jobs.forEach((k, j) -> jobs.put(k, j.view()));
                extensions.put(com.ash.drishtiplatform.rachana.model.AppKeys113.COMPILED_JOBS, java.util.Collections.unmodifiableMap(jobs));
            }
        }
        dataEntries = extensions.get(com.ash.drishtiplatform.rachana.model.DataEntry.KEY) instanceof List<?> de
                ? de.stream().filter(com.ash.drishtiplatform.rachana.model.DataEntry.class::isInstance).map(com.ash.drishtiplatform.rachana.model.DataEntry.class::cast).toList() : List.of();
        calls = new SutraBlocks.Calls(callerColumns(extensions.get(com.ash.drishtiplatform.rachana.model.DataEntry.KEY)));
        calls.levelWords = grammar::levelWords;
        if (appPage != null) {
            AppPages.top(appPage, m, root, extensions, new EffectsReader(file, problems).level14(true));      // level 1.10 (SPEC 2.18.2, 2.18.4)
            if (appPage.at113 && appPage.member()) {
                Secrets113.uses(appPage, appPage.source != null ? appPage.source : root);   // level 1.13 (SPEC 2.21.3): event is no fragment argument
            }
        }
        Title title = title(m.get("title"));
        List<StripItem> strip = strip(m.get("strip"));
        List<Panel> panels = new ArrayList<>();
        Set<String> ids = new LinkedHashSet<>();
        Set<String> keys = new LinkedHashSet<>();
        List<PNode> own = new ArrayList<>(listOf(m.get("panels"), "panels"));
        if (m.get("panels") != null) {
            written.addAll(m.get("panels").list());
        }
        grammar.keys().forEach((keyName, key) -> {                               // the panels a key brings (match: the sections modules contribute)
            List<PNode> brought = key.panels(extensions.get(keyName));
            if (!brought.isEmpty()) {
                own.addAll(SutraBlocks.expand(brought, file, problems, fragments(), grammar.level(), calls));
            }
        });
        for (PNode p : own) {
            Panel panel = panel(p, false);
            if (panel != null) {
                if (!ids.add(panel.id())) {
                    problem("RCH-2024", "duplicate panel id '" + panel.id() + "'" + (SutraBlocks.atLeast(grammar.level(), "1.4") && p.map() != null
                            && !written.contains(p) ? " (a fragment's panel: name its use with as: <name>, and its panels' ids start with <name>-)" : ""), idAt(p));
                }
                if (panel.key() != null && !keys.add(panel.key())) {
                    problem("RCH-2025", "function key " + panel.key() + " is used twice", p);
                }
                panels.add(panel);
                boolean l14 = SutraBlocks.atLeast(grammar.level(), "1.4");
                FormatNames.check(panel, p, file, formats == null ? null : formats.at(grammar.level()), l14, l14 ? problems : formatAdvisories);
            } else if (SutraBlocks.atLeast(grammar.level(), "1.1") && p.isMap() && p.map().get("id") != null && p.map().get("id").isScalar()) {
                if (!ids.add(p.map().get("id").text())) {     // level 1.1 (SPEC 6.1: all problems): a panel refused for its kind still holds its id
                    problem("RCH-2024", "duplicate panel id '" + p.map().get("id").text() + "'", idAt(p));
                }
            }
        }
        panels.replaceAll(p -> p.kind() == PanelKind.LIVE || p.kind() == PanelKind.CHART && p.options().containsKey(ChartLast.KEY)
                ? live(p, extensions.get(com.ash.drishtiplatform.rachana.model.DataEntry.KEY)) : p);
        interactPass(panels, m.containsKey(com.ash.drishtiplatform.rachana.model.Interact.KEY) && grammar.hasKey(com.ash.drishtiplatform.rachana.model.Interact.KEY)
                ? InteractReader.page(m.get(com.ash.drishtiplatform.rachana.model.Interact.KEY), "at the top of the page", this::problem) : null,
                extensions.get(com.ash.drishtiplatform.rachana.analytic.AnalyticPages.KEY) instanceof com.ash.drishtiplatform.rachana.analytic.AnalyticPages ap ? ap : null,
                "single".equals(extensions.get("selection")));   // level 1.7, SPEC 2.15
        panels.forEach(p -> rowModelOfServerEntry(p, extensions.get(com.ash.drishtiplatform.rachana.model.DataEntry.KEY)));
        if (screenRefresh != null) {
            panels.replaceAll(p -> p.options().containsKey(com.ash.drishtiplatform.rachana.model.Refresh.KEY) ? p : withOption(p, com.ash.drishtiplatform.rachana.model.Refresh.KEY, screenRefresh));
        }
        childIds(panels, new LinkedHashSet<>(ids));
        groupIds(panels, ids);                                                  // level 1.4: a group's panels hold ids of the screen
        LayoutReader layoutReader = new LayoutReader(file, problems);          // layout: the grid, areas, split, tabs, sections (RACHANA_REFERENCE.md 13)
        com.ash.drishtiplatform.rachana.model.ScreenLayout layout = layoutReader.read(m.get("layout"));
        layoutReader.check(layout, panels, m.getOrDefault("layout", root));
        PhoneReader phoneReader = new PhoneReader(file, problems);            // phone: order, default tier, summary (docs/WRITING_SUTRAS.md 5.2)
        ScreenPhone phone = phoneReader.screen(m.get(ScreenPhone.KEY));
        phoneReader.check(phone, panels, m.getOrDefault(ScreenPhone.KEY, root));
        ControlsReader controlsReader = new ControlsReader(file, problems, SutraBlocks.atLeast(grammar.level(), "1.2"));
        controlsReader.level14 = l14on();
        List<com.ash.drishtiplatform.rachana.model.Control> controls = controlsReader.read(m.get("controls"), ids);
        controlsReader.checkSelects(panels, controls);
        Map<String, String> keyMap = new LinkedHashMap<>();
        PNode k = m.get("keys");
        if (k != null) {
            if (!k.isMap()) {
                problem("RCH-2012", "'keys' must be a mapping of F-key to action", k);
            } else {
                k.map().forEach((key, action) -> {
                    if (!FKEY.matcher(key).matches()) {
                        problem("RCH-2025", "'" + key + "' is not a function key (F1-F12)", action);
                    } else if (!keys.add(key)) {
                        problem("RCH-2025", "function key " + key + " is used twice", action);
                    } else if (action.text() == null) {
                        problem("RCH-2012", "action for " + key + " must be text", action);
                    } else {
                        keyMap.put(key, action.text());
                    }
                });
            }
        }
        List<SutraProblem> declAdvisories = new ArrayList<>();
        Map<String, com.ash.drishtiplatform.rachana.el.Declarations.Function> fns = new LinkedHashMap<>(libraryFunctions);
        Map<String, String> lets = new LinkedHashMap<>();
        Set<String> taken = new LinkedHashSet<>();
        controls.forEach(c -> taken.add(c.id()));
        if (extensions.get(com.ash.drishtiplatform.rachana.model.DataEntry.KEY) instanceof List<?> entries) {
            entries.forEach(e -> taken.add(((com.ash.drishtiplatform.rachana.model.DataEntry) e).name()));
        }
        if ((m.containsKey("let") || m.containsKey("functions")) && grammar.hasKey("let")) {   // level 1.2: X41, S2
            DeclarationsReader reader = new DeclarationsReader(file, problems, declAdvisories);
            fns.putAll(reader.functions(m.get("functions"), ""));
            lets.putAll(reader.lets(m.get("let"), taken));
            for (String l : lets.keySet()) {
                if (fns.containsKey(l)) {
                    problem("RCH-2024", "'" + l + "' is both a let and a function of this Sutra", m.get("let").map().get(l));
                }
            }
        }
        List<com.ash.drishtiplatform.rachana.model.StateEntry> state = new ArrayList<>();   // level 1.2: S1, the screen's own state, then its fragments' private state
        EffectsReader effects = new EffectsReader(file, problems).level14(l14on());
        if (m.containsKey("state") && grammar.hasKey("state")) {
            Set<String> names = new LinkedHashSet<>(taken);
            names.addAll(lets.keySet());
            state.addAll(effects.state(m.get("state"), names));
        }
        state.addAll(calls.state());
        int ownState = state.size();
        if (appPage != null && appPage.app != null) {                          // level 1.10 (SPEC 2.18.2): the application's state, app.state.<id>
            appPage.app.stateEntries().stream().filter(e -> appPage.mentioned.contains(e.id().substring(com.ash.drishtiplatform.rachana.model.AppKeys.STATE_PREFIX.length())))
                    .forEach(state::add);
        }
        if (ownState > com.ash.drishtiplatform.rachana.model.StateEntry.MAX) {
            problem("RCH-2012", "a Sutra holds at most " + com.ash.drishtiplatform.rachana.model.StateEntry.MAX + " state values, its fragments' private state included; "
                    + "this one holds " + ownState, m.getOrDefault("state", root));
        }
        if (state.stream().filter(com.ash.drishtiplatform.rachana.model.StateEntry::url).count() > com.ash.drishtiplatform.rachana.model.StateEntry.MAX_URL) {
            problem("RCH-2012", "a Sutra keeps at most " + com.ash.drishtiplatform.rachana.model.StateEntry.MAX_URL + " state values in the address (url: true); an address is short",
                    m.getOrDefault("state", root));
        }
        effects.check(panels, state);
        effects.checkControls(controlsReader.effects(), state, controlsReader.effectsAt());
        if (!controlsReader.effects().isEmpty()) {
            extensions.put(com.ash.drishtiplatform.rachana.model.Effects.CONTROLS_KEY, java.util.Collections.unmodifiableMap(new LinkedHashMap<>(controlsReader.effects())));
        }
        if (!calls.stateful().isEmpty()) {
            privateState(root, calls.stateful(), calls.nested());
        }
        Map<String, String> stateTypes = new LinkedHashMap<>();
        state.forEach(e -> stateTypes.put(e.id(), e.type()));
        List<com.ash.drishtiplatform.rachana.model.ArgEntry> args = List.of();
        if (m.containsKey("args") && grammar.hasKey("args")) {                 // level 1.4 (SPEC 2.11.1): the page's arguments
            Set<String> names = new LinkedHashSet<>(taken);
            names.addAll(lets.keySet());
            names.addAll(stateTypes.keySet());
            args = l14().args(m.get("args"), names);
        }
        Map<String, String> argTypes = new LinkedHashMap<>();
        args.forEach(a -> argTypes.put(a.id(), a.type()));
        pageAndOverlays(m, root, own, ids, state, effects, extensions);         // level 1.4 (SPEC 2.11.2, 2.11.5)
        calls.states = stateTypes;
        calls.checkNested(problems);
        com.ash.drishtiplatform.rachana.el.Declarations declarations = !fns.isEmpty() || !lets.isEmpty() || !stateTypes.isEmpty() || !argTypes.isEmpty()
                ? new com.ash.drishtiplatform.rachana.el.Declarations(fns, lets, stateTypes, argTypes) : com.ash.drishtiplatform.rachana.el.Declarations.NONE;
        if (grammar.declaredBelowHost()) {                                   // SPEC 2.1: its expressions compile at its own level
            declarations = declarations.atLevel(grammar.level());
        }
        if (appPage != null && appPage.member()) {                             // level 1.10: app.state.<id> reads the application's state
            declarations = declarations.asAppPage();
        }
        if (declarations != com.ash.drishtiplatform.rachana.el.Declarations.NONE) {
            extensions.put(Sutra.DECLARATIONS, declarations);
        }
        extensions.put(Sutra.LEVEL, grammar.level());
        if (!state.isEmpty()) {
            extensions.put(Sutra.STATE, List.copyOf(state));
        }
        if (!args.isEmpty()) {
            extensions.put(Sutra.ARGS, List.copyOf(args));
        }
        if (pre != null) {                                                      // SPEC 2.14.8: every page, bookmark, control and panel a name refers to exists
            com.ash.drishtiplatform.rachana.analytic.Checks.run(extensions, com.ash.drishtiplatform.rachana.analytic.Lowering.flatten(panels), pre.controls(), pre.refs(),
                    controls.stream().map(com.ash.drishtiplatform.rachana.model.Control::id).collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new)), root, this::problem);
        }
        if (genui != null) {
            genui.finish(root, file, problems, extensions);                  // levels 1.11, 1.12: output taint, the elements pin, the stored forms
        }
        if (!problems.isEmpty()) {
            return null;
        }
        if (!used.isEmpty()) {
            extensions.put(Sutra.LIBRARIES, List.copyOf(used));
        }
        if (places != null) {
            extensions.put(Sutra.PLACES, places);
        }
        if (appPage != null && appPage.member()) {
            extensions.put(AppPage.KEY, appPage.sites());
        }
        if (!calls.advisories().isEmpty() || !declAdvisories.isEmpty() || !formatAdvisories.isEmpty() || !spellingAdvisories.isEmpty() || !flagAdvisories.isEmpty()) {
            List<SutraProblem> all = new ArrayList<>(declAdvisories);
            all.addAll(calls.advisories());
            all.addAll(formatAdvisories);
            all.addAll(spellingAdvisories);
            all.addAll(flagAdvisories);
            all.replaceAll(SutraProblem::warning);                      // advisories never stop a Sutra from loading
            extensions.put(Sutra.ADVISORIES, List.copyOf(places == null ? all : places.place(all)));
        }
        return new Sutra(name, version, title, strip, panels, keyMap, loc(root), text(m.get("description"), null), controls, layout, phone,
                extensions);
    }

    /**
     * Where a duplicate id is reported: from level 1.1 the id itself (SPEC 6.1: the problem's path is {@code /panels/<n>/id}), at
     * level 1.0 the panel, as that level was recorded.
     */
    private PNode idAt(PNode panel) {
        PNode id = panel.map().get("id");
        return id != null && SutraBlocks.atLeast(grammar.level(), "1.1") && written.contains(panel) ? id : panel;
    }

    /** The panels written in this file (not brought by a fragment or a key), by identity: their id is where it is written. */
    private final Set<PNode> written = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    private static final Pattern PRIVATE_READ = Pattern.compile("(?<![A-Za-z0-9_.$@])state\\.([a-z][a-z0-9-]*)\\.([A-Za-z][A-Za-z0-9_]*)");

    /**
     * What the Sutra's own text (never a fragment's: those are not in it) does with a fragment use's private state (S1, DESIGN.md (libraries) 7.2):
     * it may read an output, {@code state.<as>.<output>}; reading any other private state, or writing one (an output too), is
     * {@code RCH-2117}.
     */
    private void privateState(PNode n, Map<String, com.ash.drishtiplatform.rachana.parse.TypedFragment.Stateful> uses, Set<String> nested) {
        if (n.isMap()) {
            n.map().forEach((k, v) -> {
                if ("set".equals(k) && v.isMap() && v.map().get("state") != null && v.map().get("state").text() != null) {
                    String target = v.map().get("state").text();
                    int dot = target.indexOf('.');
                    if (dot > 0 && nested.contains(target.substring(0, dot))) {
                        problem("RCH-2117", "state '" + target + "' belongs to a fragment used inside another (" + uses.get(target.substring(0, dot)).fragment()
                                + "): the screen reads only the outputs of its own uses", v.map().get("state"));
                    } else if (dot > 0 && uses.containsKey(target.substring(0, dot))) {
                        problem("RCH-2117", "state '" + target + "' belongs to the use " + target.substring(0, dot) + " of fragment "
                                + uses.get(target.substring(0, dot)).fragment() + ": the screen reads its outputs, never writes them", v.map().get("state"));
                    }
                }
                privateState(v, uses, nested);
            });
        } else if (n.isList()) {
            n.list().forEach(v -> privateState(v, uses, nested));
        } else if (n.value() instanceof String s && s.contains("state.")) {
            Matcher m = PRIVATE_READ.matcher(s);
            while (m.find()) {
                var use = uses.get(m.group(1));
                if (use != null && nested.contains(m.group(1))) {
                    problem("RCH-2117", "state." + m.group(1) + "." + m.group(2) + " belongs to a use of fragment " + use.fragment() + " made inside "
                            + "another fragment: the screen reads only the outputs of its own uses", n);
                } else if (use != null && !use.outputs().contains(m.group(2))) {
                    problem("RCH-2117", "state." + m.group(1) + "." + m.group(2) + " is private to the use " + m.group(1) + " of fragment " + use.fragment()
                            + (use.outputs().isEmpty() ? ", which publishes no outputs" : "; the screen reads its outputs: " + String.join(", ", use.outputs())), n);
                }
            }
        }
    }

    private com.ash.drishtiplatform.rachana.profile.SutraKey.Context keyContext(String folder, PNode root) {
        return new com.ash.drishtiplatform.rachana.profile.SutraKey.Context() {
            @Override
            public String file() {
                return file;
            }

            @Override
            public String folder() {
                return folder;
            }

            @Override
            public PNode root() {
                return root;
            }

            @Override
            public String level() {
                return grammar.level();
            }

            @Override
            public void problem(String code, String message, PNode at) {
                SutraBuilder.this.problem(code, message, at);
            }
        };
    }

    private Title title(PNode n) {
        if (n == null) {
            return new Title(null, "$.id", null);
        }
        if (!n.isMap()) {
            problem("RCH-2012", "'title' must be a mapping (pill, id, with)", n);
            return null;
        }
        unknownKeys(n.map(), Ordered.set("pill", "id", "with"), "title");
        if (n.map().get("id") == null || n.map().get("id").value() == null) {
            // without 'title' the default is { id: $.id }; a title written out says which expression is the identifier
            problem("RCH-2010", "missing 'id' in title: the expression for the large identifier, such as $.TRADE_ID", n);
        }
        return new Title(text(n.map().get("pill"), null), text(n.map().get("id"), "$.id"), text(n.map().get("with"), null));
    }

    private List<StripItem> strip(PNode n) {
        List<StripItem> out = new ArrayList<>();
        List<PNode> items = listOf(n, "strip");
        if (items.size() > com.ash.drishtiplatform.rachana.model.Sutra.MAX_STRIP) {
            problem("RCH-2026", "the strip holds at most " + Sutra.MAX_STRIP + " figures, found " + items.size(), n);
        }
        for (PNode i : items) {
            if (!i.isMap()) {
                problem("RCH-2012", "a strip item must be a mapping (label, bind, fmt, tone, emphasis)", i);
                continue;
            }
            Map<String, PNode> m = i.map();
            unknownKeys(m, STRIP, "strip item");
            out.add(new StripItem(text(m.get("label"), null), requiredText(m, "bind", i), text(m.get("fmt"), null),
                    text(m.get("tone"), null), bool(m.get("emphasis")), loc(i)));
        }
        return out;
    }

    /** The line of the {@code use:} item whose panels are being built (0: the panel is written in the root document). */
    private int inUse;

    private Panel panel(PNode n, boolean nested) {
        Integer used = calls == null ? null : calls.useLine(n);
        if (used == null) {
            return panelAt(n, nested);
        }
        int outer = inUse;
        inUse = used;
        try {
            return panelAt(n, nested);
        } finally {
            inUse = outer;
        }
    }

    private Panel panelAt(PNode n, boolean nested) {
        if (!n.isMap()) {
            problem("RCH-2012", "a panel must be a mapping", n);
            return null;
        }
        if (n.map().get(SutraBlocks.PANEL_LEVEL) != null) {                // SPEC 2.11.17: brought by a fragment of a lower level, which keeps its meaning
            Map<String, PNode> rest = new LinkedHashMap<>(n.map());
            String own = rest.remove(SutraBlocks.PANEL_LEVEL).text();
            Panel p = panel(new PNode(rest, n.line(), n.column()), nested);
            return p == null ? null : withOption(p, SutraBlocks.PANEL_LEVEL, own);
        }
        Map<String, PNode> m = n.map();
        String kindText = requiredText(m, "kind", n);
        Object g = hostPass || !GenuiPanels.genuiKind(kindText) ? GenuiPanels.NOT_MINE : genui().read(n, kindText, nested || inEach, nested, genuiPlace, inUse > 0);
        if (g != GenuiPanels.NOT_MINE) {                            // levels 1.11 and 1.12 (SPEC 2.19, 2.20): an element panel, a code panel
            return (Panel) g;
        }
        com.ash.drishtiplatform.rachana.model.HostKind host = hostPass ? null : grammar.hostKind(kindText);
        if (host != null) {                                         // level 1.4 (SPEC 2.11.14): a module's own kind
            return hostPanel(n, host, nested);
        }
        PanelKind kind = kindText == null ? null : hostPass && "host".equals(kindText) ? PanelKind.HOST
                : PanelKind.parse(kindText).filter(grammar::accepts).orElse(null);
        PanelKind later = kindText == null || kind != null ? null : PanelKind.parse(kindText).filter(grammar::known).orElse(null);
        if (later != null) {                                        // SUTRA_EXPANSION 6.2: a later level's name, used below it
            problem("RCH-2008", "'" + later.id() + "' panels need Rachana " + later.since() + "; " + grammar.levelWords(later.since()),
                    m.get("kind"));
            return null;
        }
        if (kindText != null && kind == null) {
            problem("RCH-2021", "unknown panel kind '" + kindText + "'; expected one of " + kinds(), m.get("kind"));
            return null;
        }
        if (nested && kind == PanelKind.LIVE) {
            problem("RCH-2023", "a live panel is a panel of the screen, not of a tab", m.get("kind"));
            return null;
        }
        if (kind == PanelKind.PROGRESS) {                                         // level 1.13 (SPEC 2.21.2): it draws a page's job entry
            if (appPage == null || !appPage.member()) {
                problem("RCH-2155", "a progress panel draws a job: entry: it sits only in a page of an application (app:): move the panel into such a page, or use another kind here", m.get("kind"));
                return null;
            }
            if (!Jobs113.panel(appPage, m, appPage.jobs)) {
                return null;
            }
        }
        if (kind != null && !Drag113.panel(kind, m, pointerRoot, grammar.level(), grammar::levelWords, this::problemAtNode)) {   // level 1.13 (SPEC 2.21.9)
            return null;
        }
        if (nested && kind == PanelKind.GROUP) {                                  // level 1.4 (SPEC 2.11.3): a group is not written inside a tab
            problem("RCH-2133", "a group is not written inside a tab; put the tabs inside the group", m.get("kind"));
            return null;
        }
        String id = nested ? text(m.get("id"), "body") : requiredText(m, "id", n);
        String key = text(m.get("key"), null);
        if (key != null && !FKEY.matcher(key).matches()) {
            problem("RCH-2025", "'" + key + "' is not a function key (F1-F12)", m.get("key"));
        }
        Area area = Area.MAIN;
        String gridArea = null;
        String areaText = text(m.get("area"), null);
        if (areaText != null) {
            if ("main".equals(areaText) || "right".equals(areaText)) {
                area = Area.valueOf(areaText.toUpperCase(Locale.ROOT));
            } else if (!nested && AREA_NAME.matcher(areaText).matches()) {
                gridArea = areaText;                                       // a named area of layout.areas, checked with the layout
            } else {
                problem("RCH-2027", "area must be 'main', 'right' or an area named in layout.areas", m.get("area"));
            }
        }
        List<Column> columns = new ArrayList<>();
        for (PNode c : listOf(m.get("columns"), "columns")) {
            if (!c.isMap()) {
                problem("RCH-2012", "a column must be a mapping (label, bind, fmt, tone, total, link)", c);
                continue;
            }
            boolean l17 = SutraBlocks.atLeast(grammar.level(), Keys17.SINCE);
            Set<String> allowed = new java.util.LinkedHashSet<>(SutraBlocks.atLeast(grammar.level(), "1.4") ? COLUMN : COLUMN_13);
            allowed.addAll(Keys17.COLUMN_KEYS);                              // a 1.7 word below 1.7 is RCH-2008 (below), not an unknown key
            allowed.addAll(GridKeys.COLUMN_KEYS);
            allowed.addAll(GridKeys.COLUMN_KEYS_19);                         // a 1.9 word below 1.9 is RCH-2008 (below), not an unknown key
            unknownKeys(c.map(), allowed, "column");
            boolean l19 = SutraBlocks.atLeast(grammar.level(), GridKeys.SINCE_19);
            for (String k : Keys17.COLUMN_KEYS) {
                if (c.map().containsKey(k) && !l17) {
                    problem("RCH-2008", "column key '" + k + "' needs Rachana " + Keys17.SINCE + "; " + grammar.levelWords(Keys17.SINCE), c.map().get(k));
                }
            }
            for (String k : GridKeys.COLUMN_KEYS) {
                if (c.map().containsKey(k) && !l17) {
                    problem("RCH-2008", "column key '" + k + "' needs Rachana " + GridKeys.SINCE + "; " + grammar.levelWords(GridKeys.SINCE), c.map().get(k));
                }
            }
            for (String k : GridKeys.COLUMN_KEYS_19) {                     // level 1.9, SPEC 2.17: the clearer names of three of them
                if (c.map().containsKey(k) && !l19) {
                    problem("RCH-2008", "column key '" + k + "' needs Rachana " + GridKeys.SINCE_19 + "; " + grammar.levelWords(GridKeys.SINCE_19), c.map().get(k));
                }
            }
            spellings19(c.map(), GridKeys.COLUMN_KEYS, l19, "column key");
            totalFlag(c.map().get("total"));
            GridWords gw = l17 ? gridWords(c) : null;
            String sub = columnSub(c.map().get("sub"), kind);
            Map<String, Object> route = columnRoute(c.map().get("link"), kind);
            String icon = l17 ? columnWord(c.map().get("icon"), "icon", "an expression giving the name of an icon (such as @.statusIcon)") : null;
            boolean bar = l17 && columnFlag(c.map().get("bar"), "bar");
            boolean heat = l17 && columnFlag(c.map().get("heat"), "heat");
            columns.add(new Column(text(c.map().get("label"), null), requiredText(c.map(), "bind", c),
                    text(c.map().get("fmt"), null), text(c.map().get("tone"), null), bool(c.map().get("total")),
                    bool(c.map().get("link")), sub, route, bar, heat, icon, gw));
        }
        Panel body = null;
        if (m.containsKey("body")) {
            if (kind != PanelKind.TABS) {
                problem("RCH-2023", "only 'tabs' panels take a 'body'", m.get("body"));
            } else {
                body = panel(m.get("body"), true);
            }
        }
        List<Panel> parts = new ArrayList<>();
        if (m.containsKey("panels") && kind == PanelKind.GROUP) {               // level 1.4 (SPEC 2.11.3): the group's own panels
            parts = groupParts(m.get("panels"), m.containsKey("each"));
        } else if (m.containsKey("panels")) {
            if (kind != PanelKind.TABS) {
                problem("RCH-2023", SutraBlocks.atLeast(grammar.level(), "1.4") ? "only 'tabs' and 'group' panels take 'panels'" : "only 'tabs' panels take 'panels'",
                        m.get("panels"));
            } else if (nested) {
                problem("RCH-2023", "a panel inside a tab cannot hold tabs of its own", m.get("panels"));
            } else {
                parts = parts(m.get("panels"));
            }
        }
        Map<String, Object> options = new LinkedHashMap<>();
        size(m, Panel.SPAN, Panel.MAX_SPAN, "columns of the 12-column grid", nested, options);
        size(m, Panel.HEIGHT, Panel.MAX_HEIGHT, "grid rows", nested, options);
        PNode requires = m.get(Panel.REQUIRES);
        if (requires != null) {                                      // level 1.2: a panel shown only to a viewer the host says holds the permission
            if (nested) {
                problem("RCH-2012", "a panel inside a tab cannot have requires: of its own; put it on the tabs panel", requires);
            } else if (requires.text() == null || !EffectsReader.ACTION.matcher(requires.text()).matches()) {
                problem("RCH-2020", "requires names a permission the host answers (a dotted name: order.cancel)", requires);
            } else {
                options.put(Panel.REQUIRES, requires.text());
            }
        }
        if (m.containsKey(com.ash.drishtiplatform.rachana.model.Refresh.KEY)) {
            if (nested) {
                problem("RCH-2012", "'refresh' refreshes a whole panel: put it on the tabs panel", m.get(com.ash.drishtiplatform.rachana.model.Refresh.KEY));
            } else {
                Object r = refresh(m.get(com.ash.drishtiplatform.rachana.model.Refresh.KEY));
                if (r != null) {
                    options.put(com.ash.drishtiplatform.rachana.model.Refresh.KEY, r);
                }
            }
        }
        placement(m, nested, gridArea, options);
        PNode phone = m.get(ScreenPhone.KEY);                                // docs/WRITING_SUTRAS.md 5.1: the panel's phone tier
        if (phone != null && phone.value() != null) {
            if (nested) {
                problem(LayoutReader.CODE, "'phone' sets a whole panel's tier: put it on the tabs panel", phone);
            } else {
                Map<String, Object> tier = new PhoneReader(file, problems).panel(phone, kind == null ? null : kind.id());
                if (tier != null) {
                    options.put(ScreenPhone.KEY, tier);
                }
            }
        }
        PNode form = m.get(com.ash.drishtiplatform.rachana.model.Form.KEY);          // RACHANA_REFERENCE.md 10: how people edit its records
        boolean l110 = com.ash.drishtiplatform.rachana.model.AppKeys.at(grammar.level());
        if (form != null && SutraBlocks.atLeast(grammar.level(), "1.4")
                && (!Forms110.check(form, kind, m, l110, grammar::levelWords, this::problemAtNode)          // level 1.10 (SPEC 2.18.6, 2.18.7)
                || !Forms113.check(form, kind, grammar.level(), grammar::levelWords, this::problemAtNode))) {   // level 1.13 (SPEC 2.21.4, 2.21.6 to 2.21.8)
            form = null;
        }
        if (form != null) {
            Object written = form.isScalar() ? form.value() : plain(form);
            if (appPage != null && appPage.at113) {
                written = Uploads113.defaults(written, appPage);                 // level 1.13 (SPEC 2.21.13): accept from the contract
            }
            Object raw = SutraBlocks.atLeast(grammar.level(), "1.4") ? Forms110.strip(written, kind == PanelKind.GRID) : written;
            List<String> why = nested ? List.of("a form edits a whole panel's records: put it on the tabs panel")
                    : !grammar.formSave() && raw instanceof Map<?, ?> fm && fm.containsKey("save")
                    ? List.of("'form.save' (where a submitted form goes) comes with a profile that brings it; this grammar has none")
                    : com.ash.drishtiplatform.rachana.el.FormRules.withLists(com.ash.drishtiplatform.rachana.model.AppKeys113.at(grammar.level()),   // 1.13: sum, count
                            () -> com.ash.drishtiplatform.rachana.model.Form.problems(raw, kind == PanelKind.FORM || kind == PanelKind.GRID, l14on(), l110));
            PNode formAt = form;
            why.forEach(w -> problem("RCH-2058", w, formAt));
            if (why.isEmpty()) {
                options.put(com.ash.drishtiplatform.rachana.model.Form.KEY, appPage != null && appPage.at113 ? Bulk113.withMax(written, appPage) : written);
            }
        }
        boolean on = m.containsKey(com.ash.drishtiplatform.rachana.model.Effects.KEY) && SutraBlocks.atLeast(grammar.level(), "1.2");   // I1: the effect list
        if (on && kind != null) {
            if (nested) {
                problem("RCH-2012", "a panel inside a tab cannot have on: of its own", m.get(com.ash.drishtiplatform.rachana.model.Effects.KEY));
            } else {
                String outerPanel = appPage == null ? null : appPage.panel;
                if (appPage != null) {
                    appPage.panel = id;
                    appPage.inFlow = kind == PanelKind.FLOW;
                    appPage.passwords = appPage.at113 ? Secrets113.passwords(m) : Set.of();   // level 1.13 (SPEC 2.21.3)
                    appPage.files = appPage.at113 ? Uploads113.files(m) : Map.of();          // level 1.13 (SPEC 2.21.4)
                }
                EffectsReader.Read r;
                try {
                    r = new EffectsReader(file, problems).level14(l14on()).drag113(SutraBlocks.atLeast(grammar.level(), Drag113.SINCE))
                            .panel(kind.id(), m.get(com.ash.drishtiplatform.rachana.model.Effects.KEY));
                } finally {
                    if (appPage != null) {
                        appPage.panel = outerPanel;
                        appPage.inFlow = false;
                        appPage.passwords = Set.of();
                        appPage.files = Map.of();
                    }
                }
                if (r != null && !r.sets().isEmpty()) {
                    options.put(com.ash.drishtiplatform.rachana.model.Effects.KEY, r.sets());
                }
                if (r != null && r.onSelect() != null) {
                    if (m.containsKey(Panel.ON_SELECT)) {
                        problem("RCH-2038", "panel '" + id + "' sets a control in on: and in on-select; one click sets one control", m.get(Panel.ON_SELECT));
                    } else {
                        options.put(Panel.ON_SELECT, r.onSelect());          // set: <control> is the panel's on-select: one mechanism
                    }
                }
            }
        }
        boolean actions = m.containsKey(com.ash.drishtiplatform.rachana.model.Effects.ACTIONS) && SutraBlocks.atLeast(grammar.level(), "1.2");   // I1: buttons
        if (actions && kind != null) {
            if (nested) {
                problem("RCH-2012", "a panel inside a tab cannot have actions: of its own; put them on the tabs panel", m.get(com.ash.drishtiplatform.rachana.model.Effects.ACTIONS));
            } else {
                List<Map<String, Object>> a = SutraBlocks.atLeast(grammar.level(), "1.4") ? l14().headerActions(m.get(com.ash.drishtiplatform.rachana.model.Effects.ACTIONS))
                        : new EffectsReader(file, problems).actions(m.get(com.ash.drishtiplatform.rachana.model.Effects.ACTIONS));
                if (a != null) {
                    options.put(com.ash.drishtiplatform.rachana.model.Effects.ACTIONS, a);
                }
            }
        }
        if (kind != null) {
            if (SutraBlocks.atLeast(grammar.level(), Drag113.SINCE)) {
                Drag113.options(kind, m, options, pointerRoot);                                    // level 1.13 (SPEC 2.21.9): reorder, reparent, drag, drop
            }
            panelLoadAndSelect(m, kind, nested, options);
            bulkActions(m, kind, options, nested);
            panelIcon(m.get("icon"), options);
            panelLandmark(m.get("landmark"), options);
            panelInteract(m.get(com.ash.drishtiplatform.rachana.model.Interact.KEY), id, m.get("rows"), m.get("wells"), nested, options);
            if (m.get("interacts") != null && analyticOn() && SutraBlocks.atLeast(grammar.level(), com.ash.drishtiplatform.rachana.model.Interact.SINCE)) {
                problem("RCH-2312", "'interacts' is replaced from Rachana " + com.ash.drishtiplatform.rachana.model.Interact.SINCE + " by 'interact': write interact: none on the panel "
                        + "to leave it out of the linking (and interact: filter or highlight at the top of the page to link the others)", m.get("interacts"));
            }
            m.forEach((opt, val) -> {
                if (kind == PanelKind.FLOW && "flow".equals(opt)) {
                    return;                                                   // level 1.10: read with the flow (flowPanel)
                }
                if (!hostPass && genui().foreignKey(opt, val, kind.id())) {
                    return;                                                   // levels 1.11 and 1.12: a key of an element or a code panel
                }
                if (Drag113.KEYS.contains(opt) && SutraBlocks.atLeast(grammar.level(), Drag113.SINCE)) {
                    return;                                                   // level 1.13: read with the gestures (Drag113)
                }
                if (PANEL.contains(opt) || WiringReader.isWiring(opt, val) || on && com.ash.drishtiplatform.rachana.model.Effects.KEY.equals(opt)
                        || actions && com.ash.drishtiplatform.rachana.model.Effects.ACTIONS.equals(opt)) {
                    return;
                }
                if (analyticOn() && "sort".equals(opt) && m.containsKey("wells") && sortByParam(val) && !SutraBlocks.atLeast(grammar.level(), Keys17.SINCE)) {
                    problem("RCH-2008", "a sort by a field parameter ({ by: { param: <control> } }) needs Rachana " + Keys17.SINCE + "; " + grammar.levelWords(Keys17.SINCE), val);
                    return;
                }
                if (analyticOn() && com.ash.drishtiplatform.rachana.analytic.PanelKeys.owns(opt, kind, m.containsKey("wells"))) {   // SPEC 2.14.3
                    com.ash.drishtiplatform.rachana.analytic.PanelKeys.read(opt, val, kind, id, nested, m, options, this::problem);
                    return;
                }
                if (com.ash.drishtiplatform.rachana.analytic.Analytic.PANEL_KEYS.contains(opt) && !kind.accepts(opt) && analyticRefusal("'" + opt + "' on a panel") != null) {
                    refuse(analyticRefusal("'" + opt + "' on a panel"), val);
                    return;
                }
                if ((analyticOn() || SutraBlocks.atLeast(grammar.level(), ChartKeys.SINCE)) && kind == PanelKind.CHART && "type".equals(opt) && val.value() != null
                        && ChartKeys.TYPES.contains(String.valueOf(val.value()))) {   // SPEC 2.14.4 and 2.15.8: combo, funnel, box, calendar
                    options.put(opt, val.value());
                    return;
                }
                if (kind == PanelKind.CHART && "type".equals(opt) && val.value() != null && ChartKeys.TYPES.contains(String.valueOf(val.value()))
                        && !analyticOn() && !SutraBlocks.atLeast(grammar.level(), ChartKeys.SINCE)) {
                    problem("RCH-2008", "the chart type '" + val.value() + "' needs Rachana " + ChartKeys.SINCE + "; " + grammar.levelWords(ChartKeys.SINCE), val);
                    return;
                }
                if (kind == PanelKind.CHART && "type".equals(opt) && val.value() != null
                        && ChartKeys.TYPES.contains(String.valueOf(val.value()))
                        && analyticRefusal("the chart type '" + val.value() + "'") != null) {
                    refuse(analyticRefusal("the chart type '" + val.value() + "'"), val);
                    return;
                }
                if (com.ash.drishtiplatform.rachana.model.Effects.ROW_ACTIONS.equals(opt) && SutraBlocks.atLeast(grammar.level(), "1.4")) {   // SPEC 2.11.10
                    if (nested || inEach) {
                        problem("RCH-2023", nested ? "a panel inside a tab cannot have row-actions; put the table in a panel of its own"
                                : "a panel inside a group with each cannot have row-actions at this level", val);
                    } else {
                        List<Map<String, Object>> rows = l14().rowActions(val, kind.id());
                        if (rows != null) {
                            options.put(opt, rows);
                        }
                    }
                    return;
                }
                if (ChartLast.KEY.equals(opt) && (kind == PanelKind.LINE || kind == PanelKind.AREA) && SutraBlocks.atLeast(grammar.level(), ChartLast.SINCE)) {
                    problem("RCH-2011", "panel '" + id + "': only the dataset chart follows a live table over a window of time; write kind: chart, type: "
                            + kind.id() + " (a " + kind.id() + " panel is drawn from the rows the view holds)", val);                    // level 1.7, SPEC 2.15.8
                    return;
                }
                if (ChartLast.KEY.equals(opt) && kind == PanelKind.CHART && SutraBlocks.atLeast(grammar.level(), ChartLast.SINCE)) {   // level 1.7, SPEC 2.15.8
                    ChartLast.Read r = ChartLast.read(plain(val));
                    r.problems().forEach(why -> problem(why[0], "panel '" + id + "': " + why[1], val));
                    if (r.last() != null) {
                        options.put(opt, r.last().toMap());
                    }
                    return;
                }
                if (Panel.PIVOT.equals(opt) && (kind == PanelKind.LIVE || kind == PanelKind.GRID) && SutraBlocks.atLeast(grammar.level(), "1.7")) {   // level 1.7, SPEC 2.15.8
                    Object v = val.isScalar() ? val.value() : plain(val);
                    GridPivots.problems(v, columns).forEach(why -> problem("RCH-2031", "panel '" + id + "': " + why, val));
                    options.put(opt, v);
                    return;
                }
                if (PanelOptions.ROW_MODEL.equals(opt)) {                                  // level 1.5, SPEC 2.13.3: a grid's row model
                    rowModel(id, kind, m, val, options);
                    return;
                }
                if (kind == PanelKind.CHART && !val.isScalar() && ("split".equals(opt) || ChartLooks.MAPPINGS.contains(opt))) {   // level 1.8, SPEC 2.16.5: the mapping looks, and split written as a mapping
                    if (!SutraBlocks.atLeast(grammar.level(), ChartLooks.SINCE)) {
                        problem("RCH-2008", "option '" + opt + "' written as a mapping needs Rachana " + ChartLooks.SINCE + "; " + grammar.levelWords(ChartLooks.SINCE), val);
                    } else {
                        Object v = plain(val);
                        ChartLooks.read(opt, v).forEach(why -> problem(why[0], "panel '" + id + "': " + why[1], val));
                        options.put(opt, v);
                    }
                    return;
                }
                if (kind == PanelKind.CHART && ChartFmt.takes(opt) && !SutraBlocks.atLeast(grammar.level(), ChartFmt.SINCE) && !val.isScalar() && ChartFmt.uses(plain(val))) {   // level 1.8, SPEC 2.16
                    problem("RCH-2008", "a chart figure written as { field, fmt } needs Rachana " + ChartFmt.SINCE + "; " + grammar.levelWords(ChartFmt.SINCE), val);
                    return;
                }
                if (kind.accepts(opt) && !SutraBlocks.atLeast(grammar.level(), kind.since(opt))) {   // a later level's option of an older kind
                    problem("RCH-2008", "option '" + opt + "' of '" + kind.id() + "' panels needs Rachana " + kind.since(opt) + "; "
                            + grammar.levelWords(kind.since(opt)), val);
                } else if (!kind.accepts(opt)) {
                    problem("RCH-2023", "search".equals(opt) || Panel.PIVOT.equals(opt)
                            ? "option '" + opt + "' applies only to panels that show a table (table, ladder), not '" + kind.id() + "'"
                            : "option '" + opt + "' is not valid for '" + kind.id() + "' panels"
                            + ("rowKey".equals(opt) && kind == PanelKind.TABLE ? " (keyed rows are a grid's: use kind: grid with rowKey)" : ""), val);
                } else if (Panel.PIVOT.equals(opt)) {
                    Object v = val.isScalar() ? val.value() : plain(val);
                    PivotSpec.parse(v, PivotSpec.Mode.PANEL, PivotSpec.fromColumns(columns)).problems()
                            .forEach(why -> problem("RCH-2031", why, val));
                    options.put(opt, v);
                } else if (val.value() != null) {
                    Object v = val.isScalar() ? val.value() : plain(val);
                    PanelOptions.problem(kind, opt, v).ifPresent(why -> problem("RCH-2029", why, val));
                    options.put(opt, v);
                }
            });
            if (kind == PanelKind.FORM) {
                formPanel(id, n, m, options);
            }
            if (kind == PanelKind.FLOW) {
                flowPanel(n, m, nested, options);
            }
            level14Kind(kind, m, options);
            if (kind == PanelKind.CHART && !m.containsKey("wells") && SutraBlocks.atLeast(grammar.level(), ChartKeys.SINCE)) {             // level 1.7, SPEC 2.15.8: the types and keys of a chart
                String type = options.get("type") instanceof String t ? t : "bar";
                ChartKeys.problems(type, options).forEach(why -> problem(why[0], "panel '" + id + "': " + why[2], m.getOrDefault(why[1], m.getOrDefault("type", n))));
            }
            if (kind == PanelKind.MAP && options.containsKey("drill") && options.containsKey("region")) {                               // level 1.8, SPEC 2.16.1: a region map has nothing finer to zoom to
                problem("RCH-2023", "panel '" + id + "': option 'drill' belongs to the world map (a click on a shaded country zooms to it); a map with 'region' already shows one country's regions", m.getOrDefault("drill", n));
            }
            if (GridKeys.grid(kind)) {                                                                                                 // level 1.9, SPEC 2.17: the clearer names
                spellings19(m, GridKeys.PANEL_KEYS, SutraBlocks.atLeast(grammar.level(), GridKeys.SINCE_19), "option");
            }
            if (SutraBlocks.atLeast(grammar.level(), GridKeys.SINCE)) {                                                                // level 1.7, SPEC 2.15.11: the grid's layout words
                GridKeys.problems(kind, options, columns).forEach(why -> problem(why[0], "panel '" + id + "': " + why[2], m.getOrDefault(why[1], n)));
            }
            if (SutraBlocks.atLeast(grammar.level(), Keys17.SINCE)) {                                                                  // level 1.7, SPEC 2.15.9: the report words
                Keys17.problems(kind, options, columns).forEach(why -> problem(why[0], "panel '" + id + "': " + why[2], m.getOrDefault(why[1], n)));
            }
            if (kind == PanelKind.TREE && options.containsKey("toneBy") && !List.of("sunburst", "icicle").contains(String.valueOf(options.get("mode")))) {   // level 1.7, SPEC 2.15.10a: only the modes that draw marks
                problem("RCH-2023", "panel '" + id + "': option 'toneBy' of 'tree' panels colours the marks of the sunburst and icicle modes: write 'mode: sunburst' or 'mode: icicle'", m.getOrDefault("toneBy", n));
            }
            if (kind == PanelKind.PIVOT) {                                                                                             // level 1.7, SPEC 2.15.10: the matrix words
                if (SutraBlocks.atLeast(grammar.level(), MatrixKeys.SINCE)) {
                    MatrixKeys.problems(options).forEach(why -> problem(why[0], "panel '" + id + "': " + why[2], m.getOrDefault(why[1], n)));
                } else {
                    if (options.get("across") instanceof List<?>) {
                        problem("RCH-2008", "option 'across' of 'pivot' panels as a list needs Rachana " + MatrixKeys.SINCE + "; " + grammar.levelWords(MatrixKeys.SINCE), m.get("across"));
                    }
                    if ("none".equals(options.get("agg"))) {
                        problem("RCH-2008", "option 'agg: none' of 'pivot' panels needs Rachana " + MatrixKeys.SINCE + "; " + grammar.levelWords(MatrixKeys.SINCE), m.get("agg"));
                    }
                }
            }
            if (options.containsKey("levels") && (options.containsKey("children") || options.containsKey(Panel.PIVOT))) {
                problem("RCH-2029", "a table with 'levels' drills into its rows level by level; it cannot also have "
                        + (options.containsKey("children") ? "'children' (a tree)" : "Pivot (the pivot screen)"), m.get("levels"));
            }
            levelTotals(m.get("levels"));
            for (String req : kind.required()) {
                if (!m.containsKey(req) && !(analyticOn() && m.containsKey("wells"))) {       // wells supply the rows and the fields
                    problem("RCH-2022", "'" + kind.id() + "' panel '" + id + "' needs option '" + req + "'", n);
                }
            }
        }
        com.ash.drishtiplatform.rachana.model.Wiring wiring = com.ash.drishtiplatform.rachana.model.Wiring.NONE;
        if (m.keySet().stream().anyMatch(k -> WiringReader.isWiring(k, m.get(k)))) {
            if (nested) {
                problem(WiringReader.EVENTS, "a panel inside a tab cannot have source:, emits:, waits: or children: of its own; wire the tabs panel", n);
            } else {
                wiring = wiring().read(m, kind);
            }
        }
        if (kind == PanelKind.ALERT && m.get("code") != null) {                  // level 1.4: an alert's code is the host's code it shows, not a header tag
            options.put("code", text(m.get("code"), null));
        }
        return new Panel(id, kind, text(m.get("title"), null), key, kind == PanelKind.ALERT ? null : text(m.get("code"), null), area, bool(m.get("infer")),
                columns, body, GridKeys.grid(kind) && SutraBlocks.atLeast(grammar.level(), GridKeys.SINCE_19) ? spelled19(options) : options, loc(n), parts, wiring, srcLineOf(n));
    }

    /**
     * A panel's {@code row-model} (level 1.5, SPEC 2.13.3): a word of {@link PanelOptions#ROW_MODELS} on a {@code grid} panel. Below 1.5 it is
     * {@code RCH-2008}; on any other kind (a tree, a table with {@code children}, a live panel) {@code RCH-2011}; a wrong word {@code RCH-2012}.
     */
    private void rowModel(String id, PanelKind kind, Map<String, PNode> m, PNode val, Map<String, Object> options) {
        String key = PanelOptions.ROW_MODEL;
        if (!SutraBlocks.atLeast(grammar.level(), "1.5")) {
            problem("RCH-2008", key + " on panel '" + id + "' needs Rachana 1.5; " + grammar.levelWords("1.5"), val);
        } else if (kind == PanelKind.TREE || kind == PanelKind.TABLE && m.containsKey("children")) {
            problem("RCH-2011", "panel '" + id + "': a tree keeps plain rows; " + key + " is a key of grid panels only (remove it)", val);
        } else if (kind == PanelKind.LIVE) {
            problem("RCH-2011", "panel '" + id + "': a live panel keeps a window of its table; " + key + " is a key of grid panels only (remove it)", val);
        } else if (kind != PanelKind.GRID) {
            problem("RCH-2011", "panel '" + id + "': " + key + " is not a key of '" + kind.id() + "' panels; it is a key of grid panels only (remove it)", val);
        } else if (val.value() instanceof String w && PanelOptions.ROW_MODELS.contains(w)) {
            options.put(key, w);
        } else if (val.value() instanceof String w && ("server".equals(w) || "window".equals(w))) {
            problem("RCH-2012", key + " is columnar, client or auto. Rows held by the server come from the data entry (mode: server); a live table from live:", val);
        } else {
            problem("RCH-2012", key + " is columnar, client or auto, not '" + val.text() + "'", val);
        }
    }

    /** The ones of a panel's {@code load} and {@code select} keys (level 1.3): {@code load: visible}, {@code select: multi}. */
    private void panelLoadAndSelect(Map<String, PNode> m, PanelKind kind, boolean nested, Map<String, Object> options) {
        for (String key : List.of("load", "select")) {
            PNode v = m.get(key);
            if (v == null) {
                continue;
            }
            if (!SutraBlocks.atLeast(grammar.level(), "1.3")) {
                problem("RCH-2008", "'" + key + "' on a panel needs Rachana 1.3; " + grammar.levelWords("1.3"), v);
                continue;
            }
            String word = "load".equals(key) ? "visible" : "multi";
            if (!(v.value() instanceof String t) || !word.equals(t)) {
                problem("RCH-2029", "option '" + key + "' of a panel is '" + word + "', not '" + v.text() + "'", v);
            } else if (nested) {
                problem("RCH-2023", "a panel inside a tab cannot have '" + key + "'; put it on the tabs panel's own panel list", v);
            } else if ("select".equals(key) && kind != PanelKind.TABLE && kind != PanelKind.GRID && kind != PanelKind.LIVE) {
                problem("RCH-2023", "'select: multi' applies to table, grid and live panels, not '" + kind.id() + "'", v);
            } else {
                options.put(key, word);
            }
        }
    }

    /** A bulk action (level 1.3) acts on a selection: its panel says {@code select: multi}, and the level is 1.3. */
    private void bulkActions(Map<String, PNode> m, PanelKind kind, Map<String, Object> options, boolean nested) {
        PNode actions = m.get(com.ash.drishtiplatform.rachana.model.Effects.ACTIONS);
        if (actions == null || !actions.isList() || nested) {
            return;
        }
        for (PNode a : actions.list()) {
            PNode bulk = a.isMap() ? a.map().get("bulk") : null;
            if (bulk == null || !Boolean.TRUE.equals(bulk.value())) {
                continue;
            }
            if (!SutraBlocks.atLeast(grammar.level(), "1.3")) {
                problem("RCH-2008", "'bulk' on an action needs Rachana 1.3; " + grammar.levelWords("1.3"), bulk);
            } else if (!"multi".equals(options.get("select")) && !"multi".equals(m.get("select") == null ? null : m.get("select").value())) {
                problem("RCH-2023", "a bulk action needs 'select: multi' on its panel", bulk);
            }
        }
    }

    /**
     * A flow panel (level 1.10, SPEC 2.18.5): its {@code flow:} read by {@link FlowReader} and its form by the form's grammar; kept as
     * {@link FlowReader#OPTION} and, for the form's view, as the panel's {@code form}. A flow is a panel of the screen or of an overlay.
     */
    private void flowPanel(PNode n, Map<String, PNode> m, boolean nested, Map<String, Object> options) {
        if (nested || inEach) {
            problem("RCH-2023", "a flow is a panel of the screen or of an overlay, not of a tab, a group with each or another step", m.get("kind"));
            return;
        }
        PNode flow = m.get("flow");
        if (appPage == null || flow == null) {
            return;                                                         // below 1.10 the kind is refused; without flow: RCH-2022
        }
        if (!Forms110.check(flow, PanelKind.FLOW, m, true, grammar::levelWords, this::problemAtNode)
                || !Forms113.check(flow, PanelKind.FLOW, grammar.level(), grammar::levelWords, this::problemAtNode)) {
            return;
        }
        FlowReader.Flow f = FlowReader.read(appPage, n, flow, p -> placed("the panels of a flow step", () -> panel(p, false)), new EffectsReader(file, problems).level14(true));
        if (f == null) {
            return;
        }
        List<String> why = com.ash.drishtiplatform.rachana.el.FormRules.withLists(com.ash.drishtiplatform.rachana.model.AppKeys113.at(grammar.level()),
                () -> com.ash.drishtiplatform.rachana.model.Form.problems(com.ash.drishtiplatform.rachana.model.Form.strip110(f.form(), false), true, true, true));
        why.forEach(w -> problem("RCH-2058", w, flow));
        if (why.isEmpty()) {
            options.put(FlowReader.OPTION, f);
            options.put(com.ash.drishtiplatform.rachana.model.Form.KEY, f.form());
        }
    }

    /**
     * A standalone form panel (level 1.2): its {@code form:} is required and is the panel itself (no {@code edit}, no {@code new});
     * {@code initial} maps a field of the form to an expression (its starting value); the button labels are text.
     */
    private void formPanel(String id, PNode n, Map<String, PNode> m, Map<String, Object> options) {
        PNode form = m.get(com.ash.drishtiplatform.rachana.model.Form.KEY);
        if (form == null) {
            problem("RCH-2022", "'form' panel '" + id + "' needs option 'form' (its fields)", n);
            return;
        }
        if (!(options.get(com.ash.drishtiplatform.rachana.model.Form.KEY) instanceof Map<?, ?> f)) {
            return;                                                      // reported with the form
        }
        for (Map.Entry<String, PNode> e : form.isMap() ? form.map().entrySet() : Map.<String, PNode>of().entrySet()) {
            if (List.of("edit", "new", "new-label", "key").contains(e.getKey())) {
                problem("RCH-2058", "a form panel's form is the panel itself: it takes no '" + e.getKey() + "' (that edits a table's rows)", e.getValue());
            }
        }
        Set<String> fields = new LinkedHashSet<>();
        if (f.get("fields") instanceof List<?> l) {
            l.forEach(x -> {
                if (x instanceof Map<?, ?> fm && fm.get("id") != null) {
                    fields.add(String.valueOf(fm.get("id")));
                }
            });
        }
        Set<String> secrets = new LinkedHashSet<>();                      // level 1.4 (SPEC 2.11.13): a password goes to the host only
        if (f.get("fields") instanceof List<?> l) {
            l.forEach(x -> {
                if (x instanceof Map<?, ?> fm && "password".equals(fm.get("type")) && fm.get("id") != null) {
                    secrets.add(String.valueOf(fm.get("id")));
                }
            });
        }
        if (!secrets.isEmpty() && options.get(com.ash.drishtiplatform.rachana.model.Effects.KEY) instanceof Map<?, ?> on) {
            on.values().forEach(list -> {
                if (list instanceof List<?> effects) {
                    for (Object e : effects) {
                        if (e instanceof Map<?, ?> em && !"host".equals(em.get("do")) && reads(em, secrets)
                                && !(appPage != null && appPage.at113 && appPage.member() && !Secrets113.LEVEL_14_RULE.contains(em.get("do") == null ? "set" : String.valueOf(em.get("do"))))) {
                            problem("RCH-2058", "a password is handed to the host only (host: ..., with: { secret: event.<field> }); "
                                    + (em.get("do") == null ? "set" : em.get("do")) + " may not read it", m.get(com.ash.drishtiplatform.rachana.model.Effects.KEY));
                        }
                    }
                }
            });
        }
        PNode initial = m.get("initial");
        if (initial != null && initial.isMap()) {
            for (String sec : secrets) {
                if (initial.map().containsKey(sec)) {
                    problem("RCH-2058", "field " + sec + " is a password: it has no initial value (it is never written into a view)", initial.map().get(sec));
                }
            }
        }
        if (initial != null) {
            if (!initial.isMap()) {
                problem("RCH-2029", "initial maps a field of the form to the expression of its starting value ({ qty: state.qty })", initial);
                options.remove("initial");
                return;
            }
            Map<String, Object> exprs = new LinkedHashMap<>();
            for (Map.Entry<String, PNode> e : initial.map().entrySet()) {
                String x = EffectsReader.expression(e.getValue());
                if (!fields.contains(e.getKey())) {
                    problem("RCH-2029", "initial names '" + e.getKey() + "', which is not a field of the form (" + String.join(", ", new java.util.TreeSet<>(fields)) + ")", e.getValue());
                } else if (x == null) {
                    problem("RCH-2029", "initial." + e.getKey() + " is an expression or a literal", e.getValue());
                } else {
                    exprs.put(e.getKey(), x);
                }
            }
            options.put("initial", exprs);
        }
        for (String label : List.of("submitLabel", "cancelLabel")) {
            if (m.get(label) != null && (m.get(label).isMap() || m.get(label).isList())) {
                problem("RCH-2029", label + " is the button's text", m.get(label));
            }
        }
    }


    // ---- language level 1.4 (SPEC 2.11, part B): page:, overlays:, host kinds ----------------------------------------------------

    /** Whether an effect reads one of {@code fields} of the event ({@code event.<field>} or the whole {@code event}). */
    private static boolean reads(Map<?, ?> effect, Set<String> fields) {
        for (Object v : effect.values()) {
            String path = com.ash.drishtiplatform.rachana.model.Effects.eventPath(v);
            if (path != null && (path.isEmpty() || fields.contains(path.split("\\.")[0]))) {
                return true;
            }
            if (v instanceof String t && fields.stream().anyMatch(x -> t.contains("event." + x))) {
                return true;
            }
        }
        return false;
    }

    private boolean l14on() {
        return SutraBlocks.atLeast(grammar.level(), "1.4");
    }

    private PageReader pageReader;

    private PageReader pages() {
        if (pageReader == null) {
            pageReader = new PageReader(file, problems, l14());
        }
        return pageReader;
    }

    /**
     * The {@code page:} block and the {@code overlays:} of a Sutra of level 1.4 (kept under {@link Sutra#PAGE}, {@link Sutra#OVERLAYS}): the
     * overlays' panels read as the screen's (ids unique among them all), their effects and the head tools' checked against the state, and
     * every {@code open} and {@code close} checked against the overlays ({@code RCH-2132}).
     */
    private void pageAndOverlays(Map<String, PNode> m, PNode root, List<PNode> own, Set<String> ids, List<com.ash.drishtiplatform.rachana.model.StateEntry> state,
            EffectsReader effects, Map<String, Object> extensions) {
        if (!l14on()) {
            return;
        }
        com.ash.drishtiplatform.rachana.model.Page page = m.containsKey("page") ? pages().page(m.get("page")) : null;
        if (page != null) {
            List<List<Map<String, Object>>> lists = new ArrayList<>();
            for (Map<String, Object> t : page.tools()) {
                if (t.get("menu") instanceof List<?> menu) {
                    menu.forEach(a -> lists.add(com.ash.drishtiplatform.rachana.model.Effects.effectsOf(cast(a))));
                } else {
                    lists.add(com.ash.drishtiplatform.rachana.model.Effects.effectsOf(t));
                }
            }
            effects.checkLists("a head tool of the page", lists, state, loc(m.get("page")));
            extensions.put(Sutra.PAGE, page);
        }
        if (m.containsKey("submit")) {                          // SPEC 2.11.22: the button that applies the controls
            List<Map<String, Object>> groups = submitGroups(m.get("submit"), m.get("controls"));
            if (groups != null) {
                extensions.put(Sutra.SUBMIT, groups);
            }
        }
        List<com.ash.drishtiplatform.rachana.model.Overlay> overlays = List.of();
        if (m.containsKey("overlays")) {
            overlays = pages().overlays(m.get("overlays"), list -> {
                List<Panel> out = new ArrayList<>();
                for (PNode n : listOf(list, "panels")) {
                    Panel p = placed("an overlay", () -> panel(n, false));
                    if (p != null) {
                        out.add(p);
                    }
                }
                return out;
            }, ids, (id, on) -> new EffectsReader(file, problems).level14(true).lists(on, com.ash.drishtiplatform.rachana.model.Overlay.TRIGGERS, false, "overlay '" + id + "'"));
            for (com.ash.drishtiplatform.rachana.model.Overlay o : overlays) {
                effects.check(o.panels(), state);
                effects.checkLists("overlay '" + o.id() + "'", new ArrayList<>(o.on().values()), state, loc(m.get("overlays").map().get(o.id())));
            }
            if (!overlays.isEmpty()) {
                extensions.put(Sutra.OVERLAYS, List.copyOf(overlays));
            }
        }
        Set<String> names = new LinkedHashSet<>();
        if (m.get("overlays") != null && m.get("overlays").isMap()) {
            names.addAll(m.get("overlays").map().keySet());
        }
        List<PNode> roots = new ArrayList<>(own);
        for (String k : List.of("controls", "page")) {
            if (m.get(k) != null) {
                roots.add(m.get(k));
            }
        }
        pages().checkOpens(List.of(new PNode(roots, root.line(), root.column())), names, m.get("overlays"));
    }

    /** True while the common keys of a host kind's panel are read as a panel of kind {@code host}. */
    private boolean hostPass;

    /** The root of the Sutra being read; where the panels being read sit when it is not the page or a group ({@code an overlay}), else null. */
    private PNode sutraRoot;
    private String genuiPlace;
    private GenuiPanels genui;

    private <T> T placed(String where, java.util.function.Supplier<T> read) {
        String outer = genuiPlace;
        genuiPlace = where;
        try {
            return read.get();
        } finally {
            genuiPlace = outer;
        }
    }

    /** The panels of levels 1.11 and 1.12 of this Sutra (made on first use). */
    private GenuiPanels genui() {
        if (genui == null) {
            genui = new GenuiPanels(new GenuiHost(), grammar);
        }
        return genui;
    }

    /** What the element and code panels read of the Sutra being read. */
    private final class GenuiHost implements ElementPanels.Host {
        public void problem(String code, String message, PNode at) {
            problemAtNode(code, message, at);
        }

        public int problems() {
            return problems.size();
        }

        public Panel frame(PNode rest) {
            hostPass = true;
            try {
                return panel(rest, false);
            } finally {
                hostPass = false;
            }
        }

        public List<com.ash.drishtiplatform.rachana.model.DataEntry> data() {
            return dataEntries == null ? List.of() : dataEntries;
        }

        public Map<String, String> states() {
            Map<String, String> out = new LinkedHashMap<>();
            PNode st = sutraRoot == null ? null : sutraRoot.map().get("state");
            if (st != null && st.isMap()) {
                st.map().forEach((id, v) -> out.put(id, v.isMap() && v.map().get("type") != null ? v.map().get("type").text() : "text"));
            }
            return out;
        }

        public Map<String, String> appStates() {
            if (appPage == null || appPage.app == null) {
                return null;
            }
            Map<String, String> out = new LinkedHashMap<>();
            if (appPage.app.state() != null) {
                appPage.app.state().forEach((id, st) -> out.put(id, st.type()));
            }
            return out;
        }

        public EffectsReader effects() {
            return new EffectsReader(file, problems).level14(true);
        }

        public String pointer(PNode n) {
            return SutraBuilder.this.pointer(n);
        }

        public boolean member() {
            return appPage != null && appPage.member();
        }

        public com.ash.drishtiplatform.rachana.app.AppDocument app() {
            return appPage == null ? null : appPage.app;
        }

        public com.ash.drishtiplatform.rachana.app.ActionContracts actions() {
            return grammar.actions();
        }

        public PNode dataNode() {
            return sutraRoot == null ? null : sutraRoot.map().get(com.ash.drishtiplatform.rachana.model.DataEntry.KEY);
        }
    }

    /**
     * A panel of a host kind (SPEC 2.11.14): its manifest's options checked and kept as written ({@link com.ash.drishtiplatform.rachana.model.Effects#HOST_OPTIONS}),
     * its {@code alt} and its {@code on:} (the manifest's events), and the common keys of a panel read as for any panel.
     */
    private Panel hostPanel(PNode n, com.ash.drishtiplatform.rachana.model.HostKind host, boolean nested) {
        Map<String, PNode> m = n.map();
        if (!l14on()) {
            problem("RCH-2008", "'" + host.kind() + "' panels need Rachana 1.4; " + grammar.levelWords("1.4"), m.get("kind"));
            return null;
        }
        if (nested || inEach) {
            problem("RCH-2023", "a '" + host.kind() + "' panel is a panel of the screen, not of a " + (nested ? "tab" : "group with each"), m.get("kind"));
            return null;
        }
        int before = problems.size();
        Map<String, PNode> rest = new LinkedHashMap<>();
        Map<String, Object> written = new LinkedHashMap<>();
        for (Map.Entry<String, PNode> e : m.entrySet()) {
            String k = e.getKey();
            PNode v = e.getValue();
            com.ash.drishtiplatform.rachana.model.HostKind.Option o = host.options().get(k);
            if (o != null) {
                Object value = hostValue(host, k, o, v);
                if (value != null) {
                    written.put(k, value);
                }
            } else if ("kind".equals(k)) {
                rest.put(k, new PNode("host", v.line(), v.column()));
            } else if (!"alt".equals(k) && !com.ash.drishtiplatform.rachana.model.Effects.KEY.equals(k)) {
                if (!PANEL.contains(k) && !Panel.WHEN.equals(k) && !(analyticOn() && com.ash.drishtiplatform.rachana.analytic.PanelKeys.owns(k, PanelKind.HOST, m.containsKey("wells")))) {
                    problem("RCH-2011", "unknown key '" + k + "' in a '" + host.kind() + "' panel; it takes " + String.join(", ", host.options().keySet())
                            + (host.options().isEmpty() ? "" : ", ") + "alt, on and the keys of every panel", v);
                } else {
                    rest.put(k, v);
                }
            }
        }
        host.options().forEach((k, o) -> {
            if (o.required() && !m.containsKey(k)) {
                problem("RCH-2022", "'" + host.kind() + "' panel '" + (m.get("id") == null ? "" : m.get("id").text()) + "' needs option '" + k + "'", n);
            }
        });
        PNode alt = m.get("alt");
        if (alt != null && (!alt.isScalar() || alt.text() == null)) {
            problem("RCH-2012", "alt is a template: the words shown where the component is not drawn", alt);
        }
        Map<String, List<Map<String, Object>>> on = null;
        if (m.get(com.ash.drishtiplatform.rachana.model.Effects.KEY) != null) {
            on = new EffectsReader(file, problems).level14(true).lists(m.get(com.ash.drishtiplatform.rachana.model.Effects.KEY), host.events(), true, "a '" + host.kind() + "' panel");
        }
        hostPass = true;
        Panel base;
        try {
            base = panel(new PNode(rest, n.line(), n.column()), false);
        } finally {
            hostPass = false;
        }
        if (base == null || problems.size() > before) {
            return null;
        }
        Map<String, Object> o = new LinkedHashMap<>(base.options());
        o.put(com.ash.drishtiplatform.rachana.model.Effects.HOST_KIND, host);
        o.put(com.ash.drishtiplatform.rachana.model.Effects.HOST_OPTIONS, java.util.Collections.unmodifiableMap(written));
        o.put("alt", alt != null ? alt.text() : host.alt());
        if (on != null && !on.isEmpty()) {
            o.put(com.ash.drishtiplatform.rachana.model.Effects.HOST_ON, Ordered.copy(on));
        }
        return new Panel(base.id(), base.kind(), base.title(), base.key(), base.code(), base.area(), base.infer(), base.columns(), base.body(), o, base.location(),
                base.parts(), base.wiring(), base.srcLine());
    }

    /** A host kind's option as written, checked against its type ({@code RCH-2029}); null when it has a problem (reported). */
    private Object hostValue(com.ash.drishtiplatform.rachana.model.HostKind host, String name, com.ash.drishtiplatform.rachana.model.HostKind.Option o, PNode v) {
        String where = "option '" + name + "' of '" + host.kind() + "' panels";
        Object out = switch (o.type()) {
            case "text" -> v.isScalar() && v.text() != null && !(v.value() instanceof Boolean) ? v.text() : null;
            case "integer" -> v.value() instanceof Long l ? l : null;
            case "number" -> v.value() instanceof Number x && !(v.value() instanceof Boolean) ? x : null;
            case "boolean" -> v.value() instanceof Boolean b ? b : null;
            case "list" -> v.isList() && v.list().stream().allMatch(x -> x.isScalar() && x.text() != null)
                    ? List.copyOf(v.list().stream().map(PNode::text).toList()) : null;
            case "expression" -> EffectsReader.expression(v);
            default -> v.isScalar() && v.text() != null ? v.text() : null;          // template
        };
        if (out == null) {
            problem("RCH-2029", where + " is " + switch (o.type()) {
                case "integer" -> "a whole number";
                case "expression" -> "an expression";
                case "template" -> "a template";
                case "list" -> "a list of text";
                default -> "a " + o.type();
            }, v);
            return null;
        }
        if (out instanceof String t && "text".equals(o.type()) && !o.values().isEmpty() && !o.values().contains(t)) {
            problem("RCH-2029", where + " must be one of " + String.join(", ", o.values()) + ", not '" + t + "'", v);
            return null;
        }
        java.math.BigDecimal bx = out instanceof Number n ? new java.math.BigDecimal(n.toString()) : null;
        if (bx != null && (o.min() != null && bx.compareTo(o.min()) < 0 || o.max() != null && bx.compareTo(o.max()) > 0)) {
            problem("RCH-2029", where + " is from " + (o.min() == null ? "any" : num(o.min()))
                    + " to " + (o.max() == null ? "any" : num(o.max())) + ", not " + v.text(), v);
            return null;
        }
        return out;
    }

    private static String num(java.math.BigDecimal d) {
        return d.stripTrailingZeros().toPlainString();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> cast(Object o) {
        return (Map<String, Object>) o;
    }

    // ---- language level 1.4 (SPEC 2.11, part A) ---------------------------------------------------------------------------------

    /** The keys of a column below level 1.4 (no {@code sub}). */
    private static final Set<String> COLUMN_13 = Ordered.set("label", "bind", "fmt", "tone", "total", "link");

    /** Whether the panel being read is inside a group with {@code each} (SPEC 2.11.3: some keys are refused there). */
    private boolean inEach;
    /** How many groups the panel being read is inside. */
    private int groupDepth;
    private Level14Reader level14Reader;

    private Level14Reader l14() {
        if (level14Reader == null) {
            level14Reader = new Level14Reader(file, problems);
            level14Reader.levelWords = grammar::levelWords;
        }
        return level14Reader;
    }

    /**
     * A column's {@code link} written as a route link (SPEC 2.11.8, level 1.4): {@code link: { route, args?, target?, anchor? }} on a table's or
     * a ladder's column, the text opening that page of the host; null for none ({@code link: true} stays the entity link, and below 1.4 any
     * other value is as it was).
     */
    private Map<String, Object> columnRoute(PNode link, PanelKind kind) {
        if (link == null || !link.isMap() || !SutraBlocks.atLeast(grammar.level(), "1.4")) {
            return null;
        }
        if (kind != PanelKind.TABLE && kind != PanelKind.LADDER) {
            problem("RCH-2138", "a route link is the link of a table's or a ladder's cell; a '" + (kind == null ? "?" : kind.id()) + "' column takes none", link);
            return null;
        }
        return l14().routeLink(link);
    }

    /** A column's {@code sub} (SPEC 2.11.11): the template of its second line, on a table's or a ladder's column; null for none. */
    /** Whether a panel's {@code sort} names a field parameter ({@code by: { param }}), in one item or a list of them. */
    private static boolean sortByParam(PNode val) {
        for (PNode i : val.isList() ? val.list() : List.of(val)) {
            if (i.isMap() && i.map().get("by") != null && i.map().get("by").isMap()) {
                return true;
            }
        }
        return false;
    }

    /** A column's {@code bar} or {@code heat} (level 1.7): true or false. */
    private boolean columnFlag(PNode n, String key) {
        if (n == null) {
            return false;
        }
        if (!(n.value() instanceof Boolean b)) {
            problem("RCH-2012", "a column's " + key + " is true or false", n);
            return false;
        }
        return b;
    }

    /** The plain layout words of a grid or live column (level 1.7, SPEC 2.15.11), read and checked. */
    private GridWords gridWords(PNode c) {
        Map<String, Object> raw = new LinkedHashMap<>();
        List<String> keys = new ArrayList<>(GridKeys.COLUMN_KEYS);
        keys.addAll(GridKeys.COLUMN_KEYS_19);
        for (String k : keys) {
            if (c.map().get(k) != null && c.map().get(k).isScalar()) {
                raw.put(k, c.map().get(k).value());
            } else if (c.map().get(k) != null) {
                problem("RCH-2029", "a column's " + k + " is a single value, not a list or a mapping", c.map().get(k));
            }
        }
        for (String[] why : GridKeys.columnProblems(raw)) {
            String key = why[1].replaceFirst("^a column's (\\w+).*$", "$1");
            problem(why[0], why[1], c.map().getOrDefault(key, c));
        }
        return GridKeys.read(raw, SutraBlocks.atLeast(grammar.level(), GridKeys.SINCE_19));
    }

    /**
     * Level 1.9 (SPEC 2.17): a key written in both its spellings is {@code RCH-2050}; at 1.9 or later an earlier spelling is the warning
     * {@code RCH-2049} naming the new key (it still works, at every level).
     */
    private void spellings19(Map<String, PNode> written, List<String> olds, boolean l19, String what) {
        for (String old : olds) {
            String now = GridKeys.RENAMED_19.get(old);
            if (now == null || !written.containsKey(old)) {
                continue;
            }
            if (written.containsKey(now)) {
                problem("RCH-2050", what + " '" + now + "' and its earlier spelling '" + old + "' are both written: keep '" + now + "'", written.get(old));
            } else if (l19) {
                PNode at = written.get(old);
                spellingAdvisories.add(new SutraProblem("RCH-2049", what + " '" + old + "' is the earlier spelling of '" + now + "' (Rachana 1.9): write '" + now + "'",
                        new SourceLocation(file, at.line(), at.column())));
            }
        }
    }

    /** At level 1.9 or later, the panel options of a grid written in an earlier spelling, moved to the key of 1.9 in place (the view carries the names of 1.9). */
    private static Map<String, Object> spelled19(Map<String, Object> options) {
        if (GridKeys.RENAMED_19.keySet().stream().noneMatch(options::containsKey)) {
            return options;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        options.forEach((k, v) -> out.putIfAbsent(GridKeys.PANEL_KEYS.contains(k) ? GridKeys.spelled(k, true) : k, v));
        return out;
    }

    /** A column's {@code icon} (level 1.7): an expression written as text. */
    private String columnWord(PNode n, String key, String what) {
        if (n == null) {
            return null;
        }
        if (n.text() == null || !n.isScalar() || n.text().isBlank()) {
            problem("RCH-2012", "a column's " + key + " is " + what, n);
            return null;
        }
        return n.text();
    }

    private String columnSub(PNode sub, PanelKind kind) {
        if (sub == null || !SutraBlocks.atLeast(grammar.level(), "1.4")) {
            return null;                                                 // below 1.4: an unknown key (reported with the column's keys)
        }
        if (kind != PanelKind.TABLE && kind != PanelKind.LADDER) {
            problem("RCH-2138", "'sub' is the second line of a table's or a ladder's cell; a '" + (kind == null ? "?" : kind.id()) + "' column takes none", sub);
            return null;
        }
        if (sub.text() == null || !sub.isScalar()) {
            problem("RCH-2012", "a column's sub is a template ({ sub: \"${@.email}\" })", sub);
            return null;
        }
        return sub.text();
    }

    /** The most submit buttons a Sutra's controls have. */
    private static final int MAX_SUBMITS = 6;

    /**
     * {@code submit} (SPEC 2.11.22): {@code { label }}, one button for every control, or a list of {@code { label, controls: [ids] }}, one button for
     * each group of controls. Each entry as the view carries it ({@code label}, a template; {@code controls}, absent: every control), or null when
     * there is a problem (reported); it needs controls to apply, and a control belongs to one button at most.
     */
    private List<Map<String, Object>> submitGroups(PNode submit, PNode controls) {
        List<String> declared = new ArrayList<>();
        if (controls != null && controls.isList()) {
            for (PNode c : controls.list()) {
                if (c.isMap() && c.map().get("id") != null && c.map().get("id").text() != null) {
                    declared.add(c.map().get("id").text());
                }
            }
        }
        if (declared.isEmpty()) {
            problem("RCH-2034", "'submit' applies the Sutra's controls, and it declares none", submit);
            return null;
        }
        boolean one = submit.isMap();
        if (!one && !submit.isList()) {
            problem("RCH-2012", "'submit' is { label: \"...\" } or a list of { label, controls: [ids] }: the words of the button that applies the controls", submit);
            return null;
        }
        List<PNode> entries = one ? List.of(submit) : submit.list();
        if (entries.isEmpty() || entries.size() > MAX_SUBMITS) {
            problem("RCH-2012", "'submit' lists 1 to " + MAX_SUBMITS + " buttons, found " + entries.size(), submit);
            return null;
        }
        List<Map<String, Object>> out = new ArrayList<>();
        Set<String> taken = new LinkedHashSet<>();
        boolean ok = true;
        for (PNode e : entries) {
            if (!e.isMap()) {
                problem("RCH-2012", "a submit button is { label: \"...\", controls: [ids] }", e);
                ok = false;
                continue;
            }
            for (Map.Entry<String, PNode> k : e.map().entrySet()) {
                if (!k.getKey().equals("label") && !(k.getKey().equals("controls") && !one)) {
                    problem("RCH-2011", "unknown key '" + k.getKey() + "' in submit; it takes label" + (one ? "" : ", controls"), k.getValue());
                    ok = false;
                }
            }
            PNode label = e.map().get("label");
            if (label == null || !label.isScalar() || label.text() == null || label.text().isBlank() || label.text().length() > 60) {
                problem("RCH-2029", "the submit button needs a label: its words, a template of 1 to 60 characters", label == null ? e : label);
                ok = false;
            }
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("label", label == null ? null : label.text());
            if (!one) {
                PNode ids = e.map().get("controls");
                if (ids == null || !ids.isList() || ids.list().isEmpty()) {
                    problem("RCH-2012", "a submit button of a list names the controls it applies: controls: [id, ...]", ids == null ? e : ids);
                    ok = false;
                } else {
                    List<String> names = new ArrayList<>();
                    for (PNode id : ids.list()) {
                        String name = id.isScalar() ? id.text() : null;
                        if (name == null || !declared.contains(name)) {
                            problem("RCH-2034", "a submit button names '" + name + "', a control the Sutra does not declare", id);
                            ok = false;
                        } else if (!taken.add(name)) {
                            problem("RCH-2034", "control '" + name + "' has two submit buttons; it belongs to one", id);
                            ok = false;
                        } else {
                            names.add(name);
                        }
                    }
                    entry.put("controls", List.copyOf(names));
                }
            }
            out.add(entry);
        }
        return ok ? List.copyOf(out) : null;
    }

    /** The roles of a panel's {@code landmark} (SPEC 2.11.22). */
    static final List<String> LANDMARK_ROLES = List.of("navigation", "region", "form", "search");

    /** A panel's {@code landmark: {role, label}} (SPEC 2.11.22): a named region of the page; kept with its options, the label a template. */
    private void panelLandmark(PNode landmark, Map<String, Object> options) {
        if (landmark == null) {
            return;
        }
        if (!SutraBlocks.atLeast(grammar.level(), "1.4")) {
            problem("RCH-2008", "'landmark' on a panel needs Rachana 1.4; " + grammar.levelWords("1.4"), landmark);
            return;
        }
        if (!landmark.isMap()) {
            problem("RCH-2012", "a landmark is { role: navigation|region|form|search, label: \"...\" }", landmark);
            return;
        }
        Map<String, PNode> lm = landmark.map();
        boolean ok = true;
        for (Map.Entry<String, PNode> e : lm.entrySet()) {
            if (!e.getKey().equals("role") && !e.getKey().equals("label")) {
                problem("RCH-2011", "unknown key '" + e.getKey() + "' in a landmark; it takes role, label", e.getValue());
                ok = false;
            }
        }
        PNode role = lm.get("role");
        PNode label = lm.get("label");
        if (role == null || !role.isScalar() || !LANDMARK_ROLES.contains(role.text())) {
            problem("RCH-2029", "the role of a landmark must be one of " + String.join(", ", LANDMARK_ROLES)
                    + (role == null ? "" : ", not '" + role.text() + "'"), role == null ? landmark : role);
            ok = false;
        }
        if (label == null || !label.isScalar() || label.text() == null || label.text().isBlank() || label.text().length() > 200) {
            problem("RCH-2029", "a landmark needs a label: its accessible name, a template of 1 to 200 characters", label == null ? landmark : label);
            ok = false;
        }
        if (ok) {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("role", role.text());
            out.put("label", label.text());
            options.put("landmark", out);
        }
    }

    /** The entries of {@code data:} of the Sutra being read (empty below level 1.1). */
    private List<com.ash.drishtiplatform.rachana.model.DataEntry> dataEntries = List.of();

    /** The node of each panel's own {@code interact} (by panel id), for the problems the pass finds once the whole page is known. */
    private final Map<String, PNode> interactNodes = new LinkedHashMap<>();

    /**
     * A panel's {@code interact} (level 1.7, SPEC 2.15): {@code none}, or {@code {brush, by, group, as, to}}; kept with its options for {@link #interactPass}.
     * Below 1.7 it is {@code RCH-2008}; on a panel inside a tab {@code RCH-2012}; a {@code by} naming a field the panel's rows lack {@code RCH-2029}.
     */
    private void panelInteract(PNode interact, String id, PNode rows, PNode wells, boolean nested, Map<String, Object> options) {
        if (interact == null) {
            return;
        }
        if (!SutraBlocks.atLeast(grammar.level(), com.ash.drishtiplatform.rachana.model.Interact.SINCE)) {
            problem("RCH-2008", "'interact' on a panel needs Rachana " + com.ash.drishtiplatform.rachana.model.Interact.SINCE + "; "
                    + grammar.levelWords(com.ash.drishtiplatform.rachana.model.Interact.SINCE), interact);
            return;
        }
        if (nested) {
            problem("RCH-2012", "a panel inside a tab cannot have interact of its own: put it on the tabs panel", interact);
            return;
        }
        Object read = InteractReader.panel(interact, id, InteractReader.fields(rows == null ? null : rows.text(), dataEntries, wells), this::problem);
        if (read != null) {
            options.put(com.ash.drishtiplatform.rachana.model.Interact.KEY, read);
            interactNodes.put(id, interact);
        }
    }

    /**
     * Linked brushing and the page clock (level 1.7, SPEC 2.15). The one resolver of the Sutra: the panel's own {@code interact} (kept by
     * {@link #panelInteract}) and the word of its page ({@code interact: filter} or {@code highlight} at the top of the Sutra, or of a page of the
     * analytic profile) become the one resolved mapping {@code {as, brush?, by?, group?, to?, combine?}} of the panel's options ({@code {as: none}} for
     * {@code none} on a linked page). Linking is opt-in per page: a page that does not say {@code filter} or {@code highlight} links nothing, and a panel
     * mapping on it is {@code RCH-2012}. {@code combine: single} is written only when the Sutra says {@code selection: single}. A panel that reads
     * {@code $.<entry>} of an entry with {@code as-of} keeps its clock, and a panel that carries either names its base entry. A Sutra that writes none
     * of these gets its panels back untouched. {@link com.ash.drishtiplatform.rachana.analytic.InteractLinks} reads the result for the query slots.
     */
    private void interactPass(List<Panel> panels, String document, com.ash.drishtiplatform.rachana.analytic.AnalyticPages pages, boolean single) {
        Set<String> all = new LinkedHashSet<>();
        collectIds(panels, all);
        interactCheck(panels, all, document, pages);
        panels.replaceAll(p -> {
            com.ash.drishtiplatform.rachana.analytic.AnalyticPages.Page own = pages == null ? null : pages.pageOf(p.id());   // a page of the analytic profile says its own
            return interacted(p, own != null && own.interact() != null ? own.interact() : document, single);
        });
    }

    private static void collectIds(List<Panel> panels, Set<String> out) {
        for (Panel p : panels) {
            out.add(p.id());
            collectIds(p.parts(), out);
        }
    }

    /** The problems that need the page's word and every panel id: a mapping on a page that is not linked (R3) and a {@code to} that names no panel. */
    private void interactCheck(List<Panel> panels, Set<String> all, String document, com.ash.drishtiplatform.rachana.analytic.AnalyticPages pages) {
        for (Panel p : panels) {
            com.ash.drishtiplatform.rachana.analytic.AnalyticPages.Page own = pages == null ? null : pages.pageOf(p.id());
            String page = own != null && own.interact() != null ? own.interact() : document;
            interactCheck(p, all, page);
        }
    }

    private void interactCheck(Panel p, Set<String> all, String page) {
        if (p.options().get(com.ash.drishtiplatform.rachana.model.Interact.KEY) instanceof Map<?, ?> mapping) {
            PNode at = interactNodes.get(p.id());
            if (at != null && (page == null || "none".equals(page))) {
                problem("RCH-2012", "interact on panel '" + p.id() + "' links it to the others, and this page does not link its panels: write interact: filter "
                        + "(or highlight) at the top of the page" + ("none".equals(page) ? " instead of interact: none" : ""), at);
            } else if (at != null && mapping.get("to") instanceof Map<?, ?> to) {
                for (Object target : to.keySet()) {
                    if (!all.contains(String.valueOf(target))) {
                        problem("RCH-2304", "interact.to of panel '" + p.id() + "' names the panel '" + target + "', which this Sutra does not have", at);
                    }
                }
            }
        }
        p.parts().forEach(c -> interactCheck(c, all, page));
    }

    private Panel interacted(Panel p, String page, boolean single) {
        Map<String, Object> o = new LinkedHashMap<>(p.options());
        Object own = o.get(com.ash.drishtiplatform.rachana.model.Interact.KEY);
        boolean changed = false;
        boolean linked = page != null && !"none".equals(page);
        if (own != null && !linked) {
            o.remove(com.ash.drishtiplatform.rachana.model.Interact.KEY);          // refused above (a mapping), or {@code none}: nothing to write on a page that links nothing
            changed = true;
        } else if (own != null || linked && !com.ash.drishtiplatform.rachana.model.Interact.NOT_LINKED.contains(p.kind())) {
            Map<String, Object> out = new LinkedHashMap<>();
            if ("none".equals(own)) {
                out.put("as", "none");
            } else {
                Map<?, ?> mine = own instanceof Map<?, ?> mm ? mm : Map.of();
                out.put("as", mine.get("as") instanceof String a ? a : page);
                for (String k : List.of("brush", "by", "group", "to")) {
                    if (mine.get(k) != null) {
                        out.put(k, mine.get(k));
                    }
                }
                if (single) {
                    out.put("combine", com.ash.drishtiplatform.rachana.model.Interact.SINGLE);
                }
            }
            o.put(com.ash.drishtiplatform.rachana.model.Interact.KEY, out);
            changed = true;
        }
        com.ash.drishtiplatform.rachana.model.DataEntry e = InteractReader.entryOf(p, dataEntries);
        if (e != null && e.asOf() != null && !p.options().containsKey(com.ash.drishtiplatform.rachana.model.Interact.CLOCK)) {
            o.put(com.ash.drishtiplatform.rachana.model.Interact.CLOCK, e.asOf());
            changed = true;
        }
        if (changed && (o.containsKey(com.ash.drishtiplatform.rachana.model.Interact.KEY) || o.containsKey(com.ash.drishtiplatform.rachana.model.Interact.CLOCK))) {
            String entry = e != null ? e.name() : p.options().get("wells") instanceof Map<?, ?> ? p.id() : null;     // the base entry (R6): a wells panel reads its own lowered entry
            if (entry != null) {
                o.put(com.ash.drishtiplatform.rachana.model.Interact.ENTRY, entry);
            }
        }
        List<Panel> parts = p.kind() == PanelKind.GROUP ? p.parts().stream().map(c -> interacted(c, page, single)).toList() : p.parts();
        changed |= !parts.equals(p.parts());
        return changed ? new Panel(p.id(), p.kind(), p.title(), p.key(), p.code(), p.area(), p.infer(), p.columns(), p.body(), o, p.location(), parts, p.wiring(), p.srcLine()) : p;
    }

    /** A panel's {@code icon} (SPEC 2.11.7), kept with its options. */
    private void panelIcon(PNode icon, Map<String, Object> options) {
        if (icon == null) {
            return;
        }
        if (!SutraBlocks.atLeast(grammar.level(), "1.4")) {
            problem("RCH-2008", "'icon' on a panel needs Rachana 1.4; " + grammar.levelWords("1.4"), icon);
            return;
        }
        String name = l14().icon(icon);
        if (name != null) {
            options.put("icon", name);
        }
    }

    /** The keys a panel inside any group does not take at this level (it binds as a panel inside a tab does, SPEC 2.11.3). */
    private static final List<String> NOT_IN_GROUP = List.of(Panel.REQUIRES, com.ash.drishtiplatform.rachana.model.Refresh.KEY, "load", "select", com.ash.drishtiplatform.rachana.model.Form.KEY,
            "key", "area", Panel.ORDER, Panel.SECTION, Panel.COLLAPSIBLE, ScreenPhone.KEY);
    /** The keys a panel inside a group with {@code each} does not take (its effects would act on the element, a later step). */
    private static final List<String> NOT_IN_EACH = List.of(com.ash.drishtiplatform.rachana.model.Effects.KEY, com.ash.drishtiplatform.rachana.model.Effects.ACTIONS,
            com.ash.drishtiplatform.rachana.model.Effects.ROW_ACTIONS);

    /** The panels of a group (SPEC 2.11.3): each a panel of the screen, nested; four groups deep at most; ids checked with the screen's. */
    private List<Panel> groupParts(PNode list, boolean each) {
        List<Panel> out = new ArrayList<>();
        if (groupDepth >= 4) {
            problem("RCH-2133", "a group holds groups four deep at most", list);
            return out;
        }
        boolean outerEach = inEach;
        groupDepth++;
        inEach = outerEach || each;
        try {
            for (PNode n : listOf(list, "panels")) {
                if (n.isMap()) {
                    boolean refused = false;
                    boolean genuiKind = GenuiPanels.genuiKind(n.map().get("kind") == null ? null : n.map().get("kind").text());
                    for (Map.Entry<String, PNode> e : n.map().entrySet()) {
                        String k = e.getKey();
                        if (genuiKind && inEach) {
                            break;                                            // levels 1.11, 1.12: refused where it sits (RCH-2160, RCH-2180)
                        }
                        if (NOT_IN_GROUP.contains(k) || !genuiKind && WiringReader.isWiring(k, e.getValue())) {
                            problem("RCH-2023", "a panel inside a group cannot have '" + k + "' at this level; put it on the group", e.getValue());
                            refused = true;
                        } else if (inEach && NOT_IN_EACH.contains(k)) {
                            problem("RCH-2023", "a panel inside a group with each cannot have '" + k + "' at this level", e.getValue());
                            refused = true;
                        }
                    }
                    if ("live".equals(n.map().get("kind") == null ? null : n.map().get("kind").text())) {
                        problem("RCH-2023", "a live panel is a panel of the screen, not of a group", n.map().get("kind"));
                        refused = true;
                    }
                    if (refused) {
                        continue;
                    }
                }
                Panel part = panel(n, false);
                if (part != null) {
                    out.add(part);
                }
            }
        } finally {
            groupDepth--;
            inEach = outerEach;
        }
        return out;
    }

    /** What the kinds of level 1.4 check beyond their options: a prose text, an image, an alert's links, a group's and a tab's words. */
    private void level14Kind(PanelKind kind, Map<String, PNode> m, Map<String, Object> options) {
        switch (kind) {
            case PROSE -> {
                if (m.get("text") != null) {
                    l14().proseText(m.get("text"));
                }
                PNode level = m.get("level");
                if (level != null && !(level.value() instanceof Long l && l >= 1 && l <= 4)) {
                    problem("RCH-2029", "option 'level' of 'prose' panels is the heading level a # is drawn at, 1 to 4, not '" + level.text() + "'", level);
                }
                PNode toc = m.get("toc");
                if (toc != null && !(toc.value() instanceof Boolean)) {
                    problem("RCH-2029", "option 'toc' of 'prose' panels is true or false", toc);
                }
            }
            case IMAGE -> {
                l14().image(m);
                if (m.get("link") != null) {
                    Map<String, Object> link = l14().routeLink(m.get("link"));
                    if (link != null) {
                        options.put("link", link);
                    }
                }
            }
            case ALERT -> {
                List<Map<String, Object>> links = l14().alert(m);
                if (links != null) {
                    options.put("links", links);
                }
            }
            case GROUP -> {
                PNode limit = m.get("limit");
                if (limit != null && !(limit.value() instanceof Long l && l >= 1 && l <= 200)) {
                    problem("RCH-2029", "option 'limit' of 'group' panels is a whole number from 1 to 200, not '" + limit.text() + "'", limit);
                }
                PNode layout = m.get("layout");
                if (layout != null && !List.of("stack", "columns", "grid").contains(layout.text())) {
                    problem("RCH-2029", "option 'layout' of 'group' panels must be one of stack, columns, grid, not '" + layout.text() + "'", layout);
                }
            }
            case TABS -> {
                if (m.get("tabIcon") != null && SutraBlocks.atLeast(grammar.level(), "1.4")) {
                    String name = l14().icon(m.get("tabIcon"));
                    if (name != null) {
                        options.put("tabIcon", name);
                    }
                }
            }
            default -> { }
        }
    }

    /** Every id of the panels inside the groups of {@code panels} is unique in the Sutra (SPEC 2.11.3): added to {@code ids}. */
    private void groupIds(List<Panel> panels, Set<String> ids) {
        for (Panel p : panels) {
            if (p.kind() != PanelKind.GROUP) {
                continue;
            }
            for (Panel part : p.parts()) {
                if (!ids.add(part.id())) {
                    problems.add(new SutraProblem("RCH-2024", "duplicate panel id '" + part.id() + "'", part.location()));
                }
            }
            groupIds(p.parts(), ids);
        }
    }

    private WiringReader wiringReader;

    private WiringReader wiring() {
        if (wiringReader == null) {
            wiringReader = new WiringReader(file, problems, list -> listOf(list, "panels"), c -> panel(c, false), grammar);
        }
        return wiringReader;
    }

    /** Every panel id of the screen, children at any depth included, must be unique: an event names its panel by id. */
    private void childIds(List<Panel> panels, Set<String> ids) {
        for (Panel p : panels) {
            for (var g : p.wiring().children()) {
                for (Panel c : g.panels()) {
                    if (!ids.add(c.id())) {
                        problems.add(new SutraProblem("RCH-2024", "duplicate panel id '" + c.id() + "': a child panel's id is unique on the whole screen",
                                c.location()));
                    }
                }
                childIds(g.panels(), ids);
            }
        }
    }

    /**
     * Panels a tab may hold: those that read a record or a list, and the simple charts of one element (a leg's notional profile and
     * fixings as lines, its flows as bars), so legs side by side each show their own.
     */
    private static final Set<PanelKind> TAB_PARTS = Ordered.set(PanelKind.KV, PanelKind.STATUS, PanelKind.TABLE, PanelKind.LADDER,
            PanelKind.HBAR, PanelKind.MARKDOWN, PanelKind.METRIC, PanelKind.LINE, PanelKind.AREA, PanelKind.TIMELINE);

    /** The {@code panels:} of a tabs panel: each needs an id (unique among them) and a kind a tab can hold. */
    private List<Panel> parts(PNode list) {
        List<Panel> out = new ArrayList<>();
        java.util.Set<String> ids = new LinkedHashSet<>();
        for (PNode n : listOf(list, "panels")) {
            if (n.isMap() && !n.map().containsKey("id")) {
                problem("RCH-2010", "a panel inside a tab needs an 'id'", n);
                continue;
            }
            Panel part = panel(n, true);
            if (part == null) {
                continue;
            }
            if (part.kind() != null && !TAB_PARTS.contains(part.kind())) {
                problem("RCH-2023", "a '" + part.kind().id() + "' panel cannot sit inside a tab; use one of kv, status, table, ladder, hbar, markdown, metric, line, area, timeline", n);
            }
            if (part.options().containsKey(Panel.PIVOT)) {
                problem("RCH-2023", "a panel inside a tab cannot have Pivot (the pivot screen); put the table in a panel of its own", n);
            }
            if (!ids.add(part.id())) {
                problem("RCH-2024", "two panels of this tab are called '" + part.id() + "'", n);
            }
            out.add(part);
        }
        return out;
    }

    /** {@code span} and {@code height}: whole numbers within bounds, on top-level panels only; kept with the options. */
    /** {@code refresh: 30} or {@code { every: 30, user-can-pause: true }} as a panel option ({@link com.ash.drishtiplatform.rachana.model.Refresh}); null when absent or wrong. */
    private Object refresh(PNode n) {
        if (n == null || n.value() == null && !n.isMap()) {
            return null;
        }
        Object raw = n.isScalar() ? n.value() : plain(n);
        var why = com.ash.drishtiplatform.rachana.model.Refresh.problem(raw);
        if (why.isPresent()) {
            problem("RCH-2012", why.get(), n);
            return null;
        }
        return com.ash.drishtiplatform.rachana.model.Refresh.fromOption(raw).map(com.ash.drishtiplatform.rachana.model.Refresh::asOption).orElse(null);
    }

    /**
     * Language 1.2: a {@code live} panel's {@code rows} names a {@code table} entry of {@code data:} ({@code $.<entry>}) and each column reads
     * one field; the entry's table, key and condition go with the panel under {@link #LIVE_ENTRY} for the binder (which sees no entries).
     */
    /** A grid with a {@code row-model} that reads, plainly, an entry held by the server ({@code mode: server}) has no rows in the page to store: {@code RCH-2012}. */
    private void rowModelOfServerEntry(Panel p, Object entries) {
        if (p.kind() != PanelKind.GRID || !p.options().containsKey(PanelOptions.ROW_MODEL) || !(entries instanceof List<?> l)) {
            return;
        }
        java.util.regex.Matcher m = Pattern.compile("\\$\\.([A-Za-z_][A-Za-z0-9_]*)").matcher(p.option("rows").map(String::trim).orElse(""));
        if (m.matches()) {
            for (Object o : l) {
                if (o instanceof com.ash.drishtiplatform.rachana.model.DataEntry e && e.name().equals(m.group(1)) && "server".equals(e.mode())) {
                    problems.add(new SutraProblem("RCH-2012", "panel '" + p.id() + "': data '" + e.name() + "' is held by the server (mode: server), so there are no rows in the page to store; remove "
                            + PanelOptions.ROW_MODEL, p.location()));
                }
            }
        }
    }

    private Panel live(Panel p, Object entries) {
        boolean chart = p.kind() == PanelKind.CHART;                                 // level 1.7: a chart with last follows the entry as a live panel does
        String rows = p.option("rows").map(String::trim).orElse("");
        java.util.regex.Matcher m = Pattern.compile("\\$\\.([A-Za-z_][A-Za-z0-9_]*)").matcher(rows);
        com.ash.drishtiplatform.rachana.model.DataEntry entry = null;
        if (m.matches() && entries instanceof List<?> l) {
            for (Object o : l) {
                if (o instanceof com.ash.drishtiplatform.rachana.model.DataEntry e && e.name().equals(m.group(1)) && e.form() == com.ash.drishtiplatform.rachana.model.DataEntry.Form.TABLE) {
                    entry = e;
                }
            }
        }
        if (entry == null) {
            problems.add(new SutraProblem(chart ? "RCH-2023" : "RCH-2029", chart
                    ? "option 'last' of chart '" + p.id() + "' follows a table entry of data: ($.<entry> with { table: <name> }), not '" + rows + "'"
                    : "option 'rows' of 'live' panels names a table entry of data: ($.<entry> with { table: <name> }), not '" + rows + "'", p.location()));
            return p;
        }
        if (chart && p.options().get("x") instanceof String x && entry.fields() != null && entry.fields().get(x) instanceof Map<?, ?> f
                && !(String.valueOf(f.get("type")).matches("date|datetime|time|timestamp"))) {
            problems.add(new SutraProblem("RCH-2029", "option 'x' of chart '" + p.id() + "' is a date or time field when the chart follows the last minutes of a live table; '"
                    + x + "' is declared " + f.get("type"), p.location()));
        }
        List<String> key = p.options().get("rowKey") instanceof String k ? List.of(k)
                : p.options().get("rowKey") instanceof List<?> kl ? kl.stream().map(String::valueOf).toList() : entry.key();
        if (key == null || key.isEmpty()) {
            problems.add(new SutraProblem("RCH-2072", (chart ? "chart '" : "live panel '") + p.id() + "' reads data '" + entry.name() + "', which has no key: a live table is "
                    + "followed by key (give the entry a key, or the panel a rowKey)", p.location()));
        }
        for (Column c : p.columns()) {
            if (c.bind() == null || !Pattern.compile("@\\.[A-Za-z_][A-Za-z0-9_]*").matcher(c.bind().trim()).matches()) {
                problems.add(new SutraProblem("RCH-2029", "a column of live panel '" + p.id() + "' reads one field of the row (such as @.qty), not '"
                        + c.bind() + "': the painter shows the rows the host sends", p.location()));
            }
        }
        Map<String, Object> ref = new LinkedHashMap<>();
        ref.put("table", entry.table());
        ref.put("key", key == null ? List.of() : key);
        if (entry.where() != null) {
            ref.put("where", entry.where());
        }
        com.ash.drishtiplatform.rachana.model.LiveOptions lo = entry.liveOptions();    // level 1.5 (SPEC 2.13.1): how the entry is shown
        if (lo != null) {
            if (lo.everyMs() != null) {
                ref.put("everyMs", lo.everyMs());
            }
            if (lo.tail() != null) {
                ref.put("tail", lo.tail());
            }
            if (lo.flash() != null) {
                ref.put("flash", lo.flash());
            }
        }
        return withOption(p, LIVE_ENTRY, ref);
    }

    /** The option a live panel's entry travels under (never written by an author: not a name). */
    static final String LIVE_ENTRY = "$live";

    private static Panel withOption(Panel p, String key, Object value) {
        Map<String, Object> o = new LinkedHashMap<>(p.options());
        o.put(key, value);
        return new Panel(p.id(), p.kind(), p.title(), p.key(), p.code(), p.area(), p.infer(), p.columns(), p.body(), o, p.location(), p.parts(), p.wiring(), p.srcLine());
    }

    private void size(Map<String, PNode> m, String key, int max, String unit, boolean nested, Map<String, Object> options) {
        PNode n = m.get(key);
        if (n == null || n.value() == null) {
            return;
        }
        if (nested) {
            problem("RCH-2030", "'" + key + "' sizes a whole panel: a tabs body takes the size of its panel", n);
        } else if (!(n.value() instanceof Long l) || l < 1 || l > max) {
            problem("RCH-2030", key + " must be a whole number from 1 to " + max + " (" + unit + "), not '" + n.value() + "'", n);
        } else {
            options.put(key, l);
        }
    }

    private static final Pattern AREA_NAME = Pattern.compile("[a-z][a-z0-9-]{0,31}");

    /**
     * A panel's place in a screen's layout (RACHANA_REFERENCE.md 13), kept with its options: a named {@code area}, {@code order} (its sort key
     * within the area or the flow), {@code section} and {@code collapsible}. Its height in grid rows stays {@code height} ({@code rows} is the rows a table reads).
     */
    private void placement(Map<String, PNode> m, boolean nested, String gridArea, Map<String, Object> options) {
        if (gridArea != null) {
            options.put(Panel.GRID_AREA, gridArea);
        }
        PNode order = m.get(Panel.ORDER);
        if (order != null && order.value() != null) {
            if (nested || !(order.value() instanceof Long l) || l < 0 || l > 999) {
                problem(LayoutReader.CODE, nested ? "'order' places a whole panel; a tab keeps the order it is written in"
                        : "order is a whole number from 0 to 999 (lower comes first), not '" + order.value() + "'", order);
            } else {
                options.put(Panel.ORDER, l);
            }
        }
        PNode section = m.get(Panel.SECTION);
        if (section != null && section.value() != null) {
            if (nested || section.text() == null || !AREA_NAME.matcher(section.text()).matches()) {
                problem(LayoutReader.CODE, "section names one of layout.sections by its id", section);
            } else {
                options.put(Panel.SECTION, section.text());
            }
        }
        PNode collapsible = m.get(Panel.COLLAPSIBLE);
        if (collapsible != null && collapsible.value() != null) {
            if (!(collapsible.value() instanceof Boolean b)) {
                problem(LayoutReader.CODE, "collapsible is true or false", collapsible);
            } else if (b) {
                options.put(Panel.COLLAPSIBLE, true);
            }
        }
    }

    /** Converts a structured option (for example a series list) to plain maps and lists. */
    private static Object plain(PNode n) {
        if (n.isMap()) {
            Map<String, Object> out = new LinkedHashMap<>();
            n.map().forEach((k, v) -> out.put(k, plain(v)));
            return out;
        }
        if (n.isList()) {
            return n.list().stream().map(SutraBuilder::plain).toList();
        }
        return n.value();
    }

    private List<PNode> listOf(PNode n, String what) {
        if (n == null) {
            return List.of();
        }
        if (!n.isList()) {
            problem("RCH-2012", "'" + what + "' must be a list", n);
            return List.of();
        }
        return "panels".equals(what) ? SutraBlocks.expand(n.list(), file, problems, fragments(), grammar.level(), calls) : n.list();   // { use: <block> } brings a block's panels
    }

    /**
     * What a fragment's caller knows of its tables (decision L-21): for {@code $.<name>} of a {@code data:} entry, its declared
     * {@code fields} with their types, else the fields of its written rows with the types their values have; unknown otherwise.
     */
    private static java.util.function.Function<String, Map<String, String>> callerColumns(Object data) {
        if (!(data instanceof List<?> entries) || entries.isEmpty()) {
            return null;
        }
        return expr -> {
            if (!expr.startsWith("$.")) {
                return null;
            }
            for (Object o : entries) {
                com.ash.drishtiplatform.rachana.model.DataEntry e = (com.ash.drishtiplatform.rachana.model.DataEntry) o;
                if (!e.name().equals(expr.substring(2))) {
                    continue;
                }
                Map<String, String> out = new LinkedHashMap<>();
                if (!e.fields().isEmpty()) {
                    e.fields().forEach((f, d) -> out.put(f, d instanceof Map<?, ?> dm && dm.get("type") != null ? String.valueOf(dm.get("type")) : ""));
                    return out;
                }
                if (e.rows() != null && !e.rows().isEmpty() && e.rows().get(0) instanceof Map<?, ?> first) {
                    first.forEach((f, v) -> out.put(String.valueOf(f), typeOf(v)));
                    return out;
                }
                return null;
            }
            return null;
        };
    }

    private static String typeOf(Object v) {
        if (v instanceof Boolean) {
            return "boolean";
        }
        if (v instanceof Long || v instanceof Integer || v instanceof java.math.BigInteger) {
            return "integer";
        }
        if (v instanceof Number) {
            return "number";
        }
        if (v instanceof String s) {
            return s.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}") ? "date" : s.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}T.*") ? "datetime" : "text";
        }
        return "";
    }

    /** The resolver this Sutra's uses read through (its libraries' adapter from level 1.2, else the host's). */
    private FragmentResolver fragments() {
        return fragments == null ? grammar.fragments() : fragments;
    }

    private void unknownKeys(Map<String, PNode> m, Set<String> allowed, String where) {
        m.forEach((k, v) -> {
            if (!allowed.contains(k)) {
                problem("RCH-2011", "unknown key '" + k + "' in " + where, v);
            }
        });
    }

    private String requiredText(Map<String, PNode> m, String key, PNode parent) {
        PNode n = m.get(key);
        if (n == null || n.value() == null) {
            problem("RCH-2010", "missing '" + key + "'", parent);
            return null;
        }
        if (!n.isScalar()) {
            problem("RCH-2012", "'" + key + "' must be text", n);
            return null;
        }
        return n.text();
    }

    private static String text(PNode n, String fallback) {
        return n == null || n.text() == null ? fallback : n.text();
    }

    /** The columns of every level of {@code levels:}, each checked as a table's own column is. */
    private void levelTotals(PNode levels) {
        if (levels == null || !levels.isList()) {
            return;
        }
        for (PNode level : levels.list()) {
            PNode columns = level.isMap() ? level.map().get("columns") : null;
            if (columns != null && columns.isList()) {
                columns.list().stream().filter(PNode::isMap).forEach(c -> totalFlag(c.map().get("total")));
            }
        }
    }

    /** A column's {@code total} is true or false; anything else draws no total, and says so. */
    private void totalFlag(PNode n) {
        if (!SutraBlocks.atLeast(grammar.level(), "1.13")                          // earlier levels recorded no warning (a case: total: sum)
                || n == null || n.value() instanceof Boolean || !n.isMap() && !n.isList() && n.value() == null) {
            return;
        }
        String written = n.isMap() ? "a mapping" : n.isList() ? "a list" : "'" + n.value() + "'";
        flagAdvisories.add(new SutraProblem("RCH-2051", "column total takes true or false, not " + written + ": no total is drawn",
                new SourceLocation(file, n.line(), n.column())));
    }

    private static boolean bool(PNode n) {
        return n != null && Boolean.TRUE.equals(n.value());
    }

    private String kinds() {
        StringBuilder sb = new StringBuilder();
        for (PanelKind k : grammar.panelKinds()) {
            sb.append(sb.isEmpty() ? "" : ", ").append(k.id());
        }
        if (l14on()) {
            grammar.hostKinds().keySet().forEach(h -> sb.append(", ").append(h));   // the host's own kinds (SPEC 2.11.14)
        }
        return sb.toString();
    }

    /** The line, in the root document, of the item that made the panel at {@code n}: the {@code use:} item of a fragment's panel (and of every panel inside it), else its own line. */
    private int srcLineOf(PNode n) {
        return inUse > 0 ? inUse : Math.max(0, n.line());
    }

    private SourceLocation loc(PNode n) {
        return new SourceLocation(file, n.line(), n.column());
    }

    private void problem(String code, String message, PNode at) {
        problems.add(new SutraProblem(code, message, loc(at)));
    }

    /** For {@link KeyTables}. */
    static Set<String> panelKeys() {
        return PANEL;
    }

    /** For {@link KeyTables}. */
    static Set<String> stripKeys() {
        return STRIP;
    }

    /** For {@link KeyTables}. */
    static Set<String> columnKeys() {
        Set<String> all = new java.util.LinkedHashSet<>(COLUMN);
        all.addAll(Keys17.COLUMN_KEYS);                                  // level 1.7 (SPEC 2.15.9)
        all.addAll(GridKeys.COLUMN_KEYS);                                // level 1.7 (SPEC 2.15.11)
        all.addAll(GridKeys.COLUMN_KEYS_19);                             // level 1.9 (SPEC 2.17)
        return all;
    }
}
