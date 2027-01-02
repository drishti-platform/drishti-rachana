/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana;

import com.ash.drishtiplatform.rachana.el.Functions;
import com.ash.drishtiplatform.rachana.format.Tones;
import com.ash.drishtiplatform.rachana.model.PanelKind;
import com.ash.drishtiplatform.rachana.parse.SutraParser;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import com.ash.drishtiplatform.rachana.model.Ordered;

/**
 * The JSON Schema (draft 2020-12) of a Sutra, built from the grammar itself: the panel kinds and the options each
 * takes, which values are Rachana-EL, the formats and tones, the kinds this server serves. Editors use it for
 * completion and checking before a Sutra reaches the server; {@code x-rachana-functions} lists the expression
 * functions for completion inside expressions (an old spelling marked {@code oldSpellingOf}: checked, never offered). Because it is
 * generated, it never disagrees with the parser.
 */
public final class RachanaSchema {

    private static final String EL = "Rachana-EL expression ($ is the document, @ the row)";
    private static final List<String> KEYS = List.of("F1", "F2", "F3", "F4", "F5", "F6", "F7", "F8", "F9", "F10", "F11", "F12");

    /** A place for panels takes a panel or the use of a shared block (its panels go there). */
    private static final Map<String, Object> PANEL_OR_USE = Map.of("anyOf", List.of(Map.of("allOf", List.of(Map.of("$ref", "#/$defs/panel"), Map.of("required", List.of("id")))), Map.of("$ref", "#/$defs/use")));

    private RachanaSchema() {}

    /**
     * The schema of a grammar's Sutras (split step A7): Core's keys and kinds, each profile key's fragment after the key it follows,
     * a profile's panel kinds only when a profile brings them. {@link Rachana#schema} gives an instance's.
     *
     * @param formats format names this server knows (core and packs)
     * @param grammar Core's and its profiles' grammar
     */
    public static Map<String, Object> build(Collection<String> formats, com.ash.drishtiplatform.rachana.profile.Grammar grammar) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("$schema", "https://json-schema.org/draft/2020-12/schema");
        s.put("$id", "urn:rachana:schema:sutra:" + SutraParser.LANGUAGE);
        s.put("title", "Rachana Sutra, language " + SutraParser.LANGUAGE);
        s.put("description", "A Sutra: how entities of a kind are laid out. One YAML document per file (<name>.v<N>.sutra.yaml).");
        s.put("type", "object");
        List<String> required = new ArrayList<>(List.of("rachana", "sutra", "version"));
        grammar.keys().values().stream().filter(com.ash.drishtiplatform.rachana.profile.SutraKey::required).forEach(k -> required.add(k.name()));
        s.put("required", List.copyOf(required));
        s.put("additionalProperties", false);
        Map<String, Object> p = new LinkedHashMap<>();
        if (grammar.level() == null) {
            p.put("rachana", Ordered.map("const", SutraParser.LANGUAGE, "description", "The Rachana language version; always " + SutraParser.LANGUAGE));
        } else {                                                  // SPEC 2.1 rule 4: the level the Sutra is written for, at most this one
            List<Object> numbers = new ArrayList<>(List.of(SutraParser.LANGUAGE));
            List<Object> texts = new ArrayList<>();
            for (String l : com.ash.drishtiplatform.rachana.profile.Grammar.LEVELS) {
                if (com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(grammar.level(), l)) {
                    numbers.add(new java.math.BigDecimal(l));
                    texts.add(l);
                }
            }
            p.put("rachana", Ordered.map("anyOf", List.of(Map.of("enum", numbers), Map.of("enum", texts)),
                    "description", "The language level the Sutra is written for: 1 is 1.0, 1.N is 1.N (at most " + grammar.level() + ")"));
        }
        p.put("sutra", Ordered.map("type", "string", "pattern", "^[a-z][a-z0-9-]{1,63}$", "description", "The Sutra's name: lower-case kebab"));
        p.put("version", Ordered.map("type", "integer", "minimum", 1, "description", "The newest version of a name is the one used"));
        p.put("description", text("One paragraph: what this layout shows and for which entities"));
        p.put("notes", text("Longer notes for authors and reviewers (plain text)"));
        p.put("doc", Ordered.map("$ref", "#/$defs/docLoose", "description",
                "Notes on the Sutra for its authors and tools (one line, or summary and description); not shown on the page"));       // SPEC 2.9: the loose form; the strict doc is the fragment file's (DocSchema)
        p.put("title", object(Ordered.map("pill", text("The pill before the id (may hold ${…})"), "id", text(EL + " for the id shown"),
                "with", text(EL + ": the counterparty or other entity named after the id")), List.of("id")));
        p.put("title", described(p.get("title"), "The page's heading: the pill, the id and the entity named with it"));
        p.put("strip", Ordered.map("type", "array", "maxItems", 8, "description", "Up to eight fields in the header strip",
                "items", object(Ordered.map("label", text("Defaults to the field's name"), "bind", text(EL),
                        "fmt", fmt(formats), "tone", tone(), "emphasis", Map.of("type", "boolean")), List.of("bind"))));
        p.put("controls", Ordered.map("type", "array", "maxItems", com.ash.drishtiplatform.rachana.model.ControlRules.MAX_CONTROLS,
                "description", "Controls the reader sets: dropdowns, date ranges, search. Their values are read as ctl.<id> in expressions",
                "items", controlSchema(level14(grammar))));
        p.put("refresh", refreshSchema("Refresh every top-level panel without its own refresh:"));
        p.put("panels", Ordered.map("type", "array", "items", PANEL_OR_USE, "description",
                "The page's panels, in reading order: each a panel or a fragment call (use:)"));
        topLevelDeclarations(p, grammar);
        Map<String, Object> grid = new LinkedHashMap<>();         // RACHANA_REFERENCE.md 13: lint RCH-2059
        grid.put("areas", Ordered.map("type", "array", "items", Map.of("type", "string"), "description", "A picture of the screen: one string a row, one area name a cell (. empty)"));
        grid.put("columns", Ordered.map("type", List.of("integer", "array"), "description", "12, or the grid columns of each area column (summing to 12)"));
        grid.put("split", Ordered.map("type", "object", "description", "{ between: [left, right], resizable: true, remember: user }: a draggable divider between two side-by-side areas"));
        grid.put("tabs", Ordered.map("type", "array", "items", Map.of("type", "string"), "description", "Areas whose panels show as tabs"));
        grid.put("sections", Ordered.map("type", "array", "description", "Collapsible sections of the flow grid: { id, title, collapsed }"));
        grid.put("sticky", text("The area (or panel) that stays at the top while the page scrolls"));
        grid.put("user-can-arrange", Ordered.map("type", "boolean", "description", "Readers may move and resize panels within the grid for themselves"));
        grid.put("phone", Ordered.map("type", "array", "items", Map.of("type", "string"), "description", "The stacking order on a phone: areas or panel ids"));
        grid.put("tablet", Ordered.map("type", "object", "description", "{ areas, columns }: the picture at tablet width"));
        p.put("layout", Ordered.map("type", "object", "properties", grid, "additionalProperties", false,
                "description", "Optional placement (RACHANA_REFERENCE.md 13): without it panels flow in the main and right columns"));
        Map<String, Object> phone = new LinkedHashMap<>();
        phone.put("order", Ordered.map("type", "array", "items", Map.of("type", "string"), "description", "The must and glance panels in phone order (ids)"));
        phone.put("default", Ordered.map("type", "string", "enum", com.ash.drishtiplatform.rachana.model.ScreenPhone.TIERS, "description", "The tier of panels this Sutra gives none"));
        phone.put("summary", text("One line at the top of the phone page (may hold {…})"));
        p.put("phone", Ordered.map("type", "object", "properties", phone, "additionalProperties", false,
                "description", "The phone display (docs/guides/BUILD_GUIDE.md 5.2): order, default tier and summary line"));
        Map<String, Object> keys = new LinkedHashMap<>();
        KEYS.forEach(k -> keys.put(k, text(EL + ", or impact or raw")));
        p.put("keys", Ordered.map("type", "object", "properties", keys, "additionalProperties", false,
                "description", "Function keys: link(…) to open an entity, impact (F8), raw (F9)"));
        s.put("properties", withKeys(p, grammar));
        if (grammar.level() == null || com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(grammar.level(), "1.3")) {
            // SPEC 2.1 rule 4: a Sutra that does not declare 1.3 may not use what 1.3 brought: the four kinds, load, select and bulk
            java.util.List<Object> later = new ArrayList<>();
            later.add(Ordered.map("required", List.of("kind"), "properties", Map.of("kind", Map.of("enum", List.of("spans", "sequence", "thread", "board")))));
            later.add(Map.of("required", List.of("load")));
            later.add(Map.of("required", List.of("select")));
            later.add(Ordered.map("required", List.of(com.ash.drishtiplatform.rachana.model.Effects.ACTIONS), "properties", Map.of(com.ash.drishtiplatform.rachana.model.Effects.ACTIONS,
                    Ordered.map("contains", Ordered.map("required", List.of("bulk"))))));
            List<Object> rules = new ArrayList<>(List.of(Ordered.map("if", Ordered.map("required", List.of("rachana"), "properties", Map.of("rachana", Ordered.map("enum", declaredFrom(grammar, "1.3")))),
                    "else", Ordered.map("properties", Map.of("panels", Ordered.map("items", Ordered.map("not", Map.of("anyOf", later))))))));
            if (level14(grammar)) {                                     // SPEC 2.1 rule 4: what 1.4 brought, in a Sutra that does not declare it
                List<Object> later14 = new ArrayList<>();
                later14.add(Ordered.map("required", List.of("kind"), "properties", Map.of("kind", Map.of("enum", List.of("group", "prose", "image", "alert")))));
                later14.add(Map.of("required", List.of("icon")));
                later14.add(Map.of("required", List.of("landmark")));
                later14.add(Map.of("required", List.of(com.ash.drishtiplatform.rachana.model.Effects.ROW_ACTIONS)));
                later14.add(Map.of("required", List.of("tabIcon")));
                rules.add(Ordered.map("if", Ordered.map("required", List.of("rachana"), "properties", Map.of("rachana", Ordered.map("enum", declaredFrom(grammar, "1.4")))),
                        "else", Ordered.map("not", Map.of("anyOf", List.of(Map.of("required", List.of("args")), Map.of("required", List.of("page")),
                                Map.of("required", List.of("overlays")), Map.of("required", List.of("submit")))), "properties", Map.of("panels", Ordered.map("items", Ordered.map("not", Map.of("anyOf", later14)))))));
            }
            if (level15(grammar)) {                                     // SPEC 2.1 rule 4: what 1.5 brought (a data entry's live mapping), in a Sutra that does not declare it
                rules.add(Ordered.map("if", Ordered.map("required", List.of("rachana"), "properties", Map.of("rachana", Ordered.map("enum", declaredFrom(grammar, "1.5")))),
                        "else", Ordered.map("properties", Map.of("data", Ordered.map("additionalProperties", Ordered.map("properties", Map.of("live", Map.of("type", "boolean"))))))));
            }
            s.put("allOf", rules);
        }
        Map<String, Object> panel = panel(formats, grammar);
        panel.put("x-rachana-use", Map.of("$ref", "#/$defs/use"));    // an item with `use:` is a shared block's use, not a panel
        Map<String, Object> column = column(formats);
        if (level14(grammar)) {                                                 // level 1.4 (SPEC 2.11.11): a cell's second line
            @SuppressWarnings("unchecked")
            Map<String, Object> cp = new LinkedHashMap<>((Map<String, Object>) column.get("properties"));
            cp.put("sub", text("A template: the cell's second line (table and ladder; language 1.4)"));
            cp.put("link", Ordered.map("description", "true: open the entity the value names; or a route link { route, args?, target?, anchor? }: the text opens that page of the host (table and ladder; language 1.4)",
                    "anyOf", List.of(Map.of("type", "boolean"), Level14Schema.link())));
            column = new LinkedHashMap<>(column);
            column.put("properties", cp);
        }
        if (grammar.level() == null || com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(grammar.level(), com.ash.drishtiplatform.rachana.model.Keys17.SINCE)) {   // level 1.7 (SPEC 2.15.9): a column's bar, heat and icon
            @SuppressWarnings("unchecked")
            Map<String, Object> cp = new LinkedHashMap<>((Map<String, Object>) column.get("properties"));
            cp.put("bar", Ordered.map("type", "boolean", "description", com.ash.drishtiplatform.rachana.model.Keys17.columnText("bar")));
            cp.put("heat", Ordered.map("type", "boolean", "description", com.ash.drishtiplatform.rachana.model.Keys17.columnText("heat")));
            cp.put("icon", text(com.ash.drishtiplatform.rachana.model.Keys17.columnText("icon")));
            List<String> gridKeys = new java.util.ArrayList<>(com.ash.drishtiplatform.rachana.model.GridKeys.COLUMN_KEYS);
            if (grammar.level() == null || com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(grammar.level(), com.ash.drishtiplatform.rachana.model.GridKeys.SINCE_19)) {
                gridKeys.addAll(com.ash.drishtiplatform.rachana.model.GridKeys.COLUMN_KEYS_19);   // level 1.9 (SPEC 2.17): the clearer names
            }
            for (String k : gridKeys) {                                                                                         // SPEC 2.15.11: the grid's column layout words
                String words = com.ash.drishtiplatform.rachana.model.GridKeys.columnText(k);
                cp.put(k, switch (com.ash.drishtiplatform.rachana.model.GridKeys.earlier(k)) {
                    case "columnGroupShow" -> Ordered.map("type", "string", "enum", List.of("open", "closed"), "description", words);
                    case "movable" -> Ordered.map("const", false, "description", words);
                    case "lockPosition", "lockPinned" -> Ordered.map("type", "boolean", "description", words);
                    default -> text(words);
                });
            }
            column = new LinkedHashMap<>(column);
            column.put("properties", cp);
        }
        Map<String, Object> defs = new LinkedHashMap<>(Ordered.map("panel", panel, "column", column, "use", use()));
        defs.putAll(DocSchema.defs());
        s.put("$defs", defs);
        Map<String, Object> fns = new LinkedHashMap<>();
        Functions.arity().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> {
            String now = Functions.oldSpellings().get(e.getKey());          // an old spelling is checked but never offered
            fns.put(e.getKey(), now == null ? Ordered.map("min", e.getValue()[0], "max", e.getValue()[1])
                    : Ordered.map("min", e.getValue()[0], "max", e.getValue()[1], "oldSpellingOf", now));
        });
        s.put("x-rachana-functions", fns);
        if (grammar.level() == null || com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(grammar.level(), com.ash.drishtiplatform.rachana.model.AppKeys.SINCE)) {
            Level110Schema.apply(s);                                      // level 1.10 (SPEC 2.18.11)
        }
        if (grammar.level() == null || com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(grammar.level(), com.ash.drishtiplatform.rachana.model.ElementsManifest.SINCE)) {
            Level111Schema.apply(s, grammar.level() == null                // levels 1.11 and 1.12 (SPEC 2.19.11, 2.20.10)
                    || com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(grammar.level(), com.ash.drishtiplatform.rachana.model.ElementPanel.CODE_SINCE));
        }
        if (grammar.level() == null || com.ash.drishtiplatform.rachana.model.AppKeys113.at(grammar.level())) {
            Level113Schema.apply(s);                                      // level 1.13 (SPEC 2.21.16)
        }
        return s;
    }

    /**
     * The top-level keys a later language level brings ({@code Grammar.LEVEL_KEYS}): {@code data} (1.1), {@code libraries}, {@code let},
     * {@code functions} and {@code state} (1.2), offered from the level that has them. The grammar's own table decides, so a key the
     * parser accepts at a level is in that level's schema.
     */
    private static void topLevelDeclarations(Map<String, Object> p, com.ash.drishtiplatform.rachana.profile.Grammar grammar) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("libraries", Ordered.map("type", "array", "items", Map.of("type", "string"),
                "description", "The libraries this Sutra uses, each with its major: libraries: [finance@1]"));
        out.put("let", Ordered.map("type", "object", "description", "Named expressions: name: expression (text, a number or true/false), read by name in expressions",
                "additionalProperties", Map.of("type", List.of("string", "number", "boolean"))));
        out.put("functions", Ordered.map("type", "object", "maxProperties", com.ash.drishtiplatform.rachana.parse.DeclarationsReader.MAX,
                "description", "Functions of this Sutra: name: { params, is, doc, returns, examples }",
                "additionalProperties", Ordered.map("type", "object", "properties", Ordered.map(
                        "doc", Map.of("type", "string"), "params", Map.of("description", "The parameter names (a list, or a mapping of name to its description)"),
                        "returns", Map.of("type", "string"), "is", text(EL + " the function returns"),
                        "examples", Map.of("type", "array")), "required", List.of("is"), "additionalProperties", false)));
        Map<String, Object> st = new LinkedHashMap<>();
        st.put("type", Ordered.map("type", "string", "enum", com.ash.drishtiplatform.rachana.model.StateEntry.TYPES));
        st.put("default", Map.of("description", "A value of the state's type"));
        st.put("doc", Map.of("type", "string"));
        st.put("url", Ordered.map("type", "boolean", "description", "true: the host keeps the value in the address, so a link restores it (a screen's own state; at most "
                + com.ash.drishtiplatform.rachana.model.StateEntry.MAX_URL + ")"));
        out.put("state", Ordered.map("type", "object", "description", "The screen's state: id: { type, default }, read as state.<id>, written by effects",
                "additionalProperties", Ordered.map("type", "object", "properties", st, "required", List.of("type"), "additionalProperties", false)));
        out.put("args", Level14Schema.args());                        // level 1.4 (SPEC 2.11.1)
        out.put("page", Level14Schema.page());                        // level 1.4 (SPEC 2.11.2)
        out.put("overlays", Level14Schema.overlays());                // level 1.4 (SPEC 2.11.5)
        out.put("submit", Level14Schema.submit());                    // level 1.4 (SPEC 2.11.22)
        out.put(com.ash.drishtiplatform.rachana.model.Interact.KEY, Level17Schema.page());   // level 1.7 (SPEC 2.15)
        out.put("data", Ordered.map("type", "object", "description", "Sources read into $: name: an address, or { table | url | rows | record, key, fields, as, where, limit, refresh, live, mode, format, path, as-of, steps }",
                "additionalProperties", Ordered.map("oneOf", List.of(Map.of("type", "string"), dataEntry(grammar)))));
        // the grammar's own table says which level brings which key
        com.ash.drishtiplatform.rachana.profile.Grammar.LEVEL_KEYS.forEach((key, since) -> {
            if (out.containsKey(key) && (grammar.level() == null || com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(grammar.level(), since))) {
                p.put(key, out.get(key));
            }
        });
    }

    private static Map<String, Object> dataEntry(com.ash.drishtiplatform.rachana.profile.Grammar grammar) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("table", text("A host table (Data Protocol)"));
        d.put("url", text("An address read whole"));
        d.put("rows", Ordered.map("type", "array", "items", Map.of("type", "object"), "description", "Rows written in the file"));
        d.put("record", Ordered.map("type", "object", "description", "One record written in the file"));
        d.put("key", Ordered.map("description", "The fields that identify a row", "oneOf", List.of(Map.of("type", "string"), Ordered.map("type", "array", "items", Map.of("type", "string")))));
        d.put("fields", Ordered.map("type", "object", "description", "Declared field types: name: { type, label, fmt }"));
        d.put("as", Ordered.map("type", "string", "enum", List.of("rows", "record"), "description",
                "How the entry reads: rows (a list) or record (one object; of rows, the first after where). Default: record for a record source, else rows"));
        d.put("where", text(EL + " over each row (@)"));
        d.put("limit", Ordered.map("type", "integer", "minimum", 1, "description", "The most rows read"));
        d.put("refresh", Ordered.map("type", "number", "description", "Seconds between re-reads"));
        d.put("live", Level15Schema.live());
        d.put("mode", Ordered.map("type", "string", "enum", List.of("auto", "client", "server"), "description",
                "Where the rows are held: client (all in the page), server (the host pages, sorts and filters them) or auto (the host decides)"));
        d.put("format", Ordered.map("type", "string", "enum", List.of("json", "csv", "ndjson", "arrow"), "description",
                "The format a url source answers in (default: from the address's extension)"));
        d.put("path", text("Where the rows are inside a wrapped JSON answer"));
        if (grammar.level() == null || com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(grammar.level(), com.ash.drishtiplatform.rachana.model.Interact.SINCE)) {
            d.put("as-of", Level17Schema.asOf());                      // level 1.7 (SPEC 2.15)
        }
        if (grammar.level() == null || com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(grammar.level(), "1.8")) {
            d.put("steps", Level18Schema.steps());
        }
        return Ordered.map("type", "object", "properties", d, "additionalProperties", false, "description", "One data entry: exactly one of table, url, rows, record",
                "oneOf", List.of(Map.of("required", List.of("table")), Map.of("required", List.of("url")), Map.of("required", List.of("rows")), Map.of("required", List.of("record"))));
    }

    /** {@code on:} of a panel or a control (level 1.2): trigger to a list of effects. */
    private static Map<String, Object> onSchema(Collection<String> triggers, String what) {
        Map<String, Object> props = new LinkedHashMap<>();
        for (String t : triggers) {
            props.put(t, Ordered.map("type", "array", "items", Map.of("type", "object"), "description", "Effects run in order when " + what + " fires " + t));
        }
        return Ordered.map("type", "object", "properties", props, "additionalProperties", false,
                "description", "Effects by trigger (" + String.join(", ", triggers) + "): { row-click: [ { set: { state: order, to: \"@.id\" } } ] }");
    }

    /** {@code refresh: 30} or {@code { every: 30, user-can-pause: true }} (RACHANA_REFERENCE.md 9). */
    private static Map<String, Object> refreshSchema(String what) {
        Map<String, Object> every = Ordered.map("type", "integer", "minimum", 1, "maximum", com.ash.drishtiplatform.rachana.model.Refresh.MAX, "description", "Seconds between fetches");
        Map<String, Object> obj = new LinkedHashMap<>();
        obj.put("type", "object");
        obj.put("properties", Ordered.map("every", every, "user-can-pause", Ordered.map("type", "boolean", "description", "Whether the reader may pause it (default true)")));
        obj.put("required", List.of("every"));
        obj.put("additionalProperties", false);
        return Ordered.map("description", what, "oneOf", List.of(every, obj));
    }

    /** {@code form:} on a panel (RACHANA_REFERENCE.md 10): typed fields, rules, hints and how it opens; checked as RCH-2058. */
    private static Map<String, Object> formSchema() {
        return formSchema(false);
    }

    /** As {@link #formSchema()} at a level ({@code level14}: the field types and keys of 1.4, SPEC 2.11.13). */
    private static Map<String, Object> formSchema(boolean level14) {
        Map<String, Object> roles = Ordered.map("type", "array", "items", Map.of("type", "string"), "description", "Role names");
        Map<String, Object> field = new LinkedHashMap<>();
        Map<String, Object> fp = new LinkedHashMap<>();
        fp.put("id", Ordered.map("type", "string", "pattern", "^[a-z][a-z0-9_]{0,39}$", "description", "The field's id, read by rules and hints"));
        fp.put("label", Map.of("type", "string"));
        fp.put("type", Ordered.map("enum", com.ash.drishtiplatform.rachana.model.Form.types(level14), "description",
                "text (default), number, date, enum, bool, textarea, lookup, money (an amount and its currency), datetime (a date and a time in a"
                        + " time zone) or entity (a linked record of a kind, picked by search)" + (level14 ? "; from 1.4 password, checklist, radio, file"
                        + " (a handle the host gives), code (with its language) and hidden" : "")));
        fp.put("bind", Ordered.map("type", "string", "description", "The record's field it edits (COUNTERPARTY); the id when absent"));
        fp.put("required", Map.of("type", "boolean"));
        fp.put("min", Map.of("description", "A number, or a date (2026-12-31), a date and time (2026-12-31T17:00) or today"));
        fp.put("max", Map.of("description", "A number, or a date (2026-12-31), a date and time (2026-12-31T17:00) or today"));
        fp.put("currency", Ordered.map("type", "string", "description", "money: a currency code (USD) or the id of the field holding it"));
        fp.put("tz", Ordered.map("type", "string", "description", "datetime: the time zone it is entered in (Europe/London; UTC when absent)"));
        fp.put("default", Map.of("description", "What a new record starts with: a value, or =<expression> over the other fields (=notional * 0.01)"));
        fp.put("pattern", Ordered.map("type", "string", "description", "A regular expression the whole text matches"));
        fp.put("max-length", Ordered.map("type", "integer", "minimum", 1, "maximum", level14 ? com.ash.drishtiplatform.rachana.model.Form.MAX_CODE : com.ash.drishtiplatform.rachana.model.Form.MAX_TEXT));
        fp.put("options", Map.of("description", "enum: a list of values or { value, label }; lookup: { source: { pack, kind, where }, value, label, carry };"
                + " entity: { source: { pack, kind, where or search }, label, carry } (the entity's id is kept unless value names a field)"));
        fp.put("editable-by", roles);
        fp.put("readonly", Map.of("type", "boolean"));
        fp.put("reason", Ordered.map("type", "string", "description", "Why it is read-only, shown beside it"));
        fp.put("step", Ordered.map("type", "string", "description", "The drawer step that asks for it"));
        fp.put("placeholder", Map.of("type", "string"));
        fp.put("fmt", Map.of("type", "string"));
        fp.put("new", Ordered.map("type", "boolean", "description", "Whether the New drawer asks for it (default true)"));
        if (level14) {                                                   // SPEC 2.11.13
            fp.put("accept", Ordered.map("type", "array", "maxItems", com.ash.drishtiplatform.rachana.model.Form.MAX_ACCEPT, "items", Map.of("type", "string"),
                    "description", "file: the media types (image/png) or endings (.csv) the host takes"));
            fp.put("language", Ordered.map("type", "string", "description", "code: the language the editor colours (yaml, json, sql, python)"));
            fp.put("initial", Map.of("description", "A form panel's field: an expression over the screen ($.name, state.x) for its starting value; never a password's (SPEC 2.11.21)"));
        }
        field.put("type", "object");
        field.put("properties", fp);
        field.put("required", List.of("id"));
        field.put("additionalProperties", false);
        Map<String, Object> rule = Ordered.map("type", "object", "required", List.of("rule", "message"), "additionalProperties", false,
                "properties", Ordered.map("rule", text("An expression over the fields that must hold"), "message", text("What to do, in plain words"),
                        "severity", Map.of("enum", List.of("error", "warn")), "fields", Ordered.map("type", "array", "items", Map.of("type", "string"))));
        Map<String, Object> hint = Ordered.map("type", "object", "required", List.of("label", "value"), "additionalProperties", false,
                "properties", Ordered.map("label", text("The hint's words"), "value", text("An expression over the fields"), "of", text("What the value is of (a percentage is shown)"),
                        "fmt", text("A format"), "step", text("The drawer step it shows on")));
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("title", Map.of("type", "string"));
        props.put("key", Ordered.map("type", "string", "description", "The field that identifies a record"));
        props.put("edit", Ordered.map("enum", com.ash.drishtiplatform.rachana.model.Form.EDIT_MODES, "description", "beside: a form beside the table; cells: edit in the table"));
        props.put("new", Ordered.map("enum", com.ash.drishtiplatform.rachana.model.Form.NEW_MODES, "description", "drawer: a guided drawer in steps"));
        props.put("new-label", Map.of("type", "string"));
        props.put("roles", roles);
        props.put("steps", Ordered.map("type", "array", "items", Ordered.map("type", "object", "required", List.of("id"), "properties",
                Ordered.map("id", Map.of("type", "string"), "label", Map.of("type", "string")))));
        props.put("fields", Ordered.map("type", "array", "minItems", 1, "maxItems", com.ash.drishtiplatform.rachana.model.Form.MAX_FIELDS, "items", field));
        props.put("rules", Ordered.map("type", "array", "items", rule));
        props.put("hints", Ordered.map("type", "array", "items", hint));
        props.put("save", Ordered.map("type", "object", "additionalProperties", false, "required", List.of("target"),
                "description", "Where a submitted form goes (2.8.0 write-back): an overlay, an owned record, or a connector's writes: command",
                "properties", Ordered.map("kind", text("The kind of the records the form edits (the page's kind when absent)"),
                        "target", Map.of("enum", com.ash.drishtiplatform.rachana.model.Form.Save.TARGETS),
                        "connector", text("The connector whose writes: commands a source target uses (the kind's connector when absent)"),
                        "command", text("The writes: command that amends a record"), "create", text("The writes: command that creates a record"),
                        "approval", Map.of("enum", List.of("none", "one", "two", "four-eyes")), "reason", Map.of("enum", List.of("required", "optional")),
                        "stamp", Ordered.map("type", "object", "additionalProperties", false, "description",
                                "The record's fields the server sets from the approvals when the change is released: by (who approved), at (when), status (a field set to the value an approval gives); no form field may bind them",
                                "properties", Ordered.map("by", text("The record field that holds who approved"), "at", text("The record field that holds when the last approval was given"),
                                        "status", Ordered.map("type", "object", "additionalProperties", false, "required", List.of("field", "value"),
                                                "description", "A status field the server sets on approval (never sent by a client)",
                                                "properties", Ordered.map("field", text("The record field that holds the status"),
                                                        "value", text("The status an approval gives (APPROVED)"))))))));
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("type", "object");
        f.put("description", "How people edit this panel's records or start new ones: drafts, and with save: changes submitted through write-back");
        f.put("properties", props);
        f.put("required", List.of("fields"));
        f.put("additionalProperties", false);
        return f;
    }

    /** A use of a shared block in a panels list: {@code { use: legs@1, with: { rate-fmt: pct4 } }} (RCH-2048 when it does not resolve). */
    private static Map<String, Object> use() {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("use", Ordered.map("type", "string", "pattern", "^(([a-z][a-z0-9-]{0,63})(@[0-9]+)?/)?[a-z][a-z0-9-]{1,63}(@[0-9]+)?$",
                "description", "A UI kit fragment (name@version) or a pack's own block or fragment (pack/name@version, or its plain name): its panels go here"));
        props.put("with", Ordered.map("type", "object", "description", "The block's parameters (its params:); the block's defaults otherwise"));
        props.put("refresh", refreshSchema("Fetch every panel the use brings again on an interval"));
        props.put("form", formSchema());
        props.put("as", Ordered.map("type", "string", "description", "The name the Sutra reads the fragment's outputs and state by"));
        props.put("slots", Ordered.map("type", "object", "description", "The panels that fill the fragment's slots: slot: [ panels ]"));
        props.put("on", Ordered.map("type", "object", "description", "Effects by the fragment's events: event: [ effects ]"));
        for (String k : List.of("source", "when", "requires", "waits", "section", "collapsible", "order", "phone", "emits", "children", "span", "height", "area")) {
            props.putIfAbsent(k, Map.of());     // the wiring a use may carry (SutraBlocks USE_ON_ALL, USE_ON_ONE); schema_cases.py fails when one is missing
        }
        Map<String, Object> u = new LinkedHashMap<>();
        u.put("type", "object");
        u.put("description", "A use of a shared block: the block's panels, in its order, as if they were written here");
        u.put("required", List.of("use"));
        u.put("properties", props);
        u.put("additionalProperties", false);
        return u;
    }

    private static Map<String, Object> controlSchema(boolean level14) {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("id", Ordered.map("type", "string", "pattern", "^" + com.ash.drishtiplatform.rachana.model.ControlRules.ID_PATTERN + "$",
                "description", "Read as ctl.<id>"));
        c.put("kind", Ordered.map("type", "string", "enum", com.ash.drishtiplatform.rachana.model.ControlKind.at(level14).stream()
                .map(com.ash.drishtiplatform.rachana.model.ControlKind::id).toList()));
        c.put("label", text(level14 ? "The text beside the control; a template (${$.name}) over the screen" : "The text beside the control"));
        c.put("options", Ordered.map("description", "A list of values or {value, label}, an expression over the record ($.legs[*].id), or {kind: <entity kind>}",
                "oneOf", List.of(Map.of("type", "array"), Map.of("type", "string"), Map.of("type", "object"))));
        c.put("default", Map.of("description", "A value, first, all, today, or a relative range such as next-90d"));
        if (level14) {                                                  // SPEC 2.11.21
            c.put("initial", Map.of("description", "The starting value: an expression over the screen ($.q, args.q, state.x; never a control), used in place of default when it fits the kind"));
        }
        c.put("remember", Ordered.map("type", "string", "enum", List.of("user", "none")));
        c.put("required", Map.of("type", "boolean"));
        c.put("placement", Ordered.map("type", "string", "enum", List.of("strip", "header", "side")));
        c.put("panel", text("The panel whose header holds the control (placement: header)"));
        c.put("parent", text("The control a cascading control depends on"));
        c.put("min", Map.of("description", "Lower bound of a number-range or slider: a number or an expression over the record"));
        c.put("max", Map.of("description", "Upper bound of a number-range or slider"));
        c.put("step", Map.of("description", "A slider's step: a number or an expression over the record (default 1)"));
        c.put("range", Ordered.map("type", "boolean", "description", "A slider with two handles whose value is from..to (slider only)"));
        c.put(com.ash.drishtiplatform.rachana.model.Effects.KEY, onSchema(com.ash.drishtiplatform.rachana.model.Effects.CONTROL_TRIGGERS, "the control"));
        return object(c, List.of("id", "kind"));
    }

    private static Map<String, Object> panel(Collection<String> formats, com.ash.drishtiplatform.rachana.profile.Grammar grammar) {
        Map<String, Object> common = new LinkedHashMap<>();
        common.put("id", Ordered.map("type", "string", "description", "Unique within the Sutra"));
        common.put("kind", Ordered.map("type", "string", "enum", grammar.panelKinds().stream().map(PanelKind::id).toList()));
        common.put("title", text("The panel's heading (may hold ${…})"));
        common.put("description", text("What the panel answers, for authors and reviewers"));
        common.put("doc", Map.of("$ref", "#/$defs/docLooseOf"));      // a panel's doc: one line or the loose doc object (SPEC 2.9)
        common.put("key", Ordered.map("type", "string", "enum", KEYS));
        common.put("code", text("A short code at the heading's right (CRV, REFS); at level 1.4 a template, so it can say a count (${count($.items)})"));
        common.put("area", Ordered.map("type", "string", "description", "main or right (the flow), or an area named in layout.areas"));
        common.put("order", Ordered.map("type", "integer", "minimum", 0, "maximum", 999, "description", "Sort key within the area or the flow (lower first)"));
        common.put("section", text("The id of one of layout.sections this panel sits in"));
        common.put("phone", Ordered.map("type", List.of("string", "object"), "description",
                "The panel's phone tier: must, glance, more or desk, or { tier, rows, columns, sort, series, figures, tab } (docs/guides/BUILD_GUIDE.md 5)"));
        common.put("collapsible", Ordered.map("type", "boolean", "description", "The reader may fold the panel to its heading (remembered per reader)"));
        common.put("span", Ordered.map("type", "integer", "minimum", 1, "maximum", com.ash.drishtiplatform.rachana.model.Panel.MAX_SPAN,
                "description", "Width in columns of a 12-column grid (default: the whole column)"));
        common.put("height", Ordered.map("type", "integer", "minimum", 1, "maximum", com.ash.drishtiplatform.rachana.model.Panel.MAX_HEIGHT,
                "description", "Height in grid rows of 2.5rem (default: as tall as the content)"));
        common.put(com.ash.drishtiplatform.rachana.model.Panel.REQUIRES, Ordered.map("type", "string",
                "pattern", "^[A-Za-z][A-Za-z0-9_-]*(\\.[A-Za-z][A-Za-z0-9_-]*)*$",
                "description", "A permission name the host answers: a viewer without it does not get the panel (no data, no trace of it in the view)"));
        common.put("form", formSchema(level14(grammar)));
        if (grammar.level() == null || com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(grammar.level(), "1.2")) {     // the effect list (I1)
            common.put(com.ash.drishtiplatform.rachana.model.Effects.KEY, onSchema(new TreeSet<>(com.ash.drishtiplatform.rachana.model.Effects.TRIGGERS), "the panel"));
            common.put(com.ash.drishtiplatform.rachana.model.Effects.ACTIONS, Ordered.map("type", "array", "maxItems", com.ash.drishtiplatform.rachana.model.Effects.MAX_ACTIONS,
                    "description", "Buttons in the panel's header: { id, label, tone, confirm, requires, do: [ effects ] }",
                    "items", Ordered.map("type", "object", "required", List.of("label", "do"), "additionalProperties", false, "properties", Ordered.map(
                            "id", Map.of("type", "string"), "label", Map.of("type", "string"), "tone", Map.of("type", "string"), "confirm", Map.of("type", List.of("string", "boolean")),
                            "requires", Map.of("type", "string"), "bulk", Map.of("type", "boolean"), "do", Ordered.map("type", "array", "items", Map.of("type", "object"))))));
        }
        if (level14(grammar)) {                                 // language 1.4 (SPEC 2.11.7): an icon on a panel and on an action
            common.put("icon", Level14Schema.icon());
            common.put("landmark", Level14Schema.landmark());       // SPEC 2.11.22
            common.put(com.ash.drishtiplatform.rachana.model.Effects.ACTIONS, Ordered.map("type", "array", "maxItems", com.ash.drishtiplatform.rachana.model.Effects.MAX_ACTIONS,
                    "description", "Buttons in the panel's header: { id, label, icon, tone, confirm, requires, do: [ effects ] }", "items", Level14Schema.action(false)));
        }
        if (grammar.level() == null || com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(grammar.level(), com.ash.drishtiplatform.rachana.model.Interact.SINCE)) {
            common.put(com.ash.drishtiplatform.rachana.model.Interact.KEY, Level17Schema.panel());   // language 1.7 (SPEC 2.15): how the panel joins the page's linked brushing
        }
        boolean level13 = grammar.level() == null || com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(grammar.level(), "1.3");
        if (level13) {                                      // language 1.3: a lazy panel and several selected rows (table, grid and live only: below)
            common.put("load", Ordered.map("const", "visible", "description", "visible: the panel's data is read when it is first on screen (language 1.3)"));
            common.put("select", Ordered.map("const", "multi", "description", "multi: the reader may select several rows (table, grid and live panels; language 1.3)"));
        }
        common.put("refresh", refreshSchema("Fetch this panel again on an interval; the reader may slow it down or pause it, never speed it up"));
        common.put("infer", Ordered.map("type", "boolean", "description", "Let inference fill the columns"));
        common.put("where", text(EL + " that must be true for a row to be shown (it may read ctl.<id>)"));
        common.put("on-select", Ordered.map("type", "object", "description", "A click on a row or bar sets a control: {filter: [panel ids], by: <control id>, field: <row field>}"));
        // Sutra Next (RACHANA_REFERENCE.md 6 to 8): sources over any pack, events, waiting words, child panels
        Map<String, Object> source = new LinkedHashMap<>();
        source.put("kind", text("The entity kind read (any enabled pack's)"));
        source.put("table", text("A virtual table read instead of a kind (<domain>.<name>, bi/TABLES_AND_MODELS.md): its rows, as you may read them, are $src; takes where, limit and as-of"));
        source.put("id", text(EL + " for one entity's id: $src is that record"));
        source.put("where", text(EL + " over each entity of the kind (@): $src is the list it keeps"));
        source.put("search", text(EL + " for the text searched in the kind: $src is the list found"));
        source.put("limit", Ordered.map("type", "integer", "minimum", 1, "maximum", com.ash.drishtiplatform.rachana.model.Wiring.Source.MAX_LIMIT));
        source.put("as-of", text(EL + " for the business date read"));
        source.put("pack", text("The pack serving the kind"));
        source.put("params", Ordered.map("type", "object", "description", "A computed kind's parameters (a reactive connector): name: " + EL
                + " (a number or true/false is its own literal); only with id", "additionalProperties", Map.of("type", List.of("string", "number", "boolean"))));
        common.put("source", Ordered.map("description", "The record the panel reads: " + EL + " naming a linked entity (it reads as $), or {kind, id | where | search, limit, as-of, pack, params} (it reads as $src), or {table, where, limit, as-of} (a virtual table's rows as $src)",
                "oneOf", List.of(Map.of("type", "string"), Ordered.map("type", "object", "properties", source, "anyOf", List.of(Map.of("required", List.of("kind")),
                Map.of("required", List.of("table")))))));
        Map<String, Object> emit = new LinkedHashMap<>();
        emit.put("name", text("The event's name: select, open, drill, filter, change"));
        java.util.Set<String> fired = new TreeSet<>(com.ash.drishtiplatform.rachana.model.Wiring.TRIGGERS);
        fired.add(com.ash.drishtiplatform.rachana.model.Wiring.POINT_CLICK);                                                           // level 1.2: a point of a chart
        fired.addAll(com.ash.drishtiplatform.rachana.model.Effects.AT_FIRE);                                                           // level 1.2: a form sent or cancelled
        emit.put("on", Ordered.map("type", "string", "enum", List.copyOf(fired)));
        emit.put("payload", Ordered.map("type", "object", "description", "field: " + EL + " over the clicked row (@), or {bind, type: "
                + String.join("|", com.ash.drishtiplatform.rachana.model.Wiring.TYPES) + "}; read elsewhere as @<panel>.<event>.<field>"));
        common.put("emits", Ordered.map("type", "array", "items", Ordered.map("type", "object", "properties", emit, "required", List.of("name", "on")),
                "description", "Events a click fires (table, ladder: row-click; hbar: bar-click)"));
        common.put("waits", text("What the panel says until an event it reads fires"));
        Map<String, Object> group = new LinkedHashMap<>();
        group.put("place", Ordered.map("type", "string", "enum", com.ash.drishtiplatform.rachana.model.Wiring.PLACES));
        group.put("show", Ordered.map("type", "string", "enum", com.ash.drishtiplatform.rachana.model.Wiring.SHOWS));
        group.put("source", Ordered.map("type", "object", "properties", source, "required", List.of("kind")));
        group.put("waits", text("What the children say until their parent fires"));
        group.put("panels", Ordered.map("type", "array", "items", PANEL_OR_USE));
        common.put("children", Ordered.map("description", "A tree table's child rows (" + EL + "), or groups of child panels filled when the panel fires (read @parent; three levels at most)",
                "oneOf", List.of(Map.of("type", "string"), Ordered.map("type", "array", "items", Ordered.map("type", "object", "properties", group, "required", List.of("panels"))))));
        common.put("columns", Ordered.map("type", "array", "items", Map.of("$ref", "#/$defs/column")));
        common.put("body", Map.of("$ref", "#/$defs/panel"));      // the panel drawn per tab has no id of its own
        common.put("panels", Ordered.map("type", "array", "items", PANEL_OR_USE,
                "description", "tabs only: panels shown inside each tab (kv, status, table, ladder, hbar, markdown, metric), read with @ as the tab's element"));
        List<Object> perKind = new ArrayList<>();
        Map<String, Object> allOptions = new LinkedHashMap<>(common);
        for (PanelKind k : grammar.panelKinds()) {
            Map<String, Object> props = new LinkedHashMap<>();
            java.util.Set<String> expr = SutraExpressions.expressionOptions(k);
            TreeSet<String> opts = new TreeSet<>(k.required());
            opts.addAll(grammar.level() == null ? k.optional() : k.optional(grammar.level()));   // a later level's option is not offered
            if (k.readsData()) {
                opts.add("source");
            }
            for (String shared : List.of(com.ash.drishtiplatform.rachana.model.Panel.WHERE, com.ash.drishtiplatform.rachana.model.Panel.ON_SELECT,
                    com.ash.drishtiplatform.rachana.model.Panel.WHEN)) {
                if (k.accepts(shared)) {
                    opts.add(shared);       // the row condition and the click-sets-a-control option: accepted by the kind, so offered by its schema
                }
            }
            if (k != PanelKind.LINKS && k != PanelKind.PROVENANCE) {
                opts.add("waits");          // Sutra Next wiring (RACHANA_REFERENCE.md 6 to 8)
                opts.add("children");
                if (k == PanelKind.TABLE || k == PanelKind.LADDER || k == PanelKind.HBAR) {
                    opts.add("emits");
                }
            }
            for (String o : opts) {
                Object schema = List.of("source", "children", "emits", "waits", "on", "actions", "form").contains(o) ? common.get(o)
                        : k == PanelKind.CHART && com.ash.drishtiplatform.rachana.model.ChartFmt.takes(o) && com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(grammar.level(), com.ash.drishtiplatform.rachana.model.ChartFmt.SINCE) ? chartFigures(o)   // language 1.8 (SPEC 2.16): a figure { field, fmt }
                        : k == PanelKind.CHART && com.ash.drishtiplatform.rachana.model.PanelOptions.chartKeyText(o) != null ? kindOption(k, o)     // language 1.7: a chart's keys name fields
                        : k == PanelKind.PIVOT && (com.ash.drishtiplatform.rachana.model.MatrixKeys.text(o) != null || o.equals("across")) ? kindOption(k, o)   // language 1.7 (SPEC 2.15.10): the matrix words
                        : o.equals("fmt") ? fmt(formats) : o.equals("tone") ? tone()
                        : com.ash.drishtiplatform.rachana.model.Keys17.text(k, o) != null && expr.contains(o)                                       // language 1.7 (SPEC 2.15.9): an expression key
                                ? Ordered.map("type", TEXT_ONLY_EXPRESSIONS.contains(o) ? List.of("string") : List.of("string", "number", "boolean"),
                                        "description", com.ash.drishtiplatform.rachana.model.Keys17.text(k, o))
                        : o.equals("search") ? Ordered.map("type", "boolean", "description", "false hides the table's filter")
                        : expr.contains(o) && TEXT_ONLY_EXPRESSIONS.contains(o) ? text(EL + ", written as text (such as $.cashflows)")
                        : expr.contains(o) ? Ordered.map("type", List.of("string", "number", "boolean"), "description", EL + "; a number or true/false is its own literal")
                        : k == PanelKind.GROUP && o.equals("panels") ? common.get("panels")
                        : Level14Schema.option(k, o) != null ? Level14Schema.option(k, o) : kindOption(k, o);
                props.put(o, forKind(k, o, schema));
                allOptions.putIfAbsent(o, schema);
            }
            if (grammar.hasProfile(com.ash.drishtiplatform.rachana.analytic.Analytic.NAME) && k != PanelKind.LINKS && k != PanelKind.PROVENANCE && k != PanelKind.HOST) {
                // language 1.6, the analytic profile (SPEC 2.14.3): wells, filters, drill-to, ... on the kinds that read rows, and the chart types it adds
                com.ash.drishtiplatform.rachana.analytic.AnalyticProfile.panelProperties().forEach((key, value) -> {
                    if (!k.accepts(key) && (!key.equals("wells") || com.ash.drishtiplatform.rachana.analytic.Analytic.KIND_WELLS.containsKey(k.id()))) {
                        opts.add(key);
                        props.put(key, value);
                        allOptions.putIfAbsent(key, value);
                    }
                });
                if (k == PanelKind.CHART) {
                    List<String> types = new ArrayList<>(com.ash.drishtiplatform.rachana.model.PanelOptions.CHART_TYPES);
                    types.addAll(com.ash.drishtiplatform.rachana.analytic.Analytic.CHART_TYPES);
                    props.put("type", Ordered.map("type", "string", "enum", types, "description", "One of " + String.join(", ", types) + " (option of chart panels)"));
                }
            }
            if (k == PanelKind.CHART && !grammar.hasProfile(com.ash.drishtiplatform.rachana.analytic.Analytic.NAME) && grammar.level() != null
                    && com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(grammar.level(), com.ash.drishtiplatform.rachana.model.ChartKeys.SINCE)) {
                List<String> types = new ArrayList<>(com.ash.drishtiplatform.rachana.model.PanelOptions.CHART_TYPES);       // language 1.7, SPEC 2.15.8: the four chart types
                types.addAll(com.ash.drishtiplatform.rachana.model.ChartKeys.TYPES);
                props.put("type", Ordered.map("type", "string", "enum", types, "description", "One of " + String.join(", ", types) + " (option of chart panels)"));
            }
            if (k == PanelKind.TABS) {
                opts.add("body");       // the parser reads the panel drawn per tab as `body`, or several as `panels`; the workbench's editor must not call them unknown
                opts.add("panels");
                props.put("body", common.get("body"));
                props.put("panels", common.get("panels"));
            }
            // the options as THIS kind takes them (one name can mean different things on two kinds, so the shared definition above stays loose)
            if (level13 && k != PanelKind.TABLE && k != PanelKind.GRID && k != PanelKind.LIVE) {
                props.put("select", Boolean.FALSE);          // several selected rows: table, grid and live panels only
            }
            Map<String, Object> then = new LinkedHashMap<>(Ordered.map("required", List.copyOf(k.required()), "x-rachana-options", List.copyOf(opts), "properties", props));
            if (com.ash.drishtiplatform.rachana.model.FlowOptions.is(k)) {     // the new kinds are closed: a word they do not take is refused
                java.util.Set<String> known = new TreeSet<>(common.keySet());
                known.addAll(opts);
                known.addAll(List.of("where", "when", "on-select", "emits", "waits", "children", "source"));
                then.put("propertyNames", Ordered.map("enum", List.copyOf(known)));
            }
            perKind.add(Ordered.map("if", Ordered.map("required", List.of("kind"), "properties", Map.of("kind", Map.of("const", k.id()))), "then", then));
        }
        Map<String, Object> panel = new LinkedHashMap<>();
        panel.put("type", "object");
        panel.put("required", List.of("kind"));
        PANEL_WORDS.forEach((key, words) -> allOptions.computeIfPresent(key, (k, schema) -> described(schema, words)));
        allOptions.computeIfPresent("agg", (key, schema) -> {      // the panel's own agg is the union of the kinds' words: each kind's branch above holds its own
            java.util.Set<String> words = new java.util.LinkedHashSet<>(com.ash.drishtiplatform.rachana.model.PanelOptions.PIVOT_AGGREGATIONS);
            words.addAll(com.ash.drishtiplatform.rachana.model.PanelOptions.DATASET_AGGREGATIONS);
            Map<String, Object> union = new LinkedHashMap<>((Map<String, Object>) schema);
            union.put("enum", List.copyOf(words));
            return union;
        });
        panel.put("properties", allOptions);
        if (level13) {                                          // a bulk action acts on a selection
            perKind.add(Ordered.map("if", Ordered.map("required", List.of(com.ash.drishtiplatform.rachana.model.Effects.ACTIONS), "properties", Map.of(com.ash.drishtiplatform.rachana.model.Effects.ACTIONS,
                    Ordered.map("contains", Ordered.map("type", "object", "required", List.of("bulk"), "properties", Map.of("bulk", Map.of("const", true)))))),
                    "then", Ordered.map("required", List.of("select"), "properties", Map.of("select", Map.of("const", "multi")))));
        }
        panel.put("allOf", perKind);
        return panel;
    }

    /**
     * An option whose values the kind restricts (pivot's agg, heat and totals; waterfall's colors; histogram's bins and
     * markers), else free text.
     */
    /** A chart's {@code y} at language level 1.8 (SPEC 2.16): a field name, or a list of names and { field, fmt } items. */
    /** The words of the panel keys whose schema says nothing by itself; a key that already has words keeps them. */
    private static final Map<String, String> PANEL_WORDS = com.ash.drishtiplatform.rachana.model.Ordered.map(
            "kind", "Which panel is drawn; it decides which other keys the panel takes",
            "key", "A function key (F1 to F12) that scrolls to the panel; unique in the Sutra",
            "doc", "Notes on the panel for authors and tools (one line, or summary and description); not shown on the page",
            "body", "tabs: the one panel drawn inside each tab, read with @ as the tab's element (several: panels)",
            "columns", "kv: the fields shown, each {label, bind, fmt, tone}",
            "chips", "board: the field, or fields, shown as chips on a card; a list field gives a chip for each item",
            "counts", "board: the host's count of each column when not every card is sent: {rows: $.<entry>, column, count, lane?}",
            "decorative", "image: true when the picture says nothing (write alt: ''), so a screen reader passes over it",
            "fit", "image: how the picture fills its box (default contain)",
            "is", "alert: the state it tells the reader of",
            "links", "alert: the ways on from here, each {label, link}",
            "measures", "spans: 1 to 8 figures shown beside each span: {field, label?, fmt?, additive?}",
            "participants", "sequence: the parties, from a second data: entry: {rows: $.<entry>, id, label, group?}",
            "stages", "board: the columns in order, each {value, label}; value is what the column field holds",
            "states", "thread: the label and tone of each state word: {<word>: {label, tone?}}",
            "statuses", "sequence: the label, tone, line and arrow end of each status word");

    /** The schema with these words as its description, unless it has its own. */
    @SuppressWarnings("unchecked")
    private static Object described(Object schema, String words) {
        Map<String, Object> m = (Map<String, Object>) schema;
        if (m.containsKey("description")) {
            return m;
        }
        Map<String, Object> out = new LinkedHashMap<>(m);
        out.put("description", words);
        return out;
    }

    private static Map<String, Object> chartFigures(String option) {
        boolean y = "y".equals(option);
        Map<String, Object> item = Ordered.map("type", "object", "required", List.of("field"), "additionalProperties", false,
                "properties", Ordered.map("field", text("The field of the rows"), "fmt", text("The format of this figure: wins over the panel's fmt (axis, label and tooltip)")));
        return Ordered.map("oneOf", List.of(Map.of("type", "string"), Ordered.map("type", "array", "minItems", 1,
                "maxItems", y ? com.ash.drishtiplatform.rachana.model.ChartFmt.MAX_Y : com.ash.drishtiplatform.rachana.model.ChartKeys.MAX_SECONDARY,
                "items", Ordered.map("oneOf", List.of(Map.of("type", "string"), item)))),
                "description", y ? com.ash.drishtiplatform.rachana.model.ChartFmt.TEXT
                        : com.ash.drishtiplatform.rachana.model.PanelOptions.chartKeyText(option) + "; at language 1.8 an item may be { field, fmt }, as for y");
    }

    private static Map<String, Object> kindOption(PanelKind k, String o) {
        if (com.ash.drishtiplatform.rachana.model.FlowOptions.is(k) && com.ash.drishtiplatform.rachana.model.FlowOptions.schema(o) != null) {     // language 1.3
            return com.ash.drishtiplatform.rachana.model.FlowOptions.schema(o);
        }
        if (k == PanelKind.GRID && o.equals(com.ash.drishtiplatform.rachana.model.PanelOptions.ROW_MODEL)) {                       // language 1.5, SPEC 2.13.3
            return Ordered.map("type", "string", "enum", com.ash.drishtiplatform.rachana.model.PanelOptions.ROW_MODELS,
                    "description", "How the grid holds its rows: columnar (held by column: large or repetitive data, groups, pivot), client (plain rows: few rows, "
                            + "or rows mostly unique) or auto (decided from the data) (language 1.5; default: columnar). Rows held by the server come from the data "
                            + "entry's mode: server, a live table's window from live:");
        }
        if (com.ash.drishtiplatform.rachana.model.GridKeys.grid(k) && com.ash.drishtiplatform.rachana.model.GridKeys.panelText(o) != null) {          // language 1.7, SPEC 2.15.11
            String words = com.ash.drishtiplatform.rachana.model.GridKeys.panelText(o);
            return switch (com.ash.drishtiplatform.rachana.model.GridKeys.earlier(o)) {                                         // a name of 1.9 has the shape of the key it renames
                case "statusPanels" -> Ordered.map("type", "array", "minItems", 1, "maxItems", com.ash.drishtiplatform.rachana.model.GridKeys.STATUS_PANELS.size(), "uniqueItems", true,
                        "items", Ordered.map("type", "string", "enum", com.ash.drishtiplatform.rachana.model.GridKeys.STATUS_PANELS), "description", words);
                case "sideBar" -> Ordered.map("oneOf", List.of(Map.of("const", true), Ordered.map("type", "array", "minItems", 1, "maxItems", com.ash.drishtiplatform.rachana.model.GridKeys.SIDE_PANES.size(),
                        "uniqueItems", true, "items", Ordered.map("type", "string", "enum", com.ash.drishtiplatform.rachana.model.GridKeys.SIDE_PANES))), "description", words);
                case "grandTotalRow" -> Ordered.map("type", "string", "enum", com.ash.drishtiplatform.rachana.model.GridKeys.GRAND_ROW, "description", words);
                case "dir" -> Ordered.map("type", "string", "enum", com.ash.drishtiplatform.rachana.model.GridKeys.DIR, "description", words);
                default -> Ordered.map("type", "boolean", "description", words);
            };
        }
        if (k == PanelKind.PIVOT && o.equals("agg")) {
            return Ordered.map("type", "string", "enum", com.ash.drishtiplatform.rachana.model.PanelOptions.PIVOT_AGGREGATIONS,
                    "description", "How the pivot combines the values of a cell (default sum); none (language 1.7): each row is a cell the server already worked out, and totalsFrom gives every total");
        }
        if (k == PanelKind.PIVOT && o.equals("across")) {
            return Ordered.map("oneOf", List.of(Map.of("type", "string"), Ordered.map("type", "array", "minItems", 0,
                    "maxItems", com.ash.drishtiplatform.rachana.model.MatrixKeys.MAX_ACROSS, "items", Map.of("type", "string"))),
                    "description", "The field across the top, or (language 1.7) a list of 0 to " + com.ash.drishtiplatform.rachana.model.MatrixKeys.MAX_ACROSS + " fields, outermost first");
        }
        if (k == PanelKind.PIVOT && com.ash.drishtiplatform.rachana.model.MatrixKeys.text(o) != null) {                              // language 1.7, SPEC 2.15.10
            String words = com.ash.drishtiplatform.rachana.model.MatrixKeys.text(o);
            return switch (o) {
                case "values" -> Ordered.map("type", "array", "minItems", 1, "maxItems", com.ash.drishtiplatform.rachana.model.MatrixKeys.MAX_VALUES, "description", words,
                        "items", Ordered.map("type", "object", "required", List.of("field"), "additionalProperties", false,
                                "properties", Ordered.map("field", text("The field of the rows"), "label", text("The heading of the figure"), "fmt", text("The format of the figure"),
                                        "tone", text("A tone word, or with agg none a template over the cell's own row whose words are one"),
                                        "icon", text("With agg none: an expression over the cell's own row giving a name of icons.yaml"),
                                        "bar", Ordered.map("type", "boolean", "description", "true: the data bar of this figure over its leaf cells"),
                                        "heat", Ordered.map("type", "boolean", "description", "true: the colour scale of this figure over its leaf cells"))));
                case "subtotalsAt" -> Ordered.map("type", "string", "enum", com.ash.drishtiplatform.rachana.model.MatrixKeys.SUBTOTALS_AT, "description", words);
                case "valuesOn" -> Ordered.map("type", "string", "enum", com.ash.drishtiplatform.rachana.model.MatrixKeys.VALUES_ON, "description", words);
                case "totalsFrom" -> text(words);
                default -> Ordered.map("type", "boolean", "description", words);
            };
        }
        if (k == PanelKind.CHART && (o.equals("labels") || o.equals("smooth"))) {                                                     // language 1.7, SPEC 2.15.8
            return Ordered.map("type", "boolean", "description", o.equals("labels") ? "true: each mark shows its figure (the painter owns where; language 1.7)"
                    : "true: the line series are curved (line, area and combo; language 1.7)");
        }
        if (k == PanelKind.PIVOT && (o.equals("heat") || o.equals("totals"))) {
            return Ordered.map("type", "boolean", "description", o.equals("heat") ? "Colour each cell by its value" : "false hides the row and column totals");
        }
        if (k == PanelKind.WATERFALL && o.equals("colors")) {
            return Ordered.map("type", "string", "enum", com.ash.drishtiplatform.rachana.model.PanelOptions.WATERFALL_COLORS,
                    "description", "gain-loss (default): rises green, falls red; theme: the theme's positive and negative colours "
                            + "(blue and orange, colour-blind friendly). Totals are neutral");
        }
        if (o.equals("expand") && (k == PanelKind.PIVOT || k == PanelKind.TABLE || k == PanelKind.LADDER)) {
            return Ordered.map("oneOf", List.of(Ordered.map("type", "integer", "minimum", 1), Map.of("const", "all")),
                    "description", "Levels of the tree shown open at first (default 1: only the top level); all opens every level");
        }
        if (k == PanelKind.PIVOT && o.equals("by")) {
            return Ordered.map("oneOf", List.of(Map.of("type", "string"), Ordered.map("type", "array", "minItems", 1,
                    "maxItems", com.ash.drishtiplatform.rachana.model.PanelOptions.MAX_BY, "items", Map.of("type", "string"))),
                    "description", "The field the rows group by, or a list of fields for nested groups with subtotals (▸/▾)");
        }
        if (o.equals(com.ash.drishtiplatform.rachana.model.Panel.PIVOT) && (k == PanelKind.GRID || k == PanelKind.LIVE)) {                  // language 1.7, SPEC 2.15.8
            Map<String, Object> g = pivot();
            g.put("description", com.ash.drishtiplatform.rachana.model.GridPivots.TEXT);
            @SuppressWarnings("unchecked")
            Map<String, Object> gp = (Map<String, Object>) g.get("properties");                                                   // language 1.7, SPEC 2.15.11
            gp.put(com.ash.drishtiplatform.rachana.model.GridKeys.COLUMN_TOTALS_KEY, Ordered.map("type", "string", "enum", com.ash.drishtiplatform.rachana.model.GridKeys.COLUMN_TOTALS,
                    "description", com.ash.drishtiplatform.rachana.model.GridKeys.COLUMN_TOTALS_TEXT));
            return g;
        }
        if (o.equals(com.ash.drishtiplatform.rachana.model.Panel.PIVOT)) {
            return pivot();
        }
        if (k == PanelKind.HISTOGRAM && o.equals("bins")) {
            return Ordered.map("type", "integer", "minimum", 1, "maximum", com.ash.drishtiplatform.rachana.model.PanelOptions.MAX_BINS,
                    "description", "How many bins (default: the square root of the count, 5 to 40)");
        }
        if ((k == PanelKind.TABLE || k == PanelKind.LADDER) && o.equals("levels")) {
            return Ordered.map("type", "array", "minItems", 1, "maxItems", com.ash.drishtiplatform.rachana.model.PanelOptions.MAX_LEVELS,
                    "items", Ordered.map("type", "object", "required", List.of("rows"), "properties", Ordered.map(
                            "rows", text(EL + " giving the rows a row of the level above opens to, read with @ that row (\"@.cashflows\")"),
                            "title", Ordered.map("type", "string", "description", "What the rows of this level are (Cash flows)"),
                            "crumb", text(EL + " naming a row of this level in the breadcrumb ('Flow ' + @.id)"),
                            "columns", Ordered.map("type", "array", "items", Map.of("$ref", "#/$defs/column")))),
                    "description", "Drill down level by level: a row opens to its rows of the next level, with a breadcrumb, the parent row, "
                            + "counts and totals at each level, and an address (#panel=1.6) that can be shared");
        }
        if ((k == PanelKind.TABLE || k == PanelKind.LADDER) && o.equals("empty")) {
            return Ordered.map("type", "string", "description", "The words shown when there are no rows (default: No data available)");
        }
        if (k == PanelKind.TABLE && o.equals("limit")) {
            // one schema serves every kind that has a "limit": a table's is a count, an area's an expression, so no type here
            // (the table's rule, a whole number from 1, is kept by PanelOptions)
            return Map.of("description", TABLE_LIMIT + " Area: a path or expression for the limit line");
        }
        if ((k == PanelKind.KV || k == PanelKind.STATUS) && o.equals("fields") || k == PanelKind.AREA && o.equals("series")) {
            return Ordered.map("type", "array", "description", o.equals("series") ? "The series: { label, value, tone }" : "The fields: { label, bind, fmt, tone }");
        }
        if (k == PanelKind.METRIC && (o.equals("deltaFmt") || o.equals("deltaTone"))) {
            return Ordered.map("type", "string", "description", o.equals("deltaFmt") ? "How the change is formatted (default: the format of value)"
                    : "The change's tone: sign (default: positive green, negative red), status, or a fixed tone such as neg, warn or accent");
        }
        if ((k == PanelKind.METRIC || k == PanelKind.TABLE || k == PanelKind.LADDER) && (o.equals("unit") && k == PanelKind.METRIC || o.equals("caption"))) {
            return Ordered.map("type", "string", "description", o.equals("unit") ? "A short unit shown small beside the figure (USD, bp)"
                    : "Small text under the figure (may hold ${…}); a table's or ladder's own accessible caption, which may differ from the panel's title (SPEC 2.11.22)");
        }
        if (k == PanelKind.CHART && o.equals(com.ash.drishtiplatform.rachana.model.ChartLast.KEY)) {                                     // language 1.7, SPEC 2.15.8
            Map<String, Object> duration = Ordered.map("type", "string", "pattern", com.ash.drishtiplatform.rachana.model.LiveOptions.DURATION_PATTERN);
            Map<String, Object> props = new LinkedHashMap<>();
            props.put("choices", Ordered.map("type", "array", "minItems", 1, "maxItems", com.ash.drishtiplatform.rachana.model.ChartLast.MAX_CHOICES, "items", duration,
                    "description", "The windows a reader may choose, shortest first (30s, 1m, 5m)"));
            props.put("default", Ordered.map("type", "string", "pattern", com.ash.drishtiplatform.rachana.model.LiveOptions.DURATION_PATTERN,
                    "description", "The window shown first: one of the choices (the first when left out)"));
            return Ordered.map("type", "object", "description", com.ash.drishtiplatform.rachana.model.ChartLast.TEXT, "properties", props,
                    "required", List.of("choices"), "additionalProperties", false);
        }
        if (k == PanelKind.CHART && o.equals(com.ash.drishtiplatform.rachana.model.ChartKeys.BUCKET)) {                                  // language 1.8, SPEC 2.16.3
            return Ordered.map("type", "string", "pattern", com.ash.drishtiplatform.rachana.model.LiveOptions.DURATION_PATTERN,
                    "description", com.ash.drishtiplatform.rachana.model.PanelOptions.chartKeyText(o));
        }
        if (k == PanelKind.CHART && com.ash.drishtiplatform.rachana.model.ChartLooks.text(o) != null) {                              // language 1.8, SPEC 2.16.5: the looks
            String words = com.ash.drishtiplatform.rachana.model.ChartLooks.text(o);
            return switch (o) {
                case "labelDensity" -> Ordered.map("type", "integer", "minimum", 1, "maximum", com.ash.drishtiplatform.rachana.model.ChartLooks.MAX_DENSITY, "description", words);
                case "labelPosition" -> Ordered.map("enum", com.ash.drishtiplatform.rachana.model.ChartLooks.POSITIONS, "description", words);
                case "labelStyle" -> Ordered.map("enum", com.ash.drishtiplatform.rachana.model.ChartLooks.LABEL_STYLES, "description", words);
                case "legend" -> Ordered.map("enum", com.ash.drishtiplatform.rachana.model.ChartLooks.LEGENDS, "description", words);
                case "valueAxis" -> Ordered.map("type", "object", "description", words, "properties", Ordered.map("min", Map.of("type", "number"), "max", Map.of("type", "number"),
                        "log", Map.of("type", "boolean"), "gridlines", Map.of("type", "boolean"), "show", Map.of("type", "boolean")), "additionalProperties", false);
                case "categoryAxis" -> Ordered.map("type", "object", "description", words, "properties", Ordered.map("rotate", Ordered.map("type", "integer", "minimum", -90, "maximum", 90),
                        "show", Map.of("type", "boolean")), "additionalProperties", false);
                default -> Ordered.map("type", "object", "description", words, "minProperties", 1,
                        "additionalProperties", Ordered.map("enum", List.copyOf(com.ash.drishtiplatform.rachana.model.ChartLooks.TONES)));
            };
        }
        if (k == PanelKind.CHART && o.equals("split")) {                                                                              // language 1.7 a field; language 1.8 (SPEC 2.16.5) or a mapping
            return Ordered.map("oneOf", List.of(Map.of("type", "string"), Ordered.map("type", "object", "required", List.of("field"), "properties", Ordered.map(
                    "field", Map.of("type", "string"), "columns", Ordered.map("type", "integer", "minimum", 1, "maximum", 6), "max", Ordered.map("type", "integer", "minimum", 2, "maximum", 24),
                    "sharedAxis", Map.of("type", "boolean")), "additionalProperties", false)), "description", com.ash.drishtiplatform.rachana.model.ChartLooks.SPLIT_TEXT);
        }
        if (k == PanelKind.CHART && com.ash.drishtiplatform.rachana.model.PanelOptions.chartKeyText(o) != null) {                     // language 1.7, SPEC 2.15.8
            Map<String, Object> field = Ordered.map("type", "string", "description", com.ash.drishtiplatform.rachana.model.PanelOptions.chartKeyText(o));
            return o.equals(com.ash.drishtiplatform.rachana.model.ChartKeys.SECONDARY)
                    ? Ordered.map("oneOf", List.of(Map.of("type", "string"), Ordered.map("type", "array", "minItems", 1,
                            "maxItems", com.ash.drishtiplatform.rachana.model.ChartKeys.MAX_SECONDARY, "items", Map.of("type", "string"))), "description", field.get("description"))
                    : field;
        }
        if (com.ash.drishtiplatform.rachana.model.Keys17.text(k, o) != null) {                                                       // language 1.7, SPEC 2.15.9
            return text(com.ash.drishtiplatform.rachana.model.Keys17.text(k, o));
        }
        if (k == PanelKind.MAP) {
            switch (o) {
                case "highlight" -> {
                    return Ordered.map("type", "string", "description", EL + " for the country to highlight: an ISO alpha-2 or alpha-3 code, or the English name ($.iso3)");
                }
                case "region" -> {
                    return Ordered.map("type", "string", "description", EL + " for a country: the map then shows that country's regions (ISO 3166-2 codes such as AU-NSW) instead of the world");
                }
                case "link" -> {
                    return Ordered.map("type", "object", "description", "A click on a country opens an entity: { kind: jurisdiction, id: \"JUR-{iso3}\" }. The id template holds {iso3}, {iso2} "
                            + "or (for regions) {code}; a country with no such entity is not clickable and says so on hover");
                }
                case "shade" -> {
                    return Ordered.map("type", "object", "description", "Shade each country by a field of every entity of a kind: { kind: economy, field: $.gdpUsdBn, by: $.iso3, fmt: amount0, label: GDP (USD bn) }. "
                            + "by defaults to $.iso3; the field is read as the caller may see it (a masked field shades nothing)");
                }
                case "unit" -> {
                    return Ordered.map("type", "string", "description", "A short unit shown with the shade values in the legend and the tooltip");
                }
                case "drill" -> {
                    return Ordered.map("type", "boolean", "description", "true: a click on a shaded country zooms to it and draws a crumb back to the world (language 1.8); the world map only");
                }
                default -> { }
            }
        }
        if (k == PanelKind.HISTOGRAM && o.equals("markers")) {
            return Ordered.map("type", "array", "description", "Vertical marker lines: { label, value: <expression>, tone }");
        }
        return Map.of("description", "option of " + k.id() + " panels");
    }

    /** The option as {@code k} takes it: its fixed set when it has one, a whole {@code limit} on a table, else the shared definition. */
    private static Object forKind(PanelKind k, String o, Object shared) {
        if (k == PanelKind.TABLE && o.equals("limit")) {
            return Ordered.map("anyOf", List.of(Ordered.map("type", "integer", "minimum", 1),
                    Ordered.map("type", "string", "pattern", "ctl\\.")), "description", TABLE_LIMIT + " Or an expression over a top-n control (ctl.top).");
        }
        List<String> choices = com.ash.drishtiplatform.rachana.model.PanelOptions.choices(k, o);
        if (choices.isEmpty()) {
            choices = SCHEMA_CHOICES.getOrDefault(k, Map.of()).getOrDefault(o, List.of());
        }
        if (!choices.isEmpty() && !(shared instanceof Map<?, ?> m && m.containsKey("enum"))) {
            return Ordered.map("type", "string", "enum", choices, "description", "One of " + String.join(", ", choices) + " (option of " + k.id() + " panels)");
        }
        return shared;
    }

    /** The options the compiler reads only as text (PanelOptions.LIST_EXPRESSIONS): a number or true/false is refused (RCH-2029). */
    private static final java.util.Set<String> TEXT_ONLY_EXPRESSIONS = Ordered.set("rows", "each", "nodes", "edges", "source", "children", "spark", "totalFrom");
    private static final String TABLE_LIMIT = "Table: rows shown (a whole number from 1; the rest are counted in the more line).";
    /** Options with a fixed set the parser does not police (a different value draws the default): the designer still offers the set. */
    private static final Map<PanelKind, Map<String, List<String>>> SCHEMA_CHOICES = Ordered.map(
            PanelKind.TABS, Map.of("layout", List.of("tabs", "columns")),
            PanelKind.SURFACE, Map.of("view", List.of("heatmap", "3d")));

    /** {@code pivot}: true, or the fields a user may pivot by and the arrangement Pivot (the pivot screen) opens with. */
    private static Map<String, Object> pivot() {
        List<String> aggs = com.ash.drishtiplatform.rachana.model.PivotSpec.AGGREGATIONS;
        Map<String, Object> field = new LinkedHashMap<>();
        field.put("field", text("The field's name (a row path, or any name with a bind)"));
        field.put("bind", text(EL + " over the row (@), for a field that is not a plain path"));
        field.put("label", text("Defaults to the field's name"));
        field.put("fmt", text("A number or date format"));
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("field", text("A field named in fields"));
        value.put("agg", Ordered.map("type", "string", "enum", aggs, "description", "How a cell combines its rows (default sum)"));
        value.put("show", Ordered.map("type", "string", "enum", com.ash.drishtiplatform.rachana.model.PivotSpec.SHOWS,
                "description", "As the value itself, or as a share of its row, column or the total"));
        Map<String, Object> filter = new LinkedHashMap<>();
        filter.put("field", text("A field named in fields"));
        filter.put("values", Ordered.map("type", "array", "description", "The values kept"));
        filter.put("min", Map.of("description", "Lowest kept (a number or a date)"));
        filter.put("max", Map.of("description", "Highest kept (a number or a date)"));
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("fields", Ordered.map("type", "array", "maxItems", com.ash.drishtiplatform.rachana.model.PivotSpec.MAX_FIELDS,
                "description", "The fields a user may pivot by: row paths, or { field, bind, label, fmt } (default: the panel's columns)",
                "items", Ordered.map("type", List.of("string", "object"), "properties", field, "additionalProperties", false)));
        props.put("rows", Ordered.map("type", "array", "maxItems", com.ash.drishtiplatform.rachana.model.PivotSpec.MAX_LEVELS,
                "description", "Fields down the side, outermost first"));
        props.put("columns", Ordered.map("type", "array", "maxItems", com.ash.drishtiplatform.rachana.model.PivotSpec.MAX_LEVELS,
                "description", "Fields across the top, outermost first"));
        props.put("values", Ordered.map("type", "array", "maxItems", com.ash.drishtiplatform.rachana.model.PivotSpec.MAX_VALUES,
                "description", "The numbers in the cells: { field, agg, show }", "items", object(value, List.of("field"))));
        props.put("filters", Ordered.map("type", "array", "description", "Fields to filter by: names, or { field, values } / { field, min, max }",
                "items", Ordered.map("type", List.of("string", "object"), "properties", filter, "additionalProperties", false)));
        props.put("heat", Ordered.map("type", "boolean", "description", "Shade each cell by its value"));
        props.put("chart", Ordered.map("type", "string", "enum", com.ash.drishtiplatform.rachana.model.PivotSpec.CHARTS,
                "description", "Open with a chart of the result"));
        props.put("totals", Ordered.map("type", "boolean", "description", "false hides subtotals and grand totals"));
        props.put(com.ash.drishtiplatform.rachana.model.GridKeys.COLUMN_TOTALS_KEY, Ordered.map("type", "string", "enum", com.ash.drishtiplatform.rachana.model.GridKeys.COLUMN_TOTALS,
                "description", com.ash.drishtiplatform.rachana.model.GridKeys.COLUMN_TOTALS_TEXT));
        props.put("mode", Ordered.map("type", "string", "enum", com.ash.drishtiplatform.rachana.model.PivotSpec.MODES, "description",
                "How the pivot screen opens it: views (the View picker and the compact line, the default), compact or panes"));
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("type", List.of("boolean", "object"));
        o.put("description", "Offer Pivot (the pivot screen): true (by the panel's columns), or { fields, rows, columns, values, filters, heat, chart }");
        o.put("properties", props);
        o.put("additionalProperties", false);
        return o;
    }

    private static Map<String, Object> column(Collection<String> formats) {
        return object(Ordered.map("label", text("Defaults to the field's name"), "bind", text(EL + " over the row (@)"), "fmt", fmt(formats),
                "tone", tone(), "total", Ordered.map("type", "boolean", "description", "Sum it in the total row"),
                "link", Ordered.map("type", "boolean", "description", "Open the entity the value names"),
                "description", text("What the column shows")), List.of("bind"));
    }

    /** Whether the schema is of language level 1.4 or later (null: every level). */
    private static boolean level15(com.ash.drishtiplatform.rachana.profile.Grammar grammar) {
        return grammar.level() == null || com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(grammar.level(), Level15Schema.LEVEL);
    }

    /** The values (number and text) a {@code rachana:} key may hold to declare a level of {@code from} or later that this grammar offers. */
    private static List<Object> declaredFrom(com.ash.drishtiplatform.rachana.profile.Grammar grammar, String from) {
        List<Object> out = new ArrayList<>();
        for (String l : com.ash.drishtiplatform.rachana.profile.Grammar.LEVELS) {
            if (com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(l, from) && (grammar.level() == null || com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(grammar.level(), l))) {
                out.add(new java.math.BigDecimal(l));
                out.add(l);
            }
        }
        return out;
    }

    private static boolean level14(com.ash.drishtiplatform.rachana.profile.Grammar grammar) {
        return grammar.level() == null || com.ash.drishtiplatform.rachana.parse.SutraBlocks.atLeast(grammar.level(), Level14Schema.LEVEL);
    }

    /** Core's properties with each profile key's fragment placed after the key it follows (or last). */
    private static Map<String, Object> withKeys(Map<String, Object> core, com.ash.drishtiplatform.rachana.profile.Grammar grammar) {
        Map<String, Object> out = new LinkedHashMap<>();
        List<com.ash.drishtiplatform.rachana.profile.SutraKey> last = new ArrayList<>();
        core.forEach((name, value) -> {
            out.put(name, value);
            grammar.keys().values().stream().filter(k -> name.equals(k.after())).forEach(k -> out.put(k.name(), k.schema()));
        });
        grammar.keys().values().stream().filter(k -> !out.containsKey(k.name())).forEach(last::add);
        last.forEach(k -> out.put(k.name(), k.schema()));
        return out;
    }

    private static Map<String, Object> object(Map<String, Object> props, List<String> required) {
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("type", "object");
        o.put("properties", props);
        o.put("additionalProperties", false);
        if (!required.isEmpty()) {
            o.put("required", required);
        }
        return o;
    }

    private static Map<String, Object> text(String description) {
        return Ordered.map("type", "string", "description", description);
    }

    private static Map<String, Object> fmt(Collection<String> formats) {
        return Ordered.map("type", "string", "enum", List.copyOf(new TreeSet<>(formats)), "description", "A number or date format");
    }

    private static Map<String, Object> tone() {
        return Ordered.map("description", "Colours the value: a tone name, or (level 1.4, SPEC 2.11.18 item 5) a template whose words are one",
                "anyOf", List.of(Ordered.map("type", "string", "enum", Tones.NAMES), Ordered.map("type", "string", "pattern", "\\$\\{")));
    }
}
