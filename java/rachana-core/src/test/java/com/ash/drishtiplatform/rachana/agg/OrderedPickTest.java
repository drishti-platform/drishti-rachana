/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.agg;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** {@code first}/{@code last} by an explicit order: the order rule, the tie rule, nulls, merging, the state's bytes. */
class OrderedPickTest {

    private static Object run(boolean last, String[] value, String[] order) {
        OrderedPick f = new OrderedPick(last);
        return f.finish(f.add(f.start(), new Batch(value.length, new Object[] {value, order})));
    }

    @Test
    void firstAndLastByDateText() {
        String[] v = {"10", "20", "30", "40"};
        String[] d = {"2026-03-02", "2026-01-05", "2026-02-01", "2026-01-20"};
        assertThat(run(false, v, d)).isEqualTo(20.0);
        assertThat(run(true, v, d)).isEqualTo(10.0);
    }

    @Test
    void numbersOrderAsNumbersNotAsText() {
        String[] v = {"1", "2", "3"};
        String[] o = {"9", "10", "100"};                                  // as text 10 < 100 < 9
        assertThat(run(false, v, o)).isEqualTo(1.0);
        assertThat(run(true, v, o)).isEqualTo(3.0);
    }

    @Test
    void sameOrderGivesTheSmallerValueForFirstAndLast() {
        String[] v = {"5", "-2", "9"};
        String[] o = {"2026-01-01", "2026-01-01", "2026-01-01"};
        assertThat(run(false, v, o)).isEqualTo(-2.0);
        assertThat(run(true, v, o)).isEqualTo(-2.0);
    }

    @Test
    void nullsInTheOrderOrTheValueAreIgnored() {
        String[] v = {"7", null, "3", "x", "8"};
        String[] o = {null, "2026-01-01", "2026-02-01", "2026-01-02", ""};
        assertThat(run(false, v, o)).isEqualTo(3.0);
        assertThat(run(true, v, o)).isEqualTo(3.0);
        assertThat(run(false, new String[] {"1"}, new String[] {null})).isNull();
    }

    @Test
    void partsMergeToTheWholeAndTheStateSurvivesItsBytes() {
        String[] v = {"10", "20", "30", "40", "50", "60"};
        String[] d = {"2026-03-02", "2026-01-05", "2026-02-01", "2026-01-05", "2026-04-01", "2026-01-05"};
        for (boolean last : new boolean[] {false, true}) {
            OrderedPick f = new OrderedPick(last);
            Object whole = f.add(f.start(), new Batch(6, new Object[] {v, d}));
            Object a = f.add(f.start(), new Batch(3, new Object[] {java.util.Arrays.copyOfRange(v, 0, 3), java.util.Arrays.copyOfRange(d, 0, 3)}));
            Object b = f.add(f.start(), new Batch(3, new Object[] {java.util.Arrays.copyOfRange(v, 3, 6), java.util.Arrays.copyOfRange(d, 3, 6)}));
            Object merged = f.merge(f.decode(f.encode(a)), f.decode(f.encode(b)));
            assertThat(f.finish(merged)).isEqualTo(f.finish(whole));
            assertThat(f.finish(f.merge(f.start(), merged))).isEqualTo(f.finish(whole));
        }
    }

    @Test
    void theCatalogueHasThemAsTwoInputAggregates() {
        for (String n : new String[] {"first", "last"}) {
            Aggregate<Object> f = Catalogue.of(n, java.util.List.of("MTM", "TRADE_DATE"), java.util.List.of()).orElseThrow();
            assertThat(f.inputs()).isEqualTo(2);
            assertThat(f.name()).isEqualTo(n);
            assertThat(OrderedPick.refusal(n)).contains("needs an order").contains(n + "(MTM by TRADE_DATE)");
        }
    }
}
