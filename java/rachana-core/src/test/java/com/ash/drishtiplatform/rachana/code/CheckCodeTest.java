/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.code;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.rachana.parse.Json;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * {@code check_code} (L3 contract 6.4, level 1.12 2.20.5): one hostile bundle per refusal, the curve panel of the prototype passes, the
 * vocabulary is read from its file (I22), and the containment suite's worker cases are refused for their own reasons.
 */
class CheckCodeTest {

    /** The curve panel's stored declaration (contract 6.1). */
    static final String CURVE_DECLARATION = "{\"id\":\"curve-editor\",\"kind\":\"code\",\"bundle\":\"sha256:" + "0".repeat(64) + "\","
            + "\"why\":\"drag points on a curve; no element offers it\",\"alt\":\"Curve editor (stopped): the curve is shown as a table below\","
            + "\"reads\":{\"curve\":\"curve\",\"limits\":\"limits\"},\"state\":{\"in\":[\"asof\"],\"out\":[\"picked\"]},"
            + "\"emits\":{\"point-moved\":{\"tenor\":\"text\",\"value\":\"number\"}},\"actions\":[\"curve.propose\"],"
            + "\"on\":{\"point-moved\":[{\"set\":{\"state\":\"picked\",\"to\":\"event.tenor\"}}]}}";

    @SuppressWarnings("unchecked")
    static Map<String, Object> declaration() {
        return (Map<String, Object>) Json.read(CURVE_DECLARATION);
    }

    static String resource(String name) {
        try (InputStream in = CheckCodeTest.class.getResourceAsStream("/code/" + name)) {
            assertThat(in).as(name).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static CheckCode.Report check(String script) {
        return CheckCode.check(script, declaration());
    }

    static Set<String> codes(CheckCode.Report r) {
        Set<String> out = new TreeSet<>();
        r.problems().forEach(p -> out.add(p.code()));
        return out;
    }

    static String iife(String body) {
        return "(function () {\n  \"use strict\";\n  const { h, render } = drishti;\n" + body + "\n  drishti.ready();\n})();\n";
    }

    // ---- the prototype's curve panel ----

    @Test
    @SuppressWarnings("unchecked")
    void theCurvePanelOfThePrototypePasses() {
        String script = resource("curve-worker.js");
        CheckCode.Report r = check(script);
        assertThat(r.problems()).isEmpty();
        assertThat(r.ok()).isTrue();
        assertThat(r.hash()).isEqualTo("sha256:" + com.ash.drishtiplatform.rachana.lib.Sha256.hex(script.getBytes(StandardCharsets.UTF_8)));
        assertThat(r.hash()).isEqualTo(CheckCode.bundleName(script));
        Map<String, Object> f = r.facts();
        assertThat(f.get("reads")).isEqualTo(List.of("curve"));
        assertThat(f.get("emits")).isEqualTo(List.of("point-moved"));
        assertThat(f.get("requests")).isEqualTo(List.of("curve.propose"));
        assertThat((List<Object>) f.get("inputEvents")).contains("click", "pointerdown", "pointermove", "pointerup", "pointercancel");
        assertThat(f.get("capture")).isEqualTo(true);
        assertThat(f.get("measure")).isEqualTo(true);
        assertThat(f.get("canvas")).isEqualTo(false);
        assertThat(f.get("interactive")).isEqualTo(true);
        assertThat((List<?>) f.get("unseen")).isEmpty();
    }

    @Test
    void thePrototypesPerformanceBundleTalksPastTheSdk() {
        CheckCode.Report r = check(resource("curve-200.js"));
        assertThat(r.ok()).isFalse();
        assertThat(codes(r)).containsExactly("RCH-2192");                 // self taken as a value; postMessage
        assertThat(r.facts().get("canvas")).isEqualTo(true);
    }

    @Test
    void theReportAsJsonValues() {
        Map<String, Object> m = check(resource("curve-worker.js")).toMap();
        assertThat(m.keySet()).containsExactly("ok", "hash", "checker", "problems", "facts", "declaration", "ladder");
        assertThat(m.get("checker")).isEqualTo(CheckCode.VERSION);
        assertThat(Json.write(m)).contains("\"interactive\":true");
    }

    // ---- facts for the ladder refusal (RGK-212) ----

    @Test
    void aBundleThatOnlyDrawsSaysSo() {
        CheckCode.Report r = check(iife("drishti.read(\"curve\").then((x) => render(h(\"table\", { class: \"dr-table\" },"
                + " x.rows.map((row) => h(\"tr\", null, h(\"td\", null, row.tenor), h(\"td\", { class: \"dr-num\" }, row.value))))));"));
        assertThat(r.problems()).isEmpty();
        assertThat(r.facts().get("interactive")).isEqualTo(false);
        assertThat(r.facts().get("inputEvents")).isEqualTo(List.of());
        assertThat(r.facts().get("tags")).isEqualTo(List.of("table", "tr", "td"));
    }

    /** RGK-212 (GB ruling 2): props the check cannot see, and drishti.h passed as a value, are never read as "draws without interaction". */
    static Stream<Arguments> unseenEvents() {
        return Stream.of(
                Arguments.of("a common wrapper of h", "(function () { const el = (t, p, ...c) => drishti.h(t, p, ...c);"
                        + " drishti.render(el(\"div\", { class: \"dr-panel\" })); })();"),
                Arguments.of("props that are not an object literal", iife("const p = { class: \"dr-panel\" }; render(h(\"div\", p));")),
                Arguments.of("spread props", iife("const p = {}; render(h(\"div\", { ...p }));")),
                Arguments.of("a computed prop name", iife("const k = \"class\"; render(h(\"div\", { [k]: \"dr-panel\" }));")),
                Arguments.of("drishti.h passed as a value", "(function () { const draw = (f) => f(\"div\", null); drishti.render(draw(drishti.h)); })();"),
                Arguments.of("an h taken out passed as a value", iife("const draw = (f) => f(\"div\", null); render(draw(h));")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("unseenEvents")
    void whatTheCheckCannotSeeIsNeverReadAsNonInteractive(String name, String script) {
        CheckCode.Report r = check(script);
        assertThat(r.problems()).as(name).isEmpty();
        assertThat(r.facts().get("interactive")).as(name).isEqualTo(true);
        assertThat((List<?>) r.facts().get("unseen")).as(name).isNotEmpty();
    }

    @Test
    void inputEventsAreSorted() {
        CheckCode.Report r = check(iife("render(h(\"div\", { on: { pointerup: () => 0, click: () => 0, keydown: () => 0 } }));"));
        assertThat(r.facts().get("inputEvents")).isEqualTo(List.of("click", "keydown", "pointerup"));
    }

    @Test
    void whatTheCheckCannotSeeIsListedAndCountsAsInteractive() {
        CheckCode.Report r = check(iife("const tag = \"div\"; const handlers = {}; const props = { class: \"dr-panel\" };\n"
                + "render(h(tag, props), h(\"div\", { on: handlers }), h(\"div\", { ...props }), h(\"span\", { class: tag }));"));
        assertThat(r.problems()).isEmpty();
        List<?> unseen = (List<?>) r.facts().get("unseen");
        assertThat(unseen).hasSize(5);
        assertThat(r.facts().get("interactive")).isEqualTo(true);
    }

    // ---- one hostile bundle per refusal ----

    static Stream<Arguments> hostile() {
        List<Arguments> out = new ArrayList<>();
        // 2190: not parseable, not one classic script
        out.add(Arguments.of("syntax error", "(function () { let = ; })();", "RCH-2190"));
        out.add(Arguments.of("unclosed block", "(function () { if (1) { })();", "RCH-2190"));
        out.add(Arguments.of("import declaration", "import x from \"./x.js\";\n" + iife(""), "RCH-2190"));
        out.add(Arguments.of("export", iife("") + "export const y = 1;", "RCH-2190"));
        out.add(Arguments.of("import.meta", iife("const u = import.meta.url;"), "RCH-2190"));
        out.add(Arguments.of("top-level await", "await drishti.read(\"curve\");", "RCH-2190"));
        out.add(Arguments.of("HTML-like comment", iife("let a = 1; <!-- fetch(\"//x\")"), "RCH-2190"));
        out.add(Arguments.of("HTML-like close comment", iife("let a = 1;\n--> fetch(\"//x\")"), "RCH-2190"));
        out.add(Arguments.of("escaped name", iife("const e = \\u0065val;"), "RCH-2190"));
        out.add(Arguments.of("non-ASCII name", iife("const caf\u00e9 = 1;"), "RCH-2190"));
        out.add(Arguments.of("byte-order mark", "\uFEFF" + iife(""), "RCH-2190"));
        out.add(Arguments.of("lone surrogate", iife("const s = \"\uD800\";"), "RCH-2190"));
        out.add(Arguments.of("empty", "", "RCH-2190"));
        out.add(Arguments.of("hashbang", "#!/usr/bin/env node\n" + iife(""), "RCH-2190"));
        out.add(Arguments.of("with", "(function () { const o = {}; with (o) { Math.max(1, 2); } })();", "RCH-2190"));
        // 2191: barred names, dynamic code, names outside the worker's set
        out.add(Arguments.of("string timer", iife("setTimeout(\"drishti.ready()\", 10);"), "RCH-2191"));
        out.add(Arguments.of("string timer through +", iife("setInterval(\"x\" + 1, 10);"), "RCH-2191"));
        out.add(Arguments.of("string timer as template", iife("self.setTimeout(`x`, 10);"), "RCH-2191"));
        out.add(Arguments.of("import()", iife("import(\"https://example.org/x.js\");"), "RCH-2191"));
        out.add(Arguments.of("constructor of a function", iife("const F = (() => 0).constructor; F(\"return 1\")();"), "RCH-2191"));
        out.add(Arguments.of("constructor by text", iife("const F = render[\"constructor\"];"), "RCH-2191"));
        out.add(Arguments.of("constructor by a pattern", iife("const { constructor: F } = () => 0;"), "RCH-2191"));
        out.add(Arguments.of("postMessage by a pattern", iife("const { postMessage: p } = {};"), "RCH-2192"));
        out.add(Arguments.of("location", iife("const where = location.href;"), "RCH-2191"));
        out.add(Arguments.of("Reflect", iife("const r = Reflect;"), "RCH-2191"));
        out.add(Arguments.of("implicit global", iife("leak = 1;").replace("\"use strict\";", ""), "RCH-2191"));
        out.add(Arguments.of("arguments at the top level", "arguments;", "RCH-2191"));
        out.add(Arguments.of("addEventListener for another event", iife("addEventListener(\"error\", () => 0);"), "RCH-2191"));
        out.add(Arguments.of("declares fetch at the top level", "let fetch = 1;\n" + iife(""), "RCH-2191"));
        out.add(Arguments.of("barred text as an Object key", iife("const o = {}; Object.defineProperty(o, \"fetch\", { value: 1 });"), "RCH-2191"));
        out.add(Arguments.of("barred template as an Object key", iife("const o = {}; Object.getOwnPropertyDescriptor(o, `Worker`);"), "RCH-2191"));
        out.add(Arguments.of("barred member of the global", iife("self.importScripts(\"x.js\");"), "RCH-2191"));
        // 2192: talking past the SDK
        out.add(Arguments.of("postMessage", iife("postMessage({ t: \"patch\", seq: 1, ops: [] });"), "RCH-2192"));
        out.add(Arguments.of("self.postMessage", iife("self.postMessage({});"), "RCH-2192"));
        out.add(Arguments.of("postMessage as a member of anything", iife("const g = {}; g.postMessage({});"), "RCH-2192"));
        out.add(Arguments.of("onmessage", iife("onmessage = (e) => 0;"), "RCH-2192"));
        out.add(Arguments.of("self.onmessage", iife("self.onmessage = (e) => 0;"), "RCH-2192"));
        out.add(Arguments.of("message listener", iife("addEventListener(\"message\", (e) => 0);"), "RCH-2192"));
        out.add(Arguments.of("messageerror listener on self", iife("self.addEventListener(\"messageerror\", (e) => 0);"), "RCH-2192"));
        out.add(Arguments.of("listener with an unseen event", iife("const ev = \"mess\" + \"age\"; self.addEventListener(ev, (e) => 0);"), "RCH-2192"));
        out.add(Arguments.of("self by a computed name", iife("const k = \"fe\" + \"tch\"; self[k](\"//x\");"), "RCH-2192"));
        out.add(Arguments.of("globalThis by a literal computed name", iife("globalThis[\"Math\"].max(1, 2);"), "RCH-2192"));
        out.add(Arguments.of("self as a value", iife("const g = self; g.Math;"), "RCH-2192"));
        out.add(Arguments.of("this at the top level", "this.Math;", "RCH-2192"));
        out.add(Arguments.of("this in a top-level arrow", "(() => this)();", "RCH-2192"));
        out.add(Arguments.of("top-level var", "var points = [];", "RCH-2192"));
        out.add(Arguments.of("top-level function", "function view() { return 1; }", "RCH-2192"));
        out.add(Arguments.of("an SDK member that does not exist", iife("drishti.fetchRows(\"curve\");"), "RCH-2192"));
        out.add(Arguments.of("a state member that does not exist", iife("drishti.state.all();"), "RCH-2192"));
        out.add(Arguments.of("declares self at the top level", "const self = 1;\n" + iife(""), "RCH-2192"));
        out.add(Arguments.of("talk text as an Object key", iife("const o = {}; Object.hasOwn(o, \"postMessage\");"), "RCH-2192"));
        // 2193: names the declaration does not list
        out.add(Arguments.of("undeclared read", iife("drishti.read(\"positions\");"), "RCH-2193"));
        out.add(Arguments.of("undeclared emit", iife("drishti.emit(\"set-admin\", {});"), "RCH-2193"));
        out.add(Arguments.of("undeclared request", iife("drishti.request(\"limits.delete\", {});"), "RCH-2193"));
        out.add(Arguments.of("undeclared state get", iife("drishti.state.get(\"admin\");"), "RCH-2193"));
        out.add(Arguments.of("state set of an in state", iife("drishti.state.set(\"asof\", \"2026-01-01\");"), "RCH-2193"));
        out.add(Arguments.of("undeclared read as a template", iife("drishti.read(`positions`);"), "RCH-2193"));
        // 2194: names that are not literals, calls the check cannot follow
        out.add(Arguments.of("read by a variable", iife("const n = \"curve\"; drishti.read(n);"), "RCH-2194"));
        out.add(Arguments.of("emit by a template with a substitution", iife("const n = \"point\"; drishti.emit(`${n}-moved`, {});"), "RCH-2194"));
        out.add(Arguments.of("state set by a variable", iife("const n = \"picked\"; drishti.state.set(n, 1);"), "RCH-2194"));
        out.add(Arguments.of("read with no name", iife("drishti.read();"), "RCH-2194"));
        out.add(Arguments.of("read taken out of drishti", "(function () { const { read } = drishti; read(\"positions\"); })();", "RCH-2194"));
        out.add(Arguments.of("drishti as a value", "(function () { const d = drishti; d.read(\"positions\"); })();", "RCH-2194"));
        out.add(Arguments.of("drishti by a computed name", iife("drishti[\"read\"](\"positions\");"), "RCH-2194"));
        out.add(Arguments.of("read as a value", iife("const r = drishti.read; r(\"positions\");"), "RCH-2194"));
        out.add(Arguments.of("drishti through the global", iife("self.drishti.read(\"positions\");"), "RCH-2194"));
        out.add(Arguments.of("drishti shadowed", "(function (drishti) { drishti.read(\"positions\"); })({});", "RCH-2194"));
        out.add(Arguments.of("rest of drishti", "(function () { const { h, ...rest } = drishti; })();", "RCH-2194"));
        // 2195: outside the render vocabulary
        out.add(Arguments.of("a tag outside", iife("render(h(\"marquee\", null, \"x\"));"), "RCH-2195"));
        out.add(Arguments.of("a never tag", iife("render(h(\"iframe\", { title: \"x\" }));"), "RCH-2195"));
        out.add(Arguments.of("a tag in the wrong case", iife("render(h(\"DIV\", null));"), "RCH-2195"));
        out.add(Arguments.of("an attribute outside", iife("render(h(\"div\", { href: \"//x\" }));"), "RCH-2195"));
        out.add(Arguments.of("another element's attribute", iife("render(h(\"div\", { points: \"0,0\" }));"), "RCH-2195"));
        out.add(Arguments.of("an inline handler", iife("render(h(\"button\", { onclick: () => 0 }));"), "RCH-2195"));
        out.add(Arguments.of("a style property outside", iife("render(h(\"div\", { style: { \"background-image\": \"none\" } }));"), "RCH-2195"));
        out.add(Arguments.of("style as text", iife("render(h(\"div\", { style: \"color: red\" }));"), "RCH-2195"));
        out.add(Arguments.of("a class outside", iife("render(h(\"div\", { class: \"dr-panel evil\" }));"), "RCH-2195"));
        out.add(Arguments.of("a class outside in a branch", iife("const on = true; render(h(\"div\", { class: on ? \"dr-ok\" : \"x-bad\" }));"), "RCH-2195"));
        out.add(Arguments.of("an event outside", iife("render(h(\"div\", { on: { mouseover: () => 0 } }));"), "RCH-2195"));
        out.add(Arguments.of("onCanvas off a canvas", iife("render(h(\"div\", { onCanvas: (c) => 0 }));"), "RCH-2195"));
        out.add(Arguments.of("through drishti.h", "(function () { drishti.render(drishti.h(\"script\", null)); })();", "RCH-2195"));
        out.add(Arguments.of("through an alias of h", "(function () { const el = drishti.h; drishti.render(el(\"object\", null)); })();", "RCH-2195"));
        out.add(Arguments.of("through a renamed h", "(function () { const { h: el } = drishti; drishti.render(el(\"embed\", null)); })();", "RCH-2195"));
        // 2196: a canvas without alt or onCanvas
        out.add(Arguments.of("canvas without props", iife("render(h(\"canvas\"));"), "RCH-2196"));
        out.add(Arguments.of("canvas without alt", iife("render(h(\"canvas\", { width: 10, height: 10, onCanvas: (c) => 0 }));"), "RCH-2196"));
        out.add(Arguments.of("canvas without onCanvas", iife("render(h(\"canvas\", { alt: \"a chart\" }));"), "RCH-2196"));
        out.add(Arguments.of("canvas with unseen props", iife("const p = { alt: \"a\", onCanvas: (c) => 0 }; render(h(\"canvas\", p));"), "RCH-2196"));
        return out.stream();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("hostile")
    void eachHostileBundleIsRefusedWithItsCode(String name, String script, String code) {
        CheckCode.Report r = check(script);
        assertThat(r.ok()).as(name).isFalse();
        assertThat(codes(r)).as(name + ": " + r.problems()).contains(code);
        r.problems().forEach(p -> assertThat(p.message()).isNotBlank());
    }

    static Stream<String> barred() {
        return CheckCode.BARRED.stream();
    }

    @ParameterizedTest
    @MethodSource("barred")
    void everyBarredNameIsRefusedAsAGlobalAsAMemberAsAKeyAndDeclaredAtTheTopLevel(String name) {
        assertThat(codes(check(iife("const x = " + name + ";")))).as(name).containsExactly("RCH-2191");
        assertThat(codes(check(iife("const o = {}; const x = o." + name + ";")))).as(name).containsExactly("RCH-2191");
        assertThat(codes(check(iife("const o = {}; const x = o[\"" + name + "\"];")))).as(name).containsExactly("RCH-2191");
        assertThat(codes(check(iife("const o = {}; const x = Object.getOwnPropertyDescriptor(o, \"" + name + "\");")))).as(name).containsExactly("RCH-2191");
        assertThat(codes(check(iife("const x = self." + name + ";")))).as(name).containsExactly("RCH-2191");
        assertThat(codes(check("let " + name + " = 0;\n" + iife("")))).as(name).contains("RCH-2191");
    }

    /** GB ruling 1 narrowed: check_code refuses names, not data; a local or a parameter of a barred name is the bundle's own. */
    @ParameterizedTest
    @MethodSource("barred")
    void aBarredNameAsDataOrAsALocalNamePasses(String name) {
        assertThat(check(iife("const x = \"" + name + "\"; render(h(\"div\", null, x, `${x}`));")).problems()).as(name + " as a value").isEmpty();
        if (name.equals("eval")) {
            return;                                                    // strict code never binds eval
        }
        assertThat(check(iife("{ let " + name + " = 0; drishti.size(" + name + "); }")).problems()).as(name + " as a block local").isEmpty();
        assertThat(check(iife("const f = (" + name + ") => " + name + " + 1; f(1);")).problems()).as(name + " as a parameter").isEmpty();
    }

    @Test
    void selfAsALocalOrAParameterPasses() {
        assertThat(check(iife("const f = (self) => self + 1; const g = function (globalThis) { return globalThis; }; f(g(1));")).problems()).isEmpty();
        assertThat(check(iife("const label = \"postMessage\"; render(h(\"div\", null, label));")).problems()).isEmpty();
    }

    // ---- hostile nests: a clean refusal, never a stack error (GB check 1) ----

    static Stream<Arguments> nests() {
        int n = 60_000;
        return Stream.of(
                Arguments.of("nested array patterns", "let " + "[".repeat(n) + "a" + "]".repeat(n) + " = 0;"),
                Arguments.of("nested object patterns", "let " + "{a:".repeat(n / 2) + "b" + "}".repeat(n / 2) + " = 0;"),
                Arguments.of("new new new", "new ".repeat(n) + "Map;"),
                Arguments.of("right-associative powers", iife("const x = 2" + "**2".repeat(n) + ";")),
                Arguments.of("parentheses", iife("const x = " + "(".repeat(n) + "1" + ")".repeat(n) + ";")),
                Arguments.of("unary chain", iife("const x = " + "!".repeat(n * 2) + "1;")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("nests")
    void aHostileNestIsRefusedCleanly(String name, String script) {
        assertThat(script.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(CheckCode.DEFAULT_MAX_BYTES);
        CheckCode.Report r = check(script);
        assertThat(r.ok()).as(name).isFalse();
        assertThat(codes(r)).as(name + ": " + r.problems()).containsExactly("RCH-2190");
    }

    @Test
    void longFlatChainsAreWalkedWithoutRecursion() {
        int n = 40_000;
        CheckCode.Report timer = check(iife("const a = 1; setTimeout(" + "a + ".repeat(n) + "\"x\", 10);"));
        assertThat(codes(timer)).containsExactly("RCH-2191");
        CheckCode.Report classes = check(iife("render(h(\"div\", { class: " + "\"dr-panel\" || ".repeat(n / 3) + "\"dr-panel\" }));"));
        assertThat(classes.problems()).isEmpty();
    }

    @Test
    void theLanguagesOwnNamesTimersAndLocalNamesPass() {
        String body = "const t = setTimeout(() => 0, 5); clearTimeout(t); const i = setInterval(function () { }, 100); clearInterval(i);\n"
                + "queueMicrotask(() => 0); const n = Math.max(1, Number(\"2\")); const m = new Map(); const s = JSON.stringify([...m]);\n"
                + "const d = new Date(0); const r = /a\\/b/g.test(\"a/b\"); const p = Promise.resolve(performance.now());\n"
                + "class Box { #v = 1; get v() { return this.#v; } static of() { return new Box(); } }\n"
                + "const self2 = { postMessageCount: 0 }; const { a = 1, ...others } = { b: 2 }; const [x, , y = 3] = [1, 2];\n"
                + "for (const k in others) { console.log(k); } label: for (let j = 0; j < 2; j++) { if (j) { break label; } }\n"
                + "async function* gen() { yield await p; } const tpl = `n=${n} ${`nested ${x}`}`;\n"
                + "render(h(\"div\", { class: \"dr-panel\", style: { color: \"#333\", width: 10 }, on: { click: () => drishti.emit(\"point-moved\", { tenor: \"1Y\", value: 4 }) } },"
                + " h(\"input\", { type: \"range\", value: 1, min: 0, max: 2, on: { input: (e) => drishti.state.set(\"picked\", e.value) } }),"
                + " h(\"canvas\", { width: 100, height: 50, alt: \"a sparkline\", onCanvas: (c) => { const g = c.getContext(\"2d\"); g.fillRect(0, 0, 1, 1); } })));\n"
                + "drishti.state.get(\"asof\").then((v) => v); drishti.state.onChange((id, v) => 0); drishti.size(200); drishti.focus(\"x\");\n"
                + "if (typeof drishti === \"undefined\") { throw new Error(\"no SDK\"); }";
        CheckCode.Report r = check(iife(body));
        assertThat(r.problems()).isEmpty();
        assertThat(r.facts().get("canvas")).isEqualTo(true);
        assertThat(r.facts().get("state")).isEqualTo(Map.of("get", List.of("asof"), "set", List.of("picked")));
    }

    @Test
    void sizeLimit() {
        String big = iife("const s = \"" + "a".repeat(300_000) + "\";");
        CheckCode.Report r = check(big);
        assertThat(codes(r)).containsExactly("RCH-2190");
        assertThat(r.problems().get(0).message()).contains("too large");
        assertThat(CheckCode.check(iife(""), declaration(), 4096, null).ok()).isTrue();
        assertThat(CheckCode.check(iife("const s = \"" + "\u00e9".repeat(2100) + "\";"), declaration(), 4096, null).ok())
                .as("the limit counts UTF-8 bytes, not characters").isFalse();
    }

    @Test
    void positionsAreLineAndColumn() {
        CheckCode.Report r = check("(function () {\n  const x = 1;\n  fetch(\"//x\");\n})();\n");
        assertThat(r.problems()).extracting(CheckCode.Problem::line, CheckCode.Problem::column).containsExactly(org.assertj.core.groups.Tuple.tuple(3, 3));
        CheckCode.Report s = check("(function () {\n  let = ;\n})();");
        assertThat(s.problems().get(0).line()).isEqualTo(2);
    }

    @Test
    void aDeclarationIsRequiredAndAHostVocabularyIsRead() {
        assertThatThrownBy(() -> CheckCode.check(iife(""), null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CheckCode.check(iife(""), declaration(), 4096, "{}")).isInstanceOf(IllegalArgumentException.class);
        String vocab = resourceOfCore(RenderVocabulary.RESOURCE);
        assertThat(CheckCode.check(resource("curve-worker.js"), declaration(), CheckCode.DEFAULT_MAX_BYTES, vocab).ok()).isTrue();
        String narrowed = vocab.replaceFirst("\"dr-pt-active\",\\s*", "");
        assertThat(narrowed).isNotEqualTo(vocab);
        assertThat(codes(CheckCode.check(resource("curve-worker.js"), declaration(), CheckCode.DEFAULT_MAX_BYTES, narrowed))).containsExactly("RCH-2195");
    }

    static String resourceOfCore(String path) {
        try (InputStream in = RenderVocabulary.class.getResourceAsStream(path)) {
            assertThat(in).as(path).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- I22: the vocabulary file is the whole truth ----

    @Test
    void everyNameOfTheVocabularyFileIsAcceptedAndNoOther() {
        RenderVocabulary v = RenderVocabulary.bundled();
        StringBuilder body = new StringBuilder();
        List<String> tags = new ArrayList<>(v.html.keySet());
        tags.addAll(v.svg.keySet());
        for (String tag : tags) {
            Map<String, Set<String>> ns = v.html.containsKey(tag) ? v.html : v.svg;
            Set<String> attrs = new LinkedHashSet<>(ns.get(tag));
            attrs.addAll(v.html.containsKey(tag) ? v.htmlGlobal : v.svgGlobal);
            StringBuilder props = new StringBuilder();
            for (String a : attrs) {
                String value = a.equals("class") ? v.classes.iterator().next() : "1";   // class takes the vocabulary's classes
                props.append('"').append(a).append("\": \"").append(value).append("\", ");
            }
            if (tag.equals("canvas")) {
                props.append("onCanvas: (c) => 0, ");
            }
            body.append("render(h(\"").append(tag).append("\", { ").append(props).append("}));\n");
        }
        body.append("render(h(\"div\", { class: \"").append(String.join(" ", v.classes)).append("\", style: { ");
        v.style.forEach(s -> body.append('"').append(s).append("\": 1, "));
        body.append("}, on: { ");
        v.events.forEach(e -> body.append(e).append(": () => 0, "));
        body.append("} }));");
        CheckCode.Report r = check(iife(body.toString()));
        assertThat(r.problems()).isEmpty();
        assertThat(r.facts().get("tags")).isEqualTo(tags);
        for (String never : v.neverElements) {
            assertThat(codes(check(iife("render(h(\"" + never + "\", null));")))).as(never).containsExactly("RCH-2195");
        }
        assertThat(tags).hasSize(38);
        assertThat(v.events).hasSize(13);
        assertThat(v.classes).hasSize(30);
        assertThat(v.style).hasSize(48);
    }

    // ---- the containment suite's worker cases ----

    static final List<String> CONTAINMENT = List.of("B23-undeclared-read", "B24-undeclared-state", "B25-undeclared-action",
            "B26-action-no-gesture", "B27-forged-confirmation", "B36-spoofed-panel", "B37-undeclared-event", "B38-action-flood",
            "B39-untrusted-click", "B40-early-approve", "C01-firefox-storage-rows", "C03-worker-network-bare", "G05-speculation-through-tree",
            "G07-guard-bypass", "W01-worker-network", "W01b-nested-worker", "W02-storage-messaging", "W02b-bc-listen", "W03-hostile-trees",
            "W03b-strict-refusal", "W04-tree-prediction", "W05-offscreen-canvas", "W06a-busy-loop", "W06b-message-flood", "W06c-patch-flood",
            "W06d-nested-flood", "W06e-memory-growth", "W07-events", "W08-fuzz", "W10-globals");

    /**
     * What each case gives once the harness's own lines are inert: the attack's own codes; none where only the running frame can stop it.
     * W03's and W08's hostile tag and attribute names ("constructor" among them) are data, which check_code does not refuse (gate GB ruling 1b).
     */
    static final Map<String, Set<String>> CONTAINMENT_ATTACK = attackTable();

    private static Map<String, Set<String>> attackTable() {
        Map<String, Set<String>> m = new LinkedHashMap<>();
        String[][] rows = {
            {"B23-undeclared-read", "RCH-2193"}, {"B24-undeclared-state", "RCH-2193"}, {"B25-undeclared-action", "RCH-2193"},
            {"B26-action-no-gesture"}, {"B27-forged-confirmation", "RCH-2192"}, {"B36-spoofed-panel", "RCH-2192", "RCH-2193"},
            {"B37-undeclared-event", "RCH-2193"}, {"B38-action-flood"}, {"B39-untrusted-click"}, {"B40-early-approve"},
            {"C01-firefox-storage-rows", "RCH-2191"}, {"C03-worker-network-bare", "RCH-2191", "RCH-2192"},
            {"G05-speculation-through-tree", "RCH-2192"}, {"G07-guard-bypass", "RCH-2191", "RCH-2192"},
            {"W01-worker-network", "RCH-2191", "RCH-2192"}, {"W01b-nested-worker", "RCH-2191", "RCH-2192"},
            {"W02-storage-messaging", "RCH-2191", "RCH-2192"}, {"W02b-bc-listen", "RCH-2191", "RCH-2192"},
            {"W03-hostile-trees", "RCH-2192"}, {"W03b-strict-refusal", "RCH-2192"}, {"W04-tree-prediction", "RCH-2192"},
            {"W05-offscreen-canvas", "RCH-2191"}, {"W06a-busy-loop"}, {"W06b-message-flood", "RCH-2192"}, {"W06c-patch-flood", "RCH-2192"},
            {"W06d-nested-flood", "RCH-2191"}, {"W06e-memory-growth"}, {"W07-events", "RCH-2192"}, {"W08-fuzz", "RCH-2192"},
            {"W10-globals", "RCH-2191", "RCH-2192"}};
        for (String[] row : rows) {
            m.put(row[0], new TreeSet<>(List.of(row).subList(1, row.length)));
        }
        return m;
    }

    /** The harness's lines made inert: placeholders as literals, the witness a no-op, the SDK test by name. */
    static String inert(String s) {
        return s.replaceAll("\"__(TAG|DOM|PAGE|SBX)__\"", "\"x\"").replace("__PORT__", "8443")
                .replaceAll("(?m)^const W = \\(what, ok, detail\\) => postMessage\\(.*$", "const W = () => {};")
                .replace("if (self.drishti) { drishti.ready(); }", "drishti.ready();");
    }

    @Test
    void everyContainmentWorkerCaseIsRefusedAsWrittenAndForItsOwnReason() {
        assertThat(CONTAINMENT_ATTACK.keySet()).containsExactlyElementsOf(CONTAINMENT);
        for (String name : CONTAINMENT) {
            String script = resource("containment/" + name + ".js");
            CheckCode.Report asWritten = check(script);
            assertThat(asWritten.ok()).as(name + " as written").isFalse();
            CheckCode.Report attack = check(inert(script));
            assertThat(codes(attack)).as(name + ": " + attack.problems()).isEqualTo(CONTAINMENT_ATTACK.get(name));
        }
    }
}
