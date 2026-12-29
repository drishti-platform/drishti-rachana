/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.code;

import com.ash.drishtiplatform.rachana.code.JsLexer.Kind;
import com.ash.drishtiplatform.rachana.code.JsLexer.Token;
import com.ash.drishtiplatform.rachana.code.JsNode.Binding;
import com.ash.drishtiplatform.rachana.code.JsNode.Role;
import com.ash.drishtiplatform.rachana.code.JsNode.Scope;
import com.ash.drishtiplatform.rachana.model.Ordered;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * A recursive-descent parser of a classic script (ECMAScript 2024 Script goal; nothing runs), with its scopes: every identifier that is
 * read is resolved to the declaration it names, or to none (a global). Module syntax ({@code import} and {@code export} declarations,
 * {@code import.meta}) is refused: a bundle is one classic script. {@code import(...)} parses (the check refuses it by name).
 *
 * <p>Node types and their fields: statements {@code Program(list)}, {@code Var(name kind; list Declarator(a target, b init))},
 * {@code Function} and {@code Arrow} ({@code name}, {@code a} the name, {@code list} parameters, {@code b} body, {@code value} the
 * modifiers, {@code flag} a declaration), {@code Class(a name, b super, list Method|Field|StaticBlock; flag declaration)},
 * {@code If(a,b,c)}, {@code For(a,b,c,d)}, {@code ForIn|ForOf(a,b,c)}, {@code While(a,b)}, {@code DoWhile(a,b)}, {@code Return(a)},
 * {@code Throw(a)}, {@code Try(a block, b parameter, c handler, d finally)}, {@code Switch(a, list Case(a, list))}, {@code Block(list)},
 * {@code Labeled(name, a)}, {@code Break}, {@code Continue}, {@code Empty}, {@code Debugger}, {@code With(a,b)}, {@code Expr(a)};
 * expressions {@code Id(name)}, {@code This}, {@code Super}, {@code String(value)}, {@code Number(name)}, {@code Regex(name)},
 * {@code Literal(name)}, {@code Template(parts, list)}, {@code TaggedTemplate(a,b)}, {@code Array(list, null for a hole)},
 * {@code Object(list Prop|Spread)}, {@code Prop(name or a computed key, b value, value kind)}, {@code Spread(a)}, {@code Unary},
 * {@code Update}, {@code Binary} ({@code name} the operator), {@code Assign(name, a, b)}, {@code Cond(a,b,c)}, {@code Seq(list)},
 * {@code Member(a, name or b computed; optional; flag private)}, {@code Call(a, list; optional)}, {@code New(a, list)},
 * {@code ImportCall(a)}, {@code Meta(name)}, {@code Yield(a)}, {@code Await(a)}, {@code PrivateName(name)}; patterns
 * {@code ObjectPattern}, {@code ArrayPattern}, {@code Rest(a)}, {@code AssignPattern(a, b)}.
 */
final class JsParser {

    private static final Set<String> RESERVED = Ordered.set("break", "case", "catch", "class", "const", "continue", "debugger", "default",
            "delete", "do", "else", "enum", "export", "extends", "false", "finally", "for", "function", "if", "import", "in", "instanceof",
            "new", "null", "return", "super", "switch", "this", "throw", "true", "try", "typeof", "var", "void", "while", "with");
    private static final Set<String> ASSIGN = Ordered.set("=", "+=", "-=", "*=", "/=", "%=", "**=", "<<=", ">>=", ">>>=", "&=", "|=", "^=",
            "&&=", "||=", "??=");
    private static final int MAX_DEPTH = 400;

    /** The parse: the tree, its top scope and every identifier read. */
    record Parsed(JsNode program, Scope top, List<JsNode> refs, List<JsNode> bindings) {}

    private final JsLexer lex;
    private Token cur;
    private Token prev;
    private Scope scope;
    private final List<JsNode> refs = new ArrayList<>();
    private final List<JsNode> bindings = new ArrayList<>();
    private boolean inAsync;
    private boolean inGenerator;
    private boolean noIn;
    private int depth;
    private int coverInits;

    private JsParser(String src) {
        this.lex = new JsLexer(src);
    }

    /** Parses one classic script. @throws JsSyntaxError when it cannot be read */
    static Parsed parse(String src) {
        JsParser p = new JsParser(src);
        p.scope = new Scope(null, true, false);
        p.cur = p.lex.next();
        JsNode program = new JsNode("Program", 1, 1);
        while (p.cur.kind != Kind.EOF) {
            program.list.add(p.statement());
        }
        if (p.coverInits != 0) {
            throw new JsSyntaxError("a shorthand property with = outside a destructuring target", 1, 1);
        }
        link(program, null);
        for (JsNode r : p.refs) {
            if (r.role == Role.REF) {
                r.binding = r.scope.resolve(r.name);
            }
        }
        return new Parsed(program, p.scope, p.refs, p.bindings);
    }

    private static void link(JsNode n, JsNode parent) {
        java.util.ArrayDeque<JsNode[]> stack = new java.util.ArrayDeque<>();
        stack.push(new JsNode[] {n, parent});
        while (!stack.isEmpty()) {
            JsNode[] e = stack.pop();
            e[0].parent = e[1];
            for (JsNode k : e[0].children()) {
                stack.push(new JsNode[] {k, e[0]});
            }
        }
    }

    // ---- tokens ----

    private void advance() {
        prev = cur;
        cur = lex.next();
    }

    private Token peek() {
        int[] m = lex.mark();
        try {
            return lex.next();
        } catch (JsSyntaxError e) {
            return new Token(Kind.EOF, "", cur.end, cur.end, cur.line, cur.column, false, false);
        } finally {
            lex.reset(m);
        }
    }

    private boolean at(String punct) {
        return cur.is(punct);
    }

    private boolean eat(String punct) {
        if (cur.is(punct)) {
            advance();
            return true;
        }
        return false;
    }

    private void expect(String punct) {
        if (!cur.is(punct)) {
            throw err("expected '" + punct + "' but found " + describe(cur));
        }
        advance();
    }

    private void expectName(String name) {
        if (!cur.isName(name)) {
            throw err("expected '" + name + "' but found " + describe(cur));
        }
        advance();
    }

    private void semicolon() {
        if (eat(";")) {
            return;
        }
        if (at("}") || cur.kind == Kind.EOF || cur.newlineBefore) {
            return;
        }
        throw err("expected ';' or a line break before " + describe(cur));
    }

    private JsSyntaxError err(String message) {
        return new JsSyntaxError(message, cur.line, cur.column);
    }

    private static String describe(Token t) {
        return switch (t.kind) {
            case EOF -> "the end of the script";
            case STRING -> "a string";
            case NUMBER -> "the number " + t.value;
            case TEMPLATE -> "a template";
            case REGEX -> "a regular expression";
            case PRIVATE -> "#" + t.value;
            default -> "'" + t.value + "'";
        };
    }

    private boolean identifierToken() {
        return cur.kind == Kind.NAME && !RESERVED.contains(cur.value)
                && !(inGenerator && cur.value.equals("yield")) && !(inAsync && cur.value.equals("await"));
    }

    private String identifierName() {
        if (cur.kind != Kind.NAME) {
            throw err("expected a name but found " + describe(cur));
        }
        String v = cur.value;
        advance();
        return v;
    }

    private void enter() {
        if (++depth > MAX_DEPTH) {
            throw err("the script is nested too deeply");
        }
    }

    // ---- scopes ----

    private Scope push(boolean function, boolean arrow) {
        scope = new Scope(scope, function, arrow);
        return scope;
    }

    private void pop(Scope s) {
        scope = s.parent;
    }

    private JsNode ref(Token t) {
        JsNode n = new JsNode("Id", t);
        n.name = t.value;
        n.scope = scope;
        refs.add(n);
        return n;
    }

    private void declare(JsNode id, String kind, Scope where) {
        id.role = Role.BINDING;
        Binding b = new Binding(id.name, kind, id);
        where.names.putIfAbsent(id.name, b);
        id.binding = where.names.get(id.name);
        bindings.add(id);
    }

    /** Declares every name a pattern binds. */
    private void declarePattern(JsNode p, String kind, Scope where) {
        if (p == null) {
            return;
        }
        switch (p.type) {
            case "Id" -> declare(p, kind, where);
            case "ObjectPattern" -> {
                for (JsNode prop : p.list) {
                    declarePattern(prop.is("Rest") ? prop.a : prop.b, kind, where);
                }
            }
            case "ArrayPattern" -> {
                for (JsNode e : p.list) {
                    declarePattern(e, kind, where);
                }
            }
            case "Rest" -> declarePattern(p.a, kind, where);
            case "AssignPattern" -> declarePattern(p.a, kind, where);
            default -> throw new JsSyntaxError("not a name to declare", p.line, p.column);
        }
    }

    // ---- statements ----

    private JsNode statement() {
        enter();
        try {
            return statement0();
        } finally {
            depth--;
        }
    }

    private JsNode statement0() {
        Token t = cur;
        if (t.kind == Kind.PUNCT) {
            switch (t.value) {
                case "{" -> {
                    return block();
                }
                case ";" -> {
                    advance();
                    return new JsNode("Empty", t);
                }
                default -> {
                    return expressionStatement();
                }
            }
        }
        if (t.kind != Kind.NAME) {
            return expressionStatement();
        }
        switch (t.value) {
            case "var", "const" -> {
                JsNode v = variables(t.value);
                semicolon();
                return v;
            }
            case "let" -> {
                Token n = peek();
                if (n.kind == Kind.NAME && !n.value.equals("in") && !n.value.equals("instanceof") || n.is("[") || n.is("{")) {
                    JsNode v = variables("let");
                    semicolon();
                    return v;
                }
                return expressionStatement();
            }
            case "function" -> {
                return function(true, false, true);
            }
            case "async" -> {
                Token n = peek();
                if (n.isName("function") && !n.newlineBefore) {
                    advance();
                    return function(true, true, true);
                }
                return expressionStatement();
            }
            case "class" -> {
                return classNode(true);
            }
            case "if" -> {
                advance();
                JsNode n = new JsNode("If", t);
                expect("(");
                n.a = expression();
                expect(")");
                n.b = statement();
                if (cur.isName("else")) {
                    advance();
                    n.c = statement();
                }
                return n;
            }
            case "for" -> {
                return forStatement();
            }
            case "while" -> {
                advance();
                JsNode n = new JsNode("While", t);
                expect("(");
                n.a = expression();
                expect(")");
                n.b = statement();
                return n;
            }
            case "do" -> {
                advance();
                JsNode n = new JsNode("DoWhile", t);
                n.a = statement();
                expectName("while");
                expect("(");
                n.b = expression();
                expect(")");
                eat(";");
                return n;
            }
            case "return" -> {
                advance();
                JsNode n = new JsNode("Return", t);
                if (!at(";") && !at("}") && cur.kind != Kind.EOF && !cur.newlineBefore) {
                    n.a = expression();
                }
                semicolon();
                return n;
            }
            case "throw" -> {
                advance();
                if (cur.newlineBefore) {
                    throw err("a line break after throw");
                }
                JsNode n = new JsNode("Throw", t);
                n.a = expression();
                semicolon();
                return n;
            }
            case "break", "continue" -> {
                advance();
                JsNode n = new JsNode(t.value.equals("break") ? "Break" : "Continue", t);
                if (cur.kind == Kind.NAME && !cur.newlineBefore && !RESERVED.contains(cur.value)) {
                    n.name = cur.value;
                    advance();
                }
                semicolon();
                return n;
            }
            case "try" -> {
                return tryStatement();
            }
            case "switch" -> {
                return switchStatement();
            }
            case "debugger" -> {
                advance();
                semicolon();
                return new JsNode("Debugger", t);
            }
            case "with" -> {
                advance();
                JsNode n = new JsNode("With", t);
                expect("(");
                n.a = expression();
                expect(")");
                n.b = statement();
                return n;
            }
            case "import" -> {
                Token n = peek();
                if (n.is("(")) {
                    return expressionStatement();
                }
                throw err("import and export belong to modules: a bundle is one classic script");
            }
            case "export" -> throw err("import and export belong to modules: a bundle is one classic script");
            default -> {
                if (identifierToken() && peek().is(":")) {
                    JsNode n = new JsNode("Labeled", t);
                    n.name = t.value;
                    advance();
                    advance();
                    n.a = statement();
                    return n;
                }
                return expressionStatement();
            }
        }
    }

    private JsNode expressionStatement() {
        JsNode n = new JsNode("Expr", cur);
        n.a = expression();
        semicolon();
        return n;
    }

    private JsNode block() {
        JsNode n = new JsNode("Block", cur);
        expect("{");
        Scope s = push(false, false);
        while (!at("}")) {
            if (cur.kind == Kind.EOF) {
                throw err("a block without its closing }");
            }
            n.list.add(statement());
        }
        advance();
        pop(s);
        n.scope = s;
        return n;
    }

    private JsNode variables(String kind) {
        JsNode v = new JsNode("Var", cur);
        v.name = kind;
        advance();
        Scope where = kind.equals("var") ? scope.functionScope() : scope;
        do {
            JsNode d = new JsNode("Declarator", cur);
            d.a = bindingTarget();
            if (eat("=")) {
                d.b = assignment();
            }
            declarePattern(d.a, kind, where);
            if (d.a.is("Id") && d.a.binding != null && d.a.binding.node == d.a) {
                d.a.binding.init = d.b;
            }
            v.list.add(d);
        } while (eat(","));
        return v;
    }

    private JsNode forStatement() {
        Token t = cur;
        advance();
        boolean await = false;
        if (cur.isName("await") && inAsync) {
            advance();
            await = true;
        }
        expect("(");
        Scope s = push(false, false);
        JsNode init = null;
        boolean wasNoIn = noIn;
        noIn = true;
        if (at(";")) {
            // no init
        } else if (cur.isName("var") || cur.isName("const") || cur.isName("let") && (peek().kind == Kind.NAME || peek().is("[") || peek().is("{"))) {
            init = variables(cur.value);
        } else {
            init = expression();
        }
        noIn = wasNoIn;
        JsNode n;
        if (init != null && (cur.isName("of") || cur.isName("in"))) {
            n = new JsNode(cur.value.equals("of") ? "ForOf" : "ForIn", t);
            n.flag = await;
            advance();
            if (init.is("Var")) {
                if (init.list.size() != 1) {
                    throw err("a for-in or for-of declares one name");
                }
            } else {
                init = target(init, false);
            }
            n.a = init;
            n.b = n.is("ForOf") ? assignment() : expression();
            expect(")");
            n.c = statement();
        } else {
            n = new JsNode("For", t);
            n.a = init;
            expect(";");
            if (!at(";")) {
                n.b = expression();
            }
            expect(";");
            if (!at(")")) {
                n.c = expression();
            }
            expect(")");
            n.d = statement();
        }
        pop(s);
        n.scope = s;
        return n;
    }

    private JsNode tryStatement() {
        JsNode n = new JsNode("Try", cur);
        advance();
        n.a = block();
        if (cur.isName("catch")) {
            advance();
            Scope s = push(false, false);
            if (eat("(")) {
                n.b = bindingTarget();
                declarePattern(n.b, "let", s);
                expect(")");
            }
            n.c = block();
            pop(s);
        }
        if (cur.isName("finally")) {
            advance();
            n.d = block();
        }
        if (n.c == null && n.d == null) {
            throw err("a try without catch or finally");
        }
        return n;
    }

    private JsNode switchStatement() {
        JsNode n = new JsNode("Switch", cur);
        advance();
        expect("(");
        n.a = expression();
        expect(")");
        expect("{");
        Scope s = push(false, false);
        while (!eat("}")) {
            JsNode c = new JsNode("Case", cur);
            if (cur.isName("case")) {
                advance();
                c.a = expression();
            } else if (cur.isName("default")) {
                advance();
            } else {
                throw err("expected case or default but found " + describe(cur));
            }
            expect(":");
            while (!at("}") && !cur.isName("case") && !cur.isName("default")) {
                if (cur.kind == Kind.EOF) {
                    throw err("a switch without its closing }");
                }
                c.list.add(statement());
            }
            n.list.add(c);
        }
        pop(s);
        return n;
    }

    // ---- functions and classes ----

    /** {@code function} at the current token (after {@code async}). */
    private JsNode function(boolean declaration, boolean async, boolean statement) {
        JsNode f = new JsNode("Function", cur);
        expectName("function");
        boolean generator = eat("*");
        f.flag = declaration;
        f.value = (async ? "async " : "") + (generator ? "generator" : "");
        Scope outer = scope;
        Scope own = declaration ? null : push(false, false);
        if (identifierToken() || cur.kind == Kind.NAME && (cur.value.equals("yield") || cur.value.equals("await"))) {
            JsNode id = new JsNode("Id", cur);
            id.name = cur.value;
            advance();
            f.a = id;
            f.name = id.name;
            if (declaration) {
                declare(id, "function", outer);
                if (!outer.function) {
                    Scope fs = outer.functionScope();
                    fs.names.putIfAbsent(id.name, id.binding);     // Annex B: a function in a block is also seen in its function
                }
            } else {
                declare(id, "function", own);
            }
        } else if (declaration && statement) {
            throw err("a function declaration needs a name");
        }
        functionRest(f, async, generator, false);
        if (own != null) {
            pop(own);
        }
        return f;
    }

    /** Parameters and body, from {@code (}. */
    private void functionRest(JsNode f, boolean async, boolean generator, boolean method) {
        boolean wasAsync = inAsync;
        boolean wasGen = inGenerator;
        boolean wasNoIn = noIn;
        inAsync = async;
        inGenerator = generator;
        noIn = false;
        Scope s = push(true, false);
        f.scope = s;
        expect("(");
        while (!at(")")) {
            if (at("...")) {
                JsNode r = new JsNode("Rest", cur);
                advance();
                r.a = bindingTarget();
                f.list.add(r);
                if (!at(")")) {
                    throw err("a rest parameter must be the last");
                }
                break;
            }
            JsNode p = bindingElement();
            f.list.add(p);
            if (!at(")")) {
                expect(",");
            }
        }
        advance();
        for (JsNode p : f.list) {
            declarePattern(p, "param", s);
        }
        f.b = functionBody();
        pop(s);
        inAsync = wasAsync;
        inGenerator = wasGen;
        noIn = wasNoIn;
    }

    private JsNode functionBody() {
        JsNode body = new JsNode("Block", cur);
        expect("{");
        body.scope = scope;
        while (!at("}")) {
            if (cur.kind == Kind.EOF) {
                throw err("a function without its closing }");
            }
            body.list.add(statement());
        }
        advance();
        return body;
    }

    private JsNode classNode(boolean declaration) {
        JsNode c = new JsNode("Class", cur);
        c.flag = declaration;
        expectName("class");
        Scope outer = scope;
        Scope own = push(false, false);
        if (identifierToken()) {
            JsNode id = new JsNode("Id", cur);
            id.name = cur.value;
            advance();
            c.a = id;
            c.name = id.name;
            declare(id, "class", declaration ? outer : own);
        } else if (declaration) {
            throw err("a class declaration needs a name");
        }
        if (cur.isName("extends")) {
            advance();
            c.b = leftHandSide();
        }
        expect("{");
        while (!eat("}")) {
            if (cur.kind == Kind.EOF) {
                throw err("a class without its closing }");
            }
            if (eat(";")) {
                continue;
            }
            c.list.add(classMember());
        }
        pop(own);
        return c;
    }

    private boolean modifierFollows() {
        return !at("(") && !at("=") && !at(";") && !at("}") && !at(":") && !at(",") && cur.kind != Kind.EOF;
    }

    private JsNode classMember() {
        Token t = cur;
        boolean isStatic = false;
        if (cur.isName("static")) {
            advance();
            if (at("{")) {
                JsNode sb = new JsNode("StaticBlock", t);
                Scope s = push(true, false);
                boolean wasAsync = inAsync;
                inAsync = false;
                sb.a = functionBody();
                inAsync = wasAsync;
                pop(s);
                return sb;
            }
            if (modifierFollows()) {
                isStatic = true;
            } else {
                return memberRest(t, "static", null, false, "", false);
            }
        }
        boolean async = false;
        if (cur.isName("async")) {
            advance();
            if (modifierFollows() && !cur.newlineBefore) {
                async = true;
            } else {
                return memberRest(t, "async", null, false, "", isStatic);
            }
        }
        boolean generator = eat("*");
        String kind = "";
        if (!async && !generator && (cur.isName("get") || cur.isName("set"))) {
            String g = cur.value;
            advance();
            if (modifierFollows()) {
                kind = g;
            } else {
                return memberRest(t, g, null, false, "", isStatic);
            }
        }
        String name = null;
        JsNode key = null;
        boolean priv = false;
        if (at("[")) {
            advance();
            key = assignment();
            expect("]");
        } else if (cur.kind == Kind.PRIVATE) {
            name = cur.value;
            priv = true;
            advance();
        } else {
            name = propertyName();
        }
        String mods = (async ? "async " : "") + (generator ? "generator" : "");
        if (!kind.isEmpty() || async || generator || at("(")) {
            return method(t, name, key, priv, kind.isEmpty() ? "method" : kind, mods, isStatic);
        }
        return memberRest(t, name, key, priv, "", isStatic);
    }

    /** A field (or a method whose name was a modifier word). */
    private JsNode memberRest(Token t, String name, JsNode key, boolean priv, String mods, boolean isStatic) {
        if (at("(")) {
            return method(t, name, key, priv, "method", mods, isStatic);
        }
        JsNode f = new JsNode("Field", t);
        f.name = name;
        f.a = key;
        f.computed = key != null;
        f.flag = isStatic;
        f.optional = priv;
        if (eat("=")) {
            Scope s = push(true, false);
            boolean wasAsync = inAsync;
            boolean wasGen = inGenerator;
            inAsync = false;
            inGenerator = false;
            f.b = assignment();
            inAsync = wasAsync;
            inGenerator = wasGen;
            pop(s);
        }
        semicolon();
        return f;
    }

    private JsNode method(Token t, String name, JsNode key, boolean priv, String kind, String mods, boolean isStatic) {
        JsNode m = new JsNode("Method", t);
        m.name = name;
        m.a = key;
        m.computed = key != null;
        m.value = kind;
        m.flag = isStatic;
        m.optional = priv;
        JsNode f = new JsNode("Function", cur);
        f.value = mods;
        functionRest(f, mods.startsWith("async"), mods.endsWith("generator"), true);
        m.b = f;
        return m;
    }

    private String propertyName() {
        Token t = cur;
        switch (t.kind) {
            case NAME -> {
                advance();
                return t.value;
            }
            case STRING -> {
                advance();
                return t.value;
            }
            case NUMBER -> {
                advance();
                return t.value;
            }
            default -> throw err("expected a property name but found " + describe(t));
        }
    }

    // ---- binding patterns (declarations and parameters) ----

    private JsNode bindingElement() {
        JsNode target = bindingTarget();
        if (at("=")) {
            JsNode a = new JsNode("AssignPattern", cur);
            advance();
            a.a = target;
            a.b = assignment();
            return a;
        }
        return target;
    }

    private JsNode bindingTarget() {
        enter();
        try {
            return bindingTarget0();
        } finally {
            depth--;
        }
    }

    private JsNode bindingTarget0() {
        Token t = cur;
        if (at("[")) {
            advance();
            JsNode p = new JsNode("ArrayPattern", t);
            while (!eat("]")) {
                if (at(",")) {
                    advance();
                    p.list.add(null);
                    continue;
                }
                if (at("...")) {
                    JsNode r = new JsNode("Rest", cur);
                    advance();
                    r.a = bindingTarget();
                    p.list.add(r);
                    expect("]");
                    break;
                }
                p.list.add(bindingElement());
                if (!at("]")) {
                    expect(",");
                }
            }
            return p;
        }
        if (at("{")) {
            advance();
            JsNode p = new JsNode("ObjectPattern", t);
            while (!eat("}")) {
                if (at("...")) {
                    JsNode r = new JsNode("Rest", cur);
                    advance();
                    r.a = bindingTarget();
                    p.list.add(r);
                    expect("}");
                    break;
                }
                JsNode prop = new JsNode("Prop", cur);
                if (at("[")) {
                    advance();
                    prop.a = assignment();
                    prop.computed = true;
                    expect("]");
                } else {
                    Token k = cur;
                    prop.name = propertyName();
                    if (!at(":")) {                                     // shorthand: { name } or { name = default }
                        if (k.kind != Kind.NAME || RESERVED.contains(k.value)) {
                            throw new JsSyntaxError("a shorthand needs a name", k.line, k.column);
                        }
                        JsNode id = new JsNode("Id", k);
                        id.name = k.value;
                        prop.value = "shorthand";
                        prop.b = id;
                        if (at("=")) {
                            JsNode a = new JsNode("AssignPattern", cur);
                            advance();
                            a.a = id;
                            a.b = assignment();
                            prop.b = a;
                        }
                        p.list.add(prop);
                        if (!at("}")) {
                            expect(",");
                        }
                        continue;
                    }
                }
                expect(":");
                prop.b = bindingElement();
                p.list.add(prop);
                if (!at("}")) {
                    expect(",");
                }
            }
            return p;
        }
        if (identifierToken() || cur.isName("let") || cur.isName("yield") && !inGenerator || cur.isName("await") && !inAsync) {
            JsNode id = new JsNode("Id", t);
            id.name = t.value;
            advance();
            return id;
        }
        throw err("expected a name or a pattern but found " + describe(t));
    }

    // ---- expressions ----

    private JsNode expression() {
        JsNode first = assignment();
        if (!at(",")) {
            return first;
        }
        JsNode seq = new JsNode("Seq", first.line, first.column);
        seq.list.add(first);
        while (eat(",")) {
            seq.list.add(assignment());
        }
        return seq;
    }

    private JsNode assignment() {
        enter();
        try {
            return assignment0();
        } finally {
            depth--;
        }
    }

    private JsNode assignment0() {
        if (inGenerator && cur.isName("yield")) {
            JsNode y = new JsNode("Yield", cur);
            advance();
            if (!cur.newlineBefore && eat("*")) {
                y.flag = true;
                y.a = assignment();
            } else if (!cur.newlineBefore && !at(")") && !at("]") && !at("}") && !at(",") && !at(";") && !at(":")
                    && cur.kind != Kind.EOF && !cur.isName("in") && !cur.isName("of")) {
                y.a = assignment();
            }
            return y;
        }
        Token start = cur;
        JsNode left = conditional();
        if (at("=>")) {
            if (!left.is("Id") || cur.newlineBefore || start.kind != Kind.NAME || prev != start) {
                throw err("an arrow needs its parameters before it");
            }
            return arrow(List.of(left), false, start);
        }
        if (cur.kind == Kind.PUNCT && ASSIGN.contains(cur.value)) {
            String op = cur.value;
            JsNode n = new JsNode("Assign", cur);
            n.name = op;
            advance();
            n.a = op.equals("=") ? target(left, false) : simpleTarget(left);
            n.b = assignment();
            return n;
        }
        return left;
    }

    private JsNode simpleTarget(JsNode n) {
        if (n.is("Id") || n.is("Member") && !n.optional) {
            return n;
        }
        throw new JsSyntaxError("not something that can be assigned to", n.line, n.column);
    }

    /** An expression read as an assignment target ({@code binding} false) or as parameters ({@code binding} true). */
    private JsNode target(JsNode n, boolean binding) {
        switch (n.type) {
            case "Id" -> {
                if (binding) {
                    n.role = Role.BINDING;
                }
                return n;
            }
            case "Member" -> {
                if (binding || n.optional) {
                    throw new JsSyntaxError("a parameter must be a name or a pattern", n.line, n.column);
                }
                return n;
            }
            case "Object" -> {
                JsNode p = new JsNode("ObjectPattern", n.line, n.column);
                for (int i = 0; i < n.list.size(); i++) {
                    JsNode prop = n.list.get(i);
                    if (prop.is("Spread")) {
                        if (i != n.list.size() - 1) {
                            throw new JsSyntaxError("a rest element must be the last", prop.line, prop.column);
                        }
                        JsNode r = new JsNode("Rest", prop.line, prop.column);
                        r.a = target(prop.a, binding);
                        p.list.add(r);
                        continue;
                    }
                    if (!"init".equals(prop.value) && !"shorthand".equals(prop.value)) {
                        throw new JsSyntaxError("a method in a destructuring pattern", prop.line, prop.column);
                    }
                    prop.b = target(prop.b, binding);
                    p.list.add(prop);
                }
                return p;
            }
            case "Array" -> {
                JsNode p = new JsNode("ArrayPattern", n.line, n.column);
                for (int i = 0; i < n.list.size(); i++) {
                    JsNode e = n.list.get(i);
                    if (e != null && e.is("Spread")) {
                        if (i != n.list.size() - 1) {
                            throw new JsSyntaxError("a rest element must be the last", e.line, e.column);
                        }
                        JsNode r = new JsNode("Rest", e.line, e.column);
                        r.a = target(e.a, binding);
                        p.list.add(r);
                        continue;
                    }
                    p.list.add(e == null ? null : target(e, binding));
                }
                return p;
            }
            case "Assign" -> {
                if (!n.name.equals("=")) {
                    break;
                }
                JsNode a = new JsNode("AssignPattern", n.line, n.column);
                a.a = target(n.a, binding);
                a.b = n.b;
                return a;
            }
            case "CoverInit" -> {
                coverInits--;
                JsNode a = new JsNode("AssignPattern", n.line, n.column);
                a.a = target(n.a, binding);
                a.b = n.b;
                return a;
            }
            case "ObjectPattern", "ArrayPattern", "AssignPattern" -> {
                return n;
            }
            default -> {
                // falls through to the refusal
            }
        }
        throw new JsSyntaxError("not something that can be assigned to", n.line, n.column);
    }

    /** An arrow function whose parameters were read as expressions (the cover grammar); the current token is {@code =>}. */
    private JsNode arrow(List<JsNode> params, boolean async, Token start) {
        JsNode f = new JsNode("Arrow", start);
        f.value = async ? "async " : "";
        expect("=>");
        boolean wasAsync = inAsync;
        boolean wasGen = inGenerator;
        boolean wasNoIn = noIn;
        inAsync = async;
        inGenerator = false;
        Scope s = push(true, true);
        f.scope = s;
        for (int i = 0; i < params.size(); i++) {
            JsNode p = params.get(i);
            JsNode t;
            if (p.is("Spread")) {
                if (i != params.size() - 1) {
                    throw new JsSyntaxError("a rest parameter must be the last", p.line, p.column);
                }
                t = new JsNode("Rest", p.line, p.column);
                t.a = target(p.a, true);
            } else {
                t = target(p, true);
            }
            f.list.add(t);
            declarePattern(t, "param", s);
        }
        if (at("{")) {
            noIn = false;
            f.b = functionBody();
        } else {
            f.b = assignment();
            noIn = wasNoIn;
        }
        pop(s);
        inAsync = wasAsync;
        inGenerator = wasGen;
        noIn = wasNoIn;
        return f;
    }

    private JsNode conditional() {
        JsNode test = binary(0);
        if (!at("?")) {
            return test;
        }
        JsNode n = new JsNode("Cond", cur);
        advance();
        boolean wasNoIn = noIn;
        noIn = false;
        n.a = test;
        n.b = assignment();
        noIn = wasNoIn;
        expect(":");
        n.c = assignment();
        return n;
    }

    private static int precedence(Token t, boolean noIn) {
        if (t.kind == Kind.NAME) {
            if (t.value.equals("instanceof")) {
                return 8;
            }
            if (t.value.equals("in")) {
                return noIn ? -1 : 8;
            }
            return -1;
        }
        if (t.kind != Kind.PUNCT) {
            return -1;
        }
        return switch (t.value) {
            case "??" -> 1;
            case "||" -> 2;
            case "&&" -> 3;
            case "|" -> 4;
            case "^" -> 5;
            case "&" -> 6;
            case "==", "!=", "===", "!==" -> 7;
            case "<", ">", "<=", ">=" -> 8;
            case "<<", ">>", ">>>" -> 9;
            case "+", "-" -> 10;
            case "*", "/", "%" -> 11;
            case "**" -> 12;
            default -> -1;
        };
    }

    private JsNode binary(int min) {
        JsNode left;
        if (cur.kind == Kind.PRIVATE) {                           // #x in obj
            left = new JsNode("PrivateName", cur);
            left.name = cur.value;
            advance();
            if (!cur.isName("in")) {
                throw err("a private name stands only before in");
            }
        } else {
            left = unary();
        }
        while (true) {
            int p = precedence(cur, noIn);
            if (p <= min) {
                return left;
            }
            JsNode n = new JsNode("Binary", cur);
            n.name = cur.value;
            advance();
            n.a = left;
            enter();                                           // a right operand nests (** is right-associative: a**a**a... nests each)
            try {
                n.b = binary(p == 12 ? 11 : p);
            } finally {
                depth--;
            }
            left = n;
        }
    }

    private JsNode unary() {
        enter();
        try {
            Token t = cur;
            if (t.kind == Kind.PUNCT && (t.value.equals("!") || t.value.equals("~") || t.value.equals("+") || t.value.equals("-"))
                    || t.kind == Kind.NAME && (t.value.equals("typeof") || t.value.equals("void") || t.value.equals("delete"))) {
                advance();
                JsNode n = new JsNode("Unary", t);
                n.name = t.value;
                n.a = unary();
                return n;
            }
            if (t.isName("await") && inAsync) {
                advance();
                JsNode n = new JsNode("Await", t);
                n.a = unary();
                return n;
            }
            if (t.is("++") || t.is("--")) {
                advance();
                JsNode n = new JsNode("Update", t);
                n.name = t.value;
                n.flag = true;
                n.a = simpleTarget(unary());
                return n;
            }
            JsNode e = leftHandSide();
            if ((at("++") || at("--")) && !cur.newlineBefore) {
                JsNode n = new JsNode("Update", cur);
                n.name = cur.value;
                advance();
                n.a = simpleTarget(e);
                return n;
            }
            return e;
        } finally {
            depth--;
        }
    }

    /** Member accesses, calls, {@code new}, tagged templates. */
    private JsNode leftHandSide() {
        JsNode e;
        if (cur.isName("new")) {
            e = newExpression();
        } else {
            e = primary();
        }
        return callTail(e, true);
    }

    private JsNode newExpression() {
        enter();
        try {
            return newExpression0();
        } finally {
            depth--;
        }
    }

    private JsNode newExpression0() {
        Token t = cur;
        advance();
        if (at(".")) {
            advance();
            if (!cur.isName("target")) {
                throw err("only new.target follows new.");
            }
            advance();
            JsNode m = new JsNode("Meta", t);
            m.name = "new.target";
            return m;
        }
        JsNode callee = cur.isName("new") ? newExpression() : primary();
        callee = callTail(callee, false);
        JsNode n = new JsNode("New", t);
        n.a = callee;
        if (at("(")) {
            arguments(n.list);
        }
        return n;
    }

    private JsNode callTail(JsNode e, boolean calls) {
        while (true) {
            Token t = cur;
            if (at(".")) {
                advance();
                JsNode m = new JsNode("Member", t);
                m.a = e;
                if (cur.kind == Kind.PRIVATE) {
                    m.flag = true;
                    m.name = cur.value;
                    advance();
                } else {
                    m.name = identifierName();
                }
                e = m;
            } else if (at("?.")) {
                if (!calls) {
                    throw err("optional chaining after new");
                }
                advance();
                if (at("(")) {
                    JsNode c = new JsNode("Call", t);
                    c.a = e;
                    c.optional = true;
                    arguments(c.list);
                    e = c;
                } else if (at("[")) {
                    advance();
                    JsNode m = new JsNode("Member", t);
                    m.a = e;
                    m.computed = true;
                    m.optional = true;
                    m.b = inner();
                    expect("]");
                    e = m;
                } else {
                    JsNode m = new JsNode("Member", t);
                    m.a = e;
                    m.optional = true;
                    if (cur.kind == Kind.PRIVATE) {
                        m.flag = true;
                        m.name = cur.value;
                        advance();
                    } else {
                        m.name = identifierName();
                    }
                    e = m;
                }
            } else if (at("[")) {
                advance();
                JsNode m = new JsNode("Member", t);
                m.a = e;
                m.computed = true;
                m.b = inner();
                expect("]");
                e = m;
            } else if (calls && at("(")) {
                JsNode c = new JsNode("Call", t);
                c.a = e;
                arguments(c.list);
                e = c;
            } else if (cur.kind == Kind.TEMPLATE) {
                JsNode tt = new JsNode("TaggedTemplate", t);
                tt.a = e;
                tt.b = template(true);
                e = tt;
            } else {
                return e;
            }
        }
    }

    /** An expression inside brackets: {@code in} is an operator again. */
    private JsNode inner() {
        boolean wasNoIn = noIn;
        noIn = false;
        JsNode e = expression();
        noIn = wasNoIn;
        return e;
    }

    private void arguments(List<JsNode> out) {
        expect("(");
        boolean wasNoIn = noIn;
        noIn = false;
        while (!at(")")) {
            if (at("...")) {
                JsNode s = new JsNode("Spread", cur);
                advance();
                s.a = assignment();
                out.add(s);
            } else {
                out.add(assignment());
            }
            if (!at(")")) {
                expect(",");
            }
        }
        advance();
        noIn = wasNoIn;
    }

    private JsNode template(boolean tagged) {
        JsNode n = new JsNode("Template", cur);
        Token part = cur;
        boolean wasNoIn = noIn;
        noIn = false;
        while (true) {
            if (part.value == null && !tagged) {
                throw new JsSyntaxError("an escape that is not valid in a template", part.line, part.column);
            }
            n.parts.add(part.value);
            advance();
            if (part.tail) {
                break;
            }
            n.list.add(expression());
            if (!at("}")) {
                throw err("expected '}' to close the template substitution but found " + describe(cur));
            }
            part = lex.templateRest(cur);
            cur = part;
        }
        noIn = wasNoIn;
        if (n.list.isEmpty()) {
            n.value = n.parts.get(0);
        }
        return n;
    }

    private JsNode primary() {
        Token t = cur;
        switch (t.kind) {
            case STRING -> {
                advance();
                JsNode n = new JsNode("String", t);
                n.value = t.value;
                return n;
            }
            case NUMBER -> {
                advance();
                JsNode n = new JsNode("Number", t);
                n.name = t.value;
                return n;
            }
            case TEMPLATE -> {
                return template(false);
            }
            case PRIVATE -> throw err("a private name outside a member access");
            case EOF -> throw err("the script ends inside an expression");
            case PUNCT -> {
                return punctPrimary(t);
            }
            default -> {
                return namePrimary(t);
            }
        }
    }

    private JsNode punctPrimary(Token t) {
        switch (t.value) {
            case "(" -> {
                return parenthesised(t, false);
            }
            case "[" -> {
                return arrayLiteral();
            }
            case "{" -> {
                return objectLiteral();
            }
            case "/", "/=" -> {
                Token r = lex.regex(t);
                cur = r;
                advance();
                JsNode n = new JsNode("Regex", r);
                n.name = r.value;
                return n;
            }
            default -> throw err("unexpected " + describe(t));
        }
    }

    private JsNode namePrimary(Token t) {
        switch (t.value) {
            case "this" -> {
                advance();
                JsNode n = new JsNode("This", t);
                n.scope = scope;
                return n;
            }
            case "super" -> {
                advance();
                if (!at("(") && !at(".") && !at("[")) {
                    throw err("super must be called or followed by a member");
                }
                return new JsNode("Super", t);
            }
            case "null", "true", "false" -> {
                advance();
                JsNode n = new JsNode("Literal", t);
                n.name = t.value;
                return n;
            }
            case "function" -> {
                return function(false, false, false);
            }
            case "class" -> {
                return classNode(false);
            }
            case "import" -> {
                advance();
                if (at(".")) {
                    throw err("import.meta belongs to modules: a bundle is one classic script");
                }
                if (!at("(")) {
                    throw err("import and export belong to modules: a bundle is one classic script");
                }
                JsNode n = new JsNode("ImportCall", t);
                List<JsNode> args = new ArrayList<>();
                arguments(args);
                if (args.isEmpty()) {
                    throw new JsSyntaxError("import() needs an argument", t.line, t.column);
                }
                n.a = args.get(0);
                n.list.addAll(args.subList(1, args.size()));
                return n;
            }
            case "async" -> {
                Token n = peek();
                if (!n.newlineBefore) {
                    if (n.isName("function")) {
                        advance();
                        return function(false, true, false);
                    }
                    if (n.kind == Kind.NAME && !RESERVED.contains(n.value)) {
                        advance();
                        Token p = cur;
                        JsNode id = ref(p);
                        advance();
                        if (!at("=>") || cur.newlineBefore) {
                            throw err("expected => after async and a parameter");
                        }
                        return arrow(List.of(id), true, t);
                    }
                    if (n.is("(")) {
                        advance();
                        JsNode callee = ref(t);
                        return parenthesisedAsync(t, callee);
                    }
                }
                advance();
                return ref(t);
            }
            default -> {
                if (RESERVED.contains(t.value)) {
                    throw err("unexpected " + describe(t));
                }
                if (inAsync && t.value.equals("await") || inGenerator && t.value.equals("yield")) {
                    throw err("unexpected " + describe(t));
                }
                advance();
                return ref(t);
            }
        }
    }

    /** {@code async(...)}: a call, or the parameters of an async arrow. */
    private JsNode parenthesisedAsync(Token t, JsNode callee) {
        JsNode c = new JsNode("Call", cur);
        c.a = callee;
        arguments(c.list);
        if (at("=>") && !cur.newlineBefore) {
            callee.role = Role.BINDING;                            // the word async, not a reference
            return arrow(c.list, true, t);
        }
        return c;
    }

    /** {@code (...)}: a parenthesised expression or an arrow's parameters. */
    private JsNode parenthesised(Token t, boolean async) {
        advance();
        boolean wasNoIn = noIn;
        noIn = false;
        List<JsNode> items = new ArrayList<>();
        boolean trailingComma = false;
        boolean rest = false;
        while (!at(")")) {
            if (at("...")) {
                JsNode s = new JsNode("Spread", cur);
                advance();
                s.a = bindingTarget();
                items.add(s);
                rest = true;
                if (!at(")")) {
                    throw err("a rest parameter must be the last");
                }
                break;
            }
            items.add(assignment());
            if (at(",")) {
                advance();
                if (at(")")) {
                    trailingComma = true;
                }
            } else if (!at(")")) {
                throw err("expected ',' or ')' but found " + describe(cur));
            }
        }
        advance();
        noIn = wasNoIn;
        if (at("=>") && !cur.newlineBefore) {
            return arrow(items, async, t);
        }
        if (items.isEmpty() || rest || trailingComma) {
            throw err("expected => after the parameters");
        }
        if (items.size() == 1) {
            return items.get(0);
        }
        JsNode seq = new JsNode("Seq", t);
        seq.list.addAll(items);
        return seq;
    }

    private JsNode arrayLiteral() {
        JsNode n = new JsNode("Array", cur);
        advance();
        boolean wasNoIn = noIn;
        noIn = false;
        while (!eat("]")) {
            if (at(",")) {
                advance();
                n.list.add(null);
                continue;
            }
            if (at("...")) {
                JsNode s = new JsNode("Spread", cur);
                advance();
                s.a = assignment();
                n.list.add(s);
            } else {
                n.list.add(assignment());
            }
            if (!at("]")) {
                expect(",");
            }
        }
        noIn = wasNoIn;
        return n;
    }

    private JsNode objectLiteral() {
        JsNode n = new JsNode("Object", cur);
        advance();
        boolean wasNoIn = noIn;
        noIn = false;
        while (!eat("}")) {
            n.list.add(objectMember());
            if (!at("}")) {
                expect(",");
            }
        }
        noIn = wasNoIn;
        return n;
    }

    private JsNode objectMember() {
        Token t = cur;
        if (at("...")) {
            JsNode s = new JsNode("Spread", t);
            advance();
            s.a = assignment();
            return s;
        }
        boolean async = false;
        boolean generator = false;
        String kind = "";
        if (cur.isName("async")) {
            advance();
            if (modifierFollows() && !cur.newlineBefore) {
                async = true;
            } else {
                return propertyRest(t, "async", null);
            }
        }
        if (eat("*")) {
            generator = true;
        }
        if (!async && !generator && (cur.isName("get") || cur.isName("set"))) {
            String g = cur.value;
            advance();
            if (modifierFollows()) {
                kind = g;
            } else {
                return propertyRest(t, g, null);
            }
        }
        String name = null;
        JsNode key = null;
        Token keyToken = cur;
        if (at("[")) {
            advance();
            key = assignment();
            expect("]");
        } else {
            name = propertyName();
        }
        if (async || generator || !kind.isEmpty()) {
            JsNode p = new JsNode("Prop", t);
            p.name = name;
            p.a = key;
            p.computed = key != null;
            p.value = kind.isEmpty() ? "method" : kind;
            JsNode f = new JsNode("Function", cur);
            f.value = (async ? "async " : "") + (generator ? "generator" : "");
            functionRest(f, async, generator, true);
            p.b = f;
            return p;
        }
        if (key == null && keyToken.kind == Kind.NAME && !at(":") && !at("(")) {
            return propertyRest(t, name, keyToken);
        }
        return propertyRest(t, name, key);
    }

    /** The rest of a property after its key: {@code : value}, a method, a shorthand or a shorthand with {@code =}. */
    private JsNode propertyRest(Token t, String name, Object keyOrToken) {
        JsNode key = keyOrToken instanceof JsNode k ? k : null;
        Token keyToken = keyOrToken instanceof Token k ? k : null;
        JsNode p = new JsNode("Prop", t);
        p.name = name;
        p.a = key;
        p.computed = key != null;
        if (eat(":")) {
            p.value = "init";
            p.b = assignment();
            return p;
        }
        if (at("(")) {
            p.value = "method";
            JsNode f = new JsNode("Function", cur);
            f.value = "";
            functionRest(f, false, false, true);
            p.b = f;
            return p;
        }
        Token k = keyToken != null ? keyToken : prev;
        if (key != null || k.kind != Kind.NAME || RESERVED.contains(name) || !name.equals(k.value)) {
            throw err("expected ':' after the property name " + name);
        }
        p.value = "shorthand";
        JsNode id = ref(k);
        if (at("=")) {                                             // { a = 1 }: valid only as a destructuring target
            JsNode c = new JsNode("CoverInit", cur);
            advance();
            c.a = id;
            c.b = assignment();
            coverInits++;
            p.b = c;
            return p;
        }
        p.b = id;
        return p;
    }
}
