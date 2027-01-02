/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.model;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The names of language level 1.10, applications (SPEC 2.18): the top-level keys {@code app:} and {@code on:} of a page, the six effects,
 * a page's triggers, the panel kind {@code flow} and its words, the keys a {@code form:} gains and a what-if entry's keys. One list per
 * fact; the readers, the schema and the language tables read them from here.
 */
public final class AppKeys {

    private AppKeys() {}

    /** The level that brings applications. */
    public static final String SINCE = "1.10";

    /** A Sutra's top-level key naming the application it is a page of (SPEC 2.18.2). */
    public static final String KEY = "app";

    /** A page's top-level effect lists: {@code enter} and the application's events (SPEC 2.18.4). */
    public static final String ON = "on";

    /** The trigger a page hears when it opens (SPEC 2.18.4). */
    public static final String ENTER = "enter";

    /** The six effects level 1.10 builds (SPEC 2.18.3); below 1.10 they stay {@code RCH-2023}. */
    public static final List<String> EFFECTS = List.of("go", "submit", "refresh", "fire", "export", "copy");

    /** The effects a page's {@code on:} takes (SPEC 2.18.4): what no gesture needs. */
    public static final List<String> PAGE_ON_EFFECTS = List.of("set", "toggle", "clear", "notify", "refresh", "open", "close");

    /** The effects that need a page of an application (SPEC 2.18.2 item 3). */
    public static final List<String> PAGE_EFFECTS = List.of("go", "fire");

    /** {@code go}'s {@code target} words. */
    public static final List<String> TARGETS = List.of("same", "new");

    /** {@code export}'s formats (SPEC 2.18.3.5). */
    public static final List<String> EXPORT_FORMATS = List.of("csv", "xlsx", "pdf");

    /** The panel kinds with no data to export (SPEC 2.18.3.5); a host kind is one too. */
    public static final List<String> NO_DATA = List.of("markdown", "prose", "image", "alert", "group");

    /** The most characters a {@code copy} puts on the clipboard; the painter cuts a longer text and says so. */
    public static final int MAX_COPY = 10_000;

    /** The flow statuses the server gives (SPEC 2.18.5); closed at this level. */
    public static final List<String> STATUSES = List.of("draft", "submitted", "approved", "rejected");

    /** {@code readonly-when}'s default. */
    public static final List<String> READONLY_DEFAULT = List.of("submitted", "approved", "rejected");

    /** {@code cancel:} words of a flow. */
    public static final List<String> CANCEL = List.of("keep", "discard");

    /** The keys {@code flow:} adds to a form's (SPEC 2.18.5). */
    public static final Set<String> FLOW_KEYS = Ordered.set("action", "key", "readonly-when", "cancel");

    /** The keys of a step of a flow (SPEC 2.18.5). */
    public static final Set<String> FLOW_STEP_KEYS = Ordered.set("id", "label", "when", "panels", "rules", "next", "back");

    /** A flow's triggers (SPEC 2.18.5): gesture-started, each an effect list. */
    public static final List<String> FLOW_TRIGGERS = List.of("submit", "cancel", "step");

    /** What the compile keeps of a page's {@code app:} ({@code {name, version, page}}) and of its {@code on:} (trigger to effects). */
    public static final String COMPILED_REF = "$appRef";
    /** The compiled key a page's {@code on:} is kept under. */
    public static final String COMPILED_ON = "$pageOn";
    /** What the compile keeps of a Sutra's what-if entries (name to the entry read). */
    public static final String COMPILED_WHAT_IF = "$whatIf";

    /** The fewest and most steps of a flow. */
    public static final int MIN_STEPS = 2;
    /** The most steps of a flow. */
    public static final int MAX_STEPS = 12;

    /** The panel kinds a step of a flow may not hold. */
    public static final List<String> NOT_IN_STEP = List.of("flow", "form", "live");

    /** The keys a {@code form:} gains at 1.10 (SPEC 2.18.7), and a rule's and a field's {@code when} (2.18.6). */
    public static final String ACTION = "action";
    /** The {@code form:} key that applies a change before the server answers (1.10). */
    public static final String OPTIMISTIC = "optimistic";
    /** The key of a rule or a field that applies it only where an expression holds (1.10). */
    public static final String WHEN = "when";

    /**
     * The field ids a form or flow of a 1.10 Sutra may not take (SPEC 2.18.6): first names of the screen's context, and {@code event} (the
     * payload a page's {@code on:} and a form's lists read, 2.18.4).
     */
    public static final List<String> RESERVED_FIELDS = List.of("args", "state", "app", "ctl", "flow", "input", "event");

    /** A data entry's what-if keys (SPEC 2.18.8). */
    public static final String WHAT_IF = "what-if";
    /** The keys a what-if data entry may write. */
    public static final Set<String> WHAT_IF_KEYS = Ordered.set("what-if", "inputs", "as", "preview", "every", "fields", "key", "doc", "description");
    /** The default wait in milliseconds before a what-if is worked out again. */
    public static final int EVERY_DEFAULT = 500;
    /** The shortest such wait. */
    public static final int EVERY_MIN = 200;
    /** The longest such wait. */
    public static final int EVERY_MAX = 10_000;

    /** The application state's {@code remember} words (SPEC 2.18.1). */
    public static final List<String> REMEMBER = List.of("session", "user");

    /** The id prefix of an application state value in a page ({@code app.state.<id>}). */
    public static final String STATE_PREFIX = "app.state.";

    /** An application's name, a page id, an event name (SPEC 2.18.1). */
    public static final Pattern NAME = Pattern.compile("[a-z][a-z0-9-]{1,63}");
    /** The form of an event's name. */
    public static final Pattern EVENT = Pattern.compile("[a-z][a-z0-9-]{0,31}");

    /** The types of an event payload's fields (SPEC 2.18.3.4): the state types. */
    public static final List<String> PAYLOAD_TYPES = StateEntry.TYPES;

    /** The language limits of an application document (SPEC 2.18.1). */
    public static final int MAX_PAGES = 40;
    /** The most navigation entries of an application. */
    public static final int MAX_NAV = 12;
    /** The most state values of an application. */
    public static final int MAX_STATE = 40;
    /** The most events of an application. */
    public static final int MAX_EVENTS = 16;
    /** The most actions of an application. */
    public static final int MAX_ACTIONS = 64;
    /** The most permissions one place may require. */
    public static final int MAX_REQUIRES = 8;
    /** The most fields of an event's payload. */
    public static final int MAX_PAYLOAD_FIELDS = 16;
    /** The longest text, in characters, of a payload value. */
    public static final int MAX_PAYLOAD_TEXT = 4096;
    /** The longest confirmation message of a page, in characters. */
    public static final int MAX_PAGE_CONFIRM = 200;

    /** Whether {@code level} reads applications. */
    public static boolean at(String level) {
        return level != null && PanelKind.compareLevels(level, SINCE) >= 0 && level.startsWith("1.");
    }
}
