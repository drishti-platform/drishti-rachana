/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.el;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.rachana.JsonCodec;
import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.RachanaOptions;
import com.ash.drishtiplatform.rachana.api.Node;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** RCH-011 slice S3 (SPEC 4.12 B7): the four settings, the per-call and the shared budget. */
class ElBudgetSettingsTest {

    private static final Node DOC = new JsonCodec().read("{\"a\":2,\"xs\":[1,2,3]}");

    private static Rachana lowered(long steps, long cells, long text, int depth) {
        return Rachana.with(RachanaOptions.DEFAULTS.withBudget(new ElBudget.Bounds(steps, cells, text, depth)));
    }

    @Test
    void aHostMayOnlyLowerAndEachSettingIsNamedInTheRefusal() {
        assertThatThrownBy(() -> new ElBudget.Bounds(1_000_001, 1, 1, 1)).hasMessageContaining("rachana.max-steps");
        assertThatThrownBy(() -> new ElBudget.Bounds(1, 1_000_001, 1, 1)).hasMessageContaining("rachana.max-cells");
        assertThatThrownBy(() -> new ElBudget.Bounds(1, 1, 0, 1)).hasMessageContaining("rachana.max-text");
        assertThatThrownBy(() -> new ElBudget.Bounds(1, 1, 1, 65)).hasMessageContaining("rachana.max-call-depth");
        assertThat(ElBudget.Bounds.of(Map.of("rachana.max-steps", "500", "rachana.max-call-depth", 8)))
                .isEqualTo(new ElBudget.Bounds(500, 1_000_000, 1_000_000, 8));
        assertThat(ElBudget.Bounds.of(Map.of())).isEqualTo(ElBudget.Bounds.DEFAULTS);
        assertThatThrownBy(() -> ElBudget.Bounds.of(Map.of("rachana.max-steps", "many"))).hasMessageContaining("whole number");
    }

    @Test
    void aLoweredBoundIsTheNumberInTheMessageForEachCount() {
        Rachana r = lowered(5, 2, 4, 1);
        ElCompiler c = r.compiler();
        EvalContext ctx = c.budgeted(EvalContext.of(DOC, Fx.F));
        assertThatThrownBy(() -> c.compile("1 + 2 + 3 + 4").eval(ctx)).hasMessageContaining("RCH-2103").hasMessageContaining("used more than 5 steps");
        assertThatThrownBy(() -> c.compile("[1, 2, 3]").eval(ctx)).hasMessageContaining("made more than 2 cells");
        assertThatThrownBy(() -> c.compile("upper('abcde')").eval(ctx)).hasMessageContaining("made more than 4 characters of text");
        ElCompiler d = lowered(1000, 100, 100, 1).compiler();
        EvalContext deep = d.budgeted(EvalContext.of(DOC, Fx.F));
        assertThatThrownBy(() -> d.compile("map($.xs, lambda x: sum(map($.xs, lambda y: y)))").eval(deep)).hasMessageContaining("went more than 1 levels of calls deep");
    }

    @Test
    void eachEvaluationOverOneContextOpensItsOwnBudgetFromTheOptions() {
        ElCompiler c = lowered(5, 100, 100, 8).compiler();
        EvalContext ctx = c.budgeted(EvalContext.of(DOC, Fx.F));
        for (int i = 0; i < 20; i++) {                                              // 20 cells of a bind, each inside its own 5 steps
            assertThat(Values.text(c.compile("1 + 2").eval(ctx))).isEqualTo("3");
        }
    }

    @Test
    void aBudgetGivenToManyEvaluationsAddsUpAndFailsTheOneThatPassesTheBound() {
        Rachana r = lowered(9, 100, 100, 8);
        ElCompiler c = r.compiler();
        ElBudget fuel = r.options().newBudget();
        EvalContext ctx = c.budgeted(EvalContext.of(DOC, Fx.F).withBudget(fuel));
        for (int i = 0; i < 3; i++) {
            c.compile("1 + 2").eval(ctx);                                             // 3 steps each
        }
        assertThat(fuel.used().steps()).isEqualTo(9);
        assertThatThrownBy(() -> c.compile("1").eval(ctx)).hasMessageContaining("RCH-2103").hasMessageContaining("used more than 9 steps");
    }

    @Test
    void aCallersBudgetNeverRaisesABoundAboveTheOptions() {
        Rachana r = lowered(4, 100, 100, 8);
        ElCompiler c = r.compiler();
        ElBudget generous = new ElBudget();                                           // the defaults
        EvalContext ctx = c.budgeted(EvalContext.of(DOC, Fx.F).withBudget(generous));
        assertThat(generous.bounds().steps()).isEqualTo(4);
        assertThatThrownBy(() -> c.compile("1 + 2 + 3").eval(ctx)).hasMessageContaining("used more than 4 steps");
    }

    @Test
    void withoutAHostBudgetOptionsDefaultsAreUnchanged() {
        ElCompiler c = Rachana.core().compiler();
        assertThat(c.budgetBounds()).isEqualTo(ElBudget.Bounds.DEFAULTS);
        ElBudget b = new ElBudget();
        c.compile("[1, 2, 3]").eval(EvalContext.of(DOC, Fx.F).withBudget(b));
        assertThat(b.used()).isEqualTo(new ElBudget.Used(4, 3, 0, 0));
    }
}
