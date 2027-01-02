/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.view;

import com.ash.drishtiplatform.rachana.view.ViewModel.Cell;
import java.util.List;

/**
 * Decides whether a bound panel has anything to show. Real documents are often incomplete: a Sutra may ask for
 * rows, points or fields the document does not have. Such a panel is still returned, flagged empty, and the
 * console renders it as "No data available" instead of an empty frame or a broken chart.
 */
public final class Emptiness {

    private Emptiness() {
    }

    /** Whether a panel's data has nothing to show. */
    public static boolean of(PanelData d) {
        return switch (d) {
            case null -> true;
            case PanelData.Fields f -> blank(f.fields());
            case PanelData.Table t -> t.rows() == null || t.rows().isEmpty();
            case PanelData.Tabs t -> t.tabs() == null || t.tabs().isEmpty() || t.tabs().stream().allMatch(x -> blank(x.fields())
                    && (x.panels() == null || x.panels().stream().allMatch(ViewModel.PanelView::empty)));
            case PanelData.Chart c -> c.x() == null || c.x().isEmpty() || c.series() == null
                    || c.series().stream().allMatch(s -> s.values() == null || s.values().stream().noneMatch(Emptiness::finite));
            case PanelData.Bars b -> b.bars() == null || b.bars().isEmpty();
            case PanelData.Links l -> l.links() == null || l.links().isEmpty();
            case PanelData.Text t -> t.text() == null || t.text().isBlank();
            case PanelData.Metric m -> m.value() == null || blank(List.of(m.value()));
            case PanelData.GeoMap m -> "region".equals(m.mode()) ? m.region() == null || m.region().isBlank() : false;
            case PanelData.Gauge g -> !Double.isFinite(g.value());
            case PanelData.Surface s -> s.z() == null || s.z().stream().allMatch(r -> r == null || r.stream().noneMatch(Emptiness::finite));
            case PanelData.Waterfall w -> w.steps() == null || w.steps().isEmpty();
            case PanelData.Histogram h -> h.bins() == null || h.count() == 0;
            case PanelData.Scatter s -> s.points() == null || s.points().isEmpty();
            case PanelData.Candles c -> c.candles() == null || c.candles().isEmpty();
            case PanelData.Graph g -> g.nodes() == null || g.nodes().isEmpty();
            case PanelData.Timeline t -> t.events() == null || t.events().isEmpty();
            case PanelData.Pivot p -> p.rows() == null || p.rows().isEmpty();
            case PanelData.Treemap t -> t.cells() == null || t.cells().isEmpty();
            case PanelData.Bullet b -> b.value() == null;
            case PanelData.Grid g -> false;              // a dataset's panels: the binder says empty from the dataset's rows
            case PanelData.Tree t -> false;
            case PanelData.DataChart c -> false;
            case PanelData.SpansData sp -> false;         // contract 1.4: dataset kinds, empty from the dataset
            case PanelData.SequenceData sq -> false;
            case PanelData.ThreadData th -> false;
            case PanelData.BoardData bd -> false;
            case PanelData.FormPanel f -> false;        // a form is never empty: its fields are there to fill
            case PanelData.FlowPanel f -> false;        // a flow neither (level 1.10)
            case PanelData.ProgressData p -> false;     // a progress panel says when there is no run (level 1.13)
            case PanelData.Group g -> g.groups() == null || g.groups().stream().allMatch(i -> i == null || i.panels() == null
                    || i.panels().stream().allMatch(ViewModel.PanelView::empty));   // contract 1.5: no item, or every inner panel empty
            case PanelData.Prose pr -> pr.blocks() == null || pr.blocks().isEmpty();
            case PanelData.Image im -> im.image() == null;  // a handle the host does not resolve: the painter shows the words
            case PanelData.Alert a -> false;               // an alert is its words
            case PanelData.HostPanel h -> false;           // a host kind: its component says what it shows
        };
    }

    /** True when every cell is missing (no text, or the formatter's dash). */
    static boolean blank(List<Cell> cells) {
        return cells == null || cells.isEmpty() || cells.stream().allMatch(c -> c.text() == null || c.text().isBlank() || "—".equals(c.text()));
    }

    static boolean finite(Double v) {
        return v != null && Double.isFinite(v);
    }
}
