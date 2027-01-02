/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.el;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Text with embedded {@code ${expr}} parts, such as {@code "Leg 2 · ${$.legs[1].label}"}. Immutable. */
public final class Template {

    private final List<Object> parts;

    private Template(List<Object> parts) {
        this.parts = List.copyOf(parts);
    }

    static Template parse(String src, ElCompiler compiler) {
        List<Object> parts = new ArrayList<>();
        int i = 0;
        while (i < src.length()) {
            int start = src.indexOf("${", i);
            if (start < 0) {
                parts.add(src.substring(i));
                break;
            }
            if (start > i) {
                parts.add(src.substring(i, start));
            }
            int end = matchingBrace(src, start + 2);
            if (end < 0) {
                throw new ElException("unclosed '${'", start);
            }
            parts.add(compiler.bare(src.substring(start + 2, end)));
            i = end + 1;
        }
        return new Template(parts);
    }

    private static int matchingBrace(String s, int from) {
        int depth = 0;
        for (int i = from; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                if (depth == 0) {
                    return i;
                }
                depth--;
            }
        }
        return -1;
    }

    /** The text with every {@code ${...}} part evaluated over the context. */
    public String render(EvalContext c) {
        if (parts.size() == 1 && parts.get(0) instanceof String s) {
            return s;
        }
        c = ElBudget.open(c);                                       // one budget for the whole template (SPEC 4.12)
        StringBuilder sb = new StringBuilder();
        for (Object p : parts) {
            sb.append(p instanceof Expr e ? Values.text(e.eval(c)) : p);
        }
        String out = sb.toString();
        Charged.made(c, out);                                       // a template is charged for its whole result (SPEC 4.12 B3)
        return out;
    }

    /** What {@link #renderLenient} produced: the text and how many expressions failed (each shown as the placeholder). */
    public record Lenient(String text, int errors) {}

    /**
     * Like {@link #render} but an expression that fails to evaluate is written as {@code placeholder} and counted instead of
     * throwing, so one bad part never costs the rest of the text.
     */
    public Lenient renderLenient(EvalContext c, String placeholder) {
        c = ElBudget.open(c);
        StringBuilder sb = new StringBuilder();
        int errors = 0;
        for (Object p : parts) {
            if (p instanceof Expr e) {
                try {
                    sb.append(Values.text(e.eval(c)));
                } catch (RuntimeException ex) {
                    if (ElBudget.is(ex)) {
                        throw ex;                                   // the budget is never a placeholder (SPEC 4.12 B5)
                    }
                    sb.append(placeholder);
                    errors++;
                }
            } else {
                sb.append(p);
            }
        }
        String out = sb.toString();
        Charged.made(c, out);
        return new Lenient(out, errors);
    }

    /** The expressions of the {@code ${...}} parts, in order (none for text without any). */
    public List<Expr> expressions() {
        return parts.stream().filter(Expr.class::isInstance).map(Expr.class::cast).toList();
    }

    /** Gives the sink every data path the expressions read. */
    public void paths(Consumer<String> sink) {
        parts.stream().filter(Expr.class::isInstance).map(Expr.class::cast).forEach(e -> e.paths(sink));
    }
}
