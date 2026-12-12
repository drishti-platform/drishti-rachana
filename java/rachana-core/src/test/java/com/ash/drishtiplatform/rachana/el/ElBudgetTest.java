/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.el;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.rachana.JsonCodec;
import com.ash.drishtiplatform.rachana.RachanaCode;
import com.ash.drishtiplatform.rachana.RachanaException;
import com.ash.drishtiplatform.rachana.api.Node;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * RCH-011 slice S1 (SPEC 4.12 "Budgets"): the steps of the twelve hand-counted seeds, the one place that charges, and the budget problem
 * that nothing catches. The conformance file {@code el/budgets} carries the same seeds for every runtime.
 */
class ElBudgetTest {

    private static final Node DOC = new JsonCodec().read(
            "{\"a\":2,\"neg\":-4,\"name\":\"abc\",\"xs\":[1,2,3],\"rows\":[{\"x\":1},{\"x\":2},{\"x\":3}]}");
    private static final ElCompiler EL = new ElCompiler();

    private static long steps(String source) {
        ElBudget b = new ElBudget();
        EL.compile(source).eval(EvalContext.of(DOC, Fx.F).withBudget(b));
        return b.used().steps();
    }

    private static EvalContext within(long maxSteps) {
        return EvalContext.of(DOC, Fx.F).withBudget(new ElBudget(maxSteps, ElBudget.MAX_CELLS, ElBudget.MAX_TEXT, ElBudget.MAX_DEPTH));
    }

    @Test
    void theSeedsCountOneStepPerNodeEntered() {
        assertThat(steps("1 + 2")).isEqualTo(3);
        assertThat(steps("$.rows[1].x")).isEqualTo(5);
        assertThat(steps("false && ($.a > 1)")).isEqualTo(2);                    // the right side is not evaluated; parentheses are free
        assertThat(steps("$.a > 1 ? 'big' : upper('small')")).isEqualTo(6);       // the branch not taken costs nothing
        assertThat(steps("upper($.name)")).isEqualTo(3);
        assertThat(steps("[1, 2, $.a]")).isEqualTo(5);
        assertThat(steps("sum($.xs)")).isEqualTo(6);                              // 1 + $.xs + 1 per element of the list argument
        assertThat(steps("$.rows[?@.x > 1]")).isEqualTo(18);
        assertThat(steps("map($.xs, @ * 2)")).isEqualTo(15);                      // an iterating form: no eager element charge on top
        assertThat(steps("iferror(sqrt($.neg), 0)")).isEqualTo(5);                // the steps of the failed argument stay
    }

    @Test
    void theDecidedShapes() {
        assertThat(steps("-4")).isEqualTo(2);                                     // the unary minus and the literal: no negative literal
        assertThat(steps("a")).isEqualTo(2);                                      // a bare field is $.a: the document and the field
        assertThat(steps("{k: 1, j: $.a}")).isEqualTo(4);                         // the key of an entry is not a node
        assertThat(steps("[...$.xs, 4]")).isEqualTo(1 + 1 + 2 + 1);               // the spread node is counted though the list reads it itself
        assertThat(steps("if($.a > 1, 1, 2)")).isEqualTo(steps("$.a > 1 ? 1 : 2"));
        assertThat(steps("ifs($.a > 5, 1, $.a > 1, 2, 3)")).isEqualTo(1 + 4 + 1 + 4 + 1);   // the nested conditionals it is
        assertThat(steps("$.xs[*]")).isEqualTo(1 + 2 + 0);
        assertThat(steps("$.rows[*].x")).isEqualTo(1 + 1 + 2 + 3);                // a name that projects: 1 + 1 per element
    }

    @Test
    void aCountMayReachItsBoundAndFailsWhenItWouldPassIt() {
        assertThat(EL.compile("sum($.xs)").eval(within(6))).isNotNull();
        assertThatThrownBy(() -> EL.compile("sum($.xs)").eval(within(5)))
                .isInstanceOf(ElException.class).hasMessageContaining("RCH-2103").hasMessageContaining("expression used more than 5 steps")
                .satisfies(e -> assertThat(((RachanaException) e).code()).isEqualTo(RachanaCode.EL_BUDGET));
    }

    @Test
    void theBudgetIsNeverCaught() {
        for (String source : List.of("iferror(sum($.xs), 0)", "is_error(sum($.xs))", "sum($.xs) ?? 0", "coalesce(sum($.xs), 0)")) {
            assertThatThrownBy(() -> EL.compile(source).eval(within(5))).as(source).hasMessageContaining("RCH-2103");
        }
        Template t = EL.template("a ${sum($.xs)} b");
        assertThatThrownBy(() -> t.render(within(5))).hasMessageContaining("RCH-2103");
        assertThatThrownBy(() -> t.renderLenient(within(5), "?")).as("a template's placeholder is not for the budget").hasMessageContaining("RCH-2103");
        assertThat(t.renderLenient(within(6), "?").text()).isEqualTo("a 6 b");
    }

    @Test
    void everyTopLevelEvaluationOpensItsOwnBudgetAndOneBudgetSumsEvaluations() {
        EvalContext open = EvalContext.of(DOC, Fx.F);
        Expr e = EL.compile("sum($.xs)");
        for (int i = 0; i < 300_000; i++) {                                         // 1.8M steps over one context: each evaluation is its own
            e.eval(open);
        }
        ElBudget shared = new ElBudget(11, ElBudget.MAX_CELLS, ElBudget.MAX_TEXT, ElBudget.MAX_DEPTH);
        EvalContext one = open.withBudget(shared);
        e.eval(one);
        assertThat(shared.used().steps()).isEqualTo(6);
        assertThatThrownBy(() -> e.eval(one)).hasMessageContaining("RCH-2103");     // the second evaluation passes the host's one budget
    }

    @Test
    void aDeclaredFunctionCountsItsCallItsArgumentsAndItsBody() {
        Map<String, Declarations.Function> fns = new LinkedHashMap<>();
        fns.put("inc", new Declarations.Function("inc", Map.of("x", "number"), "x + 1", null, null));
        fns.put("twice", new Declarations.Function("twice", Map.of("x", "number"), "inc(inc(x))", null, null));
        Declarations d = new Declarations(fns, Map.of());
        ElBudget b = new ElBudget();
        Object v = Declarations.within(d, () -> EL.compile("twice($.a)").eval(EvalContext.of(DOC, Fx.F).withBudget(b)));
        assertThat(Values.text(v)).isEqualTo("4");
        assertThat(b.used().steps()).isEqualTo(12);
    }

    @Test
    void aRunawayExpressionFailsAtTheDefaultBound() {
        assertThatThrownBy(() -> EL.compile("sum(map(range(10000), sum(map(range(10000), @))))").eval(EvalContext.of(DOC, Fx.F)))
                .hasMessageContaining("RCH-2103").hasMessageContaining("more than 1000000 steps");
    }

    @Test
    void aClosureThatLeavesItsEvaluationCountsIntoTheBudgetOfTheEvaluationThatMadeIt() {
        ElBudget made = new ElBudget();
        // the language never returns a lambda (it is second class), but the host-facing core may hold one: built by hand over the evaluation's context
        Expr.Lambda fn = new Expr.Lambda(List.of("x"), new Expr.Binary("+", new Expr.Local("x"), new Expr.Lit(1)));
        Object f = fn.eval(EvalContext.of(DOC, Fx.F).withBudget(made));
        assertThat(f).isInstanceOf(Closure.class);
        long before = made.used().steps();                                        // the lambda written: 1
        ElBudget other = new ElBudget();
        EvalContext.of(DOC, Fx.F).withBudget(other);                              // another evaluation, which the closure never sees
        assertThat(Values.text(((Closure) f).call(List.of(2)))).isEqualTo("3");
        assertThat(made.used().steps() - before).isEqualTo(3);                    // +, x, 1: into the budget it was made in
        assertThat(made.used().depth()).isEqualTo(1);
        assertThat(other.used().steps()).isZero();
    }

    @Test
    void theCountsOfCellsTextAndDepthAreHighWaterAndCharged() {
        ElBudget b = new ElBudget();
        EL.compile("map($.xs, lambda x: upper($.name))").eval(EvalContext.of(DOC, Fx.F).withBudget(b));
        assertThat(b.used().cells()).isEqualTo(3);                                // the map's list
        assertThat(b.used().text()).isEqualTo(9);                                 // three uppercase copies of 'abc'
        assertThat(b.used().depth()).isEqualTo(1);
    }

    @Test
    void aLambdaPassedToItselfIsStoppedByDepthAt64() {
        // the language cannot name a parameter as a function, so the lambda is built by hand: lambda g, n: n > 0 ? g(g, n - 1) : 0
        Expr body = new Expr.Ternary(new Expr.Binary(">", new Expr.Local("n"), new Expr.Lit(0)),
                new Expr.LocalCall("g", List.of(new Expr.Local("g"), new Expr.Binary("-", new Expr.Local("n"), new Expr.Lit(1)))), new Expr.Lit(0));
        ElBudget b = new ElBudget();
        Closure f = (Closure) new Expr.Lambda(List.of("g", "n"), body).eval(EvalContext.of(DOC, Fx.F).withBudget(b));
        assertThatThrownBy(() -> f.call(List.of(f, 100))).hasMessageContaining("RCH-2103")
                .hasMessageContaining("went more than 64 levels of calls deep");
        assertThat(b.used().depth()).isEqualTo(64);
        assertThat(Values.text(f.call(List.of(f, 10)))).isEqualTo("0");                // 11 levels: well inside the bound
    }
}
