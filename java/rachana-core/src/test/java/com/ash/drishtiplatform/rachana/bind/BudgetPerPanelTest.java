/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.RachanaOptions;
import com.ash.drishtiplatform.rachana.api.Node;
import com.ash.drishtiplatform.rachana.control.BusinessDays;
import com.ash.drishtiplatform.rachana.el.BusinessCalendar;
import com.ash.drishtiplatform.rachana.el.ElBudget;
import com.ash.drishtiplatform.rachana.model.Sutra;
import com.ash.drishtiplatform.rachana.view.ViewModel;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * RCH-011 slice S3 (SPEC 4.12 B5): a budget that is over fails the panel or the control whose expression it was, never the view. A
 * {@code when:}, a title and a control's options or label are evaluated outside a panel's own catch; each answers the budget's error where
 * it belongs.
 */
class BudgetPerPanelTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 1, 15);
    private static final Rachana R = Rachana.with(RachanaOptions.DEFAULTS.withBudget(new ElBudget.Bounds(60, 1000, 1000, 8))).language("1.4");

    private static final String SUTRA = """
            rachana: 1.4
            sutra: over
            version: 1
            controls:
              - { id: big, kind: dropdown, options: "map(range(100), @)" }
              - { id: small, kind: dropdown, options: "$.names" }
            panels:
              - id: hidden-by-heavy-when
                kind: metric
                value: "1"
                when: "sum(map(range(100), @)) > 0"
              - id: heavy-title
                kind: metric
                title: "${sum(map(range(100), @))}"
                value: "1"
              - id: lazy-heavy-title
                kind: metric
                title: "${sum(map(range(100), @))}"
                load: visible
                value: "1"
              - id: fine
                kind: metric
                value: "2"
            """;

    private static ViewModel build() {
        Sutra s = R.parser().parse(SUTRA, "over.sutra.yaml", "test");
        ViewBuilder vb = R.views(BindHooks.core(), PivotEngine.NONE, null, BusinessDays.of(TODAY, BusinessCalendar.of("WEEKENDS")), Duration.ofSeconds(2));
        Entity e = new Entity(EntityRef.of("record", "c"), Node.of(Map.of("names", List.of("a", "b"))));
        return vb.build(ViewBuilder.Request.of(e, s).withAsOf(AsOf.of(TODAY)));
    }

    @Test
    void aPanelWhoseWhenOrTitleGoesOverFailsThatPanelAndTheRestOfTheViewIsBuilt() {
        ViewModel v = build();
        assertThat(v.panels()).extracting(ViewModel.PanelView::id).containsExactly("hidden-by-heavy-when", "heavy-title", "lazy-heavy-title", "fine");
        for (String id : List.of("hidden-by-heavy-when", "heavy-title", "lazy-heavy-title")) {
            ViewModel.PanelView p = v.panels().stream().filter(x -> x.id().equals(id)).findFirst().orElseThrow();
            assertThat(p.error()).as(id).contains("RCH-2103").contains("used more than 60 steps");
        }
        ViewModel.PanelView fine = v.panels().get(3);
        assertThat(fine.error()).isNull();
    }

    @Test
    void aControlWhoseOptionsGoOverFailsThatControlAndTheOtherStaysUsable() {
        ViewModel v = build();
        ViewModel.ControlView big = v.controls().stream().filter(c -> c.id().equals("big")).findFirst().orElseThrow();
        ViewModel.ControlView small = v.controls().stream().filter(c -> c.id().equals("small")).findFirst().orElseThrow();
        assertThat(big.label()).contains("RCH-2103").contains("used more than 60 steps");
        assertThat(big.options()).isEmpty();
        assertThat(small.options()).extracting(ViewModel.Opt::value).containsExactly("a", "b");
    }
}
