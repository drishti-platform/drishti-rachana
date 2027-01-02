/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana;

import com.ash.drishtiplatform.rachana.el.Calendars;
import com.ash.drishtiplatform.rachana.el.ElCompiler;
import com.ash.drishtiplatform.rachana.el.FunctionProvider;
import com.ash.drishtiplatform.rachana.el.FunctionTable;
import com.ash.drishtiplatform.rachana.format.Formats;
import com.ash.drishtiplatform.rachana.profile.Profile;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.LinkedHashSet;

/**
 * One Rachana: settings and profiles in, a compiler, a function table and a format table out (split step A6;
 * docs/DESIGN.md section 3). Everything a profile registers lives in the instance: two instances in one JVM never see
 * each other's functions, calendars, patterns or compiled expressions. An instance never changes; a host whose functions come and go
 * (a module started or stopped) builds a new instance and swaps it in, and the old cache goes with the old instance.
 *
 * <pre>{@code
 * Rachana rachana = Rachana.with(RachanaOptions.DEFAULTS, Profile.core(), drishti);
 * Expr e = rachana.compiler().compile("upper(@.DESK)");
 * }</pre>
 */
public final class Rachana {

    private final RachanaOptions options;
    private final List<Profile> profiles;
    private final FunctionTable functions;
    private final ElCompiler compiler;
    private final Formats formats;
    /** The whole format table (every level's names): a new instance at another level cuts its own view from it, never from {@link #formats}, which is already cut. */
    private final Formats allFormats;
    private final com.ash.drishtiplatform.rachana.profile.Grammar grammar;
    private final com.ash.drishtiplatform.rachana.parse.SutraParser parser;

    private Rachana(RachanaOptions options, List<Profile> profiles, FunctionTable functions, Formats formats) {
        this(options, profiles, functions, formats, com.ash.drishtiplatform.rachana.profile.Grammar.of(profiles));
    }

    private Rachana(RachanaOptions options, List<Profile> profiles, FunctionTable functions, Formats formats, com.ash.drishtiplatform.rachana.profile.Grammar grammar) {
        this.grammar = grammar;
        this.parser = new com.ash.drishtiplatform.rachana.parse.SutraParser(grammar);
        this.allFormats = formats;
        Formats atLevel = formats.atLevel(grammar.level());       // a later level's bundled names are unknown below it
        this.parser.formats(formats);                                // SPEC 2.11.18 item 6: the live names, at the level each Sutra declares (a pack's added at run time too)
        this.options = options;
        this.profiles = profiles;
        this.functions = functions;
        this.compiler = new ElCompiler(options.expressionCacheSize(), options.expressionLimits(), functions, grammar.level(), options.budget());
        this.formats = atLevel;
    }

    /**
     * The same instance with other bounds of an evaluation's counted budget (SPEC 4.12 B7): every expression, template and view built on the
     * result counts under them. A host only lowers the bounds ({@link com.ash.drishtiplatform.rachana.el.ElBudget.Bounds}).
     */
    public Rachana withBudget(com.ash.drishtiplatform.rachana.el.ElBudget.Bounds bounds) {
        return new Rachana(options.withBudget(bounds), profiles, functions, formats, grammar);
    }

    /** The name of the library, from its internal banner. */
    public static String name() {
        return com.ash.drishtiplatform.rachana.internal.Banner.NAME;
    }

    /**
     * An instance with these settings and profiles. Core is always there ({@link Profile#core()} may be named or left out); the other
     * profiles add, in the order given: their function providers, their format files (after the options' own, before the site file),
     * and at most one of them its calendars.
     *
     * @throws IllegalArgumentException when a profile is named twice, two profiles bring calendars or a fragment resolver, or a profile
     *     adds a Core key or another profile's key
     * @throws IllegalStateException when a profile's function has a Core name or another provider's name
     */
    public static Rachana with(RachanaOptions options, Profile... profiles) {
        RachanaOptions opts = options == null ? RachanaOptions.DEFAULTS : options;
        List<Profile> all = new ArrayList<>();
        all.add(Profile.core());
        Set<String> names = new LinkedHashSet<>(Set.of("core"));
        List<FunctionProvider> providers = new ArrayList<>();
        List<String> formatFiles = new ArrayList<>(opts.formatFiles());
        Calendars.Resolver calendars = null;
        String calendarsFrom = null;
        for (Profile p : profiles) {
            if (p == null || p.isCore()) {
                continue;
            }
            if (!names.add(p.name())) {
                throw new IllegalArgumentException("the profile '" + p.name() + "' is given twice");
            }
            all.add(p);
            providers.addAll(p.functions());
            formatFiles.addAll(p.formatFiles());
            if (p.calendars() != null) {
                if (calendars != null) {
                    throw new IllegalArgumentException("two profiles bring business-day calendars ('" + calendarsFrom + "', '" + p.name()
                            + "'): one resolver answers per instance");
                }
                calendars = p.calendars();
                calendarsFrom = p.name();
            }
        }
        FunctionTable table = FunctionTable.of(providers, Calendars.of(calendars), opts.regexLimits());
        return new Rachana(opts, List.copyOf(all), table, Formats.live(opts.formatsFile(), formatFiles));
    }

    /**
     * An instance pinned at a language level in one call: {@link #with(RachanaOptions, Profile...)} at {@code level} (SUTRA_EXPANSION
     * 6.2). A host names its level here once, so nothing it builds is ever read at a level it did not choose; {@code Rachana.at("1.2",
     * options, drishti)} is the same instance as {@code Rachana.with(options, drishti).language("1.2")}. Rachana 1.x implements one
     * level, {@link com.ash.drishtiplatform.rachana.profile.Grammar#LEVEL}.
     *
     * @throws IllegalArgumentException for a level this runtime does not implement ({@link com.ash.drishtiplatform.rachana.profile.Grammar#LEVELS}), and as
     *     {@link #with(RachanaOptions, Profile...)}
     * @throws IllegalStateException as {@link #with(RachanaOptions, Profile...)}
     */
    public static Rachana at(String level, RachanaOptions options, Profile... profiles) {
        if (level == null || !com.ash.drishtiplatform.rachana.profile.Grammar.LEVELS.contains(level)) {
            throw new IllegalArgumentException("language level '" + level + "' is not one of "
                    + String.join(", ", com.ash.drishtiplatform.rachana.profile.Grammar.LEVELS));
        }
        return with(options, profiles).language(level);
    }

    /** Core alone, with Core's settings. */
    public static Rachana core() {
        return with(RachanaOptions.DEFAULTS);
    }

    /** The settings it was built with. */
    public RachanaOptions options() {
        return options;
    }

    /** Its profiles, Core first. */
    public List<Profile> profiles() {
        return profiles;
    }

    /** The profile of this name, if the instance has it. */
    public Optional<Profile> profile(String name) {
        return profiles.stream().filter(p -> p.name().equals(name)).findFirst();
    }

    /** Its function table: Core's functions and its profiles'. */
    public FunctionTable functions() {
        return functions;
    }

    /** Its compiler (its own cache, its own function table, the options' limits). */
    public ElCompiler compiler() {
        return compiler;
    }

    /**
     * Its format table: the bundled names, the options' and the profiles' files, then the site file. The table is live
     * ({@link Formats#reload(List)}): formats a host's pack adds at run time reach every reader of this instance (its binders, views and
     * contexts) without a new instance.
     */
    public Formats formats() {
        return formats;
    }

    /** Its Sutra grammar: Core's and what its profiles add (split step A7). */
    public com.ash.drishtiplatform.rachana.profile.Grammar grammar() {
        return grammar;
    }

    /**
     * The same instance at another language level (SUTRA_EXPANSION 6.2): its grammar, parser and schema read that level. Rachana 1.x
     * implements one level, {@link com.ash.drishtiplatform.rachana.profile.Grammar#LEVEL} (1.2), and every instance starts at it; a later minor that adds
     * a level is raised to here.
     *
     * @throws IllegalArgumentException for a level this runtime does not implement
     */
    public Rachana language(String level) {
        return level.equals(grammar.level()) ? this : new Rachana(options, profiles, functions, allFormats, grammar.atLevel(level));
    }

    /**
     * The same instance reading libraries from this set (DESIGN.md (libraries) 10): {@code libraries: [name@N]} and {@code use: name/fragment@N}
     * from language level 1.2. The set holds the resolver, the lock and the trust; it caches each library by content hash.
     */
    public Rachana libraries(com.ash.drishtiplatform.rachana.lib.LibrarySet set) {
        return new Rachana(options, profiles, functions, allFormats, grammar.withLibraries(set));
    }

    /** The language level its grammar reads: the one level, {@link com.ash.drishtiplatform.rachana.profile.Grammar#LEVEL}. */
    public String language() {
        return grammar.level();
    }

    /** Its Sutra parser (of {@link #grammar()}). */
    public com.ash.drishtiplatform.rachana.parse.SutraParser parser() {
        return parser;
    }

    /**
     * The certain repairs of a Sutra's problems (SPEC 6.1 "fix"), for a host whose caller asked for them. A proposal is compiled as the
     * host compiled {@code sutra}: {@link #parser()}, then {@link SutraExpressions} over {@link #compiler()}, so with this instance's
     * libraries, fragments and formats. {@link ProblemFixes.Fix#problem()} is the place in {@code problems}; a problem that compile does
     * not report (a host's own check) gets none. Empty when nothing is certain; a fix is extra, so this never throws.
     */
    public List<ProblemFixes.Fix> fixes(String sutra, String file, String domain, List<SutraProblem> problems) {
        return fixes(sutra, file, domain, problems, name -> true);
    }

    /**
     * {@link #fixes(String, String, String, List)} for a caller who may not see every name: a fix writes only names (keys, kinds,
     * options, values, formats, functions) that {@code mayName} accepts, chosen as though the others did not exist.
     */
    public List<ProblemFixes.Fix> fixes(String sutra, String file, String domain, List<SutraProblem> problems,
            java.util.function.Predicate<String> mayName) {
        java.util.function.Function<String, List<SutraProblem>> compile = text -> {
            try {
                com.ash.drishtiplatform.rachana.model.Sutra read = parser.parse(text, file, domain);
                List<SutraProblem> found = new ArrayList<>(new SutraExpressions(compiler).check(read));
                found.addAll(read.advisories());                            // warnings have certain fixes too
                return found;
            } catch (SutraException e) {
                return e.problems();
            }
        };
        try {
            List<SutraProblem> own = compile.apply(sutra);
            List<ProblemFixes.Fix> out = new ArrayList<>();
            for (ProblemFixes.Fix f : ProblemFixes.of(sutra, own, grammar,
                    allFormats.atLevel(com.ash.drishtiplatform.rachana.profile.Grammar.DEFAULT_LEVEL).names(), compile, mayName)) {
                int at = problems.indexOf(own.get(f.problem()));
                if (at >= 0) {
                    out.add(new ProblemFixes.Fix(at, f.offset(), f.endOffset(), f.text()));
                }
            }
            return out;
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    /**
     * The JSON Schema of its Sutras: Core's grammar and its profiles' keys and kinds.
     *
     * @param formats format names this server knows (core and packs)
     */
    public java.util.Map<String, Object> schema(java.util.Collection<String> formats) {
        return RachanaSchema.build(formats, grammar);
    }

    /**
     * A binder over this instance's compiler and formats with a host's hooks (split step A14); {@code BindHooks.core()} and
     * {@code PivotEngine.NONE} for Core alone.
     */
    public com.ash.drishtiplatform.rachana.bind.Binder binder(com.ash.drishtiplatform.rachana.bind.BindHooks hooks, com.ash.drishtiplatform.rachana.bind.PivotEngine pivots) {
        return new com.ash.drishtiplatform.rachana.bind.Binder(compiler, formats, hooks, pivots);
    }

    /**
     * Core's view pipeline over this instance (split step A14): a Sutra over an entity's data into a ViewModel, the panels' sources
     * read through {@code tables} within {@code budget}, dates from {@code dates}.
     */
    public com.ash.drishtiplatform.rachana.bind.ViewBuilder views(com.ash.drishtiplatform.rachana.bind.BindHooks hooks, com.ash.drishtiplatform.rachana.bind.PivotEngine pivots,
            com.ash.drishtiplatform.rachana.bind.TableProvider tables, com.ash.drishtiplatform.rachana.control.BusinessDays dates, java.time.Duration budget) {
        return new com.ash.drishtiplatform.rachana.bind.ViewBuilder(compiler, formats, binder(hooks, pivots), tables, dates, budget);
    }
}
