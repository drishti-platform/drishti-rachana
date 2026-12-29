/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.code;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One node of a parsed script. A small uniform tree: {@code type} says what it is, {@code name} holds a name, an operator or a
 * declaration kind, {@code value} a decoded string, {@code a}..{@code d} and {@code list} the children (see {@link JsParser} for which
 * type uses which). Mutable only while the parser builds it.
 */
final class JsNode {

    /** How an identifier is used. */
    enum Role { REF, BINDING }

    final String type;
    final int line;
    final int column;
    String name;
    String value;
    boolean computed;
    boolean optional;
    boolean flag;
    JsNode a;
    JsNode b;
    JsNode c;
    JsNode d;
    final List<JsNode> list = new ArrayList<>();
    /** A template's cooked parts (null for an invalid escape), one more than its substitutions. */
    final List<String> parts = new ArrayList<>();
    JsNode parent;
    Role role = Role.REF;
    Scope scope;
    Binding binding;

    JsNode(String type, int line, int column) {
        this.type = type;
        this.line = line;
        this.column = column;
    }

    JsNode(String type, JsLexer.Token at) {
        this(type, at.line, at.column);
    }

    boolean is(String t) {
        return type.equals(t);
    }

    /** The children in source order (holes of an array are skipped). */
    List<JsNode> children() {
        List<JsNode> out = new ArrayList<>(4 + list.size());
        if (a != null) {
            out.add(a);
        }
        if (b != null) {
            out.add(b);
        }
        if (c != null) {
            out.add(c);
        }
        if (d != null) {
            out.add(d);
        }
        for (JsNode n : list) {
            if (n != null) {
                out.add(n);
            }
        }
        return out;
    }

    /** A string literal or a template without substitutions: its value; otherwise null. */
    String literalText() {
        if (is("String")) {
            return value;
        }
        if (is("Template") && list.isEmpty() && a == null) {
            return value;
        }
        return null;
    }

    /** A lexical scope: a function's (with {@code var}, parameters and {@code arguments}) or a block's. */
    static final class Scope {
        final Scope parent;
        final boolean function;
        final boolean arrow;
        final Map<String, Binding> names = new LinkedHashMap<>();

        Scope(Scope parent, boolean function, boolean arrow) {
            this.parent = parent;
            this.function = function;
            this.arrow = arrow;
        }

        Scope functionScope() {
            Scope s = this;
            while (!s.function && s.parent != null) {
                s = s.parent;
            }
            return s;
        }

        /** The binding a name resolves to from here, or null for a name the script does not declare (a global). */
        Binding resolve(String name) {
            for (Scope s = this; s != null; s = s.parent) {
                Binding b = s.names.get(name);
                if (b != null) {
                    return b;
                }
                if (s.function && !s.arrow && s.parent != null && name.equals("arguments")) {
                    return Binding.ARGUMENTS;
                }
            }
            return null;
        }
    }

    /** A name the script declares. {@code init} is the expression it was declared with, when it is a plain name. */
    static final class Binding {
        static final Binding ARGUMENTS = new Binding("arguments", "arguments", null);

        final String name;
        final String kind;
        final JsNode node;
        JsNode init;
        /** Taken from {@code drishti} by a destructuring pattern: the SDK member it holds ({@code h}, {@code render}, ...). */
        String sdkMember;

        Binding(String name, String kind, JsNode node) {
            this.name = name;
            this.kind = kind;
            this.node = node;
        }
    }
}
