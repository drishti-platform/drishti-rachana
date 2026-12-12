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
        }
        int own = node.ownSteps();
        if (own == 1) {
            b.step();
        } else if (own > 0) {
            b.steps(own);
        }
        return node.run(c);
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
