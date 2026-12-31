/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.model.ElementPanel;
import com.ash.drishtiplatform.rachana.model.Ordered;
import com.ash.drishtiplatform.rachana.model.Panel;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Reads a code panel (SPEC 2.20, language level 1.12): {@code kind: code} in a page of an application, its bundle, {@code why}, {@code alt}
 * and its declaration ({@code reads}, {@code state}, {@code emits}, {@code actions}, {@code on}, 2.20.3), and gives its stored form (2.20.6).
 * Codes {@code RCH-2180}..{@code 2187}, each at its node's pointer; a panel refused where it sits is not read further.
 */
final class CodePanels {

    /** The keys a code panel takes. */
    static final Set<String> KEYS = Ordered.set("id", "kind", "bundle", "why", "alt", "reads", "state", "emits", "actions", "on", "title", "description", "area",
            "order", "section", "span", "height", "collapsible", "when", "requires");
    /** Its frame keys: read as every panel's, never stored. */
    static final Set<String> FRAME = Ordered.set("title", "description", "area", "order", "section", "span", "height", "collapsible", "when", "requires");
    static final Pattern NAME = Pattern.compile("[a-z][a-z0-9-]{0,39}");
    static final Pattern BUNDLE = Pattern.compile("sha256:[0-9a-f]{64}");
    static final List<String> FIELD_TYPES = List.of("text", "number", "boolean", "date");
    static final List<String> EFFECTS = List.of("set", "refresh", "fire");
    /** The keys an effect may hold beside its word. */
    static final Set<String> EFFECT_KEYS = Ordered.set("when", "with");
    /** The language's limit of code panels a page (contract O13). */
    static final int MAX_PER_PAGE = 3;
    static final int MAX_READS = 8;
    static final int MAX_IN = 16;
    static final int MAX_OUT = 8;
    static final int MAX_EVENTS = 8;
    static final int MAX_FIELDS = 12;
    static final int MAX_ACTIONS = 4;

    private final ElementPanels.Host host;

    CodePanels(ElementPanels.Host host) {
        this.host = host;
    }

    /** Why a code panel may not sit here, or null: {@code where} names the place ({@code an overlay}, …), null for an allowed one. */
    static String refusedPlace(boolean member, String where) {
        if (!member) {
            return "a code panel sits only in a page of an application (the host mounts it by application, page and panel): this Sutra declares no app:";
        }
        return where == null ? null : "a code panel sits at the top of a page or in a group without each, not in " + where;
    }

    /** The code panel at {@code n}; null when it has a problem (reported). The caller checked where it sits. */
    Panel read(PNode n) {
        Map<String, PNode> m = n.map();
        int before = host.problems();
        for (Map.Entry<String, PNode> e : m.entrySet()) {
            if (!KEYS.contains(e.getKey())) {
                host.problem("RCH-2180", "unknown key '" + e.getKey() + "' in a code panel; it takes " + String.join(", ", KEYS), e.getValue());
            }
        }
        if (host.problems() > before) {
            return null;
        }
        String id = m.get("id") == null ? null : m.get("id").text();
        if (id != null && !NAME.matcher(id).matches()) {
            host.problem("RCH-2180", "a code panel's id matches [a-z][a-z0-9-]{0,39} (the contract's), not '" + id + "'", m.get("id"));
        }
        String bundle = bundle(n);
        String why = plain(n, "why", 10);
        String alt = plain(n, "alt", 3);
        Map<String, Object> reads = reads(m.get("reads"));
        List<List<String>> state = state(m.get("state"));
        Map<String, Map<String, Object>> emits = emits(m.get("emits"));
        List<String> actions = actions(m.get("actions"));
        Map<String, List<Map<String, Object>>> on = null;
        Object onStored = null;
        if (m.get("on") != null && emits != null) {
            onStored = onChecked(m.get("on"), emits);
            if (onStored != null) {
                on = host.effects().lists(m.get("on"), new ArrayList<>(emits.keySet()), true, "a code panel");
            }
        }
        if (host.problems() > before) {
            return null;
        }
        Map<String, PNode> rest = new LinkedHashMap<>();
        rest.put("id", m.get("id"));
        rest.put("kind", new PNode("host", m.get("kind").line(), m.get("kind").column()));
        FRAME.forEach(k -> {
            if (m.get(k) != null) {
                rest.put(k, m.get(k));
            }
        });
        Panel base = host.frame(new PNode(rest, n.line(), n.column()));
        if (base == null || host.problems() > before) {
            return null;
        }
        Map<String, Object> stored = com.ash.drishtiplatform.rachana.app.CodeDeclarations.stored(id, bundle, why, alt, reads, state.get(0), state.get(1),
                emits, actions, cast(onStored));
        Map<String, Object> o = new LinkedHashMap<>(base.options());
        o.put(ElementPanel.CODE_KEY, Boolean.TRUE);
        o.put("alt", alt);
        o.put(ElementPanel.WHY, why);
        o.put(ElementPanel.DECLARATION, stored);
        if (on != null && !on.isEmpty()) {
            o.put(com.ash.drishtiplatform.rachana.model.Effects.HOST_ON, Ordered.copy(on));
        }
        return new Panel(base.id(), base.kind(), base.title(), base.key(), base.code(), base.area(), base.infer(), base.columns(), base.body(), o, base.location(),
                base.parts(), base.wiring(), base.srcLine());
    }

    @SuppressWarnings("unchecked")
    private static Map<String, ?> cast(Object o) {
        return (Map<String, ?>) o;
    }

    private String bundle(PNode n) {
        PNode b = n.map().get("bundle");
        if (b == null) {
            host.problem("RCH-2181", "a code panel names its bundle: bundle: \"sha256:<64 lower-case hex digits>\", the SHA-256 of the script's bytes", n);
            return null;
        }
        String t = b.value() instanceof String s ? s : null;
        if (t == null || !BUNDLE.matcher(t).matches()) {
            host.problem("RCH-2181", "bundle is sha256: and 64 lower-case hex digits, not '" + (t == null ? b.plain() : t) + "'", b);
            return null;
        }
        return t;
    }

    /** {@code why} or {@code alt}: plain text of {@code min} to 300 characters, not a template. */
    private String plain(PNode n, String key, int min) {
        PNode v = n.map().get(key);
        String what = "why".equals(key) ? "why no Core kind and no element serves" : "the text alternative a reader without the panel gets";
        if (v == null) {
            host.problem("RCH-2182", "a code panel writes " + key + ": " + what + " (" + min + " to 300 characters)", n);
            return null;
        }
        String t = v.value() instanceof String s ? s : null;
        if (t == null || t.contains("${")) {
            host.problem("RCH-2182", key + " is plain text, not a template or another value", v);
            return null;
        }
        int len = t.codePointCount(0, t.length());
        if (len < min || len > 300) {
            host.problem("RCH-2182", key + " is " + min + " to 300 characters; this one has " + len, v);
            return null;
        }
        return t;
    }

    // ---- reads (RCH-2183) -----------------------------------------------------------------------------------------------------------

    private Map<String, Object> reads(PNode r) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (r == null) {
            return out;
        }
        if (!r.isMap()) {
            host.problem("RCH-2183", "reads maps a local name to an entry of the page's data:", r);
            return null;
        }
        if (r.map().size() > MAX_READS) {
            host.problem("RCH-2183", "a code panel reads at most " + MAX_READS + " entries; this one names " + r.map().size(), r);
            return null;
        }
        PNode data = host.dataNode();
        boolean ok = true;
        for (Map.Entry<String, PNode> e : r.map().entrySet()) {
            String name = e.getKey();
            PNode v = e.getValue();
            if (!NAME.matcher(name).matches()) {
                host.problem("RCH-2183", "the local name '" + name + "' matches [a-z][a-z0-9-]{0,39}", v);
                ok = false;
                continue;
            }
            String id = v.value() instanceof String s ? s : null;
            PNode entry = id == null || data == null ? null : data.map().get(id);
            if (entry == null) {
                host.problem("RCH-2183", "reads names " + (id == null ? "no entry" : "'" + id + "', which is not an entry of the page's data:")
                        + (data == null || data.map().isEmpty() ? "" : " (it has " + String.join(", ", data.map().keySet()) + ")"), v);
                ok = false;
                continue;
            }
            if (!entry.isMap() || entry.map().get("table") == null) {
                host.problem("RCH-2183", "the entry '" + id + "' is not a server table: a code panel reads only an entry { table, key? } (the bridge reads its rows a page at a time)", v);
                ok = false;
                continue;
            }
            List<String> extra = new ArrayList<>();
            entry.map().keySet().forEach(k -> {
                if (!"table".equals(k) && !"key".equals(k)) {
                    extra.add(k);
                }
            });
            if (!extra.isEmpty()) {
                host.problem("RCH-2183", "the entry '" + id + "' holds " + String.join(", ", extra) + ": an entry a code panel reads is exactly { table, key? } (the bridge "
                        + "reads nothing else); give the panel an entry of its own over the same table", v);
                ok = false;
                continue;
            }
            out.put(name, id);
        }
        return ok ? out : null;
    }

    // ---- state (RCH-2184) -----------------------------------------------------------------------------------------------------------

    private List<List<String>> state(PNode s) {
        List<List<String>> out = new ArrayList<>(List.of(new ArrayList<>(), new ArrayList<>()));
        if (s == null) {
            return out;
        }
        if (!s.isMap() || s.map().keySet().stream().anyMatch(k -> !"in".equals(k) && !"out".equals(k))) {
            host.problem("RCH-2184", "state is { in: [<state id>], out: [<state id>] }", s);
            return out;
        }
        Set<String> ins = new LinkedHashSet<>();
        for (int part = 0; part < 2; part++) {
            String key = part == 0 ? "in" : "out";
            PNode list = s.map().get(key);
            if (list == null) {
                continue;
            }
            int max = part == 0 ? MAX_IN : MAX_OUT;
            if (!list.isList()) {
                host.problem("RCH-2184", "state." + key + " is a list of state ids", list);
                continue;
            }
            if (list.list().size() > max) {
                host.problem("RCH-2184", "state." + key + " names at most " + max + " states; this one names " + list.list().size(), list);
                continue;
            }
            Set<String> seen = new LinkedHashSet<>();
            for (PNode item : list.list()) {
                String id = item.value() instanceof String t ? t : null;
                String why = id == null ? "a state id" : stateProblem(id);
                if (why == null && !seen.add(id)) {
                    why = "'" + id + "' is written twice";
                }
                if (why == null && part == 1 && ins.contains(id)) {
                    why = "'" + id + "' is in both in and out; write it once, in out (an out state is readable too)";
                }
                if (why != null) {
                    host.problem("RCH-2184", "state." + key + ": " + why, item);
                    continue;
                }
                if (part == 0) {
                    ins.add(id);
                }
                out.get(part).add(id);
            }
        }
        return out;
    }

    /** Why the state {@code id} cannot be named, or null. */
    private String stateProblem(String id) {
        String page = host.states().get(id);
        Map<String, String> app = host.appStates();
        String inApp = app == null ? null : app.get(id);
        if (page != null && inApp != null) {
            return "'" + id + "' is a state of the page and of the application: the name is ambiguous; rename one";
        }
        String type = page != null ? page : inApp;
        if (type == null) {
            return "'" + id + "' is not a state of the page" + (app == null ? "" : " or of the application");
        }
        if (!com.ash.drishtiplatform.rachana.model.StateEntry.TYPES.contains(type)) {
            return "'" + id + "' is of type " + type + "; the bridge holds " + String.join(", ", com.ash.drishtiplatform.rachana.model.StateEntry.TYPES);
        }
        return null;
    }

    // ---- emits (RCH-2185) -----------------------------------------------------------------------------------------------------------

    private Map<String, Map<String, Object>> emits(PNode e) {
        Map<String, Map<String, Object>> out = new LinkedHashMap<>();
        if (e == null) {
            return out;
        }
        if (!e.isMap()) {
            host.problem("RCH-2185", "emits maps an event name to its fields { <field>: text | number | boolean | date }", e);
            return null;
        }
        if (e.map().size() > MAX_EVENTS) {
            host.problem("RCH-2185", "a code panel emits at most " + MAX_EVENTS + " events; this one names " + e.map().size(), e);
            return null;
        }
        boolean ok = true;
        for (Map.Entry<String, PNode> ev : e.map().entrySet()) {
            PNode fields = ev.getValue();
            if (!NAME.matcher(ev.getKey()).matches()) {
                host.problem("RCH-2185", "the event name '" + ev.getKey() + "' matches [a-z][a-z0-9-]{0,39}", fields);
                ok = false;
                continue;
            }
            if (!fields.isMap() || fields.map().size() > MAX_FIELDS) {
                host.problem("RCH-2185", "the event '" + ev.getKey() + "' maps at most " + MAX_FIELDS + " fields to their types", fields);
                ok = false;
                continue;
            }
            Map<String, Object> typed = new LinkedHashMap<>();
            for (Map.Entry<String, PNode> f : fields.map().entrySet()) {
                String t = f.getValue().value() instanceof String s ? s : null;
                if (t == null || !FIELD_TYPES.contains(t) || !EffectsReader.ID.matcher(f.getKey()).matches()) {
                    host.problem("RCH-2185", "the field '" + f.getKey() + "' of '" + ev.getKey() + "' is text, number, boolean or date, not '" + f.getValue().plain() + "'",
                            f.getValue());
                    ok = false;
                    continue;
                }
                typed.put(f.getKey(), t);
            }
            out.put(ev.getKey(), typed);
        }
        return ok ? out : null;
    }

    // ---- actions (RCH-2186) ---------------------------------------------------------------------------------------------------------

    private List<String> actions(PNode a) {
        List<String> out = new ArrayList<>();
        if (a == null) {
            return out;
        }
        if (!a.isList()) {
            host.problem("RCH-2186", "actions is a list of action names of the application", a);
            return out;
        }
        if (a.list().size() > MAX_ACTIONS) {
            host.problem("RCH-2186", "a code panel asks for at most " + MAX_ACTIONS + " actions; this one names " + a.list().size(), a);
            return out;
        }
        com.ash.drishtiplatform.rachana.app.AppDocument app = host.app();
        com.ash.drishtiplatform.rachana.app.ActionContracts contracts = host.actions();
        for (PNode item : a.list()) {
            String name = item.value() instanceof String s ? s : null;
            String why = null;
            if (name == null || app == null || !app.actions().contains(name)) {
                why = "'" + (name == null ? item.plain() : name) + "' is not an action of the application" + (app == null || app.actions().isEmpty() ? ""
                        : " (it lists " + String.join(", ", app.actions()) + ")");
            } else if (contracts == null || contracts.get(name) == null) {      // an unknown contract is refused, never passed (gate GB)
                why = "'" + name + "' has no action contract the host knows: a code panel asks only for a write contract it can name";
            } else if (!contracts.get(name).write()) {
                why = "'" + name + "' is a contract of mode " + contracts.get(name).mode() + ": a code panel asks only for a write (a compute contract is a what-if entry's)";
            } else if (contracts.get(name).more().once()) {         // level 1.13 (SPEC 2.21.3, 2.21.12)
                why = "'" + name + "' makes a value the reader sees once: a code panel never asks for such a write";
            } else if (contracts.get(name).hasInput("secret") || contracts.get(name).hasInput("file") || contracts.get(name).hasInput("records")) {
                why = "'" + name + "' takes a secret, a file or records: a code panel never asks for such a contract (SPEC 2.21.12)";
            } else if (out.contains(name)) {
                why = "'" + name + "' is written twice";
            }
            if (why != null) {
                host.problem("RCH-2186", why, item);
                continue;
            }
            out.add(name);
        }
        return out;
    }

    // ---- on (RCH-2187) --------------------------------------------------------------------------------------------------------------

    /** The {@code on} lists as stored (plain, as written); null when they have a problem (reported). */
    private Object onChecked(PNode on, Map<String, Map<String, Object>> emits) {
        if (!on.isMap()) {
            host.problem("RCH-2187", "on maps an emitted event to an effect list", on);
            return null;
        }
        boolean ok = true;
        for (Map.Entry<String, PNode> e : on.map().entrySet()) {
            Map<String, Object> fields = emits.get(e.getKey());
            if (fields == null) {
                host.problem("RCH-2187", "'" + e.getKey() + "' is not an event the panel emits" + (emits.isEmpty() ? " (it emits none)" : " (it emits "
                        + String.join(", ", emits.keySet()) + ")"), e.getValue());
                ok = false;
                continue;
            }
            if (!e.getValue().isList()) {
                continue;                                              // the effect list's own words (EffectsReader)
            }
            for (PNode effect : e.getValue().list()) {
                if (!effect.isMap()) {
                    continue;
                }
                for (Map.Entry<String, PNode> k : effect.map().entrySet()) {
                    if (!EFFECTS.contains(k.getKey()) && !EFFECT_KEYS.contains(k.getKey())) {
                        host.problem("RCH-2187", "a code panel's on: runs set, refresh and fire only (with a when), not " + k.getKey()
                                + ": every other gesture is the page's, wired to a panel the reader sees", k.getValue());
                        ok = false;
                    }
                }
                if (!eventFields(effect, null, fields, e.getKey())) {
                    ok = false;
                }
            }
        }
        return ok ? com.ash.drishtiplatform.rachana.app.CodeDeclarations.sortKeys(on.plain()) : null;
    }

    /** Each {@code event.<field>} under {@code n} is a field {@code emits} declares; false when one is not (reported). */
    private boolean eventFields(PNode n, String key, Map<String, Object> fields, String event) {
        if (n.isMap()) {
            boolean ok = true;
            for (Map.Entry<String, PNode> e : n.map().entrySet()) {
                if (("state".equals(e.getKey()) || "fire".equals(e.getKey()) || "data".equals(e.getKey())) && e.getValue().isScalar()) {
                    continue;
                }
                ok &= eventFields(e.getValue(), e.getKey(), fields, event);
            }
            return ok;
        }
        if (n.isList()) {
            boolean ok = true;
            for (PNode x : n.list()) {
                ok &= eventFields(x, key, fields, event);
            }
            return ok;
        }
        if (!(n.value() instanceof String src) || !src.contains("event")) {
            return true;
        }
        for (String path : com.ash.drishtiplatform.rachana.el.TaintText.eventPaths(src, src.contains("${"))) {
            String why = path.isEmpty() ? "event alone is not read; name a field the event declares"
                    : path.contains(".") ? "'event." + path + "': a field of an emitted event is a plain value, read whole"
                    : fields.containsKey(path) ? null : "'event." + path + "' is not a field of '" + event + "' (it declares "
                            + (fields.isEmpty() ? "none" : String.join(", ", fields.keySet())) + ")";
            if (why != null) {
                host.problem("RCH-2187", why, n);
                return false;
            }
        }
        return true;
    }
}
