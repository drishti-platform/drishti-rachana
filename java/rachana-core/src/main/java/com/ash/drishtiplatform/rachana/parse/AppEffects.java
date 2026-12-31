/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.app.ActionContracts;
import com.ash.drishtiplatform.rachana.model.AppKeys;
import com.ash.drishtiplatform.rachana.model.SourceLocation;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The effects language level 1.10 builds (SPEC 2.18.3: {@code go}, {@code submit}, {@code refresh}, {@code fire}, {@code export},
 * {@code copy}), a page's {@code on:} (2.18.4), the checks of {@code host:} against an action contract (2.18.9) and of a state an effect
 * writes ({@code app.state.<id>}, {@code flow.status}, {@code flow.step}). Each reads against the page being read ({@link AppPage}) and
 * reports at the node where the problem is written, with its pointer.
 */
final class AppEffects {

    private AppEffects() {}

    private static final Pattern NUMBER = Pattern.compile("-?[0-9]+(\\.[0-9]+)?([eE][-+]?[0-9]+)?");
    private static final Pattern TEXT = Pattern.compile("'([^']*)'");

    /** One of the six effects read: {@code {do, ...}}, or null when it has a problem (reported). {@code x} is the effect's mapping. */
    static Map<String, Object> read(AppPage page, String word, PNode v, PNode x) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("do", word);
        switch (word) {
            case "go" -> {
                if (!page.member()) {
                    page.problem("RCH-2155", "'go' opens a page of an application: this Sutra declares no app: (a page of the host is opened by a route link)", x);
                    return null;
                }
                Links113.Target other = v != null && v.isMap() ? Links113.go(page, v, x) : null;   // level 1.13 (SPEC 2.21.10): a page of another application
                if (v != null && v.isMap() && other == null) {
                    return null;
                }
                if (other != null) {
                    out.put("app", other.app());
                }
                String target = other != null ? other.page() : v == null || !v.isScalar() ? null : v.text();
                if (other == null && (target == null || page.app != null && !page.app.pages().containsKey(target))) {
                    page.problem("RCH-2144", "go names a page of the application" + (page.app == null ? "" : " (it has " + String.join(", ", page.app.pages().keySet()) + ")")
                            + ", not '" + (target == null ? "" : target) + "'", v == null ? x : v);
                    return null;
                }
                out.put("page", target);
                Map<String, String> argsAt = new LinkedHashMap<>();
                PNode a = x.map().get("args");
                if (a != null) {
                    if (!a.isMap()) {
                        page.problem("RCH-2144", "go's args map the page's arguments to expressions ({ id: \"@.id\" })", a);
                        return null;
                    }
                    Map<String, String> args = new LinkedHashMap<>();
                    for (Map.Entry<String, PNode> e : a.map().entrySet()) {
                        String expr = EffectsReader.expression(e.getValue());
                        if (expr == null || !EffectsReader.ID.matcher(e.getKey()).matches()) {
                            page.problem("RCH-2144", "go's argument '" + e.getKey() + "' is a name with an expression", e.getValue());
                            return null;
                        }
                        args.put(e.getKey(), expr);
                        argsAt.put(e.getKey(), page.pointer(e.getValue()));
                    }
                    out.put("args", args);
                }
                PNode t = x.map().get("target");
                if (t != null) {
                    if (!t.isScalar() || !AppKeys.TARGETS.contains(t.text())) {
                        page.problem("RCH-2029", "go's target is same or new, not '" + t.value() + "'", t);
                        return null;
                    }
                    out.put("target", t.text());
                }
                PNode at = other != null ? v.map().get("page") : v;
                page.gos.add(new AppPage.Go(target, argsAt, page.pointer(at), loc(page, at), other == null ? null : other.app()));   // 1.13: checkApp reads a link to another application too
            }
            case "submit" -> {
                String id = v == null || !v.isScalar() ? null : v.text();
                if (page.fragment) {
                    page.problem("RCH-2146", "a typed fragment sends no form of the page it is used in", v == null ? x : v);
                    return null;
                }
                if (id == null || !page.sendable.contains(id)) {
                    page.problem("RCH-2146", "submit names a form or a flow panel of the page" + (page.sendable.isEmpty() ? " (it has none)"
                            : " (it has " + String.join(", ", page.sendable) + ")") + ", not '" + (id == null ? "" : id) + "'", v == null ? x : v);
                    return null;
                }
                if (id.equals(page.panel)) {
                    page.problem("RCH-2146", "the panel '" + id + "' would send itself again: its own lists run after it is sent", v);
                    return null;
                }
                out.put("panel", id);
            }
            case "refresh" -> {
                if (v != null && v.isScalar() && "page".equals(v.text())) {
                    out.put("scope", "page");
                    return out;
                }
                if (v == null || !v.isMap() || v.map().size() != 1 || !(v.map().containsKey("panels") || v.map().containsKey("data"))) {
                    page.problem("RCH-2147", "refresh is page, { panels: [ids] } or { data: [names] }", v == null ? x : v);
                    return null;
                }
                String scope = v.map().containsKey("panels") ? "panels" : "data";
                PNode l = v.map().get(scope);
                if (!l.isList() || l.list().isEmpty()) {
                    page.problem("RCH-2147", "refresh." + scope + " lists one or more " + ("panels".equals(scope) ? "panels" : "data: entries") + " of the page", l);
                    return null;
                }
                List<String> names = new ArrayList<>();
                java.util.Collection<String> has = "panels".equals(scope) ? page.panels.keySet() : page.data;
                for (PNode n : l.list()) {
                    if (!n.isScalar() || n.text() == null || !has.contains(n.text())) {
                        page.problem("RCH-2147", "refresh names " + ("panels".equals(scope) ? "a panel" : "a data: entry") + " of the page"
                                + (has.isEmpty() ? " (it has none)" : " (it has " + String.join(", ", has) + ")") + ", not '" + n.value() + "'", n);
                        return null;
                    }
                    names.add(n.text());
                }
                out.put("scope", scope);
                out.put("names", names);
            }
            case "fire" -> {
                if (!page.member()) {
                    page.problem("RCH-2155", "'fire' sends an event of an application: this Sutra declares no app:", x);
                    return null;
                }
                String name = v == null || !v.isScalar() ? null : v.text();
                Map<String, String> declared = page.app == null || name == null ? null : page.app.events().get(name);
                if (name == null || page.app != null && declared == null) {
                    page.problem("RCH-2145", "fire names an event the application declares" + (page.app == null ? "" : page.app.events().isEmpty() ? " (it declares none)"
                            : " (" + String.join(", ", page.app.events().keySet()) + ")") + ", not '" + (name == null ? "" : name) + "'", v == null ? x : v);
                    return null;
                }
                out.put("name", name);
                PNode with = x.map().get("with");
                Map<String, String> payload = new LinkedHashMap<>();
                if (with != null) {
                    if (!with.isMap()) {
                        page.problem("RCH-2145", "fire's with maps the event's fields to expressions", with);
                        return null;
                    }
                    for (Map.Entry<String, PNode> e : with.map().entrySet()) {
                        String expr = EffectsReader.expression(e.getValue());
                        if (declared != null && !declared.containsKey(e.getKey())) {
                            page.problem("RCH-2145", "the event " + name + " carries " + String.join(", ", declared.keySet()) + ", not '" + e.getKey() + "'", e.getValue());
                            return null;
                        }
                        if (expr == null) {
                            page.problem("RCH-2145", "fire's with." + e.getKey() + " is an expression", e.getValue());
                            return null;
                        }
                        payload.put(e.getKey(), expr);
                    }
                }
                if (declared != null) {
                    List<String> missing = declared.keySet().stream().filter(f -> !payload.containsKey(f)).toList();
                    if (!missing.isEmpty()) {
                        page.problem("RCH-2145", "the event " + name + " carries every field it declares: give " + String.join(", ", missing), with == null ? x : with);
                        return null;
                    }
                }
                if (!payload.isEmpty() || with != null) {
                    out.put("with", payload);
                }
                page.fires.add(name);
            }
            case "export" -> {
                if (v == null || !v.isMap()) {
                    page.problem("RCH-2148", "export is { panel: <id>, format: csv | xlsx | pdf, name?: <template> }", v == null ? x : v);
                    return null;
                }
                for (String k : v.map().keySet()) {
                    if (!List.of("panel", "format", "name").contains(k)) {
                        page.problem("RCH-2011", "unknown key '" + k + "' in export; it takes panel, format, name", v.map().get(k));
                        return null;
                    }
                }
                PNode p = v.map().get("panel");
                PNode f = v.map().get("format");
                if (p == null || f == null) {
                    page.problem("RCH-2148", "export names its panel and its format: { panel: <id>, format: csv | xlsx | pdf }", v);
                    return null;
                }
                String id = p.isScalar() ? p.text() : null;
                if (id == null || !page.panels.containsKey(id)) {
                    page.problem("RCH-2148", "export names a panel of the page" + (page.panels.isEmpty() ? "" : " (it has " + String.join(", ", page.panels.keySet()) + ")")
                            + ", not '" + p.value() + "'", p);
                    return null;
                }
                String kind = page.panels.get(id);
                if (AppKeys.NO_DATA.contains(kind) || page.hostKinds.contains(kind)) {
                    page.problem("RCH-2148", "the panel '" + id + "' (" + kind + ") has no data to export", p);
                    return null;
                }
                if (!f.isScalar() || !AppKeys.EXPORT_FORMATS.contains(f.text())) {
                    page.problem("RCH-2148", "export's format is one of " + String.join(", ", AppKeys.EXPORT_FORMATS) + ", not '" + f.value() + "'", f);
                    return null;
                }
                out.put("panel", id);
                out.put("format", f.text());
                PNode n = v.map().get("name");
                if (n != null) {
                    if (!n.isScalar() || n.text() == null) {
                        page.problem("RCH-2148", "export's name is a template: the file's name without its ending", n);
                        return null;
                    }
                    out.put("name", n.text());
                }
            }
            case "copy" -> {
                if (v == null || !v.isScalar() || v.text() == null) {
                    page.problem("RCH-2148", "copy is a template: the words put on the reader's clipboard (copy: \"Breach ${@.id}\")", v == null ? x : v);
                    return null;
                }
                out.put("text", v.text());
            }
            default -> throw new IllegalArgumentException(word);
        }
        return out;
    }

    /**
     * {@code host:} at level 1.10 (SPEC 2.18.9): in a page of an application the action is one its {@code actions:} lists; a contract of that
     * name (where the host gave its contracts) is checked: its mode, its inputs, the literals given. False when it has a problem (reported).
     * The effect gains {@code contract: {mode, approval?}} where the action is a contract.
     */
    static boolean host(AppPage page, Map<String, Object> out, PNode name, PNode with) {
        String action = String.valueOf(out.get("action"));
        if (page.member() && page.app != null && !page.app.actions().contains(action)) {
            page.problem("RCH-2154", "the application does not list the action '" + action + "'" + (page.app.actions().isEmpty() ? " (its actions: is empty)"
                    : " (it lists " + String.join(", ", page.app.actions()) + ")"), name);
            return false;
        }
        ActionContracts.Contract c = page.contracts == null ? null : page.contracts.get(action);
        if (c == null) {
            if (page.member() && page.app != null && page.contracts != null) {
                List<String> near = page.contracts.nearest(action);
                page.problem("RCH-2154", "no action contract is called '" + action + "'" + (near.isEmpty() ? "" : " (did you mean '" + near.get(0) + "'?)"), name);
                return false;
            }
            return true;
        }
        if (c.upload()) {                                                // level 1.13 (SPEC 2.21.4)
            page.problem(com.ash.drishtiplatform.rachana.model.AppKeys113.UPLOAD, "'" + action + "' is an upload contract: it is the door of a file field (upload:), never run by host:", name);
            return false;
        }
        if (!c.write() && !c.job()) {
            page.problem("RCH-2154", "'" + action + "' is a compute contract: it answers rows for a what-if entry and is never run by host:", name);
            return false;
        }
        if (!inputs(page, c, with, "RCH-2154", "host: " + action)) {
            return false;
        }
        Map<String, Object> contract = new LinkedHashMap<>();
        contract.put("mode", c.mode());
        if (c.job() && !c.more().changes()) {
            contract.put("changes", false);                              // level 1.13 (SPEC 2.21.13): a job that changes nothing
        }
        if (c.approval() != null && !"none".equals(c.approval())) {
            contract.put("approval", c.approval());
        }
        out.put("contract", contract);
        return true;
    }

    /**
     * The inputs written against a contract's: each one it declares, every required one given, a literal of its type within its
     * {@code values}, {@code min} and {@code max}. False when one does not fit (reported with {@code code}).
     */
    static boolean inputs(AppPage page, ActionContracts.Contract c, PNode with, String code, String who) {
        boolean ok = true;
        Map<String, PNode> given = with != null && with.isMap() ? with.map() : Map.of();
        for (Map.Entry<String, PNode> e : given.entrySet()) {
            if (!c.input().containsKey(e.getKey())) {
                page.problem(code, who + ": the contract takes " + (c.input().isEmpty() ? "no input" : String.join(", ", c.input().keySet())) + ", not '" + e.getKey() + "'", e.getValue());
                ok = false;
            }
        }
        List<String> missing = new ArrayList<>();
        c.input().forEach((k, in) -> {
            if (in.required() && !given.containsKey(k)) {
                missing.add(k);
            }
        });
        if (!missing.isEmpty()) {
            page.problem(code, who + ": give every input the contract requires: " + String.join(", ", missing), with);
            ok = false;
        }
        if (!ok) {
            return false;
        }
        for (Map.Entry<String, PNode> e : given.entrySet()) {
            String bad = literal(c.input().get(e.getKey()), e.getValue());
            if (bad != null) {
                page.problem(code, who + ": the input " + e.getKey() + " " + bad, e.getValue());
                return false;
            }
        }
        return true;
    }

    /** What is wrong with a literal for an input (null when it fits, or it is an expression the server checks when the action runs). */
    static String literal(ActionContracts.Input in, PNode n) {
        if (in == null || n == null || !n.isScalar()) {
            return null;
        }
        Object v = n.value();
        Object lit = null;
        if (v instanceof Number || v instanceof Boolean) {
            lit = v;
        } else if (v instanceof String s) {
            String t = s.trim();
            java.util.regex.Matcher m = TEXT.matcher(t);
            if (m.matches()) {
                lit = m.group(1);
            } else if (NUMBER.matcher(t).matches()) {
                lit = new java.math.BigDecimal(t);
            } else if ("true".equals(t) || "false".equals(t)) {
                lit = Boolean.valueOf(t);
            } else {
                return null;                                              // an expression: checked by the server when the action runs
            }
        }
        if (lit == null) {
            return null;
        }
        switch (in.type()) {
            case "text", "date" -> {
                if (!(lit instanceof String s)) {
                    return "is " + in.type() + ", not '" + lit + "'";
                }
                if (in.values() != null && !in.values().isEmpty() && !in.values().contains(s)) {
                    return "is one of " + String.join(", ", in.values()) + ", not '" + s + "'";
                }
            }
            case "number", "integer" -> {
                java.math.BigDecimal d = lit instanceof Number num ? new java.math.BigDecimal(num.toString()) : null;
                if (d == null) {
                    return "is a number, not '" + lit + "'";
                }
                if ("integer".equals(in.type()) && d.stripTrailingZeros().scale() > 0) {
                    return "is a whole number, not " + lit;
                }
                if (in.min() != null && d.compareTo(new java.math.BigDecimal(in.min().toString())) < 0) {
                    return "is at least " + in.min() + ", not " + lit;
                }
                if (in.max() != null && d.compareTo(new java.math.BigDecimal(in.max().toString())) > 0) {
                    return "is at most " + in.max() + ", not " + lit;
                }
            }
            case "boolean" -> {
                if (!(lit instanceof Boolean)) {
                    return "is true or false, not '" + lit + "'";
                }
            }
            default -> {
                return lit instanceof String || lit instanceof Number || lit instanceof Boolean ? "is a " + in.type() + ", not a single value" : null;
            }
        }
        return null;
    }

    /**
     * The state an effect writes, checked where it is written (level 1.10): {@code app.state.<id>} names a state the application holds
     * ({@code RCH-2020}); {@code flow.status} and {@code flow.step} are the server's ({@code RCH-2150}). False when it has a problem.
     */
    static boolean target(AppPage page, String state, PNode at, String word) {
        if (state == null) {
            return true;
        }
        if (("flow.status".equals(state) || "flow.step".equals(state)) && page.inFlow) {
            page.problem("RCH-2150", word + " writes " + state + ", which the server keeps: a reader moves between steps with the flow's own buttons, "
                    + "and a status is decided through a write contract", at);
            return false;
        }
        if (state.startsWith(AppKeys.STATE_PREFIX) && page.app != null) {
            String id = state.substring(AppKeys.STATE_PREFIX.length());
            if (!page.app.state().containsKey(id)) {
                page.problem("RCH-2020", word + " writes the application state '" + id + "', which the application does not hold"
                        + (page.app.state().isEmpty() ? "" : " (it holds " + String.join(", ", page.app.state().keySet()) + ")"), at);
                return false;
            }
            if ("toggle".equals(word) && !"boolean".equals(page.app.state().get(id).type())) {
                page.problem("RCH-2020", "toggle names the application state '" + id + "', which is not a boolean", at);
                return false;
            }
        }
        return true;
    }

    /** Whether a state write was checked where it was written (it is not checked again against the page's own state). */
    static boolean checkedHere(String state) {
        AppPage page = AppPage.current();
        return page != null && state.startsWith(AppKeys.STATE_PREFIX) && page.app != null;
    }

    /**
     * A page's {@code on:} (SPEC 2.18.4): {@code enter} and the application's events, each an effect list of only what no gesture needs.
     * Null when it has a problem (reported).
     */
    static Map<String, List<Map<String, Object>>> pageOn(AppPage page, EffectsReader reader, PNode on) {
        int before = page.problems.size();
        if (!on.isMap()) {
            page.problem("RCH-2012", "on: maps enter or an event of the application to a list of effects", on);
            return null;
        }
        Map<String, List<Map<String, Object>>> out = new LinkedHashMap<>();
        for (Map.Entry<String, PNode> e : on.map().entrySet()) {
            String trigger = e.getKey();
            if (page.at113 && Notices113.TRIGGER.equals(trigger)) {                    // level 1.13 (SPEC 2.21.5): a notice from the server
                List<Map<String, Object>> entries = Notices113.read(page, reader, e.getValue());
                if (entries != null && !entries.isEmpty()) {
                    out.put(trigger, entries);
                }
                continue;
            }
            if (!AppKeys.ENTER.equals(trigger) && (page.app == null || !page.app.events().containsKey(trigger))) {
                if (page.app != null) {
                    page.problem("RCH-2145", "a page hears enter or an event the application declares" + (page.app.events().isEmpty() ? " (it declares none)"
                            : " (" + String.join(", ", page.app.events().keySet()) + ")") + ", not '" + trigger + "'", e.getValue());
                }
                continue;
            }
            page.hears.putIfAbsent(trigger, page.pointer(e.getValue()) == null ? "/on/" + trigger : page.pointer(e.getValue()));
            if (!e.getValue().isList()) {
                page.problem("RCH-2012", "on." + trigger + " is a list of effects, run in order", e.getValue());
                continue;
            }
            Map<String, String> payload = AppKeys.ENTER.equals(trigger) ? Map.of() : page.app.events().get(trigger);
            List<Map<String, Object>> list = new ArrayList<>();
            for (PNode x : e.getValue().list()) {
                if (!eventFields(page, trigger, payload, x)) {
                    continue;
                }
                String word = x.isMap() ? x.map().keySet().stream().filter(k -> !"when".equals(k) && !com.ash.drishtiplatform.rachana.model.Effects.EXTRAS_110.contains(k))
                        .findFirst().orElse(null) : null;
                if (word != null && !AppKeys.PAGE_ON_EFFECTS.contains(word) && (AppKeys.EFFECTS.contains(word) || "host".equals(word))) {
                    page.problem("RCH-2157", "a page's on: runs because the page opened or an event came, not because the reader did something: it takes "
                            + String.join(", ", AppKeys.PAGE_ON_EFFECTS) + ", not '" + word + "'", x);
                    continue;
                }
                if ("set".equals(word) && x.map().get("set").isScalar()) {
                    page.problem("RCH-2012", "a page's on: writes state, never a control: set: { state: <id>, to: <expression> }", x);
                    continue;
                }
                Object one = reader.effect(x, false, true);
                if (one instanceof Map<?, ?>) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> m = (Map<String, Object>) one;
                    list.add(m);
                }
            }
            if (!list.isEmpty()) {
                out.put(trigger, list);
            }
        }
        return page.problems.size() > before ? null : out;
    }

    /** {@code event.<field>} outside a quoted text, not part of a longer path ({@code $.event.x}, {@code @.event.x} are fields). */
    private static final Pattern EVENT_FIELD = Pattern.compile("(?<![A-Za-z0-9_.$@^#])event\\.([A-Za-z_][A-Za-z0-9_-]*)");
    private static final Pattern QUOTED = Pattern.compile("'[^']*'|\"[^\"]*\"");
    private static final Pattern TEMPLATE_PART = Pattern.compile("\\$\\{([^}]*)\\}");

    /**
     * SPEC 2.18.4: in a page's {@code on.<trigger>} list, {@code event.<field>} reads the payload the application declares for that event
     * ({@code enter} carries none); a field it does not declare is {@code RCH-2145}. False when one is found (reported at its node).
     */
    private static boolean eventFields(AppPage page, String trigger, Map<String, String> payload, PNode x) {
        return eventFields(page, trigger, payload, x, "RCH-2145");
    }

    /** As {@link #eventFields(AppPage, String, Map, PNode)}, reported with {@code code} (a notice's fields: {@code RCH-2334}, SPEC 2.21.5). */
    static boolean eventFields(AppPage page, String trigger, Map<String, String> payload, PNode x, String code) {
        List<PNode> bad = new ArrayList<>();
        List<String> names = new ArrayList<>();
        walk(x, null, (n, template) -> {
            String text = String.valueOf(n.value());
            StringBuilder read = new StringBuilder();
            if (template) {
                java.util.regex.Matcher t = TEMPLATE_PART.matcher(text);
                while (t.find()) {
                    read.append(' ').append(t.group(1));
                }
            } else {
                read.append(text);
            }
            java.util.regex.Matcher m = EVENT_FIELD.matcher(QUOTED.matcher(read).replaceAll("''"));
            while (m.find()) {
                if (!payload.containsKey(m.group(1)) && bad.isEmpty()) {
                    bad.add(n);
                    names.add(m.group(1));
                }
            }
        });
        if (bad.isEmpty()) {
            return true;
        }
        page.problem(code, AppKeys.ENTER.equals(trigger) ? "enter carries no event: 'event." + names.get(0) + "' reads nothing (the page's arguments are args.<name>)"
                : "the event " + trigger + " carries " + (payload.isEmpty() ? "no field" : String.join(", ", payload.keySet())) + ": 'event." + names.get(0)
                + "' is not one of them", bad.get(0));
        return false;
    }

    /** Every text scalar under {@code n}, with whether it is a template ({@code notify}'s and {@code copy}'s words, a {@code name}). */
    private static void walk(PNode n, String key, java.util.function.BiConsumer<PNode, Boolean> each) {
        if (n == null) {
            return;
        }
        if (n.isMap()) {
            n.map().forEach((k, v) -> walk(v, k, each));
        } else if (n.isList()) {
            n.list().forEach(v -> walk(v, key, each));
        } else if (n.value() instanceof String) {
            each.accept(n, "notify".equals(key) || "copy".equals(key) || "name".equals(key) || "text".equals(key));
        }
    }

    private static SourceLocation loc(AppPage page, PNode n) {
        return new SourceLocation(page.file, n == null ? 1 : n.line(), n == null ? 1 : n.column());
    }
}
