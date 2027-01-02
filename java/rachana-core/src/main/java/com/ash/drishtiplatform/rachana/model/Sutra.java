/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.List;
import java.util.Map;

/**
 * A parsed, validated layout definition. Immutable; identified by {@code name@version}.
 *
 * @param name the Sutra name, for example {@code irs-vanilla}
 * @param version positive integer; old versions stay loadable
 * @param title the title line
 * @param strip header key figures (at most eight)
 * @param panels the panels in declaration order
 * @param keys function key to action ({@code link(...)}, {@code raw}, {@code impact}, or a panel id)
 * @param location the file it came from
 * @param description the author's one-paragraph plain text (never evaluated), or null
 * @param controls the controls the reader sets
 * @param layout the screen's grid, areas, split, tabs and sections (RACHANA_REFERENCE.md 13), or null: the panels flow
 * @param phone the screen's {@code phone:} block (docs/WRITING_SUTRAS.md section 5.2: the phone order, the default tier, the summary line), or
 *     null
 * @param domain the folder it belongs to ({@code domain}, a key of the entity additions, {@link com.ash.drishtiplatform.rachana.profile.Entities}), or null
 *     when no profile reads it
 * @param match which entities it applies to ({@code match}, an entity addition), or null when no profile reads it
 * @param extensions what the instance's other profiles' top-level keys read, by key; and what the compile keeps for itself under
 *     {@code $} keys ({@link #PLACES}, {@link #DECLARATIONS}, ...) and Core's {@code data} entries, which {@link #extension(String)} reads
 *     but which the map does not list: they are not data, and a JSON writer of the record never meets them
 *
 * <p>The record's JSON (any writer that writes a record's components, such as Jackson's) is the Sutra's: {@code name}, {@code version},
 * {@code domain}, {@code match}, {@code title} and the rest in this order, and {@code extensions} with the other profiles' keys; read back
 * through the canonical constructor it is the same Sutra (no mix-in or adapter needed).
 */
public record Sutra(
        String name,
        int version,
        String domain,
        Match match,
        Title title,
        List<StripItem> strip,
        List<Panel> panels,
        Map<String, String> keys,
        SourceLocation location,
        String description,
        List<Control> controls,
        ScreenLayout layout,
        ScreenPhone phone,
        Map<String, Object> extensions) {

    public static final int MAX_STRIP = 8;

    /**
     * A Sutra whose profile keys are all in {@code extensions} ({@code domain} and {@code match} among them, when a profile reads them),
     * as the parser builds one.
     */
    public Sutra(String name, int version, Title title, List<StripItem> strip, List<Panel> panels, Map<String, String> keys,
            SourceLocation location, String description, List<Control> controls, ScreenLayout layout, ScreenPhone phone,
            Map<String, Object> extensions) {
        this(name, version, extensions == null || !(extensions.get("domain") instanceof String d) ? null : d,
                extensions == null || !(extensions.get("match") instanceof Match m) ? null : m, title, strip, panels, keys, location,
                description, controls, layout, phone, without(extensions, "domain", "match"));
    }

    /** A Sutra of a host whose profile reads {@code domain} and {@code match} (either may be null: not kept). */
    public Sutra(String name, int version, String domain, Match match, Title title, List<StripItem> strip, List<Panel> panels,
            Map<String, String> keys, SourceLocation location, String description, List<Control> controls, ScreenLayout layout, ScreenPhone phone) {
        this(name, version, domain, match, title, strip, panels, keys, location, description, controls, layout, phone, Map.of());
    }

    private static Map<String, Object> without(Map<String, Object> m, String... keys) {
        if (m == null) {
            return Map.of();
        }
        Map<String, Object> out = new java.util.LinkedHashMap<>(m);
        for (String k : keys) {
            out.remove(k);
        }
        return out;
    }

    /** A Sutra without a phone block (docs/WRITING_SUTRAS.md section 5.2). */
    public Sutra(String name, int version, String domain, Match match, Title title, List<StripItem> strip, List<Panel> panels,
            Map<String, String> keys, SourceLocation location, String description, List<Control> controls, ScreenLayout layout) {
        this(name, version, domain, match, title, strip, panels, keys, location, description, controls, layout, null);
    }

    /** A Sutra without a layout: its panels flow (RACHANA_REFERENCE.md 13). */
    public Sutra(String name, int version, String domain, Match match, Title title, List<StripItem> strip, List<Panel> panels,
            Map<String, String> keys, SourceLocation location, String description, List<Control> controls) {
        this(name, version, domain, match, title, strip, panels, keys, location, description, controls, null);
    }

    /** A Sutra without a description. */
    public Sutra(String name, int version, String domain, Match match, Title title, List<StripItem> strip, List<Panel> panels,
            Map<String, String> keys, SourceLocation location) {
        this(name, version, domain, match, title, strip, panels, keys, location, null, List.of(), null);
    }

    /** A Sutra without controls. */
    public Sutra(String name, int version, String domain, Match match, Title title, List<StripItem> strip, List<Panel> panels,
            Map<String, String> keys, SourceLocation location, String description) {
        this(name, version, domain, match, title, strip, panels, keys, location, description, List.of(), null);
    }

    /** The lists and maps copied. */
    public Sutra {
        strip = List.copyOf(strip);
        panels = List.copyOf(panels);
        keys = Ordered.copy(keys);
        controls = controls == null ? List.of() : List.copyOf(controls);
        extensions = Extensions.of(extensions);
    }

    /** What the profile key {@code key} read ({@code domain} and {@code match} included), or what the compile kept under it; null when none. */
    public Object extension(String key) {
        return switch (key) {
            case "domain" -> domain;
            case "match" -> match;
            default -> extensions.get(key);
        };
    }

    /** The compile result's key for {@link #libraries()}. */
    public static final String LIBRARIES = "$libraries";
    /** The compile result's key for {@link #declarations()}. */
    public static final String DECLARATIONS = "$declarations";

    /**
     * Its declared names (level 1.2): its {@code let:} values and {@code functions:} (X41, S2) and its libraries' functions (X42);
     * {@link com.ash.drishtiplatform.rachana.el.Declarations#NONE} when it declares none. Its expressions are compiled with them in force.
     */
    public com.ash.drishtiplatform.rachana.el.Declarations declarations() {
        return extension(DECLARATIONS) instanceof com.ash.drishtiplatform.rachana.el.Declarations d ? d : com.ash.drishtiplatform.rachana.el.Declarations.NONE;
    }

    /** The compile result's key for {@link #level()}. */
    public static final String LEVEL = "$level";

    /**
     * The language level it was read at: the one its {@code rachana:} key declares ({@code rachana: 1} is 1.0, {@code rachana: 1.2} is
     * 1.2; SPEC 2.1), or its host's when it declares a later one (and was refused); null for a Sutra not built by the parser.
     */
    public String level() {
        return extension(LEVEL) instanceof String l ? l : null;
    }

    /** The compile result's key for {@link #state()}. */
    public static final String STATE = "$state";

    /**
     * Its state values (level 1.2, SUTRA_EXPANSION S1): its own {@code state:} in written order, then the private state of each
     * fragment use ({@code <as>.<name>}); empty when it has none.
     */
    @SuppressWarnings("unchecked")
    public List<StateEntry> state() {
        return extension(STATE) instanceof List<?> l ? (List<StateEntry>) l : List.of();
    }

    /** The compile result's key for {@link #args()}. */
    public static final String ARGS = "$args";

    /** Its page arguments (language level 1.4, SPEC 2.11.1) in declared order; empty when it declares none. */
    @SuppressWarnings("unchecked")
    public List<ArgEntry> args() {
        return extension(ARGS) instanceof List<?> l ? (List<ArgEntry>) l : List.of();
    }

    /** The compile result's key for {@link #page()}. */
    public static final String PAGE = "$page";

    /** What it asks of its host's chrome (language level 1.4, SPEC 2.11.2), or null when it writes no {@code page:}. */
    public Page page() {
        return extension(PAGE) instanceof Page p ? p : null;
    }

    /** The compile result's key for {@link #submit()}. */
    public static final String SUBMIT = "$submit";

    /**
     * The buttons that apply its controls (language level 1.4, SPEC 2.11.22), each {@code {label, controls?}} (the label a template; the control ids
     * it applies, absent: every control); null: the controls apply live.
     */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> submit() {
        return extension(SUBMIT) instanceof List<?> l ? (List<Map<String, Object>>) l : null;
    }

    /** The compile result's key for {@link #overlays()}. */
    public static final String OVERLAYS = "$overlays";

    /** Its dialogs and drawers (language level 1.4, SPEC 2.11.5) in declared order; empty when it has none. */
    @SuppressWarnings("unchecked")
    public List<Overlay> overlays() {
        return extension(OVERLAYS) instanceof List<?> l ? (List<Overlay>) l : List.of();
    }

    /** The overlay {@code id}, if the Sutra holds one. */
    public java.util.Optional<Overlay> overlay(String id) {
        return overlays().stream().filter(o -> o.id().equals(id)).findFirst();
    }

    /**
     * The top-level keys only a screen has (SPEC 2.11, {@code RCH-2130}): a fragment, a block or a library file is part of a page and asks
     * for none of them.
     */
    public static final java.util.Set<String> SCREEN_ONLY = Ordered.set("page", "args", "overlays", AppKeys.KEY);

    /** The words of {@code RCH-2130} for {@code key} in a {@code what} ({@code a fragment}, {@code a block}, {@code a library file}). */
    public static String screenOnly(String key, String what) {
        if (AppKeys.KEY.equals(key)) {                                   // language level 1.10 (SPEC 2.18.2)
            return "'app' makes a screen a page of an application: " + what + " is part of a page and belongs to no application";
        }
        return "'" + key + "' belongs to a screen: " + what + " is part of a page and asks for no " + key;
    }

    /** The compile result's key for {@link #advisories()}. */
    public static final String ADVISORIES = "$advisories";

    /**
     * The key of the index that places a problem in the text the Sutra was read from (SPEC 6.1: path and range,
     * {@link com.ash.drishtiplatform.rachana.parse.ProblemPlaces}); absent for a Sutra not read from a text.
     */
    public static final String PLACES = "$places";

    /**
     * The libraries it was compiled from (level 1.2): each with its exact version and archive hash, sorted by name; empty when it uses
     * none.
     */
    @SuppressWarnings("unchecked")
    public List<UsedLibrary> libraries() {
        return extension(LIBRARIES) instanceof List<?> l ? (List<UsedLibrary>) l : List.of();
    }

    /**
     * Advisories found while compiling: never a reason to refuse (a column mapping a fragment never reads, {@code RCH-2120}); empty when
     * there are none.
     */
    @SuppressWarnings("unchecked")
    public List<com.ash.drishtiplatform.rachana.SutraProblem> advisories() {
        return extension(ADVISORIES) instanceof List<?> l ? (List<com.ash.drishtiplatform.rachana.SutraProblem>) l : List.of();
    }

    /** The {@code data:} entries (SPEC 2.4, level 1.1), in the order written; empty when there are none. */
    @SuppressWarnings("unchecked")
    public List<DataEntry> data() {
        return extension(DataEntry.KEY) instanceof List<?> l ? (List<DataEntry>) l : List.of();
    }

    /** The {@code data:} entry named {@code name}, if the Sutra declares one. */
    public java.util.Optional<DataEntry> data(String name) {
        return data().stream().filter(e -> e.name().equals(name)).findFirst();
    }

    /** The control named {@code id}, if the Sutra declares one. */
    public java.util.Optional<Control> control(String id) {
        return controls.stream().filter(c -> c.id().equals(id)).findFirst();
    }

    /** {@code name@version}, the key a Sutra is known by. */
    public String id() {
        return name + "@" + version;
    }
}
