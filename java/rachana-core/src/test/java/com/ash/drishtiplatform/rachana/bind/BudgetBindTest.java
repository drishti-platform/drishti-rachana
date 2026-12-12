/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.api.Node;
import com.ash.drishtiplatform.rachana.el.EvalContext;
import com.ash.drishtiplatform.rachana.model.Panel;
import com.ash.drishtiplatform.rachana.model.Sutra;
import com.ash.drishtiplatform.rachana.TestGrammar;
import com.ash.drishtiplatform.rachana.view.ViewModel.PanelView;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** RCH-011 S1, the trap of the catch sites: a cell, a column, a title or a caption whose expression passes the budget fails its panel with {@code RCH-2103}, never an empty cell. */
class BudgetBindTest {

    private static final Rachana R = Rachana.core();
    private static final String RUNAWAY = "sum(map(range(10000), sum(map(range(10000), @))))";

    private static final Sutra SUTRA = TestGrammar.parser().parse("""
            rachana: 1
            sutra: trade
            version: 1
            match: { kind: trade }
            panels:
              - { id: grid, kind: table, rows: "$.legs", columns: [ { label: Leg, bind: "@.leg" }, { label: Bad, bind: "%s" } ] }
              - { id: fine, kind: table, rows: "$.legs", columns: [ { label: Leg, bind: "@.leg" } ] }
              - { id: titled, kind: kv, title: "${%s}", columns: [ { label: Who, bind: "$.who" } ] }
            """.formatted(RUNAWAY, RUNAWAY), "trade.sutra.yaml", "x");

    private static final Node DATA = Node.of(Map.of("who", "CP-1", "legs", List.of(Map.of("leg", "pay"), Map.of("leg", "receive"))));

    private static BindContext context() {
        return BindContext.of(new Entity(EntityRef.of("trade", "T-1"), DATA), Layout.written("trade v1"), EvalContext.of(DATA, R.formats()));
    }

    private static Panel panel(String id) {
        return SUTRA.panels().stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void aCellOverTheBudgetFailsThePanelNeverAnEmptyCell() {
        PanelView v = new Binder(R.compiler(), R.formats()).bind(panel("grid"), context());
        assertThat(v.error()).contains("RCH-2103").contains("more than 1000000 steps");
        assertThat(v.data()).isNull();
    }

    @Test
    void aTitleOverTheBudgetIsNotShownAsWritten() {
        PanelView v = new Binder(R.compiler(), R.formats()).bind(panel("titled"), context());
        assertThat(v.error()).contains("RCH-2103");
    }

    @Test
    void aPanelThatStaysInItsBudgetBindsAsBefore() {
        PanelView v = new Binder(R.compiler(), R.formats()).bind(panel("fine"), context());
        assertThat(v.error()).isNull();
        assertThat(v.data()).isNotNull();
    }
}
