/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.el;

/**
 * A node of a compiled expression that is charged to the evaluation's budget (SPEC 4.12 "Budgets"). Every node's {@link Expr#eval} is
 * the one line {@code Charged.eval(this, c)}: the charge is written once, here, and a node that forgets its {@link #run} or its
 * {@code eval} does not compile. Package-private: the public {@link Expr} stays as it was released.
 */
interface Charged {

    /** What the node does once it has been entered and charged: reads, computes, evaluates its children with their {@code eval}. */
    Object run(EvalContext c);

    /** The steps the node costs on its own when it is entered (SPEC 4.12 rule 1): 1, except the nodes the text does not write. */
    default int ownSteps() {
        return 1;
    }

    /**
     * True when the node's result is charged to the cells and text counts as it returns (SPEC 4.12 B2, B3): a node that makes a value. A
     * reading node, {@code ?:}, {@code &&}, {@code ||}, {@code ??}, {@code let}, a unary operator, a declared-function call and a lambda call
     * are not (their nodes were charged); a projecting name charges itself.
     */
    static boolean makes(Charged node) {
        return node instanceof Expr.ListLit || node instanceof Expr.RecordLit || node instanceof Expr.Filter || node instanceof Expr.Slice
                || node instanceof Expr.Binary || node instanceof Expr.Op || node instanceof Expr.Power || node instanceof Expr.In
                || node instanceof Expr.Call || node instanceof Expr.Form;
    }

    /**
     * Evaluates {@code node}. The first expression evaluated over a context that has no budget opens one for that evaluation (a fresh one
     * with the default bounds), and every context derived inside it counts into it. The step is charged before anything of the node is
     * evaluated.
     */
    static Object eval(Charged node, EvalContext c) {
        if (c == null) {
            return node.run(null);
        }
        ElBudget b = c.budget();
        if (b == null) {
            b = new ElBudget();
            c = c.withBudget(b);
        } else if (b.isPerEvaluation()) {
            b = new ElBudget(b.bounds());                           // the options' bounds, a fresh budget for this evaluation (SPEC 4.12 B7)
            c = c.withBudget(b);
        }
        int own = node.ownSteps();
        if (own == 1) {
            b.step();
        } else if (own > 0) {
            b.steps(own);
        }
        Object v = node.run(c);
        if (makes(node)) {
            b.made(v);
        }
        return v;
    }

    /** Charges {@code v} (a node made it) to the budget of {@code c} as cells and text. */
    static void made(EvalContext c, Object v) {
        if (c != null && c.budget() != null) {
            c.budget().made(v);
        }
    }

    /** One step for a node a container evaluates by itself (a spread inside a list or a record), or for an element an iterating node walks. */
    static void tick(EvalContext c) {
        if (c != null && c.budget() != null) {
            c.budget().step();
        }
    }

    /** {@code n} steps at once, for the elements a node walks. */
    static void tick(EvalContext c, long n) {
        if (c != null && c.budget() != null && n > 0) {
            c.budget().steps(n);
        }
    }
}
