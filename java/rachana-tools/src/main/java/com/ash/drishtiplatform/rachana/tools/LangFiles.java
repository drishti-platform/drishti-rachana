/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.tools;

import com.ash.drishtiplatform.rachana.RachanaSchema;
import com.ash.drishtiplatform.rachana.el.ElLimits;
import com.ash.drishtiplatform.rachana.el.Functions;
import com.ash.drishtiplatform.rachana.format.Formats;
import com.ash.drishtiplatform.rachana.format.Tones;
import com.ash.drishtiplatform.rachana.model.ControlKind;
import com.ash.drishtiplatform.rachana.model.ControlRules;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.LiveOptions;
import com.ash.drishtiplatform.rachana.model.PanelKind;
import com.ash.drishtiplatform.rachana.model.Refresh;
import com.ash.drishtiplatform.rachana.model.Wiring;
import com.ash.drishtiplatform.rachana.parse.KeyTables;
import com.ash.drishtiplatform.rachana.parse.PositionalYamlReader;
import com.ash.drishtiplatform.rachana.profile.Grammar;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import com.ash.drishtiplatform.rachana.model.Ordered;
import java.util.LinkedHashSet;

/**
 * The two definition files of a language level, written from Rachana's own tables: {@code rachana.lang.json} (every key, panel kind,
 * panel option, control kind, function, format, tone, problem code and limit, each with its profile and the level that brought it) and
 * {@code sutra.schema.json} (the JSON Schema of a Core Sutra). Nothing is written by hand twice: the key sets are the parser's, the
 * kinds are {@link PanelKind}, the functions are {@link Functions} and {@code functions.yaml}, the codes are {@code language-tables.yaml},
 * the schema is {@link RachanaSchema} at that level. A name of a later level is left out of an earlier level's files; the files of level
 * 1.0 are the bytes {@code compat/levels/1.0} holds. Output is deterministic.
 *
 * <p>Run: {@code java -cp <rachana-tools and rachana-core jars> com.ash.drishtiplatform.rachana.tools.LangFiles <level> <out dir>}. The release that
 * writes a level ({@code tools/regime/levels.py write}) calls it.
 */
public final class LangFiles {

    static final String SPEC_COMMENT = "Copyright (c) 2026 Ashutosh Sinha. Specification licence: ../../LICENSE-SPEC.md. ";
    static final String CODES_RESOURCE = "language-tables.yaml";

    /** The Drishti profile's names (CORE_AND_PROFILES section 2): its keys, its panel kinds, its source form and the form's save. */
    private static final Set<String> PROFILE_KEYS = Ordered.set("form.save", "sutra.match", "sutra.domain", "source.kind", "source.id", "source.search", "source.pack",
            "source.params", "source.as-of", "source.model");
    /** The format names Drishti's core pack adds to Core's (spec/1/formats.yaml header); from level 1.2 Core bundles pct4, bp1, df4 and price4 too. */
    private static final Set<String> PROFILE_FORMATS = Ordered.set("pct4", "rate5", "pips1", "df4", "bp1", "price4");

    private final String level;

    private LangFiles(String level) {
        if (!Grammar.LEVELS.contains(level)) {
            throw new IllegalArgumentException("language level '" + level + "' is not one of " + String.join(", ", Grammar.LEVELS));
        }
        this.level = level;
    }

    /**
     * The files of a level, by file name: {@code rachana.lang.json} and {@code sutra.schema.json}, and from language level 1.6
     * {@code analytic.schema.json} (the schema of a host that brings the analytic profile).
     */
    public static Map<String, String> generate(String level) {
        LangFiles g = new LangFiles(level);
        Map<String, String> out = new LinkedHashMap<>();
        out.put("rachana.lang.json", LangJson.write(g.lang()));
        out.put("sutra.schema.json", g.released(LangJson.write(g.schema())));
        if (atLeast(level, com.ash.drishtiplatform.rachana.analytic.Analytic.SINCE)) {          // language 1.6: Core with the analytic profile (SPEC 2.14)
            out.put("analytic.schema.json", g.released(LangJson.write(g.analyticSchema())));
        }
        return out;
    }

    /** The schema's wording as released with the level, where the compiler's text has changed since ({@code schemaText} of the table). */
    private String released(String json) {
        String out = json;
        for (Object p : elements(path(path(codeTable(), "schemaText"), level))) {
            out = out.replace(text(path(p, "from")), text(path(p, "to")));
        }
        return out;
    }

    /** {@code <level> <out dir>}: writes both files to the folder. */
    public static void main(String[] args) throws IOException {
        if (args.length != 2) {
            System.err.println("usage: LangFiles <level | latest> <out dir>   (latest: Grammar.DEFAULT_LEVEL, the one place the newest level is written)");
            System.exit(2);
        }
        Path dir = Path.of(args[1]);
        Files.createDirectories(dir);
        for (Map.Entry<String, String> f : generate("latest".equals(args[0]) ? Grammar.DEFAULT_LEVEL : args[0]).entrySet()) {
            Files.writeString(dir.resolve(f.getKey()), f.getValue(), StandardCharsets.UTF_8);
        }
    }

    // ---- the language file -----------------------------------------------------------------------------------------

    private Map<String, Object> lang() {
        Map<String, Object> lang = new LinkedHashMap<>();
        lang.put("$comment", comment("lang", "Generated from the compiler's own tables by rachana-tools LangFiles (plan R0 H4, decision D9). "
                + "Do not edit: tools/regime/levels.py writes it with each language level. Every entry has its profile and since."));
        lang.put("rachana", "1");
        lang.put("language", level);
        lang.put("reference", reference());
        lang.put("keys", keys());
        lang.put("panelKinds", panelKinds());
        lang.put("panelOptions", panelOptions());
        lang.put("controlKinds", controlKinds());
        lang.put("functions", functions());
        List<Object> formats = new ArrayList<>();
        Formats core = Formats.defaults().atLevel(level);                // a promoted name (compat/promotions.yaml) is Core's from its level
        new TreeSet<>(core.names()).forEach(f -> formats.add(entry(f, "core", core.since(f))));
        PROFILE_FORMATS.stream().filter(f -> !core.has(f)).sorted().forEach(f -> formats.add(entry(f, "drishti", "1.0")));
        lang.put("formats", formats);
        List<Object> tones = new ArrayList<>();
        Tones.NAMES.forEach(t -> tones.add(entry(t, "core", "1.0")));
        lang.put("tones", tones);
        if (atLeast(level, "1.4")) {
            lang.put("icons", com.ash.drishtiplatform.rachana.model.Icons.NAMES);             // SPEC 2.11.7: the names an icon: takes
            Map<String, Object> ids = new LinkedHashMap<>();                  // and the Bootstrap Icons id each is drawn as (spec/1/icons.yaml)
            for (int i = 0; i < com.ash.drishtiplatform.rachana.model.Icons.NAMES.size(); i++) {
                ids.put(com.ash.drishtiplatform.rachana.model.Icons.NAMES.get(i), com.ash.drishtiplatform.rachana.model.Icons.IDS.get(i));
            }
            lang.put("iconIds", ids);
        }
        lang.put("codes", codes("codes"));
        if (atLeast(level, "1.12")) {
            lang.put("bundleCodes", codes("bundleCodes"));                 // SPEC 2.20.12: check_code's codes under their own heading (GA D5)
        }
        lang.put("limits", limits());
        return lang;
    }

    /** The files' {@code $comment}: as released with the level when the table holds it, else the specification's licence line and this text. */
    private String comment(String file, String text) {
        String recorded = text(path(path(path(codeTable(), "comments"), level), file), "");
        return recorded.isEmpty() ? SPEC_COMMENT + text : recorded;
    }

    /** What the level's files were made from: the reference compiler's release for 1.0, as recorded in the code table; Rachana's own after. */
    private String reference() {
        Object ref = path(codeTable(), "reference");
        String recorded = text(path(ref, level), "");
        return recorded.isEmpty() ? "Drishti Rachana language " + level : recorded;
    }

    /** The keys of a place other than the top level that a later level brought (the place and the key, to the level). */
    private static final Map<String, String> KEY_SINCE = com.ash.drishtiplatform.rachana.model.Ordered.map("form.save.stamp", "1.11", "panel.icon", "1.4", "column.sub", "1.4", "form.field.accept", "1.4",
            "form.field.language", "1.4", "form.field.initial", "1.4", "control.initial", "1.4", "panel.landmark", "1.4",
            "panel.row-model", "1.5", "panel.interact", "1.7", "panel.secondary", "1.7", "panel.split", "1.7", "panel.selected", "1.7", "panel.goodWhen", "1.7", "panel.spark", "1.7",
            "panel.totalFrom", "1.7", "panel.show", "1.7", "panel.count", "1.7", "panel.rowNumbers", "1.7", "panel.floatingFilters", "1.7", "panel.pinRows", "1.7", "panel.statusPanels", "1.7",
            "panel.sideBar", "1.7", "panel.groupFooters", "1.7", "panel.grandTotalRow", "1.7", "panel.dir", "1.7", "column.group", "1.7", "column.columnGroupShow", "1.7", "column.movable", "1.7",
            "column.lockPosition", "1.7", "column.lockPinned", "1.7", "column.tooltipField", "1.7", "column.headerTooltip", "1.7", "column.bar", "1.7", "column.heat", "1.7", "column.icon", "1.7", "data.live.every", "1.5", "data.live.flash", "1.5", "data.live.tail", "1.5", "data.live.stale-after", "1.5");

    /** Every key a parser reads, by the place it is read, each with its profile and the level that brought it. */
    private Map<String, Object> keys() {
        Map<String, Set<String>> places = new LinkedHashMap<>();
        places.put("sutra", new TreeSet<>(Grammar.CORE_KEYS));
        Grammar.LEVEL_KEYS.forEach((k, since) -> { if (atLeast(level, since)) { places.get("sutra").add(k); } });
        places.get("sutra").addAll(List.of("match", "domain"));
        places.putAll(KeyTables.byPlace());
        Set<String> panelKeys = new TreeSet<>(places.getOrDefault("panel", Set.of()));
        panelKeys.add(com.ash.drishtiplatform.rachana.model.PanelOptions.ROW_MODEL);                  // SPEC 2.13.3: a grid's row model
        panelKeys.addAll(com.ash.drishtiplatform.rachana.model.GridKeys.PANEL_KEYS);                                                      // SPEC 2.15.11
        panelKeys.addAll(List.of(com.ash.drishtiplatform.rachana.model.ChartKeys.SECONDARY, "split", "selected", "goodWhen", "spark", "totalFrom", "show", "count"));   // SPEC 2.15.8: the chart keys of language 1.7
        places.put("panel", panelKeys);
        places.put("data.live", new TreeSet<>(List.of(LiveOptions.EVERY, LiveOptions.FLASH, LiveOptions.TAIL, LiveOptions.STALE_AFTER)));   // SPEC 2.13.1
        Map<String, Object> out = new LinkedHashMap<>();
        places.forEach((place, names) -> {
            List<Object> l = new ArrayList<>();
            for (String n : new TreeSet<>(names)) {
                boolean profile = PROFILE_KEYS.contains(place + "." + n) || place.equals("form.save");
                String since = place.equals("sutra") && Grammar.LEVEL_KEYS.containsKey(n) ? Grammar.LEVEL_KEYS.get(n) : KEY_SINCE.getOrDefault(place + "." + n, "1.0");
                if (!atLeast(level, since)) {
                    continue;                                                  // a later level's key is not in an earlier level's files
                }
                l.add(entry(n, profile ? "drishti" : "core", since));
            }
            out.put(place, l);
        });
        profileKeys(out, "elementPanel", com.ash.drishtiplatform.rachana.model.ElementsManifest.PROFILE, com.ash.drishtiplatform.rachana.model.ElementsManifest.SINCE,
                List.of("alt", "bind", "data", "on", "props"));                        // SPEC 2.19.2: an element panel's own keys
        profileKeys(out, "codePanel", com.ash.drishtiplatform.rachana.model.ElementPanel.CODE_PROFILE, com.ash.drishtiplatform.rachana.model.ElementPanel.CODE_SINCE,
                List.of("actions", "alt", "bundle", "emits", "on", "reads", "state", "why"));   // SPEC 2.20.2: a code panel's own keys
        return out;
    }

    /** The keys of a profile's panel (levels 1.11 and 1.12), each with the profile and level, from the level that brought them. */
    private void profileKeys(Map<String, Object> out, String place, String profile, String since, List<String> names) {
        if (!atLeast(level, since)) {
            return;
        }
        List<Object> l = new ArrayList<>();
        new TreeSet<>(names).forEach(n -> l.add(entry(n, profile, since)));
        out.put(place, l);
    }

    private List<Object> panelKinds() {
        List<Object> out = new ArrayList<>();
        for (PanelKind k : PanelKind.values()) {
            if (!k.at(level) || k == PanelKind.HOST) { continue; }       // a host kind is a module's, never written as "host"
            Map<String, Object> e = entry(k.id(), Grammar.PROFILE_KINDS.contains(k) ? "drishti" : "core", k.since());
            e.put("required", new TreeSet<>(k.required()));
            e.put("optional", new TreeSet<>(k.optional(level)));
            out.add(e);
        }
        if (atLeast(level, com.ash.drishtiplatform.rachana.model.ElementPanel.CODE_SINCE)) {             // SPEC 2.20.1: kind code, the code profile's one kind
            Map<String, Object> e = entry(com.ash.drishtiplatform.rachana.model.ElementPanel.CODE, com.ash.drishtiplatform.rachana.model.ElementPanel.CODE_PROFILE,
                    com.ash.drishtiplatform.rachana.model.ElementPanel.CODE_SINCE);
            e.put("required", new TreeSet<>(List.of("alt", "bundle", "why")));
            e.put("optional", new TreeSet<>(List.of("actions", "emits", "on", "reads", "state")));
            out.add(e);
        }
        out.sort(Comparator.comparing(m -> (String) ((Map<?, ?>) m).get("name")));
        return out;
    }

    /** The panel options that a later level brought: their {@code since} is the level (every older option keeps {@code 1.0}, as released). */
    private static final Set<String> LATER_PANEL_OPTIONS = com.ash.drishtiplatform.rachana.model.Ordered.set("rowNumbers", "floatingFilters", "pinRows", "statusPanels", "sideBar", "groupFooters", "grandTotalRow", "dir", com.ash.drishtiplatform.rachana.model.PanelOptions.ROW_MODEL, com.ash.drishtiplatform.rachana.model.ChartKeys.SECONDARY, "split", "selected", "goodWhen", "spark", "totalFrom", "show", "count");

    /** Every panel option with the kinds that accept it (where, when, on-select and source included). */
    private List<Object> panelOptions() {
        List<PanelKind> kinds = new ArrayList<>();
        for (PanelKind k : PanelKind.values()) { if (k.at(level) && k != PanelKind.HOST) { kinds.add(k); } }
        TreeSet<String> names = new TreeSet<>(List.of("where", "when", "on-select", "source"));
        for (PanelKind k : kinds) {
            names.addAll(k.required());
            names.addAll(k.optional(level));
        }
        List<Object> out = new ArrayList<>();
        for (String n : names) {
            TreeSet<String> by = new TreeSet<>();
            String first = null;                                         // the level that brought the option: the oldest of the kinds that take it
            for (PanelKind k : kinds) {
                if (k.accepts(n) && atLeast(level, k.since(n))) {
                    by.add(k.id());
                    first = first == null || PanelKind.compareLevels(k.since(n), first) < 0 ? k.since(n) : first;
                }
            }
            Map<String, Object> e = entry(n, "core", first == null || !LATER_PANEL_OPTIONS.contains(n) ? "1.0" : first);
            e.put("kinds", by);
            out.add(e);
        }
        return out;
    }

    private List<Object> controlKinds() {
        List<Object> out = new ArrayList<>();
        for (ControlKind k : ControlKind.values()) { if (atLeast(level, k == ControlKind.TEXT ? "1.4" : "1.0")) { out.add(entry(k.id(), "core", k == ControlKind.TEXT ? "1.4" : "1.0")); } }
        out.sort(Comparator.comparing(m -> (String) ((Map<?, ?>) m).get("name")));
        return out;
    }

    /** The function table: arity, family, Core or profile, and the level that brought it (the catalogue's {@code since}). */
    private List<Object> functions() {
        Map<String, String> since = Functions.sinceLevels();
        Map<String, Object> profile = new TreeMap<>();
        for (Object f : elements(path(codeTable(), "profileFunctions"))) { profile.put(text(path(f, "name")), f); }
        Map<String, int[]> arity = Functions.arity();
        Map<String, String> old = Functions.oldSpellings();
        Map<String, Functions.Entry> cat = new TreeMap<>();
        for (Functions.Entry e : Functions.catalogue()) { cat.put(e.name(), e); }
        List<Object> out = new ArrayList<>();
        for (String name : new TreeSet<>(arity.keySet())) {
            Object p = profile.get(name);
            if (p != null && !(path(p, "coreSince") != null && atLeast(level, text(path(p, "coreSince"))))) {   // coreSince: Core's from that level (string_agg, 1.4)
                if (!atLeast(level, text(path(p, "since"), "1.0"))) { continue; }
                Map<String, Object> e = entry(name, "drishti", text(path(p, "since"), "1.0"));
                e.put("family", path(p, "family"));
                e.put("min", path(p, "min"));
                e.put("max", path(p, "max"));
                if (path(p, "oldSpellingOf") != null) { e.put("oldSpellingOf", path(p, "oldSpellingOf")); }
                out.add(e);
                continue;
            }
            String now = old.get(name);
            String one = now == null ? name : now;
            String from = since.getOrDefault(one, "1.0");
            if (!atLeast(level, from)) { continue; }
            Functions.Entry c = cat.get(one);
            Map<String, Object> e = entry(name, "core", from);
            e.put("family", c == null || c.family().isEmpty() ? null : c.family());
            e.put("min", arity.get(name)[0]);
            e.put("max", arity.get(name)[1] == Integer.MAX_VALUE ? null : arity.get(name)[1]);
            if (now != null) { e.put("oldSpellingOf", now); }
            out.add(e);
        }
        return out;
    }

    private static Object codeTable() {
        try (InputStream in = LangFiles.class.getClassLoader().getResourceAsStream(CODES_RESOURCE)) {
            if (in == null) { throw new IllegalStateException(CODES_RESOURCE + " is missing from the class path"); }
            return yaml(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The codes of one heading of the table ({@code codes}, {@code bundleCodes}) whose level is at most this one, each with the classes that raise it. */
    private List<Object> codes(String heading) {
        List<Object> out = new ArrayList<>();
        for (Object c : elements(path(codeTable(), heading))) {
            String since = text(path(c, "since"), "1.0");
            if (!atLeast(level, since)) { continue; }
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("code", text(path(c, "code")));
            e.put("profile", text(path(c, "profile")));
            e.put("since", since);
            List<String> by = new ArrayList<>();
            elements(path(c, "raisedBy")).forEach(x -> by.add(text(x)));
            e.put("raisedBy", new TreeSet<>(by));
            out.add(e);
        }
        out.sort(Comparator.comparing(m -> (String) ((Map<?, ?>) m).get("code")));
        return out;
    }

    private static Map<String, Object> limits() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("expressionDepth", ElLimits.DEFAULTS.maxDepth());
        m.put("expressionLength", ElLimits.DEFAULTS.maxLength());
        m.put("controls", ControlRules.MAX_CONTROLS);
        m.put("refreshSeconds", Refresh.MAX);
        m.put("panelSpan", Panel.MAX_SPAN);
        m.put("panelHeight", Panel.MAX_HEIGHT);
        m.put("sourceLimit", Wiring.Source.MAX_LIMIT);
        return m;
    }

    // ---- the Core JSON Schema --------------------------------------------------------------------------------------

    /** {@link RachanaSchema} over Core's grammar at the level and Core's formats, with the specification's address and the level's functions. */
    private Map<String, Object> schema() {
        return schema(Grammar.core().atLevel(level), "sutra.schema.json", "Rachana Sutra, language 1 (Core)");
    }

    /** The schema of Core with the analytic profile (language 1.6): what an editor of a Sutra that reads a semantic model offers. */
    private Map<String, Object> analyticSchema() {
        return schema(Grammar.of(List.of(com.ash.drishtiplatform.rachana.profile.Profile.core(), com.ash.drishtiplatform.rachana.analytic.AnalyticProfile.profile())).atLevel(level),
                "analytic.schema.json", "Rachana Sutra, language 1 (Core and the analytic profile)");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> schema(Grammar grammar, String file, String title) {
        Set<String> coreFormats = new TreeSet<>(Formats.defaults().atLevel(level).names());
        Map<String, Object> m = (Map<String, Object>) strip(new LinkedHashMap<>(RachanaSchema.build(coreFormats, grammar)));
        m.put("$id", "https://ajsinha.github.io/drishti-rachana/spec/1/" + file);
        m.put("title", title);
        m.put("$comment", comment("schema", "Generated by rachana-tools LangFiles from RachanaSchema at the level (plan R0 H4). Do not edit."));
        Map<String, Object> fns = new LinkedHashMap<>((Map<String, Object>) m.get("x-rachana-functions"));
        Set<String> keep = new LinkedHashSet<>();
        for (Object f : functions()) {
            Map<String, Object> e = (Map<String, Object>) f;
            if ("core".equals(e.get("profile"))) { keep.add((String) e.get("name")); }
        }
        fns.keySet().removeIf(k -> !keep.contains(k));
        m.put("x-rachana-functions", fns);
        return m;
    }

    /** A deep copy with the Drishti profile's names removed: a source's entity forms, a form's save, a children group's entity source, the profile's kinds. */
    @SuppressWarnings("unchecked")
    private static Object strip(Object v) {
        if (v instanceof Map<?, ?> in) {
            Map<String, Object> m = new LinkedHashMap<>();
            in.forEach((k, x) -> m.put((String) k, strip(x)));
            if (m.get("properties") instanceof Map<?, ?> props) {
                Map<String, Object> p = (Map<String, Object>) props;
                if (p.containsKey("table") && p.containsKey("kind")) {
                    p.keySet().removeAll(Ordered.set("kind", "id", "search", "pack", "params", "as-of", "model"));
                    m.remove("anyOf");
                    m.put("required", List.of("table"));
                }
                if (p.containsKey("save") && p.containsKey("fields")) {
                    p.remove("save");
                }
                if (p.containsKey("place") && p.containsKey("panels")) {
                    p.remove("source");
                }
            }
            if (m.get("required") instanceof List<?> r) {
                m.put("required", r.stream().map(String::valueOf).sorted().toList());
            }
            if (m.get("enum") instanceof List<?> l && l.containsAll(List.of("links", "provenance")) && l.contains("table")) {
                m.put("enum", l.stream().filter(x -> !"links".equals(x) && !"provenance".equals(x)).toList());
            }
            if (m.get("allOf") instanceof List<?> l) {
                m.put("allOf", l.stream().filter(x -> !(x instanceof Map<?, ?> c && c.get("if") instanceof Map<?, ?> i
                        && i.get("properties") instanceof Map<?, ?> ip && ip.get("kind") instanceof Map<?, ?> kk
                        && ("links".equals(kk.get("const")) || "provenance".equals(kk.get("const"))))).toList());
            }
            return m;
        }
        if (v instanceof Collection<?> c) {
            List<Object> l = new ArrayList<>();
            c.forEach(x -> l.add(strip(x)));
            return l;
        }
        return v;
    }

    // ---- helpers ---------------------------------------------------------------------------------------------------

    private static boolean atLeast(String have, String need) {
        return PanelKind.compareLevels(need, have) <= 0;
    }

    private static Map<String, Object> entry(String name, String profile, String since) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("name", name);
        e.put("profile", profile);
        e.put("since", since);
        return e;
    }

    // ---- plain YAML values (the parser's own reader) ---------------------------------------------------------------

    private static Object yaml(InputStream in) throws IOException {
        return new PositionalYamlReader().read(new String(in.readAllBytes(), StandardCharsets.UTF_8)).plain();
    }

    private static Object path(Object node, String key) {
        return node instanceof Map<?, ?> m ? m.get(key) : null;
    }

    private static Collection<?> elements(Object node) {
        return node instanceof Collection<?> c ? c : List.of();
    }

    private static String text(Object v) {
        return text(v, "");
    }

    private static String text(Object v, String otherwise) {
        return v == null ? otherwise : String.valueOf(v);
    }
}
