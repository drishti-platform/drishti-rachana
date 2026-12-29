/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.el;

import java.util.ArrayList;
import java.util.List;

/**
 * The names an expression or a template reads, by its tokens (the language's own lexer), for the checks of language level 1.12 that follow
 * values without evaluating them: {@code event.<field>} in a code panel's {@code on:} (SPEC 2.20.3) and output taint (2.20.4). A name is a
 * dotted chain that starts the reading of a value ({@code state.picked}, {@code app.state.desk}, {@code args.tenor}, {@code label}, a
 * {@code let}, {@code @<panel>} as {@code "@<panel>"}), never a field after {@code $} or a dot. Text that does not lex reads nothing. Static, stateless.
 */
public final class TaintText {

    private TaintText() {
    }

    /** The dotted names {@code src} reads, in order; {@code template}: the expressions of its {@code ${...}} parts only. */
    public static List<String> names(String src, boolean template) {
        List<String> out = new ArrayList<>();
        for (String e : template ? parts(src) : List.of(src)) {
            scan(e, out, null);
        }
        return out;
    }

    /** The paths read from {@code event}: {@code tenor} for {@code event.tenor}, empty for {@code event} alone. */
    public static List<String> eventPaths(String src, boolean template) {
        List<String> out = new ArrayList<>();
        for (String n : names(src, template)) {
            if ("event".equals(n)) {
                out.add("");
            } else if (n.startsWith("event.")) {
                out.add(n.substring("event.".length()));
            }
        }
        return out;
    }

    /** The dotted names read inside the arguments of each {@code link(...)} call of {@code src}. */
    public static List<String> linkNames(String src, boolean template) {
        List<String> out = new ArrayList<>();
        for (String e : template ? parts(src) : List.of(src)) {
            scan(e, new ArrayList<>(), out);
        }
        return out;
    }

    private static void scan(String src, List<String> names, List<String> inLink) {
        List<Token> ts;
        try {
            ts = Lexer.tokens(src);
        } catch (RuntimeException e) {
            return;
        }
        int linkDepth = -1;
        int depth = 0;
        for (int i = 0; i < ts.size(); i++) {
            Token t = ts.get(i);
            if (t.type() == Token.Type.LPAREN) {
                depth++;
            } else if (t.type() == Token.Type.RPAREN) {
                depth--;
                if (linkDepth >= 0 && depth < linkDepth) {
                    linkDepth = -1;
                }
            }
            if (t.type() == Token.Type.EVENT) {                         // @<panel> (one token): what that panel emitted, named "@<panel>" (taint of a code panel's events)
                names.add("@" + t.text());
                if (inLink != null && linkDepth >= 0) {
                    inLink.add("@" + t.text());
                }
                continue;
            }
            if (t.type() != Token.Type.IDENT) {
                continue;
            }
            Token prev = i == 0 ? null : ts.get(i - 1);
            if (prev != null && (prev.type() == Token.Type.DOT || prev.type() == Token.Type.DOLLAR)) {
                continue;
            }
            if ("link".equals(t.text()) && i + 1 < ts.size() && ts.get(i + 1).type() == Token.Type.LPAREN && linkDepth < 0) {
                linkDepth = depth + 1;
                continue;
            }
            StringBuilder chain = new StringBuilder(t.text());
            int j = i + 1;
            while (j + 1 < ts.size() && ts.get(j).type() == Token.Type.DOT && ts.get(j + 1).type() == Token.Type.IDENT) {
                chain.append('.').append(ts.get(j + 1).text());
                j += 2;
            }
            if (j < ts.size() && ts.get(j).type() == Token.Type.LPAREN && j == i + 1) {
                continue;                                              // a function's name
            }
            names.add(chain.toString());
            if (inLink != null && linkDepth >= 0) {
                inLink.add(chain.toString());
            }
            i = j - 1;
        }
    }

    /** The sources of the {@code ${...}} parts of a template. */
    static List<String> parts(String src) {
        List<String> out = new ArrayList<>();
        int i = 0;
        while (i < src.length()) {
            int start = src.indexOf("${", i);
            if (start < 0) {
                break;
            }
            int d = 0;
            int end = -1;
            for (int k = start + 2; k < src.length(); k++) {
                char c = src.charAt(k);
                if (c == '{') {
                    d++;
                } else if (c == '}') {
                    if (d == 0) {
                        end = k;
                        break;
                    }
                    d--;
                }
            }
            if (end < 0) {
                break;
            }
            out.add(src.substring(start + 2, end));
            i = end + 1;
        }
        return out;
    }
}
