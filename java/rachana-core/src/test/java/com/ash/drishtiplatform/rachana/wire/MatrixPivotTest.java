/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.wire;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.rachana.bind.PivotEngine;
import com.ash.drishtiplatform.rachana.view.PanelData;
import com.ash.drishtiplatform.rachana.view.ViewModel;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The matrix words of the pivot panel (language 1.7, SPEC 2.15.10): the server writes every cell, subtotal and total. */
class MatrixPivotTest {

    private static final String HEAD = "rachana: 1.7\nsutra: matrix\nversion: 1\ntitle: { id: \"'M'\" }\npanels:\n";

    private static final Map<String, Object> DATA = Map.of(
            "flat", List.of(Map.of("book", "A", "mtm", 22, "dv", 6), Map.of("book", "B", "mtm", 1, "dv", 4)), "flatTot", List.of(Map.of("mtm", 23, "dv", 10)),
            "cells", List.of(
                    Map.of("book", "A", "desk", "FX", "ccy", "USD", "mtm", 10, "dv", 1), Map.of("book", "A", "desk", "FX", "ccy", "EUR", "mtm", 5, "dv", 2),
                    Map.of("book", "A", "desk", "RT", "ccy", "USD", "mtm", 7, "dv", 3), Map.of("book", "B", "desk", "FX", "ccy", "USD", "mtm", 1, "dv", 4)),
            "tot", List.of(
                    Map.of("book", "A", "desk", "FX", "mtm", 15, "dv", 3), Map.of("book", "A", "mtm", 22, "dv", 6), Map.of("book", "B", "mtm", 1, "dv", 4),
                    Map.of("ccy", "USD", "mtm", 18, "dv", 8), Map.of("ccy", "EUR", "mtm", 5, "dv", 2), Map.of("mtm", 23, "dv", 10),
                    Map.of("book", "A", "ccy", "USD", "mtm", 17, "dv", 4), Map.of("book", "A", "ccy", "EUR", "mtm", 5, "dv", 2)));

    /** A host's engine for the tests: sums, with a subtotal for every prefix of the row and the column dimensions ({@code *}: all). */
    private static final PivotEngine PREFIXES = new PivotEngine() {
        @Override
        public Map<String, Map<String, Object>> cells(Map<String, Object> view, List<Field> fields, List<Object[]> rows) {
            int k = ((List<?>) view.get("rows")).size(), x = ((List<?>) view.get("columns")).size();
            Map<String, Double> sums = new java.util.LinkedHashMap<>();
            for (Object[] r : rows) {
                for (int i = 0; i <= k; i++) {
                    for (int j = 0; j <= x; j++) {
                        sums.merge(key(r, 0, i, "b") + "|" + (j == 0 ? "*" : key(r, k, j, "x" + (x == 1 ? "" : "0"))), ((Number) r[k + x]).doubleValue(), Double::sum);
                    }
                }
            }
            Map<String, Map<String, Object>> out = new java.util.LinkedHashMap<>();
            sums.forEach((a, v) -> out.put(a, Map.of("values", Map.of("v", v))));
            return out;
        }

        private String key(Object[] r, int from, int n, String dim) {
            if (n == 0) {
                return "*";
            }
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < n; i++) {
                b.append(i > 0 ? "|" : "").append(dim.startsWith("b") ? "b" + i : dim.length() == 1 ? "x" : "x" + i).append('=').append(r[from + i]);
            }
            return b.toString();
        }

        @Override
        public String key(Map<String, String> coordinates) {
            StringBuilder b = new StringBuilder();
            new java.util.TreeMap<>(coordinates).forEach((k, v) -> b.append(b.length() > 0 ? "|" : "").append(k).append('=').append(v));
            return b.toString();
        }
    };

    private static PanelData.Pivot pivot(String panel) {
        return (PanelData.Pivot) ScreenHarness.of(HEAD + panel, DATA, PREFIXES, "1.7").view().panels().get(0).data();
    }

    @Test
    void theServersFiguresAreTheCellsAndEveryTotalIsARowOfTotalsFrom() {
        PanelData.Pivot p = pivot("  - { id: m, kind: pivot, rows: $.cells, by: [book, desk], across: [ccy], agg: none, totalsFrom: $.tot, stepped: false,"
                + " values: [ { field: mtm, label: MTM, fmt: amount0 }, { field: dv, label: DV01 } ], expand: all }\n");
        assertThat(p.columns()).containsExactly("USD", "EUR");
        assertThat(p.measures()).containsExactly("MTM", "DV01");
        assertThat(p.stepped()).isFalse();
        assertThat(p.agg()).isEqualTo("none");
        PanelData.PivotRow a = p.rows().get(0);
        assertThat(a.label()).isEqualTo("A");
        assertThat(a.group()).isTrue();
        assertThat(a.cells()).extracting(ViewModel.Cell::text).containsExactly("17", "4", "5", "2");       // A: USD (mtm, dv01), EUR (mtm, dv01)
        assertThat(a.rowTotals()).extracting(ViewModel.Cell::text).containsExactly("22", "6");
        PanelData.PivotRow fx = p.rows().get(1);
        assertThat(fx.path()).containsExactly("A", "FX");
        assertThat(fx.cells()).extracting(ViewModel.Cell::text).containsExactly("10", "1", "5", "2");
        assertThat(p.totals()).extracting(ViewModel.Cell::text).containsExactly("18", "8", "5", "2", "23", "10");
    }

    @Test
    void rowSubtotalsFalseLeavesTheGroupRowEmptyAndNoColumnSubtotalsNoTotalColumn() {
        PanelData.Pivot p = pivot("  - { id: m, kind: pivot, rows: $.cells, by: [book, desk], across: [ccy], agg: none, totalsFrom: $.tot, rowSubtotals: false,"
                + " columnSubtotals: false, values: [ { field: mtm } ] }\n");
        assertThat(p.rows().get(0).cells()).extracting(ViewModel.Cell::text).containsExactly("", "");
        assertThat(p.rows().get(0).rowTotals()).isNull();
        assertThat(p.rows().get(1).rowTotals()).isNull();
        assertThat(p.totals()).extracting(ViewModel.Cell::text).containsExactly("18", "5");
    }

    @Test
    void noAcrossIsOneColumnOfFigures() {
        PanelData.Pivot p = pivot("  - { id: m, kind: pivot, rows: $.flat, by: [book], across: [], agg: none, totalsFrom: $.flatTot, valuesOn: rows,"
                + " values: [ { field: mtm }, { field: dv } ] }\n");
        assertThat(p.columns()).isEmpty();
        assertThat(p.valuesOn()).isEqualTo("rows");
        assertThat(p.rows().get(0).cells()).extracting(ViewModel.Cell::text).containsExactly("22", "6");
        assertThat(p.totals()).extracting(ViewModel.Cell::text).containsExactly("23", "10");
    }

    @Test
    void twoAcrossFieldsWriteTheirPathsAndTheEngineWorksTheFiguresOut() {
        PanelData.Pivot p = pivot("  - { id: m, kind: pivot, rows: $.cells, by: book, across: [desk, ccy], value: mtm }\n");
        assertThat(p.columnPaths()).containsExactly(List.of("FX", "USD"), List.of("FX", "EUR"), List.of("RT", "USD"));
        assertThat(p.rows().get(0).cells()).extracting(ViewModel.Cell::text).containsExactly("10", "5", "7");
    }

    @Test
    void theWordsBelowLevel17AreRefused() {
        var bad = com.ash.drishtiplatform.rachana.Rachana.at("1.6", com.ash.drishtiplatform.rachana.RachanaOptions.DEFAULTS, com.ash.drishtiplatform.rachana.profile.Profile.core());
        org.junit.jupiter.api.Assertions.assertThrows(com.ash.drishtiplatform.rachana.SutraException.class, () -> bad.parser().parse(
                (HEAD + "  - { id: m, kind: pivot, rows: $.cells, by: book, across: [ccy], value: mtm }\n").replace("1.7", "1.6"), "x.sutra.yaml", "t"));
    }
}
