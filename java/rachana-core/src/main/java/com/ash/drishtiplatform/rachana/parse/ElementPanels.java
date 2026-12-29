/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.parse;

import com.ash.drishtiplatform.rachana.model.DataEntry;
import com.ash.drishtiplatform.rachana.model.ElementKind;
import com.ash.drishtiplatform.rachana.model.ElementPanel;
import com.ash.drishtiplatform.rachana.model.ElementsManifest;
import com.ash.drishtiplatform.rachana.model.Ordered;
import com.ash.drishtiplatform.rachana.model.Panel;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Reads an element panel (SPEC 2.19, language level 1.11): a panel whose {@code kind} is an Elements kind {@code el.<name>} of the loaded
 * manifest, with its {@code props} (2.19.3), {@code data} (2.19.4), {@code bind} (2.19.5), {@code on} (2.19.6) and {@code alt} (2.19.7);
 * the panel's frame keys are read as every panel's. Codes {@code RCH-2160}..{@code 2176}, each at its node's pointer.
 */
final class ElementPanels {

    /** The keys an element panel takes beside its frame's. */
    static final Set<String> OWN = Ordered.set("id", "kind", "props", "data", "bind", "on", "alt");
    /** The frame keys an element panel takes, as every panel (2.3, 2.8 items 6 and 8, 2.11.7). */
    static final Set<String> FRAME = Ordered.set("title", "description", "key", "code", "icon", "area", "order", "section", "span", "height", "collapsible",
            "phone", "when", "requires", "actions");
    /** A word of a closed list (SPEC 2.19.3). */
    static final Pattern WORD = Pattern.compile("[a-z][a-z0-9-]*");
    /** The ISO date pattern a date detail field carries (SPEC 2.19.5). */
    static final String ISO_DATE = "^[0-9]{4}-[0-9]{2}-[0-9]{2}$";
    /** The longest {@code alt}, as written. */
    static final int MAX_ALT = 300;
    /** The keys of an effect whose values are names, never expressions. */
    private static final Set<String> NAMES = Ordered.set("state", "host", "go", "fire", "open", "close", "toggle", "clear", "panel", "format", "data",
            "submit", "target", "page", "refresh");
    /** The keys of an effect whose values are templates. */
    private static final Set<String> TEMPLATES = Ordered.set("notify", "copy", "name", "label");

    /** What the reader needs of the Sutra being read. */
    interface Host {
        /** A problem at a node, with the node's pointer. */
        void problem(String code, String message, PNode at);

        /** How many problems are reported so far. */
        int problems();

        /** The panel's frame keys read as a host kind's panel (kind {@code host}); null when they have a problem (reported). */
        Panel frame(PNode rest);

        /** The Sutra's {@code data:} entries. */
        List<DataEntry> data();

        /** The Sutra's own states, id to type, as written. */
        Map<String, String> states();

        /** The states of the application the Sutra is a page of, id to type; null outside a page of an application. */
        Map<String, String> appStates();

        /** A reader of effect lists at the Sutra's level. */
        EffectsReader effects();

        /** The JSON Pointer of a node of the Sutra's own text, or null. */
        String pointer(PNode n);

        /** Whether the Sutra is a page of an application (it declares {@code app:}). */
        boolean member();

        /** The application the Sutra is a page of, or null. */
        com.ash.drishtiplatform.rachana.app.AppDocument app();

        /** The action contracts the host gave the compile, or null. */
        com.ash.drishtiplatform.rachana.app.ActionContracts actions();

        /** The Sutra's {@code data:} block as written, or null. */
        PNode dataNode();
    }

    private final Host host;
    private final ElementsManifest manifest;

    ElementPanels(Host host, ElementsManifest manifest) {
        this.host = host;
        this.manifest = manifest;
    }

    /** The element panel at {@code n} of {@code kind}; null when it has a problem (reported). */
    Panel read(PNode n, ElementKind kind, boolean repeated) {
        Map<String, PNode> m = n.map();
        if (kind.unplaced()) {
            host.problem("RCH-2161", kind.use() != null ? "'" + kind.kind() + "' is written as the Core construct " + kind.use()
                    : "'" + kind.kind() + "' holds content in slots, which this level cannot write", m.get("kind"));
            return null;
        }
        if (repeated) {
            host.problem("RCH-2160", "an element panel is one component with one state: it does not sit inside a group with each or a tabs panel, which "
                    + "bind their panels once per element", n);
            return null;
        }
        int before = host.problems();
        Map<String, PNode> rest = new LinkedHashMap<>();
        for (Map.Entry<String, PNode> e : m.entrySet()) {
            String k = e.getKey();
            if ("kind".equals(k)) {
                rest.put(k, new PNode("host", e.getValue().line(), e.getValue().column()));
            } else if (FRAME.contains(k) || "id".equals(k)) {
                rest.put(k, e.getValue());
            } else if (!OWN.contains(k)) {
                List<String> keys = new ArrayList<>(OWN);
                keys.addAll(FRAME);
                host.problem("RCH-2160", "unknown key '" + k + "' in an element panel ('" + kind.kind() + "'); it takes " + String.join(", ", keys)
                        + " (the element's options are written under props)", e.getValue());
            }
        }
        for (String k : List.of("props", "data", "bind", "on")) {
            if (m.get(k) != null && !m.get(k).isMap()) {
                host.problem("RCH-2160", "'" + k + "' of an element panel is a mapping", m.get(k));
            }
        }
        if (host.problems() > before) {
            return null;
        }
        Map<String, Object> written = new LinkedHashMap<>();
        Map<String, String> exprAt = new LinkedHashMap<>();
        props(n, kind, written, exprAt);
        List<Map<String, Object>> data = data(n, kind);
        List<Map<String, Object>> binds = bind(n, kind, m.get("props") == null ? Set.of() : m.get("props").map().keySet());
        Map<String, List<Map<String, Object>>> on = on(m.get("on"), kind);
        String alt = alt(n, kind);
        Panel base = host.frame(new PNode(rest, n.line(), n.column()));
        if (base == null || host.problems() > before) {
            return null;
        }
        Map<String, Object> o = new LinkedHashMap<>(base.options());
        o.put(ElementPanel.KIND, kind);
        o.put(ElementPanel.OPTIONS, java.util.Collections.unmodifiableMap(written));
        if (!exprAt.isEmpty()) {
            o.put(ElementPanel.AT, java.util.Collections.unmodifiableMap(exprAt));
        }
        o.put("alt", alt != null ? alt : kind.alt());
        if (!data.isEmpty()) {
            o.put(ElementPanel.DATA, List.copyOf(data));
        }
        if (!binds.isEmpty()) {
            o.put(ElementPanel.BIND, List.copyOf(binds));
        }
        if (on != null && !on.isEmpty()) {
            o.put(com.ash.drishtiplatform.rachana.model.Effects.HOST_ON, Ordered.copy(on));
        }
        return new Panel(base.id(), base.kind(), base.title(), base.key(), base.code(), base.area(), base.infer(), base.columns(), base.body(), o, base.location(),
                base.parts(), base.wiring(), base.srcLine());
    }

    // ---- props (2.19.3) -------------------------------------------------------------------------------------------------------------

    private void props(PNode panel, ElementKind kind, Map<String, Object> written, Map<String, String> exprAt) {
        PNode props = panel.map().get("props");
        Map<String, PNode> m = props == null ? Map.of() : props.map();
        Map<String, Object> doc = manifest.schemaDoc(kind.schemaFile());
        Map<String, Object> props0 = kind.schema().get("properties") instanceof Map<?, ?> pm ? cast(pm) : Map.of();
        for (Map.Entry<String, PNode> e : m.entrySet()) {
            String name = e.getKey();
            PNode v = e.getValue();
            ElementKind.Option o = kind.options().get(name);
            if (o == null) {
                List<String> may = new ArrayList<>();
                kind.options().forEach((k, x) -> {
                    if (("value".equals(x.cls()) || "expression".equals(x.cls())) && !x.host() && !x.untyped()) {
                        may.add(k);
                    }
                });
                host.problem("RCH-2162", "'" + kind.kind() + "' has no option '" + name + "'; a Sutra may write " + String.join(", ", may), v);
                continue;
            }
            if ("code-only".equals(o.cls())) {
                host.problem("RCH-2163", "option '" + name + "' of '" + kind.kind() + "' is set by a page's script, never by a Sutra", v);
                continue;
            }
            if (o.host()) {
                host.problem("RCH-2164", "option '" + name + "' of '" + kind.kind() + "' names a place the host chooses (an address, a folder, a key), never a Sutra", v);
                continue;
            }
            if (o.untyped()) {
                host.problem("RCH-2165", "option '" + name + "' of '" + kind.kind() + "' has no type yet: it is not offered until Elements types it", v);
                continue;
            }
            if ("data".equals(o.cls())) {
                host.problem("RCH-2166", "option '" + name + "' of '" + kind.kind() + "' takes its rows from the panel's data:, never from props", v);
                continue;
            }
            Map<String, Object> schema = props0.get(name) instanceof Map<?, ?> sm ? cast(sm) : Map.of();
            if ("expression".equals(o.cls()) && v.value() instanceof String s) {
                if (!o.values().isEmpty() && WORD.matcher(s).matches()) {
                    if (!o.values().contains(s)) {
                        host.problem("RCH-2170", "option '" + name + "' of '" + kind.kind() + "' is one of " + String.join(", ", o.values()) + ", not '" + s + "'", v);
                        continue;
                    }
                    written.put(name, s);
                    continue;
                }
                written.put(name, new ElementPanel.Expression(s));
                String at = pointerOf(panel, "/props/" + escape(name));
                if (at != null) {
                    exprAt.put(name, at);
                }
                literalType(kind, name, s, schema, doc, v);
                continue;
            }
            Object value = v.plain();
            List<PropsCheck.Problem> found = new ArrayList<>();
            PropsCheck.check(schema, value, "", doc, found);
            if (!found.isEmpty()) {
                found.forEach(p -> host.problem(p.code(), "option '" + name + "' of '" + kind.kind() + "'" + (p.at().isEmpty() ? "" : " at " + p.at()) + ": " + p.message(),
                        node(v, p.at())));
                continue;
            }
            written.put(name, value);
        }
        List<String> missing = new ArrayList<>();
        kind.options().forEach((k, x) -> {
            if (x.required() && ("value".equals(x.cls()) || "expression".equals(x.cls())) && !m.containsKey(k)) {
                missing.add(k);
            }
        });
        if (!missing.isEmpty()) {
            host.problem("RCH-2168", "'" + kind.kind() + "' needs option" + (missing.size() > 1 ? "s " : " ") + String.join(", ", missing) + " in props",
                    props != null ? props : panel);
        }
    }

    /**
     * Checked mode (SPEC 2.19.3): an expression whose static type can never fit the option's schema is {@code RCH-2169}. The type is known for
     * a literal: a quoted text, a number, {@code true}, {@code false}.
     */
    private void literalType(ElementKind kind, String name, String src, Map<String, Object> schema, Map<String, Object> doc, PNode at) {
        Object lit = literal(src.trim());
        if (lit == NO) {
            return;                                                    // not a literal: its type is known when it is evaluated
        }
        List<PropsCheck.Problem> found = new ArrayList<>();
        PropsCheck.check(schema, lit, "", doc, found);
        found.stream().filter(p -> "RCH-2169".equals(p.code())).findFirst().ifPresent(p ->
                host.problem("RCH-2169", "option '" + name + "' of '" + kind.kind() + "' " + p.message() + "; the expression '" + src + "' gives "
                        + PropsCheck.typeOf(l(lit)), at));
    }

    private static Object l(Object v) {
        return v;
    }

    private static final Pattern NUMBER = Pattern.compile("-?[0-9]+(\\.[0-9]+)?([eE][-+]?[0-9]+)?");

    /** The value of a literal expression (a quoted text, a number, true, false, null), or {@link #NO}. */
    private static Object literal(String src) {
        if ("true".equals(src) || "false".equals(src)) {
            return Boolean.valueOf(src);
        }
        if ("null".equals(src)) {
            return null;
        }
        if (NUMBER.matcher(src).matches()) {
            return src.contains(".") || src.contains("e") || src.contains("E") ? (Object) new java.math.BigDecimal(src) : (Object) new java.math.BigDecimal(src).longValue();
        }
        if (src.length() >= 2 && (src.charAt(0) == '\'' || src.charAt(0) == '"') && src.charAt(src.length() - 1) == src.charAt(0)
                && src.indexOf(src.charAt(0), 1) == src.length() - 1) {
            return src.substring(1, src.length() - 1);
        }
        return NO;
    }

    // ---- data (2.19.4) ----------------------------------------------------------------------------------------------------------------

    private List<Map<String, Object>> data(PNode panel, ElementKind kind) {
        List<Map<String, Object>> out = new ArrayList<>();
        PNode data = panel.map().get("data");
        Map<String, PNode> m = data == null ? Map.of() : data.map();
        Map<String, DataEntry> entries = new LinkedHashMap<>();
        host.data().forEach(e -> entries.put(e.name(), e));
        for (Map.Entry<String, PNode> e : m.entrySet()) {
            String path = e.getKey();
            ElementKind.DataPlace place = kind.place(path);
            if (place == null) {
                List<String> paths = new ArrayList<>();
                kind.data().forEach(d -> paths.add(d.path()));
                host.problem("RCH-2167", "'" + path + "' is not a data place of '" + kind.kind() + "'" + (paths.isEmpty() ? " (it has none)" : "; its places are "
                        + String.join(", ", paths)), e.getValue());
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("path", place.path());
            item.put("shape", place.shape());
            if ("rows".equals(place.shape()) || "record".equals(place.shape())) {
                if (entry(e.getValue(), entries, "record".equals(place.shape()), path) != null) {
                    item.put("dataset", e.getValue().text());
                    out.add(item);
                }
                continue;
            }
            Map<String, Object> type = typeOf(kind, place.shape());
            if (!e.getValue().isMap()) {
                host.problem("RCH-2167", "data place '" + path + "' of '" + kind.kind() + "' holds a " + place.shape()
                        + ": a mapping of its lists to data: entries (" + String.join(", ", lists(type)) + ")", e.getValue());
                continue;
            }
            Map<String, Object> parts = new LinkedHashMap<>();
            boolean ok = true;
            for (Map.Entry<String, PNode> part : e.getValue().map().entrySet()) {
                if (!lists(type).contains(part.getKey())) {
                    host.problem("RCH-2167", "'" + part.getKey() + "' is not a list of objects of " + place.shape() + "; its lists are " + String.join(", ", lists(type)),
                            part.getValue());
                    ok = false;
                } else if (entry(part.getValue(), entries, false, path + "." + part.getKey()) == null) {
                    ok = false;
                } else {
                    parts.put(part.getKey(), part.getValue().text());
                }
            }
            List<String> needed = new ArrayList<>();
            if (type.get("required") instanceof List<?> req) {
                req.forEach(r -> {
                    if (lists(type).contains(String.valueOf(r)) && !e.getValue().map().containsKey(String.valueOf(r))) {
                        needed.add(String.valueOf(r));
                    }
                });
            }
            if (!needed.isEmpty()) {
                host.problem("RCH-2168", "data place '" + path + "' of '" + kind.kind() + "' needs " + String.join(", ", needed), e.getValue());
                ok = false;
            }
            if (ok) {
                item.put("parts", parts);
                out.add(item);
            }
        }
        List<String> missing = new ArrayList<>();
        for (ElementKind.DataPlace d : kind.data()) {
            if (!m.containsKey(d.path()) && required(kind, d.path())) {
                missing.add(d.path());
            }
        }
        if (!missing.isEmpty()) {
            host.problem("RCH-2168", "'" + kind.kind() + "' needs rows for its data place" + (missing.size() > 1 ? "s " : " ") + String.join(", ", missing)
                    + " (data: { " + missing.get(0) + ": <a data: entry> })", data != null ? data : panel);
        }
        return out;
    }

    /** The entry named at {@code v}, checked against the place's shape; null when it has a problem (reported). */
    private DataEntry entry(PNode v, Map<String, DataEntry> entries, boolean record, String path) {
        String id = v.value() instanceof String s ? s : null;
        DataEntry entry = id == null ? null : entries.get(id);
        if (entry == null) {
            host.problem("RCH-2167", "data place '" + path + "' names " + (id == null ? "no entry" : "'" + id + "', which is not an entry of data:")
                    + (entries.isEmpty() ? " (the Sutra has none)" : "; its entries are " + String.join(", ", entries.keySet())), v);
            return null;
        }
        if (entry.isRecord() != record) {
            host.problem("RCH-2167", "data place '" + path + "' takes " + (record ? "one record (an entry with as: record, or a record: source)" : "rows")
                    + "; the entry '" + id + "' gives " + (entry.isRecord() ? "one record" : "rows"), v);
            return null;
        }
        return entry;
    }

    /** Whether the data place at {@code path} must be filled: its option's {@code required}, or {@code required} in the schema there. */
    private boolean required(ElementKind kind, String path) {
        int dot = path.indexOf('.');
        String first = dot < 0 ? path : path.substring(0, dot);
        ElementKind.Option o = kind.options().get(first);
        if (dot < 0) {
            return o != null && o.required();
        }
        Map<String, Object> doc = manifest.schemaDoc(kind.schemaFile());
        Object s = kind.schema().get("properties") instanceof Map<?, ?> pm ? cast(pm).get(first) : null;
        String[] steps = path.substring(dot + 1).split("\\.");
        for (int i = 0; i < steps.length; i++) {
            Map<String, Object> at = resolve(s, doc);
            if (at == null) {
                return false;
            }
            if (i == steps.length - 1) {
                return at.get("required") instanceof List<?> req && req.contains(steps[i]);
            }
            s = at.get("properties") instanceof Map<?, ?> p ? cast(p).get(steps[i]) : null;
        }
        return false;
    }

    /** The {@code $defs} type of the kind's schema file named {@code name} (a type shape). */
    private Map<String, Object> typeOf(ElementKind kind, String name) {
        Map<String, Object> doc = manifest.schemaDoc(kind.schemaFile());
        Map<String, Object> t = doc.get("$defs") instanceof Map<?, ?> defs && cast(defs).get(name) instanceof Map<?, ?> tm ? cast(tm) : Map.of();
        return t;
    }

    /** The properties of a type that are lists of objects, in written order. */
    private List<String> lists(Map<String, Object> type) {
        List<String> out = new ArrayList<>();
        if (type.get("properties") instanceof Map<?, ?> props) {
            cast(props).forEach((k, v) -> {
                Map<String, Object> s = v instanceof Map<?, ?> vm ? cast(vm) : Map.of();
                if ("array".equals(s.get("type")) && s.get("items") instanceof Map<?, ?> items) {
                    Map<String, Object> it = cast(items);
                    if ("object".equals(it.get("type")) || it.get("$ref") instanceof String || "data".equals(s.get("x-class"))) {
                        out.add(k);
                    }
                }
            });
        }
        return out;
    }

    // ---- bind (2.19.5) ----------------------------------------------------------------------------------------------------------------

    private List<Map<String, Object>> bind(PNode panel, ElementKind kind, Set<String> inProps) {
        List<Map<String, Object>> out = new ArrayList<>();
        PNode bind = panel.map().get("bind");
        if (bind == null) {
            return out;
        }
        for (Map.Entry<String, PNode> e : bind.map().entrySet()) {
            String prop = e.getKey();
            PNode v = e.getValue();
            ElementKind.Bind b = kind.bind().get(prop);
            if (b == null) {
                host.problem("RCH-2174", "'" + kind.kind() + "' declares no bind '" + prop + "'" + (kind.bind().isEmpty() ? " (it has none: its values leave through on:)"
                        : "; it declares " + String.join(", ", kind.bind().keySet())), v);
                continue;
            }
            String target = v.value() instanceof String s ? s : null;
            String type = null;
            if (target != null && target.startsWith("app.state.") && host.appStates() != null) {
                type = host.appStates().get(target.substring("app.state.".length()));
            } else if (target != null && target.startsWith("state.")) {
                type = host.states().get(target.substring("state.".length()));
            }
            if (type == null) {
                host.problem("RCH-2174", "bind '" + prop + "' names " + (target == null ? "nothing" : "'" + target + "'") + "; write state.<id> of a state the Sutra holds"
                        + (host.appStates() != null ? " or app.state.<id> of its application's" : ""), v);
                continue;
            }
            if (inProps.contains(prop)) {
                host.problem("RCH-2174", "'" + prop + "' is bound and also written in props: a value has one source", v);
                continue;
            }
            ElementKind.Detail d = kind.details().get(b.event());
            Map<String, Object> doc = manifest.schemaDoc(kind.schemaFile());
            Set<String> fits;
            if (".".equals(b.detail())) {
                fits = d == null || d.none() ? Set.of() : fits(d.object(), doc);
            } else {
                Object field = d == null || d.object().get("properties") == null ? null : cast((Map<?, ?>) d.object().get("properties")).get(b.detail());
                fits = fits(field, doc);
            }
            if (!fits.contains(type)) {
                host.problem("RCH-2174", ".".equals(b.detail()) && (fits.isEmpty())
                        ? "bind '" + prop + "' would write the whole detail of '" + b.event() + "', an object: no state holds a record; read its fields in on: "
                        + b.event() + " with event.<field>"
                        : "bind '" + prop + "' writes " + (fits.isEmpty() ? "a value no state holds" : String.join(" or ", fits)) + " from detail '" + b.detail()
                        + "' of '" + b.event() + "'; the state '" + target + "' is " + type, v);
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("prop", prop);
            item.put("event", b.event());
            item.put("detail", b.detail());
            item.put("state", target);
            out.add(item);
        }
        return out;
    }

    /** The state types a detail field fits (SPEC 2.19.5): {@code text}, {@code date}, {@code number}, {@code boolean}, {@code list}. */
    private Set<String> fits(Object raw, Map<String, Object> doc) {
        Map<String, Object> s = resolve(raw, doc);
        Set<String> out = new java.util.LinkedHashSet<>();
        if (s == null || s.containsKey("x-code") || Boolean.TRUE.equals(s.get("x-loose"))) {
            return out;
        }
        if (s.get("anyOf") instanceof List<?> any) {
            for (Object a : any) {
                Map<String, Object> as = resolve(a, doc);
                if (as != null && "null".equals(as.get("type"))) {
                    continue;
                }
                Set<String> one = scalar(as);
                if (one.isEmpty()) {
                    return Set.of();
                }
                out.addAll(one);
            }
            return out;
        }
        if ("array".equals(s.get("type"))) {
            Map<String, Object> items = resolve(s.get("items"), doc);
            if (items == null) {
                return out;
            }
            if (items.get("anyOf") instanceof List<?> any) {
                for (Object a : any) {
                    Map<String, Object> as = resolve(a, doc);
                    if (as == null || "null".equals(as.get("type")) || scalar(as).isEmpty()) {
                        if (as != null && "null".equals(as.get("type"))) {
                            continue;
                        }
                        return out;
                    }
                }
                out.add("list");
            } else if (!scalar(items).isEmpty()) {
                out.add("list");
            }
            return out;
        }
        return scalar(s);
    }

    private static Set<String> scalar(Map<String, Object> s) {
        Set<String> out = new java.util.LinkedHashSet<>();
        if (s == null) {
            return out;
        }
        Object t = s.get("type");
        if (t == null && s.get("enum") instanceof List<?> words && words.stream().allMatch(String.class::isInstance)) {
            t = "string";
        }
        if ("string".equals(t)) {
            out.add("text");
            if (ISO_DATE.equals(s.get("pattern"))) {
                out.add("date");
            }
        } else if ("number".equals(t) || "integer".equals(t)) {
            out.add("number");
        } else if ("boolean".equals(t)) {
            out.add("boolean");
        }
        return out;
    }

    // ---- on and event.<field> (2.19.6) --------------------------------------------------------------------------------------------

    private Map<String, List<Map<String, Object>>> on(PNode on, ElementKind kind) {
        if (on == null) {
            return null;
        }
        Map<String, PNode> kept = new LinkedHashMap<>();
        for (Map.Entry<String, PNode> e : on.map().entrySet()) {
            if (!kind.events().contains(e.getKey())) {
                host.problem("RCH-2175", "'" + kind.kind() + "' fires " + (kind.events().isEmpty() ? "no event" : String.join(", ", kind.events())) + ", not '"
                        + e.getKey() + "'", e.getValue());
                continue;
            }
            kept.put(e.getKey(), e.getValue());
            if (e.getValue().isList()) {
                ElementKind.Detail d = kind.details().get(e.getKey());
                e.getValue().list().forEach(x -> events(x, null, d, kind, e.getKey()));
            }
        }
        if (kept.isEmpty()) {
            return null;
        }
        return host.effects().lists(new PNode(kept, on.line(), on.column()), kind.events(), true, "a '" + kind.kind() + "' panel");
    }

    /** Each {@code event.<field>} of an effect's expressions and templates, checked against the event's detail. */
    private void events(PNode n, String key, ElementKind.Detail d, ElementKind kind, String event) {
        if (n.isMap()) {
            n.map().forEach((k, v) -> {
                if (!NAMES.contains(k) || v.isMap()) {
                    events(v, k, d, kind, event);
                }
            });
            return;
        }
        if (n.isList()) {
            n.list().forEach(x -> events(x, key, d, kind, event));
            return;
        }
        if (!(n.value() instanceof String src) || !src.contains("event")) {
            return;
        }
        boolean template = TEMPLATES.contains(key) || src.contains("${");
        for (String p : com.ash.drishtiplatform.rachana.el.TaintText.eventPaths(src, template)) {
            List<String> path = p.isEmpty() ? List.of() : List.of(p.split("\\."));
            String why = readable(path, d, kind);
            if (why != null) {
                host.problem("RCH-2175", "'" + (path.isEmpty() ? "event" : "event." + p) + "' in on: " + event + " of '" + kind.kind() + "': " + why, n);
                return;
            }
        }
    }

    /** Why {@code event.<path>} cannot be read from the detail, or null when it can. */
    private String readable(List<String> path, ElementKind.Detail d, ElementKind kind) {
        if (path.isEmpty()) {
            return "event alone is not read; name a field of its detail";
        }
        if (d == null || d.none()) {
            return "the event carries no detail";
        }
        Map<String, Object> doc = manifest.schemaDoc(kind.schemaFile());
        Object at = d.object();
        for (int i = 0; i < path.size(); i++) {
            String step = path.get(i);
            Object next = step(at, step, doc);
            if (next == NO) {
                return i == 0 ? "the detail has no field '" + step + "'" + fields(d.object()) : "'" + String.join(".", path.subList(0, i)) + "' has no field '" + step + "'";
            }
            if (next == ANY) {
                return null;
            }
            Map<String, Object> s = resolve(next, doc);
            if (s != null && s.containsKey("x-code")) {
                return "'" + String.join(".", path.subList(0, i + 1)) + "' is a live object, never read";
            }
            at = next;
        }
        return null;
    }

    private static final Object NO = new Object();
    private static final Object ANY = new Object();

    /** The schema of field {@code step} of the object {@code raw} is, {@link #ANY} when anything may be read below, {@link #NO} when none. */
    private Object step(Object raw, String step, Map<String, Object> doc) {
        Map<String, Object> s = resolve(raw, doc);
        if (s == null || s.isEmpty() || Boolean.TRUE.equals(s.get("x-loose"))) {
            return ANY;
        }
        if (s.containsKey("x-code")) {
            return NO;
        }
        if (s.get("anyOf") instanceof List<?> any) {
            for (Object a : any) {
                Object r = step(a, step, doc);
                if (r != NO) {
                    return r;
                }
            }
            return NO;
        }
        boolean object = "object".equals(s.get("type")) || s.containsKey("properties");
        if (!object) {
            return s.get("type") == null && s.get("enum") == null && s.get("const") == null ? ANY : NO;
        }
        if (s.get("properties") instanceof Map<?, ?> props && props.containsKey(step)) {
            return cast(props).get(step);
        }
        Object ap = s.get("additionalProperties");
        if (Boolean.FALSE.equals(ap)) {
            return NO;
        }
        return ap instanceof Map<?, ?> ? ap : ANY;
    }

    private static String fields(Map<String, Object> detail) {
        return detail.get("properties") instanceof Map<?, ?> p && !p.isEmpty() ? " (it has " + String.join(", ", cast(p).keySet()) + ")" : "";
    }

    /** {@code raw} with a {@code $ref} resolved in the file's {@code $defs}; null for what is not a schema. */
    private static Map<String, Object> resolve(Object raw, Map<String, Object> doc) {
        int guard = 0;
        while (raw instanceof Map<?, ?> m && m.get("$ref") instanceof String ref && guard++ < 16) {
            raw = doc != null && doc.get("$defs") instanceof Map<?, ?> defs ? defs.get(ref.replace("#/$defs/", "")) : null;
        }
        return raw instanceof Map<?, ?> m ? cast(m) : null;
    }

    // ---- alt (2.19.7) -------------------------------------------------------------------------------------------------------------

    private String alt(PNode panel, ElementKind kind) {
        PNode alt = panel.map().get("alt");
        if (alt == null) {
            if (kind.altRequired()) {
                host.problem("RCH-2176", "'" + kind.kind() + "' paints no text of its own: write alt, the words a reader without the element gets", panel);
            }
            return null;
        }
        String t = alt.value() instanceof String s ? s : null;
        if (t == null || t.isBlank()) {
            host.problem("RCH-2176", "alt is a template of words, not empty", alt);
            return null;
        }
        if (t.codePointCount(0, t.length()) > MAX_ALT) {
            host.problem("RCH-2176", "alt is at most " + MAX_ALT + " characters as written; this one has " + t.codePointCount(0, t.length()), alt);
            return null;
        }
        return t;
    }

    // ---- helpers ----------------------------------------------------------------------------------------------------------------------

    /** The node at {@code pointer} below {@code v} ({@code /columns/0/cellStyle}); {@code v} itself, or the deepest node there is. */
    private static PNode node(PNode v, String pointer) {
        PNode at = v;
        if (pointer.isEmpty()) {
            return at;
        }
        for (String part : pointer.substring(1).split("/", -1)) {
            String k = part.replace("~1", "/").replace("~0", "~");
            PNode next = at.isMap() ? at.map().get(k) : at.isList() && k.matches("[0-9]+") && Integer.parseInt(k) < at.list().size() ? at.list().get(Integer.parseInt(k)) : null;
            if (next == null) {
                return at;
            }
            at = next;
        }
        return at;
    }

    private String pointerOf(PNode panel, String below) {
        String at = host.pointer(panel);
        return at == null ? null : at + below;
    }

    static String escape(String key) {
        return key.replace("~", "~0").replace("/", "~1");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> cast(Map<?, ?> m) {
        return (Map<String, Object>) m;
    }
}
