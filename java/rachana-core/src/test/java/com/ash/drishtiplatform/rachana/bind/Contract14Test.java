/*
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
 * Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
 */
package com.ash.drishtiplatform.rachana.bind;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.rachana.Rachana;
import com.ash.drishtiplatform.rachana.RachanaCode;
import com.ash.drishtiplatform.rachana.RachanaException;
import com.ash.drishtiplatform.rachana.SutraException;
import com.ash.drishtiplatform.rachana.api.Node;
import com.ash.drishtiplatform.rachana.control.BusinessDays;
import com.ash.drishtiplatform.rachana.control.ControlValues;
import com.ash.drishtiplatform.rachana.el.BusinessCalendar;
import com.ash.drishtiplatform.rachana.model.Sutra;
import com.ash.drishtiplatform.rachana.view.ViewJson;
import com.ash.drishtiplatform.rachana.view.ViewModel;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** ViewModel contract 1.4 as the compiler writes it: lazy panels (load: visible), several rows selected (select: multi), bulk actions. */
class Contract14Test {

    private static final LocalDate TODAY = LocalDate.of(2026, 1, 15);

    private static final String SUTRA = """
            rachana: 1.3
            sutra: c14
            version: 1
            panels:
              - { id: orders, kind: grid, rows: $.rows, select: multi, actions: [ { label: Approve, bulk: true, confirm: true, do: [ { host: rows.approve } ] } ] }
              - { id: detail, kind: grid, rows: $.rows, load: visible, dataset: detail }
            """;

    private static final String PLAIN = """
            rachana: 1.3
            sutra: plain
            version: 1
            panels:
              - { id: orders, kind: grid, rows: $.rows }
            """;

    private static final Rachana R = Rachana.core().language("1.3");

    private static ViewModel build(String text, ControlValues values, String painter) {
        Sutra s = R.parser().parse(text, "c14.sutra.yaml", "test");
        ViewBuilder v = R.views(BindHooks.core(), PivotEngine.NONE, TableProvider.NONE, BusinessDays.of(TODAY, BusinessCalendar.of("WEEKENDS")),
                Duration.ofSeconds(2));
        Node record = Node.of(Map.of("rows", List.of(Map.of("id", "A", "n", 1), Map.of("id", "B", "n", 2))));
        return v.build(new ViewBuilder.Request(new Entity(EntityRef.of("record", "c"), record), s, null, AsOf.of(TODAY), Masker.NONE, values, null)
                .forPainter(painter));
    }

    @Test
    void aLazyPanelHasNoDataUntilARequestNamesIt() {
        ViewModel v = build(SUTRA, null, null);
        assertThat(v.contract()).isEqualTo("1.4");
        var detail = v.panels().stream().filter(p -> p.id().equals("detail")).findFirst().orElseThrow();
        assertThat(detail.load()).isEqualTo("visible");
        assertThat(detail.data()).as("no data until named").isNull();
        assertThat(ViewJson.write(v)).contains("\"load\":\"visible\"");

        ViewModel named = build(SUTRA, ControlValues.of(Map.of("panels", new String[] {"detail"})), null);
        assertThat(named.panels()).extracting(p -> p.id()).containsExactly("detail");
        assertThat(named.panels().get(0).data()).isNotNull();
        assertThat(named.datasets()).containsKey("detail");
    }

    @Test
    void severalRowsAndABulkActionAreWrittenAndStampTheView() {
        ViewModel v = build(SUTRA, null, null);
        var orders = v.panels().get(0);
        assertThat(orders.select()).isEqualTo("multi");
        assertThat(orders.actions()).hasSize(1);
        assertThat(orders.actions().get(0)).containsEntry("bulk", true).containsEntry("confirm", true);
        assertThat(ViewJson.write(v)).contains("\"select\":\"multi\"").contains("\"bulk\":true");
    }

    @Test
    void aDocumentThatUsesNoneOfItKeepsItsStamp() {
        assertThat(build(PLAIN, null, null).contract()).isNotEqualTo("1.4");
    }

    @Test
    void aPainterOf13IsRefusedABulkActionAndGetsNoLoadOrSelect() {
        assertThatThrownBy(() -> build(SUTRA, null, "1.3")).isInstanceOf(RachanaException.class)
                .satisfies(e -> assertThat(((RachanaException) e).code()).isEqualTo(RachanaCode.PAINTER_TOO_OLD))
                .hasMessageContaining("bulk action");
        String noBulk = SUTRA.replace(", actions: [ { label: Approve, bulk: true, confirm: true, do: [ { host: rows.approve } ] } ]", "");
        ViewModel v = build(noBulk, null, "1.3");
        assertThat(v.panels()).allSatisfy(p -> {
            assertThat(p.load()).isNull();
            assertThat(p.select()).isNull();
        });
    }

    @Test
    void aBulkActionNeedsSelectMulti() {
        String text = PLAIN.replace("rows: $.rows }", "rows: $.rows, actions: [ { label: Approve, bulk: true, do: [ { host: rows.approve } ] } ] }");
        assertThatThrownBy(() -> R.parser().parse(text, "c14.sutra.yaml", "test")).isInstanceOf(SutraException.class)
                .hasMessageContaining("a bulk action needs 'select: multi' on its panel");
    }

    @Test
    void selectMultiIsForTablesGridsAndLiveTables() {
        String text = PLAIN.replace("kind: grid", "kind: hbar").replace("rows: $.rows }", "rows: $.rows, select: multi }");
        assertThatThrownBy(() -> R.parser().parse(text, "c14.sutra.yaml", "test")).isInstanceOf(SutraException.class)
                .hasMessageContaining("applies to table, grid and live panels");
    }
}
