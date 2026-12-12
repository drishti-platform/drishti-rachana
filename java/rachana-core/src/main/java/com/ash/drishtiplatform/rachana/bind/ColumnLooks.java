/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

import com.ash.drishtiplatform.rachana.el.EvalContext;
import com.ash.drishtiplatform.rachana.el.Values;
import com.ash.drishtiplatform.rachana.model.Column;
import com.ash.drishtiplatform.rachana.model.Icons;
import com.ash.drishtiplatform.rachana.view.PanelData;
import com.ash.drishtiplatform.rachana.view.ViewModel.Cell;
import java.util.ArrayList;
import java.util.List;

/**
 * What the server writes for a table column's {@code bar}, {@code heat} and {@code icon} (language 1.7, SPEC 2.15.9): per cell, {@code Cell.bar} (the
 * share of the column's largest absolute figure), {@code Cell.level} (where the figure lies between the column's smallest and largest) and
 * {@code Cell.icon} (a name of {@code icons.yaml}). Both figures are computed over <b>the rows sent</b>, so a painter adds nothing up and a cut
 * table is scaled to what it shows. A figure that is not a number (masked, missing) gets neither. One use per table: {@link #row} for each shown
 * row in order, then {@link #apply} on the rows built.
 */
final class ColumnLooks {

    private final Binder binder;
    private final List<Column> cols;
    private final List<double[]> numbers = new ArrayList<>();
    private final List<String[]> icons = new ArrayList<>();

    ColumnLooks(Binder binder, List<Column> cols) {
        this.binder = binder;
        this.cols = cols;
    }

    /** Whether any column writes one of the words. */
    static boolean any(List<Column> cols) {
        return cols.stream().anyMatch(Column::uses17);
    }

    /** Notes the figures and icon names of the shown row {@code ctx}. */
    void row(EvalContext ctx) {
        double[] nums = new double[cols.size()];
        String[] names = new String[cols.size()];
        for (int k = 0; k < cols.size(); k++) {
            Column col = cols.get(k);
            nums[k] = Double.NaN;
            if (col.bar() || col.heat()) {
                Object x = binder.eval(col.bind(), ctx);
                nums[k] = Values.masked(x) ? Double.NaN : Values.number(x);
            }
            if (col.icon() != null) {
                try {
                    String name = Values.text(Values.simplify(binder.eval(col.icon(), ctx)));
                    names[k] = Icons.NAMES.contains(name) ? name : null;
                } catch (RuntimeException e) {
                    com.ash.drishtiplatform.rachana.el.ElBudget.passThrough(e);   // the budget is never swallowed (SPEC 4.12 B5)
                    names[k] = null;           // a row the expression cannot read shows no icon
                }
            }
        }
        numbers.add(nums);
        icons.add(names);
    }

    /** The rows with their cells carrying the words; {@code rows} are the rows built, in the order of {@link #row}. */
    List<PanelData.Row> apply(List<PanelData.Row> rows) {
        int n = cols.size();
        double[] max = new double[n];
        double[] lo = new double[n];
        double[] hi = new double[n];
        for (int k = 0; k < n; k++) {
            lo[k] = Double.POSITIVE_INFINITY;
            hi[k] = Double.NEGATIVE_INFINITY;
            for (double[] r : numbers) {
                if (Double.isFinite(r[k])) {
                    max[k] = Math.max(max[k], Math.abs(r[k]));
                    lo[k] = Math.min(lo[k], r[k]);
                    hi[k] = Math.max(hi[k], r[k]);
                }
            }
        }
        List<PanelData.Row> out = new ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            PanelData.Row row = rows.get(i);
            List<Cell> cells = new ArrayList<>(row.cells());
            for (int k = 0; k < n && i < numbers.size(); k++) {
                double v = numbers.get(i)[k];
                Double bar = cols.get(k).bar() && Double.isFinite(v) ? (Double) (max[k] == 0 ? 0.0 : Math.abs(v) / max[k]) : null;
                Double level = cols.get(k).heat() && Double.isFinite(v) ? (Double) (hi[k] == lo[k] ? 0.5 : (v - lo[k]) / (hi[k] - lo[k])) : null;
                String icon = icons.get(i)[k];
                if (bar != null || level != null || icon != null) {
                    cells.set(k, cells.get(k).with17(bar, level, icon));
                }
            }
            out.add(row.withCells(cells));
        }
        return out;
    }
}
