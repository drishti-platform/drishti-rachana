/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.code;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

/** The parser of classic scripts: the grammar a bundle uses parses, what is not a script is refused, names resolve to their scopes. */
class JsParserTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "a = b / c / d; e = /re[/]x/gi.test(f);",
        "x = y\n/re/g.exec(z)",                                          // no ASI before / : a division
        "let a = 1\nlet b = 2\n++a",
        "return_ = 1; function f() { return\n1 }",
        "const { a, b: [c, , d = 2], ...e } = o; [x, y] = [y, x];",
        "({ a = 1, b } = o);",
        "f(...args, ...[1, 2]); new F; new F(); new a.b.C(1).d; new.target === undefined;",
        "a?.b?.[c]?.(d); a ?? b; a ||= b; a &&= b; a ??= b; a ** b ** c; -(a ** 2);",
        "class A extends B { static #n = 0; #m() {} get x() { return 1; } set x(v) {} static { A.y = 1; } async *g() { yield* h(); } 'q'() {} [k]() {} f = 1\n g }",
        "const o = { get, set, async, static: 1, get g() { return 1; }, set s(v) {}, async m() { await 1; }, *gen() {}, [k]: 1, 'q': 2, 3: 4, ...p };",
        "async function f() { for await (const x of y) {} await z; } async () => 1; async x => x; async (a, b) => a; async(1, 2);",
        "label: for (;;) { continue label; } outer: while (1) break outer;",
        "switch (x) { case 1: case 2: y(); break; default: z(); }",
        "try { a(); } catch { b(); } finally { c(); } try { a(); } catch ({ message }) { }",
        "do x++; while (x < 3) y();",
        "const t = `a${b}c${`d${e}`}f`; tag`x${1}y`; String.raw`\\unicode`;",
        "if (a) b(); else if (c) d(); else { e(); }",
        "for (const [k, v] of m) {} for (let i = 0, j = 1; i < j; i++, j--) {} for (k in o) {}",
        "var x = (a, b) => ({ a, b }); var y = () => {}; var z = (a = 1, { b } = {}, [c] = [], ...d) => a;",
        "x = a ? b : c ? d : e; x = typeof a === 'undefined' && void 0; delete o[k]; x = !a, y = ~b;",
        "x = 0x1F + 0o17 + 0b101 + 1_000 + .5 + 5. + 1e-3 + 10n + 017;",
        "#!/usr/bin/env node\nx = 1;",
        "x = a\n(b)",                                                     // a call across the line, as the language reads it
        "x = { if: 1, class: 2, new: 3 }.if; y = a.class + a.new + a.for;",
        "let async = 1; async = 2; let of = [1]; for (const x of of) {}",
        "x = a in b; for (const k of [a in b]) {}",
        "debugger; ;;",
    })
    void validScriptsParse(String src) {
        JsParser.parse(src);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "let = ;", "a b", "f(", "if (a", "{", "}", "x = 'abc", "x = \"a\nb\"", "x = `abc", "/* open", "x = /abc", "x = 1.e", "x = 1__0",
        "x = 3in y", "import x from 'y';", "export default 1;", "x = import.meta;", "await f();", "throw\nnew Error();",
        "({ a = 1 });", "x = { a b };", "class { }", "function () {}", "for (let x of a, b) {}",
        "x = a ? b;", "x = \\u0061;", "x = 1 <!-- 2", "x = 1;\n--> y", "x = #a;", "x = (a, b);\n=> 1", "x = ();",
        "x = (...a);", "async function f() { await; }", "function* g() { yield = 1; }", "try {}",
        "x = \u00e9;", "x = 'a' \u00e9",
    })
    void invalidScriptsAreRefused(String src) {
        assertThatThrownBy(() -> JsParser.parse(src)).isInstanceOf(JsSyntaxError.class);
    }

    @Test
    void namesResolveToTheirScopes() {
        JsParser.Parsed p = JsParser.parse("const a = 1; function outer(b) { let c = a + b + d; { let e = c; } return e + arguments.length; }"
                + " const f = (g) => g + h + this; class K { m() { return K; } }");
        List<String> free = p.refs().stream().filter(r -> r.role == JsNode.Role.REF && r.binding == null).map(r -> r.name).toList();
        assertThat(free).containsExactly("d", "e", "h");
        assertThat(p.top().names.keySet()).contains("a", "outer", "f", "K");
    }

    @Test
    void aFunctionInABlockIsAlsoSeenInItsFunction() {
        JsParser.Parsed p = JsParser.parse("if (x) { function inner() {} } inner();");
        assertThat(p.top().names.get("inner").kind).isEqualTo("function");
    }

    @Test
    void arrowParametersAreBindingsNotReferences() {
        JsParser.Parsed p = JsParser.parse("const f = (a, { b }, [c], ...d) => a + b + c + d + e; const g = async x => x;");
        List<String> free = p.refs().stream().filter(r -> r.role == JsNode.Role.REF && r.binding == null).map(r -> r.name).toList();
        assertThat(free).containsExactly("e");
    }

    @Test
    void deepNestingIsRefusedNotAStackOverflow() {
        String deep = "x = " + "[".repeat(5000) + "]".repeat(5000) + ";";
        assertThatThrownBy(() -> JsParser.parse(deep)).isInstanceOf(JsSyntaxError.class).hasMessageContaining("nested too deeply");
    }

    @Test
    void literalTexts() {
        JsParser.Parsed p = JsParser.parse("f('a\\x41\\u0042\\u{43}\\n', `t`, `u${1}`);");
        JsNode call = p.program().list.get(0).a;
        assertThat(call.list.get(0).literalText()).isEqualTo("aABC\n");
        assertThat(call.list.get(1).literalText()).isEqualTo("t");
        assertThat(call.list.get(2).literalText()).isNull();
    }
}
