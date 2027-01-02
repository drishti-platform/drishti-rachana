/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.code;

import com.ash.drishtiplatform.rachana.app.CodeDeclarations;
import com.ash.drishtiplatform.rachana.code.JsNode.Binding;
import com.ash.drishtiplatform.rachana.lib.Sha256;
import com.ash.drishtiplatform.rachana.model.Ordered;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@code check_code}: the static check of one code-panel bundle against the stored declaration of its panel (L3 contract 1.0, sections
 * 6.3 and 6.4; level 1.12, 2.20.5). One implementation: the server calls it on the JVM, the tools call the same code in the JavaScript
 * build. It is a layer, never the boundary: the frame's patch check, its policy and the server's decisions are.
 *
 * <p>The script is parsed, never run ({@link JsParser}: a classic script, its scopes resolved). It then answers facts, not guesses:
 * <ul>
 * <li>{@code RCH-2190} not parseable, not one classic script, too large, not UTF-8 (a lone surrogate), a byte-order mark;</li>
 * <li>{@code RCH-2191} a barred name (contract 6.4: {@code eval}, {@code Function}, a string timer, {@code import(}, the network,
 *     storage and worker names, {@code navigator}, ...), whether read as a global, as a member of any object, declared at the top level,
 *     or written as text where it is a key (a computed member, a pattern key, an argument of {@code Object.*} or {@code Reflect.*}:
 *     the check refuses names, not data; a local or a parameter of that name is the bundle's own); and
 *     every global the script does not declare that is not the language's own, a timer, {@code performance}, {@code console} or
 *     {@code drishti} (the bundle "uses the SDK object only");</li>
 * <li>{@code RCH-2192} talking past the SDK: {@code postMessage}, {@code onmessage}, a {@code message} listener, {@code self} or
 *     {@code globalThis} read by a computed name or taken as a value, {@code this} at the top level, a member the SDK does not have;</li>
 * <li>{@code RCH-2193} a {@code read}, {@code state}, {@code emit} or {@code request} name the declaration does not list;</li>
 * <li>{@code RCH-2194} such a name that is not a literal, or a call the check cannot follow ({@code drishti} taken as a value, those
 *     members taken out of it);</li>
 * <li>{@code RCH-2195} a literal tag, attribute, style property, class or event outside the render vocabulary;</li>
 * <li>{@code RCH-2196} a {@code canvas} without {@code alt} or {@code onCanvas}.</li>
 * </ul>
 * The report also carries what the bundle does (facts for the ladder refusal {@code RGK-212}: the input events it listens to,
 * {@code capture}, {@code canvas}, {@code measure}) and what it could not see. Static, stateless, thread-safe.
 */
public final class CheckCode {

    /** The checker's version, recorded with every bundle it passes. */
    public static final String VERSION = "1.0";

    /** The largest bundle by default (contract 8, {@code drishti.genui.code.bundle.max-bytes}). */
    public static final int DEFAULT_MAX_BYTES = 262_144;

    static final Set<String> BARRED = Ordered.set("eval", "Function", "importScripts", "Worker", "SharedWorker", "fetch", "XMLHttpRequest",
            "WebSocket", "WebSocketStream", "EventSource", "WebTransport", "RTCPeerConnection", "BroadcastChannel", "WebAssembly", "trustedTypes",
            "indexedDB", "caches", "navigator", "FontFace", "Notification");
    static final Set<String> TALK = Ordered.set("postMessage", "onmessage", "onmessageerror");
    /** The globals a bundle may read beside {@code drishti}: the language's own, timers, and a few drawing helpers. */
    static final Set<String> ALLOWED = Ordered.set("undefined", "NaN", "Infinity", "Object", "Array", "Number", "String", "Boolean", "Symbol",
            "BigInt", "Math", "JSON", "Date", "RegExp", "Map", "Set", "WeakMap", "WeakSet", "WeakRef", "Promise", "Error", "TypeError",
            "RangeError", "SyntaxError", "ReferenceError", "EvalError", "URIError", "AggregateError", "ArrayBuffer", "DataView", "Int8Array",
            "Uint8Array", "Uint8ClampedArray", "Int16Array", "Uint16Array", "Int32Array", "Uint32Array", "Float32Array", "Float64Array",
            "BigInt64Array", "BigUint64Array", "Intl", "isFinite", "isNaN", "parseFloat", "parseInt", "encodeURIComponent",
            "decodeURIComponent", "encodeURI", "decodeURI", "structuredClone", "setTimeout", "clearTimeout", "setInterval", "clearInterval",
            "queueMicrotask", "requestAnimationFrame", "cancelAnimationFrame", "performance", "console", "TextEncoder", "TextDecoder",
            "Path2D", "ImageData", "DOMMatrix", "DOMPoint", "DOMRect");
    /** The SDK (contract 3). */
    static final Set<String> SDK = Ordered.set("contract", "h", "render", "measure", "focus", "ready", "size", "read", "state", "emit", "request");
    /** The SDK members whose first argument is a declared name: never taken out of {@code drishti}. */
    static final Set<String> NAMED = Ordered.set("read", "state", "emit", "request");
    private static final Set<String> SPECIAL_PROPS = Ordered.set("style", "on", "key", "ref", "capture", "prevent", "onCanvas", "class");
    private static final int MAX_PROBLEMS = 200;

    private CheckCode() {
    }

    /** One refusal: its code, where it is (1-based line and column; 0 for the whole bundle) and the words. */
    public record Problem(String code, int line, int column, String message) {
        /** As plain JSON values. */
        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("code", code);
            m.put("line", line);
            m.put("column", column);
            m.put("message", message);
            return m;
        }
    }

    /**
     * The verdict: {@code ok} when there is no problem, the bundle's name ({@code sha256:<hex>} of its UTF-8 bytes; null when the text is
     * not UTF-8), the problems in source order, the facts (see {@link CheckCode}), the declaration's hash ({@link CodeDeclarations#hash})
     * and the ladder of the generated path ({@code RGK-212}, {@link CodeDeclarations#ladder} over these facts: the refusal's words, or null
     * when the bundle interacts or was refused). One answer for every host: a Drishti server on the JVM and the tools bundle both read it here.
     */
    public record Report(boolean ok, String hash, List<Problem> problems, Map<String, Object> facts, String declaration, String ladder) {
        /** The lists and maps are copied and unmodifiable. */
        public Report {
            problems = List.copyOf(problems);
            facts = Collections.unmodifiableMap(new LinkedHashMap<>(facts));
        }

        /** {@code {ok, hash, checker, problems, facts, declaration, ladder}} as plain JSON values. */
        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("ok", ok);
            m.put("hash", hash);
            m.put("checker", VERSION);
            List<Object> ps = new ArrayList<>();
            problems.forEach(p -> ps.add(p.toMap()));
            m.put("problems", ps);
            m.put("facts", facts);
            m.put("declaration", declaration);
            m.put("ladder", ladder);
            return m;
        }
    }

    /** Checks a bundle against the stored declaration with the default size limit and the bundled vocabulary. */
    public static Report check(String script, Map<String, ?> declaration) {
        return check(script, declaration, DEFAULT_MAX_BYTES, null);
    }

    /**
     * Checks a bundle.
     *
     * @param script         the bundle exactly as submitted
     * @param declaration    the panel's stored declaration (contract {@code codePanel}) as plain JSON values
     * @param maxBytes       the largest bundle in UTF-8 bytes ({@code drishti.genui.code.bundle.max-bytes})
     * @param vocabularyJson the text of {@code render-vocabulary-1.json} the host serves to its frames, or null for the bundled copy
     * @throws IllegalArgumentException when the declaration is missing or not a code panel's ({@link CodeDeclarations#stored(Map)}), or when the vocabulary text is not the vocabulary
     */
    public static Report check(String script, Map<String, ?> declaration, int maxBytes, String vocabularyJson) {
        if (declaration == null) {
            throw new IllegalArgumentException("check_code needs the panel's stored declaration");
        }
        CodeDeclarations.stored(declaration);                  // a declaration that is not a code panel's is refused, never coerced
        RenderVocabulary vocabulary = vocabularyJson == null ? RenderVocabulary.bundled() : Vocabularies.of(vocabularyJson);
        Run run = new Run(vocabulary, declaration);
        String hash = run.prechecks(script == null ? "" : script, maxBytes);
        if (run.problems.isEmpty()) {
            try {
                JsParser.Parsed parsed = JsParser.parse(script);
                run.check(parsed);
            } catch (JsSyntaxError e) {
                run.add("RCH-2190", e.line, e.column, "not parseable as a classic script: " + e.getMessage());
            } catch (StackOverflowError e) {                    // a last guard: the parser and the walk bound their depth (MAX_DEPTH, no recursion)
                run.problems.clear();
                run.add("RCH-2190", 0, 0, "the script is nested too deeply to be checked");
            }
        }
        return run.report(hash);
    }

    /** The index of the first lone surrogate (text that has no UTF-8 form), or -1. */
    /** {@code sha256:} and the lower-case hex SHA-256 of a bundle's bytes exactly as submitted (contract 6.3), or null when the text is not UTF-8. */
    public static String bundleName(String script) {
        return script == null || utf8Problem(script) >= 0 ? null : "sha256:" + Sha256.hex(script.getBytes(StandardCharsets.UTF_8));
    }

    /** The declaration hash (2.20.6): {@link CodeDeclarations#hash}, the one implementation (kept under this name for check_code's callers). */
    public static String declarationHash(Map<String, ?> d) {
        return CodeDeclarations.hash(d);
    }

    static int utf8Problem(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isHighSurrogate(c)) {
                if (i + 1 < s.length() && Character.isLowSurrogate(s.charAt(i + 1))) {
                    i++;
                    continue;
                }
                return i;
            }
            if (Character.isLowSurrogate(c)) {
                return i;
            }
        }
        return -1;
    }

    /** The last vocabulary text read, kept so that a host's copy is parsed once. */
    private static final class Vocabularies {
        private static volatile Object[] last = new Object[2];

        static RenderVocabulary of(String json) {
            Object[] l = last;
            if (json.equals(l[0])) {
                return (RenderVocabulary) l[1];
            }
            RenderVocabulary v = RenderVocabulary.of(json);
            last = new Object[] {json, v};
            return v;
        }
    }

    /** One check: the declaration's names, the problems and the facts. */
    private static final class Run {
        final RenderVocabulary v;
        final Set<String> reads;
        final Set<String> emits;
        final Set<String> actions;
        final Set<String> stateIn;
        final Set<String> stateOut;
        final List<Problem> problems = new ArrayList<>();
        final Set<String> seen = new LinkedHashSet<>();
        final Set<String> factReads = new LinkedHashSet<>();
        final Set<String> factGets = new LinkedHashSet<>();
        final Set<String> factSets = new LinkedHashSet<>();
        final Set<String> factEmits = new LinkedHashSet<>();
        final Set<String> factRequests = new LinkedHashSet<>();
        final Set<String> factTags = new LinkedHashSet<>();
        final Set<String> factEvents = new LinkedHashSet<>();
        final List<Object> unseen = new ArrayList<>();
        final Map<String, ?> declaration;
        boolean capture;
        boolean canvas;
        boolean measure;
        boolean eventsUnseen;

        Run(RenderVocabulary v, Map<String, ?> d) {
            this.v = v;
            this.declaration = d;
            reads = keys(d.get("reads"));
            emits = keys(d.get("emits"));
            actions = items(d.get("actions"));
            Object st = d.get("state");
            stateIn = st instanceof Map<?, ?> m ? items(m.get("in")) : Set.of();
            stateOut = st instanceof Map<?, ?> m ? items(m.get("out")) : Set.of();
        }

        private static Set<String> keys(Object o) {
            Set<String> out = new LinkedHashSet<>();
            if (o instanceof Map<?, ?> m) {
                m.keySet().forEach(k -> out.add(String.valueOf(k)));
            }
            return out;
        }

        private static Set<String> items(Object o) {
            Set<String> out = new LinkedHashSet<>();
            if (o instanceof List<?> l) {
                l.forEach(x -> out.add(String.valueOf(x)));
            }
            return out;
        }

        void add(String code, int line, int column, String message) {
            if (problems.size() < MAX_PROBLEMS && seen.add(code + "@" + line + ":" + column)) {
                problems.add(new Problem(code, line, column, message));
            }
        }

        void add(String code, JsNode at, String message) {
            add(code, at.line, at.column, message);
        }

        void unseen(JsNode at, String what) {
            unseen.add(Ordered.map("what", what, "line", at.line, "column", at.column));
        }

        /** Size, encoding, byte-order mark; the bundle's name when it has a UTF-8 form. */
        String prechecks(String script, int maxBytes) {
            if (script.isEmpty()) {
                add("RCH-2190", 0, 0, "the bundle is empty");
                return null;
            }
            int bad = utf8Problem(script);
            if (bad >= 0) {
                int[] lc = lineColumn(script, bad);
                add("RCH-2190", lc[0], lc[1], "not UTF-8: a lone surrogate (U+" + Integer.toHexString(script.charAt(bad)).toUpperCase(java.util.Locale.ROOT)
                        + ") has no UTF-8 form");
                return null;
            }
            byte[] bytes = script.getBytes(StandardCharsets.UTF_8);
            String hash = "sha256:" + Sha256.hex(bytes);
            if (script.charAt(0) == '\uFEFF') {
                add("RCH-2190", 1, 1, "a byte-order mark: a bundle is UTF-8 without one");
            }
            if (script.startsWith("#!")) {
                add("RCH-2190", 1, 1, "a hashbang line: a bundle is one classic worker script, never a command file");
            }
            if (bytes.length > maxBytes) {
                add("RCH-2190", 0, 0, "too large: " + bytes.length + " bytes, at most " + maxBytes);
            }
            return hash;
        }

        Report report(String hash) {
            List<Problem> sorted = new ArrayList<>(problems);
            sorted.sort((x, y) -> x.line() != y.line() ? Integer.compare(x.line(), y.line())
                    : x.column() != y.column() ? Integer.compare(x.column(), y.column()) : x.code().compareTo(y.code()));
            Map<String, Object> facts = new LinkedHashMap<>();
            facts.put("reads", List.copyOf(factReads));
            facts.put("state", Ordered.map("get", List.copyOf(factGets), "set", List.copyOf(factSets)));
            facts.put("emits", List.copyOf(factEmits));
            facts.put("requests", List.copyOf(factRequests));
            facts.put("tags", List.copyOf(factTags));
            facts.put("inputEvents", factEvents.stream().sorted().toList());
            facts.put("capture", capture);
            facts.put("canvas", canvas);
            facts.put("measure", measure);
            facts.put("interactive", !factEvents.isEmpty() || eventsUnseen || capture || canvas || measure);
            facts.put("unseen", List.copyOf(unseen));
            Map<String, Object> stored = CodeDeclarations.stored(declaration);
            String ladder = sorted.isEmpty() ? CodeDeclarations.ladder(stored, factEvents, capture, canvas, measure, Boolean.TRUE.equals(facts.get("interactive"))) : null;
            return new Report(sorted.isEmpty(), hash, sorted, facts, CodeDeclarations.hash(stored), ladder);
        }

        // ---- the walk ----

        void check(JsParser.Parsed p) {
            for (JsNode b : p.bindings()) {
                if (b.name.equals("drishti")) {
                    add("RCH-2194", b, "the bundle declares a name drishti of its own, which hides the SDK: the check cannot follow its calls");
                } else if (b.binding == null || p.top().names.get(b.name) != b.binding) {
                    continue;                                  // a local or a parameter named self or fetch is the bundle's own name (GB ruling 1a)
                } else if (BARRED.contains(b.name)) {          // a top-level var or function of that name is the global itself
                    add("RCH-2191", b, "the bundle declares the barred name " + b.name + " (at the top level it would be the global itself)");
                } else if (TALK.contains(b.name) || b.name.equals("self") || b.name.equals("globalThis")) {
                    add("RCH-2192", b, "the bundle declares the name " + b.name + " (at the top level it would be the global itself)");
                }
            }
            for (Binding b : p.top().names.values()) {
                if (b.kind.equals("var") || b.kind.equals("function")) {
                    add("RCH-2192", b.node, b.kind + " " + b.name + " at the top level is a member of the worker's global object (a global of that name "
                            + "would be read through it): declare it with let or const, or inside a function");
                }
            }
            for (JsNode r : p.refs()) {
                if (r.role == JsNode.Role.REF && r.binding == null) {
                    freeName(r);
                }
            }
            walk(p.program());
        }

        private void walk(JsNode root) {
            java.util.ArrayDeque<JsNode> stack = new java.util.ArrayDeque<>();
            stack.push(root);
            while (!stack.isEmpty()) {
                JsNode n = stack.pop();
                visit(n);
                List<JsNode> kids = n.children();
                for (int i = kids.size() - 1; i >= 0; i--) {
                    stack.push(kids.get(i));
                }
            }
        }

        private void visit(JsNode n) {
            switch (n.type) {
                case "Member" -> member(n);
                case "String" -> text(n, n.value);
                case "Template" -> {
                    for (String part : n.parts) {
                        text(n, part);
                    }
                }
                case "Call" -> call(n);
                case "Id" -> {
                    if (n.role == JsNode.Role.REF && n.binding != null && "h".equals(n.binding.sdkMember)
                            && !(n.parent != null && n.parent.is("Call") && n.parent.a == n)) {
                        hAsValue(n);
                    }
                }
                case "ObjectPattern" -> {
                    for (JsNode prop : n.list) {
                        String k = prop.is("Rest") ? null : prop.computed ? (prop.a == null ? null : prop.a.literalText()) : prop.name;
                        if (k != null && (BARRED.contains(k) || k.equals("constructor"))) {
                            add("RCH-2191", prop, "the member " + k + " taken out by a pattern is barred in a bundle, whatever object it comes from");
                        } else if (k != null && TALK.contains(k)) {
                            add("RCH-2192", prop, "the member " + k + " taken out by a pattern talks past the SDK");
                        }
                    }
                }
                case "ImportCall" -> add("RCH-2191", n, "import() is barred: a bundle loads no code");
                case "With" -> add("RCH-2190", n, "with is refused: the names inside it cannot be resolved, so the check cannot see what they reach");
                case "This" -> {
                    if (n.scope != null && topLevel(n.scope)) {
                        add("RCH-2192", n, "this at the top level is the worker's global object: use drishti only");
                    }
                }
                default -> {
                    // nothing to check on this node itself
                }
            }
        }

        private static boolean topLevel(JsNode.Scope s) {
            for (JsNode.Scope x = s; x != null; x = x.parent) {
                if (x.function && !x.arrow) {
                    return x.parent == null;
                }
            }
            return true;
        }

        /** A global the script reads: allowed, barred, or not a name a bundle may use. */
        private void freeName(JsNode r) {
            switch (r.name) {
                case "drishti" -> sdkUse(r);
                case "self", "globalThis" -> selfUse(r);
                case "addEventListener", "removeEventListener" -> {
                    if (!(r.parent != null && r.parent.is("Call") && r.parent.a == r)) {
                        add("RCH-2192", r, r.name + " taken as a value: a bundle hears nothing but through drishti");
                    }
                }
                default -> globalName(r.name, r);
            }
        }

        private void globalName(String name, JsNode at) {
            if (BARRED.contains(name)) {
                add("RCH-2191", at, barredWords(name));
            } else if (TALK.contains(name)) {
                add("RCH-2192", at, name + " talks past the SDK: a bundle reaches the page only through drishti");
            } else if (name.equals("drishti")) {
                add("RCH-2194", at, "drishti reached through the global object: use the name drishti itself, so that its calls can be checked");
            } else if (!ALLOWED.contains(name)) {
                add("RCH-2191", at, name + " is not a name a bundle may use: it declares its own names and uses only the language's built-ins, "
                        + "timers, performance, console and drishti (contract 3)");
            }
        }

        private static String barredWords(String name) {
            return switch (name) {
                case "eval", "Function" -> name + " is barred: a bundle makes no code at run time";
                case "importScripts", "Worker", "SharedWorker" -> name + " is barred: a bundle loads no code and starts no worker";
                default -> name + " is barred in a bundle (contract 6.4): it reaches outside the frame";
            };
        }

        private void selfUse(JsNode r) {
            JsNode p = r.parent;
            if (p != null && p.is("Member") && p.a == r) {
                if (p.computed) {
                    add("RCH-2192", p, r.name + "[...]: a member of the global object by a computed name");
                } else if (p.name.equals("self") || p.name.equals("globalThis")) {
                    add("RCH-2192", p, r.name + "." + p.name + ": the global object taken through itself");
                } else if (p.name.equals("addEventListener") || p.name.equals("removeEventListener")) {
                    if (!(p.parent != null && p.parent.is("Call") && p.parent.a == p)) {
                        add("RCH-2192", p, r.name + "." + p.name + " taken as a value: a bundle hears nothing but through drishti");
                    }
                } else {
                    globalName(p.name, p);
                }
                return;
            }
            add("RCH-2192", r, r.name + " taken as a value: the check cannot follow what is reached through the global object");
        }

        /** {@code drishti} as the SDK: members only, named calls with literal names, destructuring of the unnamed members. */
        private void sdkUse(JsNode r) {
            JsNode p = r.parent;
            if (p != null && p.is("Member") && p.a == r) {
                if (p.computed) {
                    add("RCH-2194", p, "drishti[...]: a member of the SDK by a computed name cannot be checked");
                    return;
                }
                String m = p.name;
                if (!SDK.contains(m)) {
                    add("RCH-2192", p, "drishti." + m + " is not part of the SDK (contract 3)");
                    return;
                }
                JsNode gp = p.parent;
                switch (m) {
                    case "read", "emit", "request" -> {
                        if (gp != null && gp.is("Call") && gp.a == p) {
                            named(m, gp);
                        } else {
                            add("RCH-2194", p, "drishti." + m + " taken as a value: call it as drishti." + m + "(\"name\", ...) so that its name can be checked");
                        }
                    }
                    case "state" -> {
                        if (gp != null && gp.is("Member") && gp.a == p && !gp.computed) {
                            switch (gp.name) {
                                case "get", "set" -> {
                                    JsNode call = gp.parent;
                                    if (call != null && call.is("Call") && call.a == gp) {
                                        named("state." + gp.name, call);
                                    } else {
                                        add("RCH-2194", gp, "drishti.state." + gp.name + " taken as a value: call it with the state's name");
                                    }
                                }
                                case "onChange" -> {
                                    // the bundle hears its declared states; no name to check
                                }
                                default -> add("RCH-2192", gp, "drishti.state." + gp.name + " is not part of the SDK (contract 3)");
                            }
                        } else {
                            add("RCH-2194", p, "drishti.state taken as a value: call drishti.state.get, set or onChange directly");
                        }
                    }
                    case "measure" -> measure = true;
                    case "h" -> {
                        if (gp != null && gp.is("Declarator") && gp.b == p && gp.a.is("Id") && gp.a.binding != null) {
                            gp.a.binding.sdkMember = "h";
                        } else if (!(gp != null && gp.is("Call") && gp.a == p)) {
                            hAsValue(p);
                        }
                    }
                    default -> {
                        // render, focus, ready, size, contract: nothing to check
                    }
                }
                return;
            }
            if (p != null && (p.is("Declarator") && p.b == r || p.is("Assign") && p.b == r && "=".equals(p.name)) && p.a.is("ObjectPattern")) {
                destructure(p.a);
                return;
            }
            if (p != null && p.is("Unary") && "typeof".equals(p.name)) {
                return;                                            // typeof drishti: asks only whether it is there
            }
            add("RCH-2194", r, "drishti taken as a value: the check cannot follow its calls; use drishti.<member> or take h, render, measure, focus, ready, size out of it");
        }

        private void destructure(JsNode pattern) {
            for (JsNode prop : pattern.list) {
                if (prop.is("Rest")) {
                    add("RCH-2194", prop, "the rest of drishti taken out of it: the check cannot follow its calls");
                    continue;
                }
                if (prop.computed) {
                    add("RCH-2194", prop, "a member taken out of drishti by a computed name cannot be checked");
                    continue;
                }
                String k = prop.name;
                JsNode target = prop.b != null && prop.b.is("AssignPattern") ? prop.b.a : prop.b;
                if (!SDK.contains(k)) {
                    add("RCH-2192", prop, "drishti." + k + " is not part of the SDK (contract 3)");
                } else if (NAMED.contains(k)) {
                    add("RCH-2194", prop, k + " taken out of drishti: call it as drishti." + k + "(...) so that its names can be checked");
                } else if (target == null || !target.is("Id")) {
                    add("RCH-2194", prop, "drishti." + k + " taken into a nested pattern cannot be followed");
                } else {
                    Binding b = target.binding;
                    if (b != null) {
                        b.sdkMember = k;
                    }
                    if (k.equals("measure")) {
                        measure = true;
                    }
                }
            }
        }

        /**
         * {@code drishti.h} (or the {@code h} taken out of it) passed as a value: the elements it draws, and the events they hear, are out
         * of sight, so the ladder never refuses the bundle as non-interactive (RGK-212: what the check cannot see is never refused).
         */
        private void hAsValue(JsNode at) {
            eventsUnseen = true;
            unseen(at, "drishti.h passed as a value (the elements it draws and their events)");
        }

        /** A named SDK call: its first argument must be a literal the declaration lists. */
        private void named(String what, JsNode call) {
            JsNode arg = call.list.isEmpty() ? null : call.list.get(0);
            String name = arg == null || arg.is("Spread") ? null : arg.literalText();
            if (name == null) {
                add("RCH-2194", arg == null ? call : arg, "the name given to drishti." + what + " is not a literal: the check cannot see what it names");
                return;
            }
            switch (what) {
                case "read" -> {
                    factReads.add(name);
                    if (!reads.contains(name)) {
                        add("RCH-2193", arg, "drishti.read(\"" + name + "\"): the declaration's reads list " + list(reads));
                    }
                }
                case "emit" -> {
                    factEmits.add(name);
                    if (!emits.contains(name)) {
                        add("RCH-2193", arg, "drishti.emit(\"" + name + "\"): the declaration's emits list " + list(emits));
                    }
                }
                case "request" -> {
                    factRequests.add(name);
                    if (!actions.contains(name)) {
                        add("RCH-2193", arg, "drishti.request(\"" + name + "\"): the declaration's actions list " + list(actions));
                    }
                }
                case "state.get" -> {
                    factGets.add(name);
                    if (!stateIn.contains(name) && !stateOut.contains(name)) {
                        Set<String> both = new LinkedHashSet<>(stateIn);
                        both.addAll(stateOut);
                        add("RCH-2193", arg, "drishti.state.get(\"" + name + "\"): the declaration's state lists " + list(both));
                    }
                }
                default -> {
                    factSets.add(name);
                    if (!stateOut.contains(name)) {
                        add("RCH-2193", arg, "drishti.state.set(\"" + name + "\"): " + (stateIn.contains(name)
                                ? name + " is declared in state.in, which the bundle reads but never sets" : "the declaration's state.out lists " + list(stateOut)));
                    }
                }
            }
        }

        private static String list(Set<String> s) {
            return s.isEmpty() ? "nothing" : String.join(", ", s);
        }

        private void member(JsNode n) {
            if (n.flag) {
                return;                                            // a private name
            }
            if (n.a != null && n.a.is("Id") && n.a.binding == null && n.a.role == JsNode.Role.REF
                    && (n.a.name.equals("drishti") || n.a.name.equals("self") || n.a.name.equals("globalThis"))) {
                return;                                            // checked by sdkUse and selfUse
            }
            String name = n.computed ? (n.b == null ? null : n.b.literalText()) : n.name;
            if (name == null) {
                return;
            }
            if (BARRED.contains(name) || name.equals("constructor")) {
                add("RCH-2191", n, name.equals("constructor") ? ".constructor is barred: it reaches Function, which makes code at run time"
                        : "the member " + name + " is barred in a bundle, whatever object it is read from");
            } else if (TALK.contains(name)) {
                add("RCH-2192", n, "the member " + name + " talks past the SDK: a bundle reaches the page only through drishti");
            }
        }

        /**
         * A string or template text that is exactly a barred name where it is a key (GB ruling 1b: check_code refuses names, not data): an
         * argument of a member of {@code Object} or {@code Reflect} (a computed member and a pattern key are reported as members). As a
         * value ({@code "fetch"} shown, compared or stored) it passes.
         */
        private void text(JsNode n, String s) {
            if (s == null) {
                return;
            }
            JsNode p = n.parent;
            if (p != null && p.is("Member") && p.computed && p.b == n) {
                return;                                            // reported as a member
            }
            if (!reflectiveArgument(n)) {
                return;
            }
            if (BARRED.contains(s) || s.equals("constructor")) {
                add("RCH-2191", n, "the text \"" + s + "\" names a barred name; a bundle never writes it, even as text");
            } else if (TALK.contains(s)) {
                add("RCH-2192", n, "the text \"" + s + "\" names a way past the SDK; a bundle never writes it, even as text");
            }
        }

        /** Whether {@code n} is an argument of {@code Object.<m>(...)} or {@code Reflect.<m>(...)} (the globals, not a local of that name). */
        private static boolean reflectiveArgument(JsNode n) {
            JsNode c = n.parent;
            if (c == null || !c.is("Call") || c.a == n || !c.list.contains(n)) {
                return false;
            }
            JsNode callee = c.a;
            return callee != null && callee.is("Member") && callee.a != null && callee.a.is("Id") && callee.a.binding == null
                    && (callee.a.name.equals("Object") || callee.a.name.equals("Reflect"));
        }

        private void call(JsNode c) {
            JsNode callee = c.a;
            String fn = null;
            boolean global = false;
            if (callee.is("Id")) {
                fn = callee.name;
                global = callee.binding == null && callee.role == JsNode.Role.REF;
            } else if (callee.is("Member") && !callee.computed && !callee.flag) {
                fn = callee.name;
                global = callee.a.is("Id") && callee.a.binding == null && (callee.a.name.equals("self") || callee.a.name.equals("globalThis"));
            }
            if (fn == null) {
                return;
            }
            if (global && (fn.equals("setTimeout") || fn.equals("setInterval"))) {
                JsNode arg = c.list.isEmpty() ? null : c.list.get(0);
                if (arg != null && stringish(arg)) {
                    add("RCH-2191", arg, fn + " with text: a string timer makes code at run time; pass a function");
                }
            }
            if (fn.equals("addEventListener") || fn.equals("removeEventListener")) {
                JsNode arg = c.list.isEmpty() ? null : c.list.get(0);
                String ev = arg == null || arg.is("Spread") ? null : arg.literalText();
                if (ev == null || ev.equals("message") || ev.equals("messageerror")) {
                    add("RCH-2192", arg == null ? c : arg, ev == null ? fn + " with an event the check cannot see" : fn + "(\"" + ev + "\") talks past the SDK");
                } else if (global || callee.is("Id") && callee.binding == null) {
                    add("RCH-2191", callee, fn + " on the worker's global is not a name a bundle may use: it hears its events through drishti");
                }
            }
            boolean h = callee.is("Member") && !callee.computed && "h".equals(callee.name) && callee.a.is("Id") && callee.a.binding == null
                    && callee.a.name.equals("drishti")
                    || callee.is("Id") && callee.binding != null && "h".equals(callee.binding.sdkMember);
            if (h) {
                hCall(c);
            }
        }

        /** Text, or a {@code +} chain holding text; walked without recursion (a hostile chain of any length). */
        private static boolean stringish(JsNode root) {
            java.util.ArrayDeque<JsNode> todo = new java.util.ArrayDeque<>();
            todo.push(root);
            while (!todo.isEmpty()) {
                JsNode n = todo.pop();
                if (n.is("String") || n.is("Template") || n.is("TaggedTemplate")) {
                    return true;
                }
                if (n.is("Binary") && "+".equals(n.name)) {
                    if (n.b != null) {
                        todo.push(n.b);
                    }
                    if (n.a != null) {
                        todo.push(n.a);
                    }
                }
            }
            return false;
        }

        /** {@code h(tag, props, ...children)}: literal tags, attributes, style properties, classes and events in the vocabulary. */
        private void hCall(JsNode c) {
            JsNode tagNode = c.list.isEmpty() ? null : c.list.get(0);
            String tag = tagNode == null || tagNode.is("Spread") ? null : tagNode.literalText();
            if (tag == null) {
                unseen(tagNode == null ? c : tagNode, "a tag that is not a literal (the frame checks it when it is drawn)");
            } else if (!v.element(tag)) {
                add("RCH-2195", tagNode, "<" + tag + "> is not an element of the render vocabulary"
                        + (v.neverElements.contains(tag) ? " (it is never drawn)" : ""));
                tag = null;
            } else {
                factTags.add(tag);
                if (tag.equals("canvas")) {
                    canvas = true;
                }
            }
            boolean isCanvas = "canvas".equals(tag);
            JsNode props = c.list.size() > 1 ? c.list.get(1) : null;
            if (props == null || props.is("Literal") && "null".equals(props.name) || props.is("Id") && "undefined".equals(props.name) && props.binding == null) {
                if (isCanvas) {
                    add("RCH-2196", c, "a canvas without alt and onCanvas");
                }
                return;
            }
            if (!props.is("Object")) {
                eventsUnseen = true;                               // its on may hold events the check cannot name (RGK-212 never refuses those)
                unseen(props, "props that are not an object literal");
                if (isCanvas) {
                    add("RCH-2196", props, "a canvas whose alt and onCanvas the check cannot see: write them in the props");
                }
                return;
            }
            Set<String> keys = new LinkedHashSet<>();
            for (JsNode prop : props.list) {
                if (prop.is("Spread")) {
                    eventsUnseen = true;
                    unseen(prop, "props spread into an element");
                    continue;
                }
                String key = prop.computed ? (prop.a == null ? null : prop.a.literalText()) : prop.name;
                if (key == null) {
                    eventsUnseen = true;
                    unseen(prop, "a prop with a computed name");
                    continue;
                }
                keys.add(key);
                prop(tag, key, prop);
            }
            if (isCanvas && (!keys.contains("alt") || !keys.contains("onCanvas"))) {
                add("RCH-2196", props, "a canvas without " + (!keys.contains("alt") && !keys.contains("onCanvas") ? "alt and onCanvas"
                        : !keys.contains("alt") ? "alt" : "onCanvas"));
            }
        }

        private void prop(String tag, String key, JsNode prop) {
            JsNode value = prop.b;
            if (!SPECIAL_PROPS.contains(key)) {
                if (!v.attribute(tag == null ? "" : tag, key)) {
                    add("RCH-2195", prop, "\"" + key + "\" is not an attribute " + (tag == null ? "of any element" : "of <" + tag + ">")
                            + " in the render vocabulary");
                }
                return;
            }
            switch (key) {
                case "style" -> {
                    if (value != null && value.is("Object")) {
                        for (JsNode sp : value.list) {
                            String k = sp.is("Spread") ? null : sp.computed ? (sp.a == null ? null : sp.a.literalText()) : sp.name;
                            if (k == null) {
                                unseen(sp, "a style property the check cannot see");
                            } else if (!v.style.contains(k)) {
                                add("RCH-2195", sp, "\"" + k + "\" is not a style property of the render vocabulary");
                            }
                        }
                    } else if (value != null && value.literalText() != null) {
                        add("RCH-2195", value, "style is an object of the vocabulary's style properties, never text");
                    } else {
                        unseen(prop, "a style that is not an object literal");
                    }
                }
                case "on" -> {
                    if (value != null && value.is("Object")) {
                        for (JsNode ev : value.list) {
                            String k = ev.is("Spread") ? null : ev.computed ? (ev.a == null ? null : ev.a.literalText()) : ev.name;
                            if (k == null) {
                                eventsUnseen = true;
                                unseen(ev, "an event the check cannot see");
                            } else if (!v.events.contains(k)) {
                                add("RCH-2195", ev, "\"" + k + "\" is not an event of the render vocabulary");
                            } else {
                                factEvents.add(k);
                            }
                        }
                    } else {
                        eventsUnseen = true;
                        unseen(prop, "on that is not an object literal");
                    }
                }
                case "class" -> classes(value);
                case "capture" -> {
                    if (!(value != null && value.is("Literal") && "false".equals(value.name))) {
                        capture = true;
                    }
                }
                case "onCanvas" -> {
                    if (tag != null && !tag.equals("canvas")) {
                        add("RCH-2195", prop, "onCanvas is a canvas's key, not one of <" + tag + ">");
                    }
                }
                default -> {
                    // key, ref, prevent
                }
            }
        }

        /** The classes a value can take: literals checked, the branches of ?:, ||, ?? and && followed; walked without recursion. */
        private void classes(JsNode root) {
            java.util.ArrayDeque<JsNode> todo = new java.util.ArrayDeque<>();
            if (root != null) {
                todo.push(root);
            }
            while (!todo.isEmpty()) {
                JsNode value = todo.pop();
                String text = value.literalText();
                if (text != null) {
                    for (String c : text.trim().split("\\s+")) {
                        if (!c.isEmpty() && !v.classes.contains(c)) {
                            add("RCH-2195", value, "\"" + c + "\" is not a class of the render vocabulary");
                        }
                    }
                    continue;
                }
                switch (value.type) {
                    case "Cond" -> {
                        push(todo, value.c);
                        push(todo, value.b);
                    }
                    case "Binary" -> {
                        if ("||".equals(value.name) || "??".equals(value.name)) {
                            push(todo, value.b);
                            push(todo, value.a);
                        } else if ("&&".equals(value.name)) {
                            push(todo, value.b);
                        } else {
                            unseen(value, "a class that is not a literal");
                        }
                    }
                    case "Literal" -> {
                        // null, false: no class
                    }
                    default -> unseen(value, "a class that is not a literal");
                }
            }
        }

        private static void push(java.util.ArrayDeque<JsNode> todo, JsNode n) {
            if (n != null) {
                todo.push(n);
            }
        }

        private static int[] lineColumn(String s, int at) {
            int line = 1;
            int start = 0;
            for (int i = 0; i < at; i++) {
                char c = s.charAt(i);
                if (c == '\r' && i + 1 < s.length() && s.charAt(i + 1) == '\n') {
                    continue;
                }
                if (JsLexer.lineTerminator(c)) {
                    line++;
                    start = i + 1;
                }
            }
            return new int[] {line, at - start + 1};
        }
    }
}
