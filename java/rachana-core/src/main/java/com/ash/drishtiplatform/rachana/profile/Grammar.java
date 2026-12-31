/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.profile;

import com.ash.drishtiplatform.rachana.model.PanelKind;
import com.ash.drishtiplatform.rachana.parse.FragmentResolver;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.ash.drishtiplatform.rachana.model.Ordered;

/**
 * The Sutra grammar of one {@link com.ash.drishtiplatform.rachana.Rachana} instance (split step A7): Core's, plus what its profiles add — top-level
 * keys, the panel kinds that belong to a profile ({@code links}, {@code provenance}), source forms ({@code kind}), {@code form.save}
 * and the editing operations that go with them — and the resolver of {@code use:} fragments. Immutable.
 */
public final class Grammar {

    /** The keys Core reads at the top of a Sutra. A profile cannot add one of these. */
    public static final Set<String> CORE_KEYS = Collections.unmodifiableSet(new LinkedHashSet<>(List.of("rachana", "sutra", "version", "title",
            "strip", "panels", "keys", "description", "notes", "controls", "doc", "refresh", "layout", "phone")));

    /**
     * The top-level keys a later language level brings, with that level: below it they are not offered and using one is
     * {@code RCH-2008}. {@code data} (SPEC 2.4, decision D10, level 1.1); {@code libraries} (the libraries a Sutra uses, each with its
     * major, {@code libraries: [finance@1]}, DESIGN.md (libraries) 7.1, level 1.2); {@code let}, {@code functions} (X41, S2) and {@code state}
     * (S1), level 1.2; {@code args} (the page's arguments, SPEC 2.11.1), {@code page} (2.11.2) and {@code overlays} (2.11.5), level 1.4; {@code interact}
     * (linked brushing, SPEC 2.15), level 1.7.
     */
    public static final Map<String, String> LEVEL_KEYS = Ordered.map(com.ash.drishtiplatform.rachana.model.DataEntry.KEY, "1.1", "libraries", "1.2",
            "let", "1.2", "functions", "1.2", "state", "1.2", "args", "1.4", "page", "1.4", "overlays", "1.4", "submit", "1.4", com.ash.drishtiplatform.rachana.model.Interact.KEY, com.ash.drishtiplatform.rachana.model.Interact.SINCE,
            com.ash.drishtiplatform.rachana.model.AppKeys.KEY, com.ash.drishtiplatform.rachana.model.AppKeys.SINCE, com.ash.drishtiplatform.rachana.model.AppKeys.ON, com.ash.drishtiplatform.rachana.model.AppKeys.SINCE);

    /** The panel kinds of the grammar that a profile brings (the rest are Core's). */
    public static final Set<PanelKind> PROFILE_KINDS = Collections.unmodifiableSet(EnumSet.of(PanelKind.LINKS, PanelKind.PROVENANCE));

    /** The one language level of Rachana 1.x: the level of every Sutra (levels 1.0 and 1.1 are retired; {@code rachana upgrade} lives in 0.12). */
    public static final String LEVEL = "1.2";

    /** The level of a Sutra whose {@code rachana:} key names the major only ({@code rachana: 1}): the one level, 1.2. */
    public static final String MAJOR_ONLY = LEVEL;

    /** The language levels this runtime implements, oldest first. */
    public static final List<String> LEVELS = List.of(LEVEL, "1.3", "1.4", "1.5", "1.6", com.ash.drishtiplatform.rachana.model.Interact.SINCE, com.ash.drishtiplatform.rachana.model.ChartFmt.SINCE, com.ash.drishtiplatform.rachana.model.GridKeys.SINCE_19, com.ash.drishtiplatform.rachana.model.AppKeys.SINCE,
            com.ash.drishtiplatform.rachana.model.ElementsManifest.SINCE, com.ash.drishtiplatform.rachana.model.ElementPanel.CODE_SINCE,
            com.ash.drishtiplatform.rachana.model.AppKeys113.SINCE);

    /**
     * THE default language level of the tools (G2 gate F12): what the command lines, {@code <rachana-view>}, the server and the Studio read a
     * Sutra at when nobody names a level, the newest built. It is written here only: the bundles hand it out ({@code levels()}), the server
     * reads it from here, and a guard refuses another level literal in those entry points. {@code Rachana.core()} itself still reads
     * {@link #LEVEL} until its host raises the level, so a host that names nothing is never moved by a new minor.
     */
    public static final String DEFAULT_LEVEL = LEVELS.get(LEVELS.size() - 1);


    /** The source forms a profile may bring: {@code kind} ({@code source: { kind, id | where | search, pack, params }}). */
    public static final Set<String> SOURCE_FORMS = Set.of("kind");

    private static final Grammar CORE = new Grammar(Map.of(), EnumSet.noneOf(PanelKind.class), Set.of(), false, FragmentResolver.none(), LEVEL,
            com.ash.drishtiplatform.rachana.lib.LibrarySet.none(), Map.of(), Set.of());

    private final Map<String, SutraKey> keys;
    private final Set<PanelKind> profileKinds;
    private final Set<String> sourceForms;
    private final boolean formSave;
    private final FragmentResolver fragments;
    private final String level;
    private final com.ash.drishtiplatform.rachana.lib.LibrarySet libraries;
    /** The host kinds its profiles bring (language level 1.4, SPEC 2.11.14), by name. */
    private final Map<String, com.ash.drishtiplatform.rachana.model.HostKind> hostKinds;
    /** The names of the profiles it was made from (not {@code core}), in order. */
    private final Set<String> profileNames;
    /** True when the level is the one a Sutra declares ({@code rachana: 1.N}) below its host's: refusals then name the Sutra's level. */
    private boolean declared;

    private Grammar(Map<String, SutraKey> keys, Set<PanelKind> profileKinds, Set<String> sourceForms, boolean formSave, FragmentResolver fragments,
            String level, com.ash.drishtiplatform.rachana.lib.LibrarySet libraries, Map<String, com.ash.drishtiplatform.rachana.model.HostKind> hostKinds,
            Set<String> profileNames) {
        this.profileNames = Ordered.copySet(profileNames);
        this.level = level;
        this.hostKinds = Collections.unmodifiableMap(new LinkedHashMap<>(hostKinds));
        this.libraries = libraries;
        this.keys = Collections.unmodifiableMap(new LinkedHashMap<>(keys));
        this.profileKinds = profileKinds.isEmpty() ? Set.of() : Collections.unmodifiableSet(EnumSet.copyOf(profileKinds));
        this.sourceForms = Ordered.copySet(sourceForms);
        this.formSave = formSave;
        this.fragments = fragments;
    }

    /** Core's grammar alone: no profile key, kind, source form or {@code form.save}; no fragments ({@link FragmentResolver#none()}). */
    public static Grammar core() {
        return CORE;
    }

    /**
     * The grammar of these profiles over Core's, in order.
     *
     * @throws IllegalArgumentException when a profile adds a Core key, two profiles add the same key, or two profiles bring a fragment
     *     resolver
     */
    public static Grammar of(List<Profile> profiles) {
        Map<String, SutraKey> keys = new LinkedHashMap<>();
        Set<PanelKind> kinds = EnumSet.noneOf(PanelKind.class);
        Map<String, com.ash.drishtiplatform.rachana.model.HostKind> hosts = new LinkedHashMap<>();
        Set<String> forms = new LinkedHashSet<>();
        Set<String> names = new LinkedHashSet<>();
        boolean save = false;
        FragmentResolver fragments = null;
        String fragmentsFrom = null;
        for (Profile p : profiles) {
            if (!p.isCore()) {
                names.add(p.name());
            }
            for (SutraKey k : p.keys()) {
                if (CORE_KEYS.contains(k.name()) || LEVEL_KEYS.containsKey(k.name())) {
                    throw new IllegalArgumentException("the profile '" + p.name() + "' cannot add the key '" + k.name() + "': Core reads it");
                }
                if (keys.putIfAbsent(k.name(), k) != null) {
                    throw new IllegalArgumentException("the key '" + k.name() + "' is added twice (profile '" + p.name() + "')");
                }
            }
            kinds.addAll(p.panelKinds());
            for (com.ash.drishtiplatform.rachana.model.HostKind h : p.hostKinds()) {
                if (hosts.putIfAbsent(h.kind(), h) != null) {
                    throw new IllegalArgumentException("the host kind '" + h.kind() + "' is brought twice (profile '" + p.name() + "')");
                }
            }
            forms.addAll(p.sourceForms());
            save |= p.formSave();
            if (p.fragments() != null) {
                if (fragments != null) {
                    throw new IllegalArgumentException("two profiles bring a fragment resolver ('" + fragmentsFrom + "', '" + p.name() + "')");
                }
                fragments = p.fragments();
                fragmentsFrom = p.name();
            }
        }
        if (keys.isEmpty() && kinds.isEmpty() && forms.isEmpty() && !save && fragments == null && hosts.isEmpty() && names.isEmpty()) {
            return CORE;
        }
        return new Grammar(keys, kinds, forms, save, fragments == null ? FragmentResolver.none() : fragments, LEVEL,
                com.ash.drishtiplatform.rachana.lib.LibrarySet.none(), hosts, names);
    }

    /**
     * This grammar at another language level (SUTRA_EXPANSION 6.2): a name brought by a later level is not offered (not in the
     * lists of a problem, not in the schema) and using it is {@code RCH-2008}. Every grammar starts at {@link #LEVEL}.
     *
     * @throws IllegalArgumentException for a level this runtime does not implement ({@link #LEVELS})
     */
    public Grammar atLevel(String next) {
        if (!LEVELS.contains(next)) {
            throw new IllegalArgumentException("language level '" + next + "' is not one of " + String.join(", ", LEVELS));
        }
        return next.equals(level) ? this : carry(new Grammar(keys, profileKinds, sourceForms, formSave, fragments, next, libraries, hostKinds, profileNames));
    }

    /**
     * This grammar at the level a Sutra declares ({@code rachana: 1} is 1.0, {@code rachana: 1.N} is 1.N; SPEC 2.1), at most its host's
     * own: the Sutra is read at that level, and a name of a later level is refused with words that name the Sutra's level, not the
     * host's.
     *
     * @throws IllegalArgumentException for a level this runtime does not implement ({@link #LEVELS})
     */
    public Grammar declaredAt(String fileLevel) {
        if (fileLevel.equals(level)) {
            return this;
        }
        Grammar g = atLevel(fileLevel);
        Grammar out = carry(new Grammar(g.keys, g.profileKinds, g.sourceForms, g.formSave, g.fragments, g.level, g.libraries, g.hostKinds, g.profileNames));
        out.declared = true;
        return out;
    }

    /**
     * The words after "needs Rachana {@code needed}; " in a refusal of a later level's name: the host's level ("this host runs 1.0 (raise
     * the host's language level)"), or, for a Sutra that declares a lower level than its host's, the Sutra's own.
     */
    public String levelWords(String needed) {
        return declared ? "this Sutra is written for " + level + " (declare rachana: " + needed + " or later at its top)"
                : "this host runs " + level + " (raise the host's language level)";
    }

    /** Whether its level is a Sutra's declared level below its host's ({@link #declaredAt}). */
    public boolean declaredBelowHost() {
        return declared;
    }

    /** This grammar with another fragment resolver in place of its profile's (a test, a tool reading a folder of fragments). */
    public Grammar withFragments(FragmentResolver resolver) {
        return carry(new Grammar(keys, profileKinds, sourceForms, formSave, resolver == null ? FragmentResolver.none() : resolver, level, libraries, hostKinds, profileNames));
    }

    /**
     * This grammar with the libraries a host offers (DESIGN.md (libraries) 10): where {@code libraries: [name@N]} and {@code use: name/fragment@N}
     * find their library, the lock that pins it and the signatures it trusts. Read from level 1.2.
     */
    public Grammar withLibraries(com.ash.drishtiplatform.rachana.lib.LibrarySet set) {
        return carry(new Grammar(keys, profileKinds, sourceForms, formSave, fragments, level, set == null ? com.ash.drishtiplatform.rachana.lib.LibrarySet.none() : set, hostKinds, profileNames));
    }

    /** The applications the host's {@code AppResolver} serves (language level 1.10, SPEC 2.18.1); none unless a host gives some. */
    private com.ash.drishtiplatform.rachana.app.AppResolver apps = com.ash.drishtiplatform.rachana.app.AppResolver.none();
    /** The action contracts the host's {@code ActionResolver} serves (SPEC 2.18.9), or null when the host gave the compile none. */
    private com.ash.drishtiplatform.rachana.app.ActionContracts actions;

    /** {@code next} with this grammar's applications and action contracts (every derived grammar keeps them). */
    private Grammar carry(Grammar next) {
        next.apps = apps;
        next.actions = actions;
        next.elements = elements;
        next.code = code;
        return next;
    }

    /** The Elements kind manifest of the {@code elements} profile (language level 1.11, SPEC 2.19.1), or null when the host has not loaded the profile. */
    private com.ash.drishtiplatform.rachana.model.ElementsManifest elements;
    /** Whether the host loaded the {@code code} profile (language level 1.12, SPEC 2.20). */
    private boolean code;

    /**
     * This grammar with the {@code elements} profile (SPEC 2.19.1): the kinds of {@code manifest} ({@link com.ash.drishtiplatform.rachana.model.ElementsManifest#none()}
     * for the profile with no manifest); null takes the profile away.
     */
    public Grammar withElements(com.ash.drishtiplatform.rachana.model.ElementsManifest manifest) {
        Grammar out = carry(new Grammar(keys, profileKinds, sourceForms, formSave, fragments, level, libraries, hostKinds, profileNames));
        out.elements = manifest;
        return out;
    }

    /** This grammar with ({@code on}) or without the {@code code} profile (SPEC 2.20). */
    public Grammar withCode(boolean on) {
        Grammar out = carry(new Grammar(keys, profileKinds, sourceForms, formSave, fragments, level, libraries, hostKinds, profileNames));
        out.code = on;
        return out;
    }

    /** The Elements kind manifest of the {@code elements} profile, or null when it is not loaded. */
    public com.ash.drishtiplatform.rachana.model.ElementsManifest elements() {
        return elements;
    }

    /** Whether the {@code code} profile is loaded. */
    public boolean hasCode() {
        return code;
    }

    /** This grammar with the applications a host serves (language level 1.10, SPEC 2.18.1, 2.18.2): a page's {@code app:} is resolved there. */
    public Grammar withApps(com.ash.drishtiplatform.rachana.app.AppResolver resolver) {
        Grammar out = carry(new Grammar(keys, profileKinds, sourceForms, formSave, fragments, level, libraries, hostKinds, profileNames));
        out.apps = resolver == null ? com.ash.drishtiplatform.rachana.app.AppResolver.none() : resolver;
        return out;
    }

    /** This grammar with the action contracts a host serves (SPEC 2.18.9); null: the host gave the compile none. */
    public Grammar withActions(com.ash.drishtiplatform.rachana.app.ActionContracts contracts) {
        Grammar out = carry(new Grammar(keys, profileKinds, sourceForms, formSave, fragments, level, libraries, hostKinds, profileNames));
        out.actions = contracts;
        return out;
    }

    /** The applications it resolves a page's {@code app:} with (language level 1.10). */
    public com.ash.drishtiplatform.rachana.app.AppResolver apps() {
        return apps;
    }

    /**
     * The action contracts the host gave the compile, or null (SPEC 2.18.9: then the host checks when the action runs), as this grammar's
     * level reads them: below level 1.13 narrowed (SPEC 2.21.1, {@link com.ash.drishtiplatform.rachana.app.ActionContracts#narrowed()}).
     */
    public com.ash.drishtiplatform.rachana.app.ActionContracts actions() {
        if (actions == null || level == null || com.ash.drishtiplatform.rachana.model.PanelKind.compareLevels(level, com.ash.drishtiplatform.rachana.model.AppKeys113.SINCE) >= 0) {
            return actions;
        }
        if (narrowedActions == null) {
            narrowedActions = actions.narrowed();
        }
        return narrowedActions;
    }

    /** The contracts narrowed for a level below 1.13, made on first use. */
    private com.ash.drishtiplatform.rachana.app.ActionContracts narrowedActions;

    /** The libraries it reads from ({@link com.ash.drishtiplatform.rachana.lib.LibrarySet#none()} unless a host gives some). */
    public com.ash.drishtiplatform.rachana.lib.LibrarySet libraries() {
        return libraries;
    }

    /** Whether the profile named {@code name} is one of the profiles this grammar was made from ({@code analytic}). */
    public boolean hasProfile(String name) {
        if (com.ash.drishtiplatform.rachana.model.ElementsManifest.PROFILE.equals(name) && elements != null
                || com.ash.drishtiplatform.rachana.model.ElementPanel.CODE_PROFILE.equals(name) && code) {
            return true;
        }
        return profileNames.contains(name);
    }

    /** The level a later Core key needs, or null for a key of every level (or none). */
    public static String keySince(String name) {
        return LEVEL_KEYS.get(name);
    }

    /** The language level this grammar reads ({@code 1.0} unless raised). */
    public String level() {
        return level;
    }

    /** Whether the kind exists in Core or a profile, at any level (a later level's kind at a lower one is {@code RCH-2008}). */
    public boolean known(PanelKind kind) {
        return kind != PanelKind.HOST && (!PROFILE_KINDS.contains(kind) || profileKinds.contains(kind));
    }

    /** The host kind named {@code name} its profiles bring (SPEC 2.11.14), or null. */
    public com.ash.drishtiplatform.rachana.model.HostKind hostKind(String name) {
        return name == null ? null : hostKinds.get(name);
    }

    /** The host kinds its profiles bring, by name, in the order brought. */
    public Map<String, com.ash.drishtiplatform.rachana.model.HostKind> hostKinds() {
        return hostKinds;
    }

    /** This grammar with these host kinds added (a test, a conformance case; a host brings them through its profile). */
    public Grammar withHostKinds(java.util.Collection<com.ash.drishtiplatform.rachana.model.HostKind> add) {
        Map<String, com.ash.drishtiplatform.rachana.model.HostKind> next = new LinkedHashMap<>(hostKinds);
        add.forEach(h -> next.put(h.kind(), h));
        Grammar out = carry(new Grammar(keys, profileKinds, sourceForms, formSave, fragments, level, libraries, next, profileNames));
        out.declared = declared;
        return out;
    }

    /** The top-level keys the profiles add, in the order added. */
    public Map<String, SutraKey> keys() {
        return keys;
    }

    /** Whether a Sutra may write this top-level key (Core's or a profile's). */
    public boolean hasKey(String name) {
        return CORE_KEYS.contains(name) || keys.containsKey(name)
                || LEVEL_KEYS.containsKey(name) && com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(level, LEVEL_KEYS.get(name));
    }

    /** Whether a panel may be of this kind: every Core kind, and a profile's kind when a profile brings it. */
    public boolean accepts(PanelKind kind) {
        return known(kind) && kind.at(level);
    }

    /** The panel kinds a Sutra may use, in the grammar's order. */
    public List<PanelKind> panelKinds() {
        List<PanelKind> out = new ArrayList<>();
        for (PanelKind k : PanelKind.values()) {
            if (accepts(k)) {
                out.add(k);
            }
        }
        return out;
    }

    /** Whether a panel's source may take this form ({@code kind}); a {@code table} source is Core's. */
    public boolean sourceForm(String form) {
        return sourceForms.contains(form);
    }

    /** Whether a form may say where a submitted form goes ({@code form.save}). */
    public boolean formSave() {
        return formSave;
    }

    /** Where {@code use: name@version} finds its fragment. */
    public FragmentResolver fragments() {
        return fragments;
    }
}
